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
import io.javalin.http.Context;


/*******************************************************************************
 ** Which {@code postLogoutRedirectUri} values {@code POST /qqq/v1/logout} may
 ** hand to the identity provider (OIDC {@code post_logout_redirect_uri}, Auth0
 ** {@code returnTo}), so the logout endpoint can never be used as an open
 ** redirect.
 **
 ** <p>A value is allowed only when it is an absolute {@code https} URL (or
 ** {@code http} on a loopback host, for local development) of at most
 ** {@value #MAX_LENGTH} characters, with no user-info and no fragment, and
 ** either:</p>
 ** <ul>
 **   <li>equals one of the configured redirect URIs exactly, or</li>
 **   <li>is on one of the configured allowed origins (the server's CORS
 **       allowlist plus any origins configured here), or</li>
 **   <li>is on the server's own origin: the request's scheme and Host, never a
 **       client-supplied X-Forwarded-Host unless proxy trust is configured
 **       (see {@link QJavalinForwardedHeaderPolicy}).</li>
 ** </ul>
 **
 ** <p>Configured by {@link QApplicationJavalinServer} at start (from its CORS
 ** policy and {@code withAllowedPostLogoutRedirectUris}); JVM-wide, like the
 ** session cookie settings.</p>
 *******************************************************************************/
public final class QJavalinPostLogoutRedirectPolicy
{
   public static final int MAX_LENGTH = 2048;

   private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

   private static volatile List<String> allowedOrigins      = List.of();
   private static volatile List<String> allowedRedirectUris = List.of();



   /*******************************************************************************
    ** Not instantiable.
    *******************************************************************************/
   private QJavalinPostLogoutRedirectPolicy()
   {
   }



   /*******************************************************************************
    ** Set the allowlist.  Entries of redirectUrisOrOrigins that are bare origins
    ** (scheme, host and port only) allow any path on that origin; other entries
    ** must match exactly.
    **
    ** @param corsAllowedOrigins the server's CORS allowed origins (may be null)
    ** @param redirectUrisOrOrigins exact redirect URIs or origins (may be null)
    *******************************************************************************/
   public static void configure(Collection<String> corsAllowedOrigins, Collection<String> redirectUrisOrOrigins)
   {
      List<String> origins = new ArrayList<>();
      List<String> uris    = new ArrayList<>();
      if(corsAllowedOrigins != null)
      {
         origins.addAll(corsAllowedOrigins);
      }
      if(redirectUrisOrOrigins != null)
      {
         for(String entry : redirectUrisOrOrigins)
         {
            if(entry == null || entry.isBlank())
            {
               continue;
            }
            if(QJavalinCorsPolicy.normalizeOrigin(entry) != null)
            {
               origins.add(entry.trim());
            }
            else
            {
               uris.add(entry.trim());
            }
         }
      }
      allowedOrigins = List.copyOf(origins);
      allowedRedirectUris = List.copyOf(uris);
   }



   /*******************************************************************************
    ** Clear the allowlist (only the server's own origin is then allowed).
    *******************************************************************************/
   public static void reset()
   {
      configure(null, null);
   }



   /*******************************************************************************
    ** Whether this redirect may be handed to the identity provider.
    **
    ** @param context the logout request (for the server's own origin)
    ** @param redirectUri the requested post-logout redirect
    *******************************************************************************/
   public static boolean isAllowed(Context context, String redirectUri)
   {
      if(redirectUri == null || redirectUri.isEmpty() || redirectUri.length() > MAX_LENGTH || !redirectUri.equals(redirectUri.trim()))
      {
         return (false);
      }

      URI uri;
      try
      {
         uri = new URI(redirectUri);
      }
      catch(Exception e)
      {
         return (false);
      }

      String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
      String host   = uri.getHost() == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
      if(!uri.isAbsolute() || host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null)
      {
         return (false);
      }
      if(!"https".equals(scheme) && !("http".equals(scheme) && LOOPBACK_HOSTS.contains(host)))
      {
         return (false);
      }

      if(allowedRedirectUris.contains(redirectUri))
      {
         return (true);
      }

      String origin = scheme + "://" + uri.getRawAuthority();
      return (new QJavalinCsrfGuard().withAllowedOrigins(allowedOrigins).isTrustedOrigin(context, origin));
   }
}
