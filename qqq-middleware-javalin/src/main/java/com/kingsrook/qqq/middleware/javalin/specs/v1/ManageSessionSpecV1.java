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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2NativeSessionLoginMetaData;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.collections.MapBuilder;
import com.kingsrook.qqq.middleware.javalin.QJavalinImplementation;
import com.kingsrook.qqq.middleware.javalin.executors.ExecutorSessionUtils;
import com.kingsrook.qqq.middleware.javalin.executors.ManageSessionExecutor;
import com.kingsrook.qqq.middleware.javalin.executors.io.ManageSessionInput;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractMiddlewareVersion;
import com.kingsrook.qqq.middleware.javalin.specs.BasicOperation;
import com.kingsrook.qqq.middleware.javalin.specs.BasicResponse;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.BasicErrorResponseV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.ManageSessionResponseV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.utils.ProcessSpecUtilsV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.utils.TagsV1;
import com.kingsrook.qqq.openapi.model.Content;
import com.kingsrook.qqq.openapi.model.Example;
import com.kingsrook.qqq.openapi.model.HttpMethod;
import com.kingsrook.qqq.openapi.model.In;
import com.kingsrook.qqq.openapi.model.Parameter;
import com.kingsrook.qqq.openapi.model.RequestBody;
import com.kingsrook.qqq.openapi.model.Schema;
import com.kingsrook.qqq.openapi.model.Type;
import io.javalin.http.ContentType;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import org.json.JSONObject;


/*******************************************************************************
 **
 *******************************************************************************/
public class ManageSessionSpecV1 extends AbstractEndpointSpec<ManageSessionInput, ManageSessionResponseV1, ManageSessionExecutor>
{
   private static final String BASIC_PREFIX = "Basic ";

   ////////////////////////////////////////////////////////////////////////////
   // request attributes set by buildInput: the session is resumed from the  //
   // sessionUUID cookie, or a sign-in replaces the browser's session        //
   ////////////////////////////////////////////////////////////////////////////
   private static final String RESUMED_FROM_COOKIE_ATTRIBUTE = "qqq.manageSession.resumedFromCookie";
   private static final String REPLACES_SESSION_ATTRIBUTE    = "qqq.manageSession.replacesSession";


   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public BasicOperation defineBasicOperation()
   {
      return new BasicOperation()
         .withPath("/manageSession")
         .withHttpMethod(HttpMethod.POST)
         .withTag(TagsV1.AUTHENTICATION)
         .withShortSummary("Create a session")
         .withLongDescription("""
            After a frontend authenticates the user as per the requirements of the authentication provider specified by the
            `type` field in the `metaData/authentication` response, data from that authentication provider should be posted
            to this endpoint, to create a session within the QQQ application.

            The response object will include a session identifier (`uuid`) to authenticate the user in subsequent API calls.

            For the `TABLE_BASED` type, send the user's credentials in an `Authorization: Basic` header (base64 of
            `username:password`, UTF-8); the body may be empty (it has no username or password properties).  The
            password is verified against the user table and a session row is stored; a `401` response means the
            credentials were refused.  This works for native (CLI, TUI, mobile) clients as well as browsers: take the
            session's `uuid` from the response (or, when the server sets `HttpOnly` session cookies and so omits it, from
            the `sessionUUID` cookie in `Set-Cookie`), then send it on later calls as `Authorization: Bearer {uuid}`
            (or as the `sessionUUID` cookie).  Do not send the Basic header on every call: each one signs in again.

            To resume the session the browser already holds (for example after a page reload), post an empty object:
            a request with no credentials and no `sessionUUID` resumes the session named by the `sessionUUID` cookie,
            which may be `HttpOnly`.  That response carries the session's `values` but not its `uuid`; a `401`
            response means there is no valid session to resume.""");
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public boolean isSecured()
   {
      return (false);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public ManageSessionResponseV1 serveRequest(AbstractMiddlewareVersion abstractMiddlewareVersion, Context context) throws Exception
   {
      ManageSessionResponseV1 result = super.serveRequest(abstractMiddlewareVersion, context);
      if(result != null)
      {
         String sessionUuid = result.getUuid();
         QJavalinImplementation.setSessionCookie(context, QJavalinImplementation.SESSION_UUID_COOKIE_NAME, sessionUuid);

         ////////////////////////////////////////////////////////////////////////////////
         // secured routes read sessionId before sessionUUID, so a password or OAuth2  //
         // code sign-in also points sessionId (for modules that use it) at the new    //
         // session: a sessionId left from an earlier session (the browser cannot      //
         // clear an HttpOnly cookie) must not shadow it (QRun-IO/qqq#733).            //
         ////////////////////////////////////////////////////////////////////////////////
         if(Boolean.TRUE.equals(context.attribute(REPLACES_SESSION_ATTRIBUTE)) && new QAuthenticationModuleDispatcher().getQModule(qInstance.getAuthentication()).usesSessionIdCookie())
         {
            QJavalinImplementation.setSessionCookie(context, QJavalinImplementation.SESSION_ID_COOKIE_NAME, sessionUuid);
         }
      }
      return (result);
   }



   /***************************************************************************
    ** Do not return the session token when its cookie is HttpOnly, whether
    ** signing in or resuming. A cookie-based resume also omits it in the
    ** readable-cookie mode (QRun-IO/qqq#733).
    ***************************************************************************/
   @Override
   public void handleOutput(Context context, ManageSessionResponseV1 output) throws Exception
   {
      if(QJavalinImplementation.getSessionCookieHttpOnly() || Boolean.TRUE.equals(context.attribute(RESUMED_FROM_COOKIE_ATTRIBUTE)))
      {
         context.result(JsonUtils.toJson(new ManageSessionResponseV1().withValues(output.getValues())));
         return;
      }
      super.handleOutput(context, output);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public RequestBody defineRequestBody()
   {
      return new RequestBody()
         .withRequired(true)
         .withContent(MapBuilder.of(ContentType.JSON, new Content()
            .withSchema(new Schema()
               .withDescription("Data required to create the session.  Specific needs may vary based on the AuthenticationModule type in the QQQ Backend.")
               .withType(Type.OBJECT)
               .withProperty("authenticationFlow", new Schema().withType(Type.STRING)
                  .withEnumValues(List.of(OAuth2NativeSessionLoginMetaData.FLOW))
                  .withDescription("Optional explicit native cookie-session flow (1.9.0). Requires advertised nativeSessionLogin, code, an RFC7636 verifier and an exact configured redirectUri. Cannot be combined with accessToken, sessionUUID, uuid or Authorization. Omit for existing web sign-in and session resume."))
               .withProperty("accessToken", new Schema()
                  .withType(Type.STRING)
                  .withDescription("An access token from a downstream authentication provider (e.g., Auth0), to use as the basis for authentication and authorization."))
               .withProperty("expectedNonce", new Schema()
                  .withType(Type.STRING)
                  .withDescription("Original URL-safe nonce retained by the native browser attempt (16..512 characters). Required for explicit native flow when nonceValidation is REQUIRED; never inferred from the returned token.")
               )
               .withProperty("code", new Schema()
                  .withType(Type.STRING)
                  .withDescription("OAuth2 authorization code, for the backend to exchange with the identity provider (authorization-code + PKCE sign-in).")
               )
               .withProperty("codeVerifier", new Schema()
                  .withType(Type.STRING)
                  .withDescription("PKCE code verifier that goes with `code`.")
               )
               .withProperty("redirectUri", new Schema()
                  .withType(Type.STRING)
                  .withDescription("Redirect URI the authorization `code` was issued to.")
               )
               .withProperty("sessionUUID", new Schema()
                  .withType(Type.STRING)
                  .withDescription("UUID of an existing session, to resume it instead of signing in again.  Omit it (and all credentials) to resume the session named by the sessionUUID cookie.")
               )
            )
         ));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public List<Parameter> defineRequestParameters()
   {
      return List.of(new Parameter()
         .withName("Authorization")
         .withDescription("""
            For `TABLE_BASED` authentication: `Basic ` followed by the base64 encoding of `username:password` (UTF-8),
            to sign in.  Not used by other authentication types.""")
         .withIn(In.HEADER)
         .withSchema(new Schema().withType(Type.STRING))
         .withExample("Basic dXNlcm5hbWU6cGFzc3dvcmQ="));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public ManageSessionInput buildInput(Context context) throws Exception
   {
      if(ExecutorSessionUtils.isBearerAuthorization(context.header("Authorization")))
      {
         throw new QAuthenticationException("Bearer credentials cannot create a stored session.");
      }
      validateNativeRequestBody(context);
      ManageSessionInput manageSessionInput = new ManageSessionInput();
      manageSessionInput.setAuthenticationFlow(getRequestParam(context, "authenticationFlow"));
      manageSessionInput.setExpectedNonce(getRequestParam(context, "expectedNonce"));
      manageSessionInput.setAccessToken(getRequestParam(context, "accessToken"));
      manageSessionInput.setCode(getRequestParam(context, "code"));
      manageSessionInput.setCodeVerifier(getRequestParam(context, "codeVerifier"));
      manageSessionInput.setRedirectUri(getRequestParam(context, "redirectUri"));
      manageSessionInput.setSessionUUID(getRequestParam(context, "sessionUUID"));
      manageSessionInput.setUserActivityAgeSeconds(context.header(ExecutorSessionUtils.USER_ACTIVITY_AGE_HEADER));

      String authorization = context.header("Authorization");
      if(authorization != null && authorization.startsWith(BASIC_PREFIX))
      {
         manageSessionInput.setBasicAuthString(authorization.substring(BASIC_PREFIX.length()).trim());
      }

      if(StringUtils.hasContent(manageSessionInput.getBasicAuthString()) || StringUtils.hasContent(manageSessionInput.getCode()))
      {
         context.attribute(REPLACES_SESSION_ATTRIBUTE, true);
      }

      //////////////////////////////////////////////////////////////////////////////
      // a request with no credentials and no session uuid resumes the session    //
      // named by the sessionUUID cookie, so a dashboard can resume it without    //
      // reading the (HttpOnly) cookie in the browser (QRun-IO/qqq#733)           //
      //////////////////////////////////////////////////////////////////////////////
      boolean namesCredentialsOrSession = StringUtils.hasContent(manageSessionInput.getAccessToken())
         || manageSessionInput.getAuthenticationFlow() != null
         || StringUtils.hasContent(manageSessionInput.getCode())
         || StringUtils.hasContent(manageSessionInput.getCodeVerifier())
         || StringUtils.hasContent(manageSessionInput.getRedirectUri())
         || StringUtils.hasContent(manageSessionInput.getSessionUUID())
         || StringUtils.hasContent(manageSessionInput.getBasicAuthString());
      String cookieSessionUUID = context.cookie(QJavalinImplementation.SESSION_UUID_COOKIE_NAME);
      if(!namesCredentialsOrSession && StringUtils.hasContent(cookieSessionUUID))
      {
         manageSessionInput.setSessionUUID(cookieSessionUUID);
         context.attribute(RESUMED_FROM_COOKIE_ATTRIBUTE, true);
      }

      return (manageSessionInput);
   }



   /*******************************************************************************
    ** Check native-only JSON types and mixed aliases before generic parameter
    ** extraction, which intentionally reads only schema-declared properties.
    *******************************************************************************/
   private void validateNativeRequestBody(Context context) throws QBadRequestException
   {
      JSONObject body = getRequestBodyAsJsonObject(context);
      if(body == null)
      {
         return;
      }
      boolean configuredCallback = false;
      if(com.kingsrook.qqq.backend.core.context.QContext.getQInstance().getAuthentication() instanceof com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData auth
         && auth.getNativeSessionLogin() != null && !auth.getNativeSessionLogin().getNonceValidationOverrides().isEmpty())
      {
         configuredCallback = auth.getNativeSessionLogin().isValid() && body.opt("redirectUri") instanceof String callback
            && auth.getNativeSessionLogin().getRedirectUris().contains(callback);
      }
      if(!body.has("authenticationFlow") && !configuredCallback)
      {
         return;
      }
      for(String field : List.of("authenticationFlow", "code", "codeVerifier", "redirectUri", "expectedNonce"))
      {
         if(body.has(field) && !(body.get(field) instanceof String))
         {
            throw (new QBadRequestException("Native session login fields must be strings."));
         }
      }
      if(context.header("Authorization") != null || body.has("accessToken") || body.has("sessionUUID") || body.has("uuid"))
      {
         throw (new QBadRequestException("Native session login cannot be combined with other credentials."));
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public BasicResponse defineBasicSuccessResponse()
   {
      Map<String, Example> examples = new LinkedHashMap<>();

      examples.put("With no custom values", new Example().withValue(new ManageSessionResponseV1()
         .withUuid(ProcessSpecUtilsV1.EXAMPLE_PROCESS_UUID)
      ));

      examples.put("With custom values", new Example().withValue(new ManageSessionResponseV1()
         .withUuid(ProcessSpecUtilsV1.EXAMPLE_JOB_UUID)
         .withValues(MapBuilder.of(LinkedHashMap<String, Serializable>::new)
            .with("region", "US")
            .with("userCategoryId", 47)
            .build()
         )
      ));

      return new BasicResponse("Successful response - session has been created",
         ManageSessionResponseV1.class.getSimpleName(),
         examples);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public Map<String, Schema> defineComponentSchemas()
   {
      return Map.of(
         ManageSessionResponseV1.class.getSimpleName(), new ManageSessionResponseV1().toSchema(),
         BasicErrorResponseV1.class.getSimpleName(), new BasicErrorResponseV1().toSchema()
      );
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public List<BasicResponse> defineAdditionalBasicResponses()
   {
      Map<String, Example> examples = new LinkedHashMap<>();
      examples.put("Invalid token", new Example().withValue(new BasicErrorResponseV1().withError("Unable to decode access token.")));

      return List.of(
         new BasicResponse(HttpStatus.UNAUTHORIZED,
            "Authentication error - session was not created",
            BasicErrorResponseV1.class.getSimpleName(),
            examples
         )
      );
   }

}
