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

package com.kingsrook.qqq.backend.core.model.metadata.frontend;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.permissions.CustomPermissionChecker;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.TableMetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The insert, edit and delete flags of a table's meta data say what the write
 ** itself would say, for a custom permission checker that knows a write only by
 ** the class of its input (one written before checkers were told the permission
 ** sub-type).  Before, such a checker was asked with the input of the meta data
 ** request, answered as for a read, and the interface offered Create, Edit and
 ** Delete on a table that refuses them.
 *******************************************************************************/
class QFrontendTableMetaDataWriteFlagsTest extends BaseTest
{
   private static final String TABLE = TestUtils.TABLE_NAME_PERSON_MEMORY;



   /*******************************************************************************
    ** The usual shape of a service-written table's checker.
    *******************************************************************************/
   public static class RefusesWritesByActionType implements CustomPermissionChecker
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(actionInput instanceof InsertInput || actionInput instanceof UpdateInput || actionInput instanceof DeleteInput)
         {
            throw (new QPermissionDeniedException("This table is written only by its service."));
         }
      }
   }



   /*******************************************************************************
    ** A checker that cannot answer about a write that has no records.
    *******************************************************************************/
   public static class FailsOnABareWrite implements CustomPermissionChecker
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules)
      {
         if(actionInput instanceof InsertInput insertInput && insertInput.getRecords().isEmpty())
         {
            throw (new IllegalStateException("unreachable: an insert always has records"));
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QFrontendTableMetaData whatTheInterfaceIsTold(Class<? extends CustomPermissionChecker> checker)
   {
      QTableMetaData table = QContext.getQInstance().getTable(TABLE);
      table.setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS).withCustomPermissionChecker(new QCodeReference(checker)));
      TableMetaDataInput input = new TableMetaDataInput();
      input.setTableName(TABLE);
      return (new QFrontendTableMetaData(input, QContext.getQInstance().getBackendForTable(TABLE), table, true, false));
   }



   /*******************************************************************************
    ** the flags are what the write would be told.
    *******************************************************************************/
   @Test
   void testTheWriteFlagsAreWhatTheWriteWouldBeTold()
   {
      QFrontendTableMetaData told = whatTheInterfaceIsTold(RefusesWritesByActionType.class);

      for(TablePermissionSubType write : List.of(TablePermissionSubType.INSERT, TablePermissionSubType.EDIT, TablePermissionSubType.DELETE))
      {
         assertThat(PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(TABLE, write), TABLE, write)).as(write.name()).isFalse();
      }
      assertThat(told.getReadPermission()).isTrue();
      assertThat(told.getInsertPermission()).isFalse();
      assertThat(told.getEditPermission()).isFalse();
      assertThat(told.getDeletePermission()).isFalse();
   }



   /*******************************************************************************
    ** a checker that fails when asked about a write with no records is taken to
    ** refuse it; the meta data is still built.
    *******************************************************************************/
   @Test
   void testACheckerThatFailsOnABareWriteIsTakenToRefuse()
   {
      QFrontendTableMetaData told = whatTheInterfaceIsTold(FailsOnABareWrite.class);
      assertThat(told.getReadPermission()).isTrue();
      assertThat(told.getInsertPermission()).isFalse();
      assertThat(told.getEditPermission()).isTrue();
      assertThat(told.getDeletePermission()).isTrue();
   }



   /*******************************************************************************
    ** a table with no custom checker is asked as before: by permission name.
    *******************************************************************************/
   @Test
   void testATableWithNoCheckerIsAnsweredFromItsPermissionNames()
   {
      QTableMetaData table = QContext.getQInstance().getTable(TABLE);
      table.setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      QContext.setQSession(newSession().withPermissions(TABLE + ".read", TABLE + ".edit"));
      TableMetaDataInput input = new TableMetaDataInput();
      input.setTableName(TABLE);
      QFrontendTableMetaData told = new QFrontendTableMetaData(input, QContext.getQInstance().getBackendForTable(TABLE), table, true, false);
      assertThat(told.getReadPermission()).isTrue();
      assertThat(told.getInsertPermission()).isFalse();
      assertThat(told.getEditPermission()).isTrue();
      assertThat(told.getDeletePermission()).isFalse();
   }
}
