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

import java.security.Provider;
import java.security.Security;
import org.springframework.beans.factory.InitializingBean;

/**
 * Fails fast when the JVM security configuration does not match what the application requires of its Bouncy Castle provider.
 * <p>
 * The check is opt-in: nothing is verified until {@link #verify()} is called, either directly or by Spring through {@link InitializingBean}.
 * It does not register providers or change their order; use {@link SecurityProviderInitializingBean} or a {@code java.security} override for that.
 * Each requirement defaults to {@code false} except that the provider itself must be registered.
 */
public class SecurityProviderAssertion implements InitializingBean {

  private String providerName = BouncyCastleSupport.getProviderName();
  private boolean requireFirst;
  private boolean requireApprovedOnly;

  /**
   * Constructs an assertion for the Bouncy Castle provider of this build ({@link BouncyCastleSupport#getProviderName()}) that requires only that the provider is registered.
   */
  public SecurityProviderAssertion () {

  }

  /**
   * Constructs an assertion with explicit requirements.
   *
   * @param providerName        the JCA name of the provider that must be registered
   * @param requireFirst        {@code true} to require the provider to be first in the JVM's provider order
   * @param requireApprovedOnly {@code true} to require Bouncy Castle approved-only mode, which only the FIPS build can satisfy
   */
  public SecurityProviderAssertion (String providerName, boolean requireFirst, boolean requireApprovedOnly) {

    this.providerName = providerName;
    this.requireFirst = requireFirst;
    this.requireApprovedOnly = requireApprovedOnly;
  }

  /**
   * Sets the JCA name of the provider that must be registered. The default is {@link BouncyCastleSupport#getProviderName()}.
   *
   * @param providerName the provider name
   */
  public void setProviderName (String providerName) {

    this.providerName = providerName;
  }

  /**
   * Sets whether the provider must be first in the JVM's provider order. The default is {@code false}.
   *
   * @param requireFirst {@code true} to require the provider at position 1
   */
  public void setRequireFirst (boolean requireFirst) {

    this.requireFirst = requireFirst;
  }

  /**
   * Sets whether Bouncy Castle approved-only mode must be active. The default is {@code false}.
   * The non-FIPS build has no approved-only mode, so requiring it there always fails.
   *
   * @param requireApprovedOnly {@code true} to require approved-only mode
   */
  public void setRequireApprovedOnly (boolean requireApprovedOnly) {

    this.requireApprovedOnly = requireApprovedOnly;
  }

  /**
   * Verifies the configured requirements against the current JVM security configuration.
   *
   * @throws SecurityProviderConfigurationException if the provider is not registered, is not first when required, or approved-only mode is required but not active
   */
  public void verify ()
    throws SecurityProviderConfigurationException {

    if (Security.getProvider(providerName) == null) {
      throw new SecurityProviderConfigurationException("Security provider(%s) is not registered", providerName);
    }

    if (requireFirst) {

      Provider[] providers = Security.getProviders();

      if (!providers[0].getName().equals(providerName)) {
        throw new SecurityProviderConfigurationException("Security provider(%s) must be first, but provider(%s) is first", providerName, providers[0].getName());
      }
    }

    if (requireApprovedOnly && (!BouncyCastleSupport.isApprovedOnlyMode())) {
      throw new SecurityProviderConfigurationException("Approved-only mode is required but is not active");
    }
  }

  /**
   * Runs {@link #verify()} once Spring has set the properties.
   *
   * @throws SecurityProviderConfigurationException if a requirement is not met
   */
  @Override
  public void afterPropertiesSet ()
    throws SecurityProviderConfigurationException {

    verify();
  }
}
