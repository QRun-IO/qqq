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

package com.kingsrook.qqq.backend.core.actions.permissions;


import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.reporting.ExportAction;
import com.kingsrook.qqq.backend.core.actions.tables.AggregateAction;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.actions.tables.DeleteAction;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.RecordSearchAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.TableMetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.search.RecordSearchInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** A custom permission checker is told which permission is being asked for
 ** (CustomPermissionChecker's three-argument method): READ for every way of
 ** reading a table, whatever the action input, and INSERT, EDIT or DELETE for a
 ** write - so a checker that allows reads and refuses writes needs no list of
 ** input classes.  A checker written before the sub-type existed is called as
 ** it always was.
 *******************************************************************************/
class CustomPermissionCheckerSubTypeTest extends BaseTest
{
   private static final String TABLE = TestUtils.TABLE_NAME_PERSON_MEMORY;

   /** what the recording checkers were asked, in order: "<input class>:<sub-type>". */
   private static final List<String> ASKED = new ArrayList<>();



   /*******************************************************************************
    ** Says yes to everything and records the input and the sub-type it was told.
    *******************************************************************************/
   public static class RecordsTheSubType implements CustomPermissionChecker
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules, PermissionSubType permissionSubType)
      {
         ASKED.add(actionInput.getClass().getSimpleName() + ":" + permissionSubType);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         throw (new QPermissionDeniedException("Asked without a sub-type."));
      }
   }



   /*******************************************************************************
    ** The whole rule of a read-only table, with no input class in it.
    *******************************************************************************/
   public static class AllowsReadsBySubType implements CustomPermissionChecker
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules, PermissionSubType permissionSubType) throws QPermissionDeniedException
      {
         if(permissionSubType != TablePermissionSubType.READ)
         {
            throw (new QPermissionDeniedException("This table is written only by its service."));
         }
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         throw (new QPermissionDeniedException("Asked without a sub-type."));
      }
   }



   /*******************************************************************************
    ** A checker as they were written before the sub-type: only the two-argument
    ** method, recording the input it is handed.
    *******************************************************************************/
   public static class WrittenBeforeTheSubType implements CustomPermissionChecker
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules)
      {
         ASKED.add(actionInput.getClass().getSimpleName());
      }
   }



   /*******************************************************************************
    ** An input class no checker has heard of.
    *******************************************************************************/
   private static class SomeNewReadInput extends AbstractTableActionInput
   {
   }



   /*******************************************************************************
    ** enforcement on in the core actions; two people in the table.
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      ASKED.clear();
      QInstance qInstance = QContext.getQInstance();
      qInstance.setEnforcePermissionsInCoreActions(true);
      qInstance.getTable(TABLE).withSearchFields("firstName", "lastName");

      useChecker(RecordsTheSubType.class);
      QContext.setQSession(new QSystemUserSession());
      new InsertAction().execute(new InsertInput(TABLE).withRecords(List.of(
         new QRecord().withValue("id", 1).withValue("firstName", "Darin").withValue("lastName", "K"),
         new QRecord().withValue("id", 2).withValue("firstName", "Tim").withValue("lastName", "C"))));
      QContext.setQSession(newSession());
      ASKED.clear();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void useChecker(Class<? extends CustomPermissionChecker> checker)
   {
      QContext.getQInstance().getTable(TABLE).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)
         .withCustomPermissionChecker(new QCodeReference(checker)));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static ExportInput exportInput()
   {
      ExportInput exportInput = new ExportInput();
      exportInput.setTableName(TABLE);
      return (exportInput.withReportDestination(new ReportDestination().withReportFormat(ReportFormat.CSV).withReportOutputStream(new ByteArrayOutputStream())));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static AggregateInput aggregateInput()
   {
      return (new AggregateInput(TABLE).withGroupBy(new GroupBy(QFieldType.STRING, "lastName")).withAggregate(new Aggregate("id", AggregateOperator.COUNT)));
   }



   /*******************************************************************************
    ** every way of reading the table asks READ, whatever input it hands over.
    *******************************************************************************/
   @Test
   void testEveryWayOfReadingATableAsksRead() throws Exception
   {
      new QueryAction().execute(new QueryInput(TABLE));
      new GetAction().execute(new GetInput(TABLE).withPrimaryKey(1));
      new CountAction().execute(new CountInput(TABLE));
      new AggregateAction().execute(aggregateInput());
      new ExportAction().execute(exportInput());
      new RecordSearchAction().execute(new RecordSearchInput().withSearchTerm("Darin").withTableNames(List.of(TABLE)));

      //////////////////////////////////////////////////////////////////////////////////
      // read checks made on behalf of another action, with that action's own input: //
      // a record's audit history (a process step), and listing the table            //
      //////////////////////////////////////////////////////////////////////////////////
      assertThat(PermissionsHelper.hasTablePermission(new RunBackendStepInput(), TABLE, TablePermissionSubType.READ)).isTrue();
      assertThat(PermissionsHelper.getPermissionCheckResult(new MetaDataInput(), QContext.getQInstance().getTable(TABLE))).isEqualTo(PermissionCheckResult.ALLOW);

      assertThat(ASKED).isNotEmpty().allMatch(asked -> asked.endsWith(":READ"));
      assertThat(ASKED.stream().map(asked -> asked.substring(0, asked.indexOf(':'))).distinct())
         .contains("QueryInput", "GetInput", "CountInput", "AggregateInput", "ExportInput", "RecordSearchInput", "RunBackendStepInput", "MetaDataInput");
   }



   /*******************************************************************************
    ** a write asks its own sub-type.
    *******************************************************************************/
   @Test
   void testEveryWriteAsksItsOwnSubType() throws Exception
   {
      new InsertAction().execute(new InsertInput(TABLE).withRecord(new QRecord().withValue("id", 3).withValue("firstName", "James")));
      assertThat(ASKED).contains("InsertInput:INSERT");

      ASKED.clear();
      new UpdateAction().execute(new UpdateInput(TABLE).withRecord(new QRecord().withValue("id", 3).withValue("firstName", "Jim")));
      assertThat(ASKED).contains("UpdateInput:EDIT");

      ASKED.clear();
      new DeleteAction().execute(new DeleteInput(TABLE).withPrimaryKey(3));
      assertThat(ASKED).contains("DeleteInput:DELETE");
   }



   /*******************************************************************************
    ** a checker that decides by the sub-type alone lets every read through - one
    ** with an input class nobody listed too - and refuses every write, and the
    ** question asked on a write's behalf (the meta data's insert, edit and delete
    ** flags) is answered as the write is.
    *******************************************************************************/
   @Test
   void testACheckerThatDecidesBySubTypeAllowsEveryReadAndRefusesEveryWrite() throws Exception
   {
      useChecker(AllowsReadsBySubType.class);

      assertThat(new QueryAction().execute(new QueryInput(TABLE)).getRecords()).hasSize(2);
      assertThat(new GetAction().execute(new GetInput(TABLE).withPrimaryKey(1)).getRecord()).isNotNull();
      assertThat(new CountAction().execute(new CountInput(TABLE)).getCount()).isEqualTo(2);
      assertThat(new AggregateAction().execute(aggregateInput()).getResults()).hasSize(2);
      new ExportAction().execute(exportInput());
      assertThat(new RecordSearchAction().execute(new RecordSearchInput().withSearchTerm("Darin").withTableNames(List.of(TABLE))).getResults()).hasSize(1);
      assertThat(PermissionsHelper.hasTablePermission(new RunBackendStepInput(), TABLE, TablePermissionSubType.READ)).isTrue();

      SomeNewReadInput someNewReadInput = new SomeNewReadInput();
      someNewReadInput.setTableName(TABLE);
      PermissionsHelper.checkTablePermissionThrowing(someNewReadInput, TablePermissionSubType.READ);

      assertThatThrownBy(() -> new InsertAction().execute(new InsertInput(TABLE).withRecord(new QRecord().withValue("id", 3))))
         .hasMessageContaining("written only by its service");
      assertThatThrownBy(() -> new UpdateAction().execute(new UpdateInput(TABLE).withRecord(new QRecord().withValue("id", 1).withValue("firstName", "X"))))
         .hasMessageContaining("written only by its service");
      assertThatThrownBy(() -> new DeleteAction().execute(new DeleteInput(TABLE).withPrimaryKey(1)))
         .hasMessageContaining("written only by its service");

      QTableMetaData    table = QContext.getQInstance().getTable(TABLE);
      TableMetaDataInput input = new TableMetaDataInput();
      input.setTableName(TABLE);
      QFrontendTableMetaData told = new QFrontendTableMetaData(input, QContext.getQInstance().getBackendForTable(TABLE), table, true, false);
      assertThat(told.getReadPermission()).isTrue();
      assertThat(told.getInsertPermission()).isFalse();
      assertThat(told.getEditPermission()).isFalse();
      assertThat(told.getDeletePermission()).isFalse();
   }



   /*******************************************************************************
    ** a checker with only the two-argument method is handed the action's own
    ** input for every action, as before.
    *******************************************************************************/
   @Test
   void testACheckerWrittenBeforeTheSubTypeIsCalledAsBefore() throws Exception
   {
      useChecker(WrittenBeforeTheSubType.class);

      new QueryAction().execute(new QueryInput(TABLE));
      new CountAction().execute(new CountInput(TABLE));
      new AggregateAction().execute(aggregateInput());
      new InsertAction().execute(new InsertInput(TABLE).withRecord(new QRecord().withValue("id", 3).withValue("firstName", "James")));
      assertThat(ASKED).contains("QueryInput", "CountInput", "AggregateInput", "InsertInput");

      ASKED.clear();
      assertThat(PermissionsHelper.getPermissionCheckResult(new MetaDataInput(), QContext.getQInstance().getTable(TABLE))).isEqualTo(PermissionCheckResult.ALLOW);
      assertThat(ASKED).containsExactly("MetaDataInput");
   }



   /*******************************************************************************
    ** only READ is not a write.
    *******************************************************************************/
   @Test
   void testIsWrite()
   {
      assertThat(TablePermissionSubType.READ.isWrite()).isFalse();
      assertThat(TablePermissionSubType.INSERT.isWrite()).isTrue();
      assertThat(TablePermissionSubType.EDIT.isWrite()).isTrue();
      assertThat(TablePermissionSubType.DELETE.isWrite()).isTrue();
      assertThat(PrivatePermissionSubType.HAS_ACCESS.isWrite()).isFalse();
      assertThat(PrivatePermissionSubType.READ.isWrite()).isFalse();
      assertThat(PrivatePermissionSubType.WRITE.isWrite()).isTrue();
   }
}
