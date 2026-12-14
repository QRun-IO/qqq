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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.MockAuthenticationModule;
import com.kingsrook.qqq.middleware.javalin.QJavalinImplementation;
import com.kingsrook.qqq.middleware.javalin.QJavalinPostLogoutRedirectPolicy;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for LogoutSpecV1: two-tier logout (status, endSessionUrl), the
 ** post-logout redirect allowlist, and failure propagation.
 *******************************************************************************/
class LogoutSpecV1Test extends SpecTestBase
{
   private static final String COOKIES = QJavalinImplementation.SESSION_UUID_COOKIE_NAME + "=abc; " + QJavalinImplementation.SESSION_ID_COOKIE_NAME + "=abc";



   /*******************************************************************************
    ** A mock-like module whose logout and end-session URL the tests control.
    *******************************************************************************/
   public static class EndSessionTestModule extends MockAuthenticationModule
   {
      static final AtomicInteger LOGOUT_CALLS   = new AtomicInteger();
      static volatile boolean    failLogout     = false;
      static volatile boolean    failEndSession = false;
      static volatile String     endSessionBase = null;



      /*******************************************************************************
       **
       *******************************************************************************/
      static void reset()
      {
         LOGOUT_CALLS.set(0);
         failLogout = false;
         failEndSession = false;
         endSessionBase = null;
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void logout(QInstance qInstance, String sessionUUID)
      {
         LOGOUT_CALLS.incrementAndGet();
         if(failLogout)
         {
            throw (new IllegalStateException("session store unavailable"));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public String getEndSessionUrl(QInstance qInstance, QAuthenticationMetaData authenticationMetaData, String postLogoutRedirectUri)
      {
         if(failEndSession)
         {
            throw (new IllegalStateException("discovery unavailable"));
         }
         if(endSessionBase == null)
         {
            return (null);
         }
         return (endSessionBase + (postLogoutRedirectUri == null ? "" : "&post_logout_redirect_uri=" + URLEncoder.encode(postLogoutRedirectUri, StandardCharsets.UTF_8)));
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new LogoutSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The test instance, with the controllable module as instance default.
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withName("endSessionTest")
         .withType(QAuthenticationType.CUSTOM)
         .withModuleCodeReference(new QCodeReference(EndSessionTestModule.class)));
      return (qInstance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   @AfterEach
   void resetModule()
   {
      EndSessionTestModule.reset();
      QJavalinPostLogoutRedirectPolicy.reset();
   }



   /*******************************************************************************
    ** POST /logout with both session cookies and an optional query string.
    *******************************************************************************/
   private HttpResponse<String> logout(String query)
   {
      return (Unirest.post(getBaseUrlAndPath() + "/logout" + (query == null ? "" : "?" + query)).header("Cookie", COOKIES).asString());
   }



   /*******************************************************************************
    ** Whether the response expires the session cookies.
    *******************************************************************************/
   private static boolean expiresSessionCookie(HttpResponse<String> response)
   {
      List<String> setCookies = response.getHeaders().get("Set-Cookie");
      return (setCookies.stream().anyMatch(cookie -> cookie.startsWith(QJavalinImplementation.SESSION_UUID_COOKIE_NAME + "=;")));
   }



   /*******************************************************************************
    ** Logout expires every session cookie the server issues, so a stale sessionId
    ** cannot shadow the next sign-in's sessionUUID.
    *******************************************************************************/
   @Test
   void testLogoutExpiresSessionCookies()
   {
      HttpResponse<String> response = logout(null);

      assertEquals(200, response.getStatus());
      List<String> setCookies = response.getHeaders().get("Set-Cookie");
      for(String name : List.of(QJavalinImplementation.SESSION_UUID_COOKIE_NAME, QJavalinImplementation.SESSION_ID_COOKIE_NAME))
      {
         assertTrue(setCookies.stream().anyMatch(cookie -> cookie.startsWith(name + "=;") && (cookie.contains("Max-Age=0") || cookie.contains("Expires=Thu, 01 Jan 1970"))),
            () -> "expected " + name + " to be expired, got " + setCookies);
      }
   }



   /*******************************************************************************
    ** App sign-out: status LOGGED_OUT after invalidation; no endSessionUrl when
    ** the provider has none (null properties are omitted).
    *******************************************************************************/
   @Test
   void testLoggedOutStatusWithoutEndSessionUrl()
   {
      HttpResponse<String> response = logout(null);
      assertEquals(200, response.getStatus());
      assertEquals("{\"status\":\"LOGGED_OUT\"}", response.getBody());
      assertEquals(1, EndSessionTestModule.LOGOUT_CALLS.get());
   }



   /*******************************************************************************
    ** Company / switch-user sign-out: the provider's endSessionUrl, with an
    ** allowed redirect (query parameter or body) passed through to it.
    *******************************************************************************/
   @Test
   void testEndSessionUrlAndAllowedRedirects()
   {
      EndSessionTestModule.endSessionBase = "https://idp.example.com/logout?client_id=qqq";

      JSONObject plain = new JSONObject(logout(null).getBody());
      assertEquals("LOGGED_OUT", plain.getString("status"));
      assertEquals("https://idp.example.com/logout?client_id=qqq", plain.getString("endSessionUrl"));

      /////////////////////////////////////////////////////
      // the server's own origin is allowed by default   //
      /////////////////////////////////////////////////////
      String ownRedirect = "http://localhost:" + PORT + "/signed-out";
      HttpResponse<String> own = logout("postLogoutRedirectUri=" + URLEncoder.encode(ownRedirect, StandardCharsets.UTF_8));
      assertEquals(200, own.getStatus());
      assertEquals("https://idp.example.com/logout?client_id=qqq&post_logout_redirect_uri=" + URLEncoder.encode(ownRedirect, StandardCharsets.UTF_8),
         new JSONObject(own.getBody()).getString("endSessionUrl"));
      assertTrue(expiresSessionCookie(own));

      ///////////////////////////////////////////////////////////
      // a configured origin, given as a JSON body property    //
      ///////////////////////////////////////////////////////////
      QJavalinPostLogoutRedirectPolicy.configure(List.of("https://app.example.com"), null);
      HttpResponse<String> body = Unirest.post(getBaseUrlAndPath() + "/logout").header("Cookie", COOKIES)
         .header("Content-Type", "application/json").body("{\"postLogoutRedirectUri\":\"https://app.example.com/bye\"}").asString();
      assertEquals(200, body.getStatus());
      assertTrue(new JSONObject(body.getBody()).getString("endSessionUrl").endsWith(URLEncoder.encode("https://app.example.com/bye", StandardCharsets.UTF_8)));
   }



   /*******************************************************************************
    ** An end-session URL that cannot be determined never fails the logout.
    *******************************************************************************/
   @Test
   void testEndSessionFailureNeverFailsLogout()
   {
      EndSessionTestModule.failEndSession = true;
      HttpResponse<String> response = logout(null);
      assertEquals(200, response.getStatus());
      assertEquals("{\"status\":\"LOGGED_OUT\"}", response.getBody());
   }



   /*******************************************************************************
    ** Open redirects are refused with 400 before anything happens: no session
    ** invalidation, no cookie expiry.
    *******************************************************************************/
   @Test
   void testOpenRedirectRejected()
   {
      EndSessionTestModule.endSessionBase = "https://idp.example.com/logout?client_id=qqq";
      for(String evil : List.of("https://evil.example/", "http://evil.example/", "//evil.example", "javascript:alert(1)",
         "https://localhost:" + PORT + ".evil.example/", "http://localhost:" + PORT + "/#x", "http://user@localhost:" + PORT + "/"))
      {
         HttpResponse<String> response = logout("postLogoutRedirectUri=" + URLEncoder.encode(evil, StandardCharsets.UTF_8));
         assertEquals(400, response.getStatus(), evil);
         JSONObject body = new JSONObject(response.getBody());
         assertEquals("BAD_REQUEST", body.getString("code"));
         assertEquals(LogoutSpecV1.POST_LOGOUT_REDIRECT_URI, body.getJSONArray("fieldErrors").getJSONObject(0).getString("field"));
         assertFalse(response.getBody().contains("idp.example.com"), evil);
         assertFalse(expiresSessionCookie(response), evil);
      }

      HttpResponse<String> body = Unirest.post(getBaseUrlAndPath() + "/logout").header("Cookie", COOKIES)
         .header("Content-Type", "application/json").body("{\"postLogoutRedirectUri\":\"https://evil.example/\"}").asString();
      assertEquals(400, body.getStatus());
      assertEquals(0, EndSessionTestModule.LOGOUT_CALLS.get());
   }



   /*******************************************************************************
    ** A failed server session invalidation is a 5xx, never a 200 with status.
    *******************************************************************************/
   @Test
   void testInvalidationFailurePropagates()
   {
      EndSessionTestModule.failLogout = true;
      EndSessionTestModule.endSessionBase = "https://idp.example.com/logout?client_id=qqq";

      HttpResponse<String> response = logout(null);
      assertEquals(500, response.getStatus());
      assertFalse(response.getBody().contains("LOGGED_OUT"));
      assertFalse(response.getBody().contains("endSessionUrl"));
      assertTrue(expiresSessionCookie(response), "the browser's cookies are still cleared");
   }
}
