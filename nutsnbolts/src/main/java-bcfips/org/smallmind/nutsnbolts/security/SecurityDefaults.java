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

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * Keystore, random number and certificate verification defaults for the FIPS build ({@code bc-fips}).
 * The defaults are fixed at build time by the {@code fips} Maven property, so they always agree with the Bouncy Castle jars on the classpath.
 * The other build compiles a variant of this class with its own defaults.
 */
public final class SecurityDefaults {

  private static final String KEYSTORE_TYPE = "BCFKS";
  private static final String KEYSTORE_PROVIDER_NAME = "BCFIPS";
  private static final String KEYSTORE_FILE_SUFFIX = ".bcfks";
  private static final String[] APPROVED_PROTOCOLS = {"TLSv1.3", "TLSv1.2"};
  private static final String[] APPROVED_CIPHER_SUITES = {
    "TLS_AES_256_GCM_SHA384",
    "TLS_AES_128_GCM_SHA256",
    "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
    "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
    "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
    "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"
  };
  private static final String JSSE_PROVIDER_NAME = "BCJSSE";

  private SecurityDefaults () {

  }

  /**
   * Returns the type of keystore this build writes: {@code "BCFKS"}.
   *
   * @return the keystore type
   */
  public static String getKeyStoreType () {

    return KEYSTORE_TYPE;
  }

  /**
   * Returns the file name suffix for keystores of {@link #getKeyStoreType()}: {@code ".bcfks"}.
   *
   * @return the keystore file suffix, including the leading dot
   */
  public static String getKeyStoreFileSuffix () {

    return KEYSTORE_FILE_SUFFIX;
  }

  /**
   * Returns the keystore type used when a caller supplies none, for example to verify class signatures: {@code "BCFKS"}.
   *
   * @return the default keystore type
   */
  public static String getDefaultKeyStoreType () {

    return KEYSTORE_TYPE;
  }

  /**
   * Creates an empty, unloaded keystore of {@link #getKeyStoreType()} from the {@code BCFIPS} provider.
   * In this build the keystore is a {@code BCFKS} keystore, which only {@code BCFIPS} offers, so that provider must be registered.
   *
   * @return a new, unloaded {@link KeyStore}
   * @throws KeyStoreException       if the keystore type cannot be instantiated
   * @throws NoSuchProviderException if the {@code BCFIPS} provider is not registered
   */
  public static KeyStore newKeyStore ()
    throws KeyStoreException, NoSuchProviderException {

    return KeyStore.getInstance(KEYSTORE_TYPE, KEYSTORE_PROVIDER_NAME);
  }

  /**
   * Creates an empty, unloaded keystore for holding trusted certificates in memory.
   * In this build the store is a {@code BCFKS} keystore from the {@code BCFIPS} provider, which must be registered.
   *
   * @return a new, unloaded {@link KeyStore}
   * @throws KeyStoreException if the keystore cannot be instantiated
   */
  public static KeyStore newTrustStore ()
    throws KeyStoreException {

    try {
      return KeyStore.getInstance(KEYSTORE_TYPE, KEYSTORE_PROVIDER_NAME);
    } catch (NoSuchProviderException noSuchProviderException) {
      throw new KeyStoreException("Security provider(" + KEYSTORE_PROVIDER_NAME + ") is not registered", noSuchProviderException);
    }
  }

  /**
   * Creates the {@link SecureRandom} used to generate salts.
   * In this build it is the default {@link SecureRandom}, which draws from the first registered provider, the {@code BCFIPS} DRBG when that provider is first.
   *
   * @return a new {@link SecureRandom}
   * @throws NoSuchAlgorithmException if the generator is unavailable
   */
  public static SecureRandom newSecureRandom ()
    throws NoSuchAlgorithmException {

    return new SecureRandom();
  }

  /**
   * Verifies that {@code certificate} was signed with the private key matching {@code publicKey}.
   * In this build the verification is performed by the {@code BCFIPS} provider, which must be registered.
   *
   * @param certificate the certificate to verify
   * @param publicKey   the public key of the signer
   * @throws GeneralSecurityException if the certificate does not verify or the verification cannot be performed
   */
  public static void verify (Certificate certificate, PublicKey publicKey)
    throws GeneralSecurityException {

    certificate.verify(publicKey, KEYSTORE_PROVIDER_NAME);
  }

  /**
   * Returns the name of the JSSE provider this build selects for TLS: {@code "BCJSSE"}.
   *
   * @return the JSSE provider name
   */
  public static String getJsseProviderName () {

    return JSSE_PROVIDER_NAME;
  }

  /**
   * Creates an {@link SSLContext} for the given protocol.
   * In this build the context comes from the {@code BCJSSE} provider, which the application registers with the {@code BCFIPS} provider as its cryptographic provider.
   *
   * @param protocol the protocol name, for example {@code "TLS"}
   * @return a new, uninitialized {@link SSLContext}
   * @throws NoSuchAlgorithmException if the protocol or the JSSE provider is unavailable
   */
  public static SSLContext newSSLContext (String protocol)
    throws NoSuchAlgorithmException {

    try {
      return SSLContext.getInstance(protocol, JSSE_PROVIDER_NAME);
    } catch (NoSuchProviderException noSuchProviderException) {
      throw new NoSuchAlgorithmException("Security provider(" + JSSE_PROVIDER_NAME + ") is not registered", noSuchProviderException);
    }
  }

  /**
   * Creates a {@link TrustManagerFactory} for validating peer certificates.
   * In this build the factory is the {@code PKIX} factory from the {@code BCJSSE} provider.
   *
   * @return a new, uninitialized {@link TrustManagerFactory}
   * @throws NoSuchAlgorithmException if the algorithm or the JSSE provider is unavailable
   */
  public static TrustManagerFactory newTrustManagerFactory ()
    throws NoSuchAlgorithmException {

    try {
      return TrustManagerFactory.getInstance("PKIX", JSSE_PROVIDER_NAME);
    } catch (NoSuchProviderException noSuchProviderException) {
      throw new NoSuchAlgorithmException("Security provider(" + JSSE_PROVIDER_NAME + ") is not registered", noSuchProviderException);
    }
  }

  /**
   * Returns the TLS protocol names a server or client should enable for this build: {@code TLSv1.3} and {@code TLSv1.2}.
   * The caller applies them explicitly, for example through {@code SSLParameters.setProtocols} or a container's include-protocols setting.
   *
   * @return a new array of protocol names
   */
  public static String[] getApprovedProtocols () {

    return APPROVED_PROTOCOLS.clone();
  }

  /**
   * Returns the TLS cipher suite names a server or client should enable for this build.
   * The list holds AES-GCM suites only, with ephemeral elliptic-curve key exchange for TLS 1.2, and every entry is supported by the {@code BCJSSE} provider.
   * The caller applies them explicitly, for example through {@code SSLParameters.setCipherSuites} or a container's include-cipher-suites setting.
   *
   * @return a new array of cipher suite names
   */
  public static String[] getApprovedCipherSuites () {

    return APPROVED_CIPHER_SUITES.clone();
  }
}
