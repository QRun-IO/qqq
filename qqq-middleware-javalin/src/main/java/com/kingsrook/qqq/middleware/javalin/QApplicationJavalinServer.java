/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.middleware.javalin;


import java.lang.ref.WeakReference;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import com.kingsrook.qqq.backend.core.actions.customizers.QCodeLoader;
import com.kingsrook.qqq.backend.core.cluster.ClusterBus;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QInstanceValidationException;
import com.kingsrook.qqq.backend.core.health.HealthMonitoringMetaData;
import com.kingsrook.qqq.backend.core.instances.AbstractQQQApplication;
import com.kingsrook.qqq.backend.core.instances.StandardDateColumnsCheck;
import com.kingsrook.qqq.backend.core.jobs.runtime.DurableJobsRuntime;
import com.kingsrook.qqq.backend.core.logging.LogUtils;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.utils.ClassPathUtils;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import com.kingsrook.qqq.middleware.javalin.QJavalinImplementation;
import com.kingsrook.qqq.middleware.javalin.QJavalinMetaData;
import com.kingsrook.qqq.middleware.javalin.cluster.JavalinClusterSupport;
import com.kingsrook.qqq.middleware.javalin.health.HealthJavalinMetaDataProducer;
import com.kingsrook.qqq.middleware.javalin.health.HealthRuntimeService;
import com.kingsrook.qqq.middleware.javalin.metadata.JavalinRouteProviderMetaData;
import com.kingsrook.qqq.middleware.javalin.routeproviders.BrandingAssetsRouteProvider;
import com.kingsrook.qqq.middleware.javalin.routeproviders.IsolatedSpaRouteProvider;
import com.kingsrook.qqq.middleware.javalin.routeproviders.NextDashboardRouteProvider;
import com.kingsrook.qqq.middleware.javalin.routeproviders.NextDashboardSecurityHeaders;
import com.kingsrook.qqq.middleware.javalin.routeproviders.ProcessBasedRouter;
import com.kingsrook.qqq.middleware.javalin.routeproviders.SimpleFileSystemDirectoryRouter;
import com.kingsrook.qqq.middleware.javalin.routeproviders.SpaPathUtils;
import com.kingsrook.qqq.middleware.javalin.routeproviders.handlers.RouteProviderAfterHandlerInterface;
import com.kingsrook.qqq.middleware.javalin.routeproviders.handlers.RouteProviderBeforeHandlerInterface;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractMiddlewareVersion;
import com.kingsrook.qqq.middleware.javalin.specs.UiApiRouteAuditor;
import com.kingsrook.qqq.middleware.javalin.specs.v1.MiddlewareVersionV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.RealtimeStreamSpecV1;
import com.kingsrook.qqq.middleware.javalin.terminallogin.TerminalLoginStore;
import io.javalin.Javalin;
import io.javalin.apibuilder.EndpointGroup;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import org.apache.commons.lang3.BooleanUtils;


/*******************************************************************************
 ** Second-generation qqq javalin server.
 **
 ** An evolution over the original QJavalinImplementation, which both managed
 ** the javalin instance itself, but also provided all of the endpoint handlers...
 ** This class instead just configures & starts the server.
 **
 ** Makes several setters available, to let application-developer choose what
 ** standard qqq endpoints are served (e.g., frontend-material-dashboard, the
 ** legacy-unversioned middleware, newer versioned-middleware, and additional qqq
 ** modules or application-defined services (both provided as instances of
 ** QJavalinRouteProviderInterface).
 **
 ** System property `qqq.javalin.hotSwapInstance` (defaults to false), causes the
 ** QInstance to be re-loaded every X millis, to avoid some server restarts while
 ** doing dev.
 **
 ** Admin dashboard selection: when the qqq-frontend-next jar is on the classpath
 ** its dashboard is served at "/" by default; otherwise the Material Dashboard is.
 ** Choose explicitly with withServeFrontendNext / withServeFrontendMaterialDashboard,
 ** or, when neither is set in code, with system property `qqq.javalin.frontend`
 ** set to `next`, `material` or `none`.
 *******************************************************************************/
public class QApplicationJavalinServer
{
   private static final QLogger LOG = QLogger.getLogger(QApplicationJavalinServer.class);

   private final HealthRuntimeService healthRuntimeService = new HealthRuntimeService();

   private final AbstractQQQApplication application;

   private Integer                              port                                = 8000;
   private Boolean                              serveFrontendMaterialDashboard      = null;
   private Boolean                              serveFrontendNext                   = null;
   private String                               frontendMaterialDashboardHostedPath = "/";
   private boolean                              serveLegacyUnversionedMiddlewareAPI = false;
   private Boolean                              strictUiApiRoutes                   = null;
   private List<AbstractMiddlewareVersion>      middlewareVersionList               = List.of(new MiddlewareVersionV1());
   private List<QJavalinRouteProviderInterface> additionalRouteProviders            = null;
   private Consumer<Javalin>                    javalinConfigurationCustomizer      = null;
   private Consumer<JavalinConfig>              javalinConfigCustomizer;
   private QJavalinMetaData                     javalinMetaData                     = null;

   private Consumer<NextDashboardSecurityHeaders> nextDashboardSecurityHeadersCustomizer = null;
   private Boolean                                sessionCookieHttpOnly                  = null;
   private Boolean                                sessionCookieSecure                    = null;
   private boolean                                terminalLoginEnabled                   = true;
   private QJavalinCorsPolicy                     corsPolicy                             = null;
   private Boolean                                csrfStrict                             = null;
   private List<String>                           csrfExemptPaths                        = null;
   private List<String>                           allowedPostLogoutRedirectUris          = null;
   private Boolean                                trustForwardedHeaders                  = null;
   private String                                 publicOrigin                           = null;

   private long                lastQInstanceHotSwapMillis;
   private long                millisBetweenHotSwaps = 2500;
   private Consumer<QInstance> hotSwapCustomizer     = null;

   private Javalin   service;
   private QInstance qInstance;

   private          Thread  drainShutdownHook;
   private volatile boolean stopped = false;



   /*******************************************************************************
    ** Constructor
    **
    *******************************************************************************/
   public QApplicationJavalinServer(AbstractQQQApplication application)
   {
      this.application = application;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public void start() throws QException
   {
      stopped = false;
      QInstance qInstance = application.defineValidatedQInstance();
      this.qInstance = qInstance;

      ////////////////////////////////////////////////////////////////////////////////
      // before anything listens or runs: a database that lacks a column this core //
      // needs would lose data quietly (a dropped audit, an aborted transaction),  //
      // so the application refuses to start and names what is missing            //
      ////////////////////////////////////////////////////////////////////////////////
      StandardDateColumnsCheck.verify(qInstance);

      if(qInstance.getSupplementalMetaData(HealthMonitoringMetaData.NAME) != null)
      {
         new HealthJavalinMetaDataProducer().produce(qInstance);
         if(qInstance.getRuntimeServices().stream().noneMatch(reference -> HealthRuntimeService.class.getName().equals(reference.getName())))
         {
            qInstance.withRuntimeService(new QCodeReference(HealthRuntimeService.class));
         }
      }

      QJavalinMetaData javalinMetaData = getJavalinMetaDataToUse(qInstance);
      if(javalinMetaData != null)
      {
         addRouteProvidersFromMetaData(javalinMetaData);
      }

      //////////////////////////////////////////////////////////////////////////
      // the versioned (v1) middleware and route authenticators read qInstance //
      // and javalin meta-data (e.g., SimpleRouteAuthenticator.setupSession,  //
      // uploaded-file archive table for multipart process uploads, the       //
      // access-log filter) from QJavalinImplementation's static state - set  //
      // both here, whether or not the legacy unversioned API (whose          //
      // constructor used to be the only thing that set them) is served       //
      //////////////////////////////////////////////////////////////////////////
      QJavalinImplementation.qInstance       = qInstance;
      QJavalinImplementation.javalinMetaData = javalinMetaData;

      //////////////////////////////////////////////////////////////////////////////////////////////
      // Use IsolatedSpaRouteProvider for Material Dashboard to get proper deep linking support.  //
      // This ensures the <base href> tag is injected into index.html, fixing relative URL        //
      // resolution for SPAs with "homepage": "." in package.json.                                //
      //                                                                                          //
      // Note: This must be added BEFORE Javalin.create() so that acceptJavalinConfig() is called //
      // during the configuration phase, setting up static file serving with the correct paths.   //
      //////////////////////////////////////////////////////////////////////////////////////////////
      boolean serveMaterial = getServeFrontendMaterialDashboard();
      boolean serveNext     = getServeFrontendNext();

      /////////////////////////////////////////////////////////////////////
      // server-mediated terminal login (UI API terminalLogin): on unless //
      // turned off; its verification page is the Next UI's when served  //
      /////////////////////////////////////////////////////////////////////
      TerminalLoginStore.setEnabled(terminalLoginEnabled);
      TerminalLoginStore.setServeFrontendNext(serveNext);
      if(serveMaterial && serveNext && "/".equals(SpaPathUtils.normalizePath(frontendMaterialDashboardHostedPath)))
      {
         throw (new QException("The Next dashboard is served at \"/\"; host the Material Dashboard at another path (withFrontendMaterialDashboardHostedPath) to serve both."));
      }

      if(serveMaterial)
      {
         if(getClass().getResource("/material-dashboard/index.html") == null)
         {
            LOG.warn("/material-dashboard/index.html resource was not found.  This might happen if you're using a local (e.g., within-IDE) snapshot version... Try updating pom.xml to reference a released version of qfmd?");
         }

         IsolatedSpaRouteProvider materialDashboardProvider = new IsolatedSpaRouteProvider(
            frontendMaterialDashboardHostedPath,
            "material-dashboard"  // classpath location (no leading slash for IsolatedSpaRouteProvider)
         )
            .withSpaIndexFile("material-dashboard/index.html")  // full classpath path required
            .withDeepLinking(true)
            .withLoadFromJar(true);

         addRouteProvider(materialDashboardProvider);
      }

      if(serveNext)
      {
         addRouteProvider(new NextDashboardRouteProvider().withSecurityHeadersCustomizer(nextDashboardSecurityHeadersCustomizer));
      }

      addRouteProvider(new BrandingAssetsRouteProvider());

      LOG.info("Admin dashboard selection", LogUtils.logPair("next", serveNext), LogUtils.logPair("materialDashboard", serveMaterial));

      ////////////////////////////////////////////////////////////////////////
      // the Material Dashboard calls the legacy unversioned API, which is  //
      // off by default (QRun-IO/qqq#1152): it must be turned on explicitly //
      ////////////////////////////////////////////////////////////////////////
      if(serveMaterial && !serveLegacyUnversionedMiddlewareAPI)
      {
         LOG.warn("The Material Dashboard is served, but the legacy unversioned middleware API it calls is not.  Call withServeLegacyUnversionedMiddlewareAPI(true) to serve it.");
      }

      ////////////////////////////////////////////////////////////////////////
      // resolve the cookie, CSRF and forwarded-header policy in one place  //
      // (QJavalinStartupPolicy, shared with the standalone server): cookies //
      // are HttpOnly and Secure (except plain-HTTP loopback) and forwarded //
      // headers untrusted unless explicitly configured otherwise           //
      ////////////////////////////////////////////////////////////////////////
      QJavalinStartupPolicy startupPolicy         = resolveStartupPolicy();
      boolean               sessionCookieHttpOnly = startupPolicy.getSessionCookieHttpOnly();
      Boolean               sessionCookieSecure   = startupPolicy.getSessionCookieSecure();
      startupPolicy.applyJvmWide();
      if(serveMaterial && sessionCookieHttpOnly)
      {
         LOG.warn("The Material Dashboard is served, but session cookies are HttpOnly, so it cannot read sessionUUID.  Call withSessionCookieHttpOnly(false) (or set qqq.javalin.sessionCookieHttpOnly=false) for legacy Material Dashboard compatibility.");
      }
      if(Boolean.FALSE.equals(sessionCookieSecure))
      {
         LOG.warn("Session cookies are explicitly not Secure: they will be sent over plain HTTP.  Only for deployments that serve browsers without TLS.");
      }
      LOG.info("Session cookies", LogUtils.logPair("httpOnly", sessionCookieHttpOnly), LogUtils.logPair("secure", sessionCookieSecure == null ? "auto" : sessionCookieSecure), LogUtils.logPair("sameSite", "Lax"));
      LOG.info("Forwarded headers", LogUtils.logPair("trusted", startupPolicy.getForwardedHeaderPolicy().getTrustForwardedHeaders()),
         LogUtils.logPair("publicOrigin", startupPolicy.getForwardedHeaderPolicy().getPublicOrigin()));

      ///////////////////////////////////////////////////////////////////////
      // refuse an unsafe CORS configuration rather than serve it; its      //
      // origins are also trusted for CSRF and post-logout redirects        //
      ///////////////////////////////////////////////////////////////////////
      if(corsPolicy != null)
      {
         corsPolicy.validate();
      }
      List<String> trustedOrigins = corsPolicy == null ? List.of() : CollectionUtils.nonNullList(corsPolicy.getAllowedOrigins());
      QJavalinPostLogoutRedirectPolicy.configure(trustedOrigins, allowedPostLogoutRedirectUris);
      QJavalinCsrfGuard csrfGuard = startupPolicy.newCsrfGuard(trustedOrigins, csrfExemptPaths);
      LOG.info("CSRF protection", LogUtils.logPair("strict", csrfGuard.getStrict()));

      service = Javalin.create(config ->
      {
         //////////////////////////////////////////////////////////////////////
         // cluster node: graceful Jetty stop, and (on a node without the    //
         // web role) 503 for everything but probes - JavalinClusterSupport  //
         //////////////////////////////////////////////////////////////////////
         JavalinClusterSupport.configure(config);

         config.events.serverStopped(healthRuntimeService::stop);
         if((serveMaterial || serveNext) && getClass().getResource("/material-dashboard-overlay") != null)
         {
            config.staticFiles.add("/material-dashboard-overlay");
         }

         //////////////////////////////////////////////////////////////////////
         // optional strict allowlist CORS policy for UI API & legacy routes //
         //////////////////////////////////////////////////////////////////////
         if(corsPolicy != null)
         {
            config.routes.before("/qqq/*", corsPolicy::apply);
            if(serveLegacyUnversionedMiddlewareAPI)
            {
               for(String legacyRoot : QJavalinImplementation.LEGACY_ROUTE_ROOTS)
               {
                  config.routes.before(legacyRoot, corsPolicy::apply);
                  config.routes.before(legacyRoot + "/*", corsPolicy::apply);
               }
            }
            for(String pattern : CollectionUtils.nonNullList(corsPolicy.getPathPatterns()))
            {
               if(StringUtils.hasContent(pattern))
               {
                  config.routes.before(pattern, corsPolicy::apply);
               }
            }
         }

         ///////////////////////////////////////////////////////////////////////
         // central CSRF guard for cookie-authenticated mutations, after CORS //
         // (so a refusal still carries CORS headers the client can read)     //
         ///////////////////////////////////////////////////////////////////////
         config.routes.before(csrfGuard::apply);

         ///////////////////////////////////////////
         // add qqq routes to the javalin service //
         ///////////////////////////////////////////
         if(serveLegacyUnversionedMiddlewareAPI)
         {
            try
            {
               QJavalinImplementation qJavalinImplementation = new QJavalinImplementation(qInstance, javalinMetaData);
               config.routes.apiBuilder(qJavalinImplementation.getRoutes());
            }
            catch(QInstanceValidationException e)
            {
               ///////////////////////////////////////////////////////////////////////////////////////////////////////////////
               // we should be pretty comfortable that this won't happen, because we've pre-validated the instance above... //
               ///////////////////////////////////////////////////////////////////////////////////////////////////////////////
               throw new RuntimeException(e);
            }
         }

         /////////////////////////////////////
         // versioned qqq middleware routes //
         /////////////////////////////////////
         if(CollectionUtils.nullSafeHasContents(middlewareVersionList))
         {
            for(AbstractMiddlewareVersion version : middlewareVersionList)
            {
               version.setQInstance(qInstance);
               config.routes.apiBuilder(version.getJavalinEndpointGroup(qInstance));
            }
            config.routes.apiBuilder(new QMiddlewareApiSpecHandler(middlewareVersionList).defineJavalinEndpointGroup());
         }

         ///////////////////////////////////////////////////////////////////////////////////////////
         // application API routes (from ApiInstanceMetaData in the QInstance)                    //
         //                                                                                       //
         // WHY REFLECTION IS REQUIRED HERE:                                                      //
         //                                                                                       //
         // 1. CIRCULAR DEPENDENCY PREVENTION:                                                    //
         // qqq-middleware-api depends on qqq-middleware-javalin (for Javalin types).             //
         // If qqq-middleware-javalin also depended on qqq-middleware-api, Maven would fail       //
         // to build due to circular dependency. Reflection breaks this cycle by allowing         //
         // runtime discovery without compile-time dependency.                                    //
         //                                                                                       //
         // 2. OPTIONAL DEPENDENCY PATTERN:                                                       //
         // The qqq-middleware-api module is OPTIONAL. Applications can choose to include it      //
         // or not based on whether they need custom API functionality. Using direct imports      //
         // would force ALL applications to include qqq-middleware-api even if they don't use it. //
         //                                                                                       //
         // By using reflection with Class.forName():                                             //
         // - Applications WITHOUT the API module: Code gracefully skips (ClassNotFoundException) //
         // - Applications WITH the API module: Code dynamically loads and registers APIs         //
         // - No circular dependency between qqq-middleware-javalin ↔ qqq-middleware-api          //
         // - Core middleware remains lightweight and modular                                     //
         //                                                                                       //
         // This is a classic "optional plugin" pattern commonly used in extensible frameworks    //
         // (e.g., SLF4J, JDBC drivers, servlet containers).                                      //
         ///////////////////////////////////////////////////////////////////////////////////////////
         try
         {
            Class<?> apiContainerClass = Class.forName("com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaDataContainer");
            Object   apiContainer      = apiContainerClass.getMethod("of", QInstance.class).invoke(null, qInstance);

            if(apiContainer != null)
            {
               @SuppressWarnings("unchecked")
               Map<String, ?> apis = (Map<String, ?>) apiContainerClass.getMethod("getApis").invoke(apiContainer);

               if(apis != null && !apis.isEmpty())
               {
                  Class<?>       apiHandlerClass = Class.forName("com.kingsrook.qqq.api.javalin.QJavalinApiHandler");
                  Object         apiHandler      = apiHandlerClass.getConstructor(QInstance.class).newInstance(qInstance);
                  EndpointGroup  routes          = (EndpointGroup) apiHandlerClass.getMethod("getRoutes").invoke(apiHandler);

                  config.routes.apiBuilder(routes);
                  LOG.info("Registered application API routes from ApiInstanceMetaDataContainer");
               }
            }
         }
         catch(ClassNotFoundException e)
         {
            ///////////////////////////////////////////////////////////////////////////////
            // qqq-middleware-api module not on classpath - no application APIs to serve //
            ///////////////////////////////////////////////////////////////////////////////
            LOG.debug("qqq-middleware-api not available - skipping application API registration");
         }
         catch(Exception e)
         {
            LOG.warn("Error registering application API routes", e);
         }

         ////////////////////////////////////////////////////////////////////////////
         // additional route providers (e.g., application-apis, other middlewares) //
         ////////////////////////////////////////////////////////////////////////////
         for(QJavalinRouteProviderInterface routeProvider : CollectionUtils.nonNullList(additionalRouteProviders))
         {
            routeProvider.setQInstance(qInstance);

            EndpointGroup javalinEndpointGroup = routeProvider.getJavalinEndpointGroup();
            if(javalinEndpointGroup != null)
            {
               config.routes.apiBuilder(javalinEndpointGroup);
            }

            routeProvider.acceptJavalinConfig(config);
         }

         //////////////////////////////////////////////////////////////////////////////////////
         // per system property, set the server to hot-swap the q instance before all routes //
         //////////////////////////////////////////////////////////////////////////////////////
         String hotSwapPropertyValue = System.getProperty("qqq.javalin.hotSwapInstance", "false");
         if(BooleanUtils.isTrue(ValueUtils.getValueAsBoolean(hotSwapPropertyValue)))
         {
            LOG.info("Server will hotSwap QInstance before requests every [" + millisBetweenHotSwaps + "] millis.");
            config.routes.before(context -> hotSwapQInstance());
         }

         config.routes.before((Context context) -> context.header("Content-Type", "application/json"));
         config.routes.before(RequestIdJavalinHandlers::before);
         config.routes.before(UnitOfWorkJavalinHandlers::before);
         config.routes.after(UnitOfWorkJavalinHandlers::after);
         config.routes.after(RequestIdJavalinHandlers::after);
         config.routes.after(QJavalinImplementation::clearQContext);

         addNullResponseCharsetFixer(config);

         if(javalinConfigCustomizer != null)
         {
            javalinConfigCustomizer.accept(config);
         }
      });

      ///////////////////////////////////////////////////////////////////////////
      // every route under a UI API version must be described by a spec - warn //
      // about raw ones (or fail, in strict mode).  docs/UI-API-EXTENSIONS.md   //
      ///////////////////////////////////////////////////////////////////////////
      if(CollectionUtils.nullSafeHasContents(middlewareVersionList))
      {
         UiApiRouteAuditor.audit(service, middlewareVersionList, isStrictUiApiRoutes());
      }

      /////////////////////////////////////////////////////////////////////
      // Service observers run after all route configuration is complete. //
      /////////////////////////////////////////////////////////////////////
      for(QJavalinRouteProviderInterface routeProvider : CollectionUtils.nonNullList(additionalRouteProviders))
      {
         routeProvider.acceptJavalinService(service);
      }


      ////////////////////////////////////////////////
      // allow a configuration-customizer to be run //
      ////////////////////////////////////////////////
      if(javalinConfigurationCustomizer != null)
      {
         javalinConfigurationCustomizer.accept(service);
      }

      try
      {
         healthRuntimeService.start(qInstance);
         service.start(port);
      }
      catch(Exception e)
      {
         healthRuntimeService.stop();
         throw e;
      }

      ///////////////////////////////////////////////////////////////////
      // durable jobs (when the instance enables them): this pod's     //
      // workers and lease reaper start with the server, and drain on  //
      // stop (and on SIGTERM, through the runtime's shutdown hook).   //
      ///////////////////////////////////////////////////////////////////
      DurableJobsRuntime.start(qInstance);

      ////////////////////////////////////////////////////////////////////////
      // receive cluster control events (cache invalidation, session ends,  //
      // overlay changes) from other nodes before serving any change       //
      ////////////////////////////////////////////////////////////////////////
      ClusterBus.connect(qInstance);

      ////////////////////////////////////////////////////////////////////////
      // SIGTERM drains this node (not-ready, async steps finish, in-flight //
      // requests finish) before the server stops                          //
      ////////////////////////////////////////////////////////////////////////
      if(drainShutdownHook == null)
      {
         ///////////////////////////////////////////////////////////////////////
         // the hook holds the server weakly: a server that is dropped without //
         // stop() (tests) must not stay reachable from the JVM's hooks        //
         ///////////////////////////////////////////////////////////////////////
         WeakReference<QApplicationJavalinServer> self = new WeakReference<>(this);
         drainShutdownHook = JavalinClusterSupport.installShutdownHook(() ->
         {
            QApplicationJavalinServer server = self.get();
            if(server != null)
            {
               server.stop();
            }
         });
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private QJavalinMetaData getJavalinMetaDataToUse(QInstance qInstance)
   {
      if(this.javalinMetaData != null && QJavalinMetaData.of(qInstance) != null)
      {
         LOG.warn("JavalinMetaData is defined both in the QInstance and the QApplicationJavalinServer.  The one from the QInstance will be ignored - the one from the QJavalinApplicationServer will be used.");
         return (this.javalinMetaData);
      }
      else if(this.javalinMetaData != null)
      {
         return (this.javalinMetaData);
      }
      else
      {
         return QJavalinMetaData.of(qInstance);
      }
   }



   /***************************************************************************
    ** initial tests with the SimpleFileSystemDirectoryRouter would sometimes
    ** have a Content-Type:text/html;charset=null !
    ** which doesn't seem ever valid (and at least it broke our unit test).
    ** so, if w see charset=null in contentType, replace it with the system
    ** default, which may not be 100% right, but has to be better than "null"...
    ***************************************************************************/
   private void addNullResponseCharsetFixer(JavalinConfig config)
   {
      config.routes.after((Context context) ->
      {
         String contentType = context.res().getContentType();
         if(contentType != null && contentType.contains("charset=null"))
         {
            contentType = contentType.replace("charset=null", "charset=" + Charset.defaultCharset().name());
            context.res().setContentType(contentType);
         }
      });
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void addRouteProvidersFromMetaData(QJavalinMetaData qJavalinMetaData) throws QException
   {
      if(qJavalinMetaData == null)
      {
         return;
      }

      for(JavalinRouteProviderMetaData routeProviderMetaData : CollectionUtils.nonNullList(qJavalinMetaData.getRouteProviders()))
      {
         if(StringUtils.hasContent(routeProviderMetaData.getSpaPath()) && StringUtils.hasContent(routeProviderMetaData.getStaticFilesPath()))
         {
            ////////////////////////////////////////////
            // IsolatedSpaRouteProvider configuration //
            ////////////////////////////////////////////
            IsolatedSpaRouteProvider spaProvider = new IsolatedSpaRouteProvider(
               routeProviderMetaData.getSpaPath(),
               routeProviderMetaData.getStaticFilesPath()
            );

            if(StringUtils.hasContent(routeProviderMetaData.getSpaIndexFile()))
            {
               spaProvider.withSpaIndexFile(routeProviderMetaData.getSpaIndexFile());
            }

            if(routeProviderMetaData.getExcludedPaths() != null && !routeProviderMetaData.getExcludedPaths().isEmpty())
            {
               spaProvider.withExcludedPaths(routeProviderMetaData.getExcludedPaths());
            }

            spaProvider.withDeepLinking(routeProviderMetaData.getEnableDeepLinking());
            spaProvider.withLoadFromJar(routeProviderMetaData.getLoadFromJar());

            if(routeProviderMetaData.getRouteAuthenticator() != null)
            {
               spaProvider.withAuthenticator(routeProviderMetaData.getRouteAuthenticator());
            }

            ///////////////////////////////////////
            // Add before handlers from metadata //
            ///////////////////////////////////////
            if(routeProviderMetaData.getBeforeHandlers() != null && !routeProviderMetaData.getBeforeHandlers().isEmpty())
            {
               for(QCodeReference handlerRef : routeProviderMetaData.getBeforeHandlers())
               {
                  try
                  {
                     RouteProviderBeforeHandlerInterface handler = QCodeLoader.getAdHoc(RouteProviderBeforeHandlerInterface.class, handlerRef);
                     spaProvider.withBeforeHandler(handler);
                  }
                  catch(Exception e)
                  {
                     LOG.error("Error loading before handler for route provider", e,
                        LogUtils.logPair("routeProvider", routeProviderMetaData.getName()),
                        LogUtils.logPair("handler", handlerRef.toString()));
                     throw new QException("Error loading before handler: " + e.getMessage(), e);
                  }
               }
            }

            //////////////////////////////////////
            // Add after handlers from metadata //
            //////////////////////////////////////
            if(routeProviderMetaData.getAfterHandlers() != null && !routeProviderMetaData.getAfterHandlers().isEmpty())
            {
               for(QCodeReference handlerRef : routeProviderMetaData.getAfterHandlers())
               {
                  try
                  {
                     RouteProviderAfterHandlerInterface handler = QCodeLoader.getAdHoc(RouteProviderAfterHandlerInterface.class, handlerRef);
                     spaProvider.withAfterHandler(handler);
                  }
                  catch(Exception e)
                  {
                     LOG.error("Error loading after handler for route provider", e,
                        LogUtils.logPair("routeProvider", routeProviderMetaData.getName()),
                        LogUtils.logPair("handler", handlerRef.toString()));
                     throw new QException("Error loading after handler: " + e.getMessage(), e);
                  }
               }
            }

            addRouteProvider(spaProvider);
         }
         else if(StringUtils.hasContent(routeProviderMetaData.getProcessName()) && StringUtils.hasContent(routeProviderMetaData.getHostedPath()))
         {
            addRouteProvider(new ProcessBasedRouter(routeProviderMetaData));
         }
         else if(StringUtils.hasContent(routeProviderMetaData.getFileSystemPath()) && StringUtils.hasContent(routeProviderMetaData.getHostedPath()))
         {
            addRouteProvider(new SimpleFileSystemDirectoryRouter(routeProviderMetaData));
         }
         else
         {
            throw (new QException("Error processing route provider - does not have sufficient fields set."));
         }
      }

      //////////////////////////////////////////////////////////////////////////////////////
      // Handle generic route provider references (e.g., health endpoints, custom APIs) //
      //////////////////////////////////////////////////////////////////////////////////////
      for(QCodeReference providerRef : CollectionUtils.nonNullList(qJavalinMetaData.getAdditionalRouteProviderReferences()))
      {
         try
         {
            QJavalinRouteProviderInterface provider = QCodeLoader.getAdHoc(
               QJavalinRouteProviderInterface.class,
               providerRef
            );

            LOG.info("Auto-registering route provider from metadata", LogUtils.logPair("provider", providerRef.getName()));

            addRouteProvider(provider);
         }
         catch(Exception e)
         {
            LOG.error("Error loading route provider", e, LogUtils.logPair("provider", providerRef.getName()));
            throw new QException("Failed to load route provider: " + e.getMessage(), e);
         }
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public void stop()
   {
      if(this.service == null)
      {
         LOG.info("Stop called, but there is no javalin service, so noop.");
         return;
      }

      synchronized(this)
      {
         if(stopped)
         {
            return;
         }
         stopped = true;
      }

      if(drainShutdownHook != null && Thread.currentThread() != drainShutdownHook)
      {
         try
         {
            Runtime.getRuntime().removeShutdownHook(drainShutdownHook);
         }
         catch(IllegalStateException e)
         {
            /////////////////////////////////////////////
            // the JVM is already shutting down - fine //
            /////////////////////////////////////////////
         }
      }

      if(this.qInstance != null)
      {
         DurableJobsRuntime.stop(this.qInstance, Duration.ofSeconds(25));
      }

      for(AbstractMiddlewareVersion version : middlewareVersionList)
      {
         for(var spec : version.getEndpointSpecs())
         {
            if(spec instanceof RealtimeStreamSpecV1 realtime)
            {
               realtime.close();
            }
         }
      }
      this.service.stop();
   }



   /*******************************************************************************
    ** If there's a qInstanceHotSwapSupplier, and its been a little while, replace
    ** the qInstance with a new one from the supplier.  Meant to be used while doing
    ** development.
    *******************************************************************************/
   public void hotSwapQInstance()
   {
      long now = System.currentTimeMillis();
      if(now - lastQInstanceHotSwapMillis < millisBetweenHotSwaps)
      {
         return;
      }

      lastQInstanceHotSwapMillis = now;

      try
      {
         //////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // clear the cache of classes in this class, so that new classes can be found if a meta-data-producer is being used //
         //////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         ClassPathUtils.clearTopLevelClassCache();

         ///////////////////////////////////////////////////////////////
         // try to get a new, validated instance from the application //
         ///////////////////////////////////////////////////////////////
         QInstance newQInstance = application.defineValidatedQInstance();
         if(newQInstance == null)
         {
            LOG.warn("Got a null qInstance from the application.defineQInstance().  Not hot-swapping.");
            return;
         }

         ////////////////////////////////////////
         // allow a hot-swap customizer to run //
         ////////////////////////////////////////
         if(hotSwapCustomizer != null)
         {
            hotSwapCustomizer.accept(newQInstance);
         }

         ///////////////////////////////////////////////////////////////////////
         // pass the new qInstance into all of the objects serving qqq routes //
         ///////////////////////////////////////////////////////////////////////
         if(serveLegacyUnversionedMiddlewareAPI)
         {
            QJavalinImplementation.setQInstance(newQInstance);
         }

         if(CollectionUtils.nullSafeHasContents(middlewareVersionList))
         {
            for(AbstractMiddlewareVersion spec : CollectionUtils.nonNullList(middlewareVersionList))
            {
               spec.setQInstance(newQInstance);
            }
         }

         for(QJavalinRouteProviderInterface routeProvider : CollectionUtils.nonNullList(additionalRouteProviders))
         {
            routeProvider.setQInstance(newQInstance);
         }

         this.qInstance = newQInstance;
         QJavalinImplementation.qInstance = newQInstance;
         LOG.info("Swapped qInstance");
      }
      catch(QInstanceValidationException e)
      {
         LOG.error("Validation Error while hot-swapping QInstance", e);
      }
      catch(Exception e)
      {
         LOG.error("Error hot-swapping QInstance", e);
      }
   }



   /*******************************************************************************
    ** Getter for the QInstance this server built from its application in start
    ** (or the latest one, when hot-swapping) - null before start.
    *******************************************************************************/
   public QInstance getQInstance()
   {
      return (this.qInstance);
   }



   /*******************************************************************************
    ** The port the running service is bound to (differs from getPort when the
    ** server was configured with port 0); the configured port before start.
    *******************************************************************************/
   public Integer getBoundPort()
   {
      return (service == null ? port : service.port());
   }



   /*******************************************************************************
    ** Whether routes under a UI API version without an endpoint spec fail startup
    ** (true, the default since UI API 1.3.0 / QRun-IO/qqq#1159) or are only
    ** logged as warnings (false).  When not set, the system property
    ** qqq.uiApi.strictRoutes or the environment variable QQQ_UI_API_STRICT_ROUTES
    ** decides: only "false" turns strict mode off.
    *******************************************************************************/
   public boolean isStrictUiApiRoutes()
   {
      if(strictUiApiRoutes != null)
      {
         return (strictUiApiRoutes);
      }
      String value = System.getProperty("qqq.uiApi.strictRoutes", System.getenv("QQQ_UI_API_STRICT_ROUTES"));
      return (!"false".equalsIgnoreCase(value));
   }



   /*******************************************************************************
    ** Fluent setter for strictUiApiRoutes
    *******************************************************************************/
   public QApplicationJavalinServer withStrictUiApiRoutes(boolean strictUiApiRoutes)
   {
      this.strictUiApiRoutes = strictUiApiRoutes;
      return (this);
   }



   /*******************************************************************************
    ** Getter for port
    *******************************************************************************/
   public Integer getPort()
   {
      return (this.port);
   }



   /*******************************************************************************
    ** Setter for port
    *******************************************************************************/
   public void setPort(Integer port)
   {
      this.port = port;
   }



   /*******************************************************************************
    ** Fluent setter for port
    *******************************************************************************/
   public QApplicationJavalinServer withPort(Integer port)
   {
      this.port = port;
      return (this);
   }



   /*******************************************************************************
    ** Whether the Material Dashboard is served: the explicit setting, else the
    ** `qqq.javalin.frontend` system property, else only when the Next dashboard
    ** is not being served.
    *******************************************************************************/
   public boolean getServeFrontendMaterialDashboard()
   {
      if(serveFrontendMaterialDashboard != null)
      {
         return (serveFrontendMaterialDashboard);
      }
      String selection = getFrontendSelectionProperty();
      if(selection != null && serveFrontendNext == null)
      {
         return ("material".equals(selection));
      }
      return (!getServeFrontendNext());
   }



   /*******************************************************************************
    ** Setter for serveFrontendMaterialDashboard
    *******************************************************************************/
   public void setServeFrontendMaterialDashboard(boolean serveFrontendMaterialDashboard)
   {
      this.serveFrontendMaterialDashboard = serveFrontendMaterialDashboard;
   }



   /*******************************************************************************
    ** Fluent setter for serveFrontendMaterialDashboard
    *******************************************************************************/
   public QApplicationJavalinServer withServeFrontendMaterialDashboard(boolean serveFrontendMaterialDashboard)
   {
      this.serveFrontendMaterialDashboard = serveFrontendMaterialDashboard;
      return (this);
   }



   /*******************************************************************************
    ** Whether the Next dashboard is served at "/": the explicit setting, else the
    ** `qqq.javalin.frontend` system property, else when its jar is on the classpath
    ** and the Material Dashboard was not explicitly requested.
    *******************************************************************************/
   public boolean getServeFrontendNext()
   {
      if(serveFrontendNext != null)
      {
         return (serveFrontendNext);
      }
      String selection = getFrontendSelectionProperty();
      if(selection != null && serveFrontendMaterialDashboard == null)
      {
         return ("next".equals(selection));
      }
      return (!Boolean.TRUE.equals(serveFrontendMaterialDashboard) && NextDashboardRouteProvider.isAvailable());
   }



   /*******************************************************************************
    ** Setter for serveFrontendNext
    *******************************************************************************/
   public void setServeFrontendNext(boolean serveFrontendNext)
   {
      this.serveFrontendNext = serveFrontendNext;
   }



   /*******************************************************************************
    ** Fluent setter for serveFrontendNext
    *******************************************************************************/
   public QApplicationJavalinServer withServeFrontendNext(boolean serveFrontendNext)
   {
      this.serveFrontendNext = serveFrontendNext;
      return (this);
   }



   /*******************************************************************************
    ** Whether server-mediated terminal login (UI API feature terminalLogin: CLI
    ** and TUI sign-in through the browser) is served.  On by default.
    *******************************************************************************/
   public boolean getTerminalLoginEnabled()
   {
      return (terminalLoginEnabled);
   }



   /*******************************************************************************
    ** Setter for terminalLoginEnabled
    *******************************************************************************/
   public void setTerminalLoginEnabled(boolean terminalLoginEnabled)
   {
      this.terminalLoginEnabled = terminalLoginEnabled;
   }



   /*******************************************************************************
    ** Fluent setter for terminalLoginEnabled
    *******************************************************************************/
   public QApplicationJavalinServer withTerminalLoginEnabled(boolean terminalLoginEnabled)
   {
      this.terminalLoginEnabled = terminalLoginEnabled;
      return (this);
   }



   /*******************************************************************************
    ** Getter for nextDashboardSecurityHeadersCustomizer
    *******************************************************************************/
   public Consumer<NextDashboardSecurityHeaders> getNextDashboardSecurityHeadersCustomizer()
   {
      return (this.nextDashboardSecurityHeadersCustomizer);
   }



   /*******************************************************************************
    ** Setter for nextDashboardSecurityHeadersCustomizer: adjusts the
    ** Content-Security-Policy and other security headers the Next dashboard is
    ** served with (see NextDashboardSecurityHeaders). Set before start().
    *******************************************************************************/
   public void setNextDashboardSecurityHeadersCustomizer(Consumer<NextDashboardSecurityHeaders> nextDashboardSecurityHeadersCustomizer)
   {
      this.nextDashboardSecurityHeadersCustomizer = nextDashboardSecurityHeadersCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for nextDashboardSecurityHeadersCustomizer, for example
    ** {@code withNextDashboardSecurityHeadersCustomizer(headers -> headers.withSources("img-src", "https://cdn.example.com"))}.
    *******************************************************************************/
   public QApplicationJavalinServer withNextDashboardSecurityHeadersCustomizer(Consumer<NextDashboardSecurityHeaders> nextDashboardSecurityHeadersCustomizer)
   {
      this.nextDashboardSecurityHeadersCustomizer = nextDashboardSecurityHeadersCustomizer;
      return (this);
   }



   /*******************************************************************************
    ** The cookie, CSRF and forwarded-header security policy this server starts
    ** with (QJavalinStartupPolicy: explicit settings, else system properties,
    ** else secure defaults).
    *******************************************************************************/
   public QJavalinStartupPolicy resolveStartupPolicy()
   {
      return (QJavalinStartupPolicy.resolve(sessionCookieHttpOnly, sessionCookieSecure, csrfStrict, trustForwardedHeaders, publicOrigin));
   }



   /*******************************************************************************
    ** Whether session cookies (sessionUUID, sessionId) are HttpOnly: the explicit
    ** setting, else the `qqq.javalin.sessionCookieHttpOnly` system property, else
    ** on (Auth Review A-19; the same default as the standalone server).  The
    ** legacy Material Dashboard reads sessionUUID in the browser
    ** (QRun-IO/qqq#733), so a deployment that serves it must turn this off
    ** explicitly; start() logs a warning when it does not.
    *******************************************************************************/
   public boolean getSessionCookieHttpOnly()
   {
      return (QJavalinStartupPolicy.resolveSessionCookieHttpOnly(sessionCookieHttpOnly));
   }



   /*******************************************************************************
    ** Setter for sessionCookieHttpOnly (see getSessionCookieHttpOnly).
    *******************************************************************************/
   public void setSessionCookieHttpOnly(Boolean sessionCookieHttpOnly)
   {
      this.sessionCookieHttpOnly = sessionCookieHttpOnly;
   }



   /*******************************************************************************
    ** Fluent setter for sessionCookieHttpOnly (see getSessionCookieHttpOnly).
    *******************************************************************************/
   public QApplicationJavalinServer withSessionCookieHttpOnly(Boolean sessionCookieHttpOnly)
   {
      this.sessionCookieHttpOnly = sessionCookieHttpOnly;
      return (this);
   }



   /*******************************************************************************
    ** Whether session cookies (sessionUUID, sessionId) are Secure: the explicit
    ** setting, else the `qqq.javalin.sessionCookieSecure` system property, else
    ** null - automatic: Secure on every request except plain HTTP to a loopback
    ** host (localhost, 127.0.0.1, [::1]), so production never sends the session
    ** cookie over plain HTTP (see QJavalinImplementation.isSessionCookieSecure).
    ** false is only for a deployment that serves browsers over plain HTTP on a
    ** non-loopback host, and logs a warning at start.  Session cookies are
    ** always SameSite=Lax.
    *******************************************************************************/
   public Boolean getSessionCookieSecure()
   {
      return (QJavalinStartupPolicy.resolveSessionCookieSecure(sessionCookieSecure));
   }



   /*******************************************************************************
    ** Setter for sessionCookieSecure (see getSessionCookieSecure).
    *******************************************************************************/
   public void setSessionCookieSecure(Boolean sessionCookieSecure)
   {
      this.sessionCookieSecure = sessionCookieSecure;
   }



   /*******************************************************************************
    ** Fluent setter for sessionCookieSecure (see getSessionCookieSecure).
    *******************************************************************************/
   public QApplicationJavalinServer withSessionCookieSecure(Boolean sessionCookieSecure)
   {
      this.sessionCookieSecure = sessionCookieSecure;
      return (this);
   }



   /*******************************************************************************
    ** Whether the CSRF guard (QJavalinCsrfGuard) is strict: the explicit setting,
    ** else the `qqq.javalin.csrfStrict` system property, else false.  Strict
    ** mode also requires the anti-CSRF header (X-QQQ-CSRF: 1) on a cookie
    ** mutation that carries no browser same-origin signal (no Origin, Referer
    ** or Sec-Fetch-Site), i.e. from non-browser clients using cookies.  The
    ** guard itself is always on.
    *******************************************************************************/
   public boolean isCsrfStrict()
   {
      return (QJavalinStartupPolicy.resolveCsrfStrict(csrfStrict));
   }



   /*******************************************************************************
    ** Whether X-Forwarded-Host / X-Forwarded-Proto are trusted to derive this
    ** server's own origin (for CSRF, post-logout redirects and terminal-login
    ** links): the explicit setting, else the
    ** `qqq.javalin.trustForwardedHeaders` system property, else false.  Turn it
    ** on only behind a reverse proxy that sets these headers and overwrites any
    ** a client sent (Auth Review A-4).  See QJavalinForwardedHeaderPolicy.
    *******************************************************************************/
   public boolean getTrustForwardedHeaders()
   {
      return (QJavalinForwardedHeaderPolicy.resolveTrustForwardedHeaders(trustForwardedHeaders));
   }



   /*******************************************************************************
    ** Fluent setter for trustForwardedHeaders (see getTrustForwardedHeaders).
    *******************************************************************************/
   public QApplicationJavalinServer withTrustForwardedHeaders(Boolean trustForwardedHeaders)
   {
      this.trustForwardedHeaders = trustForwardedHeaders;
      return (this);
   }



   /*******************************************************************************
    ** The canonical public origin (scheme://host[:port]) browsers reach this
    ** server at, trusted as its own origin without trusting any forwarded
    ** header: the explicit setting, else the `qqq.javalin.publicOrigin` system
    ** property, else null.
    *******************************************************************************/
   public String getPublicOrigin()
   {
      return (QJavalinForwardedHeaderPolicy.resolvePublicOrigin(publicOrigin));
   }



   /*******************************************************************************
    ** Fluent setter for publicOrigin (see getPublicOrigin).
    *******************************************************************************/
   public QApplicationJavalinServer withPublicOrigin(String publicOrigin)
   {
      this.publicOrigin = publicOrigin;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for csrfStrict (see isCsrfStrict).
    *******************************************************************************/
   public QApplicationJavalinServer withCsrfStrict(Boolean csrfStrict)
   {
      this.csrfStrict = csrfStrict;
      return (this);
   }



   /*******************************************************************************
    ** Getter for csrfExemptPaths: exact paths (besides the built-in OIDC
    ** back-channel logout) the CSRF guard never applies to.
    *******************************************************************************/
   public List<String> getCsrfExemptPaths()
   {
      return (this.csrfExemptPaths);
   }



   /*******************************************************************************
    ** Fluent setter for csrfExemptPaths.  Only for routes that authenticate by
    ** something other than the session cookie (e.g. a signed webhook).
    *******************************************************************************/
   public QApplicationJavalinServer withCsrfExemptPaths(List<String> csrfExemptPaths)
   {
      this.csrfExemptPaths = csrfExemptPaths;
      return (this);
   }



   /*******************************************************************************
    ** Getter for allowedPostLogoutRedirectUris: besides the server's own origin
    ** and the CORS allowed origins, where POST /qqq/v1/logout may let the
    ** identity provider redirect after sign-out.  A bare origin allows any path
    ** on it; anything else must match exactly.  See
    ** QJavalinPostLogoutRedirectPolicy.
    *******************************************************************************/
   public List<String> getAllowedPostLogoutRedirectUris()
   {
      return (this.allowedPostLogoutRedirectUris);
   }



   /*******************************************************************************
    ** Fluent setter for allowedPostLogoutRedirectUris (see the getter).
    *******************************************************************************/
   public QApplicationJavalinServer withAllowedPostLogoutRedirectUris(List<String> allowedPostLogoutRedirectUris)
   {
      this.allowedPostLogoutRedirectUris = allowedPostLogoutRedirectUris;
      return (this);
   }



   /*******************************************************************************
    ** Normalized `qqq.javalin.frontend` value (next, material or none), or null.
    *******************************************************************************/
   private static String getFrontendSelectionProperty()
   {
      String value = System.getProperty("qqq.javalin.frontend");
      if(value == null || value.isBlank())
      {
         return (null);
      }
      String normalized = value.trim().toLowerCase(Locale.ROOT);
      if(!List.of("next", "material", "none").contains(normalized))
      {
         throw (new IllegalArgumentException("qqq.javalin.frontend must be next, material or none, not: " + value));
      }
      return (normalized);
   }



   /*******************************************************************************
    ** Getter for frontendMaterialDashboardHostedPath
    *******************************************************************************/
   public String getFrontendMaterialDashboardHostedPath()
   {
      return (this.frontendMaterialDashboardHostedPath);
   }



   /*******************************************************************************
    ** Setter for frontendMaterialDashboardHostedPath
    *******************************************************************************/
   public void setFrontendMaterialDashboardHostedPath(String frontendMaterialDashboardHostedPath)
   {
      this.frontendMaterialDashboardHostedPath = frontendMaterialDashboardHostedPath;
   }



   /*******************************************************************************
    ** Fluent setter for frontendMaterialDashboardHostedPath
    *******************************************************************************/
   public QApplicationJavalinServer withFrontendMaterialDashboardHostedPath(String frontendMaterialDashboardHostedPath)
   {
      this.frontendMaterialDashboardHostedPath = frontendMaterialDashboardHostedPath;
      return (this);
   }



   /*******************************************************************************
    ** Getter for serveLegacyUnversionedMiddlewareAPI: whether the deprecated
    ** unversioned routes of QJavalinImplementation (the Material Dashboard API)
    ** are served.  Defaults to false (QRun-IO/qqq#1152).
    *******************************************************************************/
   public boolean getServeLegacyUnversionedMiddlewareAPI()
   {
      return (this.serveLegacyUnversionedMiddlewareAPI);
   }



   /*******************************************************************************
    ** Setter for serveLegacyUnversionedMiddlewareAPI
    *******************************************************************************/
   public void setServeLegacyUnversionedMiddlewareAPI(boolean serveLegacyUnversionedMiddlewareAPI)
   {
      this.serveLegacyUnversionedMiddlewareAPI = serveLegacyUnversionedMiddlewareAPI;
   }



   /*******************************************************************************
    ** Fluent setter for serveLegacyUnversionedMiddlewareAPI
    *******************************************************************************/
   public QApplicationJavalinServer withServeLegacyUnversionedMiddlewareAPI(boolean serveLegacyUnversionedMiddlewareAPI)
   {
      this.serveLegacyUnversionedMiddlewareAPI = serveLegacyUnversionedMiddlewareAPI;
      return (this);
   }



   /*******************************************************************************
    ** Getter for middlewareVersionList
    *******************************************************************************/
   public List<AbstractMiddlewareVersion> getMiddlewareVersionList()
   {
      return (this.middlewareVersionList);
   }



   /*******************************************************************************
    ** Setter for middlewareVersionList
    *******************************************************************************/
   public void setMiddlewareVersionList(List<AbstractMiddlewareVersion> middlewareVersionList)
   {
      this.middlewareVersionList = middlewareVersionList;
   }



   /*******************************************************************************
    ** Fluent setter for middlewareVersionList
    *******************************************************************************/
   public QApplicationJavalinServer withMiddlewareVersionList(List<AbstractMiddlewareVersion> middlewareVersionList)
   {
      this.middlewareVersionList = middlewareVersionList;
      return (this);
   }



   /*******************************************************************************
    ** Getter for additionalRouteProviders
    *******************************************************************************/
   public List<QJavalinRouteProviderInterface> getAdditionalRouteProviders()
   {
      return (this.additionalRouteProviders);
   }



   /*******************************************************************************
    ** Setter for additionalRouteProviders
    *******************************************************************************/
   public void setAdditionalRouteProviders(List<QJavalinRouteProviderInterface> additionalRouteProviders)
   {
      this.additionalRouteProviders = new ArrayList<>(additionalRouteProviders);
   }



   /*******************************************************************************
    ** Fluent setter for additionalRouteProviders
    *******************************************************************************/
   public QApplicationJavalinServer withAdditionalRouteProviders(List<QJavalinRouteProviderInterface> additionalRouteProviders)
   {
      this.additionalRouteProviders = new ArrayList<>(additionalRouteProviders);
      return (this);
   }



   /*******************************************************************************
    ** Private helper to append a route provider to the list.
    *******************************************************************************/
   private void addRouteProvider(QJavalinRouteProviderInterface additionalRouteProvider)
   {
      if(this.additionalRouteProviders == null)
      {
         this.additionalRouteProviders = new ArrayList<>();
      }
      this.additionalRouteProviders.add(additionalRouteProvider);
   }



   /*******************************************************************************
    ** Fluent setter to add an IsolatedSpaRouteProvider.
    **
    ** Creates a basic SPA route provider for serving a single-page application
    ** with deep linking support at the specified path.
    **
    ** @param spaPath The path where the SPA will be hosted (e.g., "/admin", "/")
    ** @param staticFilesPath The classpath location of static files (e.g., "admin-spa/dist/")
    ** @return this server instance for method chaining
    *******************************************************************************/
   public QApplicationJavalinServer withIsolatedSpaRouteProvider(String spaPath, String staticFilesPath)
   {
      addRouteProvider(new IsolatedSpaRouteProvider(spaPath, staticFilesPath));
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter to add an IsolatedSpaRouteProvider with full configuration.
    **
    ** Creates an SPA route provider with an explicit index file path for serving
    ** a single-page application with deep linking support.
    **
    ** @param spaPath The path where the SPA will be hosted (e.g., "/admin", "/")
    ** @param staticFilesPath The classpath location of static files (e.g., "admin-spa/dist/")
    ** @param spaIndexFile The classpath location of the index.html file (e.g., "admin-spa/dist/index.html")
    ** @return this server instance for method chaining
    *******************************************************************************/
   public QApplicationJavalinServer withIsolatedSpaRouteProvider(String spaPath, String staticFilesPath, String spaIndexFile)
   {
      addRouteProvider(new IsolatedSpaRouteProvider(spaPath, staticFilesPath)
         .withSpaIndexFile(spaIndexFile));
      return (this);
   }



   /*******************************************************************************
    ** Getter for MILLIS_BETWEEN_HOT_SWAPS
    *******************************************************************************/
   public long getMillisBetweenHotSwaps()
   {
      return (millisBetweenHotSwaps);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void setMillisBetweenHotSwaps(long millisBetweenHotSwaps)
   {
      this.millisBetweenHotSwaps = millisBetweenHotSwaps;
   }



   /*******************************************************************************
    ** Fluent setter for MILLIS_BETWEEN_HOT_SWAPS
    *******************************************************************************/
   public QApplicationJavalinServer withMillisBetweenHotSwaps(long millisBetweenHotSwaps)
   {
      this.millisBetweenHotSwaps = millisBetweenHotSwaps;
      return (this);
   }



   /*******************************************************************************
    ** Getter for hotSwapCustomizer
    *******************************************************************************/
   public Consumer<QInstance> getHotSwapCustomizer()
   {
      return (this.hotSwapCustomizer);
   }



   /*******************************************************************************
    ** Setter for hotSwapCustomizer
    *******************************************************************************/
   public void setHotSwapCustomizer(Consumer<QInstance> hotSwapCustomizer)
   {
      this.hotSwapCustomizer = hotSwapCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for hotSwapCustomizer
    *******************************************************************************/
   public QApplicationJavalinServer withHotSwapCustomizer(Consumer<QInstance> hotSwapCustomizer)
   {
      this.hotSwapCustomizer = hotSwapCustomizer;
      return (this);
   }



   /*******************************************************************************
    ** Getter for the callback that configures routes and handlers before creation.
    *******************************************************************************/
   public Consumer<JavalinConfig> getJavalinConfigCustomizer()
   {
      return (this.javalinConfigCustomizer);
   }



   /*******************************************************************************
    ** Setter for the callback that configures routes and handlers before creation.
    *******************************************************************************/
   public void setJavalinConfigCustomizer(Consumer<JavalinConfig> javalinConfigCustomizer)
   {
      this.javalinConfigCustomizer = javalinConfigCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for configuration-time routes and handlers.
    *******************************************************************************/
   public QApplicationJavalinServer withJavalinConfigCustomizer(Consumer<JavalinConfig> javalinConfigCustomizer)
   {
      this.javalinConfigCustomizer = javalinConfigCustomizer;
      return (this);
   }



   /*******************************************************************************
    ** Getter for the service observer, called after route configuration.
    *******************************************************************************/
   public Consumer<Javalin> getJavalinConfigurationCustomizer()
   {
      return (this.javalinConfigurationCustomizer);
   }



   /*******************************************************************************
    ** Setter for the service observer, called after route configuration.
    *******************************************************************************/
   public void setJavalinConfigurationCustomizer(Consumer<Javalin> javalinConfigurationCustomizer)
   {
      this.javalinConfigurationCustomizer = javalinConfigurationCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for the service observer; use javalinConfigCustomizer for routes.
    *******************************************************************************/
   public QApplicationJavalinServer withJavalinConfigurationCustomizer(Consumer<Javalin> javalinConfigurationCustomizer)
   {
      this.javalinConfigurationCustomizer = javalinConfigurationCustomizer;
      return (this);
   }



   /*******************************************************************************
    ** Getter for javalinMetaData
    *******************************************************************************/
   public QJavalinMetaData getJavalinMetaData()
   {
      return (this.javalinMetaData);
   }



   /*******************************************************************************
    ** Setter for javalinMetaData
    *******************************************************************************/
   public void setJavalinMetaData(QJavalinMetaData javalinMetaData)
   {
      this.javalinMetaData = javalinMetaData;
   }



   /*******************************************************************************
    ** Fluent setter for javalinMetaData
    *******************************************************************************/
   public QApplicationJavalinServer withJavalinMetaData(QJavalinMetaData javalinMetaData)
   {
      this.javalinMetaData = javalinMetaData;
      return (this);
   }



   /*******************************************************************************
    ** Getter for corsPolicy
    *******************************************************************************/
   public QJavalinCorsPolicy getCorsPolicy()
   {
      return (this.corsPolicy);
   }



   /*******************************************************************************
    ** Setter for corsPolicy (allowlist CORS for {@code /qqq/*}, legacy routes
    ** when enabled, and any additional configured path patterns).
    *******************************************************************************/
   public void setCorsPolicy(QJavalinCorsPolicy corsPolicy)
   {
      this.corsPolicy = corsPolicy;
   }



   /*******************************************************************************
    ** Fluent setter for corsPolicy
    *******************************************************************************/
   public QApplicationJavalinServer withCorsPolicy(QJavalinCorsPolicy corsPolicy)
   {
      this.corsPolicy = corsPolicy;
      return (this);
   }

}
