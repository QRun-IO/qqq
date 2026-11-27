/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend;


import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.QProcessCallback;
import com.kingsrook.qqq.backend.core.actions.reporting.DistinctFilteringRecordPipe;
import com.kingsrook.qqq.backend.core.actions.reporting.RecordPipe;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.query.VirtualFieldValueProviderInterface;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for ExtractViaQueryStep 
 *******************************************************************************/
class ExtractViaQueryStepTest extends BaseTest
{


   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testCustomizeInputPreQuery() throws QException
   {
      AtomicBoolean called = new AtomicBoolean(false);

      RunBackendStepInput input = new RunBackendStepInput();
      input.addValue(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, "{}");
      input.setCallback(new QProcessCallback()
      {
         /***************************************************************************
          *
          ***************************************************************************/
         @Override
         public void customizeInputPreQuery(RunBackendStepInput runBackendStepInput, QueryInput queryInput)
         {
            called.set(true);
         }
      });

      RunBackendStepOutput output = new RunBackendStepOutput();
      ExtractViaQueryStep  extractViaQueryStep = new ExtractViaQueryStep();
      extractViaQueryStep.preRun(input, output);
      extractViaQueryStep.run(input, output);

      assertTrue(called.get());
   }



   /*******************************************************************************
    ** A streamed extract over a table with a post-query virtual-field provider
    ** (e.g., a bulk process started from a record list) used to fail with "DISTINCT
    ** is not supported for post-query virtual-field values", because this step
    ** always asks for DISTINCT.
    *******************************************************************************/
   @Test
   void testExtractOverTableWithPostQueryVirtualField() throws QException
   {
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withVirtualField(new QVirtualFieldMetaData("provided", QFieldType.STRING).withIsQuerySelectable(true)
            .withValueProvider(new QCodeReference(ProvidedValueProvider.class)));
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withRecords(List.of(new QRecord().withValue("id", 1).withValue("firstName", "A"), new QRecord().withValue("id", 2).withValue("firstName", "B"))));

      RunBackendStepInput input = new RunBackendStepInput();
      input.addValue(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, "{}");

      RunBackendStepOutput output              = new RunBackendStepOutput();
      ExtractViaQueryStep  extractViaQueryStep = new ExtractViaQueryStep();
      RecordPipe           recordPipe          = new RecordPipe();
      extractViaQueryStep.setRecordPipe(recordPipe);
      extractViaQueryStep.preRun(input, output);
      extractViaQueryStep.run(input, output);

      List<QRecord> records = recordPipe.consumeAvailableRecords();
      assertEquals(2, records.size());
      assertEquals("A", records.get(0).getValueString("provided"));
      assertEquals("B", records.get(1).getValueString("provided"));
   }



   /*******************************************************************************
    ** A record list filtered by a field of a joined table implies a join, so the
    ** DISTINCT this step asks for is not redundant.  It is still not refused: the
    ** selection carries the primary key, so the provider fills the rows the
    ** backend returns.
    *******************************************************************************/
   @Test
   void testExtractOverTableWithPostQueryVirtualFieldFilteredByJoinedField() throws QException
   {
      defineProviderTablesWithJoin(List.of(new QRecord().withValue("id", 10).withValue("parentId", 1)));

      ExtractViaQueryStep extractViaQueryStep = new ExtractViaQueryStep();
      List<QRecord> records = runExtract(extractViaQueryStep, new QQueryFilter(new QFilterCriteria("providerChild.id", QCriteriaOperator.IS_NOT_BLANK)));
      assertEquals(RecordPipe.class, extractViaQueryStep.getRecordPipe().getClass());
      assertEquals(1, records.size());
      assertEquals(1, records.get(0).getValueInteger("id"));
      assertEquals("A", records.get(0).getValueString("provided"));
   }



   /*******************************************************************************
    ** A record list ordered by a field of a joined table makes this step select
    ** that table, which multiplies a parent with several children.  The step's
    ** own pipe keeps each parent once, and both the parent's and the joined
    ** table's providers are filled.
    *******************************************************************************/
   @Test
   void testExtractOverTableWithPostQueryVirtualFieldOrderedByJoinedField() throws QException
   {
      defineProviderTablesWithJoin(List.of(
         new QRecord().withValue("id", 10).withValue("parentId", 1),
         new QRecord().withValue("id", 11).withValue("parentId", 1),
         new QRecord().withValue("id", 12).withValue("parentId", 2)));

      ExtractViaQueryStep extractViaQueryStep = new ExtractViaQueryStep();
      List<QRecord> records = runExtract(extractViaQueryStep, new QQueryFilter().withOrderBy(new QFilterOrderBy("providerChild.id", false)));
      assertEquals(DistinctFilteringRecordPipe.class, extractViaQueryStep.getRecordPipe().getClass());
      assertEquals(2, records.size());
      assertEquals(2, records.get(0).getValueInteger("id"));
      assertEquals("B", records.get(0).getValueString("provided"));
      assertEquals("child-12", records.get(0).getValueString("providerChild.provided"));
      assertEquals(1, records.get(1).getValueInteger("id"));
      assertEquals("A", records.get(1).getValueString("provided"));
      assertEquals("child-11", records.get(1).getValueString("providerChild.provided"));
   }



   /*******************************************************************************
    ** Two parents with a provider, and a one-to-many child table with its own.
    *******************************************************************************/
   private void defineProviderTablesWithJoin(List<QRecord> children) throws QException
   {
      QTableMetaData parent = QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withVirtualField(new QVirtualFieldMetaData("provided", QFieldType.STRING).withIsQuerySelectable(true)
            .withValueProvider(new QCodeReference(ProvidedValueProvider.class)));
      QContext.getQInstance().addTable(new QTableMetaData().withName("providerChild").withBackendName(parent.getBackendName())
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("parentId", QFieldType.INTEGER))
         .withVirtualField(new QVirtualFieldMetaData("provided", QFieldType.STRING).withIsQuerySelectable(true)
            .withValueProvider(new QCodeReference(ChildValueProvider.class))));
      QContext.getQInstance().addJoin(new QJoinMetaData().withName("providerChildJoin")
         .withLeftTable(parent.getName()).withRightTable("providerChild")
         .withType(JoinType.ONE_TO_MANY)
         .withJoinOn(new JoinOn("id", "parentId")));
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withRecords(List.of(new QRecord().withValue("id", 1).withValue("firstName", "A"), new QRecord().withValue("id", 2).withValue("firstName", "B"))));
      new InsertAction().execute(new InsertInput("providerChild").withRecords(children));
   }



   /*******************************************************************************
    ** Run the step the way the streamed process's preview step does, with the
    ** pipe the step itself creates for the filter.
    *******************************************************************************/
   private List<QRecord> runExtract(ExtractViaQueryStep extractViaQueryStep, QQueryFilter filter) throws QException
   {
      RunBackendStepInput input = new RunBackendStepInput();
      input.addValue(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, filter);

      RunBackendStepOutput output = new RunBackendStepOutput();
      extractViaQueryStep.preRun(input, output);
      extractViaQueryStep.setRecordPipe(extractViaQueryStep.createRecordPipe(input, null));
      extractViaQueryStep.run(input, output);
      return (extractViaQueryStep.getRecordPipe().consumeAvailableRecords());
   }



   /*******************************************************************************
    ** Fills the joined table's virtual field from its own primary key.
    *******************************************************************************/
   public static class ChildValueProvider implements VirtualFieldValueProviderInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void fill(QTableMetaData table, String fieldName, List<QRecord> records, QueryInput input)
      {
         records.forEach(record -> record.setValue(fieldName, "child-" + record.getValue("id")));
      }
   }



   /*******************************************************************************
    ** Fills the virtual field from the first name.
    *******************************************************************************/
   public static class ProvidedValueProvider implements VirtualFieldValueProviderInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void fill(QTableMetaData table, String fieldName, List<QRecord> records, QueryInput input)
      {
         records.forEach(record -> record.setValue(fieldName, record.getValue("firstName")));
      }
   }
}