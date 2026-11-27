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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin.executors;


import java.io.Serializable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.profile.UserProfiles;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2NativeSessionLoginMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.Auth0AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.OAuth2AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.UserInactivitySupport;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.middleware.javalin.executors.io.ManageSessionInput;
import com.kingsrook.qqq.middleware.javalin.executors.io.ManageSessionOutputInterface;


/*******************************************************************************
 **
 *******************************************************************************/
public class ManageSessionExecutor extends AbstractMiddlewareExecutor<ManageSessionInput, ManageSessionOutputInterface>
{

   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void execute(ManageSessionInput input, ManageSessionOutputInterface output) throws QException
   {
      validateNativeSessionLogin(input);
      QAuthenticationModuleDispatcher qAuthenticationModuleDispatcher = new QAuthenticationModuleDispatcher();
      QAuthenticationModuleInterface  authenticationModule            = qAuthenticationModuleDispatcher.getQModule(QContext.getQInstance().getAuthentication());

      Map<String, String> authContext = new HashMap<>();
      authContext.put(Auth0AuthenticationModule.ACCESS_TOKEN_KEY, input.getAccessToken());
      authContext.put(Auth0AuthenticationModule.DO_STORE_USER_SESSION_KEY, "true");

      ////////////////////////////////////////////////////////////////////////////
      // username + password (Authorization: Basic), e.g. for TABLE_BASED auth //
      ////////////////////////////////////////////////////////////////////////////
      if(StringUtils.hasContent(input.getBasicAuthString()))
      {
         authContext.put(Auth0AuthenticationModule.BASIC_AUTH_KEY, input.getBasicAuthString());
      }

      //////////////////////////////////////////////////////////////////////////////////
      // the values the authentication modules read besides the access token: an OAuth2 //
      // code exchange (code, codeVerifier, redirectUri) or resuming a session.        //
      // Only these named values - not arbitrary body keys - reach the module.        //
      //////////////////////////////////////////////////////////////////////////////////
      putIfPresent(authContext, "code", input.getCode());
      putIfPresent(authContext, "codeVerifier", input.getCodeVerifier());
      putIfPresent(authContext, "redirectUri", input.getRedirectUri());
      if(input.getAuthenticationFlow() != null)
      {
         authContext.put(com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutSupport.NATIVE_FLOW_KEY, input.getAuthenticationFlow());
         putIfPresent(authContext, "expectedNonce", input.getExpectedNonce());
      }
      putIfPresent(authContext, "sessionUUID", input.getSessionUUID());
      putIfPresent(authContext, "uuid", input.getSessionUUID());
      putIfPresent(authContext, UserInactivitySupport.USER_ACTIVITY_AGE_SECONDS_KEY, input.getUserActivityAgeSeconds());

      /////////////////////////////////
      // (try to) create the session //
      /////////////////////////////////
      QSession session = authenticationModule.createSession(QContext.getQInstance(), authContext);

      ////////////////////////////////////////////////////////////////////////////
      // a stateless bearer-token session never becomes a cookie session        //
      ////////////////////////////////////////////////////////////////////////////
      refuseBearerSession(session);
      ExecutorSessionUtils.rejectOperationScopeWithoutSpec(session);

      //////////////////
      // build output //
      //////////////////
      output.setUuid(session.getUuid());

      LinkedHashMap<String, Serializable> valuesForFrontend = new LinkedHashMap<>();
      if(session.getValuesForFrontend() != null)
      {
         valuesForFrontend.putAll(session.getValuesForFrontend());
      }
      addProfileValues(valuesForFrontend, session);
      output.setValues(valuesForFrontend);
   }



   /***************************************************************************
    ** Add the user's profile (avatarUrl, displayName) to values.user, when the
    ** application installs profiles (UI API 1.8.0).  The session's own values
    ** are not changed.
    ***************************************************************************/
   private static void addProfileValues(LinkedHashMap<String, Serializable> valuesForFrontend, QSession session)
   {
      Map<String, Serializable> profile = UserProfiles.frontendUserValues(QContext.getQInstance(), session);
      if(profile.isEmpty() && session.getUser() == null)
      {
         return;
      }
      LinkedHashMap<String, Serializable> user = new LinkedHashMap<>();
      if(valuesForFrontend.get("user") instanceof Map<?, ?> existing)
      {
         existing.forEach((key, value) -> user.put(String.valueOf(key), (Serializable) value));
      }
      user.putAll(profile);
      if(session.getUser() != null)
      {
         //////////////////////////////////////////////////////////////////////////////////////
         // the authenticated identity is authoritative: it overwrites any provider-supplied //
         // "id", and is present even when the profile is empty or there are no frontend     //
         // values.  Only the id reference is added - no token, permission or anonymous user. //
         //////////////////////////////////////////////////////////////////////////////////////
         user.put("id", session.getUser().getIdReference());
      }
      valuesForFrontend.put("user", user);
   }



   /***************************************************************************
    ** A stateless bearer-token session never becomes a stored (cookie)
    ** session: that would let a page sign a browser in as the token's owner.
    ***************************************************************************/
   static void refuseBearerSession(QSession session) throws QAuthenticationException
   {
      if(session != null && "true".equals(session.getValue(OAuth2AuthenticationModule.BEARER_SESSION_VALUE_KEY)))
      {
         throw (new QAuthenticationException("Bearer access tokens cannot create a stored session; send them as Authorization: Bearer"));
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static void putIfPresent(Map<String, String> authContext, String key, String value)
   {
      if(value != null)
      {
         authContext.put(key, value);
      }
   }



   /*******************************************************************************
    ** Native opt-in is checked before any provider exchange. Marker-free requests
    ** keep the established web, Auth0, TABLE_BASED and session-resume behavior.
    *******************************************************************************/
   static void validateNativeSessionLogin(ManageSessionInput input) throws QBadRequestException
   {
      if(QContext.getQInstance().getAuthentication() instanceof OAuth2AuthenticationMetaData configured
         && configured.getNativeSessionLogin() != null && !configured.getNativeSessionLogin().getNonceValidationOverrides().isEmpty())
      {
         var policy = configured.getNativeSessionLogin();
         if(!policy.isValid())
         {
            throw new QBadRequestException("Invalid native callback policy.");
         }
         if(input.getAuthenticationFlow() == null && input.getRedirectUri() != null && policy.getRedirectUris().contains(input.getRedirectUri()))
         {
            input.setAuthenticationFlow(OAuth2NativeSessionLoginMetaData.FLOW);
         }
      }
      if(input.getAuthenticationFlow() == null)
      {
         return;
      }
      if(!OAuth2NativeSessionLoginMetaData.FLOW.equals(input.getAuthenticationFlow())
         || !(QContext.getQInstance().getAuthentication() instanceof OAuth2AuthenticationMetaData oauth2)
         || oauth2.getNativeSessionLogin() == null || !oauth2.getNativeSessionLogin().isValid())
      {
         throw (new QBadRequestException("The requested native session login flow is not configured."));
      }
      if(input.getAccessToken() != null || input.getSessionUUID() != null || input.getBasicAuthString() != null
         || !StringUtils.hasContent(input.getCode()) || input.getCodeVerifier() == null
         || !input.getCodeVerifier().matches("[A-Za-z0-9._~-]{43,128}")
         || input.getRedirectUri() == null
         || !oauth2.getNativeSessionLogin().getRedirectUris().contains(input.getRedirectUri()))
      {
         throw (new QBadRequestException("Native session login requires an authorization code, a valid PKCE verifier and an allowed redirect URI, without other credentials."));
      }
      boolean required = oauth2.getNativeSessionLogin().requiresNonceFor(input.getRedirectUri());
      boolean callbackPolicies = !oauth2.getNativeSessionLogin().getNonceValidationOverrides().isEmpty();
      if((required && input.getExpectedNonce() == null)
         || ((required || callbackPolicies) && input.getExpectedNonce() != null && !input.getExpectedNonce().matches("[A-Za-z0-9_-]{16,512}")))
      {
         throw (new QBadRequestException("Native session login requires the original URL-safe nonce."));
      }
   }

}
