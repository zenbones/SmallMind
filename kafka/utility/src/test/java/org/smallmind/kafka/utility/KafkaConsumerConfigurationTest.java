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
 * Unit tests for {@link KafkaConsumerConfiguration}. Covers the documented default of
 * every property, which is what a caller that sets nothing is given (a dynamic member of
 * a classic-protocol group), and each setter replacing the value its getter returns.
 */
@Test(groups = "unit")
public class KafkaConsumerConfigurationTest {

  public void testDefaultGroupProtocolIsClassic () {

    Assert.assertEquals(new KafkaConsumerConfiguration().getGroupProtocol(), KafkaGroupProtocol.CLASSIC);
  }

  public void testDefaultMembershipIsDynamic () {

    Assert.assertTrue(new KafkaConsumerConfiguration().isDynamic());
  }

  public void testDefaultMaxPollRecordsIs500 () {

    Assert.assertEquals(new KafkaConsumerConfiguration().getMaxPollRecords(), 500);
  }

  public void testDefaultFetchMinBytesIs1 () {

    Assert.assertEquals(new KafkaConsumerConfiguration().getFetchMinBytes(), 1);
  }

  public void testDefaultFetchMaxWaitIs500 () {

    Assert.assertEquals(new KafkaConsumerConfiguration().getFetchMaxWaitMilliseconds(), 500);
  }

  public void testSetGroupProtocolReplacesTheDefault () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setGroupProtocol(KafkaGroupProtocol.CONSUMER);

    Assert.assertEquals(consumerConfiguration.getGroupProtocol(), KafkaGroupProtocol.CONSUMER);
  }

  public void testSetDynamicReplacesTheDefault () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setDynamic(false);

    Assert.assertFalse(consumerConfiguration.isDynamic());
  }

  public void testSetMaxPollRecordsReplacesTheDefault () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setMaxPollRecords(100);

    Assert.assertEquals(consumerConfiguration.getMaxPollRecords(), 100);
  }

  public void testSetFetchMinBytesReplacesTheDefault () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setFetchMinBytes(4096);

    Assert.assertEquals(consumerConfiguration.getFetchMinBytes(), 4096);
  }

  public void testSetFetchMaxWaitMillisecondsReplacesTheDefault () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setFetchMaxWaitMilliseconds(50);

    Assert.assertEquals(consumerConfiguration.getFetchMaxWaitMilliseconds(), 50);
  }

  public void testSettingOnePropertyLeavesTheOthersAtTheirDefaults () {

    KafkaConsumerConfiguration consumerConfiguration = new KafkaConsumerConfiguration();

    consumerConfiguration.setMaxPollRecords(100);

    Assert.assertEquals(consumerConfiguration.getGroupProtocol(), KafkaGroupProtocol.CLASSIC);
    Assert.assertTrue(consumerConfiguration.isDynamic());
    Assert.assertEquals(consumerConfiguration.getFetchMinBytes(), 1);
    Assert.assertEquals(consumerConfiguration.getFetchMaxWaitMilliseconds(), 500);
  }
}
