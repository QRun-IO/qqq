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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.query.VirtualFieldValueProviderInterface;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.collections.MapBuilder;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.TableVariant;
import io.javalin.http.ContentType;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.eclipse.jetty.http.HttpStatus;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for TableQuerySpecV1
 *******************************************************************************/
class TableQuerySpecV1Test extends SpecTestBase
{

   /*******************************************************************************
    ** Provider values survive HTTP serialization, while hidden providers never run.
    *******************************************************************************/
   @Test
   void returnsProviderValues()
   {
      HttpValueProvider.calls.set(0);
      QVirtualFieldMetaData field = new QVirtualFieldMetaData("provided", QFieldType.STRING).withLabel("Provided")
         .withIsQuerySelectable(true).withValueProvider(new QCodeReference(HttpValueProvider.class));
      serverQInstance.getTable("person").withVirtualField(field);
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("id", QCriteriaOperator.EQUALS, 1)))))
         .asString();
      assertEquals(200, response.getStatus());
      JSONObject record = JsonUtils.toJSONObject(response.getBody()).getJSONArray("records").getJSONObject(0);
      assertEquals("record-1", record.getJSONObject("values").getString("provided"));
      assertEquals("record-1", record.getJSONObject("displayValues").getString("provided"));
      // The second query resolves the partner-person possible-value label.
      assertEquals(2, HttpValueProvider.calls.get());

      field.setIsHidden(true);
      response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("id", QCriteriaOperator.EQUALS, 1)))))
         .asString();
      assertEquals(200, response.getStatus());
      record = JsonUtils.toJSONObject(response.getBody()).getJSONArray("records").getJSONObject(0);
      assertFalse(record.getJSONObject("values").has("provided"));
      assertFalse(record.getJSONObject("displayValues").has("provided"));
      assertEquals(2, HttpValueProvider.calls.get());
   }



   /*******************************************************************************
    ** Count provider execution on the HTTP request thread.
    *******************************************************************************/
   public static class HttpValueProvider implements VirtualFieldValueProviderInterface
   {
      private static final AtomicInteger calls = new AtomicInteger();

      @Override
      public void fill(QTableMetaData table, String fieldName, List<QRecord> records, QueryInput input)
      {
         calls.incrementAndGet();
         for(QRecord record : records)
         {
            record.setValue(fieldName, "record-" + record.getValue(table.getPrimaryKeyField()));
         }
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new TableQuerySpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void test()
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("lastName", QCriteriaOperator.EQUALS, "Kelkhoff")))))
         .asString();

      assertEquals(200, response.getStatus());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      JSONArray  records    = jsonObject.getJSONArray("records");
      assertThat(records.length()).isGreaterThanOrEqualTo(1);

      JSONObject record = records.getJSONObject(0);
      assertThat(record.getString("recordLabel")).contains("Kelkhoff");
      assertThat(record.getString("tableName")).isEqualTo("person");
      assertThat(record.getJSONObject("values").getString("lastName")).isEqualTo("Kelkhoff");
      assertThat(record.getJSONObject("displayValues").getString("lastName")).isEqualTo("Kelkhoff");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testJoin()
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of(
            "filter", new QQueryFilter(new QFilterCriteria("lastName", QCriteriaOperator.EQUALS, "Kelkhoff")),
            "joins", List.of(MapBuilder.of(
               "joinTable", TestUtils.TABLE_NAME_PET,
               "select", true,
               "type", "LEFT",
               "alias", null,
               "joinName", null,
               "baseTableOrAlias", null
            ))
         )))
         .asString();

      assertEquals(200, response.getStatus());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      JSONArray  records    = jsonObject.getJSONArray("records");
      assertThat(records.length()).isGreaterThanOrEqualTo(3);

      JSONObject record = records.getJSONObject(0);
      assertThat(record.getString("recordLabel")).contains("Kelkhoff");
      assertThat(record.getString("tableName")).isEqualTo("person");
      assertThat(record.getJSONObject("values").getString("lastName")).isEqualTo("Kelkhoff");
      assertThat(record.getJSONObject("displayValues").getString("lastName")).isEqualTo("Kelkhoff");
      assertThat(record.getJSONObject("displayValues").getString("pet.name")).isIn(List.of("Chester", "Lucy"));
   }



   /*******************************************************************************
    ** A criterion's options are read: CASE_INSENSITIVE makes CONTAINS match
    ** regardless of case on H2 (case-sensitive without it); an unknown option is
    ** a 400 (#1358).
    *******************************************************************************/
   @Test
   void testCaseInsensitiveOption()
   {
      String criterion = """
         {"filter":{"criteria":[{"fieldName":"lastName","operator":"CONTAINS","values":["kelk"]%s}]}}""";

      HttpResponse<String> without = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType()).body(criterion.formatted("")).asString();
      assertEquals(200, without.getStatus(), without.getBody());
      assertEquals(0, JsonUtils.toJSONObject(without.getBody()).getJSONArray("records").length());

      HttpResponse<String> with = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType()).body(criterion.formatted(",\"options\":[\"CASE_INSENSITIVE\"]")).asString();
      assertEquals(200, with.getStatus(), with.getBody());
      assertThat(JsonUtils.toJSONObject(with.getBody()).getJSONArray("records").length()).isGreaterThan(0);

      HttpResponse<String> unknown = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType()).body(criterion.formatted(",\"options\":[\"SHOUTY\"]")).asString();
      assertEquals(400, unknown.getStatus(), unknown.getBody());
      assertThat(unknown.getBody()).contains("SHOUTY");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testNoRecordsFound()
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("lastName", QCriteriaOperator.EQUALS, "Unkelkhoff")))))
         .asString();

      assertEquals(200, response.getStatus());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      JSONArray  records    = jsonObject.getJSONArray("records");
      assertThat(records.length()).isZero();
   }



   /*******************************************************************************
    ** test the table-level meta-data endpoint for a non-real name
    **
    *******************************************************************************/
   @Test
   public void testTableNotFound()
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/notAnActualTable/query").asString();

      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // expect a non-existing table to 403, the same as one that does exist but that you don't have permission to //
      // to kinda hide from someone what is or isn't a real table (as a security thing i guess)                    //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////
      assertEquals(HttpStatus.FORBIDDEN_403, response.getStatus());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      assertEquals(java.util.Set.of("error", "code", "message", "traceId"), jsonObject.keySet(), "Error body keys");
      String error = jsonObject.getString("error");
      assertThat(error).contains("Permission denied");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testPostingTableVariant() throws QException
   {
      ////////////////////////////////////
      // insert our two variant options //
      ////////////////////////////////////
      QContext.init(TestUtils.defineInstance(), new QSystemUserSession());
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_MEMORY_VARIANT_OPTIONS).withRecords(List.of(
         new QRecord().withValue("id", 1).withValue("name", "People"),
         new QRecord().withValue("id", 2).withValue("name", "Planets")
      )));

      ////////////////////////////////////////
      // insert some data into each variant //
      ////////////////////////////////////////
      QContext.getQSession().setBackendVariants(Map.of(TestUtils.TABLE_NAME_MEMORY_VARIANT_OPTIONS, 1));
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_MEMORY_VARIANT_DATA).withRecords(List.of(
         new QRecord().withValue("name", "Tom"),
         new QRecord().withValue("name", "Sally")
      )));

      QContext.getQSession().setBackendVariants(Map.of(TestUtils.TABLE_NAME_MEMORY_VARIANT_OPTIONS, 2));
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_MEMORY_VARIANT_DATA).withRecords(List.of(
         new QRecord().withValue("name", "Mars"),
         new QRecord().withValue("name", "Jupiter"),
         new QRecord().withValue("name", "Saturn")
      )));

      //////////////////////////////////////////
      // query with no variant - expect error //
      //////////////////////////////////////////
      String url = getBaseUrlAndPath() + "/table/" + TestUtils.TABLE_NAME_MEMORY_VARIANT_DATA + "/query";
      HttpResponse<String> response = Unirest.post(url)
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of()))
         .asString();
      assertEquals(500, response.getStatus());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      assertEquals("Could not find Backend Variant information in session under key 'memoryVariantOptions' for Backend 'memoryWithVariants'", jsonObject.getString("error"));

      //////////////////////////////
      // query for people variant //
      //////////////////////////////
      response = Unirest.post(url)
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("tableVariant", new TableVariant().withType("memoryVariantOptions").withId("1"))))
         .asString();

      assertEquals(200, response.getStatus());
      jsonObject = JsonUtils.toJSONObject(response.getBody());
      JSONArray records = jsonObject.getJSONArray("records");
      assertThat(records.length()).isEqualTo(2);
      JSONObject record = records.getJSONObject(0);
      assertThat(record.getJSONObject("values").getString("name")).isEqualTo("Tom");

      ///////////////////////////////
      // query for planets variant //
      ///////////////////////////////
      response = Unirest.post(url)
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("tableVariant", new TableVariant().withType("memoryVariantOptions").withId("2"))))
         .asString();

      assertEquals(200, response.getStatus());
      jsonObject = JsonUtils.toJSONObject(response.getBody());
      records = jsonObject.getJSONArray("records");
      assertThat(records.length()).isEqualTo(3);
      record = records.getJSONObject(0);
      assertThat(record.getJSONObject("values").getString("name")).isEqualTo("Mars");

      ///////////////////////////////////////////////
      // query with unknown variant - expect error //
      ///////////////////////////////////////////////
      response = Unirest.post(url)
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("tableVariant", new TableVariant().withType("memoryVariantOptions").withId("3"))))
         .asString();
      assertEquals(500, response.getStatus());
      jsonObject = JsonUtils.toJSONObject(response.getBody());
      assertEquals("Could not find Backend Variant in table memoryVariantOptions with id '3'", jsonObject.getString("error"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testPersonalizedTable()
   {
      Supplier<JSONArray> request = () ->
      {
         HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
            .contentType(ContentType.APPLICATION_JSON.getMimeType())
            .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("firstName", QCriteriaOperator.EQUALS, "Darin")))))
            .asString();
         assertEquals(200, response.getStatus());
         JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
         JSONArray  records    = jsonObject.getJSONArray("records");
         return (records);
      };

      /////////////////////////////////////////////////////////////////////////////////////////////
      // first make sure that a query (without the personalizer active) DOES include create date //
      /////////////////////////////////////////////////////////////////////////////////////////////
      {
         JSONArray records = request.get();
         assertThat(records.length()).isGreaterThan(0);
         assertTrue(records.getJSONObject(0).getJSONObject("values").has("createDate"));
         assertTrue(records.getJSONObject(0).getJSONObject("displayValues").has("createDate"));
      }

      //////////////////////////////////////////////////////////////////////////////////////////
      // now repeat the query with the personalizer active - create date should NOT come back //
      //////////////////////////////////////////////////////////////////////////////////////////
      try
      {
         TestUtils.TablePersonalizer.register(serverQInstance);

         JSONArray records = request.get();
         assertThat(records.length()).isGreaterThan(0);
         assertFalse(records.getJSONObject(0).getJSONObject("values").has("createDate"));
         assertFalse(records.getJSONObject(0).getJSONObject("displayValues").has("createDate"));

         ///////////////////////////////////////////////
         // try to query by create date - should fail //
         ///////////////////////////////////////////////
         HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
            .contentType(ContentType.APPLICATION_JSON.getMimeType())
            .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter(new QFilterCriteria("createDate", QCriteriaOperator.IS_NOT_BLANK)))))
            .asString();
         assertEquals(400, response.getStatus());
         JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
         assertEquals("Query Filter contained 1 unrecognized field name: createDate", jsonObject.getString("error"));
      }
      finally
      {
         TestUtils.TablePersonalizer.unregister(serverQInstance);
      }
   }



   /*******************************************************************************
    ** Sorting by a field the table does not have is a 400, not a 500 (#1363).
    *******************************************************************************/
   @Test
   void testOrderByUnknownFieldIsBadRequest()
   {
      HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
         .contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter().withOrderBy(new QFilterOrderBy("nosuchfield")))))
         .asString();
      assertEquals(400, response.getStatus(), response.getBody());
      JSONObject jsonObject = JsonUtils.toJSONObject(response.getBody());
      assertEquals("Query Filter contained 1 unrecognized field name: nosuchfield", jsonObject.getString("error"));
      assertEquals("BAD_REQUEST", jsonObject.getString("code"));
   }



   /*******************************************************************************
    ** A table without the TABLE_QUERY capability cannot be queried (#546).
    *******************************************************************************/
   @Test
   void testQueryCapabilityDisabled()
   {
      serverQInstance.getTable("person").withoutCapability(Capability.TABLE_QUERY);
      try
      {
         HttpResponse<String> response = Unirest.post(getBaseUrlAndPath() + "/table/person/query")
            .contentType(ContentType.APPLICATION_JSON.getMimeType())
            .body(JsonUtils.toJson(Map.of("filter", new QQueryFilter())))
            .asString();
         assertEquals(HttpStatus.FORBIDDEN_403, response.getStatus(), response.getBody());
         assertFalse(response.getBody().contains("firstName"));
      }
      finally
      {
         serverQInstance.getTable("person").withCapability(Capability.TABLE_QUERY);
      }
   }
}
