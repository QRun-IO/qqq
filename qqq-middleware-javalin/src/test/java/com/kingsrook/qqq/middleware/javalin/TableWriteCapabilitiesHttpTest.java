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


import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.health.HealthMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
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
    ** Records sent with their parent are held to their own table: the history of
    ** a ledger takes no write from a person, by itself or sent with its ledger.
    ** A refusal is 403, it says which write the table does not take, and the
    ** ledger and every entry of its history are what they were.  The delete of
    ** the ledger still takes its history with it.
    *******************************************************************************/
   @Test
   void testRecordsSentWithTheirParentAreHeldToTheirOwnTable() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      instance.addTable(new QTableMetaData().withName("ledger").withLabel("Ledger").withBackendName(TestUtils.BACKEND_NAME_MEMORY).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withAssociation(new Association().withName("history").withAssociatedTableName("ledgerHistory").withJoinName("ledgerJoinHistory")));
      instance.addTable(new QTableMetaData().withName("ledgerHistory").withLabel("Ledger History").withBackendName(TestUtils.BACKEND_NAME_MEMORY).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("ledgerId", QFieldType.INTEGER))
         .withField(new QFieldMetaData("entry", QFieldType.STRING))
         .withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE));
      instance.addJoin(new QJoinMetaData().withName("ledgerJoinHistory").withLeftTable("ledger").withRightTable("ledgerHistory").withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "ledgerId")));
      restartServerWithInstance(instance);
      MemoryRecordStore.getInstance().reset();
      seed(instance, "ledger", new QRecord().withValue("id", 1).withValue("name", "one"), new QRecord().withValue("id", 2).withValue("name", "two"));
      seed(instance, "ledgerHistory",
         new QRecord().withValue("id", 11).withValue("ledgerId", 1).withValue("entry", "opened"),
         new QRecord().withValue("id", 12).withValue("ledgerId", 1).withValue("entry", "posted"),
         new QRecord().withValue("id", 21).withValue("ledgerId", 2).withValue("entry", "opened"));
      List<String> before = rows(instance, "ledger", "ledgerHistory");

      Map<String, String> refusals = new LinkedHashMap<>();
      refusals.put("{\"history\":[{\"id\":\"11\",\"entry\":\"rewritten\"},{\"id\":\"12\"}]}", "Records of Ledger History cannot be changed.");
      refusals.put("{\"history\":[{\"entry\":\"added\"}]}", "Records cannot be added to Ledger History.");
      refusals.put("{\"history\":[]}", "Records of Ledger History cannot be deleted.");
      for(Map.Entry<String, String> refusal : refusals.entrySet())
      {
         for(boolean put : List.of(false, true))
         {
            HttpResponse<String> response = (put ? Unirest.put(BASE_URL + "/data/ledger/1") : Unirest.patch(BASE_URL + "/data/ledger/1"))
               .multiPartContent().field("name", "changed").field("associations", refusal.getKey()).asString();
            assertEquals(403, response.getStatus(), refusal.getKey() + ": " + response.getBody());
            assertTrue(response.getBody().contains(refusal.getValue()), response.getBody());
            assertEquals(before, rows(instance, "ledger", "ledgerHistory"), "the ledger and its history are what they were, after " + refusal.getKey());
         }
      }

      HttpResponse<String> insert = Unirest.post(BASE_URL + "/data/ledger").multiPartContent().field("name", "three").field("associations", "{\"history\":[{\"entry\":\"added\"}]}").asString();
      assertEquals(403, insert.getStatus(), insert.getBody());
      assertTrue(insert.getBody().contains("Records cannot be added to Ledger History."), insert.getBody());
      assertEquals(before, rows(instance, "ledger", "ledgerHistory"), "no ledger was added");

      HttpResponse<String> byItself = Unirest.patch(BASE_URL + "/data/ledger/1").multiPartContent().field("name", "changed").asString();
      assertEquals(200, byItself.getStatus(), byItself.getBody());
      assertTrue(rows(instance, "ledger").contains("{id=1, name=changed}"), "a ledger by itself is the person's to change");

      HttpResponse<String> delete = Unirest.delete(BASE_URL + "/data/ledger/1").asString();
      assertEquals(200, delete.getStatus(), delete.getBody());
      assertEquals(List.of("{id=2, name=two}", "{entry=opened, id=21, ledgerId=2}"), rows(instance, "ledger", "ledgerHistory"), "the delete of a ledger takes its history with it");
   }



   /*******************************************************************************
    ** The same on core's own tables: a person who may change a health check
    ** changes it, and does not add to, change or remove its results with it.
    *******************************************************************************/
   @Test
   void testTheResultsOfAHealthCheckAreNotWrittenWithIt() throws Exception
   {
      QInstance instance = TestUtils.defineInstance();
      new HealthMetaDataProvider().defineAll(instance, TestUtils.BACKEND_NAME_MEMORY, null);
      instance.getAuthentication().setCustomizer(new QCodeReference(MayWriteHealth.class));
      restartServerWithInstance(instance);
      MemoryRecordStore.getInstance().reset();
      seed(instance, HealthMetaDataProvider.CHECK_TABLE, new QRecord().withValue("id", 1).withValue("name", "database").withValue("label", "Database").withValue("enabled", true).withValue("intervalSeconds", 60));
      seed(instance, HealthMetaDataProvider.RESULT_TABLE,
         new QRecord().withValue("id", 101).withValue("healthCheckId", 1).withValue("slot", 1L).withValue("status", "DOWN").withValue("message", "the database was down").withValue("onDemandRequestId", ""),
         new QRecord().withValue("id", 102).withValue("healthCheckId", 1).withValue("slot", 2L).withValue("status", "UP").withValue("message", "ok").withValue("onDemandRequestId", ""));
      List<String> before = rows(instance, HealthMetaDataProvider.CHECK_TABLE, HealthMetaDataProvider.RESULT_TABLE);

      for(String results : List.of("[]", "[{\"id\":\"102\"}]", "[{\"id\":\"101\",\"status\":\"UP\"},{\"id\":\"102\"}]", "[{\"id\":\"101\"},{\"id\":\"102\"},{\"status\":\"UP\",\"message\":\"added\",\"slot\":\"9\"}]"))
      {
         HttpResponse<String> response = Unirest.patch(BASE_URL + "/data/" + HealthMetaDataProvider.CHECK_TABLE + "/1")
            .multiPartContent().field("intervalSeconds", "30").field("associations", "{\"results\":" + results + "}").asString();
         assertEquals(403, response.getStatus(), results + ": " + response.getBody());
         assertEquals(before, rows(instance, HealthMetaDataProvider.CHECK_TABLE, HealthMetaDataProvider.RESULT_TABLE), "the check and its results are what they were, after " + results);
      }

      HttpResponse<String> byItself = Unirest.patch(BASE_URL + "/data/" + HealthMetaDataProvider.CHECK_TABLE + "/1").multiPartContent().field("intervalSeconds", "30").asString();
      assertEquals(200, byItself.getStatus(), byItself.getBody());
      assertTrue(rows(instance, HealthMetaDataProvider.CHECK_TABLE).get(0).contains("intervalSeconds=30"), "the check by itself is the person's to change");
      assertEquals(before.subList(1, 3), rows(instance, HealthMetaDataProvider.RESULT_TABLE));
   }



   /*******************************************************************************
    ** A session that may read and write the health tables.
    *******************************************************************************/
   public static class MayWriteHealth implements QAuthenticationModuleCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeSession(QInstance instance, QSession session, Map<String, Object> context)
      {
         session.withPermissions("health.read", "health.write");
      }
   }



   /*******************************************************************************
    ** Written by the system.
    *******************************************************************************/
   private static void seed(QInstance instance, String tableName, QRecord... records) throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(instance, new QSystemUserSession()), () ->
      {
         InsertInput insertInput = new InsertInput(tableName);
         insertInput.setRecords(new ArrayList<>(List.of(records)));
         for(QRecord record : new InsertAction().execute(insertInput).getRecords())
         {
            assertEquals(List.of(), record.getErrors());
         }
      });
   }



   /*******************************************************************************
    ** Every row of the tables, with the values it has (but for the dates the
    ** server sets), read as the system: table by table, each sorted.
    *******************************************************************************/
   private static List<String> rows(QInstance instance, String... tableNames) throws Exception
   {
      List<String> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(instance, new QSystemUserSession()), () ->
      {
         for(String tableName : tableNames)
         {
            List<String> rowsOfTable = new ArrayList<>();
            for(QRecord record : new QueryAction().execute(new QueryInput(tableName)).getRecords())
            {
               Map<String, Serializable> values = new TreeMap<>(record.getValues());
               values.remove("createDate");
               values.remove("modifyDate");
               values.values().removeIf(Objects::isNull);
               rowsOfTable.add(values.toString());
            }
            rows.addAll(rowsOfTable.stream().sorted().toList());
         }
      });
      return (rows);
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
