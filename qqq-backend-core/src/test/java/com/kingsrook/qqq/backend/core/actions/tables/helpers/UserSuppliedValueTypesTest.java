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

package com.kingsrook.qqq.backend.core.actions.tables.helpers;


import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.BadInputStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.QStatusMessage;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** The values of a record a person sent get the types of the table's fields
 ** before a validation or a customizer sees them; a record with a value that
 ** is not of its field's type is never written; a write made by code is left
 ** as its caller built it.
 *******************************************************************************/
class UserSuppliedValueTypesTest extends BaseTest
{
   private static final String PARENT  = "typedParent";
   private static final String CHILD   = "typedChild";
   private static final String REBUILT = "typedRebuilt";

   private static final List<Seen> SEEN = new ArrayList<>();

   private QTableMetaData parent;



   /*******************************************************************************
    ** What a customizer was handed for one record.
    **
    ** @param values the record's values
    ** @param foundStored whether the stored record was found by the record's key
    *******************************************************************************/
   private record Seen(Map<String, Serializable> values, boolean foundStored)
   {
   }



   /*******************************************************************************
    ** Looks the stored record up by the key of the record it was handed, in
    ** the map core offers for that.
    *******************************************************************************/
   public static class Recorder implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         records.forEach(record -> SEEN.add(new Seen(new LinkedHashMap<>(record.getValues()), false)));
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         Map<Serializable, QRecord> stored = oldRecordListToMap("id", oldRecordList).orElse(Map.of());
         records.forEach(record -> SEEN.add(new Seen(new LinkedHashMap<>(record.getValues()), stored.get(record.getValue("id")) != null)));
         return (records);
      }
   }



   /*******************************************************************************
    ** Returns new records built from the values it was handed, as the
    ** interface allows: whatever errors the records it was handed had are not
    ** on the ones it returns.
    *******************************************************************************/
   public static class Rebuilder implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         return (rebuilt(records));
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         return (rebuilt(records));
      }



      /***************************************************************************
       **
       ***************************************************************************/
      private static List<QRecord> rebuilt(List<QRecord> records)
      {
         List<QRecord> result = new ArrayList<>();
         for(QRecord record : records)
         {
            SEEN.add(new Seen(new LinkedHashMap<>(record.getValues()), false));
            QRecord rebuilt = new QRecord();
            record.getValues().forEach(rebuilt::setValue);
            result.add(rebuilt);
         }
         return (result);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void tables()
   {
      SEEN.clear();
      parent = table(PARENT, new QCodeReference(Recorder.class))
         .withAssociation(new Association().withName("children").withAssociatedTableName(CHILD).withJoinName("typedParentChild"));
      QContext.getQInstance().addTable(parent);
      QContext.getQInstance().addTable(table(REBUILT, new QCodeReference(Rebuilder.class)));
      QContext.getQInstance().addTable(new QTableMetaData().withName(CHILD).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.LONG).withLabel("Id"))
         .withField(new QFieldMetaData("parentId", QFieldType.INTEGER).withLabel("Parent"))
         .withField(new QFieldMetaData("weight", QFieldType.DECIMAL).withLabel("Weight")));
      QContext.getQInstance().addJoin(new QJoinMetaData().withName("typedParentChild").withLeftTable(PARENT).withRightTable(CHILD)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "parentId")));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QTableMetaData table(String name, QCodeReference customizer)
   {
      return (new QTableMetaData().withName(name).withLabel(name).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id"))
         .withField(new QFieldMetaData("name", QFieldType.STRING).withLabel("Name"))
         .withField(new QFieldMetaData("quantity", QFieldType.INTEGER).withLabel("Quantity"))
         .withField(new QFieldMetaData("serial", QFieldType.LONG).withLabel("Serial"))
         .withField(new QFieldMetaData("price", QFieldType.DECIMAL).withLabel("Price"))
         .withField(new QFieldMetaData("active", QFieldType.BOOLEAN).withLabel("Active"))
         .withField(new QFieldMetaData("dueDate", QFieldType.DATE).withLabel("Due Date"))
         .withField(new QFieldMetaData("startsAt", QFieldType.TIME).withLabel("Starts At"))
         .withField(new QFieldMetaData("seenAt", QFieldType.DATE_TIME).withLabel("Seen At"))
         .withField(new QFieldMetaData("picture", QFieldType.BLOB).withLabel("Picture"))
         .withField(new QFieldMetaData("unlabelled", QFieldType.INTEGER))
         .withField(new QFieldMetaData("defaulted", QFieldType.INTEGER).withLabel("Defaulted").withDefaultValue(42))
         .withField(new QFieldMetaData("version", QFieldType.DATE_TIME).withLabel("Version"))
         .withRecordVersionField("version")
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, customizer)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, customizer));
   }



   /*******************************************************************************
    ** Text, numbers and booleans become the type of their field; everything
    ** else is left as it is.
    *******************************************************************************/
   @Test
   void theValuesOfAPersonsRecordGetTheTypesOfTheirFields()
   {
      BigDecimal        already = new BigDecimal("5.25");
      ArrayList<String> list    = new ArrayList<>(List.of("a", "b"));
      byte[]            bytes   = new byte[] { 1, 2 };
      QRecord record = new QRecord().withValue("id", "41").withValue("name", 1234).withValue("quantity", "1,200").withValue("serial", 7)
         .withValue("price", 19.99d).withValue("active", "yes").withValue("dueDate", "2026-11-20").withValue("startsAt", "08:30:00")
         .withValue("seenAt", "2026-11-20T10:15:30.123456789Z").withValue("picture", "not converted").withValue("notAField", "12");
      QRecord second = new QRecord().withValue("id", 42L).withValue("price", already).withValue("name", list).withValue("picture", bytes).withValue("quantity", null);

      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record, second))).as("none is refused").isEmpty();

      assertThat(record.getErrors()).isEmpty();
      assertThat(record.getValue("id")).isEqualTo(41);
      assertThat(record.getValue("name")).isEqualTo("1234");
      assertThat(record.getValue("quantity")).isEqualTo(1200);
      assertThat(record.getValue("serial")).isEqualTo(7L);
      assertThat(record.getValue("price")).as("the decimal that was written").isEqualTo(new BigDecimal("19.99"));
      assertThat(record.getValue("active")).isEqualTo(true);
      assertThat(record.getValue("dueDate")).isEqualTo(LocalDate.of(2026, 11, 20));
      assertThat(record.getValue("startsAt")).isEqualTo(LocalTime.of(8, 30));
      assertThat(record.getValue("seenAt")).as("microseconds, which is what a database keeps").isEqualTo(Instant.parse("2026-11-20T10:15:30.123456Z"));
      assertThat(record.getValue("picture")).as("a BLOB is left as it is").isEqualTo("not converted");
      assertThat(record.getValue("notAField")).as("no field of the table").isEqualTo("12");

      assertThat(second.getValue("id")).isEqualTo(42);
      assertThat(second.getValue("price")).as("already of its type: the same object").isSameAs(already);
      assertThat(second.getValue("name")).as("a list is left as it is").isSameAs(list);
      assertThat(second.getValue("picture")).isSameAs(bytes);
      assertThat(second.getValues()).containsEntry("quantity", null);
   }



   /*******************************************************************************
    ** Blank text is no value for every type that is not text: it is null, not
    ** what the type would make of it. For text it stays the text it is.
    *******************************************************************************/
   @Test
   void blankTextIsNoValueForEveryTypeThatIsNotText()
   {
      for(String blank : List.of("", "   "))
      {
         QRecord record = new QRecord().withValue("id", 41).withValue("name", blank).withValue("quantity", blank).withValue("serial", blank).withValue("price", blank)
            .withValue("active", blank).withValue("dueDate", blank).withValue("startsAt", blank).withValue("seenAt", blank).withValue("defaulted", blank);

         assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record))).isEmpty();

         assertThat(record.getValue("name")).isEqualTo(blank);
         for(String fieldName : List.of("quantity", "serial", "price", "active", "dueDate", "startsAt", "seenAt", "defaulted"))
         {
            assertThat(record.getValues()).as(fieldName + " <- \"" + blank + "\"").containsEntry(fieldName, null);
         }
      }
   }



   /*******************************************************************************
    ** A boolean is read from the forms QQQ's own clients and loaders write one
    ** in, as text of any case or as the numbers 0 and 1. Anything else is not
    ** a boolean, and is refused where it used to be stored as false.
    *******************************************************************************/
   @Test
   void aBooleanIsReadFromTheFormsItIsWrittenInAndNothingElse()
   {
      for(Serializable yes : List.<Serializable>of("true", "TRUE", "yes", "Yes", "y", "1", " true ", 1, 1L, 1.0d, new BigDecimal("1"), true))
      {
         QRecord record = new QRecord().withValue("active", yes);
         assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record))).as(String.valueOf(yes)).isEmpty();
         assertThat(record.getValue("active")).as(yes.getClass().getSimpleName() + " " + yes).isEqualTo(true);
      }
      for(Serializable no : List.<Serializable>of("false", "False", "no", "N", "0", 0, 0L, 0.0d, false))
      {
         QRecord record = new QRecord().withValue("active", no);
         assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record))).as(String.valueOf(no)).isEmpty();
         assertThat(record.getValue("active")).as(no.getClass().getSimpleName() + " " + no).isEqualTo(false);
      }
      for(Serializable neither : List.<Serializable>of("maybe", "on", "2", "truthy", 2, -1, 0.5d))
      {
         QRecord record = new QRecord().withValue("active", neither);
         assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record))).as(neither.getClass().getSimpleName() + " " + neither).containsExactly(record);
         assertThat(record.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Active must be true or false.");
         assertThat(record.getValue("active")).as("left as it came").isEqualTo(neither);
      }
   }



   /*******************************************************************************
    ** A write whose input source is not USER is left as its caller built it,
    ** and so is one with no table.
    *******************************************************************************/
   @Test
   void aWriteMadeByCodeIsLeftAsItIs()
   {
      QRecord record = new QRecord().withValue("id", "41").withValue("quantity", "many").withValue("active", "");
      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.SYSTEM), parent, List.of(record))).isEmpty();
      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), null, List.of(record))).isEmpty();
      assertThat(UserSuppliedValueTypes.apply(null, parent, List.of(record))).isEmpty();
      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, null)).isEmpty();
      assertThat(record.getValue("id")).isEqualTo("41");
      assertThat(record.getValue("quantity")).isEqualTo("many");
      assertThat(record.getValue("active")).isEqualTo("");
      assertThat(record.getErrors()).isEmpty();
   }



   /*******************************************************************************
    ** A value that cannot be given the type of its field refuses its record,
    ** with a message that names the field and does not repeat the value. The
    ** value is left in the record as it came.
    *******************************************************************************/
   @Test
   void aValueThatIsNotOfItsFieldsTypeRefusesItsRecord()
   {
      QRecord good   = new QRecord().withValue("id", "40").withValue("quantity", "7");
      QRecord record = new QRecord().withValue("id", "forty-one").withValue("name", "kept").withValue("quantity", 1.5d).withValue("serial", "forty-one")
         .withValue("price", "forty-one").withValue("dueDate", "forty-one").withValue("startsAt", "forty-one").withValue("seenAt", "forty-one")
         .withValue("unlabelled", "forty-one");

      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(good, record))).containsExactly(record);

      assertThat(good.getErrors()).isEmpty();
      assertThat(good.getValue("quantity")).isEqualTo(7);
      assertThat(record.getValue("name")).isEqualTo("kept");
      assertThat(record.getValue("id")).as("left as it came").isEqualTo("forty-one");
      assertThat(record.getValue("quantity")).isEqualTo(1.5d);
      assertThat(record.getErrors()).allSatisfy(error -> assertThat(error).isInstanceOf(BadInputStatusMessage.class));
      assertThat(record.getErrors()).extracting(QStatusMessage::getMessage).containsExactly(
         "Id must be a whole number.", "Quantity must be a whole number.", "Serial must be a whole number.", "Price must be a number.",
         "Due Date must be a date.", "Starts At must be a time.", "Seen At must be a date and time.", "unlabelled must be a whole number.");
      assertThat(record.getErrors()).extracting(QStatusMessage::getMessage).noneMatch(message -> message.contains("forty-one"));

      /////////////////////////////////////////////////////////////////////
      // looked at again, it is refused again, and is told nothing twice //
      /////////////////////////////////////////////////////////////////////
      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(good, record))).containsExactly(record);
      assertThat(record.getErrors()).hasSize(8);
   }



   /*******************************************************************************
    ** The associated records a record carries get the types of their own
    ** table's fields; a record is refused with a record it carries; a name
    ** that is no association of the table is left.
    *******************************************************************************/
   @Test
   void theAssociatedRecordsARecordCarriesAreTypedToo()
   {
      QRecord child   = new QRecord().withValue("id", "7").withValue("parentId", "41").withValue("weight", "2.50");
      QRecord unknown = new QRecord().withValue("id", "7");
      QRecord record  = new QRecord().withValue("id", "41").withAssociatedRecords("children", new ArrayList<>(List.of(child)))
         .withAssociatedRecords("notAnAssociation", new ArrayList<>(List.of(unknown)));

      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record))).isEmpty();
      assertThat(child.getValue("id")).isEqualTo(7L);
      assertThat(child.getValue("parentId")).isEqualTo(41);
      assertThat(child.getValue("weight")).isEqualTo(new BigDecimal("2.50"));
      assertThat(unknown.getValue("id")).isEqualTo("7");

      QRecord broken = new QRecord().withValue("weight", "heavy");
      QRecord owner  = new QRecord().withValue("id", "42").withAssociatedRecords("children", new ArrayList<>(List.of(broken)));
      assertThat(UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record, owner))).containsExactly(owner);
      assertThat(broken.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Weight must be a number.");
      assertThat(owner.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("A record of children that was sent with it was refused.");
   }



   /*******************************************************************************
    ** The versions an update expects are keyed by the primary key as text when
    ** they come from a request: they get the types of the key and of the
    ** version field. A version check that was asked for never goes away.
    *******************************************************************************/
   @Test
   void theVersionsAPersonsUpdateExpectsAreTypedAndNeverDropped() throws QException
   {
      QRecord     good  = new QRecord().withValue("id", 41);
      QRecord     bad   = new QRecord().withValue("id", 42);
      UpdateInput input = input(QInputSource.USER).withRecords(List.of(good, bad));
      Map<Serializable, Serializable> sent = new LinkedHashMap<>();
      sent.put("41", "2026-11-20T10:15:30.123456789Z");
      sent.put("42", "not-a-version");
      input.setExpectedVersions(sent);

      List<QRecord> refused = new ArrayList<>();
      UserSuppliedValueTypes.applyToExpectedVersions(input, parent, refused);

      assertThat(input.getExpectedVersions()).as("the version as it was sent, to the nanosecond").containsOnly(Map.entry(41, Instant.parse("2026-11-20T10:15:30.123456789Z")));
      assertThat(good.getErrors()).isEmpty();
      assertThat(refused).containsExactly(bad);
      assertThat(bad.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("The version this change was made from is not valid.");

      ///////////////////////////////////////////////////////////////////////////////////////
      // a key that is no key of the table: the whole update is refused, unless the record //
      // that carried the key was refused for it                                           //
      ///////////////////////////////////////////////////////////////////////////////////////
      UpdateInput strayKey = input(QInputSource.USER).withRecords(List.of(new QRecord().withValue("id", 41)));
      strayKey.setExpectedVersions(Map.of("not-a-key", "2026-11-20T10:15:30Z"));
      assertThatThrownBy(() -> UserSuppliedValueTypes.applyToExpectedVersions(strayKey, parent, new ArrayList<>()))
         .isInstanceOf(QBadRequestException.class).hasMessageContaining("key is not a key of " + PARENT).hasMessageNotContaining("not-a-key");

      QRecord     carrier    = new QRecord().withValue("id", "not-a-key");
      UpdateInput refusedKey = input(QInputSource.USER).withRecords(List.of(carrier));
      refusedKey.setExpectedVersions(Map.of("not-a-key", "2026-11-20T10:15:30Z"));
      List<QRecord> refusedForKey = UserSuppliedValueTypes.apply(refusedKey, parent, refusedKey.getRecords());
      UserSuppliedValueTypes.applyToExpectedVersions(refusedKey, parent, refusedForKey);
      assertThat(refusedForKey).containsExactly(carrier);
      assertThat(refusedKey.getExpectedVersions()).isEmpty();

      UpdateInput strayVersion = input(QInputSource.USER).withRecords(List.of(new QRecord().withValue("id", 41)));
      strayVersion.setExpectedVersions(Map.of("99", "not-a-version"));
      assertThatThrownBy(() -> UserSuppliedValueTypes.applyToExpectedVersions(strayVersion, parent, new ArrayList<>()))
         .isInstanceOf(QBadRequestException.class).hasMessageNotContaining("not-a-version");

      //////////////////////////////////////////////////////////////////////////////////////////
      // two versions for one record are left as sent, for the version check itself to refuse //
      //////////////////////////////////////////////////////////////////////////////////////////
      Map<Serializable, Serializable> conflicting = new LinkedHashMap<>();
      conflicting.put("41", "2026-11-20T10:15:30Z");
      conflicting.put(41, "2026-11-21T10:15:30Z");
      input.setExpectedVersions(conflicting);
      UserSuppliedValueTypes.applyToExpectedVersions(input, parent, new ArrayList<>());
      assertThat(input.getExpectedVersions()).isSameAs(conflicting);

      //////////////////////////////////////////////////////////////////
      // left alone: code's own update, and a table without a version //
      //////////////////////////////////////////////////////////////////
      UpdateInput system = input(QInputSource.SYSTEM).withExpectedVersions(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(system, parent, new ArrayList<>());
      assertThat(system.getExpectedVersions()).isSameAs(sent);
      UpdateInput unversioned = input(QInputSource.USER).withExpectedVersions(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(unversioned, QContext.getQInstance().getTable(CHILD), new ArrayList<>());
      assertThat(unversioned.getExpectedVersions()).isSameAs(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(null, parent, new ArrayList<>());
      UserSuppliedValueTypes.applyToExpectedVersions(input(QInputSource.USER), parent, new ArrayList<>());
   }



   /*******************************************************************************
    ** Refused records are held out and put back where they were.
    *******************************************************************************/
   @Test
   void refusedRecordsArePutBackWhereTheyWere()
   {
      QRecord a = new QRecord().withValue("name", "a");
      QRecord b = new QRecord().withValue("name", "b");
      QRecord c = new QRecord().withValue("name", "c");
      QRecord d = new QRecord().withValue("name", "d");
      List<QRecord> all     = List.of(a, b, c, d);
      List<QRecord> refused = List.of(b, d);

      assertThat(UserSuppliedValueTypes.without(all, refused)).containsExactly(a, c);
      assertThat(UserSuppliedValueTypes.without(null, refused)).isEmpty();

      QRecord writtenA = new QRecord().withValue("name", "a, written");
      QRecord writtenC = new QRecord().withValue("name", "c, written");
      assertThat(UserSuppliedValueTypes.withRefused(all, refused, List.of(writtenA, writtenC))).containsExactly(writtenA, b, writtenC, d);
      assertThat(UserSuppliedValueTypes.withRefused(all, refused, List.of(writtenA))).as("a customizer returned another number of records").containsExactly(writtenA, b, d);
      assertThat(UserSuppliedValueTypes.withRefused(all, refused, null)).containsExactly(b, d);
   }



   /*******************************************************************************
    ** Through the update action: a person's update whose key is text reaches a
    ** pre-update customizer with the key as the type of the key field, and the
    ** customizer finds the stored record by it. The same update made by code
    ** is handed over as its caller built it.
    *******************************************************************************/
   @Test
   void aPreUpdateCustomizerIsHandedAPersonsKeyAsItsFieldsType() throws QException
   {
      new InsertAction().execute(new InsertInput(PARENT).withRecord(new QRecord().withValue("id", 41).withValue("name", "Widget").withValue("quantity", 5)));
      SEEN.clear();

      QRecord updated = new UpdateAction().execute(new UpdateInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("quantity", "7"))).getRecords().get(0);
      assertThat(updated.getErrors()).isEmpty();
      assertThat(SEEN).hasSize(1);
      assertThat(SEEN.get(0).values().get("id")).isEqualTo(41);
      assertThat(SEEN.get(0).values().get("quantity")).isEqualTo(7);
      assertThat(SEEN.get(0).foundStored()).isTrue();
      assertThat(stored(PARENT, 41).getValue("quantity")).isEqualTo(7);
      assertThat(stored(PARENT, 41).getValue("name")).isEqualTo("Widget");

      SEEN.clear();
      new UpdateAction().execute(new UpdateInput(PARENT).withRecord(new QRecord().withValue("id", "41").withValue("quantity", "8")));
      assertThat(SEEN.get(0).values().get("id")).as("a write made by code is handed over as it was built").isEqualTo("41");
      assertThat(stored(PARENT, 41).getValueInteger("quantity")).isEqualTo(8);
   }



   /*******************************************************************************
    ** A refused record is held out of the update: no customizer is handed it,
    ** nothing of it is stored, and it is returned with its error at the place
    ** it had. The records sent with it are written.
    *******************************************************************************/
   @Test
   void aRefusedRecordIsHeldOutOfAnUpdateAndTheOthersAreWritten() throws QException
   {
      new InsertAction().execute(new InsertInput(PARENT).withRecords(List.of(
         new QRecord().withValue("id", 41).withValue("name", "Widget").withValue("quantity", 5),
         new QRecord().withValue("id", 42).withValue("name", "Gadget").withValue("quantity", 5),
         new QRecord().withValue("id", 43).withValue("name", "Gizmo").withValue("quantity", 5))));
      SEEN.clear();

      UpdateInput input = new UpdateInput(PARENT).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(
         new QRecord().withValue("id", "41").withValue("quantity", "7"),
         new QRecord().withValue("id", "42").withValue("quantity", "many").withValue("name", "Changed"),
         new QRecord().withValue("id", "43").withValue("quantity", "9"))));
      List<QRecord> sent    = new ArrayList<>(input.getRecords());
      List<QRecord> records = new UpdateAction().execute(input).getRecords();

      assertThat(records).hasSize(3);
      assertThat(records.get(0).getErrors()).isEmpty();
      assertThat(records.get(1)).as("the refused record, where it was").isSameAs(sent.get(1));
      assertThat(records.get(1).getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
      assertThat(records.get(2).getErrors()).isEmpty();
      assertThat(input.getRecords()).as("the input holds what was sent").containsExactlyElementsOf(sent);

      assertThat(SEEN).as("the customizer was handed the two that were not refused").hasSize(2);
      assertThat(SEEN).extracting(seen -> seen.values().get("id")).containsExactly(41, 43);
      assertThat(stored(PARENT, 41).getValue("quantity")).isEqualTo(7);
      assertThat(stored(PARENT, 42).getValue("quantity")).isEqualTo(5);
      assertThat(stored(PARENT, 42).getValueString("name")).as("nothing of a refused record is stored").isEqualTo("Gadget");
      assertThat(stored(PARENT, 43).getValue("quantity")).isEqualTo(9);

      SEEN.clear();
      QRecord alone = new UpdateAction().execute(new UpdateInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "not-a-key").withValue("name", "Changed"))).getRecords().get(0);
      assertThat(alone.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Id must be a whole number.");
      assertThat(SEEN).isEmpty();

      QRecord versioned = new UpdateAction().execute(new UpdateInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("name", "Changed")).withExpectedVersions(Map.of("41", "not-a-version"))).getRecords().get(0);
      assertThat(versioned.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("The version this change was made from is not valid.");
      assertThat(stored(PARENT, 41).getValueString("name")).isEqualTo("Widget");

      assertThatThrownBy(() -> new UpdateAction().execute(new UpdateInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("name", "Changed")).withExpectedVersions(Map.of("not-a-key", "2026-11-20T10:15:30Z"))))
         .as("a version check that was asked for is not dropped").isInstanceOf(QBadRequestException.class);
      assertThat(stored(PARENT, 41).getValueString("name")).isEqualTo("Widget");
   }



   /*******************************************************************************
    ** A customizer may return new records built from the values it was handed,
    ** and the errors of the records it was handed are then not on them. A
    ** refused record is never handed to it, so its refusal cannot be lost that
    ** way: nothing of it is stored, on an insert and on an update, and its
    ** error is returned.
    *******************************************************************************/
   @Test
   void aRefusalIsNotLostToACustomizerThatRebuildsItsRecords() throws QException
   {
      QRecord seeded = new InsertAction().execute(new InsertInput(REBUILT).withRecord(new QRecord().withValue("id", 41).withValue("name", "seed").withValue("quantity", 5))).getRecords().get(0);
      assertThat(seeded.getErrors()).isEmpty();
      SEEN.clear();

      QRecord inserted = new InsertAction().execute(new InsertInput(REBUILT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("name", "new").withValue("quantity", "abc"))).getRecords().get(0);
      assertThat(inserted.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
      assertThat(inserted.getValue("id")).isNull();

      QRecord defaulted = new InsertAction().execute(new InsertInput(REBUILT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("name", "new").withValue("defaulted", "abc"))).getRecords().get(0);
      assertThat(defaulted.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Defaulted must be a whole number.");
      assertThat(new QueryAction().execute(new QueryInput(REBUILT)).getRecords()).as("nothing was inserted").hasSize(1);

      QRecord updated = new UpdateAction().execute(new UpdateInput(REBUILT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("name", "changed").withValue("quantity", "abc"))).getRecords().get(0);
      assertThat(updated.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
      assertThat(stored(REBUILT, 41).getValueString("name")).as("nothing of the refused update is stored").isEqualTo("seed");
      assertThat(stored(REBUILT, 41).getValue("quantity")).isEqualTo(5);
      assertThat(SEEN).as("the customizer was handed none of the refused records").isEmpty();

      QRecord accepted = new UpdateAction().execute(new UpdateInput(REBUILT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("name", "changed").withValue("quantity", "6"))).getRecords().get(0);
      assertThat(accepted.getErrors()).isEmpty();
      assertThat(stored(REBUILT, 41).getValueString("name")).as("a good update goes through that customizer").isEqualTo("changed");
      assertThat(SEEN).hasSize(1);
   }



   /*******************************************************************************
    ** A caller that only validates (a preview, as bulk edit does) gets the same
    ** typing as an update that executes, and finds a refused record, with its
    ** error, among the records of its input afterwards.
    *******************************************************************************/
   @Test
   void aPreviewOfAPersonsWriteIsTypedToo() throws QException
   {
      QRecord     stored  = new InsertAction().execute(new InsertInput(PARENT).withRecord(new QRecord().withValue("id", 41).withValue("quantity", 5))).getRecords().get(0);
      QRecord     record  = new QRecord().withValue("id", "41").withValue("quantity", "7");
      QRecord     refused = new QRecord().withValue("id", "41").withValue("quantity", "many");
      UpdateInput input   = new UpdateInput(PARENT).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(refused, record)));
      SEEN.clear();

      new UpdateAction().performValidations(input, Optional.of(List.of(stored)), true);

      assertThat(record.getValue("id")).isEqualTo(41);
      assertThat(record.getValue("quantity")).isEqualTo(7);
      assertThat(SEEN).hasSize(1);
      assertThat(SEEN.get(0).foundStored()).isTrue();
      assertThat(input.getRecords()).containsExactly(refused, record);
      assertThat(refused.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");

      InsertInput insert = new InsertInput(PARENT).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(
         new QRecord().withValue("name", "a").withValue("price", "cheap"), new QRecord().withValue("name", "b").withValue("price", "5"))));
      SEEN.clear();
      new InsertAction().performValidations(insert, true, false);
      assertThat(SEEN).hasSize(1);
      assertThat(insert.getRecords()).hasSize(2);
      assertThat(insert.getRecords().get(0).getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Price must be a number.");
      assertThat(insert.getRecords().get(1).getValue("price")).isEqualTo(new BigDecimal("5"));
   }



   /*******************************************************************************
    ** Through the insert action: a person's values reach a pre-insert
    ** customizer as the types of their fields; of several records the good ones
    ** are stored and a refused one is not; blank text for a field with a
    ** default is no value, so the field gets its default, as it does for null.
    *******************************************************************************/
   @Test
   void aPreInsertCustomizerIsHandedAPersonsValuesAsTheirFieldsTypes() throws QException
   {
      List<QRecord> inserted = new InsertAction().execute(new InsertInput(PARENT).withInputSource(QInputSource.USER).withRecords(new ArrayList<>(List.of(
         new QRecord().withValue("name", "Gizmo").withValue("quantity", "3").withValue("price", "5").withValue("active", "true").withValue("defaulted", ""),
         new QRecord().withValue("name", "Gadget").withValue("price", "cheap"),
         new QRecord().withValue("name", "Widget").withValue("active", "0"))))).getRecords();

      assertThat(inserted).hasSize(3);
      assertThat(inserted.get(0).getErrors()).isEmpty();
      assertThat(inserted.get(1).getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Price must be a number.");
      assertThat(inserted.get(1).getValue("id")).as("a refused record is not stored").isNull();
      assertThat(inserted.get(2).getErrors()).isEmpty();
      assertThat(new QueryAction().execute(new QueryInput(PARENT)).getRecords()).hasSize(2);

      assertThat(SEEN).hasSize(2);
      assertThat(SEEN.get(0).values().get("quantity")).isEqualTo(3);
      assertThat(SEEN.get(0).values().get("price")).isEqualTo(new BigDecimal("5"));
      assertThat(SEEN.get(0).values().get("active")).isEqualTo(true);
      assertThat(SEEN.get(1).values().get("active")).isEqualTo(false);
      assertThat(stored(PARENT, inserted.get(0).getValue("id")).getValue("defaulted")).as("blank is no value: the default applies").isEqualTo(42);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static UpdateInput input(QInputSource source)
   {
      return (new UpdateInput(PARENT).withInputSource(source));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord stored(String tableName, Serializable id) throws QException
   {
      return (new GetAction().executeForRecord(new GetInput(tableName).withPrimaryKey(id)));
   }
}
