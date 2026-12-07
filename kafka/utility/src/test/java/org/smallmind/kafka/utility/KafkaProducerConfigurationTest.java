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

import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Unit tests for {@link KafkaProducerConfiguration}. Covers the documented default of
 * every property, which is what a caller that sets nothing is given, the fact that
 * those defaults sit exactly on the timing rule (delivery timeout equal to linger plus
 * request timeout), and each setter replacing the value its getter returns. The rule
 * itself is enforced by {@link KafkaConnector#createProducer(String, KafkaProducerConfiguration)}
 * and is covered by {@link KafkaConnectorTest}.
 */
@Test(groups = "unit")
public class KafkaProducerConfigurationTest {

  public void testDefaultAcknowledgmentIsNone () {

    Assert.assertEquals(new KafkaProducerConfiguration().getAcknowledgment(), KafkaAcknowledgment.NONE);
  }

  public void testDefaultCompressionTypeIsNone () {

    Assert.assertEquals(new KafkaProducerConfiguration().getCompressionType(), KafkaCompressionType.NONE);
  }

  public void testDefaultLingerIsZero () {

    Assert.assertEquals(new KafkaProducerConfiguration().getLingerMilliseconds(), 0L);
  }

  public void testDefaultBatchSizeIs16384 () {

    Assert.assertEquals(new KafkaProducerConfiguration().getBatchSizeBytes(), 16384);
  }

  public void testDefaultDeliveryTimeoutIs500 () {

    Assert.assertEquals(new KafkaProducerConfiguration().getDeliveryTimeoutMilliseconds(), 500);
  }

  public void testDefaultRequestTimeoutIs500 () {

    Assert.assertEquals(new KafkaProducerConfiguration().getRequestTimeoutMilliseconds(), 500);
  }

  public void testDefaultDeliveryTimeoutEqualsLingerPlusRequestTimeout () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    Assert.assertEquals(producerConfiguration.getDeliveryTimeoutMilliseconds(), producerConfiguration.getLingerMilliseconds() + producerConfiguration.getRequestTimeoutMilliseconds());
  }

  public void testSetAcknowledgmentReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setAcknowledgment(KafkaAcknowledgment.ALL);

    Assert.assertEquals(producerConfiguration.getAcknowledgment(), KafkaAcknowledgment.ALL);
  }

  public void testSetCompressionTypeReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setCompressionType(KafkaCompressionType.LZ4);

    Assert.assertEquals(producerConfiguration.getCompressionType(), KafkaCompressionType.LZ4);
  }

  public void testSetLingerMillisecondsReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(20);

    Assert.assertEquals(producerConfiguration.getLingerMilliseconds(), 20L);
  }

  public void testSetBatchSizeBytesReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setBatchSizeBytes(65536);

    Assert.assertEquals(producerConfiguration.getBatchSizeBytes(), 65536);
  }

  public void testSetDeliveryTimeoutMillisecondsReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setDeliveryTimeoutMilliseconds(30000);

    Assert.assertEquals(producerConfiguration.getDeliveryTimeoutMilliseconds(), 30000);
  }

  public void testSetRequestTimeoutMillisecondsReplacesTheDefault () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setRequestTimeoutMilliseconds(2000);

    Assert.assertEquals(producerConfiguration.getRequestTimeoutMilliseconds(), 2000);
  }

  public void testSettingOnePropertyLeavesTheOthersAtTheirDefaults () {

    KafkaProducerConfiguration producerConfiguration = new KafkaProducerConfiguration();

    producerConfiguration.setLingerMilliseconds(20);

    Assert.assertEquals(producerConfiguration.getAcknowledgment(), KafkaAcknowledgment.NONE);
    Assert.assertEquals(producerConfiguration.getCompressionType(), KafkaCompressionType.NONE);
    Assert.assertEquals(producerConfiguration.getBatchSizeBytes(), 16384);
    Assert.assertEquals(producerConfiguration.getDeliveryTimeoutMilliseconds(), 500);
    Assert.assertEquals(producerConfiguration.getRequestTimeoutMilliseconds(), 500);
  }
}
