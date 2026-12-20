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

package com.kingsrook.qqq.backend.core.scheduler;


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QRuntimeException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.runner.SchedulableProcessRunner;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Scheduled execution failures are thrown to the scheduler (so Quartz job
 ** listeners see them), rather than only logged (#502).
 *******************************************************************************/
class ScheduledFailurePropagationTest extends BaseTest
{

   /*******************************************************************************
    ** an unknown scheduled process is a failure, not a silent no-op
    *******************************************************************************/
   @Test
   void testUnknownProcessThrows()
   {
      QRuntimeException exception = assertThrows(QRuntimeException.class, () -> new SchedulableProcessRunner().run(Map.of("processName", "noSuchProcess")));
      assertThat(exception.getMessage()).contains("noSuchProcess");
   }



   /*******************************************************************************
    ** a scheduled process whose step fails throws to the scheduler
    *******************************************************************************/
   @Test
   void testFailingProcessThrows()
   {
      QInstance qInstance = QContext.getQInstance();
      QSession  session   = QContext.getQSession();
      QProcessMetaData process = new QProcessMetaData().withName("failingScheduledProcess")
         .withStepList(List.of(new QBackendStepMetaData().withName("step").withCode(new QCodeReference(FailingStep.class))));
      qInstance.addProcess(process);

      try
      {
         QRuntimeException exception = assertThrows(QRuntimeException.class, () -> SchedulerUtils.runProcess(qInstance, () -> session, process, null, Map.of()));
         assertThat(exception.getMessage()).contains("failingScheduledProcess");
      }
      finally
      {
         QContext.init(qInstance, session);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static class FailingStep implements BackendStep
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void run(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
      {
         throw (new QException("scheduled step failed"));
      }
   }

}
