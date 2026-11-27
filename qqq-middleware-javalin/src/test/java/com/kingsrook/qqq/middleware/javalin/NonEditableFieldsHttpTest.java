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


import java.util.LinkedHashMap;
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
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** The /data routes do not let a person change a field that is not editable;
 ** a record is created with the values it is given, also for such a field.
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
    ** An insert that carries an email is stored with it.  The person it created
    ** is then held to the rule: an update that would change the email is refused.
    *******************************************************************************/
   @Test
   void testAnInsertThatCarriesAFieldThatIsNotEditableIsStored()
   {
      String before = people();

      HttpResponse<String> created = Unirest.post(BASE_URL + "/data/person").header("Content-Type", "application/json")
         .body(Map.of("firstName", "Bobby", "lastName", "Hull", "email", "bobby@example.com")).asString();
      assertEquals(200, created.getStatus(), created.getBody());
      int id = idOfTheRecordCreated(created);
      assertEquals("bobby@example.com", valuesOf("person", id).getString("email"));
      assertNotEquals(before, people(), "a person was added");

      assertAnUpdateIsRefused("person", id, Map.of("firstName", "Changed", "email", "forged@example.com"));
      assertEquals("bobby@example.com", valuesOf("person", id).getString("email"));
      assertEquals("Bobby", valuesOf("person", id).getString("firstName"));
   }



   /*******************************************************************************
    ** A pet's owner, and its species, are not editable.  A pet is created with
    ** its owner named in the request, as a screen that adds a pet to a person
    ** sends it; and a pet sent with a new person is created with the species it
    ** carries, and that person as its owner.  The owner of a pet is not changed
    ** afterwards.
    *******************************************************************************/
   @Test
   void testAChildIsCreatedWithItsLinkToItsParentAndTheLinkIsNotChangedAfterwards() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PET).getField("ownerPersonId").setIsEditable(false);
      instance.getTable(TestUtils.TABLE_NAME_PET).getField("species").setIsEditable(false);
      restartServerWithInstance(instance);
      assertEquals("Tyler", valuesOf("person", 4).getString("firstName"), "the person the pet is created for");

      HttpResponse<String> created = Unirest.post(BASE_URL + "/data/pet").header("Content-Type", "application/json")
         .body(Map.of("name", "Rex", "species", "dog", "ownerPersonId", 4)).asString();
      assertEquals(200, created.getStatus(), created.getBody());
      int petId = idOfTheRecordCreated(created);
      assertEquals(4, valuesOf("pet", petId).getInt("ownerPersonId"));
      assertEquals("dog", valuesOf("pet", petId).getString("species"));

      HttpResponse<String> withItsParent = Unirest.post(BASE_URL + "/data/person").multiPartContent()
         .field("firstName", "Bobby").field("lastName", "Hull").field("email", "bobby@example.com")
         .field("associations", """
            {"pets": [{"name": "Fido", "species": "cat"}]}""")
         .asString();
      assertEquals(200, withItsParent.getStatus(), withItsParent.getBody());
      int       personId = idOfTheRecordCreated(withItsParent);
      JSONArray pets     = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/data/pet").asString().getBody()).getJSONArray("records");
      boolean   found    = false;
      for(int i = 0; i < pets.length(); i++)
      {
         JSONObject pet = pets.getJSONObject(i).getJSONObject("values");
         if("Fido".equals(pet.getString("name")))
         {
            assertEquals("cat", pet.getString("species"));
            assertEquals(personId, pet.getInt("ownerPersonId"));
            found = true;
         }
      }
      assertTrue(found, "the pet sent with the person was created: " + pets);

      assertAnUpdateIsRefused("pet", petId, Map.of("name", "Changed", "ownerPersonId", 5));
      assertEquals(4, valuesOf("pet", petId).getInt("ownerPersonId"));
      assertEquals("Rex", valuesOf("pet", petId).getString("name"));
   }



   /*******************************************************************************
    ** A copy is an insert that carries the values of the record it was made
    ** from, the ones that are not editable among them: it is stored with them.
    ** The copy is then held to the rule as any other record.
    *******************************************************************************/
   @Test
   void testACopyIsCreatedWithTheValuesOfItsSource()
   {
      JSONObject          source = valuesOf("person", 4);
      Map<String, Object> copy   = new LinkedHashMap<>();
      for(String name : List.of("firstName", "lastName", "birthDate", "email", "createDate", "modifyDate"))
      {
         copy.put(name, source.get(name));
      }

      HttpResponse<String> created = Unirest.post(BASE_URL + "/data/person").header("Content-Type", "application/json").body(copy).asString();
      assertEquals(200, created.getStatus(), created.getBody());
      int id = idOfTheRecordCreated(created);
      assertTrue(id != 4, "the copy is a record of its own");
      assertEquals(source.getString("email"), valuesOf("person", id).getString("email"));
      assertEquals(source.getString("firstName"), valuesOf("person", id).getString("firstName"));

      assertAnUpdateIsRefused("person", id, Map.of("email", "forged@example.com"));
      assertEquals(source.getString("email"), valuesOf("person", id).getString("email"));
   }



   /*******************************************************************************
    ** The key of the record an insert answered with.
    *******************************************************************************/
   private static int idOfTheRecordCreated(HttpResponse<String> created)
   {
      return (JsonUtils.toJSONObject(created.getBody()).getJSONArray("records").getJSONObject(0).getJSONObject("values").getInt("id"));
   }



   /*******************************************************************************
    ** The values of a record, as the get route gives them.
    *******************************************************************************/
   private static JSONObject valuesOf(String table, int id)
   {
      HttpResponse<String> get = Unirest.get(BASE_URL + "/data/" + table + "/" + id).asString();
      assertEquals(200, get.getStatus(), get.getBody());
      return (JsonUtils.toJSONObject(get.getBody()).getJSONObject("values"));
   }



   /*******************************************************************************
    ** An update that would change a field that is not editable is answered with
    ** 400 and says the field cannot be changed.
    *******************************************************************************/
   private static void assertAnUpdateIsRefused(String table, int id, Map<String, Object> values)
   {
      HttpResponse<String> refused = Unirest.patch(BASE_URL + "/data/" + table + "/" + id).header("Content-Type", "application/json").body(values).asString();
      assertEquals(400, refused.getStatus(), refused.getBody());
      assertTrue(refused.getBody().contains("cannot be changed."), refused.getBody());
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
