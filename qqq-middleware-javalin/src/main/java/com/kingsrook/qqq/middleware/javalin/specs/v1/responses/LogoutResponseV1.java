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

package com.kingsrook.qqq.middleware.javalin.specs.v1.responses;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutData;
import com.kingsrook.qqq.middleware.javalin.executors.io.LogoutOutputInterface;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.ToSchema;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIDescription;


/*******************************************************************************
 ** Response for the logout endpoint: {@code status} (LOGGED_OUT once the server
 ** session is invalidated), the optional identity-provider
 ** {@code endSessionUrl} for a company / switch-user sign-out, and the optional
 ** native {@code nativeLogoutData}.  Null fields are omitted.
 *******************************************************************************/
public class LogoutResponseV1 implements LogoutOutputInterface, ToSchema
{
   @JsonInclude(JsonInclude.Include.NON_NULL)
   @OpenAPIDescription("LOGGED_OUT: the server session is invalidated and cannot be resumed. A failed invalidation is an error response (5xx), never a 200. Since 1.14.0.")
   private String status;

   @JsonInclude(JsonInclude.Include.NON_NULL)
   @OpenAPIDescription("The identity provider's browser logout URL (OIDC RP-Initiated Logout end_session_endpoint with client_id, or Auth0 /v2/logout), carrying the request's validated postLogoutRedirectUri when one was given. Absent when the provider has none or its discovery is unavailable. An app sign-out ignores it; a company / switch-user sign-out sends the browser to it after this response. Never contains secrets or tokens. Since 1.14.0.")
   private String endSessionUrl;

   @JsonInclude(JsonInclude.Include.NON_NULL)
   private NativeSessionLogoutData nativeLogoutData;



   /*******************************************************************************
    ** Getter for status
    *******************************************************************************/
   public String getStatus()
   {
      return (status);
   }



   /*******************************************************************************
    ** Setter for status (set only after authoritative server session invalidation).
    *******************************************************************************/
   @Override
   public void setStatus(String status)
   {
      this.status = status;
   }



   /*******************************************************************************
    ** Fluent setter for status
    *******************************************************************************/
   public LogoutResponseV1 withStatus(String status)
   {
      this.status = status;
      return (this);
   }



   /*******************************************************************************
    ** Getter for endSessionUrl
    *******************************************************************************/
   public String getEndSessionUrl()
   {
      return (endSessionUrl);
   }



   /*******************************************************************************
    ** Setter for endSessionUrl
    *******************************************************************************/
   @Override
   public void setEndSessionUrl(String endSessionUrl)
   {
      this.endSessionUrl = endSessionUrl;
   }



   /*******************************************************************************
    ** Fluent setter for endSessionUrl
    *******************************************************************************/
   public LogoutResponseV1 withEndSessionUrl(String endSessionUrl)
   {
      this.endSessionUrl = endSessionUrl;
      return (this);
   }



   /*******************************************************************************
    ** Deliberate sensitive response, never part of ordinary session metadata.
    *******************************************************************************/
   public NativeSessionLogoutData getNativeLogoutData()
   {
      return (nativeLogoutData);
   }



   /*******************************************************************************
    ** Set only after authoritative local session invalidation.
    *******************************************************************************/
   @Override
   public void setNativeLogoutData(NativeSessionLogoutData nativeLogoutData)
   {
      this.nativeLogoutData = nativeLogoutData;
   }

}
