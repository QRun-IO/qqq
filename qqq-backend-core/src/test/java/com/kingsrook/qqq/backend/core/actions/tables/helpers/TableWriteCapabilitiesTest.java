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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.metadata.TableMetaDataAction;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerInterface;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.ConditionalUpdateAction;
import com.kingsrook.qqq.backend.core.actions.tables.DeleteAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.ReplaceAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.metadata.TableMetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.personalization.TableMetaDataPersonalizerInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.replace.ReplaceInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.ConditionalUpdateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.UniqueKey;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.bulk.edit.BulkEditTransformStep;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A person's insert, update or delete of a table that does not have the
 ** capability for it is refused by the write actions themselves, before
 ** anything is read or written.  A write by the system is not checked.
 **
 ** And a person's update does not set the date a record was created
 ** ({@link ServerSetCreateDate}).
 *******************************************************************************/
class TableWriteCapabilitiesTest extends BaseTest
{
   private static final String TABLE = TestUtils.TABLE_NAME_PERSON_MEMORY;

   private static final AtomicInteger CUSTOMIZER_CALLS = new AtomicInteger();

   private static final List<Set<String>> FIELDS_AN_UPDATE_CUSTOMIZER_SAW = new CopyOnWriteArrayList<>();



   /*******************************************************************************
    ** Counts every call made to it before a write.
    *******************************************************************************/
   public static class CallCounter implements TableCustomizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preInsert(InsertInput insertInput, List<QRecord> records, boolean isPreview) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preUpdate(UpdateInput updateInput, List<QRecord> records, boolean isPreview, Optional<List<QRecord>> oldRecordList) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         records.forEach(record -> FIELDS_AN_UPDATE_CUSTOMIZER_SAW.add(new TreeSet<>(record.getValues().keySet())));
         return (records);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public List<QRecord> preDelete(DeleteInput deleteInput, List<QRecord> records, boolean isPreview) throws QException
      {
         CUSTOMIZER_CALLS.incrementAndGet();
         return (records);
      }
   }



   /*******************************************************************************
    ** Three people, written by the system, and a customizer that counts.
    *******************************************************************************/
   @BeforeEach
   void threePeople() throws QException
   {
      QCodeReference counter = new QCodeReference(CallCounter.class);
      table()
         .withCustomizer(TableCustomizers.PRE_INSERT_RECORD, counter)
         .withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, counter)
         .withCustomizer(TableCustomizers.PRE_DELETE_RECORD, counter);
      seed();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void seed() throws QException
   {
      TestUtils.insertRecords(table(), List.of(
         new QRecord().withValue("id", 1).withValue("firstName", "Ada").withValue("lastName", "Lovelace"),
         new QRecord().withValue("id", 2).withValue("firstName", "Grace").withValue("lastName", "Hopper"),
         new QRecord().withValue("id", 3).withValue("firstName", "Edsger").withValue("lastName", "Dijkstra")));
      CUSTOMIZER_CALLS.set(0);
      FIELDS_AN_UPDATE_CUSTOMIZER_SAW.clear();
   }



   /*******************************************************************************
    ** The date a record was created is the server's.  What a person's update
    ** carries for it, changed or as it is stored, is taken out before a
    ** customizer sees the record: the rest of the update is stored and the date
    ** stays.  The system's update sets it, as before; and so does a person's,
    ** on a table that says its create date is editable.
    *******************************************************************************/
   @Test
   void aPersonsUpdateDoesNotSetTheDateARecordWasCreated() throws QException
   {
      Instant created = createDateOf(2);
      assertThat(created).as("set by the server on insert").isNotNull();

      UpdateInput changed = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      changed.setRecords(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Changed").withValue("createDate", "2001-01-01T00:00:00Z")));
      assertThat(new UpdateAction().execute(changed).getRecords().get(0).getErrors()).isEmpty();
      assertThat(people()).contains("2 Changed Hopper");
      assertThat(createDateOf(2)).as("a changed create date is not stored").isEqualTo(created);
      assertThat(FIELDS_AN_UPDATE_CUSTOMIZER_SAW).as("and no customizer saw it").isNotEmpty().allSatisfy(fields -> assertThat(fields).doesNotContain("createDate"));

      UpdateInput unchanged = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      unchanged.setRecords(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Again").withValue("createDate", created)));
      assertThat(new UpdateAction().execute(unchanged).getRecords().get(0).getErrors()).as("a record sent back whole is stored").isEmpty();
      assertThat(people()).contains("2 Again Hopper");
      assertThat(createDateOf(2)).isEqualTo(created);

      UpdateInput preview = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      preview.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("createDate", "2001-01-01T00:00:00Z"))));
      new UpdateAction().performValidations(preview, Optional.empty(), true);
      assertThat(preview.getRecords().get(0).getValues()).as("a preview shows what will be stored").doesNotContainKey("createDate");

      Instant     backfilled = Instant.parse("2001-01-01T00:00:00Z");
      UpdateInput system     = new UpdateInput(TABLE).withRecord(new QRecord().withValue("id", 2).withValue("createDate", backfilled));
      new UpdateAction().execute(system);
      assertThat(createDateOf(2)).as("the system sets it").isEqualTo(backfilled);

      table().getField("createDate").setIsEditable(true);
      new UpdateAction().execute(changed.withRecords(List.of(new QRecord().withValue("id", 2).withValue("createDate", "2002-02-02T00:00:00Z"))));
      assertThat(createDateOf(2)).as("a table that says its create date is editable is taken at its word").isEqualTo(Instant.parse("2002-02-02T00:00:00Z"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Instant createDateOf(Integer id) throws QException
   {
      return (TestUtils.queryTable(TABLE).stream().filter(record -> id.equals(record.getValueInteger("id"))).findFirst().orElseThrow().getValueInstant("createDate"));
   }



   /*******************************************************************************
    ** For each write capability that is off: a person's write of that kind is
    ** refused, with nothing read, nothing written and no customizer called; the
    ** other kinds of write are still a person's to make.
    *******************************************************************************/
   @Test
   void aPersonsInsertWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten() throws QException
   {
      aPersonsWriteWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten(Capability.TABLE_INSERT);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsUpdateWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten() throws QException
   {
      aPersonsWriteWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten(Capability.TABLE_UPDATE);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void aPersonsDeleteWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten() throws QException
   {
      aPersonsWriteWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten(Capability.TABLE_DELETE);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void aPersonsWriteWithoutTheCapabilityIsRefusedBeforeAnythingIsReadOrWritten(Capability off) throws QException
   {
      table().withoutCapability(off);
      List<String> before = people();

      MemoryRecordStore.resetStatistics();
      MemoryRecordStore.setCollectStatistics(true);
      CUSTOMIZER_CALLS.set(0);

      assertThatThrownBy(() -> write(off, QInputSource.USER))
         .as("a person's write, without " + off)
         .isInstanceOf(QPermissionDeniedException.class)
         .hasMessage(switch(off)
         {
            case TABLE_INSERT -> "Records cannot be added to Person Memory.";
            case TABLE_UPDATE -> "Records of Person Memory cannot be changed.";
            default -> "Records of Person Memory cannot be deleted.";
         });

      assertThat(MemoryRecordStore.getStatistics()).as("nothing was read or written, without " + off).isEmpty();
      MemoryRecordStore.setCollectStatistics(false);
      assertThat(CUSTOMIZER_CALLS.get()).as("no customizer was called, without " + off).isZero();
      assertThat(people()).as("every row is what it was, without " + off).isEqualTo(before);

      for(Capability on : List.of(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE))
      {
         if(on != off)
         {
            write(on, QInputSource.USER);
         }
      }
      assertThat(people()).as("the writes the table does take were made, without " + off).isNotEqualTo(before);
   }



   /*******************************************************************************
    ** The system writes a table that has no write capability at all.
    *******************************************************************************/
   @Test
   void aWriteByTheSystemIsNotChecked() throws QException
   {
      table().withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);

      write(Capability.TABLE_INSERT, QInputSource.SYSTEM);
      write(Capability.TABLE_UPDATE, QInputSource.SYSTEM);
      write(Capability.TABLE_DELETE, QInputSource.SYSTEM);

      assertThat(people()).containsExactlyInAnyOrder("1 Ada Lovelace", "2 Changed Hopper", "4 Alan Turing");
      assertThat(CUSTOMIZER_CALLS.get()).as("each write ran").isEqualTo(3);

      ////////////////////////////////////////////////////////////////////
      // and an input that does not say who it is from is the system's //
      ////////////////////////////////////////////////////////////////////
      new UpdateAction().execute(new UpdateInput(TABLE).withRecord(new QRecord().withValue("id", 1).withValue("firstName", "Augusta")));
      assertThat(people()).contains("1 Augusta Lovelace");
   }



   /*******************************************************************************
    ** What a screen asks before it shows a person what a write will do is
    ** refused as the write is.
    *******************************************************************************/
   @Test
   void aPreviewOfAPersonsWriteIsRefusedToo() throws QException
   {
      table().withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);
      List<String> before = people();

      InsertInput insertInput = new InsertInput(TABLE).withInputSource(QInputSource.USER);
      insertInput.setRecords(new ArrayList<>(List.of(new QRecord().withValue("firstName", "Alan").withValue("lastName", "Turing"))));
      assertThatThrownBy(() -> new InsertAction().performValidations(insertInput, true, false)).isInstanceOf(QPermissionDeniedException.class);

      UpdateInput updateInput = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      updateInput.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Changed"))));
      assertThatThrownBy(() -> new UpdateAction().performValidations(updateInput, Optional.empty(), true)).isInstanceOf(QPermissionDeniedException.class);
      assertThatThrownBy(() -> new UpdateAction().performValidations(updateInput, Optional.empty(), true, false)).isInstanceOf(QPermissionDeniedException.class);

      DeleteInput deleteInput = new DeleteInput(TABLE).withPrimaryKeys(new ArrayList<>(List.<Serializable>of(3)));
      deleteInput.setInputSource(QInputSource.USER);
      assertThatThrownBy(() -> new DeleteAction().performValidations(deleteInput, Optional.of(List.of()), true)).isInstanceOf(QPermissionDeniedException.class);

      assertThat(CUSTOMIZER_CALLS.get()).isZero();
      assertThat(people()).isEqualTo(before);

      ///////////////////////////////////////////////////
      // the system's previews are what they were      //
      ///////////////////////////////////////////////////
      insertInput.setInputSource(QInputSource.SYSTEM);
      new InsertAction().performValidations(insertInput, true, false);
      updateInput.setInputSource(QInputSource.SYSTEM);
      new UpdateAction().performValidations(updateInput, Optional.empty(), true);
      deleteInput.setInputSource(QInputSource.SYSTEM);
      new DeleteAction().performValidations(deleteInput, Optional.of(List.of()), true);
   }



   /*******************************************************************************
    ** A replace inserts and updates, and deletes when it is asked to: a person's
    ** replace needs the capability for each write it may make.
    *******************************************************************************/
   @Test
   void aPersonsReplaceNeedsEveryCapabilityItUses() throws QException
   {
      table().withoutCapability(Capability.TABLE_DELETE);
      List<String> before = people();

      assertThatThrownBy(() -> new ReplaceAction().execute(replace(QInputSource.USER, true)))
         .isInstanceOf(QPermissionDeniedException.class).hasMessage("Records of Person Memory cannot be deleted.");
      assertThat(people()).isEqualTo(before);

      new ReplaceAction().execute(replace(QInputSource.USER, false));
      assertThat(people()).as("without deletes, the replace is made").containsExactlyInAnyOrder("1 Ada Lovelace", "2 Grace Hopper", "3 Edsger Dijkstra", "4 Alan Turing");

      table().withCapability(Capability.TABLE_DELETE).withoutCapability(Capability.TABLE_INSERT);
      assertThatThrownBy(() -> new ReplaceAction().execute(replace(QInputSource.USER, false)))
         .isInstanceOf(QPermissionDeniedException.class).hasMessage("Records cannot be added to Person Memory.");

      new ReplaceAction().execute(replace(QInputSource.SYSTEM, true));
      assertThat(people()).as("the system's replace is not checked").containsExactlyInAnyOrder("4 Alan Turing");
   }



   /*******************************************************************************
    ** A conditional update is an update.
    *******************************************************************************/
   @Test
   void aPersonsConditionalUpdateIsAnUpdate()
   {
      table().withoutCapability(Capability.TABLE_UPDATE);

      ConditionalUpdateInput input = new ConditionalUpdateInput(TABLE)
         .withValue("firstName", "Changed")
         .withFilter(new QQueryFilter().withCriteria(new QFilterCriteria("id", QCriteriaOperator.EQUALS, 2)));
      input.setInputSource(QInputSource.USER);

      assertThatThrownBy(() -> new ConditionalUpdateAction().execute(input))
         .isInstanceOf(QPermissionDeniedException.class).hasMessage("Records of Person Memory cannot be changed.");
   }



   /*******************************************************************************
    ** A backend that takes no update makes every table on it one that takes none,
    ** unless the table says otherwise.
    *******************************************************************************/
   @Test
   void aCapabilityTheBackendTurnsOffIsHeldToo() throws QException
   {
      QContext.getQInstance().getBackend(TestUtils.MEMORY_BACKEND_NAME).withoutCapability(Capability.TABLE_UPDATE);
      assertThatThrownBy(() -> write(Capability.TABLE_UPDATE, QInputSource.USER)).isInstanceOf(QPermissionDeniedException.class);

      table().withCapability(Capability.TABLE_UPDATE);
      write(Capability.TABLE_UPDATE, QInputSource.USER);
      assertThat(people()).contains("2 Changed Hopper");
   }



   /*******************************************************************************
    ** The table a person's write is held to is the one that person is shown: a
    ** capability a table personalizer takes away from them is not theirs to use.
    ** The system, which the personalizer leaves alone, still makes the write.
    *******************************************************************************/
   @Test
   void aCapabilityAPersonalizerTakesAwayIsHeldToo() throws QException
   {
      QContext.getQInstance().addSupplementalCustomizer(TableMetaDataPersonalizerInterface.CUSTOMIZER_TYPE, new QCodeReference(NoDeleteForAPerson.class));
      List<String> before = people();

      TableMetaDataInput metaDataInput = new TableMetaDataInput();
      metaDataInput.setTableName(TABLE);
      metaDataInput.setInputSource(QInputSource.USER);
      assertThat(new TableMetaDataAction().execute(metaDataInput).getTable().getCapabilities()).as("what a person's screen is told").doesNotContain("TABLE_DELETE").contains("TABLE_UPDATE");

      assertThatThrownBy(() -> write(Capability.TABLE_DELETE, QInputSource.USER))
         .isInstanceOf(QPermissionDeniedException.class).hasMessage("Records of Person Memory cannot be deleted.");
      assertThat(people()).isEqualTo(before);
      assertThat(CUSTOMIZER_CALLS.get()).isZero();

      DeleteInput preview = new DeleteInput(TABLE).withPrimaryKeys(new ArrayList<>(List.<Serializable>of(3)));
      preview.setInputSource(QInputSource.USER);
      assertThatThrownBy(() -> new DeleteAction().performValidations(preview, Optional.of(List.of()), true)).as("a preview refuses the same").isInstanceOf(QPermissionDeniedException.class);

      write(Capability.TABLE_UPDATE, QInputSource.USER);
      write(Capability.TABLE_DELETE, QInputSource.SYSTEM);
      assertThat(people()).as("the writes that are still theirs, and the system's delete, were made").containsExactlyInAnyOrder("1 Ada Lovelace", "2 Changed Hopper");
   }



   /*******************************************************************************
    ** For a person, the people table takes no delete and a last name is required.
    *******************************************************************************/
   public static class NoDeleteForAPerson implements TableMetaDataPersonalizerInterface
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public QTableMetaData execute(TableMetaDataPersonalizerInput input)
      {
         QTableMetaData table = input.getTable();
         if(TABLE.equals(table.getName()) && input.getInputSource() != null && input.getInputSource().isAPerson())
         {
            table = table.clone();
            table.withoutCapability(Capability.TABLE_DELETE);
            table.getField("lastName").setIsRequired(true);
         }
         return (table);
      }
   }



   /*******************************************************************************
    ** A caller that validates without executing is validated against the table
    ** that execute uses: the one the person is shown.
    *******************************************************************************/
   @Test
   void aPreviewValidatesAgainstTheTableThatExecuteUses() throws QException
   {
      QContext.getQInstance().addSupplementalCustomizer(TableMetaDataPersonalizerInterface.CUSTOMIZER_TYPE, new QCodeReference(NoDeleteForAPerson.class));

      InsertInput executed = new InsertInput(TABLE).withInputSource(QInputSource.USER);
      executed.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 4).withValue("firstName", "Alan"))));
      assertThat(new InsertAction().execute(executed).getRecords().get(0).getErrors()).as("execute: a last name is required of a person").isNotEmpty();

      InsertInput insertPreview = new InsertInput(TABLE).withInputSource(QInputSource.USER);
      insertPreview.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 4).withValue("firstName", "Alan"))));
      new InsertAction().performValidations(insertPreview, true, false);
      assertThat(insertPreview.getRecords().get(0).getErrors()).as("the preview of an insert says the same").isNotEmpty();

      UpdateInput updatePreview = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      updatePreview.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("lastName", ""))));
      new UpdateAction().performValidations(updatePreview, Optional.empty(), true);
      assertThat(updatePreview.getRecords().get(0).getErrors()).as("the preview of an update says the same").isNotEmpty();

      UpdateInput updatePreviewAfterItsCustomizer = new UpdateInput(TABLE).withInputSource(QInputSource.USER);
      updatePreviewAfterItsCustomizer.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("lastName", ""))));
      new UpdateAction().performValidations(updatePreviewAfterItsCustomizer, Optional.empty(), true, true);
      assertThat(updatePreviewAfterItsCustomizer.getRecords().get(0).getErrors()).isNotEmpty();

      InsertInput systemPreview = new InsertInput(TABLE);
      systemPreview.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 4).withValue("firstName", "Alan"))));
      new InsertAction().performValidations(systemPreview, true, false);
      assertThat(systemPreview.getRecords().get(0).getErrors()).as("the system is shown the table as it is declared").isEmpty();
   }



   /*******************************************************************************
    ** A source of an application's own that stands for a person.
    *******************************************************************************/
   private static class AKiosk implements InputSource
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public boolean shouldValidateRequiredFields()
      {
         return (true);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public boolean isAPerson()
      {
         return (true);
      }
   }



   /*******************************************************************************
    ** Whether a write is held is a property of its source: one an application
    ** defines for a person is held as QInputSource.USER is, and one that does
    ** not say so is the system's.
    *******************************************************************************/
   @Test
   void aSourceThatSaysItIsAPersonsIsHeld() throws QException
   {
      table().withoutCapability(Capability.TABLE_UPDATE);
      List<String> before = people();

      InputSource aPersonsOwn = new AKiosk();
      UpdateInput held = new UpdateInput(TABLE).withInputSource(aPersonsOwn);
      held.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Changed"))));
      assertThatThrownBy(() -> new UpdateAction().execute(held)).isInstanceOf(QPermissionDeniedException.class);
      assertThat(people()).isEqualTo(before);

      InputSource anIntegration = () -> true;
      assertThat(anIntegration.isAPerson()).as("a source is the system's unless it says otherwise").isFalse();
      assertThat(QInputSource.USER.isAPerson()).isTrue();
      assertThat(QInputSource.SYSTEM.isAPerson()).isFalse();
      UpdateInput notHeld = new UpdateInput(TABLE).withInputSource(anIntegration);
      notHeld.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Changed"))));
      assertThat(new UpdateAction().execute(notHeld).getRecords().get(0).getErrors()).isEmpty();
      assertThat(people()).contains("2 Changed Hopper");
   }



   /*******************************************************************************
    ** The bulk edit of a table that takes no update, and the bulk delete of one
    ** that takes no delete, are refused as a whole: no record is changed, and none
    ** is deleted, with or without the full validation of every record first.
    *******************************************************************************/
   @Test
   void bulkEditAndBulkDeleteAreRefusedAsAWhole() throws QException
   {
      List<String> before = people();
      for(boolean fullValidation : List.of(true, false))
      {
         /////////////////////////////////////////////////////////////////////////////
         // the bulk processes exist: they were defined while the table took writes //
         /////////////////////////////////////////////////////////////////////////////
         table().withoutCapabilities(Capability.TABLE_UPDATE, Capability.TABLE_DELETE);

         Throwable edit = refusalOf(TABLE + ".bulkEdit", fullValidation, List.of("edit", "review", "review"),
            Map.of(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName", "firstName", "Johnny"));
         assertThat(edit).as("bulk edit, full validation " + fullValidation).isNotNull().hasMessageContaining("Records of Person Memory cannot be changed.");
         assertThat(people()).as("no record was changed").isEqualTo(before);

         Throwable delete = refusalOf(TABLE + ".bulkDelete", fullValidation, List.of("review", "review"), Map.of());
         assertThat(delete).as("bulk delete, full validation " + fullValidation).isNotNull().hasMessageContaining("Records of Person Memory cannot be deleted.");
         assertThat(people()).as("no record was deleted").isEqualTo(before);
      }

      ///////////////////////////////////////////////////////////////////
      // and with the capabilities back, the same runs do what they do //
      ///////////////////////////////////////////////////////////////////
      table().withCapabilities(Capability.allWriteCapabilities());
      assertThat(refusalOf(TABLE + ".bulkEdit", true, List.of("edit", "review", "review"),
         Map.of(BulkEditTransformStep.FIELD_ENABLED_FIELDS, "firstName", "firstName", "Johnny"))).isNull();
      assertThat(people()).containsExactlyInAnyOrder("1 Johnny Lovelace", "2 Johnny Hopper", "3 Edsger Dijkstra");
      assertThat(refusalOf(TABLE + ".bulkDelete", true, List.of("review", "review"), Map.of())).isNull();
      assertThat(people()).containsExactlyInAnyOrder("3 Edsger Dijkstra");
   }



   /*******************************************************************************
    ** Run a bulk process over people 1 and 2, step by step, to its end or to the
    ** first refusal, which is returned.
    *******************************************************************************/
   private static Throwable refusalOf(String processName, boolean fullValidation, List<String> startAfterSteps, Map<String, Serializable> values)
   {
      try
      {
         RunProcessInput input = new RunProcessInput();
         input.setProcessName(processName);
         input.addValue(StreamedETLWithFrontendProcess.FIELD_DEFAULT_QUERY_FILTER, new QQueryFilter().withCriteria(new QFilterCriteria("id", QCriteriaOperator.IN, List.of(1, 2))));

         RunProcessOutput output = new RunProcessAction().execute(input);
         if(output.getException().isPresent())
         {
            return (output.getException().get());
         }

         values.forEach(input::addValue);
         input.addValue(StreamedETLWithFrontendProcess.FIELD_DO_FULL_VALIDATION, fullValidation);
         input.setProcessUUID(output.getProcessUUID());
         for(String startAfterStep : startAfterSteps)
         {
            input.setStartAfterStep(startAfterStep);
            output = new RunProcessAction().execute(input);
            if(output.getException().isPresent())
            {
               return (output.getException().get());
            }
            if(output.getProcessState().getNextStepName().filter("result"::equals).isPresent())
            {
               break;
            }
         }
         return (null);
      }
      catch(Exception e)
      {
         return (e);
      }
   }



   /*******************************************************************************
    ** One write of each kind: person 4 is added, person 2 is changed, person 3
    ** is deleted.
    *******************************************************************************/
   private static void write(Capability kind, QInputSource source) throws QException
   {
      switch(kind)
      {
         case TABLE_INSERT ->
         {
            InsertInput input = new InsertInput(TABLE).withInputSource(source);
            input.setRecords(List.of(new QRecord().withValue("id", 4).withValue("firstName", "Alan").withValue("lastName", "Turing")));
            assertThat(new InsertAction().execute(input).getRecords().get(0).getErrors()).isEmpty();
         }
         case TABLE_UPDATE ->
         {
            UpdateInput input = new UpdateInput(TABLE).withInputSource(source);
            input.setRecords(List.of(new QRecord().withValue("id", 2).withValue("firstName", "Changed")));
            assertThat(new UpdateAction().execute(input).getRecords().get(0).getErrors()).isEmpty();
         }
         default ->
         {
            DeleteInput input = new DeleteInput(TABLE).withPrimaryKeys(new ArrayList<>(List.<Serializable>of(3)));
            input.setInputSource(source);
            assertThat(new DeleteAction().execute(input).getDeletedRecordCount()).isEqualTo(1);
         }
      }
   }



   /*******************************************************************************
    ** A replace of everybody by Ada (who is there) and Alan (who is not).
    *******************************************************************************/
   private static ReplaceInput replace(QInputSource source, boolean performDeletes)
   {
      ReplaceInput input = new ReplaceInput();
      input.setTableName(TABLE);
      input.setInputSource(source);
      input.setKey(new UniqueKey("firstName", "lastName"));
      input.setOmitDmlAudit(true);
      input.setPerformDeletes(performDeletes);
      input.setFilter(null);
      input.setRecords(new ArrayList<>(List.of(
         new QRecord().withValue("firstName", "Alan").withValue("lastName", "Turing").withValue("id", 4))));
      return (input);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QTableMetaData table()
   {
      return (QContext.getQInstance().getTable(TABLE));
   }



   /*******************************************************************************
    ** Every person, as "id first last", read as the system.
    *******************************************************************************/
   private static List<String> people() throws QException
   {
      return (TestUtils.queryTable(TABLE).stream()
         .map(record -> record.getValue("id") + " " + record.getValueString("firstName") + " " + record.getValueString("lastName"))
         .sorted().toList());
   }

}
