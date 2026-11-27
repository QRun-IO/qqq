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


package com.kingsrook.qqq.backend.core.model.actions.reporting;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for ReportFormat
 *******************************************************************************/
class ReportFormatTest extends BaseTest
{

   /*******************************************************************************
    ** fromString keeps resolving every format (Java/process callers rely on it);
    ** fromFileFormatString only resolves formats that produce a file (#490).
    *******************************************************************************/
   @Test
   void testFileFormatParsing() throws QUserFacingException
   {
      assertEquals(ReportFormat.LIST_OF_MAPS, ReportFormat.fromString("LIST_OF_MAPS"));
      assertEquals(ReportFormat.LIST_OF_MAPS, ReportFormat.fromString("list_of_maps"));

      for(ReportFormat format : new ReportFormat[] { ReportFormat.XLSX, ReportFormat.JSON, ReportFormat.CSV, ReportFormat.TSV })
      {
         assertTrue(format.getIsFileFormat(), format.name());
         assertEquals(format, ReportFormat.fromFileFormatString(format.name()));
         assertEquals(format, ReportFormat.fromFileFormatString(format.name().toLowerCase()));
      }

      assertFalse(ReportFormat.LIST_OF_MAPS.getIsFileFormat());
      assertThatThrownBy(() -> ReportFormat.fromFileFormatString("LIST_OF_MAPS")).isInstanceOf(QUserFacingException.class).hasMessage("Unsupported report format: LIST_OF_MAPS.");
      assertThatThrownBy(() -> ReportFormat.fromFileFormatString("list_of_maps")).isInstanceOf(QUserFacingException.class).hasMessage("Unsupported report format: list_of_maps.");
      assertThatThrownBy(() -> ReportFormat.fromFileFormatString("pdf")).isInstanceOf(QUserFacingException.class).hasMessage("Unsupported report format: pdf.");
      assertThatThrownBy(() -> ReportFormat.fromFileFormatString(null)).isInstanceOf(QUserFacingException.class).hasMessage("Report format was not specified.");
      assertThatThrownBy(() -> ReportFormat.fromFileFormatString(" ")).isInstanceOf(QUserFacingException.class).hasMessage("Report format was not specified.");
   }
}
