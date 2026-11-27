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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QNotFoundException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.exceptions.QTooManyRequestsException;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.ClientChannelsMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleInterface;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.Auth0AuthenticationModule;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.OAuth2AuthenticationModule;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.middleware.javalin.executors.AbstractMiddlewareExecutor;
import com.kingsrook.qqq.middleware.javalin.executors.ExecutorSessionUtils;
import com.kingsrook.qqq.middleware.javalin.executors.io.AbstractMiddlewareInput;
import com.kingsrook.qqq.middleware.javalin.executors.io.AbstractMiddlewareOutputInterface;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractMiddlewareVersion;
import com.kingsrook.qqq.middleware.javalin.specs.BasicOperation;
import com.kingsrook.qqq.middleware.javalin.specs.BasicResponse;
import com.kingsrook.qqq.middleware.javalin.specs.invoke.UiApiInProcessSessions;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.BasicErrorResponseV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.utils.TagsV1;
import com.kingsrook.qqq.middleware.javalin.terminallogin.TerminalLoginStore;
import com.kingsrook.qqq.openapi.model.Content;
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
 ** Server-mediated terminal login (UI API 1.13.0, feature `terminalLogin`):
 ** a CLI or TUI signs in through the browser with no extra identity provider
 ** client, redirect URI or configuration.  The terminal starts a challenge
 ** (POST /terminalLogin), shows its user code and verification URL, and polls
 ** (POST /terminalLogin/poll) with its poll token and PKCE verifier.  In the
 ** browser the user confirms the code: the Next UI signs in as usual and
 ** completes the challenge with its own authorization code (POST
 ** /terminalLogin/complete), which creates a new, independent session for the
 ** terminal without touching the browser's; other dashboards approve from an
 ** existing session (POST /terminalLogin/approve, or the built-in page at GET
 ** /terminalLogin/authorize).
 *******************************************************************************/
public final class TerminalLoginSpecsV1
{
   public static final String APPROVE_HEADER = "X-QQQ-Terminal-Approve";

   private static final String START_REQUEST    = "TerminalLoginStartRequestV1";
   private static final String START_RESPONSE   = "TerminalLoginStartResponseV1";
   private static final String LOOKUP_RESPONSE  = "TerminalLoginLookupResponseV1";
   private static final String COMPLETE_REQUEST = "TerminalLoginCompleteRequestV1";
   private static final String USER_CODE_REQUEST = "TerminalLoginUserCodeRequestV1";
   private static final String POLL_REQUEST     = "TerminalLoginPollRequestV1";
   private static final String STATUS_RESPONSE  = "TerminalLoginStatusResponseV1";
   private static final String USER             = "TerminalLoginUserV1";
   private static final String ERROR            = BasicErrorResponseV1.class.getSimpleName();

   private static final Pattern HOST_PATTERN = Pattern.compile("[A-Za-z0-9.\\-]{1,253}(:[0-9]{1,5})?|\\[[0-9A-Fa-f:.]{2,45}](:[0-9]{1,5})?");

   private static final List<String> USER_KEYS = List.of("name", "email", "username", "displayName");

   private static final SecureRandom RANDOM = new SecureRandom();



   /*******************************************************************************
    ** not instantiable
    *******************************************************************************/
   private TerminalLoginSpecsV1()
   {
   }



   /*******************************************************************************
    ** The terminal login operations, in registration order.
    *******************************************************************************/
   public static List<AbstractEndpointSpec<?, ?, ?>> all()
   {
      return (List.of(new Start(), new Lookup(), new Complete(), new Approve(), new Deny(), new Poll(), new Authorize()));
   }



   /*******************************************************************************
    ** Base for the terminal login operations: answered directly (no executor),
    ** never cached, 404 while the feature is off, rate limited per client.
    *******************************************************************************/
   public abstract static class Base extends AbstractEndpointSpec<AbstractMiddlewareInput, AbstractMiddlewareOutputInterface, AbstractMiddlewareExecutor<AbstractMiddlewareInput, AbstractMiddlewareOutputInterface>>
   {

      /*******************************************************************************
       ** The rate-limited action of this operation.
       *******************************************************************************/
      protected abstract TerminalLoginStore.Action action();



      /*******************************************************************************
       ** Answer the request (QContext is set up).
       *******************************************************************************/
      protected abstract void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception;



      /*******************************************************************************
       ** Checks before any session is set up (e.g., CSRF headers).
       *******************************************************************************/
      protected void beforeSession(Context context) throws Exception
      {
      }



      /*******************************************************************************
       ** Unsecured unless overridden.
       *******************************************************************************/
      @Override
      public boolean isSecured()
      {
         return (false);
      }



      /*******************************************************************************
       ** No input: serveRequest is overridden.
       *******************************************************************************/
      @Override
      public AbstractMiddlewareInput buildInput(Context context)
      {
         return (null);
      }



      /*******************************************************************************
       ** Answer directly.
       *******************************************************************************/
      @Override
      public AbstractMiddlewareOutputInterface serveRequest(AbstractMiddlewareVersion version, Context context) throws Exception
      {
         try
         {
            context.header("Cache-Control", "no-store");
            if(!TerminalLoginStore.isEnabled())
            {
               throw (new QNotFoundException("Terminal login is not enabled."));
            }

            TerminalLoginStore store = TerminalLoginStore.getInstance();
            if(!store.allow(clientKey(context), action()))
            {
               throw (new QTooManyRequestsException("Too many terminal login requests; try again shortly."));
            }

            ExecutorSessionUtils.rejectMixedBearerCookies(context);
            beforeSession(context);
            if(isSecured())
            {
               ExecutorSessionUtils.setupSession(context, qInstance);
            }
            else
            {
               QContext.setQInstance(qInstance);
            }
            checkCredentialScopeOperation(context);
            version.preExecute(context);

            handle(version, context, store);
         }
         catch(Exception e)
         {
            handleException(context, e);
         }
         finally
         {
            QContext.clear();
         }
         return (null);
      }



      /*******************************************************************************
       ** The documented error responses.
       *******************************************************************************/
      protected static BasicResponse error(HttpStatus status, String description)
      {
         return (new BasicResponse(status, description, ERROR));
      }
   }



   /*******************************************************************************
    ** POST /terminalLogin: start a terminal login.
    *******************************************************************************/
   public static class Start extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.START);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin")
            .withHttpMethod(HttpMethod.POST)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Start a terminal login")
            .withLongDescription("""
               Starts a server-mediated terminal login (feature `terminalLogin`, since 1.13.0) for a CLI or TUI: no
               identity provider client, redirect URI or configuration of its own is needed.  Send a PKCE S256
               `codeChallenge` (base64url SHA-256 of a 43-128 character verifier the terminal keeps secret).  Show the
               user the `userCode` and `verificationUrl` (`verificationPath` on this server), then poll POST
               /terminalLogin/poll every `interval` seconds with the `pollToken` and the verifier.  A login expires
               after `expiresIn` seconds.  `clientName` and `clientHost` (up to 64 printable characters) are shown to
               the user approving it.  Unauthenticated; a client channel (`X-QQQ-Client`) the application disallows is
               refused (403).  Never cached."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public RequestBody defineRequestBody()
      {
         return (jsonBody(START_REQUEST));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(START_REQUEST, new Schema().withType(Type.OBJECT).withDescription("A terminal login to start.")
            .withProperty("codeChallenge", string("PKCE S256 code challenge: base64url (no padding) SHA-256 of the terminal's code verifier; 43-128 characters."))
            .withProperty("codeChallengeMethod", new Schema().withType(Type.STRING).withEnumValues(List.of("S256")).withDescription("Must be S256."))
            .withProperty("clientName", string("Optional name of the terminal application (e.g. qctl), shown to the approving user; up to 64 printable characters."))
            .withProperty("clientHost", string("Optional host name of the terminal, shown to the approving user; up to 64 printable characters.")));
         rs.put(START_RESPONSE, new Schema().withType(Type.OBJECT).withDescription("A started terminal login.")
            .withProperty("pollToken", string("Secret the terminal polls with; never show or log it."))
            .withProperty("userCode", string("Code the user confirms in the browser, XXXX-XXXX."))
            .withProperty("verificationPath", string("Path on this server where the user approves the login (the Next UI's /terminal-login, else the built-in page)."))
            .withProperty("verificationUrl", string("verificationPath as a full URL, from the request's origin."))
            .withProperty("expiresIn", new Schema().withType(Type.INTEGER).withDescription("Seconds until the login expires (300)."))
            .withProperty("interval", new Schema().withType(Type.INTEGER).withDescription("Seconds to wait between polls (2).")));
         rs.put(ERROR, new BasicErrorResponseV1().toSchema());
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The started login.", START_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.BAD_REQUEST, "Missing or invalid codeChallenge or codeChallengeMethod."),
            error(HttpStatus.FORBIDDEN, "The client channel is not allowed."),
            error(HttpStatus.NOT_FOUND, "Terminal login is not enabled."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         JSONObject body                = readBody(context);
         String     codeChallenge       = stringField(body, "codeChallenge");
         String     codeChallengeMethod = stringField(body, "codeChallengeMethod");
         if(!TerminalLoginStore.isValidCodeChallenge(codeChallenge) || !"S256".equals(codeChallengeMethod))
         {
            throw (new QBadRequestException("Send a PKCE codeChallenge (43-128 base64url characters) with codeChallengeMethod S256."));
         }

         String clientChannel = context.header(ExecutorSessionUtils.CLIENT_CHANNEL_HEADER);
         if(clientChannel != null)
         {
            if(clientChannel.length() > 200 || !ClientChannelsMetaData.of(qInstance).isAllowedChannel(ClientChannelsMetaData.channelName(clientChannel)))
            {
               throw (new QPermissionDeniedException("This client channel is not allowed."));
            }
            clientChannel = TerminalLoginStore.sanitizeLabel(clientChannel);
         }

         TerminalLoginStore.Started started = store.start(codeChallenge,
            TerminalLoginStore.sanitizeLabel(stringField(body, "clientName")),
            TerminalLoginStore.sanitizeLabel(stringField(body, "clientHost")),
            clientChannel);

         String encodedCode      = URLEncoder.encode(started.userCode(), StandardCharsets.UTF_8);
         String verificationPath = TerminalLoginStore.isServeFrontendNext()
            ? "/terminal-login?code=" + encodedCode
            : ("/qqq/" + version.getVersionBasePath() + "/terminalLogin/authorize").replaceAll("/+", "/") + "?code=" + encodedCode;

         Map<String, Serializable> rs = new LinkedHashMap<>();
         rs.put("pollToken", started.pollToken());
         rs.put("userCode", started.userCode());
         rs.put("verificationPath", verificationPath);
         rs.put("verificationUrl", origin(context) + verificationPath);
         rs.put("expiresIn", started.expiresIn());
         rs.put("interval", started.interval());
         respondJson(context, rs);
      }
   }



   /*******************************************************************************
    ** GET /terminalLogin/lookup: describe a pending login, for the page that
    ** asks the user to confirm it.
    *******************************************************************************/
   public static class Lookup extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.LOOKUP);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/lookup")
            .withHttpMethod(HttpMethod.GET)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Look up a terminal login")
            .withLongDescription("""
               The pending terminal login with this user code (case, spaces and hyphens ignored): the terminal's name,
               host and client channel, for the user to confirm before approving.  404 when the code is unknown, no
               longer pending or expired; repeated misses are refused (429).  Never returns the poll token or a
               session.  Unauthenticated; never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<Parameter> defineRequestParameters()
      {
         return (List.of(new Parameter().withName("userCode").withIn(In.QUERY).withRequired(true)
            .withDescription("The user code, XXXX-XXXX.").withSchema(new Schema().withType(Type.STRING)).withExample("ABCD-EFGH")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(LOOKUP_RESPONSE, new Schema().withType(Type.OBJECT).withDescription("A pending terminal login.")
            .withProperty("status", new Schema().withType(Type.STRING).withEnumValues(List.of("PENDING")).withDescription("Always PENDING."))
            .withProperty("userCode", string("The user code, XXXX-XXXX."))
            .withProperty("clientName", string("Name of the terminal application, when it gave one."))
            .withProperty("clientHost", string("Host name of the terminal, when it gave one."))
            .withProperty("clientChannel", string("The terminal's client channel (X-QQQ-Client), when it sent one."))
            .withProperty("expiresIn", new Schema().withType(Type.INTEGER).withDescription("Seconds until the login expires.")));
         rs.put(ERROR, new BasicErrorResponseV1().toSchema());
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The pending login.", LOOKUP_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.NOT_FOUND, "No pending login has this code (or terminal login is not enabled)."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests or failed lookups from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         TerminalLoginStore.Challenge challenge = requirePending(context, store, context.queryParam("userCode"));

         Map<String, Serializable> rs = new LinkedHashMap<>();
         rs.put("status", TerminalLoginStore.Status.PENDING.name());
         rs.put("userCode", challenge.getFormattedUserCode());
         putIfNotNull(rs, "clientName", challenge.getClientName());
         putIfNotNull(rs, "clientHost", challenge.getClientHost());
         putIfNotNull(rs, "clientChannel", challenge.getClientChannel());
         rs.put("expiresIn", store.expiresIn(challenge));
         respondJson(context, rs);
      }
   }



   /*******************************************************************************
    ** POST /terminalLogin/complete: approve a login with the browser's own
    ** identity provider credentials, creating a new session for the terminal.
    *******************************************************************************/
   public static class Complete extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.COMPLETE);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/complete")
            .withHttpMethod(HttpMethod.POST)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Complete a terminal login")
            .withLongDescription("""
               Approves the pending terminal login with this user code using a fresh sign-in by the browser: for
               `OAUTH2` an authorization `code` with its PKCE `codeVerifier` and the `redirectUri` it was issued to (the
               web client's own redirect URI: no other is needed); for `AUTH_0` an `accessToken`.  The server creates a
               new, independent session for the terminal (with its own stored session and, for OAUTH2, its own refresh
               token) and sets no cookie, so the browser's own session is untouched.  Other authentication types use
               POST /terminalLogin/approve.  400 for a bad payload, 401 when the provider refuses the credentials, 404
               when the code is unknown, no longer pending or expired.  Unauthenticated; never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public RequestBody defineRequestBody()
      {
         return (jsonBody(COMPLETE_REQUEST));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(COMPLETE_REQUEST, new Schema().withType(Type.OBJECT).withDescription("A fresh sign-in that approves a terminal login.")
            .withProperty("userCode", string("The user code, XXXX-XXXX."))
            .withProperty("code", string("OAUTH2: the authorization code."))
            .withProperty("codeVerifier", string("OAUTH2: the PKCE code verifier that goes with code."))
            .withProperty("redirectUri", string("OAUTH2: the redirect URI the code was issued to."))
            .withProperty("accessToken", string("AUTH_0: the access token.")));
         putStatusSchemas(rs);
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The login is approved: status APPROVED and the signed-in user.", STATUS_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.BAD_REQUEST, "Bad payload, or this authentication type approves with POST /terminalLogin/approve."),
            error(HttpStatus.UNAUTHORIZED, "The identity provider refused the credentials."),
            error(HttpStatus.NOT_FOUND, "No pending login has this code (or terminal login is not enabled)."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         JSONObject body     = readBody(context);
         String     userCode = requiredUserCode(body);

         QAuthenticationType type        = qInstance.getAuthentication() == null ? null : qInstance.getAuthentication().getType();
         Map<String, String> authContext = new HashMap<>();
         if(type == QAuthenticationType.OAUTH2)
         {
            String code         = stringField(body, "code");
            String codeVerifier = stringField(body, "codeVerifier");
            String redirectUri  = stringField(body, "redirectUri");
            if(code == null || code.isBlank() || !TerminalLoginStore.isValidCodeVerifier(codeVerifier) || redirectUri == null || redirectUri.isBlank())
            {
               throw (new QBadRequestException("Send code, codeVerifier and redirectUri."));
            }
            authContext.put("code", code);
            authContext.put("codeVerifier", codeVerifier);
            authContext.put("redirectUri", redirectUri);
         }
         else if(type == QAuthenticationType.AUTH_0)
         {
            String accessToken = stringField(body, "accessToken");
            if(accessToken == null || accessToken.isBlank())
            {
               throw (new QBadRequestException("Send accessToken."));
            }
            authContext.put(Auth0AuthenticationModule.ACCESS_TOKEN_KEY, accessToken);
            authContext.put(Auth0AuthenticationModule.DO_STORE_USER_SESSION_KEY, "true");
         }
         else
         {
            throw (new QBadRequestException("This server approves terminal logins with POST /terminalLogin/approve."));
         }

         /////////////////////////////////////////////////////////////////
         // check the code first, so a dead code costs no provider call //
         /////////////////////////////////////////////////////////////////
         requirePending(context, store, userCode);

         QAuthenticationModuleInterface module  = new QAuthenticationModuleDispatcher().getQModule(qInstance.getAuthentication());
         QSession                       session = module.createSession(qInstance, authContext);
         if(session == null || session.getUuid() == null || "true".equals(session.getValue(OAuth2AuthenticationModule.BEARER_SESSION_VALUE_KEY)))
         {
            throw (new QAuthenticationException("Could not create a session."));
         }

         approveOrDiscard(context, store, module, userCode, session, type);
      }
   }



   /*******************************************************************************
    ** POST /terminalLogin/approve: approve a login from the browser's existing
    ** session (dashboards other than the Next UI, and authentication types
    ** without a browser-side sign-in).
    *******************************************************************************/
   public static class Approve extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.APPROVE);
      }



      /*******************************************************************************
       ** Secured: the approving user's session.
       *******************************************************************************/
      @Override
      public boolean isSecured()
      {
         return (true);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/approve")
            .withHttpMethod(HttpMethod.POST)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Approve a terminal login")
            .withLongDescription("""
               Approves the pending terminal login with this user code for the signed-in user, creating a new,
               independent session for the terminal (its own session id; for OAUTH2 and AUTH_0 its own stored session
               with the user's identity and access token, never the browser's refresh token), so signing the terminal
               out never signs the browser out.  Requires the request header `X-QQQ-Terminal-Approve: 1` (403 without
               it), which a cross-site form cannot send.  For dashboards other than the Next UI, and for MOCK,
               FULLY_ANONYMOUS and TABLE_BASED authentication.  404 when the code is unknown, no longer pending or
               expired.  Never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<Parameter> defineRequestParameters()
      {
         return (List.of(new Parameter().withName(APPROVE_HEADER).withIn(In.HEADER).withRequired(true)
            .withDescription("Must be 1 (CSRF protection).").withSchema(new Schema().withType(Type.STRING).withEnumValues(List.of("1")))));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public RequestBody defineRequestBody()
      {
         return (jsonBody(USER_CODE_REQUEST));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(USER_CODE_REQUEST, new Schema().withType(Type.OBJECT).withDescription("A terminal login, by its user code.")
            .withProperty("userCode", string("The user code, XXXX-XXXX.")));
         putStatusSchemas(rs);
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The login is approved: status APPROVED and the signed-in user.", STATUS_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.BAD_REQUEST, "Bad payload."),
            error(HttpStatus.UNAUTHORIZED, "Not signed in, or this session cannot approve a terminal login."),
            error(HttpStatus.FORBIDDEN, "Missing X-QQQ-Terminal-Approve: 1, or a credential that cannot approve (a scoped or bearer token, or an in-process call)."),
            error(HttpStatus.NOT_FOUND, "No pending login has this code (or terminal login is not enabled)."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       ** CSRF: the approve header, before anything else.
       *******************************************************************************/
      @Override
      protected void beforeSession(Context context) throws Exception
      {
         if(!"1".equals(context.header(APPROVE_HEADER)))
         {
            throw (new QPermissionDeniedException("Send the header " + APPROVE_HEADER + ": 1 to approve a terminal login."));
         }

         //////////////////////////////////////////////////////////////////////
         // only a person's own sign-in approves: never an in-process call   //
         // (e.g. the assistant) on the user's behalf                        //
         //////////////////////////////////////////////////////////////////////
         if(context.header(UiApiInProcessSessions.HEADER) != null)
         {
            throw (new QPermissionDeniedException("A terminal login is approved by the user, in the browser."));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         //////////////////////////////////////////////////////////////////////////
         // a scoped credential (e.g. a personal access token) or a stateless    //
         // bearer token must not mint a full session for its user               //
         //////////////////////////////////////////////////////////////////////////
         QSession approving = QContext.getQSession();
         if(approving == null || approving.getCredentialScope() != null || "true".equals(approving.getValue(OAuth2AuthenticationModule.BEARER_SESSION_VALUE_KEY)))
         {
            throw (new QPermissionDeniedException("This credential cannot approve a terminal login; sign in to approve it."));
         }

         String userCode = requiredUserCode(readBody(context));
         requirePending(context, store, userCode);

         QAuthenticationModuleInterface module  = new QAuthenticationModuleDispatcher().getQModule(qInstance.getAuthentication());
         QSession                       session = module.createTerminalSession(qInstance, approving);
         if(session == null || session.getUuid() == null)
         {
            throw (new QAuthenticationException("Could not create a terminal session."));
         }

         QAuthenticationType type = qInstance.getAuthentication() == null ? null : qInstance.getAuthentication().getType();
         approveOrDiscard(context, store, module, userCode, session, type);
      }
   }



   /*******************************************************************************
    ** POST /terminalLogin/deny: refuse a login.
    *******************************************************************************/
   public static class Deny extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.DENY);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/deny")
            .withHttpMethod(HttpMethod.POST)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Deny a terminal login")
            .withLongDescription("""
               Refuses the pending terminal login with this user code: its next poll answers DENIED.  404 when the code
               is unknown, no longer pending or expired.  Unauthenticated; never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public RequestBody defineRequestBody()
      {
         return (jsonBody(USER_CODE_REQUEST));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(USER_CODE_REQUEST, new Schema().withType(Type.OBJECT).withDescription("A terminal login, by its user code.")
            .withProperty("userCode", string("The user code, XXXX-XXXX.")));
         putStatusSchemas(rs);
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The login is denied: status DENIED.", STATUS_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.BAD_REQUEST, "Bad payload."),
            error(HttpStatus.NOT_FOUND, "No pending login has this code (or terminal login is not enabled)."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         String userCode = requiredUserCode(readBody(context));
         requirePending(context, store, userCode);
         if(!store.deny(userCode))
         {
            throw (new QNotFoundException("No pending terminal login has this code."));
         }
         respondJson(context, new LinkedHashMap<>(Map.of("status", TerminalLoginStore.Status.DENIED.name())));
      }
   }



   /*******************************************************************************
    ** POST /terminalLogin/poll: the terminal's poll.
    *******************************************************************************/
   public static class Poll extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.POLL);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/poll")
            .withHttpMethod(HttpMethod.POST)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Poll a terminal login")
            .withLongDescription("""
               The terminal's poll, with the `pollToken` from POST /terminalLogin and its PKCE `codeVerifier`.  PENDING
               (poll again after `interval` seconds), DENIED, EXPIRED, or APPROVED with the new session: its
               `sessionUUID` (send it as `Authorization: Bearer {sessionUUID}`), the `authType` and the `user`.  Every
               answer but PENDING ends the login: a later poll is refused.  401 when the poll token or verifier is
               wrong or the login is gone (the two are not told apart); 400 for a malformed verifier.  Unauthenticated;
               never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public RequestBody defineRequestBody()
      {
         return (jsonBody(POLL_REQUEST));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         Map<String, Schema> rs = new LinkedHashMap<>();
         rs.put(POLL_REQUEST, new Schema().withType(Type.OBJECT).withDescription("A terminal's poll.")
            .withProperty("pollToken", string("The pollToken from POST /terminalLogin."))
            .withProperty("codeVerifier", string("The PKCE code verifier (43-128 characters) whose S256 challenge started the login.")));
         putStatusSchemas(rs);
         return (rs);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse("The login's status; when APPROVED, the new session.", STATUS_RESPONSE));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            error(HttpStatus.BAD_REQUEST, "Bad payload or malformed code verifier."),
            error(HttpStatus.UNAUTHORIZED, "Wrong poll token or code verifier, or the login is gone."),
            error(HttpStatus.NOT_FOUND, "Terminal login is not enabled."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         JSONObject body         = readBody(context);
         String     pollToken    = stringField(body, "pollToken");
         String     codeVerifier = stringField(body, "codeVerifier");
         if(pollToken == null || pollToken.isBlank() || !TerminalLoginStore.isValidCodeVerifier(codeVerifier))
         {
            throw (new QBadRequestException("Send pollToken and a codeVerifier of 43-128 characters."));
         }

         TerminalLoginStore.PollResult result = store.poll(pollToken, codeVerifier);
         if(result == null)
         {
            throw (new QAuthenticationException("Unknown terminal login, or wrong poll token or code verifier."));
         }

         Map<String, Serializable> rs = new LinkedHashMap<>();
         rs.put("status", result.status().name());
         if(result.status() == TerminalLoginStore.Status.PENDING)
         {
            rs.put("interval", TerminalLoginStore.INTERVAL_SECONDS);
         }
         else if(result.status() == TerminalLoginStore.Status.APPROVED)
         {
            putIfNotNull(rs, "authType", result.authType());
            rs.put("sessionUUID", result.sessionUUID());
            rs.put("user", new LinkedHashMap<>(result.user()));
         }
         respondJson(context, rs);
      }
   }



   /*******************************************************************************
    ** GET /terminalLogin/authorize: where the verification URL leads when the
    ** Next UI is not served - a minimal built-in approval page (or, with the
    ** Next UI, a redirect to its /terminal-login).
    *******************************************************************************/
   public static class Authorize extends Base
   {

      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected TerminalLoginStore.Action action()
      {
         return (TerminalLoginStore.Action.LOOKUP);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicOperation defineBasicOperation()
      {
         return (new BasicOperation()
            .withPath("/terminalLogin/authorize")
            .withHttpMethod(HttpMethod.GET)
            .withTag(TagsV1.AUTHENTICATION)
            .withShortSummary("Terminal login approval page")
            .withLongDescription("""
               An HTML page (not JSON) where a signed-in user approves or denies the terminal login with this code, for
               servers that do not serve the Next UI; it links to `/` to sign in first.  When the Next UI is served,
               a redirect (302) to its `/terminal-login?code=`.  Never cached.  Since 1.13.0."""));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<Parameter> defineRequestParameters()
      {
         return (List.of(new Parameter().withName("code").withIn(In.QUERY).withRequired(false)
            .withDescription("The user code, XXXX-XXXX.").withSchema(new Schema().withType(Type.STRING)).withExample("ABCD-EFGH")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Map<String, Schema> defineComponentSchemas()
      {
         return (Map.of(ERROR, new BasicErrorResponseV1().toSchema()));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public BasicResponse defineBasicSuccessResponse()
      {
         return (new BasicResponse(ContentType.TEXT_HTML.getMimeType(), HttpStatus.OK, "The approval page (HTML).", null, null));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<BasicResponse> defineAdditionalBasicResponses()
      {
         return (List.of(
            new BasicResponse(HttpStatus.FOUND, "Redirect to the Next UI's /terminal-login, when it is served.", null),
            error(HttpStatus.NOT_FOUND, "Terminal login is not enabled."),
            error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests from this client.")));
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected void handle(AbstractMiddlewareVersion version, Context context, TerminalLoginStore store) throws Exception
      {
         String code = context.queryParam("code");
         if(code != null && code.length() > 32)
         {
            code = null;
         }

         if(TerminalLoginStore.isServeFrontendNext())
         {
            context.redirect("/terminal-login?code=" + URLEncoder.encode(code == null ? "" : code, StandardCharsets.UTF_8), HttpStatus.FOUND);
            return;
         }

         byte[] nonceBytes = new byte[18];
         RANDOM.nextBytes(nonceBytes);
         String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes);

         context.header("Content-Security-Policy", "default-src 'none'; script-src 'nonce-" + nonce + "'; style-src 'nonce-" + nonce + "'; "
            + "connect-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
         context.header("X-Content-Type-Options", "nosniff");
         context.header("X-Frame-Options", "DENY");
         context.header("Referrer-Policy", "no-referrer");
         context.contentType(ContentType.TEXT_HTML.getMimeType() + "; charset=utf-8");
         context.result(TerminalLoginPage.render(code == null ? "" : code, nonce));
      }
   }



   /*******************************************************************************
    ** The pending challenge with this user code: 404 (counted as a failed
    ** lookup) when there is none, 429 once this client (or everyone) has
    ** missed too often - so user codes cannot be guessed through any route.
    *******************************************************************************/
   private static TerminalLoginStore.Challenge requirePending(Context context, TerminalLoginStore store, String userCode) throws QTooManyRequestsException, QNotFoundException
   {
      String clientKey = clientKey(context);
      if(store.isLookupBlocked(clientKey))
      {
         throw (new QTooManyRequestsException("Too many failed lookups; try again later."));
      }

      TerminalLoginStore.Challenge challenge = store.findPending(userCode);
      if(challenge == null)
      {
         store.recordFailedLookup(clientKey);
         throw (new QNotFoundException("No pending terminal login has this code."));
      }
      return (challenge);
   }



   /*******************************************************************************
    ** Approve the challenge with a new session, or (when it stopped being
    ** pending meanwhile) end that session and answer 404.
    *******************************************************************************/
   private static void approveOrDiscard(Context context, TerminalLoginStore store, QAuthenticationModuleInterface module, String userCode, QSession session, QAuthenticationType type) throws Exception
   {
      Map<String, String> user = userValues(session);
      if(!store.approve(userCode, session.getUuid(), type == null ? null : type.name(), user))
      {
         module.logout(QContext.getQInstance(), session.getUuid());
         throw (new QNotFoundException("No pending terminal login has this code."));
      }

      Map<String, Serializable> rs = new LinkedHashMap<>();
      rs.put("status", TerminalLoginStore.Status.APPROVED.name());
      rs.put("user", new LinkedHashMap<>(user));
      respondJson(context, rs);
   }



   /*******************************************************************************
    ** The user a terminal session belongs to, for display: name, email,
    ** username and displayName (only those known).
    *******************************************************************************/
   static Map<String, String> userValues(QSession session)
   {
      Map<String, String> rs = new LinkedHashMap<>();
      if(session.getValuesForFrontend() != null && session.getValuesForFrontend().get("user") instanceof Map<?, ?> values)
      {
         for(String key : USER_KEYS)
         {
            if(values.get(key) instanceof String value && !value.isBlank())
            {
               rs.put(key, value);
            }
         }
      }
      if(session.getUser() != null)
      {
         if(!rs.containsKey("name") && session.getUser().getFullName() != null)
         {
            rs.put("name", session.getUser().getFullName());
         }
         if(!rs.containsKey("email") && session.getUser().getEmail() != null)
         {
            rs.put("email", session.getUser().getEmail());
         }
      }
      if(!rs.containsKey("displayName") && rs.containsKey("name"))
      {
         rs.put("displayName", rs.get("name"));
      }
      rs.replaceAll((key, value) -> value.length() > 256 ? value.substring(0, 256) : value);
      return (rs);
   }



   /*******************************************************************************
    ** The client a rate limit applies to: the remote address, with the first
    ** X-Forwarded-For address behind a proxy.
    *******************************************************************************/
   static String clientKey(Context context)
   {
      String forwarded = firstHeaderValue(context, "X-Forwarded-For");
      String remote    = context.req().getRemoteAddr();
      return (forwarded == null ? String.valueOf(remote) : remote + "|" + (forwarded.length() > 64 ? forwarded.substring(0, 64) : forwarded));
   }



   /*******************************************************************************
    ** The request's origin (scheme://host), from X-Forwarded-Proto and
    ** X-Forwarded-Host behind a proxy.
    *******************************************************************************/
   static String origin(Context context)
   {
      String proto = firstHeaderValue(context, "X-Forwarded-Proto");
      if(!"http".equalsIgnoreCase(proto) && !"https".equalsIgnoreCase(proto))
      {
         proto = context.scheme();
      }
      String host = firstHeaderValue(context, "X-Forwarded-Host");
      if(host == null || !HOST_PATTERN.matcher(host).matches())
      {
         host = context.host();
      }
      if(host == null || !HOST_PATTERN.matcher(host).matches())
      {
         host = "localhost";
      }
      return (proto.toLowerCase() + "://" + host);
   }



   /*******************************************************************************
    ** The first comma-separated value of a header, stripped; null if none.
    *******************************************************************************/
   private static String firstHeaderValue(Context context, String name)
   {
      String value = context.header(name);
      if(value == null)
      {
         return (null);
      }
      String first = value.split(",", 2)[0].strip();
      return (first.isEmpty() ? null : first);
   }



   /*******************************************************************************
    ** The request body as a JSON object (400 otherwise).
    *******************************************************************************/
   private static JSONObject readBody(Context context) throws QBadRequestException
   {
      try
      {
         String body = context.body();
         if(body.length() > 16_384)
         {
            throw (new QBadRequestException("Request body is too large."));
         }
         return (new JSONObject(body));
      }
      catch(QBadRequestException e)
      {
         throw (e);
      }
      catch(Exception e)
      {
         throw (new QBadRequestException("Send a JSON object."));
      }
   }



   /*******************************************************************************
    ** A string property (null when absent or null; 400 when not a string).
    *******************************************************************************/
   private static String stringField(JSONObject body, String name) throws QBadRequestException
   {
      if(!body.has(name) || body.isNull(name))
      {
         return (null);
      }
      if(!(body.get(name) instanceof String value) || value.length() > 4096)
      {
         throw (new QBadRequestException(name + " must be a string."));
      }
      return (value);
   }



   /*******************************************************************************
    ** The body's userCode (400 when missing or malformed).
    *******************************************************************************/
   private static String requiredUserCode(JSONObject body) throws QBadRequestException
   {
      String userCode = stringField(body, "userCode");
      if(TerminalLoginStore.normalizeUserCode(userCode) == null)
      {
         throw (new QBadRequestException("Send the userCode (XXXX-XXXX)."));
      }
      return (userCode);
   }



   /*******************************************************************************
    ** Write a JSON response.
    *******************************************************************************/
   private static void respondJson(Context context, Map<String, Serializable> body)
   {
      context.contentType(ContentType.APPLICATION_JSON);
      context.result(JsonUtils.toJson(body));
   }



   /*******************************************************************************
    ** Put a value unless it is null.
    *******************************************************************************/
   private static void putIfNotNull(Map<String, Serializable> map, String key, Serializable value)
   {
      if(value != null)
      {
         map.put(key, value);
      }
   }



   /*******************************************************************************
    ** A string schema.
    *******************************************************************************/
   private static Schema string(String description)
   {
      return (new Schema().withType(Type.STRING).withDescription(description));
   }



   /*******************************************************************************
    ** A required JSON request body of a component schema.
    *******************************************************************************/
   private static RequestBody jsonBody(String schemaName)
   {
      return (new RequestBody().withRequired(true).withContent(Map.of(ContentType.APPLICATION_JSON.getMimeType(),
         new Content().withSchema(new Schema().withRefToSchema(schemaName)))));
   }



   /*******************************************************************************
    ** The status response, user and error schemas.
    *******************************************************************************/
   private static void putStatusSchemas(Map<String, Schema> rs)
   {
      rs.put(USER, new Schema().withType(Type.OBJECT).withDescription("The signed-in user (only what is known).")
         .withProperty("name", string("Full name."))
         .withProperty("email", string("Email address."))
         .withProperty("username", string("User name."))
         .withProperty("displayName", string("Name to display.")));
      rs.put(STATUS_RESPONSE, new Schema().withType(Type.OBJECT).withDescription("A terminal login's status.")
         .withProperty("status", new Schema().withType(Type.STRING).withEnumValues(List.of("PENDING", "APPROVED", "DENIED", "EXPIRED")))
         .withProperty("interval", new Schema().withType(Type.INTEGER).withDescription("PENDING polls: seconds to wait before polling again."))
         .withProperty("authType", string("APPROVED polls: the authentication type (e.g. OAUTH2, AUTH_0, TABLE_BASED)."))
         .withProperty("sessionUUID", string("APPROVED polls: the terminal's new session; send it as Authorization: Bearer {sessionUUID}."))
         .withProperty("user", new Schema().withRefToSchema(USER)));
      rs.put(ERROR, new BasicErrorResponseV1().toSchema());
   }
}
