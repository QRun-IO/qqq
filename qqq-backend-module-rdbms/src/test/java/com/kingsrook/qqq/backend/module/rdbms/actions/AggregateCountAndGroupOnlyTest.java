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


import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.AggregateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateResult;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByAggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.JoinsContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;


/*******************************************************************************
 ** RDBMS aggregate result typing for COUNT operands (#515), group-only inputs
 ** without an aggregate list, and SQL for ordering by an aggregate (#517).
 *******************************************************************************/
class AggregateCountAndGroupOnlyTest extends RDBMSActionTest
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
    ** COUNT and COUNT_DISTINCT are whole numbers whatever their operand type;
    ** an explicit fieldType still wins.
    *******************************************************************************/
   @Test
   void testCountResultsAreIntegersForEveryOperandType() throws Exception
   {
      Aggregate countString    = new Aggregate("firstName", AggregateOperator.COUNT);
      Aggregate countBoolean   = new Aggregate("isEmployed", AggregateOperator.COUNT);
      Aggregate countDecimal   = new Aggregate("annualSalary", AggregateOperator.COUNT);
      Aggregate distinctString = new Aggregate("homeTown", AggregateOperator.COUNT_DISTINCT);
      Aggregate countAsDecimal = new Aggregate("firstName", AggregateOperator.COUNT).withFieldType(QFieldType.DECIMAL);

      AggregateOutput output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON)
         .withAggregate(countString)
         .withAggregate(countBoolean)
         .withAggregate(countDecimal)
         .withAggregate(distinctString)
         .withAggregate(countAsDecimal));

      AggregateResult result = output.getResults().get(0);
      assertIntegerValue(5, result.getAggregateValue(countString));
      assertIntegerValue(5, result.getAggregateValue(countBoolean));
      assertIntegerValue(4, result.getAggregateValue(countDecimal));
      assertIntegerValue(3, result.getAggregateValue(distinctString));

      Serializable explicit = result.getAggregateValue(countAsDecimal);
      assertInstanceOf(BigDecimal.class, explicit);
      assertEquals(0, new BigDecimal("5").compareTo((BigDecimal) explicit));
   }



   /*******************************************************************************
    ** a group-only aggregate (no aggregate list at all) returns its groups
    *******************************************************************************/
   @Test
   void testGroupOnlyWithoutAggregateList() throws Exception
   {
      GroupBy homeTown = new GroupBy(QFieldType.STRING, "homeTown");

      for(List<Aggregate> aggregates : Arrays.asList(null, new ArrayList<Aggregate>()))
      {
         AggregateInput input = new AggregateInput(TestUtils.TABLE_NAME_PERSON).withGroupBy(homeTown);
         input.setAggregates(aggregates);

         List<Serializable> towns = new ArrayList<>();
         for(AggregateResult result : new AggregateAction().execute(input).getResults())
         {
            towns.add(result.getGroupByValue(homeTown));
            assertThat(result.getAggregateValues()).isNullOrEmpty();
         }
         assertThat(towns).containsExactlyInAnyOrder("Chester", "Decatur", "Texas", null);
      }
   }



   /*******************************************************************************
    ** ordering by an aggregate outside the aggregate action writes SQL for the
    ** operator (not its enum name) over a table-qualified column, found through
    ** the joins context (so a joined table's field can be named, too).
    *******************************************************************************/
   @Test
   void testOrderByAggregateClauseIsQualifiedSql() throws Exception
   {
      RDBMSQueryAction action = new RDBMSQueryAction();
      action.setBackendMetaData(TestUtils.defineBackend());

      JoinsContext joinsContext = new JoinsContext(QContext.getQInstance(), TestUtils.TABLE_NAME_PERSON,
         List.of(new QueryJoin(TestUtils.TABLE_NAME_PERSONAL_ID_CARD)), new QQueryFilter());

      String distinctClause = action.makeOrderByClause(QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON),
         List.of(new QFilterOrderByAggregate(new Aggregate("id", AggregateOperator.COUNT_DISTINCT))), joinsContext, new ArrayList<>());
      assertThat(distinctClause).startsWith("COUNT(DISTINCT ").doesNotContain("COUNT_DISTINCT").contains(TestUtils.TABLE_NAME_PERSON).endsWith(") ASC");

      String joinedClause = action.makeOrderByClause(QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON),
         List.of(new QFilterOrderByAggregate(new Aggregate(TestUtils.TABLE_NAME_PERSONAL_ID_CARD + ".id", AggregateOperator.COUNT), false)), joinsContext, new ArrayList<>());
      assertThat(joinedClause).startsWith("COUNT(").contains(TestUtils.TABLE_NAME_PERSONAL_ID_CARD).endsWith(") DESC");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void assertIntegerValue(int expected, Serializable value)
   {
      assertInstanceOf(Integer.class, value);
      assertEquals(expected, value);
   }
}
