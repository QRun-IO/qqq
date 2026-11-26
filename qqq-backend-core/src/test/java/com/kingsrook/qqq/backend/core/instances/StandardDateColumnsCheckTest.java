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
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.health.HealthMetaDataProvider;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.logging.QCollectingLogger;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Unit test for StandardDateColumnsCheck: an application whose database lacks a
 ** standard date column of a core table refuses to start and is told every
 ** missing column; one whose tables are not in a database is not looked at.
 *******************************************************************************/
class StandardDateColumnsCheckTest extends BaseTest
{
   private static final String DATABASE = "database";



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      QBackendModuleDispatcher.registerBackendModule(new DatabaseModule());
      DatabaseModule.tablesWithoutColumns.clear();
      DatabaseModule.tablesAsked.clear();
      DatabaseModule.unreachable = false;
      DatabaseModule.attempts = 0;
      DatabaseModule.instancesInContext.clear();
   }



   /*******************************************************************************
    ** Every core table on the memory backend: nothing to ask, the check passes.
    *******************************************************************************/
   @Test
   void testTablesThatAreNotInADatabaseAreNotLookedAt() throws QException
   {
      QInstance instance = new QInstance();
      instance.addBackend(new QBackendMetaData().withName(DATABASE).withBackendType(MemoryBackendModule.class));
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData().withName("anon").withType(QAuthenticationType.FULLY_ANONYMOUS));
      new AuditsMetaDataProvider().defineAll(instance, DATABASE, null);
      new DurableJobsMetaDataProvider().defineAll(instance, DATABASE, null);
      new HealthMetaDataProvider().defineAll(instance, DATABASE, null);
      assertThat(instance.getTable(AuditsMetaDataProvider.TABLE_NAME_AUDIT)).isNotNull();

      assertThatCode(() -> StandardDateColumnsCheck.verify(instance)).doesNotThrowAnyException();
   }



   /*******************************************************************************
    ** A database that has the columns: the check asks it, and passes.
    *******************************************************************************/
   @Test
   void testStartsWhenTheColumnsExist() throws QException
   {
      QInstance instance = defineInstanceOnTheDatabase();

      assertThatCode(() -> StandardDateColumnsCheck.verify(instance)).doesNotThrowAnyException();
      assertThat(DatabaseModule.tablesAsked).contains("audit", "auditDetail", "jobs_event", "jobs_log", "jobs_worker", "jobs_row_error", "jobs_upload");

      ////////////////////////////////////////////////////////////////////////////
      // only tables that gained a column are asked about, and only their new  //
      // fields: not jobs_job, and not a table the instance does not have      //
      ////////////////////////////////////////////////////////////////////////////
      assertThat(DatabaseModule.tablesAsked).doesNotContain("jobs_job", "auditTable", "health_check");
   }



   /*******************************************************************************
    ** A database that was not migrated: one refusal that names every missing
    ** column and the scripts that add them.
    *******************************************************************************/
   @Test
   void testRefusesToStartAndNamesEveryMissingColumn() throws QException
   {
      QInstance instance = defineInstanceOnTheDatabase();
      DatabaseModule.tablesWithoutColumns.addAll(Set.of("audit", "auditDetail", "jobs_event"));

      assertThatThrownBy(() -> StandardDateColumnsCheck.verify(instance))
         .isInstanceOf(QException.class)
         .hasMessageContaining("cannot start")
         .hasMessageContaining("audit.createDate")
         .hasMessageContaining("audit.modifyDate")
         .hasMessageContaining("auditDetail.createDate")
         .hasMessageContaining("auditDetail.modifyDate")
         .hasMessageContaining("jobs_event.modifyDate")
         .hasMessageContaining("docs/migration/standard-dates/postgresql.sql")
         .satisfies(e -> assertThat(e.getMessage()).doesNotContain("jobs_event.createDate", "jobs_log"));
   }



   /*******************************************************************************
    ** A database that cannot be asked is not a missing column: no refusal.
    *******************************************************************************/
   @Test
   void testADatabaseThatCannotBeAskedIsNotARefusal() throws QException
   {
      QInstance instance = defineInstanceOnTheDatabase();
      DatabaseModule.unreachable = true;

      QCollectingLogger collectingLogger = QLogger.activateCollectingLoggerForClass(StandardDateColumnsCheck.class);
      try
      {
         assertThatCode(() -> StandardDateColumnsCheck.verify(instance)).doesNotThrowAnyException();

         ///////////////////////////////////////////////////////////////////////////////
         // seven of its tables are on that backend: it is asked once, not once per  //
         // table (each attempt waits out a connection timeout), and one line says   //
         // that the check did not happen                                            //
         ///////////////////////////////////////////////////////////////////////////////
         assertThat(DatabaseModule.attempts).isEqualTo(1);
         assertThat(collectingLogger.getCollectedMessages()).hasSize(1);
         assertThat(collectingLogger.getCollectedMessages().get(0).getLevel()).isEqualTo(Level.WARN);
         assertThat(collectingLogger.getCollectedMessages().get(0).getMessage()).contains("SKIPPED", "could not be reached", "audits will be lost silently", DATABASE);
      }
      finally
      {
         QLogger.deactivateCollectingLoggerForClass(StandardDateColumnsCheck.class);
      }
   }



   /*******************************************************************************
    ** The check runs in the instance's own context (a backend keeps its
    ** connections per instance), also when the calling thread has none - as when
    ** an application starts - and leaves the caller's context as it was.
    *******************************************************************************/
   @Test
   void testTheBackendIsAskedInTheInstancesContext() throws QException
   {
      QInstance instance = defineInstanceOnTheDatabase();
      QContext.clear();

      StandardDateColumnsCheck.verify(instance);

      assertThat(DatabaseModule.instancesInContext).isNotEmpty().allMatch(inContext -> inContext == instance);
      assertThat(QContext.getQInstance()).isNull();
   }



   /*******************************************************************************
    ** A module's own tables are checked the same way, by the names it gives.
    *******************************************************************************/
   @Test
   void testAModulesOwnTables() throws QException
   {
      QInstance instance = defineInstanceOnTheDatabase();
      DatabaseModule.tablesWithoutColumns.add("jobs_job");

      assertThatThrownBy(() -> StandardDateColumnsCheck.verify(instance, Map.of("jobs_job", List.of("modifyDate"), "notInTheInstance", List.of("modifyDate"))))
         .hasMessageContaining("jobs_job.modifyDate")
         .satisfies(e -> assertThat(e.getMessage()).doesNotContain("notInTheInstance"));
   }



   /*******************************************************************************
    ** The audit and jobs tables, on a backend that has columns to ask about.
    *******************************************************************************/
   private static QInstance defineInstanceOnTheDatabase() throws QException
   {
      QInstance instance = new QInstance();
      instance.addBackend(new QBackendMetaData().withName(DATABASE).withBackendType(DatabaseModule.class));
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData().withName("anon").withType(QAuthenticationType.FULLY_ANONYMOUS));
      new AuditsMetaDataProvider().defineAll(instance, DATABASE, null);
      new DurableJobsMetaDataProvider().defineAll(instance, DATABASE, null);
      return (instance);
   }



   /*******************************************************************************
    ** A backend whose tables have columns: it answers which are missing.
    *******************************************************************************/
   public static class DatabaseModule implements QBackendModuleInterface
   {
      static final Set<String>  tablesWithoutColumns = new HashSet<>();
      static final List<String> tablesAsked          = new ArrayList<>();
      static final List<QInstance> instancesInContext = new ArrayList<>();
      static       boolean      unreachable          = false;
      static       int          attempts             = 0;



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public String getBackendType()
      {
         return ("standardDateColumnsCheckTestDatabase");
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<String> findMissingColumns(QBackendMetaData backend, QTableMetaData table, Collection<String> fieldNames) throws QException
      {
         attempts++;
         instancesInContext.add(QContext.getQInstance());
         if(unreachable)
         {
            throw (new QException("The database cannot be reached"));
         }

         tablesAsked.add(table.getName());
         return (tablesWithoutColumns.contains(table.getName()) ? fieldNames.stream().map(fieldName -> table.getName() + "." + fieldName).toList() : List.of());
      }
   }
}
