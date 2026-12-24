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

package com.kingsrook.qqq.backend.core.actions.reporting.excel.poi;


import java.io.ByteArrayOutputStream;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.reporting.ExportAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportOutput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Integration tests for ExcelPoiBasedStreamingExportStreamer exercised through
 ** ExportAction with ReportFormat.XLSX.
 **
 ** XLSX files are ZIP archives — the simplest correctness check is that the
 ** output begins with the PK magic bytes (0x50 0x4B).
 *******************************************************************************/
class ExcelPoiBasedStreamingExportStreamerTest extends BaseTest
{

   /*******************************************************************************
    ** Exporting zero records still produces a valid (non-empty) XLSX file.
    *******************************************************************************/
   @Test
   void testExport_zeroRecords_producesValidXlsx() throws Exception
   {
      ByteArrayOutputStream out    = new ByteArrayOutputStream();
      ExportOutput          result = runExport(TestUtils.TABLE_NAME_PERSON, 0, out);

      assertNotNull(result);
      assertEquals(0, result.getRecordCount());
      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Exporting multiple records produces an XLSX whose record count matches.
    *******************************************************************************/
   @Test
   void testExport_multipleRecords_recordCountMatchesAndXlsxValid() throws Exception
   {
      insertPersons(5);

      ByteArrayOutputStream out    = new ByteArrayOutputStream();
      ExportOutput          result = runExport(TestUtils.TABLE_NAME_PERSON, 5, out);

      assertEquals(5, result.getRecordCount());
      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Exporting with a non-null title row still produces valid XLSX.
    *******************************************************************************/
   @Test
   void testExport_withTitleRow_producesValidXlsx() throws Exception
   {
      insertPersons(2);

      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      ExportInput           exportInput = buildExportInput(TestUtils.TABLE_NAME_PERSON, 2, out);
      exportInput.setTitleRow("My Report");

      ExportOutput result = new ExportAction().execute(exportInput);

      assertEquals(2, result.getRecordCount());
      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Exporting with header row disabled still produces valid XLSX.
    *******************************************************************************/
   @Test
   void testExport_withoutHeaderRow_producesValidXlsx() throws Exception
   {
      insertPersons(3);

      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      ExportInput           exportInput = buildExportInput(TestUtils.TABLE_NAME_PERSON, 3, out);
      exportInput.setIncludeHeaderRow(false);

      ExportOutput result = new ExportAction().execute(exportInput);

      assertEquals(3, result.getRecordCount());
      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Exporting with a field subset does not throw and produces valid XLSX.
    *******************************************************************************/
   @Test
   void testExport_withFieldSubset_producesValidXlsx() throws Exception
   {
      insertPersons(2);

      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      ExportInput           exportInput = buildExportInput(TestUtils.TABLE_NAME_PERSON, 2, out);
      exportInput.setFieldNames(List.of("id", "firstName"));

      ExportOutput result = new ExportAction().execute(exportInput);

      assertEquals(2, result.getRecordCount());
      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Inserts n simple person records into the memory backend.
    *******************************************************************************/
   private void insertPersons(int count) throws Exception
   {
      List<QRecord> records = new java.util.ArrayList<>();
      for(int i = 0; i < count; i++)
      {
         records.add(new QRecord()
            .withValue("firstName", "Person" + i)
            .withValue("lastName", "Last" + i));
      }
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withInputSource(QInputSource.USER)
         .withRecords(records));
   }



   /*******************************************************************************
    ** Builds an ExportInput for a given table name, limit, and output stream.
    *******************************************************************************/
   private ExportInput buildExportInput(String tableName, int limit, ByteArrayOutputStream out)
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setTableName(tableName);
      exportInput.setQueryFilter(new QQueryFilter());
      exportInput.setLimit(limit);
      exportInput.setIncludeHeaderRow(true);
      exportInput.setInputSource(QInputSource.USER);
      exportInput.setReportDestination(new ReportDestination()
         .withReportFormat(ReportFormat.XLSX)
         .withReportOutputStream(out));
      return exportInput;
   }



   /*******************************************************************************
    ** Runs an export and returns the output, writing bytes into the given stream.
    *******************************************************************************/
   private ExportOutput runExport(String tableName, int limit, ByteArrayOutputStream out) throws Exception
   {
      return new ExportAction().execute(buildExportInput(tableName, limit, out));
   }



   /*******************************************************************************
    ** XLSX = ZIP; asserts the output starts with PK magic bytes.
    *******************************************************************************/
   private void assertIsXlsx(ByteArrayOutputStream out)
   {
      byte[] bytes = out.toByteArray();
      assertThat(bytes.length).isGreaterThan(4);
      assertEquals(0x50, bytes[0] & 0xFF, "expected PK magic byte 0");
      assertEquals(0x4B, bytes[1] & 0xFF, "expected PK magic byte 1");
   }

}
