/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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


import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QNotFoundException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.exceptions.QTooManyRequestsException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.exceptions.QValueException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.utils.ExceptionUtils;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.BasicErrorResponseV1;
import io.javalin.http.Context;
import org.eclipse.jetty.http.HttpStatus;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Utility methods shared by javalin implementations
 *******************************************************************************/
public class QJavalinUtils
{
   private static final QLogger LOG = QLogger.getLogger(QJavalinUtils.class);

   public static final String TRACE_ID_HEADER    = "X-QQQ-Trace-Id";
   public static final String TRACE_ID_ATTRIBUTE = "qqq.traceId";

   public static final String AUTHENTICATION_REQUIRED_MESSAGE = "Authentication is required.";
   public static final String PERMISSION_DENIED_MESSAGE       = "Permission denied.";

   private static final int     MAX_PUBLIC_AUTH_MESSAGE_LENGTH = 300;
   private static final Pattern INTERNAL_DETAIL_PATTERN        = Pattern.compile("[A-Za-z]+(Exception|Error)\\b|\\bjava\\.|\\bjavax\\.|\\bjdbc:|\\bSQL\\b|\\bat [a-z]+\\.[a-z]");



   /*******************************************************************************
    ** Returns Integer if context has a valid int query parameter by the given name,
    **  Returns null if no param (or empty value).
    **  Throws QValueException for malformed numbers.
    *******************************************************************************/
   public static Integer integerQueryParam(Context context, String name) throws QValueException
   {
      String value = context.queryParam(name);
      if(StringUtils.hasContent(value))
      {
         return (ValueUtils.getValueAsInteger(value));
      }

      return (null);
   }



   /*******************************************************************************
    ** Returns true iff context has a valid query parameter by the given name, with
    ** a value of "true".
    *******************************************************************************/
   public static boolean queryParamIsTrue(Context context, String name) throws QValueException
   {
      String value = context.queryParam(name);
      if(Objects.equals(value, "true"))
      {
         return (true);
      }

      return (false);
   }



   /*******************************************************************************
    ** Returns Integer if context has a valid int form parameter by the given name,
    **  Returns null if no param (or empty value).
    **  Throws QValueException for malformed numbers.
    *******************************************************************************/
   public static Integer integerFormParam(Context context, String name) throws QValueException
   {
      String value = context.formParam(name);
      if(StringUtils.hasContent(value))
      {
         return (ValueUtils.getValueAsInteger(value));
      }

      return (null);
   }



   /*******************************************************************************
    ** Returns String if context has a valid query parameter by the given name,
    *  Returns null if no param (or empty value).
    *******************************************************************************/
   public static String stringQueryParam(Context context, String name)
   {
      String value = context.queryParam(name);
      if(StringUtils.hasContent(value))
      {
         return (value);
      }

      return (null);
   }



   /***************************************************************************
    ** get a param value from either the form-body, or query string returning
    ** the first one found, looking in that order, null if neither is found.
    ** uses try-catch on reading each of those, as they apparently can throw!
    ***************************************************************************/
   public static String getFormParamOrQueryParam(Context context, String parameterName)
   {
      String value = null;
      try
      {
         value = context.formParam(parameterName);
      }
      catch(Exception e)
      {
         ////////////////
         // leave null //
         ////////////////
      }

      if(!StringUtils.hasContent(value))
      {
         try
         {
            value = context.queryParam(parameterName);
         }
         catch(Exception e)
         {
            ////////////////
            // leave null //
            ////////////////
         }
      }

      return value;
   }



   /***************************************************************************
    ** get a param value from either the query string, or form-body, returning
    ** the first one found, looking in that order, null if neither is found.
    ** uses try-catch on reading each of those, as they apparently can throw!
    ***************************************************************************/
   static String getQueryParamOrFormParam(Context context, String parameterName)
   {
      String value = null;
      try
      {
         value = context.queryParam(parameterName);
      }
      catch(Exception e)
      {
         ////////////////
         // leave null //
         ////////////////
      }

      if(!StringUtils.hasContent(value))
      {
         try
         {
            value = context.formParam(parameterName);
         }
         catch(Exception e)
         {
            ////////////////
            // leave null //
            ////////////////
         }
      }

      return value;
   }



   /*******************************************************************************
    ** Respond with the error for an exception.  An authentication failure
    ** (missing, invalid or expired session or token) is always 401, and a
    ** permission failure always 403, wherever it sits in the cause chain and
    ** whatever status the caller suggests; then user-facing exceptions map to
    ** their status, and anything else is 500.
    *******************************************************************************/
   public static void handleException(HttpStatus.Code statusCode, Context context, Exception e)
   {
      if(respondIfAuthenticationOrPermissionFailure(context, e))
      {
         return;
      }

      QUserFacingException userFacingException = ExceptionUtils.findClassInRootChain(e, QUserFacingException.class);
      if(userFacingException != null)
      {
         if(userFacingException instanceof QNotFoundException)
         {
            statusCode = Objects.requireNonNullElse(statusCode, HttpStatus.Code.NOT_FOUND); // 404
            respondWithError(context, statusCode, userFacingException.getMessage());
         }
         else if(userFacingException instanceof com.kingsrook.qqq.backend.core.exceptions.QServiceUnavailableException)
         {
            statusCode = Objects.requireNonNullElse(statusCode, HttpStatus.Code.SERVICE_UNAVAILABLE);
            respondWithError(context, statusCode, userFacingException.getMessage());
         }
         else if(userFacingException instanceof QTooManyRequestsException)
         {
            statusCode = Objects.requireNonNullElse(statusCode, HttpStatus.Code.TOO_MANY_REQUESTS); // 429
            respondWithError(context, statusCode, userFacingException.getMessage());
         }
         else if(userFacingException instanceof QBadRequestException badRequestException)
         {
            statusCode = Objects.requireNonNullElse(statusCode, HttpStatus.Code.BAD_REQUEST); // 400
            respondWithError(context, statusCode, userFacingException.getMessage(), badRequestException.getFieldErrors().stream()
               .map(fieldError -> new BasicErrorResponseV1.FieldErrorV1(fieldError.field(), fieldError.message(), null))
               .toList());
         }
         else
         {
            LOG.info("User-facing exception", e, logPair("traceId", getTraceId(context)));
            statusCode = Objects.requireNonNullElse(statusCode, HttpStatus.Code.INTERNAL_SERVER_ERROR); // 500
            respondWithError(context, statusCode, userFacingException.getMessage());
         }
      }
      else
      {
         ////////////////////////////////
         // default exception handling //
         ////////////////////////////////
         LOG.warn("Exception in javalin request", e, logPair("traceId", getTraceId(context)));
         respondWithError(context, HttpStatus.Code.INTERNAL_SERVER_ERROR, e.getClass().getSimpleName() + " (" + e.getMessage() + ")"); // 500
      }
   }



   /*******************************************************************************
    ** The status for an authentication (401) or permission (403) failure anywhere
    ** in the exception's cause chain, or null when it is neither.
    *******************************************************************************/
   public static HttpStatus.Code authenticationOrPermissionStatus(Throwable e)
   {
      if(ExceptionUtils.findClassInRootChain(e, QAuthenticationException.class) != null)
      {
         return (HttpStatus.Code.UNAUTHORIZED);
      }
      if(ExceptionUtils.findClassInRootChain(e, QPermissionDeniedException.class) != null)
      {
         return (HttpStatus.Code.FORBIDDEN);
      }
      return (null);
   }



   /*******************************************************************************
    ** Respond 401 for an authentication failure or 403 for a permission failure
    ** anywhere in the exception's cause chain, with a safe public message (see
    ** publicAuthenticationOrPermissionMessage); the full exception chain goes
    ** only to the server log.
    **
    ** @return whether it responded
    *******************************************************************************/
   private static boolean respondIfAuthenticationOrPermissionFailure(Context context, Exception e)
   {
      HttpStatus.Code status = authenticationOrPermissionStatus(e);
      if(status == null)
      {
         return (false);
      }
      Throwable cause = status == HttpStatus.Code.UNAUTHORIZED
         ? ExceptionUtils.findClassInRootChain(e, QAuthenticationException.class)
         : ExceptionUtils.findClassInRootChain(e, QPermissionDeniedException.class);
      String publicMessage = publicAuthenticationOrPermissionMessage(status, cause);
      if(cause != e || !Objects.equals(publicMessage, cause.getMessage()))
      {
         LOG.info("Authentication or permission failure", e, logPair("status", status.getCode()), logPair("traceId", getTraceId(context)));
      }
      respondWithError(context, status, publicMessage);
      return (true);
   }



   /*******************************************************************************
    ** The message a client may see for a 401 / 403: the authentication or
    ** permission exception's own message when it is an approved public message
    ** (non-blank, one short line, not built from a nested cause, and free of
    ** internal detail such as exception class names, Java packages or SQL),
    ** else the generic {@value #AUTHENTICATION_REQUIRED_MESSAGE} /
    ** {@value #PERMISSION_DENIED_MESSAGE}.
    *******************************************************************************/
   static String publicAuthenticationOrPermissionMessage(HttpStatus.Code status, Throwable authOrPermissionException)
   {
      String generic = status == HttpStatus.Code.UNAUTHORIZED ? AUTHENTICATION_REQUIRED_MESSAGE : PERMISSION_DENIED_MESSAGE;
      if(authOrPermissionException == null)
      {
         return (generic);
      }

      String message = authOrPermissionException.getMessage();
      if(!StringUtils.hasContent(message) || message.length() > MAX_PUBLIC_AUTH_MESSAGE_LENGTH || message.indexOf('\n') >= 0 || message.indexOf('\r') >= 0)
      {
         return (generic);
      }

      Throwable nested = authOrPermissionException.getCause();
      if(nested != null && (message.equals(nested.toString()) || (StringUtils.hasContent(nested.getMessage()) && message.contains(nested.getMessage()))))
      {
         return (generic);
      }

      if(INTERNAL_DETAIL_PATTERN.matcher(message).find())
      {
         return (generic);
      }
      return (message);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static void respondWithError(Context context, HttpStatus.Code statusCode, String errorMessage)
   {
      respondWithError(context, statusCode, errorMessage, null);
   }



   /*******************************************************************************
    ** Respond with the error body, naming the request fields that were bad (when
    ** known - empty or null for none).
    *******************************************************************************/
   public static void respondWithError(Context context, HttpStatus.Code statusCode, String errorMessage, List<BasicErrorResponseV1.FieldErrorV1> fieldErrors)
   {
      context.status(statusCode.getCode());
      context.result(JsonUtils.toJson(new BasicErrorResponseV1()
         .withError(errorMessage)
         .withCode(BasicErrorResponseV1.codeForStatus(statusCode.getCode()))
         .withFieldErrors(fieldErrors)
         .withTraceId(getTraceId(context))
         .toMap()));
   }



   /*******************************************************************************
    ** The trace id of a request: the client's X-Request-Id (when it is a short,
    ** safe token), else a new one.  It is set as the X-QQQ-Trace-Id response
    ** header, and is the error body's traceId.
    *******************************************************************************/
   public static String getTraceId(Context context)
   {
      String traceId = context.attribute(TRACE_ID_ATTRIBUTE);
      if(traceId == null)
      {
         String requested = context.header("X-Request-Id");
         traceId = requested != null && requested.matches("[A-Za-z0-9._:-]{1,64}") ? requested : UUID.randomUUID().toString();
         context.attribute(TRACE_ID_ATTRIBUTE, traceId);
         context.header(TRACE_ID_HEADER, traceId);
      }
      return (traceId);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public static void handleQueryNullLimit(QJavalinMetaData javalinMetaData, QueryInput queryInput, Context context)
   {
      if(javalinMetaData == null)
      {
         javalinMetaData = new QJavalinMetaData();
      }

      boolean allowed = javalinMetaData.getQueryWithoutLimitAllowed();
      if(!allowed)
      {
         if(queryInput.getFilter() == null)
         {
            queryInput.setFilter(new QQueryFilter());
         }

         queryInput.getFilter().setLimit(javalinMetaData.getQueryWithoutLimitDefault());
         LOG.log(javalinMetaData.getQueryWithoutLimitLogLevel(), "Query request did not specify a limit, which is not allowed.  Using default instead", null,
            logPair("defaultLimit", javalinMetaData.getQueryWithoutLimitDefault()),
            logPair("path", context == null ? null : context.path()));
      }
   }

}
