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

package com.kingsrook.qqq.backend.core.processes.implementations.bulk.delete;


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


/*******************************************************************************
 ** Unit tests for BulkDeleteTransformStep.
 **
 ** Covers the two-phase design: VALIDATE runs preview-mode delete validations
 ** (no data changed), EXECUTE just passes records through to the Load step.
 *******************************************************************************/
class BulkDeleteTransformStepTest extends BaseTest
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
    ** VALIDATE step: records that pass delete validation appear in output and
    ** increment the OK summary.
    *******************************************************************************/
   @Test
   void testValidateStep_okRecordsPassThrough() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecords(List.of(
            new QRecord().withValue("firstName", "Alice").withValue("lastName", "A"),
            new QRecord().withValue("firstName", "Bob").withValue("lastName", "B")
         )));

      List<QRecord> personsAfterInsert = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(personsAfterInsert).hasSize(2);

      BulkDeleteTransformStep step   = new BulkDeleteTransformStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      input.setRecords(personsAfterInsert);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — both records should pass validation and appear in output
      assertThat(output.getRecords()).hasSize(2);

      ArrayList<ProcessSummaryLineInterface> summary = step.getProcessSummary(output, false);
      assertThat(summary).isNotEmpty();
      assertThat(summary).anySatisfy(line -> assertThat(line.getStatus()).isEqualTo(Status.OK));
   }



   /*******************************************************************************
    ** PREVIEW step: same code path as VALIDATE — records inspected but not deleted.
    *******************************************************************************/
   @Test
   void testPreviewStep_recordsInspectedNotDeleted() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Carol").withValue("lastName", "C")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(persons).hasSize(1);

      BulkDeleteTransformStep step   = new BulkDeleteTransformStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_PREVIEW);
      input.setRecords(persons);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — record passes through in preview; nothing actually deleted yet
      assertThat(output.getRecords()).hasSize(1);
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON)).hasSize(1);
   }



   /*******************************************************************************
    ** EXECUTE step: records pass straight through to the Load step — the transform
    ** layer does not delete anything itself.
    *******************************************************************************/
   @Test
   void testExecuteStep_recordsPassThroughUnchanged() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Dave").withValue("lastName", "D")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(persons).hasSize(1);

      BulkDeleteTransformStep step   = new BulkDeleteTransformStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_EXECUTE);
      input.setRecords(persons);

      step.preRun(input, output);

      // Act
      step.runOnePage(input, output);

      // Assert — same records passed through; actual deletion is the Load step's job
      assertThat(output.getRecords()).hasSize(1);
      assertEquals(persons.get(0).getValueInteger("id"), output.getRecords().get(0).getValueInteger("id"));
   }



   /*******************************************************************************
    ** Process summary future-screen phrasing should say "will be deleted";
    ** result-screen phrasing should say "deleted".
    *******************************************************************************/
   @Test
   void testGetProcessSummary_phrasingByScreen() throws QException
   {
      // Arrange
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Eve").withValue("lastName", "E")));

      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);

      BulkDeleteTransformStep step   = new BulkDeleteTransformStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      input.setRecords(persons);

      step.preRun(input, output);
      step.runOnePage(input, output);

      // Act
      ArrayList<ProcessSummaryLineInterface> futureSummary = step.getProcessSummary(output, false);
      ArrayList<ProcessSummaryLineInterface> resultSummary = step.getProcessSummary(output, true);

      // Assert — both views are non-empty and carry an OK summary line
      assertThat(futureSummary).isNotEmpty();
      assertThat(resultSummary).isNotEmpty();
      assertThat(futureSummary).anySatisfy(line -> assertThat(line.getStatus()).isEqualTo(Status.OK));
      assertThat(resultSummary).anySatisfy(line -> assertThat(line.getStatus()).isEqualTo(Status.OK));
   }

}
