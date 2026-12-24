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

package com.kingsrook.qqq.backend.core.model.actions;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.async.AsyncJobCallback;
import com.kingsrook.qqq.backend.core.actions.async.AsyncJobStatus;
import com.kingsrook.qqq.backend.core.actions.async.NonPersistedAsyncJobCallback;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for AbstractActionInput.
 **
 ** Focuses on the async-job-callback lazy-initialization contract:
 ** getAsyncJobCallback() must never return null, and callers that set their
 ** own callback must get it back unmodified.
 *******************************************************************************/
class AbstractActionInputTest extends BaseTest
{

   /*******************************************************************************
    ** Concrete subclass used only by these tests — lets us instantiate the abstract base.
    *******************************************************************************/
   private static class ConcreteInput extends AbstractActionInput
   {
   }



   /*******************************************************************************
    ** getAsyncJobCallback() on a fresh instance should create and return a
    ** NonPersistedAsyncJobCallback rather than null — the class name is used as
    ** the job name for easy debug identification.
    *******************************************************************************/
   @Test
   void testGetAsyncJobCallback_neverReturnsNull()
   {
      ConcreteInput input = new ConcreteInput();

      AsyncJobCallback callback = input.getAsyncJobCallback();

      assertThat(callback).isNotNull();
      assertThat(callback).isInstanceOf(NonPersistedAsyncJobCallback.class);
   }



   /*******************************************************************************
    ** Successive calls to getAsyncJobCallback() when no explicit callback was set
    ** should return the same lazily-created instance (idempotent).
    *******************************************************************************/
   @Test
   void testGetAsyncJobCallback_lazySingleton_sameInstanceOnRepeatCalls()
   {
      ConcreteInput input = new ConcreteInput();

      AsyncJobCallback first  = input.getAsyncJobCallback();
      AsyncJobCallback second = input.getAsyncJobCallback();

      assertThat(first).isSameAs(second);
   }



   /*******************************************************************************
    ** When a caller explicitly sets a callback, getAsyncJobCallback() should
    ** return that exact instance — the lazy-create path must not overwrite it.
    *******************************************************************************/
   @Test
   void testSetAsyncJobCallback_returnedByGetter()
   {
      ConcreteInput    input    = new ConcreteInput();
      AsyncJobCallback explicit = new NonPersistedAsyncJobCallback(java.util.UUID.randomUUID(), new AsyncJobStatus().withJobName("explicit"));

      input.setAsyncJobCallback(explicit);

      assertThat(input.getAsyncJobCallback()).isSameAs(explicit);
   }



   /*******************************************************************************
    ** getActionIdentity() should return the simple class name of the concrete
    ** subclass, not "AbstractActionInput" — used in log messages and job names.
    *******************************************************************************/
   @Test
   void testGetActionIdentity_returnsConcreteSimpleName()
   {
      ConcreteInput input = new ConcreteInput();

      assertThat(input.getActionIdentity()).isEqualTo("ConcreteInput");
   }



   /*******************************************************************************
    ** The auto-created lazy callback must be usable immediately — calling
    ** updateStatus on it should not throw (NonPersistedAsyncJobCallback is a
    ** no-op persister, so no external state is required).
    *******************************************************************************/
   @Test
   void testGetAsyncJobCallback_lazyCallback_usableWithoutExternalState()
   {
      ConcreteInput input = new ConcreteInput();

      AsyncJobCallback callback = input.getAsyncJobCallback();

      org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> callback.updateStatus("running", 1, 10));
   }

}
