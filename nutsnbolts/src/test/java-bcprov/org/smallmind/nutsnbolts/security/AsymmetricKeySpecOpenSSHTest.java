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

import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class AsymmetricKeySpecOpenSSHTest {

  public void testOpenSSHPublicKeyPrefixMatchesKeyTypeForEC ()
    throws Exception {

    String line = AsymmetricKeySpec.OPENSSH.fromKey(EncryptionUtility.generateKeyPair(AsymmetricAlgorithm.EC).getPublic());

    Assert.assertTrue(line.startsWith("ecdsa-sha2-nistp384 "), "Expected ECDSA prefix; got: " + line.substring(0, Math.min(40, line.length())));
  }

  public void testOpenSSHPublicKeyPrefixMatchesKeyTypeForEd25519 ()
    throws Exception {

    String line = AsymmetricKeySpec.OPENSSH.fromKey(EncryptionUtility.generateKeyPair(AsymmetricAlgorithm.ED25519).getPublic());

    Assert.assertTrue(line.startsWith("ssh-ed25519 "), "Expected Ed25519 prefix; got: " + line.substring(0, Math.min(40, line.length())));
  }

  public void testExplicitKeySizeSelectsEllipticCurve ()
    throws Exception {

    String line = AsymmetricKeySpec.OPENSSH.fromKey(EncryptionUtility.generateKeyPair(AsymmetricAlgorithm.EC, 256).getPublic());

    Assert.assertTrue(line.startsWith("ecdsa-sha2-nistp256 "), "Expected P-256 prefix; got: " + line.substring(0, Math.min(40, line.length())));
  }
}
