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
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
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


/*******************************************************************************
 ** The values of a record a person sent get the types of the table's fields
 ** before a validation or a customizer sees them; a write made by code is
 ** left as its caller built it.
 *******************************************************************************/
class UserSuppliedValueTypesTest extends BaseTest
{
   private static final String PARENT = "typedParent";
   private static final String CHILD  = "typedChild";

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
    **
    *******************************************************************************/
   @BeforeEach
   void tables()
   {
      SEEN.clear();
      QCodeReference recorder = new QCodeReference(Recorder.class);
      parent = new QTableMetaData().withName(PARENT).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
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
         .withField(new QFieldMetaData("version", QFieldType.DATE_TIME).withLabel("Version"))
         .withRecordVersionField("version")
         .withAssociation(new Association().withName("children").withAssociatedTableName(CHILD).withJoinName("typedParentChild"))
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, recorder)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, recorder);
      QContext.getQInstance().addTable(parent);
      QContext.getQInstance().addTable(new QTableMetaData().withName(CHILD).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.LONG).withLabel("Id"))
         .withField(new QFieldMetaData("parentId", QFieldType.INTEGER).withLabel("Parent"))
         .withField(new QFieldMetaData("weight", QFieldType.DECIMAL).withLabel("Weight")));
      QContext.getQInstance().addJoin(new QJoinMetaData().withName("typedParentChild").withLeftTable(PARENT).withRightTable(CHILD)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "parentId")));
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
         .withValue("seenAt", "2026-11-20T10:15:30Z").withValue("picture", "not converted").withValue("notAField", "12").withValue("unlabelled", "");
      QRecord second = new QRecord().withValue("id", 42L).withValue("price", already).withValue("name", list).withValue("picture", bytes).withValue("quantity", null);

      UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record, second));

      assertThat(record.getErrors()).isEmpty();
      assertThat(record.getValue("id")).isEqualTo(41);
      assertThat(record.getValue("name")).isEqualTo("1234");
      assertThat(record.getValue("quantity")).isEqualTo(1200);
      assertThat(record.getValue("serial")).isEqualTo(7L);
      assertThat(record.getValue("price")).as("the decimal that was written").isEqualTo(new BigDecimal("19.99"));
      assertThat(record.getValue("active")).isEqualTo(true);
      assertThat(record.getValue("dueDate")).isEqualTo(LocalDate.of(2026, 11, 20));
      assertThat(record.getValue("startsAt")).isEqualTo(LocalTime.of(8, 30));
      assertThat(record.getValue("seenAt")).isEqualTo(Instant.parse("2026-11-20T10:15:30Z"));
      assertThat(record.getValue("picture")).as("a BLOB is left as it is").isEqualTo("not converted");
      assertThat(record.getValue("notAField")).as("no field of the table").isEqualTo("12");
      assertThat(record.getValues()).as("empty text in a number field is no value").containsEntry("unlabelled", null);

      assertThat(second.getValue("id")).isEqualTo(42);
      assertThat(second.getValue("price")).as("already of its type: the same object").isSameAs(already);
      assertThat(second.getValue("name")).as("a list is left as it is").isSameAs(list);
      assertThat(second.getValue("picture")).isSameAs(bytes);
      assertThat(second.getValues()).containsEntry("quantity", null);
   }



   /*******************************************************************************
    ** A write whose input source is not USER is left as its caller built it,
    ** and so is one with no table.
    *******************************************************************************/
   @Test
   void aWriteMadeByCodeIsLeftAsItIs()
   {
      QRecord record = new QRecord().withValue("id", "41").withValue("quantity", "many");
      UserSuppliedValueTypes.apply(input(QInputSource.SYSTEM), parent, List.of(record));
      UserSuppliedValueTypes.apply(input(QInputSource.USER), null, List.of(record));
      UserSuppliedValueTypes.apply(null, parent, List.of(record));
      UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, null);
      assertThat(record.getValue("id")).isEqualTo("41");
      assertThat(record.getValue("quantity")).isEqualTo("many");
      assertThat(record.getErrors()).isEmpty();
   }



   /*******************************************************************************
    ** A value that cannot be given the type of its field is taken out of the
    ** record, and the record is refused with a message that names the field
    ** and does not repeat the value.
    *******************************************************************************/
   @Test
   void aValueThatIsNotOfItsFieldsTypeIsTakenOutAndRefused()
   {
      QRecord record = new QRecord().withValue("id", "forty-one").withValue("name", "kept").withValue("quantity", 1.5d).withValue("serial", "forty-one")
         .withValue("price", "forty-one").withValue("dueDate", "forty-one").withValue("startsAt", "forty-one").withValue("seenAt", "forty-one")
         .withValue("unlabelled", "forty-one");

      UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record));

      assertThat(record.getValues()).containsOnlyKeys("name");
      assertThat(record.getErrors()).allSatisfy(error -> assertThat(error).isInstanceOf(BadInputStatusMessage.class));
      assertThat(record.getErrors()).extracting(QStatusMessage::getMessage).containsExactly(
         "Id must be a whole number.", "Quantity must be a whole number.", "Serial must be a whole number.", "Price must be a number.",
         "Due Date must be a date.", "Starts At must be a time.", "Seen At must be a date and time.", "unlabelled must be a whole number.");

      ///////////////////////////////////////////////////////////////
      // a second pass finds nothing left to refuse (or to refuse twice) //
      ///////////////////////////////////////////////////////////////
      UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record));
      assertThat(record.getErrors()).hasSize(8);
   }



   /*******************************************************************************
    ** The associated records a record carries get the types of their own
    ** table's fields; a name that is no association of the table is left.
    *******************************************************************************/
   @Test
   void theAssociatedRecordsARecordCarriesAreTypedToo()
   {
      QRecord child   = new QRecord().withValue("id", "7").withValue("parentId", "41").withValue("weight", "2.50");
      QRecord broken  = new QRecord().withValue("weight", "heavy");
      QRecord unknown = new QRecord().withValue("id", "7");
      QRecord record  = new QRecord().withValue("id", "41").withAssociatedRecords("children", new ArrayList<>(List.of(child, broken)))
         .withAssociatedRecords("notAnAssociation", new ArrayList<>(List.of(unknown)));

      UserSuppliedValueTypes.apply(input(QInputSource.USER), parent, List.of(record));

      assertThat(child.getValue("id")).isEqualTo(7L);
      assertThat(child.getValue("parentId")).isEqualTo(41);
      assertThat(child.getValue("weight")).isEqualTo(new BigDecimal("2.50"));
      assertThat(broken.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Weight must be a number.");
      assertThat(unknown.getValue("id")).isEqualTo("7");
   }



   /*******************************************************************************
    ** The versions an update expects are keyed by the primary key as text when
    ** they come from a request: they get the types of the key and of the
    ** version field.
    *******************************************************************************/
   @Test
   void theVersionsAPersonsUpdateExpectsAreTypedLikeTheRecords()
   {
      QRecord     good  = new QRecord().withValue("id", 41);
      QRecord     bad   = new QRecord().withValue("id", 42);
      UpdateInput input = input(QInputSource.USER).withRecords(List.of(good, bad));
      Map<Serializable, Serializable> sent = new LinkedHashMap<>();
      sent.put("41", "2026-11-20T10:15:30Z");
      sent.put("42", "not-a-version");
      sent.put("not-a-key", "2026-11-20T10:15:30Z");
      input.setExpectedVersions(sent);

      UserSuppliedValueTypes.applyToExpectedVersions(input, parent);

      assertThat(input.getExpectedVersions()).containsOnly(Map.entry(41, Instant.parse("2026-11-20T10:15:30Z")));
      assertThat(good.getErrors()).isEmpty();
      assertThat(bad.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("The version this change was made from is not valid.");

      /////////////////////////////////////////////////////////////////////////////////////////
      // two versions for one record are left as sent, for the version check itself to refuse //
      /////////////////////////////////////////////////////////////////////////////////////////
      Map<Serializable, Serializable> conflicting = new LinkedHashMap<>();
      conflicting.put("41", "2026-11-20T10:15:30Z");
      conflicting.put(41, "2026-11-21T10:15:30Z");
      input.setExpectedVersions(conflicting);
      UserSuppliedValueTypes.applyToExpectedVersions(input, parent);
      assertThat(input.getExpectedVersions()).isSameAs(conflicting);

      //////////////////////////////////////////////////////////////////
      // left alone: code's own update, and a table without a version //
      //////////////////////////////////////////////////////////////////
      UpdateInput system = input(QInputSource.SYSTEM).withExpectedVersions(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(system, parent);
      assertThat(system.getExpectedVersions()).isSameAs(sent);
      UpdateInput unversioned = input(QInputSource.USER).withExpectedVersions(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(unversioned, QContext.getQInstance().getTable(CHILD));
      assertThat(unversioned.getExpectedVersions()).isSameAs(sent);
      UserSuppliedValueTypes.applyToExpectedVersions(null, parent);
      UserSuppliedValueTypes.applyToExpectedVersions(input(QInputSource.USER), parent);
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
      assertThat(stored(41).getValue("quantity")).isEqualTo(7);
      assertThat(stored(41).getValue("name")).isEqualTo("Widget");

      SEEN.clear();
      new UpdateAction().execute(new UpdateInput(PARENT).withRecord(new QRecord().withValue("id", "41").withValue("quantity", "8")));
      assertThat(SEEN.get(0).values().get("id")).as("a write made by code is handed over as it was built").isEqualTo("41");
      assertThat(stored(41).getValueInteger("quantity")).isEqualTo(8);

      SEEN.clear();
      QRecord refused = new UpdateAction().execute(new UpdateInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("id", "41").withValue("quantity", "many").withValue("name", "Changed"))).getRecords().get(0);
      assertThat(refused.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Quantity must be a whole number.");
      assertThat(SEEN.get(0).values()).as("the value that was refused is not handed over").doesNotContainKey("quantity");
      assertThat(stored(41).getValueString("name")).as("a refused record is not stored").isEqualTo("Widget");
   }



   /*******************************************************************************
    ** A caller that only validates (a preview, as bulk edit does) gets the same
    ** typing as an update that executes.
    *******************************************************************************/
   @Test
   void aPreviewOfAPersonsUpdateIsTypedToo() throws QException
   {
      QRecord     stored = new InsertAction().execute(new InsertInput(PARENT).withRecord(new QRecord().withValue("id", 41).withValue("quantity", 5))).getRecords().get(0);
      QRecord     record = new QRecord().withValue("id", "41").withValue("quantity", "7");
      UpdateInput input  = new UpdateInput(PARENT).withInputSource(QInputSource.USER).withRecord(record);
      SEEN.clear();

      new UpdateAction().performValidations(input, Optional.of(List.of(stored)), true);

      assertThat(record.getValue("id")).isEqualTo(41);
      assertThat(record.getValue("quantity")).isEqualTo(7);
      assertThat(SEEN.get(0).foundStored()).isTrue();
   }



   /*******************************************************************************
    ** Through the insert action: a person's values reach a pre-insert
    ** customizer as the types of their fields, and one that is not of its
    ** field's type refuses the record.
    *******************************************************************************/
   @Test
   void aPreInsertCustomizerIsHandedAPersonsValuesAsTheirFieldsTypes() throws QException
   {
      QRecord inserted = new InsertAction().execute(new InsertInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("name", "Gizmo").withValue("quantity", "3").withValue("price", "5").withValue("active", "true"))).getRecords().get(0);
      assertThat(inserted.getErrors()).isEmpty();
      assertThat(SEEN.get(0).values().get("quantity")).isEqualTo(3);
      assertThat(SEEN.get(0).values().get("price")).isEqualTo(new BigDecimal("5"));
      assertThat(SEEN.get(0).values().get("active")).isEqualTo(true);

      QRecord refused = new InsertAction().execute(new InsertInput(PARENT).withInputSource(QInputSource.USER)
         .withRecord(new QRecord().withValue("name", "Gadget").withValue("price", "cheap"))).getRecords().get(0);
      assertThat(refused.getErrors()).extracting(QStatusMessage::getMessage).containsExactly("Price must be a number.");
      assertThat(refused.getValue("id")).as("a refused record is not stored").isNull();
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
   private static QRecord stored(Serializable id) throws QException
   {
      return (new GetAction().executeForRecord(new GetInput(PARENT).withPrimaryKey(id)));
   }
}
