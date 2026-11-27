/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.reporting.excel.poi;


import java.io.IOException;
import java.io.StringWriter;
import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for StreamedSheetWriter
 *******************************************************************************/
class StreamedSheetWriterTest extends BaseTest
{

   /*******************************************************************************
    ** Physical row/column addresses outside the XLSX worksheet are rejected (#465).
    *******************************************************************************/
   @Test
   void testWorksheetBounds() throws IOException
   {
      StringWriter        stringWriter = new StringWriter();
      StreamedSheetWriter sheetWriter  = new StreamedSheetWriter(stringWriter);

      sheetWriter.insertRow(StreamedSheetWriter.MAX_ROWS - 1);
      sheetWriter.createCell(StreamedSheetWriter.MAX_COLUMNS - 1, "last", -1);
      sheetWriter.endRow();
      assertThat(stringWriter.toString()).contains("r=\"1048576\"").contains("XFD1048576");

      assertThrows(IOException.class, () -> sheetWriter.insertRow(StreamedSheetWriter.MAX_ROWS));
      assertThrows(IOException.class, () -> sheetWriter.insertRow(-1));

      sheetWriter.insertRow(0);
      assertThrows(IOException.class, () -> sheetWriter.createCell(StreamedSheetWriter.MAX_COLUMNS, "too far", -1));
      assertThrows(IOException.class, () -> sheetWriter.createCell(StreamedSheetWriter.MAX_COLUMNS, 1.0, -1));
      assertThrows(IOException.class, () -> sheetWriter.createCell(-1, true, -1));
   }

}
