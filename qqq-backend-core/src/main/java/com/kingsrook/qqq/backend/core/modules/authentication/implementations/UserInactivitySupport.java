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


import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.tables.DeleteAction;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Automatic logoff after user inactivity, for stored OAuth2 sessions.
 **
 ** A request is not a user action: a page that polls, a device that sends
 ** heartbeats or a client that renews its session keeps sending requests with
 ** nobody there.  So the client states, with every request, how long ago it
 ** last saw a user action (a key, a pointer, a touch, a scan), and the server
 ** keeps the latest such time per session.  A request that states nothing does
 ** not count as activity.  Once userInactivityTimeoutSeconds have passed since
 ** the last user action, the next request ends the session, whoever sent it.
 **
 ** The server cannot see a keyboard: it trusts the client's statement, as any
 ** inactivity lock does.  What it guarantees is that a client which only keeps
 ** talking cannot hold a session open.
 *******************************************************************************/
public final class UserInactivitySupport
{
   private static final QLogger LOG = QLogger.getLogger(UserInactivitySupport.class);

   public static final String TABLE_NAME               = "userSessionActivity";
   public static final String SESSION_UUID_FIELD       = "sessionUuid";
   public static final String LAST_USER_ACTIVITY_FIELD = "lastUserActivityAt";

   ///////////////////////////////////////////////////////////////////////////////////////
   // createSession context key: whole seconds since the client last saw a user action //
   ///////////////////////////////////////////////////////////////////////////////////////
   public static final String USER_ACTIVITY_AGE_SECONDS_KEY = "userActivityAgeSeconds";

   ////////////////////////////////////////////////////////////////////////////////////////
   // a later user action is written only when it is this much later than the stored one //
   ////////////////////////////////////////////////////////////////////////////////////////
   static final int WRITE_INTERVAL_SECONDS = 30;



   /*******************************************************************************
    ** not instantiable
    *******************************************************************************/
   private UserInactivitySupport()
   {
   }



   /*******************************************************************************
    ** The instance's user inactivity timeout, or null when it has none.
    *******************************************************************************/
   public static Integer timeoutSeconds(QInstance qInstance)
   {
      if(qInstance != null && qInstance.getAuthentication() instanceof OAuth2AuthenticationMetaData oauth2MetaData)
      {
         return (oauth2MetaData.getUserInactivityTimeoutSeconds());
      }
      return (null);
   }



   /*******************************************************************************
    ** A session was just created by a sign-in, which is a user action.  Must be
    ** called with a system session in context.
    *******************************************************************************/
   static void started(QInstance qInstance, String sessionUuid) throws QException
   {
      if(timeoutSeconds(qInstance) == null || qInstance.getTable(TABLE_NAME) == null)
      {
         return;
      }
      new InsertAction().execute(new InsertInput(TABLE_NAME).withRecord(new QRecord()
         .withValue(SESSION_UUID_FIELD, sessionUuid)
         .withValue(LAST_USER_ACTIVITY_FIELD, Instant.now())));
   }



   /*******************************************************************************
    ** Whether the session's user has been inactive for longer than the timeout,
    ** after taking the client's statement (may be null) into account.  A session
    ** with no recorded user action, or one that cannot be read, is inactive.
    ** Always false for an instance without a timeout.
    *******************************************************************************/
   static boolean isInactive(QInstance qInstance, String sessionUuid, String reportedAgeSeconds)
   {
      Integer timeoutSeconds = timeoutSeconds(qInstance);
      if(timeoutSeconds == null)
      {
         return (false);
      }

      QSession beforeSession = QContext.getQSession();
      try
      {
         QContext.setQSession(new QSystemUserSession());
         QRecord row    = new GetAction().executeForRecord(new GetInput(TABLE_NAME).withUniqueKey(Map.of(SESSION_UUID_FIELD, sessionUuid)));
         Instant stored = row == null ? null : row.getValueInstant(LAST_USER_ACTIVITY_FIELD);
         if(stored == null)
         {
            return (true);
         }

         Instant now      = Instant.now();
         Instant reported = reportedAt(now, reportedAgeSeconds);
         Instant last     = reported != null && reported.isAfter(stored) ? reported : stored;
         if(last.plusSeconds(timeoutSeconds).isBefore(now))
         {
            return (true);
         }

         if(reported != null && reported.isAfter(stored.plusSeconds(WRITE_INTERVAL_SECONDS)))
         {
            new UpdateAction().execute(new UpdateInput(TABLE_NAME).withRecord(new QRecord()
               .withValue("id", row.getValue("id"))
               .withValue(LAST_USER_ACTIVITY_FIELD, reported)));
         }
         return (false);
      }
      catch(Exception e)
      {
         LOG.warn("Could not read a session's user activity - treating it as inactive", logPair("exceptionType", e.getClass().getSimpleName()));
         return (true);
      }
      finally
      {
         QContext.setQSession(beforeSession);
      }
   }



   /*******************************************************************************
    ** The time of the user action the client states: now minus a whole,
    ** non-negative number of seconds.  Anything else states nothing.
    *******************************************************************************/
   static Instant reportedAt(Instant now, String reportedAgeSeconds)
   {
      if(reportedAgeSeconds == null || !reportedAgeSeconds.matches("[0-9]{1,9}"))
      {
         return (null);
      }
      return (now.minusSeconds(Long.parseLong(reportedAgeSeconds)));
   }



   /*******************************************************************************
    ** Forget ended sessions.  Must be called with a system session in context;
    ** a no-op when the instance has no activity table.
    *******************************************************************************/
   public static void forget(QInstance qInstance, Collection<String> sessionUuids) throws QException
   {
      if(qInstance == null || qInstance.getTable(TABLE_NAME) == null || CollectionUtils.nullSafeIsEmpty(sessionUuids))
      {
         return;
      }
      new DeleteAction().execute(new DeleteInput(TABLE_NAME)
         .withQueryFilter(new QQueryFilter(new QFilterCriteria(SESSION_UUID_FIELD, QCriteriaOperator.IN, sessionUuids))));
   }

}
