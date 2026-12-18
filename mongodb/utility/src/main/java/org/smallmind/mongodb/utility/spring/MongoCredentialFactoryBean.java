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
package org.smallmind.mongodb.utility.spring;

import com.mongodb.AuthenticationMechanism;
import com.mongodb.MongoCredential;
import org.smallmind.nutsnbolts.lang.FormattedIllegalArgumentException;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Spring factory bean that produces SCRAM {@link MongoCredential} instances from configured username, password, source, and mechanism.
 */
public class MongoCredentialFactoryBean implements InitializingBean, FactoryBean<MongoCredential> {

  private AuthenticationMechanism mechanism = AuthenticationMechanism.SCRAM_SHA_1;
  private MongoCredential mongoCredential;
  private String user;
  private String password;
  private String source;

  /**
   * Sets the username used for SCRAM authentication.
   *
   * @param user the authentication username
   */
  public void setUser (String user) {

    this.user = user;
  }

  /**
   * Sets the password used for SCRAM authentication.
   *
   * @param password the authentication password
   */
  public void setPassword (String password) {

    this.password = password;
  }

  /**
   * Sets the name of the authentication source database.
   *
   * @param source the database against which the credential is authenticated
   */
  public void setSource (String source) {

    this.source = source;
  }

  /**
   * Sets the SCRAM mechanism to authenticate with, either {@link AuthenticationMechanism#SCRAM_SHA_1} or {@link AuthenticationMechanism#SCRAM_SHA_256}.
   * The default is SCRAM-SHA-1, which the driver computes with MD5, so a FIPS deployment sets SCRAM-SHA-256, which needs MongoDB 4.0 or later and a user created with that mechanism.
   *
   * @param mechanism the SCRAM mechanism
   */
  public void setMechanism (AuthenticationMechanism mechanism) {

    this.mechanism = mechanism;
  }

  /**
   * Returns {@code true}; the constructed credential is a shared singleton.
   *
   * @return {@code true}
   */
  @Override
  public boolean isSingleton () {

    return true;
  }

  /**
   * Returns {@code MongoCredential.class}.
   *
   * @return {@code MongoCredential.class}
   */
  @Override
  public Class<?> getObjectType () {

    return MongoCredential.class;
  }

  /**
   * Returns the constructed {@link MongoCredential}.
   *
   * @return the credential built during {@code afterPropertiesSet}
   */
  @Override
  public MongoCredential getObject () {

    return mongoCredential;
  }

  /**
   * Builds the credential after properties have been set.
   *
   * @throws IllegalArgumentException if the mechanism is anything other than SCRAM-SHA-1 or SCRAM-SHA-256
   */
  @Override
  public void afterPropertiesSet () {

    if (AuthenticationMechanism.SCRAM_SHA_256.equals(mechanism)) {
      mongoCredential = MongoCredential.createScramSha256Credential(user, source, password.toCharArray());
    } else if ((mechanism == null) || AuthenticationMechanism.SCRAM_SHA_1.equals(mechanism)) {
      mongoCredential = MongoCredential.createScramSha1Credential(user, source, password.toCharArray());
    } else {
      throw new FormattedIllegalArgumentException("Unsupported authentication mechanism(%s), use SCRAM_SHA_1 or SCRAM_SHA_256", mechanism);
    }
  }
}
