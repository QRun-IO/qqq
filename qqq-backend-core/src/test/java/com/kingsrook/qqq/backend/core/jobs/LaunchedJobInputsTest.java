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

package com.kingsrook.qqq.backend.core.jobs;


import java.io.Serializable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.jobs.model.JobSourceType;
import com.kingsrook.qqq.backend.core.jobs.model.JobStatus;
import com.kingsrook.qqq.backend.core.jobs.model.LaunchRequest;
import com.kingsrook.qqq.backend.core.jobs.plans.StepsJobPlan;
import com.kingsrook.qqq.backend.core.jobs.runtime.DurableJobsRuntime;
import com.kingsrook.qqq.backend.core.jobs.store.DurableJobStore;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QFunctionInputMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static com.kingsrook.qqq.backend.core.jobs.DurableJobsTestSupport.awaitStatus;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The values a job is given do not set an input its process says the server
 ** configures: not when the job is launched, not when a stored job is run (one
 ** that was stored before a restart, one that is run again, a schedule's), and
 ** not for a job that begins after a step of its process.  What the process
 ** declares is used, so the job reads and writes the tables of its process.
 *******************************************************************************/
class LaunchedJobInputsTest extends BaseTest
{
   private static final String ITEM  = ChunkedJobsTest.TABLE_ITEM;
   private static final String VAULT = "jobsTestVault";

   private static final String PROCESS_WITH_A_TARGET = "jobsTestWithATarget";
   private static final String INPUT_TARGET          = "target";

   private static final List<String> TARGETS_SEEN = new CopyOnWriteArrayList<>();

   private QInstance instance;



   /*******************************************************************************
    ** Records the target it is run with.
    *******************************************************************************/
   public static class SeesItsTarget implements BackendStep
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void run(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
      {
         TARGETS_SEEN.add(runBackendStepInput.getStepName() + ":" + runBackendStepInput.getValueString(INPUT_TARGET));
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      DurableJobsRuntime.stop(QContext.getQInstance(), Duration.ofSeconds(5));
   }



   /*******************************************************************************
    ** The doubling process of the items, a vault whose insert, update and delete
    ** are off, and three rows in each (the vault's keys are not the items').
    *******************************************************************************/
   private void start() throws QException
   {
      if(instance != null)
      {
         DurableJobsRuntime.stop(instance, Duration.ofSeconds(5));
      }
      MemoryRecordStore.getInstance().reset();
      TARGETS_SEEN.clear();
      instance = ChunkedJobsTest.defineInstance();
      instance.addTable(new QTableMetaData().withName(VAULT).withLabel("Vault").withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("code", QFieldType.STRING))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("amount", QFieldType.INTEGER))
         .withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE));

      ///////////////////////////////////////////////////////////////////////////////
      // a process of two steps, the second of which declares an input the server //
      // configures, with the value it has for this process                       //
      ///////////////////////////////////////////////////////////////////////////////
      instance.addProcess(new QProcessMetaData().withName(PROCESS_WITH_A_TARGET).withLabel("With A Target")
         .withStepList(List.of(
            new QBackendStepMetaData().withName("first").withCode(new QCodeReference(SeesItsTarget.class)),
            new QBackendStepMetaData().withName("second").withCode(new QCodeReference(SeesItsTarget.class))
               .withInputData(new QFunctionInputMetaData().withField(new QFieldMetaData(INPUT_TARGET, QFieldType.STRING).withIsEditable(false).withDefaultValue("declared")))))
         .withSupplementalMetaData(new DurableProcessMetaData().withEligible(true)));

      QContext.init(instance, newSession());
      List<QRecord> items  = new ArrayList<>();
      List<QRecord> vaults = new ArrayList<>();
      for(int i = 1; i <= 3; i++)
      {
         items.add(new QRecord().withValue("id", i).withValue("code", "c" + i).withValue("name", "Item " + i).withValue("amount", i));
         vaults.add(new QRecord().withValue("id", i + 1).withValue("code", "v" + i).withValue("name", "Vault " + i).withValue("amount", 1000 * i));
      }
      new InsertAction().execute(new InsertInput(ITEM).withRecords(items));
      new InsertAction().execute(new InsertInput(VAULT).withRecords(vaults));
   }



   /*******************************************************************************
    ** A launch that names another table for the process to read or write: the
    ** job is stored with the tables the process declares, and works on them.
    *******************************************************************************/
   @Test
   void testALaunchDoesNotNameTheTablesOfTheProcess() throws Exception
   {
      for(String name : List.of("destinationTable", "sourceTable"))
      {
         start();
         String vaultBefore = rows(VAULT);

         Integer jobId = DurableJobs.launch(new LaunchRequest(ChunkedJobsTest.PROCESS_DOUBLE).withFilter(new QQueryFilter()).withValue(name, VAULT).withValue("note", "kept"));
         Map<String, Serializable> stored = StepsJobPlan.readValues(store().getJob(jobId).getValueString("paramsJson"));
         assertThat(stored).as("the job is stored with the table the process declares").containsEntry(name, ITEM).containsEntry("note", "kept");

         assertThat(run(jobId).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
         assertThat(rows(VAULT)).as(name).isEqualTo(vaultBefore);
         assertThat(rows(ITEM)).as(name).isEqualTo("[{amount=2, code=c1, id=1, name=Item 1}, {amount=4, code=c2, id=2, name=Item 2}, {amount=6, code=c3, id=3, name=Item 3}]");
      }
   }



   /*******************************************************************************
    ** A job that is stored with another table among its values (one stored
    ** before this was so, or however it came to be): when it is run, and when
    ** it is run again as a new job, it works on the tables of its process.
    *******************************************************************************/
   @Test
   void testAStoredJobIsRunOnTheTablesOfItsProcess() throws Exception
   {
      start();
      String vaultBefore = rows(VAULT);

      Integer jobId = DurableJobs.launch(new LaunchRequest(ChunkedJobsTest.PROCESS_DOUBLE).withFilter(new QQueryFilter()));
      store().updateJob(jobId, Map.of("paramsJson", JsonUtils.toJson(Map.of("destinationTable", VAULT, "sourceTable", VAULT))));
      assertThat(store().getJob(jobId).getValueString("paramsJson")).contains(VAULT);

      assertThat(run(jobId).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(rows(VAULT)).isEqualTo(vaultBefore);
      assertThat(rows(ITEM)).isEqualTo("[{amount=2, code=c1, id=1, name=Item 1}, {amount=4, code=c2, id=2, name=Item 2}, {amount=6, code=c3, id=3, name=Item 3}]");

      /////////////////////////////////////////////////////////////////////////////
      // run again: the new job is launched with the stored values of the first //
      /////////////////////////////////////////////////////////////////////////////
      Integer again = DurableJobs.runAgain(jobId);
      assertThat(store().getJob(again).getValueString("paramsJson")).doesNotContain(VAULT);
      assertThat(awaitStatus(again, Duration.ofSeconds(30), JobStatus.COMPLETED, JobStatus.COMPLETED_WITH_ERRORS, JobStatus.FAILED, JobStatus.NEEDS_REVIEW).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(rows(VAULT)).isEqualTo(vaultBefore);
      assertThat(rows(ITEM)).isEqualTo("[{amount=4, code=c1, id=1, name=Item 1}, {amount=8, code=c2, id=2, name=Item 2}, {amount=12, code=c3, id=3, name=Item 3}]");
   }



   /*******************************************************************************
    ** A job of a process's steps, from its start and from after one of its steps
    ** (as "Run in background" launches it from a screen): the step that declares
    ** an input the server configures is run with what the process declares for
    ** it, whatever the launch gave - also when the job begins after a step, where
    ** the declaration takes the place of what was given.
    *******************************************************************************/
   @Test
   void testAJobOfStepsTakesWhatTheProcessDeclares() throws Exception
   {
      start();

      Integer fromTheStart = DurableJobs.launch(new LaunchRequest(PROCESS_WITH_A_TARGET).withValue(INPUT_TARGET, "given"));
      assertThat(store().getJob(fromTheStart).getValueString("sourceType")).isEqualTo(JobSourceType.STEPS.name());
      assertThat(run(fromTheStart).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(TARGETS_SEEN).containsExactly("first:declared", "second:declared");

      TARGETS_SEEN.clear();
      Integer afterAStep = DurableJobs.launch(new LaunchRequest(PROCESS_WITH_A_TARGET).withStartAfterStep("first").withValue(INPUT_TARGET, "given"));
      assertThat(awaitStatus(afterAStep, Duration.ofSeconds(30), JobStatus.COMPLETED, JobStatus.COMPLETED_WITH_ERRORS, JobStatus.FAILED, JobStatus.NEEDS_REVIEW).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(TARGETS_SEEN).containsExactly("second:declared");

      /////////////////////////////////////////////////////////////////////////////
      // a launch that gives nothing for it leaves it to the step that declares //
      /////////////////////////////////////////////////////////////////////////////
      TARGETS_SEEN.clear();
      Integer givenNothing = DurableJobs.launch(new LaunchRequest(PROCESS_WITH_A_TARGET));
      assertThat(awaitStatus(givenNothing, Duration.ofSeconds(30), JobStatus.COMPLETED, JobStatus.COMPLETED_WITH_ERRORS, JobStatus.FAILED, JobStatus.NEEDS_REVIEW).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(TARGETS_SEEN).containsExactly("first:null", "second:declared");
   }



   /*******************************************************************************
    ** A scheduled run that becomes a job is a launch like any other.
    *******************************************************************************/
   @Test
   void testAScheduledLaunchDoesNotNameTheTablesOfTheProcess() throws Exception
   {
      start();
      String vaultBefore = rows(VAULT);
      QProcessMetaData process = instance.getProcess(ChunkedJobsTest.PROCESS_DOUBLE);
      process.withSupplementalMetaData(new DurableProcessMetaData().withEligible(true));
      assertThat(ScheduledJobs.runsAsJob(process)).isTrue();

      Integer jobId = ScheduledJobs.launchIfDurable(process, Map.of("destinationTable", VAULT, "queryFilterJson", JsonUtils.toJson(new QQueryFilter())));
      assertThat(jobId).isNotNull();
      assertThat(StepsJobPlan.readValues(store().getJob(jobId).getValueString("paramsJson"))).containsEntry("destinationTable", ITEM);
      assertThat(run(jobId).getValueString("status")).isEqualTo(JobStatus.COMPLETED.name());
      assertThat(rows(VAULT)).isEqualTo(vaultBefore);
      assertThat(rows(ITEM)).isEqualTo("[{amount=2, code=c1, id=1, name=Item 1}, {amount=4, code=c2, id=2, name=Item 2}, {amount=6, code=c3, id=3, name=Item 3}]");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private DurableJobStore store()
   {
      return (new DurableJobStore(DurableJobsMetaData.of(instance)));
   }



   /*******************************************************************************
    ** Start the workers and wait for a job to end.
    *******************************************************************************/
   private QRecord run(Integer jobId) throws QException
   {
      DurableJobsRuntime.start(instance);
      return (awaitStatus(jobId, Duration.ofSeconds(30), JobStatus.COMPLETED, JobStatus.COMPLETED_WITH_ERRORS, JobStatus.FAILED, JobStatus.CANCELLED, JobStatus.NEEDS_REVIEW));
   }



   /*******************************************************************************
    ** The rows of a table, without their dates.
    *******************************************************************************/
   private static String rows(String tableName) throws QException
   {
      List<String> rows = new ArrayList<>();
      for(QRecord record : new QueryAction().execute(new QueryInput(tableName).withFilter(new QQueryFilter().withOrderBy(new QFilterOrderBy("id")))).getRecords())
      {
         Map<String, Serializable> values = new TreeMap<>(record.getValues());
         values.remove("createDate");
         values.remove("modifyDate");
         values.values().removeIf(value -> value == null);
         rows.add(values.toString());
      }
      return (rows.toString());
   }

}
