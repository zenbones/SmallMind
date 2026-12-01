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
package org.smallmind.nutsnbolts.time;

import java.math.BigInteger;
import java.util.concurrent.TimeUnit;
import org.smallmind.nutsnbolts.lang.FormattedIllegalArgumentException;

/**
 * Immutable value type pairing a non-negative duration with its {@link TimeUnit}.
 * The natural ordering compares elapsed duration. Record equality compares the
 * stored amount and unit.
 */
public record Stint(TimeUnit timeUnit, long time) implements Comparable<Stint> {

  private static final Stint NONE = new Stint(0, TimeUnit.SECONDS);

  /**
   * Creates a new {@code Stint} with the given duration and unit.
   *
   * @param time     non-negative duration value
   * @param timeUnit the unit of the duration; must not be {@code null}
   * @throws IllegalArgumentException if {@code time} is negative or {@code timeUnit} is {@code null}
   */
  public Stint (long time, TimeUnit timeUnit) {

    if ((time < 0) || (timeUnit == null)) {
      throw new IllegalArgumentException("Must represent a positive time duration");
    }

    this(timeUnit, time);
  }

  /**
   * Returns a shared zero-length {@code Stint} expressed in seconds.
   *
   * @return the shared zero-duration instance
   */
  public static Stint none () {

    return NONE;
  }

  /**
   * Creates a new {@code Stint}; equivalent to calling the constructor directly.
   *
   * @param time     non-negative duration value
   * @param timeUnit the unit of the duration; must not be {@code null}
   * @return a new {@code Stint} with the specified time and unit
   */
  public static Stint of (long time, TimeUnit timeUnit) {

    return new Stint(time, timeUnit);
  }

  /**
   * Returns the numeric duration value.
   *
   * @return the duration expressed in {@link #timeUnit ()}
   */
  @Override
  public long time () {

    return time;
  }

  /**
   * Returns the unit in which the duration value is expressed.
   *
   * @return the {@link TimeUnit} for this stint
   */
  @Override
  public TimeUnit timeUnit () {

    return timeUnit;
  }

  /**
   * Compares the exact duration of this stint with another stint. Equivalent
   * durations compare as zero across units.
   *
   * @param other the stint to compare with
   * @return a negative number, zero, or a positive number if this stint is shorter
   * than, equal in duration to, or longer than the other stint
   * @throws NullPointerException if {@code other} is {@code null}
   */
  @Override
  public int compareTo (Stint other) {

    if (timeUnit == other.timeUnit) {
      return Long.compare(time, other.time);
    }

    return toExactNanoseconds().compareTo(other.toExactNanoseconds());
  }

  /**
   * Converts this duration to milliseconds.
   *
   * @return the duration expressed in milliseconds
   */
  public long toMilliseconds () {

    return timeUnit.toMillis(time);
  }

  /**
   * Converts this duration to an exact number of nanoseconds.
   *
   * @return the duration expressed in nanoseconds
   * @throws FormattedIllegalArgumentException if the duration in nanoseconds is outside the {@code long} range
   */
  public long toNanoseconds () {

    try {
      return Math.multiplyExact(time, timeUnit.toNanos(1));
    } catch (ArithmeticException exception) {
      throw new FormattedIllegalArgumentException(exception, "Duration must be representable as a long in nanoseconds");
    }
  }

  /**
   * Converts this duration to an exact nanosecond count, including values outside
   * the {@code long} range.
   *
   * @return the duration in nanoseconds as a {@link BigInteger}
   */
  public BigInteger toExactNanoseconds () {

    return BigInteger.valueOf(time).multiply(BigInteger.valueOf(timeUnit.toNanos(1)));
  }
}
