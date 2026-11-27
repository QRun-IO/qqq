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

package com.kingsrook.qqq.backend.core.context;


import java.util.UUID;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import org.apache.logging.log4j.ThreadContext;


/*******************************************************************************
 ** Request correlation ids.  A middleware request gets an id (a valid incoming
 ** X-Request-Id, else a generated UUID), which is echoed on the response, put
 ** in the log4j ThreadContext under {@value #LOG_CONTEXT_KEY} (log pattern
 ** <code>%X{requestId}</code>) while the request runs, and carried on the
 ** QSession, so async jobs and processes the request starts keep it.  Audits
 ** store it, when the audit table has the requestId field.
 *******************************************************************************/
public final class RequestIds
{
   public static final String HEADER_NAME     = "X-Request-Id";
   public static final String LOG_CONTEXT_KEY = "requestId";

   private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._:-]{8,128}");



   /*******************************************************************************
    ** Static utility only.
    *******************************************************************************/
   private RequestIds()
   {
   }



   /*******************************************************************************
    ** Is the given value acceptable as a request id (to reuse from a client)?
    *******************************************************************************/
   public static boolean isValid(String requestId)
   {
      return (requestId != null && VALID.matcher(requestId).matches());
   }



   /*******************************************************************************
    ** The incoming value if it is valid, else a newly generated id.
    *******************************************************************************/
   public static String reuseOrGenerate(String incoming)
   {
      return (isValid(incoming) ? incoming : UUID.randomUUID().toString());
   }



   /*******************************************************************************
    ** Begin a request's id on this thread (log context).
    *******************************************************************************/
   public static void begin(String requestId)
   {
      if(requestId == null)
      {
         ThreadContext.remove(LOG_CONTEXT_KEY);
      }
      else
      {
         ThreadContext.put(LOG_CONTEXT_KEY, requestId);
      }
   }



   /*******************************************************************************
    ** End the request's id on this thread.
    *******************************************************************************/
   public static void clear()
   {
      ThreadContext.remove(LOG_CONTEXT_KEY);
   }



   /*******************************************************************************
    ** The current request id:  this thread's (log context), else the current
    ** session's (e.g., in an async job a request started) - or null.
    *******************************************************************************/
   public static String current()
   {
      String threadValue = ThreadContext.get(LOG_CONTEXT_KEY);
      if(threadValue != null)
      {
         return (threadValue);
      }

      QSession session = QContext.getQSession();
      return (session == null ? null : session.getRequestId());
   }



   /*******************************************************************************
    ** Copy this thread's request id (if any) onto a session, so work run under
    ** that session later (or on other threads) keeps the id.
    *******************************************************************************/
   public static void applyToSession(QSession session)
   {
      String threadValue = ThreadContext.get(LOG_CONTEXT_KEY);
      if(session != null && threadValue != null)
      {
         session.setRequestId(threadValue);
      }
   }
}
