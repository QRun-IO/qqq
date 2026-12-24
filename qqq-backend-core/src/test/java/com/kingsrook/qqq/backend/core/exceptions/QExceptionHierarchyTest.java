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


import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Tests for the QException sub-hierarchy: QUserFacingException,
 ** QRuntimeException, QAuthenticationException, QPermissionDeniedException,
 ** QNotFoundException, QBadRequestException, QCodeException, QValueException,
 ** and QFormulaException.
 **
 ** Ensures each subtype is catchable by its parent type (IS-A contracts),
 ** preserves message and cause, and does not accidentally swallow cause chains.
 *******************************************************************************/
class QExceptionHierarchyTest
{

   /*******************************************************************************
    ** QUserFacingException should be a QException so callers catching QException
    ** also catch user-facing errors.
    *******************************************************************************/
   @Test
   void testQUserFacingException_isQException()
   {
      assertThatThrownBy(() ->
      {
         throw new QUserFacingException("human-readable error");
      })
         .isInstanceOf(QException.class)
         .isInstanceOf(QUserFacingException.class)
         .hasMessage("human-readable error");
   }



   /*******************************************************************************
    ** QUserFacingException with cause should preserve both message and cause.
    *******************************************************************************/
   @Test
   void testQUserFacingException_messageAndCause_preserved()
   {
      RuntimeException root = new RuntimeException("root");

      QUserFacingException ex = new QUserFacingException("wrapper", root);

      assertThat(ex.getMessage()).isEqualTo("wrapper");
      assertThat(ex.getCause()).isSameAs(root);
   }



   /*******************************************************************************
    ** QRuntimeException must be an unchecked exception (RuntimeException) so it
    ** can propagate without explicit throws declarations.
    *******************************************************************************/
   @Test
   void testQRuntimeException_isUnchecked()
   {
      assertThatThrownBy(() ->
      {
         throw new QRuntimeException("unchecked");
      })
         .isInstanceOf(RuntimeException.class)
         .isInstanceOf(QRuntimeException.class)
         .hasMessage("unchecked");
   }



   /*******************************************************************************
    ** QRuntimeException wrapping a Throwable should use the cause's message.
    *******************************************************************************/
   @Test
   void testQRuntimeException_wrapsThrowable_copiesMessage()
   {
      RuntimeException cause = new RuntimeException("underlying");

      QRuntimeException ex = new QRuntimeException(cause);

      assertThat(ex.getMessage()).isEqualTo("underlying");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QAuthenticationException must be catchable as QException.
    *******************************************************************************/
   @Test
   void testQAuthenticationException_isQException()
   {
      QAuthenticationException ex = new QAuthenticationException("auth failed");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("auth failed");
   }



   /*******************************************************************************
    ** QPermissionDeniedException must be catchable as QException.
    *******************************************************************************/
   @Test
   void testQPermissionDeniedException_isQException()
   {
      QPermissionDeniedException ex = new QPermissionDeniedException("denied");

      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("denied");
   }



   /*******************************************************************************
    ** QNotFoundException extends QUserFacingException so it must be catchable as
    ** both QUserFacingException and QException.
    *******************************************************************************/
   @Test
   void testQNotFoundException_isQUserFacingExceptionAndQException()
   {
      QNotFoundException ex = new QNotFoundException("not found");

      assertThat(ex).isInstanceOf(QUserFacingException.class);
      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("not found");
   }



   /*******************************************************************************
    ** QBadRequestException extends QUserFacingException so it must be catchable
    ** as both QUserFacingException and QException.
    *******************************************************************************/
   @Test
   void testQBadRequestException_isQUserFacingExceptionAndQException()
   {
      QBadRequestException ex = new QBadRequestException("bad request");

      assertThat(ex).isInstanceOf(QUserFacingException.class);
      assertThat(ex).isInstanceOf(QException.class);
      assertThat(ex.getMessage()).isEqualTo("bad request");
   }



   /*******************************************************************************
    ** QBadRequestException with cause should preserve both message and cause.
    *******************************************************************************/
   @Test
   void testQBadRequestException_messageAndCause_preserved()
   {
      RuntimeException cause = new RuntimeException("inner");
      QBadRequestException ex = new QBadRequestException("br msg", cause);
      // assert that getMessage() and getCause() return the supplied values
      assertThat(ex.getMessage()).isEqualTo("br msg");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QNotFoundException with cause should preserve both message and cause.
    *******************************************************************************/
   @Test
   void testQNotFoundException_messageAndCause_preserved()
   {
      RuntimeException cause = new RuntimeException("inner");
      QNotFoundException ex = new QNotFoundException("nf msg", cause);
      // assert that getMessage() and getCause() return the supplied values
      assertThat(ex.getMessage()).isEqualTo("nf msg");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QPermissionDeniedException with cause should preserve both message and cause.
    ** Also asserts it is NOT a QUserFacingException (direct QException child).
    *******************************************************************************/
   @Test
   void testQPermissionDeniedException_messageAndCause_notUserFacing()
   {
      RuntimeException cause = new RuntimeException("inner");
      QPermissionDeniedException ex = new QPermissionDeniedException("pd msg", cause);
      // assert that getMessage() and getCause() return the supplied values
      assertThat(ex.getMessage()).isEqualTo("pd msg");
      assertThat(ex.getCause()).isSameAs(cause);
      // assert that it is NOT a QUserFacingException
      assertThat(ex).isNotInstanceOf(QUserFacingException.class);
   }



   /*******************************************************************************
    ** QAuthenticationException with cause should preserve both message and cause.
    *******************************************************************************/
   @Test
   void testQAuthenticationException_messageAndCause_preserved()
   {
      RuntimeException cause = new RuntimeException("inner");
      QAuthenticationException ex = new QAuthenticationException("ae msg", cause);
      // assert that getMessage() and getCause() return the supplied values
      assertThat(ex.getMessage()).isEqualTo("ae msg");
      assertThat(ex.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QCodeException must be a QException, carry message/cause, and expose a
    ** settable context field (e.g., a line number or offending token).
    *******************************************************************************/
   @Test
   void testQCodeException_isQExceptionAndContextField()
   {
      QCodeException msgOnly = new QCodeException("script error");
      // assert that QCodeException is a QException
      assertThat(msgOnly).isInstanceOf(QException.class);
      assertThat(msgOnly.getMessage()).isEqualTo("script error");

      RuntimeException cause = new RuntimeException("parse error");
      QCodeException withCause = new QCodeException("ce msg", cause);
      // assert that getCause() returns the supplied cause
      assertThat(withCause.getCause()).isSameAs(cause);

      msgOnly.setContext("line 17");
      // assert that getContext() returns the value that was set
      assertThat(msgOnly.getContext()).isEqualTo("line 17");
   }



   /*******************************************************************************
    ** QValueException must be an unchecked RuntimeException, NOT a QException.
    *******************************************************************************/
   @Test
   void testQValueException_isRuntimeExceptionNotQException()
   {
      QValueException msgOnly = new QValueException("bad value");
      // assert that QValueException is a RuntimeException
      assertThat(msgOnly).isInstanceOf(RuntimeException.class);
      assertThat(msgOnly.getMessage()).isEqualTo("bad value");
      // assert that QValueException does NOT extend QException
      assertThat(msgOnly).isNotInstanceOf(QException.class);

      RuntimeException cause = new RuntimeException("inner");
      QValueException withCause = new QValueException("ve msg", cause);
      // assert that getCause() returns the supplied cause
      assertThat(withCause.getCause()).isSameAs(cause);
   }



   /*******************************************************************************
    ** QFormulaException must be a QException and preserve message/cause.
    *******************************************************************************/
   @Test
   void testQFormulaException_isQExceptionAndPreservesCause()
   {
      QFormulaException msgOnly = new QFormulaException("bad formula");
      // assert that QFormulaException is a QException
      assertThat(msgOnly).isInstanceOf(QException.class);
      assertThat(msgOnly.getMessage()).isEqualTo("bad formula");

      RuntimeException cause = new RuntimeException("divide by zero");
      QFormulaException withCause = new QFormulaException("fe msg", cause);
      // assert that getCause() returns the supplied cause
      assertThat(withCause.getCause()).isSameAs(cause);
   }

}
