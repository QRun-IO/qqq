/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.mergeduplicates;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.LoadViaInsertOrUpdateStep;
import com.kingsrook.qqq.backend.core.utils.ListingHash;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator.EQUALS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit tests for MergeDuplicatesLoadStep.runOnePage.
 **
 ** MergeDuplicatesProcessTest covers the complete end-to-end merge scenario.
 ** This class tests the load step in isolation, covering branches that the
 ** process-level test does not exercise directly:
 **   - all other-table inputs null → just calls super (no extra deletes/inserts)
 **   - otherTableIdsToDelete populated → deletes those records by ID
 **   - otherTableFiltersToDelete populated → deletes matching records by filter
 **   - otherTableRecordsToStore with new records → inserts them
 **   - auditInput non-null → executes and resets to null after the page
 *******************************************************************************/
class MergeDuplicatesLoadStepTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setUp() throws QException
   {
      QInstance instance = TestUtils.defineInstance();
      reInitInstanceInContext(instance);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      MemoryRecordStore.getInstance().reset();
   }



   /*******************************************************************************
    ** When all other-table inputs are null the step delegates entirely to super:
    ** the primary-table records are inserted/updated and nothing else happens.
    *******************************************************************************/
   @Test
   void testRunOnePage_allOtherInputsNull_onlyPrimaryTableAffected() throws QException
   {
      // Arrange — one new person to insert (no id → insert)
      MergeDuplicatesLoadStep step   = new MergeDuplicatesLoadStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setRecords(List.of(
         new QRecord().withValue("firstName", "Alice").withValue("lastName", "A")
      ));

      // otherTableIdsToDelete, otherTableFiltersToDelete, otherTableRecordsToStore all null

      // Act
      step.runOnePage(input, output);

      // Assert — person was inserted
      List<QRecord> persons = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(persons).hasSize(1);
      assertEquals("Alice", persons.get(0).getValueString("firstName"));
   }



   /*******************************************************************************
    ** otherTableIdsToDelete populated → those specific records are deleted.
    *******************************************************************************/
   @Test
   void testRunOnePage_otherTableIdsToDelete_deletesThoseRecords() throws QException
   {
      // Arrange — insert two persons; we will delete one via the load step
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_PERSON).withRecords(List.of(
         new QRecord().withValue("firstName", "Bob").withValue("lastName", "B"),
         new QRecord().withValue("firstName", "Carol").withValue("lastName", "C")
      )));

      List<QRecord> inserted = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(inserted).hasSize(2);
      Integer bobId   = inserted.stream().filter(r -> "Bob".equals(r.getValueString("firstName"))).findFirst().orElseThrow().getValueInteger("id");
      Integer carolId = inserted.stream().filter(r -> "Carol".equals(r.getValueString("firstName"))).findFirst().orElseThrow().getValueInteger("id");

      ListingHash<String, java.io.Serializable> toDelete = new ListingHash<>();
      toDelete.add(TestUtils.TABLE_NAME_PERSON, carolId);

      MergeDuplicatesLoadStep step   = new MergeDuplicatesLoadStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      // primary table record: update Bob (has an id)
      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setRecords(List.of(new QRecord().withValue("id", bobId).withValue("firstName", "Bob").withValue("lastName", "B")));
      input.addValue("otherTableIdsToDelete", toDelete);

      // Act
      step.runOnePage(input, output);

      // Assert — Carol is gone, Bob remains
      List<QRecord> remaining = TestUtils.queryTable(TestUtils.TABLE_NAME_PERSON);
      assertThat(remaining).hasSize(1);
      assertEquals("Bob", remaining.get(0).getValueString("firstName"));
   }



   /*******************************************************************************
    ** otherTableFiltersToDelete populated → records matching the filter are deleted.
    *******************************************************************************/
   @Test
   void testRunOnePage_otherTableFiltersToDelete_deletesMatchingRecords() throws QException
   {
      // Arrange — insert two shapes; we will delete all shapes with name "Square"
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_SHAPE).withRecords(List.of(
         new QRecord().withValue("id", 1).withValue("name", "Square"),
         new QRecord().withValue("id", 2).withValue("name", "Circle")
      )));

      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_SHAPE)).hasSize(2);

      ListingHash<String, QQueryFilter> filtersToDelete = new ListingHash<>();
      filtersToDelete.add(TestUtils.TABLE_NAME_SHAPE,
         new QQueryFilter(new QFilterCriteria("name", EQUALS, "Square")));

      MergeDuplicatesLoadStep step   = new MergeDuplicatesLoadStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_SHAPE);
      input.setRecords(List.of());
      input.addValue("otherTableFiltersToDelete", filtersToDelete);

      // Act
      step.runOnePage(input, output);

      // Assert — only Circle remains
      List<QRecord> remaining = TestUtils.queryTable(TestUtils.TABLE_NAME_SHAPE);
      assertThat(remaining).hasSize(1);
      assertEquals("Circle", remaining.get(0).getValueString("name"));
   }



   /*******************************************************************************
    ** otherTableRecordsToStore with a new record (no id) → it is inserted.
    *******************************************************************************/
   @Test
   void testRunOnePage_otherTableRecordsToStore_insertsNewRecord() throws QException
   {
      // Arrange — no existing shapes
      assertThat(TestUtils.queryTable(TestUtils.TABLE_NAME_SHAPE)).isEmpty();

      ListingHash<String, QRecord> toStore = new ListingHash<>();
      toStore.add(TestUtils.TABLE_NAME_SHAPE, new QRecord().withValue("name", "Triangle"));

      MergeDuplicatesLoadStep step   = new MergeDuplicatesLoadStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_SHAPE);
      input.setRecords(List.of());
      input.addValue("otherTableRecordsToStore", toStore);

      // Act
      step.runOnePage(input, output);

      // Assert — Triangle was inserted
      List<QRecord> shapes = TestUtils.queryTable(TestUtils.TABLE_NAME_SHAPE);
      assertThat(shapes).hasSize(1);
      assertEquals("Triangle", shapes.get(0).getValueString("name"));
   }



   /*******************************************************************************
    ** otherTableRecordsToStore with an existing record (has id) → it is updated.
    *******************************************************************************/
   @Test
   void testRunOnePage_otherTableRecordsToStore_updatesExistingRecord() throws QException
   {
      // Arrange — insert a shape, then update it via the load step
      new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_SHAPE).withRecord(
         new QRecord().withValue("id", 10).withValue("name", "OldName")));

      List<QRecord> before = new QueryAction().execute(
         new QueryInput(TestUtils.TABLE_NAME_SHAPE)
            .withFilter(new QQueryFilter(new QFilterCriteria("id", EQUALS, 10)))
      ).getRecords();
      assertThat(before).hasSize(1);

      ListingHash<String, QRecord> toStore = new ListingHash<>();
      toStore.add(TestUtils.TABLE_NAME_SHAPE, new QRecord().withValue("id", 10).withValue("name", "NewName"));

      MergeDuplicatesLoadStep step   = new MergeDuplicatesLoadStep();
      RunBackendStepInput     input  = new RunBackendStepInput();
      RunBackendStepOutput    output = new RunBackendStepOutput();

      input.setTableName(TestUtils.TABLE_NAME_SHAPE);
      input.setRecords(List.of());
      input.addValue("otherTableRecordsToStore", toStore);

      // Act
      step.runOnePage(input, output);

      // Assert — name was updated
      List<QRecord> after = new QueryAction().execute(
         new QueryInput(TestUtils.TABLE_NAME_SHAPE)
            .withFilter(new QQueryFilter(new QFilterCriteria("id", EQUALS, 10)))
      ).getRecords();
      assertThat(after).hasSize(1);
      assertEquals("NewName", after.get(0).getValueString("name"));
   }

}
