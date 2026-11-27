/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.backend.core.actions.async;


import java.io.Serializable;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.actions.reporting.BufferedRecordPipe;
import com.kingsrook.qqq.backend.core.actions.reporting.RecordPipe;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.utils.SleepUtils;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeFunction;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeSupplier;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 * Class that knows how to Run an asynchronous job (lambda, supplier) that writes into a
 * RecordPipe, with another lambda (consumer) that consumes records from the pipe.
 *
 * Takes care of the job status monitoring, blocking when the pipe is empty, etc.
 *
 * There is a feature flag (System property "qqq.AsyncRecordPipeLoop.doFinalFlushInSupplierThread")
 * to control where a finalFlush call on a {@link BufferedRecordPipe} takes place.
 * Originally this call happened after the supplier job was complete, but it was
 * (we believe) incorrectly done on the same thread as the consumer. This feature
 * flag (which defaults to true - the now-believed correct behavior) moves that
 * finalFlush call to be on the supplier thread to avoid deadlocks. But, if this
 * fix/change turns out to not be correct, one can set this system property to
 * anything other than "true" (recommended "false") to revert to the old behavior.
 *******************************************************************************/
public class AsyncRecordPipeLoop
{
   private static final QLogger LOG = QLogger.getLogger(AsyncRecordPipeLoop.class);

   private static final int TIMEOUT_AFTER_NO_RECORDS_MS = 10 * 60 * 1000;

   private static final int MAX_SLEEP_MS  = 1000;
   private static final int INIT_SLEEP_MS = 10;

   private Integer minRecordsToConsume = 10;
   private String  forcedJobUUID;

   ////////////////////////////////////////////////////////////////////////////
   // the callback of the job this loop runs within (e.g., a process step or //
   // report) - if cancellation of that job is requested, the loop stops,    //
   // cancelling its supplier job and terminating its pipe.                  //
   ////////////////////////////////////////////////////////////////////////////
   private AsyncJobCallback parentCallback;

   //////////////////////////////////////////////////////////////
   // feature flag - see class javadoc and usages inline below //
   //////////////////////////////////////////////////////////////
   private static boolean doFinalFlushInSupplierThread = System.getProperty("qqq.AsyncRecordPipeLoop.doFinalFlushInSupplierThread", "true").equalsIgnoreCase("true");


   /*******************************************************************************
    ** Run an async-record-pipe-loop.
    **
    ** @param jobName name for the async job thread
    ** @param recordLimit optionally, cancel the supplier/job after this number of records.
    *                     e.g., for a preview step.
    ** @param recordPipe constructed before this call, and used in both of the lambdas
    ** @param supplier lambda that adds records into the pipe.
    *                  e.g., a query or extract step.
    ** @param consumer lambda that consumes records from the pipe
    *                  e.g., a transform/load step.
    *******************************************************************************/
   public int run(String jobName, Integer recordLimit, RecordPipe recordPipe, UnsafeFunction<AsyncJobCallback, ? extends Serializable, QException> supplier, UnsafeSupplier<Integer, QException> consumer) throws QException
   {
      ///////////////////////////////////////////////////
      // start the extraction function as an async job //
      ///////////////////////////////////////////////////
      AsyncJobManager asyncJobManager = new AsyncJobManager();
      if(getForcedJobUUID() != null)
      {
         ////////////////////////////////////////////////////////////
         // if a forced job uuid is set, set it in the job manager //
         ////////////////////////////////////////////////////////////
         asyncJobManager.setForcedJobUUID(getForcedJobUUID());
      }

      String jobUUID = asyncJobManager.startJob(jobName, (callback) ->
      {
         /////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // originally this code just ran the supplier lambda here. However, we need to do a little bit more than that:     //
         // If the recordPipe is a BufferedRecordPipe, we need to call finalFlush() it after the supplier lambda completes  //
         // and critically, this needs to be on the same thread as the supplier, to avoid a potential deadlock in the pipe. //
         // And, since this is a tricky bit to know we're 100% confident changing, we'll wrap a feature flag around this    //
         // change (see below, after the loop, in the consumer thread, where we originally did this flush).                 //
         /////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         Serializable output = supplier.apply(callback);

         if(doFinalFlushInSupplierThread)
         {
            if(recordPipe instanceof BufferedRecordPipe bufferedRecordPipe)
            {
               bufferedRecordPipe.finalFlush();
            }
         }

         return (output);
      });
      LOG.debug("Started supplier job [" + jobUUID + "] for record pipe.");

      try
      {
         AsyncJobState  jobState       = AsyncJobState.RUNNING;
         AsyncJobStatus asyncJobStatus = null;

         int     recordCount           = 0;
         int     nextSleepMillis       = INIT_SLEEP_MS;
         long    lastReceivedRecordsAt = System.currentTimeMillis();
         long    jobStartTime          = System.currentTimeMillis();
         boolean everCalledConsumer    = false;

         ////////////////////////////////////////////////////////////////////////////
         // in case the pipe capacity has been made very small (useful in tests!), //
         // then make the minRecordsToConsume match it.                            //
         ////////////////////////////////////////////////////////////////////////////
         if(recordPipe.getCapacity() < minRecordsToConsume)
         {
            minRecordsToConsume = recordPipe.getCapacity();
         }

         while(jobState.equals(AsyncJobState.RUNNING))
         {
            throwIfParentCancelled();

            if(recordPipe.countAvailableRecords() < minRecordsToConsume)
            {
               ///////////////////////////////////////////////////////////////
               // if the pipe is too empty, sleep to let the producer work. //
               // todo - smarter sleep?  like get notified vs. sleep?       //
               ///////////////////////////////////////////////////////////////
               LOG.trace("Too few records are available in the pipe. Sleeping [" + nextSleepMillis + "] ms to give producer a chance to work");
               SleepUtils.sleep(nextSleepMillis, TimeUnit.MILLISECONDS);
               nextSleepMillis = Math.min(nextSleepMillis * 2, MAX_SLEEP_MS);

               long timeSinceLastReceivedRecord = System.currentTimeMillis() - lastReceivedRecordsAt;
               if(timeSinceLastReceivedRecord > TIMEOUT_AFTER_NO_RECORDS_MS)
               {
                  throw (new QException("Job appears to have stopped producing records (last record received " + timeSinceLastReceivedRecord + " ms ago)."));
               }
            }
            else
            {
               ////////////////////////////////////////////////////////////////////////////////////////////////////////
               // if the pipe has records, consume them.  reset the sleep timer so if we sleep again it'll be short. //
               ////////////////////////////////////////////////////////////////////////////////////////////////////////
               lastReceivedRecordsAt = System.currentTimeMillis();
               nextSleepMillis = INIT_SLEEP_MS;

               everCalledConsumer = true;
               recordCount += consumer.get();
               LOG.debug(String.format("Processed %,d records so far", recordCount));

               if(recordLimit != null && recordCount >= recordLimit)
               {
                  asyncJobManager.cancelJob(jobUUID);

                  ////////////////////////////////////////////////////////////////////////////////////////////////////
                  // in case the extract function doesn't recognize the cancellation request,                       //
                  // tell the pipe to "terminate" - meaning - flush its queue and just noop when given new records. //
                  // this should prevent anyone writing to such a pipe from potentially filling & blocking.         //
                  ////////////////////////////////////////////////////////////////////////////////////////////////////
                  recordPipe.terminate();

                  break;
               }
            }

            //////////////////////////////
            // refresh the job's status //
            //////////////////////////////
            Optional<AsyncJobStatus> optionalAsyncJobStatus = asyncJobManager.getJobStatus(jobUUID);
            if(optionalAsyncJobStatus.isEmpty())
            {
               /////////////////////////////////////////////////
               // todo - ... maybe some version of try-again? //
               /////////////////////////////////////////////////
               throw (new QException("Could not get status of job [" + jobUUID + "]"));
            }
            asyncJobStatus = optionalAsyncJobStatus.get();
            jobState = asyncJobStatus.getState();
         }

         /////////////////////////////////////////////////////////////////////////////////
         // in case it turns out that it isn't right to move this flush to the supplier //
         // thread, if this feature flag is not set to true, then do this flush here.   //
         /////////////////////////////////////////////////////////////////////////////////
         if(!doFinalFlushInSupplierThread)
         {
            if(recordPipe instanceof BufferedRecordPipe bufferedRecordPipe)
            {
               bufferedRecordPipe.finalFlush();
            }
         }

         LOG.debug("Job [" + jobUUID + "][" + jobName + "] completed with status: " + asyncJobStatus);

         ///////////////////////////////////
         // propagate errors from the job //
         ///////////////////////////////////
         if(asyncJobStatus != null && asyncJobStatus.getState().equals(AsyncJobState.ERROR))
         {
            throw (new QException("Job failed with an error", asyncJobStatus.getCaughtException()));
         }
         throwIfParentCancelled();

         ///////////////////////////////////////////////////////////////////////////////////////////
         // send the final records to the consumer                                                //
         // note - we'll only make this "final" call to the consumer if:                          //
         // - there are currently records in the pipe                                             //
         // - OR we never called the consumer (e.g., there were 0 rows produced by the supplier   //
         // This prevents cases where a consumer may get pages of records in the loop, but then   //
         // be called here post-loop w/ 0 records, and may interpret it as a sign that no records //
         // were ever supplied.                                                                   //
         ///////////////////////////////////////////////////////////////////////////////////////////
         if(recordPipe.countAvailableRecords() > 0 || !everCalledConsumer)
         {
            recordCount += consumer.get();
         }

         long endTime = System.currentTimeMillis();

         if(recordCount > 0)
         {
            LOG.debug("End of job summary", logPair("recordCount", recordCount), logPair("jobName", jobName), logPair("millis", endTime - jobStartTime), logPair("recordsPerSecond", 1000d * (recordCount / (.001d + (endTime - jobStartTime)))));
         }

         return (recordCount);
      }
      catch(QException | RuntimeException | Error e)
      {
         recordPipe.terminate();
         try
         {
            asyncJobManager.cancelJob(jobUUID);
         }
         catch(RuntimeException cancellationFailure)
         {
            e.addSuppressed(cancellationFailure);
         }
         throw e;
      }
   }



   /*******************************************************************************
    ** if the parent job has been asked to cancel, stop (the catch in run cancels
    ** the supplier job and terminates the pipe).
    *******************************************************************************/
   private void throwIfParentCancelled() throws QException
   {
      if(parentCallback != null && parentCallback.wasCancelRequested())
      {
         throw (new QUserFacingException("The job was cancelled."));
      }
   }



   /*******************************************************************************
    ** Fluent setter for parentCallback - the callback of the job this loop runs
    ** within, whose cancellation the loop observes (and passes to its supplier).
    *******************************************************************************/
   public AsyncRecordPipeLoop withParentCallback(AsyncJobCallback parentCallback)
   {
      this.parentCallback = parentCallback;
      return (this);
   }



   /*******************************************************************************
    ** Getter for minRecordsToConsume
    *******************************************************************************/
   public Integer getMinRecordsToConsume()
   {
      return (this.minRecordsToConsume);
   }



   /*******************************************************************************
    ** Setter for minRecordsToConsume
    *******************************************************************************/
   public void setMinRecordsToConsume(Integer minRecordsToConsume)
   {
      this.minRecordsToConsume = minRecordsToConsume;
   }



   /*******************************************************************************
    ** Fluent setter for minRecordsToConsume
    *******************************************************************************/
   public AsyncRecordPipeLoop withMinRecordsToConsume(Integer minRecordsToConsume)
   {
      this.minRecordsToConsume = minRecordsToConsume;
      return (this);
   }



   /*******************************************************************************
    ** Getter for forcedJobUUID
    *******************************************************************************/
   public String getForcedJobUUID()
   {
      return (this.forcedJobUUID);
   }



   /*******************************************************************************
    ** Setter for forcedJobUUID
    *******************************************************************************/
   public void setForcedJobUUID(String forcedJobUUID)
   {
      this.forcedJobUUID = forcedJobUUID;
   }



   /*******************************************************************************
    ** Fluent setter for forcedJobUUID
    *******************************************************************************/
   public AsyncRecordPipeLoop withForcedJobUUID(String forcedJobUUID)
   {
      this.forcedJobUUID = forcedJobUUID;
      return (this);
   }

}
