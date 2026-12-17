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
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import java.util.function.ToLongFunction;
import org.smallmind.quorum.bucket.BucketDecision.DecisionOutcome;
import org.smallmind.quorum.bucket.BucketPolicy.Accountant;
import org.smallmind.quorum.bucket.BucketPolicy.Attempt;
import org.smallmind.quorum.bucket.BucketPolicy.Balance;
import org.smallmind.quorum.bucket.BucketPolicy.Kind;

/**
 * An in-memory tree of on-demand token buckets with optional shared quotas.
 *
 * @param <S> the path segment type for this tree
 * @param <T> the input type used to select a bucket and determine the cost
 */
public final class TokenBucket<S, T> implements AutoCloseable {

  /**
   * The result of attempting to retire an exact node instance.
   */
  public enum RemovalOutcome {

    /**
     * The supplied instance is absent from the tree's non-root nodes.
     */
    NOT_ATTACHED,

    /**
     * The node is attached and has children or its policies prevent retirement.
     */
    RETAINED,

    /**
     * The node was detached and a slot was reclaimed.
     */
    REMOVED
  }

  private static final BucketDecision KEY_REJECTED = new BucketDecision(DecisionOutcome.KEY_REJECTED, -1, -1);
  private static final BucketDecision NODE_LIMIT_REACHED = new BucketDecision(DecisionOutcome.NODE_LIMIT_REACHED, -1, -1);
  private static final Resolution UNRESOLVED_KEY = new Resolution(null, KEY_REJECTED);
  private static final Resolution TREE_FULL = new Resolution(null, NODE_LIMIT_REACHED);
  private final Node<S> root;
  private final int maximumChildNodes;
  private final BucketSelector<S, ? super T> selector;
  private final BucketQuantifier<S, ? super T> quantifier;
  private final PolicyFactory<S> directFactory;
  private final PolicyFactory<S> sharedFactory;
  private final LongSupplier clock;
  private volatile BucketInventory<S> inventory;
  private int childNodes;

  /**
   * Creates a standalone bucket with a fixed policy and input-dependent cost.
   */
  public TokenBucket (BucketPolicy policy, ToLongFunction<? super T> quantifier) {

    this(new BucketConfiguration<>(0, _ -> InherentBucketKey.root(), (_, input) -> quantifier.applyAsLong(input), _ -> policy));
    Objects.requireNonNull(policy, "policy");
    Objects.requireNonNull(quantifier, "quantifier");
  }

  /**
   * Creates a tree from the supplied configuration. The bucket owns the
   * inventory returned by the optional inventory factory.
   *
   * @param configuration the settings to use for this tree
   */
  public TokenBucket (BucketConfiguration<S, T> configuration) {

    InventoryFactory<S> inventoryFactory;

    inventory = ((inventoryFactory = configuration.getInventoryFactory()) != null) ? inventoryFactory.createInventory(this) : null;
    directFactory = configuration.getFactory();
    sharedFactory = configuration.getSharedFactory();
    selector = configuration.getSelector();
    quantifier = configuration.getQuantifier();
    maximumChildNodes = configuration.getMaximumChildNodes();
    clock = configuration.getClock();
    root = createNode(InherentBucketKey.root(), 0, null, null);
  }

  /**
   * Closes the configured inventory once. Subsequent accounting uses the same
   * tree without inventory tracking.
   */
  @Override
  public void close () {

    BucketInventory<S> current;

    synchronized (root) {
      current = inventory;
      inventory = null;
    }
    if (current != null) {
      current.close();
    }
  }

  /**
   * Attempts to charge the input without waiting for tokens.
   *
   * @param input the original input to evaluate
   * @return whether the input was admitted
   * @throws IllegalArgumentException if the quantifier returns a negative cost
   */
  public boolean allowed (T input) {

    return consume(input, false).allowed();
  }

  /**
   * Attempts to charge the input and reports the decision, balance, and retry delay
   * from that same attempt.
   *
   * @param input the original input to evaluate
   * @return the accounting decision
   * @throws IllegalArgumentException if the quantifier returns a negative cost
   */
  public BucketDecision tryConsume (T input) {

    return consume(input, true);
  }

  /**
   * Reclaims a childless non-root node if its policies can safely discard
   * their full balances. Its policies are resolved anew on reuse.
   *
   * @param key the path of the node to remove
   * @return whether a node was removed and a slot was reclaimed
   */
  public boolean removeIfFull (BucketKey<S, ?> key) {

    synchronized (root) {
      Node<S> node = findNode(key);

      return (node != null) && (node != root) && detachIfFull(node);
    }
  }

  /**
   * Reclaims the supplied node instance if it is still a childless non-root node
   * in this tree and its policies permit retirement. Its policies are resolved
   * anew on reuse.
   *
   * @param node the exact node to remove
   * @return the outcome of checking and attempting to remove the node
   */
  public RemovalOutcome removeNodeIfFull (Node<S> node) {

    synchronized (root) {
      if (!isAttached(node)) {
        return RemovalOutcome.NOT_ATTACHED;
      }

      return detachIfFull(node) ? RemovalOutcome.REMOVED : RemovalOutcome.RETAINED;
    }
  }

  Object treeLock () {

    return root;
  }

  // Called under the tree lock.
  private boolean isAttached (Node<S> node) {

    for (Node<S> current = node; current.parent != null; current = current.parent) {
      if (current.parent.getChild(current.segment) != current) {
        return false;
      }
      if (current.parent == root) {
        return true;
      }
    }

    return false;
  }

  private boolean detachIfFull (Node<S> node) {

    if ((node.children != null) || !retire(node)) {
      return false;
    }

    node.parent.removeChild(node.segment);
    --childNodes;
    if (inventory != null) {
      inventory.removed(node);
    }

    return true;
  }

  private BucketDecision consume (T input, boolean detailed) {

    BucketKey<S, ?> key = selector.select(input);

    if (key == null) {
      return KEY_REJECTED;
    }

    long quantity = quantifier.quantity(key, input);

    if (quantity < 0) {
      throw new IllegalArgumentException("Token cost must be non-negative");
    }

    if (root.rejected) {
      return KEY_REJECTED;
    }

    Node<S> node = (inventory == null) ? findNode(key) : null;
    Accountant accountant = (node == null) ? null : node.accountant;

    while (true) {
      if (accountant == null) {
        Resolution resolution = (inventory == null) ? initialize(key) : resolveTrackedAccounting(key);

        if (resolution.denial() != null) {
          return resolution.denial();
        }
        accountant = resolution.accountant();
      }

      BucketDecision decision = accountant.consume(quantity, detailed);

      if (decision != null) {
        return decision;
      }
      // Recheck under the tree lock if the previous accountant was retired.
      accountant = null;
    }
  }

  private Resolution resolveTrackedAccounting (BucketKey<S, ?> key) {

    synchronized (root) {

      Node<S> node = findNode(key);
      Accountant accountant = (node == null) ? null : node.accountant;
      Resolution resolution;

      if (accountant == null) {
        resolution = initialize(key);
        if (resolution.denial() != null) {
          return resolution;
        }
        node = findNode(key);
      } else {
        resolution = new Resolution(accountant, null);
      }

      if (inventory != null) {
        for (Node<S> current = node; (current != null) && (current != root); current = current.parent) {
          inventory.updated(current);
        }
      }

      return resolution;
    }
  }

  Node<S> findNode (BucketKey<S, ?> key) {

    List<S> segments = key.segments();
    Node<S> node = root;

    for (S segment : segments) {
      if ((node = node.getChild(segment)) == null) {
        return null;
      }
    }

    return node;
  }

  private Resolution initialize (BucketKey<S, ?> key) {

    synchronized (root) {
      List<S> segments = key.segments();
      List<SharedBalance> shared = new ArrayList<>();
      Node<S> node = root;
      int firstMissing = 0;

      addShared(shared, node);
      for (; firstMissing < segments.size(); firstMissing++) {
        Node<S> child = node.getChild(segments.get(firstMissing));

        if (child == null) {
          break;
        }
        node = child;
        addShared(shared, node);
      }

      int missing = segments.size() - firstMissing;

      if ((missing == 0) && (node.accountant != null)) {
        return new Resolution(node.accountant, null);
      }
      if (missing > (maximumChildNodes - childNodes)) {
        return TREE_FULL;
      }

      BucketPolicy policy = directFactory.createPolicy(key);

      if ((policy == null) || (policy.getKind() == Kind.REJECTED)) {
        return UNRESOLVED_KEY;
      }

      Node<S> parent = node;
      Node<S> firstNew = null;
      List<Node<S>> created = ((inventory != null) && (missing > 0)) ? new ArrayList<>(missing) : null;

      for (int index = firstMissing; index < segments.size(); index++) {
        Node<S> child = createNode(key, index + 1, node, segments.get(index));

        if (child.rejected) {
          return UNRESOLVED_KEY;
        }
        if (firstNew == null) {
          firstNew = child;
        } else {
          node.addChild(segments.get(index), child);
        }
        node = child;
        addShared(shared, node);
        if (created != null) {
          created.add(node);
        }
      }

      Accountant accountant = createAccountant(policy, shared, node, segments.isEmpty());
      BucketInventory<S> current = inventory;

      if ((created != null) && (current != null)) {
        registerNodes(current, created);
      }
      node.accountant = accountant;
      if (firstNew != null) {
        parent.addChild(segments.get(firstMissing), firstNew);
        childNodes += missing;
      }

      return new Resolution(accountant, null);
    }
  }

  private void registerNodes (BucketInventory<S> current, List<Node<S>> created) {

    int index = 0;

    try {
      for (; index < created.size(); index++) {
        current.created(created.get(index));
      }
    } catch (RuntimeException | Error exception) {
      for (; index >= 0; index--) {
        try {
          current.removed(created.get(index));
        } catch (RuntimeException | Error rollbackException) {
          if (rollbackException != exception) {
            exception.addSuppressed(rollbackException);
          }
        }
      }
      throw exception;
    }
  }

  private Accountant createAccountant (BucketPolicy policy, List<SharedBalance> shared, Node<S> node, boolean root) {

    if ((policy.getKind() == Kind.METERED) && shared.isEmpty()) {
      Accountant directAccountant = policy.createDirectAccountant(root, clock);

      if (directAccountant != null) {
        return directAccountant;
      }
    }

    AtomicReference<Balance> balance = (policy.getKind() == Kind.METERED) ? createBalance(policy) : null;

    return new QuotaAccountant(balance, List.copyOf(shared), node, clock);
  }

  private Node<S> createNode (BucketKey<S, ?> key, int length, Node<S> parent, S segment) {

    if (sharedFactory == null) {
      return new Node<>(parent, segment, null, false);
    } else {

      BucketKey<S, ?> prefix = (length == 0) ? InherentBucketKey.root() : key.ancestor(length);
      BucketPolicy policy = sharedFactory.createPolicy(prefix);

      if ((policy == null) || (policy.getKind() == Kind.UNLIMITED)) {
        return new Node<>(parent, segment, null, false);
      }
      if (policy.getKind() == Kind.REJECTED) {
        return new Node<>(parent, segment, null, true);
      }

      return new Node<>(parent, segment, new SharedBalance(createBalance(policy), new ReentrantLock()), false);
    }
  }

  private AtomicReference<Balance> createBalance (BucketPolicy policy) {

    return new AtomicReference<>(Objects.requireNonNull(policy.createBalance(clock.getAsLong()), "Metered bucket policy balance"));
  }

  private void addShared (List<SharedBalance> shared, Node<S> node) {

    if (node.shared != null) {
      shared.add(node.shared);
    }
  }

  private boolean retire (Node<S> node) {

    Accountant accountant = node.accountant;

    if (accountant != null) {
      return accountant.retire();
    }

    // A childless routing node without an accountant has no writers to its balance.
    return (node.shared == null) || node.shared.balance().get().canRetire(clock.getAsLong());
  }

  /**
   * Identifies a node in a token bucket tree.
   *
   * @param <S> the tree's path segment type
   */
  public static final class Node<S> {

    private final Node<S> parent;
    private final S segment;
    private final SharedBalance shared;
    private final boolean rejected;
    private volatile ConcurrentHashMap<S, Node<S>> children;
    private volatile Accountant accountant;

    private Node (Node<S> parent, S segment, SharedBalance shared, boolean rejected) {

      this.parent = parent;
      this.segment = segment;
      this.shared = shared;
      this.rejected = rejected;
    }

    private Node<S> getChild (S segment) {

      ConcurrentHashMap<S, Node<S>> map = children;

      return (map == null) ? null : map.get(segment);
    }

    // Called under the tree lock.
    private void addChild (S segment, Node<S> child) {

      if (children == null) {
        ConcurrentHashMap<S, Node<S>> map = new ConcurrentHashMap<>();

        map.put(segment, child);
        children = map;
      } else {
        children.put(segment, child);
      }
    }

    private void removeChild (S segment) {

      children.remove(segment);
      if (children.isEmpty()) {
        children = null;
      }
    }
  }

  private record Resolution(Accountant accountant, BucketDecision denial) {

  }

  private record SharedBalance(AtomicReference<Balance> balance, ReentrantLock lock) {

  }

  private record QuotaAccountant(AtomicReference<Balance> direct, List<SharedBalance> shared, Node<?> node, LongSupplier clock) implements Accountant {

    @Override
    public BucketDecision consume (long quantity, boolean detailed) {

      if ((!detailed && (quantity == 0)) || ((direct == null) && shared.isEmpty())) {
        return (node.accountant == this) ? BucketDecision.alwaysAllowed() : null;
      }

      Attempt attempt = detailed ? new Attempt() : null;

      return shared.isEmpty() ? consumeDirect(quantity, attempt) : consumeShared(quantity, attempt);
    }

    @Override
    public boolean retire () {

      lock();
      try {
        if ((direct == null) && (node.shared == null)) {
          node.accountant = null;
          return true;
        }

        while (true) {
          Balance previous = (direct == null) ? null : direct.get();
          long now = clock.getAsLong();

          if (((previous != null) && !previous.canRetire(now))
                || ((node.shared != null) && !node.shared.balance().get().canRetire(now))) {
            return false;
          }
          if ((direct == null) || direct.compareAndSet(previous, null)) {
            node.accountant = null;
            return true;
          }
        }
      } finally {
        unlock();
      }
    }

    private BucketDecision consumeDirect (long quantity, Attempt attempt) {

      Balance previous = direct.get();

      while (previous != null) {
        Balance next = debit(previous, clock.getAsLong(), quantity, attempt);

        if ((next == null) || (quantity == 0) || ((attempt != null) && !attempt.allowed())) {
          return decision(next, quantity, attempt);
        }

        Balance observed = direct.compareAndExchange(previous, next);

        if (observed == previous) {
          return decision(next, quantity, attempt);
        }
        if (attempt != null) {
          attempt.reset();
        }
        previous = observed;
      }

      return null;
    }

    private BucketDecision consumeShared (long quantity, Attempt attempt) {

      lock();
      try {
        if (node.accountant != this) {
          return null;
        }

        long now = clock.getAsLong();
        AtomicReference<Balance> firstShared = shared.getFirst().balance();
        Balance firstUpdate = debit(firstShared.get(), now, quantity, attempt);

        if ((attempt == null) && (firstUpdate == null)) {
          return BucketDecision.rateLimited();
        }

        Balance[] otherUpdates = (shared.size() == 1) ? null : new Balance[shared.size() - 1];

        for (int index = 1; index < shared.size(); index++) {
          Balance update = debit(shared.get(index).balance().get(), now, quantity, attempt);

          if ((attempt == null) && (update == null)) {
            return BucketDecision.rateLimited();
          }
          otherUpdates[index - 1] = update;
        }

        Balance next = (direct == null) ? null : debit(direct.get(), now, quantity, attempt);
        BucketDecision decision = (direct == null)
                                    ? ((attempt == null) ? BucketDecision.alwaysAllowed() : attempt.decision(quantity))
                                    : decision(next, quantity, attempt);

        if (decision.allowed() && (quantity != 0)) {
          firstShared.set(firstUpdate);
          for (int index = 1; index < shared.size(); index++) {
            assert otherUpdates != null;
            shared.get(index).balance().set(otherUpdates[index - 1]);
          }
          if (direct != null) {
            direct.set(next);
          }
        }

        return decision;
      } finally {
        unlock();
      }
    }

    private Balance debit (Balance balance, long now, long quantity, Attempt attempt) {

      Balance next = balance.debit(now, quantity, attempt);

      if ((next == null) && (attempt != null) && attempt.allowed()) {
        throw new IllegalStateException("Bucket policy denied a debit without reporting a denial");
      }

      return next;
    }

    private BucketDecision decision (Balance next, long quantity, Attempt attempt) {

      return (attempt == null)
               ? ((next == null) ? BucketDecision.rateLimited() : BucketDecision.alwaysAllowed())
               : attempt.decision(quantity);
    }

    private void lock () {

      // Every operation acquires shared quota locks in root-to-leaf order.
      for (SharedBalance entry : shared) {
        entry.lock().lock();
      }
    }

    private void unlock () {

      for (int index = shared.size() - 1; index >= 0; index--) {
        shared.get(index).lock().unlock();
      }
    }
  }
}
