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

import java.util.Arrays;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.smallmind.nutsnbolts.ssl.JsseTestSupport;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class SecurityDefaultsTlsTest {

  @BeforeClass
  public void registerProviders () {

    JsseTestSupport.register();
  }

  public void testSslContextComesFromFlavorProvider ()
    throws Exception {

    SSLContext context = SecurityDefaults.newSSLContext("TLS");

    Assert.assertEquals(SecurityDefaults.getJsseProviderName(), "BCJSSE");
    Assert.assertEquals(context.getProvider().getName(), "BCJSSE");
  }

  public void testTrustManagerFactoryComesFromFlavorProvider ()
    throws Exception {

    TrustManagerFactory factory = SecurityDefaults.newTrustManagerFactory();

    Assert.assertEquals(factory.getProvider().getName(), "BCJSSE");
    Assert.assertEquals(factory.getAlgorithm(), "PKIX");
  }

  public void testApprovedProtocolsAndCipherSuitesAreSupportedByTheJsseProvider ()
    throws Exception {

    SSLContext context = SecurityDefaults.newSSLContext("TLS");
    List<String> supportedProtocols;
    List<String> supportedCipherSuites;

    context.init(null, null, null);
    supportedProtocols = Arrays.asList(context.getSupportedSSLParameters().getProtocols());
    supportedCipherSuites = Arrays.asList(context.getSupportedSSLParameters().getCipherSuites());

    Assert.assertEquals(SecurityDefaults.getApprovedProtocols(), new String[] {"TLSv1.3", "TLSv1.2"});
    Assert.assertTrue(supportedProtocols.containsAll(Arrays.asList(SecurityDefaults.getApprovedProtocols())), "unsupported protocol in " + Arrays.toString(SecurityDefaults.getApprovedProtocols()));
    Assert.assertFalse(SecurityDefaults.getApprovedCipherSuites().length == 0);
    Assert.assertTrue(supportedCipherSuites.containsAll(Arrays.asList(SecurityDefaults.getApprovedCipherSuites())), "unsupported cipher suite in " + Arrays.toString(SecurityDefaults.getApprovedCipherSuites()));
  }

  public void testApprovedArraysAreCopies () {

    SecurityDefaults.getApprovedProtocols()[0] = "changed";
    SecurityDefaults.getApprovedCipherSuites()[0] = "changed";

    Assert.assertEquals(SecurityDefaults.getApprovedProtocols()[0], "TLSv1.3");
    Assert.assertNotEquals(SecurityDefaults.getApprovedCipherSuites()[0], "changed");
  }
}
