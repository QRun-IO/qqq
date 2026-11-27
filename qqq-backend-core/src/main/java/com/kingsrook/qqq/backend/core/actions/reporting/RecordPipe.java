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

package com.kingsrook.qqq.backend.core.actions.reporting;


import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.utils.SleepUtils;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeConsumer;


/*******************************************************************************
 ** Object to connect a producer of records with a consumer.
 ** Best for those to be on different threads, to avoid deadlock.
 *******************************************************************************/
public class RecordPipe
{
   private static final QLogger LOG = QLogger.getLogger(RecordPipe.class);

   private static final long BLOCKING_SLEEP_MILLIS = 100;
   private static final int  DEFAULT_CAPACITY      = 1_000;

   private static long MAX_SLEEP_LOOP_MILLIS = 300_000; // 5 minutes

   private int capacity = DEFAULT_CAPACITY;
   private ArrayBlockingQueue<QRecord> queue = new ArrayBlockingQueue<>(capacity);

   private volatile boolean isTerminated = false;

   private UnsafeConsumer<List<QRecord>, QException> postRecordActions = null;

   //////////////////////////////////////////////////////////////////////////////
   // count of records actually accepted into the queue (never those dropped  //
   // because the pipe was terminated).  volatile, as the consumer reads it.  //
   //////////////////////////////////////////////////////////////////////////////
   private volatile int totalRecordCount = 0;

   ////////////////////////////////////////////////////////////////////////////
   // guards terminate vs. each offer, so no record is accepted after the    //
   // pipe is terminated (a terminate cannot slip between check and offer).  //
   ////////////////////////////////////////////////////////////////////////////
   private final Object offerLock = new Object();



   /***************************************************************************
    ** result of one attempt to put a record in the queue
    ***************************************************************************/
   private enum OfferResult
   {
      ACCEPTED,
      FULL,
      TERMINATED
   }



   /*******************************************************************************
    ** Default constructor.
    *******************************************************************************/
   public RecordPipe()
   {

   }



   /*******************************************************************************
    ** Construct a record pipe, with an alternative capacity for the internal queue.
    **
    ** overrideCapacity is allowed to be null - in which case, DEFAULT_CAPACITY is used.
    *******************************************************************************/
   public RecordPipe(Integer overrideCapacity)
   {
      this.capacity = Objects.requireNonNullElse(overrideCapacity, DEFAULT_CAPACITY);
      queue = new ArrayBlockingQueue<>(this.capacity);
   }



   /*******************************************************************************
    ** Turn off the pipe.  Stop accepting new records (just ignore them in the add
    ** method).  Clear the existing queue.  Don't return any more records.  Note that
    ** if consumeAvailableRecords was running in another thread, it may still return
    ** some records that it read before this call.
    *******************************************************************************/
   public void terminate()
   {
      synchronized(offerLock)
      {
         isTerminated = true;
         queue.clear();
      }
   }



   /*******************************************************************************
    ** Add a record to the pipe.  Will block if the pipe is full.  Will noop if pipe is terminated.
    *******************************************************************************/
   public void addRecord(QRecord record) throws QException
   {
      if(isTerminated)
      {
         return;
      }

      if(postRecordActions != null)
      {
         /////////////////////////////////////////////////////////////////////////////////
         // QueryAction.postRecordActions requires a modifiable list - and may remove,   //
         // replace, or add records in it - so give it a fresh list (never shared state //
         // that a throwing callback could leave stale), and add whatever it leaves.    //
         /////////////////////////////////////////////////////////////////////////////////
         List<QRecord> records = new ArrayList<>(1);
         records.add(record);
         postRecordActions.run(records);
         for(QRecord postProcessedRecord : records)
         {
            if(doAddRecord(postProcessedRecord))
            {
               totalRecordCount++;
            }
         }
         return;
      }

      if(doAddRecord(record))
      {
         totalRecordCount++;
      }
   }



   /*******************************************************************************
    ** Private internal version of add record - assumes the postRecordActions have
    ** already ran.
    *******************************************************************************/
   private boolean doAddRecord(QRecord record)
   {
      OfferResult offerResult = tryOffer(record);

      if(OfferResult.FULL.equals(offerResult))
      {
         LOG.debug("Pipe is full.  Waiting.");
         long sleepLoopStartTime = System.currentTimeMillis();
         long now                = System.currentTimeMillis();
         while(OfferResult.FULL.equals(offerResult))
         {
            if(now - sleepLoopStartTime > MAX_SLEEP_LOOP_MILLIS)
            {
               LOG.warn("Giving up adding record to pipe, due to pipe being full for more than " + MAX_SLEEP_LOOP_MILLIS + " millis");
               throw (new IllegalStateException("Giving up adding record to pipe, due to pipe staying full too long."));
            }
            LOG.trace("Record pipe.add failed (due to full pipe).  Blocking.");
            SleepUtils.sleep(BLOCKING_SLEEP_MILLIS, TimeUnit.MILLISECONDS);
            offerResult = tryOffer(record);
            now = System.currentTimeMillis();
         }
         LOG.debug("Pipe has opened up.  Resuming.");
      }

      return (OfferResult.ACCEPTED.equals(offerResult));
   }



   /*******************************************************************************
    ** One attempt to put a record in the queue - atomically with respect to
    ** terminate, so nothing is accepted once the pipe is terminated.
    *******************************************************************************/
   private OfferResult tryOffer(QRecord record)
   {
      synchronized(offerLock)
      {
         if(isTerminated)
         {
            return (OfferResult.TERMINATED);
         }
         return (queue.offer(record) ? OfferResult.ACCEPTED : OfferResult.FULL);
      }
   }



   /*******************************************************************************
    ** Add a list of records to the pipe.  Will block if the pipe is full.  Will noop if pipe is terminated.
    *******************************************************************************/
   public void addRecords(List<QRecord> records) throws QException
   {
      if(isTerminated)
      {
         return;
      }

      if(postRecordActions != null)
      {
         postRecordActions.run(records);
      }

      //////////////////////////////////////////////////////////////////////////////////////////////////
      // make sure to go to the private version of doAddRecord - to avoid re-running the post-actions //
      // - and count only the records actually accepted (none, once the pipe is terminated).          //
      //////////////////////////////////////////////////////////////////////////////////////////////////
      for(QRecord record : records)
      {
         if(doAddRecord(record))
         {
            totalRecordCount++;
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public List<QRecord> consumeAvailableRecords()
   {
      List<QRecord> rs = new ArrayList<>();

      while(!isTerminated)
      {
         QRecord record = queue.poll();
         if(record == null)
         {
            break;
         }
         rs.add(record);
      }

      return (rs);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public int countAvailableRecords()
   {
      if(isTerminated)
      {
         return (0);
      }

      return (queue.size());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void setPostRecordActions(UnsafeConsumer<List<QRecord>, QException> postRecordActions)
   {
      this.postRecordActions = postRecordActions;
   }



   /*******************************************************************************
    ** Getter for capacity
    **
    *******************************************************************************/
   public int getCapacity()
   {
      return capacity;
   }



   /*******************************************************************************
    ** Getter for recordCount
    **
    *******************************************************************************/
   public int getTotalRecordCount()
   {
      return totalRecordCount;
   }
}
