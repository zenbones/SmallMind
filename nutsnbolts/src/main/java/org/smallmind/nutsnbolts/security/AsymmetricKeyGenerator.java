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

import java.io.IOException;
import java.security.KeyPair;
import java.security.NoSuchAlgorithmException;

/**
 * Command-line utility that generates an asymmetric key pair and prints it in standard PEM formats.
 */
public class AsymmetricKeyGenerator {

  /**
   * Generates a key pair for the named algorithm and writes the public key and the private key in PKCS8 PEM format to standard output.
   * The public key is written as a single-line OpenSSH key (e.g., {@code ssh-rsa AAAA...}) in the non-FIPS build,
   * and as an X.509 PEM block in the FIPS build, which has no OpenSSH key support.
   *
   * @param args a single-element array whose first element is the {@link AsymmetricAlgorithm} name (e.g., {@code RSA})
   * @throws IOException                   if key encoding fails
   * @throws NoSuchAlgorithmException      if the requested algorithm is not available in the current JVM
   * @throws InappropriateKeySpecException if the generated key cannot be serialized in the expected spec format
   */
  public static void main (String... args)
    throws IOException, NoSuchAlgorithmException, InappropriateKeySpecException {

    KeyPair keyPair = EncryptionUtility.generateKeyPair(AsymmetricAlgorithm.valueOf(args[0].toUpperCase()));

    System.out.println(OpenSSHKeyCodec.publicKeySpec().fromKey(keyPair.getPublic()));
    System.out.println(AsymmetricKeySpec.PKCS8.fromKey(keyPair.getPrivate()));
  }
}
