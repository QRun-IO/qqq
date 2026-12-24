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
import com.kingsrook.qqq.backend.core.actions.automation.AutomationStatus;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QScheduleMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.BasicSchedulableIdentity;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.SchedulableIdentity;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Unit tests for SchedulableTableAutomationsRunner.validateParams and getDescription.
 **
 ** Key behaviour: validateParams iterates through the live table-action list and
 ** throws when no action matches the requested automationStatus.  The happy path
 ** exits the loop early via return, which is an easily-missed branch.
 **
 ** Note: run() delegates to QuartzScheduler.getInstance(); those paths belong in
 ** scheduler integration tests.
 *******************************************************************************/
class SchedulableTableAutomationsRunnerTest extends BaseTest
{
   private SchedulableIdentity identity;


   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setUp() throws QException
   {
      reInitInstanceInContext(TestUtils.defineInstance());
      identity = new BasicSchedulableIdentity("testJob", "1");
   }



   /*******************************************************************************
    ** validateParams: missing tableName must throw with a clear message.
    *******************************************************************************/
   @Test
   void testValidateParams_missingTableName_throwsQException()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("automationStatus", AutomationStatus.PENDING_INSERT_AUTOMATIONS.name())))
         .isInstanceOf(QException.class)
         .hasMessageContaining("tableName");
   }



   /*******************************************************************************
    ** validateParams: missing automationStatus must throw with a clear message.
    *******************************************************************************/
   @Test
   void testValidateParams_missingAutomationStatus_throwsQException()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY)))
         .isInstanceOf(QException.class)
         .hasMessageContaining("automationStatus");
   }



   /*******************************************************************************
    ** validateParams: unknown tableName must throw naming the bad value.
    *******************************************************************************/
   @Test
   void testValidateParams_unknownTableName_throwsQException()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity,
            Map.of("tableName", "noSuchTable",
               "automationStatus", AutomationStatus.PENDING_INSERT_AUTOMATIONS.name())))
         .isInstanceOf(QException.class)
         .hasMessageContaining("noSuchTable");
   }



   /*******************************************************************************
    ** validateParams: a table without automationDetails must be rejected.
    *******************************************************************************/
   @Test
   void testValidateParams_tableWithoutAutomationDetails_throwsQException() throws QException
   {
      QInstance instance = QContext.getQInstance();
      instance.addTable(new QTableMetaData()
         .withName("noAutomationTable")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER)));

      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity,
            Map.of("tableName", "noAutomationTable",
               "automationStatus", AutomationStatus.PENDING_INSERT_AUTOMATIONS.name())))
         .isInstanceOf(QException.class)
         .hasMessageContaining("automationDetails");
   }



   /*******************************************************************************
    ** validateParams: a table whose automationDetails already have a built-in
    ** schedule must be rejected — the dynamic scheduler should not also manage it.
    *******************************************************************************/
   @Test
   void testValidateParams_automationDetailsWithBuiltInSchedule_throwsQException() throws QException
   {
      QInstance instance = QContext.getQInstance();
      instance.addTable(new QTableMetaData()
         .withName("scheduledAutomationTable")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(TestUtils.standardQqqAutomationStatusField())
         .withAutomationDetails(TestUtils.defineStandardAutomationDetails()
            .withSchedule(new QScheduleMetaData().withRepeatSeconds(60))));

      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity,
            Map.of("tableName", "scheduledAutomationTable",
               "automationStatus", AutomationStatus.PENDING_INSERT_AUTOMATIONS.name())))
         .isInstanceOf(QException.class)
         .hasMessageContaining("schedule");
   }



   /*******************************************************************************
    ** validateParams: automationStatus that doesn't match any table action must
    ** throw and include the unrecognised value in the message.
    *******************************************************************************/
   @Test
   void testValidateParams_unknownAutomationStatus_throwsQException()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertThatThrownBy(() -> runner.validateParams(identity,
            Map.of("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY,
               "automationStatus", "RUNNING_INSERT_AUTOMATIONS")))
         .isInstanceOf(QException.class)
         .hasMessageContaining("RUNNING_INSERT_AUTOMATIONS");
   }



   /*******************************************************************************
    ** validateParams: happy path — known table with automationDetails and a
    ** recognised automationStatus must not throw.
    **
    ** TABLE_NAME_PERSON_MEMORY has PENDING_INSERT_AUTOMATIONS and
    ** PENDING_UPDATE_AUTOMATIONS via defineStandardAutomationDetails().
    *******************************************************************************/
   @Test
   void testValidateParams_validTableAndStatus_doesNotThrow()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      assertDoesNotThrow(() -> runner.validateParams(identity,
         Map.of("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY,
            "automationStatus", AutomationStatus.PENDING_INSERT_AUTOMATIONS.name())));
   }



   /*******************************************************************************
    ** getDescription must surface both tableName and automationStatus.
    *******************************************************************************/
   @Test
   void testGetDescription_returnsBothParams()
   {
      SchedulableTableAutomationsRunner runner = new SchedulableTableAutomationsRunner();

      String description = runner.getDescription(
         Map.of("tableName", "order",
            "automationStatus", "PENDING_INSERT_AUTOMATIONS"));

      assertThat(description).contains("order");
      assertThat(description).contains("PENDING_INSERT_AUTOMATIONS");
   }

}
