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


/*******************************************************************************
 ** Unit tests for QInstanceValidationException — focuses on the business logic
 ** in the List<String> constructor: message formatting, plural handling, and the
 ** null/empty-list fallback path.
 *******************************************************************************/
class QInstanceValidationExceptionTest
{

   /*******************************************************************************
    ** Single-reason list should produce a message containing that reason and
    ** the singular "reason" label.
    *******************************************************************************/
   @Test
   void testConstructor_singleReason_messageContainsReasonAndSingular()
   {
      QInstanceValidationException ex = new QInstanceValidationException(List.of("table 'foo' has no backend"));

      assertThat(ex.getMessage())
         .contains("table 'foo' has no backend")
         .contains("1 Total reason")
         .doesNotContain("reasons");

      assertThat(ex.getReasons()).containsExactly("table 'foo' has no backend");
   }



   /*******************************************************************************
    ** Multiple reasons should produce plural label and list every reason in the
    ** message.
    *******************************************************************************/
   @Test
   void testConstructor_multipleReasons_messageContainsAllReasonsAndPlural()
   {
      List<String> reasons = List.of("table 'foo' has no backend", "process 'bar' is missing a step");
      QInstanceValidationException ex = new QInstanceValidationException(reasons);

      assertThat(ex.getMessage())
         .contains("table 'foo' has no backend")
         .contains("process 'bar' is missing a step")
         .contains("2 Total reasons");

      assertThat(ex.getReasons()).containsExactlyInAnyOrderElementsOf(reasons);
   }



   /*******************************************************************************
    ** Null reasons list should fall back to the "no reasons provided" message and
    ** leave getReasons() returning null (not an empty list).
    *******************************************************************************/
   @Test
   void testConstructor_nullReasons_fallbackMessage()
   {
      QInstanceValidationException ex = new QInstanceValidationException((List<String>) null);

      assertThat(ex.getMessage()).contains("no reasons were provided");
      assertThat(ex.getReasons()).isNull();
   }



   /*******************************************************************************
    ** Empty reasons list should also fall back to the "no reasons" message.
    *******************************************************************************/
   @Test
   void testConstructor_emptyReasons_fallbackMessage()
   {
      QInstanceValidationException ex = new QInstanceValidationException(List.of());

      assertThat(ex.getMessage()).contains("no reasons were provided");
      assertThat(ex.getReasons()).isNull();
   }



   /*******************************************************************************
    ** String constructor should not populate the reasons list — callers who use
    ** that constructor are recording a plain message, not a structured list.
    *******************************************************************************/
   @Test
   void testConstructor_stringMessage_reasonsRemainsNull()
   {
      QInstanceValidationException ex = new QInstanceValidationException("something went wrong");

      assertThat(ex.getMessage()).isEqualTo("something went wrong");
      assertThat(ex.getReasons()).isNull();
   }



   /*******************************************************************************
    ** QInstanceValidationException must be catchable as QException so the caller
    ** can use a single catch for all QQQ startup errors.
    *******************************************************************************/
   @Test
   void testIsQException()
   {
      assertThat(new QInstanceValidationException("x")).isInstanceOf(QException.class);
      assertThat(new QInstanceValidationException(List.of("x"))).isInstanceOf(QException.class);
   }

}
