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

package com.kingsrook.qqq.backend.core.actions.dashboard.widgets;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetInput;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetOutput;
import com.kingsrook.qqq.backend.core.model.dashboard.widgets.CronUIWidgetData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static com.kingsrook.qqq.backend.core.instances.QInstanceValidatorTest.assertValidationFailureReasons;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for CronUIWidgetRenderer and its inner CronUIWidgetValidator.
 *******************************************************************************/
class CronUIWidgetRendererTest extends BaseTest
{

   ///////////////////////////////////////////////////////////////////////
   // A valid quartz cron expression: every day at midnight.            //
   ///////////////////////////////////////////////////////////////////////
   private static final String VALID_CRON   = "0 0 0 * * ?";
   private static final String INVALID_CRON = "not-a-cron";



   /*******************************************************************************
    ** render() with no cronExpression query param should produce null description
    ** and no error.
    *******************************************************************************/
   @Test
   void testRender_noCronExpression_nullDescription() throws QException
   {
      RenderWidgetInput input = buildInput();

      RenderWidgetOutput output = new CronUIWidgetRenderer().render(input);
      CronUIWidgetData   data   = (CronUIWidgetData) output.getWidgetData();

      assertNotNull(data);
      assertNull(data.getCronDescription());
      assertNull(data.getError());
   }



   /*******************************************************************************
    ** render() with a valid cron expression should produce a non-null description.
    *******************************************************************************/
   @Test
   void testRender_validCronExpression_producesDescription() throws QException
   {
      RenderWidgetInput input = buildInput();
      input.addQueryParam("cronExpression", VALID_CRON);

      RenderWidgetOutput output = new CronUIWidgetRenderer().render(input);
      CronUIWidgetData   data   = (CronUIWidgetData) output.getWidgetData();

      assertNotNull(data.getCronDescription());
      assertNull(data.getError());
   }



   /*******************************************************************************
    ** render() with an invalid cron expression should put the error into the data
    ** and leave description null.
    *******************************************************************************/
   @Test
   void testRender_invalidCronExpression_setsError() throws QException
   {
      RenderWidgetInput input = buildInput();
      input.addQueryParam("cronExpression", INVALID_CRON);

      RenderWidgetOutput output = new CronUIWidgetRenderer().render(input);
      CronUIWidgetData   data   = (CronUIWidgetData) output.getWidgetData();

      assertNull(data.getCronDescription());
      assertNotNull(data.getError());
   }



   /*******************************************************************************
    ** Validator should fail when cronExpressionFieldName is empty.
    *******************************************************************************/
   @Test
   void testValidator_missingCronExpressionFieldName_fails()
   {
      QInstance          qInstance = QContext.getQInstance();
      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest")
         .withDefaultValue("tableName", TestUtils.TABLE_NAME_PERSON)
         .withDefaultValue("cronExpressionFieldName", "");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertValidationFailureReasons(true, validator.getErrors(), "cronExpressionFieldName must be given");
   }



   /*******************************************************************************
    ** Validator should fail when tableName is empty.
    *******************************************************************************/
   @Test
   void testValidator_missingTableName_fails()
   {
      QInstance          qInstance = QContext.getQInstance();
      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest")
         .withDefaultValue("tableName", "")
         .withDefaultValue("cronExpressionFieldName", "myCronField");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertValidationFailureReasons(true, validator.getErrors(), "tableName must be given");
   }



   /*******************************************************************************
    ** Validator should fail when the table does not exist in the QInstance.
    *******************************************************************************/
   @Test
   void testValidator_unknownTable_fails()
   {
      QInstance          qInstance = QContext.getQInstance();
      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest")
         .withDefaultValue("tableName", "noSuchTable")
         .withDefaultValue("cronExpressionFieldName", "myCronField");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertValidationFailureReasons(true, validator.getErrors(), "Unrecognized table name: noSuchTable");
   }



   /*******************************************************************************
    ** Validator should fail when cronExpressionFieldName is not in the table.
    *******************************************************************************/
   @Test
   void testValidator_unknownCronExpressionField_fails()
   {
      QInstance qInstance = QContext.getQInstance();
      qInstance.addTable(new QTableMetaData()
         .withName("scheduledJobTable")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER)));

      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest")
         .withDefaultValue("tableName", "scheduledJobTable")
         .withDefaultValue("cronExpressionFieldName", "noSuchField");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertValidationFailureReasons(true, validator.getErrors(), "Unrecognized cronExpressionFieldName: noSuchField");
   }



   /*******************************************************************************
    ** Validator should fail when cronExpressionField is not of type STRING.
    *******************************************************************************/
   @Test
   void testValidator_nonStringCronExpressionField_fails()
   {
      QInstance qInstance = QContext.getQInstance();
      qInstance.addTable(new QTableMetaData()
         .withName("scheduledJobTable2")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("cronExprField", QFieldType.INTEGER)));

      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest2")
         .withDefaultValue("tableName", "scheduledJobTable2")
         .withDefaultValue("cronExpressionFieldName", "cronExprField");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertValidationFailureReasons(true, validator.getErrors(), "CronExpressionField must be of type: STRING");
   }



   /*******************************************************************************
    ** Validator should pass for a well-configured widget.
    *******************************************************************************/
   @Test
   void testValidator_validConfiguration_noErrors()
   {
      QInstance qInstance = QContext.getQInstance();
      qInstance.addTable(new QTableMetaData()
         .withName("scheduledJobTable3")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("cronExpression", QFieldType.STRING)));

      QInstanceValidator validator = new QInstanceValidator();

      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("cronTest3")
         .withDefaultValue("tableName", "scheduledJobTable3")
         .withDefaultValue("cronExpressionFieldName", "cronExpression");

      new CronUIWidgetRenderer.CronUIWidgetValidator().validate(widgetMetaData, qInstance, validator);

      assertTrue(validator.getErrors().isEmpty(), "Expected no validation errors but got: " + validator.getErrors());
   }



   /*******************************************************************************
    ** Build a minimal RenderWidgetInput wired to a CronUIWidgetRenderer widget
    ** that references the person table (from TestUtils).  Only the widget label
    ** and tableName/cronExpressionFieldName defaults matter for the render paths
    ** that do NOT look up a record by id.
    *******************************************************************************/
   private RenderWidgetInput buildInput()
   {
      QWidgetMetaData widgetMetaData = new QWidgetMetaData()
         .withName("myCronWidget")
         .withLabel("Cron Schedule")
         .withDefaultValue("tableName", TestUtils.TABLE_NAME_PERSON)
         .withDefaultValue("cronExpressionFieldName", "firstName");

      RenderWidgetInput input = new RenderWidgetInput();
      input.setWidgetMetaData(widgetMetaData);
      return (input);
   }

}
