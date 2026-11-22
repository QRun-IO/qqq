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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The table routes hold a person's write to what the table says: an insert,
 ** an update or a delete of a table without the capability for it is answered
 ** with 403, nothing is written and no customizer is called.
 *******************************************************************************/
class TableWriteCapabilitiesSpecV1Test extends SpecTestBase
{
   private static final List<Capability> WRITES = List.of(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);

   private static final AtomicInteger CUSTOMIZER_CALLS = new AtomicInteger();



   /*******************************************************************************
    ** Counts every call made to it before a write.
    *******************************************************************************/
   public static class CallCounter implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preDelete(DeleteInput deleteInput, List<QRecord> records, boolean isPreview) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         return (records);
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new TableUpdateSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return (List.of(new TableInsertSpecV1(), new TableDeleteSpecV1()));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The standard instance, with one table for each write capability that is
    ** off.
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      for(Capability off : WRITES)
      {
         qInstance.addTable(table(without(off)).withoutCapability(off));
      }
      return (qInstance);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static String without(Capability off)
   {
      return ("ledgerWithout" + off.name().replace("TABLE_", ""));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static QTableMetaData table(String name)
   {
      QCodeReference counter = new QCodeReference(CallCounter.class);
      return (new QTableMetaData()
         .withName(name)
         .withLabel("Ledger")
         .withBackendName(TestUtils.BACKEND_NAME_MEMORY)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id").withIsEditable(false))
         .withField(new QFieldMetaData("name", QFieldType.STRING).withLabel("Name"))
         .withField(new QFieldMetaData("createDate", QFieldType.DATE_TIME).withLabel("Create Date").withIsEditable(false).withBehavior(DynamicDefaultValueBehavior.CREATE_DATE))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withLabel("Modify Date").withIsEditable(false).withBehavior(DynamicDefaultValueBehavior.MODIFY_DATE))
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, counter)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, counter)
         .withCustomizer(TableCustomizers.PRE_DELETE_RECORD, counter));
   }



   /*******************************************************************************
    ** For each write capability that is off: the route for that write answers
    ** 403 and says why, every row is what it was and no customizer was called;
    ** the routes for the writes the table does take still work.
    *******************************************************************************/
   @Test
   void aPersonsInsertWithoutTheCapabilityIsRefused() throws Exception
   {
      aPersonsWriteWithoutTheCapabilityIsRefused(Capability.TABLE_INSERT);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsUpdateWithoutTheCapabilityIsRefused() throws Exception
   {
      aPersonsWriteWithoutTheCapabilityIsRefused(Capability.TABLE_UPDATE);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsDeleteWithoutTheCapabilityIsRefused() throws Exception
   {
      aPersonsWriteWithoutTheCapabilityIsRefused(Capability.TABLE_DELETE);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void aPersonsWriteWithoutTheCapabilityIsRefused(Capability off) throws Exception
   {
      String tableName = without(off);
      seed(tableName);
      List<String> before = rows(tableName);

      HttpResponse<String> refused = write(tableName, off);
      assertThat(refused.getStatus()).as(off + ": " + refused.getBody()).isEqualTo(403);
      assertThat(refused.getBody()).as(off.name()).contains(switch(off)
      {
         case TABLE_INSERT -> "Records cannot be added to Ledger.";
         case TABLE_UPDATE -> "Records of Ledger cannot be changed.";
         default -> "Records of Ledger cannot be deleted.";
      });
      assertThat(rows(tableName)).as("every row is what it was, without " + off).isEqualTo(before);
      assertThat(CUSTOMIZER_CALLS.get()).as("no customizer was called, without " + off).isZero();

      for(Capability on : WRITES)
      {
         if(on != off)
         {
            HttpResponse<String> taken = write(tableName, on);
            assertThat(taken.getStatus()).as(on + " without " + off + ": " + taken.getBody()).isBetween(200, 204);
         }
      }
      assertThat(rows(tableName)).as("the writes the table does take were made, without " + off).isNotEqualTo(before);
   }



   /***************************************************************************
    ** One write of each kind, as a screen makes it: a row is added, row 2 is
    ** changed, row 3 is deleted.
    ***************************************************************************/
   private HttpResponse<String> write(String tableName, Capability kind)
   {
      String path = getBaseUrlAndPath() + "/table/" + tableName;
      return (switch(kind)
      {
         case TABLE_INSERT -> Unirest.post(path).multiPartContent().field("name", "Added").asString();
         case TABLE_UPDATE -> Unirest.patch(path + "/2").multiPartContent().field("name", "Changed").asString();
         default -> Unirest.delete(path + "/3").asString();
      });
   }



   /***************************************************************************
    ** Three rows, written by the system.
    ***************************************************************************/
   private void seed(String tableName) throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
      {
         InsertInput insertInput = new InsertInput(tableName);
         insertInput.setRecords(new ArrayList<>(List.of(
            new QRecord().withValue("id", 1).withValue("name", "One"),
            new QRecord().withValue("id", 2).withValue("name", "Two"),
            new QRecord().withValue("id", 3).withValue("name", "Three"))));
         new InsertAction().execute(insertInput).getRecords().forEach(record -> assertThat(record.getErrors()).isEmpty());
      });
      CUSTOMIZER_CALLS.set(0);
   }



   /***************************************************************************
    ** Every row, as "id name", read as the system.
    ***************************************************************************/
   private List<String> rows(String tableName) throws Exception
   {
      List<String> rows = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         new QueryAction().execute(new QueryInput(tableName)).getRecords().forEach(record -> rows.add(record.getValue("id") + " " + record.getValueString("name"))));
      return (rows.stream().sorted().toList());
   }
}
