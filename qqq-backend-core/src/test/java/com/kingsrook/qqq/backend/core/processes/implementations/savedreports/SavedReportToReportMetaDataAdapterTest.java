/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.kingsrook.qqq.backend.core.processes.implementations.savedreports;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.reporting.pivottable.PivotTableDefinition;
import com.kingsrook.qqq.backend.core.model.actions.reporting.pivottable.PivotTableFunction;
import com.kingsrook.qqq.backend.core.model.actions.reporting.pivottable.PivotTableGroupBy;
import com.kingsrook.qqq.backend.core.model.actions.reporting.pivottable.PivotTableValue;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportField;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportView;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.ReportType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.savedreports.ReportColumns;
import com.kingsrook.qqq.backend.core.model.savedreports.SavedReport;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for SavedReportToReportMetaDataAdapter.
 **
 ** Exercises the adapt() entry point and the static helper methods directly,
 ** covering field-resolution branches, label construction, pivot-table format
 ** selection, and the validation error paths.
 *******************************************************************************/
class SavedReportToReportMetaDataAdapterTest extends BaseTest
{

   /*******************************************************************************
    ** adapt() with a few simple own-table columns should produce one TABLE view
    ** whose columns list mirrors the visible columns in columnsJson.
    *******************************************************************************/
   @Test
   void testAdapt_simpleCsvColumns_producesTableView() throws QException
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("firstName").withIsVisible(true),
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("lastName").withIsVisible(true)
         ));

      SavedReport savedReport = new SavedReport()
         .withId(1)
         .withLabel("My Report")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()));

      QReportMetaData meta = new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.CSV);

      assertNotNull(meta);
      assertEquals("My Report", meta.getLabel());
      assertEquals(1, meta.getViews().size());

      QReportView view = meta.getViews().get(0);
      assertEquals(ReportType.TABLE, view.getType());
      assertTrue(view.getIncludeHeaderRow());
      assertThat(view.getColumns()).hasSize(2);
      assertEquals("firstName", view.getColumns().get(0).getName());
      assertEquals("lastName", view.getColumns().get(1).getName());
   }



   /*******************************************************************************
    ** adapt() should silently skip columns whose name starts with "__" (e.g.,
    ** "__checked__" is a UI-only selection marker the frontend passes through).
    *******************************************************************************/
   @Test
   void testAdapt_doubleUnderscorePrefixColumn_silentlySkipped() throws QException
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("__checked__").withIsVisible(true),
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));

      SavedReport savedReport = new SavedReport()
         .withId(2)
         .withLabel("Report")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()));

      QReportMetaData meta = new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.CSV);

      // only "id" survives — "__checked__" is silently dropped
      assertThat(meta.getViews().get(0).getColumns()).hasSize(1);
      assertEquals("id", meta.getViews().get(0).getColumns().get(0).getName());
   }



   /*******************************************************************************
    ** adapt() with a pivot table JSON and a format that supports native pivots
    ** should produce TWO views: TABLE + PIVOT.
    *******************************************************************************/
   @Test
   void testAdapt_pivotTableJson_nativeFormat_producesTwoViews() throws QException
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));

      PivotTableDefinition pivot = new PivotTableDefinition()
         .withRow(new PivotTableGroupBy().withFieldName("homeStateId"))
         .withValue(new PivotTableValue().withFieldName("id").withFunction(PivotTableFunction.COUNT));

      SavedReport savedReport = new SavedReport()
         .withId(3)
         .withLabel("Pivot Report")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()))
         .withPivotTableJson(JsonUtils.toJson(pivot));

      // XLSX supports native pivot tables
      QReportMetaData meta = new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.XLSX);

      assertThat(meta.getViews()).hasSize(2);
      assertEquals(ReportType.TABLE, meta.getViews().get(0).getType());
      assertEquals(ReportType.PIVOT, meta.getViews().get(1).getType());
   }



   /*******************************************************************************
    ** adapt() with a pivot that has NO rows and a non-native format (e.g., CSV)
    ** must throw QUserFacingException with a message about needing rows.
    *******************************************************************************/
   @Test
   void testAdapt_pivotWithNoRows_csvFormat_throwsUserFacingException()
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));

      PivotTableDefinition pivot = new PivotTableDefinition()
         // no rows added
         .withValue(new PivotTableValue().withFieldName("id").withFunction(PivotTableFunction.COUNT));

      SavedReport savedReport = new SavedReport()
         .withId(4)
         .withLabel("Bad Pivot")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()))
         .withPivotTableJson(JsonUtils.toJson(pivot));

      QException thrown = assertThrows(QException.class,
         () -> new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.CSV));

      assertThat(thrown).hasMessageContaining("pivot")
         .hasCauseInstanceOf(QUserFacingException.class);
      assertThat(thrown.getCause().getMessage()).contains("Pivot Rows");
   }



   /*******************************************************************************
    ** adapt() with a pivot that HAS columns on a non-native format must throw
    ** QUserFacingException because summary views don't support pivot columns.
    *******************************************************************************/
   @Test
   void testAdapt_pivotWithColumnsOnCsvFormat_throwsUserFacingException()
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));

      PivotTableDefinition pivot = new PivotTableDefinition()
         .withRow(new PivotTableGroupBy().withFieldName("homeStateId"))
         .withColumn(new PivotTableGroupBy().withFieldName("firstName"))   // columns not allowed for summary fallback
         .withValue(new PivotTableValue().withFieldName("id").withFunction(PivotTableFunction.COUNT));

      SavedReport savedReport = new SavedReport()
         .withId(5)
         .withLabel("Bad Pivot")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()))
         .withPivotTableJson(JsonUtils.toJson(pivot));

      QException thrown = assertThrows(QException.class,
         () -> new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.CSV));

      assertThat(thrown.getCause()).isInstanceOf(QUserFacingException.class);
      assertThat(thrown.getCause().getMessage()).contains("Pivot Columns");
   }



   /*******************************************************************************
    ** adapt() with inputFieldsJson present must throw IllegalStateException
    ** because input fields are not yet implemented.
    *******************************************************************************/
   @Test
   void testAdapt_inputFieldsJson_throwsIllegalState()
   {
      ReportColumns columns = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));

      SavedReport savedReport = new SavedReport()
         .withId(6)
         .withLabel("Report With Inputs")
         .withTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
         .withColumnsJson(JsonUtils.toJson(columns))
         .withQueryFilterJson(JsonUtils.toJson(new QQueryFilter()))
         .withInputFieldsJson("{\"fields\":[]}");

      QException thrown = assertThrows(QException.class,
         () -> new SavedReportToReportMetaDataAdapter().adapt(savedReport, ReportFormat.CSV));

      assertThat(thrown.getCause()).isInstanceOf(IllegalStateException.class);
      assertThat(thrown.getCause().getMessage()).contains("Input Fields");
   }



   /////////////////////////////////////////////////////////////////////////////
   // makeQReportField — static helper                                         //
   /////////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** makeQReportField() for a field that belongs to the primary table should use
    ** only the field's own label (no table prefix).
    *******************************************************************************/
   @Test
   void testMakeQReportField_ownTableField_usesFieldLabel()
   {
      QFieldMetaData field = new QFieldMetaData("firstName", QFieldType.STRING).withLabel("First Name");
      SavedReportToReportMetaDataAdapter.FieldAndJoinTable fat = new SavedReportToReportMetaDataAdapter.FieldAndJoinTable(field, null);

      QReportField reportField = SavedReportToReportMetaDataAdapter.makeQReportField("firstName", fat);

      assertEquals("firstName", reportField.getName());
      assertEquals("First Name", reportField.getLabel());
      assertEquals(QFieldType.STRING, reportField.getType());
   }



   /*******************************************************************************
    ** makeQReportField() for a join-table field should prefix the label with
    ** "JoinTableLabel: FieldLabel".
    *******************************************************************************/
   @Test
   void testMakeQReportField_joinTableField_prefixesLabelWithJoinTableLabel()
   {
      QFieldMetaData field     = new QFieldMetaData("name", QFieldType.STRING).withLabel("Name");
      QTableMetaData joinTable = new QTableMetaData().withName("shape").withLabel("Shape");
      SavedReportToReportMetaDataAdapter.FieldAndJoinTable fat = new SavedReportToReportMetaDataAdapter.FieldAndJoinTable(field, joinTable);

      QReportField reportField = SavedReportToReportMetaDataAdapter.makeQReportField("shape.name", fat);

      assertEquals("shape.name", reportField.getName());
      assertEquals("Shape: Name", reportField.getLabel());
   }



   /*******************************************************************************
    ** makeQReportField() for a field with a possibleValueSourceName should set
    ** showPossibleValueLabel = true.
    *******************************************************************************/
   @Test
   void testMakeQReportField_fieldWithPossibleValueSource_setsShowPossibleValueLabel()
   {
      QFieldMetaData field = new QFieldMetaData("homeStateId", QFieldType.INTEGER)
         .withLabel("Home State")
         .withPossibleValueSourceName("state");
      SavedReportToReportMetaDataAdapter.FieldAndJoinTable fat = new SavedReportToReportMetaDataAdapter.FieldAndJoinTable(field, null);

      QReportField reportField = SavedReportToReportMetaDataAdapter.makeQReportField("homeStateId", fat);

      assertTrue(reportField.getShowPossibleValueLabel());
   }



   /////////////////////////////////////////////////////////////////////////////
   // Static JSON deserialization helpers                                      //
   /////////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** getQQueryFilter() should round-trip a QQueryFilter through JSON.
    *******************************************************************************/
   @Test
   void testGetQQueryFilter_validJson_returnsFilter() throws Exception
   {
      QQueryFilter original = new QQueryFilter();
      String       json     = JsonUtils.toJson(original);

      QQueryFilter result = SavedReportToReportMetaDataAdapter.getQQueryFilter(json);

      assertNotNull(result);
   }



   /*******************************************************************************
    ** getReportColumns() should deserialize a ReportColumns JSON.
    *******************************************************************************/
   @Test
   void testGetReportColumns_validJson_returnsColumns() throws Exception
   {
      ReportColumns original = new ReportColumns()
         .withColumns(List.of(
            new com.kingsrook.qqq.backend.core.model.savedreports.ReportColumn().withName("id").withIsVisible(true)
         ));
      String json = JsonUtils.toJson(original);

      ReportColumns result = SavedReportToReportMetaDataAdapter.getReportColumns(json);

      assertNotNull(result);
      assertThat(result.getColumns()).hasSize(1);
   }



   /*******************************************************************************
    ** getPivotTableDefinition() should deserialize a PivotTableDefinition JSON.
    *******************************************************************************/
   @Test
   void testGetPivotTableDefinition_validJson_returnsDefinition() throws Exception
   {
      PivotTableDefinition original = new PivotTableDefinition()
         .withRow(new PivotTableGroupBy().withFieldName("id"))
         .withValue(new PivotTableValue().withFieldName("id").withFunction(PivotTableFunction.COUNT));
      String json = JsonUtils.toJson(original);

      PivotTableDefinition result = SavedReportToReportMetaDataAdapter.getPivotTableDefinition(json);

      assertNotNull(result);
      assertThat(result.getRows()).hasSize(1);
      assertThat(result.getValues()).hasSize(1);
   }

}
