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
 ** Opt-in: the mixed-type sub-query cases on a real MySQL 8.4, in a disposable
 ** test-owned pinned container.  The text key columns have a collation other
 ** than the connection's, which is what an upgraded database commonly has.
 *******************************************************************************/
@EnabledIfSystemProperty(named = "mysqlSubQueryMixedTypeTests", matches = "true")
class MySqlSubQueryMixedTypeTest extends RDBMSSubQueryMixedTypeTest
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
    ** CONCAT, not CAST: see BaseRDBMSActionStrategy.
    *******************************************************************************/
   @Override
   protected String asText(String expression)
   {
      return ("CONCAT(" + expression + ")");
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
    ** Why this dialect does not render the text with CAST(x AS CHAR), and what
    ** the implicit comparison it replaces returned: with a text key that is not a
    ** number, and one beyond 2^53, MySQL matched ticket 0 and the wrong ledger.
    *******************************************************************************/
   @Test
   void testWhatTheCastAvoids() throws Exception
   {
      assertThatThrownBy(() -> keys("SELECT id FROM mx_ticket WHERE CAST(id AS CHAR) IN (SELECT recordid FROM mx_link)"))
         .isInstanceOf(SQLException.class).hasMessageContaining("Illegal mix of collations");
      assertThat(keys("SELECT id FROM mx_ticket WHERE CONCAT(id) IN (SELECT recordid FROM mx_link WHERE tag = 'urgent')")).containsExactlyInAnyOrder("1", "3");
      assertThat(keys("SELECT id FROM mx_ticket WHERE id IN (SELECT recordid FROM mx_link WHERE tag = 'urgent')")).containsExactlyInAnyOrder("0", "1", "3");
      assertThat(keys("SELECT id FROM mx_ledger WHERE id IN (SELECT recordid FROM mx_link WHERE tablename = 'mx_ledger')")).containsExactlyInAnyOrder("1", "9007199254740993");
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
