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
 * Selects how many broker acknowledgments a producer waits for before it treats a send as complete,
 * forwarded to {@link org.apache.kafka.clients.producer.ProducerConfig#ACKS_CONFIG}.
 */
public enum KafkaAcknowledgment {

  /**
   * The producer waits for no acknowledgment ({@code acks=0}). A send completes as soon as the record
   * has been written to the socket, so a record the broker never stores is lost without a reported error.
   */
  NONE("0"),

  /**
   * The producer waits for the partition leader alone ({@code acks=1}). A send costs one round trip to
   * the leader, and a failure the leader reports reaches the send callback.
   */
  LEADER("1"),

  /**
   * The producer waits for every in-sync replica ({@code acks=all}). A send also waits on replication,
   * and is refused when fewer replicas are in sync than the topic's {@code min.insync.replicas}.
   */
  ALL("all");

  private final String code;

  KafkaAcknowledgment (String code) {

    this.code = code;
  }

  /**
   * Returns the string value written to {@code acks} in producer configuration.
   *
   * @return the Kafka identifier for this acknowledgment level
   */
  public String getCode () {

    return code;
  }
}
