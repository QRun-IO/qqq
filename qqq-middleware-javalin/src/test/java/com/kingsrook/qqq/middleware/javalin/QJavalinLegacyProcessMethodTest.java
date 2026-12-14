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


import java.util.List;
import java.util.UUID;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Regression tests (Auth Review A-2): the legacy process routes that start,
 ** run or cancel a process are POST only, so a cross-site GET (which the CSRF
 ** guard never inspects) cannot trigger them; a GET is refused with 405 and
 ** {@code Allow: POST}, and a forged cookie POST is refused by the CSRF guard,
 ** on the standalone {@link QJavalinImplementation} server (the same checks on
 ** {@link QApplicationJavalinServer} live in QJavalinCsrfGuardTest, which owns
 ** that server's lifecycle).
 *******************************************************************************/
class QJavalinLegacyProcessMethodTest extends QJavalinTestBase
{
   private static final String EVIL_ORIGIN = "https://evil.example";



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void resetUnirest()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void restoreUnirest()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    ** Standalone server: GET to a mutating process route is 405 Allow: POST.
    *******************************************************************************/
   @Test
   void standaloneRefusesGetOnMutatingProcessRoutes()
   {
      assertGetRefused(BASE_URL);
   }



   /*******************************************************************************
    ** Standalone server: a forged cookie POST is refused by the CSRF guard, while
    ** a same-origin POST reaches the process.
    *******************************************************************************/
   @Test
   void standaloneCsrfGuardsMutatingProcessPosts()
   {
      String cookie = "sessionId=" + UUID.randomUUID();
      for(String path : mutatingPaths())
      {
         HttpResponse<String> forged = Unirest.post(BASE_URL + path).header("Cookie", cookie).header("Origin", EVIL_ORIGIN).asString();
         assertThat(forged.getStatus()).as(path).isEqualTo(403);
         assertThat(new JSONObject(forged.getBody()).getString("code")).isEqualTo(QJavalinCsrfGuard.CODE_CSRF_REJECTED);
      }

      HttpResponse<String> sameOrigin = Unirest.post(BASE_URL + "/processes/greet/init?recordsParam=recordIds&recordIds=2,3")
         .header("Cookie", cookie).header("Origin", BASE_URL).asString();
      assertThat(sameOrigin.getStatus()).isEqualTo(200);
      assertThat(new JSONObject(sameOrigin.getBody()).has("processUUID")).isTrue();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   static void assertGetRefused(String base)
   {
      for(String path : mutatingPaths())
      {
         HttpResponse<String> response = Unirest.get(base + path).header("Cookie", "sessionId=" + UUID.randomUUID()).asString();
         assertThat(response.getStatus()).as(path).isEqualTo(405);
         assertThat(response.getHeaders().getFirst("Allow")).as(path).isEqualTo("POST");
         assertThat(response.getBody()).as(path).doesNotContain("processUUID");
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   static List<String> mutatingPaths()
   {
      return (List.of(
         "/processes/greet/init?recordsParam=recordIds&recordIds=2,3",
         "/processes/greet/run?recordsParam=recordIds&recordIds=2,3",
         "/processes/greet/" + UUID.randomUUID() + "/cancel"));
   }
}
