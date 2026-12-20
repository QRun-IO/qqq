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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.AggregateAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Query and Aggregate close the statements they prepare, also on a caller-
 ** owned (transaction) connection, and also when execution fails - while the
 ** caller's connection itself stays open (#516).
 *******************************************************************************/
class StatementsOnCallerConnectionTest extends RDBMSActionTest
{
   private final List<PreparedStatement> preparedStatements = new ArrayList<>();

   private boolean failExecution = false;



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
   void testQueryAndAggregateCloseStatementsOnSuccess() throws Exception
   {
      try(RDBMSTransaction transaction = new RDBMSTransaction(recordingConnection()))
      {
         assertThat(new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_PERSON).withTransaction(transaction)).getRecords()).isNotEmpty();
         assertThat(new AggregateAction().execute(aggregateInput().withTransaction(transaction)).getResults()).hasSize(1);

         assertThat(preparedStatements).hasSizeGreaterThanOrEqualTo(2);
         for(PreparedStatement statement : preparedStatements)
         {
            assertTrue(statement.isClosed());
         }
         assertFalse(transaction.getConnection().isClosed());
         transaction.rollback();
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testQueryAndAggregateCloseStatementsOnFailure() throws Exception
   {
      try(RDBMSTransaction transaction = new RDBMSTransaction(recordingConnection()))
      {
         failExecution = true;
         assertThrows(Exception.class, () -> new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_PERSON).withTransaction(transaction)));
         assertThrows(Exception.class, () -> new AggregateAction().execute(aggregateInput().withTransaction(transaction)));

         assertThat(preparedStatements).hasSizeGreaterThanOrEqualTo(2);
         for(PreparedStatement statement : preparedStatements)
         {
            assertTrue(statement.isClosed());
         }
         assertFalse(transaction.getConnection().isClosed());

         ////////////////////////////////////////////////////////
         // the caller's connection is still usable afterwards //
         ////////////////////////////////////////////////////////
         failExecution = false;
         assertThat(new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_PERSON).withTransaction(transaction)).getRecords()).isNotEmpty();
         transaction.rollback();
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private AggregateInput aggregateInput()
   {
      return new AggregateInput(TestUtils.TABLE_NAME_PERSON).withAggregate(new Aggregate("id", AggregateOperator.COUNT));
   }



   /*******************************************************************************
    ** a real connection whose prepared statements are recorded (the real ones,
    ** to check isClosed), and whose execution fails while failExecution is set.
    *******************************************************************************/
   private Connection recordingConnection() throws Exception
   {
      Connection connection = ConnectionManager.getConnection(TestUtils.defineBackend());
      InvocationHandler connectionHandler = (proxy, method, args) ->
      {
         Object result = invoke(connection, method, args);
         if(result instanceof PreparedStatement realStatement)
         {
            preparedStatements.add(realStatement);
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { PreparedStatement.class }, (statementProxy, statementMethod, statementArgs) ->
            {
               if(failExecution && statementMethod.getName().startsWith("execute"))
               {
                  throw (new SQLException("simulated execution failure"));
               }
               return invoke(realStatement, statementMethod, statementArgs);
            });
         }
         return result;
      };
      return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Connection.class }, connectionHandler);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Object invoke(Object target, Method method, Object[] args) throws Throwable
   {
      try
      {
         return method.invoke(target, args);
      }
      catch(InvocationTargetException e)
      {
         throw (e.getCause());
      }
   }
}
