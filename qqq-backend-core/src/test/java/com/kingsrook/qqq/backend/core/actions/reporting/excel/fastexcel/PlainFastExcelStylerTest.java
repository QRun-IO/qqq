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

package com.kingsrook.qqq.backend.core.actions.reporting.excel.fastexcel;


import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Unit tests for PlainFastExcelStyler.
 **
 ** PlainFastExcelStyler is a no-op implementation of FastExcelStylerInterface.
 ** Each interface method is a no-op default; the class overrides styleHeaderRow
 ** to delegate back to the interface default (preserving JaCoCo coverage entry).
 *******************************************************************************/
class PlainFastExcelStylerTest
{

   /*******************************************************************************
    ** PlainFastExcelStyler must implement FastExcelStylerInterface.
    *******************************************************************************/
   @Test
   void testPlainFastExcelStyler_implementsInterface()
   {
      assertThat(new PlainFastExcelStyler()).isInstanceOf(FastExcelStylerInterface.class);
   }



   /*******************************************************************************
    ** styleHeaderRow with a null StyleSetter must not throw.
    ** (The default implementation ignores the argument.)
    *******************************************************************************/
   @Test
   void testStyleHeaderRow_nullArg_noException()
   {
      PlainFastExcelStyler styler = new PlainFastExcelStyler();
      assertDoesNotThrow(() -> styler.styleHeaderRow(null));
   }



   /*******************************************************************************
    ** styleTitleRow delegates to the interface default and must not throw.
    *******************************************************************************/
   @Test
   void testStyleTitleRow_nullArg_noException()
   {
      PlainFastExcelStyler styler = new PlainFastExcelStyler();
      assertDoesNotThrow(() -> styler.styleTitleRow(null));
   }



   /*******************************************************************************
    ** styleTotalsRow delegates to the interface default and must not throw.
    *******************************************************************************/
   @Test
   void testStyleTotalsRow_nullArg_noException()
   {
      PlainFastExcelStyler styler = new PlainFastExcelStyler();
      assertDoesNotThrow(() -> styler.styleTotalsRow(null));
   }



   /*******************************************************************************
    ** Calling all three style methods in sequence must not throw.
    *******************************************************************************/
   @Test
   void testAllStyleMethods_sequence_noException()
   {
      PlainFastExcelStyler styler = new PlainFastExcelStyler();
      assertDoesNotThrow(() ->
      {
         styler.styleTitleRow(null);
         styler.styleHeaderRow(null);
         styler.styleTotalsRow(null);
      });
   }

}
