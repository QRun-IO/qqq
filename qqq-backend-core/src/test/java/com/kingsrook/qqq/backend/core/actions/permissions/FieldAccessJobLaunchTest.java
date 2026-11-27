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

package com.kingsrook.qqq.backend.core.actions.permissions;


import java.time.Duration;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessTier;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.jobs.DurableJobs;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaData;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsTables;
import com.kingsrook.qqq.backend.core.jobs.model.LaunchRequest;
import com.kingsrook.qqq.backend.core.jobs.runtime.DurableJobsRuntime;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.ExtractViaQueryStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.LoadViaUpdateStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.NoopTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A job runs its process as the system, so what a person's run of a process
 ** is held to where it begins is looked at when a person launches the job: a
 ** filter on a field they may not use, and a bulk edit of a field they may not
 ** set, are refused at the launch as they are at the start of a run, and no
 ** job is stored.  A launch whose values are the server's is not looked at.
 *******************************************************************************/
class FieldAccessJobLaunchTest extends FieldAccessTestSupport
{
   private static final String PROCESS = "peopleInTheBackground";



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void stopJobs()
   {
      DurableJobsRuntime.stop(QContext.getQInstance(), Duration.ofSeconds(5));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsLaunchIsHeldToTheirFieldAccess() throws Exception
   {
      new DurableJobsMetaDataProvider().defineAll(QContext.getQInstance(), table.getBackendName(), null);
      QContext.getQInstance().withSupplementalMetaData(new DurableJobsMetaData());
      QContext.getQInstance().addProcess(StreamedETLWithFrontendProcess.processMetaDataBuilder()
         .withName(PROCESS)
         .withTableName(TABLE)
         .withSourceTable(TABLE)
         .withDestinationTable(TABLE)
         .withExtractStepClass(ExtractViaQueryStep.class)
         .withTransformStepClass(NoopTransformStep.class)
         .withLoadStepClass(LoadViaUpdateStep.class)
         .getProcessMetaData());

      ///////////////////////////////////////////////////////////////////////////////
      // field access is enforced for what a person sends, and for nothing else   //
      ///////////////////////////////////////////////////////////////////////////////
      QContext.getQInstance().setEnforcePermissionsInCoreActions(false);
      restrict(FieldAccessTier.MASKED);
      QQueryFilter byEmail = new QQueryFilter(new QFilterCriteria("email", QCriteriaOperator.EQUALS, EMAIL));

      /////////////////////////////////////////////////////////////////////////////
      // over the process routes: a person's run with that filter is refused    //
      /////////////////////////////////////////////////////////////////////////////
      RunProcessInput run = new RunProcessInput().withProcessName(PROCESS).withInputSource(QInputSource.USER);
      run.addValue("queryFilterJson", JsonUtils.toJson(byEmail));
      assertThatThrownBy(() -> new RunProcessAction().execute(run)).isInstanceOf(QPermissionDeniedException.class);

      /////////////////////////////////////////////////////////////////////////////
      // and so is their launch of it as a job: as its filter, as a filter among //
      // its values, and for a field a bulk edit names                           //
      /////////////////////////////////////////////////////////////////////////////
      assertThatThrownBy(() -> DurableJobs.launch(new LaunchRequest(PROCESS).withFilter(byEmail))).isInstanceOf(QPermissionDeniedException.class);
      for(String name : List.of("queryFilterJson", "filterJSON", "defaultQueryFilter"))
      {
         assertThatThrownBy(() -> DurableJobs.launch(new LaunchRequest(PROCESS).withRecordIds(List.of(1, 2)).withValue(name, JsonUtils.toJson(byEmail)))).as(name).isInstanceOf(QPermissionDeniedException.class);
      }
      assertThatThrownBy(() -> DurableJobs.launch(new LaunchRequest(PROCESS).withRecordIds(List.of(1, 2)).withValue("bulkEditEnabledFields", "email").withValue("email", "changed@example.com")))
         .isInstanceOf(QPermissionDeniedException.class);
      assertThat(jobs()).as("no job is stored for a launch that is refused").isZero();

      /////////////////////////////////////////////////////////////////////////////
      // a launch whose values are the server's (a schedule's, a stored job's)  //
      // is not a person's, and a person's launch they may make is made         //
      /////////////////////////////////////////////////////////////////////////////
      assertThat(DurableJobs.launch(new LaunchRequest(PROCESS).withFilter(byEmail).withInputSource(QInputSource.SYSTEM))).isNotNull();
      assertThat(DurableJobs.launch(new LaunchRequest(PROCESS).withFilter(new QQueryFilter(new QFilterCriteria("firstName", QCriteriaOperator.EQUALS, "Alpha"))))).isNotNull();
      restrict(FieldAccessTier.FULL);
      assertThat(DurableJobs.launch(new LaunchRequest(PROCESS).withFilter(byEmail))).isNotNull();
      assertThat(jobs()).isEqualTo(3);
   }



   /*******************************************************************************
    ** How many jobs are stored, counted as the system.
    *******************************************************************************/
   private static int jobs() throws QException
   {
      QSession session = QContext.getQSession();
      try
      {
         QContext.setQSession(new QSystemUserSession());
         return (new QueryAction().execute(new QueryInput(DurableJobsTables.TABLE_JOB)).getRecords().size());
      }
      finally
      {
         QContext.setQSession(session);
      }
   }

}
