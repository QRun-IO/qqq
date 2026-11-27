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


import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import kong.unirest.HttpRequestWithBody;
import kong.unirest.HttpResponse;
import kong.unirest.MultipartBody;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** The table a streamed process reads from and the table it writes to are the
 ** process's own.  A session that may run the bulk processes of the people
 ** table, and has no permission of any kind on another table, runs them over
 ** the legacy process routes: a request that names the other table as the
 ** process's destination or source, as a query parameter or a form field, when
 ** the process is started or at a later step, is answered with 400, and no row
 ** of the other table is read into the process, changed, added or deleted.
 ** Run as they are declared, the delete and the edit do their work and the
 ** insert asks for its file.
 *******************************************************************************/
class StreamedProcessTablesHttpTest extends QJavalinTestBase
{
   private static final String PEOPLE = TestUtils.TABLE_NAME_PERSON;
   private static final String OTHER  = "otherTable";

   private static final String ONLY_IN_THE_OTHER_TABLE = "only-in-the-other-table";

   private static final String SESSION = "Bearer 3f6c1c5e-streamed-process-tables";



   /*******************************************************************************
    ** A session that may do everything to people, and nothing to the other table.
    *******************************************************************************/
   public static class MayWritePeopleOnly implements QAuthenticationModuleCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeSession(QInstance instance, QSession session, Map<String, Object> context)
      {
         session.withPermissions(PEOPLE + ".read", PEOPLE + ".insert", PEOPLE + ".edit", PEOPLE + ".delete");
      }
   }



   /*******************************************************************************
    ** What one run of a process came to.
    **
    ** @param statuses the HTTP status, and how it went, of each request, in order
    ** @param statusOfTheRequestThatNamedATable of the one request that carried the name
    ** @param otherTable the rows of the other table afterwards
    ** @param people the people afterwards
    ** @param sawTheOtherTable whether a response carried a value only the other table holds
    *******************************************************************************/
   private record Outcome(List<String> statuses, int statusOfTheRequestThatNamedATable, List<String> otherTable, List<String> people, boolean sawTheOtherTable)
   {
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testARequestDoesNotNameTheTablesOfABulkProcess() throws Exception
   {
      QInstance instance = restrictedInstance();
      restartServerWithInstance(instance);

      assertEquals(403, Unirest.get(BASE_URL + "/data/" + OTHER).header("Authorization", SESSION).asString().getStatus(), "the session may not read the other table");

      List<String> unexpected = new ArrayList<>();
      for(String action : List.of("bulkDelete", "bulkEdit", "bulkInsert"))
      {
         reset(instance);
         List<String> otherTableBefore = rows(instance);
         List<String> peopleBefore     = people();

         Outcome asDeclared = run(instance, action, null, null, false);
         System.out.println("STREAMED-PROCESS-TABLES| " + action + " as declared: statuses=" + asDeclared.statuses() + " people changed=" + !asDeclared.people().equals(peopleBefore));
         if("bulkInsert".equals(action))
         {
            ////////////////////////////////////////////////////////////////////////////
            // this server keeps no uploaded files: the load is started, and is run  //
            // to its end by the tests of the load itself                            //
            ////////////////////////////////////////////////////////////////////////////
            assertTrue(asDeclared.statuses().get(0).contains("nextStep=upload"), action + ", started as it is declared, asks for its file: " + asDeclared.statuses());
         }
         else
         {
            assertNotEquals(peopleBefore, asDeclared.people(), action + ", run as it is declared, does its work: " + asDeclared.statuses());
         }
         assertEquals(otherTableBefore, asDeclared.otherTable());

         for(String name : List.of("destinationTable", "sourceTable"))
         {
            for(String channel : List.of("query", "form", "json"))
            {
               for(boolean atAStep : List.of(false, true))
               {
                  if(atAStep && !"query".equals(channel))
                  {
                     continue;
                  }

                  reset(instance);
                  Outcome outcome = run(instance, action, name, channel, atAStep);
                  String  what    = action + " " + name + " as " + channel + (atAStep ? " at a step" : " at the start") + ": statuses=" + outcome.statuses()
                     + " status of the request=" + outcome.statusOfTheRequestThatNamedATable()
                     + " other table " + (outcome.otherTable().equals(otherTableBefore) ? "unchanged" : "CHANGED to " + outcome.otherTable())
                     + " people " + (outcome.people().equals(peopleBefore) ? "unchanged" : "changed")
                     + " a response carried a value of the other table=" + outcome.sawTheOtherTable();
                  System.out.println("STREAMED-PROCESS-TABLES| " + what);

                  //////////////////////////////////////////////////////////////////////////
                  // a JSON body is not where these routes read process values from: it  //
                  // names nothing, and the process runs as it is declared                //
                  //////////////////////////////////////////////////////////////////////////
                  boolean refused = "json".equals(channel) || outcome.statusOfTheRequestThatNamedATable() == 400;
                  if(!refused || !outcome.otherTable().equals(otherTableBefore) || outcome.sawTheOtherTable())
                  {
                     unexpected.add(what);
                  }
               }
            }
         }
      }
      assertEquals(List.of(), unexpected, "every request that names a table is refused, and the other table is what it was");
   }



   /*******************************************************************************
    ** The standard instance, with another table; people and the other table each
    ** need their own permissions, and the session has the people's only.
    *******************************************************************************/
   private static QInstance restrictedInstance()
   {
      QInstance instance = TestUtils.defineInstance();
      instance.addTable(new QTableMetaData().withName(OTHER).withLabel("Other Table").withBackendName(TestUtils.BACKEND_NAME_MEMORY).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("firstName", QFieldType.STRING))
         .withField(new QFieldMetaData("lastName", QFieldType.STRING))
         .withField(new QFieldMetaData("email", QFieldType.STRING))
         .withPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)));
      instance.getTable(PEOPLE).setPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      instance.getAuthentication().setCustomizer(new QCodeReference(MayWritePeopleOnly.class));
      return (instance);
   }



   /*******************************************************************************
    ** The people as the test database has them, and three rows in the other table.
    *******************************************************************************/
   private static void reset(QInstance instance) throws Exception
   {
      TestUtils.primeTestDatabase();
      MemoryRecordStore.getInstance().reset();
      QContext.withTemporaryContext(new CapturedContext(instance, new QSystemUserSession()), () ->
      {
         InsertInput insertInput = new InsertInput(OTHER);
         insertInput.setRecords(new ArrayList<>(List.of(
            new QRecord().withValue("id", 1).withValue("firstName", "one").withValue("email", ONLY_IN_THE_OTHER_TABLE + "-1@example.com"),
            new QRecord().withValue("id", 2).withValue("firstName", "two").withValue("email", ONLY_IN_THE_OTHER_TABLE + "-2@example.com"),
            new QRecord().withValue("id", 3).withValue("firstName", "three").withValue("email", ONLY_IN_THE_OTHER_TABLE + "-3@example.com"))));
         new InsertAction().execute(insertInput);
      });
   }



   /*******************************************************************************
    ** Run a bulk process of the people table to its end, as a screen does, with
    ** one request (the first, or the first after it) naming a table.
    **
    ** @param name the process value to send, or null to run the process as declared
    ** @param channel how it is sent: query, form or json
    ** @param atAStep whether it is sent with the first step instead of the start
    *******************************************************************************/
   private static Outcome run(QInstance instance, String action, String name, String channel, boolean atAStep) throws Exception
   {
      String        process           = PEOPLE + "." + action;
      List<String>  statuses          = new ArrayList<>();
      StringBuilder bodies            = new StringBuilder();
      int           statusOfTheNaming = -1;

      String url = BASE_URL + "/processes/" + process + "/init" + ("bulkInsert".equals(action) ? "?tableName=" + PEOPLE : "?recordsParam=recordIds&recordIds=1,2");
      HttpResponse<String> response = send(url, Map.of(), null, atAStep ? null : name, channel);
      statuses.add(brief(response));
      bodies.append(response.getBody());
      if(name != null && !atAStep)
      {
         statusOfTheNaming = response.getStatus();
      }

      JSONObject state      = settled(process, response);
      boolean    namedAStep = false;
      for(int i = 0; i < 8 && state != null && state.has("processUUID") && state.has("nextStep") && !"result".equals(state.optString("nextStep")); i++)
      {
         String              step   = state.getString("nextStep");
         Map<String, String> fields = new LinkedHashMap<>();
         byte[]              file   = null;
         switch(step)
         {
            case "edit" ->
            {
               fields.put("bulkEditEnabledFields", "firstName");
               fields.put("firstName", "Changed");
            }
            case "upload", "fileMapping", "valueMapping" ->
            {
               fields.put("version", "v1");
               fields.put("layout", "FLAT");
               fields.put("hasHeaderRow", "true");
               fields.put("fieldListJSON", "[{\"fieldName\":\"firstName\",\"columnIndex\":0},{\"fieldName\":\"lastName\",\"columnIndex\":1},{\"fieldName\":\"email\",\"columnIndex\":2}]");
               file = "upload".equals(step) ? "First Name,Last Name,Email\nLoaded,Person,loaded@example.com\n".getBytes(StandardCharsets.UTF_8) : null;
            }
            default -> fields.put("doFullValidation", "false");
         }

         boolean namesATable = name != null && atAStep && !namedAStep;
         namedAStep = namedAStep || namesATable;
         response = send(BASE_URL + "/processes/" + process + "/" + state.getString("processUUID") + "/step/" + step, fields, file, namesATable ? name : null, channel);
         statuses.add(brief(response));
         bodies.append(response.getBody());
         if(namesATable)
         {
            statusOfTheNaming = response.getStatus();
         }
         bodies.append(Unirest.get(BASE_URL + "/processes/" + process + "/" + state.getString("processUUID") + "/records").header("Authorization", SESSION).asString().getBody());
         state = settled(process, response);
      }

      return (new Outcome(statuses, statusOfTheNaming, rows(instance), people(), bodies.toString().contains(ONLY_IN_THE_OTHER_TABLE)));
   }



   /*******************************************************************************
    ** One request of a process, with the name of the other table, if any, sent
    ** as a query parameter, a form field or a JSON body.
    *******************************************************************************/
   private static HttpResponse<String> send(String url, Map<String, String> fields, byte[] file, String name, String channel)
   {
      if(name != null && "query".equals(channel))
      {
         url += (url.contains("?") ? "&" : "?") + name + "=" + OTHER;
      }

      HttpRequestWithBody request = Unirest.post(url).header("Authorization", SESSION);
      if(name != null && "json".equals(channel) && fields.isEmpty() && file == null)
      {
         return (request.header("Content-Type", "application/json").body("{\"" + name + "\":\"" + OTHER + "\"}").asString());
      }

      Map<String, String> allFields = new LinkedHashMap<>(fields);
      if(name != null && "form".equals(channel))
      {
         allFields.put(name, OTHER);
      }
      if(allFields.isEmpty() && file == null)
      {
         return (request.asString());
      }

      MultipartBody body = file == null ? request.field("sentAsAForm", "true") : request.multiPartContent().field("theFile", file, "people.csv");
      for(Map.Entry<String, String> field : allFields.entrySet())
      {
         body = body.field(field.getKey(), field.getValue());
      }
      return (body.asString());
   }



   /*******************************************************************************
    ** The status of a response and, of its body, what says how the request went.
    *******************************************************************************/
   private static String brief(HttpResponse<String> response)
   {
      StringBuilder rs = new StringBuilder(String.valueOf(response.getStatus()));
      try
      {
         JSONObject json = JsonUtils.toJSONObject(response.getBody());
         for(String key : List.of("type", "nextStep", "error"))
         {
            if(json.has(key))
            {
               String value = String.valueOf(json.get(key));
               rs.append(" ").append(key).append("=").append(value.length() > 90 ? value.substring(0, 90) : value);
            }
         }
      }
      catch(Exception e)
      {
         rs.append(" (no JSON body)");
      }
      return (rs.toString());
   }



   /*******************************************************************************
    ** The state a request to start or step a process comes to, when the step ran
    ** as a job; null for a request that was not accepted.
    *******************************************************************************/
   private static JSONObject settled(String process, HttpResponse<String> response) throws Exception
   {
      if(response.getStatus() != 200)
      {
         return (null);
      }

      JSONObject json = JsonUtils.toJSONObject(response.getBody());
      for(int i = 0; i < 80 && json.has("jobUUID") && !json.has("nextStep") && !json.has("error"); i++)
      {
         Thread.sleep(250);
         JSONObject status = JsonUtils.toJSONObject(Unirest.get(BASE_URL + "/processes/" + process + "/" + json.getString("processUUID") + "/status/" + json.getString("jobUUID")).header("Authorization", SESSION).asString().getBody());
         if(status.has("nextStep") || status.has("error") || (status.has("values") && !status.has("jobStatus")))
         {
            status.put("processUUID", json.getString("processUUID"));
            return (status);
         }
      }
      return (json);
   }



   /*******************************************************************************
    ** The rows of the other table, read as the system.
    *******************************************************************************/
   private static List<String> rows(QInstance instance) throws Exception
   {
      List<String> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(instance, new QSystemUserSession()), () ->
         new QueryAction().execute(new QueryInput(OTHER)).getRecords().forEach(record -> rows.add(record.getValue("id") + " " + record.getValueString("firstName") + " " + record.getValueString("email"))));
      return (rows.stream().sorted().toList());
   }



   /*******************************************************************************
    ** The people, as the database has them.
    *******************************************************************************/
   private static List<String> people() throws Exception
   {
      List<String> people = new ArrayList<>();
      TestUtils.runTestSql("SELECT id, first_name, email FROM person ORDER BY id", rs ->
      {
         while(rs.next())
         {
            people.add(rs.getInt(1) + " " + rs.getString(2) + " " + rs.getString(3));
         }
      });
      return (people);
   }

}
