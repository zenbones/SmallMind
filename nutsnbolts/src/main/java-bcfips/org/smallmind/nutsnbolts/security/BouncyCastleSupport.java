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
import java.security.Security;
import org.bouncycastle.crypto.CryptoServicesRegistrar;
import org.bouncycastle.jcajce.provider.BouncyCastleFipsProvider;

/**
 * Names and constructs the Bouncy Castle JCA provider for the FIPS build ({@code bc-fips}).
 * The provider is fixed at build time by the {@code fips} Maven property, so the name and the instance always agree with the jars on the classpath.
 * The other build compiles a variant of this class for its own provider.
 */
public final class BouncyCastleSupport {

  private static final String PROVIDER_NAME = "BCFIPS";

  private BouncyCastleSupport () {

  }

  /**
   * Returns the registered JCA name of the Bouncy Castle provider in this build: {@code "BCFIPS"}.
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
   * @return a new {@link BouncyCastleFipsProvider}
   */
  public static Provider newProvider () {

    return new BouncyCastleFipsProvider();
  }

  /**
   * Reports whether the Bouncy Castle provider is running in approved-only mode.
   * In this build it reflects {@code CryptoServicesRegistrar.isInApprovedOnlyMode()}, which is switched on at JVM startup with {@code -Dorg.bouncycastle.fips.approved_only=true}.
   *
   * @return {@code true} if approved-only mode is active
   */
  public static boolean isApprovedOnlyMode () {

    return CryptoServicesRegistrar.isInApprovedOnlyMode();
  }

  /**
   * Creates a new, unregistered {@code BouncyCastleJsseProvider} in FIPS mode, backed by the provider that {@link #newProvider()} creates.
   * The {@code bctls-fips} jar is not a dependency of this module, so the application supplies it and the provider is created by name.
   * The caller owns registration, for example {@code Security.addProvider(BouncyCastleSupport.newJsseProvider())}.
   *
   * @return a new JSSE provider named {@code BCJSSE}
   * @throws IllegalStateException if the {@code bctls-fips} jar is not on the class path or the provider cannot be created
   */
  public static Provider newJsseProvider () {

    Provider cryptoProvider = Security.getProvider(PROVIDER_NAME);

    try {
      return (Provider)Class.forName("org.bouncycastle.jsse.provider.BouncyCastleJsseProvider").getConstructor(boolean.class, Provider.class).newInstance(true, (cryptoProvider != null) ? cryptoProvider : newProvider());
    } catch (ReflectiveOperationException reflectiveOperationException) {
      throw new IllegalStateException("The BCJSSE provider requires the bctls-fips jar on the class path", reflectiveOperationException);
    }
  }
}
