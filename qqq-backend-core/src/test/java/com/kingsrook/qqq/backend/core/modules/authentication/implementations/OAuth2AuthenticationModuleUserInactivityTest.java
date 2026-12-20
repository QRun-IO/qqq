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

package com.kingsrook.qqq.backend.core.modules.authentication.implementations;


import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QSessionStoreProviderInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.QSessionStoreRegistry;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionActivityMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionRefreshTokenMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.model.UserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.model.UserSessionRefreshToken;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Automatic logoff after user inactivity (UserInactivitySupport): only what a
 ** client states about its user keeps a stored OAuth2 session alive; requests
 ** alone do not, and a session past the timeout is ended by its next request.
 *******************************************************************************/
class OAuth2AuthenticationModuleUserInactivityTest extends BaseTest
{
   private static final String BACKEND_NAME         = "memory";
   private static final String REDIRECT_STATE_TABLE = "oauthRedirectState";
   private static final String TOKEN_PATH           = "/oauth/token";
   private static final String REVOKE_PATH          = "/oauth/revoke";
   private static final String USER_ID              = "inactivity-user@example.com";
   private static final int    TIMEOUT_SECONDS      = 900;

   ////////////////////////////////////////////////////////
   // a fixture key (32 bytes), not a secret of anything //
   ////////////////////////////////////////////////////////
   private static final String TEST_KEY = Base64.getEncoder().encodeToString("test-key-0123456789-0123456789-0".getBytes(StandardCharsets.UTF_8));

   private WireMockServer wireMockServer;
   private QInstance      qInstance;



   /*******************************************************************************
    ** Start WireMock and build an OAuth2 instance with a 15 minute user
    ** inactivity timeout.
    *******************************************************************************/
   @BeforeEach
   void setUp() throws Exception
   {
      wireMockServer = new WireMockServer(WireMockConfiguration.options().dynamicPort());
      wireMockServer.start();
      OAuth2AuthenticationModule.clearOIDCProviderMetadataCache();

      qInstance = buildQInstance(true);
      authMetaData().setUserInactivityTimeoutSeconds(TIMEOUT_SECONDS);
      QContext.init(qInstance, new QSystemUserSession());
      stubOidcDiscovery();
      wireMockServer.stubFor(post(urlEqualTo(REVOKE_PATH)).willReturn(aResponse().withStatus(200)));
   }



   /*******************************************************************************
    ** Stop WireMock.
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      if(wireMockServer != null)
      {
         wireMockServer.stop();
      }
   }



   /*******************************************************************************
    ** Signing in is a user action: the session gets its activity row then.
    *******************************************************************************/
   @Test
   void signInStartsTheInactivityClock() throws Exception
   {
      wireMockServer.stubFor(post(urlEqualTo(TOKEN_PATH)).withRequestBody(containing("grant_type=authorization_code"))
         .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
            .withBody(new JSONObject().put("access_token", createJwt(3600)).put("token_type", "Bearer").put("expires_in", 3600).put("refresh_token", "fixture-refresh").toString())));

      Instant  before  = Instant.now().minusSeconds(1);
      QSession session = new OAuth2AuthenticationModule().createSession(qInstance, Map.of("code", "test-code-" + UUID.randomUUID(),
         "redirectUri", "http://localhost:3000/callback", "codeVerifier", "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));

      assertThat(lastUserActivity(session.getUuid())).isAfter(before);
      assertEquals(session.getUuid(), resume(session.getUuid(), null).getUuid());
   }



   /*******************************************************************************
    ** Requests that state nothing do not count: once the timeout has passed
    ** since the last user action, the next request ends the session for good,
    ** refresh token included.
    *******************************************************************************/
   @Test
   void requestsAloneDoNotKeepASessionAlive() throws Exception
   {
      String uuid = insertSession(Instant.now().minusSeconds(TIMEOUT_SECONDS - 60));
      assertEquals(uuid, resume(uuid, null).getUuid());
      assertEquals(uuid, resume(uuid, null).getUuid());

      setLastUserActivity(uuid, Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));
      assertThatThrownBy(() -> resume(uuid, null)).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);

      assertNull(userSessionRow(uuid));
      assertNull(activityRow(uuid));
      assertNull(new GetAction().executeForRecord(new GetInput(UserSessionRefreshToken.TABLE_NAME).withUniqueKey(Map.of("sessionUuid", uuid))));
      wireMockServer.verify(1, postRequestedFor(urlEqualTo(REVOKE_PATH)));
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(TOKEN_PATH)));

      ///////////////////////////////////////////////////////////////////////////
      // and it stays ended, even for a client that now states a user action  //
      ///////////////////////////////////////////////////////////////////////////
      assertThatThrownBy(() -> resume(uuid, "0")).isInstanceOf(QAuthenticationException.class);
   }



   /*******************************************************************************
    ** An expired access token is not renewed for an inactive session.
    *******************************************************************************/
   @Test
   void anInactiveSessionIsNotRenewed() throws Exception
   {
      String uuid = UUID.randomUUID().toString();
      insertSessionRows(uuid, createJwt(-60), Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));

      assertThatThrownBy(() -> resume(uuid, null)).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(TOKEN_PATH)));
   }



   /*******************************************************************************
    ** What the client states about its user is what counts, and the latest
    ** user action is kept.
    *******************************************************************************/
   @Test
   void aStatedUserActionKeepsTheSessionAlive() throws Exception
   {
      String uuid = insertSession(Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));
      assertEquals(uuid, resume(uuid, "10").getUuid());
      assertThat(lastUserActivity(uuid)).isBetween(Instant.now().minusSeconds(15), Instant.now().minusSeconds(9));

      ///////////////////////////////////////////////////////////////////////
      // so a request that states nothing is fine afterwards, for a while //
      ///////////////////////////////////////////////////////////////////////
      assertEquals(uuid, resume(uuid, null).getUuid());
   }



   /*******************************************************************************
    ** A statement of an old user action ends the session like no statement.
    *******************************************************************************/
   @Test
   void aStatementOlderThanTheTimeoutEndsTheSession() throws Exception
   {
      String uuid = insertSession(Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));
      assertThatThrownBy(() -> resume(uuid, String.valueOf(TIMEOUT_SECONDS + 1))).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);
      assertNull(userSessionRow(uuid));
   }



   /*******************************************************************************
    ** Only a whole, non-negative number of seconds is a statement.
    *******************************************************************************/
   @Test
   void anythingButWholeSecondsStatesNothing() throws Exception
   {
      Instant now = Instant.now();
      assertEquals(now.minusSeconds(42), UserInactivitySupport.reportedAt(now, "42"));
      assertEquals(now, UserInactivitySupport.reportedAt(now, "0"));
      for(String nothing : new String[] { null, "", " ", "-1", "1.5", "1e3", "ten", "0x10", "1234567890", "5 ", "+5" })
      {
         assertNull(UserInactivitySupport.reportedAt(now, nothing), String.valueOf(nothing));
      }

      for(String nothing : new String[] { "-1", "abc", "1.5" })
      {
         String uuid = insertSession(Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));
         assertThatThrownBy(() -> resume(uuid, nothing)).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);
      }
   }



   /*******************************************************************************
    ** A session with no recorded user action (one that predates the timeout, or
    ** whose row is gone) is inactive: nothing is assumed in its favour.
    *******************************************************************************/
   @Test
   void aSessionWithoutARecordedUserActionIsEnded() throws Exception
   {
      String uuid = UUID.randomUUID().toString();
      new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession().withUuid(uuid).withUserId(USER_ID).withAccessToken(createJwt(3600))));

      assertThatThrownBy(() -> resume(uuid, "0")).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);
      assertNull(userSessionRow(uuid));
   }



   /*******************************************************************************
    ** The stored time moves only when the stated action is clearly later, so
    ** an active user does not cause a write with every request.
    *******************************************************************************/
   @Test
   void theStoredTimeIsWrittenSparingly() throws Exception
   {
      Instant recent = Instant.now().minusSeconds(UserInactivitySupport.WRITE_INTERVAL_SECONDS - 10);
      String  uuid   = insertSession(recent);
      resume(uuid, "0");
      assertEquals(recent.getEpochSecond(), lastUserActivity(uuid).getEpochSecond());

      Instant older = Instant.now().minusSeconds(UserInactivitySupport.WRITE_INTERVAL_SECONDS + 10);
      setLastUserActivity(uuid, older);
      resume(uuid, "0");
      assertThat(lastUserActivity(uuid)).isAfter(older.plusSeconds(UserInactivitySupport.WRITE_INTERVAL_SECONDS));

      ///////////////////////////////////////////////////////////////////
      // an earlier action than the stored one never moves it backward //
      ///////////////////////////////////////////////////////////////////
      Instant stored = lastUserActivity(uuid);
      resume(uuid, "600");
      assertEquals(stored, lastUserActivity(uuid));
   }



   /*******************************************************************************
    ** A cached copy of the session (session store) is not a way around it.
    *******************************************************************************/
   @Test
   void aCachedSessionDoesNotOutliveTheTimeout() throws Exception
   {
      authMetaData().setSessionStoreEnabled(true);
      QSessionStoreRegistry                    registry       = QSessionStoreRegistry.getInstance();
      Optional<QSessionStoreProviderInterface> beforeProvider = registry.getProvider();
      Map<String, QSession>                    cache          = new ConcurrentHashMap<>();
      QSessionStoreProviderInterface           store          = Mockito.mock(QSessionStoreProviderInterface.class);
      Mockito.when(store.getDefaultTtl()).thenReturn(Duration.ofMinutes(5));
      Mockito.when(store.loadAndTouch(ArgumentMatchers.anyString())).thenAnswer(call -> Optional.ofNullable(cache.get(call.getArgument(0))));
      Mockito.doAnswer(call ->
      {
         cache.put(call.getArgument(0), call.getArgument(1));
         return (null);
      }).when(store).store(ArgumentMatchers.anyString(), ArgumentMatchers.any(), ArgumentMatchers.any());
      Mockito.doAnswer(call ->
      {
         cache.remove(call.getArgument(0));
         return (null);
      }).when(store).remove(ArgumentMatchers.anyString());
      registry.register(store);
      try
      {
         String uuid = insertSession(Instant.now());
         resume(uuid, null);
         assertTrue(cache.containsKey(uuid));

         setLastUserActivity(uuid, Instant.now().minusSeconds(TIMEOUT_SECONDS + 5));
         assertThatThrownBy(() -> resume(uuid, null)).isInstanceOf(QAuthenticationException.class).hasMessage(OAuth2AuthenticationModule.USER_INACTIVITY_MESSAGE);
         assertFalse(cache.containsKey(uuid));
         assertNull(userSessionRow(uuid));
      }
      finally
      {
         registry.clear();
         beforeProvider.ifPresent(registry::register);
      }
   }



   /*******************************************************************************
    ** Without a timeout nothing changes: no activity table is needed, nothing
    ** is recorded and a session lives as before.
    *******************************************************************************/
   @Test
   void withoutATimeoutNothingChanges() throws Exception
   {
      qInstance = buildQInstance(false);
      QContext.init(qInstance, new QSystemUserSession());
      assertNull(UserInactivitySupport.timeoutSeconds(qInstance));

      String uuid = UUID.randomUUID().toString();
      new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession().withUuid(uuid).withUserId(USER_ID).withAccessToken(createJwt(3600))));
      assertEquals(uuid, resume(uuid, null).getUuid());
      assertFalse(UserInactivitySupport.isInactive(qInstance, uuid, null));

      QInstanceValidator validator = new QInstanceValidator();
      authMetaData().validate(qInstance, validator);
      assertThat(validator.getErrors()).noneMatch(e -> e.contains("userInactivityTimeoutSeconds"));
   }



   /*******************************************************************************
    ** A timeout needs its table and a sane value: the instance says so.
    *******************************************************************************/
   @Test
   void validationRefusesATimeoutThatCannotBeEnforced() throws Exception
   {
      QInstanceValidator ok = new QInstanceValidator();
      authMetaData().validate(qInstance, ok);
      assertThat(ok.getErrors()).noneMatch(e -> e.contains("userInactivityTimeoutSeconds"));

      authMetaData().setUserInactivityTimeoutSeconds(OAuth2AuthenticationMetaData.MIN_USER_INACTIVITY_TIMEOUT_SECONDS - 1);
      QInstanceValidator tooShort = new QInstanceValidator();
      authMetaData().validate(qInstance, tooShort);
      assertThat(tooShort.getErrors()).anyMatch(e -> e.contains("userInactivityTimeoutSeconds must be at least"));

      qInstance = buildQInstance(false);
      authMetaData().setUserInactivityTimeoutSeconds(TIMEOUT_SECONDS);
      QInstanceValidator noTable = new QInstanceValidator();
      authMetaData().validate(qInstance, noTable);
      assertThat(noTable.getErrors()).anyMatch(e -> e.contains("userInactivityTimeoutSeconds requires the userSessionActivity table"));
   }



   /*******************************************************************************
    ** Resume a stored session as a request would, optionally stating the age of
    ** the last user action.
    *******************************************************************************/
   private QSession resume(String uuid, String statedAgeSeconds) throws QAuthenticationException
   {
      Map<String, String> context = new HashMap<>();
      context.put("sessionUUID", uuid);
      if(statedAgeSeconds != null)
      {
         context.put(UserInactivitySupport.USER_ACTIVITY_AGE_SECONDS_KEY, statedAgeSeconds);
      }
      return (new OAuth2AuthenticationModule().createSession(qInstance, context));
   }



   /*******************************************************************************
    ** The instance's OAuth2 meta-data
    *******************************************************************************/
   private OAuth2AuthenticationMetaData authMetaData()
   {
      return ((OAuth2AuthenticationMetaData) qInstance.getAuthentication());
   }



   /*******************************************************************************
    ** A stored session with a valid access token, a refresh token and the given
    ** time of its last user action; returns its uuid.
    *******************************************************************************/
   private String insertSession(Instant lastUserActivityAt) throws Exception
   {
      String uuid = UUID.randomUUID().toString();
      insertSessionRows(uuid, createJwt(3600), lastUserActivityAt);
      return (uuid);
   }



   /*******************************************************************************
    ** The three rows of a stored session.
    *******************************************************************************/
   private void insertSessionRows(String uuid, String accessToken, Instant lastUserActivityAt) throws Exception
   {
      new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession().withUuid(uuid).withUserId(USER_ID).withAccessToken(accessToken)));
      String storedRefreshToken = RefreshTokenCipher.fromMetaData(authMetaData()).encrypt("fixture-refresh-" + uuid, RefreshTokenCipher.buildAssociatedData(uuid, USER_ID));
      new InsertAction().execute(new InsertInput(UserSessionRefreshToken.TABLE_NAME).withRecordEntity(new UserSessionRefreshToken()
         .withSessionUuid(uuid).withRefreshToken(storedRefreshToken).withSessionStartedAt(Instant.now())));
      new InsertAction().execute(new InsertInput(UserInactivitySupport.TABLE_NAME).withRecord(new QRecord()
         .withValue(UserInactivitySupport.SESSION_UUID_FIELD, uuid).withValue(UserInactivitySupport.LAST_USER_ACTIVITY_FIELD, lastUserActivityAt)));
   }



   /*******************************************************************************
    ** Set a session's stored time of its last user action.
    *******************************************************************************/
   private void setLastUserActivity(String uuid, Instant lastUserActivityAt) throws Exception
   {
      new UpdateAction().execute(new UpdateInput(UserInactivitySupport.TABLE_NAME)
         .withRecord(new QRecord().withValue("id", activityRow(uuid).getValue("id")).withValue(UserInactivitySupport.LAST_USER_ACTIVITY_FIELD, lastUserActivityAt)));
   }



   /*******************************************************************************
    ** A session's stored time of its last user action.
    *******************************************************************************/
   private Instant lastUserActivity(String uuid) throws Exception
   {
      QRecord row = activityRow(uuid);
      assertNotNull(row);
      return (row.getValueInstant(UserInactivitySupport.LAST_USER_ACTIVITY_FIELD));
   }



   /*******************************************************************************
    ** A session's activity row, or null.
    *******************************************************************************/
   private QRecord activityRow(String uuid) throws Exception
   {
      return (new GetAction().executeForRecord(new GetInput(UserInactivitySupport.TABLE_NAME).withUniqueKey(Map.of(UserInactivitySupport.SESSION_UUID_FIELD, uuid)).withShouldOmitHiddenFields(false)));
   }



   /*******************************************************************************
    ** A session's userSession row, or null.
    *******************************************************************************/
   private QRecord userSessionRow(String uuid) throws Exception
   {
      return (new GetAction().executeForRecord(new GetInput(UserSession.TABLE_NAME).withUniqueKey(Map.of("uuid", uuid)).withShouldOmitHiddenFields(false)));
   }



   /*******************************************************************************
    ** An OAuth2 instance with refresh-token storage, with or without the user
    ** activity table.
    *******************************************************************************/
   private QInstance buildQInstance(boolean withActivityTable) throws Exception
   {
      QInstance instance = new QInstance();
      instance.addBackend(new QBackendMetaData().withName(BACKEND_NAME).withBackendType(MemoryBackendModule.class));
      instance.addTable(new UserSessionMetaDataProducer(BACKEND_NAME).produce(instance));
      instance.addTable(new UserSessionRefreshTokenMetaDataProducer(BACKEND_NAME).produce(instance));
      if(withActivityTable)
      {
         instance.addTable(new UserSessionActivityMetaDataProducer(BACKEND_NAME).produce(instance));
      }
      instance.addTable(new QTableMetaData()
         .withName(REDIRECT_STATE_TABLE)
         .withBackendName(BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("state", QFieldType.STRING).withMaxLength(100))
         .withField(new QFieldMetaData("redirectUri", QFieldType.STRING)));

      OAuth2AuthenticationMetaData authMetaData = new OAuth2AuthenticationMetaData()
         .withBaseUrl(wireMockServer.baseUrl())
         .withClientId("test-client-id")
         .withClientSecret("test-client-secret")
         .withScopes("openid profile email offline_access")
         .withUserSessionTableName(UserSession.TABLE_NAME)
         .withRedirectStateTableName(REDIRECT_STATE_TABLE)
         .withRefreshTokenEncryptionKey(TEST_KEY);
      authMetaData.setName("oauth2");
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), authMetaData);
      return (instance);
   }



   /*******************************************************************************
    ** An (unsigned) JWT access token for USER_ID, expiring in the given number of
    ** seconds (negative = already expired).
    *******************************************************************************/
   private String createJwt(long expiresInSeconds)
   {
      JSONObject header  = new JSONObject().put("alg", "HS256").put("typ", "JWT");
      JSONObject payload = new JSONObject()
         .put("sub", USER_ID)
         .put("email", USER_ID)
         .put("name", "Inactivity User")
         .put("jti", UUID.randomUUID().toString())
         .put("iat", Instant.now().getEpochSecond())
         .put("exp", Instant.now().plusSeconds(expiresInSeconds).getEpochSecond());

      Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
      return (encoder.encodeToString(header.toString().getBytes(StandardCharsets.UTF_8)) + "." + encoder.encodeToString(payload.toString().getBytes(StandardCharsets.UTF_8)) + ".fake-signature");
   }



   /*******************************************************************************
    ** OIDC discovery with a token and a revocation endpoint.
    *******************************************************************************/
   private void stubOidcDiscovery()
   {
      String     baseUrl   = wireMockServer.baseUrl();
      JSONObject discovery = new JSONObject()
         .put("issuer", baseUrl)
         .put("authorization_endpoint", baseUrl + "/authorize")
         .put("token_endpoint", baseUrl + TOKEN_PATH)
         .put("revocation_endpoint", baseUrl + REVOKE_PATH)
         .put("jwks_uri", baseUrl + "/.well-known/jwks.json")
         .put("response_types_supported", new JSONArray().put("code"))
         .put("subject_types_supported", new JSONArray().put("public"))
         .put("id_token_signing_alg_values_supported", new JSONArray().put("RS256"));

      wireMockServer.stubFor(get(urlEqualTo("/.well-known/openid-configuration"))
         .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(discovery.toString())));
   }

}
