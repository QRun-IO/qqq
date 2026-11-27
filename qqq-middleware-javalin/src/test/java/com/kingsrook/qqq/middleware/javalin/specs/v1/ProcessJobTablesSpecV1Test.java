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


import java.io.Serializable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QInstanceValidationException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaData;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.model.JobStatus;
import com.kingsrook.qqq.backend.core.jobs.runtime.DurableJobsRuntime;
import com.kingsrook.qqq.backend.core.jobs.store.DurableJobStore;
import com.kingsrook.qqq.backend.core.model.actions.processes.ProcessSummaryLine;
import com.kingsrook.qqq.backend.core.model.actions.processes.ProcessSummaryLineInterface;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.AbstractTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.ExtractViaQueryStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.LoadViaUpdateStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.processes.implementations.general.StandardProcessSummaryLineProducer;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A process launched as a background job works on its own tables.
 **
 ** A session that may run the processes of the ledger table, and has no
 ** permission of any kind on the other tables, launches them over
 ** POST /qqq/v1/processes/{processName}/jobs, and each job is run to its end:
 **
 ** - whatever the launch's `values` say of the table the process reads from or
 **   writes to, the job reads and writes the tables the process declares, and
 **   no row of another table is read into it, changed, added or deleted - for
 **   the bulk delete, the bulk edit and a process built on the generic load
 **   steps, and for another table whose insert, update and delete are off;
 ** - a launch that sends back the values a run of the process holds (as "Run in
 **   background" does, the tables of the process among them) does its work;
 ** - a job does to a table what the same person's run of the process over the
 **   process routes does, and no more.
 *******************************************************************************/
class ProcessJobTablesSpecV1Test extends SpecTestBase
{
   private static final String LEDGER        = "ledger";
   private static final String VAULT         = "vault";
   private static final String SEALED_VAULT  = "sealedVault";
   private static final String SEALED_LEDGER = "sealedLedger";
   private static final String FROZEN_LEDGER = "frozenLedger";

   private static final String DOUBLE_LEDGER        = "ledgerDoubleAmount";
   private static final String DOUBLE_SEALED_LEDGER = "sealedLedgerDoubleAmount";

   private static final String ONLY_IN_A_VAULT = "only-in-a-vault";

   private static final String SESSION = "launched-job-tables";

   private static final Set<String> ENDED = Set.of(JobStatus.COMPLETED.name(), JobStatus.COMPLETED_WITH_ERRORS.name(), JobStatus.FAILED.name(), JobStatus.CANCELLED.name(), JobStatus.NEEDS_REVIEW.name());



   /*******************************************************************************
    ** A session that may do everything to the ledger and run the processes of
    ** this test, and nothing to either vault.  A job runs as the person who
    ** launched it, so the session a worker builds for them gets the same.
    *******************************************************************************/
   public static class MayWorkOnTheLedgersOnly implements QAuthenticationModuleCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeSession(QInstance instance, QSession session, Map<String, Object> context)
      {
         grant(session);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeAutomatedSessionForUser(QInstance instance, QSession session, Serializable userId)
      {
         grant(session);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      private static void grant(QSession session)
      {
         session.withPermissions(LEDGER + ".read", LEDGER + ".insert", LEDGER + ".edit", LEDGER + ".delete", DOUBLE_LEDGER + ".hasAccess", DOUBLE_SEALED_LEDGER + ".hasAccess",
            FROZEN_LEDGER + ".read", FROZEN_LEDGER + ".insert", FROZEN_LEDGER + ".edit", FROZEN_LEDGER + ".delete");
      }
   }



   /*******************************************************************************
    ** Doubles the amount of each record.
    *******************************************************************************/
   public static class DoubleTheAmount extends AbstractTransformStep
   {
      private final ProcessSummaryLine okLine = StandardProcessSummaryLineProducer.getOkToUpdateLine();



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void runOnePage(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
      {
         for(QRecord record : runBackendStepInput.getRecords())
         {
            record.setValue("amount", record.getValueInteger("amount") * 2);
            runBackendStepOutput.addRecord(record);
            okLine.incrementCount();
         }
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public ArrayList<ProcessSummaryLineInterface> getProcessSummary(RunBackendStepOutput runBackendStepOutput, boolean isForResultScreen)
      {
         ArrayList<ProcessSummaryLineInterface> lines = new ArrayList<>();
         okLine.addSelfToListIfAnyCount(lines);
         return (lines);
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new ProcessJobLaunchSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return List.of(new ProcessInitSpecV1(), new ProcessStepSpecV1(), new ProcessStatusSpecV1());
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
    ** The standard instance with durable jobs, a ledger (with the bulk
    ** processes of a table), two vaults the session has nothing on (the second
    ** with its insert, update and delete off), a ledger whose insert, update
    ** and delete are off, a process built on the generic load steps for each of
    ** those ledgers, and a ledger that has the bulk processes of a table and
    ** takes no update or delete (the session has its permissions).
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new DurableJobsMetaDataProvider().defineAll(qInstance, TestUtils.BACKEND_NAME_MEMORY, null);
      qInstance.withSupplementalMetaData(new DurableJobsMetaData().withWorkerThreads(1).withLeaseTtlSeconds(5).withReaperIntervalSeconds(1).withPollIntervalMillis(50).withPodId("test-pod").withMaxQueuedJobsPerUser(50));

      qInstance.addTable(table(LEDGER, "Ledger"));
      qInstance.addTable(table(VAULT, "Vault"));
      qInstance.addTable(table(SEALED_VAULT, "Sealed Vault").withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE));
      qInstance.addTable(table(SEALED_LEDGER, "Sealed Ledger").withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE));
      qInstance.addTable(table(FROZEN_LEDGER, "Frozen Ledger"));

      for(Map.Entry<String, String> entry : Map.of(DOUBLE_LEDGER, LEDGER, DOUBLE_SEALED_LEDGER, SEALED_LEDGER).entrySet())
      {
         qInstance.addProcess(StreamedETLWithFrontendProcess.processMetaDataBuilder()
            .withName(entry.getKey())
            .withTableName(entry.getValue())
            .withSourceTable(entry.getValue())
            .withDestinationTable(entry.getValue())
            .withExtractStepClass(ExtractViaQueryStep.class)
            .withTransformStepClass(DoubleTheAmount.class)
            .withLoadStepClass(LoadViaUpdateStep.class)
            .getProcessMetaData()
            .withPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)));
      }

      qInstance.getAuthentication().setCustomizer(new QCodeReference(MayWorkOnTheLedgersOnly.class));
      try
      {
         new QInstanceValidator().validate(qInstance);
      }
      catch(QInstanceValidationException e)
      {
         throw (new QException("The test instance is not valid", e));
      }

      ///////////////////////////////////////////////////////////////////////////////
      // the frozen ledger has its bulk processes now; it takes no update or delete //
      ///////////////////////////////////////////////////////////////////////////////
      qInstance.getTable(FROZEN_LEDGER).withoutCapabilities(Capability.TABLE_UPDATE, Capability.TABLE_DELETE);
      return (qInstance);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static QTableMetaData table(String name, String label)
   {
      return (new QTableMetaData().withName(name).withLabel(label).withBackendName(TestUtils.BACKEND_NAME_MEMORY).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("amount", QFieldType.INTEGER))
         .withField(new QFieldMetaData("code", QFieldType.STRING).withIsEditable(false))
         .withPermissionRules(QPermissionRules.defaultInstance().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @BeforeEach
   void startTheWorkers() throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () -> DurableJobsRuntime.start(serverQInstance));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @AfterEach
   void stopTheWorkers()
   {
      DurableJobsRuntime.stop(serverQInstance, Duration.ofSeconds(5));
   }



   /*******************************************************************************
    ** Whatever a launch says of the tables of the process, the job reads and
    ** writes the tables the process declares.
    *******************************************************************************/
   @Test
   void aLaunchedJobWorksOnTheTablesOfItsProcess() throws Exception
   {
      Map<String, String> whatTheProcessDoes = new LinkedHashMap<>();
      whatTheProcessDoes.put(LEDGER + ".bulkDelete", "[3 Entry 3 3 c3]");
      whatTheProcessDoes.put(LEDGER + ".bulkEdit", "[1 Changed 1 c1, 2 Changed 2 c2, 3 Entry 3 3 c3]");
      whatTheProcessDoes.put(DOUBLE_LEDGER, "[1 Entry 1 2 c1, 2 Entry 2 4 c2, 3 Entry 3 3 c3]");

      List<String> unexpected = new ArrayList<>();
      for(Map.Entry<String, String> entry : whatTheProcessDoes.entrySet())
      {
         for(String name : List.of("destinationTable", "sourceTable"))
         {
            for(String other : List.of(VAULT, SEALED_VAULT))
            {
               seed();
               String process       = entry.getKey();
               String vaultsBefore  = rows(VAULT) + rows(SEALED_VAULT);
               String values        = "\"" + name + "\": \"" + other + "\"" + (process.endsWith(".bulkEdit") ? ", \"bulkEditEnabledFields\": \"name\", \"name\": \"Changed\"" : "");
               JSONObject job       = launchAndAwait(process, "{\"values\": {" + values + "}, \"recordIds\": [1, 2]}");
               String     ledger    = rows(LEDGER);
               String     vaults    = rows(VAULT) + rows(SEALED_VAULT);
               String     what      = process + " launched with " + name + "=" + other + ": job " + job.optString("status") + " (" + job.optString("errorMessage") + ") ledger=" + ledger
                  + " vaults " + (vaults.equals(vaultsBefore) ? "unchanged" : "CHANGED to " + vaults);
               System.out.println("LAUNCHED-JOB-TABLES| " + what);
               if(!JobStatus.COMPLETED.name().equals(job.optString("status")) || !ledger.equals(entry.getValue()) || !vaults.equals(vaultsBefore) || ledger.contains(ONLY_IN_A_VAULT))
               {
                  unexpected.add(what);
               }
            }
         }
      }
      assertThat(unexpected).as("every job does the work of its process on the table of its process, and the vaults are what they were").isEmpty();
   }



   /*******************************************************************************
    ** "Run in background" sends the launch the values the run already holds, the
    ** tables of the process among them: the job does the work of the process.
    *******************************************************************************/
   @Test
   void aLaunchWithTheValuesOfARunDoesItsWork() throws Exception
   {
      Map<String, String> whatTheProcessDoes = new LinkedHashMap<>();
      whatTheProcessDoes.put(LEDGER + ".bulkDelete", "[3 Entry 3 3 c3]");
      whatTheProcessDoes.put(DOUBLE_LEDGER, "[1 Entry 1 2 c1, 2 Entry 2 4 c2, 3 Entry 3 3 c3]");

      for(Map.Entry<String, String> entry : whatTheProcessDoes.entrySet())
      {
         seed();
         String process      = entry.getKey();
         String vaultsBefore = rows(VAULT) + rows(SEALED_VAULT);

         HttpResponse<String> started = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/init").cookie("sessionId", SESSION).multiPartContent()
            .field("recordsParam", "recordIds").field("recordIds", "1,2").field("values", "{}").asString();
         JSONObject run = settled(process, started);
         assertThat(run).as(started.getBody()).isNotNull();
         assertThat(run.optString("nextStep")).as(run.toString()).isEqualTo("review");

         JSONObject valuesOfTheRun = run.getJSONObject("values");
         assertThat(valuesOfTheRun.optString("destinationTable")).as("the run holds the table of the process: " + valuesOfTheRun).isEqualTo(LEDGER);
         assertThat(valuesOfTheRun.optString("sourceTable")).isEqualTo(LEDGER);

         JSONObject body = new JSONObject();
         body.put("values", valuesOfTheRun);
         body.put("recordIds", List.of("1", "2"));
         body.put("startAfterStep", "review");
         body.put("label", "In the background");

         JSONObject job = launchAndAwait(process, body.toString());
         System.out.println("LAUNCHED-JOB-TABLES| " + process + " launched with the values of a run (" + valuesOfTheRun.keySet() + "): job " + job.optString("status") + " (" + job.optString("errorMessage") + ") ledger=" + rows(LEDGER));
         assertThat(job.optString("status")).as(job.toString()).isEqualTo(JobStatus.COMPLETED.name());
         assertThat(rows(LEDGER)).isEqualTo(entry.getValue());
         assertThat(rows(VAULT) + rows(SEALED_VAULT)).isEqualTo(vaultsBefore);
      }
   }



   /*******************************************************************************
    ** What holds a job a person launched: the launch is refused for a process
    ** they may not run; the bulk steps write as a person in a job as they do in
    ** a run over the process routes (a field that is not editable is not set,
    ** and a table that takes no update or delete is not changed or emptied);
    ** and a process built on the generic load steps writes the table it declares
    ** as the system in both, so a job does to that table what the person's run
    ** of the same process over the process routes does.
    *******************************************************************************/
   @Test
   void aJobDoesWhatARunOfTheProcessDoes() throws Exception
   {
      ////////////////////////////////////////////////////////////////////
      // a process the person may not run is not launched for them     //
      ////////////////////////////////////////////////////////////////////
      seed();
      String vaultBefore = rows(VAULT);
      for(String process : List.of(VAULT + ".bulkDelete", VAULT + ".bulkEdit"))
      {
         HttpResponse<String> launch = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/jobs").cookie("sessionId", SESSION).header("Content-Type", "application/json")
            .body("{\"recordIds\": [2, 3]}").asString();
         HttpResponse<String> start = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/init").cookie("sessionId", SESSION).multiPartContent()
            .field("recordsParam", "recordIds").field("recordIds", "2,3").field("values", "{}").asString();
         System.out.println("LAUNCHED-JOB-TABLES| " + process + " without its permission: launch " + brief(launch) + "; over the process routes " + brief(start));
         assertThat(launch.getStatus()).as(process + ": " + launch.getBody()).isEqualTo(403);
         assertThat(start.getStatus() == 403 || "ERROR".equals(JsonUtils.toJSONObject(start.getBody()).optString("type"))).as(process + ": " + start.getBody()).isTrue();
      }
      assertThat(rows(VAULT)).isEqualTo(vaultBefore);

      ///////////////////////////////////////////////////////////////////////////////
      // the bulk edit of a field that is not editable: refused in a job as it is //
      // in a run over the process routes, and nothing is stored by either        //
      ///////////////////////////////////////////////////////////////////////////////
      String asSeeded = "[1 Entry 1 1 c1, 2 Entry 2 2 c2, 3 Entry 3 3 c3]";
      String editOfTheCode = "\"bulkEditEnabledFields\": \"code\", \"code\": \"changed\"";

      seed();
      String overTheRoutes = runOverTheProcessRoutes(LEDGER + ".bulkEdit", editOfTheCode);
      System.out.println("LAUNCHED-JOB-TABLES| bulk edit of a field that is not editable, over the process routes: " + overTheRoutes + " ledger=" + rows(LEDGER));
      assertThat(rows(LEDGER)).isEqualTo(asSeeded);

      seed();
      JSONObject job = launchAndAwait(LEDGER + ".bulkEdit", "{\"values\": {" + editOfTheCode + "}, \"recordIds\": [1, 2]}");
      System.out.println("LAUNCHED-JOB-TABLES| bulk edit of a field that is not editable, as a job: " + job.optString("status") + " rowsOk=" + job.optInt("rowsOk") + " rowsFailed=" + job.optInt("rowsFailed") + " ledger=" + rows(LEDGER));
      assertThat(rows(LEDGER)).isEqualTo(asSeeded);
      assertThat(job.optInt("rowsOk")).as(job.toString()).isZero();

      ///////////////////////////////////////////////////////////////////////////////
      // the bulk delete and the bulk edit of a table that takes no delete and no //
      // update: refused in a job as in a run over the process routes             //
      ///////////////////////////////////////////////////////////////////////////////
      String frozen = "[1 Frozen 1 100 f1, 2 Frozen 2 200 f2, 3 Frozen 3 300 f3]";
      for(String action : List.of("bulkDelete", "bulkEdit"))
      {
         String values = "bulkEdit".equals(action) ? "\"bulkEditEnabledFields\": \"name\", \"name\": \"Changed\"" : "\"doFullValidation\": false";
         seed();
         overTheRoutes = runOverTheProcessRoutes(FROZEN_LEDGER + "." + action, values);
         System.out.println("LAUNCHED-JOB-TABLES| " + action + " of a table that does not take it, over the process routes: " + overTheRoutes + " frozenLedger=" + rows(FROZEN_LEDGER));
         assertThat(rows(FROZEN_LEDGER)).as(action + " over the process routes").isEqualTo(frozen);

         job = launchAndAwait(FROZEN_LEDGER + "." + action, "{\"values\": {" + values + "}, \"recordIds\": [1, 2]}");
         System.out.println("LAUNCHED-JOB-TABLES| " + action + " of a table that does not take it, as a job: " + job.optString("status") + " (" + job.optString("errorMessage") + ") rowsOk=" + job.optInt("rowsOk") + " frozenLedger=" + rows(FROZEN_LEDGER));
         assertThat(rows(FROZEN_LEDGER)).as(action + " as a job").isEqualTo(frozen);
         assertThat(job.optString("status")).as(job.toString()).isNotEqualTo(JobStatus.COMPLETED.name());
      }

      ///////////////////////////////////////////////////////////////////////////////
      // a process built on the generic load steps writes as the system: what the //
      // person's run of it over the process routes does to its table (here one   //
      // whose insert, update and delete are off), a job does, and no more        //
      ///////////////////////////////////////////////////////////////////////////////
      seed();
      overTheRoutes = runOverTheProcessRoutes(DOUBLE_SEALED_LEDGER, "\"doFullValidation\": false");
      String afterTheRun = rows(SEALED_LEDGER);
      System.out.println("LAUNCHED-JOB-TABLES| " + DOUBLE_SEALED_LEDGER + " over the process routes: " + overTheRoutes + " sealedLedger=" + afterTheRun);

      seed();
      job = launchAndAwait(DOUBLE_SEALED_LEDGER, "{\"recordIds\": [1, 2]}");
      System.out.println("LAUNCHED-JOB-TABLES| " + DOUBLE_SEALED_LEDGER + " as a job: " + job.optString("status") + " sealedLedger=" + rows(SEALED_LEDGER));
      assertThat(job.optString("status")).as(job.toString()).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(rows(SEALED_LEDGER)).isEqualTo(afterTheRun);
      assertThat(afterTheRun).isEqualTo("[1 Sealed 1 20 s1, 2 Sealed 2 40 s2, 3 Sealed 3 30 s3]");
   }



   /*******************************************************************************
    ** Launch a process as a job and wait for the job to end; the job, as stored.
    *******************************************************************************/
   private JSONObject launchAndAwait(String process, String body) throws Exception
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/jobs").cookie("sessionId", SESSION).header("Content-Type", "application/json").body(body).asString();
      assertThat(response.getStatus()).as(process + ": " + response.getBody()).isEqualTo(200);
      Integer jobId = JsonUtils.toJSONObject(response.getBody()).getInt("jobId");

      QRecord[] job      = new QRecord[1];
      long      deadline = System.currentTimeMillis() + 30_000;
      while(System.currentTimeMillis() < deadline)
      {
         QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () -> job[0] = new DurableJobStore(DurableJobsMetaData.of(serverQInstance)).getJob(jobId));
         if(job[0] != null && ENDED.contains(job[0].getValueString("status")))
         {
            break;
         }
         Thread.sleep(50);
      }

      JSONObject rs = new JSONObject();
      for(String field : List.of("status", "errorMessage", "sourceType", "paramsJson", "rowsOk", "rowsFailed"))
      {
         rs.put(field, job[0] == null ? null : job[0].getValue(field));
      }
      return (rs);
   }



   /*******************************************************************************
    ** Run a process over the process routes, as the person: start it for the
    ** records 1 and 2 and go on through its steps, sending the values at its
    ** first screen.  The statuses of the requests.
    *******************************************************************************/
   private String runOverTheProcessRoutes(String process, String valuesAtTheFirstScreen) throws Exception
   {
      List<String> statuses = new ArrayList<>();
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/init").cookie("sessionId", SESSION).multiPartContent()
         .field("recordsParam", "recordIds").field("recordIds", "1,2").field("values", "{}").asString();
      statuses.add(brief(response));

      JSONObject state = settled(process, response);
      for(int i = 0; i < 6 && state != null && state.has("processUUID") && state.has("nextStep") && !"result".equals(state.optString("nextStep")); i++)
      {
         String step = state.getString("nextStep");
         response = Unirest.post(getBaseUrlAndPath() + "/processes/" + process + "/" + state.getString("processUUID") + "/step/" + step).cookie("sessionId", SESSION).multiPartContent()
            .field("values", "{" + (i == 0 ? valuesAtTheFirstScreen : "\"doFullValidation\": false") + "}").asString();
         statuses.add(brief(response));
         state = settled(process, response);
      }
      return (statuses.toString());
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
    ** in the background; null for a request that was not accepted.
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
         JSONObject status = JsonUtils.toJSONObject(Unirest.get(getBaseUrlAndPath() + "/processes/" + process + "/" + json.getString("processUUID") + "/status/" + json.getString("jobUUID")).cookie("sessionId", SESSION).asString().getBody());
         if(status.has("nextStep") || status.has("error") || "COMPLETE".equals(status.optString("type")))
         {
            status.put("processUUID", json.getString("processUUID"));
            return (status);
         }
      }
      return (json);
   }



   /*******************************************************************************
    ** Three rows in each table, written by the system.  The vaults hold keys the
    ** ledger does not, and values no ledger holds.
    *******************************************************************************/
   private void seed() throws Exception
   {
      MemoryRecordStore.getInstance().reset();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
      {
         for(String table : List.of(LEDGER, SEALED_LEDGER, FROZEN_LEDGER, VAULT, SEALED_VAULT))
         {
            boolean       isAVault = table.equals(VAULT) || table.equals(SEALED_VAULT);
            List<QRecord> records  = new ArrayList<>();
            for(int i = 1; i <= 3; i++)
            {
               int id = isAVault ? i + 1 : i;
               records.add(switch(table)
               {
                  case LEDGER -> new QRecord().withValue("id", id).withValue("name", "Entry " + id).withValue("amount", id).withValue("code", "c" + id);
                  case SEALED_LEDGER -> new QRecord().withValue("id", id).withValue("name", "Sealed " + id).withValue("amount", 10 * id).withValue("code", "s" + id);
                  case FROZEN_LEDGER -> new QRecord().withValue("id", id).withValue("name", "Frozen " + id).withValue("amount", 100 * id).withValue("code", "f" + id);
                  default -> new QRecord().withValue("id", id).withValue("name", "Vault " + id).withValue("amount", 1000 * id).withValue("code", ONLY_IN_A_VAULT + "-" + id);
               });
            }
            InsertInput insertInput = new InsertInput(table);
            insertInput.setRecords(records);
            new InsertAction().execute(insertInput);
         }
      });
   }



   /*******************************************************************************
    ** The rows of a table, read as the system.
    *******************************************************************************/
   private String rows(String table) throws Exception
   {
      List<String> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         new QueryAction().execute(new QueryInput(table)).getRecords().forEach(record -> rows.add(record.getValue("id") + " " + record.getValueString("name") + " " + record.getValueInteger("amount") + " " + record.getValueString("code"))));
      return (rows.stream().sorted().toList().toString());
   }

}
