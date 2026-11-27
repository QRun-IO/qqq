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


import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.module.rdbms.RDBMSBackendModule;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** docs/migration/standard-dates/mysql.sql against MySQL: its audit block adds
 ** the columns and fills the rows that were there, and while a backfill is open
 ** the application can still insert an audit.
 **
 ** Under MySQL's default isolation (REPEATABLE READ) an open backfill UPDATE
 ** holds gap locks on the range it scans, and an INSERT into the table waits for
 ** it until it gives up - an audit on every record change.  The script sets
 ** READ COMMITTED for its session; the test shows both.
 *******************************************************************************/
class MySqlStandardDatesMigrationScriptTest
{
   private static MySQLContainer<?> mysql;



   /*******************************************************************************
    ** The server's own default isolation (REPEATABLE READ), as an application has it.
    *******************************************************************************/
   @BeforeAll
   static void start()
   {
      mysql = new MySQLContainer<>(DockerImageName.parse("mysql@sha256:a0225d1ea6631c8bc2385dc4c2faba17bbf1834ecf369e1659a9a382bd8d5dd7").asCompatibleSubstituteFor("mysql"))
         .withDatabaseName("standard_dates").withUsername("root").withPassword(UUID.randomUUID().toString());
      mysql.start();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterAll
   static void stop()
   {
      if(mysql != null)
      {
         mysql.stop();
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testAuditBlockMigratesAndItsBackfillDoesNotBlockInserts() throws Exception
   {
      List<String> script      = statements(Files.readString(Path.of("..", "docs", "migration", "standard-dates", "mysql.sql")));
      String       isolation   = script.stream().filter(sql -> sql.startsWith("SET SESSION TRANSACTION ISOLATION LEVEL")).findFirst().orElseThrow();
      List<String> auditAlters = script.stream().filter(sql -> sql.startsWith("ALTER TABLE audit ")).toList();
      String       auditUpdate = script.stream().filter(sql -> sql.startsWith("UPDATE audit SET")).findFirst().orElseThrow();
      assertThat(isolation).isEqualTo("SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED");
      assertThat(auditAlters).hasSize(2);
      assertThat(script.indexOf(isolation)).isLessThan(script.indexOf(auditUpdate));

      try(Connection migration = connect(); Connection application = connect(); Statement migrate = migration.createStatement(); Statement apply = application.createStatement())
      {
         migrate.execute("CREATE TABLE audit (id BIGINT AUTO_INCREMENT PRIMARY KEY, audit_table_id INT, record_id VARCHAR(250), message VARCHAR(250), `timestamp` TIMESTAMP NULL)");
         migrate.execute("INSERT INTO audit (audit_table_id, record_id, message, `timestamp`) VALUES (1, '1', 'm', '2026-01-01 00:01:00'), (1, '2', 'm', '2026-01-01 00:02:00')");
         apply.execute("SET SESSION innodb_lock_wait_timeout = 2");
         for(String sql : auditAlters)
         {
            migrate.execute(sql);
         }

         /////////////////////////////////////////////////////////////////////////////////
         // the columns keep microseconds, as the dates QQQ stamps have: a whole-second //
         // column would round, and the value an insert returns would not be the row's  //
         /////////////////////////////////////////////////////////////////////////////////
         assertThat(scalar(apply, "SELECT MIN(DATETIME_PRECISION) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'audit' AND COLUMN_NAME IN ('create_date', 'modify_date')")).isEqualTo(6);
         apply.execute("INSERT INTO audit (audit_table_id, record_id, message, `timestamp`, create_date, modify_date) VALUES (1, 'microseconds', 'm', '2026-01-01 00:03:00', '2026-01-01 00:03:00.123456', '2026-01-01 00:03:00.123456')");
         assertThat(scalar(apply, "SELECT COUNT(*) FROM audit WHERE record_id = 'microseconds' AND modify_date = '2026-01-01 00:03:00.123456' AND MICROSECOND(create_date) = 123456")).isEqualTo(1);

         //////////////////////////////////////////////////////////////////////////////////
         // after each backfill the script prints what is left of the table and where   //
         // the next range starts, so a table larger than one range cannot pass for done //
         //////////////////////////////////////////////////////////////////////////////////
         String auditRemaining = script.stream().filter(sql -> sql.startsWith("SELECT 'audit' AS table_checked")).findFirst().orElseThrow();
         assertThat(script.indexOf(auditRemaining)).isEqualTo(script.indexOf(auditUpdate) + 1);
         assertThat(scalar(apply, "SELECT rows_still_without_dates FROM (" + auditRemaining + ") remaining")).isEqualTo(2);
         assertThat(scalar(apply, "SELECT next_range_starts_at FROM (" + auditRemaining + ") remaining")).isEqualTo(1);

         ///////////////////////////////////////////////////////////////////////////////
         // without the script's isolation statement: while the backfill is open, an //
         // audit insert waits for it and is refused                                 //
         ///////////////////////////////////////////////////////////////////////////////
         migration.setAutoCommit(false);
         migrate.execute(auditUpdate);
         assertThatThrownBy(() -> apply.execute("INSERT INTO audit (audit_table_id, record_id, message, `timestamp`) VALUES (1, 'blocked', 'm', '2026-03-01 00:00:00')"))
            .isInstanceOf(SQLException.class).hasMessageContaining("Lock wait timeout");
         migration.rollback();

         ///////////////////////////////////////////////////////////////////
         // as the script runs it: the insert proceeds during the backfill //
         ///////////////////////////////////////////////////////////////////
         migration.setAutoCommit(true);
         migrate.execute(isolation);
         migration.setAutoCommit(false);
         migrate.execute(auditUpdate);
         apply.execute("INSERT INTO audit (audit_table_id, record_id, message, `timestamp`) VALUES (1, 'previous-release', 'm', '2026-03-01 00:00:00')");
         migration.commit();

         assertThat(scalar(apply, "SELECT COUNT(*) FROM audit WHERE record_id IN ('1', '2') AND create_date = `timestamp` AND modify_date = `timestamp`")).isEqualTo(2);
         assertThat(scalar(apply, "SELECT COUNT(*) FROM audit WHERE record_id = 'previous-release' AND create_date IS NOT NULL AND modify_date IS NOT NULL")).isEqualTo(1);
         assertThat(scalar(apply, "SELECT rows_still_without_dates FROM (" + auditRemaining + ") remaining")).isZero();

         ////////////////////////////////////////////////////////////////////////////
         // the backfill can be repeated: it touches only rows that have no value //
         ////////////////////////////////////////////////////////////////////////////
         apply.execute("UPDATE audit SET create_date = '2026-05-05 05:05:05' WHERE record_id = '1'");
         migrate.execute(auditUpdate);
         migration.commit();
         assertThat(scalar(apply, "SELECT COUNT(*) FROM audit WHERE record_id = '1' AND create_date = '2026-05-05 05:05:05'")).isEqualTo(1);
      }
   }



   /*******************************************************************************
    ** The startup check on MySQL: a column that is not there is reported (MySQL's
    ** SQLState for an unknown column), and nothing is once the script's audit
    ** block has run.
    *******************************************************************************/
   @Test
   void testStartupCheckNamesTheMissingColumnsOnMySql() throws Exception
   {
      List<String> script = statements(Files.readString(Path.of("..", "docs", "migration", "standard-dates", "mysql.sql")));
      RDBMSBackendMetaData backend = new RDBMSBackendMetaData().withName("mysql").withVendor(RDBMSBackendMetaData.VENDOR_MYSQL).withUsername(mysql.getUsername()).withPassword(mysql.getPassword());
      backend.setJdbcUrl(mysql.getJdbcUrl().replaceAll("/[^/?]+(\\?.*)?$", "/standard_dates_check") + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&useSSL=false&allowPublicKeyRetrieval=true");
      QTableMetaData audit = new QTableMetaData().withName("audit").withBackendName("mysql").withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.LONG))
         .withField(new QFieldMetaData("createDate", QFieldType.DATE_TIME).withBackendName("create_date"))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withBackendName("modify_date"));

      try(Connection connection = connect(); Statement statement = connection.createStatement())
      {
         statement.execute("CREATE DATABASE standard_dates_check");
         statement.execute("CREATE TABLE standard_dates_check.audit (id BIGINT AUTO_INCREMENT PRIMARY KEY, message VARCHAR(250), `timestamp` TIMESTAMP NULL)");
         assertThat(new RDBMSBackendModule().findMissingColumns(backend, audit, List.of("createDate", "modifyDate"))).containsExactly("audit.create_date", "audit.modify_date");

         statement.execute("USE standard_dates_check");
         for(String sql : script.stream().filter(sql -> sql.startsWith("ALTER TABLE audit ")).toList())
         {
            statement.execute(sql);
         }
         assertThat(new RDBMSBackendModule().findMissingColumns(backend, audit, List.of("createDate", "modifyDate"))).isEmpty();
      }
      finally
      {
         ConnectionManager.closeConnectionProviders();
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Connection connect() throws SQLException
   {
      return (DriverManager.getConnection(mysql.getJdbcUrl() + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&useSSL=false&allowPublicKeyRetrieval=true", mysql.getUsername(), mysql.getPassword()));
   }



   /*******************************************************************************
    ** The statements of a script, without its comments.
    *******************************************************************************/
   private static List<String> statements(String script)
   {
      List<String> lines = new ArrayList<>();
      for(String line : script.split("\n"))
      {
         if(!line.startsWith("--"))
         {
            lines.add(line);
         }
      }
      return (Arrays.stream(String.join("\n", lines).split(";")).map(String::trim).filter(sql -> !sql.isEmpty()).toList());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static long scalar(Statement statement, String sql) throws Exception
   {
      try(ResultSet resultSet = statement.executeQuery(sql))
      {
         resultSet.next();
         return (resultSet.getLong(1));
      }
   }
}
