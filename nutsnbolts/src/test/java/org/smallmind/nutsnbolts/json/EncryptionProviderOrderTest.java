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
package org.smallmind.nutsnbolts.json;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.Provider;
import java.security.Security;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Runs {@link Encryption#AES} with the flavor's Bouncy Castle provider ahead of the JDK providers, as a FIPS deployment orders them.
 * Under {@code -Dorg.bouncycastle.fips.approved_only=true} this is the configuration that rejects an externally supplied GCM IV.
 */
@Test(groups = "unit")
public class EncryptionProviderOrderTest {

  private Provider provider;
  private boolean addedByTest;

  @BeforeClass
  public void placeProviderFirst () {

    provider = Security.getProvider(BouncyCastleSupport.getProviderName());
    if (provider == null) {
      provider = BouncyCastleSupport.newProvider();
      addedByTest = true;
    } else {
      Security.removeProvider(BouncyCastleSupport.getProviderName());
    }
    Security.insertProviderAt(provider, 1);
  }

  @AfterClass(alwaysRun = true)
  public void restoreProvider () {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    if (!addedByTest) {
      Security.addProvider(provider);
    }
  }

  public void testCipherComesFromTheFlavorProvider ()
    throws Exception {

    Assert.assertEquals(Cipher.getInstance("AES/GCM/NoPadding").getProvider().getName(), BouncyCastleSupport.getProviderName());
  }

  public void testAesRoundTripWithTheFlavorProviderFirst ()
    throws Exception {

    KeyGenerator keyGenerator = KeyGenerator.getInstance("AES");

    keyGenerator.init(256);

    Key key = keyGenerator.generateKey();
    byte[] plain = "top-secret".getBytes(StandardCharsets.UTF_8);
    byte[] first = Encryption.AES.encrypt(key, plain);
    byte[] second = Encryption.AES.encrypt(key, plain);

    Assert.assertEquals(first.length, 12 + plain.length + 16);
    Assert.assertNotEquals(first, second);
    Assert.assertEquals(Encryption.AES.decrypt(key, first), plain);
  }
}
