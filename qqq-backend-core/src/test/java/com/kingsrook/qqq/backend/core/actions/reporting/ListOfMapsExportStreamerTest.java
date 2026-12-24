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

package com.kingsrook.qqq.backend.core.actions.reporting;


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QReportingException;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for ListOfMapsExportStreamer.
 **
 ** NOTE: this class uses static state (rows, headers, currentSheetLabel).
 ** reset() is therefore MANDATORY in @BeforeEach/@AfterEach.
 *******************************************************************************/
class ListOfMapsExportStreamerTest extends BaseTest
{
   private static final List<QFieldMetaData> FIELDS = List.of(
      new QFieldMetaData("firstName", QFieldType.STRING).withLabel("First Name"),
      new QFieldMetaData("lastName", QFieldType.STRING).withLabel("Last Name")
   );



   /*******************************************************************************
    ** Reset static state before and after each test to prevent bleed-through.
    *******************************************************************************/
   @BeforeEach
   @AfterEach
   void resetStreamer()
   {
      ListOfMapsExportStreamer.reset();
   }



   /*******************************************************************************
    ** reset() clears all accumulated rows so that getList returns null.
    *******************************************************************************/
   @Test
   void testReset_clearsState()
   {
      assertNull(ListOfMapsExportStreamer.getList("sheet1"),
         "getList should return null for a sheet that was never started");
   }



   /*******************************************************************************
    ** After start(), getList returns an empty list; after addRecords(), the values
    ** are accessible by the header label.
    *******************************************************************************/
   @Test
   void testAddRecords_rowsAccessibleByHeaderLabel() throws QReportingException
   {
      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();

      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(true);
      streamer.start(exportInput, FIELDS, "mySheet", null);

      QRecord record = new QRecord()
         .withValue("firstName", "Alice")
         .withValue("lastName", "Smith");
      streamer.addRecords(List.of(record));
      streamer.finish();

      List<Map<String, String>> rows = ListOfMapsExportStreamer.getList("mySheet");
      assertNotNull(rows);
      assertEquals(1, rows.size());
      assertEquals("Alice", rows.get(0).get("First Name"));
      assertEquals("Smith", rows.get(0).get("Last Name"));
   }



   /*******************************************************************************
    ** Multiple records in a single addRecords call should all be accumulated.
    *******************************************************************************/
   @Test
   void testAddRecords_multipleRecords_allAccumulated() throws QReportingException
   {
      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();

      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(true);
      streamer.start(exportInput, FIELDS, "people", null);

      streamer.addRecords(List.of(
         new QRecord().withValue("firstName", "Bob").withValue("lastName", "Jones"),
         new QRecord().withValue("firstName", "Carol").withValue("lastName", "White")
      ));

      assertEquals(2, ListOfMapsExportStreamer.getList("people").size());
   }



   /*******************************************************************************
    ** addTotalsRow appends to the current sheet like a regular record.
    *******************************************************************************/
   @Test
   void testAddTotalsRow_appendsToCurrentSheet() throws QReportingException
   {
      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();

      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(true);
      streamer.start(exportInput, FIELDS, "totalsSheet", null);

      streamer.addRecords(List.of(new QRecord().withValue("firstName", "Dave").withValue("lastName", "Black")));
      streamer.addTotalsRow(new QRecord().withValue("firstName", "Total").withValue("lastName", ""));
      streamer.finish();

      List<Map<String, String>> rows = ListOfMapsExportStreamer.getList("totalsSheet");
      assertEquals(2, rows.size());
      assertEquals("Total", rows.get(1).get("First Name"));
   }



   /*******************************************************************************
    ** When includeHeaderRow is false, addRecords should still work but getList
    ** will raise a NullPointerException because headers are not populated.
    ** This edge case documents the "headers required for column mapping" contract.
    *******************************************************************************/
   @Test
   void testStart_withoutHeaderRow_noHeadersPresent() throws QReportingException
   {
      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();

      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(false);
      streamer.start(exportInput, FIELDS, "noHeaderSheet", null);

      List<Map<String, String>> rows = ListOfMapsExportStreamer.getList("noHeaderSheet");
      assertNotNull(rows);
      assertThat(rows).isEmpty();
   }



   /*******************************************************************************
    ** Two sequential start() calls on separate sheets should produce independent
    ** row lists accessible by their respective labels.
    *******************************************************************************/
   @Test
   void testMultipleSheets_independentState() throws QReportingException
   {
      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();

      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(true);

      streamer.start(exportInput, FIELDS, "sheet1", null);
      streamer.addRecords(List.of(new QRecord().withValue("firstName", "X").withValue("lastName", "Y")));
      streamer.finish();

      streamer.start(exportInput, FIELDS, "sheet2", null);
      streamer.addRecords(List.of(
         new QRecord().withValue("firstName", "A").withValue("lastName", "B"),
         new QRecord().withValue("firstName", "C").withValue("lastName", "D")
      ));
      streamer.finish();

      assertEquals(1, ListOfMapsExportStreamer.getList("sheet1").size());
      assertEquals(2, ListOfMapsExportStreamer.getList("sheet2").size());
   }

}
