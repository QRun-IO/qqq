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


/*******************************************************************************
 ** Tests for AbstractQActionBiConsumer — focusing on the executeAsync() contract:
 ** context capture/restoration, void completion, and QException propagation.
 *******************************************************************************/
class AbstractQActionBiConsumerTest extends BaseTest
{

   /////////////////////////////////////////////////////////////////////////////
   // Minimal concrete types for testing.                                     //
   /////////////////////////////////////////////////////////////////////////////
   static class TestInput extends AbstractActionInput {}


   static class TestOutput extends AbstractActionOutput {}


   /////////////////////////////////////////////////////////////////////////////
   // Action that records whether QContext was available in the worker thread. //
   /////////////////////////////////////////////////////////////////////////////
   static class ContextCapturingBiAction extends AbstractQActionBiConsumer<TestInput, TestOutput>
   {
      final AtomicReference<Object> capturedInstance = new AtomicReference<>();

      @Override
      public void execute(TestInput input, TestOutput output) throws QException
      {
         capturedInstance.set(QContext.getQInstance());
      }
   }


   /////////////////////////////////////////////////////////////////////////////
   // Action that always throws QException.                                   //
   /////////////////////////////////////////////////////////////////////////////
   static class ThrowingBiAction extends AbstractQActionBiConsumer<TestInput, TestOutput>
   {
      @Override
      public void execute(TestInput input, TestOutput output) throws QException
      {
         throw new QException("bi-consumer failure");
      }
   }


   /*******************************************************************************
    ** executeAsync on a succeeding bi-consumer returns a future that completes
    ** with null (Void) rather than a result value.
    *******************************************************************************/
   @Test
   void testExecuteAsync_success_futureCompletesWithNull() throws Exception
   {
      ContextCapturingBiAction action = new ContextCapturingBiAction();

      Future<Void> future = action.executeAsync(new TestInput(), new TestOutput());
      Void         result = future.get();

      assertThat(result).isNull();
   }



   /*******************************************************************************
    ** The async worker thread must have a live QContext — capturing happens before
    ** task submission (line 54 in AbstractQActionBiConsumer).
    *******************************************************************************/
   @Test
   void testExecuteAsync_contextRestoredInThread() throws Exception
   {
      ContextCapturingBiAction action = new ContextCapturingBiAction();

      action.executeAsync(new TestInput(), new TestOutput()).get();

      assertNotNull(action.capturedInstance.get(),
         "QContext.getQInstance() inside the async worker must not be null");
   }



   /*******************************************************************************
    ** QException thrown from execute() must complete the future exceptionally;
    ** ExecutionException wraps the original QException as its cause.
    *******************************************************************************/
   @Test
   void testExecuteAsync_qExceptionWrappedInExecutionException()
   {
      ThrowingBiAction action = new ThrowingBiAction();
      Future<Void>     future = action.executeAsync(new TestInput(), new TestOutput());

      assertThatThrownBy(future::get)
         .isInstanceOf(ExecutionException.class)
         .hasCauseInstanceOf(QException.class)
         .getCause()
         .hasMessage("bi-consumer failure");
   }



   /*******************************************************************************
    ** The calling thread's QContext must be unchanged after the async task runs
    ** (successful or failing) — the finally block must only affect the worker.
    *******************************************************************************/
   @Test
   void testExecuteAsync_callerContextUntouchedOnSuccess() throws Exception
   {
      Object instanceBefore = QContext.getQInstance();

      new ContextCapturingBiAction()
         .executeAsync(new TestInput(), new TestOutput())
         .get();

      assertThat(QContext.getQInstance()).isSameAs(instanceBefore);
   }



   /*******************************************************************************
    ** Caller context must survive even when the async action throws.
    *******************************************************************************/
   @Test
   void testExecuteAsync_callerContextUntouchedOnException()
   {
      Object instanceBefore = QContext.getQInstance();

      Future<Void> future = new ThrowingBiAction()
         .executeAsync(new TestInput(), new TestOutput());

      try
      {
         future.get();
      }
      catch(Exception ignored)
      {
         // expected
      }

      assertThat(QContext.getQInstance()).isSameAs(instanceBefore);
   }

}
