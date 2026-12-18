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

import java.security.Provider;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/**
 * Names and constructs the Bouncy Castle JCA provider for the non-FIPS build ({@code bcprov-jdk18on}).
 * The provider is fixed at build time by the {@code fips} Maven property, so the name and the instance always agree with the jars on the classpath.
 * The other build compiles a variant of this class for its own provider.
 */
public final class BouncyCastleSupport {

  private static final String PROVIDER_NAME = "BC";

  private BouncyCastleSupport () {

  }

  /**
   * Returns the registered JCA name of the Bouncy Castle provider in this build: {@code "BC"}.
   *
   * @return the provider name
   */
  public static String getProviderName () {

    return PROVIDER_NAME;
  }

  /**
   * Creates a new, unregistered instance of the Bouncy Castle provider for this build.
   * The caller owns registration, for example {@code Security.addProvider(BouncyCastleSupport.newProvider())}.
   *
   * @return a new {@link BouncyCastleProvider}
   */
  public static Provider newProvider () {

    return new BouncyCastleProvider();
  }

  /**
   * Reports whether the Bouncy Castle provider is running in approved-only mode.
   * The non-FIPS provider has no approved-only mode, so this build always returns {@code false}.
   *
   * @return {@code true} if approved-only mode is active
   */
  public static boolean isApprovedOnlyMode () {

    return false;
  }

  /**
   * Creates the JSSE provider to register for this build, which is always {@code null} here because the non-FIPS build uses the JVM's own JSSE providers.
   *
   * @return {@code null}
   */
  public static Provider newJsseProvider () {

    return null;
  }
}
