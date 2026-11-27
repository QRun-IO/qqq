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

package com.kingsrook.qqq.backend.core.actions.reporting.excel.fastexcel;


import java.io.ByteArrayOutputStream;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QReportingException;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.utils.ExceptionUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for ExcelFastexcelExportStreamer
 *******************************************************************************/
class ExcelFastexcelExportStreamerTest extends BaseTest
{

   /*******************************************************************************
    ** An error writing the title/header keeps its underlying cause (#468).
    *******************************************************************************/
   @Test
   void testHeaderErrorKeepsCause()
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setTitleRow("A Title");
      exportInput.setReportDestination(new ReportDestination().withReportFormat(ReportFormat.XLSX).withReportOutputStream(new ByteArrayOutputStream()));

      //////////////////////////////////////////////////////////////////////////////
      // a title over zero columns makes an invalid (merged) range in the writer //
      //////////////////////////////////////////////////////////////////////////////
      QReportingException exception = assertThrows(QReportingException.class, () -> new ExcelFastexcelExportStreamer().start(exportInput, List.of(), "Sheet", null));
      Throwable           rootCause = ExceptionUtils.getRootException(exception);
      assertThat(rootCause).isNotInstanceOf(QReportingException.class);
      assertThat(exception.getCause()).isInstanceOf(QReportingException.class);
      assertThat(exception.getCause().getCause()).isNotNull();
   }

}
