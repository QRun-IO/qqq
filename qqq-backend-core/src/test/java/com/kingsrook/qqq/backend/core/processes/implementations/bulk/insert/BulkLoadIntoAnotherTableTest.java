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

package com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert;


import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.StorageAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.storage.StorageInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.QErrorMessage;
import com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert.model.BulkLoadProfileField;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A person's request does not name another table for the bulk load of a
 ** table to load into.
 **
 ** The records a bulk load creates are inserts: a value a person's file
 ** carries for a field that is not editable is stored, as any other value.
 *******************************************************************************/
class BulkLoadIntoAnotherTableTest extends BaseTest
{
   private static final String PERSON = TestUtils.TABLE_NAME_PERSON_MEMORY;
   private static final String VAULT  = "vault";



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsRequestDoesNotNameTheTableToLoadInto() throws Exception
   {
      reInitInstanceInContext(instanceWithAVault());

      for(String name : List.of(StreamedETLWithFrontendProcess.FIELD_DESTINATION_TABLE, StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE))
      {
         RunProcessInput input = new RunProcessInput();
         input.setInputSource(QInputSource.USER);
         input.setProcessName(PERSON + ".bulkInsert");
         input.addValue("tableName", PERSON);
         input.addValue(name, VAULT);
         assertThatThrownBy(() -> new RunProcessAction().execute(input)).as(name).isInstanceOf(QBadRequestException.class).hasMessageContaining("[" + name + "]");
      }
      assertThat(TestUtils.queryTable(VAULT)).isEmpty();
   }



   /*******************************************************************************
    ** A person's bulk load of a table whose email is not editable stores the
    ** email the file carries.  The person it created is then held to the rule
    ** as any other: an update that would change the email is refused.
    *******************************************************************************/
   @Test
   void aBulkLoadStoresAValueForAFieldThatIsNotEditable() throws Exception
   {
      QInstance instance = instanceWithAVault();
      instance.getTable(PERSON).getField("email").setIsEditable(false);
      reInitInstanceInContext(instance);

      RunProcessOutput output = load(PERSON, QInputSource.USER);
      assertThat(output.getException()).isEmpty();
      QRecord loaded = TestUtils.queryTable(PERSON).stream().filter(record -> "John".equals(record.getValueString("firstName"))).findFirst().orElseThrow();
      assertThat(loaded.getValueString("email")).isEqualTo("john@example.com");

      UpdateInput update = new UpdateInput(PERSON).withInputSource(QInputSource.USER);
      update.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", loaded.getValue("id")).withValue("email", "forged@example.com"))));
      assertThat(new UpdateAction().execute(update).getRecords().get(0).getErrors()).extracting(QErrorMessage::getMessage).containsExactly("Email cannot be changed.");
      assertThat(TestUtils.queryTable(PERSON)).extracting(record -> record.getValueString("email")).contains("john@example.com").doesNotContain("forged@example.com");
   }



   /*******************************************************************************
    ** The people's instance, with a vault.
    *******************************************************************************/
   private static QInstance instanceWithAVault()
   {
      QInstance instance = TestUtils.defineInstance();
      instance.addTable(new QTableMetaData().withName(VAULT).withLabel("Vault").withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("firstName", QFieldType.STRING))
         .withField(new QFieldMetaData("lastName", QFieldType.STRING))
         .withField(new QFieldMetaData("email", QFieldType.STRING))
         .withField(new QFieldMetaData("noOfShoes", QFieldType.INTEGER)));
      return (instance);
   }



   /*******************************************************************************
    ** Run the bulk load of a table with a file of one person, to its end.
    *******************************************************************************/
   private static RunProcessOutput load(String processTable, InputSource source) throws Exception
   {
      String       storageReference = UUID.randomUUID() + ".csv";
      StorageInput storageInput     = new StorageInput(TestUtils.TABLE_NAME_MEMORY_STORAGE).withReference(storageReference);
      try(OutputStream outputStream = new StorageAction().createOutputStream(storageInput))
      {
         outputStream.write(("""
            "Id","Create Date","Modify Date","First Name","Last Name","Birth Date","Email","Home State",noOfShoes
            "0","2021-10-26 14:39:37","2021-10-26 14:39:37","John","Doe","1980-01-01","john@example.com","Missouri",42
            """).getBytes());
      }

      RunProcessInput input = new RunProcessInput();
      input.setInputSource(source);
      input.setProcessName(processTable + ".bulkInsert");
      input.addValue("tableName", processTable);

      RunProcessOutput output      = new RunProcessAction().execute(input);
      String           processUUID = output.getProcessUUID();
      for(String step : List.of("upload", "fileMapping", "valueMapping", "review", "review"))
      {
         if(output.getException().isPresent())
         {
            break;
         }
         if(output.getProcessState().getNextStepName().filter(step::equals).isEmpty())
         {
            continue;
         }

         ///////////////////////////////////////////////////////////////////////
         // each step is a request of its own, with what a screen sends for it //
         ///////////////////////////////////////////////////////////////////////
         RunProcessInput stepInput = new RunProcessInput();
         stepInput.setInputSource(source);
         stepInput.setProcessName(processTable + ".bulkInsert");
         stepInput.setProcessUUID(processUUID);
         stepInput.setStartAfterStep(step);
         stepInput.addValue("theFile", new ArrayList<>(List.of(storageInput)));
         stepInput.addValue("version", "v1");
         stepInput.addValue("layout", "FLAT");
         stepInput.addValue("hasHeaderRow", "true");
         stepInput.addValue("fieldListJSON", JsonUtils.toJson(List.of(
            new BulkLoadProfileField().withFieldName("firstName").withColumnIndex(3),
            new BulkLoadProfileField().withFieldName("lastName").withColumnIndex(4),
            new BulkLoadProfileField().withFieldName("email").withColumnIndex(6),
            new BulkLoadProfileField().withFieldName("noOfShoes").withColumnIndex(8))));
         output = new RunProcessAction().execute(stepInput);
      }
      return (output);
   }

}
