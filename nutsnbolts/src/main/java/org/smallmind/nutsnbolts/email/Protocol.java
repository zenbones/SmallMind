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
import jakarta.mail.Authenticator;
import jakarta.mail.Session;

/**
 * Enumeration of supported mail transport protocols that provides a factory method for creating pre-configured Jakarta Mail {@link Session} instances.
 */
public enum Protocol {

  SMTP("smtp", "smtp", false), SMTPS("smtps", "smtp", true);

  private final String name;
  private final String selector;
  private final boolean secure;

  Protocol (String name, String selector, boolean secure) {

    this.name = name;
    this.selector = selector;
    this.secure = secure;
  }

  /**
   * Creates a Jakarta Mail {@link Session} pre-configured with the host, port, TLS settings, and authentication appropriate for this protocol.
   *
   * @param host           mail server host name or IP address
   * @param port           mail server port number
   * @param authentication authentication strategy and credentials to apply to the session
   * @return a ready-to-use Jakarta Mail {@link Session}
   */
  public Session getSession (String host, int port, Authentication authentication) {

    return getSession(host, port, authentication, null, null, null);
  }

  /**
   * Creates a Jakarta Mail {@link Session} as {@link #getSession(String, int, Authentication)} does, and additionally applies explicit TLS settings.
   * Each setting is applied only when this protocol is secure and the argument is non-{@code null}; otherwise Jakarta Mail's own defaults remain in effect.
   * The settings are written as {@code mail.smtp.ssl.socketFactory}, {@code mail.smtp.ssl.protocols} and {@code mail.smtp.ssl.ciphersuites}, so they also govern the STARTTLS upgrade.
   * A FIPS deployment passes a socket factory from a {@code BCJSSE} context, for example one created with {@code SecurityDefaults.newSSLContext("TLS")}, together with {@code SecurityDefaults.getApprovedProtocols()} and {@code getApprovedCipherSuites()}.
   *
   * @param host            mail server host name or IP address
   * @param port            mail server port number
   * @param authentication  authentication strategy and credentials to apply to the session
   * @param sslSocketFactory the socket factory used to establish TLS, or {@code null} for Jakarta Mail's default
   * @param sslProtocols    the TLS protocol names to enable, or {@code null} for the JVM default
   * @param sslCipherSuites the cipher suite names to enable, or {@code null} for the JVM default
   * @return a ready-to-use Jakarta Mail {@link Session}
   */
  public Session getSession (String host, int port, Authentication authentication, SSLSocketFactory sslSocketFactory, String[] sslProtocols, String[] sslCipherSuites) {

    Properties properties = new Properties();
    Authenticator authenticator;

    properties.setProperty("mail.transport.protocol", name);
    properties.setProperty("mail." + selector + ".host", host);
    properties.put("mail." + selector + ".port", port);

    if (secure) {
      properties.setProperty("mail." + selector + ".starttls.enable", "true");
      if (sslSocketFactory != null) {
        properties.put("mail." + selector + ".ssl.socketFactory", sslSocketFactory);
      }
      if (sslProtocols != null) {
        properties.setProperty("mail." + selector + ".ssl.protocols", String.join(" ", sslProtocols));
      }
      if (sslCipherSuites != null) {
        properties.setProperty("mail." + selector + ".ssl.ciphersuites", String.join(" ", sslCipherSuites));
      }
    }

    if ((authenticator = authentication.getAuthenticator()) != null) {
      properties.setProperty("mail." + selector + ".auth", "true");
    }

    return Session.getInstance(properties, authenticator);
  }
}
