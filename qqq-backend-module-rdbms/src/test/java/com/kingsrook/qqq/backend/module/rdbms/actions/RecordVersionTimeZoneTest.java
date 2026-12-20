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
import java.sql.Connection;
import java.time.Instant;
import java.util.Map;
import java.util.TimeZone;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.RecordVersionConflictError;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.QueryManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A record version that is a DATE_TIME (a table's modify date) is compared as
 ** the instant it is: an update that carries the version just read is accepted,
 ** and one that carries an older version is refused, whatever the JVM's time
 ** zone, the session's time zone, and whether the column has a time zone.
 **
 ** On H2 (as on PostgreSQL) a zone-less parameter compared with a column that
 ** has a time zone is converted through the session's time zone, which is the
 ** JVM's unless something sets it - so outside UTC, a version bound that way
 ** never matched the row it was read from.
 **
 ** H2 reads the JVM's zone once, when its classes load, so a test cannot give
 ** it another one by changing the default: each case sets the session's zone
 ** itself (to the JVM's, for a host that simply runs in that zone).
 *******************************************************************************/
class RecordVersionTimeZoneTest extends RDBMSActionTest
{
   private static final String TABLE_NAME = "versionedRecord";

   private TimeZone originalTimeZone;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void rememberTimeZone()
   {
      originalTimeZone = TimeZone.getDefault();
   }



   /*******************************************************************************
    ** Connections take their session time zone from the JVM's when they are opened,
    ** so the ones opened under this test's zone are not left for other tests.
    *******************************************************************************/
   @AfterEach
   void restoreTimeZone()
   {
      TimeZone.setDefault(originalTimeZone);
      ConnectionManager.resetConnectionProviders();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @ParameterizedTest(name = "JVM {0}, session {1}, column {2}")
   @CsvSource({
      "UTC,UTC,TIMESTAMP WITH TIME ZONE",
      "UTC,UTC,TIMESTAMP",
      "America/Chicago,America/Chicago,TIMESTAMP WITH TIME ZONE",
      "America/Chicago,America/Chicago,TIMESTAMP",
      "Asia/Kolkata,Asia/Kolkata,TIMESTAMP WITH TIME ZONE",
      "Asia/Kolkata,Asia/Kolkata,TIMESTAMP",
      "UTC,Asia/Tokyo,TIMESTAMP WITH TIME ZONE",
      "UTC,Asia/Tokyo,TIMESTAMP",
      "America/Chicago,UTC,TIMESTAMP WITH TIME ZONE",
      "America/Chicago,UTC,TIMESTAMP",
      "America/Chicago,Asia/Tokyo,TIMESTAMP WITH TIME ZONE",
      "America/Chicago,Asia/Tokyo,TIMESTAMP"
   })
   void testVersionJustReadIsAcceptedAndAStaleOneRefused(String jvmZone, String sessionZone, String columnType) throws Exception
   {
      TimeZone.setDefault(TimeZone.getTimeZone(jvmZone));
      ConnectionManager.resetConnectionProviders();
      defineTable(columnType);

      QBackendTransaction transaction = QBackendTransaction.openFor(new InsertInput(TABLE_NAME));
      try
      {
         QueryManager.executeUpdate(((RDBMSTransaction) transaction).getConnection(), "SET TIME ZONE '" + sessionZone + "'");

         Serializable id = new InsertAction().execute(new InsertInput(TABLE_NAME).withTransaction(transaction).withRecord(new QRecord().withValue("name", "new"))).getRecords().get(0).getValue("id");
         Instant firstVersion = read(id, transaction).getValueInstant("modifyDate");
         assertThat(firstVersion).isNotNull();

         ///////////////////////////////////////////////////////////////////////
         // nobody changed the row: the version just read is the row's version //
         ///////////////////////////////////////////////////////////////////////
         Thread.sleep(5);
         QRecord accepted = update(id, "edited", firstVersion, transaction);
         assertThat(accepted.getErrors()).as("an update with the version just read").isEmpty();

         QRecord edited = read(id, transaction);
         assertThat(edited.getValueString("name")).isEqualTo("edited");
         assertThat(edited.getValueInstant("modifyDate")).isAfter(firstVersion);

         //////////////////////////////////////////////////////////////////////////////
         // the first version is now stale: refused, and told what the row holds now //
         //////////////////////////////////////////////////////////////////////////////
         QRecord refused = update(id, "stale", firstVersion, transaction);
         assertThat(refused.getErrors()).isNotEmpty().allMatch(error -> error instanceof RecordVersionConflictError);
         assertThat(read(id, transaction).getValueString("name")).isEqualTo("edited");

         //////////////////////////////////////////////////////////
         // and the version the row holds now is accepted again //
         //////////////////////////////////////////////////////////
         assertThat(update(id, "edited again", edited.getValueInstant("modifyDate"), transaction).getErrors()).isEmpty();
         transaction.commit();
      }
      finally
      {
         transaction.close();
      }
   }



   /*******************************************************************************
    ** The refusal made by the update statement itself (the row changed after the
    ** check that runs before it) carries the row's current version, as the earlier
    ** check's refusal does.
    *******************************************************************************/
   @ParameterizedTest(name = "JVM and session {0}, column {1}")
   @CsvSource({ "UTC,TIMESTAMP WITH TIME ZONE", "America/Chicago,TIMESTAMP WITH TIME ZONE", "America/Chicago,TIMESTAMP" })
   void testRefusalAtTheStatementCarriesTheCurrentVersion(String zone, String columnType) throws Exception
   {
      TimeZone.setDefault(TimeZone.getTimeZone(zone));
      ConnectionManager.resetConnectionProviders();
      defineTable(columnType);

      QBackendTransaction transaction = QBackendTransaction.openFor(new InsertInput(TABLE_NAME));
      try
      {
         QueryManager.executeUpdate(((RDBMSTransaction) transaction).getConnection(), "SET TIME ZONE '" + zone + "'");

         Serializable id           = new InsertAction().execute(new InsertInput(TABLE_NAME).withTransaction(transaction).withRecord(new QRecord().withValue("name", "new"))).getRecords().get(0).getValue("id");
         Instant      firstVersion = read(id, transaction).getValueInstant("modifyDate");
         Thread.sleep(5);
         assertThat(update(id, "edited", firstVersion, transaction).getErrors()).isEmpty();
         Instant currentVersion = read(id, transaction).getValueInstant("modifyDate");

         //////////////////////////////////////////////////////////////////////////////////
         // the backend action alone: no check before the statement, only its predicate //
         //////////////////////////////////////////////////////////////////////////////////
         UpdateInput input = new UpdateInput(TABLE_NAME).withRecord(new QRecord().withValue("id", id).withValue("name", "stale"))
            .withExpectedVersions(Map.of(id, firstVersion.toString()));
         input.setTransaction(transaction);
         QRecord refused = new RDBMSUpdateAction().execute(input).getRecords().get(0);

         assertThat(refused.getErrors()).hasSize(1);
         assertThat(refused.getErrors().get(0)).isInstanceOf(RecordVersionConflictError.class);
         assertThat(((RecordVersionConflictError) refused.getErrors().get(0)).getCurrentVersion()).isEqualTo(currentVersion);
         assertThat(read(id, transaction).getValueString("name")).isEqualTo("edited");
         transaction.commit();
      }
      finally
      {
         transaction.close();
      }
   }



   /*******************************************************************************
    ** The instant an insert stamps has no more digits than a column keeps
    ** (microseconds), so the modify date the insert returns is the version the row
    ** has: an update that carries it back, with no read in between, is accepted.
    *******************************************************************************/
   @ParameterizedTest(name = "column {0}")
   @CsvSource({ "TIMESTAMP WITH TIME ZONE", "TIMESTAMP" })
   void testTheVersionAnInsertReturnsIsAcceptedByAnImmediateUpdate(String columnType) throws Exception
   {
      ///////////////////////////////////////////////////////////////////////////////
      // on a UTC host: outside UTC a column with a time zone still stores the    //
      // dates QQQ writes shifted by the zone's offset (see the changelog), so    //
      // there the row does not hold the instant the insert returned              //
      ///////////////////////////////////////////////////////////////////////////////
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      ConnectionManager.resetConnectionProviders();
      defineTable(columnType);

      QBackendTransaction transaction = QBackendTransaction.openFor(new InsertInput(TABLE_NAME));
      try
      {
         QueryManager.executeUpdate(((RDBMSTransaction) transaction).getConnection(), "SET TIME ZONE 'UTC'");
         for(int i = 0; i < 20; i++)
         {
            QRecord      inserted = new InsertAction().execute(new InsertInput(TABLE_NAME).withTransaction(transaction).withRecord(new QRecord().withValue("name", "new"))).getRecords().get(0);
            Serializable id       = inserted.getValue("id");
            Instant      returned = inserted.getValueInstant("modifyDate");
            assertThat(returned.getNano() % 1000).as("the stamped instant has whole microseconds").isZero();
            assertThat(read(id, transaction).getValueInstant("modifyDate")).as("the row holds the instant the insert returned").isEqualTo(returned);

            assertThat(update(id, "edited", returned, transaction).getErrors()).as("an update with the version the insert returned").isEmpty();
            assertThat(read(id, transaction).getValueString("name")).isEqualTo("edited");
         }
         transaction.commit();
      }
      finally
      {
         transaction.close();
      }
   }



   /*******************************************************************************
    ** A table whose modify date (its record version) is a column of the given type.
    *******************************************************************************/
   private void defineTable(String columnType) throws Exception
   {
      try(Connection connection = new ConnectionManager().getConnection(TestUtils.defineBackend()))
      {
         QueryManager.executeUpdate(connection, "DROP TABLE IF EXISTS versioned_record");
         QueryManager.executeUpdate(connection, "CREATE TABLE versioned_record (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(50), create_date " + columnType + ", modify_date " + columnType + ")");
      }

      QContext.getQInstance().addTable(new QTableMetaData()
         .withName(TABLE_NAME)
         .withBackendName(TestUtils.DEFAULT_BACKEND_NAME)
         .withBackendDetails(new RDBMSTableBackendDetails().withTableName("versioned_record"))
         .withPrimaryKeyField("id")
         .withRecordVersionField("modifyDate")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("createDate", QFieldType.DATE_TIME).withBackendName("create_date").withBehavior(DynamicDefaultValueBehavior.CREATE_DATE))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withBackendName("modify_date").withBehavior(DynamicDefaultValueBehavior.MODIFY_DATE)));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord read(Serializable id, QBackendTransaction transaction) throws Exception
   {
      return (new GetAction().execute(new GetInput(TABLE_NAME).withPrimaryKey(id).withTransaction(transaction)).getRecord());
   }



   /*******************************************************************************
    ** An update that carries the version its author read, as an HTTP client sends
    ** it (a string).
    *******************************************************************************/
   private static QRecord update(Serializable id, String name, Instant expectedVersion, QBackendTransaction transaction) throws Exception
   {
      UpdateInput input = new UpdateInput(TABLE_NAME).withRecord(new QRecord().withValue("id", id).withValue("name", name))
         .withExpectedVersions(Map.of(id, expectedVersion.toString()));
      input.setTransaction(transaction);
      return (new UpdateAction().execute(input).getRecords().get(0));
   }

}
