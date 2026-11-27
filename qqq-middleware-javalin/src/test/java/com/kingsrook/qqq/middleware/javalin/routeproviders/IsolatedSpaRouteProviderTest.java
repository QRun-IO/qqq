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

package com.kingsrook.qqq.middleware.javalin.routeproviders;


import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import io.javalin.Javalin;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


/*******************************************************************************
 ** Unit tests for IsolatedSpaRouteProvider.
 **
 ** Tests cover:
 ** - Constructor and basic configuration
 ** - Path matching and exclusion logic
 ** - Deep linking and 404 handling
 ** - Static asset detection
 ** - Base href injection for relative URL resolution
 ** - Authentication integration
 *******************************************************************************/
class IsolatedSpaRouteProviderTest
{
   private QInstance                qInstance;
   private IsolatedSpaRouteProvider provider;



   /*******************************************************************************
    ** Set up test fixtures before each test.
    **
    ** @throws Exception if setup fails
    *******************************************************************************/
   @BeforeEach
   void setUp() throws Exception
   {
      qInstance = TestUtils.defineInstance();
      /////////////////////////////////////////
      // QContext not needed for these tests //
      /////////////////////////////////////////
   }



   /*******************************************************************************
    ** Clean up after each test.
    **
    ** Each live server owns its registry and is stopped by the test that creates it.
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      QContext.clear();
   }



   /*******************************************************************************
    ** Test constructor and basic setup
    *******************************************************************************/
   @Test
   void testConstructor()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      assertEquals("/admin", provider.getSpaPath());
      assertEquals("admin-spa/", provider.getStaticFilesPath());
   }



   /*******************************************************************************
    ** Test path normalization
    *******************************************************************************/
   @Test
   void testPathNormalization()
   {
      IsolatedSpaRouteProvider provider1 = new IsolatedSpaRouteProvider("admin", "admin-spa/");
      assertEquals("/admin", provider1.getSpaPath());

      IsolatedSpaRouteProvider provider2 = new IsolatedSpaRouteProvider("/admin/", "admin-spa/");
      assertEquals("/admin", provider2.getSpaPath());

      IsolatedSpaRouteProvider provider3 = new IsolatedSpaRouteProvider(null, "root-spa/");
      assertEquals("/", provider3.getSpaPath());
   }



   /*******************************************************************************
    ** Test fluent setters
    *******************************************************************************/
   @Test
   void testFluentSetters()
   {
      IsolatedSpaRouteProvider provider      = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      QCodeReference           authenticator = new QCodeReference(String.class);

      IsolatedSpaRouteProvider result = provider
         .withSpaIndexFile("admin-spa/index.html")
         .withAuthenticator(authenticator)
         .withExcludedPath("/api")
         .withExcludedPaths(List.of("/other"))
         .withBeforeHandler(mock(Handler.class))
         .withAfterHandler(mock(Handler.class))
         .withDeepLinking(false)
         .withLoadFromJar(true);

      assertNotNull(result);
      assertEquals("admin-spa/index.html", provider.getSpaIndexFile());
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig()
   {
      ////////////////////////////////////////
      // Use an existing test resource path //
      ////////////////////////////////////////
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);

      Javalin service = Javalin.create(config ->
      {
         provider.acceptJavalinConfig(config);
      });
      try
      {
         //////////////////////////////////////////////////
         // Config should have been called during create //
         //////////////////////////////////////////////////
         assertNotNull(service);
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig for path-scoped SPA
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig_PathScoped()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);
      provider.withSpaIndexFile("test-spa-admin/index.html");

      Javalin service = Javalin.create(provider::acceptJavalinConfig);
      try
      {
         ////////////////////////////////////////////
         // Should register handlers without error //
         ////////////////////////////////////////////
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig for root SPA
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig_RootSpa()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "test-spa-app/");
      provider.setQInstance(qInstance);
      provider.withSpaIndexFile("test-spa-app/index.html");
      provider.withExcludedPaths(List.of("/api", "/admin"));

      Javalin service = Javalin.create(provider::acceptJavalinConfig);
      try
      {
         ////////////////////////////////////////////
         // Should register handlers without error //
         ////////////////////////////////////////////
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Filesystem resource URLs must decode spaces and platform drive prefixes
    ** for both static files and the index used by deep-link fallback.
    *******************************************************************************/
   @Test
   void testFilesystemResourcePathWithSpaces() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/space", "test spa spaces/")
         .withSpaIndexFile("test spa spaces/index.html").withLoadFromJar(false);
      provider.setQInstance(qInstance);
      Javalin service = Javalin.create(provider::acceptJavalinConfig).start(0);
      try(HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
      {
         for(String path : List.of("/space/index.html", "/space/deep/link"))
         {
            HttpResponse<String> response = request(client, service, path);
            assertEquals(200, response.statusCode(), path);
            assertTrue(response.body().contains("SPA with spaces"), path);
         }
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** File URLs must decode spaces and preserve native drive paths for assets and
    ** the filesystem index used by deep links.
    *******************************************************************************/
   @Test
   void testFilesystemResourceWithEncodedSpace() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/portable", "test spa resources/")
         .withSpaIndexFile("test spa resources/index.html").withLoadFromJar(false);
      provider.setQInstance(qInstance);
      Javalin service = Javalin.create(provider::acceptJavalinConfig).start(0);
      try(HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
      {
         HttpResponse<String> asset = request(client, service, "/portable/fixture.js");
         assertEquals(200, asset.statusCode());
         assertTrue(asset.body().contains("portableSpaFixture"));
         HttpResponse<String> deepLink = request(client, service, "/portable/deep/link");
         assertEquals(200, deepLink.statusCode());
         assertTrue(deepLink.body().contains("Portable SPA fixture"));
         assertTrue(deepLink.body().contains("<base href=\"/portable/\">"));
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Same-path SPAs belong to their server, including after another is recreated.
    *******************************************************************************/
   @Test
   void testSamePathServersRemainIsolatedAcrossRecreation() throws Exception
   {
      IsolatedSpaRouteProvider admin = new IsolatedSpaRouteProvider("/shared", "test-spa-admin")
         .withSpaIndexFile("test-spa-admin/index.html").withLoadFromJar(true);
      IsolatedSpaRouteProvider app = new IsolatedSpaRouteProvider("/shared", "test-spa-app")
         .withSpaIndexFile("test-spa-app/index.html").withLoadFromJar(true);
      admin.setQInstance(qInstance);
      app.setQInstance(qInstance);

      Javalin first = null;
      Javalin second = null;
      Javalin recreated = null;
      try(HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
      {
         first = createSharedSpaService(admin, "admin");
         second = createSharedSpaService(app, "app");
         first.start(0);
         second.start(0);
         for(int i = 0; i < 2; i++)
         {
            assertSpaContent(client, first, "Test SPA - Admin");
            assertSpaContent(client, second, "Test SPA - App");
         }

         HttpResponse<String> adminAsset = request(client, first, "/shared/assets/admin.js");
         assertEquals(200, adminAsset.statusCode());
         assertTrue(adminAsset.body().contains("Test SPA Admin loaded"));
         HttpResponse<String> appAsset = request(client, second, "/shared/assets/app.js");
         assertEquals(200, appAsset.statusCode());
         assertTrue(appAsset.body().contains("Test SPA App loaded"));
         for(Javalin server : List.of(first, second))
         {
            HttpResponse<String> missingAsset = request(client, server, "/shared/assets/missing.js");
            assertEquals(404, missingAsset.statusCode());
            assertFalse(missingAsset.body().contains("<html"));
            assertEquals(404, request(client, server, "/shared-other/deep/link").statusCode());
         }
         HttpResponse<String> explicitAdmin = request(client, first, "/shared/known404");
         assertEquals(404, explicitAdmin.statusCode());
         assertEquals("matched admin endpoint", explicitAdmin.body());
         HttpResponse<String> explicitApp = request(client, second, "/shared/known404");
         assertEquals(404, explicitApp.statusCode());
         assertEquals("matched app endpoint", explicitApp.body());

         first.stop();
         first = null;
         assertSpaContent(client, second, "Test SPA - App");
         recreated = createSharedSpaService(admin, "admin");
         recreated.start(0);
         assertSpaContent(client, recreated, "Test SPA - Admin");
         assertSpaContent(client, second, "Test SPA - App");
      }
      finally
      {
         if(recreated != null)
         {
            recreated.stop();
         }
         if(second != null)
         {
            second.stop();
         }
         if(first != null)
         {
            first.stop();
         }
      }
   }



   /*******************************************************************************
    ** Register the provider and explicit endpoint in the configuration phase.
    *******************************************************************************/
   private Javalin createSharedSpaService(IsolatedSpaRouteProvider provider, String owner)
   {
      return Javalin.create(config ->
      {
         provider.acceptJavalinConfig(config);
         config.routes.get("/shared/known404", ctx -> ctx.status(404).result("matched " + owner + " endpoint"));
      });
   }



   /*******************************************************************************
    ** Real HTTP requests are bounded and cannot silently follow a SPA redirect.
    *******************************************************************************/
   private HttpResponse<String> request(HttpClient client, Javalin service, String path) throws Exception
   {
      HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + path))
         .timeout(Duration.ofSeconds(5)).build();
      return client.send(request, HttpResponse.BodyHandlers.ofString());
   }



   /*******************************************************************************
    ** The two fixture indexes have distinct contents at the same URL.
    *******************************************************************************/
   private void assertSpaContent(HttpClient client, Javalin service, String marker) throws Exception
   {
      HttpResponse<String> response = request(client, service, "/shared/deep/link");
      assertEquals(200, response.statusCode());
      assertTrue(response.body().contains(marker), response.body());
      assertTrue(response.body().contains("<base href=\"/shared/\">"), response.body());
   }



   /*******************************************************************************
    ** Test getters
    *******************************************************************************/
   @Test
   void testGetters()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      provider.withSpaIndexFile("admin-spa/index.html");

      assertEquals("/admin", provider.getSpaPath());
      assertEquals("admin-spa/", provider.getStaticFilesPath());
      assertEquals("admin-spa/index.html", provider.getSpaIndexFile());
   }



   /*******************************************************************************
    ** Test withLoadFromJar
    *******************************************************************************/
   @Test
   void testWithLoadFromJar()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      provider.withLoadFromJar(true);

      ///////////////////////
      // Verify it was set //
      ///////////////////////
      assertNotNull(provider);
   }



   /*******************************************************************************
    ** Test withDeepLinking
    *******************************************************************************/
   @Test
   void testWithDeepLinking()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      provider.withDeepLinking(false);

      ///////////////////////
      // Verify it was set //
      ///////////////////////
      assertNotNull(provider);
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig with loadFromJar enabled
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig_WithJarLoading()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);
      provider.withLoadFromJar(true);

      Javalin service = Javalin.create(config ->
      {
         provider.acceptJavalinConfig(config);
      });
      try
      {
         assertNotNull(service);
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig without deep linking
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig_WithoutDeepLinking()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);
      provider.withSpaIndexFile("index.html");
      provider.withDeepLinking(false);

      Javalin service = Javalin.create(provider::acceptJavalinConfig);
      try
      {
         assertNotNull(service);
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Test acceptJavalinConfig with authenticator
    *******************************************************************************/
   @Test
   void testAcceptJavalinConfig_WithAuthenticator()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);
      provider.withAuthenticator(new QCodeReference(String.class));

      Javalin service = Javalin.create(provider::acceptJavalinConfig);
      try
      {
         assertNotNull(service);
      }
      finally
      {
         service.stop();
      }
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - inject base tag when none exists
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_InjectBaseTag()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = """
         <!DOCTYPE html>
         <html lang="en">
         <head>
           <meta charset="UTF-8">
           <title>Test SPA</title>
           <link rel="stylesheet" href="./assets/main.css">
         </head>
         <body>
           <div id="root"></div>
           <script src="./assets/main.js"></script>
         </body>
         </html>
         """;

      String result = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");

      ///////////////////////////////////////////////
      // Should inject base tag right after <head> //
      ///////////////////////////////////////////////
      assertTrue(result.contains("<base href=\"/admin/\">"), "Should inject <base> tag");
      assertTrue(result.indexOf("<base href=\"/admin/\">") > result.indexOf("<head>"), "Base tag should be after <head>");
      assertTrue(result.indexOf("<base href=\"/admin/\">") < result.indexOf("</head>"), "Base tag should be before </head>");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - inject base tag with trailing slash handling
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_TrailingSlashHandling()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = "<html><head><title>Test</title></head><body></body></html>";

      ///////////////////////////////////////////
      // Test with path without trailing slash //
      ///////////////////////////////////////////
      String result1 = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");
      assertTrue(result1.contains("<base href=\"/admin/\">"), "Should add trailing slash to base href");

      ////////////////////////////////////////
      // Test with path with trailing slash //
      ////////////////////////////////////////
      String result2 = provider.rewriteIndexHtmlPaths(originalHtml, "/admin/");
      assertTrue(result2.contains("<base href=\"/admin/\">"), "Should preserve single trailing slash");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - update existing base tag
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_UpdateExistingBaseTag()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = """
         <!DOCTYPE html>
         <html>
         <head>
           <base href="/">
           <title>Test SPA</title>
         </head>
         <body></body>
         </html>
         """;

      String result = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");

      /////////////////////////////////////////
      // Should update the existing base tag //
      /////////////////////////////////////////
      assertTrue(result.contains("<base href=\"/admin/\">"), "Should update existing <base> tag to new path");
      assertFalse(result.contains("<base href=\"/\">"), "Should not contain old base href");
      assertEquals(1, countOccurrences(result, "<base"), "Should have exactly one base tag");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - update existing base tag with single quotes
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_UpdateExistingBaseTagSingleQuotes()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = "<html><head><base href='/old-path/'><title>Test</title></head><body></body></html>";

      String result = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");

      assertTrue(result.contains("<base href=\"/admin/\">"), "Should update base tag and normalize to double quotes");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - case insensitive matching
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_CaseInsensitive()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      //////////////////////////////
      // Test with uppercase HEAD //
      //////////////////////////////
      String html1   = "<HTML><HEAD><TITLE>Test</TITLE></HEAD><BODY></BODY></HTML>";
      String result1 = provider.rewriteIndexHtmlPaths(html1, "/admin");
      assertTrue(result1.contains("<base href=\"/admin/\">"), "Should inject base tag even with uppercase HEAD");

      //////////////////////////////////
      // Test with uppercase BASE tag //
      //////////////////////////////////
      String html2   = "<html><head><BASE HREF='/'><title>Test</title></head><body></body></html>";
      String result2 = provider.rewriteIndexHtmlPaths(html2, "/admin");
      assertTrue(result2.contains("href=\"/admin/\""), "Should update uppercase BASE tag");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - head tag with attributes
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_HeadTagWithAttributes()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = "<html><head lang=\"en\" data-theme=\"dark\"><title>Test</title></head><body></body></html>";

      String result = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");

      assertTrue(result.contains("<base href=\"/admin/\">"), "Should inject base tag even when head has attributes");
      assertTrue(result.contains("head lang=\"en\" data-theme=\"dark\""), "Should preserve head tag attributes");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - base tag with additional attributes
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_BaseTagWithAttributes()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      String originalHtml = "<html><head><base href=\"/\" target=\"_blank\"><title>Test</title></head><body></body></html>";

      String result = provider.rewriteIndexHtmlPaths(originalHtml, "/admin");

      assertTrue(result.contains("href=\"/admin/\""), "Should update href attribute");
      assertTrue(result.contains("target=\"_blank\""), "Should preserve other base tag attributes");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - real Vite SPA output
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_ViteOutput()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      // Typical Vite build output with relative paths
      String viteHtml = """
         <!DOCTYPE html>
         <html lang="en">
           <head>
             <meta charset="UTF-8" />
             <link rel="icon" type="image/svg+xml" href="./vite.svg" />
             <meta name="viewport" content="width=device-width, initial-scale=1.0" />
             <title>Vite App</title>
             <script type="module" crossorigin src="./assets/index-abc123.js"></script>
             <link rel="modulepreload" crossorigin href="./assets/vendor-def456.js">
             <link rel="stylesheet" href="./assets/index-ghi789.css">
           </head>
           <body>
             <div id="app"></div>
           </body>
         </html>
         """;

      String result = provider.rewriteIndexHtmlPaths(viteHtml, "/admin");

      assertTrue(result.contains("<base href=\"/admin/\">"), "Should inject base tag for Vite output");
      //////////////////////////////////////////////////////////////////////////////
      // The base tag will make the browser resolve all ./assets/ paths correctly //
      //////////////////////////////////////////////////////////////////////////////
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - real Create React App output
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_CreateReactAppOutput()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/customer", "customer-spa/");

      //////////////////////////////
      // Typical CRA build output //
      //////////////////////////////
      String craHtml = """
         <!doctype html>
         <html lang="en">
           <head>
             <meta charset="utf-8"/>
             <link rel="icon" href="./favicon.ico"/>
             <meta name="viewport" content="width=device-width,initial-scale=1"/>
             <title>React App</title>
             <script defer="defer" src="./static/js/main.abc123.js"></script>
             <link href="./static/css/main.def456.css" rel="stylesheet">
           </head>
           <body>
             <noscript>You need to enable JavaScript to run this app.</noscript>
             <div id="root"></div>
           </body>
         </html>
         """;

      String result = provider.rewriteIndexHtmlPaths(craHtml, "/customer");

      assertTrue(result.contains("<base href=\"/customer/\">"), "Should inject base tag for CRA output");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - Angular output (no ./ prefix)
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_AngularOutput()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/portal", "portal-spa/");

      ////////////////////////////////////////////////
      // Angular often uses paths without ./ prefix //
      ////////////////////////////////////////////////
      String angularHtml = """
         <!DOCTYPE html>
         <html lang="en">
           <head>
             <meta charset="utf-8">
             <title>Angular App</title>
             <base href="/">
             <meta name="viewport" content="width=device-width, initial-scale=1">
             <link rel="icon" type="image/x-icon" href="favicon.ico">
             <link rel="stylesheet" href="styles.abc123.css">
           </head>
           <body>
             <app-root></app-root>
             <script src="runtime.def456.js" type="module"></script>
             <script src="polyfills.ghi789.js" type="module"></script>
             <script src="main.jkl012.js" type="module"></script>
           </body>
         </html>
         """;

      String result = provider.rewriteIndexHtmlPaths(angularHtml, "/portal");

      ///////////////////////////////////////////////////////
      // Angular already has a base tag - should update it //
      ///////////////////////////////////////////////////////
      assertTrue(result.contains("<base href=\"/portal/\">"), "Should update Angular's existing base tag");
      assertFalse(result.contains("<base href=\"/\">"), "Should not contain original root base tag");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - multiple SPAs don't interfere
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_MultipleSPAs()
   {
      IsolatedSpaRouteProvider adminProvider    = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      IsolatedSpaRouteProvider customerProvider = new IsolatedSpaRouteProvider("/customer", "customer-spa/");

      String html = "<html><head><title>Test</title></head><body></body></html>";

      String adminResult    = adminProvider.rewriteIndexHtmlPaths(html, "/admin");
      String customerResult = customerProvider.rewriteIndexHtmlPaths(html, "/customer");

      assertTrue(adminResult.contains("<base href=\"/admin/\">"), "Admin SPA should have /admin/ base");
      assertTrue(customerResult.contains("<base href=\"/customer/\">"), "Customer SPA should have /customer/ base");
      assertFalse(adminResult.contains("/customer/"), "Admin result should not contain customer path");
      assertFalse(customerResult.contains("/admin/"), "Customer result should not contain admin path");
   }



   /*******************************************************************************
    ** Test rewriteIndexHtmlPaths - handles whitespace variations
    *******************************************************************************/
   @Test
   void testRewriteIndexHtmlPaths_WhitespaceVariations()
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");

      ////////////////////////////////////////
      // Various whitespace around base tag //
      ////////////////////////////////////////
      String html1   = "<html><head><base    href  =  \"/\"   ><title>Test</title></head><body></body></html>";
      String result1 = provider.rewriteIndexHtmlPaths(html1, "/admin");
      assertTrue(result1.contains("href=\"/admin/\""), "Should handle extra whitespace in base tag");

      ///////////////////
      // No whitespace //
      ///////////////////
      String html2   = "<html><head><base href=\"/\"><title>Test</title></head><body></body></html>";
      String result2 = provider.rewriteIndexHtmlPaths(html2, "/admin");
      assertTrue(result2.contains("href=\"/admin/\""), "Should handle base tag with no extra whitespace");
   }



   /*******************************************************************************
    ** Helper method to count occurrences of a substring
    *******************************************************************************/
   private int countOccurrences(String str, String substring)
   {
      int count = 0;
      int index = 0;
      while((index = str.indexOf(substring, index)) != -1)
      {
         count++;
         index += substring.length();
      }
      return count;
   }


   ////////////////////////////////
   // Path Prefix Matching Tests //
   ////////////////////////////////

   /*******************************************************************************
    ** Helper to invoke private isExcludedPath method via reflection.
    **
    ** @param provider The provider instance to test
    ** @param path The path to check for exclusion
    ** @return true if the path is excluded
    ** @throws Exception if reflection fails
    *******************************************************************************/
   private boolean callIsExcludedPath(IsolatedSpaRouteProvider provider, String path) throws Exception
   {
      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("isExcludedPath", String.class);
      method.setAccessible(true);
      return (Boolean) method.invoke(provider, path);
   }


   /*******************************************************************************
    ** Test exact path match
    *******************************************************************************/
   @Test
   void testIsExcludedPath_ExactMatch() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api", "/customer"));

      assertTrue(callIsExcludedPath(provider, "/admin"));
      assertTrue(callIsExcludedPath(provider, "/api"));
      assertTrue(callIsExcludedPath(provider, "/customer"));
   }


   /*******************************************************************************
    ** Test sub-path matching
    *******************************************************************************/
   @Test
   void testIsExcludedPath_SubPath() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api"));

      assertTrue(callIsExcludedPath(provider, "/admin/users"));
      assertTrue(callIsExcludedPath(provider, "/admin/users/123"));
      assertTrue(callIsExcludedPath(provider, "/api/v1/users"));
      assertTrue(callIsExcludedPath(provider, "/api/data/fetch"));
   }


   /*******************************************************************************
    ** Test that prefix collision is prevented (the bug we're fixing)
    *******************************************************************************/
   @Test
   void testIsExcludedPath_NoPrefixCollision() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api"));

      ////////////////////////////////////////////////////////////
      // These should NOT be excluded - they're different paths //
      ////////////////////////////////////////////////////////////
      assertFalse(callIsExcludedPath(provider, "/administrator"));
      assertFalse(callIsExcludedPath(provider, "/admin-panel"));
      assertFalse(callIsExcludedPath(provider, "/api-docs"));
      assertFalse(callIsExcludedPath(provider, "/api2"));
      assertFalse(callIsExcludedPath(provider, "/admins"));
   }


   /*******************************************************************************
    ** Test paths that should not be excluded
    *******************************************************************************/
   @Test
   void testIsExcludedPath_NotExcluded() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api"));

      assertFalse(callIsExcludedPath(provider, "/"));
      assertFalse(callIsExcludedPath(provider, "/users"));
      assertFalse(callIsExcludedPath(provider, "/dashboard"));
      assertFalse(callIsExcludedPath(provider, "/products/123"));
   }


   /*******************************************************************************
    ** Test with query parameters
    *******************************************************************************/
   @Test
   void testIsExcludedPath_WithQueryParameters() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api"));

      assertTrue(callIsExcludedPath(provider, "/admin?tab=users"));
      assertTrue(callIsExcludedPath(provider, "/api/users?id=123"));
      assertTrue(callIsExcludedPath(provider, "/admin/settings?view=profile"));
   }


   /*******************************************************************************
    ** Test with trailing slashes
    *******************************************************************************/
   @Test
   void testIsExcludedPath_TrailingSlash() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin", "/api"));

      assertTrue(callIsExcludedPath(provider, "/admin/"));
      assertTrue(callIsExcludedPath(provider, "/api/"));
      assertTrue(callIsExcludedPath(provider, "/admin/users/"));
   }


   /*******************************************************************************
    ** Test deep nested paths
    *******************************************************************************/
   @Test
   void testIsExcludedPath_DeepNested() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/admin"));

      assertTrue(callIsExcludedPath(provider, "/admin/portal/settings/users/123/edit"));
      assertTrue(callIsExcludedPath(provider, "/admin/a/b/c/d/e/f"));
   }


   /*******************************************************************************
    ** Test empty exclusion list
    *******************************************************************************/
   @Test
   void testIsExcludedPath_EmptyList() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      /////////////////////////
      // No exclusions added //
      /////////////////////////
      assertFalse(callIsExcludedPath(provider, "/admin"));
      assertFalse(callIsExcludedPath(provider, "/api"));
      assertFalse(callIsExcludedPath(provider, "/anything"));
   }


   /*******************************************************************************
    ** Test multiple similar prefixes
    *******************************************************************************/
   @Test
   void testIsExcludedPath_MultipleSimilarPrefixes() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "root-spa/");
      provider.withExcludedPaths(List.of("/api", "/api/v1", "/api/v2"));

      assertTrue(callIsExcludedPath(provider, "/api"));
      assertTrue(callIsExcludedPath(provider, "/api/users"));
      assertTrue(callIsExcludedPath(provider, "/api/v1"));
      assertTrue(callIsExcludedPath(provider, "/api/v1/users"));
      assertTrue(callIsExcludedPath(provider, "/api/v2"));
      assertTrue(callIsExcludedPath(provider, "/api/v2/users"));

      assertFalse(callIsExcludedPath(provider, "/api-docs"));
      assertFalse(callIsExcludedPath(provider, "/api_internal"));
   }


   /*******************************************************************************
    ** Test root path exclusion (edge case)
    *******************************************************************************/
   @Test
   void testIsExcludedPath_RootExclusion() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "admin-spa/");
      provider.withExcludedPath("/");

      ///////////////////////////////////////////////////////
      // If "/" is excluded, everything should be excluded //
      ///////////////////////////////////////////////////////
      assertTrue(callIsExcludedPath(provider, "/"));
      assertTrue(callIsExcludedPath(provider, "/users"));
      assertTrue(callIsExcludedPath(provider, "/anything"));
   }


   ////////////////////////////
   // handleNotFound() Tests //
   ////////////////////////////

   /*******************************************************************************
    ** Helper to invoke private handleNotFound method via reflection.
    **
    ** @param provider The provider instance to test
    ** @param ctx The mock Javalin context
    ** @param checkExclusions Whether to check path exclusions
    ** @throws Exception if reflection fails
    *******************************************************************************/
   private void callHandleNotFound(IsolatedSpaRouteProvider provider, io.javalin.http.Context ctx, boolean checkExclusions) throws Exception
   {
      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("handleNotFound", io.javalin.http.Context.class, boolean.class);
      method.setAccessible(true);
      method.invoke(provider, ctx, checkExclusions);
   }


   /*******************************************************************************
    ** Test handleNotFound - root SPA with excluded path (should skip)
    *******************************************************************************/
   @Test
   void testHandleNotFound_RootSpaWithExcludedPath() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");
      provider.withExcludedPaths(List.of("/api", "/admin"));

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/api/users");

      ////////////////////////////////////////////////////////////
      // Should skip handling because /api is excluded          //
      // Method should return without setting status or content //
      ////////////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, true);

      verify(ctx, never()).html(anyString());
      verify(ctx, never()).status(any());
   }


   /*******************************************************************************
    ** Test handleNotFound - path-scoped SPA with request outside scope (should skip)
    *******************************************************************************/
   @Test
   void testHandleNotFound_PathScopedOutsidePath() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/customer/dashboard");

      /////////////////////////////////////////////////////
      // Should skip because request is not under /admin //
      /////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, false);

      verify(ctx, never()).html(anyString());
      verify(ctx, never()).status(any());
   }


   /*******************************************************************************
    ** Test handleNotFound - static asset request (should skip)
    *******************************************************************************/
   @Test
   void testHandleNotFound_StaticAssetRequest() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/admin/assets/logo.png");

      ///////////////////////////////////////////////////////////////////////
      // Should skip because .png is a static asset - let it 404 naturally //
      ///////////////////////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, false);

      verify(ctx, never()).html(anyString());
      verify(ctx, never()).status(any());
   }


   /*******************************************************************************
    ** Test handleNotFound - serve index.html for deep link (path-scoped SPA)
    *******************************************************************************/
   @Test
   void testHandleNotFound_ServeIndexForDeepLink() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");
      provider.withLoadFromJar(true);

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/admin/users/123");

      /////////////////////////////////////////////////////////////
      // Should serve index.html with paths rewritten for /admin //
      /////////////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, false);

      verify(ctx).html(contains("<base href=\"/admin/\">"));
      verify(ctx).status(io.javalin.http.HttpStatus.OK);
   }


   /*******************************************************************************
    ** Test handleNotFound - serve index.html for root SPA deep link
    *******************************************************************************/
   @Test
   void testHandleNotFound_ServeIndexForRootSpa() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");
      provider.withExcludedPaths(List.of("/api"));
      provider.withLoadFromJar(true);

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/dashboard");

      //////////////////////////////////////////////////////////////
      // Should serve index.html (no path rewriting for root "/") //
      //////////////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, true);

      verify(ctx).html(anyString());
      verify(ctx).status(io.javalin.http.HttpStatus.OK);
   }


   /*******************************************************************************
    ** Test handleNotFound - null index file (error case)
    ** Should return 500 error when index file cannot be loaded
    *******************************************************************************/
   @Test
   void testHandleNotFound_NullIndexFile() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("non-existent-file.html");
      provider.withLoadFromJar(true);

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/admin/users");

      ////////////////////////////////////////////////////////
      // Should return 500 when index file cannot be loaded //
      ////////////////////////////////////////////////////////
      callHandleNotFound(provider, ctx, false);

      ///////////////////////////////////////////////////////////////////////
      // Should return 500 with error message when index file is not found //
      ///////////////////////////////////////////////////////////////////////
      verify(ctx, never()).html(anyString());
      verify(ctx).status(HttpStatus.INTERNAL_SERVER_ERROR);
      verify(ctx).result(contains("non-existent-file.html"));
   }


   //////////////////////////////
   // loadSpaIndexFile() Tests //
   //////////////////////////////

   /*******************************************************************************
    ** Helper to invoke private loadSpaIndexFile method via reflection.
    **
    ** @param provider The provider instance to test
    ** @return InputStream for the index file, or null if not found
    ** @throws Exception if reflection fails
    *******************************************************************************/
   private java.io.InputStream callLoadSpaIndexFile(IsolatedSpaRouteProvider provider) throws Exception
   {
      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("loadSpaIndexFile");
      method.setAccessible(true);
      return (java.io.InputStream) method.invoke(provider);
   }


   /*******************************************************************************
    ** Test loadSpaIndexFile - from JAR (classpath)
    *******************************************************************************/
   @Test
   void testLoadSpaIndexFile_FromJar() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");
      provider.withLoadFromJar(true);

      java.io.InputStream inputStream = callLoadSpaIndexFile(provider);

      assertNotNull(inputStream, "Should load index file from classpath");
      inputStream.close();
   }


   /*******************************************************************************
    ** Test loadSpaIndexFile - from filesystem
    *******************************************************************************/
   @Test
   void testLoadSpaIndexFile_FromFileSystem() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/index.html");
      provider.withLoadFromJar(false);

      java.io.InputStream inputStream = callLoadSpaIndexFile(provider);

      assertNotNull(inputStream, "Should load index file from filesystem");
      inputStream.close();
   }


   /*******************************************************************************
    ** Test loadSpaIndexFile - file not found from JAR
    *******************************************************************************/
   @Test
   void testLoadSpaIndexFile_NotFoundJar() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("non-existent-file.html");
      provider.withLoadFromJar(true);

      java.io.InputStream inputStream = callLoadSpaIndexFile(provider);

      assertEquals(null, inputStream, "Should return null when file not found in JAR");
   }


   /*******************************************************************************
    ** Test loadSpaIndexFile - file not found from filesystem
    *******************************************************************************/
   @Test
   void testLoadSpaIndexFile_NotFoundFileSystem() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/non-existent.html");
      provider.withLoadFromJar(false);

      java.io.InputStream inputStream = callLoadSpaIndexFile(provider);

      assertEquals(null, inputStream, "Should return null when file not found in filesystem");
   }


   /*******************************************************************************
    ** Test loadSpaIndexFile - with full path in filename (filesystem)
    *******************************************************************************/
   @Test
   void testLoadSpaIndexFile_FullPathInFilename() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withSpaIndexFile("test-spa-admin/subdir/../index.html");
      provider.withLoadFromJar(false);

      java.io.InputStream inputStream = callLoadSpaIndexFile(provider);

      assertNotNull(inputStream, "Should handle path navigation in filename");
      inputStream.close();
   }


   /////////////////////////////////
   // authenticateRequest() Tests //
   /////////////////////////////////

   /*******************************************************************************
    ** Test authenticateRequest - no authenticator configured
    *******************************************************************************/
   @Test
   void testAuthenticateRequest_NoAuthenticator() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.setQInstance(qInstance);
      //////////////////////////
      // No authenticator set //
      //////////////////////////

      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("authenticateRequest", io.javalin.http.Context.class);
      method.setAccessible(true);

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/admin/users");

      ////////////////////////////////////////////////////////
      // Should return early without error or status change //
      ////////////////////////////////////////////////////////
      method.invoke(provider, ctx);

      verify(ctx, never()).status(anyInt());
   }


   /*******************************************************************************
    ** Test authenticateRequest - null QInstance
    *******************************************************************************/
   @Test
   void testAuthenticateRequest_NullQInstance() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withAuthenticator(new QCodeReference(String.class));
      ///////////////////////
      // QInstance is null //
      ///////////////////////

      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("authenticateRequest", io.javalin.http.Context.class);
      method.setAccessible(true);

      io.javalin.http.Context ctx = mock(io.javalin.http.Context.class);
      when(ctx.path()).thenReturn("/admin/users");

      //////////////////////////////////////////////////
      // Should set 500 status when QInstance is null //
      //////////////////////////////////////////////////
      method.invoke(provider, ctx);

      verify(ctx).status(500);
      verify(ctx).skipRemainingHandlers();
   }


   ///////////////////////////////////////////////////////////////////////////////
   // isStaticAsset() Tests                                                      //
   ///////////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Helper to invoke private isStaticAsset method via reflection.
    **
    ** @param provider The provider instance to test
    ** @param path The path to check for static asset patterns
    ** @return true if the path matches static asset patterns
    ** @throws Exception if reflection fails
    *******************************************************************************/
   private boolean callIsStaticAsset(IsolatedSpaRouteProvider provider, String path) throws Exception
   {
      Method method = IsolatedSpaRouteProvider.class.getDeclaredMethod("isStaticAsset", String.class);
      method.setAccessible(true);
      return (Boolean) method.invoke(provider, path);
   }


   /*******************************************************************************
    ** Test isStaticAsset
    *******************************************************************************/
   @Test
   void testIsStaticAsset() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");

      assertTrue(callIsStaticAsset(provider, "/admin/assets/logo.png"));
      assertTrue(callIsStaticAsset(provider, "/admin/styles.css"));
      assertTrue(callIsStaticAsset(provider, "/admin/app.js"));
      assertFalse(callIsStaticAsset(provider, "/admin/users"));
      assertFalse(callIsStaticAsset(provider, "/admin/dashboard"));
   }


   ///////////////////////////////////////////////////////////////////////////////
   // Custom Asset Detection Tests (Fluent Setters)                             //
   ///////////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Test withCustomAssetExtensions
    *******************************************************************************/
   @Test
   void testWithCustomAssetExtensions() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withCustomAssetExtensions(".myext", ".custom");

      assertTrue(callIsStaticAsset(provider, "/admin/file.myext"));
      assertTrue(callIsStaticAsset(provider, "/admin/data.custom"));
      assertFalse(callIsStaticAsset(provider, "/admin/users"));
   }


   /*******************************************************************************
    ** Test withCustomAssetPathPatterns
    *******************************************************************************/
   @Test
   void testWithCustomAssetPathPatterns() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withCustomAssetPathPatterns("/my-assets/", "/resources/");

      assertTrue(callIsStaticAsset(provider, "/admin/my-assets/file.txt"));
      assertTrue(callIsStaticAsset(provider, "/admin/resources/data.dat"));
      assertFalse(callIsStaticAsset(provider, "/admin/users"));
   }


   /*******************************************************************************
    ** Test withCustomAssetDetector
    *******************************************************************************/
   @Test
   void testWithCustomAssetDetector() throws Exception
   {
      IsolatedSpaRouteProvider provider = new IsolatedSpaRouteProvider("/admin", "test-spa-admin/");
      provider.withCustomAssetDetector(path -> path.contains("/cdn/"));

      assertTrue(callIsStaticAsset(provider, "/admin/cdn/file.txt"));
      assertTrue(callIsStaticAsset(provider, "/cdn/assets/logo.png"));
      assertFalse(callIsStaticAsset(provider, "/admin/users"));
   }

}
