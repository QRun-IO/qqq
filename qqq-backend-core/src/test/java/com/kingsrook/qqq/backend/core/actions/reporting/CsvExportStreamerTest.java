/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.backend.core.actions.reporting;


import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for CsvExportStreamer — header writing, record streaming,
 ** title row, and special-character escaping.
 *******************************************************************************/
class CsvExportStreamerTest extends BaseTest
{

   /*******************************************************************************
    ** Header row is written when includeHeaderRow is true.
    *******************************************************************************/
   @Test
   void testStart_withHeaderRow_writesColumnLabels() throws Exception
   {
      ByteArrayOutputStream out           = new ByteArrayOutputStream();
      CsvExportStreamer     streamer       = new CsvExportStreamer();
      ExportInput           exportInput   = buildExportInput(out, true, null);
      List<QFieldMetaData>  fields        = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("name", QFieldType.STRING).withLabel("Name")
      );

      streamer.start(exportInput, fields, "label", null);

      String csv = out.toString(StandardCharsets.UTF_8);
      assertThat(csv).contains("\"Id\"");
      assertThat(csv).contains("\"Name\"");
   }



   /*******************************************************************************
    ** No header row is written when includeHeaderRow is false.
    *******************************************************************************/
   @Test
   void testStart_withoutHeaderRow_noHeaderLine() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      ExportInput           exportInput = buildExportInput(out, false, null);
      List<QFieldMetaData>  fields      = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));

      streamer.start(exportInput, fields, "label", null);

      String csv = out.toString(StandardCharsets.UTF_8);
      assertThat(csv).doesNotContain("\"Id\"");
   }



   /*******************************************************************************
    ** Title row is written before the header when titleRow is set.
    *******************************************************************************/
   @Test
   void testStart_withTitleRow_titleAppearsFirst() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      ExportInput           exportInput = buildExportInput(out, true, "My Report Title");
      List<QFieldMetaData>  fields      = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));

      streamer.start(exportInput, fields, "label", null);

      String csv = out.toString(StandardCharsets.UTF_8);
      int titlePos  = csv.indexOf("My Report Title");
      int headerPos = csv.indexOf("\"Id\"");
      assertThat(titlePos).isGreaterThanOrEqualTo(0);
      assertThat(titlePos).isLessThan(headerPos);
   }



   /*******************************************************************************
    ** Titles and headers with delimiters, quotes and line feeds are written as
    ** single quoted cells (as data is), so they can't break record structure (#471).
    *******************************************************************************/
   @Test
   void testTitleAndHeadersAreEscaped() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      CsvExportStreamer     streamer = new CsvExportStreamer();
      List<QFieldMetaData> fields = List.of(
         new QFieldMetaData("a", QFieldType.STRING).withLabel("Say \"Hi\", Bob"),
         new QFieldMetaData("b", QFieldType.STRING).withLabel("Two\nLines"));

      streamer.start(buildExportInput(out, true, "Sales, \"Q1\"\nDraft"), fields, "label", null);

      String[] lines = out.toString(StandardCharsets.UTF_8).split("\n", -1);
      assertThat(lines[0]).isEqualTo("\"Sales, \"\"Q1\"\" Draft\"");
      assertThat(lines[1]).isEqualTo("\"Say \"\"Hi\"\", Bob\",\"Two Lines\"");
      assertThat(lines).hasSize(3);
   }



   /*******************************************************************************
    ** addRecords writes each record as a CSV row after start.
    *******************************************************************************/
   @Test
   void testAddRecords_writesRows() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      List<QFieldMetaData>  fields      = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("name", QFieldType.STRING).withLabel("Name")
      );
      ExportInput exportInput = buildExportInputWithTable(out, true, null);

      streamer.start(exportInput, fields, "label", null);
      streamer.addRecords(List.of(
         new QRecord().withValue("id", 1).withValue("name", "Alice"),
         new QRecord().withValue("id", 2).withValue("name", "Bob")
      ));

      String csv = out.toString(StandardCharsets.UTF_8);
      assertThat(csv).contains("Alice");
      assertThat(csv).contains("Bob");
   }



   /*******************************************************************************
    ** addRecords with empty list writes nothing extra.
    *******************************************************************************/
   @Test
   void testAddRecords_emptyList_noException() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      List<QFieldMetaData>  fields      = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));
      ExportInput           exportInput = buildExportInputWithTable(out, false, null);

      streamer.start(exportInput, fields, "label", null);
      streamer.addRecords(List.of());

      String csv = out.toString(StandardCharsets.UTF_8);
      assertThat(csv).isEmpty();
   }



   /*******************************************************************************
    ** addTotalsRow delegates to the same write path and produces CSV output.
    *******************************************************************************/
   @Test
   void testAddTotalsRow_writesRow() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      List<QFieldMetaData>  fields      = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("total", QFieldType.INTEGER).withLabel("Total")
      );
      ExportInput exportInput = buildExportInputWithTable(out, false, null);

      streamer.start(exportInput, fields, "label", null);
      streamer.addTotalsRow(new QRecord().withValue("id", null).withValue("total", 999));

      String csv = out.toString(StandardCharsets.UTF_8);
      assertThat(csv).contains("999");
   }



   /*******************************************************************************
    ** finish() is a no-op and must not throw.
    *******************************************************************************/
   @Test
   void testFinish_noException() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      List<QFieldMetaData>  fields      = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));
      ExportInput           exportInput = buildExportInputWithTable(out, false, null);

      streamer.start(exportInput, fields, "label", null);
      streamer.finish();
   }



   /*******************************************************************************
    ** Multiple columns have their labels comma-separated in the header.
    *******************************************************************************/
   @Test
   void testStart_multipleFields_commaDelimitedHeader() throws Exception
   {
      ByteArrayOutputStream out         = new ByteArrayOutputStream();
      CsvExportStreamer     streamer     = new CsvExportStreamer();
      List<QFieldMetaData>  fields      = List.of(
         new QFieldMetaData("a", QFieldType.STRING).withLabel("Alpha"),
         new QFieldMetaData("b", QFieldType.STRING).withLabel("Beta"),
         new QFieldMetaData("c", QFieldType.STRING).withLabel("Gamma")
      );
      ExportInput exportInput = buildExportInput(out, true, null);

      streamer.start(exportInput, fields, "label", null);

      String firstLine = out.toString(StandardCharsets.UTF_8).lines().findFirst().orElse("");
      assertThat(firstLine).contains(",");
      assertThat(firstLine).contains("\"Alpha\"");
      assertThat(firstLine).contains("\"Beta\"");
      assertThat(firstLine).contains("\"Gamma\"");
   }



   /*******************************************************************************
    ** Builds a minimal ExportInput without a QTableMetaData (for header-only tests).
    *******************************************************************************/
   private ExportInput buildExportInput(ByteArrayOutputStream out, boolean includeHeader, String titleRow)
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(includeHeader);
      exportInput.setTitleRow(titleRow);
      exportInput.setReportDestination(new ReportDestination()
         .withReportFormat(ReportFormat.CSV)
         .withReportOutputStream(out));
      return exportInput;
   }



   /*******************************************************************************
    ** Builds an ExportInput wired to the TestUtils "person" table so record writes work.
    *******************************************************************************/
   private ExportInput buildExportInputWithTable(ByteArrayOutputStream out, boolean includeHeader, String titleRow)
   {
      ExportInput exportInput = buildExportInput(out, includeHeader, titleRow);
      exportInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      return exportInput;
   }

}
