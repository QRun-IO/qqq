/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.instances;


import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.health.HealthMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsTables;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.savedreports.RenderedReport;
import com.kingsrook.qqq.backend.core.model.savedreports.SavedReportsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.savedviews.SavedView;
import com.kingsrook.qqq.backend.core.model.savedviews.SavedViewsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.model.statusmessages.RecordVersionConflictError;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A table's modifyDate is its record version: an update that carries the
 ** version its author read is refused when the row changed since.  Core's own
 ** updates of its own tables never carry one, so they are never refused - also
 ** when several of them write the same row at once (a worker's heartbeat, a
 ** health result, a saved view, a rendered report).
 *******************************************************************************/
class CoreTablesRecordVersionTest extends BaseTest
{
   private static final int THREADS            = 8;
   private static final int UPDATES_PER_THREAD = 25;



   /*******************************************************************************
    ** Each of these rows is updated by several threads at once, the way core
    ** updates it (QQQ's update action, no expected version): every update is
    ** accepted, createDate is untouched and modifyDate ends later than it began.
    *******************************************************************************/
   @Test
   void testCoreUpdatesOfItsOwnTablesAreNotRefusedUnderConcurrency() throws Exception
   {
      QInstance instance = QContext.getQInstance();
      new DurableJobsMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, null);
      new HealthMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, null);
      new SavedViewsMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, null);
      new SavedReportsMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, TestUtils.MEMORY_BACKEND_NAME, null);
      new QInstanceEnricher(instance).enrich();
      QContext.init(instance, systemSession(instance));
      CapturedContext context = QContext.capture();
      String          userId  = QContext.getQSession().getUser().getIdReference();

      Map<String, QRecord> rows = Map.of(
         DurableJobsTables.TABLE_WORKER, new QRecord().withValue("podId", "pod-a").withValue("threads", 0),
         DurableJobsTables.TABLE_UPLOAD, new QRecord().withValue("ref", "ref-a").withValue("sizeBytes", 0L),
         HealthMetaDataProvider.RESULT_TABLE, new QRecord().withValue("healthCheckId", 1).withValue("slot", 1L).withValue("onDemandRequestId", "").withValue("latencyMs", 0L),
         HealthMetaDataProvider.COMPONENT_TABLE, new QRecord().withValue("name", "component-a").withValue("checksUp", 0),
         SavedView.TABLE_NAME, new QRecord().withValue("label", "view").withValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY).withValue("userId", userId).withValue("viewJson", "{}"),
         RenderedReport.TABLE_NAME, new QRecord().withValue("savedReportId", 1).withValue("userId", userId).withValue("rowCount", 0));
      Map<String, String> fieldToChange = Map.of(
         DurableJobsTables.TABLE_WORKER, "threads",
         DurableJobsTables.TABLE_UPLOAD, "sizeBytes",
         HealthMetaDataProvider.RESULT_TABLE, "latencyMs",
         HealthMetaDataProvider.COMPONENT_TABLE, "checksUp",
         SavedView.TABLE_NAME, "label",
         RenderedReport.TABLE_NAME, "rowCount");

      for(Map.Entry<String, QRecord> entry : rows.entrySet())
      {
         String tableName = entry.getKey();
         assertThat(instance.getTable(tableName).getRecordVersionField()).as(tableName + " record version").isEqualTo("modifyDate");

         QRecord inserted = new InsertAction().execute(new InsertInput(tableName).withRecord(entry.getValue())).getRecords().get(0);
         assertThat(inserted.getErrors()).as(tableName).isEmpty();

         ExecutorService      executor = Executors.newFixedThreadPool(THREADS);
         List<Future<String>> futures  = new ArrayList<>();
         try
         {
            for(int thread = 0; thread < THREADS; thread++)
            {
               int      threadNo = thread;
               Callable<String> updates = () ->
               {
                  QContext.init(context);
                  try
                  {
                     for(int i = 0; i < UPDATES_PER_THREAD; i++)
                     {
                        Object value = "label".equals(fieldToChange.get(tableName)) ? ("label " + threadNo + "/" + i) : (Object) (threadNo * 1000 + i);
                        QRecord updated = new UpdateAction().execute(new UpdateInput(tableName).withRecord(new QRecord()
                           .withValue("id", inserted.getValue("id")).withValue(fieldToChange.get(tableName), (java.io.Serializable) value))).getRecords().get(0);
                        if(!updated.getErrors().isEmpty())
                        {
                           return (tableName + ": " + updated.getErrors());
                        }
                     }
                     return (null);
                  }
                  finally
                  {
                     QContext.clear();
                  }
               };
               futures.add(executor.submit(updates));
            }

            for(Future<String> future : futures)
            {
               assertThat(future.get(60, TimeUnit.SECONDS)).as("an update core makes of its own table was refused").isNull();
            }
         }
         finally
         {
            executor.shutdownNow();
         }

         QRecord stored = new GetAction().execute(new GetInput(tableName).withPrimaryKey(inserted.getValue("id"))).getRecord();
         assertThat(stored.getValueInstant("createDate")).as(tableName).isEqualTo(inserted.getValueInstant("createDate"));
         assertThat(stored.getValueInstant("modifyDate")).as(tableName).isAfter(inserted.getValueInstant("modifyDate"));
      }
   }



   /*******************************************************************************
    ** What a record version is for: an update that carries a version (as an
    ** interface that edits a record may) is refused once the row has changed,
    ** and accepted with the row's current version.
    *******************************************************************************/
   @Test
   void testAnUpdateThatCarriesAStaleVersionIsRefused() throws Exception
   {
      QInstance instance = QContext.getQInstance();
      new SavedViewsMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, null);
      new QInstanceEnricher(instance).enrich();
      QContext.init(instance, systemSession(instance));

      QRecord inserted = new InsertAction().execute(new InsertInput(SavedView.TABLE_NAME).withRecord(new QRecord()
         .withValue("label", "view").withValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY).withValue("userId", QContext.getQSession().getUser().getIdReference()).withValue("viewJson", "{}"))).getRecords().get(0);
      Instant read = inserted.getValueInstant("modifyDate");

      Thread.sleep(5);
      assertThat(update(inserted, "by core", null).getErrors()).isEmpty();

      QRecord refused = update(inserted, "by a person", read);
      assertThat(refused.getErrors()).isNotEmpty().allMatch(error -> error instanceof RecordVersionConflictError);

      Instant current = new GetAction().execute(new GetInput(SavedView.TABLE_NAME).withPrimaryKey(inserted.getValue("id"))).getRecord().getValueInstant("modifyDate");
      assertThat(update(inserted, "by a person", current).getErrors()).isEmpty();
   }



   /*******************************************************************************
    ** Core's own session, with a user id for the tables that record an owner.
    *******************************************************************************/
   private static QSession systemSession(QInstance instance)
   {
      QSession session = new QSystemUserSession(instance);
      session.setUser(new QUser().withIdReference("core").withFullName("Core"));
      return (session);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord update(QRecord row, String label, Instant expectedVersion) throws Exception
   {
      UpdateInput input = new UpdateInput(SavedView.TABLE_NAME).withRecord(new QRecord().withValue("id", row.getValue("id")).withValue("label", label));
      if(expectedVersion != null)
      {
         input.withExpectedVersions(Map.of(row.getValue("id"), expectedVersion.toString()));
      }
      return (new UpdateAction().execute(input).getRecords().get(0));
   }
}
