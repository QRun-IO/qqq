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

package com.kingsrook.qqq.middleware.javalin;


import com.kingsrook.qqq.backend.core.context.RequestIds;
import io.javalin.http.Context;


/*******************************************************************************
 ** Javalin before/after handlers giving every middleware request a correlation
 ** id (see {@link RequestIds}):  a valid incoming X-Request-Id is reused, else
 ** a UUID is generated.  The id is set on the response (so error responses carry
 ** it too), put in the log context while the request runs, carried onto the
 ** request's session (see setupSession), and stored on audits.
 *******************************************************************************/
public final class RequestIdJavalinHandlers
{
   public static final String ATTRIBUTE = "qqq.requestId";



   /*******************************************************************************
    ** Static handlers only.
    *******************************************************************************/
   private RequestIdJavalinHandlers()
   {
   }



   /*******************************************************************************
    ** Before every request: establish its id.
    *******************************************************************************/
   public static void before(Context context)
   {
      String requestId = RequestIds.reuseOrGenerate(context.header(RequestIds.HEADER_NAME));
      context.attribute(ATTRIBUTE, requestId);
      context.header(RequestIds.HEADER_NAME, requestId);
      RequestIds.begin(requestId);
   }



   /*******************************************************************************
    ** After every request: clear the id from this (pooled) thread.
    *******************************************************************************/
   public static void after(Context context)
   {
      RequestIds.clear();
   }



   /*******************************************************************************
    ** The id of the given request (null if the before handler did not run).
    *******************************************************************************/
   public static String get(Context context)
   {
      return (context.attribute(ATTRIBUTE));
   }
}
