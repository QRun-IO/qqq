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

package com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert.mapping;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert.model.BulkLoadFileRow;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/*******************************************************************************
 ** Unit tests for BulkLoadRecordUtils
 *******************************************************************************/
class BulkLoadRecordUtilsTest extends BaseTest
{

   /////////////////////////////////////////////////////////////////////////////
   // Helper to avoid repetitive array declarations                          //
   /////////////////////////////////////////////////////////////////////////////
   private BulkLoadFileRow row(int rowNo, String... cellValues)
   {
      return (new BulkLoadFileRow((Serializable[]) cellValues, rowNo));
   }



   /*******************************************************************************
    ** A single-row call formats rowNos as "Row N" (singular).
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_singleRow_formatsSingular()
   {
      QRecord record = new QRecord();
      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, row(5, "val1", "val2"));

      assertEquals("Row 5", BulkLoadRecordUtils.getRowNosString(record));
   }



   /*******************************************************************************
    ** Multiple rows with different row numbers format as "Rows first-last".
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_multipleRows_formatsRange()
   {
      QRecord record = new QRecord();
      ArrayList<BulkLoadFileRow> rows = new ArrayList<>(List.of(row(3, "a"), row(7, "b")));

      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, rows);

      assertEquals("Rows 3-7", BulkLoadRecordUtils.getRowNosString(record));
   }



   /*******************************************************************************
    ** Two rows with the same row number format as "Row N" (not a range).
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_sameRowNumber_formatsSingular()
   {
      QRecord record = new QRecord();
      ArrayList<BulkLoadFileRow> rows = new ArrayList<>(List.of(row(4, "a"), row(4, "b")));

      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, rows);

      assertEquals("Row 4", BulkLoadRecordUtils.getRowNosString(record));
   }



   /*******************************************************************************
    ** An empty list stores "Rows ?" as the fallback sentinel.
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_emptyList_storesFallback()
   {
      QRecord record = new QRecord();
      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, new ArrayList<>());

      assertEquals("Rows ?", BulkLoadRecordUtils.getRowNosString(record));
   }



   /*******************************************************************************
    ** A null list stores "Rows ?" as the fallback sentinel.
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_nullList_storesFallback()
   {
      QRecord record = new QRecord();
      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, (ArrayList<BulkLoadFileRow>) null);

      assertEquals("Rows ?", BulkLoadRecordUtils.getRowNosString(record));
   }



   /*******************************************************************************
    ** getFileRows returns the list stored by addBackendDetailsAboutFileRows.
    *******************************************************************************/
   @Test
   void testGetFileRows_returnsStoredList()
   {
      QRecord record = new QRecord();
      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, row(1, "x"));

      ArrayList<BulkLoadFileRow> fileRows = BulkLoadRecordUtils.getFileRows(record);
      assertNotNull(fileRows);
      assertThat(fileRows).hasSize(1);
      assertEquals(1, fileRows.get(0).getRowNo());
   }



   /*******************************************************************************
    ** getFileRowNos extracts just the row-number integers from the stored list.
    *******************************************************************************/
   @Test
   void testGetFileRowNos_returnsRowNumbers()
   {
      QRecord record = new QRecord();
      ArrayList<BulkLoadFileRow> rows = new ArrayList<>(List.of(row(2, "a"), row(8, "b")));

      BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, rows);

      List<Integer> rowNos = BulkLoadRecordUtils.getFileRowNos(record);
      assertThat(rowNos).containsExactly(2, 8);
   }



   /*******************************************************************************
    ** addBackendDetailsAboutFileRows returns the same record instance (fluent).
    *******************************************************************************/
   @Test
   void testAddBackendDetailsAboutFileRows_returnsRecord()
   {
      QRecord record   = new QRecord();
      QRecord returned = BulkLoadRecordUtils.addBackendDetailsAboutFileRows(record, row(1, "v"));

      assertEquals(record, returned);
   }

}
