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
import java.sql.Statement;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** A count that needs DISTINCT (a security join that fans out) names the
 ** primary key by its backend column, not its metadata field name (#894).
 *******************************************************************************/
class DistinctCountRenamedPrimaryKeyTest extends RDBMSActionTest
{
   private static final String READING = "renamedKeyReading";
   private static final String VIEWER  = "renamedKeyViewer";
   private static final String KEY     = "renamedKeyViewerKey";



   /*******************************************************************************
    ** reading 1 is viewable by key 7 twice (fan-out) and by key 8; reading 2 by
    ** key 8 only.
    *******************************************************************************/
   @BeforeEach
   void seed() throws Exception
   {
      primeTestDatabase();
      executeSql("CREATE TABLE renamed_key_reading (reading_id INT PRIMARY KEY, label VARCHAR(30))");
      executeSql("CREATE TABLE renamed_key_viewer (id INT PRIMARY KEY, reading_ref INT, viewer_key INT)");
      executeSql("INSERT INTO renamed_key_reading (reading_id, label) VALUES (1, 'one'), (2, 'two')");
      executeSql("INSERT INTO renamed_key_viewer (id, reading_ref, viewer_key) VALUES (10, 1, 7), (11, 1, 7), (12, 1, 8), (20, 2, 8)");

      QInstance qInstance = QContext.getQInstance();
      qInstance.addSecurityKeyType(new QSecurityKeyType().withName(KEY));
      qInstance.addJoin(new QJoinMetaData().withName("renamedKeyReadingJoinViewer").withLeftTable(READING).withRightTable(VIEWER)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "readingId")));

      qInstance.addTable(new QTableMetaData().withName(READING).withBackendName(TestUtils.DEFAULT_BACKEND_NAME)
         .withBackendDetails(new RDBMSTableBackendDetails().withTableName("renamed_key_reading")).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withBackendName("reading_id"))
         .withField(new QFieldMetaData("label", QFieldType.STRING))
         .withRecordSecurityLock(new RecordSecurityLock().withSecurityKeyType(KEY).withFieldName(VIEWER + ".viewerKey")
            .withJoinNameChain(List.of("renamedKeyReadingJoinViewer"))));
      qInstance.addTable(new QTableMetaData().withName(VIEWER).withBackendName(TestUtils.DEFAULT_BACKEND_NAME)
         .withBackendDetails(new RDBMSTableBackendDetails().withTableName("renamed_key_viewer")).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("readingId", QFieldType.INTEGER).withBackendName("reading_ref"))
         .withField(new QFieldMetaData("viewerKey", QFieldType.INTEGER).withBackendName("viewer_key")));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void removeFixture() throws Exception
   {
      executeSql("DROP TABLE IF EXISTS renamed_key_viewer");
      executeSql("DROP TABLE IF EXISTS renamed_key_reading");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testDistinctCountUsesBackendColumn() throws Exception
   {
      QContext.setQSession(new QSession().withSecurityKeyValue(KEY, 7));
      assertEquals(1, new CountAction().execute(new CountInput(READING)).getCount());
      CountOutput withDistinct = new CountAction().execute(new CountInput(READING).withIncludeDistinctCount(true));
      assertEquals(1, withDistinct.getDistinctCount());
      assertEquals(1, new QueryAction().execute(new QueryInput(READING)).getRecords().size());

      QContext.setQSession(new QSession().withSecurityKeyValue(KEY, 8));
      assertEquals(2, new CountAction().execute(new CountInput(READING)).getCount());
      assertEquals(2, new QueryAction().execute(new QueryInput(READING)).getRecords().size());

      QContext.setQSession(new QSession().withSecurityKeyValue(KEY, 9));
      assertEquals(0, new CountAction().execute(new CountInput(READING)).getCount());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void executeSql(String sql) throws Exception
   {
      try(Connection connection = ConnectionManager.getConnection(TestUtils.defineBackend());
          Statement statement = connection.createStatement())
      {
         statement.execute(sql);
      }
   }
}
