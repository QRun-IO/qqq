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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import io.javalin.http.ContentType;
import kong.unirest.HttpResponse;
import kong.unirest.MultipartBody;
import kong.unirest.Unirest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A write that arrives over HTTP reaches a table customizer as the same
 ** write made in Java does: every value of a record a person sent is of the
 ** type of its field, the primary key first.
 **
 ** The primary key of an update comes from the request's path, so it is text;
 ** every value of a form body is text. A customizer here does what
 ** applications' customizers do: it looks its stored record up, in the map
 ** core offers for that ({@link TableCustomizerInterface#oldRecordListToMap}),
 ** by the key of the record it was handed. With an INTEGER or a LONG key that
 ** lookup missed for every write made over HTTP, and found the record for the
 ** same write made in Java.
 *******************************************************************************/
class TableWriteTypedValuesSpecV1Test extends SpecTestBase
{
   private static final String INTEGER_KEY = "typedIntegerKey";
   private static final String LONG_KEY    = "typedLongKey";
   private static final String TEXT_KEY    = "typedTextKey";

   private static final List<Seen> SEEN = new CopyOnWriteArrayList<>();



   /*******************************************************************************
    ** What a customizer was handed for one record.
    **
    ** @param action insert or update
    ** @param values the record's values
    ** @param foundStored whether the stored record was found by the record's key
    *******************************************************************************/
   private record Seen(String action, Map<String, Serializable> values, boolean foundStored)
   {
      /***************************************************************************
       ** The class of one value.
       ***************************************************************************/
      Class<?> typeOf(String fieldName)
      {
         return (values.get(fieldName) == null ? null : values.get(fieldName).getClass());
      }
   }



   /*******************************************************************************
    ** Records what it is handed, and looks the stored record up by the key of
    ** the record it was handed - as an application's customizer does.
    *******************************************************************************/
   public static class Recorder implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         records.forEach(record -> SEEN.add(new Seen("insert", new LinkedHashMap<>(record.getValues()), false)));
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         Map<Serializable, QRecord> stored = oldRecordListToMap("id", oldRecordList).orElse(Map.of());
         records.forEach(record -> SEEN.add(new Seen("update", new LinkedHashMap<>(record.getValues()), stored.get(record.getValue("id")) != null)));
         return (records);
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new TableUpdateSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return (List.of(new TableInsertSpecV1()));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The standard instance, with three tables that differ only in the type
    ** of their primary key.
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      qInstance.addTable(table(INTEGER_KEY, QFieldType.INTEGER));
      qInstance.addTable(table(LONG_KEY, QFieldType.LONG));
      qInstance.addTable(table(TEXT_KEY, QFieldType.STRING));
      return (qInstance);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static QTableMetaData table(String name, QFieldType keyType)
   {
      QCodeReference recorder = new QCodeReference(Recorder.class);
      return (new QTableMetaData()
         .withName(name)
         .withLabel(name)
         .withBackendName(TestUtils.BACKEND_NAME_MEMORY)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", keyType).withLabel("Id"))
         .withField(new QFieldMetaData("name", QFieldType.STRING).withLabel("Name"))
         .withField(new QFieldMetaData("quantity", QFieldType.INTEGER).withLabel("Quantity"))
         .withField(new QFieldMetaData("price", QFieldType.DECIMAL).withLabel("Price"))
         .withField(new QFieldMetaData("active", QFieldType.BOOLEAN).withLabel("Active"))
         .withField(new QFieldMetaData("dueDate", QFieldType.DATE).withLabel("Due Date"))
         .withField(new QFieldMetaData("startsAt", QFieldType.TIME).withLabel("Starts At"))
         .withField(new QFieldMetaData("seenAt", QFieldType.DATE_TIME).withLabel("Seen At"))
         .withField(new QFieldMetaData("serial", QFieldType.LONG).withLabel("Serial"))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withLabel("Modify Date").withBehavior(DynamicDefaultValueBehavior.MODIFY_DATE))
         .withRecordVersionField("modifyDate")
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, recorder)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, recorder));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @BeforeEach
   void forgetWhatWasSeen()
   {
      SEEN.clear();
   }



   /*******************************************************************************
    ** With an INTEGER and with a LONG key: the customizer is handed the key as
    ** the type of the key field, finds its stored record by it, and the change
    ** is stored with every other value kept.
    *******************************************************************************/
   @Test
   void aPreUpdateCustomizerSeesTheKeyAsItsFieldsTypeAndFindsTheStoredRecord() throws Exception
   {
      aPreUpdateCustomizerSeesTheKeyAsItsFieldsTypeAndFindsTheStoredRecord(INTEGER_KEY, 41);
      aPreUpdateCustomizerSeesTheKeyAsItsFieldsTypeAndFindsTheStoredRecord(LONG_KEY, 41L);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void aPreUpdateCustomizerSeesTheKeyAsItsFieldsTypeAndFindsTheStoredRecord(String tableName, Serializable key) throws Exception
   {
      Serializable id = seed(tableName, key);

      HttpResponse<String> response = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/" + id)
         .multiPartContent().field("quantity", "7").asString();
      assertThat(response.getStatus()).as(response.getBody()).isEqualTo(200);

      Seen seen = lastSeen("update");
      assertThat(seen.typeOf("id")).as("the key, from the path").isEqualTo(tableName.equals(INTEGER_KEY) ? Integer.class : Long.class);
      assertThat(seen.values().get("id")).isEqualTo(id);
      assertThat(seen.foundStored()).as("the stored record is found by the key of the record handed over").isTrue();
      assertThat(seen.typeOf("quantity")).isEqualTo(Integer.class);

      QRecord stored = stored(tableName, id);
      assertThat(stored.getValueInteger("quantity")).isEqualTo(7);
      assertThat(stored.getValueString("name")).isEqualTo("Widget");
      assertThat(stored.getValueBigDecimal("price")).isEqualByComparingTo("19.99");
      assertThat(stored.getValueBoolean("active")).isTrue();
   }



   /*******************************************************************************
    ** A partial update with the version that was read is stored; a second one
    ** from the same, now stale, version is refused with 409 and stores nothing.
    *******************************************************************************/
   @Test
   void aPartialUpdateFromTheVersionReadIsStoredAndOneFromAStaleVersionIsRefused() throws Exception
   {
      aPartialUpdateFromTheVersionReadIsStoredAndOneFromAStaleVersionIsRefused(INTEGER_KEY, 41);
      aPartialUpdateFromTheVersionReadIsStoredAndOneFromAStaleVersionIsRefused(LONG_KEY, 41L);
      aPartialUpdateFromTheVersionReadIsStoredAndOneFromAStaleVersionIsRefused(TEXT_KEY, "A-41");
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void aPartialUpdateFromTheVersionReadIsStoredAndOneFromAStaleVersionIsRefused(String tableName, Serializable key) throws Exception
   {
      Serializable id      = seed(tableName, key);
      String       version = stored(tableName, id).getValueInstant("modifyDate").toString();

      HttpResponse<String> first = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/" + id).queryString("expectedVersion", version)
         .multiPartContent().field("quantity", "7").asString();
      assertThat(first.getStatus()).as(first.getBody()).isEqualTo(200);
      assertThat(lastSeen("update").foundStored()).isTrue();
      assertThat(stored(tableName, id).getValueInteger("quantity")).isEqualTo(7);

      HttpResponse<String> stale = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/" + id).queryString("expectedVersion", version)
         .multiPartContent().field("name", "Changed").asString();
      assertThat(stale.getStatus()).as(stale.getBody()).isEqualTo(409);
      QRecord stored = stored(tableName, id);
      assertThat(stored.getValueString("name")).as("nothing of the refused update is stored").isEqualTo("Widget");
      assertThat(stored.getValueInteger("quantity")).isEqualTo(7);
   }



   /*******************************************************************************
    ** Every value of a form reaches a customizer as the type of its field, on
    ** an update and on an insert.
    *******************************************************************************/
   @Test
   void everyValueOfAFormReachesACustomizerAsItsFieldsType() throws Exception
   {
      Serializable id = seed(INTEGER_KEY, 41);

      HttpResponse<String> updated = Unirest.patch(getBaseUrlAndPath() + "/table/" + INTEGER_KEY + "/" + id).multiPartContent()
         .field("name", "Gadget").field("quantity", "12").field("price", "24.50").field("active", "false").field("dueDate", "2026-11-20")
         .field("startsAt", "08:30:00").field("seenAt", "2026-11-20T10:15:30Z").field("serial", "9000000000").asString();
      assertThat(updated.getStatus()).as(updated.getBody()).isEqualTo(200);
      assertTypes(lastSeen("update"));
      assertThat(lastSeen("update").values().get("price")).isEqualTo(new BigDecimal("24.50"));
      assertThat(lastSeen("update").values().get("seenAt")).isEqualTo(Instant.parse("2026-11-20T10:15:30Z"));
      assertThat(stored(INTEGER_KEY, id).getValueLong("serial")).isEqualTo(9_000_000_000L);

      HttpResponse<String> inserted = Unirest.post(getBaseUrlAndPath() + "/table/" + INTEGER_KEY).multiPartContent()
         .field("name", "Gizmo").field("quantity", "3").field("price", "5").field("active", "true").field("dueDate", "2026-12-01")
         .field("startsAt", "17:00:00").field("seenAt", "2026-11-20T10:15:30Z").field("serial", "1").asString();
      assertThat(inserted.getStatus()).as(inserted.getBody()).isEqualTo(200);
      assertTypes(lastSeen("insert"));
      assertThat(lastSeen("insert").values().get("active")).isEqualTo(true);
   }



   /*******************************************************************************
    ** A JSON body carries what the parser made of it: a number with a fraction
    ** is a double, a whole one an int or a long, and a number may be sent for
    ** a text field. Each reaches a customizer as the type of its field, and a
    ** decimal as the decimal that was written.
    *******************************************************************************/
   @Test
   void everyValueOfAJsonBodyReachesACustomizerAsItsFieldsType() throws Exception
   {
      Serializable id = seed(LONG_KEY, 41L);

      HttpResponse<String> updated = Unirest.patch(getBaseUrlAndPath() + "/table/" + LONG_KEY + "/" + id).contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body("""
            {"name": 1234, "quantity": 12, "price": 24.1, "active": false, "dueDate": "2026-11-20", "startsAt": "08:30:00", "seenAt": "2026-11-20T10:15:30Z", "serial": 7}""")
         .asString();
      assertThat(updated.getStatus()).as(updated.getBody()).isEqualTo(200);

      Seen seen = lastSeen("update");
      assertTypes(seen);
      assertThat(seen.typeOf("id")).isEqualTo(Long.class);
      assertThat(seen.foundStored()).isTrue();
      assertThat(seen.values().get("name")).isEqualTo("1234");
      assertThat(seen.values().get("price")).as("24.1, not the binary fraction nearest to it").isEqualTo(new BigDecimal("24.1"));
      assertThat(seen.values().get("serial")).isEqualTo(7L);
   }



   /*******************************************************************************
    ** Nothing changes for a table whose key is text: the key is handed over as
    ** the text it is (never read as a number), and the stored record is found.
    *******************************************************************************/
   @Test
   void aTextKeyStaysTheTextItIs() throws Exception
   {
      seed(TEXT_KEY, "007");

      HttpResponse<String> response = Unirest.patch(getBaseUrlAndPath() + "/table/" + TEXT_KEY + "/007").multiPartContent().field("quantity", "7").asString();
      assertThat(response.getStatus()).as(response.getBody()).isEqualTo(200);

      Seen seen = lastSeen("update");
      assertThat(seen.values().get("id")).isEqualTo("007");
      assertThat(seen.foundStored()).isTrue();
      assertThat(stored(TEXT_KEY, "007").getValueInteger("quantity")).isEqualTo(7);
   }



   /*******************************************************************************
    ** A value that is not of the type of its field is refused as bad input,
    ** with a message that names the field and does not repeat the value, and
    ** nothing of the request is stored.
    *******************************************************************************/
   @Test
   void aValueThatIsNotOfItsFieldsTypeIsRefusedAndNothingIsStored() throws Exception
   {
      Serializable id = seed(INTEGER_KEY, 41);

      Map<Map<String, String>, String> refused = new LinkedHashMap<>();
      refused.put(Map.of("quantity", "a-great-many", "name", "Changed"), "Quantity must be a whole number.");
      refused.put(Map.of("quantity", "1.5"), "Quantity must be a whole number.");
      refused.put(Map.of("price", "a-great-many"), "Price must be a number.");
      refused.put(Map.of("dueDate", "a-great-many"), "Due Date must be a date.");
      refused.put(Map.of("startsAt", "a-great-many"), "Starts At must be a time.");
      refused.put(Map.of("seenAt", "a-great-many"), "Seen At must be a date and time.");
      refused.put(Map.of("serial", "a-great-many"), "Serial must be a whole number.");
      refused.put(Map.of("active", "a-great-many"), "Active must be true or false.");
      for(Map.Entry<Map<String, String>, String> entry : refused.entrySet())
      {
         MultipartBody form = Unirest.patch(getBaseUrlAndPath() + "/table/" + INTEGER_KEY + "/" + id).multiPartContent();
         for(Map.Entry<String, String> field : entry.getKey().entrySet())
         {
            form = form.field(field.getKey(), field.getValue());
         }
         HttpResponse<String> response = form.asString();
         assertThat(response.getStatus()).as(entry.getKey() + ": " + response.getBody()).isEqualTo(400);
         assertThat(JsonUtils.toJSONObject(response.getBody()).getString("error")).contains(entry.getValue()).doesNotContain("a-great-many");
         assertThat(JsonUtils.toJSONObject(response.getBody()).getString("code")).isEqualTo("BAD_REQUEST");
         QRecord stored = stored(INTEGER_KEY, id);
         assertThat(stored.getValueString("name")).as("nothing stored by " + entry.getKey()).isEqualTo("Widget");
         assertThat(stored.getValueInteger("quantity")).isEqualTo(5);
      }

      HttpResponse<String> json = Unirest.patch(getBaseUrlAndPath() + "/table/" + INTEGER_KEY + "/" + id).contentType(ContentType.APPLICATION_JSON.getMimeType())
         .body("""
            {"quantity": 1.5}""").asString();
      assertThat(json.getStatus()).as(json.getBody()).isEqualTo(400);
      assertThat(json.getBody()).contains("Quantity must be a whole number.");

      Integer before = count(INTEGER_KEY);
      HttpResponse<String> inserted = Unirest.post(getBaseUrlAndPath() + "/table/" + INTEGER_KEY).multiPartContent().field("name", "Gizmo").field("price", "a-great-many").asString();
      assertThat(inserted.getStatus()).as(inserted.getBody()).isEqualTo(400);
      assertThat(inserted.getBody()).contains("Price must be a number.").doesNotContain("a-great-many");
      assertThat(count(INTEGER_KEY)).as("nothing inserted").isEqualTo(before);
   }



   /*******************************************************************************
    ** A key that is no key of the table is refused as bad input, with or
    ** without a version, and nothing is stored.
    *******************************************************************************/
   @Test
   void aKeyThatIsNoKeyOfTheTableIsRefused() throws Exception
   {
      aKeyThatIsNoKeyOfTheTableIsRefused(INTEGER_KEY, 41);
      aKeyThatIsNoKeyOfTheTableIsRefused(LONG_KEY, 41L);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private void aKeyThatIsNoKeyOfTheTableIsRefused(String tableName, Serializable key) throws Exception
   {
      Serializable id      = seed(tableName, key);
      String       version = stored(tableName, id).getValueInstant("modifyDate").toString();

      HttpResponse<String> response = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/not-a-key").multiPartContent().field("quantity", "7").asString();
      assertThat(response.getStatus()).as(response.getBody()).isEqualTo(400);
      assertThat(response.getBody()).contains("Id must be a whole number.").doesNotContain("not-a-key");

      HttpResponse<String> versioned = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/not-a-key").queryString("expectedVersion", version)
         .multiPartContent().field("quantity", "7").asString();
      assertThat(versioned.getStatus()).as(versioned.getBody()).isEqualTo(400);

      HttpResponse<String> badVersion = Unirest.patch(getBaseUrlAndPath() + "/table/" + tableName + "/" + id).queryString("expectedVersion", "not-a-version")
         .multiPartContent().field("quantity", "7").asString();
      assertThat(badVersion.getStatus()).as(badVersion.getBody()).isEqualTo(400);
      assertThat(badVersion.getBody()).contains("The version this change was made from is not valid.").doesNotContain("not-a-version");

      assertThat(stored(tableName, id).getValueInteger("quantity")).as("nothing stored").isEqualTo(5);
   }



   /***************************************************************************
    ** Every value is of the type of its field.
    ***************************************************************************/
   private static void assertTypes(Seen seen)
   {
      assertThat(seen.typeOf("name")).isEqualTo(String.class);
      assertThat(seen.typeOf("quantity")).isEqualTo(Integer.class);
      assertThat(seen.typeOf("price")).isEqualTo(BigDecimal.class);
      assertThat(seen.typeOf("active")).isEqualTo(Boolean.class);
      assertThat(seen.typeOf("dueDate")).isEqualTo(LocalDate.class);
      assertThat(seen.typeOf("startsAt")).isEqualTo(LocalTime.class);
      assertThat(seen.typeOf("seenAt")).isEqualTo(Instant.class);
      assertThat(seen.typeOf("serial")).isEqualTo(Long.class);
   }



   /***************************************************************************
    ** The last record a customizer was handed over HTTP.
    ***************************************************************************/
   private static Seen lastSeen(String action)
   {
      List<Seen> matching = SEEN.stream().filter(seen -> seen.action().equals(action)).toList();
      assertThat(matching).as("the customizer ran for an " + action).isNotEmpty();
      return (matching.get(matching.size() - 1));
   }



   /***************************************************************************
    ** Store a record as code does (typed values), and forget that the
    ** customizer saw it.
    ***************************************************************************/
   private Serializable seed(String tableName, Serializable id) throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
      {
         QRecord inserted = new InsertAction().execute(new InsertInput(tableName).withRecord(new QRecord()
            .withValue("id", id).withValue("name", "Widget").withValue("quantity", 5).withValue("price", new BigDecimal("19.99")).withValue("active", true))).getRecords().get(0);
         assertThat(inserted.getErrors()).isEmpty();
      });
      SEEN.clear();
      return (id);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private QRecord stored(String tableName, Serializable id) throws Exception
   {
      QRecord[] result = new QRecord[1];
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         result[0] = new GetAction().executeForRecord(new GetInput(tableName).withPrimaryKey(id)));
      assertThat(result[0]).as("the stored record").isNotNull();
      return (result[0]);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private Integer count(String tableName) throws Exception
   {
      Integer[] result = new Integer[1];
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         result[0] = new QueryAction().execute(new QueryInput(tableName)).getRecords().size());
      return (result[0]);
   }
}
