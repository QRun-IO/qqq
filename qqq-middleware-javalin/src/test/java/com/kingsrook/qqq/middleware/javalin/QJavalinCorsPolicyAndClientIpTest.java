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

package com.kingsrook.qqq.middleware.javalin;


import java.util.List;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.context.QContext;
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
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import com.kingsrook.qqq.middleware.javalin.executors.ExecutorSessionUtils;
import com.kingsrook.qqq.middleware.javalin.specs.v1.MiddlewareVersionV1;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.eclipse.jetty.server.ForwardedRequestCustomizer;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit and integration tests for {@link QJavalinCorsPolicy} on
 ** {@link QApplicationJavalinServer} and server-derived {@link QSession#CLIENT_IP_KEY}
 ** population.
 *******************************************************************************/
class QJavalinCorsPolicyAndClientIpTest
{
   private static final String ALLOWED_WEB       = "https://www.makers4.com";
   private static final String ALLOWED_CAPACITOR = "capacitor://localhost";
   private static final String EVIL_ORIGIN       = "https://evil.example";

   private QApplicationJavalinServer server;



   /*******************************************************************************
    ** Backend step returning QSession's server-derived clientIp.
    *******************************************************************************/
   public static class EchoClientIpStep implements BackendStep
   {
      /*******************************************************************************
       ** Copy session clientIp into output.
       *******************************************************************************/
      @Override
      public void run(RunBackendStepInput input, RunBackendStepOutput output)
      {
         QSession session = QContext.getQSession();
         output.addValue("clientIp", session == null ? null : session.getValue(QSession.CLIENT_IP_KEY));
      }
   }



   /*******************************************************************************
    ** Reset HTTP client before each test.
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    ** Stop server and reset HTTP client after each test.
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
   }



   /*******************************************************************************
    ** Origin normalization handles case, ports, custom schemes, and rejects
    ** invalid origins containing paths, queries, fragments, userinfo, or CRLF.
    *******************************************************************************/
   @Test
   void originNormalizationAndMatching()
   {
      assertThat(QJavalinCorsPolicy.normalizeOrigin("HTTPS://WWW.MAKERS4.COM")).isEqualTo("https://www.makers4.com");
      assertThat(QJavalinCorsPolicy.normalizeOrigin("  capacitor://LocalHost  ")).isEqualTo("capacitor://localhost");
      assertThat(QJavalinCorsPolicy.normalizeOrigin("http://localhost:5173")).isEqualTo("http://localhost:5173");
      assertThat(QJavalinCorsPolicy.normalizeOrigin("http://[::1]:5173")).isEqualTo("http://[::1]:5173");

      assertThat(QJavalinCorsPolicy.normalizeOrigin(null)).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("   ")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("null")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("https://www.makers4.com/path")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("https://www.makers4.com?q=1")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("https://www.makers4.com#frag")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("https://user@www.makers4.com")).isNull();
      assertThat(QJavalinCorsPolicy.normalizeOrigin("https://www.makers4.com\r\nX-Evil: 1")).isNull();

      QJavalinCorsPolicy policy = new QJavalinCorsPolicy()
         .withAllowedOrigins(List.of(ALLOWED_WEB, ALLOWED_CAPACITOR));
      assertThat(policy.isAllowedOrigin("HTTPS://WWW.MAKERS4.COM")).isTrue();
      assertThat(policy.isAllowedOrigin(ALLOWED_CAPACITOR)).isTrue();
      assertThat(policy.isAllowedOrigin(EVIL_ORIGIN)).isFalse();
      assertThat(policy.isAllowedOrigin(null)).isFalse();
      assertThat(policy.getAllowCredentials()).isFalse();
      assertThat(policy.getMaxAgeSeconds()).isEqualTo(QJavalinCorsPolicy.DEFAULT_MAX_AGE_SECONDS);
   }



   /*******************************************************************************
    ** QApplicationJavalinServer with QJavalinCorsPolicy enforces strict allowlist
    ** credentialed CORS on /qqq/v1/* and answers OPTIONS preflights with 204.
    *******************************************************************************/
   @Test
   void serverCorsPolicyEnforcesAllowlistOnUiApi() throws QException
   {
      QJavalinCorsPolicy corsPolicy = new QJavalinCorsPolicy()
         .withAllowedOrigins(List.of(ALLOWED_WEB, ALLOWED_CAPACITOR))
         .withAllowCredentials(true)
         .withAllowedHeaders(List.of("Authorization", "Content-Type", "X-Cart-Token"))
         .withExposedHeaders(List.of("ETag", "X-Cart-Token", "Content-Disposition"))
         .withMaxAgeSeconds(1800)
         .withPathPatterns(List.of("/custom-ping"));

      server = new QApplicationJavalinServer(createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1()))
         .withCorsPolicy(corsPolicy)
         .withJavalinConfigCustomizer(config -> config.routes.get("/custom-ping", ctx -> ctx.result("pong")));
      server.start();

      assertThat(server.getCorsPolicy()).isSameAs(corsPolicy);
      String versionUrl = "http://localhost:" + server.getBoundPort() + "/qqq/v1/version";

      HttpResponse<String> allowedGet = Unirest.get(versionUrl).header("Origin", ALLOWED_WEB).asString();
      assertThat(allowedGet.getStatus()).isEqualTo(200);
      assertThat(allowedGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_WEB);
      assertThat(allowedGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");
      assertThat(allowedGet.getHeaders().getFirst("Access-Control-Allow-Headers")).isEqualTo("Authorization, Content-Type, X-Cart-Token");
      assertThat(allowedGet.getHeaders().getFirst("Access-Control-Expose-Headers")).isEqualTo("ETag, X-Cart-Token, Content-Disposition");
      assertThat(allowedGet.getHeaders().getFirst("Access-Control-Max-Age")).isEqualTo("1800");
      assertThat(allowedGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> capacitorOptions = Unirest.request("OPTIONS", versionUrl)
         .header("Origin", ALLOWED_CAPACITOR)
         .header("Access-Control-Request-Method", "POST")
         .asString();
      assertThat(capacitorOptions.getStatus()).isEqualTo(204);
      assertThat(capacitorOptions.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_CAPACITOR);
      assertThat(capacitorOptions.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");
      assertThat(capacitorOptions.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> evilGet = Unirest.get(versionUrl).header("Origin", EVIL_ORIGIN).asString();
      assertThat(evilGet.getStatus()).isEqualTo(200);
      assertThat(evilGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(evilGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
      assertThat(evilGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> evilOptions = Unirest.request("OPTIONS", versionUrl).header("Origin", EVIL_ORIGIN).asString();
      assertThat(evilOptions.getStatus()).isEqualTo(204);
      assertThat(evilOptions.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(evilOptions.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();

      HttpResponse<String> noOriginGet = Unirest.get(versionUrl).asString();
      assertThat(noOriginGet.getStatus()).isEqualTo(200);
      assertThat(noOriginGet.getHeaders().getFirst("Access-Control-Allow-Origin")).isEmpty();
      assertThat(noOriginGet.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEmpty();
      assertThat(noOriginGet.getHeaders().getFirst("Vary")).contains("Origin");

      HttpResponse<String> customPing = Unirest.get("http://localhost:" + server.getBoundPort() + "/custom-ping")
         .header("Origin", ALLOWED_WEB)
         .asString();
      assertThat(customPing.getStatus()).isEqualTo(200);
      assertThat(customPing.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_WEB);
      assertThat(customPing.getHeaders().getFirst("Access-Control-Allow-Credentials")).isEqualTo("true");
   }



   /*******************************************************************************
    ** Auth Review A-22: the default allowed headers include Last-Event-ID (SSE
    ** resume) and X-QQQ-Association-Format, so an allowlisted client's
    ** preflight for them is answered with those headers allowed.
    *******************************************************************************/
   @Test
   void defaultAllowedHeadersIncludeLastEventIdAndAssociationFormat() throws QException
   {
      assertThat(QJavalinCorsPolicy.DEFAULT_ALLOWED_HEADERS).contains("Last-Event-ID", "X-QQQ-Association-Format");

      server = new QApplicationJavalinServer(createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1()))
         .withCorsPolicy(new QJavalinCorsPolicy().withAllowedOrigins(List.of(ALLOWED_WEB)).withAllowCredentials(true));
      server.start();
      String versionUrl = "http://localhost:" + server.getBoundPort() + "/qqq/v1/version";

      HttpResponse<String> preflight = Unirest.request("OPTIONS", versionUrl)
         .header("Origin", ALLOWED_WEB)
         .header("Access-Control-Request-Method", "GET")
         .header("Access-Control-Request-Headers", "last-event-id, x-qqq-association-format")
         .asString();
      assertThat(preflight.getStatus()).isEqualTo(204);
      assertThat(preflight.getHeaders().getFirst("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_WEB);
      assertThat(preflight.getHeaders().getFirst("Access-Control-Allow-Headers")).contains("Last-Event-ID").contains("X-QQQ-Association-Format");
   }



   /*******************************************************************************
    ** QSession.CLIENT_IP_KEY ignores spoofed X-Forwarded-For when Jetty's
    ** ForwardedRequestCustomizer is not configured.
    *******************************************************************************/
   @Test
   void clientIpIgnoresSpoofedForwardedHeaderWithoutProxyCustomizer() throws QException
   {
      server = new QApplicationJavalinServer(createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1()));
      server.start();

      String processUrl = "http://localhost:" + server.getBoundPort() + "/qqq/v1/processes/echoClientIp/init";
      HttpResponse<String> response = Unirest.post(processUrl)
         .header("Content-Type", "application/json")
         .header("X-Forwarded-For", "203.0.113.99")
         .body("{}")
         .asString();

      assertThat(response.getStatus()).isEqualTo(200);
      JSONObject body = new JSONObject(response.getBody());
      String clientIp = body.getJSONObject("values").getString("clientIp");
      assertThat(clientIp).isNotBlank();
      assertThat(clientIp).isNotEqualTo("203.0.113.99");
   }



   /*******************************************************************************
    ** QSession.CLIENT_IP_KEY reflects Jetty's ForwardedRequestCustomizer when
    ** configured for a trusted reverse proxy.
    *******************************************************************************/
   @Test
   void clientIpRespectsJettyForwardedRequestCustomizerWhenConfigured() throws QException
   {
      server = new QApplicationJavalinServer(createTestApplication())
         .withPort(0)
         .withServeFrontendNext(false)
         .withServeFrontendMaterialDashboard(false)
         .withMiddlewareVersionList(List.of(new MiddlewareVersionV1()))
         .withJavalinConfigCustomizer(config -> config.jetty.modifyHttpConfiguration(http -> http.addCustomizer(new ForwardedRequestCustomizer())));
      server.start();

      String processUrl = "http://localhost:" + server.getBoundPort() + "/qqq/v1/processes/echoClientIp/init";
      HttpResponse<String> response = Unirest.post(processUrl)
         .header("Content-Type", "application/json")
         .header("X-Forwarded-For", "198.51.100.42")
         .body("{}")
         .asString();

      assertThat(response.getStatus()).isEqualTo(200);
      JSONObject body = new JSONObject(response.getBody());
      assertThat(body.getJSONObject("values").getString("clientIp")).isEqualTo("198.51.100.42");
   }



   /*******************************************************************************
    ** Null-safe helper behavior for ExecutorSessionUtils.setClientIpInSession.
    *******************************************************************************/
   @Test
   void setClientIpInSessionClearsStaleValueWhenContextNull()
   {
      QSession session = new QSession().withValue(QSession.CLIENT_IP_KEY, "198.51.100.1");
      ExecutorSessionUtils.setClientIpInSession(null, session);
      assertThat(session.getValue(QSession.CLIENT_IP_KEY)).isNull();
      assertThat(ExecutorSessionUtils.resolveClientIp(null)).isNull();
      ExecutorSessionUtils.setClientIpInSession(null, null);
   }



   /*******************************************************************************
    ** Minimal test application with an anonymous EchoClientIpStep process.
    *******************************************************************************/
   private static AbstractQQQApplication createTestApplication()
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
            instance.addProcess(new QProcessMetaData()
               .withName("echoClientIp")
               .withStep(new QBackendStepMetaData()
                  .withName("run")
                  .withCode(new QCodeReference(EchoClientIpStep.class))));
            return (instance);
         }
      });
   }
}
