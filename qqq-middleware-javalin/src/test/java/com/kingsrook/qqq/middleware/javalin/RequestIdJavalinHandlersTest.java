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


import com.kingsrook.qqq.backend.core.context.RequestIds;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Every middleware response carries an X-Request-Id (#1232).
 *******************************************************************************/
class RequestIdJavalinHandlersTest extends QJavalinTestBase
{

   /*******************************************************************************
    ** a valid incoming id is echoed; otherwise one is generated - including on
    ** error responses.
    *******************************************************************************/
   @Test
   void testRequestIdHeader()
   {
      HttpResponse<String> response = Unirest.get(BASE_URL + "/metaData").header(RequestIds.HEADER_NAME, "client-request-0001").asString();
      assertEquals(200, response.getStatus());
      assertEquals("client-request-0001", response.getHeaders().getFirst(RequestIds.HEADER_NAME));

      response = Unirest.get(BASE_URL + "/metaData").header(RequestIds.HEADER_NAME, "bad id").asString();
      String generated = response.getHeaders().getFirst(RequestIds.HEADER_NAME);
      assertTrue(RequestIds.isValid(generated));
      assertNotEquals("bad id", generated);

      String other = Unirest.get(BASE_URL + "/metaData").asString().getHeaders().getFirst(RequestIds.HEADER_NAME);
      assertTrue(RequestIds.isValid(other));
      assertNotEquals(generated, other);

      response = Unirest.get(BASE_URL + "/data/notATable/1").asString();
      assertTrue(response.getStatus() >= 400);
      assertTrue(RequestIds.isValid(response.getHeaders().getFirst(RequestIds.HEADER_NAME)));
   }

}
