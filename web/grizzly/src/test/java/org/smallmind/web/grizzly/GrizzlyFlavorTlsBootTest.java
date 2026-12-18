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

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.util.Date;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import javax.security.auth.x500.X500Principal;
import jakarta.ws.rs.GET;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.grizzly.ssl.SSLEngineConfigurator;
import org.smallmind.nutsnbolts.lang.SecureStore;
import org.smallmind.nutsnbolts.security.BouncyCastleSupport;
import org.smallmind.nutsnbolts.security.SecurityDefaults;
import org.smallmind.web.grizzly.option.JaxRSOption;
import org.smallmind.web.grizzly.option.WebApplicationOption;
import org.springframework.context.support.GenericApplicationContext;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Boots an HTTPS Grizzly listener the way the build flavor prescribes: the flavor's keystore type and provider, the flavor's JSSE provider, and the flavor's
 * protocol and cipher suite lists from {@link SecurityDefaults}. The keystore is generated in memory, so no external tooling is involved.
 * In the FIPS flavor this exercises a {@code BCFKS} keystore read through {@code BCFIPS} and a handshake through {@code BCJSSE}.
 */
@Test(groups = "integration")
public class GrizzlyFlavorTlsBootTest {

  private static final String PASSWORD = "changeit";

  @BeforeClass
  public void registerProviders () {

    if (Security.getProvider(BouncyCastleSupport.getProviderName()) == null) {
      Security.insertProviderAt(BouncyCastleSupport.newProvider(), 1);
    }
    if ((SecurityDefaults.getJsseProviderName() != null) && (Security.getProvider(SecurityDefaults.getJsseProviderName()) == null)) {
      Security.insertProviderAt(BouncyCastleSupport.newJsseProvider(), 2);
    }
  }

  public void testHttpsBootWithFlavorKeyStoreAndProviders ()
    throws Exception {

    Path storeFile = generateKeyStoreFile();
    int httpsPort = freePort();

    try (GenericApplicationContext applicationContext = new GenericApplicationContext()) {

      applicationContext.registerBean("grizzlyServer", GrizzlyInitializingBean.class, () -> {

        GrizzlyInitializingBean bean = new GrizzlyInitializingBean();
        SecureStore keySecureStore = new SecureStore();
        SecureStore trustSecureStore = new SecureStore();
        SSLInfo sslInfo = new SSLInfo();

        keySecureStore.setResource("file:" + storeFile.toAbsolutePath());
        keySecureStore.setPassword(PASSWORD);
        trustSecureStore.setResource("file:" + storeFile.toAbsolutePath());
        trustSecureStore.setPassword(PASSWORD);

        sslInfo.setPort(httpsPort);
        sslInfo.setKeySecureStore(keySecureStore);
        sslInfo.setTrustSecureStore(trustSecureStore);
        sslInfo.setKeyStoreType(SecurityDefaults.getKeyStoreType());
        sslInfo.setTrustStoreType(SecurityDefaults.getKeyStoreType());
        if (SecurityDefaults.getJsseProviderName() != null) {
          sslInfo.setKeyStoreProvider(BouncyCastleSupport.getProviderName());
          sslInfo.setTrustStoreProvider(BouncyCastleSupport.getProviderName());
          sslInfo.setSslProvider(SecurityDefaults.getJsseProviderName());
        }
        sslInfo.setIncludeProtocols(SecurityDefaults.getApprovedProtocols());
        sslInfo.setIncludeCipherSuites(SecurityDefaults.getApprovedCipherSuites());

        bean.setHost("127.0.0.1");
        bean.setSslInfo(sslInfo);
        bean.setAllowInsecure(false);
        bean.setResourceConfig(new ResourceConfig().register(PingResource.class));

        JaxRSOption jaxRSOption = new JaxRSOption();
        jaxRSOption.setRestPath("/rest");

        WebApplicationOption webApplicationOption = new WebApplicationOption();
        webApplicationOption.setContextPath("/flavor");
        webApplicationOption.setJaxRSOption(jaxRSOption);

        bean.setWebApplicationOptions(new WebApplicationOption[] {webApplicationOption});

        return bean;
      });

      applicationContext.refresh();

      SSLContext clientContext = SecurityDefaults.newSSLContext("TLS");

      clientContext.init(null, new TrustManager[] {new TrustAllManager()}, new SecureRandom());

      HttpResponse<String> response = HttpClient.newBuilder().sslContext(clientContext).build().send(
        HttpRequest.newBuilder(URI.create("https://127.0.0.1:" + httpsPort + "/flavor/rest/ping")).GET().build(),
        HttpResponse.BodyHandlers.ofString());

      Assert.assertEquals(response.statusCode(), 200);
      Assert.assertEquals(response.body(), "flavor-up");
    } finally {
      Files.deleteIfExists(storeFile);
    }
  }

  public void testProtocolsAndCipherSuitesReachEngineConfigurator ()
    throws Exception {

    Path storeFile = generateKeyStoreFile();

    try {

      SecureStore keySecureStore = new SecureStore();
      SSLInfo sslInfo = new SSLInfo();
      String[] protocols = {"TLSv1.2"};
      String[] cipherSuites = {"TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"};

      keySecureStore.setResource("file:" + storeFile.toAbsolutePath());
      keySecureStore.setPassword(PASSWORD);
      sslInfo.setKeySecureStore(keySecureStore);
      sslInfo.setKeyStoreType(SecurityDefaults.getKeyStoreType());
      if (SecurityDefaults.getJsseProviderName() != null) {
        sslInfo.setKeyStoreProvider(BouncyCastleSupport.getProviderName());
        sslInfo.setSslProvider(SecurityDefaults.getJsseProviderName());
      }
      sslInfo.setIncludeProtocols(protocols);
      sslInfo.setIncludeCipherSuites(cipherSuites);

      SSLEngineConfigurator configurator = GrizzlyInitializingBean.newSSLEngineConfigurator(sslInfo);

      Assert.assertEquals(configurator.getEnabledProtocols(), protocols);
      Assert.assertEquals(configurator.getEnabledCipherSuites(), cipherSuites);
      if (SecurityDefaults.getJsseProviderName() != null) {
        Assert.assertEquals(configurator.getSslContext().getProvider().getName(), SecurityDefaults.getJsseProviderName());
      }
    } finally {
      Files.deleteIfExists(storeFile);
    }
  }

  private static Path generateKeyStoreFile ()
    throws Exception {

    KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
    KeyPair keyPair;
    X500Principal subject = new X500Principal("CN=localhost");
    long now = System.currentTimeMillis();
    JcaX509v3CertificateBuilder certificateBuilder;
    X509Certificate certificate;
    KeyStore keyStore = SecurityDefaults.newKeyStore();
    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    Path storeFile = Files.createTempFile("grizzly-flavor-keystore", SecurityDefaults.getKeyStoreFileSuffix());

    keyPairGenerator.initialize(2048);
    keyPair = keyPairGenerator.generateKeyPair();

    certificateBuilder = new JcaX509v3CertificateBuilder(subject, BigInteger.valueOf(now), new Date(now - 60_000L), new Date(now + 86_400_000L), subject, keyPair.getPublic());
    certificateBuilder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName[] {new GeneralName(GeneralName.dNSName, "localhost"), new GeneralName(GeneralName.iPAddress, "127.0.0.1")}));
    certificate = new JcaX509CertificateConverter().getCertificate(certificateBuilder.build(new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate())));

    keyStore.load(null, PASSWORD.toCharArray());
    keyStore.setKeyEntry("grizzly-flavor", keyPair.getPrivate(), PASSWORD.toCharArray(), new java.security.cert.Certificate[] {certificate});
    keyStore.store(outputStream, PASSWORD.toCharArray());
    Files.write(storeFile, outputStream.toByteArray());

    return storeFile;
  }

  private static int freePort ()
    throws Exception {

    try (ServerSocket serverSocket = new ServerSocket(0)) {
      return serverSocket.getLocalPort();
    }
  }

  @jakarta.ws.rs.Path("ping")
  public static class PingResource {

    @GET
    public String ping () {

      return "flavor-up";
    }
  }

  private static class TrustAllManager implements X509TrustManager {

    @Override
    public void checkClientTrusted (X509Certificate[] chain, String authType) {

    }

    @Override
    public void checkServerTrusted (X509Certificate[] chain, String authType) {

    }

    @Override
    public X509Certificate[] getAcceptedIssuers () {

      return new X509Certificate[0];
    }
  }
}
