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

package com.kingsrook.qqq.backend.core.jobs;


import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.jobs.effects.EffectLease;
import com.kingsrook.qqq.backend.core.jobs.effects.EffectStatus;
import com.kingsrook.qqq.backend.core.jobs.effects.EffectStore;
import com.kingsrook.qqq.backend.core.jobs.effects.JobEffectType;
import com.kingsrook.qqq.backend.core.jobs.model.JobLease;
import com.kingsrook.qqq.backend.core.jobs.model.JobSourceType;
import com.kingsrook.qqq.backend.core.jobs.progress.JobLogLevel;
import com.kingsrook.qqq.backend.core.jobs.progress.JobLogWriter;
import com.kingsrook.qqq.backend.core.jobs.progress.JobProgressSnapshot;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The jobs kernel keeps the two standard dates on every table it writes: an
 ** insert sets createDate and modifyDate, and every later write - through
 ** QQQ's update action or through the kernel's own conditional updates
 ** (claims, heartbeats, checkpoints, progress) - moves modifyDate and leaves
 ** createDate, in the statement that write already runs.
 *******************************************************************************/
class DurableJobsStandardDatesTest extends DurableJobsTestBase
{

   /*******************************************************************************
    ** Launching a job writes the job, its chunk and its event: each has both dates,
    ** and a row that was only inserted (the chunk, the event) has the same instant
    ** in both.
    *******************************************************************************/
   @Test
   void testKernelInsertsSetBothDates() throws QException
   {
      Integer jobId = launch();

      /////////////////////////////////////////////////////////////////////////////
      // the launch inserts the job and then records its plan on it (an update) //
      /////////////////////////////////////////////////////////////////////////////
      QRecord job = store.getJob(jobId);
      assertThat(job.getValueInstant("createDate")).isNotNull();
      assertThat(job.getValueInstant("modifyDate")).isAfterOrEqualTo(job.getValueInstant("createDate"));
      assertInsertedOnly(chunk(jobId));

      List<QRecord> jobEvents = store.query(DurableJobsTables.TABLE_EVENT, byJob(jobId));
      assertThat(jobEvents).isNotEmpty();
      jobEvents.forEach(DurableJobsStandardDatesTest::assertInsertedOnly);
   }



   /*******************************************************************************
    ** A claim, a heartbeat and a checkpoint are conditional updates of the chunk:
    ** each moves its modifyDate and none touches its createDate.
    *******************************************************************************/
   @Test
   void testClaimHeartbeatAndCheckpointMoveModifyDate() throws Exception
   {
      Integer jobId    = launch();
      QRecord inserted = chunk(jobId);

      Thread.sleep(5);
      JobLease lease   = store.claimChunk(inserted, "A", 30).orElseThrow();
      QRecord  claimed = chunk(jobId);
      assertMoved(inserted, claimed);

      Thread.sleep(5);
      assertThat(store.heartbeat(lease, 30)).isTrue();
      QRecord renewed = chunk(jobId);
      assertMoved(claimed, renewed);
      assertThat(renewed.getValueInstant("modifyDate")).isEqualTo(renewed.getValueInstant("heartbeatAt"));

      Thread.sleep(5);
      QRecord jobBefore = store.getJob(jobId);
      store.checkpoint(lease, "{}", null);
      assertMoved(renewed, chunk(jobId));
      assertMoved(jobBefore, store.getJob(jobId));
   }



   /*******************************************************************************
    ** A job update that changes no status (a counter, a reason) still moves the
    ** job's modifyDate.
    *******************************************************************************/
   @Test
   void testJobUpdateWithoutAStatusMovesModifyDate() throws Exception
   {
      Integer jobId  = launch();
      QRecord before = store.getJob(jobId);

      Thread.sleep(5);
      store.updateJob(jobId, Map.of("statusReason", "waiting"));
      assertMoved(before, store.getJob(jobId));
   }



   /*******************************************************************************
    ** A progress flush writes log lines (inserted once: both dates equal) and the
    ** job's progress columns (a conditional update: the job's modifyDate moves).
    *******************************************************************************/
   @Test
   void testProgressFlushWritesLogDatesAndMovesTheJob() throws Exception
   {
      Integer jobId  = launch();
      QRecord before = store.getJob(jobId);

      Thread.sleep(5);
      JobLogWriter writer = new JobLogWriter(store, jobId, null, () ->
      {
      });
      writer.append(JobLogLevel.INFO, "phase", "a line");
      assertThat(writer.flush(new JobProgressSnapshot().withUnitLabel("rows"), true)).isTrue();

      List<QRecord> lines = store.query(DurableJobsTables.TABLE_LOG, byJob(jobId));
      assertThat(lines).hasSize(1);
      assertInsertedOnly(lines.get(0));
      assertThat(lines.get(0).getValueInstant("loggedAt")).isNotNull();
      assertMoved(before, store.getJob(jobId));
   }



   /*******************************************************************************
    ** A row error is inserted with both dates; resolving it after a retry (a
    ** conditional update) moves its modifyDate.
    *******************************************************************************/
   @Test
   void testRowErrorDates() throws Exception
   {
      Integer jobId      = launch();
      Integer retryJobId = 987654;
      store.recordRowErrors(List.of(new QRecord().withValue("jobId", jobId).withValue("rowNumber", 3).withValue("message", "bad").withValue("retryJobId", retryJobId)), null);

      QRecord inserted = store.query(DurableJobsTables.TABLE_ROW_ERROR, byJob(jobId)).get(0);
      assertInsertedOnly(inserted);

      Thread.sleep(5);
      FailedRows.resolveAfterRetry(new QRecord().withValue("id", retryJobId).withValue("parentJobId", jobId).withValue("sourceType", JobSourceType.ROW_SET.name()));
      QRecord resolved = store.query(DurableJobsTables.TABLE_ROW_ERROR, byJob(jobId)).get(0);
      assertThat(resolved.getValueBoolean("resolved")).isTrue();
      assertMoved(inserted, resolved);
   }



   /*******************************************************************************
    ** A side effect is inserted with both dates; its claim and its completion
    ** (conditional updates) move modifyDate.
    *******************************************************************************/
   @Test
   void testEffectDates() throws Exception
   {
      Integer     jobId   = launch();
      EffectStore effects = new EffectStore(settings);
      effects.insertEffects(List.of(new QRecord().withValue("jobId", jobId).withValue("effectName", "notify").withValue("status", EffectStatus.PENDING.name())
         .withValue("needsReview", false).withValue("effectType", JobEffectType.values()[0].name()).withValue("idempotencyKey", "standard-dates-1")), null);

      QRecord inserted = effects.query(byJob(jobId)).get(0);
      assertInsertedOnly(inserted);

      Thread.sleep(5);
      List<EffectLease> leases = effects.claimDue("A", 10);
      assertThat(leases).hasSize(1);
      QRecord claimed = effects.get(inserted.getValueInteger("id"));
      assertMoved(inserted, claimed);

      Thread.sleep(5);
      assertThat(effects.markSent(leases.get(0), "ref")).isTrue();
      assertMoved(claimed, effects.get(inserted.getValueInteger("id")));
   }



   /*******************************************************************************
    ** The worker and upload tables are written by QQQ's own insert and update
    ** actions (a worker's heartbeat is an update): the update moves modifyDate
    ** and leaves createDate.
    *******************************************************************************/
   @Test
   void testWorkerAndUploadDates() throws Exception
   {
      for(String tableName : List.of(DurableJobsTables.TABLE_WORKER, DurableJobsTables.TABLE_UPLOAD))
      {
         String  keyField = DurableJobsTables.TABLE_WORKER.equals(tableName) ? "podId" : "ref";
         QRecord inserted = SystemScope.call(() -> new InsertAction().execute(new InsertInput(tableName).withRecord(new QRecord().withValue(keyField, "standard-dates"))).getRecords().get(0));
         assertThat(inserted.getErrors()).isEmpty();
         assertInsertedOnly(inserted);

         Thread.sleep(5);
         QRecord updated = SystemScope.call(() -> new UpdateAction().execute(new UpdateInput(tableName).withRecord(new QRecord().withValue("id", inserted.getValue("id")).withValue(keyField, "standard-dates-2"))).getRecords().get(0));
         assertThat(updated.getErrors()).isEmpty();
         QRecord stored = store.query(tableName, new QQueryFilter(new QFilterCriteria("id", QCriteriaOperator.EQUALS, inserted.getValue("id")))).get(0);
         assertMoved(inserted, stored);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QQueryFilter byJob(Integer jobId)
   {
      return (new QQueryFilter(new QFilterCriteria("jobId", QCriteriaOperator.EQUALS, jobId)));
   }



   /*******************************************************************************
    ** A row that was inserted and never updated: both dates, the same instant.
    *******************************************************************************/
   private static void assertInsertedOnly(QRecord record)
   {
      Instant createDate = record.getValueInstant("createDate");
      assertThat(createDate).isNotNull();
      assertThat(record.getValueInstant("modifyDate")).isEqualTo(createDate);
   }



   /*******************************************************************************
    ** A write happened between two reads of a row: modifyDate moved forward and
    ** createDate did not change.
    *******************************************************************************/
   private static void assertMoved(QRecord before, QRecord after)
   {
      assertThat(after.getValueInstant("createDate")).isEqualTo(before.getValueInstant("createDate"));
      assertThat(after.getValueInstant("modifyDate")).isAfter(before.getValueInstant("modifyDate"));
   }
}
