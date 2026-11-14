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
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QSubQuery;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Opt-in: mixed-type sub-queries on a real MySQL 8.4, in a disposable
 ** test-owned pinned container.  MySQL keeps its implicit comparison, so the
 ** statements carry no cast; this records what that comparison returns,
 ** including the rare rows it matches wrongly.  The text key columns have a
 ** collation other than the connection's, which is what an upgraded database
 ** commonly has.
 *******************************************************************************/
@EnabledIfSystemProperty(named = "mysqlSubQueryMixedTypeTests", matches = "true")
class MySqlSubQueryMixedTypeTest extends RDBMSSubQueryMixedTypeFixture
{
   private static MySQLContainer mysql;
   private static String         url;



   /*******************************************************************************
    ** Start the pinned provider.
    *******************************************************************************/
   @BeforeAll
   static void start()
   {
      mysql = new MySQLContainer(DockerImageName.parse("mysql@sha256:a0225d1ea6631c8bc2385dc4c2faba17bbf1834ecf369e1659a9a382bd8d5dd7"))
         .withDatabaseName("mixed_types").withUsername("root").withPassword(UUID.randomUUID().toString());
      mysql.start();
      url = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/mixed_types?useSSL=false&allowPublicKeyRetrieval=true";
   }



   /*******************************************************************************
    ** Stop only the owned provider.
    *******************************************************************************/
   @AfterAll
   static void stop()
   {
      ConnectionManager.closeConnectionProviders();
      if(mysql != null)
      {
         mysql.stop();
      }
   }



   /*******************************************************************************
    ** The disposable MySQL, under the test backend's name.
    *******************************************************************************/
   @Override
   protected RDBMSBackendMetaData defineBackend()
   {
      RDBMSBackendMetaData backend = new RDBMSBackendMetaData().withName(TestUtils.DEFAULT_BACKEND_NAME).withVendor(RDBMSBackendMetaData.VENDOR_MYSQL)
         .withHostName(mysql.getHost()).withPort(mysql.getMappedPort(3306)).withDatabaseName("mixed_types")
         .withUsername(mysql.getUsername()).withPassword(mysql.getPassword());
      backend.setJdbcUrl(url);
      return (backend);
   }



   /*******************************************************************************
    ** A collation other than the one the connection negotiates (utf8mb4_0900_ai_ci).
    *******************************************************************************/
   @Override
   protected String textKeyType()
   {
      return ("VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
   }



   /*******************************************************************************
    ** The statements are the ones built before the cast existed, and where every
    ** text key the sub-query returns is a number within 2^53, MySQL's implicit
    ** comparison returns the right rows, in both directions.
    *******************************************************************************/
   @Test
   void testImplicitComparisonIsKept() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(TICKET)))).containsExactly("1");
      assertThat(lastWhere()).isEqualTo("(`mx_ticket`.`id` IN (SELECT `mx_link`.`recordid` FROM `mx_link` AS `mx_link`"
         + " WHERE ((`mx_link`.`tag` = ?) AND (`mx_link`.`tablename` = ?)) AND (((`mx_link`.`tenant` IN (?))))))");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(lastWhere()).startsWith("(`mx_ticket`.`id` NOT IN (SELECT `mx_link`.`recordid` FROM ");

      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(`mx_asset`.`id` IN (SELECT `mx_numbered`.`intref` FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "longref", null)))).containsExactly("1");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, urgentLinks(ASSET)))).containsExactlyInAnyOrder("1", "A-7");
   }



   /*******************************************************************************
    ** The known cost of keeping it: the comparison is made in floating point.
    ** Text that is not a number ('A-7') converts to 0, so ticket 0 matches a
    ** sub-query that is not narrowed to number keys; and the ledger key 2^53 + 1
    ** matches the link to 2^53.  Neither row should match; H2, SQLite and
    ** PostgreSQL, which compare as text, do not return them.
    *******************************************************************************/
   @Test
   void testKnownWrongMatchesOfTheImplicitComparison() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactlyInAnyOrder("0", "1");
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, urgentLinks(LEDGER)))).containsExactlyInAnyOrder("1", BIG_KEY);
   }



   /*******************************************************************************
    ** What comparing as text would take on MySQL, should it opt in: CAST(x AS CHAR)
    ** fails against a column whose collation is not the connection's, where
    ** CONCAT(x) yields to the column and returns only the right rows.
    *******************************************************************************/
   @Test
   void testTextComparisonOnMySql() throws Exception
   {
      assertThatThrownBy(() -> keys("SELECT id FROM mx_ticket WHERE CAST(id AS CHAR) IN (SELECT recordid FROM mx_link)"))
         .isInstanceOf(SQLException.class).hasMessageContaining("Illegal mix of collations");
      assertThat(keys("SELECT id FROM mx_ticket WHERE CONCAT(id) IN (SELECT recordid FROM mx_link WHERE tag = 'urgent')")).containsExactlyInAnyOrder("1", "3");
      assertThat(keys("SELECT id FROM mx_ledger WHERE CONCAT(id) IN (SELECT recordid FROM mx_link WHERE tablename = 'mx_ledger')")).containsExactly("1");
   }



   /*******************************************************************************
    ** The first column of a statement's rows, as text, on a connection of the
    ** test's own.
    *******************************************************************************/
   private static List<String> keys(String sql) throws SQLException
   {
      List<String> keys = new ArrayList<>();
      try(Connection connection = DriverManager.getConnection(url, mysql.getUsername(), mysql.getPassword());
         Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(sql))
      {
         while(resultSet.next())
         {
            keys.add(resultSet.getString(1));
         }
      }
      return (keys);
   }
}
