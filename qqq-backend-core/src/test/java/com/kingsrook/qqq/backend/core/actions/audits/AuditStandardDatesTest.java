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

package com.kingsrook.qqq.backend.core.actions.audits;


import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditInput;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditSingleInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.processes.implementations.audits.GetAuditsForRecordProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** The audit tables' standard dates: every audit row is written with createDate
 ** and modifyDate in the insert the audit action already makes, the two are the
 ** same instant (an audit row is never updated), the audit's timestamp stays the
 ** time of the event, the audit customizer is handed what it always was, and a
 ** record's history has the same rows, each with the dates of its audit and of
 ** its detail.
 *******************************************************************************/
class AuditStandardDatesTest extends BaseTest
{
   private static final Integer RECORD_ID = 1701;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new AuditsMetaDataProvider().defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);
      QContext.init(qInstance, new QSession().withUser(new QUser().withFullName("John Doe")));
      RecordingCustomizer.RECORDS.clear();
   }



   /*******************************************************************************
    ** Every row the audit action writes (audit, its details, and the audit table
    ** and audit user rows it creates on first use) has both dates, equal; the
    ** audit's timestamp is the event time it was given, not the time of writing.
    *******************************************************************************/
   @Test
   void testAuditRowsAreWrittenOnceWithEqualDates() throws QException
   {
      Instant    eventTime  = Instant.parse("2020-02-02T02:02:02Z");
      // Match the microsecond precision of ValueBehaviorApplier on both bounds.
      Instant    before     = Instant.now().truncatedTo(ChronoUnit.MICROS);
      AuditInput auditInput = new AuditInput();
      AuditAction.appendToInput(auditInput, TestUtils.TABLE_NAME_PERSON_MEMORY, RECORD_ID, Map.of(), "Test Audit",
         List.of(new QRecord().withValue("message", "Detail1"), new QRecord().withValue("message", "Detail2")));
      auditInput.getAuditSingleInputList().get(0).setTimestamp(eventTime);
      new AuditAction().execute(auditInput);
      Instant after = Instant.now().truncatedTo(ChronoUnit.MICROS);

      for(String tableName : List.of(AuditsMetaDataProvider.TABLE_NAME_AUDIT, AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE, AuditsMetaDataProvider.TABLE_NAME_AUDIT_USER))
      {
         List<QRecord> rows = QueryAction.execute(tableName, new QQueryFilter());
         assertThat(rows).as(tableName).isNotEmpty();
         for(QRecord row : rows)
         {
            assertThat(row.getValueInstant("createDate")).as(tableName + ".createDate").isBetween(before, after);
            assertEquals(row.getValueInstant("createDate"), row.getValueInstant("modifyDate"), tableName + ": an audit row is written once, so modifyDate equals createDate");
         }
      }

      QRecord audit = QueryAction.execute(AuditsMetaDataProvider.TABLE_NAME_AUDIT, new QQueryFilter()).get(0);
      assertEquals(eventTime, audit.getValueInstant("timestamp"));
      assertEquals(2, QueryAction.execute(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, new QQueryFilter()).size());
   }



   /*******************************************************************************
    ** The audit customizer is handed the record the audit action built, as before:
    ** the dates are set later, in the insert, so it does not receive them.
    *******************************************************************************/
   @Test
   void testCustomizerReceivesTheSameRecordAsBefore()
   {
      QContext.getQInstance().addSupplementalCustomizer(AuditActionCustomizerInterface.CUSTOMIZER_TYPE, new QCodeReference(RecordingCustomizer.class));

      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, RECORD_ID, Map.of(), "Test Audit");

      assertEquals(List.of(Set.of("auditTableId", "auditUserId", "timestamp", "message", "recordId")), RecordingCustomizer.RECORDS);
   }



   /*******************************************************************************
    ** A record's history returns every field of the audit and audit detail rows,
    ** as it always has: the same rows as before, each now also carrying the two
    ** standard dates of its audit and of its detail - and nothing else new.
    *******************************************************************************/
   @Test
   @SuppressWarnings("unchecked")
   void testRecordHistoryRowsCarryTheStandardDatesAndNothingElseNew() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, RECORD_ID, Map.of(), "Test Audit", List.of(new QRecord().withValue("message", "My Detail")));
      QRecord storedAudit  = QueryAction.execute(AuditsMetaDataProvider.TABLE_NAME_AUDIT, new QQueryFilter()).get(0);
      QRecord storedDetail = QueryAction.execute(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, new QQueryFilter()).get(0);

      for(Integer pageSize : new Integer[] { null, 10 })
      {
         RunProcessInput input = new RunProcessInput();
         input.setProcessName(GetAuditsForRecordProcess.NAME);
         input.addValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY);
         input.addValue("recordId", RECORD_ID);
         if(pageSize != null)
         {
            input.addValue("pageSize", pageSize);
         }
         List<QRecord> audits = (List<QRecord>) new RunProcessAction().execute(input).getValue("audits");
         assertEquals(1, audits.size());

         ///////////////////////////////////////////////////////////////////////////////
         // the fields of the audit and audit detail tables before the standard dates //
         // (a backend may leave a field without a value out of the row)              //
         ///////////////////////////////////////////////////////////////////////////////
         Set<String> before = Set.of("id", "auditTableId", "auditUserId", "recordId", "message", "timestamp",
            "auditDetail.id", "auditDetail.auditId", "auditDetail.message", "auditDetail.fieldName", "auditDetail.oldValue", "auditDetail.newValue");
         Set<String> added = new TreeSet<>(audits.get(0).getValues().keySet());
         added.removeAll(before);
         assertEquals(new TreeSet<>(List.of("createDate", "modifyDate", "auditDetail.createDate", "auditDetail.modifyDate")), added, "pageSize " + pageSize);

         assertEquals(storedAudit.getValueInstant("createDate"), audits.get(0).getValueInstant("createDate"));
         assertEquals(storedAudit.getValueInstant("modifyDate"), audits.get(0).getValueInstant("modifyDate"));
         assertEquals(storedDetail.getValueInstant("createDate"), audits.get(0).getValueInstant("auditDetail.createDate"));
         assertEquals(storedDetail.getValueInstant("modifyDate"), audits.get(0).getValueInstant("auditDetail.modifyDate"));
         assertThat(audits.get(0).getValues().keySet()).contains("id", "timestamp", "message", "auditDetail.id", "auditDetail.message");
      }
   }



   /*******************************************************************************
    ** Records the field names of each record the audit action hands a customizer.
    *******************************************************************************/
   public static class RecordingCustomizer implements AuditActionCustomizerInterface
   {
      static final List<Set<String>> RECORDS = new ArrayList<>();



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void customizeRecord(QRecord auditRecord, AuditSingleInput auditSingleInput)
      {
         RECORDS.add(Set.copyOf(auditRecord.getValues().keySet()));
      }
   }
}
