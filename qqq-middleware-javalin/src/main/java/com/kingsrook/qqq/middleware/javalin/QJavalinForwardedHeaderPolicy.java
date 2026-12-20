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


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import io.javalin.http.Context;
import org.apache.commons.lang3.BooleanUtils;


/*******************************************************************************
 ** How the server derives its own public origin from a request, and whether it
 ** trusts the reverse-proxy headers {@code X-Forwarded-Host} and
 ** {@code X-Forwarded-Proto} to do so (Auth Review A-4).
 **
 ** <p>By default ({@code trustForwardedHeaders=false}) those headers are
 ** ignored: a client can send them directly, so the server's origin is the
 ** request's own scheme plus its {@code Host} header.  A deployment behind a
 ** reverse proxy that sets (and overwrites any client-supplied) forwarded
 ** headers turns trust on with
 ** {@link QApplicationJavalinServer#withTrustForwardedHeaders(Boolean)} or the
 ** system property {@value #TRUST_FORWARDED_HEADERS_PROPERTY}{@code =true};
 ** the first forwarded value is then used, after validation.  A deployment may
 ** instead (or as well) name its canonical public origin with
 ** {@link QApplicationJavalinServer#withPublicOrigin(String)} or the system
 ** property {@value #PUBLIC_ORIGIN_PROPERTY}.</p>
 **
 ** <p>Used by the CSRF guard (which origins are this server's own), the
 ** post-logout redirect policy and the terminal-login verification URL.
 ** Configured JVM-wide at server start, like the session cookie settings;
 ** when no server configured it, the system properties apply.</p>
 *******************************************************************************/
public final class QJavalinForwardedHeaderPolicy
{
   public static final String TRUST_FORWARDED_HEADERS_PROPERTY = "qqq.javalin.trustForwardedHeaders";
   public static final String PUBLIC_ORIGIN_PROPERTY           = "qqq.javalin.publicOrigin";

   private static final Pattern HOST_PATTERN = Pattern.compile("[A-Za-z0-9.\\-]{1,253}(:[0-9]{1,5})?|\\[[0-9A-Fa-f:.]{2,45}](:[0-9]{1,5})?");

   private static volatile QJavalinForwardedHeaderPolicy configured = null;

   private final boolean trustForwardedHeaders;
   private final String  publicOrigin;



   /*******************************************************************************
    ** A policy.
    **
    ** @param trustForwardedHeaders whether X-Forwarded-Host / -Proto are trusted
    ** @param publicOrigin the canonical public origin (scheme://host[:port]), or null
    ** @throws IllegalArgumentException when publicOrigin is not a valid origin
    *******************************************************************************/
   public QJavalinForwardedHeaderPolicy(boolean trustForwardedHeaders, String publicOrigin)
   {
      this.trustForwardedHeaders = trustForwardedHeaders;
      if(StringUtils.hasContent(publicOrigin))
      {
         String normalized = QJavalinCsrfGuard.normalizeWithoutDefaultPort(publicOrigin.trim());
         if(normalized == null)
         {
            throw (new IllegalArgumentException("publicOrigin must be an origin (scheme://host[:port])"));
         }
         this.publicOrigin = normalized;
      }
      else
      {
         this.publicOrigin = null;
      }
   }



   /*******************************************************************************
    ** The policy the system properties describe (trust off, no public origin,
    ** when unset).
    *******************************************************************************/
   public static QJavalinForwardedHeaderPolicy fromSystemProperties()
   {
      return (new QJavalinForwardedHeaderPolicy(resolveTrustForwardedHeaders(null), resolvePublicOrigin(null)));
   }



   /*******************************************************************************
    ** Whether forwarded headers are trusted: the explicit setting, else the
    ** {@value #TRUST_FORWARDED_HEADERS_PROPERTY} system property, else false.
    *******************************************************************************/
   public static boolean resolveTrustForwardedHeaders(Boolean explicit)
   {
      if(explicit != null)
      {
         return (explicit);
      }
      String property = System.getProperty(TRUST_FORWARDED_HEADERS_PROPERTY);
      return (property != null && !property.isBlank() && BooleanUtils.isTrue(ValueUtils.getValueAsBoolean(property.trim())));
   }



   /*******************************************************************************
    ** The canonical public origin: the explicit setting, else the
    ** {@value #PUBLIC_ORIGIN_PROPERTY} system property, else null.
    *******************************************************************************/
   public static String resolvePublicOrigin(String explicit)
   {
      if(StringUtils.hasContent(explicit))
      {
         return (explicit.trim());
      }
      String property = System.getProperty(PUBLIC_ORIGIN_PROPERTY);
      return (StringUtils.hasContent(property) ? property.trim() : null);
   }



   /*******************************************************************************
    ** The JVM-wide policy: as configured at server start, else from the system
    ** properties.
    *******************************************************************************/
   public static QJavalinForwardedHeaderPolicy current()
   {
      QJavalinForwardedHeaderPolicy policy = configured;
      return (policy != null ? policy : fromSystemProperties());
   }



   /*******************************************************************************
    ** Set the JVM-wide policy (null: back to the system properties).
    *******************************************************************************/
   public static void configure(QJavalinForwardedHeaderPolicy policy)
   {
      configured = policy;
   }



   /*******************************************************************************
    ** Back to the system properties.
    *******************************************************************************/
   public static void reset()
   {
      configure(null);
   }



   /*******************************************************************************
    ** Every origin under which this request reached this server: its direct
    ** origin (request scheme + Host); when trusted, the forwarded origin; and
    ** the configured public origin.
    *******************************************************************************/
   public List<String> serverOrigins(Context context)
   {
      List<String> origins = new ArrayList<>();
      String       direct  = directOrigin(context);
      if(direct != null)
      {
         origins.add(direct);
      }
      if(trustForwardedHeaders)
      {
         String forwarded = forwardedOrigin(context);
         if(forwarded != null && !origins.contains(forwarded))
         {
            origins.add(forwarded);
         }
      }
      if(publicOrigin != null && !origins.contains(publicOrigin))
      {
         origins.add(publicOrigin);
      }
      return (origins);
   }



   /*******************************************************************************
    ** The single public origin to build absolute links with: the configured
    ** public origin, else (when trusted) the forwarded origin, else the direct
    ** origin, else {@code <scheme>://localhost}.
    *******************************************************************************/
   public String publicOrigin(Context context)
   {
      if(publicOrigin != null)
      {
         return (publicOrigin);
      }
      if(trustForwardedHeaders)
      {
         String forwarded = forwardedOrigin(context);
         if(forwarded != null)
         {
            return (forwarded);
         }
      }
      String direct = directOrigin(context);
      return (direct != null ? direct : directScheme(context) + "://localhost");
   }



   /*******************************************************************************
    ** The request's own origin: its connection scheme and Host header (never a
    ** forwarded header), or null when Host is missing or malformed.
    *******************************************************************************/
   static String directOrigin(Context context)
   {
      String host = validHost(context.header("Host"));
      return (host == null ? null : directScheme(context) + "://" + host.toLowerCase(Locale.ROOT));
   }



   /*******************************************************************************
    ** The origin a reverse proxy reports: first X-Forwarded-Proto (http/https,
    ** else the connection scheme) and first X-Forwarded-Host (else Host), each
    ** validated; null when no valid host.
    *******************************************************************************/
   static String forwardedOrigin(Context context)
   {
      String proto  = firstValue(context.header("X-Forwarded-Proto"));
      String scheme = ("https".equalsIgnoreCase(proto) || "http".equalsIgnoreCase(proto)) ? proto.toLowerCase(Locale.ROOT) : directScheme(context);

      String host = validHost(firstValue(context.header("X-Forwarded-Host")));
      if(host == null)
      {
         host = validHost(context.header("Host"));
      }
      return (host == null ? null : scheme + "://" + host.toLowerCase(Locale.ROOT));
   }



   /*******************************************************************************
    ** The connection's own scheme (never X-Forwarded-Proto).
    *******************************************************************************/
   private static String directScheme(Context context)
   {
      return ("https".equalsIgnoreCase(context.scheme()) ? "https" : "http");
   }



   /*******************************************************************************
    ** The host (with optional port) when well-formed, else null.
    *******************************************************************************/
   private static String validHost(String host)
   {
      if(host == null)
      {
         return (null);
      }
      String trimmed = host.trim();
      return (HOST_PATTERN.matcher(trimmed).matches() ? trimmed : null);
   }



   /*******************************************************************************
    ** The first comma-separated value of a header, stripped; null if none.
    *******************************************************************************/
   private static String firstValue(String value)
   {
      if(value == null)
      {
         return (null);
      }
      String first = value.split(",", 2)[0].trim();
      return (first.isEmpty() ? null : first);
   }



   /*******************************************************************************
    ** Getter for trustForwardedHeaders.
    *******************************************************************************/
   public boolean getTrustForwardedHeaders()
   {
      return (this.trustForwardedHeaders);
   }



   /*******************************************************************************
    ** Getter for publicOrigin (normalized, without a default port), or null.
    *******************************************************************************/
   public String getPublicOrigin()
   {
      return (this.publicOrigin);
   }
}
