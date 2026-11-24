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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.ConditionalUpdateAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.ConditionalUpdateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QIcon;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QFieldSection;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Tier;
import com.kingsrook.qqq.backend.core.model.statusmessages.NotFoundStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.QErrorMessage;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.bulk.edit.BulkEditTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A person's write does not set a field that is not editable: an update that
 ** would change one, and an insert that carries one, are refused before
 ** anything is written; a value equal to the stored one is no attempt; the
 ** system's writes, and the fields the writing code says it decided, are not
 ** held to it.
 *******************************************************************************/
class NonEditableFieldsTest extends BaseTest
{
   private static final String TABLE = TestUtils.TABLE_NAME_PERSON_MEMORY;

   private static final List<Set<String>> FIELDS_A_CUSTOMIZER_SAW = new CopyOnWriteArrayList<>();



   /*******************************************************************************
    ** Records the names of the fields of every record it is handed.
    *******************************************************************************/
   public static class FieldRecorder implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         records.forEach(record -> FIELDS_A_CUSTOMIZER_SAW.add(new TreeSet<>(record.getValues().keySet())));
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         records.forEach(record -> FIELDS_A_CUSTOMIZER_SAW.add(new TreeSet<>(record.getValues().keySet())));
         return (records);
      }
   }



   /*******************************************************************************
    ** Two people, written by the system; their email is not editable.
    *******************************************************************************/
   @BeforeEach
   void twoPeopleWhoseEmailIsNotEditable() throws QException
   {
      QCodeReference recorder = new QCodeReference(FieldRecorder.class);
      table().withCustomizer(TableCustomizers.PRE_INSERT_RECORD, recorder).withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, recorder);
      table().getField("email").setIsEditable(false);

      TestUtils.insertRecords(table(), List.of(
         new QRecord().withValue("id", 1).withValue("firstName", "Ada").withValue("lastName", "Lovelace").withValue("email", "ada@example.com"),
         new QRecord().withValue("id", 2).withValue("firstName", "Grace").withValue("lastName", "Hopper").withValue("email", "grace@example.com")));
      FIELDS_A_CUSTOMIZER_SAW.clear();
   }



   /*******************************************************************************
    ** An update that would change a field that is not editable is refused as a
    ** whole: the error names the field and does not repeat the value, nothing of
    ** the record is stored, and no customizer is handed it.
    *******************************************************************************/
   @Test
   void anUpdateThatWouldChangeAFieldThatIsNotEditableIsRefusedAndNothingIsStored() throws QException
   {
      List<String> before = people();

      QRecord refused = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("email", "forged@example.com"));
      assertThat(messages(refused)).containsExactly("Email cannot be changed.");
      assertThat(messages(refused).toString()).doesNotContain("forged");
      assertThat(people()).as("not even the rest of the record is stored").isEqualTo(before);
      assertThat(FIELDS_A_CUSTOMIZER_SAW).as("no customizer was handed it").isEmpty();

      QRecord cleared = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("email", null));
      assertThat(messages(cleared)).as("to clear it is to change it").containsExactly("Email cannot be changed.");
      assertThat(people()).isEqualTo(before);
   }



   /*******************************************************************************
    ** A value equal to the stored one is no attempt to change it: a client may
    ** send a whole record back.  It is taken out of the record, the rest is
    ** stored.  A date-time is the same when it is the stored instant, as an
    ** instant or as the text a client read.
    *******************************************************************************/
   @Test
   void aValueEqualToTheStoredOneIsAcceptedAndTakenOut() throws QException
   {
      Instant created = createDateOf(1);

      QRecord whole = update(QInputSource.USER, new QRecord().withValue("id", "1").withValue("firstName", "Changed")
         .withValue("email", "ada@example.com").withValue("createDate", created.toString()).withValue("modifyDate", "2001-01-01T00:00:00Z"));
      assertThat(messages(whole)).isEmpty();
      assertThat(people()).contains("1 Changed Lovelace ada@example.com");
      assertThat(createDateOf(1)).isEqualTo(created);
      assertThat(FIELDS_A_CUSTOMIZER_SAW).as("the customizer is handed the change, not the fields that were sent back")
         .isNotEmpty().allSatisfy(fields -> assertThat(fields).contains("firstName").doesNotContain("email", "createDate"));

      assertThat(messages(update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("lastName", "Byron").withValue("createDate", created)))).isEmpty();
      assertThat(people()).contains("1 Changed Byron ada@example.com");
   }



   /*******************************************************************************
    ** The date a record was created is such a field: a changed one refuses the
    ** update.  The modify date is the server's on every update, so what is sent
    ** for it sets nothing and refuses nothing.
    *******************************************************************************/
   @Test
   void aChangedCreateDateRefusesTheUpdateAndAModifyDateIsNotLookedAt() throws QException
   {
      Instant created = createDateOf(1);

      QRecord refused = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("createDate", "2001-01-01T00:00:00Z"));
      assertThat(messages(refused)).containsExactly("Create Date cannot be changed.");
      assertThat(createDateOf(1)).isEqualTo(created);
      assertThat(people()).contains("1 Ada Lovelace ada@example.com");

      QRecord stored = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("modifyDate", "2001-01-01T00:00:00Z"));
      assertThat(messages(stored)).isEmpty();
      assertThat(people()).contains("1 Changed Lovelace ada@example.com");
   }



   /*******************************************************************************
    ** The system changes such a field, as it always has; so does code that
    ** writes for a person and says that it decided the field; and a field the
    ** table says is editable is a person's to change.
    *******************************************************************************/
   @Test
   void theSystemAndCodeThatSaysItDecidedTheFieldAreNotHeldToIt() throws QException
   {
      assertThat(messages(update(QInputSource.SYSTEM, new QRecord().withValue("id", 1).withValue("email", "system@example.com")))).isEmpty();
      assertThat(people()).contains("1 Ada Lovelace system@example.com");

      UpdateInput forAPerson = new UpdateInput(TABLE).withInputSource(QInputSource.USER).withServerDecidedFields(Set.of("email"));
      forAPerson.setRecords(List.of(new QRecord().withValue("id", 2).withValue("email", "decided@example.com")));
      assertThat(messages(new UpdateAction().execute(forAPerson).getRecords().get(0))).isEmpty();
      assertThat(people()).contains("2 Grace Hopper decided@example.com");

      table().getField("email").setIsEditable(true);
      assertThat(messages(update(QInputSource.USER, new QRecord().withValue("id", 2).withValue("email", "mine@example.com")))).isEmpty();
      assertThat(people()).contains("2 Grace Hopper mine@example.com");
   }



   /*******************************************************************************
    ** Each record is held to it by itself: the one that would change the field is
    ** refused and put back at its place, the other is stored.
    *******************************************************************************/
   @Test
   void oneRefusedRecordDoesNotStopTheOthers() throws QException
   {
      UpdateInput input = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      input.setRecords(new ArrayList<>(List.of(
         new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("email", "forged@example.com"),
         new QRecord().withValue("id", 2).withValue("firstName", "Changed"))));
      List<QRecord> output = new UpdateAction().execute(input).getRecords();

      assertThat(output).hasSize(2);
      assertThat(messages(output.get(0))).containsExactly("Email cannot be changed.");
      assertThat(messages(output.get(1))).isEmpty();
      assertThat(people()).containsExactlyInAnyOrder("1 Ada Lovelace ada@example.com", "2 Changed Hopper grace@example.com");
   }



   /*******************************************************************************
    ** A person's insert that carries a value for a field that is not editable is
    ** refused and nothing is stored.  No value, blank text and the field's own
    ** default are not an attempt.  The key, and the dates the server sets
    ** whatever it is sent, are not looked at.  The system, and code that says it
    ** decided the field, set it.
    *******************************************************************************/
   @Test
   void anInsertThatCarriesAFieldThatIsNotEditableIsRefused() throws QException
   {
      List<String> before = people();

      QRecord refused = insert(QInputSource.USER, null, new QRecord().withValue("firstName", "Alan").withValue("lastName", "Turing").withValue("email", "sent@example.com"));
      assertThat(messages(refused)).containsExactly("Email cannot be set.");
      assertThat(messages(refused).toString()).doesNotContain("sent@");
      assertThat(people()).isEqualTo(before);
      assertThat(FIELDS_A_CUSTOMIZER_SAW).isEmpty();

      QRecord stored = insert(QInputSource.USER, null, new QRecord().withValue("id", 3).withValue("firstName", "Alan").withValue("lastName", "Turing")
         .withValue("email", "").withValue("createDate", "2001-01-01T00:00:00Z").withValue("modifyDate", "2001-01-01T00:00:00Z"));
      assertThat(messages(stored)).isEmpty();
      assertThat(people()).anyMatch(person -> person.startsWith("3 Alan Turing") && !person.contains("@"));
      assertThat(createDateOf(3)).as("the server sets the dates of an insert").isAfter(Instant.parse("2020-01-01T00:00:00Z"));

      table().getField("email").setDefaultValue("unknown@example.com");
      assertThat(messages(insert(QInputSource.USER, null, new QRecord().withValue("id", 4).withValue("firstName", "Kurt").withValue("lastName", "Goedel").withValue("email", "unknown@example.com")))).isEmpty();
      assertThat(people()).contains("4 Kurt Goedel unknown@example.com");

      assertThat(messages(insert(QInputSource.SYSTEM, null, new QRecord().withValue("id", 5).withValue("firstName", "Emmy").withValue("lastName", "Noether").withValue("email", "system@example.com")))).isEmpty();
      assertThat(messages(insert(QInputSource.USER, Set.of("email"), new QRecord().withValue("id", 6).withValue("firstName", "Mary").withValue("lastName", "Somerville").withValue("email", "decided@example.com")))).isEmpty();
      assertThat(people()).contains("5 Emmy Noether system@example.com", "6 Mary Somerville decided@example.com");
   }



   /*******************************************************************************
    ** Records sent with their parent are held to it with the parent, before
    ** anything is written: a line whose field that is not editable would change,
    ** and a new line that carries one, refuse the order.  The field that joins a
    ** line to its order is set from the order by the actions themselves, so it
    ** may be not editable.
    *******************************************************************************/
   @Test
   void recordsSentWithTheirParentAreHeldToItWithTheParent() throws QException
   {
      QContext.getQSession().withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 1);
      QTableMetaData lines = QContext.getQInstance().getTable(TestUtils.TABLE_NAME_LINE_ITEM);
      lines.getField("sku").setIsEditable(false);
      lines.getField("orderId").setIsEditable(false);

      InsertInput withALineThatCarriesIt = new InsertInput(TestUtils.TABLE_NAME_ORDER).withInputSource(QInputSource.USER);
      withALineThatCarriesIt.setRecords(List.of(new QRecord().withValue("storeId", 1).withValue("orderNo", "ORD1")
         .withAssociatedRecord("orderLine", new QRecord().withValue("sku", "SENT").withValue("quantity", 1))));
      assertThat(messages(new InsertAction().execute(withALineThatCarriesIt).getRecords().get(0))).containsExactly("A record of orderLine that was sent with it was refused.");
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_ORDER)).as("the order is not written without its line").isEmpty();

      ///////////////////////////////////////////////////////////////////////////
      // an order and a line, written by the system, to change as a person     //
      ///////////////////////////////////////////////////////////////////////////
      InsertInput bySystem = new InsertInput(TestUtils.TABLE_NAME_ORDER);
      bySystem.setRecords(List.of(new QRecord().withValue("storeId", 1).withValue("orderNo", "ORD2")
         .withAssociatedRecord("orderLine", new QRecord().withValue("sku", "BASIC1").withValue("quantity", 1))));
      Serializable orderId = new InsertAction().execute(bySystem).getRecords().get(0).getValue("id");
      Serializable lineId  = TestUtils.queryTable(TestUtils.TABLE_NAME_LINE_ITEM).get(0).getValue("id");

      UpdateInput changingTheLine = new UpdateInput(TestUtils.TABLE_NAME_ORDER).withInputSource(QInputSource.USER);
      changingTheLine.setRecords(List.of(new QRecord().withValue("id", orderId).withValue("orderNo", "ORD2-A")
         .withAssociatedRecord("orderLine", new QRecord().withValue("id", lineId).withValue("sku", "FORGED").withValue("quantity", 9))));
      assertThat(messages(new UpdateAction().execute(changingTheLine).getRecords().get(0))).containsExactly("A record of orderLine that was sent with it was refused.");
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_ORDER).get(0).getValueString("orderNo")).as("the order is not changed without its line").isEqualTo("ORD2");
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_LINE_ITEM).get(0).getValueInteger("quantity")).isEqualTo(1);

      UpdateInput sendingTheLineBack = new UpdateInput(TestUtils.TABLE_NAME_ORDER).withInputSource(QInputSource.USER);
      sendingTheLineBack.setRecords(List.of(new QRecord().withValue("id", orderId).withValue("orderNo", "ORD2-A")
         .withAssociatedRecord("orderLine", new QRecord().withValue("id", lineId).withValue("sku", "BASIC1").withValue("orderId", orderId).withValue("quantity", 9))
         .withAssociatedRecord("orderLine", new QRecord().withValue("quantity", 2))));
      assertThat(messages(new UpdateAction().execute(sendingTheLineBack).getRecords().get(0))).isEmpty();
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_ORDER).get(0).getValueString("orderNo")).isEqualTo("ORD2-A");
      List<QRecord> stored = TestUtils.queryTable(TestUtils.TABLE_NAME_LINE_ITEM);
      assertThat(stored).as("the line sent back whole is changed; the new line is joined to its order by the action").hasSize(2)
         .allSatisfy(line -> assertThat(line.getValue("orderId")).isEqualTo(orderId));
      assertThat(stored.stream().map(line -> line.getValueInteger("quantity")).sorted().toList()).containsExactly(2, 9);
   }



   /*******************************************************************************
    ** What a screen asks before it shows a person what an update will do says
    ** the same, with the stored records it is given or without them.
    *******************************************************************************/
   @Test
   void aPreviewSaysTheSame() throws QException
   {
      for(boolean withStoredRecords : List.of(true, false))
      {
         UpdateInput input = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
         input.setRecords(new ArrayList<>(List.of(
            new QRecord().withValue("id", 1).withValue("email", "forged@example.com"),
            new QRecord().withValue("id", 2).withValue("firstName", "Changed").withValue("email", "grace@example.com"))));
         new UpdateAction().performValidations(input, withStoredRecords ? Optional.of(TestUtils.queryTable(TABLE)) : Optional.empty(), true);

         assertThat(messages(input.getRecords().get(0))).as("stored records given: " + withStoredRecords).containsExactly("Email cannot be changed.");
         assertThat(messages(input.getRecords().get(1))).isEmpty();
      }

      InsertInput insertInput = new InsertInput(TABLE).withInputSource(QInputSource.USER);
      insertInput.setRecords(new ArrayList<>(List.of(new QRecord().withValue("firstName", "Alan").withValue("lastName", "Turing").withValue("email", "sent@example.com"))));
      new InsertAction().performValidations(insertInput, true, false);
      assertThat(messages(insertInput.getRecords().get(0))).containsExactly("Email cannot be set.");
   }



   /*******************************************************************************
    ** Bulk edit offers only editable fields; told to change one that is not, it
    ** changes no record.
    *******************************************************************************/
   @Test
   void bulkEditOfAFieldThatIsNotEditableChangesNoRecord() throws QException
   {
      List<String> before = people();

      for(boolean fullValidation : List.of(true, false))
      {
         RunProcessInput input = new RunProcessInput();
         input.setProcessName(TABLE + ".bulkEdit");
         input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, new QQueryFilter().withCriteria(new QFilterCriteria("id", QCriteriaOperator.IN, List.of(1, 2))));
         RunProcessOutput output = new RunProcessAction().execute(input);

         input.addValue(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "email");
         input.addValue("email", "bulk@example.com");
         input.addValue(StreamedETLWithFrontendProcess.FIELD_DO_FULL_VALIDATION, fullValidation);
         input.setProcessUUID(output.getProcessUUID());
         for(String startAfterStep : List.of("edit", "review", "review"))
         {
            input.setStartAfterStep(startAfterStep);
            output = new RunProcessAction().execute(input);
            if(output.getException().isPresent() || output.getProcessState().getNextStepName().filter("result"::equals).isPresent())
            {
               break;
            }
         }
         assertThat(people()).as("full validation: " + fullValidation).isEqualTo(before);
      }
   }



   /*******************************************************************************
    ** A conditional update names fields and has no record to compare: for a
    ** person it does not name a field that is not editable.
    *******************************************************************************/
   @Test
   void aPersonsConditionalUpdateDoesNotNameAFieldThatIsNotEditable()
   {
      ConditionalUpdateInput input = new ConditionalUpdateInput(TABLE)
         .withValue("email", "forged@example.com")
         .withFilter(new QQueryFilter().withCriteria(new QFilterCriteria("id", QCriteriaOperator.EQUALS, 1)));
      input.setInputSource(QInputSource.USER);

      assertThatThrownBy(() -> new ConditionalUpdateAction().execute(input)).isInstanceOf(QBadRequestException.class).hasMessage("Email cannot be changed.");
   }



   /*******************************************************************************
    ** The stored record is found by its key whatever a person is shown of it: on
    ** a table whose key is hidden, a changed value is refused and nothing is
    ** stored, and the stored value sent back is accepted.
    *******************************************************************************/
   @Test
   void aTableWhoseKeyIsHiddenIsHeldTheSame() throws QException
   {
      QInstance instance = TestUtils.defineInstance();
      instance.addTable(new QTableMetaData().withName("hiddenKey").withLabel("Hidden Key").withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false).withIsHidden(true))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("status", QFieldType.STRING).withLabel("Status").withIsEditable(false))
         .withSection(new QFieldSection("identity", new QIcon().withName("badge"), Tier.T1, List.of("name", "status"))));
      reInitInstanceInContext(instance);
      TestUtils.insertRecords(instance.getTable("hiddenKey"), List.of(new QRecord().withValue("id", 1).withValue("name", "a").withValue("status", "NEW")));

      UpdateInput changed = new UpdateInput("hiddenKey").withInputSource(QInputSource.USER);
      changed.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 1).withValue("name", "b").withValue("status", "PAID"))));
      assertThat(messages(new UpdateAction().execute(changed).getRecords().get(0))).containsExactly("Status cannot be changed.");
      assertThat(TestUtils.queryTable("hiddenKey").get(0).getValueString("status")).as("the stored value stays").isEqualTo("NEW");
      assertThat(TestUtils.queryTable("hiddenKey").get(0).getValueString("name")).as("nothing of the record is stored").isEqualTo("a");

      UpdateInput sentBack = new UpdateInput("hiddenKey").withInputSource(QInputSource.USER);
      sentBack.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 1).withValue("name", "b").withValue("status", "NEW"))));
      assertThat(messages(new UpdateAction().execute(sentBack).getRecords().get(0))).isEmpty();
      assertThat(TestUtils.queryTable("hiddenKey").get(0).getValueString("name")).isEqualTo("b");
   }



   /*******************************************************************************
    ** A record there is no stored record for is not written, and is answered as
    ** the update answers a record it does not find: the same with a value for a
    ** field that is not editable as without one.
    *******************************************************************************/
   @Test
   void aRecordThatIsNotFoundIsAnsweredAsNotFound() throws QException
   {
      QRecord withoutSuchAValue = update(QInputSource.USER, new QRecord().withValue("id", 99).withValue("firstName", "Nobody"));
      QRecord withSuchAValue    = update(QInputSource.USER, new QRecord().withValue("id", 99).withValue("firstName", "Nobody").withValue("email", "nobody@example.com"));
      assertThat(withSuchAValue.getErrors()).singleElement().isInstanceOf(NotFoundStatusMessage.class);
      assertThat(messages(withSuchAValue)).containsExactly("No record was found to update for Id = 99").isEqualTo(messages(withoutSuchAValue));
      assertThat(TestUtils.queryTable(TABLE)).as("nothing is stored").extracting(record -> record.getValueInteger("id")).containsExactlyInAnyOrder(1, 2);
   }



   /*******************************************************************************
    ** A value is let through only when it is seen to be the stored one.  For a
    ** field the person is not shown it is refused, whatever it is: also when it
    ** is the stored value.
    *******************************************************************************/
   @Test
   void aValueThatCannotBeComparedIsRefused() throws QException
   {
      List<String> before = TestUtils.queryTable(TABLE).stream().map(record -> record.getValue("id") + " " + record.getValueString("firstName")).sorted().toList();
      table().getField("email").setIsHidden(true);
      QRecord guessed = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("email", "wrong@example.com"));
      QRecord stored  = update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed").withValue("email", "ada@example.com"));
      assertThat(messages(guessed)).containsExactly("Email cannot be changed.");
      assertThat(messages(stored)).as("the stored value of a field the person is not shown is answered as any other").isEqualTo(messages(guessed));
      assertThat(TestUtils.queryTable(TABLE).stream().map(record -> record.getValue("id") + " " + record.getValueString("firstName")).sorted().toList()).as("nothing is stored").isEqualTo(before);
   }



   /*******************************************************************************
    ** Text is the same whatever its line endings: a form sends a line break as
    ** CR LF, whatever is stored.  The record is stored, the field is left as it
    ** is stored.
    *******************************************************************************/
   @Test
   void textIsTheSameWhateverItsLineEndings() throws QException
   {
      table().getField("lastName").setIsEditable(false);
      TestUtils.insertRecords(table(), List.of(new QRecord().withValue("id", 3).withValue("firstName", "Edsger").withValue("lastName", "line one\nline two").withValue("email", "ed@example.com")));

      QRecord sentBack = update(QInputSource.USER, new QRecord().withValue("id", 3).withValue("firstName", "Changed").withValue("lastName", "line one\r\nline two"));
      assertThat(messages(sentBack)).isEmpty();
      QRecord now = TestUtils.queryTable(TABLE).stream().filter(record -> Integer.valueOf(3).equals(record.getValueInteger("id"))).findFirst().orElseThrow();
      assertThat(now.getValueString("firstName")).isEqualTo("Changed");
      assertThat(now.getValueString("lastName")).as("what is stored is left as it is").isEqualTo("line one\nline two");

      QRecord changed = update(QInputSource.USER, new QRecord().withValue("id", 3).withValue("lastName", "line one\r\nline three"));
      assertThat(messages(changed)).as("other text is a change").isNotEmpty();
   }



   /*******************************************************************************
    ** The stored record is read for this only when a record carries a value for
    ** a field that is not editable.
    *******************************************************************************/
   @Test
   void theStoredRecordIsReadOnlyWhenThereIsSomethingToCompare() throws QException
   {
      MemoryRecordStore.resetStatistics();
      MemoryRecordStore.setCollectStatistics(true);
      update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Changed"));
      int queriesOfAnOrdinaryUpdate = queries();

      MemoryRecordStore.resetStatistics();
      update(QInputSource.USER, new QRecord().withValue("id", 1).withValue("firstName", "Again").withValue("email", "ada@example.com"));
      int queriesWithAFieldSentBack = queries();
      MemoryRecordStore.setCollectStatistics(false);

      assertThat(queriesWithAFieldSentBack).isEqualTo(queriesOfAnOrdinaryUpdate + 1);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static int queries()
   {
      return (MemoryRecordStore.getStatistics().getOrDefault(MemoryRecordStore.STAT_QUERIES_RAN, 0));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord update(QInputSource source, QRecord record) throws QException
   {
      UpdateInput input = new UpdateInput(TABLE).withInputSource(source);
      input.setRecords(new ArrayList<>(List.of(record)));
      return (new UpdateAction().execute(input).getRecords().get(0));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord insert(QInputSource source, Set<String> serverDecidedFields, QRecord record) throws QException
   {
      InsertInput input = new InsertInput(TABLE).withInputSource(source).withServerDecidedFields(serverDecidedFields);
      input.setRecords(new ArrayList<>(List.of(record)));
      return (new InsertAction().execute(input).getRecords().get(0));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<String> messages(QRecord record)
   {
      return (record.getErrors() == null ? List.of() : record.getErrors().stream().map(QErrorMessage::getMessage).toList());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QTableMetaData table()
   {
      return (QContext.getQInstance().getTable(TABLE));
   }



   /*******************************************************************************
    ** Every person, as "id first last email", read as the system.
    *******************************************************************************/
   private static List<String> people() throws QException
   {
      return (TestUtils.queryTable(TABLE).stream()
         .map(record -> record.getValue("id") + " " + record.getValueString("firstName") + " " + record.getValueString("lastName") + " " + record.getValueString("email"))
         .sorted().toList());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Instant createDateOf(Integer id) throws QException
   {
      return (TestUtils.queryTable(TABLE).stream().filter(record -> id.equals(record.getValueInteger("id"))).findFirst().orElseThrow().getValueInstant("createDate"));
   }

}
