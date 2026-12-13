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


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QNotFoundException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.exceptions.QRuntimeException;
import com.kingsrook.qqq.middleware.javalin.specs.v1.MiddlewareVersionV1;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.SameSite;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.eclipse.jetty.http.HttpStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


/*******************************************************************************
 ** Production auth defaults on the Javalin middleware: Secure / HttpOnly /
 ** SameSite=Lax session cookies, strict CORS configuration, the post-logout
 ** redirect allowlist, and 401 (authentication) vs 403 (permission) parity.
 *******************************************************************************/
class QJavalinAuthHardeningTest
{
   private QApplicationJavalinServer server;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   @AfterEach
   void reset()
   {
      if(server != null)
      {
         server.stop();
         server = null;
      }
      System.clearProperty("qqq.javalin.sessionCookieSecure");
      System.clearProperty("qqq.javalin.sessionCookieHttpOnly");
      QJavalinImplementation.setSessionCookieSecure(null);
      QJavalinImplementation.setSessionCookieHttpOnly(false);
      QJavalinPostLogoutRedirectPolicy.reset();
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    ** A mock request to this host.
    *******************************************************************************/
   private static Context request(String scheme, String host, Map<String, String> headers)
   {
      Context context = mock(Context.class);
      when(context.scheme()).thenReturn(scheme);
      when(context.header("Host")).thenReturn(host);
      headers.forEach((name, value) -> when(context.header(name)).thenReturn(value));
      return (context);
   }



   /*******************************************************************************
    ** Automatic Secure: on except plain-HTTP loopback; explicit settings win.
    *******************************************************************************/
   @Test
   void sessionCookieSecureDefaults()
   {
      ////////////////////////////////////////////////////////////////////
      // automatic: production (any non-loopback host) is always Secure //
      ////////////////////////////////////////////////////////////////////
      assertThat(QJavalinImplementation.getSessionCookieSecure()).isNull();
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("https", "app.example.com", Map.of()))).isTrue();
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", "app.example.com", Map.of()))).as("TLS ended at a proxy without X-Forwarded-Proto").isTrue();
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", "10.0.0.5:8000", Map.of()))).isTrue();
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", null, Map.of()))).isTrue();
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", "localhost:8000", Map.of("X-Forwarded-Proto", "https")))).isTrue();

      /////////////////////////////////////////////////////////
      // plain HTTP to a loopback host (local development)   //
      /////////////////////////////////////////////////////////
      for(String loopback : List.of("localhost", "localhost:8000", "127.0.0.1:8000", "[::1]:8000", "LOCALHOST"))
      {
         assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", loopback, Map.of()))).as(loopback).isFalse();
      }
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", "localhost.evil.example", Map.of()))).isTrue();

      ///////////////////////////
      // explicit settings win //
      ///////////////////////////
      QJavalinImplementation.setSessionCookieSecure(true);
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("http", "localhost:8000", Map.of()))).isTrue();
      QJavalinImplementation.setSessionCookieSecure(false);
      assertThat(QJavalinImplementation.isSessionCookieSecure(request("https", "app.example.com", Map.of()))).isFalse();
   }



   /*******************************************************************************
    ** The cookie itself: SameSite=Lax, Secure per the rule, HttpOnly per setting.
    *******************************************************************************/
   @Test
   void sessionCookieAttributes()
   {
      QJavalinImplementation.setSessionCookieHttpOnly(true);
      Context context = request("http", "app.example.com", Map.of());
      QJavalinImplementation.setSessionCookie(context, QJavalinImplementation.SESSION_UUID_COOKIE_NAME, "abc");

      ArgumentCaptor<Cookie> captor = ArgumentCaptor.forClass(Cookie.class);
      verify(context).cookie(captor.capture());
      Cookie cookie = captor.getValue();
      assertThat(cookie.getName()).isEqualTo(QJavalinImplementation.SESSION_UUID_COOKIE_NAME);
      assertThat(cookie.getSecure()).isTrue();
      assertThat(cookie.isHttpOnly()).isTrue();
      assertThat(cookie.getSameSite()).isEqualTo(SameSite.LAX);
      assertThat(cookie.getPath()).isEqualTo("/");
   }



   /*******************************************************************************
    ** QApplicationJavalinServer: HttpOnly on (no Material Dashboard), Secure
    ** automatic, both configurable by code or system property; over plain HTTP
    ** to localhost the cookie is HttpOnly and SameSite=Lax but not Secure.
    *******************************************************************************/
   @Test
   void serverCookieConfiguration() throws QException
   {
      QApplicationJavalinServer configured = newServer();
      assertThat(configured.getSessionCookieHttpOnly()).isTrue();
      assertThat(configured.getSessionCookieSecure()).isNull();
      System.setProperty("qqq.javalin.sessionCookieSecure", "true");
      assertThat(configured.getSessionCookieSecure()).isTrue();
      System.setProperty("qqq.javalin.sessionCookieSecure", "auto");
      assertThat(configured.getSessionCookieSecure()).isNull();
      System.setProperty("qqq.javalin.sessionCookieSecure", "false");
      assertThat(configured.getSessionCookieSecure()).isFalse();
      assertThat(configured.withSessionCookieSecure(true).getSessionCookieSecure()).isTrue();
      System.clearProperty("qqq.javalin.sessionCookieSecure");

      server = newServer();
      server.start();
      assertThat(QJavalinImplementation.getSessionCookieHttpOnly()).isTrue();
      assertThat(QJavalinImplementation.getSessionCookieSecure()).isNull();

      HttpResponse<String> response = Unirest.post("http://localhost:" + server.getBoundPort() + "/qqq/v1/manageSession")
         .header("Content-Type", "application/json").body("{}").asString();
      List<String> setCookies = response.getHeaders().get("Set-Cookie");
      assertThat(setCookies).anySatisfy(value -> assertThat(value)
         .startsWith(QJavalinImplementation.SESSION_UUID_COOKIE_NAME + "=")
         .contains("HttpOnly")
         .containsIgnoringCase("SameSite=Lax")
         .doesNotContain("Secure"));

      HttpResponse<String> forwarded = Unirest.post("http://localhost:" + server.getBoundPort() + "/qqq/v1/manageSession")
         .header("Content-Type", "application/json").header("X-Forwarded-Proto", "https").body("{}").asString();
      assertThat(forwarded.getHeaders().get("Set-Cookie")).anySatisfy(value -> assertThat(value)
         .startsWith(QJavalinImplementation.SESSION_UUID_COOKIE_NAME + "=")
         .contains("Secure"));
   }



   /*******************************************************************************
    ** Unsafe CORS configurations fail at start; explicit origins pass.
    *******************************************************************************/
   @Test
   void corsValidation()
   {
      for(String unsafe : List.of("*", "null", "https://*.example.com", "https://app.example.com/path", "app.example.com", ""))
      {
         assertThatThrownBy(() -> new QJavalinCorsPolicy().withAllowedOrigins(List.of(unsafe)).withAllowCredentials(true).validate())
            .as(unsafe).isInstanceOf(IllegalStateException.class);
         assertThatThrownBy(() -> new QJavalinCorsPolicy().withAllowedOrigins(List.of(unsafe)).validate())
            .as(unsafe + " without credentials").isInstanceOf(IllegalStateException.class);
      }

      assertThatThrownBy(() -> new QJavalinCorsPolicy().withAllowedOrigins(List.of("http://app.example.com")).withAllowCredentials(true).validate())
         .isInstanceOf(IllegalStateException.class).hasMessageContaining("plain http");
      new QJavalinCorsPolicy().withAllowedOrigins(List.of("http://app.example.com")).validate();
      new QJavalinCorsPolicy().withAllowedOrigins(List.of("https://app.example.com", "http://localhost:5173", "http://127.0.0.1:3000", "http://[::1]:3000", "capacitor://localhost"))
         .withAllowCredentials(true).validate();
      new QJavalinCorsPolicy().validate();

      assertThatThrownBy(() -> newServer().withCorsPolicy(new QJavalinCorsPolicy().withAllowedOrigins(List.of("*")).withAllowCredentials(true)).start())
         .isInstanceOf(IllegalStateException.class).hasMessageContaining("*");

      assertThat(QJavalinCorsPolicy.DEFAULT_ALLOWED_HEADERS).contains(QJavalinCsrfGuard.CSRF_HEADER, QJavalinCsrfGuard.TERMINAL_APPROVE_HEADER);
   }



   /*******************************************************************************
    ** Post-logout redirects: only https (or loopback http) on the server's own
    ** origin, an allowed origin, or an exact configured URI.
    *******************************************************************************/
   @Test
   void postLogoutRedirectPolicy()
   {
      QJavalinPostLogoutRedirectPolicy.configure(List.of("https://app.example.com"),
         List.of("https://partner.example.com/signed-out", "https://other.example.com", " "));
      Context context = request("https", "api.example.com", Map.of());

      for(String allowed : List.of(
         "https://api.example.com/",
         "https://api.example.com/after/logout?x=1",
         "https://app.example.com",
         "https://app.example.com:443/home",
         "https://APP.example.com/home",
         "https://partner.example.com/signed-out",
         "https://other.example.com/any/path"))
      {
         assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(context, allowed)).as(allowed).isTrue();
      }

      for(String refused : List.of(
         "",
         " https://app.example.com/",
         "https://evil.example/",
         "https://app.example.com.evil.example/",
         "https://evil.example@app.example.com/",
         "https://app.example.com/#fragment",
         "http://app.example.com/",
         "http://api.example.com/",
         "javascript:alert(1)",
         "//evil.example/",
         "/relative",
         "https://partner.example.com/signed-out/extra",
         "https://partner.example.com/",
         "https://app.example.com/" + "a".repeat(QJavalinPostLogoutRedirectPolicy.MAX_LENGTH)))
      {
         assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(context, refused)).as(refused).isFalse();
      }
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(context, null)).isFalse();

      /////////////////////////////////////////////////
      // http only on loopback (local development)   //
      /////////////////////////////////////////////////
      Context local = request("http", "localhost:8000", Map.of());
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(local, "http://localhost:8000/")).isTrue();
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(local, "http://localhost:9999/")).isFalse();

      ////////////////////////////////////////////
      // reset: only the server's own origin    //
      ////////////////////////////////////////////
      QJavalinPostLogoutRedirectPolicy.reset();
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(context, "https://app.example.com/")).isFalse();
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(context, "https://api.example.com/")).isTrue();
   }



   /*******************************************************************************
    ** 401 for authentication failures and 403 for permission failures wherever
    ** they are in the cause chain, whatever status the caller suggested.
    *******************************************************************************/
   @Test
   void authenticationVsPermissionStatus()
   {
      Map<Exception, Integer> cases = Map.of(
         new QAuthenticationException("expired"), 401,
         new QException("wrapped", new QAuthenticationException("expired")), 401,
         new QRuntimeException(new QException(new QAuthenticationException("invalid token"))), 401,
         new QPermissionDeniedException("no"), 403,
         new QException("wrapped", new QPermissionDeniedException("no")), 403,
         new QRuntimeException(new QPermissionDeniedException("no")), 403,
         new QNotFoundException("missing"), 404,
         new QException("boom"), 500);

      cases.forEach((exception, status) ->
      {
         Context context = mock(Context.class);
         QJavalinUtils.handleException(null, context, exception);
         verify(context).status(status);
      });

      ////////////////////////////////////////////////////////////////////
      // an explicit caller status never turns 401/403 into another one //
      ////////////////////////////////////////////////////////////////////
      Context context = mock(Context.class);
      QJavalinUtils.handleException(HttpStatus.Code.BAD_REQUEST, context, new QException("wrapped", new QAuthenticationException("expired")));
      verify(context).status(401);
      verify(context).result(contains("expired"));

      assertThat(QJavalinUtils.authenticationOrPermissionStatus(new QException("x", new QPermissionDeniedException("no")))).isEqualTo(HttpStatus.Code.FORBIDDEN);
      assertThat(QJavalinUtils.authenticationOrPermissionStatus(new QException("x"))).isNull();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QApplicationJavalinServer newServer()
   {
      return (new QApplicationJavalinServer(QJavalinCsrfGuardTest.createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1())));
   }
}
