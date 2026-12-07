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
package org.smallmind.kafka.utility;

import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.LongDeserializer;
import org.apache.kafka.common.serialization.LongSerializer;
import org.mockito.MockedConstruction;
import org.mockito.Mockito;
import org.smallmind.nutsnbolts.lang.FormattedIllegalArgumentException;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Unit tests for the properties {@link KafkaConnector} hands to {@code kafka-clients}. The
 * construction of {@link KafkaProducer} and {@link KafkaConsumer} is mocked, so no client is
 * built and no broker is needed, and each test compares the whole set of properties the
 * connector passed to the constructor with the set it is expected to pass.
 */
@Test(groups = "unit")
public class KafkaConnectorPropertiesTest {

  private static final String BOOTSTRAP_SERVERS = "kafka-1.internal:9094";
  private static final String CLIENT_ID = "test-client";
  private static final String GROUP_ID = "test-group";
  private static final String INSTANCE_ID = "test-instance";
  private static final String TOPIC = "test-topic";

  private KafkaConnector connector () {

    return new KafkaConnector(new KafkaServer("kafka-1.internal", 9094));
  }

  private Properties producerProperties (KafkaProducerConfiguration producerConfiguration) {

    AtomicReference<Properties> propertiesReference = new AtomicReference<>();

    try (MockedConstruction<KafkaProducer> mockedProducer = Mockito.mockConstruction(KafkaProducer.class, (mock, context) -> propertiesReference.set((Properties)context.arguments().get(0)))) {
      connector().createProducer(CLIENT_ID, producerConfiguration);
    }

    return propertiesReference.get();
  }

  private Properties consumerProperties (KafkaConsumerConfiguration consumerConfiguration) {

    AtomicReference<Properties> propertiesReference = new AtomicReference<>();

    try (MockedConstruction<KafkaConsumer> mockedConsumer = Mockito.mockConstruction(KafkaConsumer.class, (mock, context) -> propertiesReference.set((Properties)context.arguments().get(0)))) {
      connector().createConsumer(consumerConfiguration, INSTANCE_ID, CLIENT_ID, GROUP_ID, TOPIC);
    }

    return propertiesReference.get();
  }

  private Properties expectedProducerProperties () {

    Properties props = new Properties();

    props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP_SERVERS);
    props.put(ProducerConfig.CLIENT_ID_CONFIG, CLIENT_ID);
    props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, LongSerializer.class.getName());
    props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
    props.put(ProducerConfig.ACKS_CONFIG, "0");
    props.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "none");
    props.put(ProducerConfig.RETRIES_CONFIG, 0);
    props.put(ProducerConfig.RETRY_BACKOFF_MS_CONFIG, 100);
    props.put(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 5);
    props.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 500);
    props.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 500);
    props.put(ProducerConfig.LINGER_MS_CONFIG, 0L);
    props.put(ProducerConfig.MAX_REQUEST_SIZE_CONFIG, 1024 * 1024);
    props.put(ProducerConfig.BATCH_SIZE_CONFIG, 16384);
    props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000);
    props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, false);

    return props;
  }

  private Properties expectedConsumerProperties () {

    Properties props = new Properties();

    props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP_SERVERS);
    props.put(ConsumerConfig.CLIENT_ID_CONFIG, CLIENT_ID);
    props.put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID);
    props.put(ConsumerConfig.GROUP_PROTOCOL_CONFIG, "classic");
    props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, LongDeserializer.class);
    props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
    props.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, 3000);
    props.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, 45000);
    props.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, 300000);
    props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 500);
    props.put(ConsumerConfig.FETCH_MIN_BYTES_CONFIG, 1);
    props.put(ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG, 500);
    props.put(ConsumerConfig.FETCH_MAX_BYTES_CONFIG, 50 * 1024 * 1024);
    props.put(ConsumerConfig.MAX_PARTITION_FETCH_BYTES_CONFIG, 1024 * 1024);
    props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
    props.put(ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, 500);
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");

    return props;
  }

  public void testUntouchedProducerConfigurationYieldsTheFireAndForgetProperties () {

    Assert.assertEquals(producerProperties(new KafkaProducerConfiguration()), expectedProducerProperties());
  }

  public void testCreateProducerWithoutConfigurationYieldsTheSameProperties () {

    AtomicReference<Properties> propertiesReference = new AtomicReference<>();

    try (MockedConstruction<KafkaProducer> mockedProducer = Mockito.mockConstruction(KafkaProducer.class, (mock, context) -> propertiesReference.set((Properties)context.arguments().get(0)))) {
      connector().createProducer(CLIENT_ID);
    }

    Assert.assertEquals(propertiesReference.get(), expectedProducerProperties());
  }

  public void testEveryProducerConfigurationPropertyReachesTheClient () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();
    Properties expectedProperties = expectedProducerProperties();

    producerConfiguration.setAcknowledgment(KafkaAcknowledgment.ALL);
    producerConfiguration.setCompressionType(KafkaCompressionType.LZ4);
    producerConfiguration.setLingerMilliseconds(20);
    producerConfiguration.setBatchSizeBytes(65536);
    producerConfiguration.setRequestTimeoutMilliseconds(2000);
    producerConfiguration.setDeliveryTimeoutMilliseconds(2020);

    expectedProperties.put(ProducerConfig.ACKS_CONFIG, "all");
    expectedProperties.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "lz4");
    expectedProperties.put(ProducerConfig.LINGER_MS_CONFIG, 20L);
    expectedProperties.put(ProducerConfig.BATCH_SIZE_CONFIG, 65536);
    expectedProperties.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 2000);
    expectedProperties.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 2020);

    Assert.assertEquals(producerProperties(producerConfiguration), expectedProperties);
  }

  public void testUntouchedConsumerConfigurationYieldsADynamicClassicMember () {

    Assert.assertEquals(consumerProperties(new KafkaConsumerConfiguration()), expectedConsumerProperties());
  }

  public void testCreateConsumerWithoutConfigurationYieldsTheSamePropertiesAndSubscribes () {

    AtomicReference<Properties> propertiesReference = new AtomicReference<>();

    try (MockedConstruction<KafkaConsumer> mockedConsumer = Mockito.mockConstruction(KafkaConsumer.class, (mock, context) -> propertiesReference.set((Properties)context.arguments().get(0)))) {
      connector().createConsumer(INSTANCE_ID, CLIENT_ID, GROUP_ID, TOPIC);

      Mockito.verify(mockedConsumer.constructed().get(0)).subscribe(List.of(TOPIC));
    }

    Assert.assertEquals(propertiesReference.get(), expectedConsumerProperties());
  }

  public void testEveryConsumerConfigurationPropertyReachesTheClient () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();
    Properties expectedProperties = expectedConsumerProperties();

    consumerConfiguration.setGroupProtocol(KafkaGroupProtocol.CONSUMER);
    consumerConfiguration.setDynamic(false);
    consumerConfiguration.setMaxPollRecords(50);
    consumerConfiguration.setFetchMinBytes(1024);
    consumerConfiguration.setFetchMaxWaitMilliseconds(250);

    // The consumer protocol leaves the heartbeat and the session timeout to the broker, and a static member names its instance
    expectedProperties.put(ConsumerConfig.GROUP_PROTOCOL_CONFIG, "consumer");
    expectedProperties.remove(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG);
    expectedProperties.remove(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG);
    expectedProperties.put(ConsumerConfig.GROUP_INSTANCE_ID_CONFIG, INSTANCE_ID);
    expectedProperties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 50);
    expectedProperties.put(ConsumerConfig.FETCH_MIN_BYTES_CONFIG, 1024);
    expectedProperties.put(ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG, 250);

    Assert.assertEquals(consumerProperties(consumerConfiguration), expectedProperties);
  }

  // The client treats a linger beyond the largest int as the largest int, so no delivery timeout short of that can cover it
  public void testCreateProducerRejectsALingerBeyondTheLargestIntUnderAShortDeliveryTimeout () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(Long.MAX_VALUE);

    try (MockedConstruction<KafkaProducer> mockedProducer = Mockito.mockConstruction(KafkaProducer.class)) {
      Assert.assertThrows(FormattedIllegalArgumentException.class, () -> connector().createProducer(CLIENT_ID, producerConfiguration));
      Assert.assertEquals(mockedProducer.constructed().size(), 0, "no producer is to be constructed from a rejected configuration");
    }
  }

  public void testCreateProducerAcceptsALingerBeyondTheLargestIntUnderTheLargestDeliveryTimeout () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(3_000_000_000L);
    producerConfiguration.setDeliveryTimeoutMilliseconds(Integer.MAX_VALUE);

    try (MockedConstruction<KafkaProducer> mockedProducer = Mockito.mockConstruction(KafkaProducer.class)) {
      connector().createProducer(CLIENT_ID, producerConfiguration);

      Assert.assertEquals(mockedProducer.constructed().size(), 1);
    }
  }
}
