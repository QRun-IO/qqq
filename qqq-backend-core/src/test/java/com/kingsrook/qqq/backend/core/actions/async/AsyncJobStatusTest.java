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

package com.kingsrook.qqq.backend.core.actions.async;


import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for AsyncJobStatus — covering toString(), default field values,
 ** and all getter/setter round-trips.
 *******************************************************************************/
class AsyncJobStatusTest extends BaseTest
{

   /*******************************************************************************
    ** toString() should include state, message, current, total, and caughtException.
    *******************************************************************************/
   @Test
   void testToString_populatedStatus_includesAllFields()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setState(AsyncJobState.RUNNING);
      status.setMessage("Processing");
      status.setCurrent(5);
      status.setTotal(10);
      status.setCaughtException(new RuntimeException("oops"));

      String result = status.toString();

      // assert that toString() contains state, message, current, total, and caughtException
      assertThat(result)
         .contains("state=RUNNING")
         .contains("message='Processing'")
         .contains("current=5")
         .contains("total=10")
         .contains("caughtException=");
   }



   /*******************************************************************************
    ** toString() on a freshly constructed status (all nulls) should not throw.
    *******************************************************************************/
   @Test
   void testToString_defaultStatus_doesNotThrow()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      // assert that toString() completes without exception and returns a non-null string
      assertThat(status.toString()).isNotNull();
   }



   /*******************************************************************************
    ** cancelRequested must default to false on a new instance.
    *******************************************************************************/
   @Test
   void testCancelRequested_defaultIsFalse()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      // assert that cancelRequested is false immediately after construction
      assertThat(status.getCancelRequested()).isFalse();
   }



   /*******************************************************************************
    ** Setter/getter round-trip for cancelRequested.
    *******************************************************************************/
   @Test
   void testSetCancelRequested_roundTrip()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setCancelRequested(true);
      // assert that getCancelRequested() returns the value that was set
      assertThat(status.getCancelRequested()).isTrue();
   }



   /*******************************************************************************
    ** Setter/getter round-trip for jobName including fluent withJobName().
    *******************************************************************************/
   @Test
   void testJobName_setterGetterAndFluent()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setJobName("myJob");
      // assert that getJobName() returns the value that was set
      assertThat(status.getJobName()).isEqualTo("myJob");

      AsyncJobStatus fluent = status.withJobName("anotherJob");
      // assert that withJobName() returns the same instance and updates the field
      assertThat(fluent).isSameAs(status);
      assertThat(status.getJobName()).isEqualTo("anotherJob");
   }



   /*******************************************************************************
    ** Setter/getter round-trip for state.
    *******************************************************************************/
   @Test
   void testState_setterGetter()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setState(AsyncJobState.COMPLETE);
      // assert that getState() returns COMPLETE
      assertThat(status.getState()).isEqualTo(AsyncJobState.COMPLETE);
   }



   /*******************************************************************************
    ** Setter/getter round-trip for message.
    *******************************************************************************/
   @Test
   void testMessage_setterGetter()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setMessage("Step 3 of 5");
      // assert that getMessage() returns the message that was set
      assertThat(status.getMessage()).isEqualTo("Step 3 of 5");
   }



   /*******************************************************************************
    ** Setter/getter round-trip for current and total.
    *******************************************************************************/
   @Test
   void testCurrentAndTotal_setterGetter()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setCurrent(3);
      status.setTotal(7);
      // assert that getCurrent() and getTotal() return the values that were set
      assertThat(status.getCurrent()).isEqualTo(3);
      assertThat(status.getTotal()).isEqualTo(7);
   }



   /*******************************************************************************
    ** Setter/getter round-trip for caughtException.
    *******************************************************************************/
   @Test
   void testCaughtException_setterGetter()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      RuntimeException cause = new RuntimeException("test cause");
      status.setCaughtException(cause);
      // assert that getCaughtException() returns the exact exception that was set
      assertThat(status.getCaughtException()).isSameAs(cause);
   }

}
