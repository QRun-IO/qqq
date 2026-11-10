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


import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import com.kingsrook.qqq.backend.core.actions.processes.QProcessCallback;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.reporting.DistinctFilteringRecordPipe;
import com.kingsrook.qqq.backend.core.actions.reporting.RecordPipe;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.query.VirtualFieldValueProviderInterface;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.AbstractTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.ExtractViaQueryStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.NoopLoadStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** DISTINCT queries over tables with post-query virtual-field value providers,
 ** against a real database, where a join really does multiply rows: the test data
 ** has 8 orders and 11 order lines (order 1 has 3 lines, order 4 has 2).
 *******************************************************************************/
class RDBMSDistinctVirtualFieldProviderTest extends RDBMSActionTest
{
   private static final int ORDER_COUNT      = 8;
   private static final int ORDER_LINE_COUNT = 11;

   private static int                calls;
   private static final List<String> transformedOrders = new ArrayList<>();



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      super.primeTestDatabase();
      calls = 0;
      transformedOrders.clear();
      QContext.setQSession(new QSession().withSecurityKeyValue(TestUtils.SECURITY_KEY_STORE_ALL_ACCESS, true));
   }



   /*******************************************************************************
    ** Give both the order table and its (one-to-many) order line table a provider.
    *******************************************************************************/
   private static void addProviders()
   {
      for(String tableName : List.of(TestUtils.TABLE_NAME_ORDER, TestUtils.TABLE_NAME_ORDER_LINE))
      {
         QContext.getQInstance().getTable(tableName).withVirtualField(new QVirtualFieldMetaData("provided", QFieldType.STRING)
            .withIsQuerySelectable(true).withValueProvider(new QCodeReference(IdentityProvider.class)));
      }
   }



   /*******************************************************************************
    ** A filter on a joined table's field multiplies the main table's rows unless
    ** the backend applies DISTINCT - which must stay on (not be refused, and not be
    ** dropped) when the selection carries the main table's primary key.
    *******************************************************************************/
   @Test
   void testDistinctWithFilterOnJoinedFieldYieldsOneRowPerMainRecord() throws QException
   {
      addProviders();
      assertEquals(ORDER_LINE_COUNT, new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_ORDER).withFilter(joinedFieldFilter())).getRecords().size(),
         "without DISTINCT the join multiplies the orders");

      for(Set<String> fieldNames : Arrays.asList(null, Set.of("id", "provided")))
      {
         QueryInput input = new QueryInput(TestUtils.TABLE_NAME_ORDER).withFilter(joinedFieldFilter()).withFieldNamesToInclude(fieldNames).withSelectDistinct(true);
         assertOneRowPerOrderWithProvidedValue(new QueryAction().execute(input).getRecords());
         assertTrue(input.getSelectDistinct());
      }
   }



   /*******************************************************************************
    ** The streamed extract step always asks for DISTINCT.  With a record list
    ** filtered by a joined table's field, each order arrives once, with its
    ** provider value - and it is the backend's DISTINCT that made them distinct
    ** (the step uses a plain pipe here).
    *******************************************************************************/
   @Test
   void testStreamedExtractFilteredByJoinedField() throws QException
   {
      addProviders();
      ExtractViaQueryStep step = new ExtractViaQueryStep();
      List<QRecord> records = runExtract(step, joinedFieldFilter());
      assertEquals(RecordPipe.class, step.getRecordPipe().getClass());
      assertOneRowPerOrderWithProvidedValue(records);
   }



   /*******************************************************************************
    ** With a record list ordered by a joined table's field, the step selects the
    ** joined table (so its provider is filled too) and its pipe keeps one row per
    ** main record.
    *******************************************************************************/
   @Test
   void testStreamedExtractOrderedByJoinedField() throws QException
   {
      addProviders();
      for(QQueryFilter filter : List.of(new QQueryFilter().withOrderBy(new QFilterOrderBy("orderLine.sku")),
         joinedFieldFilter().withOrderBy(new QFilterOrderBy("orderLine.sku", false))))
      {
         ExtractViaQueryStep step = new ExtractViaQueryStep();
         List<QRecord> records = runExtract(step, filter);
         assertEquals(DistinctFilteringRecordPipe.class, step.getRecordPipe().getClass());
         assertOneRowPerOrderWithProvidedValue(records);
         for(QRecord record : records)
         {
            assertNotNull(record.getValue("orderLine.id"));
            assertEquals("orderLine-" + record.getValue("orderLine.id"), record.getValueString("orderLine.provided"));
         }
      }
   }



   /*******************************************************************************
    ** A whole streamed process started from a record list filtered or ordered by a
    ** joined table's field gives its transform step each order once, with its
    ** provider value, in each of the preview, validate and execute steps.
    *******************************************************************************/
   @Test
   void testStreamedProcessOverJoinedRecordList() throws QException
   {
      addProviders();
      QProcessMetaData process = defineRecordingProcess();
      List<String> expected = IntStream.rangeClosed(1, ORDER_COUNT).mapToObj(id -> id + ":order-" + id).toList();
      for(QQueryFilter filter : List.of(joinedFieldFilter(), new QQueryFilter().withOrderBy(new QFilterOrderBy("orderLine.sku")),
         joinedFieldFilter().withOrderBy(new QFilterOrderBy("orderLine.sku", false))))
      {
         runProcessAssertingEachStepTransforms(process, filter, expected);
      }
   }



   /*******************************************************************************
    ** The same holds for a table without providers: the validate and execute steps
    ** use the extract step's own pipe, as the preview step does, so a record list
    ** ordered by a field of a one-to-many joined table is not transformed once per
    ** joined row.
    *******************************************************************************/
   @Test
   void testStreamedProcessOrderedByJoinedFieldWithoutProviders() throws QException
   {
      QProcessMetaData process = defineRecordingProcess();
      List<String> expected = IntStream.rangeClosed(1, ORDER_COUNT).mapToObj(id -> id + ":null").toList();
      runProcessAssertingEachStepTransforms(process, new QQueryFilter().withOrderBy(new QFilterOrderBy("orderLine.sku")), expected);
   }



   /*******************************************************************************
    ** An order-to-order process whose transform step records what it is given.
    *******************************************************************************/
   private static QProcessMetaData defineRecordingProcess()
   {
      QProcessMetaData process = StreamedETLWithFrontendProcess.defineProcessMetaData(TestUtils.TABLE_NAME_ORDER, TestUtils.TABLE_NAME_ORDER,
         ExtractViaQueryStep.class, RecordingTransformStep.class, NoopLoadStep.class);
      process.setName("recordingProcess");
      process.setTableName(TestUtils.TABLE_NAME_ORDER);
      QContext.getQInstance().addProcess(process);
      return (process);
   }



   /*******************************************************************************
    ** Run the process a screen at a time: preview, then full validation, then
    ** execute - checking what the transform step was given in each.
    *******************************************************************************/
   private static void runProcessAssertingEachStepTransforms(QProcessMetaData process, QQueryFilter filter, List<String> expected) throws QException
   {
      RunProcessInput input = new RunProcessInput();
      input.setProcessName(process.getName());
      input.setFrontendStepBehavior(RunProcessInput.FrontendStepBehavior.BREAK);
      input.setCallback(new QProcessCallback()
      {
         /***************************************************************************
          ** The record list's filter.
          ***************************************************************************/
         @Override
         public QQueryFilter getQueryFilter()
         {
            return (filter);
         }
      });

      for(String step : List.of("preview", "validate", "execute"))
      {
         transformedOrders.clear();
         RunProcessOutput output = new RunProcessAction().execute(input);
         assertTrue(output.getException().isEmpty(), () -> step + ": " + output.getException().orElse(null));
         assertEquals(expected, transformedOrders.stream().sorted().toList(), step);
         assertEquals("execute".equals(step) ? "result" : "review", output.getProcessState().getNextStepName().orElse(null), step);

         input = new RunProcessInput();
         input.setProcessName(process.getName());
         input.setFrontendStepBehavior(RunProcessInput.FrontendStepBehavior.BREAK);
         input.setProcessUUID(output.getProcessUUID());
         input.setStartAfterStep(output.getProcessState().getNextStepName().orElse(null));
         input.setValues(new HashMap<>(Map.of(StreamedETLWithFrontendProcess.FIELD_DO_FULL_VALIDATION, true)));
      }
   }



   /*******************************************************************************
    ** A selected join with the joined provider's own primary key in the selection:
    ** DISTINCT is applied over the stored columns, giving one row per order and
    ** order line pair, and both tables' providers fill those rows.
    *******************************************************************************/
   @Test
   void testDistinctWithSelectedJoinAndJoinedProvider() throws QException
   {
      addProviders();
      Set<String> selection = Set.of("id", "provided", "orderLine.id", "orderLine.provided");
      QueryInput input = new QueryInput(TestUtils.TABLE_NAME_ORDER).withFieldNamesToInclude(selection).withSelectDistinct(true)
         .withQueryJoin(new QueryJoin(TestUtils.TABLE_NAME_ORDER_LINE).withSelect(true));
      List<QRecord> records = new QueryAction().execute(input).getRecords();
      assertEquals(ORDER_LINE_COUNT, records.size());
      assertEquals(ORDER_LINE_COUNT, records.stream().map(record -> record.getValue("orderLine.id")).distinct().count());
      for(QRecord record : records)
      {
         assertEquals(selection, record.getValues().keySet());
         assertEquals("order-" + record.getValue("id"), record.getValueString("provided"));
         assertEquals("orderLine-" + record.getValue("orderLine.id"), record.getValueString("orderLine.provided"));
      }
      assertEquals(selection, input.getFieldNamesToInclude());
   }



   /*******************************************************************************
    ** DISTINCT is still refused where the provider's identity would have to be
    ** added to what the backend makes distinct: the main table's primary key is
    ** not selected, or a joined provider's primary key is not selected.  No
    ** provider runs, and the error names what is missing.
    *******************************************************************************/
   @Test
   void testDistinctStillRefusedWithoutProviderIdentity()
   {
      addProviders();
      QueryInput noMainKey = new QueryInput(TestUtils.TABLE_NAME_ORDER).withFieldNamesToInclude(Set.of("storeId", "provided")).withSelectDistinct(true);
      QueryInput noMainKeyWithJoinedFilter = new QueryInput(TestUtils.TABLE_NAME_ORDER).withFilter(joinedFieldFilter())
         .withFieldNamesToInclude(Set.of("provided")).withSelectDistinct(true);
      for(QueryInput input : List.of(noMainKey, noMainKeyWithJoinedFilter))
      {
         QException failure = assertThrows(QException.class, () -> new QueryAction().execute(input));
         assertTrue(failure.getMessage().contains("DISTINCT is not supported for post-query virtual-field values"), failure.getMessage());
         assertTrue(failure.getMessage().contains("not selected: id"), failure.getMessage());
      }

      QueryInput noJoinedKey = new QueryInput(TestUtils.TABLE_NAME_ORDER).withFieldNamesToInclude(Set.of("id", "orderLine.provided")).withSelectDistinct(true)
         .withQueryJoin(new QueryJoin(TestUtils.TABLE_NAME_ORDER_LINE).withSelect(true));
      QException failure = assertThrows(QException.class, () -> new QueryAction().execute(noJoinedKey));
      assertTrue(failure.getMessage().contains("DISTINCT is not supported for post-query virtual-field values"), failure.getMessage());
      assertTrue(failure.getMessage().contains("not selected: orderLine.id"), failure.getMessage());

      assertEquals(0, calls);
   }



   /*******************************************************************************
    ** Every order has a line with a quantity of at least 1; orders 1 and 4 have
    ** more than one, so the implied join multiplies them.
    *******************************************************************************/
   private static QQueryFilter joinedFieldFilter()
   {
      return (new QQueryFilter(new QFilterCriteria("orderLine.quantity", QCriteriaOperator.GREATER_THAN_OR_EQUALS, 1)));
   }



   /*******************************************************************************
    ** Run the extract step the way the streamed process's preview step does.
    *******************************************************************************/
   private static List<QRecord> runExtract(ExtractViaQueryStep step, QQueryFilter filter) throws QException
   {
      RunBackendStepInput input = new RunBackendStepInput();
      input.addValue(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, TestUtils.TABLE_NAME_ORDER);
      input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, filter);

      RunBackendStepOutput output = new RunBackendStepOutput();
      step.preRun(input, output);
      step.setRecordPipe(step.createRecordPipe(input, null));
      step.run(input, output);
      return (step.getRecordPipe().consumeAvailableRecords());
   }



   /*******************************************************************************
    ** Each order exactly once, each with the value its provider derives from it.
    *******************************************************************************/
   private static void assertOneRowPerOrderWithProvidedValue(List<QRecord> records)
   {
      assertEquals(ORDER_COUNT, records.size());
      assertEquals(new HashSet<>(IntStream.rangeClosed(1, ORDER_COUNT).boxed().toList()), new HashSet<>(records.stream().map(record -> record.getValueInteger("id")).toList()));
      for(QRecord record : records)
      {
         assertEquals("order-" + record.getValue("id"), record.getValueString("provided"));
      }
   }



   /*******************************************************************************
    ** Derives each value from the record's own table and primary key.
    *******************************************************************************/
   public static class IdentityProvider implements VirtualFieldValueProviderInterface
   {
      /***************************************************************************
       ** A row without its identity must fail rather than look like an empty value.
       ***************************************************************************/
      @Override
      public void fill(QTableMetaData table, String fieldName, List<QRecord> records, QueryInput input)
      {
         calls++;
         for(QRecord record : records)
         {
            assertNotNull(record.getValue(table.getPrimaryKeyField()));
            record.setValue(fieldName, table.getName() + "-" + record.getValue(table.getPrimaryKeyField()));
         }
      }
   }



   /*******************************************************************************
    ** Records each order the step is given, with its provider value (if any).
    *******************************************************************************/
   public static class RecordingTransformStep extends AbstractTransformStep
   {
      /***************************************************************************
       ** Pass the page through.
       ***************************************************************************/
      @Override
      public void runOnePage(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
      {
         for(QRecord record : runBackendStepInput.getRecords())
         {
            transformedOrders.add(record.getValue("id") + ":" + record.getValueString("provided"));
            runBackendStepOutput.addRecord(record);
         }
      }



      /***************************************************************************
       ** No summary lines are needed.
       ***************************************************************************/
      @Override
      public ArrayList<com.kingsrook.qqq.backend.core.model.actions.processes.ProcessSummaryLineInterface> getProcessSummary(RunBackendStepOutput runBackendStepOutput, boolean isForResultScreen)
      {
         return (null);
      }
   }
}
