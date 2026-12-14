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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import com.kingsrook.qqq.backend.core.actions.tables.DeleteAction;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.FullyAnonymousAuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.MockAuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.TerminalSessionSupport;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.RedirectStateMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.model.UserSession;
import com.kingsrook.qqq.middleware.javalin.QJavalinForwardedHeaderPolicy;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import com.kingsrook.qqq.middleware.javalin.specs.invoke.UiApiInProcessSessions;
import com.kingsrook.qqq.middleware.javalin.terminallogin.TerminalLoginStore;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Server-mediated terminal login over real HTTP: start, lookup, OAuth2 code
 ** completion (no browser cookie, independent session), approve fallback with
 ** its CSRF header, deny, PKCE-checked polling, one-time consumption, expiry,
 ** the feature flag and the authorize page.
 *******************************************************************************/
class TerminalLoginSpecV1Test extends SpecTestBase
{
   private static final String VERIFIER  = "terminal-verifier-0123456789-abcdefghijklmnopqrstuvwxyz";
   private static final String CHALLENGE = TerminalLoginStore.sha256Base64Url(VERIFIER);

   private static final AtomicInteger EXCHANGES = new AtomicInteger();

   private MutableClock clock;



   /*******************************************************************************
    ** OAuth2-typed instance whose provider is a local double (no network).
    *******************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance instance = TestUtils.defineInstance();
      instance.addTable(new UserSessionMetaDataProducer(TestUtils.BACKEND_NAME_MEMORY).produce(instance));
      instance.addTable(new RedirectStateMetaDataProducer(TestUtils.BACKEND_NAME_MEMORY).produce(instance));
      instance.withInstanceDefaultAuthentication(oauth2());
      return (instance);
   }



   /*******************************************************************************
    ** OAuth2 metadata with the provider double.
    *******************************************************************************/
   private static OAuth2AuthenticationMetaData oauth2()
   {
      OAuth2AuthenticationMetaData auth = new OAuth2AuthenticationMetaData()
         .withBaseUrl("https://login.example.test/application/o/app/")
         .withClientId("web-client").withClientSecret("fixture-secret")
         .withScopes("openid profile email")
         .withUserSessionTableName(UserSession.TABLE_NAME)
         .withRedirectStateTableName(RedirectStateMetaDataProducer.TABLE_NAME);
      auth.setModuleCodeReference(new QCodeReference(FakeOAuth2Provider.class));
      return (auth);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return (new VersionSpecV1());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      List<AbstractEndpointSpec<?, ?, ?>> rs = new ArrayList<>(TerminalLoginSpecsV1.all());
      rs.add(new MetaDataSpecV1());
      rs.add(new LogoutSpecV1());
      return (rs);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   protected String getVersion()
   {
      return ("v1");
   }



   /*******************************************************************************
    ** A fresh store (rate limits, clock) and default flags per test.
    *******************************************************************************/
   @BeforeEach
   void resetStore()
   {
      clock = new MutableClock(Instant.parse("2026-11-27T12:00:00Z"));
      TerminalLoginStore.setInstance(new TerminalLoginStore().withClock(clock));
      TerminalLoginStore.setEnabled(true);
      TerminalLoginStore.setServeFrontendNext(false);
      EXCHANGES.set(0);
   }



   /*******************************************************************************
    ** Put the defaults back for other tests.
    *******************************************************************************/
   @AfterEach
   void restoreDefaults()
   {
      TerminalLoginStore.setInstance(new TerminalLoginStore());
      TerminalLoginStore.setEnabled(true);
      TerminalLoginStore.setServeFrontendNext(false);
      QJavalinForwardedHeaderPolicy.reset();
   }



   /*******************************************************************************
    ** start: the contract fields, no-store, the built-in verification path.
    *******************************************************************************/
   @Test
   void startReturnsChallenge()
   {
      ///////////////////////////////////////////////////////////////////////
      // the verification URL uses X-Forwarded-* only behind a trusted     //
      // proxy (Auth Review A-4); a direct request's spoofed host is not   //
      // reflected into it                                                 //
      ///////////////////////////////////////////////////////////////////////
      JSONObject untrusted = new JSONObject(post("/terminalLogin", startBody(), Map.of("X-Forwarded-Proto", "https", "X-Forwarded-Host", "attacker.example")).getBody());
      assertTrue(untrusted.getString("verificationUrl").startsWith("http://localhost:"), untrusted.getString("verificationUrl"));
      QJavalinForwardedHeaderPolicy.configure(new QJavalinForwardedHeaderPolicy(true, null));

      HttpResponse<String> response = post("/terminalLogin", startBody().put("clientName", "qctl\u0007 \n  cli").put("clientHost", "h".repeat(100)), Map.of("X-Forwarded-Proto", "https", "X-Forwarded-Host", "apps.example.test"));
      assertEquals(200, response.getStatus());
      assertEquals("no-store", response.getHeaders().getFirst("Cache-Control"));
      JSONObject body = new JSONObject(response.getBody());
      assertTrue(body.getString("userCode").matches("[" + TerminalLoginStore.USER_CODE_ALPHABET + "]{4}-[" + TerminalLoginStore.USER_CODE_ALPHABET + "]{4}"));
      assertTrue(body.getString("pollToken").matches("[A-Za-z0-9_-]{43}"));
      assertEquals("/qqq/v1/terminalLogin/authorize?code=" + body.getString("userCode"), body.getString("verificationPath"));
      assertEquals("https://apps.example.test" + body.getString("verificationPath"), body.getString("verificationUrl"));
      assertEquals(300, body.getInt("expiresIn"));
      assertEquals(2, body.getInt("interval"));

      JSONObject lookup = lookup(body.getString("userCode"));
      assertEquals("qctl cli", lookup.getString("clientName"));
      assertEquals(64, lookup.getString("clientHost").length());

      TerminalLoginStore.setServeFrontendNext(true);
      JSONObject next = new JSONObject(post("/terminalLogin", startBody()).getBody());
      assertEquals("/terminal-login?code=" + next.getString("userCode"), next.getString("verificationPath"));
   }



   /*******************************************************************************
    ** start: PKCE challenge and method are required; disallowed channels refused.
    *******************************************************************************/
   @Test
   void startValidatesInput()
   {
      assertEquals(400, post("/terminalLogin", new JSONObject()).getStatus());
      assertEquals(400, post("/terminalLogin", startBody().put("codeChallengeMethod", "plain")).getStatus());
      assertEquals(400, post("/terminalLogin", startBody().put("codeChallenge", "too-short")).getStatus());
      assertEquals(400, post("/terminalLogin", startBody().put("clientName", 42)).getStatus());
      assertEquals(400, Unirest.post(getBaseUrlAndPath() + "/terminalLogin").header("Content-Type", "application/json").body("not json").asString().getStatus());
      assertEquals(403, post("/terminalLogin", startBody(), Map.of("X-QQQ-Client", "not-a-channel")).getStatus());

      HttpResponse<String> cli = post("/terminalLogin", startBody(), Map.of("X-QQQ-Client", "cli/2.1"));
      assertEquals(200, cli.getStatus());
      assertEquals("cli/2.1", lookup(new JSONObject(cli.getBody()).getString("userCode")).getString("clientChannel"));
   }



   /*******************************************************************************
    ** lookup: pending details only (never the poll token or a session), any
    ** case or spacing of the code; 404 for unknown codes; misses are capped.
    *******************************************************************************/
   @Test
   void lookupDescribesPendingCodeOnly()
   {
      JSONObject started  = start();
      String     userCode = started.getString("userCode");

      HttpResponse<String> response = Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", " " + userCode.replace("-", "").toLowerCase() + " ").asString();
      assertEquals(200, response.getStatus());
      assertEquals("no-store", response.getHeaders().getFirst("Cache-Control"));
      JSONObject body = new JSONObject(response.getBody());
      assertEquals("PENDING", body.getString("status"));
      assertEquals(userCode, body.getString("userCode"));
      assertEquals("qctl", body.getString("clientName"));
      assertEquals(300, body.getInt("expiresIn"));
      assertFalse(body.has("pollToken"));
      assertFalse(body.has("sessionUUID"));
      assertFalse(response.getBody().contains(started.getString("pollToken")));

      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", "ZZZZ-ZZZZ").asString().getStatus());
      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", "1O0I-XXXX").asString().getStatus());

      int status = 0;
      for(int i = 0; i < 25; i++)
      {
         status = Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", "ZZZZ-ZZZZ").asString().getStatus();
      }
      assertEquals(429, status);
   }



   /*******************************************************************************
    ** complete (OAuth2): a fresh code makes a new, independent session for the
    ** terminal; the browser's response sets no cookie; poll returns it once and
    ** it works on secured routes.
    *******************************************************************************/
   @Test
   void oauth2CompleteCreatesIndependentSessionWithoutCookie() throws Exception
   {
      String     browserUuid = insertUserSession("browser-user");
      JSONObject started     = start();

      HttpResponse<String> complete = Unirest.post(getBaseUrlAndPath() + "/terminalLogin/complete")
         .header("Content-Type", "application/json")
         .header("Cookie", "sessionUUID=" + browserUuid)
         .body(new JSONObject().put("userCode", started.getString("userCode")).put("code", "fresh-code")
            .put("codeVerifier", "b".repeat(43)).put("redirectUri", "https://apps.example.test/").toString())
         .asString();
      assertEquals(200, complete.getStatus(), complete.getBody());
      assertEquals("no-store", complete.getHeaders().getFirst("Cache-Control"));
      assertTrue(complete.getHeaders().get("Set-Cookie").isEmpty(), "complete must not set cookies: " + complete.getHeaders().get("Set-Cookie"));
      JSONObject completeBody = new JSONObject(complete.getBody());
      assertEquals("APPROVED", completeBody.getString("status"));
      assertEquals("Terry Terminal", completeBody.getJSONObject("user").getString("name"));
      assertEquals("terry@example.test", completeBody.getJSONObject("user").getString("email"));
      assertFalse(completeBody.has("sessionUUID"));
      assertEquals(1, EXCHANGES.get());

      JSONObject approved = poll(started.getString("pollToken"), VERIFIER);
      assertEquals("APPROVED", approved.getString("status"));
      assertEquals("OAUTH2", approved.getString("authType"));
      assertEquals("Terry Terminal", approved.getJSONObject("user").getString("name"));
      String terminalUuid = approved.getString("sessionUUID");
      assertNotEquals(browserUuid, terminalUuid);
      assertNotNull(readUserSession(terminalUuid));

      ///////////////////////////////////////////////
      // one-time: a second poll is refused (401) //
      ///////////////////////////////////////////////
      assertEquals(401, pollResponse(started.getString("pollToken"), VERIFIER).getStatus());

      //////////////////////////////////////////////////////////////////
      // the terminal session works, and ending it leaves the browser //
      //////////////////////////////////////////////////////////////////
      assertEquals(200, Unirest.get(getBaseUrlAndPath() + "/metaData").header("Authorization", "Bearer " + terminalUuid).asString().getStatus());
      assertEquals(200, Unirest.post(getBaseUrlAndPath() + "/logout").header("Authorization", "Bearer " + terminalUuid).asString().getStatus());
      assertNull(readUserSession(terminalUuid));
      assertNotNull(readUserSession(browserUuid));
      assertEquals(200, Unirest.get(getBaseUrlAndPath() + "/metaData").header("Cookie", "sessionUUID=" + browserUuid).asString().getStatus());
   }



   /*******************************************************************************
    ** complete: bad payloads, refused credentials, unknown codes.
    *******************************************************************************/
   @Test
   void completeRejectsBadInput()
   {
      String userCode = start().getString("userCode");
      assertEquals(400, post("/terminalLogin/complete", new JSONObject().put("userCode", userCode)).getStatus());
      assertEquals(400, post("/terminalLogin/complete", new JSONObject().put("code", "x").put("codeVerifier", "b".repeat(43)).put("redirectUri", "https://a/")).getStatus());
      assertEquals(401, post("/terminalLogin/complete", completeBody(userCode, "refused-code")).getStatus());
      assertEquals(404, post("/terminalLogin/complete", completeBody("ZZZZ-ZZZZ", "fresh-code")).getStatus());
      assertEquals(1, EXCHANGES.get());

      /////////////////////////////////////////////////////////////
      // still pending after a refused provider exchange         //
      /////////////////////////////////////////////////////////////
      assertEquals("PENDING", lookup(userCode).getString("status"));
   }



   /*******************************************************************************
    ** approve: requires the CSRF header and a signed-in session; makes a new
    ** stored session (new uuid) for the same user.
    *******************************************************************************/
   @Test
   void approveFallbackRequiresHeaderAndSession() throws Exception
   {
      String     browserUuid = insertUserSession("browser-user");
      JSONObject started     = start();
      JSONObject body        = new JSONObject().put("userCode", started.getString("userCode"));

      assertEquals(403, Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header("Cookie", "sessionUUID=" + browserUuid).body(body.toString()).asString().getStatus());
      assertEquals(401, Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header(TerminalLoginSpecsV1.APPROVE_HEADER, "1").body(body.toString()).asString().getStatus());
      assertEquals(403, Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header("Cookie", "sessionUUID=" + browserUuid).header(TerminalLoginSpecsV1.APPROVE_HEADER, "1")
         .header(UiApiInProcessSessions.HEADER, "in-process-token").body(body.toString()).asString().getStatus());
      assertEquals("PENDING", poll(started.getString("pollToken"), VERIFIER).getString("status"));

      HttpResponse<String> approve = Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header("Cookie", "sessionUUID=" + browserUuid).header(TerminalLoginSpecsV1.APPROVE_HEADER, "1").body(body.toString()).asString();
      assertEquals(200, approve.getStatus(), approve.getBody());
      assertEquals("APPROVED", new JSONObject(approve.getBody()).getString("status"));

      JSONObject approved = poll(started.getString("pollToken"), VERIFIER);
      assertEquals("APPROVED", approved.getString("status"));
      String terminalUuid = approved.getString("sessionUUID");
      assertNotEquals(browserUuid, terminalUuid);
      assertEquals("browser-user", readUserSession(terminalUuid).getValueString("userId"));

      ////////////////////////////////////////////////
      // the code is used up: approving again is 404 //
      ////////////////////////////////////////////////
      assertEquals(404, Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header("Cookie", "sessionUUID=" + browserUuid).header(TerminalLoginSpecsV1.APPROVE_HEADER, "1").body(body.toString()).asString().getStatus());
   }



   /*******************************************************************************
    ** approve with MOCK authentication: a new mock session of its own.
    *******************************************************************************/
   @Test
   void approveWithMockAuthentication()
   {
      serverQInstance.withInstanceDefaultAuthentication(new QAuthenticationMetaData().withName("mock").withType(QAuthenticationType.MOCK));
      JSONObject started = start();
      HttpResponse<String> approve = Unirest.post(getBaseUrlAndPath() + "/terminalLogin/approve").header("Content-Type", "application/json")
         .header("Authorization", "Bearer browser-mock-session").header(TerminalLoginSpecsV1.APPROVE_HEADER, "1")
         .body(new JSONObject().put("userCode", started.getString("userCode")).toString()).asString();
      assertEquals(200, approve.getStatus(), approve.getBody());

      JSONObject approved = poll(started.getString("pollToken"), VERIFIER);
      assertEquals("MOCK", approved.getString("authType"));
      assertNotEquals("browser-mock-session", approved.getString("sessionUUID"));
      assertEquals(200, Unirest.get(getBaseUrlAndPath() + "/metaData").header("Authorization", "Bearer " + approved.getString("sessionUUID")).asString().getStatus());

      ////////////////////////////////////////////////////////////////
      // MOCK has no browser-side sign-in to complete with          //
      ////////////////////////////////////////////////////////////////
      assertEquals(400, post("/terminalLogin/complete", completeBody(start().getString("userCode"), "fresh-code")).getStatus());
   }



   /*******************************************************************************
    ** deny: the next poll is DENIED, once.
    *******************************************************************************/
   @Test
   void denyThenPollConsumes()
   {
      JSONObject started  = start();
      String     userCode = started.getString("userCode");
      HttpResponse<String> deny = post("/terminalLogin/deny", new JSONObject().put("userCode", userCode));
      assertEquals(200, deny.getStatus());
      assertEquals("DENIED", new JSONObject(deny.getBody()).getString("status"));
      assertEquals(404, post("/terminalLogin/deny", new JSONObject().put("userCode", userCode)).getStatus());
      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", userCode).asString().getStatus());

      assertEquals("DENIED", poll(started.getString("pollToken"), VERIFIER).getString("status"));
      assertEquals(401, pollResponse(started.getString("pollToken"), VERIFIER).getStatus());
      assertEquals(400, post("/terminalLogin/deny", new JSONObject().put("userCode", "nope")).getStatus());
   }



   /*******************************************************************************
    ** poll: PKCE verifier and poll token are checked without telling apart
    ** which was wrong.
    *******************************************************************************/
   @Test
   void pollChecksTokenAndVerifier()
   {
      JSONObject started = start();
      String     token   = started.getString("pollToken");

      JSONObject pending = poll(token, VERIFIER);
      assertEquals("PENDING", pending.getString("status"));
      assertEquals(2, pending.getInt("interval"));
      assertFalse(pending.has("sessionUUID"));

      HttpResponse<String> wrongVerifier = pollResponse(token, "x".repeat(43));
      HttpResponse<String> wrongToken    = pollResponse("A".repeat(43), VERIFIER);
      assertEquals(401, wrongVerifier.getStatus());
      assertEquals(401, wrongToken.getStatus());
      assertEquals(new JSONObject(wrongVerifier.getBody()).getString("error"), new JSONObject(wrongToken.getBody()).getString("error"));
      assertEquals(400, pollResponse(token, "short").getStatus());
      assertEquals(400, post("/terminalLogin/poll", new JSONObject().put("codeVerifier", VERIFIER)).getStatus());

      ////////////////////////////////////////////////////
      // a wrong verifier does not consume the login    //
      ////////////////////////////////////////////////////
      assertEquals("PENDING", poll(token, VERIFIER).getString("status"));
   }



   /*******************************************************************************
    ** expiry: lookup 404, poll EXPIRED once, then 401.
    *******************************************************************************/
   @Test
   void expiredLoginIsReportedOnce()
   {
      JSONObject started = start();
      clock.advanceSeconds(301);
      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", started.getString("userCode")).asString().getStatus());
      assertEquals(404, post("/terminalLogin/complete", completeBody(started.getString("userCode"), "fresh-code")).getStatus());
      assertEquals("EXPIRED", poll(started.getString("pollToken"), VERIFIER).getString("status"));
      assertEquals(401, pollResponse(started.getString("pollToken"), VERIFIER).getStatus());
      assertEquals(0, EXCHANGES.get());
   }



   /*******************************************************************************
    ** feature flag: advertised by version when on; all routes 404 when off.
    *******************************************************************************/
   @Test
   void disabledFlag()
   {
      assertTrue(new JSONObject(Unirest.get(getBaseUrlAndPath() + "/version").asString().getBody()).getJSONArray("features").toList().contains("terminalLogin"));

      TerminalLoginStore.setEnabled(false);
      assertFalse(new JSONObject(Unirest.get(getBaseUrlAndPath() + "/version").asString().getBody()).getJSONArray("features").toList().contains("terminalLogin"));
      assertEquals(404, post("/terminalLogin", startBody()).getStatus());
      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", "ABCD-EFGH").asString().getStatus());
      assertEquals(404, pollResponse("A".repeat(43), VERIFIER).getStatus());
      assertEquals(404, Unirest.get(getBaseUrlAndPath() + "/terminalLogin/authorize").asString().getStatus());
   }



   /*******************************************************************************
    ** authorize: a redirect to the Next UI when served, else a CSP-locked page
    ** with the code escaped.
    *******************************************************************************/
   @Test
   void authorizeRedirectOrPage() throws Exception
   {
      HttpClient client = HttpClient.newHttpClient();

      TerminalLoginStore.setServeFrontendNext(true);
      java.net.http.HttpResponse<String> redirect = client.send(HttpRequest.newBuilder(URI.create(getBaseUrlAndPath() + "/terminalLogin/authorize?code=ABCD-EFGH")).build(), BodyHandlers.ofString());
      assertEquals(302, redirect.statusCode());
      assertEquals("/terminal-login?code=ABCD-EFGH", redirect.headers().firstValue("Location").orElse(null));

      TerminalLoginStore.setServeFrontendNext(false);
      java.net.http.HttpResponse<String> page = client.send(HttpRequest.newBuilder(URI.create(getBaseUrlAndPath() + "/terminalLogin/authorize?code=%22%3E%3Cscript%3Ex%3C%2Fscript%3E")).build(), BodyHandlers.ofString());
      assertEquals(200, page.statusCode());
      assertTrue(page.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
      assertEquals("no-store", page.headers().firstValue("Cache-Control").orElse(null));
      String csp = page.headers().firstValue("Content-Security-Policy").orElse("");
      assertTrue(csp.contains("default-src 'none'") && csp.contains("script-src 'nonce-"), csp);
      assertTrue(page.body().contains("data-code=\"&quot;&gt;&lt;script&gt;x&lt;/script&gt;\""));
      assertFalse(page.body().contains("<script>x</script>"));
      assertFalse(page.body().contains("http://") || page.body().contains("https://"), "no external resources");
      assertTrue(page.body().contains("X-QQQ-Terminal-Approve"));
   }



   /*******************************************************************************
    ** MOCK and FULLY_ANONYMOUS terminal sessions are new sessions.
    *******************************************************************************/
   @Test
   void simpleModulesMintNewSessions() throws Exception
   {
      QSession browser = new QSession();
      QSession mock    = new MockAuthenticationModule().createTerminalSession(serverQInstance, browser);
      assertNotEquals(browser.getUuid(), mock.getUuid());

      QSession anonymous = new FullyAnonymousAuthenticationModule().createTerminalSession(serverQInstance, browser);
      assertNotNull(anonymous.getUuid());
      assertNotEquals(browser.getUuid(), anonymous.getUuid());
   }



   /*******************************************************************************
    ** POST JSON.
    *******************************************************************************/
   private HttpResponse<String> post(String path, JSONObject body)
   {
      return (post(path, body, Map.of()));
   }



   /*******************************************************************************
    ** POST JSON with headers.
    *******************************************************************************/
   private HttpResponse<String> post(String path, JSONObject body, Map<String, String> headers)
   {
      return (Unirest.post(getBaseUrlAndPath() + path).header("Content-Type", "application/json").headers(headers).body(body.toString()).asString());
   }



   /*******************************************************************************
    ** A valid start body.
    *******************************************************************************/
   private static JSONObject startBody()
   {
      return (new JSONObject().put("codeChallenge", CHALLENGE).put("codeChallengeMethod", "S256").put("clientName", "qctl").put("clientHost", "laptop"));
   }



   /*******************************************************************************
    ** A complete body.
    *******************************************************************************/
   private static JSONObject completeBody(String userCode, String code)
   {
      return (new JSONObject().put("userCode", userCode).put("code", code).put("codeVerifier", "b".repeat(43)).put("redirectUri", "https://apps.example.test/"));
   }



   /*******************************************************************************
    ** Start a login.
    *******************************************************************************/
   private JSONObject start()
   {
      HttpResponse<String> response = post("/terminalLogin", startBody());
      assertEquals(200, response.getStatus(), response.getBody());
      return (new JSONObject(response.getBody()));
   }



   /*******************************************************************************
    ** Look up a code (expects 200).
    *******************************************************************************/
   private JSONObject lookup(String userCode)
   {
      HttpResponse<String> response = Unirest.get(getBaseUrlAndPath() + "/terminalLogin/lookup").queryString("userCode", userCode).asString();
      assertEquals(200, response.getStatus(), response.getBody());
      return (new JSONObject(response.getBody()));
   }



   /*******************************************************************************
    ** Poll (expects 200).
    *******************************************************************************/
   private JSONObject poll(String pollToken, String codeVerifier)
   {
      HttpResponse<String> response = pollResponse(pollToken, codeVerifier);
      assertEquals(200, response.getStatus(), response.getBody());
      assertEquals("no-store", response.getHeaders().getFirst("Cache-Control"));
      return (new JSONObject(response.getBody()));
   }



   /*******************************************************************************
    ** Poll.
    *******************************************************************************/
   private HttpResponse<String> pollResponse(String pollToken, String codeVerifier)
   {
      return (post("/terminalLogin/poll", new JSONObject().put("pollToken", pollToken).put("codeVerifier", codeVerifier)));
   }



   /*******************************************************************************
    ** Store a userSession row, as a browser sign-in would.
    *******************************************************************************/
   private String insertUserSession(String userId) throws Exception
   {
      String uuid = UUID.randomUUID().toString();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession()
            .withUuid(uuid).withUserId(userId).withAccessToken("fixture-access-token-" + userId))));
      return (uuid);
   }



   /*******************************************************************************
    ** A userSession row by uuid, or null.
    *******************************************************************************/
   private QRecord readUserSession(String uuid) throws Exception
   {
      return (readRow(serverQInstance, uuid));
   }



   /*******************************************************************************
    ** A userSession row by uuid (as the system user), or null.
    *******************************************************************************/
   private static QRecord readRow(QInstance qInstance, String uuid) throws Exception
   {
      AtomicReference<QRecord> rs = new AtomicReference<>();
      QContext.withTemporaryContext(new CapturedContext(qInstance, new QSystemUserSession()), () ->
         rs.set(new GetAction().executeForRecord(new GetInput(UserSession.TABLE_NAME)
            .withUniqueKey(Map.of("uuid", uuid)).withShouldOmitHiddenFields(false))));
      return (rs.get());
   }



   /*******************************************************************************
    ** A clock the test moves.
    *******************************************************************************/
   private static class MutableClock extends Clock
   {
      private Instant now;



      /*******************************************************************************
       ** Constructor
       *******************************************************************************/
      MutableClock(Instant now)
      {
         this.now = now;
      }



      /*******************************************************************************
       ** Move forward.
       *******************************************************************************/
      void advanceSeconds(long seconds)
      {
         now = now.plusSeconds(seconds);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public ZoneId getZone()
      {
         return (ZoneOffset.UTC);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Clock withZone(ZoneId zone)
      {
         return (this);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Instant instant()
      {
         return (now);
      }
   }



   /*******************************************************************************
    ** OAuth2 provider double over the real userSession table: a code exchange
    ** stores a new row ("refused-code" is refused); a session uuid (cookie or
    ** bearer) resumes its row; logout deletes it.  Terminal sessions use the
    ** real TerminalSessionSupport.
    *******************************************************************************/
   public static class FakeOAuth2Provider extends MockAuthenticationModule
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public QSession createSession(QInstance qInstance, Map<String, String> context) throws QAuthenticationException
      {
         try
         {
            if(context.containsKey("code"))
            {
               EXCHANGES.incrementAndGet();
               if("refused-code".equals(context.get("code")) || !context.containsKey("codeVerifier") || !context.containsKey("redirectUri"))
               {
                  throw (new QAuthenticationException("Provider refused the code."));
               }
               String uuid = UUID.randomUUID().toString();
               QContext.withTemporaryContext(new CapturedContext(qInstance, new QSystemUserSession()), () ->
                  new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession()
                     .withUuid(uuid).withUserId("terry").withAccessToken("fixture-access-token-terry"))));
               return (session(uuid, "terry", "Terry Terminal", "terry@example.test"));
            }

            String uuid = context.get("sessionUUID") != null ? context.get("sessionUUID") : context.get("accessToken");
            if(uuid == null)
            {
               throw (new QAuthenticationException("No session."));
            }
            QRecord row = readRow(qInstance, uuid);
            if(row == null)
            {
               throw (new QAuthenticationException("Session not found."));
            }
            String userId = row.getValueString("userId");
            return (session(uuid, userId, userId, userId + "@example.test"));
         }
         catch(QAuthenticationException e)
         {
            throw (e);
         }
         catch(Exception e)
         {
            throw (new QAuthenticationException("Provider double failed", e));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public QSession createTerminalSession(QInstance qInstance, QSession approvingSession) throws QAuthenticationException
      {
         String uuid = TerminalSessionSupport.cloneUserSessionRow(qInstance, approvingSession);
         return (createSession(qInstance, new HashMap<>(Map.of("sessionUUID", uuid))));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void logout(QInstance qInstance, String sessionUUID)
      {
         try
         {
            QContext.withTemporaryContext(new CapturedContext(qInstance, new QSystemUserSession()), () ->
               new DeleteAction().execute(new DeleteInput(UserSession.TABLE_NAME)
                  .withQueryFilter(new QQueryFilter(
                     new QFilterCriteria("uuid", QCriteriaOperator.EQUALS, sessionUUID)))));
         }
         catch(Exception e)
         {
            throw (new IllegalStateException(e));
         }
      }



      /*******************************************************************************
       ** A session for a user.
       *******************************************************************************/
      private static QSession session(String uuid, String userId, String name, String email)
      {
         QSession session = new QSession();
         session.setUuid(uuid);
         session.setIdReference(uuid);
         session.setUser(new QUser().withIdReference(userId).withFullName(name));
         session.withValueForFrontend("user", new HashMap<>(Map.of("name", name, "email", email)));
         return (session);
      }
   }
}
