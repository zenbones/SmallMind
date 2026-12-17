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

import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import org.smallmind.quorum.bucket.BucketDecision.DecisionOutcome;

/**
 * The accounting policy for a selected key or shared prefix. A metered policy
 * creates an independent balance for each place where the policy is applied.
 */
public abstract class BucketPolicy {

  /**
   * The behavior of a policy resolved for a key or prefix.
   */
  public enum Kind {

    /**
     * Uses a balance to evaluate and charge debits.
     */
    METERED,
    /**
     * Leaves this key or prefix unrestricted.
     */
    UNLIMITED,
    /**
     * Rejects this key or prefix during tree resolution.
     */
    REJECTED
  }

  protected BucketPolicy () {

  }

  /**
   * An immutable metered balance. The tree owns synchronization and commits
   * a debit only after every applicable balance approves it.
   */
  public interface Balance {

    /**
     * Evaluates a debit without changing the current balance or performing
     * side effects. A zero cost is always admissible and leaves it unchanged.
     * Approval uses exactly the supplied quantity. For boolean accounting,
     * {@link DecisionOutcome#RATE_LIMITED} may represent any denial.
     *
     * @param now      the current value of the tree's monotonic nanosecond clock
     * @param quantity the non-negative token cost
     * @param detailed whether to include the pre-debit balance and retry delay
     * @return the outcome and the resulting balance on approval
     */
    Debit evaluate (long now, long quantity, boolean detailed);

    /**
     * Evaluates a debit and includes its details in the accounting attempt when requested.
     *
     * @param now      the current value of the tree's monotonic nanosecond clock
     * @param quantity the non-negative token cost
     * @param attempt  the detailed result to report to, or {@code null} for boolean accounting
     * @return the balance after an allowed debit, or {@code null} on denial
     */
    default Balance debit (long now, long quantity, Attempt attempt) {

      Debit debit = evaluate(now, quantity, attempt != null);

      if (attempt != null) {
        attempt.report(debit);
      }

      return debit.balance();
    }

    /**
     * Returns whether recreating a full balance at this time preserves the
     * policy's accounting behavior.
     *
     * @param now the current value of the tree's monotonic nanosecond clock
     * @return whether this balance is safe to discard
     */
    boolean canRetire (long now);
  }

  /**
   * An optional thread-safe direct accountant for a node with no shared balances.
   */
  public interface Accountant {

    /**
     * Evaluates and, on success, charges a debit atomically.
     *
     * @param quantity the non-negative token cost
     * @param detailed whether the caller needs the balance and retry delay
     * @return the decision, or {@code null} if the node has been retired and the tree must retry
     */
    BucketDecision consume (long quantity, boolean detailed);

    /**
     * Atomically retires the accountant if recreating its full balance would
     * preserve the policy's behavior. After retirement, consume returns {@code null}.
     *
     * @return whether this call retired the accountant
     */
    boolean retire ();
  }

  /**
   * Returns the fixed kind that determines how this policy applies to a key or prefix.
   */
  public abstract Kind getKind ();

  /**
   * Returns the kind reported by {@link #getKind()}.
   */
  public final Kind kind () {

    return getKind();
  }

  /**
   * Returns the immutable list of configured standard limits. The default is empty.
   */
  public List<BucketLimit> limits () {

    return List.of();
  }

  /**
   * Creates the initial balance for a metered policy. The tree invokes this
   * method for a direct or shared balance, with calls serialized per tree.
   *
   * @param now the current value of the tree's monotonic nanosecond clock
   * @return an immutable initial balance for a metered policy, or {@code null} for a stateless policy
   */
  public abstract Balance createBalance (long now);

  /**
   * Optionally creates a thread-safe direct accountant for a metered node
   * whose requests charge only this policy.
   *
   * @param root  whether this is the root node, which is never retired
   * @param clock the tree's monotonic nanosecond clock
   * @return the accountant, or {@code null} to use the standard balance path
   */
  public Accountant createDirectAccountant (boolean root, LongSupplier clock) {

    return null;
  }

  @Override
  public boolean equals (Object object) {

    return (object instanceof BucketPolicy policy) && (getClass() == policy.getClass()) && (getKind() == policy.getKind()) && limits().equals(policy.limits());
  }

  @Override
  public int hashCode () {

    return limits().hashCode();
  }

  @Override
  public String toString () {

    return getClass().getSimpleName() + "[limits=" + limits() + "]";
  }

  /**
   * The result of evaluating a debit against one balance.
   *
   * @param balance         the resulting balance on approval, or {@code null} on denial
   * @param outcome         {@link DecisionOutcome#ALLOWED}, {@link DecisionOutcome#RATE_LIMITED},
   *                        or {@link DecisionOutcome#COST_EXCEEDS_CAPACITY}
   * @param availableTokens the whole tokens before debit, or {@code -1} when details were omitted
   * @param retryAfterNanos the refill delay on denial, zero on approval, or {@code -1}
   *                        when there is no finite delay or details were omitted
   */
  public record Debit(Balance balance, DecisionOutcome outcome, long availableTokens, long retryAfterNanos) {

    public Debit {

      Objects.requireNonNull(outcome, "outcome");
      if ((outcome == DecisionOutcome.ALLOWED) == (balance == null)) {
        throw new IllegalArgumentException("Only an allowed debit has a resulting balance");
      }
    }
  }

  /**
   * Collects the results of metered balances for one detailed accounting attempt.
   */
  public static final class Attempt {

    private DecisionOutcome outcome = DecisionOutcome.ALLOWED;
    private long available = Long.MAX_VALUE;
    private long retry;

    Attempt () {

    }

    private void report (Debit debit) {

      available(debit.availableTokens());
      switch (debit.outcome()) {
        case ALLOWED:
          break;
        case COST_EXCEEDS_CAPACITY:
          exceedsCapacity();
          break;
        case RATE_LIMITED:
          if (rateLimited(debit.retryAfterNanos() >= 0)) {
            retryAfter(debit.retryAfterNanos());
          }
          break;
        default:
          throw new IllegalArgumentException("Invalid balance outcome: " + debit.outcome());
      }
    }

    boolean allowed () {

      return outcome == DecisionOutcome.ALLOWED;
    }

    void available (long available) {

      this.available = Math.min(this.available, available);
    }

    void exceedsCapacity () {

      outcome = DecisionOutcome.COST_EXCEEDS_CAPACITY;
      retry = -1;
    }

    boolean rateLimited (boolean refills) {

      if (outcome == DecisionOutcome.ALLOWED) {
        outcome = DecisionOutcome.RATE_LIMITED;
      }
      if (!refills) {
        retry = -1;
      }

      return retry >= 0;
    }

    void retryAfter (long retryAfterNanos) {

      retry = Math.max(retry, retryAfterNanos);
    }

    void reset () {

      outcome = DecisionOutcome.ALLOWED;
      available = Long.MAX_VALUE;
      retry = 0;
    }

    BucketDecision decision (long quantity) {

      return new BucketDecision(outcome, allowed() ? available - quantity : available, retry);
    }

    Debit evaluation (Balance balance) {

      return new Debit(balance, outcome, available, retry);
    }
  }
}
