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
package org.smallmind.nutsnbolts.email;

import java.util.Properties;
import javax.net.ssl.SSLSocketFactory;
import jakarta.mail.Session;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class ProtocolTest {

  public void testSmtpSessionCarriesHostAndPortPropertiesWithoutTls () {

    Session session = Protocol.SMTP.getSession("mail.example", 25, Authentication.NONE);
    Properties properties = session.getProperties();

    Assert.assertEquals(properties.getProperty("mail.transport.protocol"), "smtp");
    Assert.assertEquals(properties.getProperty("mail.smtp.host"), "mail.example");
    Assert.assertEquals(properties.get("mail.smtp.port"), 25);
    Assert.assertNull(properties.getProperty("mail.smtp.starttls.enable"));
    Assert.assertNull(properties.getProperty("mail.smtp.auth"));
  }

  public void testSmtpsSessionEnablesStartTls () {

    Session session = Protocol.SMTPS.getSession("mail.example", 465, Authentication.NONE);
    Properties properties = session.getProperties();

    Assert.assertEquals(properties.getProperty("mail.transport.protocol"), "smtps");
    Assert.assertEquals(properties.getProperty("mail.smtp.starttls.enable"), "true");
  }

  public void testAuthEnabledFlagWrittenWhenAuthenticatorPresent () {

    Authentication authentication = new Authentication();

    authentication.setType(AuthType.LOGIN);
    authentication.setData(new String[] {"user", "secret"});

    Session session = Protocol.SMTP.getSession("mail.example", 25, authentication);

    Assert.assertEquals(session.getProperties().getProperty("mail.smtp.auth"), "true");
  }

  public void testSecureSessionCarriesExplicitTlsSettings ()
    throws Exception {

    SSLSocketFactory socketFactory = (SSLSocketFactory)SSLSocketFactory.getDefault();
    Session session = Protocol.SMTPS.getSession("mail.example", 587, Authentication.NONE, socketFactory, new String[] {"TLSv1.3", "TLSv1.2"}, new String[] {"TLS_AES_256_GCM_SHA384", "TLS_AES_128_GCM_SHA256"});
    Properties properties = session.getProperties();

    Assert.assertSame(properties.get("mail.smtp.ssl.socketFactory"), socketFactory);
    Assert.assertEquals(properties.getProperty("mail.smtp.ssl.protocols"), "TLSv1.3 TLSv1.2");
    Assert.assertEquals(properties.getProperty("mail.smtp.ssl.ciphersuites"), "TLS_AES_256_GCM_SHA384 TLS_AES_128_GCM_SHA256");
  }

  public void testUnsetTlsSettingsLeaveDefaults () {

    Properties properties = Protocol.SMTPS.getSession("mail.example", 587, Authentication.NONE).getProperties();

    Assert.assertNull(properties.get("mail.smtp.ssl.socketFactory"));
    Assert.assertNull(properties.getProperty("mail.smtp.ssl.protocols"));
    Assert.assertNull(properties.getProperty("mail.smtp.ssl.ciphersuites"));
  }

  public void testPlainSessionIgnoresTlsSettings () {

    Properties properties = Protocol.SMTP.getSession("mail.example", 25, Authentication.NONE, (SSLSocketFactory)SSLSocketFactory.getDefault(), new String[] {"TLSv1.2"}, new String[] {"TLS_AES_256_GCM_SHA384"}).getProperties();

    Assert.assertNull(properties.get("mail.smtp.ssl.socketFactory"));
    Assert.assertNull(properties.getProperty("mail.smtp.ssl.protocols"));
    Assert.assertNull(properties.getProperty("mail.smtp.ssl.ciphersuites"));
  }
}
