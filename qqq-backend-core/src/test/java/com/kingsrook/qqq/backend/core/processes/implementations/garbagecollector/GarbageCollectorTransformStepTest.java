/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.garbagecollector;


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.ProcessSummaryLineInterface;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.processes.Status;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.BackendStepPostRunInput;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.BackendStepPostRunOutput;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for GarbageCollectorTransformStep at the step level.
 **
 ** The integration-level scenarios (date-based filtering, join-cascade deletes)
 ** are covered by GarbageCollectorTest.  This class focuses on branches that
 ** the end-to-end flow never exercises directly:
 **   - empty-record early-return path
 **   - getProcessSummary when no records were collected (total == 0 → INFO line)
 **   - postRun on VALIDATE step with null FIELD_RECORD_COUNT → populates count
 **   - postRun on VALIDATE step when count is already set → leaves it alone
 **   - postRun on non-VALIDATE step → no-op
 *******************************************************************************/
class GarbageCollectorTransformStepTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setUp() throws QException
   {
      QInstance instance = TestUtils.defineInstance();
      reInitInstanceInContext(instance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      MemoryRecordStore.getInstance().reset();
   }



   /*******************************************************************************
    ** runOnePage with an empty record list exits immediately without modifying output.
    *******************************************************************************/
   @Test
   void testRunOnePage_emptyRecords_noOutputRecords() throws QException
   {
      // Arrange
      GarbageCollectorTransformStep step   = new GarbageCollectorTransformStep();
      RunBackendStepInput           input  = new RunBackendStepInput();
      RunBackendStepOutput          output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      input.setRecords(new ArrayList<>());

      // Act — should return early without throwing
      step.runOnePage(input, output);

      // Assert — nothing added to output
      assertThat(output.getRecords()).isEmpty();
   }



   /*******************************************************************************
    ** getProcessSummary when no records were ever processed (total == 0) should
    ** include an INFO "No records were found" line.
    *******************************************************************************/
   @Test
   void testGetProcessSummary_noRecordsProcessed_includesInfoLine()
   {
      // Arrange — never called runOnePage, so total == 0
      GarbageCollectorTransformStep step   = new GarbageCollectorTransformStep();
      RunBackendStepOutput          output = new RunBackendStepOutput();

      // Act
      ArrayList<ProcessSummaryLineInterface> summary = step.getProcessSummary(output, false);

      // Assert — should have at least one INFO line
      assertThat(summary).anySatisfy(line ->
         assertThat(line.getStatus()).isEqualTo(Status.INFO));
   }



   /*******************************************************************************
    ** postRun on the VALIDATE step when FIELD_RECORD_COUNT is null should populate
    ** the count field with the accumulated total from runOnePage calls.
    *******************************************************************************/
   @Test
   void testPostRun_validateStep_nullRecordCount_populatesCount() throws QException
   {
      // Arrange — simulate that we collected 3 records across pages
      GarbageCollectorTransformStep step = new GarbageCollectorTransformStep();

      RunBackendStepInput baseInput = new RunBackendStepInput();
      baseInput.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      baseInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      // deliberately leave FIELD_RECORD_COUNT null

      //////////////////////////////////////////////////////////////////////////////////////
      // set the accumulated total on the step by calling runOnePage with a null records  //
      // list first then with actual records so total gets populated via                  //
      // Objects.requireNonNullElse(... FIELD_RECORD_COUNT, count)                        //
      //////////////////////////////////////////////////////////////////////////////////////
      // NOTE: instead of running pages (which needs a full join-graph context), we
      // directly test postRun: when FIELD_RECORD_COUNT is null, postRun sets it to total.
      // Total starts at 0 since we never called runOnePage; the check is that the field
      // gets written (even if 0) rather than staying absent.

      RunBackendStepOutput baseOutput = new RunBackendStepOutput();
      BackendStepPostRunInput  postRunInput  = new BackendStepPostRunInput(baseInput);
      BackendStepPostRunOutput postRunOutput = new BackendStepPostRunOutput(baseOutput);

      // Act
      step.postRun(postRunInput, postRunOutput);

      // Assert — FIELD_RECORD_COUNT now has a value (0 since we never ran any pages)
      Integer recordCount = postRunInput.getValueInteger(StreamedETLWithFrontendProcess.FIELD_RECORD_COUNT);
      assertEquals(0, recordCount);
   }



   /*******************************************************************************
    ** postRun on the VALIDATE step when FIELD_RECORD_COUNT is already set should
    ** leave it unchanged.
    *******************************************************************************/
   @Test
   void testPostRun_validateStep_recordCountAlreadySet_leaveUnchanged() throws QException
   {
      // Arrange
      GarbageCollectorTransformStep step = new GarbageCollectorTransformStep();

      RunBackendStepInput baseInput = new RunBackendStepInput();
      baseInput.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_VALIDATE);
      baseInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      baseInput.addValue(StreamedETLWithFrontendProcess.FIELD_RECORD_COUNT, 42);

      RunBackendStepOutput     baseOutput    = new RunBackendStepOutput();
      BackendStepPostRunInput  postRunInput  = new BackendStepPostRunInput(baseInput);
      BackendStepPostRunOutput postRunOutput = new BackendStepPostRunOutput(baseOutput);

      // Act
      step.postRun(postRunInput, postRunOutput);

      // Assert — count unchanged
      assertEquals(42, postRunInput.getValueInteger(StreamedETLWithFrontendProcess.FIELD_RECORD_COUNT));
   }



   /*******************************************************************************
    ** postRun on the EXECUTE step should be a no-op: FIELD_RECORD_COUNT stays null.
    *******************************************************************************/
   @Test
   void testPostRun_executeStep_doesNotSetRecordCount() throws QException
   {
      // Arrange
      GarbageCollectorTransformStep step = new GarbageCollectorTransformStep();

      RunBackendStepInput baseInput = new RunBackendStepInput();
      baseInput.setStepName(StreamedETLWithFrontendProcess.STEP_NAME_EXECUTE);
      baseInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      // FIELD_RECORD_COUNT intentionally absent

      RunBackendStepOutput     baseOutput    = new RunBackendStepOutput();
      BackendStepPostRunInput  postRunInput  = new BackendStepPostRunInput(baseInput);
      BackendStepPostRunOutput postRunOutput = new BackendStepPostRunOutput(baseOutput);

      // Act
      step.postRun(postRunInput, postRunOutput);

      // Assert — execute step does not touch record count
      assertNull(postRunInput.getValueInteger(StreamedETLWithFrontendProcess.FIELD_RECORD_COUNT));
   }

}
