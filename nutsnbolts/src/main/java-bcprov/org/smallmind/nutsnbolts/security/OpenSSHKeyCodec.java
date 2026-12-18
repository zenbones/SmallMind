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
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.PublicKey;
import java.security.spec.KeySpec;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil;
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jcajce.spec.OpenSSHPrivateKeySpec;
import org.bouncycastle.jcajce.spec.OpenSSHPublicKeySpec;
import org.smallmind.nutsnbolts.http.Base64Codec;

/**
 * OpenSSH key conversion backed by the non-FIPS Bouncy Castle provider ({@code bcprov-jdk18on}).
 * Selected at build time when the {@code fips} property is absent or not {@code true}; the FIPS build compiles a variant of this class that throws {@link UnsupportedOperationException}.
 */
final class OpenSSHKeyCodec {

  private static final Pattern OPENSSH_PROLOG_PATTERN = Pattern.compile("^-----BEGIN OPENSSH PRIVATE KEY-----\\s+");
  private static final Pattern OPENSSH_EPILOG_PATTERN = Pattern.compile("\\s+-----END OPENSSH PRIVATE KEY-----$");

  private OpenSSHKeyCodec () {

  }

  /**
   * @return the spec used to print public keys from {@link AsymmetricKeyGenerator}, which is OpenSSH in this build
   */
  static AsymmetricKeySpec publicKeySpec () {

    return AsymmetricKeySpec.OPENSSH;
  }

  /**
   * Serializes a public key to the OpenSSH {@code authorized_keys} single-line format, or a private key to the OpenSSH PEM block format.
   *
   * @param key the public or private key to serialize
   * @return an OpenSSH-formatted key string
   * @throws IOException                   if the key bytes cannot be encoded
   * @throws InappropriateKeySpecException if the key type is not supported by this encoding
   */
  static String fromKey (Key key)
    throws IOException, InappropriateKeySpecException {

    if (key instanceof PublicKey) {

      byte[] blob = OpenSSHPublicKeyUtil.encodePublicKey(PublicKeyFactory.createKey(key.getEncoded()));

      return openSSHKeyType(blob) + " " + Base64.getEncoder().encodeToString(blob);
    } else {

      return "-----BEGIN OPENSSH PRIVATE KEY-----\n" + EncryptionUtility.convertToBlock(Base64.getEncoder().encodeToString(OpenSSHPrivateKeyUtil.encodePrivateKey(PrivateKeyFactory.createKey(key.getEncoded()))), 64) + "\n-----END OPENSSH PRIVATE KEY-----";
    }
  }

  /**
   * Parses raw OpenSSH key text and returns the appropriate {@link KeySpec} for the requested key type.
   * For {@link AsymmetricKeyType#PUBLIC} keys the text may include the {@code ssh-<algo>} prefix and trailing comment.
   * For private keys the text may include or omit the OpenSSH PEM header and footer.
   *
   * @param type whether to construct a public or private key spec
   * @param raw  the raw OpenSSH key text, with or without header/footer and comment
   * @return a {@link KeySpec} suitable for use with a {@link java.security.KeyFactory}
   * @throws IOException                   if the raw text is malformed or cannot be decoded
   * @throws InappropriateKeySpecException if the requested key type is not supported by this encoding
   */
  static KeySpec constructKeySpec (AsymmetricKeyType type, String raw)
    throws IOException, InappropriateKeySpecException {

    if (AsymmetricKeyType.PUBLIC.equals(type)) {

      int lastSpacePos;

      if (raw.startsWith("ssh-")) {

        int firstSpacePos;

        if ((firstSpacePos = raw.indexOf(' ')) <= 0) {
          throw new IOException("The raw key requires a space separator after the ssh prologue");
        } else {
          raw = raw.substring(firstSpacePos + 1);
        }
      }

      // remove the email address comment at the tail of the ssh key
      if ((lastSpacePos = raw.lastIndexOf(' ')) >= 0) {
        raw = raw.substring(0, lastSpacePos);
      }

      return new OpenSSHPublicKeySpec(Base64Codec.decode(raw));
    } else {

      Matcher prologMatcher;
      Matcher epilogMatcher;
      int start = 0;
      int end;

      raw = raw.strip();
      end = raw.length();

      if ((prologMatcher = OPENSSH_PROLOG_PATTERN.matcher(raw)).find()) {
        start = prologMatcher.end();
      }
      if ((epilogMatcher = OPENSSH_EPILOG_PATTERN.matcher(raw)).find(start)) {
        end = epilogMatcher.start();
      }

      return new OpenSSHPrivateKeySpec(Base64Codec.decode(raw.substring(start, end).replaceAll("\\s", "")));
    }
  }

  /**
   * Reads the type string that opens an OpenSSH public key blob, which is also the {@code authorized_keys} prefix (e.g. {@code ssh-rsa}, {@code ssh-ed25519}, {@code ecdsa-sha2-nistp256}).
   *
   * @param blob the OpenSSH wire-format public key
   * @return the key type string
   * @throws IOException if the blob is truncated or its type length is invalid
   */
  private static String openSSHKeyType (byte[] blob)
    throws IOException {

    if (blob.length < 4) {
      throw new IOException("The encoded OpenSSH public key is truncated");
    } else {

      int length = ((blob[0] & 0xFF) << 24) | ((blob[1] & 0xFF) << 16) | ((blob[2] & 0xFF) << 8) | (blob[3] & 0xFF);

      if ((length < 0) || (length > blob.length - 4)) {
        throw new IOException("The encoded OpenSSH public key has an invalid type length");
      } else {

        return new String(blob, 4, length, StandardCharsets.US_ASCII);
      }
    }
  }
}
