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
package org.smallmind.web.http.apache;

import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.smallmind.nutsnbolts.ssl.NaiveTrustManager;

/**
 * How {@link HttpClient} validates the certificate chain that a server presents.
 * Both modes create their {@link SSLContext} from {@link SecurityDefaults#newSSLContext(String)}, so in the FIPS flavor the {@code BCJSSE} provider must be registered first.
 */
public enum TrustMode {

  /**
   * Accepts every server certificate chain, which is the default. This is not FIPS-compliant.
   */
  ALL {
    @Override
    public SSLContext newSSLContext ()
      throws NoSuchAlgorithmException, KeyManagementException {

      SSLContext sslContext = SecurityDefaults.newSSLContext("TLS");

      sslContext.init(null, new TrustManager[] {new NaiveTrustManager()}, new SecureRandom());

      return sslContext;
    }
  },

  /**
   * Validates server certificates against the platform trust store, which is the store named by the {@code javax.net.ssl.trustStore},
   * {@code javax.net.ssl.trustStorePassword} and {@code javax.net.ssl.trustStoreType} system properties, or the JVM's default store when they are unset.
   * The store is read when the context is created. In the FIPS flavor it must be a {@code BCFKS} store, because the JDK's default {@code cacerts} is a JKS file that BCFIPS cannot read.
   */
  PLATFORM {
    @Override
    public SSLContext newSSLContext ()
      throws NoSuchAlgorithmException, KeyManagementException {

      SSLContext sslContext = SecurityDefaults.newSSLContext("TLS");

      sslContext.init(null, null, new SecureRandom());

      return sslContext;
    }
  };

  /**
   * Creates an initialized TLS context that applies this trust mode.
   *
   * @return a new, initialized TLS context
   * @throws NoSuchAlgorithmException if the TLS context is not available from the flavor's provider
   * @throws KeyManagementException   if the context fails to initialize
   */
  public abstract SSLContext newSSLContext ()
    throws NoSuchAlgorithmException, KeyManagementException;
}
