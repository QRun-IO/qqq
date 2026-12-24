/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit tests for LoadViaInsertStep.
 *******************************************************************************/
class LoadViaInsertStepTest extends BaseTest
{

   /*******************************************************************************
    ** Records passed to runOnePage should be inserted into the destination table.
    *******************************************************************************/
   @Test
   void testRunOnePage_insertsRecordsIntoDestinationTable() throws QException
   {
      RunBackendStepInput  input  = buildInput(List.of(
         new QRecord().withValue("firstName", "Alice").withValue("lastName", "Smith"),
         new QRecord().withValue("firstName", "Bob").withValue("lastName", "Jones")
      ), false);
      RunBackendStepOutput output = new RunBackendStepOutput();

      new LoadViaInsertStep().runOnePage(input, output);

      Integer count = new CountAction().execute(new CountInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getCount();
      assertEquals(2, count);
   }



   /*******************************************************************************
    ** Output record list should contain the inserted records (with assigned IDs).
    *******************************************************************************/
   @Test
   void testRunOnePage_outputContainsInsertedRecords() throws QException
   {
      RunBackendStepInput  input  = buildInput(List.of(
         new QRecord().withValue("firstName", "Carol")
      ), false);
      RunBackendStepOutput output = new RunBackendStepOutput();

      new LoadViaInsertStep().runOnePage(input, output);

      assertThat(output.getRecords()).hasSize(1);
      assertThat(output.getRecords().get(0).getValueInteger("id")).isNotNull();
   }



   /*******************************************************************************
    ** skipUniqueKeyCheck=true should be wired through to the InsertInput and must
    ** not throw even when inserting duplicate firstName values.
    *******************************************************************************/
   @Test
   void testRunOnePage_skipUniqueKeyCheck_insertsWithoutDeduplication() throws QException
   {
      RunBackendStepInput input = buildInput(List.of(
         new QRecord().withValue("firstName", "Dave"),
         new QRecord().withValue("firstName", "Dave")
      ), true);
      RunBackendStepOutput output = new RunBackendStepOutput();

      new LoadViaInsertStep().runOnePage(input, output);

      Integer count = new CountAction().execute(new CountInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getCount();
      assertEquals(2, count);
   }



   /*******************************************************************************
    ** openTransaction should return a non-empty Optional for a known table.
    *******************************************************************************/
   @Test
   void testOpenTransaction_returnsNonEmptyOptional() throws QException
   {
      RunBackendStepInput input = buildInput(List.of(), false);

      var transaction = new LoadViaInsertStep().openTransaction(input);

      assertThat(transaction).isPresent();
      transaction.get().close();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private RunBackendStepInput buildInput(List<QRecord> records, boolean skipUniqueKeyCheck)
   {
      RunBackendStepInput input = new RunBackendStepInput();
      input.setRecords(records);
      input.addValue(LoadViaInsertStep.FIELD_DESTINATION_TABLE, TestUtils.TABLE_NAME_PERSON_MEMORY);
      if(skipUniqueKeyCheck)
      {
         input.addValue(LoadViaInsertStep.FIELD_SKIP_UNIQUE_KEY_CHECK, true);
      }
      return (input);
   }

}
