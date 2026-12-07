/*
 * Copyright (c) 2007 through 2026 David Berkman
 *
 * This file is part of the SmallMind Code Project.
 *
 * The SmallMind Code Project is free software, you can redistribute
 * it and/or modify it under either, at your discretion...
 *
 * 1) The terms of GNU Affero General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at
 * your option) any later version.
 *
 * ...or...
 *
 * 2) The terms of the Apache License, Version 2.0.
 *
 * The SmallMind Code Project is distributed in the hope that it will
 * be useful, but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License or Apache License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * and the Apache License along with the SmallMind Code Project. If not, see
 * <http://www.gnu.org/licenses/> or <http://www.apache.org/licenses/LICENSE-2.0>.
 *
 * Additional permission under the GNU Affero GPL version 3 section 7
 * ------------------------------------------------------------------
 * If you modify this Program, or any covered work, by linking or
 * combining it with other code, such other code is not for that reason
 * alone subject to any of the requirements of the GNU Affero GPL
 * version 3.
 */
package org.smallmind.phalanx.wire.transport.kafka;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.smallmind.claxon.registry.Instrument;
import org.smallmind.claxon.registry.Tag;
import org.smallmind.claxon.registry.meter.MeterFactory;
import org.smallmind.claxon.registry.meter.SpeedometerBuilder;
import org.smallmind.kafka.utility.KafkaConnectionException;
import org.smallmind.kafka.utility.KafkaConnector;
import org.smallmind.kafka.utility.KafkaConsumerConfiguration;
import org.smallmind.kafka.utility.KafkaProducerConfiguration;
import org.smallmind.kafka.utility.KafkaServer;
import org.smallmind.nutsnbolts.scope.PerApplicationScope;
import org.smallmind.nutsnbolts.scope.ScopeException;
import org.smallmind.nutsnbolts.util.MutationUtility;
import org.smallmind.nutsnbolts.util.SnowflakeId;
import org.smallmind.phalanx.wire.signal.ResultSignal;
import org.smallmind.phalanx.wire.signal.SignalCodec;
import org.smallmind.phalanx.wire.transport.ClaxonTag;
import org.smallmind.phalanx.wire.transport.ResponseTransmitter;
import org.smallmind.phalanx.wire.transport.ResponseTransport;
import org.smallmind.phalanx.wire.transport.TransportState;
import org.smallmind.phalanx.wire.transport.WireInvocationCircuit;
import org.smallmind.phalanx.wire.transport.WiredService;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RequestMessageRouter;
import org.smallmind.phalanx.worker.TransferringWorkQueue;
import org.smallmind.phalanx.worker.WorkManager;
import org.smallmind.phalanx.worker.WorkQueue;
import org.smallmind.phalanx.worker.WorkerFactory;

/**
 * Kafka-based {@link ResponseTransport} and {@link ResponseTransmitter}.  Consumes invocation
 * requests from shout, talk, and whisper topics, dispatches them to a pool of
 * {@link InvocationWorker}s for execution, and publishes {@link ResultSignal}s back to the
 * caller's response topic.
 *
 * <p>Three separate {@link KafkaMessageIngester}s subscribe to the conversation-type topics for
 * a single service group.  The whisper topic is per-instance and is automatically deleted from
 * the broker when {@link #close()} is called.  Ingestion can be suspended and resumed via
 * {@link #pause()} and {@link #play()} without stopping the worker pool.
 *
 * <p>The transport keeps the {@link KafkaProducerConfiguration} and {@link KafkaConsumerConfiguration} it is
 * constructed with.  The producer configuration is read each time a producer is created, which is on the first
 * result transmitted to each caller's response topic and not during construction; the consumer configuration is
 * read each time a whisper, talk, or shout consumer is created or recreated.
 *
 * <p>A {@code WireContext} element of an inbound invocation can only be decoded on a worker carrying a
 * {@code PerApplicationContext}, and a {@code WireScope} element only on one running inside the configured
 * scope; a worker lacking the needed binding fails the decode after the record's offset was committed, so the
 * invocation is dropped and logged rather than redelivered: an {@link org.smallmind.phalanx.wire.InOut} caller
 * times out and an {@link org.smallmind.phalanx.wire.InOnly} message is lost.
 */
public class KafkaResponseTransport extends WorkManager<InvocationWorker, ConsumerRecord<Long, byte[]>> implements WorkerFactory<InvocationWorker, ConsumerRecord<Long, byte[]>>, ResponseTransport, ResponseTransmitter {

  private final ExecutorService executorService = new ThreadPoolExecutor(1, Integer.MAX_VALUE, 60L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), new ThreadPoolExecutor.CallerRunsPolicy());
  private final ReentrantReadWriteLock producerLock = new ReentrantReadWriteLock();
  private final AtomicBoolean closed = new AtomicBoolean(false);
  private final KafkaConnector connector;
  private final KafkaProducerConfiguration producerConfiguration;
  private final AtomicReference<TransportState> transportStateRef = new AtomicReference<>(TransportState.PLAYING);
  private final SignalCodec signalCodec;
  private final WireInvocationCircuit invocationCircuit = new WireInvocationCircuit();
  private final TopicNames topicNames;
  private final KafkaMessageIngester whisperMessageIngester;
  private final KafkaMessageIngester talkMessageIngester;
  private final KafkaMessageIngester shoutMessageIngester;
  private final ConcurrentHashMap<String, Producer<Long, byte[]>> producerMap = new ConcurrentHashMap<>();
  private final String nodeName;
  private final String instanceId = SnowflakeId.newInstance().generateDottedString();
  private final String whisperTopicName;

  /**
   * Constructs the response transport from a {@link KafkaProducerConfiguration} and a
   * {@link KafkaConsumerConfiguration} on which nothing has been set, verifies broker availability, starts the
   * three topic ingesters (whisper, talk, and shout) for the given service group, and initializes the invocation
   * worker pool.  The consumers therefore join their groups as dynamic members under the classic group protocol,
   * which leaves {@code nodeName} a tracing label only.  See
   * {@link #KafkaResponseTransport(String, String, Class, SignalCodec, int, int, PerApplicationScope, KafkaProducerConfiguration, KafkaConsumerConfiguration, KafkaServer...)}.
   *
   * @param nodeName                  label appended to producer and consumer client IDs for tracing
   * @param serviceGroup              logical service group whose topics this transport subscribes to
   * @param workerClass               {@link InvocationWorker} subclass instantiated by the work manager
   * @param signalCodec               codec for encoding {@link ResultSignal}s and decoding {@link org.smallmind.phalanx.wire.signal.InvocationSignal}s
   * @param concurrencyLimit          thread count applied to both the ingesters and the invocation worker pool
   * @param startupGracePeriodSeconds seconds to retry broker connectivity before throwing
   * @param perApplicationScope       the scope every invocation worker and every ingester consumer thread runs
   *                                  inside, or {@code null} to adopt the scope bound on the thread that constructs
   *                                  this transport; with none bound either, those threads start with no scope,
   *                                  carrying only the {@code PerApplicationContext} they inherit from the
   *                                  constructing thread
   * @param servers                   Kafka bootstrap servers to connect to
   * @throws ScopeException           if a scope was given and a different scope is bound on the constructing thread
   * @throws KafkaConnectionException if no broker becomes reachable within the grace period
   * @throws InterruptedException     if interrupted while starting ingesters or the worker pool
   */
  public KafkaResponseTransport (String nodeName, String serviceGroup, Class<InvocationWorker> workerClass, SignalCodec signalCodec, int concurrencyLimit, int startupGracePeriodSeconds, PerApplicationScope perApplicationScope, KafkaServer... servers)
    throws KafkaConnectionException, InterruptedException {

    this(nodeName, serviceGroup, workerClass, signalCodec, concurrencyLimit, startupGracePeriodSeconds, perApplicationScope, new KafkaProducerConfiguration(), new KafkaConsumerConfiguration(), servers);
  }

  /**
   * Constructs the response transport, verifies broker availability, starts the three topic
   * ingesters (whisper, talk, and shout) for the given service group, and initializes the
   * invocation worker pool.
   *
   * @param nodeName                  label appended to producer and consumer client IDs for tracing; when
   *                                  {@code consumerConfiguration} is not dynamic it also prefixes each
   *                                  consumer's {@code group.instance.id}, in which case it must be unique across
   *                                  every node in {@code serviceGroup} (the talk consumer group spans nodes) and
   *                                  stable across restarts of the same node
   * @param serviceGroup              logical service group whose topics this transport subscribes to
   * @param workerClass               {@link InvocationWorker} subclass instantiated by the work manager
   * @param signalCodec               codec for encoding {@link ResultSignal}s and decoding {@link org.smallmind.phalanx.wire.signal.InvocationSignal}s
   * @param concurrencyLimit          thread count applied to both the ingesters and the invocation worker pool
   * @param startupGracePeriodSeconds seconds to retry broker connectivity before throwing
   * @param perApplicationScope       the scope every invocation worker and every ingester consumer thread runs
   *                                  inside, or {@code null} to adopt the scope bound on the thread that constructs
   *                                  this transport; with none bound either, those threads start with no scope,
   *                                  carrying only the {@code PerApplicationContext} they inherit from the
   *                                  constructing thread
   * @param producerConfiguration     the acknowledgment level, compression, linger, batch size, and delivery and
   *                                  request timeouts of every response producer; kept, and read on the first
   *                                  result transmitted to each caller's response topic; {@code null} is treated
   *                                  as a configuration on which nothing has been set.  It is not checked here: a
   *                                  configuration whose delivery timeout is less than its linger plus its request
   *                                  timeout does not fail this constructor, but fails each
   *                                  {@link #transmit(String, String, boolean, String, Object)}
   * @param consumerConfiguration     the group protocol, group membership, poll size, and fetch thresholds of
   *                                  the whisper, talk, and shout consumers; kept, and read each time one of them
   *                                  is created or recreated; {@code null} is treated as a configuration on which
   *                                  nothing has been set.  A dynamic configuration joins the consumer groups as
   *                                  dynamic members, which leave their groups immediately on shutdown so talk
   *                                  partitions are reassigned at once; one that is not dynamic joins as static
   *                                  members identified by {@code <nodeName>-<workerIndex>}, whose assignments are
   *                                  held until the session timeout expires
   * @param servers                   Kafka bootstrap servers to connect to
   * @throws ScopeException           if a scope was given and a different scope is bound on the constructing thread
   * @throws KafkaConnectionException if no broker becomes reachable within the grace period
   * @throws InterruptedException     if interrupted while starting ingesters or the worker pool
   */
  public KafkaResponseTransport (String nodeName, String serviceGroup, Class<InvocationWorker> workerClass, SignalCodec signalCodec, int concurrencyLimit, int startupGracePeriodSeconds, PerApplicationScope perApplicationScope, KafkaProducerConfiguration producerConfiguration, KafkaConsumerConfiguration consumerConfiguration, KafkaServer... servers)
    throws KafkaConnectionException, InterruptedException {

    super(workerClass, concurrencyLimit, new TransferringWorkQueue<>(), perApplicationScope);

    ResponseCallback responseCallback = new ResponseCallback(this);
    KafkaConsumerConfiguration resolvedConsumerConfiguration = (consumerConfiguration == null) ? new KafkaConsumerConfiguration() : consumerConfiguration;
    String talkTopicName;
    String shoutTopicName;

    this.nodeName = nodeName;
    this.signalCodec = signalCodec;
    this.producerConfiguration = (producerConfiguration == null) ? new KafkaProducerConfiguration() : producerConfiguration;

    long start = System.currentTimeMillis();

    topicNames = new TopicNames("wire");
    connector = new KafkaConnector(servers).check(startupGracePeriodSeconds);

    talkTopicName = topicNames.getTalkTopicName(serviceGroup);
    shoutTopicName = topicNames.getShoutTopicName(serviceGroup);
    whisperTopicName = topicNames.getWhisperTopicName(serviceGroup, instanceId);

    connector.invokeAdminClient(adminClient -> {

      try {

        return adminClient.createTopics(MutationUtility.toList(List.of(talkTopicName, shoutTopicName, whisperTopicName), topicName -> new NewTopic(topicName, Optional.empty(), Optional.empty()))).all().get();
      } catch (Exception exception) {
        //  Some or all topics may already exist; existing topics are left untouched, and non-existent ones are still created by the same call.

        return null;
      }
    });

    whisperMessageIngester = new KafkaMessageIngester(nodeName, "wire-whisper-" + instanceId, whisperTopicName, connector, resolvedConsumerConfiguration, responseCallback, concurrencyLimit, getPerApplicationScope()).startUp();
    talkMessageIngester = new KafkaMessageIngester(nodeName, "wire-talk-" + serviceGroup, talkTopicName, connector, resolvedConsumerConfiguration, responseCallback, concurrencyLimit, getPerApplicationScope()).startUp();
    shoutMessageIngester = new KafkaMessageIngester(nodeName, "wire-shout-" + instanceId, shoutTopicName, connector, resolvedConsumerConfiguration, responseCallback, concurrencyLimit, getPerApplicationScope()).startUp();

    if (!whisperMessageIngester.awaitConsumerAssignment((startupGracePeriodSeconds * 1000L) - (System.currentTimeMillis() - start), TimeUnit.MILLISECONDS)) {
      throw new KafkaConnectionException("Unable to confirm consumer readiness within the specified grace period");
    }
    if (!talkMessageIngester.awaitConsumerAssignment((startupGracePeriodSeconds * 1000L) - (System.currentTimeMillis() - start), TimeUnit.MILLISECONDS)) {
      throw new KafkaConnectionException("Unable to confirm consumer readiness within the specified grace period");
    }
    if (!shoutMessageIngester.awaitConsumerAssignment((startupGracePeriodSeconds * 1000L) - (System.currentTimeMillis() - start), TimeUnit.MILLISECONDS)) {
      throw new KafkaConnectionException("Unable to confirm consumer readiness within the specified grace period");
    }

    startUp(this);
  }

  /**
   * Registers a service implementation with the invocation circuit so its methods can be
   * resolved and invoked when invocation signals arrive.
   *
   * @param serviceInterface the interface declaring the remotely callable methods
   * @param targetService    the concrete service instance and its associated metadata
   * @return this transport's instance ID; callers must supply this value when directing
   * whisper-mode requests to this specific node
   * @throws Exception if the invocation circuit rejects the registration
   */
  @Override
  public String register (Class<?> serviceInterface, WiredService targetService)
    throws Exception {

    invocationCircuit.register(serviceInterface, targetService);

    return instanceId;
  }

  /**
   * Returns the unique instance identifier assigned to this transport at creation time.
   * Callers use this value to address whisper-mode requests directly to this node.
   *
   * @return instance ID string
   */
  @Override
  public String getInstanceId () {

    return instanceId;
  }

  /**
   * Creates a new {@link InvocationWorker} wired to the shared invocation circuit and response
   * transmitter.  Called by the parent {@link WorkManager} to populate the worker pool.
   *
   * @param workQueue queue from which the worker drains inbound {@link ConsumerRecord} items
   * @return a new {@link InvocationWorker} ready to process invocation records
   */
  @Override
  public InvocationWorker createWorker (WorkQueue<ConsumerRecord<Long, byte[]>> workQueue) {

    return new InvocationWorker(workQueue, this, invocationCircuit, signalCodec);
  }

  /**
   * Returns the current lifecycle state of this transport.
   *
   * @return one of {@link TransportState#PLAYING}, {@link TransportState#PAUSED},
   * or {@link TransportState#CLOSED}
   */
  @Override
  public TransportState getState () {

    return transportStateRef.get();
  }

  /**
   * Resumes ingestion on all three topic ingesters if the transport is currently
   * {@link TransportState#PAUSED}.  Does nothing when the transport is in any other state.
   *
   * @throws Exception if resuming an ingester raises an error
   */
  @Override
  public synchronized void play ()
    throws Exception {

    if (transportStateRef.compareAndSet(TransportState.PAUSED, TransportState.PLAYING)) {
      whisperMessageIngester.play();
      talkMessageIngester.play();
      shoutMessageIngester.play();
    }
  }

  /**
   * Suspends ingestion on all three topic ingesters without shutting down the transport or
   * its worker pool.  Does nothing when the transport is in any state other than
   * {@link TransportState#PLAYING}.
   *
   * @throws Exception if pausing an ingester raises an error
   */
  @Override
  public synchronized void pause ()
    throws Exception {

    if (transportStateRef.compareAndSet(TransportState.PLAYING, TransportState.PAUSED)) {
      whisperMessageIngester.pause();
      talkMessageIngester.pause();
      shoutMessageIngester.pause();
    }
  }

  /**
   * Returns an existing response producer for {@code topic}, creating one from the producer
   * configuration if none exists yet, or returns {@code null} if the transport is already closed.
   * A read lock guards concurrent transmissions against the write-locked {@link #close()} path.
   *
   * @param topic Kafka topic to which a {@link ResultSignal} will be published
   * @return the producer for the given topic, or {@code null} if the transport is closed
   * @throws IllegalArgumentException if a producer must be created and the producer configuration's delivery
   *                                  timeout is less than its linger plus its request timeout
   */
  private Producer<Long, byte[]> getProducer (String topic) {

    producerLock.readLock().lock();
    try {
      return closed.get() ? null : producerMap.computeIfAbsent(topic, alsoTopic -> connector.createProducer("wire-producer-" + alsoTopic + "-" + nodeName, producerConfiguration));
    } finally {
      producerLock.readLock().unlock();
    }
  }

  /**
   * Encodes a {@link ResultSignal} and publishes it asynchronously to the caller's response topic.
   *
   * @param callerId      identifier of the originating caller; used to derive the response topic name
   * @param correlationId correlation ID from the originating request; attached as a message header
   *                      so the caller can match the response to its pending invocation
   * @param error         {@code true} when the result payload represents a service-side error
   * @param nativeType    Java type name of the result payload, used by the caller for deserialization
   * @param result        the return value or error object to encode in the signal
   * @throws AlreadyClosedException   if the transport has already been closed
   * @throws IllegalArgumentException if no producer exists yet for the caller's response topic and the producer
   *                                  configuration's delivery timeout is less than its linger plus its
   *                                  request timeout
   * @throws Throwable                if signal encoding or record publication raises an error
   */
  @Override
  public void transmit (String callerId, String correlationId, boolean error, String nativeType, Object result)
    throws Throwable {

    Producer<Long, byte[]> responseProducer;
    String topic;

    if ((responseProducer = getProducer(topic = topicNames.getResponseTopicName(callerId))) == null) {
      throw new AlreadyClosedException();
    } else {

      ProducerRecord<Long, byte[]> record = Instrument.with(RequestMessageRouter.class, MeterFactory.instance(SpeedometerBuilder::new), new Tag("event", ClaxonTag.CONSTRUCT_MESSAGE.getDisplay())).on(
        () -> new ProducerRecord<>(topic, signalCodec.encode(new ResultSignal(error, nativeType, result)))
      );
      String messageId = SnowflakeId.newInstance().generateDottedString();

      record.headers().add(HeaderUtility.MESSAGE_ID, messageId.getBytes());
      record.headers().add(HeaderUtility.CORRELATION_ID, correlationId.getBytes());

      executorService.submit(() -> responseProducer.send(record));
    }
  }

  /**
   * Marks the transport as closed, shuts down all three topic ingesters, closes all cached
   * response producers under the write lock, and deletes the per-instance whisper topic from
   * the broker.
   *
   * @throws Exception if shutting down an ingester, closing a producer, or deleting the whisper
   *                   topic raises an error
   */
  @Override
  public synchronized void close ()
    throws Exception {

    transportStateRef.set(TransportState.CLOSED);

    producerLock.writeLock().lock();
    try {
      if (closed.compareAndExchange(false, true)) {
        for (Producer<Long, byte[]> producer : producerMap.values()) {
          producer.close();
        }
      }
    } finally {
      producerLock.writeLock().unlock();
    }

    whisperMessageIngester.shutDown();
    talkMessageIngester.shutDown();
    shoutMessageIngester.shutDown();

    connector.invokeAdminClient(client -> client.deleteTopics(Collections.singletonList(whisperTopicName)));
  }
}
