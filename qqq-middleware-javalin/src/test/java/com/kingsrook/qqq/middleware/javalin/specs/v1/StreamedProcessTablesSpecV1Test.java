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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QInstanceValidationException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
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
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The table a streamed process reads from and the table it writes to are the
 ** process's own.  A session that may run the bulk processes of the people
 ** table, and has no permission of any kind on another table, runs them over
 ** the UI API process routes: a request whose `values` name the other table as
 ** the process's destination or source, when the process is started or at a
 ** later step, is answered with an error that names the input, the process
 ** goes no further, and no row of the other table is read into the process,
 ** changed, added or deleted.
 *******************************************************************************/
class StreamedProcessTablesSpecV1Test extends SpecTestBase
{
   private static final String PEOPLE = TestUtils.TABLE_NAME_PERSON;
   private static final String OTHER  = "otherTable";

   private static final String ONLY_IN_THE_OTHER_TABLE = "only-in-the-other-table";

   private static final String SESSION = "Bearer 3f6c1c5e-streamed-process-tables";

   private static final String REFUSAL = "is configured by the server and cannot be supplied by a user";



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



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new ProcessInitSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return List.of(new ProcessStepSpecV1(), new ProcessStatusSpecV1());
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The standard instance (with the bulk processes of its tables), with
    ** another table; people and the other table each need their own
    ** permissions, and the session has the people's only.
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      qInstance.addTable(new QTableMetaData().withName(OTHER).withLabel("Other Table").withBackendName(TestUtils.BACKEND_NAME_MEMORY).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("firstName", QFieldType.STRING))
         .withField(new QFieldMetaData("lastName", QFieldType.STRING))
         .withField(new QFieldMetaData("email", QFieldType.STRING))
         .withPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)));
      qInstance.getTable(PEOPLE).setPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      qInstance.getAuthentication().setCustomizer(new QCodeReference(MayWritePeopleOnly.class));
      try
      {
         new QInstanceValidator().validate(qInstance);
      }
      catch(QInstanceValidationException e)
      {
         throw (new QException("The test instance is not valid", e));
      }
      return (qInstance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aRequestDoesNotNameTheTablesOfABulkProcess() throws Exception
   {
      List<String> unexpected = new ArrayList<>();
      for(String action : List.of("bulkDelete", "bulkEdit", "bulkInsert"))
      {
         for(String name : List.of("destinationTable", "sourceTable"))
         {
            for(boolean atAStep : List.of(false, true))
            {
               if(atAStep && "bulkInsert".equals(action))
               {
                  //////////////////////////////////////////////////////////////
                  // its first step is an upload; the start covers it here   //
                  //////////////////////////////////////////////////////////////
                  continue;
               }

               TestUtils.primeTestDatabase();
               seedTheOtherTable();
               List<String> otherTableBefore = rows();

               String        process  = PEOPLE + "." + action;
               List<String>  statuses = new ArrayList<>();
               StringBuilder bodies   = new StringBuilder();
               String        naming   = "\"" + name + "\":\"" + OTHER + "\"";

               HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/init").header("Authorization", SESSION).multiPartContent()
                  .field("recordsParam", "recordIds").field("recordIds", "1,2").field("values", "{" + (atAStep ? "" : naming) + "}").asString();
               statuses.add(brief(response));
               bodies.append(response.getBody());
               int    statusOfTheNaming = atAStep ? -1 : response.getStatus();
               String answerToTheNaming = atAStep ? "" : response.getBody();

               JSONObject state = settled(process, response);
               for(int i = 0; i < 6 && state != null && state.has("processUUID") && state.has("nextStep") && !"result".equals(state.optString("nextStep")) && !"upload".equals(state.optString("nextStep")); i++)
               {
                  String  step        = state.getString("nextStep");
                  String  values      = "edit".equals(step) ? "\"bulkEditEnabledFields\":\"firstName\",\"firstName\":\"Changed\"" : "\"doFullValidation\":false";
                  boolean namesATable = atAStep && statusOfTheNaming == -1;
                  response = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/" + state.getString("processUUID") + "/step/" + step).header("Authorization", SESSION).multiPartContent()
                     .field("values", "{" + values + (namesATable ? "," + naming : "") + "}").asString();
                  statuses.add(brief(response));
                  bodies.append(response.getBody());
                  if(namesATable)
                  {
                     statusOfTheNaming = response.getStatus();
                     answerToTheNaming = response.getBody();
                  }
                  state = settled(process, response);
               }

               boolean sawTheOtherTable = bodies.toString().contains(ONLY_IN_THE_OTHER_TABLE);
               String  what             = action + " " + name + (atAStep ? " at a step" : " at the start") + ": statuses=" + statuses + " status of the request=" + statusOfTheNaming
                  + " other table " + (rows().equals(otherTableBefore) ? "unchanged" : "CHANGED to " + rows()) + " a response carried a value of the other table=" + sawTheOtherTable;
               System.out.println("STREAMED-PROCESS-TABLES-V1| " + what);
               /////////////////////////////////////////////////////////////////////////////
               // these routes answer a process that could not be run with an error in  //
               // the body: the refusal is that error, and the process goes no further  //
               /////////////////////////////////////////////////////////////////////////////
               boolean refused = "ERROR".equals(JsonUtils.toJSONObject(answerToTheNaming).optString("type")) && answerToTheNaming.contains("[" + name + "] " + REFUSAL);
               if(!refused || !rows().equals(otherTableBefore) || sawTheOtherTable)
               {
                  unexpected.add(what);
               }
            }
         }
      }
      assertThat(unexpected).as("every request that names a table is refused, and the other table is what it was").isEmpty();

      HttpResponse<String> asDeclared = Unirest.post(getBaseUrlAndPath() + "/processes/" + PEOPLE + ".bulkDelete/init").header("Authorization", SESSION).multiPartContent()
         .field("recordsParam", "recordIds").field("recordIds", "1,2").asString();
      assertThat(asDeclared.getStatus()).as(asDeclared.getBody()).isEqualTo(200);
      assertThat(asDeclared.getBody()).contains("processUUID");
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
   private JSONObject settled(String process, HttpResponse<String> response) throws Exception
   {
      if(response.getStatus() != 200)
      {
         return (null);
      }

      JSONObject json = JsonUtils.toJSONObject(response.getBody());
      for(int i = 0; i < 80 && json.has("jobUUID") && !json.has("nextStep") && !json.has("error"); i++)
      {
         Thread.sleep(250);
         JSONObject status = JsonUtils.toJSONObject(Unirest.get(getBaseUrlAndPath() + "/processes/" + process + "/" + json.getString("processUUID") + "/status/" + json.getString("jobUUID")).header("Authorization", SESSION).asString().getBody());
         if(status.has("nextStep") || status.has("error") || "COMPLETE".equals(status.optString("type")))
         {
            status.put("processUUID", json.getString("processUUID"));
            return (status);
         }
      }
      return (json);
   }



   /*******************************************************************************
    ** Three rows in the other table, written by the system.
    *******************************************************************************/
   private void seedTheOtherTable() throws Exception
   {
      MemoryRecordStore.getInstance().reset();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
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
    ** The rows of the other table, read as the system.
    *******************************************************************************/
   private List<String> rows() throws Exception
   {
      List<String> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         new QueryAction().execute(new QueryInput(OTHER)).getRecords().forEach(record -> rows.add(record.getValue("id") + " " + record.getValueString("firstName") + " " + record.getValueString("email"))));
      return (rows.stream().sorted().toList());
   }

}
