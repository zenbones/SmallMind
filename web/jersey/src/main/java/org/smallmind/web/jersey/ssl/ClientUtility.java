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

import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import jakarta.ws.rs.client.ClientBuilder;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.smallmind.nutsnbolts.ssl.NaiveHostNameVerifier;
import org.smallmind.nutsnbolts.ssl.NaiveTrustManager;

/**
 * Utility class for building JAX-RS clients that accept all TLS certificates and host names without verification.
 */
public class ClientUtility {

  /**
   * Creates a {@link ClientBuilder} configured with a trust-all {@link SSLContext} and a permissive hostname verifier.
   * The context comes from {@link SecurityDefaults#newSSLContext(String)}, so in the FIPS flavor the {@code BCJSSE} provider must already be registered.
   * The trust-all behavior is not FIPS-compliant. It also replaces the JVM-wide default {@code HttpsURLConnection} socket factory.
   *
   * @return a client builder ready to build SSL-permissive clients
   * @throws NoSuchAlgorithmException if the TLS algorithm is not available in the current JVM
   * @throws KeyManagementException   if the SSL context fails to initialize
   */
  public static ClientBuilder clientBuilder ()
    throws NoSuchAlgorithmException, KeyManagementException {

    SSLContext ctx = SecurityDefaults.newSSLContext("TLS");

    ctx.init(null, new TrustManager[] {new NaiveTrustManager()}, new SecureRandom());

    HttpsURLConnection.setDefaultSSLSocketFactory(ctx.getSocketFactory());

    ClientBuilder clientBuilder = ClientBuilder.newBuilder();

    clientBuilder.sslContext(ctx);
    clientBuilder.hostnameVerifier(new NaiveHostNameVerifier());

    return clientBuilder;
  }
}
