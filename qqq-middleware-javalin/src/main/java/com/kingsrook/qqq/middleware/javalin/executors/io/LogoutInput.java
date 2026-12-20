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


/*******************************************************************************
 ** Input for the logout endpoint.
 *******************************************************************************/
public class LogoutInput extends AbstractMiddlewareInput
{
   private String sessionUUID;
   private String nativePostLogoutRedirectUri;
   private String postLogoutRedirectUri;



   /*******************************************************************************
    ** Getter for postLogoutRedirectUri: where the identity provider should send
    ** the browser after a company / switch-user sign-out.  Only ever set after
    ** QJavalinPostLogoutRedirectPolicy allowed it.
    *******************************************************************************/
   public String getPostLogoutRedirectUri()
   {
      return (postLogoutRedirectUri);
   }



   /*******************************************************************************
    ** Setter for postLogoutRedirectUri (already validated; see the getter).
    *******************************************************************************/
   public void setPostLogoutRedirectUri(String postLogoutRedirectUri)
   {
      this.postLogoutRedirectUri = postLogoutRedirectUri;
   }



   /*******************************************************************************
    ** Fluent setter for postLogoutRedirectUri (already validated; see the getter).
    *******************************************************************************/
   public LogoutInput withPostLogoutRedirectUri(String postLogoutRedirectUri)
   {
      this.postLogoutRedirectUri = postLogoutRedirectUri;
      return (this);
   }



   /*******************************************************************************
    ** Only populated after HTTP cookie authentication, never from body identity.
    *******************************************************************************/
   public String getNativePostLogoutRedirectUri()
   {
      return (nativePostLogoutRedirectUri);
   }



   /*******************************************************************************
    ** Setter for the validated optional native callback.
    *******************************************************************************/
   public void setNativePostLogoutRedirectUri(String nativePostLogoutRedirectUri)
   {
      this.nativePostLogoutRedirectUri = nativePostLogoutRedirectUri;
   }



   /*******************************************************************************
    ** Getter for sessionUUID
    *******************************************************************************/
   public String getSessionUUID()
   {
      return (this.sessionUUID);
   }



   /*******************************************************************************
    ** Setter for sessionUUID
    *******************************************************************************/
   public void setSessionUUID(String sessionUUID)
   {
      this.sessionUUID = sessionUUID;
   }



   /*******************************************************************************
    ** Fluent setter for sessionUUID
    *******************************************************************************/
   public LogoutInput withSessionUUID(String sessionUUID)
   {
      this.sessionUUID = sessionUUID;
      return (this);
   }

}
