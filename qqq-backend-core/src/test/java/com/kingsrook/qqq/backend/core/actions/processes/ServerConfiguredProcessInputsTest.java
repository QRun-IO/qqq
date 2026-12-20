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

package com.kingsrook.qqq.backend.core.actions.processes;


import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QFunctionInputMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.ExtractViaQueryStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.LoadViaUpdateStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.NoopTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Which inputs of a process are the process's own, what becomes of values
 ** given for them from outside a person's request, and what RunProcessAction
 ** makes of an input it has run before.
 *******************************************************************************/
class ServerConfiguredProcessInputsTest extends BaseTest
{
   private static final String ITEM    = "ownItem";
   private static final String VAULT   = "ownVault";
   private static final String PROCESS = "ownItemProcess";



   /*******************************************************************************
    ** Two tables, and a streamed process of the first with a screen.
    *******************************************************************************/
   private static QInstance instance()
   {
      QInstance instance = TestUtils.defineInstance();
      for(String name : List.of(ITEM, VAULT))
      {
         instance.addTable(new QTableMetaData().withName(name).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
            .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
            .withField(new QFieldMetaData("name", QFieldType.STRING)));
      }
      instance.addProcess(StreamedETLWithFrontendProcess.processMetaDataBuilder()
         .withName(PROCESS)
         .withTableName(ITEM)
         .withSourceTable(ITEM)
         .withDestinationTable(ITEM)
         .withExtractStepClass(ExtractViaQueryStep.class)
         .withTransformStepClass(NoopTransformStep.class)
         .withLoadStepClass(LoadViaUpdateStep.class)
         .getProcessMetaData());
      return (instance);
   }



   /*******************************************************************************
    ** Values given for the inputs that are the process's own are left out, and
    ** what the process declares takes their place; every other value is kept.
    *******************************************************************************/
   @Test
   void testValuesAsDeclared()
   {
      QProcessMetaData process = instance().getProcess(PROCESS);
      assertThat(ServerConfiguredProcessInputs.namesOf(process)).contains("sourceTable", "destinationTable", "extract", "transform", "load").doesNotContain("previewMessage", "transactionLevel");

      Map<String, Serializable> given = new LinkedHashMap<>();
      given.put("sourceTable", VAULT);
      given.put("destinationTable", VAULT);
      given.put("transform", new LinkedHashMap<>(Map.of("name", "some.other.Step", "codeType", "JAVA")));
      given.put("previewMessage", "kept");
      given.put("recordIds", "1,2");
      given.put("notAnInput", null);

      Map<String, Serializable> values = ServerConfiguredProcessInputs.asDeclared(process, given);
      assertThat(values).containsEntry("sourceTable", ITEM).containsEntry("destinationTable", ITEM).containsEntry("previewMessage", "kept").containsEntry("recordIds", "1,2").containsKey("notAnInput");
      assertThat(values.get("transform")).isInstanceOfSatisfying(QCodeReference.class, code -> assertThat(code.getName()).isEqualTo(NoopTransformStep.class.getName()));
      assertThat(values).as("nothing is put in for an input that was not given").doesNotContainKeys("extract", "load");
      assertThat(given).as("the values that were given are not changed").containsEntry("sourceTable", VAULT);

      assertThat(ServerConfiguredProcessInputs.asDeclared(process, null)).isEmpty();
      assertThat(ServerConfiguredProcessInputs.asDeclared(null, given)).isEqualTo(given);
   }



   /*******************************************************************************
    ** A process that declares nothing for its tables is not given them; one that
    ** declares them as inputs a request may set keeps what it is given; an input
    ** a step declares not editable with no value is left out.
    *******************************************************************************/
   @Test
   void testTablesThatAreNotDeclared()
   {
      QProcessMetaData undeclared = new QProcessMetaData().withName("undeclared")
         .withStep(new QBackendStepMetaData().withName("only").withCode(new QCodeReference(NoopTransformStep.class))
            .withInputData(new QFunctionInputMetaData().withField(new QFieldMetaData("target", QFieldType.STRING).withIsEditable(false))));
      Map<String, Serializable> given = Map.of("sourceTable", VAULT, "destinationTable", VAULT, "target", "x", "other", "kept");
      assertThat(ServerConfiguredProcessInputs.asDeclared(undeclared, given)).containsOnlyKeys("other");

      QProcessMetaData declaredForARequest = new QProcessMetaData().withName("declaredForARequest")
         .withStep(new QBackendStepMetaData().withName("only").withCode(new QCodeReference(NoopTransformStep.class))
            .withInputData(new QFunctionInputMetaData()
               .withField(new QFieldMetaData("sourceTable", QFieldType.STRING))
               .withField(new QFieldMetaData("destinationTable", QFieldType.STRING))));
      assertThat(ServerConfiguredProcessInputs.asDeclared(declaredForARequest, given)).containsEntry("sourceTable", VAULT).containsEntry("destinationTable", VAULT);
   }



   /*******************************************************************************
    ** A caller that runs one input for step after step of a person's run: the
    ** values the first call left in it (the tables of the process among them)
    ** are the run's own, and the next call is not refused for them.
    *******************************************************************************/
   @Test
   void testAnInputThatIsRunAgainCarriesTheValuesOfItsRun() throws QException
   {
      reInitInstanceInContext(instance());
      QContext.setQSession(newSession());
      new InsertAction().execute(new InsertInput(ITEM).withRecords(List.of(new QRecord().withValue("id", 1).withValue("name", "one"))));

      RunProcessInput input = new RunProcessInput();
      input.setInputSource(QInputSource.USER);
      input.setProcessName(PROCESS);
      input.setCallback(QProcessCallbackFactory.forFilter(new QQueryFilter()));

      RunProcessOutput output = new RunProcessAction().execute(input);
      assertThat(output.getException()).isEmpty();
      assertThat(output.getProcessState().getNextStepName()).contains(StreamedETLWithFrontendProcess.STEP_NAME_REVIEW);
      assertThat(input.getValues()).as("the action left the tables of the process in the input").containsEntry("destinationTable", ITEM).containsEntry("sourceTable", ITEM);

      input.setStartAfterStep(StreamedETLWithFrontendProcess.STEP_NAME_REVIEW);
      output = new RunProcessAction().execute(input);
      assertThat(output.getException()).isEmpty();
      assertThat(output.getProcessState().getNextStepName()).contains(StreamedETLWithFrontendProcess.STEP_NAME_RESULT);
   }



   /*******************************************************************************
    ** What is refused is refused as before: a value for such an input that the
    ** caller changes in an input that has been run, and a value for one in a new
    ** input (a request), whether or not it is the one the run holds.
    *******************************************************************************/
   @Test
   void testAValueThatWasSuppliedIsRefused() throws QException
   {
      reInitInstanceInContext(instance());
      QContext.setQSession(newSession());
      new InsertAction().execute(new InsertInput(ITEM).withRecords(List.of(new QRecord().withValue("id", 1).withValue("name", "one"))));

      RunProcessInput input = new RunProcessInput();
      input.setInputSource(QInputSource.USER);
      input.setProcessName(PROCESS);
      input.setCallback(QProcessCallbackFactory.forFilter(new QQueryFilter()));
      RunProcessOutput output = new RunProcessAction().execute(input);
      assertThat(output.getException()).isEmpty();

      input.setStartAfterStep(StreamedETLWithFrontendProcess.STEP_NAME_REVIEW);
      input.addValue("destinationTable", VAULT);
      assertThatThrownBy(() -> new RunProcessAction().execute(input)).isInstanceOf(QBadRequestException.class).hasMessageContaining("[destinationTable]");

      for(String table : List.of(VAULT, ITEM))
      {
         RunProcessInput request = new RunProcessInput();
         request.setInputSource(QInputSource.USER);
         request.setProcessName(PROCESS);
         request.setProcessUUID(output.getProcessUUID());
         request.setStartAfterStep(StreamedETLWithFrontendProcess.STEP_NAME_REVIEW);
         request.addValue("destinationTable", table);
         assertThatThrownBy(() -> new RunProcessAction().execute(request)).as(table).isInstanceOf(QBadRequestException.class).hasMessageContaining("[destinationTable]");
      }
   }

}
