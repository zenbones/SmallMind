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
 * Keystore, random number and certificate verification defaults for the non-FIPS build ({@code bcprov-jdk18on}).
 * The defaults are fixed at build time by the {@code fips} Maven property, so they always agree with the Bouncy Castle jars on the classpath.
 * The other build compiles a variant of this class with its own defaults.
 */
public final class SecurityDefaults {

  private static final String KEYSTORE_TYPE = "JKS";
  private static final String KEYSTORE_PROVIDER_NAME = "SUN";
  private static final String KEYSTORE_FILE_SUFFIX = ".jks";

  private SecurityDefaults () {

  }

  /**
   * Returns the type of keystore this build writes: {@code "JKS"}.
   *
   * @return the keystore type
   */
  public static String getKeyStoreType () {

    return KEYSTORE_TYPE;
  }

  /**
   * Returns the file name suffix for keystores of {@link #getKeyStoreType()}: {@code ".jks"}.
   *
   * @return the keystore file suffix, including the leading dot
   */
  public static String getKeyStoreFileSuffix () {

    return KEYSTORE_FILE_SUFFIX;
  }

  /**
   * Returns the keystore type used when a caller supplies none, for example to verify class signatures: the platform default, {@code KeyStore.getDefaultType()}.
   *
   * @return the default keystore type
   */
  public static String getDefaultKeyStoreType () {

    return KeyStore.getDefaultType();
  }

  /**
   * Creates an empty, unloaded keystore of {@link #getKeyStoreType()} from the {@code SUN} provider.
   * In this build the keystore comes from the JDK {@code SUN} provider.
   *
   * @return a new, unloaded {@link KeyStore}
   * @throws KeyStoreException       if the keystore type cannot be instantiated
   * @throws NoSuchProviderException if the {@code SUN} provider is not registered
   */
  public static KeyStore newKeyStore ()
    throws KeyStoreException, NoSuchProviderException {

    return KeyStore.getInstance(KEYSTORE_TYPE, KEYSTORE_PROVIDER_NAME);
  }

  /**
   * Creates an empty, unloaded keystore for holding trusted certificates in memory.
   * In this build the store is of the JVM default type, {@code KeyStore.getDefaultType()}, from the first provider that offers it.
   *
   * @return a new, unloaded {@link KeyStore}
   * @throws KeyStoreException if the keystore cannot be instantiated
   */
  public static KeyStore newTrustStore ()
    throws KeyStoreException {

    return KeyStore.getInstance(KeyStore.getDefaultType());
  }

  /**
   * Creates the {@link SecureRandom} used to generate salts.
   * In this build it is a {@code SHA1PRNG} instance that has been forced to seed itself.
   *
   * @return a new {@link SecureRandom}
   * @throws NoSuchAlgorithmException if the generator is unavailable
   */
  public static SecureRandom newSecureRandom ()
    throws NoSuchAlgorithmException {

    SecureRandom secureRandom = SecureRandom.getInstance("SHA1PRNG");

    // force the instance to seed itself
    secureRandom.nextBytes(new byte[256]);

    return secureRandom;
  }

  /**
   * Verifies that {@code certificate} was signed with the private key matching {@code publicKey}.
   * In this build the verification is performed by the first provider that supports the signature algorithm.
   *
   * @param certificate the certificate to verify
   * @param publicKey   the public key of the signer
   * @throws GeneralSecurityException if the certificate does not verify or the verification cannot be performed
   */
  public static void verify (Certificate certificate, PublicKey publicKey)
    throws GeneralSecurityException {

    certificate.verify(publicKey);
  }

  /**
   * Returns the name of the JSSE provider this build selects for TLS: {@code null}, meaning the JVM default JSSE provider selection.
   *
   * @return the JSSE provider name
   */
  public static String getJsseProviderName () {

    return null;
  }

  /**
   * Creates an {@link SSLContext} for the given protocol.
   * In this build the context comes from the first JSSE provider that supports {@code protocol}.
   *
   * @param protocol the protocol name, for example {@code "TLS"}
   * @return a new, uninitialized {@link SSLContext}
   * @throws NoSuchAlgorithmException if the protocol or the JSSE provider is unavailable
   */
  public static SSLContext newSSLContext (String protocol)
    throws NoSuchAlgorithmException {

    return SSLContext.getInstance(protocol);
  }

  /**
   * Creates a {@link TrustManagerFactory} for validating peer certificates.
   * In this build the factory uses the default algorithm and provider.
   *
   * @return a new, uninitialized {@link TrustManagerFactory}
   * @throws NoSuchAlgorithmException if the algorithm or the JSSE provider is unavailable
   */
  public static TrustManagerFactory newTrustManagerFactory ()
    throws NoSuchAlgorithmException {

    return TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
  }

  /**
   * Returns the TLS protocol names a server or client should enable for this build.
   * The non-FIPS build leaves protocol selection to the JVM, so this is always {@code null}, which callers treat as "keep the library default".
   *
   * @return {@code null}
   */
  public static String[] getApprovedProtocols () {

    return null;
  }

  /**
   * Returns the TLS cipher suite names a server or client should enable for this build.
   * The non-FIPS build leaves cipher suite selection to the JVM, so this is always {@code null}, which callers treat as "keep the library default".
   *
   * @return {@code null}
   */
  public static String[] getApprovedCipherSuites () {

    return null;
  }
}
