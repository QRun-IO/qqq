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

package com.kingsrook.qqq.backend.module.postgres.actions;


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.processes.implementations.audits.GetAuditsForRecordProcess;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeVoidVoidMethod;
import com.kingsrook.qqq.backend.module.postgres.BaseTest;
import com.kingsrook.qqq.backend.module.postgres.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import com.kingsrook.qqq.backend.module.rdbms.strategy.BaseRDBMSActionStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** The record history process (GetAuditsForRecord) on PostgreSQL, with the
 ** audit tables as an application creates them - snake_case names, a text
 ** record id, and the indexes the read wants:
 ** - audit (audit_table_id, record_id, timestamp, id): a record's audits, in
 **   the order of its history;
 ** - audit_detail (audit_id): an audit's details.
 **
 ** Record "long" has 300 audits and record "short" has 4, each audit of two
 ** details.  The audits are written three to an instant, so that their order
 ** is decided by their ids as much as by their timestamps.
 *******************************************************************************/
class PostgreSQLRecordAuditHistoryTest extends BaseTest
{
   private static final String LONG_HISTORY  = "long";
   private static final String SHORT_HISTORY = "short";



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      new AuditsMetaDataProvider().withRecordIdType(QFieldType.STRING).defineAll(QContext.getQInstance(), TestUtils.DEFAULT_BACKEND_NAME, table ->
      {
         for(QFieldMetaData field : table.getFields().values())
         {
            field.setBackendName(toSnakeCase(field.getName()));
         }
         table.withBackendDetails(new RDBMSTableBackendDetails().withTableName(toSnakeCase(table.getName())));
      });

      for(String sql : List.of(
         "DROP TABLE IF EXISTS audit_detail",
         "DROP TABLE IF EXISTS audit",
         "DROP TABLE IF EXISTS audit_table",
         "DROP TABLE IF EXISTS audit_user",
         "CREATE TABLE audit_table (id SERIAL PRIMARY KEY, name VARCHAR(250) NOT NULL UNIQUE, label VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit_user (id SERIAL PRIMARY KEY, name VARCHAR(250) NOT NULL UNIQUE, create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit (id BIGSERIAL PRIMARY KEY, audit_table_id INTEGER, audit_user_id INTEGER, record_id VARCHAR(250), message VARCHAR(250), timestamp TIMESTAMP NOT NULL, create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE INDEX audit_record_history ON audit (audit_table_id, record_id, timestamp, id)",
         "CREATE TABLE audit_detail (id BIGSERIAL PRIMARY KEY, audit_id BIGINT, message VARCHAR(250), field_name VARCHAR(100), old_value VARCHAR(250), new_value VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE INDEX audit_detail_audit ON audit_detail (audit_id)",
         "INSERT INTO audit_table (name, label) VALUES ('someOtherTable', 'Some Other Table'), ('" + TestUtils.TABLE_NAME_PERSON + "', 'Person')",
         "INSERT INTO audit_user (name) VALUES ('Editor')",
         """
            INSERT INTO audit (audit_table_id, audit_user_id, record_id, message, timestamp)
            SELECT 2, 1, r.record_id, 'Edit ' || g, TIMESTAMP '2026-01-01 00:00:00' + (((g - 1) / 3) || ' minutes')::interval
            FROM generate_series(1, 300) g CROSS JOIN (VALUES ('long'), ('short'), ('other')) r(record_id)
            WHERE r.record_id <> 'short' OR g <= 4
            ORDER BY g, r.record_id
            """,
         "INSERT INTO audit (audit_table_id, audit_user_id, record_id, message, timestamp) SELECT 1, 1, 'long', 'Edit of another table', TIMESTAMP '2026-06-01 00:00:00' FROM generate_series(1, 5)",
         """
            INSERT INTO audit_detail (audit_id, message, field_name, old_value, new_value)
            SELECT a.id, 'Set ' || f.name, f.name, 'old ' || a.id, 'new ' || a.id
            FROM audit a CROSS JOIN (VALUES ('firstName'), ('lastName')) f(name)
            ORDER BY a.id, f.name
            """))
      {
         runTestSql(sql, null);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String toSnakeCase(String name)
   {
      return (name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase());
   }



   /*******************************************************************************
    ** Pages of a long history, newest first: every audit once, in one order,
    ** each with both of its details.
    *******************************************************************************/
   @Test
   void testPagesOfALongHistory() throws QException
   {
      List<String> messages = new ArrayList<>();
      for(int skip = 0; skip < 300; skip += 50)
      {
         RunProcessOutput page = runPage(LONG_HISTORY, 50, skip, false);
         List<QRecord>    rows = auditsOf(page);
         assertEquals(100, rows.size());
         assertEquals(300, page.getValueInteger("auditCount"));
         assertEquals(skip + 50 < 300, page.getValueBoolean("hasMore"));

         for(int i = 0; i < rows.size(); i += 2)
         {
            assertEquals(rows.get(i).getValue("id"), rows.get(i + 1).getValue("id"));
            assertEquals("firstName", rows.get(i).getValue("auditDetail.fieldName"));
            assertEquals("lastName", rows.get(i + 1).getValue("auditDetail.fieldName"));
            assertEquals("Editor", rows.get(i).getDisplayValue("auditUserId"));
            messages.add(rows.get(i).getValueString("message"));
         }
      }

      List<String> expected = new ArrayList<>();
      for(int i = 300; i >= 1; i--)
      {
         expected.add("Edit " + i);
      }
      assertEquals(expected, messages);

      RunProcessOutput oldestFirst = runPage(LONG_HISTORY, 3, 3, true);
      assertEquals(List.of("Edit 4", "Edit 4", "Edit 5", "Edit 5", "Edit 6", "Edit 6"), auditsOf(oldestFirst).stream().map(row -> row.getValueString("message")).toList());

      RunProcessOutput wholeShortHistory = runPage(SHORT_HISTORY, 50, 0, false);
      assertEquals(8, auditsOf(wholeShortHistory).size());
      assertEquals(4, wholeShortHistory.getValueInteger("auditCount"));
      assertEquals(false, wholeShortHistory.getValueBoolean("hasMore"));

      RunProcessOutput noHistory = runPage("no such record", 50, 0, false);
      assertEquals(0, auditsOf(noHistory).size());
      assertEquals(0, noHistory.getValueInteger("auditCount"));
   }



   /*******************************************************************************
    ** A caller that asks for no page gets the first "limit" rows of one read of
    ** the whole history in its order, and the count of its rows when the limit
    ** was reached.
    *******************************************************************************/
   @Test
   void testNoPageSizeKeepsTheRowLimitedResponse() throws QException
   {
      for(boolean isSortAscending : List.of(false, true))
      {
         List<QRecord> wholeHistory = new QueryAction().execute(new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
            .withShouldGenerateDisplayValues(true)
            .withShouldTranslatePossibleValues(true)
            .withQueryJoin(new QueryJoin(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL).withSelect(true).withType(QueryJoin.Type.LEFT))
            .withFilter(new QQueryFilter()
               .withCriteria(new QFilterCriteria(AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE + ".name", QCriteriaOperator.EQUALS, TestUtils.TABLE_NAME_PERSON))
               .withCriteria(new QFilterCriteria("recordId", QCriteriaOperator.EQUALS, LONG_HISTORY))
               .withOrderBy(new QFilterOrderBy("timestamp", isSortAscending))
               .withOrderBy(new QFilterOrderBy("id", isSortAscending))
               .withOrderBy(new QFilterOrderBy("auditDetail.id", true)))).getRecords();
         assertEquals(600, wholeHistory.size());

         for(int limit : List.of(7, 600, 1000, GetAuditsForRecordProcess.MAX_PAGE_SIZE + 1))
         {
            RunProcessInput input = input(LONG_HISTORY);
            input.addValue("limit", limit);
            input.addValue("isSortAscending", isSortAscending);
            RunProcessOutput output = new RunProcessAction().execute(input);

            List<QRecord> expected = wholeHistory.subList(0, Math.min(limit, 600));
            assertEquals(expected.stream().map(QRecord::getValues).toList(), auditsOf(output).stream().map(QRecord::getValues).toList(), "limit " + limit);
            assertEquals(expected.stream().map(QRecord::getDisplayValues).toList(), auditsOf(output).stream().map(QRecord::getDisplayValues).toList(), "limit " + limit);
            assertEquals(limit < 600, output.getValueBoolean("hasMore"), "limit " + limit);
            if(limit <= 600)
            {
               assertEquals(600, output.getValueInteger("distinctCount"), "limit " + limit);
            }
            else
            {
               assertNull(output.getValue("distinctCount"), "limit " + limit);
            }
         }
      }
   }



   /*******************************************************************************
    ** The statements for a page do not grow with the history, with the page, or
    ** with how far into the history the page is - with or without permissions
    ** (and so field access) being enforced in core actions.
    *******************************************************************************/
   @Test
   void testStatementsForAPageDoNotGrowWithTheHistoryOrThePage() throws Exception
   {
      for(boolean enforced : List.of(false, true))
      {
         QContext.getQInstance().setEnforcePermissionsInCoreActions(enforced);

         int statementsForAShortHistory = countStatements(() -> assertEquals(8, auditsOf(runPage(SHORT_HISTORY, 4, 0, false)).size()));
         int statementsForALongHistory  = countStatements(() -> assertEquals(8, auditsOf(runPage(LONG_HISTORY, 4, 0, false)).size()));
         int statementsForALaterPage    = countStatements(() -> assertEquals(8, auditsOf(runPage(LONG_HISTORY, 4, 200, false)).size()));
         int statementsForALargePage    = countStatements(() -> assertEquals(400, auditsOf(runPage(LONG_HISTORY, 200, 0, false)).size()));

         assertEquals(statementsForAShortHistory, statementsForALongHistory, "enforced: " + enforced);
         assertEquals(statementsForALongHistory, statementsForALaterPage, "enforced: " + enforced);
         assertEquals(statementsForALongHistory, statementsForALargePage, "enforced: " + enforced);
         assertThat(statementsForALargePage).as("enforced: " + enforced).isLessThanOrEqualTo(12);

         //////////////////////////////////////////////////////////////////////////////
         // nor those for the response that asks for no page: here 8 and 600 rows    //
         //////////////////////////////////////////////////////////////////////////////
         int statementsForFewRows  = countStatements(() -> assertEquals(8, auditsOf(new RunProcessAction().execute(input(SHORT_HISTORY))).size()));
         int statementsForManyRows = countStatements(() -> assertEquals(600, auditsOf(new RunProcessAction().execute(input(LONG_HISTORY))).size()));
         assertEquals(statementsForFewRows, statementsForManyRows, "enforced: " + enforced);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static RunProcessInput input(String recordId)
   {
      RunProcessInput input = new RunProcessInput();
      input.setProcessName(GetAuditsForRecordProcess.NAME);
      input.addValue("tableName", TestUtils.TABLE_NAME_PERSON);
      input.addValue("recordId", recordId);
      return (input);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static RunProcessOutput runPage(String recordId, Integer pageSize, Integer skip, boolean isSortAscending) throws QException
   {
      RunProcessInput input = input(recordId);
      input.addValue("pageSize", pageSize);
      input.addValue("skip", skip);
      input.addValue("isSortAscending", isSortAscending);
      return (new RunProcessAction().execute(input));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @SuppressWarnings("unchecked")
   private static List<QRecord> auditsOf(RunProcessOutput output)
   {
      return ((List<QRecord>) output.getValue("audits"));
   }



   /*******************************************************************************
    ** How many statements were run against the database for some code.
    *******************************************************************************/
   private int countStatements(UnsafeVoidVoidMethod<Exception> code) throws Exception
   {
      BaseRDBMSActionStrategy actionStrategy = getBaseRDBMSActionStrategyAndActivateCollectingStatistics();
      try
      {
         code.run();
         return (actionStrategy.getStatistics().getOrDefault(BaseRDBMSActionStrategy.STAT_QUERIES_RAN, 0));
      }
      finally
      {
         actionStrategy.setCollectStatistics(false);
         actionStrategy.resetStatistics();
      }
   }

}
