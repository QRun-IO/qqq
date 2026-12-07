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

package com.kingsrook.qqq.middleware.javalin.executors;


import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.Map;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.context.RequestIds;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QModuleDispatchException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.ClientChannelsMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.Auth0AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.OAuth2AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.UserInactivitySupport;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.collections.MapBuilder;
import com.kingsrook.qqq.middleware.javalin.QJavalinImplementation;
import com.kingsrook.qqq.middleware.javalin.specs.invoke.UiApiInProcessSessions;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.TableVariant;
import io.javalin.http.Context;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 **
 *******************************************************************************/
public class ExecutorSessionUtils
{
   private static final QLogger LOG = QLogger.getLogger(ExecutorSessionUtils.class);

   public static final int    SESSION_COOKIE_AGE       = 60 * 60 * 24;
   public static final String SESSION_ID_COOKIE_NAME   = "sessionId";
   public static final String CLIENT_CHANNEL_HEADER    = "X-QQQ-Client";
   public static final String USER_ACTIVITY_AGE_HEADER = "X-QQQ-User-Activity-Age";
   public static final String API_KEY_NAME             = "apiKey";



   /*******************************************************************************
    **
    *******************************************************************************/
   public static QSession setupSession(Context context, QInstance qInstance) throws QModuleDispatchException, QAuthenticationException, QBadRequestException, QPermissionDeniedException
   {
      rejectMixedBearerCookies(context);
      QAuthenticationModuleDispatcher qAuthenticationModuleDispatcher = new QAuthenticationModuleDispatcher();
      QAuthenticationModuleInterface  authenticationModule            = qAuthenticationModuleDispatcher.getQModule(qInstance.getAuthentication());

      String inProcessToken = context.header(UiApiInProcessSessions.HEADER);
      try
      {
         /////////////////////////////////////////////////
         // note:  duplicated in QJavalinImplementation //
         /////////////////////////////////////////////////
         QSession session;
         if(inProcessToken != null)
         {
            session = resolveInProcessSession(context.req().getRemoteAddr(), inProcessToken);
         }
         else
         {
            Map<String, String> authenticationContext = new HashMap<>();

            String sessionIdCookieValue     = context.cookie(SESSION_ID_COOKIE_NAME);
            String sessionUuidCookieValue   = context.cookie(Auth0AuthenticationModule.SESSION_UUID_KEY);
            String authorizationHeaderValue = context.header("Authorization");
            String apiKeyHeaderValue        = context.header("x-api-key");
            String codeQueryParamValue      = context.queryParam("code");
            String stateQueryParamValue     = context.queryParam("state");

            if(StringUtils.hasContent(codeQueryParamValue) && StringUtils.hasContent(stateQueryParamValue))
            {
               authenticationContext.put("code", codeQueryParamValue);
               authenticationContext.put("state", stateQueryParamValue);
            }
            else if(StringUtils.hasContent(sessionIdCookieValue))
            {
               ///////////////////////////////////////////////////////
               // sessionId - maybe used by table-based auth module //
               ///////////////////////////////////////////////////////
               authenticationContext.put(SESSION_ID_COOKIE_NAME, sessionIdCookieValue);
            }
            else if(StringUtils.hasContent(sessionUuidCookieValue))
            {
               ///////////////////////////////////////////////////////////////////////////
               // session UUID - known to be used by auth0 module (in aug. 2023 update) //
               ///////////////////////////////////////////////////////////////////////////
               authenticationContext.put(Auth0AuthenticationModule.SESSION_UUID_KEY, sessionUuidCookieValue);
            }
            else if(apiKeyHeaderValue != null)
            {
               /////////////////////////////////////////////////////////////////
               // next, look for an api key header:                           //
               // this will be used to look up auth0 values via an auth table //
               /////////////////////////////////////////////////////////////////
               authenticationContext.put(API_KEY_NAME, apiKeyHeaderValue);
            }
            else if(authorizationHeaderValue != null)
            {
               /////////////////////////////////////////////////////////////////////////////////////////////////
               // second, look for the authorization header:                                                  //
               // either with a "Basic " prefix (for a username:password pair)                                //
               // or with a "Bearer " prefix (for a token that can be handled the same as a sessionId cookie) //
               /////////////////////////////////////////////////////////////////////////////////////////////////
               processAuthorizationValue(authenticationContext, authorizationHeaderValue);
            }
            else
            {
               try
               {
                  //////////////////////////////////////////////////////////////////////
                  // the form-parameter fallback (legacy downloads) never carries a   //
                  // bearer JWT: a form can be posted cross-site, a header cannot     //
                  //////////////////////////////////////////////////////////////////////
                  String authorizationFormValue = context.formParam("Authorization");
                  if(StringUtils.hasContent(authorizationFormValue) && !isBearerJwt(authorizationFormValue))
                  {
                     processAuthorizationValue(authenticationContext, authorizationFormValue);
                  }
               }
               catch(Exception e)
               {
                  LOG.info("Exception looking for Authorization formParam", e);
               }
            }

            ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
            // put the qInstance into context - but no session yet (since, the whole point of this call is to setup the session!) //
            ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
            putUserActivityAge(context, authenticationContext);
            QContext.init(qInstance, null);
            session = authenticationModule.createSession(qInstance, authenticationContext);
         }

         ////////////////////////////////////////////////////////////////////
         // record-lock keys of the core user profile (own row; all rows   //
         // for user_profile_admin), once the module set the permissions   //
         ////////////////////////////////////////////////////////////////////
         com.kingsrook.qqq.backend.core.actions.profile.UserProfiles.applyIfInstalled(qInstance, session);
         QContext.init(qInstance, session, null, null);

         //////////////////////////////////////////////////////////////////////////////////////////////
         // note - QJavalinImplementation did table variants here - but we have a method             //
         // that each executor must call instead, with wherever the tableVariant was in its input... //
         //////////////////////////////////////////////////////////////////////////////////////////////

         /////////////////////////////////////////////////////////////////////////////////
         // refresh cookies only for sessions created by the authentication module    //
         /////////////////////////////////////////////////////////////////////////////////
         /////////////////////////////////////////////////////////////////////////////
         // a bearer-token session (OAuth2 JWT) is stateless - the client sends the //
         // token on each request, so it gets no cookie                             //
         /////////////////////////////////////////////////////////////////////////////
         if(inProcessToken == null && authenticationModule.usesSessionIdCookie() && !isBearerAuthorization(context.header("Authorization"))
            && !"true".equals(session.getValue(OAuth2AuthenticationModule.BEARER_SESSION_VALUE_KEY)))
         {
            QJavalinImplementation.setSessionCookie(context, SESSION_ID_COOKIE_NAME, session.getIdReference());
         }

         setUserTimezoneOffsetMinutesInSession(context, session);
         setUserTimezoneInSession(context, session);
         setClientIpInSession(context, session);
         setClientChannelInSession(context, qInstance, session);
         RequestIds.applyToSession(session);

         return (session);
      }
      catch(QAuthenticationException qae)
      {
         ////////////////////////////////////////////////////////////////////////////////
         // if exception caught, clear out the cookie so the frontend will reauthorize //
         ////////////////////////////////////////////////////////////////////////////////
         if(inProcessToken == null && authenticationModule.usesSessionIdCookie() && !isBearerAuthorization(context.header("Authorization")))
         {
            context.removeCookie(SESSION_ID_COOKIE_NAME);
         }

         throw (qae);
      }
   }



   /*******************************************************************************
    ** Browser cookies must not silently replace a presented bearer credential.
    ** Call before selecting any authentication path, including legacy adapters.
    *******************************************************************************/
   public static void rejectMixedBearerCookies(Context context) throws QPermissionDeniedException
   {
      if(isBearerAuthorization(context.header("Authorization"))
         && (context.cookie(SESSION_ID_COOKIE_NAME) != null || context.cookie(Auth0AuthenticationModule.SESSION_UUID_KEY) != null))
      {
         throw new QPermissionDeniedException("Bearer credentials cannot be combined with session cookies.");
      }
   }



   /*******************************************************************************
    ** Recognize the scheme independently of JWT format or token validity.
    *******************************************************************************/
   public static boolean isBearerAuthorization(String authorization)
   {
      if(authorization == null)
      {
         return (false);
      }
      String value = authorization.strip();
      return (value.equalsIgnoreCase("Bearer") || value.regionMatches(true, 0, "Bearer ", 0, 7));
   }



   /*******************************************************************************
    ** An operation-scoped credential cannot authorize a route without a spec.
    ** Object-only scopes keep their ordinary permissions-based behavior.
    *******************************************************************************/
   public static void rejectOperationScopeWithoutSpec(QSession session) throws QPermissionDeniedException
   {
      if(session != null && session.getCredentialScope() != null
         && (session.getCredentialScope().getOperationIds() != null || session.getCredentialScope().getOperationPathParameters() != null))
      {
         throw new QPermissionDeniedException("This credential requires a documented operation boundary.");
      }
   }



   /*******************************************************************************
    ** What the client states about its user (X-QQQ-User-Activity-Age: whole
    ** seconds since the last user action), for an authentication module with a
    ** user inactivity timeout.  The module validates it; a request without the
    ** header states nothing and does not count as user activity.
    *******************************************************************************/
   public static void putUserActivityAge(Context context, Map<String, String> authenticationContext)
   {
      String age = context.header(USER_ACTIVITY_AGE_HEADER);
      if(age != null)
      {
         authenticationContext.put(UserInactivitySupport.USER_ACTIVITY_AGE_SECONDS_KEY, age.strip());
      }
   }



   /*******************************************************************************
    ** Accept a JVM-local token only from the socket's loopback peer. Forwarded
    ** headers do not establish trust. Invalid tokens never fall back to other auth.
    *******************************************************************************/
   public static QSession resolveInProcessSession(String remoteAddr, String token) throws QAuthenticationException
   {
      try
      {
         if(remoteAddr != null && !remoteAddr.isBlank() && InetAddress.getByName(remoteAddr).isLoopbackAddress())
         {
            return (UiApiInProcessSessions.resolve(token).orElseThrow(() -> new QAuthenticationException("Invalid in-process session")));
         }
      }
      catch(UnknownHostException e)
      {
         throw (new QAuthenticationException("Invalid in-process session"));
      }
      throw (new QAuthenticationException("Invalid in-process session"));
   }



   /*******************************************************************************
    ** The client channel of the request (X-QQQ-Client: channel[/detail]) - set
    ** on the session for every request (null when the header is absent), so a
    ** session object never carries another request's channel.  The channel must
    ** be allowed by ClientChannelsMetaData (else 400).  Attribution only: the
    ** actor is the authenticated user, and a channel can only be denied things.
    *******************************************************************************/
   static void setClientChannelInSession(Context context, QInstance qInstance, QSession session) throws QBadRequestException
   {
      //////////////////////////////////////////////////////////////////////////
      // a scoped credential (e.g. an access token) is always token:<id> - a  //
      // request cannot relabel it                                            //
      //////////////////////////////////////////////////////////////////////////
      if(session.getCredentialScope() != null)
      {
         session.setClientChannel(session.getCredentialScope().getClientChannel());
         return;
      }

      String header = context.header(CLIENT_CHANNEL_HEADER);
      if(!StringUtils.hasContent(header))
      {
         session.setClientChannel(null);
         return;
      }

      String value = header.strip();
      String name  = ClientChannelsMetaData.channelName(value);
      if(value.length() > 200 || !ClientChannelsMetaData.of(qInstance).isAllowedChannel(name))
      {
         throw (new QBadRequestException("Unknown client channel in " + CLIENT_CHANNEL_HEADER + ": " + name));
      }
      session.setClientChannel(value);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   static void processAuthorizationValue(Map<String, String> authenticationContext, String authorizationHeaderValue)
   {
      //////////////////////////////////////////////////////////////////////
      // auth schemes are case-insensitive (RFC 9110); never log the value //
      //////////////////////////////////////////////////////////////////////
      String value  = authorizationHeaderValue.strip();
      int    space  = value.indexOf(' ');
      String scheme = space < 0 ? value : value.substring(0, space);
      String rest   = space < 0 ? "" : value.substring(space + 1).strip();
      if("basic".equalsIgnoreCase(scheme))
      {
         authenticationContext.put(Auth0AuthenticationModule.BASIC_AUTH_KEY, rest);
      }
      else if("bearer".equalsIgnoreCase(scheme))
      {
         authenticationContext.put(Auth0AuthenticationModule.ACCESS_TOKEN_KEY, rest);
      }
      else
      {
         LOG.debug("Authorization value did not use the Basic or Bearer scheme", logPair("scheme", scheme.length() > 20 ? scheme.substring(0, 20) : scheme));
      }
   }



   /*******************************************************************************
    ** A Bearer authorization value carrying a JWT (three dot-separated parts).
    *******************************************************************************/
   static boolean isBearerJwt(String authorizationValue)
   {
      String value = authorizationValue.strip();
      return (value.regionMatches(true, 0, "bearer ", 0, 7) && value.substring(7).strip().chars().filter(c -> c == '.').count() == 2);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void setUserTimezoneOffsetMinutesInSession(Context context, QSession session)
   {
      String userTimezoneOffsetMinutes = context.header("X-QQQ-UserTimezoneOffsetMinutes");
      if(StringUtils.hasContent(userTimezoneOffsetMinutes))
      {
         try
         {
            ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
            // even though we're putting it in the session as a string, go through parse int, to make sure it's a valid int. //
            ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
            session.setValue(QSession.VALUE_KEY_USER_TIMEZONE_OFFSET_MINUTES, String.valueOf(Integer.parseInt(userTimezoneOffsetMinutes)));
         }
         catch(Exception e)
         {
            LOG.debug("Received non-integer value for X-QQQ-UserTimezoneOffsetMinutes header: " + userTimezoneOffsetMinutes);
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void setUserTimezoneInSession(Context context, QSession session)
   {
      String userTimezone = context.header("X-QQQ-UserTimezone");
      if(StringUtils.hasContent(userTimezone))
      {
         session.setValue(QSession.VALUE_KEY_USER_TIMEZONE, userTimezone);
      }
   }



   /*******************************************************************************
    ** Server-derived client IP address from the servlet request (respecting
    ** Jetty's ForwardedRequestCustomizer when configured, and ignoring raw
    ** X-Forwarded-For headers otherwise).
    *******************************************************************************/
   public static String resolveClientIp(Context context)
   {
      if(context == null)
      {
         return (null);
      }
      String remoteIp = context.ip();
      return (StringUtils.hasContent(remoteIp) ? remoteIp.trim() : null);
   }



   /*******************************************************************************
    ** Record the server-derived client IP on the request's session (clearing any
    ** stale value when none is available).
    *******************************************************************************/
   public static void setClientIpInSession(Context context, QSession session)
   {
      if(session == null)
      {
         return;
      }
      String clientIp = resolveClientIp(context);
      if(clientIp != null)
      {
         session.setValue(QSession.CLIENT_IP_KEY, clientIp);
      }
      else
      {
         session.removeValue(QSession.CLIENT_IP_KEY);
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public static void setTableVariantInSession(TableVariant tableVariant)
   {
      if(tableVariant != null && StringUtils.hasContent(tableVariant.getType()) && StringUtils.hasContent(tableVariant.getId()))
      {
         QContext.getQSession().setBackendVariants(MapBuilder.of(tableVariant.getType(), tableVariant.getId()));
      }
   }
}
