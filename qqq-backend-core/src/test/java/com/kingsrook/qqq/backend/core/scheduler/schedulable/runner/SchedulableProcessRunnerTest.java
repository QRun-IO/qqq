/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.kingsrook.qqq.backend.core.scheduler.schedulable.runner;


import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QScheduleMetaData;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.BasicSchedulableIdentity;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.SchedulableIdentity;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Unit tests for SchedulableProcessRunner.
 **
 ** Key invariant: validateParams must reject missing processName, unknown
 ** processName, and processes that already have a built-in schedule (they
 ** must not be dynamically scheduled through the scheduler table).
 *******************************************************************************/
class SchedulableProcessRunnerTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setupContext() throws QException
   {
      QInstance instance = TestUtils.defineInstance();
      reInitInstanceInContext(instance);
   }



   /*******************************************************************************
    ** validateParams: missing processName must throw with a clear message.
    *******************************************************************************/
   @Test
   void testValidateParams_missingProcessName_throwsQException()
   {
      SchedulableProcessRunner runner   = new SchedulableProcessRunner();
      SchedulableIdentity      identity = new BasicSchedulableIdentity("testJob", "1");

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of()))
         .isInstanceOf(QException.class)
         .hasMessageContaining("processName");
   }



   /*******************************************************************************
    ** validateParams: unknown processName must throw.
    *******************************************************************************/
   @Test
   void testValidateParams_unknownProcessName_throwsQException()
   {
      SchedulableProcessRunner runner   = new SchedulableProcessRunner();
      SchedulableIdentity      identity = new BasicSchedulableIdentity("testJob", "1");

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("processName", "noSuchProcess")))
         .isInstanceOf(QException.class)
         .hasMessageContaining("noSuchProcess");
   }



   /*******************************************************************************
    ** validateParams: a process that has a built-in schedule in metadata must be
    ** rejected — it should not be dynamically scheduled via the scheduler table.
    *******************************************************************************/
   @Test
   void testValidateParams_processWithBuiltInSchedule_throwsQException() throws QException
   {
      // Arrange — add a process with a built-in schedule to the instance
      QInstance instance = QContext.getQInstance();
      QProcessMetaData scheduledProcess = new QProcessMetaData()
         .withName("alreadyScheduledProcess")
         .withSchedule(new QScheduleMetaData().withRepeatSeconds(60));
      instance.addProcess(scheduledProcess);

      SchedulableProcessRunner runner   = new SchedulableProcessRunner();
      SchedulableIdentity      identity = new BasicSchedulableIdentity("testJob", "1");

      // Act + Assert
      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("processName", "alreadyScheduledProcess")))
         .isInstanceOf(QException.class)
         .hasMessageContaining("alreadyScheduledProcess")
         .hasMessageContaining("schedule");
   }



   /*******************************************************************************
    ** validateParams: happy path — known process without a built-in schedule
    ** must not throw.
    *******************************************************************************/
   @Test
   void testValidateParams_validProcess_doesNotThrow() throws QException
   {
      // TestUtils defines a process named TestUtils.PROCESS_NAME_ADD_TO_PEOPLES_AGE
      SchedulableProcessRunner runner   = new SchedulableProcessRunner();
      SchedulableIdentity      identity = new BasicSchedulableIdentity("testJob", "1");

      assertDoesNotThrow(() -> runner.validateParams(identity, Map.of("processName", TestUtils.PROCESS_NAME_ADD_TO_PEOPLES_AGE)));
   }



   /*******************************************************************************
    ** run: unknown processName should log a warning and return without throwing.
    *******************************************************************************/
   @Test
   void testRun_unknownProcessName_noException()
   {
      SchedulableProcessRunner runner = new SchedulableProcessRunner();

      // Act — should not throw; just warn and return
      assertDoesNotThrow(() -> runner.run(Map.of("processName", "noSuchProcess")));
   }



   /*******************************************************************************
    ** getDescription: should surface the processName from the params map.
    *******************************************************************************/
   @Test
   void testGetDescription_returnsProcessName()
   {
      SchedulableProcessRunner runner = new SchedulableProcessRunner();

      String description = runner.getDescription(Map.of("processName", "myProcess"));

      assertThat(description).contains("myProcess");
   }

}
