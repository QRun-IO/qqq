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


import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QAuthenticationException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.middleware.javalin.executors.utils.DownloadStreamGate;
import io.javalin.http.Context;
import org.eclipse.jetty.http.HttpStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;


/*******************************************************************************
 ** Unit tests for the Auth Review A remediation helpers: the forwarded-header
 ** policy (A-4), the post-logout redirect policy's use of it, the download
 ** stream gate (A-12), safe public 401/403 messages (A-13) and the shared
 ** startup policy (A-19).
 *******************************************************************************/
class QJavalinAuthReviewRemediationTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      System.clearProperty(QJavalinForwardedHeaderPolicy.TRUST_FORWARDED_HEADERS_PROPERTY);
      System.clearProperty(QJavalinForwardedHeaderPolicy.PUBLIC_ORIGIN_PROPERTY);
      System.clearProperty(QJavalinStartupPolicy.SESSION_COOKIE_HTTP_ONLY_PROPERTY);
      System.clearProperty(QJavalinStartupPolicy.CSRF_STRICT_PROPERTY);
      QJavalinForwardedHeaderPolicy.reset();
      QJavalinPostLogoutRedirectPolicy.reset();
   }



   /*******************************************************************************
    ** A mock request.
    *******************************************************************************/
   private static Context request(String scheme, Map<String, String> headers)
   {
      Context context = mock(Context.class);
      when(context.scheme()).thenReturn(scheme);
      headers.forEach((name, value) -> when(context.header(name)).thenReturn(value));
      return (context);
   }



   /*******************************************************************************
    ** Without trust the server's origin is the request's scheme + Host only;
    ** with trust the validated first forwarded values are added; a configured
    ** public origin is always added and wins for building links.
    *******************************************************************************/
   @Test
   void forwardedHeaderPolicyOrigins()
   {
      Context spoofed = request("http", Map.of("Host", "api.example.com", "X-Forwarded-Host", "attacker.example, other", "X-Forwarded-Proto", "https"));

      QJavalinForwardedHeaderPolicy untrusted = new QJavalinForwardedHeaderPolicy(false, null);
      assertThat(untrusted.serverOrigins(spoofed)).containsExactly("http://api.example.com");
      assertThat(untrusted.publicOrigin(spoofed)).isEqualTo("http://api.example.com");

      QJavalinForwardedHeaderPolicy trusted = new QJavalinForwardedHeaderPolicy(true, null);
      assertThat(trusted.serverOrigins(spoofed)).containsExactly("http://api.example.com", "https://attacker.example");
      assertThat(trusted.publicOrigin(spoofed)).isEqualTo("https://attacker.example");
      assertThat(trusted.publicOrigin(request("http", Map.of("Host", "api.example.com", "X-Forwarded-Host", "bad host/x", "X-Forwarded-Proto", "gopher"))))
         .isEqualTo("http://api.example.com");

      QJavalinForwardedHeaderPolicy canonical = new QJavalinForwardedHeaderPolicy(false, "HTTPS://Public.Example.com:443");
      assertThat(canonical.getPublicOrigin()).isEqualTo("https://public.example.com");
      assertThat(canonical.publicOrigin(spoofed)).isEqualTo("https://public.example.com");
      assertThat(canonical.serverOrigins(spoofed)).containsExactly("http://api.example.com", "https://public.example.com");

      assertThat(untrusted.publicOrigin(request("https", Map.of()))).isEqualTo("https://localhost");
      assertThatThrownBy(() -> new QJavalinForwardedHeaderPolicy(false, "https://public.example.com/path")).isInstanceOf(IllegalArgumentException.class);

      System.setProperty(QJavalinForwardedHeaderPolicy.TRUST_FORWARDED_HEADERS_PROPERTY, "true");
      System.setProperty(QJavalinForwardedHeaderPolicy.PUBLIC_ORIGIN_PROPERTY, "https://from-property.example");
      assertThat(QJavalinForwardedHeaderPolicy.current().getTrustForwardedHeaders()).isTrue();
      assertThat(QJavalinForwardedHeaderPolicy.current().getPublicOrigin()).isEqualTo("https://from-property.example");
      QJavalinForwardedHeaderPolicy.configure(untrusted);
      assertThat(QJavalinForwardedHeaderPolicy.current()).isSameAs(untrusted);
   }



   /*******************************************************************************
    ** A spoofed X-Forwarded-Host cannot make an attacker's origin an allowed
    ** post-logout redirect, unless proxy trust is configured.
    *******************************************************************************/
   @Test
   void postLogoutRedirectIgnoresSpoofedForwardedHost()
   {
      Context spoofed = request("https", Map.of("Host", "api.example.com", "X-Forwarded-Host", "attacker.example", "X-Forwarded-Proto", "https"));
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(spoofed, "https://attacker.example/after-logout")).isFalse();
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(spoofed, "https://api.example.com/after-logout")).isTrue();

      QJavalinForwardedHeaderPolicy.configure(new QJavalinForwardedHeaderPolicy(true, null));
      assertThat(QJavalinPostLogoutRedirectPolicy.isAllowed(spoofed, "https://attacker.example/after-logout")).as("trusted proxy").isTrue();
   }



   /*******************************************************************************
    ** The gate rethrows a failure that happened before the first byte, lets the
    ** request continue once streaming starts, and reports later failures as
    ** mid-stream (never writing anything itself).
    *******************************************************************************/
   @Test
   void downloadStreamGate() throws Exception
   {
      ByteArrayOutputStream preStreamSink = new ByteArrayOutputStream();
      DownloadStreamGate    preStream     = new DownloadStreamGate(preStreamSink);
      QPermissionDeniedException denied   = new QPermissionDeniedException("Permission denied: report");
      assertThat(preStream.fail(denied)).isTrue();
      preStream.close();
      assertThat(preStream.hasStarted()).isFalse();
      assertThatThrownBy(preStream::awaitStartOrFailure).isSameAs(denied);
      assertThat(preStreamSink.size()).isZero();

      ByteArrayOutputStream midStreamSink = new ByteArrayOutputStream();
      DownloadStreamGate    midStream     = new DownloadStreamGate(midStreamSink);
      midStream.write(new byte[0], 0, 0);
      assertThat(midStream.hasStarted()).as("an empty write does not start the stream").isFalse();
      midStream.write("a,b\n".getBytes());
      midStream.awaitStartOrFailure();
      assertThat(midStream.fail(new QException("internal detail"))).isFalse();
      midStream.close();
      assertThat(midStreamSink.toString()).isEqualTo("a,b\n");

      DownloadStreamGate empty = new DownloadStreamGate(new ByteArrayOutputStream());
      empty.close();
      empty.awaitStartOrFailure();
      assertThat(empty.hasStarted()).isTrue();
   }



   /*******************************************************************************
    ** 401 / 403 bodies carry only approved public messages; internal detail in
    ** the auth exception (or copied from its cause) is replaced by a generic one.
    *******************************************************************************/
   @Test
   void publicAuthenticationOrPermissionMessages()
   {
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.UNAUTHORIZED, new QAuthenticationException("Session not found.")))
         .isEqualTo("Session not found.");
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.FORBIDDEN, new QPermissionDeniedException("You do not have permission to view this table.")))
         .isEqualTo("You do not have permission to view this table.");

      for(String internal : List.of("Error: java.sql.SQLException: connection refused", "jdbc:postgresql://db:5432 unavailable",
         "NullPointerException in TokenVerifier", "line one\nat com.example.Secret.method", "x".repeat(400)))
      {
         assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.UNAUTHORIZED, new QAuthenticationException(internal)))
            .as(internal).isEqualTo(QJavalinUtils.AUTHENTICATION_REQUIRED_MESSAGE);
      }

      IllegalStateException cause = new IllegalStateException("db password rejected for user qqq");
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.UNAUTHORIZED, new QAuthenticationException("Could not sign in: " + cause.getMessage(), cause)))
         .isEqualTo(QJavalinUtils.AUTHENTICATION_REQUIRED_MESSAGE);
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.FORBIDDEN, new QPermissionDeniedException("Denied", cause)))
         .isEqualTo("Denied");
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.FORBIDDEN, new QPermissionDeniedException((String) null)))
         .isEqualTo(QJavalinUtils.PERMISSION_DENIED_MESSAGE);
      assertThat(QJavalinUtils.publicAuthenticationOrPermissionMessage(HttpStatus.Code.FORBIDDEN, null))
         .isEqualTo(QJavalinUtils.PERMISSION_DENIED_MESSAGE);
   }



   /*******************************************************************************
    ** The shared startup policy: secure defaults, system properties, explicit
    ** settings win; its guard is bound to its forwarded-header policy.
    *******************************************************************************/
   @Test
   void startupPolicyResolution()
   {
      QJavalinStartupPolicy defaults = QJavalinStartupPolicy.fromSystemProperties();
      assertThat(defaults.getSessionCookieHttpOnly()).isTrue();
      assertThat(defaults.getSessionCookieSecure()).isNull();
      assertThat(defaults.getCsrfStrict()).isFalse();
      assertThat(defaults.getForwardedHeaderPolicy().getTrustForwardedHeaders()).isFalse();

      System.setProperty(QJavalinStartupPolicy.SESSION_COOKIE_HTTP_ONLY_PROPERTY, "false");
      System.setProperty(QJavalinStartupPolicy.CSRF_STRICT_PROPERTY, "true");
      System.setProperty(QJavalinForwardedHeaderPolicy.TRUST_FORWARDED_HEADERS_PROPERTY, "true");
      QJavalinStartupPolicy fromProperties = QJavalinStartupPolicy.fromSystemProperties();
      assertThat(fromProperties.getSessionCookieHttpOnly()).isFalse();
      assertThat(fromProperties.getCsrfStrict()).isTrue();
      assertThat(fromProperties.getForwardedHeaderPolicy().getTrustForwardedHeaders()).isTrue();

      QJavalinStartupPolicy explicit = QJavalinStartupPolicy.resolve(true, false, false, false, "https://public.example.com");
      assertThat(explicit.getSessionCookieHttpOnly()).isTrue();
      assertThat(explicit.getSessionCookieSecure()).isFalse();
      assertThat(explicit.getCsrfStrict()).isFalse();
      assertThat(explicit.getForwardedHeaderPolicy().getTrustForwardedHeaders()).isFalse();

      QJavalinCsrfGuard guard = explicit.newCsrfGuard(List.of("https://app.example.com"), List.of("/hook"));
      assertThat(guard.getStrict()).isFalse();
      assertThat(guard.getAllowedOrigins()).containsExactly("https://app.example.com");
      assertThat(guard.getExemptPaths()).containsExactly("/hook");
      assertThat(guard.getForwardedHeaderPolicy()).isSameAs(explicit.getForwardedHeaderPolicy());
   }
}
