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
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit tests for LoadViaDeleteStep.
 *******************************************************************************/
class LoadViaDeleteStepTest extends BaseTest
{

   /*******************************************************************************
    ** Pre-inserted records passed as input should be deleted from the destination table.
    *******************************************************************************/
   @Test
   void testRunOnePage_deletesRecordsByPrimaryKey() throws QException
   {
      List<QRecord> inserted = insertPersons(List.of(
         new QRecord().withValue("firstName", "Alice"),
         new QRecord().withValue("firstName", "Bob"),
         new QRecord().withValue("firstName", "Carol")
      ));

      RunBackendStepInput input = buildInput(inserted);
      new LoadViaDeleteStep().runOnePage(input, new RunBackendStepOutput());

      Integer remaining = new CountAction().execute(new CountInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getCount();
      assertEquals(0, remaining);
   }



   /*******************************************************************************
    ** An empty input list should result in no deletions and an empty output.
    *******************************************************************************/
   @Test
   void testRunOnePage_emptyInputList_noRecordsDeleted() throws QException
   {
      insertPersons(List.of(new QRecord().withValue("firstName", "Sentinel")));

      RunBackendStepInput  input  = buildInput(List.of());
      RunBackendStepOutput output = new RunBackendStepOutput();
      new LoadViaDeleteStep().runOnePage(input, output);

      Integer count = new CountAction().execute(new CountInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getCount();
      assertEquals(1, count);
      assertThat(output.getRecords()).isEmpty();
   }



   /*******************************************************************************
    ** openTransaction should return a non-empty Optional for a known table.
    *******************************************************************************/
   @Test
   void testOpenTransaction_returnsNonEmptyOptional() throws QException
   {
      RunBackendStepInput input = buildInput(List.of());

      var transaction = new LoadViaDeleteStep().openTransaction(input);

      assertThat(transaction).isPresent();
      transaction.get().close();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private List<QRecord> insertPersons(List<QRecord> records) throws QException
   {
      InsertInput insertInput = new InsertInput();
      insertInput.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);
      insertInput.setRecords(records);
      return new InsertAction().execute(insertInput).getRecords();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private RunBackendStepInput buildInput(List<QRecord> records)
   {
      RunBackendStepInput input = new RunBackendStepInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.setRecords(records);
      input.addValue(LoadViaDeleteStep.FIELD_DESTINATION_TABLE, TestUtils.TABLE_NAME_PERSON_MEMORY);
      return (input);
   }

}
