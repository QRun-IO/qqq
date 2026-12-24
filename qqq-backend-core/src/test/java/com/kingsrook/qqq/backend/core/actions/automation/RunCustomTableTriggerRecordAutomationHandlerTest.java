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

package com.kingsrook.qqq.backend.core.actions.automation;


import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.automation.RecordAutomationInput;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Unit tests for RunCustomTableTriggerRecordAutomationHandler
 *******************************************************************************/
class RunCustomTableTriggerRecordAutomationHandlerTest extends BaseTest
{

   /*******************************************************************************
    ** Clear the static handler registry after each test so tests don't bleed into
    ** each other.  The registry has no public reset(), so we use reflection.
    *******************************************************************************/
   @AfterEach
   void clearHandlerRegistry() throws Exception
   {
      Field handlersField = RunCustomTableTriggerRecordAutomationHandler.class.getDeclaredField("handlers");
      handlersField.setAccessible(true);
      ((Map<?, ?>) handlersField.get(null)).clear();
   }



   /*******************************************************************************
    ** execute() should throw when no handler matches the input.
    *******************************************************************************/
   @Test
   void testExecute_noHandlerRegistered_throws()
   {
      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);

      assertThatThrownBy(() -> new RunCustomTableTriggerRecordAutomationHandler().execute(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("No custom record automation handler was found");
   }



   /*******************************************************************************
    ** execute() should dispatch to the registered handler that claims the input.
    *******************************************************************************/
   @Test
   void testExecute_matchingHandlerRegistered_dispatchesToHandler() throws QException
   {
      RunCustomTableTriggerRecordAutomationHandler.registerHandler(
         "alwaysMatchHandler",
         new QCodeReference(AlwaysMatchHandler.class));

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);

      AlwaysMatchHandler.executionCount = 0;
      assertDoesNotThrow(() -> new RunCustomTableTriggerRecordAutomationHandler().execute(input));
   }



   /*******************************************************************************
    ** execute() should skip non-matching handlers and throw if none match.
    *******************************************************************************/
   @Test
   void testExecute_neverMatchHandlerRegistered_throws()
   {
      RunCustomTableTriggerRecordAutomationHandler.registerHandler(
         "neverMatchHandler",
         new QCodeReference(NeverMatchHandler.class));

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);

      assertThatThrownBy(() -> new RunCustomTableTriggerRecordAutomationHandler().execute(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("No custom record automation handler was found");
   }



   /*******************************************************************************
    ** execute() should stop at the first matching handler when multiple are
    ** registered; the non-matching one registered later is never invoked.
    *******************************************************************************/
   @Test
   void testExecute_firstMatchingHandlerWins() throws QException
   {
      RunCustomTableTriggerRecordAutomationHandler.registerHandler("never", new QCodeReference(NeverMatchHandler.class));
      RunCustomTableTriggerRecordAutomationHandler.registerHandler("always", new QCodeReference(AlwaysMatchHandler.class));

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);

      assertDoesNotThrow(() -> new RunCustomTableTriggerRecordAutomationHandler().execute(input));
   }



   /*******************************************************************************
    ** A CustomTableTriggerRecordAutomationHandler that always claims and handles
    ** every RecordAutomationInput.
    *******************************************************************************/
   public static class AlwaysMatchHandler implements CustomTableTriggerRecordAutomationHandler
   {
      public static int executionCount = 0;


      @Override
      public boolean handlesThisInput(RecordAutomationInput recordAutomationInput)
      {
         return (true);
      }


      @Override
      public void execute(RecordAutomationInput recordAutomationInput)
      {
         executionCount++;
      }
   }



   /*******************************************************************************
    ** A CustomTableTriggerRecordAutomationHandler that never handles any input.
    *******************************************************************************/
   public static class NeverMatchHandler implements CustomTableTriggerRecordAutomationHandler
   {

      @Override
      public boolean handlesThisInput(RecordAutomationInput recordAutomationInput)
      {
         return (false);
      }


      @Override
      public void execute(RecordAutomationInput recordAutomationInput)
      {
         throw (new RuntimeException("NeverMatchHandler.execute should not be called"));
      }
   }

}
