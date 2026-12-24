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

package com.kingsrook.qqq.backend.core.actions;


import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionOutput;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Tests for AbstractQActionFunction — focusing on the executeAsync() contract:
 ** context capture/restoration, successful completion, and QException propagation.
 *******************************************************************************/
class AbstractQActionFunctionTest extends BaseTest
{

   /////////////////////////////////////////////////////////////////////////////
   // Minimal concrete input/output types for testing purposes.               //
   /////////////////////////////////////////////////////////////////////////////
   static class TestInput extends AbstractActionInput {}


   static class TestOutput extends AbstractActionOutput
   {
      String value;
   }


   /////////////////////////////////////////////////////////////////////////////
   // Concrete action that records whether QContext was live in its thread.   //
   /////////////////////////////////////////////////////////////////////////////
   static class ContextCapturingAction extends AbstractQActionFunction<TestInput, TestOutput>
   {
      final AtomicReference<Object> capturedInstance = new AtomicReference<>();

      @Override
      public TestOutput execute(TestInput input) throws QException
      {
         capturedInstance.set(QContext.getQInstance());
         TestOutput out = new TestOutput();
         out.value = "ok";
         return out;
      }
   }


   /////////////////////////////////////////////////////////////////////////////
   // Concrete action that always throws QException.                          //
   /////////////////////////////////////////////////////////////////////////////
   static class ThrowingAction extends AbstractQActionFunction<TestInput, TestOutput>
   {
      @Override
      public TestOutput execute(TestInput input) throws QException
      {
         throw new QException("intentional failure");
      }
   }


   /////////////////////////////////////////////////////////////////////////////
   // Concrete action that checks context is clear after get() returns.       //
   /////////////////////////////////////////////////////////////////////////////
   static class ContextClearingVerifier extends AbstractQActionFunction<TestInput, TestOutput>
   {
      final AtomicBoolean clearedBeforeGet = new AtomicBoolean(false);

      @Override
      public TestOutput execute(TestInput input) throws QException
      {
         return new TestOutput();
      }
   }


   /*******************************************************************************
    ** executeAsync returns a future that completes with the action's output when
    ** the action succeeds.
    *******************************************************************************/
   @Test
   void testExecuteAsync_success_futureCompletesWithOutput() throws Exception
   {
      ContextCapturingAction action = new ContextCapturingAction();

      Future<TestOutput> future = action.executeAsync(new TestInput());
      TestOutput         result = future.get();

      assertNotNull(result);
      assertThat(result.value).isEqualTo("ok");
   }



   /*******************************************************************************
    ** The async thread must see a live QInstance via QContext — proving that the
    ** captured context is restored before execute() is called.
    *******************************************************************************/
   @Test
   void testExecuteAsync_contextRestoredInThread() throws Exception
   {
      ContextCapturingAction action = new ContextCapturingAction();

      action.executeAsync(new TestInput()).get();

      assertNotNull(action.capturedInstance.get(),
         "QContext.getQInstance() inside the async thread must not be null");
   }



   /*******************************************************************************
    ** When execute() throws QException the future must complete exceptionally;
    ** Future.get() wraps it in ExecutionException whose cause is the QException.
    *******************************************************************************/
   @Test
   void testExecuteAsync_qExceptionPropagatesAsCause()
   {
      ThrowingAction     action = new ThrowingAction();
      Future<TestOutput> future = action.executeAsync(new TestInput());

      assertThatThrownBy(future::get)
         .isInstanceOf(ExecutionException.class)
         .hasCauseInstanceOf(QException.class)
         .getCause()
         .hasMessage("intentional failure");
   }



   /*******************************************************************************
    ** After executeAsync completes (even on exception), QContext in the calling
    ** thread must be unaffected — verifies that the async finally block clears
    ** only the worker thread's context, not the caller's.
    *******************************************************************************/
   @Test
   void testExecuteAsync_callerContextUntouched() throws Exception
   {
      Object instanceBefore = QContext.getQInstance();

      ContextCapturingAction action = new ContextCapturingAction();
      action.executeAsync(new TestInput()).get();

      assertThat(QContext.getQInstance())
         .isSameAs(instanceBefore)
         .as("Caller's QContext must not be affected by the async thread");
   }



   /*******************************************************************************
    ** executeAsync on a throwing action must not corrupt the calling thread's
    ** QContext — the finally block in the worker thread must not spill over.
    *******************************************************************************/
   @Test
   void testExecuteAsync_exceptionPath_callerContextUntouched()
   {
      Object instanceBefore = QContext.getQInstance();

      ThrowingAction     action = new ThrowingAction();
      Future<TestOutput> future = action.executeAsync(new TestInput());

      try
      {
         future.get();
      }
      catch(Exception ignored)
      {
         // expected
      }

      assertThat(QContext.getQInstance())
         .isSameAs(instanceBefore)
         .as("Caller's QContext must survive a failing async action");
   }

}
