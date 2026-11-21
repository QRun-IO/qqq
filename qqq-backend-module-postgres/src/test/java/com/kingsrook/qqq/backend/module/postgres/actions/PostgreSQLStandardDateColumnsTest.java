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


import java.sql.Connection;
import java.util.List;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.StandardDateColumnsCheck;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.logging.CollectedLogMessage;
import com.kingsrook.qqq.backend.core.logging.QCollectingLogger;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import com.kingsrook.qqq.backend.module.postgres.BaseTest;
import com.kingsrook.qqq.backend.module.postgres.TestUtils;
import com.kingsrook.qqq.backend.module.postgres.model.metadata.PostgreSQLBackendMetaData;
import com.kingsrook.qqq.backend.module.rdbms.RDBMSBackendModule;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.QueryManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** The startup check for the standard date columns against a real database
 ** (PostgreSQL): an application whose audit tables lack the columns refuses to start and
 ** is told every missing column; with the columns it starts.
 *******************************************************************************/
class PostgreSQLStandardDateColumnsTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testStartsWhenTheColumnsExist() throws Exception
   {
      QInstance instance = defineAuditTables(true);
      assertThatCode(() -> StandardDateColumnsCheck.verify(instance)).doesNotThrowAnyException();
   }



   /*******************************************************************************
    ** The jobs tables are in the instance but not in this database at all: a table
    ** that is not there has no missing column to report.
    *******************************************************************************/
   @Test
   void testRefusesToStartWithoutTheColumnsAndNamesThem() throws Exception
   {
      QInstance instance = defineAuditTables(false);
      new DurableJobsMetaDataProvider().defineAll(instance, TestUtils.DEFAULT_BACKEND_NAME, DurableJobsMetaDataProvider.snakeCaseColumnNames());

      assertThatThrownBy(() -> StandardDateColumnsCheck.verify(instance))
         .isInstanceOf(QException.class)
         .hasMessageContaining("cannot start")
         .hasMessageContaining("audit.create_date")
         .hasMessageContaining("audit.modify_date")
         .hasMessageContaining("audit_detail.create_date")
         .hasMessageContaining("audit_detail.modify_date")
         .hasMessageContaining("docs/migration/standard-dates/postgresql.sql")
         .satisfies(e -> assertThat(e.getMessage()).doesNotContain("jobs_"));
   }



   /*******************************************************************************
    ** A table with one of its two columns: only the other is named.
    *******************************************************************************/
   @Test
   void testNamesOnlyTheColumnThatIsMissing() throws Exception
   {
      QInstance instance = defineAuditTables(true);
      execute("ALTER TABLE audit_detail DROP COLUMN modify_date");

      assertThatThrownBy(() -> StandardDateColumnsCheck.verify(instance))
         .hasMessageContaining("audit_detail.modify_date")
         .satisfies(e -> assertThat(e.getMessage()).doesNotContain("audit_detail.create_date", "audit.create_date", "audit.modify_date"));
   }



   /*******************************************************************************
    ** Only "there is no such column" is read as missing.  An account that may not
    ** read a table that was not migrated is not told "migrated": the table is
    ** logged, by name and SQLState, as not checked - and that is not a refusal.
    *******************************************************************************/
   @Test
   void testATableTheAccountMayNotReadIsLoggedAsNotCheckedAndIsNotARefusal() throws Exception
   {
      QInstance instance = defineAuditTables(false);
      execute("DROP ROLE IF EXISTS standard_dates_no_select");
      execute("CREATE ROLE standard_dates_no_select LOGIN PASSWORD 'standard_dates'");

      List<CollectedLogMessage> logged = findMissingColumnsAs("standard_dates_no_select", instance, List.of());
      assertThat(logged).hasSize(1);
      assertThat(logged.get(0).getMessage()).contains("Could not check", "audit", "42501");
   }



   /*******************************************************************************
    ** An account with SELECT on only the columns the table had before, on a table
    ** that WAS migrated: the refusal to read the new column is not "undefined
    ** column", so the table is not reported as lacking it.
    *******************************************************************************/
   @Test
   void testAColumnTheAccountMayNotReadIsNotReportedAsMissing() throws Exception
   {
      QInstance instance = defineAuditTables(true);
      execute("DROP ROLE IF EXISTS standard_dates_old_columns");
      execute("CREATE ROLE standard_dates_old_columns LOGIN PASSWORD 'standard_dates'");
      execute("GRANT SELECT (id, message) ON audit TO standard_dates_old_columns");

      List<CollectedLogMessage> logged = findMissingColumnsAs("standard_dates_old_columns", instance, List.of());
      assertThat(logged).hasSize(1);
      assertThat(logged.get(0).getMessage()).contains("Could not check", "audit", "create_date", "42501");
   }



   /*******************************************************************************
    ** A table another session holds locked: the question gives up after its
    ** timeout and the table is logged as not checked, instead of the application
    ** waiting, with nothing listening, for the lock.
    *******************************************************************************/
   @Test
   void testALockedTableIsLoggedAsNotCheckedAfterTheTimeout() throws Exception
   {
      QInstance instance = defineAuditTables(false);
      try(Connection locker = new ConnectionManager().getConnection(TestUtils.defineBackend()))
      {
         locker.setAutoCommit(false);
         QueryManager.executeUpdate(locker, "LOCK TABLE audit IN ACCESS EXCLUSIVE MODE");

         long                      start  = System.currentTimeMillis();
         List<CollectedLogMessage> logged = findMissingColumnsAs(null, instance, List.of());
         assertThat(System.currentTimeMillis() - start).isBetween(4_000L, 20_000L);
         assertThat(logged).hasSize(1);
         assertThat(logged.get(0).getMessage()).contains("Could not check", "audit", "57014");
         locker.rollback();
      }

      ////////////////////////////////////////////////////////////////////////////
      // once it can be asked, the same table is reported for what it lacks    //
      ////////////////////////////////////////////////////////////////////////////
      assertThat(findMissingColumnsAs(null, instance, List.of("audit.create_date", "audit.modify_date"))).isEmpty();
   }



   /*******************************************************************************
    ** Ask the database about the audit table's two new columns, as the given role
    ** (null: the test's own), and return what the backend module logged.
    *******************************************************************************/
   private List<CollectedLogMessage> findMissingColumnsAs(String role, QInstance instance, List<String> expectedMissingColumns) throws Exception
   {
      PostgreSQLBackendMetaData backend = TestUtils.defineBackend();
      if(role != null)
      {
         backend.setName(role);
         backend.setUsername(role);
         backend.setPassword("standard_dates");
      }

      QCollectingLogger collectingLogger = QLogger.activateCollectingLoggerForClass(RDBMSBackendModule.class);
      try
      {
         List<String> missing = new QBackendModuleDispatcher().getQBackendModule(backend).findMissingColumns(backend, instance.getTable(AuditsMetaDataProvider.TABLE_NAME_AUDIT), List.of("createDate", "modifyDate"));
         assertThat(missing).isEqualTo(expectedMissingColumns);
         return (List.copyOf(collectingLogger.getCollectedMessages()));
      }
      finally
      {
         QLogger.deactivateCollectingLoggerForClass(RDBMSBackendModule.class);
      }
   }



   /*******************************************************************************
    ** The four audit tables, with snake_case names as an application derives them,
    ** created with or without the two columns this version added to audit and
    ** audit_detail.
    *******************************************************************************/
   private QInstance defineAuditTables(boolean withStandardDates) throws Exception
   {
      QInstance instance = QContext.getQInstance();
      new AuditsMetaDataProvider().defineAll(instance, TestUtils.DEFAULT_BACKEND_NAME, table ->
      {
         for(QFieldMetaData field : table.getFields().values())
         {
            field.setBackendName(snakeCase(field.getName()));
         }
         table.withBackendDetails(new RDBMSTableBackendDetails().withTableName(snakeCase(table.getName())));
      });

      String dates = withStandardDates ? ", create_date TIMESTAMP, modify_date TIMESTAMP" : "";
      for(String sql : List.of(
         "DROP TABLE IF EXISTS audit_detail",
         "DROP TABLE IF EXISTS audit",
         "DROP TABLE IF EXISTS audit_table",
         "DROP TABLE IF EXISTS audit_user",
         "CREATE TABLE audit_table (id SERIAL PRIMARY KEY, name VARCHAR(250), label VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit_user (id SERIAL PRIMARY KEY, name VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit (id BIGSERIAL PRIMARY KEY, audit_table_id INTEGER, audit_user_id INTEGER, record_id INTEGER, message VARCHAR(250)" + dates + ")",
         "CREATE TABLE audit_detail (id BIGSERIAL PRIMARY KEY, audit_id BIGINT, message VARCHAR(250), field_name VARCHAR(100), old_value VARCHAR(250), new_value VARCHAR(250)" + dates + ")"))
      {
         execute(sql);
      }
      return (instance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void execute(String sql) throws Exception
   {
      try(Connection connection = new ConnectionManager().getConnection(TestUtils.defineBackend()))
      {
         QueryManager.executeUpdate(connection, sql);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String snakeCase(String name)
   {
      return (name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase());
   }
}
