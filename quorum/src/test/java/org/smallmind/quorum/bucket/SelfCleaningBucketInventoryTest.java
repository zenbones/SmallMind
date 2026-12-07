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
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.smallmind.nutsnbolts.time.Stint;
import org.smallmind.quorum.bucket.TokenBucket.Node;
import org.smallmind.quorum.bucket.TokenBucket.RemovalOutcome;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class SelfCleaningBucketInventoryTest {

  private static final Stint IDLE_LIFETIME = Stint.of(10, TimeUnit.NANOSECONDS);
  private static final Stint PULSE_INTERVAL = Stint.of(1, TimeUnit.DAYS);

  public void testConfiguredInventoryTracksAdmissionsAndClosesWithBucket () {

    AtomicLong clock = new AtomicLong();
    AtomicReference<SelfCleaningBucketInventory<String>> created = new AtomicReference<>();
    InherentBucketKey<String> key = InherentBucketKey.of("tenant", "client");
    InherentBucketKey<String> parent = InherentBucketKey.of("tenant");
    BucketConfiguration<String, String> configuration = new BucketConfiguration<String, String>(2,
      input -> InherentBucketKey.of("tenant", input), (_, _) -> 1, _ -> UnlimitedBucketPolicy.instance())
                                                          .setInventoryFactory(bucket -> {
                                                            SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, clock::get);
                                                            created.set(inventory);

                                                            return inventory;
                                                          });

    try (TokenBucket<String, String> bucket = new TokenBucket<>(configuration)) {
      Assert.assertTrue(bucket.allowed("client"));
      SelfCleaningBucketInventory<String> inventory = created.get();
      Node<String> first = bucket.findNode(key);

      clock.set(9);
      Assert.assertTrue(bucket.allowed("client"));
      clock.set(10);
      inventory.expireIdleNodes();
      Assert.assertSame(bucket.findNode(key), first);

      clock.set(19);
      inventory.expireIdleNodes();
      Assert.assertNull(bucket.findNode(key));
      inventory.expireIdleNodes();
      Assert.assertNull(bucket.findNode(parent));

      bucket.close();
      Assert.expectThrows(IllegalStateException.class, () -> inventory.created(first));
      Assert.assertTrue(bucket.allowed("another"));
    }
  }

  public void testUseResetsIdleLifetimeAcrossClockWrap () {

    AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 4);
    TokenBucket<String, String> bucket = unlimitedBucket();
    InherentBucketKey<String> active = InherentBucketKey.of("active");
    InherentBucketKey<String> older = InherentBucketKey.of("older");
    Node<String> activeNode = createNode(bucket, active);
    Node<String> olderNode = createNode(bucket, older);

    try (SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, clock::get)) {
      inventory.created(activeNode);
      clock.addAndGet(8);
      inventory.created(olderNode);
      clock.incrementAndGet();
      inventory.updated(activeNode);

      clock.addAndGet(9);
      inventory.expireIdleNodes();
      Assert.assertNull(bucket.findNode(older));
      Assert.assertSame(bucket.findNode(active), activeNode);

      clock.incrementAndGet();
      inventory.expireIdleNodes();
      Assert.assertNull(bucket.findNode(active));
      Assert.assertFalse(inventory.remove(activeNode));
      Assert.assertTrue(bucket.allowed("replacement"));
    }
  }

  public void testFailedCreationNotificationRollsBackThePath () {

    List<Node<String>> tracked = new ArrayList<>();
    AtomicBoolean fail = new AtomicBoolean(true);
    InherentBucketKey<String> key = InherentBucketKey.of("tenant", "client");
    BucketConfiguration<String, String> configuration = new BucketConfiguration<String, String>(2,
      _ -> key, (_, _) -> 1, _ -> UnlimitedBucketPolicy.instance())
                                                          .setInventoryFactory(_ -> new BucketInventory<String>() {

                                                            @Override
                                                            public void created (Node<String> node) {

                                                              tracked.add(node);
                                                              if ((tracked.size() == 2) && fail.getAndSet(false)) {
                                                                throw new IllegalStateException("Inventory creation failed");
                                                              }
                                                            }

                                                            @Override
                                                            public void updated (Node<String> node) {

                                                              Assert.assertTrue(tracked.contains(node));
                                                            }

                                                            @Override
                                                            public void removed (Node<String> node) {

                                                              tracked.remove(node);
                                                            }
                                                          });

    try (TokenBucket<String, String> bucket = new TokenBucket<>(configuration)) {
      Assert.expectThrows(IllegalStateException.class, () -> bucket.allowed("client"));
      Assert.assertTrue(tracked.isEmpty());
      Assert.assertNull(bucket.findNode(InherentBucketKey.of("tenant")));
      Assert.assertTrue(bucket.allowed("client"));
      Assert.assertEquals(tracked.size(), 2);
      Assert.assertTrue(bucket.removeIfFull(key));
      Assert.assertEquals(tracked.size(), 1);
    }
  }

  public void testRetriesAfterRefillAndProcessesOtherIdleNodes () {

    AtomicLong clock = new AtomicLong();
    InherentBucketKey<String> metered = InherentBucketKey.of("metered");
    InherentBucketKey<String> other = InherentBucketKey.of("other");
    BucketPolicy refillable = new WholeNumberPolicy(1, 1, Stint.of(20, TimeUnit.NANOSECONDS));
    TokenBucket<String, String> bucket = new TokenBucket<>(new BucketConfiguration<String, String>(2, InherentBucketKey::of, (_, _) -> 1,
      key -> metered.equals(key) ? refillable : UnlimitedBucketPolicy.instance()).setClock(clock::get));
    Node<String> meteredNode = createNode(bucket, metered);

    Assert.assertEquals(bucket.removeNodeIfFull(meteredNode), RemovalOutcome.RETAINED);

    try (SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, clock::get)) {
      inventory.created(meteredNode);
      inventory.created(createNode(bucket, other));

      clock.set(10);
      inventory.expireIdleNodes();
      Assert.assertSame(bucket.findNode(metered), meteredNode);
      Assert.assertNull(bucket.findNode(other));

      clock.set(20);
      inventory.expireIdleNodes();
      Assert.assertNull(bucket.findNode(metered));
    }
  }

  public void testDiscardingStaleRegistrationKeepsReplacement () {

    AtomicLong clock = new AtomicLong();
    TokenBucket<String, String> bucket = unlimitedBucket();
    InherentBucketKey<String> key = InherentBucketKey.of("key");
    Node<String> first = createNode(bucket, key);

    try (SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, clock::get)) {
      inventory.created(first);
      Assert.assertEquals(bucket.removeNodeIfFull(first), RemovalOutcome.REMOVED);
      Node<String> replacement = createNode(bucket, key);

      Assert.assertEquals(bucket.removeNodeIfFull(first), RemovalOutcome.NOT_ATTACHED);
      clock.set(10);
      inventory.expireIdleNodes();
      Assert.assertFalse(inventory.remove(first));
      Assert.assertSame(bucket.findNode(key), replacement);
    }
  }

  public void testUseWhileRemovalWaitsForTreeLockPreventsExpiration ()
    throws Exception {

    AtomicLong clock = new AtomicLong();
    CountDownLatch factoryEntered = new CountDownLatch(1);
    CountDownLatch releaseFactory = new CountDownLatch(1);
    CountDownLatch sampledIdleTime = new CountDownLatch(1);
    InherentBucketKey<String> key = InherentBucketKey.of("tracked");
    TokenBucket<String, String> bucket = new TokenBucket<>(new BucketConfiguration<>(2, InherentBucketKey::of, (_, _) -> 1, selected -> {
      if (!key.equals(selected)) {
        factoryEntered.countDown();
        try {
          Assert.assertTrue(releaseFactory.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException exception) {
          Thread.currentThread().interrupt();
          throw new AssertionError(exception);
        }
      }

      return UnlimitedBucketPolicy.instance();
    }));
    Node<String> node = createNode(bucket, key);

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
         SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, () -> {
           long now = clock.get();

           if (now == 10) {
             sampledIdleTime.countDown();
           }

           return now;
         })) {
      inventory.created(node);
      Future<Boolean> initializing = executor.submit(() -> bucket.allowed("other"));
      Future<?> pulse;

      try {
        Assert.assertTrue(factoryEntered.await(5, TimeUnit.SECONDS));
        clock.set(10);
        pulse = executor.submit(inventory::expireIdleNodes);
        Assert.assertTrue(sampledIdleTime.await(5, TimeUnit.SECONDS));
        clock.set(11);
        inventory.updated(node);
      } finally {
        releaseFactory.countDown();
      }

      Assert.assertTrue(initializing.get(5, TimeUnit.SECONDS));
      pulse.get(5, TimeUnit.SECONDS);
      Assert.assertSame(bucket.findNode(key), node);
    }
  }

  public void testExplicitUntrackingAndClosePreventRemoval () {

    AtomicLong clock = new AtomicLong();
    TokenBucket<String, String> bucket = unlimitedBucket();
    InherentBucketKey<String> untracked = InherentBucketKey.of("untracked");
    InherentBucketKey<String> pending = InherentBucketKey.of("pending");
    Node<String> untrackedNode = createNode(bucket, untracked);
    Node<String> pendingNode = createNode(bucket, pending);

    try (SelfCleaningBucketInventory<String> inventory = new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, PULSE_INTERVAL, clock::get)) {
      inventory.created(untrackedNode);
      Assert.assertTrue(inventory.remove(untrackedNode));

      clock.set(10);
      inventory.expireIdleNodes();
      Assert.assertSame(bucket.findNode(untracked), untrackedNode);
      inventory.created(pendingNode);
      inventory.close();

      clock.set(20);
      inventory.expireIdleNodes();
      Assert.assertSame(bucket.findNode(pending), pendingNode);
      Assert.assertFalse(inventory.remove(pendingNode));
      Assert.expectThrows(IllegalStateException.class, () -> inventory.created(pendingNode));
    }
  }

  public void testRequiresValidDurations () {

    TokenBucket<String, String> bucket = unlimitedBucket();

    Assert.expectThrows(IllegalArgumentException.class, () -> new SelfCleaningBucketInventory<>(bucket, Stint.none(), PULSE_INTERVAL));
    Assert.expectThrows(IllegalArgumentException.class,
      () -> new SelfCleaningBucketInventory<>(bucket, IDLE_LIFETIME, Stint.none()));
    Assert.expectThrows(IllegalArgumentException.class,
      () -> new SelfCleaningBucketInventory<>(bucket, Stint.of(Long.MAX_VALUE, TimeUnit.SECONDS), PULSE_INTERVAL));
  }

  private TokenBucket<String, String> unlimitedBucket () {

    return new TokenBucket<>(new BucketConfiguration<>(2, InherentBucketKey::of, (_, _) -> 1, _ -> UnlimitedBucketPolicy.instance()));
  }

  private Node<String> createNode (TokenBucket<String, String> bucket, InherentBucketKey<String> key) {

    Assert.assertTrue(bucket.allowed(key.segments().getFirst()));

    return bucket.findNode(key);
  }
}
