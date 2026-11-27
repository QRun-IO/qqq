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

package com.kingsrook.qqq.backend.core.actions.permissions;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.audits.AuditAction;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessTier;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeVoidVoidMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Field access on audit rows looks up which table each audit belongs to (the
 ** policy that applies is that table's).  These tests hold that the outcome is
 ** the audited table's policy, row by row - and that the lookups are made for
 ** the rows together: their number does not grow with the number of rows.
 *******************************************************************************/
class AuditFieldAccessLookupTest extends FieldAccessTestSupport
{
   private static final QueryJoin DETAIL_JOIN = new QueryJoin(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL).withSelect(true).withType(QueryJoin.Type.LEFT);



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void defineAudits() throws QException
   {
      new AuditsMetaDataProvider().defineAll(QContext.getQInstance(), table.getBackendName(), null);
      restrict(FieldAccessTier.MASKED);
   }



   /*******************************************************************************
    ** A result of audit rows: masked by the audited table's policy, with the same
    ** number of lookups for sixty rows as for four.
    *******************************************************************************/
   @Test
   void auditRowsOfOneResultAreLookedUpTogether() throws Exception
   {
      insertAudits(1, 2);
      insertAudits(2, 30);

      List<QRecord> fewRows  = auditRowsOf(1);
      List<QRecord> manyRows = auditRowsOf(2);
      assertEquals(4, fewRows.size());
      assertEquals(60, manyRows.size());

      int lookupsForFewRows  = countQueries(() -> FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), fewRows, "process"));
      int lookupsForManyRows = countQueries(() -> FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), manyRows, "process"));

      assertEquals(lookupsForFewRows, lookupsForManyRows);
      assertThat(lookupsForManyRows).isLessThanOrEqualTo(2);
      assertMaskedByThePolicyOfTheAuditedTable(fewRows, 4);
      assertMaskedByThePolicyOfTheAuditedTable(manyRows, 60);
   }



   /*******************************************************************************
    ** A process's records get field access one record at a time (each has its own
    ** table) - the audit rows among them are still looked up together.
    *******************************************************************************/
   @Test
   void auditRowsAmongProcessRecordsAreLookedUpTogether() throws Exception
   {
      insertAudits(1, 2);
      insertAudits(2, 30);

      List<QRecord> fewRows  = auditRowsOf(1);
      List<QRecord> manyRows = auditRowsOf(2);

      int lookupsForFewRows  = countQueries(() -> FieldAccessHelper.applyToProcessRecords("anyProcess", null, fewRows));
      int lookupsForManyRows = countQueries(() -> FieldAccessHelper.applyToProcessRecords("anyProcess", null, manyRows));

      assertEquals(lookupsForFewRows, lookupsForManyRows);
      assertThat(lookupsForManyRows).isLessThanOrEqualTo(2);
      assertMaskedByThePolicyOfTheAuditedTable(fewRows, 4);
      assertMaskedByThePolicyOfTheAuditedTable(manyRows, 60);
   }



   /*******************************************************************************
    ** A detail with no field name is read again from its table (the row cannot
    ** tell "has none" from "was not selected") - together with the others.
    *******************************************************************************/
   @Test
   void detailsWithoutAFieldNameAreLookedUpTogether() throws Exception
   {
      for(int i = 0; i < 20; i++)
      {
         AuditAction.execute(TABLE, 1, Map.of(), "Note " + i, List.of(new QRecord().withValue("message", "A note about " + SSN)));
      }
      AuditAction.execute(TABLE, 2, Map.of(), "Note", List.of(new QRecord().withValue("message", "A note about " + SSN)));

      List<QRecord> manyRows = auditRowsOf(1);
      List<QRecord> oneRow   = auditRowsOf(2);
      assertEquals(20, manyRows.size());

      int lookupsForOneRow   = countQueries(() -> FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), oneRow, "process"));
      int lookupsForManyRows = countQueries(() -> FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), manyRows, "process"));

      assertEquals(lookupsForOneRow, lookupsForManyRows);
      assertThat(lookupsForManyRows).isLessThanOrEqualTo(3);

      ///////////////////////////////////////////////////////////////////////////
      // free text about a table with restricted fields is withheld, as it was //
      ///////////////////////////////////////////////////////////////////////////
      assertEquals(20, manyRows.size());
      for(QRecord row : manyRows)
      {
         assertNull(row.getValue("auditDetail.message"));
         assertNull(row.getValue("message"));
      }
      FieldAccessSentinelScanner.assertSafe(manyRows, "918273645");
   }



   /*******************************************************************************
    ** A row that names an audit that cannot be found has no known table, so no
    ** known policy: it is withheld, among rows that are not.
    *******************************************************************************/
   @Test
   void rowOfAnUnknownAuditIsWithheld() throws Exception
   {
      insertAudits(1, 3);
      List<QRecord> rows = auditRowsOf(1);
      assertEquals(6, rows.size());

      QRecord unknownAudit = new QRecord().withTableName(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
         .withValue("id", 987654).withValue("message", "Changed " + SSN)
         .withValue("auditDetail.id", 876543).withValue("auditDetail.auditId", 987654).withValue("auditDetail.fieldName", "firstName").withValue("auditDetail.newValue", SSN);
      rows.add(3, unknownAudit);

      FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), rows, "process");

      assertEquals(6, rows.size());
      assertThat(rows).doesNotContain(unknownAudit);
      assertEquals(Map.of("id", 987654), unknownAudit.getValues());
      assertMaskedByThePolicyOfTheAuditedTable(rows, 6);

      ///////////////////////////////////////////////////////////////////////////////
      // and as a process's record: it stays in its place, with nothing but its id //
      ///////////////////////////////////////////////////////////////////////////////
      List<QRecord> processRecords = auditRowsOf(1);
      QRecord       unknownAgain   = new QRecord().withTableName(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
         .withValue("id", 987654).withValue("message", "Changed " + SSN)
         .withValue("auditDetail.id", 876543).withValue("auditDetail.auditId", 987654).withValue("auditDetail.fieldName", "firstName").withValue("auditDetail.newValue", SSN);
      processRecords.add(3, unknownAgain);

      FieldAccessHelper.applyToProcessRecords("anyProcess", null, processRecords);

      assertEquals(7, processRecords.size());
      assertEquals(Map.of("id", 987654), processRecords.get(3).getValues());
      FieldAccessSentinelScanner.assertSafe(processRecords, "918273645");
   }



   /*******************************************************************************
    ** Rows that name their audits in another form than the audit table keeps them
    ** in (text for a number) are resolved as a lookup of one audit resolves them:
    ** what the lookup of all the audits together does not find is not taken to be
    ** missing.
    *******************************************************************************/
   @Test
   void auditIdsInAnotherFormAreResolvedAsBefore() throws Exception
   {
      insertAudits(1, 4);
      List<QRecord> rows = auditRowsOf(1);
      assertEquals(8, rows.size());

      for(int i = 2; i < rows.size(); i += 3)
      {
         QRecord row = rows.get(i);
         row.setValue("id", String.valueOf(row.getValue("id")));
         row.setValue("auditDetail.auditId", String.valueOf(row.getValue("auditDetail.auditId")));
      }

      FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(DETAIL_JOIN), rows, "process");
      assertMaskedByThePolicyOfTheAuditedTable(rows, 8);

      List<QRecord> processRecords = auditRowsOf(1);
      for(int i = 2; i < processRecords.size(); i += 3)
      {
         QRecord row = processRecords.get(i);
         row.setValue("id", String.valueOf(row.getValue("id")));
         row.setValue("auditDetail.auditId", String.valueOf(row.getValue("auditDetail.auditId")));
      }

      FieldAccessHelper.applyToProcessRecords("anyProcess", null, processRecords);
      assertMaskedByThePolicyOfTheAuditedTable(processRecords, 8);
   }



   /*******************************************************************************
    ** In an instance without the audit tables, a record that carries audit detail
    ** values cannot be traced to a table: it is withheld, and nothing is thrown.
    *******************************************************************************/
   @Test
   void auditValuesAreWithheldWithoutTheAuditTables() throws Exception
   {
      for(String tableName : List.of(AuditsMetaDataProvider.TABLE_NAME_AUDIT, AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE, AuditsMetaDataProvider.TABLE_NAME_AUDIT_USER))
      {
         QContext.getQInstance().getTables().remove(tableName);
      }

      for(boolean asProcessRecords : List.of(false, true))
      {
         List<QRecord> records = new ArrayList<>(List.of(new QRecord().withTableName(TABLE).withValue("id", 1).withValue("firstName", "Alpha")
            .withValue("auditDetail.id", 5).withValue("auditDetail.auditId", 5).withValue("auditDetail.fieldName", "ssn").withValue("auditDetail.newValue", SSN)));
         QRecord record = records.get(0);

         if(asProcessRecords)
         {
            FieldAccessHelper.applyToProcessRecords("anyProcess", null, records);
         }
         else
         {
            FieldAccessHelper.applyToRecords(TABLE, null, records, "process");
         }

         assertEquals(Map.of("id", 1), record.getValues());
         FieldAccessSentinelScanner.assertSafe(record, "918273645");
      }
   }



   /*******************************************************************************
    ** Each audit: one detail of a restricted field (ssn), one of an open field.
    *******************************************************************************/
   private static void insertAudits(Integer recordId, int count)
   {
      for(int i = 0; i < count; i++)
      {
         AuditAction.execute(TABLE, recordId, Map.of(), "Edit " + i, List.of(
            new QRecord().withValue("fieldName", "ssn").withValue("oldValue", SSN).withValue("newValue", SSN),
            new QRecord().withValue("fieldName", "firstName").withValue("oldValue", "Alpha").withValue("newValue", "Alpha " + i)));
      }
   }



   /*******************************************************************************
    ** A record's audit rows as the record history process reads them (one row per
    ** detail), not yet through field access.
    *******************************************************************************/
   private static List<QRecord> auditRowsOf(Integer recordId) throws QException
   {
      List<QRecord> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(QContext.getQInstance(), new QSystemUserSession()), () ->
         rows.addAll(new QueryAction().execute(new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
            .withQueryJoin(DETAIL_JOIN)
            .withFilter(new QQueryFilter()
               .withCriteria(new QFilterCriteria("recordId", QCriteriaOperator.EQUALS, recordId))
               .withOrderBy(new QFilterOrderBy("id"))
               .withOrderBy(new QFilterOrderBy("auditDetail.id")))).getRecords()));
      return (rows);
   }



   /*******************************************************************************
    ** Every row is still there; a restricted field's values are masked and its
    ** audit's free text is gone; an open field's values are as they were written.
    *******************************************************************************/
   private static void assertMaskedByThePolicyOfTheAuditedTable(List<QRecord> rows, int expectedRows)
   {
      assertEquals(expectedRows, rows.size());
      for(QRecord row : rows)
      {
         assertNull(row.getValue("message"));
         if("ssn".equals(row.getValue("auditDetail.fieldName")))
         {
            assertThat(row.getValueString("auditDetail.oldValue")).isNotNull().isNotEqualTo(SSN);
            assertThat(row.getValueString("auditDetail.newValue")).isNotNull().isNotEqualTo(SSN);
         }
         else
         {
            assertEquals("firstName", row.getValue("auditDetail.fieldName"));
            assertEquals("Alpha", row.getValue("auditDetail.oldValue"));
            assertThat(row.getValueString("auditDetail.newValue")).startsWith("Alpha ");
         }
      }
      FieldAccessSentinelScanner.assertSafe(rows, "918273645");
   }



   /*******************************************************************************
    ** How many queries the memory backend ran for some code.
    *******************************************************************************/
   private static int countQueries(UnsafeVoidVoidMethod<Exception> code) throws Exception
   {
      MemoryRecordStore.setCollectStatistics(true);
      MemoryRecordStore.resetStatistics();
      try
      {
         code.run();
         return (MemoryRecordStore.getStatistics().getOrDefault(MemoryRecordStore.STAT_QUERIES_RAN, 0));
      }
      finally
      {
         MemoryRecordStore.setCollectStatistics(false);
         MemoryRecordStore.resetStatistics();
      }
   }

}
