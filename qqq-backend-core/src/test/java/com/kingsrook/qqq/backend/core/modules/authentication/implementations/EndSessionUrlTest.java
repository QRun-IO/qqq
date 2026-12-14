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

package com.kingsrook.qqq.backend.core.modules.authentication.implementations;


import java.util.List;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.Auth0AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** The identity provider browser logout URL (getEndSessionUrl) for OAuth2 (OIDC
 ** RP-Initiated Logout) and Auth0 (/v2/logout): built without secrets, null
 ** when unsupported or discovery is unavailable, never throwing.
 *******************************************************************************/
class EndSessionUrlTest extends BaseTest
{
   private static final String CLIENT_SECRET = "synthetic-test-secret-never-in-urls";

   private WireMockServer wireMockServer;
   private String         issuer;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      OAuth2AuthenticationModule.clearOIDCProviderMetadataCache();
      wireMockServer = new WireMockServer(WireMockConfiguration.options().dynamicPort());
      wireMockServer.start();
      issuer = "http://localhost:" + wireMockServer.port();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      if(wireMockServer != null)
      {
         wireMockServer.stop();
      }
      OAuth2AuthenticationModule.clearOIDCProviderMetadataCache();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void stubDiscovery(String endSessionEndpoint)
   {
      JSONObject discovery = new JSONObject()
         .put("issuer", issuer)
         .put("jwks_uri", issuer + "/jwks")
         .put("authorization_endpoint", issuer + "/authorize")
         .put("token_endpoint", issuer + "/token")
         .put("response_types_supported", List.of("code"))
         .put("subject_types_supported", List.of("public"))
         .put("id_token_signing_alg_values_supported", List.of("RS256"));
      if(endSessionEndpoint != null)
      {
         discovery.put("end_session_endpoint", endSessionEndpoint);
      }
      wireMockServer.stubFor(get(urlEqualTo("/.well-known/openid-configuration"))
         .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(discovery.toString())));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private OAuth2AuthenticationMetaData oauth2(String name)
   {
      OAuth2AuthenticationMetaData auth = new OAuth2AuthenticationMetaData().withBaseUrl(issuer).withClientId("qqq web").withClientSecret(CLIENT_SECRET).withScopes("openid");
      auth.setName(name);
      return (auth);
   }



   /*******************************************************************************
    ** The discovered end_session_endpoint, with the client id and an encoded
    ** post-logout redirect; never the client secret.
    *******************************************************************************/
   @Test
   void testOAuth2WithEndSessionEndpoint()
   {
      stubDiscovery(issuer + "/end-session/");
      OAuth2AuthenticationMetaData auth = oauth2("withEndSession");

      String url = new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), auth, "https://app.example.com/after?x=1&y=2");
      assertEquals(issuer + "/end-session/?client_id=qqq+web&post_logout_redirect_uri=https%3A%2F%2Fapp.example.com%2Fafter%3Fx%3D1%26y%3D2", url);
      assertFalse(url.contains(CLIENT_SECRET));

      assertEquals(issuer + "/end-session/?client_id=qqq+web", new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), auth, null));
   }



   /*******************************************************************************
    ** An end_session_endpoint that already has a query string gets '&'.
    *******************************************************************************/
   @Test
   void testOAuth2EndSessionEndpointWithQuery()
   {
      stubDiscovery(issuer + "/logout?tenant=a");
      String url = new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), oauth2("withQuery"), null);
      assertEquals(issuer + "/logout?tenant=a&client_id=qqq+web", url);
   }



   /*******************************************************************************
    ** No end_session_endpoint in discovery, discovery unavailable, or not OAuth2
    ** metadata: null, never an exception.
    *******************************************************************************/
   @Test
   void testOAuth2Unavailable()
   {
      stubDiscovery(null);
      assertNull(new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), oauth2("noEndSession"), "https://app.example.com/"));

      OAuth2AuthenticationModule.clearOIDCProviderMetadataCache();
      wireMockServer.resetAll();
      assertNull(new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), oauth2("discoveryDown"), "https://app.example.com/"));

      wireMockServer.stop();
      assertNull(new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), oauth2("serverDown"), null));

      assertNull(new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), new QAuthenticationMetaData().withType(QAuthenticationType.MOCK), null));
      assertNull(new OAuth2AuthenticationModule().getEndSessionUrl(QContext.getQInstance(), new OAuth2AuthenticationMetaData(), null));
   }



   /*******************************************************************************
    ** Auth0: https://<domain>/v2/logout with client_id and returnTo, for a bare
    ** domain or a URL with or without a trailing slash; never the secret.
    *******************************************************************************/
   @Test
   void testAuth0()
   {
      Auth0AuthenticationModule module = new Auth0AuthenticationModule();
      for(String baseUrl : List.of("https://tenant.us.auth0.com/", "https://tenant.us.auth0.com", "tenant.us.auth0.com"))
      {
         Auth0AuthenticationMetaData auth = new Auth0AuthenticationMetaData().withBaseUrl(baseUrl).withClientId("abc123").withClientSecret(CLIENT_SECRET);
         assertEquals("https://tenant.us.auth0.com/v2/logout?client_id=abc123&returnTo=https%3A%2F%2Fapp.example.com%2F",
            module.getEndSessionUrl(QContext.getQInstance(), auth, "https://app.example.com/"));
         assertEquals("https://tenant.us.auth0.com/v2/logout?client_id=abc123", module.getEndSessionUrl(QContext.getQInstance(), auth, null));
      }

      assertNull(module.getEndSessionUrl(QContext.getQInstance(), new Auth0AuthenticationMetaData(), null));
      assertNull(module.getEndSessionUrl(QContext.getQInstance(), new QAuthenticationMetaData().withType(QAuthenticationType.MOCK), null));
   }



   /*******************************************************************************
    ** Other modules have no browser logout URL by default.
    *******************************************************************************/
   @Test
   void testDefaultIsNull()
   {
      assertNull(new MockAuthenticationModule().getEndSessionUrl(QContext.getQInstance(), new QAuthenticationMetaData().withType(QAuthenticationType.MOCK), "https://app.example.com/"));
   }
}
