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
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class SecurityProviderConfigurationTest {

  private Provider[] originalProviders;

  @BeforeMethod
  public void captureProviders () {

    originalProviders = Security.getProviders();
  }

  @AfterMethod(alwaysRun = true)
  public void restoreProviders () {

    for (Provider provider : Security.getProviders()) {
      Security.removeProvider(provider.getName());
    }
    for (int index = 0; index < originalProviders.length; index++) {
      Security.insertProviderAt(originalProviders[index], index + 1);
    }
  }

  private SecurityProviderInitializingBean beanFor (boolean insertFirst)
    throws Exception {

    SecurityProviderInitializingBean bean = new SecurityProviderInitializingBean();

    bean.setProviders(new Provider[] {BouncyCastleSupport.newProvider()});
    bean.setInsertFirst(insertFirst);
    bean.afterPropertiesSet();

    return bean;
  }

  public void testDefaultAppendsProvider ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    beanFor(false);

    Provider[] providers = Security.getProviders();

    Assert.assertEquals(providers[providers.length - 1].getName(), BouncyCastleSupport.getProviderName());
  }

  public void testInsertFirstPlacesProviderAtFront ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    beanFor(true);

    Assert.assertEquals(Security.getProviders()[0].getName(), BouncyCastleSupport.getProviderName());
  }

  public void testInsertFirstMovesAlreadyRegisteredProviderAndKeepsItsInstance ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());

    Provider registered = BouncyCastleSupport.newProvider();

    Security.addProvider(registered);
    beanFor(true);

    Assert.assertSame(Security.getProviders()[0], registered);
  }

  public void testAssertionFailsWhenProviderMissing () {

    Security.removeProvider(BouncyCastleSupport.getProviderName());

    Assert.assertThrows(SecurityProviderConfigurationException.class, () -> new SecurityProviderAssertion().verify());
  }

  public void testAssertionPassesWhenRegistered ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    beanFor(false);

    new SecurityProviderAssertion().verify();
  }

  public void testRequireFirstFailsWhenAppendedAndPassesWhenInserted ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    beanFor(false);

    SecurityProviderConfigurationException exception = Assert.expectThrows(SecurityProviderConfigurationException.class, () -> new SecurityProviderAssertion(BouncyCastleSupport.getProviderName(), true, false).verify());

    Assert.assertTrue(exception.getMessage().contains(BouncyCastleSupport.getProviderName()));

    beanFor(true);
    new SecurityProviderAssertion(BouncyCastleSupport.getProviderName(), true, false).verify();
  }

  public void testRequireApprovedOnlyFollowsBouncyCastleMode ()
    throws Exception {

    Security.removeProvider(BouncyCastleSupport.getProviderName());
    beanFor(true);

    SecurityProviderAssertion assertion = new SecurityProviderAssertion(BouncyCastleSupport.getProviderName(), true, true);

    if (BouncyCastleSupport.isApprovedOnlyMode()) {
      assertion.verify();
    } else {
      Assert.assertThrows(SecurityProviderConfigurationException.class, assertion::verify);
    }
  }
}
