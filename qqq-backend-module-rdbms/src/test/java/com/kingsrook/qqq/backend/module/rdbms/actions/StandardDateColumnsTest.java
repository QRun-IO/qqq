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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import java.sql.Connection;
import java.util.List;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.StandardDateColumnsCheck;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.logging.QCollectingLogger;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.C3P0PooledConnectionProvider;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.QueryManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.ConnectionPoolSettings;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** The startup check for the standard date columns against a real database
 ** (H2): an application whose audit tables lack the columns refuses to start and
 ** is told every missing column; with the columns it starts.
 *******************************************************************************/
class StandardDateColumnsTest extends RDBMSActionTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      super.primeTestDatabase();
   }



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
    ** A database that cannot be reached: the check waits for it once, not once per
    ** table (seven of this instance's tables are on that backend, and each attempt
    ** waits out the pool's checkout timeout while nothing listens), says once that
    ** it was skipped, and does not refuse.
    *******************************************************************************/
   @Test
   void testAnUnreachableDatabaseIsAskedOnceAndIsNotARefusal() throws Exception
   {
      int       checkoutTimeoutSeconds = 2;
      QInstance instance               = new QInstance();
      RDBMSBackendMetaData unreachable = new RDBMSBackendMetaData().withName("unreachable").withVendor(RDBMSBackendMetaData.VENDOR_H2)
         .withUsername("sa").withPassword("").withConnectionPoolSettings(new ConnectionPoolSettings().withCheckoutTimeoutSeconds(checkoutTimeoutSeconds));
      unreachable.setJdbcUrl("jdbc:h2:tcp://127.0.0.1:1/~/standard-dates-unreachable");
      unreachable.setConnectionProvider(new QCodeReference(C3P0PooledConnectionProvider.class));
      instance.addBackend(unreachable);
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), TestUtils.defineAuthentication());
      new AuditsMetaDataProvider().defineAll(instance, "unreachable", null);
      new DurableJobsMetaDataProvider().defineAll(instance, "unreachable", null);

      QCollectingLogger collectingLogger = QLogger.activateCollectingLoggerForClass(StandardDateColumnsCheck.class);
      try
      {
         long start = System.currentTimeMillis();
         assertThatCode(() -> StandardDateColumnsCheck.verify(instance)).doesNotThrowAnyException();
         assertThat(System.currentTimeMillis() - start).as("one checkout timeout, not one per table").isLessThan(3 * checkoutTimeoutSeconds * 1000L);

         assertThat(collectingLogger.getCollectedMessages()).hasSize(1);
         assertThat(collectingLogger.getCollectedMessages().get(0).getMessage()).contains("SKIPPED", "could not be reached", "unreachable");
      }
      finally
      {
         QLogger.deactivateCollectingLoggerForClass(StandardDateColumnsCheck.class);
         ConnectionManager.closeConnectionProviders(instance);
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
         "CREATE TABLE audit_table (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(250), label VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit_user (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(250), create_date TIMESTAMP, modify_date TIMESTAMP)",
         "CREATE TABLE audit (id BIGINT AUTO_INCREMENT PRIMARY KEY, audit_table_id INTEGER, audit_user_id INTEGER, record_id INTEGER, message VARCHAR(250)" + dates + ")",
         "CREATE TABLE audit_detail (id BIGINT AUTO_INCREMENT PRIMARY KEY, audit_id BIGINT, message VARCHAR(250), field_name VARCHAR(100), old_value VARCHAR(250), new_value VARCHAR(250)" + dates + ")"))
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
