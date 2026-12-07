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
 * Selects the codec a producer compresses its record batches with, forwarded to
 * {@link org.apache.kafka.clients.producer.ProducerConfig#COMPRESSION_TYPE_CONFIG}.
 * Compression is applied to whole batches, so it gains little until batches hold more than a record or two.
 */
public enum KafkaCompressionType {

  /**
   * Batches are sent uncompressed ({@code compression.type=none}).
   */
  NONE("none"),

  /**
   * Batches are compressed with gzip ({@code compression.type=gzip}).
   */
  GZIP("gzip"),

  /**
   * Batches are compressed with snappy ({@code compression.type=snappy}).
   */
  SNAPPY("snappy"),

  /**
   * Batches are compressed with lz4 ({@code compression.type=lz4}).
   */
  LZ4("lz4"),

  /**
   * Batches are compressed with zstd ({@code compression.type=zstd}).
   */
  ZSTD("zstd");

  private final String code;

  KafkaCompressionType (String code) {

    this.code = code;
  }

  /**
   * Returns the string value written to {@code compression.type} in producer configuration.
   *
   * @return the Kafka identifier for this codec
   */
  public String getCode () {

    return code;
  }
}
