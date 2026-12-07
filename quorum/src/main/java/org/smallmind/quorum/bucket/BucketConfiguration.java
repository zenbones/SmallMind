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
package org.smallmind.quorum.bucket;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Configures a token bucket tree. The bucket takes a snapshot of these settings
 * during construction.
 *
 * @param <S> the path segment type
 * @param <T> the input type
 */
public final class BucketConfiguration<S, T> {

  private final int maximumChildNodes;
  private final BucketSelector<S, ? super T> selector;
  private final BucketQuantifier<S, ? super T> quantifier;
  private final PolicyFactory<S> factory;
  private PolicyFactory<S> sharedFactory;
  private InventoryFactory<S> inventoryFactory;
  private LongSupplier clock = System::nanoTime;

  /**
   * Creates a configuration with no shared quotas or inventory and the system
   * monotonic clock.
   *
   * @param maximumChildNodes maximum number of non-root nodes, including routing nodes
   * @param selector          resolves the input to a complete bucket key
   * @param quantifier        determines the cost from the key and original input
   * @param factory           configures a target bucket when first selected
   * @throws IllegalArgumentException if the maximum child count is negative
   */
  public BucketConfiguration (int maximumChildNodes, BucketSelector<S, ? super T> selector, BucketQuantifier<S, ? super T> quantifier, PolicyFactory<S> factory) {

    if (maximumChildNodes < 0) {
      throw new IllegalArgumentException("Maximum child nodes must be non-negative");
    }

    this.maximumChildNodes = maximumChildNodes;
    this.selector = Objects.requireNonNull(selector, "selector");
    this.quantifier = Objects.requireNonNull(quantifier, "quantifier");
    this.factory = Objects.requireNonNull(factory, "factory");
  }

  int getMaximumChildNodes () {

    return maximumChildNodes;
  }

  BucketSelector<S, ? super T> getSelector () {

    return selector;
  }

  BucketQuantifier<S, ? super T> getQuantifier () {

    return quantifier;
  }

  PolicyFactory<S> getFactory () {

    return factory;
  }

  PolicyFactory<S> getSharedFactory () {

    return sharedFactory;
  }

  /**
   * Sets the policy factory for shared quotas, including the root quota.
   *
   * @param sharedFactory configures each prefix, or {@code null} to disable shared quotas
   * @return this configuration
   */
  public BucketConfiguration<S, T> setSharedFactory (PolicyFactory<S> sharedFactory) {

    this.sharedFactory = sharedFactory;

    return this;
  }

  InventoryFactory<S> getInventoryFactory () {

    return inventoryFactory;
  }

  /**
   * Sets the factory that creates the inventory owned by each bucket.
   *
   * @param inventoryFactory creates an inventory, or {@code null} to disable tracking
   * @return this configuration
   */
  public BucketConfiguration<S, T> setInventoryFactory (InventoryFactory<S> inventoryFactory) {

    this.inventoryFactory = inventoryFactory;

    return this;
  }

  LongSupplier getClock () {

    return clock;
  }

  /**
   * Sets the clock used to measure elapsed time for token refill.
   *
   * @param clock a thread-safe source of monotonic nanosecond readings
   * @return this configuration
   */
  public BucketConfiguration<S, T> setClock (LongSupplier clock) {

    this.clock = Objects.requireNonNull(clock, "clock");

    return this;
  }
}
