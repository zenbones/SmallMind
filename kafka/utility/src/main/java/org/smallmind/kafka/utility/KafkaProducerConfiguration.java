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
 * Caller-settable tuning for the producers built by
 * {@link KafkaConnector#createProducer(String, KafkaProducerConfiguration)}. Every property has a
 * default, so an instance on which nothing has been set yields the lowest-latency, fire-and-forget
 * producer: no acknowledgment, no linger, no compression. The connector reads the properties each
 * time it creates a producer, and does not keep the instance.
 *
 * <p>The three timing properties are bound together: {@code deliveryTimeoutMilliseconds} must be at
 * least {@code lingerMilliseconds + requestTimeoutMilliseconds}, which the defaults meet exactly, so
 * raising the linger or the request timeout requires raising the delivery timeout with it. The
 * connector rejects a configuration that breaks the rule when it is asked for a producer.
 */
public class KafkaProducerConfiguration {

  private KafkaAcknowledgment acknowledgment = KafkaAcknowledgment.NONE;
  private KafkaCompressionType compressionType = KafkaCompressionType.NONE;
  private long lingerMilliseconds = 0;
  private int batchSizeBytes = 16384;
  private int deliveryTimeoutMilliseconds = 500;
  private int requestTimeoutMilliseconds = 500;

  /**
   * Returns how many broker acknowledgments a send waits for.
   *
   * @return the acknowledgment level, {@link KafkaAcknowledgment#NONE} by default
   */
  public KafkaAcknowledgment getAcknowledgment () {

    return acknowledgment;
  }

  /**
   * Sets how many broker acknowledgments a send waits for ({@code acks}). Anything above
   * {@link KafkaAcknowledgment#NONE} adds a broker round trip to every request and makes broker-side
   * failures visible to the send callback.
   *
   * @param acknowledgment the acknowledgment level
   */
  public void setAcknowledgment (KafkaAcknowledgment acknowledgment) {

    this.acknowledgment = acknowledgment;
  }

  /**
   * Returns the codec record batches are compressed with.
   *
   * @return the compression codec, {@link KafkaCompressionType#NONE} by default
   */
  public KafkaCompressionType getCompressionType () {

    return compressionType;
  }

  /**
   * Sets the codec record batches are compressed with ({@code compression.type}). Compression trades
   * producer processing time for smaller requests, and gains little unless {@code lingerMilliseconds}
   * lets batches fill.
   *
   * @param compressionType the compression codec
   */
  public void setCompressionType (KafkaCompressionType compressionType) {

    this.compressionType = compressionType;
  }

  /**
   * Returns how long the producer holds a record back so that later records can share its batch.
   *
   * @return the linger in milliseconds, {@code 0} by default
   */
  public long getLingerMilliseconds () {

    return lingerMilliseconds;
  }

  /**
   * Sets how long the producer holds a record back so that later records can share its batch
   * ({@code linger.ms}). A linger adds up to that much latency to each record in exchange for fewer,
   * fuller requests. The delivery timeout must be raised with it; see the class description.
   *
   * @param lingerMilliseconds the linger in milliseconds
   */
  public void setLingerMilliseconds (long lingerMilliseconds) {

    this.lingerMilliseconds = lingerMilliseconds;
  }

  /**
   * Returns the largest batch the producer builds for one partition.
   *
   * @return the batch size in bytes, {@code 16384} by default
   */
  public int getBatchSizeBytes () {

    return batchSizeBytes;
  }

  /**
   * Sets the largest batch the producer builds for one partition ({@code batch.size}). A full batch is
   * sent without waiting out the linger, so a larger size only matters when a linger or a backlog lets
   * batches fill.
   *
   * @param batchSizeBytes the batch size in bytes
   */
  public void setBatchSizeBytes (int batchSizeBytes) {

    this.batchSizeBytes = batchSizeBytes;
  }

  /**
   * Returns how long the producer may take to report a record as sent or failed.
   *
   * @return the delivery timeout in milliseconds, {@code 500} by default
   */
  public int getDeliveryTimeoutMilliseconds () {

    return deliveryTimeoutMilliseconds;
  }

  /**
   * Sets how long the producer may take to report a record as sent or failed, counted from the moment
   * the record joins a batch ({@code delivery.timeout.ms}). A record still unsent when it runs out is
   * dropped and reported to the send callback, so a longer timeout delivers late what a shorter one
   * loses. Must be at least {@code lingerMilliseconds + requestTimeoutMilliseconds}.
   *
   * @param deliveryTimeoutMilliseconds the delivery timeout in milliseconds
   */
  public void setDeliveryTimeoutMilliseconds (int deliveryTimeoutMilliseconds) {

    this.deliveryTimeoutMilliseconds = deliveryTimeoutMilliseconds;
  }

  /**
   * Returns how long the producer waits for a broker to answer a request.
   *
   * @return the request timeout in milliseconds, {@code 500} by default
   */
  public int getRequestTimeoutMilliseconds () {

    return requestTimeoutMilliseconds;
  }

  /**
   * Sets how long the producer waits for a broker to answer a request before it gives the connection
   * up ({@code request.timeout.ms}). The delivery timeout must be raised with it; see the class
   * description.
   *
   * @param requestTimeoutMilliseconds the request timeout in milliseconds
   */
  public void setRequestTimeoutMilliseconds (int requestTimeoutMilliseconds) {

    this.requestTimeoutMilliseconds = requestTimeoutMilliseconds;
  }
}
