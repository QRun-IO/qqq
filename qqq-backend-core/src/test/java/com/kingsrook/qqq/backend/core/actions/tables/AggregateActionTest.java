/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.tables;


import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.ExamplePersonalizer;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateResult;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByGroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for com.kingsrook.qqq.backend.core.actions.tables.AggregateAction
 *******************************************************************************/
class AggregateActionTest extends BaseTest
{

   /*******************************************************************************
    ** At the core level, there isn't much that can be asserted, as it uses the
    ** mock implementation - just confirming that all of the "wiring" works.
    **
    *******************************************************************************/
   @Test
   void test() throws QException
   {
      AggregateInput request = new AggregateInput();
      request.setTableName("person");
      assertThrows(IllegalStateException.class, () -> new AggregateAction().execute(request));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testInvalidFieldNames() throws QException
   {
      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_SHAPE)
         .withFilter(new QQueryFilter(new QFilterCriteria("notAField", QCriteriaOperator.IS_NOT_BLANK)))))
         .hasMessageContaining("1 unrecognized field name: notAField");

      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_SHAPE)
         .withFilter(new QQueryFilter().withSubFilter(new QQueryFilter(new QFilterCriteria("notAField", QCriteriaOperator.IS_NOT_BLANK))))))
         .hasMessageContaining("1 unrecognized field name: notAField");

      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_SHAPE)
         .withFilter(new QQueryFilter().withOrderBy(new QFilterOrderBy("notAField")))))
         .hasMessageContaining("Query Filter contained 1 unrecognized field name: notAField");

      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_SHAPE)
         .withAggregate(new Aggregate("noWay", AggregateOperator.MAX))))
         .hasMessageContaining("AggregateInput contained 1 unrecognized field name: noWay");

      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_SHAPE)
         .withGroupBy(new GroupBy(QFieldType.INTEGER, "nope"))))
         .hasMessageContaining("AggregateInput contained 1 unrecognized field name: nope");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testJoins() throws QException
   {
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // first 2 cases - supply a filter that allows us, through the JoinContext, to figure out that the Order table is joined in. //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withFilter(new QQueryFilter(new QFilterCriteria(TestUtils.TABLE_NAME_ORDER + ".storeId", QCriteriaOperator.IS_NOT_BLANK)))
         .withAggregate(new Aggregate(TestUtils.TABLE_NAME_ORDER + ".orderNo", AggregateOperator.COUNT_DISTINCT)));

      new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withFilter(new QQueryFilter(new QFilterCriteria(TestUtils.TABLE_NAME_ORDER + ".storeId", QCriteriaOperator.IS_NOT_BLANK)))
         .withGroupBy(new GroupBy(QFieldType.INTEGER, TestUtils.TABLE_NAME_ORDER + ".storeId")));

      ///////////////////////////////////////////////////////////
      // next 2 cases - explicitly state order table as a join //
      ///////////////////////////////////////////////////////////
      new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withQueryJoin(new QueryJoin(TestUtils.TABLE_NAME_ORDER))
         .withAggregate(new Aggregate(TestUtils.TABLE_NAME_ORDER + ".orderNo", AggregateOperator.COUNT_DISTINCT)));

      new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withQueryJoin(new QueryJoin(TestUtils.TABLE_NAME_ORDER))
         .withGroupBy(new GroupBy(QFieldType.INTEGER, TestUtils.TABLE_NAME_ORDER + ".storeId")));

      ////////////////////////////////////////////////////////////////
      // now 2 fail cases, where join table can't be known, so fail //
      ////////////////////////////////////////////////////////////////
      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withAggregate(new Aggregate(TestUtils.TABLE_NAME_ORDER + ".orderNo", AggregateOperator.COUNT_DISTINCT))))
         .hasMessageContaining("AggregateInput contained 1 unrecognized field name: order.orderNo");

      assertThatThrownBy(() -> new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_LINE_ITEM)
         .withGroupBy(new GroupBy(QFieldType.INTEGER, TestUtils.TABLE_NAME_ORDER + ".storeId"))))
         .hasMessageContaining("AggregateInput contained 1 unrecognized field name: order.storeId");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTablePersonalization() throws QException
   {
      QContext.getQSession().getUser().setIdReference("jdoe");
      ExamplePersonalizer.registerInQInstance();
      ExamplePersonalizer.addCustomizableTable(TestUtils.TABLE_NAME_PERSON_MEMORY);
      ExamplePersonalizer.addFieldToRemoveForUserId(TestUtils.TABLE_NAME_PERSON_MEMORY, "noOfShoes", QContext.getQSession().getUser().getIdReference());

      ///////////////////////////////////////////////////////////////////////////
      // make sure not allowed to filter by a field we don't have in the table //
      ///////////////////////////////////////////////////////////////////////////
      AggregateInput aggregateInput = new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withFilter(new QQueryFilter(new QFilterCriteria("noOfShoes", QCriteriaOperator.EQUALS, 2)))
         .withInputSource(QInputSource.USER);
      assertThatThrownBy(() -> new AggregateAction().execute(aggregateInput))
         .hasMessageContaining("Query Filter contained 1 unrecognized field name: noOfShoes");
   }



   /*******************************************************************************
    ** Memory aggregates follow SQL semantics (#518): a filter's skip/limit do not
    ** window the source rows, AggregateInput.limit windows the grouped output, an
    ** aggregate without group-bys yields one row even over no records, and SUM over
    ** only nulls is null.
    *******************************************************************************/
   @Test
   void testMemoryAggregateWindowsAndEmptyScalarResults() throws QException
   {
      insertPeopleForAggregates();

      Aggregate countIds = new Aggregate("id", AggregateOperator.COUNT);
      Aggregate sumPrice = new Aggregate("price", AggregateOperator.SUM);

      ////////////////////////////////////////////////////////////////////
      // filter skip/limit must not reduce the rows that get aggregated //
      ////////////////////////////////////////////////////////////////////
      AggregateOutput output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withFilter(new QQueryFilter().withSkip(1).withLimit(1))
         .withAggregate(countIds));
      assertEquals(1, output.getResults().size());
      assertEquals(4, output.getResults().get(0).getAggregateValue(countIds));

      ////////////////////////////////////////////////////////////////////
      // AggregateInput.limit applies to the grouped (and sorted) output //
      ////////////////////////////////////////////////////////////////////
      GroupBy groupByFirstName = new GroupBy(QFieldType.STRING, "firstName");
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withGroupBy(groupByFirstName)
         .withAggregate(countIds)
         .withFilter(new QQueryFilter().withOrderBy(new QFilterOrderByGroupBy(groupByFirstName)))
         .withLimit(2));
      assertEquals(2, output.getResults().size());
      assertEquals("Ann", output.getResults().get(0).getGroupByValue(groupByFirstName));
      assertEquals("Bob", output.getResults().get(1).getGroupByValue(groupByFirstName));

      ////////////////////////////////////
      // all-null SUM is null, not zero //
      ////////////////////////////////////
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY).withAggregate(sumPrice));
      assertNull(output.getResults().get(0).getAggregateValue(sumPrice));

      /////////////////////////////////////////////////////////////////////
      // no matching records, no group-bys:  one row, COUNT 0, SUM null //
      /////////////////////////////////////////////////////////////////////
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withFilter(new QQueryFilter(new QFilterCriteria("firstName", QCriteriaOperator.EQUALS, "Nobody")))
         .withAggregate(countIds)
         .withAggregate(sumPrice));
      assertEquals(1, output.getResults().size());
      assertEquals(0, output.getResults().get(0).getAggregateValue(countIds));
      assertNull(output.getResults().get(0).getAggregateValue(sumPrice));

      //////////////////////////////////////////////////////////////
      // with group-bys, no matching records still means no rows //
      //////////////////////////////////////////////////////////////
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withFilter(new QQueryFilter(new QFilterCriteria("firstName", QCriteriaOperator.EQUALS, "Nobody")))
         .withGroupBy(groupByFirstName)
         .withAggregate(countIds));
      assertEquals(0, output.getResults().size());
   }



   /*******************************************************************************
    ** Memory aggregates compare decimals as SQL does (#519):  equal values with
    ** different scales are one group / one distinct value, and AVG of decimals is
    ** exact decimal arithmetic rather than a double approximation.
    *******************************************************************************/
   @Test
   void testMemoryAggregateDecimalEqualityAndAvgPrecision() throws QException
   {
      insertPeopleForAggregates();

      GroupBy         groupByCost = new GroupBy(QFieldType.DECIMAL, "cost");
      Aggregate       countIds    = new Aggregate("id", AggregateOperator.COUNT);
      AggregateOutput output      = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withGroupBy(groupByCost)
         .withAggregate(countIds));
      assertEquals(2, output.getResults().size());
      AggregateResult ones = output.getResults().stream().filter(r -> ((BigDecimal) r.getGroupByValue(groupByCost)).compareTo(BigDecimal.ONE) == 0).findFirst().orElseThrow();
      assertEquals(3, ones.getAggregateValue(countIds));

      Aggregate distinctCost = new Aggregate("cost", AggregateOperator.COUNT_DISTINCT);
      Aggregate avgCost      = new Aggregate("cost", AggregateOperator.AVG);
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withAggregate(distinctCost)
         .withAggregate(avgCost));
      assertEquals(2, output.getResults().get(0).getAggregateValue(distinctCost));
      assertEquals(0, new BigDecimal("1.25").compareTo((BigDecimal) output.getResults().get(0).getAggregateValue(avgCost)));

      ///////////////////////////////////////////////////////////////////////
      // a repeating average is decimal-exact to 34 digits, not a double  //
      ///////////////////////////////////////////////////////////////////////
      output = new AggregateAction().execute(new AggregateInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withFilter(new QQueryFilter(new QFilterCriteria("firstName", QCriteriaOperator.IN, "Ann", "Bob", "Dee")))
         .withAggregate(avgCost));
      assertEquals(new BigDecimal(4).divide(new BigDecimal(3), MathContext.DECIMAL128), output.getResults().get(0).getAggregateValue(avgCost));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void insertPeopleForAggregates() throws QException
   {
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON_MEMORY).withRecords(List.of(
         new QRecord().withValue("firstName", "Ann").withValue("cost", new BigDecimal("1.0")),
         new QRecord().withValue("firstName", "Bob").withValue("cost", new BigDecimal("1.00")),
         new QRecord().withValue("firstName", "Cat").withValue("cost", new BigDecimal("1")),
         new QRecord().withValue("firstName", "Dee").withValue("cost", new BigDecimal("2")))));
   }

}