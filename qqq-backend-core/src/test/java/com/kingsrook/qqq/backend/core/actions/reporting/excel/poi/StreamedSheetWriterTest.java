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


import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for StreamedSheetWriter — focused on cleanseValue() and the
 ** low-level XML-writing methods that do not require a POI workbook context.
 *******************************************************************************/
class StreamedSheetWriterTest
{

   ///////////////////////////////////////////////////////////////////////////
   // cleanseValue — null                                                   //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** cleanseValue(null) must return null, not throw.
    *******************************************************************************/
   @Test
   void testCleanseValue_null_returnsNull()
   {
      assertNull(StreamedSheetWriter.cleanseValue(null));
   }



   /*******************************************************************************
    ** A string with no special XML characters is returned unchanged.
    *******************************************************************************/
   @Test
   void testCleanseValue_plainString_returnedUnchanged()
   {
      assertEquals("Hello World 123", StreamedSheetWriter.cleanseValue("Hello World 123"));
   }



   ///////////////////////////////////////////////////////////////////////////
   // cleanseValue — XML entity escaping                                    //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Ampersand must be escaped to &amp;
    *******************************************************************************/
   @Test
   void testCleanseValue_ampersand_escapedToAmpAmp()
   {
      assertEquals("a&amp;b", StreamedSheetWriter.cleanseValue("a&b"));
   }



   /*******************************************************************************
    ** Less-than must be escaped to &lt;
    *******************************************************************************/
   @Test
   void testCleanseValue_lessThan_escapedToLt()
   {
      assertEquals("a&lt;b", StreamedSheetWriter.cleanseValue("a<b"));
   }



   /*******************************************************************************
    ** Greater-than must be escaped to &gt;
    *******************************************************************************/
   @Test
   void testCleanseValue_greaterThan_escapedToGt()
   {
      assertEquals("a&gt;b", StreamedSheetWriter.cleanseValue("a>b"));
   }



   /*******************************************************************************
    ** Single-quote must be escaped to &apos;
    *******************************************************************************/
   @Test
   void testCleanseValue_singleQuote_escapedToApos()
   {
      assertEquals("it&apos;s", StreamedSheetWriter.cleanseValue("it's"));
   }



   /*******************************************************************************
    ** Double-quote must be escaped to &quot;
    *******************************************************************************/
   @Test
   void testCleanseValue_doubleQuote_escapedToQuot()
   {
      assertEquals("say &quot;hello&quot;", StreamedSheetWriter.cleanseValue("say \"hello\""));
   }



   /*******************************************************************************
    ** Control characters below 0x20 (except tab=0x09 and newline=0x0A) must be
    ** replaced with a space so the XML remains well-formed.
    *******************************************************************************/
   @Test
   void testCleanseValue_controlCharactersReplacedWithSpace()
   {
      String input  = "a\u0001b\u001fc";
      String result = StreamedSheetWriter.cleanseValue(input);
      assertEquals("a b c", result);
   }



   /*******************************************************************************
    ** Tab (0x09) and newline (0x0A) are explicitly permitted by the XML spec and
    ** must pass through unchanged.
    *******************************************************************************/
   @Test
   void testCleanseValue_tabAndNewlinePassThrough()
   {
      String input  = "a\tb\nc";
      String result = StreamedSheetWriter.cleanseValue(input);
      assertEquals("a\tb\nc", result);
   }



   /*******************************************************************************
    ** A string containing all five XML entities is fully escaped in one pass.
    *******************************************************************************/
   @Test
   void testCleanseValue_allEntitiesInOneString_allEscaped()
   {
      String input    = "<tag attr=\"val\" key='x'>&text;</tag>";
      String result   = StreamedSheetWriter.cleanseValue(input);
      assertThat(result)
         .contains("&lt;")
         .contains("&gt;")
         .contains("&amp;")
         .contains("&quot;")
         .contains("&apos;");
   }



   ///////////////////////////////////////////////////////////////////////////
   // beginSheet / endSheet XML structure                                   //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** beginSheet without a style customizer still writes the required XML prologue.
    *******************************************************************************/
   @Test
   void testBeginSheet_noStyleCustomizer_writesXmlHeader() throws Exception
   {
      StringWriter          sw     = new StringWriter();
      StreamedSheetWriter   writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);

      String xml = sw.toString();
      assertThat(xml)
         .contains("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
         .contains("<sheetData>");
   }



   /*******************************************************************************
    ** endSheet without a style customizer closes the sheetData and worksheet tags.
    *******************************************************************************/
   @Test
   void testEndSheet_noStyleCustomizer_closesWorksheet() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.endSheet(null, null);

      String xml = sw.toString();
      assertThat(xml)
         .contains("</sheetData>")
         .contains("</worksheet>");
   }



   ///////////////////////////////////////////////////////////////////////////
   // insertRow / endRow / createCell                                       //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** A round-trip row-write produces a <row> element with the 1-based r attribute
    ** and a <c> child with the correct value.
    *******************************************************************************/
   @Test
   void testInsertRowAndCreateCell_producesCorrectXml() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, "hello");
      writer.endRow();
      writer.endSheet(null, null);

      String xml = sw.toString();
      assertThat(xml)
         .contains("<row r=\"1\">")
         .contains("hello")
         .contains("</row>");
   }



   /*******************************************************************************
    ** createCell with a double value writes a numeric cell (t="n").
    *******************************************************************************/
   @Test
   void testCreateCell_doubleValue_writesNumericCell() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, 3.14);
      writer.endRow();

      String xml = sw.toString();
      assertThat(xml)
         .contains("t=\"n\"")
         .contains("3.14");
   }



   /*******************************************************************************
    ** createCell with a Boolean true writes a boolean cell (t="b") with value 1.
    *******************************************************************************/
   @Test
   void testCreateCell_booleanTrue_writesBooleanCell() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, Boolean.TRUE);
      writer.endRow();

      String xml = sw.toString();
      assertThat(xml)
         .contains("t=\"b\"")
         .contains("<v>1</v>");
   }



   /*******************************************************************************
    ** createCell with a Boolean false writes a boolean cell with value 0.
    *******************************************************************************/
   @Test
   void testCreateCell_booleanFalse_writesBooleanCell() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, Boolean.FALSE);
      writer.endRow();

      String xml = sw.toString();
      assertThat(xml)
         .contains("t=\"b\"")
         .contains("<v>0</v>");
   }



   /*******************************************************************************
    ** createCell with a null Boolean writes an empty boolean cell (no <v> child).
    *******************************************************************************/
   @Test
   void testCreateCell_nullBoolean_writesBooleanCellWithNoValue() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, (Boolean) null);
      writer.endRow();

      String xml = sw.toString();
      assertThat(xml).contains("t=\"b\"");
      assertThat(xml).doesNotContain("<v>");
   }



   /*******************************************************************************
    ** A string value containing an XML special character is cleanly embedded in
    ** the generated inlineStr cell element.
    *******************************************************************************/
   @Test
   void testCreateCell_stringWithXmlEntities_embeddedEscaped() throws Exception
   {
      StringWriter        sw     = new StringWriter();
      StreamedSheetWriter writer = new StreamedSheetWriter(sw);

      writer.beginSheet(null, null);
      writer.insertRow(0);
      writer.createCell(0, "cats & dogs");
      writer.endRow();

      String xml = sw.toString();
      assertThat(xml).contains("cats &amp; dogs");
   }

}
