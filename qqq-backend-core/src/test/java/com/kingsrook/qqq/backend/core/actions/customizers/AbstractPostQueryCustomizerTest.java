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

package com.kingsrook.qqq.backend.core.actions.customizers;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QueryOrGetInputInterface;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


/*******************************************************************************
 ** Unit test for AbstractPostQueryCustomizer
 **
 ** Note: apply() in this class does NOT declare throws QException (unlike the
 ** other Abstract-Post-* customizers), so subclasses must handle exceptions
 ** internally if they need to perform fallible operations.
 *******************************************************************************/
class AbstractPostQueryCustomizerTest extends BaseTest
{

   /*******************************************************************************
    ** postQuery() must store the query input before delegating to apply(), so
    ** subclasses can call getInput() from inside their apply() body.
    *******************************************************************************/
   @Test
   void testPostQuery_storesInput_thenCallsApply() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      QueryInput queryInput = new QueryInput();
      queryInput.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);

      List<QRecord> records = List.of(new QRecord().withValue("id", 1));
      List<QRecord> result  = customizer.postQuery(queryInput, records);

      assertSame(queryInput, customizer.getInput());
      assertSame(records, result);
      assertEquals(1, customizer.applyCallCount);
   }



   /*******************************************************************************
    ** Calling postQuery() a second time must replace the stored input reference —
    ** no stale data from a prior invocation should leak into the next one.
    *******************************************************************************/
   @Test
   void testPostQuery_calledTwice_inputIsOverwritten() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      QueryInput first = new QueryInput();
      first.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);
      customizer.postQuery(first, List.of());

      QueryInput second = new QueryInput();
      second.setTableName(TestUtils.TABLE_NAME_ORDER);
      customizer.postQuery(second, List.of());

      assertSame(second, customizer.getInput());
      assertEquals(2, customizer.applyCallCount);
   }



   /*******************************************************************************
    ** getInput() / setInput() round-trip — the setter must persist and the getter
    ** must return the exact same object reference.
    *******************************************************************************/
   @Test
   void testSetGetInput_roundTrip()
   {
      TrackingCustomizer customizer = new TrackingCustomizer();
      assertNull(customizer.getInput());

      QueryOrGetInputInterface input = new QueryInput();
      customizer.setInput(input);

      assertSame(input, customizer.getInput());
   }



   /*******************************************************************************
    ** Minimal concrete subclass.  apply() here does NOT throw QException.
    *******************************************************************************/
   private static class TrackingCustomizer extends AbstractPostQueryCustomizer
   {
      int applyCallCount = 0;



      @Override
      public List<QRecord> apply(List<QRecord> records)
      {
         applyCallCount++;
         return (records);
      }
   }

}
