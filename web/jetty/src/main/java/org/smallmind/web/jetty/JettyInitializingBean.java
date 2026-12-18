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
package org.smallmind.web.jetty;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import jakarta.servlet.DispatcherType;
import jakarta.xml.ws.Endpoint;
import com.sun.net.httpserver.HttpContext;
import org.eclipse.jetty.ee10.servlet.FilterHolder;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.ee10.servlet.ServletHolder;
import org.eclipse.jetty.ee10.websocket.jakarta.server.config.JakartaWebSocketServletContainerInitializer;
import org.eclipse.jetty.http.HttpVersion;
import org.eclipse.jetty.http.spi.JettyHttpServer;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.SecureRequestCustomizer;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.server.handler.ContextHandler;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.server.handler.ResourceHandler;
import org.eclipse.jetty.util.resource.ResourceFactory;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.servlet.ServletContainer;
import org.smallmind.nutsnbolts.context.PerApplicationContext;
import org.smallmind.nutsnbolts.context.web.PerApplicationContextFilter;
import org.smallmind.nutsnbolts.resource.ResourceException;
import org.smallmind.nutsnbolts.scope.PerApplicationScope;
import org.smallmind.nutsnbolts.scope.ScopeException;
import org.smallmind.nutsnbolts.scope.web.PerApplicationScopeFilter;
import org.smallmind.scribe.pen.LoggerManager;
import org.smallmind.web.jersey.spring.ExposedApplicationContext;
import org.smallmind.web.jetty.installer.FilterInstaller;
import org.smallmind.web.jetty.installer.ListenerInstaller;
import org.smallmind.web.jetty.installer.ServletInstaller;
import org.smallmind.web.jetty.installer.WebServiceInstaller;
import org.smallmind.web.jetty.option.WebApplicationOption;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

/**
 * Spring-managed bean that constructs, configures, and starts a Jetty server from the provided web application options, installers, and optional SSL, JAX-RS, WebSocket, and Spring request context settings.
 */
public class JettyInitializingBean implements JettyWebAppStateLocator, InitializingBean, DisposableBean, ApplicationContextAware, ApplicationListener<ContextRefreshedEvent> {

  private final HashMap<String, JettyWebAppState> webAppStateMap = new HashMap<>();
  private Server server;
  private ResourceConfig resourceConfig;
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
   * Sets the host address Jetty binds to; {@code null} causes Jetty to bind on all interfaces.
   *
   * @param host the network interface address, or {@code null} for all interfaces
   */
  public void setHost (String host) {

    this.host = host;
  }

  /**
   * Sets the HTTP port used for insecure connections.
   *
   * @param port the port number to listen on
   */
  public void setPort (int port) {

    this.port = port;
  }

  /**
   * Supplies SSL configuration used to create an HTTPS connector.
   *
   * @param sslInfo keystore, truststore, and port settings for HTTPS
   */
  public void setSslInfo (SSLInfo sslInfo) {

    this.sslInfo = sslInfo;
  }

  /**
   * Sets the Jersey {@link ResourceConfig} used when a JAX-RS servlet is created.
   *
   * @param resourceConfig the Jersey application configuration
   */
  public void setResourceConfig (ResourceConfig resourceConfig) {

    this.resourceConfig = resourceConfig;
  }

  /**
   * Sets the web application option descriptors that drive context creation.
   *
   * @param webApplicationOptions one descriptor per web application context
   */
  public void setWebApplicationOptions (WebApplicationOption[] webApplicationOptions) {

    this.webApplicationOptions = webApplicationOptions;
  }

  /**
   * Sets the minimum number of threads Jetty keeps alive in its worker pool.
   *
   * @param initialWorkerPoolSize minimum thread count, or {@code null} to use the Jetty default
   */
  public void setInitialWorkerPoolSize (Integer initialWorkerPoolSize) {

    this.initialWorkerPoolSize = initialWorkerPoolSize;
  }

  /**
   * Sets the maximum number of threads Jetty may create in its worker pool.
   *
   * @param maximumWorkerPoolSize maximum thread count, or {@code null} to use the Jetty default
   */
  public void setMaximumWorkerPoolSize (Integer maximumWorkerPoolSize) {

    this.maximumWorkerPoolSize = maximumWorkerPoolSize;
  }

  /**
   * Limits the size of HTTP request and response headers Jetty will accept.
   *
   * @param maxHttpHeaderSize maximum header size in bytes, or {@code null} to use the Jetty default
   */
  public void setMaxHttpHeaderSize (Integer maxHttpHeaderSize) {

    this.maxHttpHeaderSize = maxHttpHeaderSize;
  }

  /**
   * Controls whether Jetty exposes an insecure HTTP connector alongside any HTTPS connector.
   *
   * @param allowInsecure {@code true} to add an HTTP connector
   */
  public void setAllowInsecure (boolean allowInsecure) {

    this.allowInsecure = allowInsecure;
  }

  /**
   * Configures whether connection-closed exceptions from the per-application filter are suppressed.
   *
   * @param suppressConnectionClosedException {@code true} to suppress benign connection-closed errors
   */
  public void setSuppressConnectionClosedException (boolean suppressConnectionClosedException) {

    this.suppressConnectionClosedException = suppressConnectionClosedException;
  }

  /**
   * Sets the {@link PerApplicationScope} bound on request threads. The scope is resolved once, through
   * {@link PerApplicationScope#resolve}, when {@link #onApplicationEvent} runs on the thread refreshing the Spring
   * context: a scope set here is used, and {@code null} adopts whatever scope is bound on that thread. When the
   * resolved scope is non-null, a {@link PerApplicationScopeFilter} binding it is registered on {@code /*} of every
   * configured servlet context for {@code REQUEST} and {@code ASYNC} dispatches, so every servlet reached through the
   * filter chain (JAX-RS, installer-declared) and every {@code AsyncContext.dispatch} leg runs bound, and each JAX-WS
   * {@code HttpContext} receives a {@link PerApplicationScopeHttpFilter}. The WebSocket upgrade filter precedes this
   * filter in the chain, so the upgrade itself is not bound. Independently, when a JAX-RS option is configured and a
   * {@code PerApplicationContext} is attached to the thread that refreshes the Spring context, a
   * {@code PerApplicationContextFilter} binding that context is registered on the REST path for {@code REQUEST} and
   * {@code ASYNC} dispatches; no context filter is registered otherwise, so a scope-only deployment leaves no context
   * on its workers. Work that leaves the filter chain is not bound: {@code AsyncContext.start}, {@code ReadListener}
   * / {@code WriteListener} callbacks, WebSocket endpoint callbacks, and JAX-WS endpoints given their own
   * {@code Executor} must hold this scope and run their bodies through its {@code run} / {@code call}. Library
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
   * Enables verbose SOAP adapter request/response dumping for diagnostic purposes.
   *
   * @param debug {@code true} to activate SOAP transport logging
   */
  public void setDebug (boolean debug) {

    this.debug = debug;
  }

  /**
   * Validates that all configured web application options use unique context paths and seeds the web-app state map.
   *
   * @throws JettyInitializationException if two options share the same context path
   */
  @Override
  public void afterPropertiesSet () {

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {
      if (webAppStateMap.containsKey(webApplicationOption.getContextPath())) {
        throw new JettyInitializationException("Duplicate context paths(%s) are not allowed", webApplicationOption.getContextPath());
      } else {
        webAppStateMap.put(webApplicationOption.getContextPath(), new JettyWebAppState());
      }
    }
  }

  /**
   * Returns the {@link JettyWebAppState} associated with the given context path.
   *
   * @param context the context path whose state is requested
   * @return the state bucket for that context
   * @throws JettyInitializationException if the context path is blank or was never configured
   */
  @Override
  public JettyWebAppState webAppStateFor (String context) {

    if ((context == null) || context.isEmpty()) {
      throw new JettyInitializationException("Missing context path");
    } else {

      JettyWebAppState webAppState;

      if ((webAppState = webAppStateMap.get(context)) == null) {
        throw new JettyInitializationException("The context path(%s) was not properly initialized", context);
      } else {

        return webAppState;
      }
    }
  }

  /**
   * Registers the Spring application context with {@link ExposedApplicationContext} so Jersey can access it.
   *
   * @param applicationContext the Spring application context
   */
  @Override
  public void setApplicationContext (ApplicationContext applicationContext) {

    ExposedApplicationContext.register(applicationContext);
  }

  /**
   * Builds and starts the Jetty server when the Spring context finishes refreshing, wiring all connectors, handlers, servlets, filters, listeners, SOAP endpoints, and optional WebSocket support.
   *
   * @param contextRefreshedEvent the Spring context-refreshed event that triggers server startup
   * @throws JettyInitializationException if any part of server construction or startup fails
   * @throws ScopeException               if a {@code PerApplicationScope} was set on this bean and a different scope is
   *                                      bound on the thread delivering the event
   */
  @Override
  public void onApplicationEvent (ContextRefreshedEvent contextRefreshedEvent) {

    QueuedThreadPool threadPool = new QueuedThreadPool();
    HttpConfiguration httpConfig = new HttpConfiguration();
    ContextHandlerCollection contextHandlerCollection = new ContextHandlerCollection();

    perApplicationScope = PerApplicationScope.resolve(perApplicationScope);

    if (debug) {
      System.setProperty("com.sun.xml.ws.transport.http.HttpAdapter.dump", "true");
    }

    if (initialWorkerPoolSize != null) {
      threadPool.setMinThreads(initialWorkerPoolSize);
    }
    if (maximumWorkerPoolSize != null) {
      threadPool.setMaxThreads(maximumWorkerPoolSize);
    }

    server = new Server(threadPool);

    httpConfig.setOutputBufferSize(32768);
    httpConfig.setSendServerVersion(true);
    httpConfig.setSendDateHeader(false);
    if (maxHttpHeaderSize != null) {
      httpConfig.setRequestHeaderSize(maxHttpHeaderSize);
      httpConfig.setResponseHeaderSize(maxHttpHeaderSize);
    }

    if (sslInfo != null) {

      ServerConnector sslConnector;
      SslContextFactory.Server sslContextFactory = newSslContextFactory(sslInfo);
      HttpConfiguration httpsConfig = new HttpConfiguration(httpConfig);

      httpsConfig.setSecureScheme("https");
      httpsConfig.setSecurePort(sslInfo.getPort());
      httpsConfig.addCustomizer(new SecureRequestCustomizer());

      sslConnector = new ServerConnector(server, new SslConnectionFactory(sslContextFactory, HttpVersion.HTTP_1_1.asString()), new HttpConnectionFactory(httpsConfig));
      sslConnector.setHost(host);
      sslConnector.setPort(sslInfo.getPort());

      server.addConnector(sslConnector);
    }
    if (allowInsecure) {

      ServerConnector httpConnector = new ServerConnector(server, new HttpConnectionFactory(httpConfig));

      httpConnector.setHost(host);
      httpConnector.setPort(port);

      server.addConnector(httpConnector);
    } else if (sslInfo == null) {
      throw new JettyInitializationException("Instance is not configured to allow insecure connection, and does not provide any ssl info");
    }

    server.setHandler(contextHandlerCollection);

    for (WebApplicationOption webApplicationOption : webApplicationOptions) {

      JettyWebAppState webAppState = webAppStateFor(webApplicationOption.getContextPath());

      if (webApplicationOption.getClassLoaderResourceOption() != null) {

        ContextHandler staticContextHandler = new ContextHandler(combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getClassLoaderResourceOption().getStaticPath()));
        ResourceHandler staticResourceHandler = new ResourceHandler();

        staticResourceHandler.setBaseResource(ResourceFactory.of(staticResourceHandler).newClassLoaderResource("/", false));
        staticContextHandler.setHandler(staticResourceHandler);
        contextHandlerCollection.addHandler(staticContextHandler);
      }

      if (webApplicationOption.getDocumentRootOption() != null) {
        for (Map.Entry<String, String> documentRootEntry : webApplicationOption.getDocumentRootOption().getDocumentRoots().entrySet()) {

          ContextHandler documentContextHandler = new ContextHandler(combinePaths(combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getDocumentRootOption().getDocumentPath()), normalizePath(documentRootEntry.getKey())));
          ResourceHandler documentResourceHandler = new ResourceHandler();

          documentResourceHandler.setBaseResource(ResourceFactory.of(documentResourceHandler).newResource(Paths.get(documentRootEntry.getValue())));
          documentContextHandler.setHandler(documentResourceHandler);

          contextHandlerCollection.addHandler(documentContextHandler);
        }
      }

      if (!webAppState.getWebServiceInstallerList().isEmpty()) {

        JettyHttpServer jettyHttpServer = new JettyHttpServer(server, true);

        for (WebServiceInstaller webServiceInstaller : webAppState.getWebServiceInstallerList()) {

          HttpContext httpContext = jettyHttpServer.createContext(combinePaths(combinePaths(webApplicationOption.getContextPath(), webApplicationOption.getSoapPath()), normalizePath(webServiceInstaller.getPath())));
          Endpoint endpoint = Endpoint.create(webServiceInstaller.getService());

          if (perApplicationScope != null) {
            httpContext.getFilters().add(new PerApplicationScopeHttpFilter(perApplicationScope));
          }

          endpoint.publish(httpContext);
        }
      }

      if ((!webAppState.getListenerInstallerList().isEmpty()) || (!webAppState.getFilterInstallerList().isEmpty()) || (!webAppState.getServletInstallerList().isEmpty()) || (webApplicationOption.getJaxRSOption() != null) || (webApplicationOption.getSpringSupportOption() != null) || (webApplicationOption.getWebSocketOption() != null)) {

        ServletContextHandler servletContextHandler = new ServletContextHandler(ServletContextHandler.NO_SESSIONS);

        servletContextHandler.setContextPath(webApplicationOption.getContextPath());

        if (perApplicationScope != null) {

          FilterHolder perApplicationScopeFilterHolder = new FilterHolder(new PerApplicationScopeFilter(perApplicationScope, suppressConnectionClosedException));

          perApplicationScopeFilterHolder.setName("per-application-scope");
          perApplicationScopeFilterHolder.setDisplayName("per-application-scope");
          perApplicationScopeFilterHolder.setAsyncSupported(true);

          servletContextHandler.addFilter(perApplicationScopeFilterHolder, "/*", EnumSet.of(DispatcherType.REQUEST, DispatcherType.ASYNC));
        }

        // Added before the installer filters so that Jetty's in-order chain runs the scope filter, then this one, and
        // only then any installer-declared filter.
        if ((webApplicationOption.getJaxRSOption() != null) && PerApplicationContext.isBound()) {

          // adopts the map already attached to this (refresh) thread; the filter never creates a context of its own
          FilterHolder perApplicationContextFilterHolder = new FilterHolder(new PerApplicationContextFilter(new PerApplicationContext(), suppressConnectionClosedException));

          perApplicationContextFilterHolder.setName("per-application-context");
          perApplicationContextFilterHolder.setDisplayName("per-application-context");
          perApplicationContextFilterHolder.setAsyncSupported(true);

          servletContextHandler.addFilter(perApplicationContextFilterHolder, webApplicationOption.getJaxRSOption().getRestPath() + "/*", EnumSet.of(DispatcherType.REQUEST, DispatcherType.ASYNC));
        }

        for (ListenerInstaller listenerInstaller : webAppState.getListenerInstallerList()) {
          try {

            Map<String, String> contextParameters;

            servletContextHandler.addEventListener(listenerInstaller.getListener());
            if ((contextParameters = listenerInstaller.getContextParameters()) != null) {
              for (Map.Entry<String, String> parameterEntry : contextParameters.entrySet()) {
                servletContextHandler.setInitParameter(parameterEntry.getKey(), parameterEntry.getValue());
              }
            }
          } catch (NoSuchMethodException | InstantiationException | IllegalAccessException | InvocationTargetException exception) {
            throw new JettyInitializationException(exception);
          }
        }
        for (FilterInstaller filterInstaller : webAppState.getFilterInstallerList()) {
          try {

            FilterHolder filterHolder = new FilterHolder(filterInstaller.getFilter());
            String urlPattern;

            filterHolder.setName(filterInstaller.getDisplayName());
            filterHolder.setDisplayName(filterInstaller.getDisplayName());
            if (filterInstaller.getAsyncSupported() != null) {
              filterHolder.setAsyncSupported(filterInstaller.getAsyncSupported());
            }
            if (filterInstaller.getInitParameters() != null) {
              filterHolder.setInitParameters(filterInstaller.getInitParameters());
            }

            servletContextHandler.addFilter(filterHolder, ((urlPattern = filterInstaller.getUrlPattern()) == null) ? "/*" : urlPattern, EnumSet.of(DispatcherType.REQUEST));
          } catch (IllegalAccessException | InstantiationException exception) {
            throw new JettyInitializationException(exception);
          }
        }
        for (ServletInstaller servletInstaller : webAppState.getServletInstallerList()) {
          try {

            ServletHolder servletHolder = new ServletHolder(servletInstaller.getServlet());
            String urlPattern;

            servletHolder.setName(servletInstaller.getDisplayName());
            servletHolder.setDisplayName(servletInstaller.getDisplayName());
            if (servletInstaller.getLoadOnStartup() != null) {
              servletHolder.setInitOrder(servletInstaller.getLoadOnStartup());
            }
            if (servletInstaller.getAsyncSupported() != null) {
              servletHolder.setAsyncSupported(servletInstaller.getAsyncSupported());
            }
            if (servletInstaller.getInitParameters() != null) {
              servletHolder.setInitParameters(servletInstaller.getInitParameters());
            }

            servletContextHandler.addServlet(servletHolder, ((urlPattern = servletInstaller.getUrlPattern()) == null) ? "/*" : urlPattern);
          } catch (IllegalAccessException | InstantiationException exception) {
            throw new JettyInitializationException(exception);
          }
        }

        if (webApplicationOption.getJaxRSOption() != null) {

          ServletHolder jerseyServletHolder = new ServletHolder(new ServletContainer(resourceConfig));

          jerseyServletHolder.setName("JAX-RS Application");
          jerseyServletHolder.setDisplayName("JAX-RS Application");

          servletContextHandler.addServlet(jerseyServletHolder, webApplicationOption.getJaxRSOption().getRestPath() + "/*");
        }

        if (webApplicationOption.getSpringSupportOption() != null) {
          servletContextHandler.addEventListener(new JettyRequestContextListener());
        }

        if (webApplicationOption.getWebSocketOption() != null) {
          try {
            JakartaWebSocketServletContainerInitializer.configure(servletContextHandler, (servletContext, serverContainer) -> serverContainer.setDefaultMaxSessionIdleTimeout(webApplicationOption.getWebSocketOption().getMaxSessionIdleTimeout()));
          } catch (Exception exception) {
            throw new JettyInitializationException(exception);
          }
        }

        contextHandlerCollection.addHandler(servletContextHandler);
      }
    }

    try {
      server.start();

      LoggerManager.getLogger(JettyInitializingBean.class).info("Jetty service started...");
    } catch (Exception exception) {
      throw new JettyInitializationException(exception);
    }
  }

  /**
   * Builds the Jetty SSL context factory from the supplied configuration.
   * Store types, store providers, the JSSE provider, protocols, and cipher suites are applied only when set on the {@link SSLInfo}; otherwise Jetty's defaults remain in effect.
   *
   * @param sslInfo the keystore, truststore, and optional provider and protocol settings
   * @return a configured server SSL context factory
   * @throws JettyInitializationException if a store cannot be read
   */
  static SslContextFactory.Server newSslContextFactory (SSLInfo sslInfo) {

    SslContextFactory.Server sslContextFactory = new SslContextFactory.Server();

    sslContextFactory.setKeyStorePassword(sslInfo.getKeySSLStore().getPassword());
    try {
      sslContextFactory.setKeyStoreResource(new ByteArrayResource(sslInfo.getKeySSLStore().getBytes()));
    } catch (IOException | ResourceException exception) {
      throw new JettyInitializationException(exception);
    }

    sslContextFactory.setTrustStorePassword(sslInfo.getTrustSSLStore().getPassword());
    try {
      sslContextFactory.setTrustStoreResource(new ByteArrayResource(sslInfo.getTrustSSLStore().getBytes()));
    } catch (IOException | ResourceException exception) {
      throw new JettyInitializationException(exception);
    }

    sslContextFactory.setNeedClientAuth(sslInfo.isRequireClientAuth());

    if (sslInfo.getKeyStoreType() != null) {
      sslContextFactory.setKeyStoreType(sslInfo.getKeyStoreType());
    }
    if (sslInfo.getKeyStoreProvider() != null) {
      sslContextFactory.setKeyStoreProvider(sslInfo.getKeyStoreProvider());
    }
    if (sslInfo.getTrustStoreType() != null) {
      sslContextFactory.setTrustStoreType(sslInfo.getTrustStoreType());
    }
    if (sslInfo.getTrustStoreProvider() != null) {
      sslContextFactory.setTrustStoreProvider(sslInfo.getTrustStoreProvider());
    }
    if (sslInfo.getSslProvider() != null) {
      sslContextFactory.setProvider(sslInfo.getSslProvider());
    }
    if (sslInfo.getIncludeProtocols() != null) {
      sslContextFactory.setIncludeProtocols(sslInfo.getIncludeProtocols());
    }
    if (sslInfo.getIncludeCipherSuites() != null) {
      sslContextFactory.setIncludeCipherSuites(sslInfo.getIncludeCipherSuites());
    }

    return sslContextFactory;
  }

  /**
   * Ensures a path string has a single leading slash and no trailing slash, returning {@code "/"} for empty input.
   *
   * @param path the raw path to normalize
   * @return the normalized path, or {@code null} if the input was {@code null}
   */
  private String normalizePath (String path) {

    if (path != null) {
      if (path.length() == 0) {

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
   * Appends an extension path to a context path, returning either part alone when the other is null, empty, or {@code "/"}.
   *
   * @param contextPath   the base path
   * @param extensionPath the path segment to append
   * @return the combined path string
   */
  private String combinePaths (String contextPath, String extensionPath) {

    return ((extensionPath == null) || (extensionPath.isEmpty()) || "/".equals(extensionPath)) ? contextPath : ((contextPath == null) || (contextPath.isEmpty()) || "/".equals(contextPath)) ? extensionPath : contextPath + extensionPath;
  }

  /**
   * Stops the Jetty server, logging but not re-throwing any exception encountered during shutdown.
   */
  @Override
  public synchronized void destroy () {

    if (server != null) {
      try {
        server.stop();
      } catch (Exception exception) {
        LoggerManager.getLogger(JettyInitializingBean.class).error(exception);
      }
    }
  }
}
