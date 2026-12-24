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

package com.kingsrook.qqq.backend.core.model.actions.tables.query.expressions;


import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;


/*******************************************************************************
 ** Unit tests for the Now filter expression.
 **
 ** Now.evaluate() branches on field type: DATE_TIME → Instant, DATE → LocalDate,
 ** anything else → QException.  Null field defaults to DATE_TIME.
 *******************************************************************************/
class NowTest extends BaseTest
{

   /*******************************************************************************
    ** DATE_TIME field should produce an Instant very close to the real clock.
    *******************************************************************************/
   @Test
   void testEvaluate_dateTimeField_returnsInstantNearNow() throws QException
   {
      long before = System.currentTimeMillis();
      Serializable result = new Now().evaluate(new QFieldMetaData("ts", QFieldType.DATE_TIME));
      long after = System.currentTimeMillis();

      assertInstanceOf(Instant.class, result);
      long millis = ((Instant) result).toEpochMilli();
      assertThat(millis).isCloseTo(before, Offset.offset(after - before + 100L));
   }



   /*******************************************************************************
    ** DATE field should produce today's LocalDate in the session zone.
    *******************************************************************************/
   @Test
   void testEvaluate_dateField_returnsTodayLocalDate() throws QException
   {
      Serializable result = new Now().evaluate(new QFieldMetaData("d", QFieldType.DATE));

      assertInstanceOf(LocalDate.class, result);
      assertThat((LocalDate) result).isEqualTo(LocalDate.now());
   }



   /*******************************************************************************
    ** A null field argument must fall back to DATE_TIME and return an Instant.
    *******************************************************************************/
   @Test
   void testEvaluate_nullField_defaultsToDateTime() throws QException
   {
      Serializable result = new Now().evaluate(null);

      assertInstanceOf(Instant.class, result);
   }



   /*******************************************************************************
    ** An unsupported field type (e.g. INTEGER) must throw QException.
    *******************************************************************************/
   @Test
   void testEvaluate_unsupportedFieldType_throwsQException()
   {
      QFieldMetaData intField = new QFieldMetaData("n", QFieldType.INTEGER);
      assertThatThrownBy(() -> new Now().evaluate(intField))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Unsupported");
   }



   /*******************************************************************************
    ** An unsupported STRING field type must also throw QException.
    *******************************************************************************/
   @Test
   void testEvaluate_stringFieldType_throwsQException()
   {
      QFieldMetaData strField = new QFieldMetaData("s", QFieldType.STRING);
      assertThatThrownBy(() -> new Now().evaluate(strField))
         .isInstanceOf(QException.class);
   }

}
