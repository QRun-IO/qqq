/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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


package com.kingsrook.qqq.backend.core.model.savedreports;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QFieldSection;
import com.kingsrook.qqq.backend.core.model.metadata.tables.TablesPossibleValueSourceMetaDataProvider;
import com.kingsrook.qqq.backend.core.processes.implementations.savedreports.RenderSavedReportMetaDataProducer;
import com.kingsrook.qqq.backend.core.processes.implementations.savedreports.RunScheduledReportMetaDataProducer;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit test for SavedReportsMetaDataProvider: what defineAll produces by
 ** default, and without scheduled reports.
 *******************************************************************************/
class SavedReportsMetaDataProviderTest extends BaseTest
{
   private static final List<String> SCHEDULED_REPORT_WIDGETS = List.of(
      SavedReportsMetaDataProvider.SAVED_REPORT_JOIN_SCHEDULED_REPORT,
      SavedReportsMetaDataProvider.SCHEDULED_REPORT_VALUES_WIDGET,
      SavedReportsMetaDataProvider.SCHEDULED_REPORT_CRON_WIDGET);



   /*******************************************************************************
    ** The default is unchanged: scheduled reports are defined with the rest.
    *******************************************************************************/
   @Test
   void testScheduledReportsAreDefinedByDefault() throws QException
   {
      SavedReportsMetaDataProvider provider = new SavedReportsMetaDataProvider();
      assertThat(provider.getIsScheduledReportEnabled()).isTrue();

      QInstance instance = TestUtils.defineInstance();
      provider.defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, TestUtils.MEMORY_BACKEND_NAME, null);

      assertEverythingButScheduledReports(instance);
      assertThat(instance.getTable(ScheduledReport.TABLE_NAME)).isNotNull();
      assertThat(instance.getJoin(SavedReportsMetaDataProvider.SAVED_REPORT_JOIN_SCHEDULED_REPORT)).isNotNull();
      assertThat(instance.getProcess(ScheduledReportSyncToScheduledJobProcess.NAME)).isNotNull();
      assertThat(instance.getProcess(RunScheduledReportMetaDataProducer.NAME)).isNotNull();
      for(String widget : SCHEDULED_REPORT_WIDGETS)
      {
         assertThat(instance.getWidget(widget)).as(widget).isNotNull();
      }
      assertThat(sectionNames(instance)).containsExactly("identity", "filtersAndColumns", "pivotTable", "schedule", "data", "hidden", "dates");
   }



   /*******************************************************************************
    ** Without scheduled reports: none of their table, join, processes or widgets,
    ** no section on the saved report that would name a missing widget, everything
    ** else as by default, and an instance that validates with no scheduled job
    ** tables defined.
    *******************************************************************************/
   @Test
   void testScheduledReportsCanBeLeftOut() throws Exception
   {
      SavedReportsMetaDataProvider provider = new SavedReportsMetaDataProvider().withIsScheduledReportEnabled(false);
      assertThat(provider.getIsScheduledReportEnabled()).isFalse();

      QInstance instance = TestUtils.defineInstance();
      provider.defineAll(instance, TestUtils.MEMORY_BACKEND_NAME, TestUtils.MEMORY_BACKEND_NAME, null);

      assertEverythingButScheduledReports(instance);
      assertThat(instance.getTable(ScheduledReport.TABLE_NAME)).isNull();
      assertThat(instance.getJoin(SavedReportsMetaDataProvider.SAVED_REPORT_JOIN_SCHEDULED_REPORT)).isNull();
      assertThat(instance.getProcess(ScheduledReportSyncToScheduledJobProcess.NAME)).isNull();
      assertThat(instance.getProcess(RunScheduledReportMetaDataProducer.NAME)).isNull();
      for(String widget : SCHEDULED_REPORT_WIDGETS)
      {
         assertThat(instance.getWidget(widget)).as(widget).isNull();
      }
      assertThat(sectionNames(instance)).containsExactly("identity", "filtersAndColumns", "pivotTable", "data", "hidden", "dates");

      /////////////////////////////////////////////////////////////////////////////
      // the saved report's tableName field names the tables possible value      //
      // source, which an application defines; nothing else has to be added      //
      /////////////////////////////////////////////////////////////////////////////
      instance.addPossibleValueSource(TablesPossibleValueSourceMetaDataProvider.defineTablesPossibleValueSource(instance));
      new QInstanceValidator().validate(instance);
   }



   /*******************************************************************************
    ** The setter and the fluent setter agree.
    *******************************************************************************/
   @Test
   void testSetter()
   {
      SavedReportsMetaDataProvider provider = new SavedReportsMetaDataProvider();
      provider.setIsScheduledReportEnabled(false);
      assertThat(provider.getIsScheduledReportEnabled()).isFalse();
      assertThat(provider.withIsScheduledReportEnabled(true).getIsScheduledReportEnabled()).isTrue();
   }



   /*******************************************************************************
    ** Saved reports, sharing, rendered reports, report storage and on-demand
    ** rendering, which do not depend on scheduled reports.
    *******************************************************************************/
   private static void assertEverythingButScheduledReports(QInstance instance)
   {
      assertThat(instance.getTable(SavedReport.TABLE_NAME)).isNotNull();
      assertThat(instance.getTable(SharedSavedReport.TABLE_NAME)).isNotNull();
      assertThat(instance.getTable(RenderedReport.TABLE_NAME)).isNotNull();
      assertThat(instance.getTable(SavedReportsMetaDataProvider.REPORT_STORAGE_TABLE_NAME)).isNotNull();
      assertThat(instance.getJoin(SavedReportsMetaDataProvider.SHARED_SAVED_REPORT_JOIN_SAVED_REPORT)).isNotNull();
      assertThat(instance.getProcess(RenderSavedReportMetaDataProducer.NAME)).isNotNull();
      assertThat(instance.getWidget(SavedReportsMetaDataProvider.RENDER_REPORT_PROCESS_VALUES_WIDGET)).isNotNull();
      assertThat(instance.getWidget("reportSetupWidget")).isNotNull();
      assertThat(instance.getWidget("pivotTableSetupWidget")).isNotNull();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<String> sectionNames(QInstance instance)
   {
      return (instance.getTable(SavedReport.TABLE_NAME).getSections().stream().map(QFieldSection::getName).toList());
   }
}
