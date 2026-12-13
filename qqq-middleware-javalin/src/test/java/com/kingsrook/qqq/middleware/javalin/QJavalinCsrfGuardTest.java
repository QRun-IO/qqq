/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin;


import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.AbstractQQQApplication;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import com.kingsrook.qqq.middleware.javalin.specs.v1.MiddlewareVersionV1;
import io.javalin.http.Context;
import io.javalin.http.HandlerType;
import kong.unirest.HttpRequestWithBody;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;


/*******************************************************************************
 ** Unit and integration tests for {@link QJavalinCsrfGuard}: cookie-authenticated
 ** mutations from another site are refused with 403 CSRF_REJECTED; same-origin,
 ** allowed-origin, anti-CSRF-header, bearer and back-channel requests pass.
 *******************************************************************************/
class QJavalinCsrfGuardTest
{
   private static final String ALLOWED_WEB = "https://app.example.com";
   private static final String EVIL_ORIGIN = "https://evil.example";
   private static final String COOKIE      = QJavalinImplementation.SESSION_UUID_COOKIE_NAME + "=abc";

   private QApplicationJavalinServer server;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      if(server != null)
      {
         server.stop();
         server = null;
      }
      System.clearProperty("qqq.javalin.csrfStrict");
      QJavalinPostLogoutRedirectPolicy.reset();
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    ** A mock request.
    *******************************************************************************/
   private static Context request(HandlerType method, String path, Map<String, String> headers, Map<String, String> cookies)
   {
      Context context = mock(Context.class);
      when(context.method()).thenReturn(method);
      when(context.path()).thenReturn(path);
      when(context.scheme()).thenReturn("http");
      headers.forEach((name, value) -> when(context.header(name)).thenReturn(value));
      cookies.forEach((name, value) -> when(context.cookie(name)).thenReturn(value));
      return (context);
   }



   /*******************************************************************************
    ** A cookie-authenticated POST with these headers (Host app.example.com).
    *******************************************************************************/
   private static Context cookiePost(Map<String, String> headers)
   {
      Map<String, String> all = new HashMap<>(headers);
      all.putIfAbsent("Host", "api.example.com");
      return (request(HandlerType.POST, "/qqq/v1/table/item/insert", all, Map.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc")));
   }



   /*******************************************************************************
    ** Which requests the guard looks at at all.
    *******************************************************************************/
   @Test
   void onlyCookieMutationsWithoutBearerAreChecked()
   {
      QJavalinCsrfGuard guard = new QJavalinCsrfGuard();

      ////////////////////////////////////////////////////////////
      // safe methods, no cookie, bearer, back-channel: ignored //
      ////////////////////////////////////////////////////////////
      for(HandlerType safe : List.of(HandlerType.GET, HandlerType.HEAD, HandlerType.OPTIONS))
      {
         assertThat(guard.evaluate(request(safe, "/x", Map.of("Origin", EVIL_ORIGIN), Map.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc")))).isNull();
      }
      assertThat(guard.evaluate(request(HandlerType.POST, "/x", Map.of("Origin", EVIL_ORIGIN), Map.of()))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", EVIL_ORIGIN, "Authorization", "Bearer token")))).isNull();
      assertThat(guard.evaluate(request(HandlerType.POST, "/qqq/v1/oidc/backchannel-logout", Map.of("Origin", EVIL_ORIGIN),
         Map.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc")))).isNull();

      ////////////////////////////////////////////////////////////////////////
      // every state-changing method with either cookie alias is checked;   //
      // Basic auth (which a browser can attach by itself) is not a bypass  //
      ////////////////////////////////////////////////////////////////////////
      for(HandlerType mutation : List.of(HandlerType.POST, HandlerType.PUT, HandlerType.PATCH, HandlerType.DELETE))
      {
         for(String cookie : List.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, QJavalinImplementation.SESSION_ID_COOKIE_NAME))
         {
            assertThat(guard.evaluate(request(mutation, "/x", Map.of("Origin", EVIL_ORIGIN, "Host", "api.example.com"), Map.of(cookie, "abc")))).isNotNull();
         }
      }
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", EVIL_ORIGIN, "Authorization", "Basic dXNlcjpwYXNz")))).isNotNull();

      ///////////////////////////////////////
      // configured exempt paths are exact //
      ///////////////////////////////////////
      QJavalinCsrfGuard exempting = new QJavalinCsrfGuard().withExemptPaths(List.of("/webhook"));
      assertThat(exempting.evaluate(request(HandlerType.POST, "/webhook", Map.of("Origin", EVIL_ORIGIN), Map.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc")))).isNull();
      assertThat(exempting.evaluate(request(HandlerType.POST, "/webhook/x", Map.of("Origin", EVIL_ORIGIN, "Host", "api.example.com"), Map.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc")))).isNotNull();
   }



   /*******************************************************************************
    ** The decision order for a cookie mutation.
    *******************************************************************************/
   @Test
   void decisions()
   {
      QJavalinCsrfGuard guard = new QJavalinCsrfGuard().withAllowedOrigins(List.of(ALLOWED_WEB));

      //////////////////////////////////////////////////////////////////
      // the browser's same-origin assertion passes, even through a   //
      // proxy that rewrote Host                                      //
      //////////////////////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of("Sec-Fetch-Site", "same-origin", "Origin", "https://public.example.com")))).isNull();

      ////////////////////////////////////////////////////////////////////////
      // Origin: own (Host or proxy X-Forwarded-Host, default ports equal), //
      // allowlisted -> pass; anything else, even with the header -> refuse //
      ////////////////////////////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "http://api.example.com")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "http://api.example.com:80")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "https://api.example.com", "X-Forwarded-Proto", "https", "Host", "api.example.com:443")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "https://public.example.com", "X-Forwarded-Proto", "https", "X-Forwarded-Host", "public.example.com")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "HTTPS://APP.EXAMPLE.COM")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", EVIL_ORIGIN)))).contains("Origin");
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", EVIL_ORIGIN, QJavalinCsrfGuard.CSRF_HEADER, "1")))).contains("Origin");
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "null", QJavalinCsrfGuard.CSRF_HEADER, "1")))).contains("Origin");
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "https://api.example.com")))).as("https origin of an http request").isNotNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Origin", "https://app.example.com.evil.example")))).isNotNull();

      ///////////////////////////////////////////////////////////////
      // no Origin: cross-site fetch metadata is refused outright  //
      ///////////////////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of("Sec-Fetch-Site", "cross-site", QJavalinCsrfGuard.CSRF_HEADER, "1")))).contains("cross-site");

      ////////////////////////////////////////////////////////////////
      // no Origin: an anti-CSRF header passes (exact value for the //
      // QQQ headers, any X-Requested-With)                         //
      ////////////////////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.CSRF_HEADER, "1")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.TERMINAL_APPROVE_HEADER, "1")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.REQUESTED_WITH_HEADER, "XMLHttpRequest")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Sec-Fetch-Site", "same-site", QJavalinCsrfGuard.CSRF_HEADER, "1")))).isNull();

      ///////////////////////////////////////////////////
      // no Origin, no header: Referer decides if sent //
      ///////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of("Referer", "http://api.example.com/some/page?x=1")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Referer", ALLOWED_WEB + "/page")))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of("Referer", EVIL_ORIGIN + "/page")))).contains("Referer");
      assertThat(guard.evaluate(cookiePost(Map.of("Referer", "not a url")))).contains("Referer");

      //////////////////////////////////////////////////////////////////////
      // no browser signal at all (CLI, script): passes unless strict     //
      //////////////////////////////////////////////////////////////////////
      assertThat(guard.evaluate(cookiePost(Map.of()))).isNull();
      assertThat(guard.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.CSRF_HEADER, "true")))).isNull();
      QJavalinCsrfGuard strict = new QJavalinCsrfGuard().withStrict(true);
      assertThat(strict.evaluate(cookiePost(Map.of()))).contains(QJavalinCsrfGuard.CSRF_HEADER);
      assertThat(strict.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.CSRF_HEADER, "true")))).contains(QJavalinCsrfGuard.CSRF_HEADER);
      assertThat(strict.evaluate(cookiePost(Map.of(QJavalinCsrfGuard.CSRF_HEADER, "1")))).isNull();
      assertThat(strict.evaluate(cookiePost(Map.of("Sec-Fetch-Site", "same-origin")))).isNull();
   }



   /*******************************************************************************
    ** On QApplicationJavalinServer the guard runs on every route: refused
    ** requests get 403 with code CSRF_REJECTED (and still the CORS headers);
    ** the rest reach their handler.
    *******************************************************************************/
   @Test
   void serverEnforcesCsrfOnCookieMutations() throws QException
   {
      server = newServer().withCorsPolicy(new QJavalinCorsPolicy().withAllowedOrigins(List.of(ALLOWED_WEB)).withAllowCredentials(true)
         .withPathPatterns(List.of("/custom-mutation")));
      server.start();
      String base     = "http://localhost:" + server.getBoundPort();
      String mutation = base + "/custom-mutation";

      /////////////////////////////////////////////////////////////////
      // cross-site cookie POST: 403, structured body, CORS headers  //
      /////////////////////////////////////////////////////////////////
      HttpResponse<String> evil = post(mutation).header("Origin", EVIL_ORIGIN).asString();
      assertThat(evil.getStatus()).isEqualTo(403);
      JSONObject body = new JSONObject(evil.getBody());
      assertThat(body.getString("code")).isEqualTo(QJavalinCsrfGuard.CODE_CSRF_REJECTED);
      assertThat(body.getString("message")).contains("Cross-site request refused");
      assertThat(evil.getHeaders().getFirst("Content-Type")).contains("application/json");

      HttpResponse<String> crossSite = post(mutation).header("Sec-Fetch-Site", "cross-site").asString();
      assertThat(crossSite.getStatus()).isEqualTo(403);

      for(String method : List.of("PUT", "PATCH", "DELETE"))
      {
         HttpResponse<String> response = Unirest.request(method, mutation).header("Cookie", COOKIE).header("Origin", EVIL_ORIGIN).asString();
         assertThat(response.getStatus()).as(method).isEqualTo(403);
      }

      ////////////////////////////////////////////////////////////////////
      // the browser's own origin, an allowed origin, the anti-CSRF     //
      // header, a bearer request, no cookie, and safe methods all pass //
      ////////////////////////////////////////////////////////////////////
      assertThat(post(mutation).header("Origin", base).asString().getBody()).isEqualTo("ok");
      HttpResponse<String> allowed = post(mutation).header("Origin", ALLOWED_WEB).asString();
      assertThat(allowed.getBody()).isEqualTo("ok");
      assertThat(allowed.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_WEB);
      assertThat(post(mutation).header(QJavalinCsrfGuard.CSRF_HEADER, "1").asString().getBody()).isEqualTo("ok");
      assertThat(post(mutation).header("Sec-Fetch-Site", "same-origin").asString().getBody()).isEqualTo("ok");
      assertThat(post(mutation).asString().getBody()).as("non-browser client, not strict").isEqualTo("ok");
      assertThat(Unirest.post(mutation).header("Origin", EVIL_ORIGIN).asString().getBody()).as("no cookie").isEqualTo("ok");
      assertThat(Unirest.get(mutation).header("Cookie", COOKIE).header("Origin", EVIL_ORIGIN).asString().getStatus()).isNotEqualTo(403);

      ///////////////////////////////////////////////////////////////////////
      // logout is protected too; back-channel logout (server-to-server,   //
      // JWT-authenticated) is exempt                                      //
      ///////////////////////////////////////////////////////////////////////
      assertThat(post(base + "/qqq/v1/logout").header("Origin", EVIL_ORIGIN).asString().getStatus()).isEqualTo(403);
      HttpResponse<String> backChannel = post(base + "/qqq/v1/oidc/backchannel-logout").header("Origin", EVIL_ORIGIN)
         .header("Content-Type", "application/x-www-form-urlencoded").body("logout_token=x").asString();
      assertThat(backChannel.getBody()).doesNotContain(QJavalinCsrfGuard.CODE_CSRF_REJECTED);
   }



   /*******************************************************************************
    ** Strict mode (system property) also requires the header from non-browser
    ** cookie clients.
    *******************************************************************************/
   @Test
   void serverStrictMode() throws QException
   {
      System.setProperty("qqq.javalin.csrfStrict", "true");
      server = newServer();
      server.start();
      assertThat(server.isCsrfStrict()).isTrue();
      String mutation = "http://localhost:" + server.getBoundPort() + "/custom-mutation";

      assertThat(post(mutation).asString().getStatus()).isEqualTo(403);
      assertThat(post(mutation).header(QJavalinCsrfGuard.CSRF_HEADER, "1").asString().getBody()).isEqualTo("ok");
      assertThat(Unirest.post(mutation).asString().getBody()).as("no cookie").isEqualTo("ok");
      assertThat(newServer().withCsrfStrict(false).isCsrfStrict()).isFalse();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static HttpRequestWithBody post(String url)
   {
      return (Unirest.post(url).header("Cookie", COOKIE));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QApplicationJavalinServer newServer()
   {
      return (new QApplicationJavalinServer(createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1()))
         .withJavalinConfigCustomizer(config ->
         {
            config.routes.post("/custom-mutation", ctx -> ctx.result("ok"));
            config.routes.put("/custom-mutation", ctx -> ctx.result("ok"));
            config.routes.patch("/custom-mutation", ctx -> ctx.result("ok"));
            config.routes.delete("/custom-mutation", ctx -> ctx.result("ok"));
            config.routes.get("/custom-mutation", ctx -> ctx.result("ok"));
         }));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   static AbstractQQQApplication createTestApplication()
   {
      return (new AbstractQQQApplication()
      {
         @Override
         public QInstance defineQInstance()
         {
            QInstance instance = new QInstance();
            instance.addBackend(new QBackendMetaData()
               .withName("memory")
               .withBackendType(MemoryBackendModule.class));
            instance.addTable(new QTableMetaData()
               .withName("item")
               .withBackendName("memory")
               .withField(new QFieldMetaData("id", QFieldType.INTEGER))
               .withPrimaryKeyField("id"));
            instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
               .withName("anon")
               .withType(QAuthenticationType.FULLY_ANONYMOUS));
            return (instance);
         }
      });
   }
}
