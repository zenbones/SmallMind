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
package org.smallmind.quorum.namespace.backingStore;

/**
 * Immutable value object holding the network and authentication parameters needed to connect to a
 * naming backing store.
 * <p>
 * Instances are passed to a {@link ContextCreator}, which uses them to build the provider URL,
 * select the security protocol, and authenticate to the backing store.
 */
public class NamingConnectionDetails {

  private final String host;
  private final String rootNamespace;
  private final String userName;
  private final String password;
  private final int port;
  private String socketFactoryClassName;
  private boolean tls = false;

  /**
   * Creates connection details with all required parameters.
   *
   * @param host          hostname or IP address of the backing store server
   * @param port          TCP port the backing store listens on
   * @param tls           {@code true} to use TLS/LDAPS; {@code false} for a plain connection
   * @param rootNamespace root namespace or base DN under which all names are resolved
   * @param userName      principal used to authenticate to the backing store
   * @param password      credential used to authenticate to the backing store
   */
  public NamingConnectionDetails (String host, int port, boolean tls, String rootNamespace, String userName, String password) {

    this.host = host;
    this.port = port;
    this.tls = tls;
    this.rootNamespace = rootNamespace;
    this.userName = userName;
    this.password = password;
  }

  /**
   * Returns the hostname or IP address of the backing store server.
   *
   * @return server host; never {@code null}
   */
  public String getHost () {

    return host;
  }

  /**
   * Returns the TCP port the backing store server listens on.
   *
   * @return server port
   */
  public int getPort () {

    return port;
  }

  /**
   * Indicates whether TLS should be used when connecting to the backing store.
   *
   * @return {@code true} if TLS is enabled; {@code false} for a plain connection
   */
  public boolean useTLS () {

    return tls;
  }

  /**
   * Returns the root namespace or base DN under which all names are resolved.
   *
   * @return root namespace; never {@code null}
   */
  public String getRootNamespace () {

    return rootNamespace;
  }

  /**
   * Returns the principal used to authenticate to the backing store.
   *
   * @return user name; never {@code null}
   */
  public String getUserName () {

    return userName;
  }

  /**
   * Returns the credential used to authenticate to the backing store.
   *
   * @return password; never {@code null}
   */
  public String getPassword () {

    return password;
  }

  /**
   * Returns the name of the socket factory class that TLS connections should use.
   *
   * @return the class name, or {@code null} to use the JVM's default socket factory
   */
  public String getSocketFactoryClassName () {

    return socketFactoryClassName;
  }

  /**
   * Sets the name of the socket factory class that TLS connections should use.
   * Leaving this unset ({@code null}) uses the JVM's default socket factory. Under FIPS, set it to {@code org.smallmind.quorum.namespace.backingStore.ldap.SecurityDefaultsSocketFactory}.
   * The class must be public, have a public static {@code getDefault()} method returning a {@link javax.net.SocketFactory}, and be loadable by the JNDI provider.
   * It applies only when {@link #useTLS()} is {@code true}.
   *
   * @param socketFactoryClassName the fully qualified class name
   */
  public void setSocketFactoryClassName (String socketFactoryClassName) {

    this.socketFactoryClassName = socketFactoryClassName;
  }
}
