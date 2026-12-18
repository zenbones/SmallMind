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
package org.smallmind.quorum.namespace.backingStore.ldap;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import javax.net.SocketFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.smallmind.nutsnbolts.security.SecurityDefaults;

/**
 * Socket factory for the JNDI LDAP provider that creates its TLS sockets from {@link SecurityDefaults}.
 * <p>
 * The provider accepts a socket factory only as a class name in {@code java.naming.ldap.factory.socket}, and instantiates it through a static {@code getDefault()} method.
 * Name this class in {@link org.smallmind.quorum.namespace.backingStore.NamingConnectionDetails#setSocketFactoryClassName(String)} to have LDAPS connections use the flavor's JSSE provider, which is {@code BCJSSE} in the FIPS build.
 * Every socket is limited to {@link SecurityDefaults#getApprovedProtocols()} and {@link SecurityDefaults#getApprovedCipherSuites()}, which are {@code null}, meaning the JVM defaults, in the non-FIPS build.
 * <p>
 * The context is created once, on first use, with the JSSE provider's default key and trust managers. Server certificates are therefore validated against the trust store named by the
 * {@code javax.net.ssl.trustStore}, {@code javax.net.ssl.trustStorePassword} and {@code javax.net.ssl.trustStoreType} system properties, which in the FIPS build must name a {@code BCFKS} store.
 */
public class SecurityDefaultsSocketFactory extends SSLSocketFactory {

  private final SSLSocketFactory delegate;

  private SecurityDefaultsSocketFactory (SSLSocketFactory delegate) {

    this.delegate = delegate;
  }

  /**
   * Returns the shared factory, as the JNDI provider requires.
   *
   * @return a socket factory whose sockets come from the flavor's JSSE provider
   * @throws IllegalStateException if the TLS context cannot be created, for example because the FIPS build has no registered {@code BCJSSE} provider
   */
  public static SocketFactory getDefault () {

    return Holder.INSTANCE;
  }

  private static SSLSocket configure (Socket socket) {

    SSLSocket sslSocket = (SSLSocket)socket;

    if (SecurityDefaults.getApprovedProtocols() != null) {
      sslSocket.setEnabledProtocols(SecurityDefaults.getApprovedProtocols());
    }
    if (SecurityDefaults.getApprovedCipherSuites() != null) {
      sslSocket.setEnabledCipherSuites(SecurityDefaults.getApprovedCipherSuites());
    }

    return sslSocket;
  }

  @Override
  public String[] getDefaultCipherSuites () {

    return delegate.getDefaultCipherSuites();
  }

  @Override
  public String[] getSupportedCipherSuites () {

    return delegate.getSupportedCipherSuites();
  }

  @Override
  public Socket createSocket ()
    throws IOException {

    return configure(delegate.createSocket());
  }

  @Override
  public Socket createSocket (Socket socket, String host, int port, boolean autoClose)
    throws IOException {

    return configure(delegate.createSocket(socket, host, port, autoClose));
  }

  @Override
  public Socket createSocket (String host, int port)
    throws IOException {

    return configure(delegate.createSocket(host, port));
  }

  @Override
  public Socket createSocket (String host, int port, InetAddress localHost, int localPort)
    throws IOException {

    return configure(delegate.createSocket(host, port, localHost, localPort));
  }

  @Override
  public Socket createSocket (InetAddress host, int port)
    throws IOException {

    return configure(delegate.createSocket(host, port));
  }

  @Override
  public Socket createSocket (InetAddress address, int port, InetAddress localAddress, int localPort)
    throws IOException {

    return configure(delegate.createSocket(address, port, localAddress, localPort));
  }

  private static class Holder {

    private static final SecurityDefaultsSocketFactory INSTANCE = create();

    private static SecurityDefaultsSocketFactory create () {

      try {

        SSLContext sslContext = SecurityDefaults.newSSLContext("TLS");

        sslContext.init(null, null, null);

        return new SecurityDefaultsSocketFactory(sslContext.getSocketFactory());
      } catch (GeneralSecurityException generalSecurityException) {
        throw new IllegalStateException(generalSecurityException);
      }
    }
  }
}
