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
package org.smallmind.web.grizzly;

import org.smallmind.nutsnbolts.lang.SecureStore;

/**
 * Value object carrying all SSL/TLS configuration needed to create a secure Grizzly listener.
 */
public class SSLInfo {

  private SecureStore keySecureStore;
  private SecureStore trustSecureStore;
  private boolean requireClientAuth = false;
  private boolean proxyMode = false;
  private int port = 443;
  private String keyStoreType;
  private String keyStoreProvider;
  private String trustStoreType;
  private String trustStoreProvider;
  private String sslProvider;
  private String[] includeProtocols;
  private String[] includeCipherSuites;

  /**
   * Returns the HTTPS listener port.
   *
   * @return port number
   */
  public int getPort () {

    return port;
  }

  /**
   * Sets the HTTPS listener port.
   *
   * @param port port number to bind
   */
  public void setPort (int port) {

    this.port = port;
  }

  /**
   * Returns the secure store containing the server's private key and certificate chain.
   *
   * @return key secure store, or {@code null} if not set
   */
  public SecureStore getKeySecureStore () {

    return keySecureStore;
  }

  /**
   * Sets the secure store containing the server's private key and certificate chain.
   *
   * @param keySecureStore keystore with server credentials
   */
  public void setKeySecureStore (SecureStore keySecureStore) {

    this.keySecureStore = keySecureStore;
  }

  /**
   * Returns the secure store containing trusted CA certificates.
   *
   * @return trust secure store, or {@code null} if not set
   */
  public SecureStore getTrustSecureStore () {

    return trustSecureStore;
  }

  /**
   * Sets the secure store containing trusted CA certificates.
   *
   * @param trustSecureStore trust store defining accepted certificates
   */
  public void setTrustSecureStore (SecureStore trustSecureStore) {

    this.trustSecureStore = trustSecureStore;
  }

  /**
   * Returns whether mutual TLS client authentication is required.
   *
   * @return {@code true} when client certificates are required
   */
  public boolean isRequireClientAuth () {

    return requireClientAuth;
  }

  /**
   * Enables or disables mutual TLS client authentication.
   *
   * @param requireClientAuth {@code true} to require client certificates
   */
  public void setRequireClientAuth (boolean requireClientAuth) {

    this.requireClientAuth = requireClientAuth;
  }

  /**
   * Returns whether an upstream proxy is trusted to inject client-auth headers.
   *
   * @return {@code true} when proxy mode is active
   */
  public boolean isProxyMode () {

    return proxyMode;
  }

  /**
   * Sets whether an upstream proxy handles client authentication and forwards identity headers.
   *
   * @param proxyMode {@code true} to trust forwarded auth headers from a proxy
   */
  public void setProxyMode (boolean proxyMode) {

    this.proxyMode = proxyMode;
  }

  /**
   * Returns the keystore type, for example {@code BCFKS}.
   *
   * @return the configured value, or {@code null} to use the Grizzly default store type (JKS)
   */
  public String getKeyStoreType () {

    return keyStoreType;
  }

  /**
   * Sets the keystore type, for example {@code BCFKS}.
   * Leaving this unset ({@code null}) uses the Grizzly default store type (JKS).
   *
   * @param keyStoreType the value to apply
   */
  public void setKeyStoreType (String keyStoreType) {

    this.keyStoreType = keyStoreType;
  }

  /**
   * Returns the name of the security provider that supplies the keystore implementation, for example {@code BCFIPS}.
   *
   * @return the configured value, or {@code null} to use the Grizzly default (first provider supporting the type)
   */
  public String getKeyStoreProvider () {

    return keyStoreProvider;
  }

  /**
   * Sets the name of the security provider that supplies the keystore implementation, for example {@code BCFIPS}.
   * Leaving this unset ({@code null}) uses the Grizzly default (first provider supporting the type).
   *
   * @param keyStoreProvider the value to apply
   */
  public void setKeyStoreProvider (String keyStoreProvider) {

    this.keyStoreProvider = keyStoreProvider;
  }

  /**
   * Returns the truststore type, for example {@code BCFKS}.
   *
   * @return the configured value, or {@code null} to use the Grizzly default store type (JKS)
   */
  public String getTrustStoreType () {

    return trustStoreType;
  }

  /**
   * Sets the truststore type, for example {@code BCFKS}.
   * Leaving this unset ({@code null}) uses the Grizzly default store type (JKS).
   *
   * @param trustStoreType the value to apply
   */
  public void setTrustStoreType (String trustStoreType) {

    this.trustStoreType = trustStoreType;
  }

  /**
   * Returns the name of the security provider that supplies the truststore implementation, for example {@code BCFIPS}.
   *
   * @return the configured value, or {@code null} to use the Grizzly default (first provider supporting the type)
   */
  public String getTrustStoreProvider () {

    return trustStoreProvider;
  }

  /**
   * Sets the name of the security provider that supplies the truststore implementation, for example {@code BCFIPS}.
   * Leaving this unset ({@code null}) uses the Grizzly default (first provider supporting the type).
   *
   * @param trustStoreProvider the value to apply
   */
  public void setTrustStoreProvider (String trustStoreProvider) {

    this.trustStoreProvider = trustStoreProvider;
  }

  /**
   * Returns the name of the JSSE provider used to create the SSL context and its key and trust manager factories, for example {@code BCJSSE}.
   *
   * @return the configured value, or {@code null} to use the Grizzly default (the first registered JSSE provider)
   */
  public String getSslProvider () {

    return sslProvider;
  }

  /**
   * Sets the name of the JSSE provider used to create the SSL context and its key and trust manager factories, for example {@code BCJSSE}.
   * Leaving this unset ({@code null}) uses the Grizzly default (the first registered JSSE provider).
   *
   * @param sslProvider the value to apply
   */
  public void setSslProvider (String sslProvider) {

    this.sslProvider = sslProvider;
  }

  /**
   * Returns the TLS protocol names to enable, for example {@code TLSv1.2} and {@code TLSv1.3}.
   *
   * @return the configured value, or {@code null} to use the JVM default protocol selection
   */
  public String[] getIncludeProtocols () {

    return includeProtocols;
  }

  /**
   * Sets the TLS protocol names to enable, for example {@code TLSv1.2} and {@code TLSv1.3}.
   * Leaving this unset ({@code null}) uses the JVM default protocol selection.
   *
   * @param includeProtocols the value to apply
   */
  public void setIncludeProtocols (String[] includeProtocols) {

    this.includeProtocols = includeProtocols;
  }

  /**
   * Returns the cipher suite names to enable, as an explicit allow-list.
   *
   * @return the configured value, or {@code null} to use the JVM default cipher suite selection
   */
  public String[] getIncludeCipherSuites () {

    return includeCipherSuites;
  }

  /**
   * Sets the cipher suite names to enable, as an explicit allow-list.
   * Leaving this unset ({@code null}) uses the JVM default cipher suite selection.
   *
   * @param includeCipherSuites the value to apply
   */
  public void setIncludeCipherSuites (String[] includeCipherSuites) {

    this.includeCipherSuites = includeCipherSuites;
  }
}
