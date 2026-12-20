/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.module.mongodb.actions;


import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import com.kingsrook.qqq.backend.core.actions.tables.AggregateAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.ActionTimeoutHelper;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateResult;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByAggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByGroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.module.mongodb.BaseTest;
import com.kingsrook.qqq.backend.module.mongodb.TestUtils;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Tests of the typed result contract of the MongoDB Query and Aggregate actions
 ** (BSON values, civil date/time values, AVG types), and of Aggregate's limit,
 ** ordering and timeout-cleanup behavior.
 *******************************************************************************/
class MongoDBAggregateQueryContractTest extends BaseTest
{
   private static final Instant BIRTH_DATE_STORED_AS = Instant.parse("2024-03-15T00:00:00Z");
   private static final Instant TIME_STORED_AS       = Instant.parse("1970-01-01T10:30:15Z");

   private TimeZone originalDefault;



   /*******************************************************************************
    ** Use a zone far from UTC, so host-dependent conversions would show up.
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      clearDatabase();
      originalDefault = TimeZone.getDefault();
      TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      TimeZone.setDefault(originalDefault);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void insertDocuments(Document... documents)
   {
      try(MongoClient client = getMongoClient())
      {
         MongoCollection<Document> collection = client.getDatabase(TestUtils.MONGO_DATABASE).getCollection(TestUtils.TABLE_NAME_PERSON);
         collection.insertMany(List.of(documents));
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private Document person(String firstName, String lastName, int daysWorked, String salary)
   {
      return new Document("firstName", firstName)
         .append("lastName", lastName)
         .append("seqNo", daysWorked)
         .append("daysWorked", daysWorked)
         .append("annualSalary", Decimal128.parse(salary))
         .append("birthDate", Date.from(BIRTH_DATE_STORED_AS))
         .append("homeTown", Date.from(TIME_STORED_AS))
         .append("email", new Binary(new byte[] { 1, 2, 3 }));
   }



   /*******************************************************************************
    ** Query must not expose Decimal128/Binary, and must give DATE fields as
    ** LocalDates in UTC, independent of the host's zone.
    *******************************************************************************/
   @Test
   void testQueryTypedValues() throws QException
   {
      Document document = person("Ada", "Lovelace", 3, "1234.50")
         .append("extraDecimal", Decimal128.parse("9.75"))
         .append("extraBlob", new Binary(new byte[] { 7 }))
         .append("extraDate", Date.from(BIRTH_DATE_STORED_AS));
      insertDocuments(document);

      QueryInput queryInput = new QueryInput();
      queryInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      List<QRecord> records = new QueryAction().execute(queryInput).getRecords();
      assertEquals(1, records.size());
      QRecord record = records.get(0);

      assertEquals(new BigDecimal("1234.50"), record.getValue("annualSalary"));
      assertEquals(LocalDate.of(2024, 3, 15), record.getValue("birthDate"));

      /////////////////////////////////////////////////////////////////////////////
      // undeclared (unstructured) values aren't wrapped in BSON classes either //
      /////////////////////////////////////////////////////////////////////////////
      assertEquals(new BigDecimal("9.75"), record.getValue("extraDecimal"));
      assertArrayEquals(new byte[] { 7 }, (byte[]) record.getValue("extraBlob"));
      assertEquals(BIRTH_DATE_STORED_AS, record.getValue("extraDate"));
   }



   /*******************************************************************************
    ** Round trip: a LocalDate stored through QQQ comes back as the same LocalDate.
    *******************************************************************************/
   @Test
   void testQueryDateRoundTrip() throws QException
   {
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON)
         .withRecord(new QRecord().withValue("firstName", "Round").withValue("birthDate", LocalDate.of(2000, 1, 31))));

      QueryInput queryInput = new QueryInput();
      queryInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      QRecord record = new QueryAction().execute(queryInput).getRecords().get(0);
      assertEquals(LocalDate.of(2000, 1, 31), record.getValue("birthDate"));
   }



   /*******************************************************************************
    ** Aggregate group-by and aggregate values: Decimal128, Binary, DATE and TIME.
    *******************************************************************************/
   @Test
   void testAggregateTypedValues() throws QException
   {
      insertDocuments(person("A", "Same", 1, "10.10"), person("B", "Same", 3, "20.20").append("seqNo", 2));

      GroupBy   dateGroup = new GroupBy(QFieldType.DATE, "birthDate");
      GroupBy   timeGroup = new GroupBy(QFieldType.TIME, "homeTown");
      GroupBy   blobGroup = new GroupBy(QFieldType.BLOB, "email");
      Aggregate sum       = new Aggregate("annualSalary", AggregateOperator.SUM);
      Aggregate minDate   = new Aggregate("birthDate", AggregateOperator.MIN);
      Aggregate avg       = new Aggregate("seqNo", AggregateOperator.AVG);
      Aggregate avgInt    = new Aggregate("daysWorked", AggregateOperator.AVG).withFieldType(QFieldType.INTEGER);
      Aggregate countDate = new Aggregate("birthDate", AggregateOperator.COUNT);

      AggregateInput aggregateInput = new AggregateInput();
      aggregateInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      aggregateInput.withGroupBy(dateGroup).withGroupBy(timeGroup).withGroupBy(blobGroup);
      aggregateInput.withAggregate(sum).withAggregate(minDate).withAggregate(avg).withAggregate(avgInt).withAggregate(countDate);

      AggregateOutput output = new AggregateAction().execute(aggregateInput);
      assertEquals(1, output.getResults().size());
      AggregateResult result = output.getResults().get(0);

      assertEquals(LocalDate.of(2024, 3, 15), result.getGroupByValue(dateGroup));
      assertEquals(LocalTime.of(10, 30, 15), result.getGroupByValue(timeGroup));
      assertArrayEquals(new byte[] { 1, 2, 3 }, (byte[]) result.getGroupByValue(blobGroup));

      assertEquals(0, new BigDecimal("30.30").compareTo((BigDecimal) result.getAggregateValue(sum)));
      assertEquals(LocalDate.of(2024, 3, 15), result.getAggregateValue(minDate));
      assertEquals(2, result.getAggregateValue(countDate));

      ///////////////////////////////////////////////////////////////////////////////
      // AVG of an INTEGER field defaults to a (fractional) decimal; but an        //
      // explicit type on the aggregate is honored, and is not forced to decimal.  //
      ///////////////////////////////////////////////////////////////////////////////
      assertEquals(0, new BigDecimal("1.5").compareTo((BigDecimal) result.getAggregateValue(avg)));
      assertEquals(2, result.getAggregateValue(avgInt));
   }



   /*******************************************************************************
    ** The limit on an aggregate input limits the grouped results.
    *******************************************************************************/
   @Test
   void testAggregateLimit() throws QException
   {
      insertDocuments(person("A", "Aa", 1, "1"), person("B", "Bb", 2, "1"), person("C", "Cc", 3, "1"), person("D", "Dd", 4, "1"));

      GroupBy lastName = new GroupBy(QFieldType.STRING, "lastName");

      assertEquals(List.of("Aa", "Bb"), lastNames(runGroupedByLastName(lastName, 2, new QFilterOrderByGroupBy(lastName))));
      assertEquals(List.of("Dd", "Cc", "Bb"), lastNames(runGroupedByLastName(lastName, 3, new QFilterOrderByGroupBy(lastName).withIsAscending(false))));
      assertEquals(4, runGroupedByLastName(lastName, null, null).size());
      assertEquals(4, runGroupedByLastName(lastName, 10, null).size());
      assertEquals(0, runGroupedByLastName(lastName, 0, null).size());
      assertThrows(QException.class, () -> runGroupedByLastName(lastName, -1, null));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private List<AggregateResult> runGroupedByLastName(GroupBy groupBy, Integer limit, QFilterOrderBy orderBy) throws QException
   {
      AggregateInput aggregateInput = new AggregateInput();
      aggregateInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      aggregateInput.withGroupBy(groupBy);
      aggregateInput.withAggregate(new Aggregate("daysWorked", AggregateOperator.SUM));
      aggregateInput.withLimit(limit);
      if(orderBy != null)
      {
         aggregateInput.setFilter(new QQueryFilter().withOrderBy(orderBy));
      }
      return (new AggregateAction().execute(aggregateInput).getResults());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private List<String> lastNames(List<AggregateResult> results)
   {
      List<String> rs = new ArrayList<>();
      results.forEach(result -> rs.add((String) result.getGroupByValues().values().iterator().next()));
      return (rs);
   }



   /*******************************************************************************
    ** Ordering by a plain field that is a group-by must use the group key;
    ** ordering by an aggregate that isn't selected must still compute it; and
    ** ordering by a group-by that isn't selected is an error.
    *******************************************************************************/
   @Test
   void testAggregateOrdering() throws QException
   {
      insertDocuments(person("A", "Aa", 1, "30"), person("B", "Bb", 2, "10"), person("C", "Cc", 3, "20"));

      GroupBy lastName = new GroupBy(QFieldType.STRING, "lastName");

      /////////////////////////////////
      // plain order-by on the group //
      /////////////////////////////////
      assertEquals(List.of("Cc", "Bb", "Aa"), lastNames(runGroupedByLastName(lastName, null, new QFilterOrderBy("lastName", false))));
      assertEquals(List.of("Aa", "Bb", "Cc"), lastNames(runGroupedByLastName(lastName, null, new QFilterOrderBy("lastName", true))));

      ///////////////////////////////////////////////////////////////////////////////////////////
      // order by an aggregate that is not selected (the selected aggregate is SUM daysWorked) //
      ///////////////////////////////////////////////////////////////////////////////////////////
      QFilterOrderBy bySalary = new QFilterOrderByAggregate(new Aggregate("annualSalary", AggregateOperator.MAX)).withIsAscending(true);
      assertEquals(List.of("Bb", "Cc", "Aa"), lastNames(runGroupedByLastName(lastName, null, bySalary)));
      assertEquals(List.of("Bb", "Cc"), lastNames(runGroupedByLastName(lastName, 2, bySalary)));

      /////////////////////////////////////////////////
      // ordering by group-bys that were not selected //
      /////////////////////////////////////////////////
      assertThrows(QException.class, () -> runGroupedByLastName(lastName, null, new QFilterOrderBy("firstName", true)));
      assertThrows(QException.class, () -> runGroupedByLastName(lastName, null, new QFilterOrderByGroupBy(new GroupBy(QFieldType.STRING, "firstName"))));
   }



   /*******************************************************************************
    ** The timeout task must be cancelled when the aggregate returns no results,
    ** or fails - not only once a first result is seen.
    *******************************************************************************/
   @Test
   void testTimeoutTaskIsCancelledWithoutResultsOrOnFailure() throws Exception
   {
      long before = countPendingTimeoutTasks();

      ///////////////////////////////////////////////////////////
      // empty collection - no results, so the loop never runs //
      ///////////////////////////////////////////////////////////
      AggregateInput emptyInput = new AggregateInput();
      emptyInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      emptyInput.withGroupBy(new GroupBy(QFieldType.STRING, "lastName"));
      emptyInput.withAggregate(new Aggregate("daysWorked", AggregateOperator.SUM));
      emptyInput.setTimeoutSeconds(600);
      assertEquals(0, new AggregateAction().execute(emptyInput).getResults().size());
      assertEquals(before, countPendingTimeoutTasks());

      /////////////////////////////////////////////////////////
      // failure after the timeout was started (bad order-by) //
      /////////////////////////////////////////////////////////
      AggregateInput failingInput = new AggregateInput();
      failingInput.setTableName(TestUtils.TABLE_NAME_PERSON);
      failingInput.withGroupBy(new GroupBy(QFieldType.STRING, "lastName"));
      failingInput.withAggregate(new Aggregate("daysWorked", AggregateOperator.SUM));
      failingInput.setFilter(new QQueryFilter().withOrderBy(new QFilterOrderBy("firstName", true)));
      failingInput.setTimeoutSeconds(600);
      assertThrows(QException.class, () -> new AggregateAction().execute(failingInput));
      assertEquals(before, countPendingTimeoutTasks());
   }



   /*******************************************************************************
    ** Count scheduled timeout tasks that have not been cancelled.
    *******************************************************************************/
   private long countPendingTimeoutTasks() throws Exception
   {
      Field field = ActionTimeoutHelper.class.getDeclaredField("scheduledExecutorService");
      field.setAccessible(true);
      ScheduledThreadPoolExecutor executor = (ScheduledThreadPoolExecutor) field.get(null);
      return (executor.getQueue().stream().filter(runnable -> runnable instanceof Future<?> future && !future.isCancelled()).count());
   }

}
