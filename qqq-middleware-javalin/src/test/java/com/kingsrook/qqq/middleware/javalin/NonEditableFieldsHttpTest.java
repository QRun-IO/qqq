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


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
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
    ** A form sends a line break in a text value as CR LF, whatever is stored: a
    ** record whose text that is not editable has two lines is sent back whole by
    ** a form, and is stored.
    *******************************************************************************/
   @Test
   void testAFormThatSendsTextOfTwoLinesBackIsStored() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PERSON).getField("lastName").setIsEditable(false);
      restartServerWithInstance(instance);
      TestUtils.runTestSql("UPDATE person SET last_name = 'line one' || CHAR(10) || 'line two' WHERE id = 2", null);

      String asRead = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/data/person/2").asString().getBody()).getJSONObject("values").getString("lastName");
      assertEquals("line one\nline two", asRead);

      for(String verb : List.of("PATCH", "PUT"))
      {
         HttpResponse<String> save = ("PATCH".equals(verb) ? Unirest.patch(BASE_URL + "/data/person/2") : Unirest.put(BASE_URL + "/data/person/2"))
            .multiPartContent().field("firstName", "Changed" + verb).field("lastName", "line one\r\nline two").asString();
         assertEquals(200, save.getStatus(), verb + ": " + save.getBody());

         JSONObject after = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/data/person/2").asString().getBody()).getJSONObject("values");
         assertEquals("Changed" + verb, after.getString("firstName"));
         assertEquals("line one\nline two", after.getString("lastName"), "what is stored is left as it is");
      }

      HttpResponse<String> changed = Unirest.patch(BASE_URL + "/data/person/2").multiPartContent().field("lastName", "line one\r\nline three").asString();
      assertEquals(400, changed.getStatus(), changed.getBody());
   }



   /*******************************************************************************
    ** A person who may change the records of a table and may not read them is
    ** answered the same for the stored value of a field that is not editable as
    ** for any other value: the save is refused, and the answer says nothing of
    ** what is stored.
    *******************************************************************************/
   @Test
   void testAPersonWhoMayNotReadIsAnsweredTheSameWhateverTheySend() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PERSON).getField("email").setIsEditable(false);
      instance.getTable(TestUtils.TABLE_NAME_PERSON).setPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      instance.getAuthentication().setCustomizer(new QCodeReference(MayEditAndNotRead.class));
      restartServerWithInstance(instance);

      String[] stored = new String[1];
      TestUtils.runTestSql("SELECT email FROM person WHERE id = 4", rs ->
      {
         rs.next();
         stored[0] = rs.getString(1);
      });

      HttpResponse<String> read = Unirest.get(BASE_URL + "/data/person/4").asString();
      assertEquals(403, read.getStatus(), read.getBody());

      HttpResponse<String> aGuess = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json").body(Map.of("firstName", "Changed", "email", "a.guess@example.com")).asString();
      HttpResponse<String> theStoredValue = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json").body(Map.of("firstName", "Changed", "email", stored[0])).asString();
      assertEquals(400, aGuess.getStatus(), aGuess.getBody());
      assertEquals(400, theStoredValue.getStatus(), theStoredValue.getBody());
      assertEquals(JsonUtils.toJSONObject(aGuess.getBody()).getString("error"), JsonUtils.toJSONObject(theStoredValue.getBody()).getString("error"));

      HttpResponse<String> withoutIt = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json").body(Map.of("firstName", "Changed")).asString();
      assertEquals(200, withoutIt.getStatus(), "what they may change is theirs to change: " + withoutIt.getBody());
   }



   /*******************************************************************************
    ** A session that may change people and may not read them.
    *******************************************************************************/
   public static class MayEditAndNotRead implements QAuthenticationModuleCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeSession(QInstance instance, QSession session, Map<String, Object> context)
      {
         session.withPermissions("person.edit");
      }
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
