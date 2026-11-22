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


import java.util.Map;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** The /data routes do not let a person set a field that is not editable.
 *******************************************************************************/
class NonEditableFieldsHttpTest extends QJavalinTestBase
{

   /*******************************************************************************
    ** A person's email is not editable.
    *******************************************************************************/
   @BeforeEach
   void emailIsNotEditable() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PERSON).getField("email").setIsEditable(false);
      restartServerWithInstance(instance);
   }



   /*******************************************************************************
    ** An update that would change the email is refused as bad input, the message
    ** names the field and does not repeat the value, and nothing is stored.
    *******************************************************************************/
   @Test
   void testAnUpdateThatWouldChangeAFieldThatIsNotEditableIsRefused()
   {
      String before = people();

      HttpResponse<String> refused = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json")
         .body(Map.of("firstName", "Changed", "email", "forged@example.com")).asString();
      assertEquals(400, refused.getStatus(), refused.getBody());
      assertTrue(refused.getBody().contains("Email cannot be changed."), refused.getBody());
      assertFalse(refused.getBody().contains("forged"), refused.getBody());
      assertEquals(before, people(), "not even the first name is stored");
   }



   /*******************************************************************************
    ** An update that sends the stored email back with a change is stored.
    *******************************************************************************/
   @Test
   void testAnUpdateThatSendsTheStoredValueBackIsStored()
   {
      JSONObject person = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/data/person/4").asString().getBody()).getJSONObject("values");

      HttpResponse<String> stored = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json")
         .body(Map.of("firstName", "Changed", "email", person.getString("email"), "createDate", person.getString("createDate"))).asString();
      assertEquals(200, stored.getStatus(), stored.getBody());

      JSONObject after = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/data/person/4").asString().getBody()).getJSONObject("values");
      assertEquals("Changed", after.getString("firstName"));
      assertEquals(person.getString("email"), after.getString("email"));
      assertEquals(person.getString("createDate"), after.getString("createDate"));
   }



   /*******************************************************************************
    ** An insert that carries an email says so and adds nobody.
    *******************************************************************************/
   @Test
   void testAnInsertThatCarriesAFieldThatIsNotEditableIsRefused()
   {
      String before = people();

      HttpResponse<String> refused = Unirest.post(BASE_URL + "/data/person").header("Content-Type", "application/json")
         .body(Map.of("firstName", "Bobby", "lastName", "Hull", "email", "bobby@example.com")).asString();
      assertTrue(refused.getBody().contains("Email cannot be set."), refused.getStatus() + ": " + refused.getBody());
      assertEquals(400, refused.getStatus(), refused.getBody());
      assertEquals(before, people(), "nobody was added");
   }



   /*******************************************************************************
    ** Every person, as the query route gives them.
    *******************************************************************************/
   private static String people()
   {
      HttpResponse<String> query = Unirest.get(BASE_URL + "/data/person").asString();
      assertEquals(200, query.getStatus(), query.getBody());
      return (JsonUtils.toJSONObject(query.getBody()).getJSONArray("records").toString());
   }
}
