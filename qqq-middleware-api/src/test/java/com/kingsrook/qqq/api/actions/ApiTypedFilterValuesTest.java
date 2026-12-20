/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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


package com.kingsrook.qqq.api.actions;


import java.io.Serializable;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.api.BaseTest;
import com.kingsrook.qqq.api.TestUtils;
import com.kingsrook.qqq.api.javalin.QBadRequestException;
import com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaDataContainer;
import com.kingsrook.qqq.api.model.metadata.fields.ApiFieldMetaData;
import com.kingsrook.qqq.api.model.metadata.fields.ApiFieldMetaDataContainer;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Query-filter values that can't be read as their field's type are a bad
 ** request (HTTP 400), not a backend failure (#890).
 *******************************************************************************/
class ApiTypedFilterValuesTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void seed() throws Exception
   {
      GetTableApiFieldsAction.clearCaches();
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON).withField(apiField(new QFieldMetaData("isActive", QFieldType.BOOLEAN).withLabel("Is Active")))
         .withField(apiField(new QFieldMetaData("measuredAt", QFieldType.DATE_TIME).withLabel("Measured At")))
         .withField(apiField(new QFieldMetaData("weight", QFieldType.DECIMAL).withLabel("Weight")));
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON).withRecords(List.of(
         new QRecord().withValue("id", 1).withValue("firstName", "Ada").withValue("noOfShoes", 2).withValue("weight", 1.5).withValue("isActive", true)
            .withValue("birthDate", "1990-01-01").withValue("measuredAt", "2024-01-01T00:00:00Z"),
         new QRecord().withValue("id", 2).withValue("firstName", "Bea").withValue("noOfShoes", 4).withValue("weight", 3.5).withValue("isActive", false)
            .withValue("birthDate", "2000-01-01").withValue("measuredAt", "2024-06-01T00:00:00Z"))));
   }



   /*******************************************************************************
    ** a field added to the (already enriched) test instance, exposed in the api
    *******************************************************************************/
   private static QFieldMetaData apiField(QFieldMetaData field)
   {
      return (field.withSupplementalMetaData(new ApiFieldMetaDataContainer().withApiFieldMetaData(TestUtils.API_NAME,
         new ApiFieldMetaData().withInitialVersion(TestUtils.V2022_Q4))));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void clearCaches()
   {
      GetTableApiFieldsAction.clearCaches();
   }



   /*******************************************************************************
    ** invalid operands, for every typed field kind and comparison / BETWEEN / IN
    *******************************************************************************/
   @Test
   void testInvalidTypedOperandsAreBadRequests()
   {
      assertBadRequest("measuredAt", ">=not-a-timestamp", "date-time");
      assertBadRequest("measuredAt", "BETWEEN 2024-01-01T00:00:00Z,nope", "date-time");
      assertBadRequest("birthDay", "2024-13-45", "date");
      assertBadRequest("birthDay", "IN 1990-01-01,yesterday", "date");
      assertBadRequest("noOfShoes", "abc", "whole number");
      assertBadRequest("noOfShoes", "IN 1,2,x", "whole number");
      assertBadRequest("noOfShoes", "!=1.5", "whole number");
      assertBadRequest("weight", "<cheap", "number");
      assertBadRequest("weight", "BETWEEN 1,many", "number");
      assertBadRequest("isActive", "maybe", "boolean");
      assertBadRequest("isActive", "IN true,sometimes", "boolean");
   }



   /*******************************************************************************
    ** valid typed operands, LIKE patterns and EMPTY keep working
    *******************************************************************************/
   @Test
   void testValidTypedOperandsStillWork() throws Exception
   {
      assertEquals(1, count(Map.of("measuredAt", List.of("<2024-03-01T00:00:00Z"))));
      assertEquals(2, count(Map.of("measuredAt", List.of("BETWEEN 2023-01-01T00:00:00Z,2025-01-01T00:00:00Z"))));
      assertEquals(1, count(Map.of("birthDay", List.of("1990-01-01"))));
      assertEquals(2, count(Map.of("noOfShoes", List.of("IN 2,4"))));
      assertEquals(1, count(Map.of("noOfShoes", List.of(">=3"))));
      assertEquals(1, count(Map.of("weight", List.of("<2"))));
      assertEquals(1, count(Map.of("isActive", List.of("true"))));
      assertEquals(1, count(Map.of("isActive", List.of("FALSE"))));
      assertEquals(2, count(Map.of("noOfShoes", List.of("!EMPTY"))));
      assertEquals(1, count(Map.of("firstName", List.of("LIKE A%"))));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void assertBadRequest(String field, String value, String expectedType)
   {
      QBadRequestException e = assertThrows(QBadRequestException.class, () -> count(Map.of(field, List.of(value))), field + "=" + value);
      assertThat(e.getMessage()).contains("for field " + field).contains("expected a " + expectedType);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private int count(Map<String, List<String>> parameters) throws Exception
   {
      Map<String, Serializable> result = ApiImplementation.query(ApiInstanceMetaDataContainer.of(QContext.getQInstance())
         .getApiInstanceMetaData(TestUtils.API_NAME), TestUtils.CURRENT_API_VERSION, TestUtils.TABLE_NAME_PERSON, parameters);
      return (((List<?>) result.get("records")).size());
   }
}
