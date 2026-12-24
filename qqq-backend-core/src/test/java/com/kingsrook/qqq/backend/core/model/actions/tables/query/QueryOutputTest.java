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

package com.kingsrook.qqq.backend.core.model.actions.tables.query;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.reporting.BufferedRecordPipe;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/*******************************************************************************
 ** Unit tests for QueryOutput — verifies the list and pipe storage strategies.
 *******************************************************************************/
class QueryOutputTest extends BaseTest
{

   /*******************************************************************************
    ** With no RecordPipe in QueryInput, output uses list storage and getRecords()
    ** returns an empty list initially.
    *******************************************************************************/
   @Test
   void testListStorage_initiallyEmpty()
   {
      QueryOutput output = new QueryOutput(new QueryInput(TestUtils.TABLE_NAME_PERSON));
      assertNotNull(output.getRecords());
      assertThat(output.getRecords()).isEmpty();
   }



   /*******************************************************************************
    ** addRecord() accumulates records in list storage order.
    *******************************************************************************/
   @Test
   void testAddRecord_listStorage_orderedAccumulation() throws QException
   {
      QueryOutput output = new QueryOutput(new QueryInput(TestUtils.TABLE_NAME_PERSON));

      QRecord r1 = new QRecord().withValue("id", 1);
      QRecord r2 = new QRecord().withValue("id", 2);

      output.addRecord(r1);
      output.addRecord(r2);

      List<QRecord> records = output.getRecords();
      assertEquals(2, records.size());
      assertEquals(1, records.get(0).getValueInteger("id"));
      assertEquals(2, records.get(1).getValueInteger("id"));
   }



   /*******************************************************************************
    ** addRecords() bulk-adds to list storage.
    *******************************************************************************/
   @Test
   void testAddRecords_listStorage_bulkAdd() throws QException
   {
      QueryOutput output = new QueryOutput(new QueryInput(TestUtils.TABLE_NAME_PERSON));

      List<QRecord> batch = List.of(
         new QRecord().withValue("id", 10),
         new QRecord().withValue("id", 20),
         new QRecord().withValue("id", 30)
      );

      output.addRecords(batch);

      assertEquals(3, output.getRecords().size());
   }



   /*******************************************************************************
    ** With a RecordPipe set on the QueryInput, QueryOutput uses pipe-based storage
    ** and getRecords() drains the pipe buffer.
    *******************************************************************************/
   @Test
   void testPipeStorage_addAndDrain() throws QException
   {
      BufferedRecordPipe pipe       = new BufferedRecordPipe(10);
      QueryInput         queryInput = new QueryInput(TestUtils.TABLE_NAME_PERSON);
      queryInput.setRecordPipe(pipe);

      QueryOutput output = new QueryOutput(queryInput);
      output.addRecord(new QRecord().withValue("id", 99));

      /////////////////////////////////////////////////////////////////////////
      // Pipe storage flushes on getRecords(); result contains flushed record //
      /////////////////////////////////////////////////////////////////////////
      List<QRecord> drained = output.getRecords();
      assertThat(drained).isNotEmpty();
   }



   /*******************************************************************************
    ** addRecords() with an empty list should not throw and leave output empty.
    *******************************************************************************/
   @Test
   void testAddRecords_emptyList_noOp() throws QException
   {
      QueryOutput output = new QueryOutput(new QueryInput(TestUtils.TABLE_NAME_PERSON));
      output.addRecords(List.of());
      assertThat(output.getRecords()).isEmpty();
   }

}
