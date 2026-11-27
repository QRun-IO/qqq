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


import java.util.Map;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.model.UserSession;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** Shared support for minting terminal sessions (server-mediated terminal
 ** login) in the modules that keep sessions in the userSession table (OAuth2,
 ** Auth0): a new row with a new uuid for the approving session's user and
 ** access token.  The approving session's refresh token is never copied, so
 ** the browser's rotating refresh token stays the browser's alone; the
 ** terminal session lasts as long as the copied access token.
 *******************************************************************************/
public final class TerminalSessionSupport
{

   /*******************************************************************************
    ** not instantiable
    *******************************************************************************/
   private TerminalSessionSupport()
   {
   }



   /*******************************************************************************
    ** Insert a new userSession row for the approving session's user and access
    ** token, and return its (new) uuid.
    *******************************************************************************/
   public static String cloneUserSessionRow(QInstance qInstance, QSession approvingSession) throws QAuthenticationException
   {
      if(approvingSession == null || !StringUtils.hasContent(approvingSession.getUuid()) || qInstance.getTable(UserSession.TABLE_NAME) == null)
      {
         throw (new QAuthenticationException("A stored session is required to approve a terminal login."));
      }

      CapturedContext captured = QContext.capture();
      try
      {
         QContext.init(qInstance, new QSystemUserSession());
         QRecord approvingRow = new GetAction().executeForRecord(new GetInput(UserSession.TABLE_NAME)
            .withUniqueKey(Map.of("uuid", approvingSession.getUuid()))
            .withShouldMaskPasswords(false)
            .withShouldOmitHiddenFields(false));
         if(approvingRow == null || !StringUtils.hasContent(approvingRow.getValueString("accessToken")))
         {
            throw (new QAuthenticationException("A stored session is required to approve a terminal login."));
         }

         String newUuid = UUID.randomUUID().toString();
         new InsertAction().execute(new InsertInput(UserSession.TABLE_NAME).withRecordEntity(new UserSession()
            .withUuid(newUuid)
            .withUserId(approvingRow.getValueString("userId"))
            .withAccessToken(approvingRow.getValueString("accessToken"))));
         UserInactivitySupport.started(qInstance, newUuid);
         return (newUuid);
      }
      catch(QAuthenticationException e)
      {
         throw (e);
      }
      catch(QException e)
      {
         throw (new QAuthenticationException("Could not create a terminal session.", e));
      }
      finally
      {
         QContext.init(captured);
      }
   }
}
