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

package com.kingsrook.qqq.api.javalin;


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.api.BaseTest;
import com.kingsrook.qqq.api.actions.ApiImplementation;
import com.kingsrook.qqq.api.model.APIVersion;
import com.kingsrook.qqq.api.model.metadata.ApiHttpPolicy;
import com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaData;
import com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaDataContainer;
import com.kingsrook.qqq.api.model.metadata.processes.ApiProcessMetaData;
import com.kingsrook.qqq.api.model.metadata.processes.ApiProcessMetaDataContainer;
import com.kingsrook.qqq.api.model.metadata.processes.ApiProcessObjectOutput;
import com.kingsrook.qqq.api.model.metadata.tables.ApiTableMetaData;
import com.kingsrook.qqq.api.model.metadata.tables.ApiTableMetaDataContainer;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.AbstractQQQApplication;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import com.kingsrook.qqq.middleware.javalin.QApplicationJavalinServer;
import com.kingsrook.qqq.openapi.model.HttpMethod;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.eclipse.jetty.server.ForwardedRequestCustomizer;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Integration tests verifying {@link ApiHttpPolicy} credentialed CORS,
 ** configurable CORS headers, normalized origin matching, and
 ** {@link QSession#CLIENT_IP_KEY} propagation on both anonymous
 ** ({@code /public-api/v2}) and authenticated ({@code /api/v2}) APIs.
 *******************************************************************************/
class QJavalinApiCredentialedCorsAndClientIpTest extends BaseTest
{
   private static final String ALLOWED_WEB       = "https://www.makers4.com";
   private static final String ALLOWED_CAPACITOR = "capacitor://localhost";
   private static final String EVIL_ORIGIN       = "https://evil.example";

   private static final List<String> CUSTOM_ALLOWED_HEADERS = List.of(
      "Authorization", "Content-Type", "Accept", "If-None-Match", "X-Requested-With", "X-API-Key", "X-Cart-Token");
   private static final List<String> CUSTOM_EXPOSED_HEADERS = List.of(
      "ETag", "Location", "Link", "Retry-After", "X-Cart-Token", "Content-Disposition");

   private QApplicationJavalinServer server;



   /*******************************************************************************
    ** Simple bearer-token authentication module for privateApi tests.
    *******************************************************************************/
   public static class BearerAuthModule implements QAuthenticationModuleInterface
   {
      /*******************************************************************************
       ** Require "Bearer valid-token".
       *******************************************************************************/
      @Override
      public QSession createSession(QInstance qInstance, Map<String, String> context) throws QAuthenticationException
      {
         String token = context.get("accessToken");
         if(!"valid-token".equals(token))
         {
            throw (new QAuthenticationException("invalid token"));
         }
         return (new QSession().withUser(new QUser().withIdReference("maker-1")));
      }



      /*******************************************************************************
       ** Any created session is valid.
       *******************************************************************************/
      @Override
      public boolean isSessionValid(QInstance instance, QSession session)
      {
         return (session != null && session.getUser() != null);
      }
   }



   /*******************************************************************************
    ** Backend step returning QSession's clientIp and user id.
    *******************************************************************************/
   public static class SessionClientIpStep implements BackendStep
   {
      /*******************************************************************************
       ** Echo clientIp and userId from QContext's QSession.
       *******************************************************************************/
      @Override
      public void run(RunBackendStepInput input, RunBackendStepOutput output)
      {
         QSession session = QContext.getQSession();
         output.addValue("clientIp", session == null ? null : session.getValue(QSession.CLIENT_IP_KEY));
         output.addValue("userId", session == null || session.getUser() == null ? null : session.getUser().getIdReference());
      }
   }



   /*******************************************************************************
    ** Reset HTTP client and API caches before each test.
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
      ApiImplementation.clearCaches();
   }



   /*******************************************************************************
    ** Stop server and reset client after each test.
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      if(server != null)
      {
         server.stop();
         server = null;
      }
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
      ApiImplementation.clearCaches();
   }



   /*******************************************************************************
    ** ApiHttpPolicy with corsAllowCredentials=true emits exact ACAO + ACAC: true
    ** + custom allowed/exposed headers + Vary: Origin for allowlisted origins on
    ** GET and OPTIONS (204), and emits neither ACAO nor ACAC for unknown or
    ** missing origins.
    *******************************************************************************/
   @Test
   void credentialedCorsAllowsOnlyAllowlistedOriginsOnPublicAndPrivateApis() throws QException
   {
      startServer(false);
      String baseUrl     = "http://localhost:" + server.getBoundPort();
      String publicUrl   = baseUrl + "/public-api/v2/person/query";
      String privateUrl  = baseUrl + "/api/v2/person/query";

      //////////////////////////////////////////////////////////////////
      // Allowlisted web origin (including uppercase scheme/host) GET //
      //////////////////////////////////////////////////////////////////
      HttpResponse<String> webGet = Unirest.get(publicUrl).header("Origin", ALLOWED_WEB).asString();
      assertThat(webGet.getStatus()).isEqualTo(200);
      assertThat(webGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_WEB);
      assertThat(webGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");
      assertThat(webGet.getHeaders().getFirst("Access-Control-Allow-Headers")).isEqualTo(String.join(", ", CUSTOM_ALLOWED_HEADERS));
      assertThat(webGet.getHeaders().getFirst("Access-Control-Expose-Headers")).isEqualTo(String.join(", ", CUSTOM_EXPOSED_HEADERS));
      assertThat(webGet.getHeaders().getFirst("Access-Control-Max-Age")).isEqualTo("3600");
      assertThat(webGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> upperGet = Unirest.get(publicUrl).header("Origin", "HTTPS://WWW.MAKERS4.COM").asString();
      assertThat(upperGet.getStatus()).isEqualTo(200);
      assertThat(upperGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo("HTTPS://WWW.MAKERS4.COM");
      assertThat(upperGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");

      /////////////////////////////////////////////////////
      // Allowlisted Capacitor origin OPTIONS preflight  //
      /////////////////////////////////////////////////////
      HttpResponse<String> capOptions = Unirest.request("OPTIONS", privateUrl)
         .header("Origin", ALLOWED_CAPACITOR)
         .header("Access-Control-Request-Method", "POST")
         .asString();
      assertThat(capOptions.getStatus()).isEqualTo(204);
      assertThat(capOptions.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_CAPACITOR);
      assertThat(capOptions.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");
      assertThat(capOptions.getHeaders().getFirst("Access-Control-Allow-Methods")).contains("POST", "PATCH", "DELETE");
      assertThat(capOptions.getHeaders().getFirst("Access-Control-Allow-Headers")).contains("X-Cart-Token");
      assertThat(capOptions.getHeaders().getFirst("Access-Control-Expose-Headers")).contains("Content-Disposition");
      assertThat(capOptions.getHeaders().getFirst("Vary")).contains("Origin");

      ////////////////////////////////////////////////////////////////////
      // Evil origin gets NEITHER ACAO NOR ACAC on GET and OPTIONS 204 //
      ////////////////////////////////////////////////////////////////////
      HttpResponse<String> evilGet = Unirest.get(publicUrl).header("Origin", EVIL_ORIGIN).asString();
      assertThat(evilGet.getStatus()).isEqualTo(200);
      assertThat(evilGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(evilGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
      assertThat(evilGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> evilOptions = Unirest.request("OPTIONS", privateUrl).header("Origin", EVIL_ORIGIN).asString();
      assertThat(evilOptions.getStatus()).isEqualTo(204);
      assertThat(evilOptions.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(evilOptions.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
      assertThat(evilOptions.getHeaders().getFirst("Vary")).contains("Origin");

      ////////////////////////////////////////////////////////////////////
      // Missing Origin gets NEITHER ACAO (never '*') NOR ACAC          //
      ////////////////////////////////////////////////////////////////////
      HttpResponse<String> missingOriginGet = Unirest.get(publicUrl).asString();
      assertThat(missingOriginGet.getStatus()).isEqualTo(200);
      assertThat(missingOriginGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(missingOriginGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
      assertThat(missingOriginGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> missingOriginOptions = Unirest.request("OPTIONS", privateUrl).asString();
      assertThat(missingOriginOptions.getStatus()).isEqualTo(204);
      assertThat(missingOriginOptions.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(missingOriginOptions.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
   }



   /*******************************************************************************
    ** QSession.CLIENT_IP_KEY is populated on both anonymous /public-api/v2 and
    ** authenticated /api/v2 requests, and ignores spoofed X-Forwarded-For unless
    ** Jetty's ForwardedRequestCustomizer is configured.
    *******************************************************************************/
   @Test
   void clientIpPopulatedOnPublicAndPrivateApiSessionsWithoutProxySpoofing() throws QException
   {
      startServer(false);
      String baseUrl = "http://localhost:" + server.getBoundPort();

      HttpResponse<String> publicResp = Unirest.post(baseUrl + "/public-api/v2/sessionClientIp")
         .header("Content-Type", "application/json")
         .header("X-Forwarded-For", "203.0.113.77")
         .body("{}")
         .asString();
      assertThat(publicResp.getStatus()).isEqualTo(200);
      JSONObject publicJson = new JSONObject(publicResp.getBody());
      assertThat(publicJson.getString("userId")).isEqualTo("anonymous");
      assertThat(publicJson.getString("clientIp")).isNotBlank().isNotEqualTo("203.0.113.77");

      HttpResponse<String> privateResp = Unirest.post(baseUrl + "/api/v2/sessionClientIp")
         .header("Content-Type", "application/json")
         .header("Authorization", "Bearer valid-token")
         .header("X-Forwarded-For", "203.0.113.77")
         .body("{}")
         .asString();
      assertThat(privateResp.getStatus()).isEqualTo(200);
      JSONObject privateJson = new JSONObject(privateResp.getBody());
      assertThat(privateJson.getString("userId")).isEqualTo("maker-1");
      assertThat(privateJson.getString("clientIp")).isNotBlank().isNotEqualTo("203.0.113.77");
   }



   /*******************************************************************************
    ** QSession.CLIENT_IP_KEY reflects X-Forwarded-For on /public-api/v2 and
    ** /api/v2 when Jetty's ForwardedRequestCustomizer is installed.
    *******************************************************************************/
   @Test
   void clientIpRespectsForwardedRequestCustomizerOnApiSessions() throws QException
   {
      startServer(true);
      String baseUrl = "http://localhost:" + server.getBoundPort();

      HttpResponse<String> publicResp = Unirest.post(baseUrl + "/public-api/v2/sessionClientIp")
         .header("Content-Type", "application/json")
         .header("X-Forwarded-For", "198.51.100.88")
         .body("{}")
         .asString();
      assertThat(publicResp.getStatus()).isEqualTo(200);
      assertThat(new JSONObject(publicResp.getBody()).getString("clientIp")).isEqualTo("198.51.100.88");

      HttpResponse<String> privateResp = Unirest.post(baseUrl + "/api/v2/sessionClientIp")
         .header("Content-Type", "application/json")
         .header("Authorization", "Bearer valid-token")
         .header("X-Forwarded-For", "198.51.100.99")
         .body("{}")
         .asString();
      assertThat(privateResp.getStatus()).isEqualTo(200);
      assertThat(new JSONObject(privateResp.getBody()).getString("clientIp")).isEqualTo("198.51.100.99");
   }



   /*******************************************************************************
    ** Start a QApplicationJavalinServer with dual public/private APIs.
    *******************************************************************************/
   private void startServer(boolean enableForwardedCustomizer) throws QException
   {
      server = new QApplicationJavalinServer(new AbstractQQQApplication()
      {
         @Override
         public QInstance defineQInstance()
         {
            QInstance instance = new QInstance();
            instance.addBackend(new QBackendMetaData()
               .withName("memory")
               .withBackendType(MemoryBackendModule.class));
            instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
               .withName("defaultAnon")
               .withType(QAuthenticationType.FULLY_ANONYMOUS));

            QTableMetaData personTable = new QTableMetaData()
               .withName("person")
               .withBackendName("memory")
               .withField(new QFieldMetaData("id", QFieldType.INTEGER))
               .withPrimaryKeyField("id");
            instance.addTable(personTable);

            APIVersion v2 = new APIVersion("v2");

            ApiHttpPolicy publicPolicy = new ApiHttpPolicy()
               .withCorsAllowedOrigins(List.of(ALLOWED_WEB, ALLOWED_CAPACITOR))
               .withCorsAllowCredentials(true)
               .withCorsAllowedHeaders(CUSTOM_ALLOWED_HEADERS)
               .withCorsExposedHeaders(CUSTOM_EXPOSED_HEADERS);

            ApiHttpPolicy privatePolicy = new ApiHttpPolicy()
               .withPublicReadMaxAgeSeconds(null)
               .withCorsAllowedOrigins(List.of(ALLOWED_WEB, ALLOWED_CAPACITOR))
               .withCorsAllowCredentials(true)
               .withCorsAllowedHeaders(CUSTOM_ALLOWED_HEADERS)
               .withCorsExposedHeaders(CUSTOM_EXPOSED_HEADERS);

            ApiInstanceMetaData publicApi = new ApiInstanceMetaData()
               .withName("publicApi")
               .withLabel("Public API")
               .withDescription("Public test API")
               .withContactEmail("api@example.com")
               .withPath("/public-api/")
               .withCurrentVersion(v2)
               .withSupportedVersions(List.of(v2))
               .withHttpPolicy(publicPolicy);

            ApiInstanceMetaData privateApi = new ApiInstanceMetaData()
               .withName("privateApi")
               .withLabel("Private API")
               .withDescription("Private test API")
               .withContactEmail("api@example.com")
               .withPath("/api/")
               .withCurrentVersion(v2)
               .withSupportedVersions(List.of(v2))
               .withHttpPolicy(privatePolicy);

            instance.withSupplementalMetaData(new ApiInstanceMetaDataContainer()
               .withApiInstanceMetaData(publicApi)
               .withApiInstanceMetaData(privateApi));

            ApiTableMetaDataContainer.ofOrWithNew(personTable)
               .withApiTableMetaData("publicApi", new ApiTableMetaData().withInitialVersion("v2"))
               .withApiTableMetaData("privateApi", new ApiTableMetaData().withInitialVersion("v2"));

            instance.registerAuthenticationProvider(
               AuthScope.api(publicApi),
               new QAuthenticationMetaData()
                  .withName("publicAnon")
                  .withType(QAuthenticationType.FULLY_ANONYMOUS));

            instance.registerAuthenticationProvider(
               AuthScope.api(privateApi),
               new QAuthenticationMetaData()
                  .withName("privateBearer")
                  .withType(QAuthenticationType.CUSTOM)
                  .withModuleCodeReference(new QCodeReference(BearerAuthModule.class)));

            ApiProcessMetaData processApiMetaData = new ApiProcessMetaData()
               .withInitialVersion("v2")
               .withMethod(HttpMethod.POST)
               .withAsyncMode(ApiProcessMetaData.AsyncMode.NEVER)
               .withOutput(new ApiProcessObjectOutput().withOutputFields(List.of(
                  new QFieldMetaData("clientIp", QFieldType.STRING),
                  new QFieldMetaData("userId", QFieldType.STRING))));

            instance.addProcess(new QProcessMetaData()
               .withName("sessionClientIp")
               .withStep(new QBackendStepMetaData().withName("run").withCode(new QCodeReference(SessionClientIpStep.class)))
               .withSupplementalMetaData(new ApiProcessMetaDataContainer()
                  .withApiProcessMetaData("publicApi", processApiMetaData)
                  .withApiProcessMetaData("privateApi", processApiMetaData)));

            return (instance);
         }
      })
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false);

      if(enableForwardedCustomizer)
      {
         server.withJavalinConfigCustomizer(config -> config.jetty.modifyHttpConfiguration(http -> http.addCustomizer(new ForwardedRequestCustomizer())));
      }
      server.start();
   }
}
