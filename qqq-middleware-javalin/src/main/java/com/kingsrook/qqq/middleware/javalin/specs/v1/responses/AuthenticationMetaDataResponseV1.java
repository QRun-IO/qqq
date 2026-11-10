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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin.specs.v1.responses;


import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.Auth0AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.branding.QBrandingMetaData;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutSupport;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.middleware.javalin.executors.io.AuthenticationMetaDataOutputInterface;
import com.kingsrook.qqq.middleware.javalin.routeproviders.NextDashboardCspSources;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.SchemaBuilder;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.ToSchema;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIDescription;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIOneOf;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.NativeSessionLogin;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.NativeSessionLogout;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.PublicBranding;
import com.kingsrook.qqq.openapi.model.Schema;


/*******************************************************************************
 **
 *******************************************************************************/
public class AuthenticationMetaDataResponseV1 implements AuthenticationMetaDataOutputInterface, ToSchema
{
   @OpenAPIDescription("""
      Specifier for the type of authentication module being used.

      Frontends should use this value to determine how to prompt the user for authentication credentials.
      In addition, depending on this value, additional properties will be included in this object, as
      may be needed to complete the authorization workflow with the provider (e.g., a baseUrl, clientId,
      and audience for an OAuth type workflow).""")
   private String type;

   @OpenAPIDescription("""
      Unique name for the authentication metaData object within the QInstance.
      """)
   private String name;

   @OpenAPIDescription("""
      Additional values, as determined by the type of authentication provider.
      """)
   @OpenAPIOneOf()
   private Values values;

   @OpenAPIDescription("""
      The application's branding that is safe to show before sign-in (names, logo, icon and accent colors; never
      banners), so a login page can look like the application.  Absent when the instance defines no branding.""")
   private PublicBranding branding;

   @OpenAPIDescription("Optional public CSP source additions for standalone dashboards, derived from configured application features; never a full policy or inline script hashes.")
   private NextDashboardCspSources dashboardCspSources;



   /***************************************************************************
    **
    ***************************************************************************/
   public sealed interface Values permits EmptyValues, Auth0Values, OAuth2Values
   {

   }



   /***************************************************************************
    ** values is one of several shapes, but the empty shape matches any object,
    ** so it is an anyOf (a oneOf would refuse every non-empty values object).
    ***************************************************************************/
   @Override
   public Schema toSchema()
   {
      Schema schema = new SchemaBuilder().classToSchema(getClass());
      Schema values = schema.getProperties() == null ? null : schema.getProperties().get("values");
      if(values != null && values.getOneOf() != null)
      {
         values.setAnyOf(values.getOneOf());
         values.setOneOf(null);
      }
      return (schema);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @OpenAPIDescription("No additional values are used for some authentication providers.")
   public static final class EmptyValues implements Values
   {

   }



   /***************************************************************************
    **
    ***************************************************************************/
   @OpenAPIDescription("Additional values used by the Auth0 type authentication provider.")
   public static final class Auth0Values implements Values
   {
      @OpenAPIDescription("ClientId for auth0")
      private String clientId;

      @OpenAPIDescription("BaseUrl for auth0")
      private String baseUrl;

      @OpenAPIDescription("Audience for auth0")
      private String audience;



      /*******************************************************************************
       ** Getter for clientId
       **
       *******************************************************************************/
      public String getClientId()
      {
         return clientId;
      }



      /*******************************************************************************
       ** Setter for clientId
       **
       *******************************************************************************/
      public void setClientId(String clientId)
      {
         this.clientId = clientId;
      }



      /*******************************************************************************
       ** Fluent setter for clientId
       **
       *******************************************************************************/
      public Auth0Values withClientId(String clientId)
      {
         this.clientId = clientId;
         return (this);
      }



      /*******************************************************************************
       ** Getter for baseUrl
       **
       *******************************************************************************/
      public String getBaseUrl()
      {
         return baseUrl;
      }



      /*******************************************************************************
       ** Setter for baseUrl
       **
       *******************************************************************************/
      public void setBaseUrl(String baseUrl)
      {
         this.baseUrl = baseUrl;
      }



      /*******************************************************************************
       ** Fluent setter for baseUrl
       **
       *******************************************************************************/
      public Auth0Values withBaseUrl(String baseUrl)
      {
         this.baseUrl = baseUrl;
         return (this);
      }



      /*******************************************************************************
       ** Getter for audience
       **
       *******************************************************************************/
      public String getAudience()
      {
         return audience;
      }



      /*******************************************************************************
       ** Setter for audience
       **
       *******************************************************************************/
      public void setAudience(String audience)
      {
         this.audience = audience;
      }



      /*******************************************************************************
       ** Fluent setter for audience
       **
       *******************************************************************************/
      public Auth0Values withAudience(String audience)
      {
         this.audience = audience;
         return (this);
      }

   }



   /***************************************************************************
    **
    ***************************************************************************/
   @OpenAPIDescription("Additional values used by the OAuth2 type authentication provider.")
   public static final class OAuth2Values implements Values
   {
      @OpenAPIDescription("ClientId for OAuth2 provider")
      private String clientId;

      @OpenAPIDescription("BaseUrl for OAuth2 provider")
      private String baseUrl;

      @OpenAPIDescription("OAuth2 scopes to request (space-separated)")
      private String scopes;

      @OpenAPIDescription("The public OAuth2 client for native clients (CLI, TUI, mobile): use it with auth-code + PKCE or the device-authorization grant, then send the access token as Authorization: Bearer. Absent when the app has no native client. Since 1.6.0.")
      private String nativeClientId;

      @OpenAPIDescription("The issuer (OIDC discovery base URL) of nativeClientId, when it differs from baseUrl. Since 1.6.0.")
      private String nativeClientBaseUrl;

      @OpenAPIDescription("True when the server accepts the provider's access tokens as Authorization: Bearer <JWT>. Since 1.6.0.")
      private Boolean bearerTokensAccepted;

      @OpenAPIDescription("Optional configured native browser-to-QQQ cookie-session login policy (1.9.0). Uses clientId/scopes, not nativeClientId. Absent means this flow is unavailable.")
      private NativeSessionLogin nativeSessionLogin;
      private NativeSessionLogout nativeSessionLogout;

      @OpenAPIDescription("Automatic logoff (1.12.0): seconds without a user action after which the server ends a stored session. A client states its user's activity on every request in the X-QQQ-User-Activity-Age header (whole seconds since the last key, pointer, touch or scan); requests without it do not count as activity. Absent means the server has no user inactivity timeout.")
      private Integer userInactivityTimeoutSeconds;



      /*******************************************************************************
       ** Getter for userInactivityTimeoutSeconds
       *******************************************************************************/
      public Integer getUserInactivityTimeoutSeconds()
      {
         return (userInactivityTimeoutSeconds);
      }



      /*******************************************************************************
       ** Setter for userInactivityTimeoutSeconds
       *******************************************************************************/
      public void setUserInactivityTimeoutSeconds(Integer userInactivityTimeoutSeconds)
      {
         this.userInactivityTimeoutSeconds = userInactivityTimeoutSeconds;
      }



      /*******************************************************************************
       ** Optional 1.10 provider logout policy.
       *******************************************************************************/
      public NativeSessionLogout getNativeSessionLogout()
      {
         return (nativeSessionLogout);
      }



      /*******************************************************************************
       ** Setter for nativeSessionLogout.
       *******************************************************************************/
      public void setNativeSessionLogout(NativeSessionLogout nativeSessionLogout)
      {
         this.nativeSessionLogout = nativeSessionLogout;
      }



      /*******************************************************************************
       ** Getter for the configured native cookie-session protocol.
       *******************************************************************************/
      public NativeSessionLogin getNativeSessionLogin()
      {
         return (nativeSessionLogin);
      }



      /*******************************************************************************
       ** Setter for the configured native cookie-session protocol.
       *******************************************************************************/
      public void setNativeSessionLogin(NativeSessionLogin nativeSessionLogin)
      {
         this.nativeSessionLogin = nativeSessionLogin;
      }



      /*******************************************************************************
       ** Getter for clientId
       *******************************************************************************/
      public String getClientId()
      {
         return clientId;
      }



      /*******************************************************************************
       ** Setter for clientId
       *******************************************************************************/
      public void setClientId(String clientId)
      {
         this.clientId = clientId;
      }



      /*******************************************************************************
       ** Fluent setter for clientId
       *******************************************************************************/
      public OAuth2Values withClientId(String clientId)
      {
         this.clientId = clientId;
         return (this);
      }



      /*******************************************************************************
       ** Getter for baseUrl
       *******************************************************************************/
      public String getBaseUrl()
      {
         return baseUrl;
      }



      /*******************************************************************************
       ** Setter for baseUrl
       *******************************************************************************/
      public void setBaseUrl(String baseUrl)
      {
         this.baseUrl = baseUrl;
      }



      /*******************************************************************************
       ** Fluent setter for baseUrl
       *******************************************************************************/
      public OAuth2Values withBaseUrl(String baseUrl)
      {
         this.baseUrl = baseUrl;
         return (this);
      }



      /*******************************************************************************
       ** Getter for scopes
       *******************************************************************************/
      public String getScopes()
      {
         return scopes;
      }



      /*******************************************************************************
       ** Setter for scopes
       *******************************************************************************/
      public void setScopes(String scopes)
      {
         this.scopes = scopes;
      }



      /*******************************************************************************
       ** Fluent setter for scopes
       *******************************************************************************/
      public OAuth2Values withScopes(String scopes)
      {
         this.scopes = scopes;
         return (this);
      }



      /*******************************************************************************
       ** Getter for nativeClientId
       *******************************************************************************/
      public String getNativeClientId()
      {
         return nativeClientId;
      }



      /*******************************************************************************
       ** Setter for nativeClientId
       *******************************************************************************/
      public void setNativeClientId(String nativeClientId)
      {
         this.nativeClientId = nativeClientId;
      }



      /*******************************************************************************
       ** Getter for nativeClientBaseUrl
       *******************************************************************************/
      public String getNativeClientBaseUrl()
      {
         return nativeClientBaseUrl;
      }



      /*******************************************************************************
       ** Setter for nativeClientBaseUrl
       *******************************************************************************/
      public void setNativeClientBaseUrl(String nativeClientBaseUrl)
      {
         this.nativeClientBaseUrl = nativeClientBaseUrl;
      }



      /*******************************************************************************
       ** Getter for bearerTokensAccepted
       *******************************************************************************/
      public Boolean getBearerTokensAccepted()
      {
         return bearerTokensAccepted;
      }



      /*******************************************************************************
       ** Setter for bearerTokensAccepted
       *******************************************************************************/
      public void setBearerTokensAccepted(Boolean bearerTokensAccepted)
      {
         this.bearerTokensAccepted = bearerTokensAccepted;
      }

   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void setAuthenticationMetaData(QAuthenticationMetaData qAuthenticationMetaData)
   {
      setType(qAuthenticationMetaData.getType().name());
      setName(qAuthenticationMetaData.getName());

      if(qAuthenticationMetaData instanceof OAuth2AuthenticationMetaData oauth2MetaData)
      {
         OAuth2Values oauth2Values = new OAuth2Values();
         values = oauth2Values;
         oauth2Values.setClientId(oauth2MetaData.getClientId());
         oauth2Values.setBaseUrl(StringUtils.hasContent(oauth2MetaData.getExternalBaseUrl()) ? oauth2MetaData.getExternalBaseUrl() : oauth2MetaData.getBaseUrl());
         oauth2Values.setScopes(oauth2MetaData.getScopes());
         oauth2Values.setNativeClientId(StringUtils.hasContent(oauth2MetaData.getNativeClientId()) ? oauth2MetaData.getNativeClientId() : null);
         if(StringUtils.hasContent(oauth2MetaData.getNativeClientId()) && StringUtils.hasContent(oauth2MetaData.getNativeClientBaseUrl()))
         {
            oauth2Values.setNativeClientBaseUrl(oauth2MetaData.getNativeClientBaseUrl());
         }
         oauth2Values.setBearerTokensAccepted(Boolean.TRUE.equals(oauth2MetaData.getBearerTokensEnabled()));
         oauth2Values.setUserInactivityTimeoutSeconds(oauth2MetaData.getUserInactivityTimeoutSeconds());
         if(oauth2MetaData.getNativeSessionLogin() != null && oauth2MetaData.getNativeSessionLogin().isValid())
         {
            oauth2Values.setNativeSessionLogin(new NativeSessionLogin().withConfiguration(oauth2MetaData.getNativeSessionLogin()));
         }
         if(QContext.getQInstance() != null && QContext.getQInstance().getAuthentication() == oauth2MetaData
            && NativeSessionLogoutSupport.isConfigured(QContext.getQInstance()))
         {
            oauth2Values.setNativeSessionLogout(new NativeSessionLogout().withConfiguration(oauth2MetaData.getNativeSessionLogout()));
         }
      }
      else if(qAuthenticationMetaData instanceof Auth0AuthenticationMetaData auth0MetaData)
      {
         Auth0Values auth0Values = new Auth0Values();
         values = auth0Values;
         auth0Values.setClientId(auth0MetaData.getClientId());
         auth0Values.setBaseUrl(auth0MetaData.getBaseUrl());
         auth0Values.setAudience(auth0MetaData.getAudience());
      }

      /*
      JSONObject jsonObject = new JSONObject(JsonUtils.toJson(qAuthenticationMetaData));
      for(String key : jsonObject.keySet())
      {
         if("name".equals(key) || "type".equals(key))
         {
            continue;
         }

         if(values == null)
         {
            values = new LinkedHashMap<>();
         }

         Object value = jsonObject.get(key);
         if(value instanceof  Serializable s)
         {
            values.put(key, s);
         }
      }
      */
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void setBranding(QBrandingMetaData branding)
   {
      this.branding = branding == null ? null : new PublicBranding(branding);
   }



   /*******************************************************************************
    ** Getter for branding
    *******************************************************************************/
   public PublicBranding getBranding()
   {
      return (this.branding);
   }



   /*******************************************************************************
    ** Getter for type
    *******************************************************************************/
   public String getType()
   {
      return (this.type);
   }



   /*******************************************************************************
    ** Setter for type
    *******************************************************************************/
   public void setType(String type)
   {
      this.type = type;
   }



   /*******************************************************************************
    ** Fluent setter for type
    *******************************************************************************/
   public AuthenticationMetaDataResponseV1 withType(String type)
   {
      this.type = type;
      return (this);
   }



   /*******************************************************************************
    ** Getter for name
    *******************************************************************************/
   public String getName()
   {
      return (this.name);
   }



   /*******************************************************************************
    ** Setter for name
    *******************************************************************************/
   public void setName(String name)
   {
      this.name = name;
   }



   /*******************************************************************************
    ** Fluent setter for name
    *******************************************************************************/
   public AuthenticationMetaDataResponseV1 withName(String name)
   {
      this.name = name;
      return (this);
   }



   /*******************************************************************************
    ** Getter for values
    *******************************************************************************/
   public Values getValues()
   {
      return (this.values);
   }



   /*******************************************************************************
    ** Setter for values
    *******************************************************************************/
   public void setValues(Values values)
   {
      this.values = values;
   }



   /*******************************************************************************
    ** Fluent setter for values
    *******************************************************************************/
   public AuthenticationMetaDataResponseV1 withValues(Values values)
   {
      this.values = values;
      return (this);
   }


   /*******************************************************************************
    ** Public policy inputs, independent of any individual HTML document.
    *******************************************************************************/
   public NextDashboardCspSources getDashboardCspSources()
   {
      return (dashboardCspSources);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void setDashboardCspSources(NextDashboardCspSources sources)
   {
      dashboardCspSources = sources;
   }
}
