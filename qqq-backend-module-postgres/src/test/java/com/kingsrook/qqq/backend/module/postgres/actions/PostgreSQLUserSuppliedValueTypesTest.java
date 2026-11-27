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

package com.kingsrook.qqq.backend.module.postgres.actions;


import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.QStatusMessage;
import com.kingsrook.qqq.backend.module.postgres.BaseTest;
import com.kingsrook.qqq.backend.module.postgres.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A person's values on a real database: what is stored for a boolean and for
 ** blank text, and that a record with a value that is not of its field's type
 ** is never written - also behind a customizer that returns new records and
 ** so drops the errors of the ones it was handed. The same table on the memory
 ** backend, which checks no types of its own, behaves the same.
 *******************************************************************************/
class PostgreSQLUserSuppliedValueTypesTest extends BaseTest
{
   private static final String POSTGRES = "typedValues";
   private static final String MEMORY   = "typedValuesMemory";



   /*******************************************************************************
    ** Returns new records built from the values it was handed, as the
    ** interface allows.
    *******************************************************************************/
   public static class Rebuilder implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         return (rebuilt(records));
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         return (rebuilt(records));
      }



      /***************************************************************************
       **
       ***************************************************************************/
      private static List<QRecord> rebuilt(List<QRecord> records)
      {
         List<QRecord> result = new ArrayList<>();
         for(QRecord record : records)
         {
            QRecord rebuilt = new QRecord();
            record.getValues().forEach(rebuilt::setValue);
            result.add(rebuilt);
         }
         return (result);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void define() throws Exception
   {
      runTestSql("DROP TABLE IF EXISTS typed_values", null);
      runTestSql("CREATE TABLE typed_values (id SERIAL PRIMARY KEY, name VARCHAR(100), quantity INTEGER, active BOOLEAN, defaulted INTEGER, seen_at TIMESTAMP)", null);
      QContext.getQInstance().addTable(table(POSTGRES, TestUtils.DEFAULT_BACKEND_NAME).withBackendDetails(new RDBMSTableBackendDetails().withTableName("typed_values")));
      QContext.getQInstance().addTable(table(MEMORY, TestUtils.MEMORY_BACKEND_NAME));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QTableMetaData table(String name, String backendName)
   {
      QCodeReference rebuilder = new QCodeReference(Rebuilder.class);
      return (new QTableMetaData().withName(name).withBackendName(backendName).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("quantity", QFieldType.INTEGER).withLabel("Quantity"))
         .withField(new QFieldMetaData("active", QFieldType.BOOLEAN).withLabel("Active"))
         .withField(new QFieldMetaData("defaulted", QFieldType.INTEGER).withLabel("Defaulted").withDefaultValue(42))
         .withField(new QFieldMetaData("seenAt", QFieldType.DATE_TIME).withBackendName("seen_at"))
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, rebuilder)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, rebuilder));
   }



   /*******************************************************************************
    ** With a customizer that rebuilds its records: an insert and an update that
    ** carry text for a whole number store nothing and return the error, on the
    ** database and on the memory backend.
    *******************************************************************************/
   @Test
   void aRefusedRecordIsNotWrittenBehindACustomizerThatRebuildsItsRecords() throws Exception
   {
      define();
      for(String tableName : List.of(POSTGRES, MEMORY))
      {
         Serializable id = new InsertAction().execute(new InsertInput(tableName).withRecord(new QRecord().withValue("name", "seed").withValue("quantity", 5).withValue("active", true)))
            .getRecords().get(0).getValue("id");
         int rows = count(tableName);

         QRecord inserted = person(new InsertAction().execute(personsInsert(tableName, new QRecord().withValue("name", "new").withValue("quantity", "abc"))).getRecords());
         assertThat(inserted.getErrors()).as(tableName).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
         assertThat(inserted.getValue("id")).isNull();

         QRecord defaulted = person(new InsertAction().execute(personsInsert(tableName, new QRecord().withValue("name", "new").withValue("defaulted", "abc"))).getRecords());
         assertThat(defaulted.getErrors()).as(tableName).extracting(QStatusMessage::getMessage).containsExactly("Defaulted must be a whole number.");
         assertThat(count(tableName)).as(tableName + ": nothing was inserted").isEqualTo(rows);

         QRecord updated = person(new UpdateAction().execute(personsUpdate(tableName, new QRecord().withValue("id", String.valueOf(id)).withValue("name", "changed").withValue("quantity", "abc"))).getRecords());
         assertThat(updated.getErrors()).as(tableName).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
         QRecord stored = stored(tableName, id);
         assertThat(stored.getValueString("name")).as(tableName + ": nothing of the refused update is stored").isEqualTo("seed");
         assertThat(stored.getValueInteger("quantity")).isEqualTo(5);

         List<QRecord> several = new InsertAction().execute(personsInsert(tableName, new QRecord().withValue("name", "good").withValue("quantity", "7"),
            new QRecord().withValue("name", "bad").withValue("quantity", "abc"))).getRecords();
         assertThat(several).as(tableName).hasSize(2);
         assertThat(several.get(1).getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
         assertThat(count(tableName)).as(tableName + ": of two records the good one is stored").isEqualTo(rows + 1);
      }
   }



   /*******************************************************************************
    ** A boolean on a database: the numbers 1 and 0 are true and false, blank
    ** text is no value (it clears the field on an update, and stores none on an
    ** insert), and text that is not a boolean is refused; none of them is
    ** stored as false by default.
    *******************************************************************************/
   @Test
   void aBooleanIsNeverStoredAsFalseByDefault() throws Exception
   {
      define();
      for(String tableName : List.of(POSTGRES, MEMORY))
      {
         Serializable id = new InsertAction().execute(new InsertInput(tableName).withRecord(new QRecord().withValue("name", "seed").withValue("active", true))).getRecords().get(0).getValue("id");

         assertThat(person(new UpdateAction().execute(personsUpdate(tableName, new QRecord().withValue("id", id).withValue("active", 0))).getRecords()).getErrors()).isEmpty();
         assertThat(stored(tableName, id).getValueBoolean("active")).as(tableName + ": 0").isFalse();
         assertThat(person(new UpdateAction().execute(personsUpdate(tableName, new QRecord().withValue("id", id).withValue("active", 1))).getRecords()).getErrors()).isEmpty();
         assertThat(stored(tableName, id).getValueBoolean("active")).as(tableName + ": 1 is true").isTrue();

         QRecord maybe = person(new UpdateAction().execute(personsUpdate(tableName, new QRecord().withValue("id", id).withValue("active", "maybe"))).getRecords());
         assertThat(maybe.getErrors()).as(tableName).extracting(QStatusMessage::getMessage).containsExactly("Active must be true or false.");
         assertThat(stored(tableName, id).getValueBoolean("active")).as(tableName + ": still true").isTrue();

         assertThat(person(new UpdateAction().execute(personsUpdate(tableName, new QRecord().withValue("id", id).withValue("active", ""))).getRecords()).getErrors()).isEmpty();
         assertThat(stored(tableName, id).getValue("active")).as(tableName + ": blank clears the field").isNull();

         QRecord inserted = person(new InsertAction().execute(personsInsert(tableName, new QRecord().withValue("name", "blank").withValue("active", "").withValue("defaulted", ""))).getRecords());
         assertThat(inserted.getErrors()).isEmpty();
         assertThat(stored(tableName, inserted.getValue("id")).getValue("active")).as(tableName + ": blank is no value on an insert").isNull();
         assertThat(stored(tableName, inserted.getValue("id")).getValueInteger("defaulted")).as(tableName + ": and a field with a default gets it, as for null").isEqualTo(42);
      }
   }



   /*******************************************************************************
    ** A date-time sent with nanoseconds is returned as the database keeps it.
    *******************************************************************************/
   @Test
   void aDateTimeIsReturnedAsTheDatabaseKeepsIt() throws Exception
   {
      define();
      QRecord inserted = person(new InsertAction().execute(personsInsert(POSTGRES, new QRecord().withValue("name", "now").withValue("seenAt", "2026-11-20T10:15:30.123456789Z"))).getRecords());
      assertThat(inserted.getErrors()).isEmpty();
      assertThat(inserted.getValue("seenAt")).isEqualTo(Instant.parse("2026-11-20T10:15:30.123456Z"));
      assertThat(stored(POSTGRES, inserted.getValue("id")).getValueInstant("seenAt")).as("what was returned is what a read returns").isEqualTo(inserted.getValue("seenAt"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static InsertInput personsInsert(String tableName, QRecord... records)
   {
      return (new InsertInput(tableName).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(records))));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static UpdateInput personsUpdate(String tableName, QRecord record)
   {
      return (new UpdateInput(tableName).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(record))));
   }



   /*******************************************************************************
    ** The one record of a single-record write.
    *******************************************************************************/
   private static QRecord person(List<QRecord> records)
   {
      assertThat(records).hasSize(1);
      return (records.get(0));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord stored(String tableName, Serializable id) throws QException
   {
      return (new GetAction().executeForRecord(new GetInput(tableName).withPrimaryKey(id)));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static int count(String tableName) throws QException
   {
      return (new com.kingsrook.qqq.backend.core.actions.tables.QueryAction().execute(new com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput(tableName)).getRecords().size());
   }
}
