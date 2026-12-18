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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.BindException;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import jakarta.servlet.DispatcherType;
import org.glassfish.grizzly.IOStrategy;
import org.glassfish.grizzly.http.server.AddOn;
import org.glassfish.grizzly.http.server.CLStaticHttpHandler;
import org.glassfish.grizzly.http.server.HttpHandler;
import org.glassfish.grizzly.http.server.HttpServer;
import org.glassfish.grizzly.http.server.NetworkListener;
import org.glassfish.grizzly.http2.Http2AddOn;
import org.glassfish.grizzly.http2.Http2Configuration;
import org.glassfish.grizzly.jaxws.JaxwsHandler;
import org.glassfish.grizzly.servlet.FilterRegistration;
import org.glassfish.grizzly.servlet.ServletRegistration;
import org.glassfish.grizzly.servlet.WebappContext;
import org.glassfish.grizzly.ssl.SSLContextConfigurator;
import org.glassfish.grizzly.ssl.SSLEngineConfigurator;
import org.glassfish.grizzly.threadpool.ThreadPoolProbe;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.servlet.ServletContainer;
import org.smallmind.nutsnbolts.context.PerApplicationContext;
import org.smallmind.nutsnbolts.context.web.PerApplicationContextFilter;
import org.smallmind.nutsnbolts.io.PathUtility;
import org.smallmind.nutsnbolts.lang.SecureStore;
import org.smallmind.nutsnbolts.resource.ResourceException;
import org.smallmind.nutsnbolts.scope.PerApplicationScope;
import org.smallmind.nutsnbolts.scope.ScopeException;
import org.smallmind.nutsnbolts.scope.web.PerApplicationScopeFilter;
import org.smallmind.scribe.pen.LoggerManager;
import org.smallmind.web.grizzly.installer.FilterInstaller;
import org.smallmind.web.grizzly.installer.ListenerInstaller;
import org.smallmind.web.grizzly.installer.ServletInstaller;
import org.smallmind.web.grizzly.installer.WebServiceInstaller;
import org.smallmind.web.grizzly.installer.WebSocketExtensionInstaller;
import org.smallmind.web.grizzly.option.WebApplicationOption;
import org.smallmind.web.grizzly.tyrus.TyrusGrizzlyServerContainer;
import org.smallmind.web.jersey.spring.ExposedApplicationContext;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

/**
 * Spring lifecycle bean that creates and manages an embedded Grizzly HTTP/HTTPS server, deploying servlets, filters,
 * listeners, JAX-RS, JAX-WS, Spring request context, and WebSocket endpoints as declared by the configured
 * {@link WebApplicationOption} array and collected installer beans.
 */
public class GrizzlyInitializingBean implements GrizzlyWebAppStateLocator, InitializingBean, DisposableBean, ApplicationContextAware, ApplicationListener<ContextRefreshedEvent> {

  private final HashMap<String, GrizzlyWebAppState> webAppStateMap = new HashMap<>();
  private HttpServer httpServer;
  private IOStrategy ioStrategy;
  private ThreadPoolProbe threadPoolProbe;
  private ResourceConfig resourceConfig;
  private AddOn[] addOns;
  private WebApplicationOption[] webApplicationOptions;
  private SSLInfo sslInfo;
  private PerApplicationScope perApplicationScope;
  private String host;
  private Integer maxHttpHeaderSize;
  private Integer initialWorkerPoolSize;
  private Integer maximumWorkerPoolSize;
  private int port = 80;
  private boolean allowInsecure = true;
  private boolean suppressConnectionClosedException;
  private boolean debug = false;

  /**
   * Sets the Grizzly IO strategy applied to all network listeners.
   *
   * @param ioStrategy IO strategy to use, or {@code null} to keep the Grizzly default
   */
  public void setIoStrategy (IOStrategy ioStrategy) {

    this.ioStrategy = ioStrategy;
  }

  /**
   * Sets a probe for monitoring the worker thread pool.
   *
   * @param threadPoolProbe probe to attach to the worker pool configuration
   */
  public void setThreadPoolProbe (ThreadPoolProbe threadPoolProbe) {

    this.threadPoolProbe = threadPoolProbe;
  }

  /**
   * Sets the host name or address that Grizzly should bind to.
   *
   * @param host hostname or IP address, or {@code null} to bind on all interfaces
   */
  public void setHost (String host) {

    this.host = host;
  }

  /**
   * Sets the HTTP listener port used when insecure connections are enabled.
   *
   * @param port HTTP port number
   */
  public void setPort (int port) {

    this.port = port;
  }

  /**
   * Sets the maximum allowed size of HTTP headers.
   *
   * @param maxHttpHeaderSize maximum header size in bytes, or {@code null} to retain the Grizzly default
   */
  public void setMaxHttpHeaderSize (Integer maxHttpHeaderSize) {

    this.maxHttpHeaderSize = maxHttpHeaderSize;
  }

  /**
   * Sets the initial (core) size of the worker thread pool.
   *
   * @param initialWorkerPoolSize minimum number of worker threads
   */
  public void setInitialWorkerPoolSize (Integer initialWorkerPoolSize) {

    this.initialWorkerPoolSize = initialWorkerPoolSize;
  }

  /**
   * Sets the maximum size of the worker thread pool.
   *
   * @param maximumWorkerPoolSize upper bound for the number of worker threads
   */
  public void setMaximumWorkerPoolSize (Integer maximumWorkerPoolSize) {

    this.maximumWorkerPoolSize = maximumWorkerPoolSize;
  }

  /**
   * Sets the SSL/TLS configuration used to create a secure listener.
   *
   * @param sslInfo SSL configuration, or {@code null} to disable HTTPS
   */
  public void setSslInfo (SSLInfo sslInfo) {

    this.sslInfo = sslInfo;
  }

  /**
   * Sets the Jersey resource configuration used for JAX-RS deployment.
   *
   * @param resourceConfig Jersey resource configuration
   */
  public void setResourceConfig (ResourceConfig resourceConfig) {

    this.resourceConfig = resourceConfig;
  }

  /**
   * Sets additional Grizzly add-ons to register on every network listener.
   *
   * @param addOns add-ons to apply
   */
  public void setAddOns (AddOn[] addOns) {

    this.addOns = addOns;
  }

  /**
   * Sets the per-context configuration objects describing the applications to deploy.
   *
   * @param webApplicationOptions one entry per web application context
   */
  public void setWebApplicationOptions (WebApplicationOption[] webApplicationOptions) {

    this.webApplicationOptions = webApplicationOptions;
  }

  /**
   * Controls whether a plain HTTP listener is started alongside HTTPS.
   *
   * @param allowInsecure {@code true} to start an HTTP listener
   */
  public void setAllowInsecure (boolean allowInsecure) {

    this.allowInsecure = allowInsecure;
  }

  /**
   * Controls whether broken-pipe style {@code ConnectionClosedException} noise is suppressed in the request filter.
   *
   * @param suppressConnectionClosedException {@code true} to suppress the exception
   */
  public void setSuppressConnectionClosedException (boolean suppressConnectionClosedException) {

    this.suppressConnectionClosedException = suppressConnectionClosedException;
  }

  /**
   * Sets the {@link PerApplicationScope} bound on request threads. The scope is resolved once, through
   * {@link PerApplicationScope#resolve}, when {@link #onApplicationEvent} runs on the thread refreshing the Spring
   * context: a scope set here is used, and {@code null} adopts whatever scope is bound on that thread. When the
   * resolved scope is non-null, a {@link PerApplicationScopeFilter} binding it is registered on {@code /*} of every
   * configured context for {@code REQUEST} and {@code ASYNC} dispatches, so every servlet reached through the filter
   * chain (JAX-RS, installer-declared) and every {@code AsyncContext.dispatch} leg runs bound, and each JAX-WS handler
   * is wrapped in a {@link PerApplicationScopeHttpHandler}. The WebSocket upgrade is handled by the Tyrus add-on
   * outside the servlet filter chain and is not bound. Independently, when a JAX-RS option is configured and a
   * {@code PerApplicationContext} is attached to the thread that refreshes the Spring context, a
   * {@code PerApplicationContextFilter} binding that context is registered on the REST path for {@code REQUEST} and
   * {@code ASYNC} dispatches; no context filter is registered otherwise, so a scope-only deployment leaves no context
   * on its workers. Work that leaves the filter chain is not bound: {@code AsyncContext.start}, {@code ReadListener}
   * / {@code WriteListener} callbacks, WebSocket endpoint callbacks, and {@code AsyncProvider} services that complete
   * on their own thread must hold this scope and run their bodies through its {@code run} / {@code call}. Library
   * registries are reached through bridging managers that write to every binding present on the refresh thread and
   * read the scope first, then the context, so a scope set here must be the one bound while the Spring context
   * refreshes, if any scope is bound there; {@code onApplicationEvent} fails with {@code ScopeException} otherwise,
   * rather than wiring a scope that holds nothing.
   *
   * @param perApplicationScope the scope to bind, or {@code null} (the default) to adopt the scope bound on the thread
   *                            that refreshes the Spring context; with none bound either, no scope filter is
   *                            registered and request threads run with no scope, carrying only the
   *                            {@code PerApplicationContext} they inherit or the context filter binds on the REST path
   */
  public void setPerApplicationScope (PerApplicationScope perApplicationScope) {

    this.perApplicationScope = perApplicationScope;
  }

  /**
   * Enables verbose SOAP message logging when set to {@code true}.
   *
   * @param debug {@code true} to turn on SOAP HTTP adapter logging
   */
  public void setDebug (boolean debug) {

    this.debug = debug;
  }

  /**
   * Validates context paths and creates a {@link GrizzlyWebAppState} for each declared web application option.
   *
   * @throws GrizzlyInitializationException if any context path is null, empty, or duplicated
   */
  @Override
  public void afterPropertiesSet () {

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {
      if (webAppStateMap.containsKey(webApplicationOption.getContextPath())) {
        throw new GrizzlyInitializationException("Duplicate context paths(%s) are not allowed", webApplicationOption.getContextPath());
      } else {
        webAppStateMap.put(webApplicationOption.getContextPath(), new GrizzlyWebAppState(new WebappContext("Grizzly Application Context(" + webApplicationOption.getContextPath() + ")", webApplicationOption.getContextPath())));
      }
    }
  }

  /**
   * Returns the {@link GrizzlyWebAppState} for the given context path.
   *
   * @param context servlet context path to look up
   * @return deployment state registered for that path
   * @throws GrizzlyInitializationException if the path is null, empty, or was never registered
   */
  @Override
  public synchronized GrizzlyWebAppState webAppStateFor (String context) {

    if ((context == null) || context.isEmpty()) {
      throw new GrizzlyInitializationException("Missing context path");
    } else {

      GrizzlyWebAppState webAppState;

      if ((webAppState = webAppStateMap.get(context)) == null) {
        throw new GrizzlyInitializationException("The context path(%s) was not properly initialized", context);
      } else {

        return webAppState;
      }
    }
  }

  /**
   * Starts the Grizzly server once the Spring context is fully refreshed, wiring all configured listeners, static
   * handlers, SOAP services, WebSocket containers, Spring listeners, servlet filters, and servlets.
   *
   * @param event Spring context-refreshed event
   * @throws GrizzlyInitializationException on any configuration or startup failure
   * @throws ScopeException                 if a {@code PerApplicationScope} was set on this bean and a different scope
   *                                        is bound on the thread delivering the event
   */
  @Override
  public synchronized void onApplicationEvent (ContextRefreshedEvent event) {

    NetworkListener insecureNetworkListener = null;
    NetworkListener secureNetworkListener = null;

    perApplicationScope = PerApplicationScope.resolve(perApplicationScope);

    if (debug) {
      System.setProperty("com.sun.xml.ws.transport.http.HttpAdapter.dump", "true");
    }

    httpServer = new HttpServer();

    if (sslInfo != null) {
      try {
        httpServer.addListener(secureNetworkListener = configureNetworkListener(generateSecureNetworkListener(sslInfo)));
      } catch (Exception exception) {
        throw new GrizzlyInitializationException(exception);
      }
    }
    if (allowInsecure) {
      httpServer.addListener(insecureNetworkListener = configureNetworkListener(new NetworkListener("grizzly2", host, port)));
    } else if (sslInfo == null) {
      throw new GrizzlyInitializationException("Instance is not configured to allow insecure connection, and does not provide any ssl info");
    }

    Http2Configuration configuration = Http2Configuration.builder().build();
    Http2AddOn http2Addon = new Http2AddOn(configuration);

    for (NetworkListener networkListener : httpServer.getListeners()) {
      networkListener.registerAddOn(http2Addon);
    }

    if (addOns != null) {
      for (AddOn addOn : addOns) {
        for (NetworkListener networkListener : httpServer.getListeners()) {
          networkListener.registerAddOn(addOn);
        }
      }
    }

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {

      GrizzlyWebAppState webAppState = webAppStateFor(webApplicationOption.getContextPath());

      if (webApplicationOption.getWebSocketOption() != null) {

        NetworkListener configuredNetworkListener = (secureNetworkListener != null) ? secureNetworkListener : insecureNetworkListener;

        webAppState.setTyrusGrizzlyServerContainer(new TyrusGrizzlyServerContainer(httpServer, configuredNetworkListener, webAppState.getWebAppContext(), null, webApplicationOption.getWebSocketOption().isIncludeWsadlSupport(), null, webAppState.getWebSocketExtensionInstallerList().toArray(new WebSocketExtensionInstaller[0])));
      }

      if (webApplicationOption.getClassLoaderResourceOption() != null) {
        httpServer.getServerConfiguration().addHttpHandler(new CLStaticHttpHandler(webApplicationOption.getClassLoaderResourceOption().getStaticClassLoader(), "/"), combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getClassLoaderResourceOption().getStaticPath()));
      }

      if (webApplicationOption.getDocumentRootOption() != null) {
        for (Map.Entry<String, String> documentRootEntry : webApplicationOption.getDocumentRootOption().getDocumentRoots().entrySet()) {

          String documentMapping = combinePaths(combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getDocumentRootOption().getDocumentPath()), normalizePath(documentRootEntry.getKey()));

          httpServer.getServerConfiguration().addHttpHandler(new DocumentRootHttpHandler(documentMapping, PathUtility.asResourceString(Paths.get(documentRootEntry.getValue()))), documentMapping + "/*");
        }
      }

      for (WebServiceInstaller webServiceInstaller : webAppState.getWebServiceInstallerList()) {

        HttpHandler httpHandler = new JaxwsHandler(webServiceInstaller.getService(), Boolean.TRUE.equals(webServiceInstaller.getAsyncSupported()));

        if (perApplicationScope != null) {
          httpHandler = new PerApplicationScopeHttpHandler(httpHandler, perApplicationScope);
        }

        httpServer.getServerConfiguration().addHttpHandler(httpHandler, combinePaths(combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getSoapPath()), normalizePath(webServiceInstaller.getPath())));
        LoggerManager.getLogger(GrizzlyInitializingBean.class).info("Grizzly installed web service(%s)", webServiceInstaller.getService().getClass().getName());
      }
    }

    try {
      httpServer.start();

      if (secureNetworkListener != null) {
        secureNetworkListener.getFilterChain().add(secureNetworkListener.getFilterChain().size() - 1, new ClientAuthProxyFilter(sslInfo.isProxyMode()));
      }
    } catch (IOException ioException) {
      if (!(ioException instanceof BindException)) {
        throw new GrizzlyInitializationException(ioException);
      }
    }

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {

      GrizzlyWebAppState webAppState = webAppStateFor(webApplicationOption.getContextPath());

      if (webApplicationOption.getJaxRSOption() != null) {
        webAppState.getWebAppContext().addServlet("JAX-RS Application", new ServletContainer(resourceConfig)).addMapping(webApplicationOption.getJaxRSOption().getRestPath() + "/*");
      }

      if (webApplicationOption.getSpringSupportOption() != null) {
        webAppState.getWebAppContext().addListener(new GrizzlyRequestContextListener());
      }

      if (webAppState.getTyrusGrizzlyServerContainer() != null) {
        webAppState.getTyrusGrizzlyServerContainer().doneDeployment();
        try {
          webAppState.getTyrusGrizzlyServerContainer().start();
        } catch (Exception exception) {
          throw new GrizzlyInitializationException(exception);
        }
      }

      for (ListenerInstaller listenerInstaller : webAppState.getListenerInstallerList()) {
        try {

          Map<String, String> contextParameters;

          webAppState.getWebAppContext().addListener(listenerInstaller.getListener());
          if ((contextParameters = listenerInstaller.getContextParameters()) != null) {
            for (Map.Entry<String, String> parameterEntry : contextParameters.entrySet()) {
              webAppState.getWebAppContext().addContextInitParameter(parameterEntry.getKey(), parameterEntry.getValue());
            }
          }

          LoggerManager.getLogger(GrizzlyInitializingBean.class).info("Grizzly installed listener(%s)", listenerInstaller.getListener().getClass().getName());
        } catch (Exception exception) {
          throw new GrizzlyInitializationException(exception);
        }
      }
      for (FilterInstaller filterInstaller : webAppState.getFilterInstallerList()) {
        try {

          FilterRegistration filterRegistration;
          Map<String, String> initParameters;
          String urlPattern;

          filterRegistration = webAppState.getWebAppContext().addFilter(filterInstaller.getDisplayName(), filterInstaller.getFilter());
          filterRegistration.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST), filterInstaller.isMatchAfter(), ((urlPattern = filterInstaller.getUrlPattern()) == null) ? "/*" : urlPattern);
          if (filterInstaller.getAsyncSupported() != null) {
            filterRegistration.setAsyncSupported(filterInstaller.getAsyncSupported());
          }
          if ((initParameters = filterInstaller.getInitParameters()) != null) {
            filterRegistration.setInitParameters(initParameters);
          }

          LoggerManager.getLogger(GrizzlyInitializingBean.class).info("Grizzly installed filter(%s)", filterInstaller.getDisplayName());
        } catch (Exception exception) {
          throw new GrizzlyInitializationException(exception);
        }
      }
      // Registered after the installer filters with isMatchAfter=false, which Grizzly places at the front of the chain
      // in reverse order of registration, so requests run through the scope filter, then the context filter, and only
      // then any installer-declared filter.
      if ((webApplicationOption.getJaxRSOption() != null) && PerApplicationContext.isBound()) {

        // adopts the map already attached to this (refresh) thread; the filter never creates a context of its own
        FilterRegistration perApplicationContextFilterRegistration = webAppState.getWebAppContext().addFilter("per-application-context", new PerApplicationContextFilter(new PerApplicationContext(), suppressConnectionClosedException));

        perApplicationContextFilterRegistration.setAsyncSupported(true);
        perApplicationContextFilterRegistration.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST, DispatcherType.ASYNC), false, webApplicationOption.getJaxRSOption().getRestPath() + "/*");
      }
      if (perApplicationScope != null) {

        FilterRegistration perApplicationScopeFilterRegistration = webAppState.getWebAppContext().addFilter("per-application-scope", new PerApplicationScopeFilter(perApplicationScope, suppressConnectionClosedException));

        perApplicationScopeFilterRegistration.setAsyncSupported(true);
        perApplicationScopeFilterRegistration.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST, DispatcherType.ASYNC), false, "/*");
      }
      for (ServletInstaller servletInstaller : webAppState.getServletInstallerList()) {
        try {

          ServletRegistration servletRegistration;
          Map<String, String> initParameters;
          String urlPattern;

          servletRegistration = webAppState.getWebAppContext().addServlet(servletInstaller.getDisplayName(), servletInstaller.getServlet());
          servletRegistration.addMapping(((urlPattern = servletInstaller.getUrlPattern()) == null) ? "/*" : urlPattern);
          if (servletInstaller.getLoadOnStartup() != null) {
            servletRegistration.setLoadOnStartup(servletInstaller.getLoadOnStartup());
          }
          if (servletInstaller.getAsyncSupported() != null) {
            servletRegistration.setAsyncSupported(servletInstaller.getAsyncSupported());
          }
          if ((initParameters = servletInstaller.getInitParameters()) != null) {
            servletRegistration.setInitParameters(initParameters);
          }

          LoggerManager.getLogger(GrizzlyInitializingBean.class).info("Grizzly installed servlet(%s)", servletInstaller.getDisplayName());
        } catch (Exception exception) {
          throw new GrizzlyInitializationException(exception);
        }
      }

      webAppState.getWebAppContext().deploy(httpServer);
    }

    LoggerManager.getLogger(GrizzlyInitializingBean.class).info("Grizzly service started...");
  }

  /**
   * Normalizes a path segment to have a leading slash and no trailing slash.
   *
   * @param path raw path fragment, possibly {@code null}
   * @return normalized path, or {@code null} when the input is {@code null}
   */
  private String normalizePath (String path) {

    if (path != null) {
      if (path.isEmpty()) {

        return "/";
      } else if ((path.length() > 1) && path.endsWith("/")) {

        return (path.charAt(0) != '/') ? '/' + path.substring(0, path.length() - 1) : path.substring(0, path.length() - 1);
      } else {

        return (path.charAt(0) != '/') ? '/' + path : path;
      }
    }

    return null;
  }

  /**
   * Appends an extension path to a context path, handling null, empty, and root-only values correctly.
   *
   * @param contextPath   base servlet context path
   * @param extensionPath path fragment to append
   * @return combined path
   */
  private String combinePaths (String contextPath, String extensionPath) {

    return ((extensionPath == null) || (extensionPath.isEmpty()) || "/".equals(extensionPath)) ? contextPath : ((contextPath == null) || (contextPath.isEmpty()) || "/".equals(contextPath)) ? extensionPath : contextPath + extensionPath;
  }

  /**
   * Registers the active Spring {@link ApplicationContext} in a globally accessible wrapper.
   *
   * @param applicationContext current Spring application context
   */
  @Override
  public void setApplicationContext (ApplicationContext applicationContext) {

    ExposedApplicationContext.register(applicationContext);
  }

  /**
   * Stops all WebSocket containers and shuts down the Grizzly server.
   */
  @Override
  public synchronized void destroy () {

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {

      GrizzlyWebAppState webAppState;

      if ((webAppState = webAppStateMap.get(webApplicationOption.getContextPath())) != null) {
        if (webAppState.getTyrusGrizzlyServerContainer() != null) {
          webAppState.getTyrusGrizzlyServerContainer().stop();
        }
      }
    }

    if (httpServer != null) {
      httpServer.shutdown();
    }
  }

  /**
   * Applies optional header size, IO strategy, worker pool bounds, and monitoring probes to a network listener.
   *
   * @param networkListener listener to configure
   * @return the same listener instance
   */
  private NetworkListener configureNetworkListener (NetworkListener networkListener) {

    if (maxHttpHeaderSize != null) {
      networkListener.setMaxHttpHeaderSize(maxHttpHeaderSize);
    }
    if (ioStrategy != null) {
      networkListener.getTransport().setIOStrategy(ioStrategy);
    }
    if (initialWorkerPoolSize != null) {
      networkListener.getTransport().getWorkerThreadPoolConfig().setCorePoolSize(initialWorkerPoolSize);
    }
    if (maximumWorkerPoolSize != null) {
      networkListener.getTransport().getWorkerThreadPoolConfig().setMaxPoolSize(maximumWorkerPoolSize);
    }

    // TODO: When grizzly 5.x BOM is no longer a snapshot
    // VirtualThreadExecutorService.createInstance(configureThreadPoolConfig(networkListener, threadPool));
    // transport.setWorkerThreadPool(workerExecutorService);

    if (threadPoolProbe != null) {
      networkListener.getTransport().getWorkerThreadPoolConfig().getInitialMonitoringConfig().addProbes(threadPoolProbe);
    }

    return networkListener;
  }

  /**
   * Creates a secure {@link NetworkListener} configured with the key and trust stores from the given SSL info.
   *
   * @param sslInfo SSL configuration specifying port, keystores, and client-auth requirements
   * @return configured HTTPS listener
   * @throws IOException              if key material cannot be read from the secure stores
   * @throws ResourceException        if the secure stores cannot supply the credential bytes
   * @throws GeneralSecurityException if a store cannot be loaded or a named provider cannot supply a required service
   */
  private NetworkListener generateSecureNetworkListener (SSLInfo sslInfo)
    throws IOException, ResourceException, GeneralSecurityException {

    NetworkListener secureListener = new NetworkListener("grizzlySecure", host, sslInfo.getPort());

    secureListener.setSecure(true);
    secureListener.setSSLEngineConfig(newSSLEngineConfigurator(sslInfo));

    return secureListener;
  }

  /**
   * Builds the server-mode SSL engine configurator from the given SSL info.
   * Store types, store providers, the JSSE provider, protocols, and cipher suites are applied only when set on the {@link SSLInfo}; otherwise Grizzly's defaults remain in effect.
   * When {@link SSLInfo#getSslProvider()} is set, the key manager factory, trust manager factory, and SSL context all come from that provider, because Grizzly's own configurator always selects the first registered provider for them.
   *
   * @param sslInfo SSL configuration specifying keystores, providers, protocols, cipher suites, and client-auth requirements
   * @return a configured SSL engine configurator
   * @throws IOException              if key material cannot be read from the secure stores
   * @throws ResourceException        if the secure stores cannot supply the credential bytes
   * @throws GeneralSecurityException if a store cannot be loaded or a named provider cannot supply a required service
   */
  static SSLEngineConfigurator newSSLEngineConfigurator (SSLInfo sslInfo)
    throws IOException, ResourceException, GeneralSecurityException {

    SSLContext sslContext;

    if (sslInfo.getSslProvider() != null) {
      sslContext = newProviderSSLContext(sslInfo);
    } else {

      SSLContextConfigurator sslContextConfigurator = new SSLContextConfigurator();

      if (sslInfo.getKeySecureStore() != null) {
        sslContextConfigurator.setKeyStoreBytes(sslInfo.getKeySecureStore().getBytes());
        sslContextConfigurator.setKeyStorePass(sslInfo.getKeySecureStore().getPassword());
        if (sslInfo.getKeyStoreType() != null) {
          sslContextConfigurator.setKeyStoreType(sslInfo.getKeyStoreType());
        }
        if (sslInfo.getKeyStoreProvider() != null) {
          sslContextConfigurator.setKeyStoreProvider(sslInfo.getKeyStoreProvider());
        }
      }

      if (sslInfo.getTrustSecureStore() != null) {
        sslContextConfigurator.setTrustStoreBytes(sslInfo.getTrustSecureStore().getBytes());
        sslContextConfigurator.setTrustStorePass(sslInfo.getTrustSecureStore().getPassword());
        if (sslInfo.getTrustStoreType() != null) {
          sslContextConfigurator.setTrustStoreType(sslInfo.getTrustStoreType());
        }
        if (sslInfo.getTrustStoreProvider() != null) {
          sslContextConfigurator.setTrustStoreProvider(sslInfo.getTrustStoreProvider());
        }
      }

      sslContext = sslContextConfigurator.createSSLContext(true);
    }

    /* SSLEngineConfigurator parameters are (sslContext, clientMode, needClientAuth, wantClientAuth):
     *  - clientMode is false so this side operates in server mode and drives the handshake.
     *  - needClientAuth tracks requireClientAuth, making a client certificate mandatory when configured.
     *  - wantClientAuth must be the inverse of requireClientAuth, and must never be hardcoded true. JSSE
     *    applies wantClientAuth after needClientAuth, so a true value overrides need and silently downgrades
     *    mandatory client authentication to optional, letting certificate-less clients through. Requesting a
     *    certificate optionally only when it is not required keeps mutual TLS enforceable while still exposing
     *    any presented certificate to the ClientAuthProxyFilter.
     */
    SSLEngineConfigurator sslEngineConfig = new SSLEngineConfigurator(sslContext, false, sslInfo.isRequireClientAuth(), !sslInfo.isRequireClientAuth());

    if (sslInfo.getIncludeProtocols() != null) {
      sslEngineConfig.setEnabledProtocols(sslInfo.getIncludeProtocols());
    }
    if (sslInfo.getIncludeCipherSuites() != null) {
      sslEngineConfig.setEnabledCipherSuites(sslInfo.getIncludeCipherSuites());
    }

    return sslEngineConfig;
  }

  /**
   * Creates the SSL context entirely from the JSSE provider named by {@link SSLInfo#getSslProvider()}, loading each store with the configured type and provider.
   * Stores that are not configured are simply omitted, and an omitted truststore leaves trust to the provider's default trust manager.
   * The key manager and trust manager factories use the {@code PKIX} algorithm.
   *
   * @param sslInfo SSL configuration naming the JSSE provider
   * @return an initialized SSL context
   * @throws IOException              if key material cannot be read from the secure stores
   * @throws ResourceException        if the secure stores cannot supply the credential bytes
   * @throws GeneralSecurityException if a store cannot be loaded or the provider cannot supply a required service
   */
  private static SSLContext newProviderSSLContext (SSLInfo sslInfo)
    throws IOException, ResourceException, GeneralSecurityException {

    SSLContext sslContext = SSLContext.getInstance("TLS", sslInfo.getSslProvider());
    KeyManager[] keyManagers = null;
    TrustManager[] trustManagers = null;

    if (sslInfo.getKeySecureStore() != null) {

      KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance("PKIX", sslInfo.getSslProvider());
      char[] keyPassword = sslInfo.getKeySecureStore().getPassword().toCharArray();

      keyManagerFactory.init(loadStore(sslInfo.getKeySecureStore(), sslInfo.getKeyStoreType(), sslInfo.getKeyStoreProvider()), keyPassword);
      keyManagers = keyManagerFactory.getKeyManagers();
    }

    if (sslInfo.getTrustSecureStore() != null) {

      TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance("PKIX", sslInfo.getSslProvider());

      trustManagerFactory.init(loadStore(sslInfo.getTrustSecureStore(), sslInfo.getTrustStoreType(), sslInfo.getTrustStoreProvider()));
      trustManagers = trustManagerFactory.getTrustManagers();
    }

    sslContext.init(keyManagers, trustManagers, null);

    return sslContext;
  }

  /**
   * Loads a keystore from the secure store's bytes, defaulting the type to {@code JKS} as Grizzly does.
   *
   * @param secureStore  the bytes and password of the store
   * @param type         the store type, or {@code null} for {@code JKS}
   * @param providerName the store provider, or {@code null} for the first provider supporting the type
   * @return the loaded store
   * @throws IOException              if the bytes cannot be read
   * @throws ResourceException        if the secure store cannot supply its bytes
   * @throws GeneralSecurityException if the store type or provider is unavailable or the store cannot be loaded
   */
  private static KeyStore loadStore (SecureStore secureStore, String type, String providerName)
    throws IOException, ResourceException, GeneralSecurityException {

    String storeType = (type == null) ? "JKS" : type;
    KeyStore keyStore = (providerName == null) ? KeyStore.getInstance(storeType) : KeyStore.getInstance(storeType, providerName);

    keyStore.load(new ByteArrayInputStream(secureStore.getBytes()), secureStore.getPassword().toCharArray());

    return keyStore;
  }
}
