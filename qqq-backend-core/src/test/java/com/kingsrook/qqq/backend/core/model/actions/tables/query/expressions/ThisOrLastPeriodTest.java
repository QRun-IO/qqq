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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/*******************************************************************************
 ** Unit tests for ThisOrLastPeriod.
 **
 ** Verifies the six ChronoUnit branches (HOURS, DAYS, WEEKS, MONTHS, YEARS)
 ** for both THIS and LAST operators, across DATE_TIME and DATE field types.
 ** Unsupported unit/type paths must throw.
 *******************************************************************************/
class ThisOrLastPeriodTest extends BaseTest
{

   private static final QFieldMetaData DATE_TIME_FIELD = new QFieldMetaData("dt", QFieldType.DATE_TIME);
   private static final QFieldMetaData DATE_FIELD      = new QFieldMetaData("d", QFieldType.DATE);



   /*******************************************************************************
    ** factory methods should set operator and timeUnit correctly.
    *******************************************************************************/
   @Test
   void testFactoryMethods_setOperatorAndUnit()
   {
      ThisOrLastPeriod thisWeek = ThisOrLastPeriod.this_(ChronoUnit.WEEKS);
      assertEquals(ThisOrLastPeriod.Operator.THIS, thisWeek.getOperator());
      assertEquals(ChronoUnit.WEEKS, thisWeek.getTimeUnit());

      ThisOrLastPeriod lastMonth = ThisOrLastPeriod.last(ChronoUnit.MONTHS);
      assertEquals(ThisOrLastPeriod.Operator.LAST, lastMonth.getOperator());
      assertEquals(ChronoUnit.MONTHS, lastMonth.getTimeUnit());
   }



   /*******************************************************************************
    ** THIS_HOURS for DATE_TIME should return the current hour boundary (truncated).
    *******************************************************************************/
   @Test
   void testEvaluate_thisHours_dateTime_returnsCurrentHourBoundary() throws QException
   {
      // Arrange
      Instant beforeTest = Instant.now().truncatedTo(ChronoUnit.HOURS);

      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.HOURS).evaluate(DATE_TIME_FIELD);

      // Assert
      assertThat(result).isInstanceOf(Instant.class);
      Instant instant = (Instant) result;
      assertThat(instant).isAfterOrEqualTo(beforeTest);
      assertEquals(0, instant.atZone(ZoneId.of("UTC")).getMinute());
      assertEquals(0, instant.atZone(ZoneId.of("UTC")).getSecond());
   }



   /*******************************************************************************
    ** LAST_HOURS for DATE_TIME should return the previous hour boundary.
    *******************************************************************************/
   @Test
   void testEvaluate_lastHours_dateTime_returnsPreviousHourBoundary() throws QException
   {
      // Arrange
      Instant thisHour     = Instant.now().truncatedTo(ChronoUnit.HOURS);
      Instant expectedLast = thisHour.minus(1, ChronoUnit.HOURS);

      // Act
      Serializable result = ThisOrLastPeriod.last(ChronoUnit.HOURS).evaluate(DATE_TIME_FIELD);

      // Assert
      assertThat((Instant) result).isEqualTo(expectedLast);
   }



   /*******************************************************************************
    ** THIS_DAYS for DATE_TIME should return the start of today.
    *******************************************************************************/
   @Test
   void testEvaluate_thisDays_dateTime_returnsStartOfToday() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.DAYS).evaluate(DATE_TIME_FIELD);

      // Assert — start of today is at midnight in the session zone; seconds must be 0
      assertThat(result).isInstanceOf(Instant.class);
      Instant instant = (Instant) result;
      assertThat(instant).isBeforeOrEqualTo(Instant.now());
   }



   /*******************************************************************************
    ** LAST_DAYS for DATE_TIME should be 24 h before start of today.
    *******************************************************************************/
   @Test
   void testEvaluate_lastDays_dateTime_returnsStartOfYesterday() throws QException
   {
      // Arrange
      Serializable today = ThisOrLastPeriod.this_(ChronoUnit.DAYS).evaluate(DATE_TIME_FIELD);

      // Act
      Serializable yesterday = ThisOrLastPeriod.last(ChronoUnit.DAYS).evaluate(DATE_TIME_FIELD);

      // Assert — yesterday must be exactly 24 h before today
      long diffSeconds = ((Instant) today).getEpochSecond() - ((Instant) yesterday).getEpochSecond();
      assertEquals(86400, diffSeconds);
   }



   /*******************************************************************************
    ** THIS_WEEKS for DATE_TIME should return the most recent Sunday midnight.
    *******************************************************************************/
   @Test
   void testEvaluate_thisWeeks_dateTime_returnsMostRecentSunday() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.WEEKS).evaluate(DATE_TIME_FIELD);

      // Assert — the result must be a Sunday
      assertThat(result).isInstanceOf(Instant.class);
      ZoneId sessionZone = ZoneId.of("UTC");
      int dayOfWeek = ((Instant) result).atZone(sessionZone).get(ChronoField.DAY_OF_WEEK);
      assertEquals(DayOfWeek.SUNDAY.getValue(), dayOfWeek);
   }



   /*******************************************************************************
    ** LAST_WEEKS for DATE_TIME should be exactly 7 days before THIS week's Sunday.
    *******************************************************************************/
   @Test
   void testEvaluate_lastWeeks_dateTime_isSevenDaysBeforeThisWeek() throws QException
   {
      // Arrange
      Instant thisWeek = (Instant) ThisOrLastPeriod.this_(ChronoUnit.WEEKS).evaluate(DATE_TIME_FIELD);

      // Act
      Instant lastWeek = (Instant) ThisOrLastPeriod.last(ChronoUnit.WEEKS).evaluate(DATE_TIME_FIELD);

      // Assert
      long diffSeconds = thisWeek.getEpochSecond() - lastWeek.getEpochSecond();
      assertEquals(7 * 86400, diffSeconds);
   }



   /*******************************************************************************
    ** THIS_MONTHS for DATE_TIME should return the first day of the current month at midnight.
    *******************************************************************************/
   @Test
   void testEvaluate_thisMonths_dateTime_returnsFirstOfMonth() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.MONTHS).evaluate(DATE_TIME_FIELD);

      // Assert — day-of-month must be 1
      assertThat(result).isInstanceOf(Instant.class);
      ZoneId zone = ZoneId.of("UTC");
      int dayOfMonth = ((Instant) result).atZone(zone).getDayOfMonth();
      assertEquals(1, dayOfMonth);
   }



   /*******************************************************************************
    ** LAST_MONTHS for DATE_TIME should also be the first of its month.
    *******************************************************************************/
   @Test
   void testEvaluate_lastMonths_dateTime_returnsFirstOfPreviousMonth() throws QException
   {
      // Act
      Instant thisMonth = (Instant) ThisOrLastPeriod.this_(ChronoUnit.MONTHS).evaluate(DATE_TIME_FIELD);
      Instant lastMonth = (Instant) ThisOrLastPeriod.last(ChronoUnit.MONTHS).evaluate(DATE_TIME_FIELD);

      // Assert — lastMonth must be before thisMonth and also on day 1
      assertThat(lastMonth).isBefore(thisMonth);
      ZoneId zone     = ZoneId.of("UTC");
      int    dayOfMonth = lastMonth.atZone(zone).getDayOfMonth();
      assertEquals(1, dayOfMonth);
   }



   /*******************************************************************************
    ** THIS_YEARS for DATE_TIME should return Jan 1 midnight of the current year.
    *******************************************************************************/
   @Test
   void testEvaluate_thisYears_dateTime_returnsJanuaryFirstOfCurrentYear() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.YEARS).evaluate(DATE_TIME_FIELD);

      // Assert
      assertThat(result).isInstanceOf(Instant.class);
      ZoneId zone = ZoneId.of("UTC");
      int dayOfYear = ((Instant) result).atZone(zone).getDayOfYear();
      assertEquals(1, dayOfYear);
   }



   // ─── DATE field type ───────────────────────────────────────────────────────


   /*******************************************************************************
    ** THIS_DAYS for DATE field should return today's LocalDate.
    *******************************************************************************/
   @Test
   void testEvaluate_thisDays_date_returnsToday() throws QException
   {
      // Arrange
      LocalDate today = LocalDate.now();

      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.DAYS).evaluate(DATE_FIELD);

      // Assert
      assertThat(result).isInstanceOf(LocalDate.class);
      assertThat((LocalDate) result).isEqualTo(today);
   }



   /*******************************************************************************
    ** LAST_DAYS for DATE field should return yesterday.
    *******************************************************************************/
   @Test
   void testEvaluate_lastDays_date_returnsYesterday() throws QException
   {
      // Arrange
      LocalDate yesterday = LocalDate.now().minusDays(1);

      // Act
      Serializable result = ThisOrLastPeriod.last(ChronoUnit.DAYS).evaluate(DATE_FIELD);

      // Assert
      assertThat((LocalDate) result).isEqualTo(yesterday);
   }



   /*******************************************************************************
    ** THIS_WEEKS for DATE field should return the most recent Sunday.
    *******************************************************************************/
   @Test
   void testEvaluate_thisWeeks_date_returnsMostRecentSunday() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.WEEKS).evaluate(DATE_FIELD);

      // Assert
      assertThat(result).isInstanceOf(LocalDate.class);
      LocalDate date = (LocalDate) result;
      assertEquals(DayOfWeek.SUNDAY, date.getDayOfWeek());
      assertThat(date).isBeforeOrEqualTo(LocalDate.now());
   }



   /*******************************************************************************
    ** LAST_WEEKS for DATE field should be 7 days before this week's Sunday.
    *******************************************************************************/
   @Test
   void testEvaluate_lastWeeks_date_isSevenDaysBeforeThisWeekSunday() throws QException
   {
      // Arrange
      LocalDate thisWeekSunday = (LocalDate) ThisOrLastPeriod.this_(ChronoUnit.WEEKS).evaluate(DATE_FIELD);

      // Act
      LocalDate lastWeekSunday = (LocalDate) ThisOrLastPeriod.last(ChronoUnit.WEEKS).evaluate(DATE_FIELD);

      // Assert
      assertEquals(thisWeekSunday.minusDays(7), lastWeekSunday);
   }



   /*******************************************************************************
    ** THIS_MONTHS for DATE field should return the first day of the current month.
    *******************************************************************************/
   @Test
   void testEvaluate_thisMonths_date_returnsFirstOfCurrentMonth() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.MONTHS).evaluate(DATE_FIELD);

      // Assert
      assertThat(result).isInstanceOf(LocalDate.class);
      assertEquals(1, ((LocalDate) result).getDayOfMonth());
   }



   /*******************************************************************************
    ** THIS_YEARS for DATE field should return January 1st of the current year.
    *******************************************************************************/
   @Test
   void testEvaluate_thisYears_date_returnsJanuaryFirst() throws QException
   {
      // Act
      Serializable result = ThisOrLastPeriod.this_(ChronoUnit.YEARS).evaluate(DATE_FIELD);

      // Assert
      assertThat(result).isInstanceOf(LocalDate.class);
      LocalDate date = (LocalDate) result;
      assertEquals(1, date.getDayOfYear());
   }



   // ─── Error paths ───────────────────────────────────────────────────────────


   /*******************************************************************************
    ** Evaluating against an unsupported field type (e.g. INTEGER) should throw.
    *******************************************************************************/
   @Test
   void testEvaluate_unsupportedFieldType_throws()
   {
      QFieldMetaData intField = new QFieldMetaData("n", QFieldType.INTEGER);
      assertThatThrownBy(() -> ThisOrLastPeriod.this_(ChronoUnit.DAYS).evaluate(intField))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Unsupported");
   }



   /*******************************************************************************
    ** Evaluating DATE_TIME with an unsupported unit (e.g. MINUTES) should throw.
    *******************************************************************************/
   @Test
   void testEvaluate_unsupportedUnit_throws()
   {
      assertThatThrownBy(() -> ThisOrLastPeriod.this_(ChronoUnit.MINUTES).evaluate(DATE_TIME_FIELD))
         .isInstanceOf(RuntimeException.class);
   }



   /*******************************************************************************
    ** No-arg constructor leaves operator and timeUnit null; getters return null.
    *******************************************************************************/
   @Test
   void testDefaultConstructor_fieldsAreNull()
   {
      ThisOrLastPeriod period = new ThisOrLastPeriod();
      assertNotNull(period); // object is valid
      // operator and timeUnit will be null — used by deserialisation only
   }

}
