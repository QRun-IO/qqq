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


import java.util.Collection;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import org.apache.commons.lang3.BooleanUtils;


/*******************************************************************************
 ** The one place the session-cookie, CSRF and forwarded-header security
 ** settings are resolved at server start (Auth Review A-19), so the standalone
 ** {@link QJavalinImplementation} server and {@link QApplicationJavalinServer}
 ** get the same defaults.  Each setting is the explicit value, else its system
 ** property, else the secure default:
 **
 ** <ul>
 **   <li>session cookies HttpOnly ({@value #SESSION_COOKIE_HTTP_ONLY_PROPERTY}):
 **       {@code true}.  Only a deployment that still serves the legacy
 **       Material Dashboard (which reads {@code sessionUUID} in the browser)
 **       should turn it off, explicitly;</li>
 **   <li>session cookies Secure ({@value #SESSION_COOKIE_SECURE_PROPERTY}):
 **       automatic (null): Secure except plain HTTP to a loopback host;</li>
 **   <li>CSRF strict mode ({@value #CSRF_STRICT_PROPERTY}): {@code false};</li>
 **   <li>trust X-Forwarded-Host / -Proto
 **       ({@value QJavalinForwardedHeaderPolicy#TRUST_FORWARDED_HEADERS_PROPERTY}):
 **       {@code false}, and the canonical public origin
 **       ({@value QJavalinForwardedHeaderPolicy#PUBLIC_ORIGIN_PROPERTY}): none.</li>
 ** </ul>
 *******************************************************************************/
public final class QJavalinStartupPolicy
{
   public static final String SESSION_COOKIE_HTTP_ONLY_PROPERTY = "qqq.javalin.sessionCookieHttpOnly";
   public static final String SESSION_COOKIE_SECURE_PROPERTY    = "qqq.javalin.sessionCookieSecure";
   public static final String CSRF_STRICT_PROPERTY              = "qqq.javalin.csrfStrict";

   private final boolean                       sessionCookieHttpOnly;
   private final Boolean                       sessionCookieSecure;
   private final boolean                       csrfStrict;
   private final QJavalinForwardedHeaderPolicy forwardedHeaderPolicy;



   /*******************************************************************************
    ** A resolved policy (see {@link #resolve}).
    *******************************************************************************/
   private QJavalinStartupPolicy(boolean sessionCookieHttpOnly, Boolean sessionCookieSecure, boolean csrfStrict, QJavalinForwardedHeaderPolicy forwardedHeaderPolicy)
   {
      this.sessionCookieHttpOnly = sessionCookieHttpOnly;
      this.sessionCookieSecure = sessionCookieSecure;
      this.csrfStrict = csrfStrict;
      this.forwardedHeaderPolicy = forwardedHeaderPolicy;
   }



   /*******************************************************************************
    ** Resolve every setting from its explicit value (null: unset), else its
    ** system property, else the secure default.
    *******************************************************************************/
   public static QJavalinStartupPolicy resolve(Boolean sessionCookieHttpOnly, Boolean sessionCookieSecure, Boolean csrfStrict, Boolean trustForwardedHeaders, String publicOrigin)
   {
      return (new QJavalinStartupPolicy(
         resolveSessionCookieHttpOnly(sessionCookieHttpOnly),
         resolveSessionCookieSecure(sessionCookieSecure),
         resolveCsrfStrict(csrfStrict),
         new QJavalinForwardedHeaderPolicy(QJavalinForwardedHeaderPolicy.resolveTrustForwardedHeaders(trustForwardedHeaders), QJavalinForwardedHeaderPolicy.resolvePublicOrigin(publicOrigin))));
   }



   /*******************************************************************************
    ** The policy with nothing set explicitly (system properties, else defaults).
    *******************************************************************************/
   public static QJavalinStartupPolicy fromSystemProperties()
   {
      return (resolve(null, null, null, null, null));
   }



   /*******************************************************************************
    ** Session cookies HttpOnly: explicit, else property, else true.
    *******************************************************************************/
   public static boolean resolveSessionCookieHttpOnly(Boolean explicit)
   {
      if(explicit != null)
      {
         return (explicit);
      }
      String property = System.getProperty(SESSION_COOKIE_HTTP_ONLY_PROPERTY);
      if(property != null && !property.isBlank())
      {
         return (BooleanUtils.isTrue(ValueUtils.getValueAsBoolean(property.trim())));
      }
      return (true);
   }



   /*******************************************************************************
    ** Session cookies Secure: explicit, else property (unless "auto"), else null
    ** (automatic).
    *******************************************************************************/
   public static Boolean resolveSessionCookieSecure(Boolean explicit)
   {
      if(explicit != null)
      {
         return (explicit);
      }
      String property = System.getProperty(SESSION_COOKIE_SECURE_PROPERTY);
      if(property != null && !property.isBlank() && !"auto".equalsIgnoreCase(property.trim()))
      {
         return (BooleanUtils.isTrue(ValueUtils.getValueAsBoolean(property.trim())));
      }
      return (null);
   }



   /*******************************************************************************
    ** CSRF strict mode: explicit, else property, else false.
    *******************************************************************************/
   public static boolean resolveCsrfStrict(Boolean explicit)
   {
      if(explicit != null)
      {
         return (explicit);
      }
      String property = System.getProperty(CSRF_STRICT_PROPERTY);
      return (property != null && !property.isBlank() && BooleanUtils.isTrue(ValueUtils.getValueAsBoolean(property.trim())));
   }



   /*******************************************************************************
    ** Apply the JVM-wide parts (session cookie flags, forwarded-header policy)
    ** that request-time code reads statically.
    *******************************************************************************/
   public void applyJvmWide()
   {
      QJavalinImplementation.setSessionCookieHttpOnly(sessionCookieHttpOnly);
      QJavalinImplementation.setSessionCookieSecure(sessionCookieSecure);
      QJavalinForwardedHeaderPolicy.configure(forwardedHeaderPolicy);
   }



   /*******************************************************************************
    ** A CSRF guard for this policy: strict mode and the forwarded-header policy
    ** bound to this server instance, plus its allowed origins and exempt paths.
    *******************************************************************************/
   public QJavalinCsrfGuard newCsrfGuard(Collection<String> allowedOrigins, Collection<String> exemptPaths)
   {
      return (new QJavalinCsrfGuard()
         .withAllowedOrigins(allowedOrigins)
         .withStrict(csrfStrict)
         .withExemptPaths(exemptPaths)
         .withForwardedHeaderPolicy(forwardedHeaderPolicy));
   }



   /*******************************************************************************
    ** Getter for sessionCookieHttpOnly.
    *******************************************************************************/
   public boolean getSessionCookieHttpOnly()
   {
      return (this.sessionCookieHttpOnly);
   }



   /*******************************************************************************
    ** Getter for sessionCookieSecure (null: automatic).
    *******************************************************************************/
   public Boolean getSessionCookieSecure()
   {
      return (this.sessionCookieSecure);
   }



   /*******************************************************************************
    ** Getter for csrfStrict.
    *******************************************************************************/
   public boolean getCsrfStrict()
   {
      return (this.csrfStrict);
   }



   /*******************************************************************************
    ** Getter for forwardedHeaderPolicy.
    *******************************************************************************/
   public QJavalinForwardedHeaderPolicy getForwardedHeaderPolicy()
   {
      return (this.forwardedHeaderPolicy);
   }
}
