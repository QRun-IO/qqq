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

package com.kingsrook.qqq.backend.core.modules.authentication;


import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.profile.UserProfileMetaDataProvider;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsTables;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.profile.UserProfilesMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.FullyAnonymousAuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.MockAuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.OAuth2AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.model.UserSession;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Tests for {@link QSessionSecurityKeyProvider} and
 ** {@link SessionSecurityKeyProvidersMetaData} across authentication modules,
 ** {@link QBitMetaData}, and core metadata providers.
 *******************************************************************************/
class SessionSecurityKeyProvidersTest extends BaseTest
{
   private static final List<String> INVOCATION_ORDER = new ArrayList<>();



   /*******************************************************************************
    ** Code-reference provider used to verify loading, ordering, and deduplication.
    *******************************************************************************/
   public static class AlphaKeyProvider implements QSessionSecurityKeyProvider
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void applySessionKeys(QInstance qInstance, QSession qSession)
      {
         INVOCATION_ORDER.add("alphaProvider");
         String userId = qSession.getUser() == null ? "none" : qSession.getUser().getIdReference();
         qSession.withSecurityKeyValue("alphaKey", "alpha:" + userId);
      }
   }



   /*******************************************************************************
    ** Customizer used to verify customizer runs before key providers.
    *******************************************************************************/
   public static class RecordingCustomizer implements QAuthenticationModuleCustomizerInterface
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void finalCustomizeSession(QInstance qInstance, QSession qSession)
      {
         INVOCATION_ORDER.add("customizer");
         qSession.withPermission("customizer.ran");
         qSession.withSecurityKeyValue("customizerKey", "fromCustomizer");
      }
   }



   /*******************************************************************************
    ** Registry supports deduplication, clone isolation, JSON serialization,
    ** and skips QSystemUserSession cleanly.
    *******************************************************************************/
   @Test
   void testRegistryDeduplicationCloneSerializationAndSystemSessionSkip()
   {
      INVOCATION_ORDER.clear();
      AtomicInteger lambdaCount = new AtomicInteger();

      QInstance qInstance = new QInstance();
      QSessionSecurityKeyProvider lambdaProvider = (instance, session) ->
      {
         lambdaCount.incrementAndGet();
         session.withSecurityKeyValue("lambdaKey", "v1");
      };

      SessionSecurityKeyProvidersMetaData registry = SessionSecurityKeyProvidersMetaData.ofOrWithNew(qInstance)
         .withProvider(new QCodeReference(AlphaKeyProvider.class))
         .withProvider(new QCodeReference(AlphaKeyProvider.class))
         .withProvider(new AlphaKeyProvider())
         .withProvider(lambdaProvider)
         .withProvider(lambdaProvider);

      assertThat(registry.getProviderReferences()).hasSize(1);
      assertThat(registry.getProviders()).hasSize(2);

      /////////////////////////////////////////////////////////////////////////
      // JSON serialization succeeds and omits transient programmatic entries //
      /////////////////////////////////////////////////////////////////////////
      String json = JsonUtils.toJson(registry);
      assertThat(json).contains(AlphaKeyProvider.class.getName());
      assertThat(json).doesNotContain("\"providers\"");

      /////////////////////////////////////////////////////////////////////////
      // clone() does not share mutable list state                           //
      /////////////////////////////////////////////////////////////////////////
      SessionSecurityKeyProvidersMetaData cloned = registry.clone();
      cloned.withProvider((instance, session) -> session.withSecurityKeyValue("clonedOnly", "yes"));
      assertThat(registry.getProviders()).hasSize(2);
      assertThat(cloned.getProviders()).hasSize(3);

      /////////////////////////////////////////////////////////////////////////
      // applyAll runs AlphaKeyProvider ONCE (deduped across ref + instance) //
      /////////////////////////////////////////////////////////////////////////
      QSession userSession = new QSession().withUser(new QUser().withIdReference("u-42"));
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, userSession);

      assertThat(INVOCATION_ORDER).containsExactly("alphaProvider");
      assertThat(lambdaCount.get()).isEqualTo(1);
      assertThat(userSession.getSecurityKeyValues("alphaKey")).containsExactly("alpha:u-42");
      assertThat(userSession.getSecurityKeyValues("lambdaKey")).containsExactly("v1");

      /////////////////////////////////////////////////////////////////////////
      // QSystemUserSession and null inputs are safe no-ops                  //
      /////////////////////////////////////////////////////////////////////////
      QSystemUserSession systemSession = new QSystemUserSession();
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, systemSession);
      SessionSecurityKeyProvidersMetaData.applyAll(null, userSession);
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, null);
      assertThat(lambdaCount.get()).isEqualTo(1);
   }



   /*******************************************************************************
    ** QBitMetaData auto-registers both code-reference and programmatic
    ** session security key providers when added to a QInstance, and serializes
    ** cleanly to JSON without leaking transient provider instances.
    *******************************************************************************/
   @Test
   void testQBitMetaDataAutoWiresSessionSecurityKeyProvider()
   {
      INVOCATION_ORDER.clear();
      QInstance qInstance = new QInstance();

      QBitMetaData qBit = new QBitMetaData()
         .withGroupId("com.example")
         .withArtifactId("qbit-sample")
         .withVersion("1.0.0")
         .withSessionSecurityKeyProvider(new QCodeReference(AlphaKeyProvider.class))
         .withSessionSecurityKeyProvider((instance, session) -> session.withSecurityKeyValue("qbitLambdaKey", "ok"));

      qInstance.addQBit(qBit);

      String json = JsonUtils.toJson(qBit);
      assertThat(json).contains(AlphaKeyProvider.class.getName());
      assertThat(json).doesNotContain("sessionSecurityKeyProviderInstance");

      QSession session = new QSession().withUser(new QUser().withIdReference("alice"));
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, session);

      assertThat(session.getSecurityKeyValues("alphaKey")).containsExactly("alpha:alice");
      assertThat(session.getSecurityKeyValues("qbitLambdaKey")).containsExactly("ok");
   }



   /*******************************************************************************
    ** OAuth2AuthenticationModule invokes SessionSecurityKeyProvidersMetaData
    ** after the host customizer (and even when no customizer is configured),
    ** plus on createAutomatedSessionForUser.
    *******************************************************************************/
   @Test
   void testOAuth2AuthenticationModuleAppliesProvidersWithAndWithoutCustomizer() throws QException
   {
      QInstance qInstance = QContext.getQInstance();
      if(qInstance.getTable(UserSession.TABLE_NAME) == null)
      {
         qInstance.addTable(new UserSessionMetaDataProducer(TestUtils.MEMORY_BACKEND_NAME).produce(qInstance));
      }
      SessionSecurityKeyProvidersMetaData.ofOrWithNew(qInstance)
         .withProvider(new QCodeReference(AlphaKeyProvider.class));

      String uuid  = UUID.randomUUID().toString();
      String token = unsignedJwt("oauth-user-1", Instant.now().plusSeconds(3600).getEpochSecond());

      QContext.setQSession(new QSystemUserSession());
      new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession()
         .withUuid(uuid)
         .withUserId("oauth-user-1")
         .withAccessToken(token)));

      /////////////////////////////////////////////////////////////////////////
      // Case 1: OAuth2 with customizer - customizer runs BEFORE provider    //
      /////////////////////////////////////////////////////////////////////////
      INVOCATION_ORDER.clear();
      OAuth2AuthenticationMetaData withCustomizer = new OAuth2AuthenticationMetaData();
      withCustomizer.setName("oauth2-with-customizer");
      withCustomizer.setType(QAuthenticationType.OAUTH2);
      withCustomizer.setCustomizer(new QCodeReference(RecordingCustomizer.class));
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), withCustomizer);

      OAuth2AuthenticationModule moduleWithCustomizer = new OAuth2AuthenticationModule();
      QSession                   resumedWithCustom    = moduleWithCustomizer.createSession(qInstance, Map.of("sessionUUID", uuid));

      assertThat(INVOCATION_ORDER).containsExactly("customizer", "alphaProvider");
      assertThat(resumedWithCustom.hasPermission("customizer.ran")).isTrue();
      assertThat(resumedWithCustom.getSecurityKeyValues("customizerKey")).containsExactly("fromCustomizer");
      assertThat(resumedWithCustom.getSecurityKeyValues("alphaKey")).containsExactly("alpha:oauth-user-1");

      /////////////////////////////////////////////////////////////////////////
      // Case 2: OAuth2 WITHOUT customizer - providers still run             //
      /////////////////////////////////////////////////////////////////////////
      INVOCATION_ORDER.clear();
      OAuth2AuthenticationMetaData withoutCustomizer = new OAuth2AuthenticationMetaData();
      withoutCustomizer.setName("oauth2-without-customizer");
      withoutCustomizer.setType(QAuthenticationType.OAUTH2);
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), withoutCustomizer);

      OAuth2AuthenticationModule moduleNoCustomizer = new OAuth2AuthenticationModule();
      QSession                   resumedNoCustom    = moduleNoCustomizer.createSession(qInstance, Map.of("sessionUUID", uuid));

      assertThat(INVOCATION_ORDER).containsExactly("alphaProvider");
      assertThat(resumedNoCustom.getSecurityKeyValues("alphaKey")).containsExactly("alpha:oauth-user-1");

      /////////////////////////////////////////////////////////////////////////
      // Case 3: createAutomatedSessionForUser also applies providers        //
      /////////////////////////////////////////////////////////////////////////
      INVOCATION_ORDER.clear();
      QSession automated = moduleNoCustomizer.createAutomatedSessionForUser(qInstance, "auto-user-9");
      assertThat(automated.getSecurityKeyValues("alphaKey")).containsExactly("alpha:auto-user-9");
   }



   /*******************************************************************************
    ** FullyAnonymousAuthenticationModule invokes both the configured
    ** QAuthenticationMetaData customizer and SessionSecurityKeyProvidersMetaData.
    *******************************************************************************/
   @Test
   void testFullyAnonymousAuthenticationModuleInvokesCustomizerAndProviders()
   {
      INVOCATION_ORDER.clear();
      QInstance qInstance = new QInstance();
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withName("anon")
         .withType(QAuthenticationType.FULLY_ANONYMOUS)
         .withCustomizer(new QCodeReference(RecordingCustomizer.class)));
      SessionSecurityKeyProvidersMetaData.ofOrWithNew(qInstance)
         .withProvider(new QCodeReference(AlphaKeyProvider.class));

      FullyAnonymousAuthenticationModule module  = new FullyAnonymousAuthenticationModule();
      QSession                           session = module.createSession(qInstance, Map.of());

      assertThat(INVOCATION_ORDER).containsExactly("customizer", "alphaProvider");
      assertThat(session.hasPermission("customizer.ran")).isTrue();
      assertThat(session.getSecurityKeyValues("customizerKey")).containsExactly("fromCustomizer");
      assertThat(session.getSecurityKeyValues("alphaKey")).containsExactly("alpha:anonymous");
   }



   /*******************************************************************************
    ** MockAuthenticationModule applies registered session security key providers.
    *******************************************************************************/
   @Test
   void testMockAuthenticationModuleAppliesProviders() throws QException
   {
      QInstance qInstance = new QInstance();
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withName("mock")
         .withType(QAuthenticationType.MOCK));
      SessionSecurityKeyProvidersMetaData.ofOrWithNew(qInstance)
         .withProvider((instance, session) -> session.withSecurityKeyValue("mockKey", "applied"));

      QContext.setQInstance(qInstance);
      MockAuthenticationModule module  = new MockAuthenticationModule();
      QSession                 session = module.createSession(qInstance, Map.of("sessionId", "mock-1"));
      assertThat(session.getSecurityKeyValues("mockKey")).containsExactly("applied");
   }



   /*******************************************************************************
    ** DurableJobsMetaDataProvider and UserProfileMetaDataProvider automatically
    ** register their session security key providers so host apps do not need to
    ** wire applyToSession manually.
    *******************************************************************************/
   @Test
   void testCoreProvidersAutoRegisterSessionSecurityKeyProviders() throws QException
   {
      QInstance qInstance = new QInstance();
      new DurableJobsMetaDataProvider().defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);
      new UserProfileMetaDataProvider().defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, "avatarStorage");

      assertThat(PermissionsHelper.getAllAvailablePermissionNames(qInstance))
         .contains(DurableJobsTables.PERMISSION_ADMIN, UserProfilesMetaData.PERMISSION_ADMIN);

      QSession regularSession = new QSession().withUser(new QUser().withIdReference("regular-user"));
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, regularSession);
      assertThat(regularSession.getSecurityKeyValues(DurableJobsTables.SECURITY_KEY_USER)).containsExactly("regular-user");
      assertThat(regularSession.getSecurityKeyValues(DurableJobsTables.SECURITY_KEY_USER_ALL_ACCESS)).isEmpty();
      assertThat(regularSession.getSecurityKeyValues(UserProfilesMetaData.SECURITY_KEY_USER)).containsExactly("regular-user");
      assertThat(regularSession.getSecurityKeyValues(UserProfilesMetaData.SECURITY_KEY_USER_ALL_ACCESS)).isEmpty();

      QSession adminSession = new QSession()
         .withUser(new QUser().withIdReference("admin-user"))
         .withPermission(DurableJobsTables.PERMISSION_ADMIN)
         .withPermission(UserProfilesMetaData.PERMISSION_ADMIN);
      SessionSecurityKeyProvidersMetaData.applyAll(qInstance, adminSession);
      assertThat(adminSession.getSecurityKeyValues(DurableJobsTables.SECURITY_KEY_USER)).containsExactly("admin-user");
      assertThat(adminSession.getSecurityKeyValues(DurableJobsTables.SECURITY_KEY_USER_ALL_ACCESS)).containsExactly(true);
      assertThat(adminSession.getSecurityKeyValues(UserProfilesMetaData.SECURITY_KEY_USER)).containsExactly("admin-user");
      assertThat(adminSession.getSecurityKeyValues(UserProfilesMetaData.SECURITY_KEY_USER_ALL_ACCESS)).containsExactly(true);
   }



   /*******************************************************************************
    ** Build an unsigned JWT with sub and exp claims for session-resume testing.
    *******************************************************************************/
   private static String unsignedJwt(String sub, long expEpochSeconds)
   {
      Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
      String         header  = encoder.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
      String         payload = encoder.encodeToString(("{\"sub\":\"" + sub + "\",\"exp\":" + expEpochSeconds + "}").getBytes(StandardCharsets.UTF_8));
      return (header + "." + payload + ".");
   }

}
