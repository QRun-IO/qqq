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

package com.kingsrook.qqq.backend.core.processes.implementations.savedreports;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.savedreports.ScheduledReport;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for RunScheduledReportExecuteStep
 *******************************************************************************/
class RunScheduledReportExecuteStepTest extends BaseTest
{

   /*******************************************************************************
    ** The report runs as its owner, but the caller's session is restored after
    ** (here, after the render fails - its saved report doesn't exist) (#450).
    *******************************************************************************/
   @Test
   void testCallerSessionIsRestored()
   {
      QSession callerSession = QContext.getQSession();

      RunBackendStepInput input = new RunBackendStepInput();
      input.setRecords(List.of(new ScheduledReport().withSavedReportId(-1).withUserId("scheduleOwner").toQRecord()));

      QException exception = assertThrows(QException.class, () -> new RunScheduledReportExecuteStep().run(input, new RunBackendStepOutput()));
      assertThat(exception.getMessage()).isEqualTo("Error running scheduled report");
      assertThat(exception.getCause().getMessage()).doesNotContain("Error setting up user session");
      assertSame(callerSession, QContext.getQSession());
   }

}
