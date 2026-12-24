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
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


/*******************************************************************************
 ** Unit test for AbstractPostInsertCustomizer
 *******************************************************************************/
class AbstractPostInsertCustomizerTest extends BaseTest
{

   /*******************************************************************************
    ** postInsert() must store the insertInput field before delegating to apply(),
    ** so subclasses can read it via getInsertInput() inside their apply() body.
    *******************************************************************************/
   @Test
   void testPostInsert_storesInsertInput_thenCallsApply() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      InsertInput insertInput = new InsertInput();
      insertInput.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);

      List<QRecord> records = List.of(new QRecord().withValue("firstName", "Homer"));
      List<QRecord> result  = customizer.postInsert(insertInput, records);

      assertSame(insertInput, customizer.getInsertInput());
      assertSame(records, result);
      assertEquals(1, customizer.applyCallCount);
   }



   /*******************************************************************************
    ** Calling postInsert() a second time must overwrite insertInput with the new
    ** value — no stale reference from an earlier invocation.
    *******************************************************************************/
   @Test
   void testPostInsert_calledTwice_insertInputIsOverwritten() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      InsertInput first = new InsertInput();
      first.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);
      customizer.postInsert(first, List.of());

      InsertInput second = new InsertInput();
      second.setTableName(TestUtils.TABLE_NAME_ORDER);
      customizer.postInsert(second, List.of());

      assertSame(second, customizer.getInsertInput());
      assertEquals(2, customizer.applyCallCount);
   }



   /*******************************************************************************
    ** getInsertInput() / setInsertInput() round-trip — the setter must store and
    ** the getter must return exactly the same object.
    *******************************************************************************/
   @Test
   void testSetGetInsertInput_roundTrip()
   {
      TrackingCustomizer customizer = new TrackingCustomizer();
      assertNull(customizer.getInsertInput());

      InsertInput insertInput = new InsertInput();
      customizer.setInsertInput(insertInput);

      assertSame(insertInput, customizer.getInsertInput());
   }



   /*******************************************************************************
    ** Minimal concrete subclass that records invocation count and passes records through.
    *******************************************************************************/
   private static class TrackingCustomizer extends AbstractPostInsertCustomizer
   {
      int applyCallCount = 0;



      @Override
      public List<QRecord> apply(List<QRecord> records) throws QException
      {
         applyCallCount++;
         return (records);
      }
   }

}
