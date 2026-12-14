/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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


import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutData;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.OAuth2AuthenticationModule;
import com.kingsrook.qqq.backend.core.realtime.RealtimeBus;
import com.kingsrook.qqq.backend.core.realtime.RealtimeMessage;
import com.kingsrook.qqq.middleware.javalin.executors.io.LogoutInput;
import com.kingsrook.qqq.middleware.javalin.executors.io.LogoutOutputInterface;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Executor for the logout endpoint.
 *******************************************************************************/
public class LogoutExecutor extends AbstractMiddlewareExecutor<LogoutInput, LogoutOutputInterface>
{
   private static final QLogger LOG = QLogger.getLogger(LogoutExecutor.class);



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void execute(LogoutInput input, LogoutOutputInterface output) throws QException
   {
      QInstance                       qInstance                       = QContext.getQInstance();
      NativeSessionLogoutData nativeData = null;
      QAuthenticationModuleDispatcher qAuthenticationModuleDispatcher = new QAuthenticationModuleDispatcher();
      if(input.getNativePostLogoutRedirectUri() != null)
      {
         try
         {
            QAuthenticationModuleInterface provider = qAuthenticationModuleDispatcher.getQModule(qInstance.getAuthentication());
            if(provider instanceof OAuth2AuthenticationModule oauth2)
            {
               nativeData = oauth2.prepareNativeLogout(input.getSessionUUID(), input.getNativePostLogoutRedirectUri());
            }
         }
         catch(Exception ignored)
         {
            LOG.info("Native provider logout is unavailable");
         }
      }
      boolean invalidationFailed = false;

      /////////////////////////////////////////////////////////////////////////
      // Call logout on all registered authentication modules.               //
      // This handles multi-auth scenarios (e.g., different OAuth2 providers //
      // for different APIs/route providers). Each module's logout is either //
      // a no-op or performs actual cleanup (delete session, clear cache).   //
      // Using a Set to avoid calling the same module multiple times.        //
      /////////////////////////////////////////////////////////////////////////
      Set<QAuthenticationMetaData> processedAuthMetaData = new HashSet<>();
      Map<AuthScope, QAuthenticationMetaData> scopedProviders = qInstance.getScopedAuthenticationProviders();

      for(QAuthenticationMetaData authMetaData : scopedProviders.values())
      {
         if(processedAuthMetaData.add(authMetaData))
         {
            try
            {
               QAuthenticationModuleInterface authModule = qAuthenticationModuleDispatcher.getQModule(authMetaData);
               authModule.logout(qInstance, input.getSessionUUID());
            }
            catch(Exception e)
            {
               invalidationFailed = true;
               LOG.warn("Error calling logout on auth module", logPair("authName", authMetaData.getName()));
            }
         }
      }
      if(input.getSessionUUID() != null)
      {
         try
         {
            RealtimeBus.get(qInstance).publish(new RealtimeMessage()
               .withChannel("session:" + input.getSessionUUID()).withEvent("session-ended"));
         }
         catch(Exception ignored)
         {
            LOG.warn("Could not publish session-ended notification");
         }
      }
      if(invalidationFailed)
      {
         throw (new QException("Session invalidation failed"));
      }
      output.setNativeLogoutData(nativeData);
      output.setStatus(LogoutOutputInterface.STATUS_LOGGED_OUT);
      output.setEndSessionUrl(getEndSessionUrl(qInstance, qAuthenticationModuleDispatcher, input.getPostLogoutRedirectUri()));
   }



   /*******************************************************************************
    ** The instance authentication provider's browser logout URL, or null when it
    ** has none or it cannot be determined (never fails the logout, which has
    ** already invalidated the session by now).
    *******************************************************************************/
   static String getEndSessionUrl(QInstance qInstance, QAuthenticationModuleDispatcher dispatcher, String postLogoutRedirectUri)
   {
      QAuthenticationMetaData authMetaData = qInstance.getAuthentication();
      if(authMetaData == null)
      {
         return (null);
      }
      try
      {
         return (dispatcher.getQModule(authMetaData).getEndSessionUrl(qInstance, authMetaData, postLogoutRedirectUri));
      }
      catch(Exception e)
      {
         LOG.info("Provider end-session URL is unavailable", logPair("authName", authMetaData.getName()), logPair("exceptionClass", e.getClass().getSimpleName()));
         return (null);
      }
   }

}
