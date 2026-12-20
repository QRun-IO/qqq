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

package com.kingsrook.qqq.backend.core.health;


import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceEnricher;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The health tables' standard dates: the runner's inserts set createDate and
 ** modifyDate, its updates (QQQ's update action, and the conditional update that
 ** expires a node lease) move modifyDate and leave createDate, and a check's
 ** modifyDate is not a record version (the runner rewrites the row on every
 ** run, so a person's edit of its settings is never refused for it).
 *******************************************************************************/
class HealthStandardDatesTest extends BaseTest
{
   private QInstance instance;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setup() throws QException
   {
      instance = QContext.getQInstance();
      new HealthMetaDataProvider().defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, null);
      new QInstanceEnricher(instance).enrich();
      QContext.getQSession().withPermissions("health.read", "health.write");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testInsertsAndUpdatesKeepTheDates() throws Exception
   {
      for(String tableName : List.of(HealthMetaDataProvider.CHECK_TABLE, HealthMetaDataProvider.RESULT_TABLE, HealthMetaDataProvider.COMPONENT_TABLE))
      {
         QRecord row = HealthMetaDataProvider.RESULT_TABLE.equals(tableName)
            ? new QRecord().withValue("healthCheckId", 1).withValue("slot", 1L).withValue("onDemandRequestId", "")
            : new QRecord().withValue("name", "standard-dates").withValue("label", "Standard dates");
         QRecord inserted = HealthStore.insert(tableName, row);
         assertThat(inserted.getValueInstant("createDate")).as(tableName).isNotNull();
         assertThat(inserted.getValueInstant("modifyDate")).as(tableName).isEqualTo(inserted.getValueInstant("createDate"));

         Thread.sleep(5);
         HealthStore.update(tableName, new QRecord().withValue("id", inserted.getValue("id")).withValue(fieldToChange(tableName), "updated"));
         QRecord updated = HealthStore.find(tableName, "id", inserted.getValue("id"));
         assertThat(updated.getValueInstant("createDate")).as(tableName).isEqualTo(inserted.getValueInstant("createDate"));
         assertThat(updated.getValueInstant("modifyDate")).as(tableName).isAfter(inserted.getValueInstant("modifyDate"));
      }
   }



   /*******************************************************************************
    ** The text field each table's update in this test changes.
    *******************************************************************************/
   private static String fieldToChange(String tableName)
   {
      return (switch(tableName)
      {
         case HealthMetaDataProvider.RESULT_TABLE -> "message";
         case HealthMetaDataProvider.COMPONENT_TABLE -> "status";
         default -> "currentMessage";
      });
   }



   /*******************************************************************************
    ** Expiring a node's lease is a conditional update (not QQQ's update action):
    ** it sets modifyDate itself, in the same statement.
    *******************************************************************************/
   @Test
   void testExpiringANodeLeaseMovesModifyDate() throws Exception
   {
      Instant expires  = Instant.parse("2026-01-01T00:00:00Z");
      QRecord inserted = HealthStore.insert(HealthMetaDataProvider.CHECK_TABLE, new QRecord().withValue("name", "node.a").withValue("label", "Node A").withValue("runnerLeaseExpiresAt", expires));

      Thread.sleep(5);
      Instant now = Instant.now();
      assertThat(HealthStore.expireNode(inserted, expires, false, now)).isTrue();

      QRecord expired = HealthStore.find(HealthMetaDataProvider.CHECK_TABLE, "id", inserted.getValue("id"));
      assertThat(expired.getValueString("currentStatus")).isEqualTo(HealthStatus.UNKNOWN.name());
      assertThat(expired.getValueInstant("modifyDate")).isEqualTo(now);
      assertThat(expired.getValueInstant("createDate")).isEqualTo(inserted.getValueInstant("createDate"));
   }



   /*******************************************************************************
    ** A check's settings are edited by people while the runner rewrites the row on
    ** every run.  The table has no record version, so an edit that carries the
    ** version its author read (as an interface may) is not refused because the
    ** check ran in the meantime - as before the table had a modifyDate.
    *******************************************************************************/
   @Test
   void testACheckEditIsNotRefusedBecauseTheCheckRan() throws Exception
   {
      assertThat(instance.getTable(HealthMetaDataProvider.CHECK_TABLE).getRecordVersionField()).isEmpty();

      QRecord inserted = HealthStore.insert(HealthMetaDataProvider.CHECK_TABLE, new QRecord().withValue("name", "edited").withValue("label", "Edited").withValue("intervalSeconds", 30));
      Instant readAt   = inserted.getValueInstant("modifyDate");

      Thread.sleep(5);
      HealthStore.update(HealthMetaDataProvider.CHECK_TABLE, new QRecord().withValue("id", inserted.getValue("id")).withValue("lastRunAt", Instant.now()));

      QRecord edited = new UpdateAction().execute(new UpdateInput(HealthMetaDataProvider.CHECK_TABLE)
         .withRecord(new QRecord().withValue("id", inserted.getValue("id")).withValue("intervalSeconds", 60))
         .withExpectedVersions(Map.of(inserted.getValue("id"), readAt.toString()))).getRecords().get(0);
      assertThat(edited.getErrors()).isEmpty();
      assertThat(HealthStore.find(HealthMetaDataProvider.CHECK_TABLE, "id", inserted.getValue("id")).getValueInteger("intervalSeconds")).isEqualTo(60);
   }
}
