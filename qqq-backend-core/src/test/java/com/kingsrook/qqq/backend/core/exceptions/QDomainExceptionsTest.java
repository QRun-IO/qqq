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

package com.kingsrook.qqq.backend.core.exceptions;


import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** IS-A and constructor contracts for domain-specific exception types not covered
 ** by QExceptionHierarchyTest:
 **
 ** QCodeException, QFormulaException, QReportingException,
 ** QModuleDispatchException, QInstanceValidationException,
 ** QValueException, AccessTokenException.
 *******************************************************************************/
class QDomainExceptionsTest
{

   // ─── QCodeException ───────────────────────────────────────────────────────


   /*******************************************************************************
    ** QCodeException is a QException; context field is independently settable.
    *******************************************************************************/
   @Test
   void testQCodeException_isQExceptionAndHoldsContext()
   {
      RuntimeException cause = new RuntimeException("script error");
      QCodeException   ex    = new QCodeException("bad code", cause);
      ex.setContext("line 42");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("bad code");
      assertThat(ex.getCause()).isSameAs(cause);
      assertThat(ex.getContext()).isEqualTo("line 42");
   }



   /*******************************************************************************
    ** QCodeException with message-only constructor leaves context null.
    *******************************************************************************/
   @Test
   void testQCodeException_messageOnly_contextIsNull()
   {
      QCodeException ex = new QCodeException("oops");

      assertThat(ex.getMessage()).isEqualTo("oops");
      assertNull(ex.getContext());
   }



   // ─── QFormulaException ────────────────────────────────────────────────────


   /*******************************************************************************
    ** QFormulaException is a QException and preserves message and cause.
    *******************************************************************************/
   @Test
   void testQFormulaException_isQExceptionAndPreservesMessageAndCause()
   {
      RuntimeException cause = new RuntimeException("div by zero");
      QFormulaException ex   = new QFormulaException("formula error", cause);

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("formula error");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QFormulaException message-only form.
    *******************************************************************************/
   @Test
   void testQFormulaException_messageOnly()
   {
      QFormulaException ex = new QFormulaException("bad formula");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("bad formula");
   }



   // ─── QReportingException ──────────────────────────────────────────────────


   /*******************************************************************************
    ** QReportingException is a QException.
    *******************************************************************************/
   @Test
   void testQReportingException_isQException()
   {
      QReportingException ex = new QReportingException("render failed");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("render failed");
   }



   /*******************************************************************************
    ** QReportingException with cause preserves it.
    *******************************************************************************/
   @Test
   void testQReportingException_withCause_preservesCause()
   {
      RuntimeException    cause = new RuntimeException("io error");
      QReportingException ex    = new QReportingException("export failed", cause);

      assertThat(ex.getCause()).isSameAs(cause);
   }



   // ─── QModuleDispatchException ─────────────────────────────────────────────


   /*******************************************************************************
    ** QModuleDispatchException is a QException.
    *******************************************************************************/
   @Test
   void testQModuleDispatchException_isQException()
   {
      QModuleDispatchException ex = new QModuleDispatchException("no handler");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("no handler");
   }



   /*******************************************************************************
    ** QModuleDispatchException with cause preserves message and cause.
    *******************************************************************************/
   @Test
   void testQModuleDispatchException_withCause_preserved()
   {
      RuntimeException         cause = new RuntimeException("class not found");
      QModuleDispatchException ex    = new QModuleDispatchException("dispatch failed", cause);

      assertThat(ex.getMessage()).isEqualTo("dispatch failed");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   // ─── QInstanceValidationException ────────────────────────────────────────


   /*******************************************************************************
    ** List constructor builds a descriptive message and preserves reasons list.
    *******************************************************************************/
   @Test
   void testQInstanceValidationException_listConstructor_buildsDescriptiveMessage()
   {
      List<String> reasons = List.of("table 'orders' missing primary key", "field 'name' has no type");

      QInstanceValidationException ex = new QInstanceValidationException(reasons);

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage())
         .contains("Instance validation failed")
         .contains("table 'orders' missing primary key")
         .contains("field 'name' has no type")
         .contains("2 Total reasons");
      assertThat(ex.getReasons()).containsExactlyElementsOf(reasons);
   }



   /*******************************************************************************
    ** Single reason in the list should use the singular "reason" (no trailing s).
    *******************************************************************************/
   @Test
   void testQInstanceValidationException_singleReason_usesSingularLabel()
   {
      QInstanceValidationException ex = new QInstanceValidationException(List.of("only problem"));

      assertThat(ex.getMessage()).contains("1 Total reason");
      assertThat(ex.getMessage()).doesNotContain("1 Total reasons");
   }



   /*******************************************************************************
    ** Empty-list constructor produces a fallback message and null reasons list.
    *******************************************************************************/
   @Test
   void testQInstanceValidationException_emptyList_fallbackMessage()
   {
      QInstanceValidationException ex = new QInstanceValidationException(List.of());

      assertThat(ex.getMessage()).contains("no reasons were provided");
      assertNull(ex.getReasons());
   }



   /*******************************************************************************
    ** String-only constructor stores message; getReasons() returns null.
    *******************************************************************************/
   @Test
   void testQInstanceValidationException_stringConstructor_reasonsIsNull()
   {
      QInstanceValidationException ex = new QInstanceValidationException("startup failure");

      assertThat(ex.getMessage()).isEqualTo("startup failure");
      assertNull(ex.getReasons());
   }



   // ─── QValueException ──────────────────────────────────────────────────────


   /*******************************************************************************
    ** QValueException is an unchecked RuntimeException — callers don't need to
    ** declare it in throws clauses.
    *******************************************************************************/
   @Test
   void testQValueException_isRuntimeException()
   {
      QValueException ex = new QValueException("not a number");

      assertThat(ex).isInstanceOf(RuntimeException.class);
      assertThat(ex.getMessage()).isEqualTo("not a number");
   }



   /*******************************************************************************
    ** QValueException with cause preserves the cause chain.
    *******************************************************************************/
   @Test
   void testQValueException_withCause_preservesCause()
   {
      NumberFormatException cause = new NumberFormatException("abc");
      QValueException       ex    = new QValueException("invalid integer", cause);

      assertThat(ex.getCause()).isSameAs(cause);
   }



   // ─── AccessTokenException ─────────────────────────────────────────────────


   /*******************************************************************************
    ** AccessTokenException is a QAuthenticationException and stores the HTTP status
    ** code when provided.
    *******************************************************************************/
   @Test
   void testAccessTokenException_isQAuthenticationException_andStoresStatusCode()
   {
      AccessTokenException ex = new AccessTokenException("token expired", 401);

      assertThat(ex).isInstanceOf(QAuthenticationException.class);
      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("token expired");
      assertEquals(401, ex.getStatusCode());
   }



   /*******************************************************************************
    ** AccessTokenException without explicit status code stores null.
    *******************************************************************************/
   @Test
   void testAccessTokenException_noStatusCode_isNull()
   {
      AccessTokenException ex = new AccessTokenException("bad token");

      assertNull(ex.getStatusCode());
   }



   /*******************************************************************************
    ** AccessTokenException with cause and status code preserves all three values.
    *******************************************************************************/
   @Test
   void testAccessTokenException_withCauseAndStatusCode_allPreserved()
   {
      RuntimeException     cause = new RuntimeException("network error");
      AccessTokenException ex    = new AccessTokenException("auth failed", cause, 503);

      assertThat(ex.getCause()).isSameAs(cause);
      assertEquals(503, ex.getStatusCode());
   }



   /*******************************************************************************
    ** Fluent withStatusCode returns the same instance.
    *******************************************************************************/
   @Test
   void testAccessTokenException_fluentWithStatusCode_returnsThis()
   {
      AccessTokenException ex       = new AccessTokenException("error");
      AccessTokenException returned = ex.withStatusCode(500);

      assertThat(returned).isSameAs(ex);
      assertEquals(500, returned.getStatusCode());
   }

}
