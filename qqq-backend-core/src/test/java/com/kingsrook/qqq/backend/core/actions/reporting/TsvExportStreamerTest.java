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
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for TsvExportStreamer — header writing, tab-delimited records,
 ** totals row, and title row ordering.
 *******************************************************************************/
class TsvExportStreamerTest extends BaseTest
{

   /*******************************************************************************
    ** Header row contains each column label separated by tabs.
    *******************************************************************************/
   @Test
   void testStart_withHeaderRow_writesTabDelimitedLabels() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("name", QFieldType.STRING).withLabel("Name")
      );

      streamer.start(buildExportInput(out, true, null), fields, "sheet1", null);

      String output = out.toString(StandardCharsets.UTF_8);
      assertThat(output).contains("Id");
      assertThat(output).contains("Name");
      assertThat(output).contains("\t");
   }



   /*******************************************************************************
    ** When includeHeaderRow is false, no header is written.
    *******************************************************************************/
   @Test
   void testStart_withoutHeaderRow_noHeaderWritten() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));

      streamer.start(buildExportInput(out, false, null), fields, "sheet1", null);

      assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("Id");
   }



   /*******************************************************************************
    ** Title row appears before the header when set.
    *******************************************************************************/
   @Test
   void testStart_withTitleRow_titlePrecedesHeader() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));

      streamer.start(buildExportInput(out, true, "My TSV Title"), fields, "sheet1", null);

      String content   = out.toString(StandardCharsets.UTF_8);
      int    titlePos  = content.indexOf("My TSV Title");
      int    headerPos = content.indexOf("Id");
      assertThat(titlePos).isGreaterThanOrEqualTo(0);
      assertThat(titlePos).isLessThan(headerPos);
   }



   /*******************************************************************************
    ** Titles and headers containing tabs and line breaks are escaped (as data is),
    ** so they can't add records or columns (#471).
    *******************************************************************************/
   @Test
   void testTitleAndHeadersAreEscaped() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields = List.of(
         new QFieldMetaData("a", QFieldType.STRING).withLabel("Tab\there"),
         new QFieldMetaData("b", QFieldType.STRING).withLabel("Two\nLines"));

      streamer.start(buildExportInput(out, true, "Title\twith\r\nbreaks"), fields, "sheet1", null);

      String[] lines = out.toString(StandardCharsets.UTF_8).split("\n", -1);
      assertThat(lines).hasSize(3);
      assertThat(lines[0]).isEqualTo("Title\\twith\\r\\nbreaks");
      assertThat(lines[1].split("\t", -1)).containsExactly("Tab\\there", "Two\\nLines");
   }



   /*******************************************************************************
    ** addRecords writes each record as a line; values appear in output.
    *******************************************************************************/
   @Test
   void testAddRecords_writesRecordValues() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("name", QFieldType.STRING).withLabel("Name")
      );
      ExportInput exportInput = buildExportInputWithTable(out, false, null);

      streamer.start(exportInput, fields, "sheet1", null);
      streamer.addRecords(List.of(
         new QRecord().withValue("id", 1).withValue("name", "Alice"),
         new QRecord().withValue("id", 2).withValue("name", "Bob")
      ));

      String content = out.toString(StandardCharsets.UTF_8);
      assertThat(content).contains("Alice");
      assertThat(content).contains("Bob");
   }



   /*******************************************************************************
    ** addRecords with an empty list produces no output and does not throw.
    *******************************************************************************/
   @Test
   void testAddRecords_emptyList_noExceptionNoOutput() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));
      ExportInput          input    = buildExportInputWithTable(out, false, null);

      streamer.start(input, fields, "sheet1", null);
      streamer.addRecords(List.of());

      assertThat(out.toString(StandardCharsets.UTF_8)).isEmpty();
   }



   /*******************************************************************************
    ** addTotalsRow uses the same write path and produces output.
    *******************************************************************************/
   @Test
   void testAddTotalsRow_writesRow() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("total", QFieldType.INTEGER).withLabel("Total")
      );

      streamer.start(buildExportInputWithTable(out, false, null), fields, "sheet1", null);
      streamer.addTotalsRow(new QRecord().withValue("id", null).withValue("total", 42));

      assertThat(out.toString(StandardCharsets.UTF_8)).contains("42");
   }



   /*******************************************************************************
    ** finish() is a no-op and must not throw.
    *******************************************************************************/
   @Test
   void testFinish_noException() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"));

      streamer.start(buildExportInputWithTable(out, false, null), fields, "sheet1", null);
      streamer.finish();
   }



   /*******************************************************************************
    ** Multiple columns have exactly (fieldCount - 1) tab characters on the header line.
    *******************************************************************************/
   @Test
   void testStart_threeFields_twoTabsInHeaderLine() throws Exception
   {
      ByteArrayOutputStream out      = new ByteArrayOutputStream();
      TsvExportStreamer     streamer = new TsvExportStreamer();
      List<QFieldMetaData> fields   = List.of(
         new QFieldMetaData("a", QFieldType.STRING).withLabel("Alpha"),
         new QFieldMetaData("b", QFieldType.STRING).withLabel("Beta"),
         new QFieldMetaData("c", QFieldType.STRING).withLabel("Gamma")
      );

      streamer.start(buildExportInput(out, true, null), fields, "sheet1", null);

      String firstLine = out.toString(StandardCharsets.UTF_8).lines().findFirst().orElse("");
      long   tabCount  = firstLine.chars().filter(ch -> ch == '\t').count();
      assertThat(tabCount).isEqualTo(2);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private ExportInput buildExportInput(ByteArrayOutputStream out, boolean includeHeader, String titleRow)
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(includeHeader);
      exportInput.setTitleRow(titleRow);
      exportInput.setReportDestination(new ReportDestination()
         .withReportFormat(ReportFormat.TSV)
         .withReportOutputStream(out));
      return exportInput;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private ExportInput buildExportInputWithTable(ByteArrayOutputStream out, boolean includeHeader, String titleRow)
   {
      ExportInput exportInput = buildExportInput(out, includeHeader, titleRow);
      exportInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      return exportInput;
   }

}
