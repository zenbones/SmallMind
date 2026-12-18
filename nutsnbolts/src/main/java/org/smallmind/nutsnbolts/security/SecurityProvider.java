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
package org.smallmind.nutsnbolts.security;

/**
 * Enumeration of the security providers recognized by the library, including a sentinel for the JVM default.
 * {@link #BOUNCY_CASTLE} carries the provider name of the Bouncy Castle flavor the library was built with, {@code "BC"} (non-FIPS) or {@code "BCFIPS"} (FIPS).
 */
public enum SecurityProvider {

  DEFAULT(null), BOUNCY_CASTLE(BouncyCastleSupport.getProviderName());

  private final String providerName;

  /**
   * Constructs an enum constant with the given provider name.
   *
   * @param providerName the registered JCA provider name, or {@code null} when the JVM default should be used
   */
  SecurityProvider (String providerName) {

    this.providerName = providerName;
  }

  /**
   * Returns the provider name string understood by JCA/JCE APIs, or {@code null} for the JVM default.
   *
   * @return the provider name, or {@code null} for {@link #DEFAULT}
   */
  public String getProviderName () {

    return providerName;
  }
}
