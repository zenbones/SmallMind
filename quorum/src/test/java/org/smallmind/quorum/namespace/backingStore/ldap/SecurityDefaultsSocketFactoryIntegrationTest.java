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

import java.io.OutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Date;
import javax.naming.directory.DirContext;
import javax.net.ssl.SSLSocket;
import javax.security.auth.x500.X500Principal;
import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryListenerConfig;
import com.unboundid.util.ssl.KeyStoreKeyManager;
import com.unboundid.util.ssl.SSLUtil;
import com.unboundid.util.ssl.TrustAllTrustManager;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.smallmind.quorum.namespace.EmbeddedLdapSupport;
import org.smallmind.quorum.namespace.backingStore.NamingConnectionDetails;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Connects to an in-process LDAPS server through {@link SecurityDefaultsSocketFactory}, validating the server certificate against a trust store of the flavor's type.
 * In the FIPS build the client side is a {@code BCFKS} trust store read through {@code BCFIPS} and a {@code BCJSSE} handshake.
 */
@Test(groups = "integration")
public class SecurityDefaultsSocketFactoryIntegrationTest {

  private static final String PASSWORD = "changeit";
  private static final String[] TRUST_PROPERTIES = {"javax.net.ssl.trustStore", "javax.net.ssl.trustStorePassword", "javax.net.ssl.trustStoreType"};

  private final String[] previousTrustProperties = new String[TRUST_PROPERTIES.length];
  private InMemoryDirectoryServer server;
  private Path serverStoreFile;
  private Path trustStoreFile;

  @BeforeClass
  public void startServer ()
    throws Exception {

    if (Security.getProvider(BouncyCastleSupport.getProviderName()) == null) {
      Security.insertProviderAt(BouncyCastleSupport.newProvider(), 1);
    }
    if ((SecurityDefaults.getJsseProviderName() != null) && (Security.getProvider(SecurityDefaults.getJsseProviderName()) == null)) {
      Security.insertProviderAt(BouncyCastleSupport.newJsseProvider(), 2);
    }

    KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
    X500Principal subject = new X500Principal("CN=localhost");
    long now = System.currentTimeMillis();

    keyPairGenerator.initialize(2048);

    KeyPair keyPair = keyPairGenerator.generateKeyPair();
    JcaX509v3CertificateBuilder certificateBuilder = new JcaX509v3CertificateBuilder(subject, BigInteger.valueOf(now), new Date(now - 60_000L), new Date(now + 86_400_000L), subject, keyPair.getPublic());

    certificateBuilder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName[] {new GeneralName(GeneralName.dNSName, "localhost"), new GeneralName(GeneralName.iPAddress, "127.0.0.1")}));

    X509Certificate certificate = new JcaX509CertificateConverter().getCertificate(certificateBuilder.build(new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate())));

    // The test server is UnboundID's own, so it keeps to a plain PKCS12 store from the JDK.
    KeyStore serverStore = KeyStore.getInstance("PKCS12", "SUN");

    serverStore.load(null, PASSWORD.toCharArray());
    serverStore.setKeyEntry("server", keyPair.getPrivate(), PASSWORD.toCharArray(), new Certificate[] {certificate});
    serverStoreFile = Files.createTempFile("ldaps-server", ".p12");
    try (OutputStream outputStream = Files.newOutputStream(serverStoreFile)) {
      serverStore.store(outputStream, PASSWORD.toCharArray());
    }

    // The client trusts the certificate through a store of the flavor's own type.
    KeyStore trustStore = SecurityDefaults.newTrustStore();

    trustStore.load(null, PASSWORD.toCharArray());
    trustStore.setCertificateEntry("server", certificate);
    trustStoreFile = Files.createTempFile("ldaps-trust", SecurityDefaults.getKeyStoreFileSuffix());
    try (OutputStream outputStream = Files.newOutputStream(trustStoreFile)) {
      trustStore.store(outputStream, PASSWORD.toCharArray());
    }

    String[] trustValues = {trustStoreFile.toAbsolutePath().toString(), PASSWORD, trustStore.getType()};

    for (int index = 0; index < TRUST_PROPERTIES.length; index++) {
      previousTrustProperties[index] = System.getProperty(TRUST_PROPERTIES[index]);
      System.setProperty(TRUST_PROPERTIES[index], trustValues[index]);
    }

    SSLUtil serverSslUtil = new SSLUtil(new KeyStoreKeyManager(serverStoreFile.toFile(), PASSWORD.toCharArray(), "PKCS12", "server"), new TrustAllTrustManager());

    server = EmbeddedLdapSupport.start(InMemoryListenerConfig.createLDAPSConfig("ldaps", serverSslUtil.createSSLServerSocketFactory()));
  }

  @AfterClass(alwaysRun = true)
  public void stopServer ()
    throws Exception {

    if (server != null) {
      server.shutDown(true);
    }
    for (int index = 0; index < TRUST_PROPERTIES.length; index++) {
      if (previousTrustProperties[index] == null) {
        System.clearProperty(TRUST_PROPERTIES[index]);
      } else {
        System.setProperty(TRUST_PROPERTIES[index], previousTrustProperties[index]);
      }
    }
    if (serverStoreFile != null) {
      Files.deleteIfExists(serverStoreFile);
    }
    if (trustStoreFile != null) {
      Files.deleteIfExists(trustStoreFile);
    }
  }

  public void testLdapsConnectionUsesSecurityDefaultsSocketFactory ()
    throws Exception {

    NamingConnectionDetails connectionDetails = new NamingConnectionDetails("localhost", server.getListenPort(), true, EmbeddedLdapSupport.BASE_DN, EmbeddedLdapSupport.BIND_DN, EmbeddedLdapSupport.PASSWORD);

    connectionDetails.setSocketFactoryClassName(SecurityDefaultsSocketFactory.class.getName());

    DirContext context = new LdapContextCreator(connectionDetails).getInitialContext();

    try {
      Assert.assertNotNull(context.lookup("cn=alpha"), "a lookup over the LDAPS connection should resolve a seeded entry");
    } finally {
      context.close();
    }
  }

  public void testSocketsComeFromTheFlavorJsseProvider ()
    throws Exception {

    try (Socket socket = SecurityDefaultsSocketFactory.getDefault().createSocket()) {

      Assert.assertTrue(socket instanceof SSLSocket);
      if (SecurityDefaults.getJsseProviderName() != null) {
        Assert.assertTrue(socket.getClass().getName().startsWith("org.bouncycastle."), "expected a Bouncy Castle JSSE socket but was " + socket.getClass().getName());
        Assert.assertEquals(((SSLSocket)socket).getEnabledProtocols(), SecurityDefaults.getApprovedProtocols());
        Assert.assertEquals(((SSLSocket)socket).getEnabledCipherSuites(), SecurityDefaults.getApprovedCipherSuites());
      }
    }
  }

  public void testConnectionDetailsDefaultToNoSocketFactoryClass () {

    Assert.assertNull(new NamingConnectionDetails("host", 636, true, "dc=root", "user", "pass").getSocketFactoryClassName());
  }
}
