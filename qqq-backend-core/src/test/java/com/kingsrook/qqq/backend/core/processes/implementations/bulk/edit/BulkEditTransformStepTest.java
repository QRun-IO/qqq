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

package com.kingsrook.qqq.backend.core.processes.implementations.bulk.edit;


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.ProcessSummaryLineInterface;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.processes.Status;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for BulkEditTransformStep.
 **
 ** Critical invariant: FIELD_ENABLED_FIELDS gates which values are written.
 ** Fields not in that comma-joined list must never appear on the output record,
 ** even if present in the process input values.
 *******************************************************************************/
class BulkEditTransformStepTest extends BaseTest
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
    **
    *******************************************************************************/
   @AfterEach
   void resetStore()
   {
      MemoryRecordStore.getInstance().reset();
   }



   /*******************************************************************************
    ** EXECUTE step: only the field(s) listed in FIELD_ENABLED_FIELDS appear on the
    ** output record — non-listed fields must be absent even if present in input.
    *******************************************************************************/
   @Test
   void testExecuteStep_onlyEnabledFieldApplied() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Alice").withValue("lastName", "Smith")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(persons).hasSize(1);

      BulkEditTransformStep step   = new BulkEditTransformStep();
      RunBackendStepInput   input  = new RunBackendStepInput();
      RunBackendStepOutput  output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_EXECUTE);
      // Only firstName is enabled — lastName must NOT be applied
      input.addValue(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName");
      input.addValue("firstName", "Alicia");
      input.addValue("lastName", "Should-Not-Appear");
      input.setRecords(persons);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — output record has primary key + enabled field only
      assertThat(output.getRecords()).hasSize(1);
      QRecord out = output.getRecords().get(0);
      assertEquals(persons.get(0).getValueInteger("id"), out.getValueInteger("id"));
      assertEquals("Alicia", out.getValueString("firstName"));
      assertNull(out.getValue("lastName"), "lastName must be absent when not in enabledFields");
   }



   /*******************************************************************************
    ** EXECUTE step: two enabled fields should both be written to the output record.
    *******************************************************************************/
   @Test
   void testExecuteStep_multipleEnabledFields() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Bob").withValue("lastName", "Jones")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);

      BulkEditTransformStep step   = new BulkEditTransformStep();
      RunBackendStepInput   input  = new RunBackendStepInput();
      RunBackendStepOutput  output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_EXECUTE);
      input.addValue(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName,lastName");
      input.addValue("firstName", "Bobby");
      input.addValue("lastName", "Johnson");
      input.setRecords(persons);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — both enabled fields appear on the output record
      assertThat(output.getRecords()).hasSize(1);
      QRecord out = output.getRecords().get(0);
      assertEquals("Bobby", out.getValueString("firstName"));
      assertEquals("Johnson", out.getValueString("lastName"));
   }



   /*******************************************************************************
    ** VALIDATE step: preview-mode validations run; the full record (with updated
    ** values applied) appears in output with OK status.
    *******************************************************************************/
   @Test
   void testValidateStep_recordAppearsWithOkStatus() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Carol").withValue("lastName", "C")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);

      BulkEditTransformStep step   = new BulkEditTransformStep();
      RunBackendStepInput   input  = new RunBackendStepInput();
      RunBackendStepOutput  output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      input.addValue(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName");
      input.addValue("firstName", "Caroline");
      input.setRecords(persons);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — record appears in output; summary shows OK count
      assertThat(output.getRecords()).hasSize(1);
      ArrayList<ProcessSummaryLineInterface> summary = step.getProcessSummary(output, false);
      assertThat(summary).isNotEmpty();
      assertThat(summary).anySatisfy(line -> assertThat(line.getStatus()).isEqualTo(Status.OK));
   }



   /*******************************************************************************
    ** Process summary future phrasing uses "will be edited"; result phrasing is
    ** past tense.  Both must return non-empty lists when at least one OK record
    ** was processed.
    *******************************************************************************/
   @Test
   void testGetProcessSummary_returnsNonEmptySummary() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Dave").withValue("lastName", "D")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);

      BulkEditTransformStep step   = new BulkEditTransformStep();
      RunBackendStepInput   input  = new RunBackendStepInput();
      RunBackendStepOutput  output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      input.addValue(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName");
      input.addValue("firstName", "David");
      input.setRecords(persons);

      step.preRun(input, output);
      step.runOnePage(input, output);

      // Act
      ArrayList<ProcessSummaryLineInterface> futureSummary = step.getProcessSummary(output, false);
      ArrayList<ProcessSummaryLineInterface> resultSummary = step.getProcessSummary(output, true);

      // Assert
      assertThat(futureSummary).isNotEmpty();
      assertThat(resultSummary).isNotEmpty();
      assertThat(futureSummary).anySatisfy(line -> assertThat(line.getStatus()).isEqualTo(Status.OK));
   }

}
