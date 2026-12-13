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


import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import io.javalin.http.Context;
import io.javalin.http.HandlerType;


/*******************************************************************************
 ** Explicit allowlist CORS policy for Javalin routes (such as the UI API under
 ** {@code /qqq/v1/*}).
 **
 ** <p>Sets {@code Vary: Origin} on every matched request and emits
 ** {@code Access-Control-Allow-*} headers only when the request {@code Origin}
 ** matches {@link #getAllowedOrigins()} (after scheme/host normalization).
 ** Never emits {@code Access-Control-Allow-Origin: *} alongside credentials and
 ** never reflects unapproved origins.  Preflight {@code OPTIONS} requests are
 ** answered with HTTP 204 No Content.  {@link #validate()} (called by
 ** {@link QApplicationJavalinServer} at start) refuses wildcard or otherwise
 ** non-explicit origins, and plain-http non-loopback origins with credentials.
 ** The allowed origins are also trusted by {@link QJavalinCsrfGuard} and
 ** {@link QJavalinPostLogoutRedirectPolicy}.</p>
 *******************************************************************************/
public class QJavalinCorsPolicy
{
   public static final List<String> DEFAULT_ALLOWED_METHODS = List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
   public static final List<String> DEFAULT_ALLOWED_HEADERS = List.of(
      "Authorization",
      "Content-Type",
      "Accept",
      "If-None-Match",
      "Last-Event-ID",
      "X-Requested-With",
      "x-api-key",
      "X-QQQ-Association-Format",
      "X-QQQ-Client",
      "X-QQQ-CSRF",
      "X-QQQ-Terminal-Approve",
      "X-QQQ-UserTimezone",
      "X-QQQ-UserTimezoneOffsetMinutes",
      "X-QQQ-User-Activity-Age",
      "X-Request-Id");
   public static final List<String> DEFAULT_EXPOSED_HEADERS = List.of("ETag", "Location", "Link", "Retry-After", "Content-Disposition", "X-Request-Id");
   public static final int          DEFAULT_MAX_AGE_SECONDS = 3600;

   private List<String> allowedOrigins   = new ArrayList<>();
   private boolean      allowCredentials = false;
   private List<String> allowedMethods   = new ArrayList<>(DEFAULT_ALLOWED_METHODS);
   private List<String> allowedHeaders   = new ArrayList<>(DEFAULT_ALLOWED_HEADERS);
   private List<String> exposedHeaders   = new ArrayList<>(DEFAULT_EXPOSED_HEADERS);
   private int          maxAgeSeconds    = DEFAULT_MAX_AGE_SECONDS;
   private List<String> pathPatterns     = new ArrayList<>();



   /*******************************************************************************
    ** Normalize an HTTP origin (scheme + host + optional port) to lowercase.
    ** Rejects blank values, non-URIs, or URIs with userinfo, path, query, or
    ** fragment components.
    *******************************************************************************/
   public static String normalizeOrigin(String origin)
   {
      if(origin == null || origin.isBlank())
      {
         return (null);
      }
      try
      {
         URI    uri    = URI.create(origin.trim());
         String scheme = uri.getScheme();
         String host   = uri.getHost();
         if(scheme == null || host == null)
         {
            return (null);
         }
         if(uri.getRawUserInfo() != null
            || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())
            || uri.getRawQuery() != null
            || uri.getRawFragment() != null)
         {
            return (null);
         }
         int port = uri.getPort();
         return ((scheme + "://" + host + (port > 0 ? ":" + port : "")).toLowerCase(Locale.ROOT));
      }
      catch(IllegalArgumentException expected)
      {
         return (null);
      }
   }



   /*******************************************************************************
    ** Ensure the response {@code Vary} header includes {@code Origin} without
    ** duplicating existing tokens.
    *******************************************************************************/
   public static void ensureVaryOrigin(Context context)
   {
      String existing = context.res().getHeader("Vary");
      if(existing == null || existing.isBlank())
      {
         context.header("Vary", "Origin");
         return;
      }
      for(String part : existing.split(","))
      {
         if("Origin".equalsIgnoreCase(part.trim()))
         {
            return;
         }
      }
      context.header("Vary", existing + ", Origin");
   }



   /*******************************************************************************
    ** Join a header list for CORS response headers, falling back to a default
    ** list only when the configured list is null.
    *******************************************************************************/
   public static String joinHeaders(List<String> headers, List<String> fallback)
   {
      List<String> effective = headers != null ? headers : fallback;
      if(effective == null || effective.isEmpty())
      {
         return (null);
      }
      return (String.join(", ", effective));
   }



   /*******************************************************************************
    ** Whether an origin matches the configured allowlist after normalization.
    *******************************************************************************/
   public static boolean matchesAllowedOrigin(String origin, Collection<String> allowedOrigins)
   {
      if(allowedOrigins == null || allowedOrigins.isEmpty())
      {
         return (false);
      }
      String normalizedOrigin = normalizeOrigin(origin);
      if(normalizedOrigin == null)
      {
         return (false);
      }
      for(String candidate : allowedOrigins)
      {
         if(normalizedOrigin.equals(normalizeOrigin(candidate)))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Reject an unsafe configuration at server start, rather than serve one:
    ** every allowed origin must be an explicit origin (scheme, host and optional
    ** port), so a wildcard ({@code *}), {@code null}, a pattern, or a URL with a
    ** path can never be combined with {@code Access-Control-Allow-Credentials}
    ** (or silently match nothing); and with credentials, an {@code http}
    ** origin is only allowed on a loopback host (local development).
    **
    ** @throws IllegalStateException naming the first unsafe entry
    *******************************************************************************/
   public void validate()
   {
      for(String origin : allowedOrigins == null ? List.<String>of() : allowedOrigins)
      {
         String normalized = normalizeOrigin(origin);
         if(normalized == null)
         {
            throw (new IllegalStateException("CORS allowed origin [" + origin + "] is not an explicit origin (scheme://host[:port]); wildcards, \"null\" and paths are not allowed"));
         }
         if(allowCredentials && normalized.startsWith("http://") && !isLoopbackOrigin(normalized))
         {
            throw (new IllegalStateException("CORS allowed origin [" + origin + "] uses plain http with credentials allowed; use https (http is only allowed on a loopback host)"));
         }
      }
   }



   /*******************************************************************************
    ** Whether a normalized origin's host is loopback (localhost, 127.0.0.1, ::1).
    *******************************************************************************/
   static boolean isLoopbackOrigin(String normalizedOrigin)
   {
      try
      {
         String host = URI.create(normalizedOrigin).getHost();
         return ("localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host) || "::1".equals(host));
      }
      catch(IllegalArgumentException e)
      {
         return (false);
      }
   }



   /*******************************************************************************
    ** Whether an origin is permitted by this policy.
    *******************************************************************************/
   public boolean isAllowedOrigin(String origin)
   {
      return (matchesAllowedOrigin(origin, allowedOrigins));
   }



   /*******************************************************************************
    ** Javalin before-handler applying allowlist CORS headers and answering
    ** {@code OPTIONS} preflight requests with HTTP 204.
    *******************************************************************************/
   public void apply(Context context)
   {
      ensureVaryOrigin(context);
      String rawOrigin = context.header("Origin");
      if(isAllowedOrigin(rawOrigin))
      {
         context.header("Access-Control-Allow-Origin", rawOrigin.trim());
         if(allowCredentials)
         {
            context.header("Access-Control-Allow-Credentials", "true");
         }
         else
         {
            context.res().setHeader("Access-Control-Allow-Credentials", null);
         }
         String methods = joinHeaders(allowedMethods, DEFAULT_ALLOWED_METHODS);
         if(methods != null)
         {
            context.header("Access-Control-Allow-Methods", methods);
         }
         String headers = joinHeaders(allowedHeaders, DEFAULT_ALLOWED_HEADERS);
         if(headers != null)
         {
            context.header("Access-Control-Allow-Headers", headers);
         }
         String exposed = joinHeaders(exposedHeaders, DEFAULT_EXPOSED_HEADERS);
         if(exposed != null)
         {
            context.header("Access-Control-Expose-Headers", exposed);
         }
         context.header("Access-Control-Max-Age", String.valueOf(maxAgeSeconds));
      }
      else
      {
         context.res().setHeader("Access-Control-Allow-Origin", null);
         context.res().setHeader("Access-Control-Allow-Credentials", null);
      }

      if(HandlerType.OPTIONS.equals(context.method()))
      {
         context.status(204);
         context.skipRemainingHandlers();
      }
   }



   /*******************************************************************************
    ** Getter for allowedOrigins
    *******************************************************************************/
   public List<String> getAllowedOrigins()
   {
      return (this.allowedOrigins);
   }



   /*******************************************************************************
    ** Setter for allowedOrigins
    *******************************************************************************/
   public void setAllowedOrigins(List<String> allowedOrigins)
   {
      this.allowedOrigins = allowedOrigins;
   }



   /*******************************************************************************
    ** Fluent setter for allowedOrigins
    *******************************************************************************/
   public QJavalinCorsPolicy withAllowedOrigins(Collection<String> allowedOrigins)
   {
      this.allowedOrigins = allowedOrigins == null ? new ArrayList<>() : new ArrayList<>(allowedOrigins);
      return (this);
   }



   /*******************************************************************************
    ** Getter for allowCredentials
    *******************************************************************************/
   public boolean getAllowCredentials()
   {
      return (this.allowCredentials);
   }



   /*******************************************************************************
    ** Setter for allowCredentials
    *******************************************************************************/
   public void setAllowCredentials(boolean allowCredentials)
   {
      this.allowCredentials = allowCredentials;
   }



   /*******************************************************************************
    ** Fluent setter for allowCredentials
    *******************************************************************************/
   public QJavalinCorsPolicy withAllowCredentials(boolean allowCredentials)
   {
      this.allowCredentials = allowCredentials;
      return (this);
   }



   /*******************************************************************************
    ** Getter for allowedMethods
    *******************************************************************************/
   public List<String> getAllowedMethods()
   {
      return (this.allowedMethods);
   }



   /*******************************************************************************
    ** Setter for allowedMethods
    *******************************************************************************/
   public void setAllowedMethods(List<String> allowedMethods)
   {
      this.allowedMethods = allowedMethods;
   }



   /*******************************************************************************
    ** Fluent setter for allowedMethods
    *******************************************************************************/
   public QJavalinCorsPolicy withAllowedMethods(List<String> allowedMethods)
   {
      this.allowedMethods = allowedMethods;
      return (this);
   }



   /*******************************************************************************
    ** Getter for allowedHeaders
    *******************************************************************************/
   public List<String> getAllowedHeaders()
   {
      return (this.allowedHeaders);
   }



   /*******************************************************************************
    ** Setter for allowedHeaders
    *******************************************************************************/
   public void setAllowedHeaders(List<String> allowedHeaders)
   {
      this.allowedHeaders = allowedHeaders;
   }



   /*******************************************************************************
    ** Fluent setter for allowedHeaders
    *******************************************************************************/
   public QJavalinCorsPolicy withAllowedHeaders(List<String> allowedHeaders)
   {
      this.allowedHeaders = allowedHeaders;
      return (this);
   }



   /*******************************************************************************
    ** Getter for exposedHeaders
    *******************************************************************************/
   public List<String> getExposedHeaders()
   {
      return (this.exposedHeaders);
   }



   /*******************************************************************************
    ** Setter for exposedHeaders
    *******************************************************************************/
   public void setExposedHeaders(List<String> exposedHeaders)
   {
      this.exposedHeaders = exposedHeaders;
   }



   /*******************************************************************************
    ** Fluent setter for exposedHeaders
    *******************************************************************************/
   public QJavalinCorsPolicy withExposedHeaders(List<String> exposedHeaders)
   {
      this.exposedHeaders = exposedHeaders;
      return (this);
   }



   /*******************************************************************************
    ** Getter for maxAgeSeconds
    *******************************************************************************/
   public int getMaxAgeSeconds()
   {
      return (this.maxAgeSeconds);
   }



   /*******************************************************************************
    ** Setter for maxAgeSeconds
    *******************************************************************************/
   public void setMaxAgeSeconds(int maxAgeSeconds)
   {
      this.maxAgeSeconds = maxAgeSeconds;
   }



   /*******************************************************************************
    ** Fluent setter for maxAgeSeconds
    *******************************************************************************/
   public QJavalinCorsPolicy withMaxAgeSeconds(int maxAgeSeconds)
   {
      this.maxAgeSeconds = maxAgeSeconds;
      return (this);
   }



   /*******************************************************************************
    ** Getter for additional pathPatterns beyond the UI API routes.
    *******************************************************************************/
   public List<String> getPathPatterns()
   {
      return (this.pathPatterns);
   }



   /*******************************************************************************
    ** Setter for additional pathPatterns beyond the UI API routes.
    *******************************************************************************/
   public void setPathPatterns(List<String> pathPatterns)
   {
      this.pathPatterns = pathPatterns;
   }



   /*******************************************************************************
    ** Fluent setter for additional pathPatterns beyond the UI API routes.
    *******************************************************************************/
   public QJavalinCorsPolicy withPathPatterns(List<String> pathPatterns)
   {
      this.pathPatterns = pathPatterns;
      return (this);
   }
}
