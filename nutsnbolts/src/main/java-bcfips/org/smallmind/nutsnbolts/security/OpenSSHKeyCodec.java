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

import java.security.Key;
import java.security.spec.KeySpec;

/**
 * OpenSSH key conversion for the FIPS build ({@code bc-fips}), which provides no OpenSSH key utilities. Both operations throw {@link UnsupportedOperationException}.
 * Selected at build time when the {@code fips} property is {@code true}; the non-FIPS build compiles a variant that performs the conversion.
 */
final class OpenSSHKeyCodec {

  private static final String UNAVAILABLE = "BC-FIPS does not support OpenSSH key ";

  private OpenSSHKeyCodec () {

  }

  /**
   * @return the spec used to print public keys from {@link AsymmetricKeyGenerator}, which is X.509 in this build because OpenSSH is unsupported
   */
  static AsymmetricKeySpec publicKeySpec () {

    return AsymmetricKeySpec.X509;
  }

  static String fromKey (Key key) {

    throw new UnsupportedOperationException(UNAVAILABLE + "encoding");
  }

  static KeySpec constructKeySpec (AsymmetricKeyType type, String raw) {

    throw new UnsupportedOperationException(UNAVAILABLE + "decoding");
  }
}
