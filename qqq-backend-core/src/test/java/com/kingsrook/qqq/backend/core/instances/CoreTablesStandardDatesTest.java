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

package com.kingsrook.qqq.backend.core.instances;


import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.preferences.UserPreferencesKeyValueStoreMetaDataProvider;
import com.kingsrook.qqq.backend.core.actions.profile.UserProfileMetaDataProvider;
import com.kingsrook.qqq.backend.core.delivery.DeliveryMetaDataProvider;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.health.HealthMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.backends.QQQBackendsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.helpcontent.HelpContentMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.TableBasedAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.processes.QQQProcessesMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStatMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.savedbulkloadprofiles.SavedBulkLoadProfileMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.savedreports.SavedReportsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.savedviews.SavedViewsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.scheduledjobs.ScheduledJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.scripts.ScriptsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.tables.QQQTablesMetaDataProvider;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.RedirectStateMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata.UserSessionRefreshTokenMetaDataProducer;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import com.kingsrook.qqq.backend.core.processes.locks.ProcessLockMetaDataProducer;
import com.kingsrook.qqq.backend.core.state.TableStateProvider;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Every table that core declares for an application has the two standard
 ** dates: createDate and modifyDate, each a DATE_TIME that people cannot edit
 ** and that QQQ maintains (the CREATE_DATE and MODIFY_DATE dynamic default
 ** value behaviors).
 **
 ** The tables are the ones the providers declare, not a list kept here: a
 ** table added to a provider without the two dates fails this test.  A new
 ** provider is added to defineEveryCoreTable.
 *******************************************************************************/
class CoreTablesStandardDatesTest extends BaseTest
{
   private static final String BACKEND = "standardDatesBackend";

   /////////////////////////////////////////////////////////////////////////////////////
   // a storage table is a reference and its contents (a file), kept on a storage    //
   // backend and written through the storage actions: it is not a table of records //
   /////////////////////////////////////////////////////////////////////////////////////
   private static final Set<String> STORAGE_TABLE_NAMES = Set.of(SavedReportsMetaDataProvider.REPORT_STORAGE_TABLE_NAME);



   /*******************************************************************************
    ** An instance holding nothing but the tables core's providers declare, as an
    ** application gets them (enriched).
    *******************************************************************************/
   static QInstance defineEveryCoreTable() throws QException
   {
      QInstance instance = new QInstance();
      instance.addBackend(new QBackendMetaData().withName(BACKEND).withBackendType(MemoryBackendModule.class));

      new AuditsMetaDataProvider().defineAll(instance, BACKEND, null);
      new DurableJobsMetaDataProvider().defineAll(instance, BACKEND, null);
      new HealthMetaDataProvider().defineAll(instance, BACKEND, null);
      new DeliveryMetaDataProvider().defineAll(instance, BACKEND, null);
      new HelpContentMetaDataProvider().defineAll(instance, BACKEND, null);
      new QueryStatMetaDataProvider().defineAll(instance, BACKEND, null);
      new QQQTablesMetaDataProvider().defineAll(instance, BACKEND, BACKEND, null);
      new QQQProcessesMetaDataProvider().defineAll(instance, BACKEND, BACKEND, null);
      new QQQBackendsMetaDataProvider().defineAll(instance, BACKEND, BACKEND, null);
      new SavedViewsMetaDataProvider().defineAll(instance, BACKEND, null);
      new SavedReportsMetaDataProvider().defineAll(instance, BACKEND, BACKEND, null);
      new SavedBulkLoadProfileMetaDataProvider().defineAll(instance, BACKEND, null);
      new ScheduledJobsMetaDataProvider().defineAll(instance, BACKEND, null);
      new ScriptsMetaDataProvider().defineAll(instance, BACKEND, null);
      new UserPreferencesKeyValueStoreMetaDataProvider().defineAll(instance, BACKEND, null);

      instance.addTable(new UserProfileMetaDataProvider().defineTable("userProfile", BACKEND));
      instance.addTable(TableStateProvider.defineTable("qqqState", BACKEND));
      instance.addTable(new UserSessionMetaDataProducer(BACKEND).produce(instance));
      instance.addTable(new UserSessionRefreshTokenMetaDataProducer(BACKEND).produce(instance));
      instance.addTable(new RedirectStateMetaDataProducer(BACKEND).produce(instance));

      TableBasedAuthenticationMetaData tableBasedAuthentication = new TableBasedAuthenticationMetaData();
      instance.addTable(tableBasedAuthentication.defineStandardUserTable(BACKEND));
      instance.addTable(tableBasedAuthentication.defineStandardSessionTable(BACKEND));

      for(QTableMetaData table : new ProcessLockMetaDataProducer().produce(instance).getEach(QTableMetaData.class))
      {
         instance.addTable(table.withBackendName(BACKEND));
      }

      new QInstanceEnricher(instance).enrich();
      return (instance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testEveryCoreTableHasTheStandardDates() throws QException
   {
      QInstance    instance = defineEveryCoreTable();
      List<String> problems = new ArrayList<>();

      assertTrue(instance.getTables().size() > 40, "Expected the providers to declare their tables, got " + instance.getTables().keySet());
      for(QTableMetaData table : instance.getTables().values())
      {
         if(STORAGE_TABLE_NAMES.contains(table.getName()))
         {
            continue;
         }
         problems.addAll(problemsWithStandardDate(table, "createDate", DynamicDefaultValueBehavior.CREATE_DATE));
         problems.addAll(problemsWithStandardDate(table, "modifyDate", DynamicDefaultValueBehavior.MODIFY_DATE));
      }

      assertEquals(List.of(), problems, "Every table core declares needs createDate and modifyDate (DATE_TIME, not editable, CREATE_DATE / MODIFY_DATE)");
   }



   /*******************************************************************************
    ** What is wrong with one of a table's two standard dates (nothing, when it
    ** follows the standard).
    *******************************************************************************/
   static List<String> problemsWithStandardDate(QTableMetaData table, String fieldName, DynamicDefaultValueBehavior behavior)
   {
      List<String> problems = new ArrayList<>();
      String       name     = table.getName() + "." + fieldName;
      if(table.getFields() == null || !table.getFields().containsKey(fieldName))
      {
         problems.add(name + " is missing");
         return (problems);
      }

      QFieldMetaData field = table.getField(fieldName);
      if(!QFieldType.DATE_TIME.equals(field.getType()))
      {
         problems.add(name + " is " + field.getType() + ", not DATE_TIME");
      }
      if(field.getIsEditable())
      {
         problems.add(name + " is editable");
      }
      if(!behavior.equals(field.getBehaviorOnlyIfSet(DynamicDefaultValueBehavior.class)))
      {
         problems.add(name + " does not have the " + behavior + " behavior");
      }
      return (problems);
   }



   /*******************************************************************************
    ** The check itself notices each way a table can miss the standard.
    *******************************************************************************/
   @Test
   void testTheCheckNoticesATableWithoutTheStandardDates()
   {
      QTableMetaData table = new QTableMetaData().withName("t")
         .withField(new QFieldMetaData("createDate", QFieldType.STRING))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withIsEditable(false).withBehavior(DynamicDefaultValueBehavior.MODIFY_DATE));

      assertEquals(List.of("t.createDate is STRING, not DATE_TIME", "t.createDate is editable", "t.createDate does not have the CREATE_DATE behavior"),
         problemsWithStandardDate(table, "createDate", DynamicDefaultValueBehavior.CREATE_DATE));
      assertEquals(List.of(), problemsWithStandardDate(table, "modifyDate", DynamicDefaultValueBehavior.MODIFY_DATE));
      assertFalse(problemsWithStandardDate(new QTableMetaData().withName("t"), "modifyDate", DynamicDefaultValueBehavior.MODIFY_DATE).isEmpty());
   }
}
