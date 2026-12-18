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

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Date;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Exercises the trust modes of {@link HttpClient} at the TLS context level: the platform trust mode accepts a server whose certificate is in the platform trust store and rejects any other,
 * while the default trust-all mode accepts both. In the FIPS flavor the trust store is a {@code BCFKS} store read through {@code BCFIPS} and the client handshake is {@code BCJSSE}.
 */
@Test(groups = "unit")
public class HttpClientTrustTest {

  private static final String PASSWORD = "changeit";
  private static final String[] TRUST_PROPERTIES = {"javax.net.ssl.trustStore", "javax.net.ssl.trustStorePassword", "javax.net.ssl.trustStoreType"};

  private final String[] previousTrustProperties = new String[TRUST_PROPERTIES.length];
  private SSLContext trustedServerContext;
  private SSLContext strangerServerContext;
  private Path trustStoreFile;

  @BeforeClass
  public void prepare ()
    throws Exception {

    if (Security.getProvider(BouncyCastleSupport.getProviderName()) == null) {
      Security.insertProviderAt(BouncyCastleSupport.newProvider(), 1);
    }
    if ((SecurityDefaults.getJsseProviderName() != null) && (Security.getProvider(SecurityDefaults.getJsseProviderName()) == null)) {
      Security.insertProviderAt(BouncyCastleSupport.newJsseProvider(), 2);
    }

    KeyPair trustedKeyPair = generateKeyPair();
    KeyPair strangerKeyPair = generateKeyPair();
    X509Certificate trustedCertificate = selfSign(trustedKeyPair);

    trustedServerContext = serverContext(trustedKeyPair, trustedCertificate);
    strangerServerContext = serverContext(strangerKeyPair, selfSign(strangerKeyPair));

    KeyStore trustStore = SecurityDefaults.newTrustStore();

    trustStore.load(null, PASSWORD.toCharArray());
    trustStore.setCertificateEntry("trusted", trustedCertificate);
    trustStoreFile = Files.createTempFile("http-trust", SecurityDefaults.getKeyStoreFileSuffix());
    try (OutputStream outputStream = Files.newOutputStream(trustStoreFile)) {
      trustStore.store(outputStream, PASSWORD.toCharArray());
    }

    String[] trustValues = {trustStoreFile.toAbsolutePath().toString(), PASSWORD, trustStore.getType()};

    for (int index = 0; index < TRUST_PROPERTIES.length; index++) {
      previousTrustProperties[index] = System.getProperty(TRUST_PROPERTIES[index]);
      System.setProperty(TRUST_PROPERTIES[index], trustValues[index]);
    }
  }

  @AfterClass(alwaysRun = true)
  public void restore ()
    throws IOException {

    for (int index = 0; index < TRUST_PROPERTIES.length; index++) {
      if (previousTrustProperties[index] == null) {
        System.clearProperty(TRUST_PROPERTIES[index]);
      } else {
        System.setProperty(TRUST_PROPERTIES[index], previousTrustProperties[index]);
      }
    }
    if (trustStoreFile != null) {
      Files.deleteIfExists(trustStoreFile);
    }
  }

  public void testPlatformTrustAcceptsAServerInTheTrustStore ()
    throws Exception {

    handshake(TrustMode.PLATFORM.newSSLContext(), trustedServerContext);
  }

  // The JDK raises an SSLHandshakeException, while BCJSSE raises its own IOException subclass for the same unknown certificate.
  @Test(expectedExceptions = IOException.class)
  public void testPlatformTrustRejectsAServerOutsideTheTrustStore ()
    throws Exception {

    handshake(TrustMode.PLATFORM.newSSLContext(), strangerServerContext);
  }

  public void testTrustAllAcceptsAServerOutsideTheTrustStore ()
    throws Exception {

    handshake(TrustMode.ALL.newSSLContext(), strangerServerContext);
  }

  public void testPlatformTrustContextComesFromTheFlavorJsseProvider ()
    throws Exception {

    String providerName = TrustMode.PLATFORM.newSSLContext().getProvider().getName();

    if (SecurityDefaults.getJsseProviderName() == null) {
      Assert.assertNotEquals(providerName, "BCJSSE");
    } else {
      Assert.assertEquals(providerName, SecurityDefaults.getJsseProviderName());
    }
  }

  private static void handshake (SSLContext clientContext, SSLContext serverContext)
    throws Exception {

    try (SSLServerSocket serverSocket = (SSLServerSocket)serverContext.getServerSocketFactory().createServerSocket(0, 1, InetAddress.getLoopbackAddress())) {

      Thread acceptor = new Thread(() -> {
        try (SSLSocket accepted = (SSLSocket)serverSocket.accept()) {
          accepted.startHandshake();
        } catch (IOException ioException) {
          // The client decides the outcome of the handshake under test.
        }
      });

      acceptor.setDaemon(true);
      acceptor.start();

      try (SSLSocket socket = (SSLSocket)clientContext.getSocketFactory().createSocket(InetAddress.getLoopbackAddress(), serverSocket.getLocalPort())) {
        socket.startHandshake();
      } finally {
        acceptor.join(5000);
      }
    }
  }

  private static KeyPair generateKeyPair ()
    throws Exception {

    KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

    keyPairGenerator.initialize(2048);

    return keyPairGenerator.generateKeyPair();
  }

  private static X509Certificate selfSign (KeyPair keyPair)
    throws Exception {

    X500Principal subject = new X500Principal("CN=localhost");
    long now = System.currentTimeMillis();

    return new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(subject, BigInteger.valueOf(now), new Date(now - 60_000L), new Date(now + 86_400_000L), subject, keyPair.getPublic())
                                                              .build(new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate())));
  }

  // The test server uses the JDK's own JSSE and a plain PKCS12 store, so only the client side is under test.
  private static SSLContext serverContext (KeyPair keyPair, X509Certificate certificate)
    throws Exception {

    KeyStore serverStore = KeyStore.getInstance("PKCS12", "SUN");
    KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance("SunX509", "SunJSSE");
    SSLContext serverContext = SSLContext.getInstance("TLS", "SunJSSE");

    serverStore.load(null, PASSWORD.toCharArray());
    serverStore.setKeyEntry("server", keyPair.getPrivate(), PASSWORD.toCharArray(), new Certificate[] {certificate});
    keyManagerFactory.init(serverStore, PASSWORD.toCharArray());
    serverContext.init(keyManagerFactory.getKeyManagers(), null, new SecureRandom());

    return serverContext;
  }
}
