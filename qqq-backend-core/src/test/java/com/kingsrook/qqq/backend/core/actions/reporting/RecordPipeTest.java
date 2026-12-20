/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.tables.UniqueKey;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for RecordPipe and subclasses
 *******************************************************************************/
class RecordPipeTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void test() throws QException
   {
      sendRecordsThroughPipeAndAssertCount(new RecordPipe());

      ////////////////////////////////////////////////
      // buffered pipes, w/o specifying buffer size //
      ////////////////////////////////////////////////
      sendRecordsThroughPipeAndAssertCount(new BufferedRecordPipe());
      sendRecordsThroughPipeAndAssertCount(new RecordPipeBufferedWrapper(new RecordPipe()));

      ////////////////////////////////////////////////////////////////////////
      // buffered pipes, w/ buffer sizes that will trigger multiple flushes //
      ////////////////////////////////////////////////////////////////////////
      for(int i = 1; i <= 5; i++)
      {
         sendRecordsThroughPipeAndAssertCount(new BufferedRecordPipe(i));
         sendRecordsThroughPipeAndAssertCount(new RecordPipeBufferedWrapper(i, new RecordPipe()));
      }

      sendRecordsThroughPipeAndAssertCount(new DistinctFilteringRecordPipe(new UniqueKey("id")));
   }



   /***************************************************************************
    *
    ***************************************************************************/
   private void sendRecordsThroughPipeAndAssertCount(RecordPipe recordPipe) throws QException
   {
      /////////////////////////////////////////////////////////
      // add records, with alternating scalar and list calls //
      /////////////////////////////////////////////////////////
      recordPipe.addRecord(new QRecord().withValue("id", 1));
      recordPipe.addRecords(List.of(new QRecord().withValue("id", 2), new QRecord().withValue("id", 3)));
      recordPipe.addRecord(new QRecord().withValue("id", 4));
      recordPipe.addRecord(new QRecord().withValue("id", 5));

      if(recordPipe instanceof BufferedRecordPipe bufferedRecordPipe)
      {
         /////////////////////////////////////////////
         // execute a final flush on buffered pipes //
         /////////////////////////////////////////////
         bufferedRecordPipe.finalFlush();
      }

      if(recordPipe instanceof RecordPipeBufferedWrapper recordPipeBufferedWrapper)
      {
         ///////////////////////////////////////////////////////////
         // get data from the wrapped pipe, for buffered wrappers //
         ///////////////////////////////////////////////////////////
         recordPipe = recordPipeBufferedWrapper.getWrappedPipe();
      }

      ///////////////////////////////////////////////
      // assert about the number of output records //
      ///////////////////////////////////////////////
      List<QRecord> outputRecords = recordPipe.consumeAvailableRecords();
      assertEquals(5, outputRecords.size());
      assertEquals(5, recordPipe.getTotalRecordCount());

      ///////////////////////////////////////////////////////
      // assert records came through in the expected order //
      ///////////////////////////////////////////////////////
      assertEquals(1, outputRecords.get(0).getValue("id"));
      assertEquals(2, outputRecords.get(1).getValue("id"));
      assertEquals(3, outputRecords.get(2).getValue("id"));
      assertEquals(4, outputRecords.get(3).getValue("id"));
      assertEquals(5, outputRecords.get(4).getValue("id"));
   }



   /*******************************************************************************
    ** Single-record post-processing may remove, replace or expand the record -
    ** and a callback that throws leaves no stale state behind (#491).
    *******************************************************************************/
   @Test
   void testSingleRecordPostProcessingCanRemoveOrExpand() throws QException
   {
      RecordPipe recordPipe = new RecordPipe();
      recordPipe.setPostRecordActions(records ->
      {
         Integer id = records.get(0).getValueInteger("id");
         if(id == 1)
         {
            records.clear();
         }
         else if(id == 10)
         {
            records.add(new QRecord().withValue("id", 11));
         }
         else if(id == 99)
         {
            throw (new QException("callback failed"));
         }
      });

      recordPipe.addRecord(new QRecord().withValue("id", 1));
      assertEquals(0, recordPipe.consumeAvailableRecords().size());

      recordPipe.addRecord(new QRecord().withValue("id", 10));
      assertEquals(List.of(10, 11), recordPipe.consumeAvailableRecords().stream().map(r -> r.getValueInteger("id")).toList());

      assertThrows(QException.class, () -> recordPipe.addRecord(new QRecord().withValue("id", 99)));
      recordPipe.addRecord(new QRecord().withValue("id", 5));
      assertEquals(List.of(5), recordPipe.consumeAvailableRecords().stream().map(r -> r.getValueInteger("id")).toList());
      assertEquals(3, recordPipe.getTotalRecordCount());
   }



   /*******************************************************************************
    ** Once terminated, writes (single, bulk, or terminated by a callback) are
    ** neither accepted nor counted (#492).
    *******************************************************************************/
   @Test
   void testNoWritesAcceptedOrCountedAfterTermination() throws QException
   {
      RecordPipe recordPipe = new RecordPipe();
      recordPipe.addRecord(new QRecord().withValue("id", 1));
      recordPipe.terminate();

      recordPipe.addRecord(new QRecord().withValue("id", 2));
      recordPipe.addRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 3), new QRecord().withValue("id", 4))));
      assertEquals(1, recordPipe.getTotalRecordCount());
      assertEquals(0, recordPipe.countAvailableRecords());

      ////////////////////////////////////////////////////////////////
      // a post-record callback that terminates the pipe mid-write //
      ////////////////////////////////////////////////////////////////
      RecordPipe callbackPipe = new RecordPipe();
      callbackPipe.setPostRecordActions(records -> callbackPipe.terminate());
      callbackPipe.addRecord(new QRecord().withValue("id", 1));
      callbackPipe.addRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2))));
      assertEquals(0, callbackPipe.getTotalRecordCount());
   }

}