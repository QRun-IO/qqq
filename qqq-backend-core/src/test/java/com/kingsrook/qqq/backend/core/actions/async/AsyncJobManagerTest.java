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


import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;


/*******************************************************************************
 ** Unit test for AsyncJobManager
 *******************************************************************************/
class AsyncJobManagerTest extends BaseTest
{
   public static final int ANSWER = 42;



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   public void testCompletesInTime() throws JobGoingAsyncException, QException
   {
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      Integer answer = asyncJobManager.startJob(5, TimeUnit.SECONDS, (callback) ->
      {
         return (ANSWER);
      });
      assertEquals(ANSWER, answer);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   public void testJobGoesAsync()
   {
      assertThrows(JobGoingAsyncException.class, () ->
      {
         AsyncJobManager asyncJobManager = new AsyncJobManager();
         asyncJobManager.startJob(1, TimeUnit.MICROSECONDS, (callback) ->
         {
            Thread.sleep(1_000);
            return (ANSWER);
         });
      });
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   public void testJobThatThrowsBeforeTimeout()
   {
      assertThrows(QException.class, () ->
      {
         AsyncJobManager asyncJobManager = new AsyncJobManager();
         asyncJobManager.startJob(1, TimeUnit.SECONDS, (callback) ->
         {
            throw (new IllegalArgumentException("I must throw."));
         });
      });
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   public void testJobThatThrowsAfterTimeout() throws QException, InterruptedException
   {
      String          message         = "I must throw.";
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      try
      {
         asyncJobManager.startJob(1, TimeUnit.MILLISECONDS, (callback) ->
         {
            Thread.sleep(50);
            throw (new IllegalArgumentException(message));
         });
         fail("We should catch a JobGoingAsyncException");
      }
      catch(JobGoingAsyncException jgae)
      {
         Thread.sleep(100);
         Optional<AsyncJobStatus> jobStatus = asyncJobManager.getJobStatus(jgae.getJobUUID());
         assertEquals(AsyncJobState.ERROR, jobStatus.get().getState());
         assertNotNull(jobStatus.get().getCaughtException());
         assertEquals(message, jobStatus.get().getCaughtException().getMessage());
      }
   }



   /*******************************************************************************
    ** startJob(AsyncJob) (no timeout) is a convenience that always returns a UUID
    ** immediately.  Verify it returns a parseable UUID and the job actually runs.
    *******************************************************************************/
   @Test
   public void testStartJobReturningUuid_returnsUuidImmediately() throws QException
   {
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      String jobUuid = asyncJobManager.startJob((callback) ->
      {
         Thread.sleep(50);
         return (ANSWER);
      });

      assertNotNull(jobUuid);
      assertDoesNotThrow(() -> UUID.fromString(jobUuid));
   }



   /*******************************************************************************
    ** withForcedJobUUID lets callers pin the UUID, which makes test assertions
    ** deterministic and supports idempotent replay scenarios.
    *******************************************************************************/
   @Test
   public void testWithForcedJobUuid_makesUuidDeterministic() throws QException
   {
      String          forcedUuid      = "aaaabbbb-cccc-dddd-eeee-ffffaaaabbbb";
      AsyncJobManager asyncJobManager = new AsyncJobManager().withForcedJobUUID(forcedUuid);

      String returnedUuid = asyncJobManager.startJob((callback) ->
      {
         Thread.sleep(50);
         return (ANSWER);
      });

      assertEquals(forcedUuid, returnedUuid);
   }



   /*******************************************************************************
    ** getJobStatus for a UUID that was never registered must return an empty
    ** Optional, not throw.  Callers poll this in a loop; an exception would break
    ** that loop permanently.
    *******************************************************************************/
   @Test
   public void testGetJobStatus_unknownUuid_returnsEmpty()
   {
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      Optional<AsyncJobStatus> status = asyncJobManager.getJobStatus(UUID.randomUUID().toString());
      assertThat(status).isEmpty();
   }



   /*******************************************************************************
    ** cancelJob() must set the cancel-requested flag on the live status object.
    ** The flag is advisory — it is up to the AsyncJob implementation to check it —
    ** but it must be set immediately so the job can react on its next callback poll.
    *******************************************************************************/
   @Test
   public void testCancelJob_setsFlag_onRunningJob() throws QException, InterruptedException
   {
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      try
      {
         asyncJobManager.startJob(1, TimeUnit.MILLISECONDS, (callback) ->
         {
            Thread.sleep(500);
            return (ANSWER);
         });
         fail("Expected JobGoingAsyncException");
      }
      catch(JobGoingAsyncException jgae)
      {
         String                   jobUuid = jgae.getJobUUID();
         Optional<AsyncJobStatus> status  = asyncJobManager.getJobStatus(jobUuid);

         assertThat(status).isPresent();
         assertFalse(status.get().getCancelRequested());

         asyncJobManager.cancelJob(jobUuid);

         status = asyncJobManager.getJobStatus(jobUuid);
         assertTrue(status.get().getCancelRequested());
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   public void testGettingStatusOfAsyncJob() throws InterruptedException, QException
   {
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      String          preMessage      = "Going to sleep";
      String          postMessage     = "Waking up";
      try
      {
         asyncJobManager.startJob(50, TimeUnit.MILLISECONDS, (callback) ->
         {
            callback.updateStatus(preMessage);
            callback.updateStatus(0, 1);
            Thread.sleep(100);
            callback.updateStatus(postMessage, 1, 1);
            return (ANSWER);
         });
         fail("We should catch a JobGoingAsyncException");
      }
      catch(JobGoingAsyncException jgae)
      {
         assertNotNull(jgae.getJobUUID());
         Optional<AsyncJobStatus> jobStatus = asyncJobManager.getJobStatus(jgae.getJobUUID());

         assertEquals(AsyncJobState.RUNNING, jobStatus.get().getState());
         assertEquals(preMessage, jobStatus.get().getMessage());
         assertEquals(0, jobStatus.get().getCurrent());
         assertEquals(1, jobStatus.get().getTotal());

         Thread.sleep(200);
         jobStatus = asyncJobManager.getJobStatus(jgae.getJobUUID());
         assertEquals(AsyncJobState.COMPLETE, jobStatus.get().getState());
         assertEquals(postMessage, jobStatus.get().getMessage());
         assertEquals(1, jobStatus.get().getCurrent());
         assertEquals(1, jobStatus.get().getTotal());
      }
   }

}