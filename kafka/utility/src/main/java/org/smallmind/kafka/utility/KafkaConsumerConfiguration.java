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

/**
 * Caller-settable choices for the consumers built by
 * {@link KafkaConnector#createConsumer(KafkaConsumerConfiguration, String, String, String, String...)}.
 * Every property has a default, so an instance on which nothing has been set yields a dynamic member
 * of a classic-protocol group that is handed records as soon as the broker has any. The connector
 * reads the properties each time it creates a consumer, and does not keep the instance.
 */
public class KafkaConsumerConfiguration {

  private KafkaGroupProtocol groupProtocol = KafkaGroupProtocol.CLASSIC;
  private boolean dynamic = true;
  private int maxPollRecords = 500;
  private int fetchMinBytes = 1;
  private int fetchMaxWaitMilliseconds = 500;

  /**
   * Returns the consumer group protocol.
   *
   * @return the group protocol, {@link KafkaGroupProtocol#CLASSIC} by default
   */
  public KafkaGroupProtocol getGroupProtocol () {

    return groupProtocol;
  }

  /**
   * Sets the consumer group protocol ({@code group.protocol}), which must be one the brokers support.
   *
   * @param groupProtocol the group protocol
   */
  public void setGroupProtocol (KafkaGroupProtocol groupProtocol) {

    this.groupProtocol = groupProtocol;
  }

  /**
   * Returns whether the consumer joins its group as a dynamic member.
   *
   * @return {@code true}, the default, for a dynamic member; {@code false} for a static member
   */
  public boolean isDynamic () {

    return dynamic;
  }

  /**
   * Sets whether the consumer joins its group as a dynamic member. A dynamic member is given a fresh
   * member id on every join and leaves the group as soon as it is closed, so its partitions are
   * reassigned at once. A static member joins under the instance id handed to the connector
   * ({@code group.instance.id}), and its assignment is held for the session timeout after it goes away.
   *
   * @param dynamic {@code true} for a dynamic member, {@code false} for a static member
   */
  public void setDynamic (boolean dynamic) {

    this.dynamic = dynamic;
  }

  /**
   * Returns the most records a single poll returns.
   *
   * @return the record limit, {@code 500} by default
   */
  public int getMaxPollRecords () {

    return maxPollRecords;
  }

  /**
   * Sets the most records a single poll returns ({@code max.poll.records}). A smaller limit bounds how
   * much work a caller takes on before it next polls or can notice a request to stop.
   *
   * @param maxPollRecords the record limit
   */
  public void setMaxPollRecords (int maxPollRecords) {

    this.maxPollRecords = maxPollRecords;
  }

  /**
   * Returns how much data the broker gathers before it answers a fetch.
   *
   * @return the minimum fetch size in bytes, {@code 1} by default
   */
  public int getFetchMinBytes () {

    return fetchMinBytes;
  }

  /**
   * Sets how much data the broker gathers before it answers a fetch ({@code fetch.min.bytes}). At
   * {@code 1} the broker answers as soon as any record is available. A larger value means fewer
   * fetches, at the cost of holding records back for up to {@code fetchMaxWaitMilliseconds} when
   * traffic is light.
   *
   * @param fetchMinBytes the minimum fetch size in bytes
   */
  public void setFetchMinBytes (int fetchMinBytes) {

    this.fetchMinBytes = fetchMinBytes;
  }

  /**
   * Returns the longest the broker holds a fetch that has not gathered {@code fetchMinBytes}.
   *
   * @return the fetch wait in milliseconds, {@code 500} by default
   */
  public int getFetchMaxWaitMilliseconds () {

    return fetchMaxWaitMilliseconds;
  }

  /**
   * Sets the longest the broker holds a fetch that has not gathered {@code fetchMinBytes}
   * ({@code fetch.max.wait.ms}). With {@code fetchMinBytes} at {@code 1} it only decides how often an
   * idle consumer asks again; with a larger {@code fetchMinBytes} it is the most a record can be held back.
   *
   * @param fetchMaxWaitMilliseconds the fetch wait in milliseconds
   */
  public void setFetchMaxWaitMilliseconds (int fetchMaxWaitMilliseconds) {

    this.fetchMaxWaitMilliseconds = fetchMaxWaitMilliseconds;
  }
}
