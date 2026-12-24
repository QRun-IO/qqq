/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for AbstractPreInsertCustomizer
 *******************************************************************************/
class AbstractPreInsertCustomizerTest extends BaseTest
{

   /*******************************************************************************
    ** preInsert() must wire up insertInput and isPreview fields before delegating
    ** to apply(), so subclasses can read them via getters inside their apply() body.
    *******************************************************************************/
   @Test
   void testPreInsert_setsInsertInputAndIsPreview_thenCallsApply() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      InsertInput insertInput = new InsertInput();
      insertInput.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);

      List<QRecord> records = List.of(new QRecord().withValue("firstName", "Homer"));
      List<QRecord> result  = customizer.preInsert(insertInput, records, false);

      assertSame(insertInput, customizer.getInsertInput());
      assertFalse(customizer.getIsPreview());
      assertSame(records, result);
      assertEquals(1, customizer.applyCallCount);
   }



   /*******************************************************************************
    ** isPreview = true signals a dry-run; subclasses must not persist side effects
    ** when this flag is set.  Verify the flag is faithfully propagated.
    *******************************************************************************/
   @Test
   void testPreInsert_withIsPreviewTrue_propagatesFlagToApply() throws QException
   {
      TrackingCustomizer customizer = new TrackingCustomizer();

      InsertInput insertInput = new InsertInput();
      insertInput.setTableName(TestUtils.TABLE_NAME_PERSON_MEMORY);

      customizer.preInsert(insertInput, List.of(), true);

      assertTrue(customizer.getIsPreview());
   }



   /*******************************************************************************
    ** Default WhenToRun is AFTER_ALL_VALIDATIONS.  whenToRunPreInsert() delegates
    ** to getWhenToRun(), so both call sites must return the same value.
    *******************************************************************************/
   @Test
   void testGetWhenToRun_default_isAfterAllValidations()
   {
      TrackingCustomizer customizer = new TrackingCustomizer();
      InsertInput        input      = new InsertInput();

      assertEquals(AbstractPreInsertCustomizer.WhenToRun.AFTER_ALL_VALIDATIONS, customizer.getWhenToRun());
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.AFTER_ALL_VALIDATIONS, customizer.whenToRunPreInsert(input, false));
   }



   /*******************************************************************************
    ** A subclass that overrides getWhenToRun() controls when it executes inside
    ** InsertAction's pipeline.  Verify the override is honored via whenToRunPreInsert.
    *******************************************************************************/
   @Test
   void testGetWhenToRun_overridden_returnsSubclassValue()
   {
      AbstractPreInsertCustomizer customizer = new TrackingCustomizer()
      {
         @Override
         public WhenToRun getWhenToRun()
         {
            return WhenToRun.BEFORE_ALL_VALIDATIONS;
         }
      };

      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_ALL_VALIDATIONS, customizer.getWhenToRun());
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_ALL_VALIDATIONS, customizer.whenToRunPreInsert(new InsertInput(), false));
   }



   /*******************************************************************************
    ** All five WhenToRun values must be accessible and distinct — they map to
    ** injection points in InsertAction and must not be accidentally collapsed.
    *******************************************************************************/
   @Test
   void testWhenToRun_allValuesExistAndAreDistinct()
   {
      AbstractPreInsertCustomizer.WhenToRun[] values = AbstractPreInsertCustomizer.WhenToRun.values();
      assertEquals(5, values.length);

      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_ALL_VALIDATIONS, values[0]);
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_UNIQUE_KEY_CHECKS, values[1]);
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_REQUIRED_FIELD_CHECKS, values[2]);
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.BEFORE_SECURITY_CHECKS, values[3]);
      assertEquals(AbstractPreInsertCustomizer.WhenToRun.AFTER_ALL_VALIDATIONS, values[4]);
   }



   /*******************************************************************************
    ** Minimal concrete subclass that records how many times apply() was called.
    *******************************************************************************/
   private static class TrackingCustomizer extends AbstractPreInsertCustomizer
   {
      int           applyCallCount = 0;
      List<QRecord> lastRecords;



      @Override
      public List<QRecord> apply(List<QRecord> records) throws QException
      {
         applyCallCount++;
         lastRecords = records;
         return (records);
      }
   }

}
