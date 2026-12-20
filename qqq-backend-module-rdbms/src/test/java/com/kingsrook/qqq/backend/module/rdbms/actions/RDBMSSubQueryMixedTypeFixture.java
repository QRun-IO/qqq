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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceEnricher;
import com.kingsrook.qqq.backend.core.instrumentation.StatementExecutionListeners;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QSubQuery;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.QueryManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;


/*******************************************************************************
 ** The tables of the mixed-type sub-query tests of this module, on H2 unless a
 ** subclass names another database: parents with an integer, a long and a
 ** string key, an association table that keeps the keys of any table as text,
 ** and a table of number columns.
 *******************************************************************************/
abstract class RDBMSSubQueryMixedTypeFixture extends RDBMSActionTest
{
   protected static final String TICKET   = "mx_ticket";
   protected static final String LEDGER   = "mx_ledger";
   protected static final String ASSET    = "mx_asset";
   protected static final String LINK     = "mx_link";
   protected static final String NUMBERED = "mx_numbered";

   ////////////////////////////////////////////////////////////////////////////
   // one more than 2^53: a double cannot tell it from the 2^53 a link holds //
   ////////////////////////////////////////////////////////////////////////////
   protected static final String BIG_KEY = "9007199254740993";

   private final List<String> statements = Collections.synchronizedList(new ArrayList<>());

   private RDBMSBackendMetaData backend;



   /*******************************************************************************
    ** The database under test.
    *******************************************************************************/
   protected RDBMSBackendMetaData defineBackend() throws Exception
   {
      return (TestUtils.defineBackend());
   }



   /*******************************************************************************
    ** The column type of a text key.
    *******************************************************************************/
   protected String textKeyType()
   {
      return ("VARCHAR(255)");
   }



   /*******************************************************************************
    ** Three parents that differ in the type of their key; links to them by text
    ** key, one of them for another tenant; and a table of number columns.  No
    ** link is to ticket 0, the number that text which is not a number converts
    ** to where a database converts it at all.
    *******************************************************************************/
   @BeforeEach
   void setUpFixture() throws Exception
   {
      backend = defineBackend();
      QContext.getQInstance().getBackends().put(TestUtils.DEFAULT_BACKEND_NAME, backend);
      sql("DROP TABLE IF EXISTS mx_ticket", "CREATE TABLE mx_ticket (id INTEGER PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_ticket VALUES (0, 'Zero'), (1, 'First'), (2, 'Second'), (3, 'Third')",
         "DROP TABLE IF EXISTS mx_ledger", "CREATE TABLE mx_ledger (id BIGINT PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_ledger VALUES (1, 'First'), (2, 'Second'), (" + BIG_KEY + ", 'Big')",
         "DROP TABLE IF EXISTS mx_asset", "CREATE TABLE mx_asset (id " + textKeyType() + " PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_asset VALUES ('1', 'First'), ('2', 'Second'), ('A-7', 'Lettered')",
         "DROP TABLE IF EXISTS mx_link", "CREATE TABLE mx_link (id INTEGER PRIMARY KEY, tablename VARCHAR(40), recordid " + textKeyType() + ", tag VARCHAR(40), tenant INTEGER)",
         "INSERT INTO mx_link VALUES (1, 'mx_ticket', '1', 'urgent', 1), (2, 'mx_ticket', '2', 'blue', 1), (3, 'mx_ledger', '1', 'urgent', 1), "
            + "(4, 'mx_ledger', '9007199254740992', 'urgent', 1), (5, 'mx_asset', 'A-7', 'urgent', 1), (6, 'mx_asset', '1', 'urgent', 1), (7, 'mx_ticket', '3', 'urgent', 2)",
         "DROP TABLE IF EXISTS mx_numbered", "CREATE TABLE mx_numbered (id INTEGER PRIMARY KEY, intref INTEGER, longref BIGINT, textref " + textKeyType() + ")",
         "INSERT INTO mx_numbered VALUES (1, 1, 1, '1'), (2, 2, " + BIG_KEY + ", '2')");

      QContext.getQInstance().addSecurityKeyType(new QSecurityKeyType().withName("mxTenant"));
      QContext.getQInstance().addTable(table(TICKET, new QFieldMetaData("id", QFieldType.INTEGER), new QFieldMetaData("name", QFieldType.STRING)));
      QContext.getQInstance().addTable(table(LEDGER, new QFieldMetaData("id", QFieldType.LONG), new QFieldMetaData("name", QFieldType.STRING)));
      QContext.getQInstance().addTable(table(ASSET, new QFieldMetaData("id", QFieldType.STRING), new QFieldMetaData("name", QFieldType.STRING)));
      QContext.getQInstance().addTable(table(LINK, new QFieldMetaData("id", QFieldType.INTEGER), new QFieldMetaData("tablename", QFieldType.STRING),
         new QFieldMetaData("recordid", QFieldType.STRING), new QFieldMetaData("tag", QFieldType.STRING), new QFieldMetaData("tenant", QFieldType.INTEGER))
         .withRecordSecurityLock(new RecordSecurityLock().withFieldName("tenant").withSecurityKeyType("mxTenant")));
      QContext.getQInstance().addTable(table(NUMBERED, new QFieldMetaData("id", QFieldType.INTEGER), new QFieldMetaData("intref", QFieldType.INTEGER),
         new QFieldMetaData("longref", QFieldType.LONG), new QFieldMetaData("textref", QFieldType.STRING)));
      new QInstanceEnricher(QContext.getQInstance()).enrich();
      QContext.getQSession().withSecurityKeyValue("mxTenant", 1);
      StatementExecutionListeners.register(execution -> statements.add(execution.sql()));
   }



   /*******************************************************************************
    ** Stop listening.
    *******************************************************************************/
   @AfterEach
   void stopListening()
   {
      StatementExecutionListeners.clear();
   }



   /*******************************************************************************
    ** A fixture table on the test backend.
    *******************************************************************************/
   protected static QTableMetaData table(String name, QFieldMetaData... fields)
   {
      QTableMetaData table = new QTableMetaData().withName(name).withBackendName(TestUtils.DEFAULT_BACKEND_NAME).withPrimaryKeyField("id");
      for(QFieldMetaData field : fields)
      {
         table.withField(field);
      }
      return (table);
   }



   /*******************************************************************************
    ** The text keys of the visible links tagged urgent, for one table or for all.
    *******************************************************************************/
   protected static QSubQuery urgentLinks(String tableName)
   {
      QQueryFilter filter = new QQueryFilter().withCriteria("tag", QCriteriaOperator.EQUALS, "urgent");
      if(tableName != null)
      {
         filter.withCriteria("tablename", QCriteriaOperator.EQUALS, tableName);
      }
      return (new QSubQuery(LINK, "recordid", filter));
   }



   /*******************************************************************************
    ** A filter of the key by a sub-query.
    *******************************************************************************/
   protected static QQueryFilter in(QCriteriaOperator operator, QSubQuery subQuery)
   {
      return (new QQueryFilter(new QFilterCriteria("id", operator, subQuery)));
   }



   /*******************************************************************************
    ** The keys a filter matches, as text.
    *******************************************************************************/
   protected List<String> ids(String tableName, QQueryFilter filter) throws QException
   {
      statements.clear();
      return (new QueryAction().execute(new QueryInput(tableName).withFilter(filter)).getRecords().stream().map(record -> record.getValueString("id")).toList());
   }



   /*******************************************************************************
    ** The last statement the backend ran.
    *******************************************************************************/
   protected String lastStatement()
   {
      return (statements.get(statements.size() - 1));
   }



   /*******************************************************************************
    ** The WHERE clause of the last statement the backend ran.
    *******************************************************************************/
   protected String lastWhere()
   {
      String statement = lastStatement();
      return (statement.substring(statement.indexOf(" WHERE ") + " WHERE ".length()));
   }



   /*******************************************************************************
    ** Run statements, one at a time, on the test database.
    *******************************************************************************/
   protected void sql(String... statements) throws Exception
   {
      try(Connection connection = ConnectionManager.getConnection(backend))
      {
         for(String statement : statements)
         {
            QueryManager.executeUpdate(connection, statement);
         }
      }
   }
}
