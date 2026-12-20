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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit test for ListOfMapsExportStreamer
 *******************************************************************************/
class ListOfMapsExportStreamerTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      ListOfMapsExportStreamer.reset();
   }



   /*******************************************************************************
    ** Rows are keyed by field label - with or without a header row (#489).
    *******************************************************************************/
   @ParameterizedTest
   @ValueSource(booleans = { true, false })
   void testRowsWithAndWithoutHeader(boolean includeHeaderRow) throws QReportingException
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setIncludeHeaderRow(includeHeaderRow);

      ListOfMapsExportStreamer streamer = new ListOfMapsExportStreamer();
      streamer.start(exportInput, List.of(
         new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"),
         new QFieldMetaData("firstName", QFieldType.STRING).withLabel("First Name")), "people", null);
      streamer.addRecords(List.of(new QRecord().withValue("id", 1).withValue("firstName", "Darin")));
      streamer.finish();

      assertEquals(List.of(Map.of("Id", "1", "First Name", "Darin")), ListOfMapsExportStreamer.getList("people"));
   }

}
