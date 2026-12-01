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
package org.smallmind.quorum.bucket.policy;

import org.smallmind.quorum.bucket.BucketConfiguration;
import org.smallmind.quorum.bucket.BucketDecision;
import org.smallmind.quorum.bucket.BucketDecision.DecisionOutcome;
import org.smallmind.quorum.bucket.BucketPolicy;
import org.smallmind.quorum.bucket.BucketPolicy.Debit;
import org.smallmind.quorum.bucket.InherentBucketKey;
import org.smallmind.quorum.bucket.MeteredBucketPolicy;
import org.smallmind.quorum.bucket.TokenBucket;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class CustomBucketPolicyTest {

  public void testCustomDirectAndSharedBalancesDebitTogether () {

    InherentBucketKey<String> first = InherentBucketKey.of("first");
    InherentBucketKey<String> second = InherentBucketKey.of("second");
    BucketPolicy direct = new FixedPolicy(2);
    BucketPolicy shared = new FixedPolicy(3);
    TokenBucket<String, Request> bucket = new TokenBucket<>(
      new BucketConfiguration<String, Request>(2, Request::key, (_, request) -> request.quantity(),
      _ -> direct).setSharedFactory(key -> key.segments().isEmpty() ? shared : null));

    Assert.assertFalse(bucket.allowed(new Request(first, 3)));
    Assert.assertEquals(bucket.tryConsume(new Request(first, 3)), new BucketDecision(DecisionOutcome.COST_EXCEEDS_CAPACITY, 2, -1));
    Assert.assertTrue(bucket.removeIfFull(first));
    Assert.assertEquals(bucket.tryConsume(new Request(second, 2)), new BucketDecision(DecisionOutcome.ALLOWED, 0, 0));
    Assert.assertEquals(bucket.tryConsume(new Request(first, 2)), new BucketDecision(DecisionOutcome.RATE_LIMITED, 1, -1));
    Assert.assertEquals(bucket.tryConsume(new Request(first, 1)), new BucketDecision(DecisionOutcome.ALLOWED, 0, 0));
    Assert.assertFalse(bucket.removeIfFull(first));
  }

  private record Request (InherentBucketKey<String> key, long quantity) {

  }

  private static final class FixedPolicy extends MeteredBucketPolicy {

    private final long capacity;

    private FixedPolicy (long capacity) {

      this.capacity = capacity;
    }

    @Override
    public Balance createBalance (long now) {

      return new FixedBalance(capacity, capacity);
    }
  }

  private record FixedBalance (long capacity, long available) implements BucketPolicy.Balance {

    @Override
    public Debit evaluate (long now, long quantity, boolean detailed) {

      DecisionOutcome outcome = (quantity > capacity) ? DecisionOutcome.COST_EXCEEDS_CAPACITY
                                                      : ((quantity > available) ? DecisionOutcome.RATE_LIMITED : DecisionOutcome.ALLOWED);

      if (outcome != DecisionOutcome.ALLOWED) {
        return new Debit(null, outcome, available, -1);
      }

      return new Debit((quantity == 0) ? this : new FixedBalance(capacity, available - quantity), outcome, available, 0);
    }

    @Override
    public boolean canRetire (long now) {

      return available == capacity;
    }
  }
}
