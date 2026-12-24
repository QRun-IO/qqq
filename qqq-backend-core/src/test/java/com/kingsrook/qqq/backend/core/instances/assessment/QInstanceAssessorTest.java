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

package com.kingsrook.qqq.backend.core.instances.assessment;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit tests for QInstanceAssessor — summary formatting, exit codes, and
 ** error/warning/suggestion accumulation.
 *******************************************************************************/
class QInstanceAssessorTest extends BaseTest
{

   /*******************************************************************************
    ** No errors → summary contains "no errors" message, exit code is 0.
    *******************************************************************************/
   @Test
   void testGetSummary_noErrors_passMessage()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());

      String summary = assessor.getSummary();

      assertThat(summary).contains("no errors");
      assertEquals(0, assessor.getExitCode());
   }



   /*******************************************************************************
    ** One error → singular "error" wording, exit code is 1.
    *******************************************************************************/
   @Test
   void testGetSummary_singleError_singularWordingAndExitCode1()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());
      assessor.addError("backend X is missing");

      String summary = assessor.getSummary();

      assertThat(summary).containsIgnoringCase("1 error");
      assertThat(summary).contains("backend X is missing");
      assertEquals(1, assessor.getExitCode());
   }



   /*******************************************************************************
    ** Two errors → plural "errors" wording; both messages appear.
    *******************************************************************************/
   @Test
   void testGetSummary_multipleErrors_pluralWording()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());
      assessor.addError("error one");
      assessor.addError("error two");

      String summary = assessor.getSummary();

      assertThat(summary).containsIgnoringCase("errors");
      assertThat(summary).contains("error one");
      assertThat(summary).contains("error two");
   }



   /*******************************************************************************
    ** addError(String, Exception) appends the exception message after a colon.
    *******************************************************************************/
   @Test
   void testAddError_withException_appendsExceptionMessage()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());
      assessor.addError("validation failed", new RuntimeException("bad value"));

      assertThat(assessor.getErrors()).hasSize(1);
      assertThat(assessor.getErrors().get(0)).contains("validation failed").contains("bad value");
   }



   /*******************************************************************************
    ** Warnings appear in their own section; no-warning state has no warnings section.
    *******************************************************************************/
   @Test
   void testGetSummary_warningsSection_appearsOnlyWhenPresent()
   {
      QInstanceAssessor noWarnings = new QInstanceAssessor(QContext.getQInstance());
      assertThat(noWarnings.getSummary()).doesNotContain("warning");

      QInstanceAssessor withWarning = new QInstanceAssessor(QContext.getQInstance());
      withWarning.addWarning("possible performance issue");

      assertThat(withWarning.getSummary()).contains("warning").contains("possible performance issue");
   }



   /*******************************************************************************
    ** Suggestions appear in their own section and include the suggestion text.
    *******************************************************************************/
   @Test
   void testGetSummary_suggestionsSection_appearsWhenPresent()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());
      assessor.addSuggestion("Consider adding an index on column foo");

      String summary = assessor.getSummary();

      assertThat(summary).contains("suggested");
      assertThat(summary).contains("Consider adding an index");
   }



   /*******************************************************************************
    ** getExitCode() → 0 when only warnings exist (no errors).
    *******************************************************************************/
   @Test
   void testGetExitCode_onlyWarnings_returns0()
   {
      QInstanceAssessor assessor = new QInstanceAssessor(QContext.getQInstance());
      assessor.addWarning("slow query detected");

      assertEquals(0, assessor.getExitCode());
   }



   /*******************************************************************************
    ** getInstance() returns the QInstance passed to the constructor.
    *******************************************************************************/
   @Test
   void testGetInstance_returnsConstructorArgument()
   {
      var qInstance = QContext.getQInstance();
      QInstanceAssessor assessor = new QInstanceAssessor(qInstance);

      assertEquals(qInstance, assessor.getInstance());
   }

}
