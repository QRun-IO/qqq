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


import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QSubQuery;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import com.kingsrook.qqq.backend.module.rdbms.strategy.BaseRDBMSActionStrategy;
import com.kingsrook.qqq.backend.module.rdbms.strategy.RDBMSActionStrategyInterface;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The SQL of a mixed-type sub-query for each vendor the base strategy serves,
 ** built by the production query action and recorded instead of executed, so
 ** the MySQL statements are checked without a MySQL server.
 *******************************************************************************/
class RDBMSSubQueryMixedTypeSqlTest
{

   /*******************************************************************************
    ** Clear thread context.
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      QContext.clear();
   }



   /*******************************************************************************
    ** The MySQL family keeps its implicit comparison: for an integer or long key
    ** against a text column, and a string key against integer and long columns,
    ** these are the statements built before the cast existed, to the byte.  The
    ** family is every vendor name that contains mysql or mariadb, in any case
    ** (MySQL itself rejects the portable cast; MariaDB would silently change to
    ** a text comparison).
    *******************************************************************************/
   @ParameterizedTest
   @CsvSource({ "mysql", "aurora-mysql", "mariadb", "MariaDB", "MySQL", "acme-mysql-8" })
   void testMySqlIsUnchanged(String vendor) throws Exception
   {
      RecordingStrategy strategy = strategyFor(vendor);
      assertThat(where(strategy, "ticket", QCriteriaOperator.IN, new QSubQuery("link", "recordId", new QQueryFilter().withCriteria("tag", QCriteriaOperator.EQUALS, "urgent"))))
         .isEqualTo("(`ticket`.`id` IN (SELECT `link`.`recordId` FROM `link` AS `link` WHERE (`link`.`tag` = ?)))");
      assertThat(where(strategy, "ledger", QCriteriaOperator.NOT_IN, new QSubQuery("link", "recordId", null)))
         .isEqualTo("(`ledger`.`id` NOT IN (SELECT `link`.`recordId` FROM `link` AS `link` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.IN, new QSubQuery("ticket", "id", null)))
         .isEqualTo("(`asset`.`id` IN (SELECT `ticket`.`id` FROM `ticket` AS `ticket` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.NOT_IN, new QSubQuery("ledger", "id", null)))
         .isEqualTo("(`asset`.`id` NOT IN (SELECT `ledger`.`id` FROM `ledger` AS `ledger` WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** H2, and any other vendor on the base strategy: integer and long keys
    ** against a text column, a string key against integer and long columns, and
    ** both operators.
    *******************************************************************************/
   @ParameterizedTest
   @CsvSource(delimiter = '|', value = {
      "h2    | CAST(%s AS VARCHAR(20))",
      "other | CAST(%s AS VARCHAR(20))" })
   void testNumberSideIsRenderedAsText(String vendor, String asText) throws Exception
   {
      RecordingStrategy strategy = strategyFor(vendor);
      assertThat(where(strategy, "ticket", QCriteriaOperator.IN, new QSubQuery("link", "recordId", new QQueryFilter().withCriteria("tag", QCriteriaOperator.EQUALS, "urgent"))))
         .isEqualTo("(" + asText.formatted("`ticket`.`id`") + " IN (SELECT `link`.`recordId` FROM `link` AS `link` WHERE (`link`.`tag` = ?)))");
      assertThat(where(strategy, "ledger", QCriteriaOperator.NOT_IN, new QSubQuery("link", "recordId", null)))
         .isEqualTo("(" + asText.formatted("`ledger`.`id`") + " NOT IN (SELECT `link`.`recordId` FROM `link` AS `link` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.IN, new QSubQuery("ticket", "id", null)))
         .isEqualTo("(`asset`.`id` IN (SELECT " + asText.formatted("`ticket`.`id`") + " FROM `ticket` AS `ticket` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.NOT_IN, new QSubQuery("ledger", "id", null)))
         .isEqualTo("(`asset`.`id` NOT IN (SELECT " + asText.formatted("`ledger`.`id`") + " FROM `ledger` AS `ledger` WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** One type on both sides, two number types, and a pair with no text form
    ** common to every database (decimal with string) are rendered as they were.
    *******************************************************************************/
   @ParameterizedTest
   @CsvSource({ "mysql", "aurora-mysql", "h2" })
   void testOtherPairsAreUnchanged(String vendor) throws Exception
   {
      RecordingStrategy strategy = strategyFor(vendor);
      assertThat(where(strategy, "ticket", QCriteriaOperator.IN, new QSubQuery("link", "id", null)))
         .isEqualTo("(`ticket`.`id` IN (SELECT `link`.`id` FROM `link` AS `link` WHERE 1 = 1))");
      assertThat(where(strategy, "ticket", QCriteriaOperator.IN, new QSubQuery("ledger", "id", null)))
         .isEqualTo("(`ticket`.`id` IN (SELECT `ledger`.`id` FROM `ledger` AS `ledger` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.NOT_IN, new QSubQuery("link", "recordId", null)))
         .isEqualTo("(`asset`.`id` NOT IN (SELECT `link`.`recordId` FROM `link` AS `link` WHERE 1 = 1))");
      assertThat(where(strategy, "asset", QCriteriaOperator.IN, new QSubQuery("link", "weight", null)))
         .isEqualTo("(`asset`.`id` IN (SELECT `link`.`weight` FROM `link` AS `link` WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** The hook itself: a strategy that only implements the interface gets the
    ** portable form, the base strategy tolerates an unknown backend, and it
    ** returns the expression as given for the MySQL family.
    *******************************************************************************/
   @Test
   void testStrategyHook()
   {
      RDBMSActionStrategyInterface interfaceDefault = (RDBMSActionStrategyInterface) Proxy.newProxyInstance(getClass().getClassLoader(),
         new Class<?>[] { RDBMSActionStrategyInterface.class }, (proxy, method, args) -> InvocationHandler.invokeDefault(proxy, method, args));
      assertThat(interfaceDefault.getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("mysql"))).isEqualTo("CAST(t.id AS VARCHAR(20))");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", null)).isEqualTo("CAST(t.id AS VARCHAR(20))");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData())).isEqualTo("CAST(t.id AS VARCHAR(20))");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("mysql"))).isEqualTo("t.id");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("aurora-mysql"))).isEqualTo("t.id");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("mariadb"))).isEqualTo("t.id");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("Acme-MySQL-8"))).isEqualTo("t.id");
      assertThat(new BaseRDBMSActionStrategy().getIntegerAsStringExpression("t.id", new RDBMSBackendMetaData().withVendor("h2"))).isEqualTo("CAST(t.id AS VARCHAR(20))");
   }



   /*******************************************************************************
    ** An instance on a backend of the given vendor, whose strategy records.
    *******************************************************************************/
   private static RecordingStrategy strategyFor(String vendor)
   {
      RDBMSBackendMetaData backend = new RDBMSBackendMetaData().withName("recorded").withVendor(vendor).withHostName("localhost").withDatabaseName("test").withUsername("test");
      backend.withActionStrategyCodeReference(new QCodeReference(RecordingStrategy.class));
      QInstance instance = new QInstance();
      instance.addBackend(backend);
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), TestUtils.defineAuthentication());
      instance.addTable(table("ticket", QFieldType.INTEGER));
      instance.addTable(table("ledger", QFieldType.LONG));
      instance.addTable(table("asset", QFieldType.STRING));
      instance.addTable(table("link", QFieldType.INTEGER).withField(new QFieldMetaData("recordId", QFieldType.STRING))
         .withField(new QFieldMetaData("tag", QFieldType.STRING)).withField(new QFieldMetaData("weight", QFieldType.DECIMAL)));
      QContext.init(instance, new QSession());
      return ((RecordingStrategy) backend.getActionStrategy());
   }



   /*******************************************************************************
    ** A table with a key of the given type.
    *******************************************************************************/
   private static QTableMetaData table(String name, QFieldType keyType)
   {
      return (new QTableMetaData().withName(name).withBackendName("recorded").withPrimaryKeyField("id").withField(new QFieldMetaData("id", keyType)));
   }



   /*******************************************************************************
    ** The WHERE clause the production query action builds for the key filtered by
    ** a sub-query.
    *******************************************************************************/
   private static String where(RecordingStrategy strategy, String tableName, QCriteriaOperator operator, QSubQuery subQuery) throws Exception
   {
      PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(RDBMSSubQueryMixedTypeSqlTest.class.getClassLoader(), new Class<?>[] { PreparedStatement.class },
         (proxy, method, args) -> null);
      Connection connection = (Connection) Proxy.newProxyInstance(RDBMSSubQueryMixedTypeSqlTest.class.getClassLoader(), new Class<?>[] { Connection.class },
         (proxy, method, args) -> method.getName().equals("prepareStatement") ? statement : null);
      new RDBMSQueryAction().execute(new QueryInput(tableName).withTransaction(new RDBMSTransaction(connection))
         .withFilter(new QQueryFilter(new QFilterCriteria("id", operator, subQuery))));
      return (strategy.sql.substring(strategy.sql.indexOf(" WHERE ") + " WHERE ".length()));
   }



   /*******************************************************************************
    ** Capture a query instead of running it.
    *******************************************************************************/
   public static class RecordingStrategy extends BaseRDBMSActionStrategy
   {
      private String sql;



      /***************************************************************************
       ** Capture a query without invoking a result set.
       ***************************************************************************/
      @Override
      public void executeStatement(PreparedStatement statement, CharSequence sql, ResultSetProcessor processor, Object... params)
      {
         this.sql = sql.toString();
      }
   }
}
