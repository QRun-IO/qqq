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
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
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
import com.kingsrook.qqq.backend.module.postgres.BaseTest;
import com.kingsrook.qqq.backend.module.postgres.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.QueryManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A sub-query whose selected field and outer field differ in type, executed on
 ** a real PostgreSQL (the container of the module's tests): integer, long and
 ** string keys against an association table that keeps the keys of any table as
 ** text, and string keys against number columns.
 *******************************************************************************/
public class PostgreSQLSubQueryMixedTypeTest extends BaseTest
{
   private static final String TICKET   = "mx_ticket";
   private static final String LEDGER   = "mx_ledger";
   private static final String ASSET    = "mx_asset";
   private static final String LINK     = "mx_link";
   private static final String NUMBERED = "mx_numbered";

   ////////////////////////////////////////////////////////////////////////////
   // one more than 2^53: a double cannot tell it from the 2^53 a link holds //
   ////////////////////////////////////////////////////////////////////////////
   private static final String BIG_KEY = "9007199254740993";

   private final List<String> statements = Collections.synchronizedList(new ArrayList<>());

   private RDBMSBackendMetaData backend;



   /*******************************************************************************
    ** Three parents that differ in the type of their key; links to them by text
    ** key, one of them for another tenant; and a table of number columns.  No
    ** link is to ticket 0, the number that text which is not a number converts
    ** to where a database converts it at all.
    *******************************************************************************/
   @BeforeEach
   void setUpFixture() throws Exception
   {
      backend = (RDBMSBackendMetaData) QContext.getQInstance().getBackend(TestUtils.DEFAULT_BACKEND_NAME);
      sql("DROP TABLE IF EXISTS mx_ticket", "CREATE TABLE mx_ticket (id INTEGER PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_ticket VALUES (0, 'Zero'), (1, 'First'), (2, 'Second'), (3, 'Third')",
         "DROP TABLE IF EXISTS mx_ledger", "CREATE TABLE mx_ledger (id BIGINT PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_ledger VALUES (1, 'First'), (2, 'Second'), (" + BIG_KEY + ", 'Big')",
         "DROP TABLE IF EXISTS mx_asset", "CREATE TABLE mx_asset (id VARCHAR(255) PRIMARY KEY, name VARCHAR(40))",
         "INSERT INTO mx_asset VALUES ('1', 'First'), ('2', 'Second'), ('A-7', 'Lettered')",
         "DROP TABLE IF EXISTS mx_link", "CREATE TABLE mx_link (id INTEGER PRIMARY KEY, tablename VARCHAR(40), recordid VARCHAR(255), tag VARCHAR(40), tenant INTEGER)",
         "INSERT INTO mx_link VALUES (1, 'mx_ticket', '1', 'urgent', 1), (2, 'mx_ticket', '2', 'blue', 1), (3, 'mx_ledger', '1', 'urgent', 1), "
            + "(4, 'mx_ledger', '9007199254740992', 'urgent', 1), (5, 'mx_asset', 'A-7', 'urgent', 1), (6, 'mx_asset', '1', 'urgent', 1), (7, 'mx_ticket', '3', 'urgent', 2)",
         "DROP TABLE IF EXISTS mx_numbered", "CREATE TABLE mx_numbered (id INTEGER PRIMARY KEY, intref INTEGER, longref BIGINT, textref VARCHAR(255))",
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
    ** An integer key and a long key are compared with the text key as text, on
    ** the outer side; a string key is compared as it always was.
    *******************************************************************************/
   @Test
   void testNumberKeysAgainstATextColumn() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(TICKET)))).containsExactly("1");
      assertThat(lastWhere()).isEqualTo("(CAST(\"mx_ticket\".\"id\" AS TEXT) IN (SELECT \"mx_link\".\"recordid\" FROM \"mx_link\" AS \"mx_link\""
         + " WHERE ((\"mx_link\".\"tag\" = ?) AND (\"mx_link\".\"tablename\" = ?)) AND (((\"mx_link\".\"tenant\" IN (?))))))");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(lastWhere()).startsWith("(CAST(\"mx_ticket\".\"id\" AS TEXT) NOT IN (SELECT \"mx_link\".\"recordid\" FROM ");

      ////////////////////////////////////////////////////////////////////////////////////
      // the long key next to the linked one differs from it only beyond 2^53: compared //
      // as text it is not a match, where a comparison as floating point says it is     //
      ////////////////////////////////////////////////////////////////////////////////////
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, urgentLinks(LEDGER)))).containsExactly("1");
      assertThat(lastWhere()).startsWith("(CAST(\"mx_ledger\".\"id\" AS TEXT) IN (SELECT \"mx_link\".\"recordid\" FROM ");
      assertThat(ids(LEDGER, in(QCriteriaOperator.NOT_IN, urgentLinks(LEDGER)))).containsExactlyInAnyOrder("2", BIG_KEY);

      assertThat(ids(ASSET, in(QCriteriaOperator.IN, urgentLinks(ASSET)))).containsExactlyInAnyOrder("1", "A-7");
      assertThat(lastWhere()).startsWith("(\"mx_asset\".\"id\" IN (SELECT \"mx_link\".\"recordid\" FROM ");
      assertThat(ids(ASSET, in(QCriteriaOperator.NOT_IN, urgentLinks(ASSET)))).containsExactly("2");
   }



   /*******************************************************************************
    ** What PostgreSQL says to the statements without the cast, and to a cast in
    ** the other direction (text to number) once the sub-query returns a key that
    ** is not a number.
    *******************************************************************************/
   @Test
   void testWhatTheCastAvoids()
   {
      assertThatThrownBy(() -> sql("SELECT id FROM mx_ticket WHERE id IN (SELECT recordid FROM mx_link)"))
         .isInstanceOf(SQLException.class).hasMessageContaining("operator does not exist: integer = character varying");
      assertThatThrownBy(() -> sql("SELECT id FROM mx_asset WHERE id IN (SELECT longref FROM mx_numbered)"))
         .isInstanceOf(SQLException.class).hasMessageContaining("operator does not exist: character varying = bigint");
      assertThatThrownBy(() -> sql("SELECT id FROM mx_ticket WHERE id IN (SELECT CAST(recordid AS BIGINT) FROM mx_link WHERE tag = 'urgent')"))
         .isInstanceOf(SQLException.class).hasMessageContaining("invalid input syntax for type bigint");
   }



   /*******************************************************************************
    ** A sub-query that is not narrowed to one table returns keys that are not
    ** numbers; they match no number key (not even 0), and are no error.
    *******************************************************************************/
   @Test
   void testTextThatIsNotANumberIsNotAnError() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactly("1");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(null)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactly("1");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactlyInAnyOrder("1", "A-7");
      assertThat(CountAction.execute(TICKET, in(QCriteriaOperator.IN, urgentLinks(null)))).isEqualTo(1);
   }



   /*******************************************************************************
    ** A string key against an integer and a long column: the selected number is
    ** the side rendered as text.
    *******************************************************************************/
   @Test
   void testStringKeyAgainstNumberColumns() throws Exception
   {
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(\"mx_asset\".\"id\" IN (SELECT CAST(\"mx_numbered\".\"intref\" AS TEXT) FROM \"mx_numbered\" AS \"mx_numbered\" WHERE 1 = 1))");
      assertThat(ids(ASSET, in(QCriteriaOperator.NOT_IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactly("A-7");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "longref", null)))).containsExactly("1");
      assertThat(lastWhere()).isEqualTo("(\"mx_asset\".\"id\" IN (SELECT CAST(\"mx_numbered\".\"longref\" AS TEXT) FROM \"mx_numbered\" AS \"mx_numbered\" WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** Fields of one type, and two number types, are rendered exactly as before
    ** this cast existed: these are the statements the previous version built.
    *******************************************************************************/
   @Test
   void testComparableTypesAreUnchanged() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", new QQueryFilter().withCriteria("id", QCriteriaOperator.GREATER_THAN, 0)))))
         .containsExactlyInAnyOrder("1", "2");
      assertThat(lastStatement()).isEqualTo("SELECT \"mx_ticket\".\"id\", \"mx_ticket\".\"name\" FROM \"mx_ticket\" AS \"mx_ticket\""
         + " WHERE (\"mx_ticket\".\"id\" IN (SELECT \"mx_numbered\".\"intref\" FROM \"mx_numbered\" AS \"mx_numbered\" WHERE (\"mx_numbered\".\"id\" > ?)))");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, new QSubQuery(NUMBERED, "longref", null)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(lastWhere()).isEqualTo("(\"mx_ticket\".\"id\" NOT IN (SELECT \"mx_numbered\".\"longref\" FROM \"mx_numbered\" AS \"mx_numbered\" WHERE 1 = 1))");
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(\"mx_ledger\".\"id\" IN (SELECT \"mx_numbered\".\"intref\" FROM \"mx_numbered\" AS \"mx_numbered\" WHERE 1 = 1))");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "textref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(\"mx_asset\".\"id\" IN (SELECT \"mx_numbered\".\"textref\" FROM \"mx_numbered\" AS \"mx_numbered\" WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** A sub-query in a sub-query (each level compares a number with text), a
    ** sub-query under OR, and the record security lock of the inner table.
    *******************************************************************************/
   @Test
   void testNestedOrAndSecurity() throws Exception
   {
      QSubQuery linksNamedByNumbered = new QSubQuery(LINK, "recordid", new QQueryFilter()
         .withCriteria("tablename", QCriteriaOperator.EQUALS, TICKET)
         .withCriteria("id", QCriteriaOperator.IN, new QSubQuery(NUMBERED, "textref", new QQueryFilter().withCriteria("intref", QCriteriaOperator.GREATER_THAN, 0))));
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, linksNamedByNumbered))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(CAST(\"mx_ticket\".\"id\" AS TEXT) IN (SELECT \"mx_link\".\"recordid\" FROM \"mx_link\" AS \"mx_link\""
         + " WHERE ((\"mx_link\".\"tablename\" = ?) AND (CAST(\"mx_link\".\"id\" AS TEXT) IN (SELECT \"mx_numbered\".\"textref\" FROM \"mx_numbered\" AS \"mx_numbered\""
         + " WHERE (\"mx_numbered\".\"intref\" > ?)))) AND (((\"mx_link\".\"tenant\" IN (?))))))");

      QQueryFilter thirdOrUrgent = new QQueryFilter().withBooleanOperator(QQueryFilter.BooleanOperator.OR)
         .withCriteria("name", QCriteriaOperator.EQUALS, "Third")
         .withSubFilter(in(QCriteriaOperator.IN, urgentLinks(TICKET)));
      assertThat(ids(TICKET, thirdOrUrgent)).containsExactlyInAnyOrder("1", "3");
      assertThat(lastWhere()).startsWith("((\"mx_ticket\".\"name\" = ?)) OR ((CAST(\"mx_ticket\".\"id\" AS TEXT) IN (SELECT \"mx_link\".\"recordid\" FROM ");

      QContext.getQSession().withSecurityKeyValue("mxTenant", 2);
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("1", "3");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("0", "2");
   }



   /*******************************************************************************
    ** A fixture table on the test backend.
    *******************************************************************************/
   private static QTableMetaData table(String name, QFieldMetaData... fields)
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
   private static QSubQuery urgentLinks(String tableName)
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
   private static QQueryFilter in(QCriteriaOperator operator, QSubQuery subQuery)
   {
      return (new QQueryFilter(new QFilterCriteria("id", operator, subQuery)));
   }



   /*******************************************************************************
    ** The keys a filter matches, as text.
    *******************************************************************************/
   private List<String> ids(String tableName, QQueryFilter filter) throws QException
   {
      statements.clear();
      return (new QueryAction().execute(new QueryInput(tableName).withFilter(filter)).getRecords().stream().map(record -> record.getValueString("id")).toList());
   }



   /*******************************************************************************
    ** The last statement the backend ran.
    *******************************************************************************/
   private String lastStatement()
   {
      return (statements.get(statements.size() - 1));
   }



   /*******************************************************************************
    ** The WHERE clause of the last statement the backend ran.
    *******************************************************************************/
   private String lastWhere()
   {
      String statement = lastStatement();
      return (statement.substring(statement.indexOf(" WHERE ") + " WHERE ".length()));
   }



   /*******************************************************************************
    ** Run statements, one at a time, on the test database.
    *******************************************************************************/
   private void sql(String... statements) throws Exception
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
