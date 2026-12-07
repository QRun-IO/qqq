/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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


import java.io.Serializable;
import java.util.Map;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.actions.customizers.QCodeLoader;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.serviceidentity.LocalServiceIdentityProvider;
import com.kingsrook.qqq.backend.core.serviceidentity.QServiceIdentityProviderInterface;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 **
 *******************************************************************************/
public class MockAuthenticationModule implements QAuthenticationModuleInterface
{
   private static final QLogger logger         = QLogger.getLogger(MockAuthenticationModule.class);
   private static final int     USER_ID_MODULO = 10_000;

   //////////////////////////////////////////////////////////////////////////////////
   // do not use this var directly - rather - always call the getCustomizer method //
   //////////////////////////////////////////////////////////////////////////////////
   private QAuthenticationModuleCustomizerInterface _customizer                = null;
   private boolean                                  customizerHasBeenRequested = false;



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public QSession createSession(QInstance qInstance, Map<String, String> context) throws QAuthenticationException
   {
      if("Deny".equalsIgnoreCase(context.get("accessToken")))
      {
         throw (new QAuthenticationException("Access denied (per accessToken requesting as such)"));
      }

      ////////////////////////////////////////////////////////////////////////////////
      // resume the session the caller names - by the sessionId cookie, by the      //
      // sessionUUID cookie (which manageSession sets, and which the in-process UI  //
      // API invoker forwards), or by a bearer access token (the same uuid sent as  //
      // Authorization: Bearer) - so a session keeps its uuid and user across       //
      // calls, and process state owned by the session can be resumed by it.       //
      ////////////////////////////////////////////////////////////////////////////////
      String sessionUuid = StringUtils.hasContent(context.get("sessionId")) ? context.get("sessionId") : context.get("sessionUUID");
      if(!StringUtils.hasContent(sessionUuid))
      {
         sessionUuid = context.get("accessToken");
      }

      QUser qUser = new QUser();
      long  userNumber = StringUtils.hasContent(sessionUuid) ? Math.floorMod(sessionUuid.hashCode(), USER_ID_MODULO) : (System.currentTimeMillis() % USER_ID_MODULO);
      qUser.setIdReference("User:" + userNumber);
      qUser.setFullName("John Smith");

      QSession qSession = new QSession();
      if(StringUtils.hasContent(sessionUuid))
      {
         qSession.setUuid(sessionUuid);
      }
      qSession.setIdReference(qSession.getUuid());
      qSession.setUser(qUser);

      if(getCustomizer() != null)
      {
         getCustomizer().customizeSession(qInstance, qSession, Map.of());
      }
      applySessionSecurityKeyProviders(qInstance, qSession);

      return (qSession);
   }



   /*******************************************************************************
    ** Establish automation grants through the owner's configured session customizer.
    *******************************************************************************/
   @Override
   public QSession createAutomatedSessionForUser(QInstance qInstance, Serializable userId) throws QAuthenticationException
   {
      QSession session = QAuthenticationModuleInterface.super.createAutomatedSessionForUser(qInstance, userId);
      if(getCustomizer() != null)
      {
         getCustomizer().customizeAutomatedSessionForUser(qInstance, session, userId);
      }
      applySessionSecurityKeyProviders(qInstance, session);
      return session;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void applySessionSecurityKeyProviders(QInstance qInstance, QSession qSession)
   {
      SessionSecurityKeyProvidersMetaData providers = SessionSecurityKeyProvidersMetaData.of(qInstance);
      if(providers != null && providers.hasProviders())
      {
         QInstance beforeInstance = QContext.getQInstance();
         QSession  beforeSession  = QContext.getQSession();
         try
         {
            QContext.setQInstance(qInstance);
            QContext.setQSession(qSession);
            SessionSecurityKeyProvidersMetaData.applyAll(qInstance, qSession);
         }
         finally
         {
            QContext.setQInstance(beforeInstance);
            QContext.setQSession(beforeSession);
         }
      }
   }



   /*******************************************************************************
    ** Keep development sessions stable across browser requests.
    *******************************************************************************/
   @Override
   public boolean usesSessionIdCookie()
   {
      return true;
   }



   /*******************************************************************************
    ** Local service principals: exactly their declared local permissions and
    ** keys (docs/SERVICE-IDENTITY.md section 4.4).
    *******************************************************************************/
   @Override
   public QServiceIdentityProviderInterface getServiceIdentityProvider()
   {
      return (new LocalServiceIdentityProvider());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public boolean isSessionValid(QInstance instance, QSession session)
   {
      if(session == null)
      {
         logger.info("Session is null, which is not valid.");
         return (false);
      }

      if(session.getValue("isInvalid") != null)
      {
         logger.info("Session contains the valid 'isInvalid', which is not valid.");
         return (false);
      }

      return (true);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public String getLoginRedirectUrl(String originalUrl)
   {
      return originalUrl + "?createMockSession=true";
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QAuthenticationModuleCustomizerInterface getCustomizer()
   {
      try
      {
         if(!customizerHasBeenRequested)
         {
            customizerHasBeenRequested = true;

            QAuthenticationMetaData metaData = QContext.getQInstance().getAuthentication();

            if(metaData.getCustomizer() != null)
            {
               _customizer = QCodeLoader.getAdHoc(QAuthenticationModuleCustomizerInterface.class, metaData.getCustomizer());
            }
         }

         return (_customizer);
      }
      catch(Exception e)
      {
         logger.warn("Error getting customizer.", e);
         return (null);
      }
   }



   /*******************************************************************************
    ** Server-mediated terminal login: a new mock session with its own uuid.
    *******************************************************************************/
   @Override
   public QSession createTerminalSession(QInstance qInstance, QSession approvingSession) throws QAuthenticationException
   {
      return (createSession(qInstance, Map.of("sessionUUID", UUID.randomUUID().toString())));
   }

}
