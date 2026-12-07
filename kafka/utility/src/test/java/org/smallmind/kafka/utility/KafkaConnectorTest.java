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

import java.time.Duration;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.ConfigException;
import org.smallmind.nutsnbolts.lang.FormattedIllegalArgumentException;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Unit tests for {@link KafkaConnector}. Covers the constructor's bootstrap-string
 * assembly contract — input ordering, duplicate handling, and the empty-broker
 * edge case both documented in the module guide — and the parts of
 * {@code createProducer} and {@code createConsumer} that can be observed without
 * a broker: the rule that the delivery timeout is at least the linger plus the
 * request timeout, the treatment of a {@code null} configuration, and the hand-off
 * of the configured values to {@code kafka-clients}.
 *
 * <p>No test here is handed a working client. Tests of what the connector accepts
 * use a connector built from zero brokers, whose empty bootstrap list
 * {@code kafka-clients} refuses with a {@link ConfigException} while it parses the
 * properties and before it starts a thread; reaching that refusal shows the
 * connector's own checks passed. Tests of the hand-off set one value outside the
 * range {@code kafka-clients} allows and expect its {@link ConfigException} to name
 * the Kafka property, which is also raised while the properties are parsed. The
 * acknowledgment level, the compression codec, the delivery timeout and the group
 * protocol have no out-of-range value to observe this way; the whole set of properties
 * the connector hands over is compared in {@link KafkaConnectorPropertiesTest}. The
 * clients themselves, and the cluster-reachability surfaces ({@code check},
 * {@code invokeAdminClient}), require a broker and belong to the integration suite.
 */
@Test(groups = "unit")
public class KafkaConnectorTest {

  public void testBootstrapStringFromSingleBroker () {

    KafkaConnector connector = new KafkaConnector(new KafkaServer("kafka-1.internal", 9094));

    Assert.assertEquals(connector.getBoostrapServers(), "kafka-1.internal:9094");
  }

  public void testBootstrapStringConcatenatesMultipleBrokersInOrder () {

    KafkaConnector connector = new KafkaConnector(
      new KafkaServer("kafka-1.internal", 9094),
      new KafkaServer("kafka-2.internal", 9095),
      new KafkaServer("kafka-3.internal", 9096));

    Assert.assertEquals(connector.getBoostrapServers(), "kafka-1.internal:9094,kafka-2.internal:9095,kafka-3.internal:9096");
  }

  public void testBootstrapStringFromZeroBrokersIsEmpty () {

    Assert.assertEquals(new KafkaConnector().getBoostrapServers(), "");
  }

  public void testBootstrapStringPreservesDuplicateBrokers () {

    KafkaServer same = new KafkaServer("kafka-1.internal", 9094);
    KafkaConnector connector = new KafkaConnector(same, same);

    Assert.assertEquals(connector.getBoostrapServers(), "kafka-1.internal:9094,kafka-1.internal:9094");
  }

  @Test(expectedExceptions = FormattedIllegalArgumentException.class)
  public void testCreateProducerRejectsLingerRaisedAlone () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(1);

    new KafkaConnector().createProducer("timing-check", producerConfiguration);
  }

  @Test(expectedExceptions = FormattedIllegalArgumentException.class)
  public void testCreateProducerRejectsRequestTimeoutRaisedAlone () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setRequestTimeoutMilliseconds(501);

    new KafkaConnector().createProducer("timing-check", producerConfiguration);
  }

  @Test(expectedExceptions = FormattedIllegalArgumentException.class)
  public void testCreateProducerRejectsDeliveryTimeoutLoweredAlone () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setDeliveryTimeoutMilliseconds(499);

    new KafkaConnector().createProducer("timing-check", producerConfiguration);
  }

  public void testCreateProducerTimingRejectionNamesTheThreeValues () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(20);
    producerConfiguration.setRequestTimeoutMilliseconds(1000);
    producerConfiguration.setDeliveryTimeoutMilliseconds(1019);

    try {
      new KafkaConnector().createProducer("timing-check", producerConfiguration);
      Assert.fail("A delivery timeout below the linger plus the request timeout must be rejected");
    } catch (FormattedIllegalArgumentException formattedIllegalArgumentException) {
      Assert.assertEquals(formattedIllegalArgumentException.getMessage(), "The delivery timeout(1019 ms) must be at least the linger(20 ms) plus the request timeout(1000 ms)");
    }
  }

  public void testCreateProducerAcceptsDeliveryTimeoutEqualToLingerPlusRequestTimeout () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(20);
    producerConfiguration.setRequestTimeoutMilliseconds(1000);
    producerConfiguration.setDeliveryTimeoutMilliseconds(1020);

    assertProducerConfigurationAccepted(producerConfiguration);
  }

  public void testCreateProducerAcceptsDeliveryTimeoutAboveLingerPlusRequestTimeout () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(20);
    producerConfiguration.setRequestTimeoutMilliseconds(1000);
    producerConfiguration.setDeliveryTimeoutMilliseconds(30000);

    assertProducerConfigurationAccepted(producerConfiguration);
  }

  public void testCreateProducerAcceptsUntouchedConfigurationOnTheBoundary () {

    assertProducerConfigurationAccepted(new KafkaProducerConfiguration());
  }

  public void testCreateProducerTreatsNullConfigurationAsUntouched () {

    assertProducerConfigurationAccepted(null);
  }

  public void testCreateProducerWithoutConfigurationPassesTheTimingRule () {

    try {
      new KafkaConnector().createProducer("timing-check").close(Duration.ZERO);
      Assert.fail("A connector with no brokers must not hand back a producer");
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG), configException.getMessage());
    }
  }

  public void testCreateProducerHandsLingerToTheClient () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    // Below zero the linger still satisfies the timing rule of the connector, leaving kafka-clients to refuse it
    producerConfiguration.setLingerMilliseconds(-1);

    assertProducerPropertyRefusedByClient(producerConfiguration, ProducerConfig.LINGER_MS_CONFIG);
  }

  public void testCreateProducerHandsRequestTimeoutToTheClient () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    // Below zero the request timeout still satisfies the timing rule of the connector, leaving kafka-clients to refuse it
    producerConfiguration.setRequestTimeoutMilliseconds(-1);

    assertProducerPropertyRefusedByClient(producerConfiguration, ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG);
  }

  public void testCreateProducerHandsBatchSizeToTheClient () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setBatchSizeBytes(-1);

    assertProducerPropertyRefusedByClient(producerConfiguration, ProducerConfig.BATCH_SIZE_CONFIG);
  }

  public void testCreateConsumerWithoutConfigurationToleratesNullInstanceId () {

    String instanceId = null;

    try {
      new KafkaConnector().createConsumer(instanceId, "consumer-check", "consumer-check-group").close();
      Assert.fail("A connector with no brokers must not hand back a consumer");
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG), configException.getMessage());
    }
  }

  public void testCreateConsumerTreatsNullConfigurationAsUntouched () {

    KafkaConsumerConfiguration consumerConfiguration = null;
    String instanceId = null;

    // A null configuration yields a dynamic member, for which the instance id may itself be null
    try {
      new KafkaConnector().createConsumer(consumerConfiguration, instanceId, "consumer-check", "consumer-check-group").close();
      Assert.fail("A connector with no brokers must not hand back a consumer");
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG), configException.getMessage());
    }
  }

  public void testCreateConsumerHandsInstanceIdToTheClientForStaticMember () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setDynamic(false);

    // kafka-clients refuses an empty group.instance.id, which only a static member is given
    assertConsumerPropertyRefusedByClient(consumerConfiguration, "", ConsumerConfig.GROUP_INSTANCE_ID_CONFIG);
  }

  public void testCreateConsumerHandsMaxPollRecordsToTheClient () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setMaxPollRecords(0);

    assertConsumerPropertyRefusedByClient(consumerConfiguration, "property-check-instance", ConsumerConfig.MAX_POLL_RECORDS_CONFIG);
  }

  public void testCreateConsumerHandsFetchMinBytesToTheClient () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setFetchMinBytes(-1);

    assertConsumerPropertyRefusedByClient(consumerConfiguration, "property-check-instance", ConsumerConfig.FETCH_MIN_BYTES_CONFIG);
  }

  public void testCreateConsumerHandsFetchMaxWaitToTheClient () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setFetchMaxWaitMilliseconds(-1);

    assertConsumerPropertyRefusedByClient(consumerConfiguration, "property-check-instance", ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG);
  }

  private void assertProducerConfigurationAccepted (KafkaProducerConfiguration producerConfiguration) {

    try {
      new KafkaConnector().createProducer("timing-check", producerConfiguration).close(Duration.ZERO);
      Assert.fail("A connector with no brokers must not hand back a producer");
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG), configException.getMessage());
    }
  }

  private void assertProducerPropertyRefusedByClient (KafkaProducerConfiguration producerConfiguration, String kafkaProperty) {

    try {
      // Should the value not reach kafka-clients a producer is built, and its sender thread must not outlive the test
      unreachableConnector().createProducer("property-check", producerConfiguration).close(Duration.ZERO);
      Assert.fail("The out-of-range value did not reach kafka-clients as " + kafkaProperty);
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(kafkaProperty), configException.getMessage());
    }
  }

  private void assertConsumerPropertyRefusedByClient (KafkaConsumerConfiguration consumerConfiguration, String instanceId, String kafkaProperty) {

    try {
      unreachableConnector().createConsumer(consumerConfiguration, instanceId, "property-check", "property-check-group").close();
      Assert.fail("The out-of-range value did not reach kafka-clients as " + kafkaProperty);
    } catch (ConfigException configException) {
      Assert.assertTrue(configException.getMessage().contains(kafkaProperty), configException.getMessage());
    }
  }

  // A literal address needs no name resolution, and nothing connects to it while the properties are parsed
  private KafkaConnector unreachableConnector () {

    return new KafkaConnector(new KafkaServer("127.0.0.1", 1));
  }
}
