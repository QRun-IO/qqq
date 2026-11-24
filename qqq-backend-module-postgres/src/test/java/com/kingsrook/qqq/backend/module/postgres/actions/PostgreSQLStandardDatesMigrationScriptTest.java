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


import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.kingsrook.qqq.backend.module.postgres.BaseTest;
import com.kingsrook.qqq.backend.module.postgres.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** docs/migration/standard-dates/postgresql.sql, run against the tables as they
 ** were before it: it adds the columns without rewriting a table, fills the rows
 ** that were there, leaves a default for rows the previous release writes - and
 ** can be run again without touching a value written since.
 *******************************************************************************/
class PostgreSQLStandardDatesMigrationScriptTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testScriptMigratesAndCanBeRunAgain() throws Exception
   {
      try(Connection connection = new ConnectionManager().getConnection(TestUtils.defineBackend()); Statement statement = connection.createStatement())
      {
         for(String sql : statements(new String(getClass().getResourceAsStream("/standard-dates-before-migration.sql").readAllBytes(), StandardCharsets.UTF_8)))
         {
            statement.execute(sql);
         }
         long auditFileBefore = scalar(statement, "SELECT relfilenode FROM pg_class WHERE relname = 'audit'");

         List<String> script = statements(Files.readString(Path.of("..", "docs", "migration", "standard-dates", "postgresql.sql")));
         assertThat(script).isNotEmpty();
         for(String sql : script)
         {
            statement.execute(sql);
         }

         /////////////////////////////////////////////////////////////////////////////
         // the columns were added without rewriting the table, and every row that //
         // was there has both dates, from the table's own time where it has one   //
         /////////////////////////////////////////////////////////////////////////////
         assertThat(scalar(statement, "SELECT relfilenode FROM pg_class WHERE relname = 'audit'")).isEqualTo(auditFileBefore);
         assertThat(scalar(statement, "SELECT count(*) FROM audit WHERE create_date IS DISTINCT FROM \"timestamp\" OR modify_date IS DISTINCT FROM \"timestamp\"")).isZero();
         assertThat(scalar(statement, "SELECT count(*) FROM audit_detail d JOIN audit a ON a.id = d.audit_id WHERE d.create_date IS DISTINCT FROM a.\"timestamp\" OR d.modify_date IS DISTINCT FROM a.\"timestamp\"")).isZero();
         assertThat(scalar(statement, "SELECT count(*) FROM jobs_worker WHERE create_date IS NULL OR modify_date IS NULL")).isZero();
         assertThat(scalar(statement, "SELECT count(*) FROM jobs_event WHERE modify_date IS NULL")).isZero();
         assertThat(scalar(statement, "SELECT count(*) FROM health_check WHERE create_date IS NULL OR modify_date IS NULL")).isZero();
         assertThat(scalar(statement, "SELECT count(*) FROM esb_outbox WHERE modify_date IS DISTINCT FROM COALESCE(sent_at, created_at)")).isZero();

         ///////////////////////////////////////////////////////////////////////////////
         // the previous release, which does not name the columns, writes a row: it  //
         // gets the default.  This release writes a row, and moves another's dates. //
         ///////////////////////////////////////////////////////////////////////////////
         statement.execute("INSERT INTO audit (audit_table_id, record_id, message, \"timestamp\") VALUES (1, 'previous-release', 'm', '2026-03-01 00:00:00')");
         statement.execute("INSERT INTO audit (audit_table_id, record_id, message, \"timestamp\", create_date, modify_date) VALUES (1, 'this-release', 'm', '2026-03-01 00:00:00', '2026-03-01 00:00:05', '2026-03-01 00:00:05')");
         statement.execute("UPDATE jobs_worker SET modify_date = '2027-01-01 00:00:00' WHERE pod_id = 'a'");
         assertThat(scalar(statement, "SELECT count(*) FROM audit WHERE record_id = 'previous-release' AND create_date > '2026-06-01' AND modify_date > '2026-06-01'")).isEqualTo(1);

         /////////////////////////////////////////////////////////////////////////
         // a second run changes nothing that either release wrote in between  //
         /////////////////////////////////////////////////////////////////////////
         for(String sql : script)
         {
            statement.execute(sql);
         }
         assertThat(scalar(statement, "SELECT count(*) FROM audit WHERE record_id = 'this-release' AND create_date = '2026-03-01 00:00:05' AND modify_date = '2026-03-01 00:00:05'")).isEqualTo(1);
         assertThat(scalar(statement, "SELECT count(*) FROM audit WHERE record_id = 'previous-release' AND create_date > '2026-06-01'")).isEqualTo(1);
         assertThat(scalar(statement, "SELECT count(*) FROM jobs_worker WHERE pod_id = 'a' AND modify_date = '2027-01-01 00:00:00'")).isEqualTo(1);
      }
   }



   /*******************************************************************************
    ** The statements of a script: without its comments and without the line that
    ** is for psql only.
    *******************************************************************************/
   private static List<String> statements(String script)
   {
      List<String> lines = new ArrayList<>();
      for(String line : script.split("\n"))
      {
         if(!line.startsWith("--") && !line.startsWith("\\"))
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
