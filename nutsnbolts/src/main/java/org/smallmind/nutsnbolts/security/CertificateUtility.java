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

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemWriter;

/**
 * Utility for generating self-signed X.509 certificates from a key pair and subject information.
 */
public class CertificateUtility {

  /*
  "CN=server.mycompany.com,OU=My Company Dev Team,O=My Company,C=US,ST=California,L=San Francisco"
  */

  /**
   * Builds a PEM-encoded self-signed X.509 v3 certificate using the supplied distinguished-name fields, validity window, and key pair.
   *
   * @param cn                         the Common Name (CN) for the subject and issuer distinguished name
   * @param ou                         the Organizational Unit (OU) field of the distinguished name
   * @param o                          the Organization (O) field of the distinguished name
   * @param c                          the two-letter Country (C) code for the distinguished name
   * @param st                         the State or Province (ST) field of the distinguished name
   * @param l                          the Locality (L) or city field of the distinguished name
   * @param notBefore                  the date before which the certificate is not valid
   * @param now                        a {@link Date} whose time value is used as the certificate serial number
   * @param notAfter                   the date after which the certificate is no longer valid
   * @param domainName                 the DNS name placed in the Subject Alternative Name extension
   * @param asymmetricSigningAlgorithm the algorithm used to sign the certificate
   * @param keyPair                    the key pair whose public key is embedded in the certificate and whose private key signs it
   * @return a PEM-encoded string containing the generated certificate
   * @throws OperatorCreationException if the content signer cannot be created from the private key
   * @throws CertificateException      if conversion of the built certificate structure fails
   * @throws IOException               if PEM encoding of the certificate fails
   */
  public static String constructCertificate (String cn, String ou, String o, String c, String st, String l, Date notBefore, Date now, Date notAfter, String domainName, AsymmetricSigningAlgorithm asymmetricSigningAlgorithm, KeyPair keyPair)
    throws OperatorCreationException, CertificateException, IOException {

    X500Name x500Name = new X500Name("CN=%s,OU=%s,O=%s,C=%s,ST=%s,L=%s".formatted(cn, ou, o, c, st, l));

    X509v3CertificateBuilder certificateBuilder = new JcaX509v3CertificateBuilder(
      x500Name,
      BigInteger.valueOf(now.getTime()),
      notBefore,
      notAfter,
      x500Name,
      keyPair.getPublic()
    );

    certificateBuilder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
    certificateBuilder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName(GeneralName.dNSName, domainName)));
    certificateBuilder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature + KeyUsage.keyEncipherment));
    certificateBuilder.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(new KeyPurposeId[] {KeyPurposeId.id_kp_serverAuth, KeyPurposeId.id_kp_clientAuth}));

    String providerName = SecurityProvider.BOUNCY_CASTLE.getProviderName();
    X509Certificate certificate = new JcaX509CertificateConverter().setProvider(providerName).getCertificate(certificateBuilder.build(new JcaContentSignerBuilder(asymmetricSigningAlgorithm.getAlgorithmName()).setProvider(providerName).build(keyPair.getPrivate())));

    try (StringWriter certificateWriter = new StringWriter()) {
      try (PemWriter pemWriter = new PemWriter(certificateWriter)) {
        pemWriter.writeObject(new PemObject("CERTIFICATE", certificate.getEncoded()));
      }

      return certificateWriter.toString();
    }
  }
}
