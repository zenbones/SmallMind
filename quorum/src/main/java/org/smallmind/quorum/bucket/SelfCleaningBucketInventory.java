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

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.LongSupplier;
import org.smallmind.nutsnbolts.time.Stint;
import org.smallmind.quorum.bucket.TokenBucket.Node;
import org.smallmind.quorum.bucket.TokenBucket.RemovalOutcome;
import org.smallmind.scribe.pen.LoggerManager;

/**
 * Expires idle token bucket nodes with one scheduled daemon thread per inventory.
 * Close the bucket when it owns this inventory. A caller constructing the inventory
 * directly owns it and closes it when tracking is no longer needed.
 *
 * @param <S> the tree's path segment type
 */
public final class SelfCleaningBucketInventory<S> implements BucketInventory<S> {

  private final ScheduledExecutorService executor;
  private final TokenBucket<S, ?> bucket;
  private final IdentityHashMap<Node<S>, TimestampedNode<S>> registrations = new IdentityHashMap<>();
  private final LinkedHashSet<TimestampedNode<S>> idleOrder = new LinkedHashSet<>();
  private final LongSupplier clock;
  private final long idleLifetimeNanos;
  private boolean closed;

  /**
   * Starts the cleanup worker for the supplied token bucket.
   *
   * @param bucket        the token bucket whose nodes are tracked
   * @param idleLifetime  time since creation or last recorded use before a node can expire
   * @param pulseInterval positive delay before the first check and between subsequent checks
   * @throws IllegalArgumentException if the idle lifetime cannot be represented as a positive
   *                                  number of nanoseconds or the pulse interval is not positive
   */
  public SelfCleaningBucketInventory (TokenBucket<S, ?> bucket, Stint idleLifetime, Stint pulseInterval) {

    this(bucket, idleLifetime, pulseInterval, System::nanoTime);
  }

  SelfCleaningBucketInventory (TokenBucket<S, ?> bucket, Stint idleLifetime, Stint pulseInterval, LongSupplier clock) {

    if ((idleLifetimeNanos = idleLifetime.toNanoseconds()) <= 0) {
      throw new IllegalArgumentException("The idle lifetime must be at least 1 nanosecond");
    }
    if (pulseInterval.time() <= 0) {
      throw new IllegalArgumentException("The pulse interval must be positive");
    }

    this.bucket = Objects.requireNonNull(bucket, "bucket");
    this.clock = Objects.requireNonNull(clock, "clock");

    executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("quorum-token-bucket-inventory").daemon(true).inheritInheritableThreadLocals(false).factory());
    executor.scheduleWithFixedDelay(this::expireIdleNodes, pulseInterval.time(), pulseInterval.time(), pulseInterval.timeUnit());
  }

  /**
   * Starts tracking a node by object identity. Repeating creation for an already tracked
   * node has no effect.
   *
   * @param node the node to track
   * @throws IllegalStateException if this inventory is closed
   */
  @Override
  public void created (Node<S> node) {

    Objects.requireNonNull(node, "node");

    synchronized (registrations) {
      if (closed) {
        throw new IllegalStateException("Token bucket inventory is closed");
      }

      if (!registrations.containsKey(node)) {
        TimestampedNode<S> tracked = new TimestampedNode<>(node, clock.getAsLong());

        registrations.put(node, tracked);
        idleOrder.addLast(tracked);
      }
    }
  }

  /**
   * Refreshes the idle lifetime of the node. An update for an untracked node is ignored.
   *
   * @param node the node used
   */
  @Override
  public void updated (Node<S> node) {

    Objects.requireNonNull(node, "node");

    synchronized (registrations) {
      TimestampedNode<S> tracked = registrations.get(node);

      if (tracked != null) {
        tracked.lastUsedNanos = clock.getAsLong();
        idleOrder.addLast(tracked);
      }
    }
  }

  /**
   * Stops tracking a node the owner is explicitly detaching.
   *
   * @param node the node being detached
   * @return whether the node was tracked
   */
  public boolean remove (Node<S> node) {

    Objects.requireNonNull(node, "node");

    synchronized (registrations) {
      TimestampedNode<S> tracked = registrations.remove(node);

      return (tracked != null) && idleOrder.remove(tracked);
    }
  }

  /**
   * Stops tracking a node removed by the bucket.
   *
   * @param node the node to stop tracking
   */
  @Override
  public void removed (Node<S> node) {

    remove(node);
  }

  /**
   * Stops tracking all registrations and shuts down the cleanup worker.
   * Waits for a removal holding the inventory lock. Repeated calls have no effect.
   */
  @Override
  public void close () {

    synchronized (registrations) {
      if (!closed) {
        closed = true;
        registrations.clear();
        idleOrder.clear();
        executor.shutdown();
      }
    }
  }

  void expireIdleNodes () {

    for (TimestampedNode<S> tracked : findIdleNodes()) {
      try {
        removeIfStillIdle(tracked);
      } catch (RuntimeException exception) {
        LoggerManager.getLogger(SelfCleaningBucketInventory.class).error(exception);
      }
    }
  }

  private List<TimestampedNode<S>> findIdleNodes () {

    synchronized (registrations) {
      List<TimestampedNode<S>> idleNodes = new ArrayList<>();
      long now = clock.getAsLong();

      // Creation and use move registrations to the end under the same lock that samples time.
      for (TimestampedNode<S> tracked : idleOrder) {
        if (!isIdle(tracked, now)) {
          break;
        }
        idleNodes.add(tracked);
      }

      return idleNodes;
    }
  }

  private boolean isIdle (TimestampedNode<S> tracked, long now) {

    return (now - tracked.lastUsedNanos) >= idleLifetimeNanos;
  }

  private void removeIfStillIdle (TimestampedNode<S> tracked) {

    synchronized (bucket.treeLock()) {
      synchronized (registrations) {
        if ((registrations.get(tracked.node) == tracked) && isIdle(tracked, clock.getAsLong()) && (bucket.removeNodeIfFull(tracked.node) != RemovalOutcome.RETAINED)) {
          registrations.remove(tracked.node);
          idleOrder.remove(tracked);
        }
      }
    }
  }

  private static final class TimestampedNode<S> {

    private final Node<S> node;
    private long lastUsedNanos;

    private TimestampedNode (Node<S> node, long lastUsedNanos) {

      this.node = node;
      this.lastUsedNanos = lastUsedNanos;
    }
  }
}
