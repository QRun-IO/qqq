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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin;


import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.middleware.javalin.executors.ExecutorSessionUtils;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.BasicErrorResponseV1;
import io.javalin.http.Context;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Central cross-site request forgery (CSRF) guard for cookie-authenticated,
 ** state-changing requests, installed by {@link QApplicationJavalinServer} as a
 ** before-handler on every route.
 **
 ** <p>The guard only looks at {@code POST}, {@code PUT}, {@code PATCH} and
 ** {@code DELETE} requests that carry a session cookie ({@code sessionUUID} or
 ** {@code sessionId}).  It never applies to safe methods, to requests without a
 ** session cookie, to requests authenticated by {@code Authorization: Bearer}
 ** (a browser cannot attach that header cross-site), or to the server-to-server
 ** OIDC back-channel logout ({@code /qqq/v{n}/oidc/backchannel-logout}).</p>
 **
 ** <p>Such a request is decided by the first rule that applies (one
 ** unambiguous precedence matrix; a later, weaker signal never overrides an
 ** earlier, stronger one):</p>
 ** <ol>
 **   <li>{@code Sec-Fetch-Site: cross-site}: passes only when {@code Origin}
 **       is one of the explicitly configured allowed origins (the CORS
 **       allowlist, e.g. a native or separately hosted client); otherwise it
 **       is refused, whatever other header it sends;</li>
 **   <li>{@code Sec-Fetch-Site: same-origin} (set by the browser, which a
 **       page cannot forge): passes;</li>
 **   <li>it has an {@code Origin}: it passes only when that origin is this
 **       server's own origin (see {@link QJavalinForwardedHeaderPolicy}) or an
 **       allowed origin, else it is refused; an anti-CSRF header does not
 **       rescue an untrusted {@code Origin};</li>
 **   <li>it has a {@code Referer} (and no {@code Origin}): it passes only when
 **       the referer's origin is trusted (as for {@code Origin}), else it is
 **       refused; an anti-CSRF header does not rescue an untrusted
 **       {@code Referer};</li>
 **   <li>it sends an anti-CSRF header, which a cross-site form cannot send and
 **       a cross-site script can only send after a CORS preflight this server
 **       approves: {@code X-QQQ-CSRF: 1} (sent by the Next UI and native clients
 **       on every mutation), {@code X-QQQ-Terminal-Approve: 1}, or any
 **       {@code X-Requested-With}: passes;</li>
 **   <li>otherwise (no browser signals at all: a CLI, script or test client)
 **       it passes, unless the guard is in strict mode, which then requires the
 **       anti-CSRF header.</li>
 ** </ol>
 **
 ** <p>A native mobile client sends its (allowlisted) {@code Origin} plus
 ** {@code X-QQQ-CSRF: 1} and passes at rule 1 or 3.</p>
 **
 ** <p>A refused request is answered {@code 403} with the standard error body
 ** ({@link BasicErrorResponseV1}) and code {@value #CODE_CSRF_REJECTED}; no
 ** later handler runs.</p>
 *******************************************************************************/
public class QJavalinCsrfGuard
{
   private static final QLogger LOG = QLogger.getLogger(QJavalinCsrfGuard.class);

   public static final String CSRF_HEADER             = "X-QQQ-CSRF";
   public static final String CSRF_HEADER_VALUE       = "1";
   public static final String TERMINAL_APPROVE_HEADER = "X-QQQ-Terminal-Approve";
   public static final String REQUESTED_WITH_HEADER   = "X-Requested-With";
   public static final String CODE_CSRF_REJECTED      = "CSRF_REJECTED";

   private static final Set<String> STATE_CHANGING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
   private static final Pattern     BACK_CHANNEL_LOGOUT    = Pattern.compile("^/qqq/v[^/]+/oidc/backchannel-logout/?$");

   private List<String>                  allowedOrigins        = new ArrayList<>();
   private boolean                       strict                = false;
   private List<String>                  exemptPaths           = new ArrayList<>();
   private QJavalinForwardedHeaderPolicy forwardedHeaderPolicy = null;



   /*******************************************************************************
    ** Javalin before-handler: refuse a forged request with 403 and skip the rest.
    *******************************************************************************/
   public void apply(Context context)
   {
      String reason = evaluate(context);
      if(reason == null)
      {
         return;
      }

      LOG.info("Refused cross-site request", logPair("method", context.method().name()), logPair("path", context.path()), logPair("reason", reason));
      context.status(403);
      context.contentType("application/json");
      context.result(JsonUtils.toJson(new BasicErrorResponseV1()
         .withError("Cross-site request refused: " + reason)
         .withMessage("Cross-site request refused: " + reason)
         .withCode(CODE_CSRF_REJECTED)
         .withTraceId(QJavalinUtils.getTraceId(context))
         .toMap()));
      context.skipRemainingHandlers();
   }



   /*******************************************************************************
    ** Why this request must be refused, or null when it may proceed.
    *******************************************************************************/
   public String evaluate(Context context)
   {
      if(!STATE_CHANGING_METHODS.contains(context.method().name().toUpperCase(Locale.ROOT)))
      {
         return (null);
      }

      if(!StringUtils.hasContent(context.cookie(QJavalinImplementation.SESSION_UUID_COOKIE_NAME))
         && !StringUtils.hasContent(context.cookie(QJavalinImplementation.SESSION_ID_COOKIE_NAME)))
      {
         return (null);
      }

      if(ExecutorSessionUtils.isBearerAuthorization(context.header("Authorization")) || isExemptPath(context.path()))
      {
         return (null);
      }

      String secFetchSite = lower(context.header("Sec-Fetch-Site"));
      String origin       = context.header("Origin");

      //////////////////////////////////////////////////////////////////////////
      // 1. cross-site: only an explicitly allowed (CORS) origin may proceed  //
      //////////////////////////////////////////////////////////////////////////
      if("cross-site".equals(secFetchSite))
      {
         return (origin != null && isAllowedOrigin(origin) ? null : "Sec-Fetch-Site is cross-site");
      }

      ////////////////////////////////////////////////
      // 2. the browser's own same-origin assertion //
      ////////////////////////////////////////////////
      if("same-origin".equals(secFetchSite))
      {
         return (null);
      }

      ///////////////////////////////////////////////////////////////////////////
      // 3. an Origin must be trusted; no header can rescue an untrusted one   //
      ///////////////////////////////////////////////////////////////////////////
      if(origin != null)
      {
         return (isTrustedOrigin(context, origin) ? null : "the Origin is not this server or an allowed origin");
      }

      ///////////////////////////////////////////////////////////////////////////
      // 4. without Origin, a Referer must be trusted; no header can rescue it //
      ///////////////////////////////////////////////////////////////////////////
      String referer = context.header("Referer");
      if(StringUtils.hasContent(referer))
      {
         return (isTrustedOrigin(context, refererOrigin(referer)) ? null : "the Referer is not this server or an allowed origin");
      }

      //////////////////////////////////////////////////////////////////////
      // 5. the anti-CSRF header passes; 6. no signals pass unless strict //
      //////////////////////////////////////////////////////////////////////
      if(hasAntiCsrfHeader(context))
      {
         return (null);
      }
      return (strict ? "the " + CSRF_HEADER + " header is required" : null);
   }



   /*******************************************************************************
    ** Whether the request sends one of the anti-CSRF headers.
    *******************************************************************************/
   static boolean hasAntiCsrfHeader(Context context)
   {
      return (CSRF_HEADER_VALUE.equals(trim(context.header(CSRF_HEADER)))
         || CSRF_HEADER_VALUE.equals(trim(context.header(TERMINAL_APPROVE_HEADER)))
         || StringUtils.hasContent(context.header(REQUESTED_WITH_HEADER)));
   }



   /*******************************************************************************
    ** Whether the origin is this server's own or an allowed origin.  The
    ** server's own origins come from {@link QJavalinForwardedHeaderPolicy}: the
    ** request's scheme and Host, plus the forwarded origin only when proxy trust
    ** is explicitly on, plus any configured public origin.
    *******************************************************************************/
   boolean isTrustedOrigin(Context context, String origin)
   {
      String normalized = normalizeWithoutDefaultPort(origin);
      if(normalized == null)
      {
         return (false);
      }
      if(isAllowedOrigin(normalized))
      {
         return (true);
      }

      for(String serverOrigin : getEffectiveForwardedHeaderPolicy().serverOrigins(context))
      {
         if(normalized.equals(normalizeWithoutDefaultPort(serverOrigin)))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Whether the origin is one of the explicitly configured allowed origins
    ** (not merely this server's own).
    *******************************************************************************/
   boolean isAllowedOrigin(String origin)
   {
      String normalized = normalizeWithoutDefaultPort(origin);
      if(normalized == null)
      {
         return (false);
      }
      for(String allowed : allowedOrigins)
      {
         if(normalized.equals(normalizeWithoutDefaultPort(allowed)))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** The forwarded-header policy in effect: this guard's, else the JVM-wide one.
    *******************************************************************************/
   QJavalinForwardedHeaderPolicy getEffectiveForwardedHeaderPolicy()
   {
      return (forwardedHeaderPolicy != null ? forwardedHeaderPolicy : QJavalinForwardedHeaderPolicy.current());
   }



   /*******************************************************************************
    ** Whether the path is exempt (back-channel logout, or a configured path).
    *******************************************************************************/
   boolean isExemptPath(String path)
   {
      if(path == null)
      {
         return (false);
      }
      if(BACK_CHANNEL_LOGOUT.matcher(path).matches())
      {
         return (true);
      }
      return (exemptPaths.contains(path));
   }



   /*******************************************************************************
    ** An origin normalized (see QJavalinCorsPolicy.normalizeOrigin) without the
    ** scheme's default port, or null when it is not a valid origin.
    *******************************************************************************/
   static String normalizeWithoutDefaultPort(String origin)
   {
      String normalized = QJavalinCorsPolicy.normalizeOrigin(origin);
      if(normalized == null)
      {
         return (null);
      }
      if(normalized.startsWith("https://") && normalized.endsWith(":443"))
      {
         return (normalized.substring(0, normalized.length() - 4));
      }
      if(normalized.startsWith("http://") && normalized.endsWith(":80"))
      {
         return (normalized.substring(0, normalized.length() - 3));
      }
      return (normalized);
   }



   /*******************************************************************************
    ** The origin (scheme, host and port) of a referer URL, or null.
    *******************************************************************************/
   static String refererOrigin(String referer)
   {
      try
      {
         URI uri = URI.create(referer.trim());
         if(uri.getScheme() == null || uri.getHost() == null || uri.getRawUserInfo() != null)
         {
            return (null);
         }
         return (uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : ""));
      }
      catch(IllegalArgumentException e)
      {
         return (null);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String lower(String value)
   {
      return (value == null ? null : value.trim().toLowerCase(Locale.ROOT));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String trim(String value)
   {
      return (value == null ? null : value.trim());
   }



   /*******************************************************************************
    ** Getter for allowedOrigins (origins trusted besides the server's own).
    *******************************************************************************/
   public List<String> getAllowedOrigins()
   {
      return (this.allowedOrigins);
   }



   /*******************************************************************************
    ** Fluent setter for allowedOrigins (origins trusted besides the server's own,
    ** normally the CORS allowlist).
    *******************************************************************************/
   public QJavalinCsrfGuard withAllowedOrigins(Collection<String> allowedOrigins)
   {
      this.allowedOrigins = allowedOrigins == null ? new ArrayList<>() : new ArrayList<>(allowedOrigins);
      return (this);
   }



   /*******************************************************************************
    ** Getter for strict (require the anti-CSRF header on every cookie mutation
    ** that has no same-origin browser signal).
    *******************************************************************************/
   public boolean getStrict()
   {
      return (this.strict);
   }



   /*******************************************************************************
    ** Fluent setter for strict (see getStrict).
    *******************************************************************************/
   public QJavalinCsrfGuard withStrict(boolean strict)
   {
      this.strict = strict;
      return (this);
   }



   /*******************************************************************************
    ** Getter for exemptPaths (exact paths the guard never applies to, besides
    ** the built-in back-channel logout).
    *******************************************************************************/
   public List<String> getExemptPaths()
   {
      return (this.exemptPaths);
   }



   /*******************************************************************************
    ** Fluent setter for exemptPaths (see getExemptPaths).  Only for routes that
    ** authenticate by something other than the session cookie.
    *******************************************************************************/
   public QJavalinCsrfGuard withExemptPaths(Collection<String> exemptPaths)
   {
      this.exemptPaths = exemptPaths == null ? new ArrayList<>() : new ArrayList<>(exemptPaths);
      return (this);
   }



   /*******************************************************************************
    ** Getter for forwardedHeaderPolicy (null: the JVM-wide policy applies).
    *******************************************************************************/
   public QJavalinForwardedHeaderPolicy getForwardedHeaderPolicy()
   {
      return (this.forwardedHeaderPolicy);
   }



   /*******************************************************************************
    ** Fluent setter for forwardedHeaderPolicy: how this server's own origin is
    ** derived (whether X-Forwarded-Host / -Proto are trusted).
    *******************************************************************************/
   public QJavalinCsrfGuard withForwardedHeaderPolicy(QJavalinForwardedHeaderPolicy forwardedHeaderPolicy)
   {
      this.forwardedHeaderPolicy = forwardedHeaderPolicy;
      return (this);
   }
}
