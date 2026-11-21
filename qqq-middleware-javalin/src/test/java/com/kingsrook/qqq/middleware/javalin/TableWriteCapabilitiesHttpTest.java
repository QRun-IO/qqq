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
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Insert, update and delete honor the table's declared capabilities on the
 ** /data routes, and an update does not set the date a record was created.
 *******************************************************************************/
class TableWriteCapabilitiesHttpTest extends QJavalinTestBase
{
   private static final List<Capability> WRITES = List.of(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);



   /*******************************************************************************
    ** For each write capability that is off: the route for that write answers
    ** 403 and says why, and every row is what it was; the routes for the writes
    ** the table does take still work.
    *******************************************************************************/
   @Test
   void testAnInsertWithoutItsCapabilityIsRefused() throws Exception
   {
      aWriteWithoutItsCapabilityIsRefused(Capability.TABLE_INSERT);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testAnUpdateWithoutItsCapabilityIsRefused() throws Exception
   {
      aWriteWithoutItsCapabilityIsRefused(Capability.TABLE_UPDATE);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testADeleteWithoutItsCapabilityIsRefused() throws Exception
   {
      aWriteWithoutItsCapabilityIsRefused(Capability.TABLE_DELETE);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void aWriteWithoutItsCapabilityIsRefused(Capability off) throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PERSON).withoutCapability(off);
      restartServerWithInstance(instance);
      TestUtils.primeTestDatabase();
      String before = people();

      HttpResponse<String> refused = write(off);
      assertEquals(403, refused.getStatus(), off + ": " + refused.getBody());
      assertTrue(refused.getBody().contains(switch(off)
      {
         case TABLE_INSERT -> "Records cannot be added to Person.";
         case TABLE_UPDATE -> "Records of Person cannot be changed.";
         default -> "Records of Person cannot be deleted.";
      }), refused.getBody());
      assertEquals(before, people(), "every row is what it was, without " + off);

      for(Capability on : WRITES)
      {
         if(on != off)
         {
            HttpResponse<String> taken = write(on);
            assertEquals(200, taken.getStatus(), on + " without " + off + ": " + taken.getBody());
         }
      }
      assertNotEquals(before, people(), "the writes the table does take were made, without " + off);
   }



   /*******************************************************************************
    ** PUT is an update too.
    *******************************************************************************/
   @Test
   void testAPutWithoutTheUpdateCapabilityIsRefused() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.getTable(TestUtils.TABLE_NAME_PERSON).withoutCapability(Capability.TABLE_UPDATE);
      restartServerWithInstance(instance);
      String before = people();

      HttpResponse<String> refused = Unirest.put(BASE_URL + "/data/person/4").header("Content-Type", "application/json").body(Map.of("firstName", "Changed")).asString();
      assertEquals(403, refused.getStatus(), refused.getBody());
      assertEquals(before, people());
   }



   /*******************************************************************************
    ** An update that carries a create date is stored without it.
    *******************************************************************************/
   @Test
   void testAnUpdateDoesNotSetTheCreateDate() throws Exception
   {
      restartServerWithInstance(TestUtils.defineInstance());
      String created = createDateOf(4);

      HttpResponse<String> update = Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json")
         .body(Map.of("firstName", "Changed", "createDate", "2001-01-01T00:00:00Z")).asString();
      assertEquals(200, update.getStatus(), update.getBody());

      String stored = Unirest.get(BASE_URL + "/data/person/4").asString().getBody();
      assertEquals("Changed", JsonUtils.toJSONObject(stored).getJSONObject("values").getString("firstName"));
      assertEquals(created, createDateOf(4), "the create date is the server's");
   }



   /*******************************************************************************
    ** One write of each kind: a person is added, person 4 is changed, person 3
    ** is deleted.
    *******************************************************************************/
   private static HttpResponse<String> write(Capability kind)
   {
      return (switch(kind)
      {
         case TABLE_INSERT -> Unirest.post(BASE_URL + "/data/person").header("Content-Type", "application/json")
            .body(Map.of("firstName", "Bobby", "lastName", "Hull", "email", "bobby@hull.com")).asString();
         case TABLE_UPDATE -> Unirest.patch(BASE_URL + "/data/person/4").header("Content-Type", "application/json")
            .body(Map.of("firstName", "Changed")).asString();
         default -> Unirest.delete(BASE_URL + "/data/person/3").asString();
      });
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



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String createDateOf(int id)
   {
      HttpResponse<String> get = Unirest.get(BASE_URL + "/data/person/" + id).asString();
      assertEquals(200, get.getStatus(), get.getBody());
      return (JsonUtils.toJSONObject(get.getBody()).getJSONObject("values").getString("createDate"));
   }
}
