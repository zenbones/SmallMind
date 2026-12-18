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
 * Spring {@link InitializingBean} that registers one or more {@link Provider} instances with the JVM security subsystem at application startup.
 */
public class SecurityProviderInitializingBean implements InitializingBean {

  private Provider[] providers;
  private boolean insertFirst;

  /**
   * Sets the array of security providers to be registered at initialization.
   *
   * @param providers the {@link Provider} instances to register with {@link Security#addProvider(Provider)}
   */
  public void setProviders (Provider[] providers) {

    this.providers = providers;
  }

  /**
   * Sets whether the providers are placed at the front of the JVM's provider order. The default is {@code false}, which appends them.
   * When {@code true}, the providers take positions 1, 2, and so on in the order supplied. A provider whose name is already registered is moved, keeping the registered instance, and the supplied instance is not used.
   *
   * @param insertFirst {@code true} to place the providers ahead of those already registered
   */
  public void setInsertFirst (boolean insertFirst) {

    this.insertFirst = insertFirst;
  }

  /**
   * Registers all configured security providers with the JVM. By default each is appended with {@link Security#addProvider(Provider)}, which leaves a provider that is already registered where it is.
   * When {@code insertFirst} is set, each is placed at the front with {@link Security#insertProviderAt(Provider, int)}.
   *
   * @throws Exception if provider registration fails
   */
  @Override
  public void afterPropertiesSet ()
    throws Exception {

    int position = 1;

    for (Provider provider : providers) {
      if (!insertFirst) {
        Security.addProvider(provider);
      } else {

        Provider registered = Security.getProvider(provider.getName());

        if (registered != null) {
          Security.removeProvider(registered.getName());
        }

        Security.insertProviderAt((registered != null) ? registered : provider, position++);
      }
    }
  }
}
