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

package com.kingsrook.qqq.backend.core.actions.async;


import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for the async job model classes:
 **   AsyncJobState (enum), AsyncJobStatus (POJO), JobGoingAsyncException.
 *******************************************************************************/
class AsyncJobModelTest
{

   ///////////////////////////////////////////////////////////////////////////
   // AsyncJobState                                                          //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** All three enum constants must be reachable via valueOf.
    *******************************************************************************/
   @Test
   void testAsyncJobState_allValuesAvailable()
   {
      assertEquals(AsyncJobState.RUNNING, AsyncJobState.valueOf("RUNNING"));
      assertEquals(AsyncJobState.COMPLETE, AsyncJobState.valueOf("COMPLETE"));
      assertEquals(AsyncJobState.ERROR, AsyncJobState.valueOf("ERROR"));
   }



   /*******************************************************************************
    ** values() must return exactly the declared constants, in declaration order.
    *******************************************************************************/
   @Test
   void testAsyncJobState_valuesCount_andOrder()
   {
      AsyncJobState[] values = AsyncJobState.values();
      assertEquals(3, values.length);
      assertEquals(AsyncJobState.RUNNING, values[0]);
      assertEquals(AsyncJobState.COMPLETE, values[1]);
      assertEquals(AsyncJobState.ERROR, values[2]);
   }



   ///////////////////////////////////////////////////////////////////////////
   // AsyncJobStatus — getters/setters                                       //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** All fields start as null / false on a freshly constructed object.
    *******************************************************************************/
   @Test
   void testAsyncJobStatus_defaultValues_allNullOrFalse()
   {
      AsyncJobStatus status = new AsyncJobStatus();

      assertNull(status.getState());
      assertNull(status.getMessage());
      assertNull(status.getCurrent());
      assertNull(status.getTotal());
      assertNull(status.getCaughtException());
      assertNull(status.getJobName());
      assertFalse(status.getCancelRequested());
   }



   /*******************************************************************************
    ** Each setter/getter pair round-trips correctly.
    *******************************************************************************/
   @Test
   void testAsyncJobStatus_settersAndGetters_roundTrip()
   {
      RuntimeException ex     = new RuntimeException("failure");
      AsyncJobStatus   status = new AsyncJobStatus();

      status.setState(AsyncJobState.RUNNING);
      status.setMessage("processing item 5");
      status.setCurrent(5);
      status.setTotal(10);
      status.setCaughtException(ex);
      status.setCancelRequested(true);
      status.setJobName("importJob");

      assertEquals(AsyncJobState.RUNNING, status.getState());
      assertEquals("processing item 5", status.getMessage());
      assertEquals(5, status.getCurrent());
      assertEquals(10, status.getTotal());
      assertEquals(ex, status.getCaughtException());
      assertTrue(status.getCancelRequested());
      assertEquals("importJob", status.getJobName());
   }



   /*******************************************************************************
    ** Fluent withJobName returns the same instance.
    *******************************************************************************/
   @Test
   void testAsyncJobStatus_withJobName_returnsSelf()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      AsyncJobStatus returned = status.withJobName("myJob");

      assertThat(returned).isSameAs(status);
      assertEquals("myJob", status.getJobName());
   }



   ///////////////////////////////////////////////////////////////////////////
   // AsyncJobStatus — toString                                              //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** toString should include state, message, current, and total.
    *******************************************************************************/
   @Test
   void testAsyncJobStatus_toString_includesKeyFields()
   {
      AsyncJobStatus status = new AsyncJobStatus();
      status.setState(AsyncJobState.COMPLETE);
      status.setMessage("done");
      status.setCurrent(100);
      status.setTotal(100);

      String str = status.toString();
      assertThat(str).contains("COMPLETE");
      assertThat(str).contains("done");
      assertThat(str).contains("100");
   }



   /*******************************************************************************
    ** toString on a default (all-null) instance should not throw.
    *******************************************************************************/
   @Test
   void testAsyncJobStatus_toString_withNullFields_noException()
   {
      String str = new AsyncJobStatus().toString();
      assertNotNull(str);
      assertThat(str).contains("AsyncJobStatus");
   }



   ///////////////////////////////////////////////////////////////////////////
   // JobGoingAsyncException                                                 //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Constructor stores the jobUUID and getJobUUID returns it.
    *******************************************************************************/
   @Test
   void testJobGoingAsyncException_getJobUUID_returnsConstructorArg()
   {
      String jobUUID = "abc-123-uuid";
      JobGoingAsyncException ex = new JobGoingAsyncException(jobUUID);

      assertEquals(jobUUID, ex.getJobUUID());
   }



   /*******************************************************************************
    ** JobGoingAsyncException is a checked Exception (not RuntimeException), so it
    ** must be declared in throws clauses or caught.
    *******************************************************************************/
   @Test
   void testJobGoingAsyncException_isCheckedException()
   {
      JobGoingAsyncException ex = new JobGoingAsyncException("uuid-x");
      assertThat(ex).isInstanceOf(Exception.class);
      assertThat(ex).isNotInstanceOf(RuntimeException.class);
   }



   /*******************************************************************************
    ** Null jobUUID is stored as-is (no NPE in constructor or getter).
    *******************************************************************************/
   @Test
   void testJobGoingAsyncException_nullUUID_noException()
   {
      JobGoingAsyncException ex = new JobGoingAsyncException(null);
      assertNull(ex.getJobUUID());
   }

}
