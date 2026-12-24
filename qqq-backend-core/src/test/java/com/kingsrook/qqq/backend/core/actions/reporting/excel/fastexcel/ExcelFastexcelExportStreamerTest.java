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

package com.kingsrook.qqq.backend.core.actions.reporting.excel.fastexcel;


import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Direct unit tests for ExcelFastexcelExportStreamer.
 **
 ** ExcelFastexcelExportStreamer is not currently wired into ReportFormat (the
 ** XLSX format uses the POI-based streamer), so these tests drive it directly
 ** via its public lifecycle API: start() → addRecords() → finish().
 **
 ** Output correctness is verified by checking for the XLSX/ZIP magic bytes
 ** (0x50, 0x4B).  Type-dispatch coverage (String, Number, Boolean, Date, …)
 ** is exercised so that re-enabling the streamer does not silently regress.
 *******************************************************************************/
class ExcelFastexcelExportStreamerTest extends BaseTest
{

   ///////////////////////////////////////////////////////////////////////////
   // helpers                                                               //
   ///////////////////////////////////////////////////////////////////////////

   private ExportInput buildExportInput(ByteArrayOutputStream out)
   {
      ExportInput input = new ExportInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setQueryFilter(new QQueryFilter());
      input.setIncludeHeaderRow(true);
      input.setInputSource(QInputSource.USER);
      input.setReportDestination(new ReportDestination()
         .withReportFormat(ReportFormat.XLSX)
         .withReportOutputStream(out));
      return input;
   }



   private List<QFieldMetaData> stringAndNumberFields()
   {
      return List.of(
         new QFieldMetaData("name", QFieldType.STRING).withLabel("Name"),
         new QFieldMetaData("age", QFieldType.INTEGER).withLabel("Age"));
   }



   private void assertIsXlsx(ByteArrayOutputStream out)
   {
      byte[] bytes = out.toByteArray();
      assertThat(bytes.length).isGreaterThan(0);
      assertThat(bytes[0]).isEqualTo((byte) 0x50);
      assertThat(bytes[1]).isEqualTo((byte) 0x4B);
   }



   ///////////////////////////////////////////////////////////////////////////
   // lifecycle                                                             //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** The full start→addRecords→finish lifecycle with zero records produces a
    ** non-empty, structurally valid XLSX (ZIP) file.
    *******************************************************************************/
   @Test
   void testLifecycle_zeroRecords_producesValidXlsx() throws Exception
   {
      ByteArrayOutputStream      out      = new ByteArrayOutputStream();
      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();

      streamer.start(buildExportInput(out), stringAndNumberFields(), "Sheet1", null);
      streamer.addRecords(List.of());
      streamer.finish();

      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Starting a second sheet (start() called twice) finishes the first sheet and
    ** opens a new one — the result is still a valid XLSX.
    *******************************************************************************/
   @Test
   void testLifecycle_multipleSheets_producesValidXlsx() throws Exception
   {
      ByteArrayOutputStream      out      = new ByteArrayOutputStream();
      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();

      streamer.start(buildExportInput(out), stringAndNumberFields(), "First", null);
      streamer.addRecords(List.of(new QRecord().withValue("name", "Alice").withValue("age", 30)));

      streamer.start(buildExportInput(out), stringAndNumberFields(), "Second", null);
      streamer.addRecords(List.of(new QRecord().withValue("name", "Bob").withValue("age", 25)));

      streamer.finish();

      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** A title row is written before the header when exportInput.getTitleRow() has
    ** content — finishing with a non-empty file is the minimal correctness check.
    *******************************************************************************/
   @Test
   void testStart_withTitleRow_doesNotThrow() throws Exception
   {
      ByteArrayOutputStream      out         = new ByteArrayOutputStream();
      ExportInput                exportInput = buildExportInput(out);
      exportInput.setTitleRow("My Report Title");

      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();

      assertDoesNotThrow(() ->
      {
         streamer.start(exportInput, stringAndNumberFields(), "Sheet1", null);
         streamer.addRecords(List.of());
         streamer.finish();
      });

      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** Header row is suppressed when includeHeaderRow is false.
    *******************************************************************************/
   @Test
   void testStart_withoutHeaderRow_doesNotThrow() throws Exception
   {
      ByteArrayOutputStream      out         = new ByteArrayOutputStream();
      ExportInput                exportInput = buildExportInput(out);
      exportInput.setIncludeHeaderRow(false);

      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();
      streamer.start(exportInput, stringAndNumberFields(), "Sheet1", null);
      streamer.addRecords(List.of());
      streamer.finish();

      assertIsXlsx(out);
   }



   ///////////////////////////////////////////////////////////////////////////
   // type dispatch in writeRecord                                          //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** All value type branches in writeRecord are exercised in one record so that
    ** re-enabling the streamer catches any branch that regresses.
    *******************************************************************************/
   @Test
   void testAddRecords_allValueTypes_noException() throws Exception
   {
      List<QFieldMetaData> fields = List.of(
         new QFieldMetaData("str", QFieldType.STRING).withLabel("String"),
         new QFieldMetaData("num", QFieldType.DECIMAL).withLabel("Decimal"),
         new QFieldMetaData("bool", QFieldType.BOOLEAN).withLabel("Boolean"),
         new QFieldMetaData("date", QFieldType.DATE).withLabel("Date"),
         new QFieldMetaData("dt", QFieldType.DATE_TIME).withLabel("DateTime"),
         new QFieldMetaData("inst", QFieldType.DATE_TIME).withLabel("Instant"),
         new QFieldMetaData("absent", QFieldType.STRING).withLabel("Absent"));

      QRecord record = new QRecord()
         .withValue("str", "hello")
         .withValue("num", new BigDecimal("3.14"))
         .withValue("bool", Boolean.TRUE)
         .withValue("date", LocalDate.of(2024, 1, 15))
         .withValue("dt", LocalDateTime.of(2024, 1, 15, 12, 0, 0))
         .withValue("inst", Instant.parse("2024-01-15T12:00:00Z"));
      // "absent" is intentionally omitted — exercises the null branch

      ByteArrayOutputStream      out      = new ByteArrayOutputStream();
      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();

      assertDoesNotThrow(() ->
      {
         streamer.start(buildExportInput(out), fields, "Types", null);
         streamer.addRecords(List.of(record));
         streamer.finish();
      });

      assertIsXlsx(out);
   }



   /*******************************************************************************
    ** setDisplayFormats maps DisplayFormat constants to Excel number-format strings.
    ** Verify it does not throw for valid format strings, including unknown ones.
    *******************************************************************************/
   @Test
   void testSetDisplayFormats_validFormats_noException() throws Exception
   {
      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();

      assertDoesNotThrow(() -> streamer.setDisplayFormats(Map.of(
         "price", "%,.2f",
         "count", "%d",
         "unknown", "notAFormat")));
   }



   /*******************************************************************************
    ** finish() without ever calling start() does not throw — workbook is null so
    ** the guard branch must handle it gracefully.
    *******************************************************************************/
   @Test
   void testFinish_withoutStart_doesNotThrow()
   {
      ExcelFastexcelExportStreamer streamer = new ExcelFastexcelExportStreamer();
      assertDoesNotThrow(streamer::finish);
   }

}
