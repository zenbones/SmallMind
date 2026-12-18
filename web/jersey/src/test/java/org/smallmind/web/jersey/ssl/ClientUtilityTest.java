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
package org.smallmind.web.jersey.ssl;

import java.security.Security;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Confirms {@link ClientUtility#clientBuilder} returns a usable trust-all {@link ClientBuilder} that can build a
 * client without throwing.
 */
@Test(groups = "unit")
public class ClientUtilityTest {

  @BeforeClass
  public void registerProviders () {

    if (SecurityDefaults.getJsseProviderName() != null) {
      if (Security.getProvider(BouncyCastleSupport.getProviderName()) == null) {
        Security.insertProviderAt(BouncyCastleSupport.newProvider(), 1);
      }
      if (Security.getProvider(SecurityDefaults.getJsseProviderName()) == null) {
        Security.insertProviderAt(BouncyCastleSupport.newJsseProvider(), 2);
      }
    }
  }

  public void testClientBuilderIsConfigured ()
    throws Exception {

    ClientBuilder clientBuilder = ClientUtility.clientBuilder();

    Assert.assertNotNull(clientBuilder);

    try (Client client = clientBuilder.build()) {
      Assert.assertNotNull(client);
    }
  }

  public void testSslContextComesFromFlavorJsseProvider ()
    throws Exception {

    try (Client client = ClientUtility.clientBuilder().build()) {
      if (SecurityDefaults.getJsseProviderName() == null) {
        Assert.assertNotEquals(client.getSslContext().getProvider().getName(), "BCJSSE");
      } else {
        Assert.assertEquals(client.getSslContext().getProvider().getName(), SecurityDefaults.getJsseProviderName());
      }
    }
  }
}
