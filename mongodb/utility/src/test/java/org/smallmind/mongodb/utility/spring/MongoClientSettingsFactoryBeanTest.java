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
package org.smallmind.mongodb.utility.spring;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.Security;
import java.util.Base64;
import javax.net.ssl.SSLContext;
import com.mongodb.MongoClientSettings;
import com.mongodb.ServerAddress;
import org.smallmind.nutsnbolts.resource.Resource;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class MongoClientSettingsFactoryBeanTest {

  private static final String CERTIFICATE_BASE64 =
    "MIIDDTCCAfWgAwIBAgIUNfj5M02gyi9AXpMJmBl3KKp5tFcwDQYJKoZIhvcNAQELBQAwFTETMBEGA1UEAwwKbW9uZ2" +
    "8tdGVzdDAgFw0yNjEyMTgwMjQ4MDVaGA8yMTI2MTEyNDAyNDgwNVowFTETMBEGA1UEAwwKbW9uZ28tdGVzdDCCASIw" +
    "DQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAJhXeoQcX8aVTdOnJbTGIZQxHTaSd8JhFCclbDqXI3OEHB2dgjt5/Q" +
    "C/CFhd8Zl8+zhwl9FIcUQdGMCuUEsD/NCtQr5lXnIztB6q+yJ04BBv3wG8UXM/ARiqRwzQakepnBH0XqH0leUhEGN6" +
    "lvqzseGdcxQZGgYIhIRzhC4S0fxOK4xL8EAtpMD3kNBXOajni43Mo6qfpbPeNWMBAdywhTy0cdpHncEPYjcre+ZfDp" +
    "EIirNwNgkWY8WkhElJyZjUUWqfcNAsgtCIOg3sNSnPrFHBMJFTkS85Bza1qeNniacWkMXtVSzDHkNkEi95sCd2Vb29" +
    "Fe2cBg8PsJgRL/Wrf3MCAwEAAaNTMFEwHQYDVR0OBBYEFFdRbtXYVzC89QGVA8D3FP/MdVbjMB8GA1UdIwQYMBaAFF" +
    "dRbtXYVzC89QGVA8D3FP/MdVbjMA8GA1UdEwEB/wQFMAMBAf8wDQYJKoZIhvcNAQELBQADggEBABisqNl/gCGlNkdV" +
    "HcIo9JKejkDi1XM6QhonDb4gVpI/j+pX33CpgrR1k4MQTaPPUIQmwuY51Ak4dXUgCgxTxWcginFbwkckEnXexkaNBe" +
    "qyG9yZS2ocRsCh9gUQnUXYRc+cXIj4rMtcO+OSnvi0GPiDX1iSJ8NMz1nYI1eDiLvQYpakCOfVwUFjeJjZ9CHFHPR0" +
    "yEV4hKS7gWAy2qS/rxunfBNKZEmndfYK79nIn60fKsNrhEJo7oohF/6Hoo1evW4kjB0KdCocn6mXIsJ7clgQ+gCDqe" +
    "YIZqzx9WUUuAZvFp/CkG45vMJ9C/cqoCMfPCzn9IgfwEHUXVXmWUl1xxU=";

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

  public void testTrustCertificateBuildsSslContextFromFlavorJsseProvider ()
    throws Exception {

    MongoClientSettingsFactoryBean bean = new MongoClientSettingsFactoryBean();

    bean.setServerAddresses(new ServerAddress[] {new ServerAddress("localhost", 27017)});

    bean.setSslEnabled(true);
    bean.setCertResource(new BytesResource(Base64.getDecoder().decode(CERTIFICATE_BASE64)));
    bean.afterPropertiesSet();

    MongoClientSettings settings = bean.getObject();
    SSLContext sslContext = settings.getSslSettings().getContext();

    Assert.assertTrue(settings.getSslSettings().isEnabled());
    Assert.assertNotNull(sslContext);

    if (SecurityDefaults.getJsseProviderName() == null) {
      Assert.assertNotEquals(sslContext.getProvider().getName(), "BCJSSE");
    } else {
      Assert.assertEquals(sslContext.getProvider().getName(), SecurityDefaults.getJsseProviderName());
    }
  }

  public void testWithoutCertificateLeavesDriverDefaultSslContext ()
    throws Exception {

    MongoClientSettingsFactoryBean bean = new MongoClientSettingsFactoryBean();

    bean.setServerAddresses(new ServerAddress[] {new ServerAddress("localhost", 27017)});

    bean.afterPropertiesSet();

    Assert.assertNull(bean.getObject().getSslSettings().getContext());
  }

  private static class BytesResource implements Resource {

    private final byte[] bytes;

    private BytesResource (byte[] bytes) {

      this.bytes = bytes;
    }

    @Override
    public String getIdentifier () {

      return "bytes:test";
    }

    @Override
    public String getScheme () {

      return "bytes";
    }

    @Override
    public String getPath () {

      return "test";
    }

    @Override
    public InputStream getInputStream () {

      return new ByteArrayInputStream(bytes);
    }
  }
}
