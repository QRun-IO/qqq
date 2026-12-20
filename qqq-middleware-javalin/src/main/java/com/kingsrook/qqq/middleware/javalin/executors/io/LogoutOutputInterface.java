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

package com.kingsrook.qqq.middleware.javalin.executors.io;


import com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutData;


/*******************************************************************************
 ** Output interface for the logout endpoint.
 *******************************************************************************/
public interface LogoutOutputInterface extends AbstractMiddlewareOutputInterface
{
   /*******************************************************************************
    ** The status once the server session is authoritatively invalidated.
    *******************************************************************************/
   String STATUS_LOGGED_OUT = "LOGGED_OUT";



   /*******************************************************************************
    ** Optional sensitive output; legacy implementations need not consume it.
    *******************************************************************************/
   default void setNativeLogoutData(NativeSessionLogoutData data)
   {
   }



   /*******************************************************************************
    ** The outcome: STATUS_LOGGED_OUT once the server session is invalidated.
    ** Legacy implementations need not consume it.
    *******************************************************************************/
   default void setStatus(String status)
   {
   }



   /*******************************************************************************
    ** The identity provider's browser logout URL (OIDC end_session_endpoint or
    ** Auth0 /v2/logout), or null when it has none.  Legacy implementations need
    ** not consume it.
    *******************************************************************************/
   default void setEndSessionUrl(String endSessionUrl)
   {
   }
}
