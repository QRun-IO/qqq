/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.permissions;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.instances.QInstanceEnricher;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Security-focused tests for PermissionsHelper entity lookup.
 **
 ** When a caller requests permission on a non-existent table, process, app,
 ** report, or widget, the helper must throw QPermissionDeniedException rather
 ** than NullPointerException or silently pass — this prevents name-fishing.
 **
 ** Also covers getTablePermissionName, which composes the canonical permission
 ** string used throughout the framework.
 *******************************************************************************/
class PermissionsHelperNonExistentEntityTest extends BaseTest
{

   private static final String TABLE_NAME = "realTable";



   /*******************************************************************************
    ** checkTablePermissionThrowing throws for a table name not in the QInstance.
    **
    ** Security requirement: unknown names must be treated as denied, not as
    ** unprotected.
    *******************************************************************************/
   @Test
   void testCheckTablePermissionThrowing_nonExistentTable_throwsPermissionDenied()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession().withPermission("nonExistentTable.hasAccess"));

      AbstractTableActionInput input = new AbstractTableActionInput();
      input.setTableName("nonExistentTable");

      assertThatThrownBy(() -> PermissionsHelper.checkTablePermissionThrowing(input, TablePermissionSubType.READ))
         .isInstanceOf(QPermissionDeniedException.class);
   }



   /*******************************************************************************
    ** hasTablePermission returns false (not an exception) when the table name is
    ** absent — the boolean variant absorbs the internal exception.
    *******************************************************************************/
   @Test
   void testHasTablePermission_nonExistentTable_returnsFalse()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession().withPermission("nonExistentTable.read"));

      AbstractTableActionInput input = new AbstractTableActionInput();
      input.setTableName("nonExistentTable");

      assertFalse(PermissionsHelper.hasTablePermission(input, "nonExistentTable", TablePermissionSubType.READ));
   }



   /*******************************************************************************
    ** checkProcessPermissionThrowing throws for a process name not in the QInstance.
    *******************************************************************************/
   @Test
   void testCheckProcessPermissionThrowing_nonExistentProcess_throwsPermissionDenied()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession());

      assertThatThrownBy(() -> PermissionsHelper.checkProcessPermissionThrowing(new AbstractActionInput(), "noSuchProcess"))
         .isInstanceOf(QPermissionDeniedException.class);
   }



   /*******************************************************************************
    ** checkAppPermissionThrowing throws for an app name not in the QInstance.
    *******************************************************************************/
   @Test
   void testCheckAppPermissionThrowing_nonExistentApp_throwsPermissionDenied()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession());

      assertThatThrownBy(() -> PermissionsHelper.checkAppPermissionThrowing(new AbstractActionInput(), "noSuchApp"))
         .isInstanceOf(QPermissionDeniedException.class);
   }



   /*******************************************************************************
    ** checkReportPermissionThrowing throws for a report name not in the QInstance.
    *******************************************************************************/
   @Test
   void testCheckReportPermissionThrowing_nonExistentReport_throwsPermissionDenied()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession());

      assertThatThrownBy(() -> PermissionsHelper.checkReportPermissionThrowing(new AbstractActionInput(), "noSuchReport"))
         .isInstanceOf(QPermissionDeniedException.class);
   }



   /*******************************************************************************
    ** checkWidgetPermissionThrowing throws for a widget name not in the QInstance.
    *******************************************************************************/
   @Test
   void testCheckWidgetPermissionThrowing_nonExistentWidget_throwsPermissionDenied()
   {
      buildAndLoadInstance();
      QContext.setQSession(new QSession());

      assertThatThrownBy(() -> PermissionsHelper.checkWidgetPermissionThrowing(new AbstractActionInput(), "noSuchWidget"))
         .isInstanceOf(QPermissionDeniedException.class);
   }



   /*******************************************************************************
    ** getTablePermissionName composes the canonical "tableName.permissionSuffix"
    ** string that is stored on QSession and checked throughout the framework.
    *******************************************************************************/
   @Test
   void testGetTablePermissionName_notProtectedTable_returnsComposedName()
   {
      buildAndLoadInstance();

      assertEquals(TABLE_NAME + ".read", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.READ));
      assertEquals(TABLE_NAME + ".insert", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.INSERT));
      assertEquals(TABLE_NAME + ".edit", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.EDIT));
      assertEquals(TABLE_NAME + ".delete", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.DELETE));
   }



   /*******************************************************************************
    ** getTablePermissionName respects a custom permissionBaseName override set on
    ** the table's QPermissionRules — the override replaces the table name in the
    ** composed permission string.
    *******************************************************************************/
   @Test
   void testGetTablePermissionName_withPermissionBaseNameOverride_usesOverride()
   {
      QInstance instance = new QInstance();
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withType(QAuthenticationType.FULLY_ANONYMOUS)
         .withName("anonymous"));
      instance.addBackend(new QBackendMetaData().withName("backend"));
      instance.addTable(new QTableMetaData()
         .withName(TABLE_NAME)
         .withBackendName("backend")
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withPermissionRules(new QPermissionRules()
            .withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)
            .withPermissionBaseName("customBase")));

      reInitInstanceInContext(instance);
      new QInstanceEnricher(instance).enrich();

      assertEquals("customBase.read", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.READ));
      assertEquals("customBase.insert", PermissionsHelper.getTablePermissionName(TABLE_NAME, TablePermissionSubType.INSERT));
   }



   /*******************************************************************************
    ** Builds a minimal QInstance with one table at NOT_PROTECTED and loads it into
    ** QContext for use by individual tests.
    *******************************************************************************/
   private void buildAndLoadInstance()
   {
      QInstance instance = new QInstance();
      instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withType(QAuthenticationType.FULLY_ANONYMOUS)
         .withName("anonymous"));
      instance.addBackend(new QBackendMetaData().withName("backend"));
      instance.addTable(new QTableMetaData()
         .withName(TABLE_NAME)
         .withBackendName("backend")
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER)));

      reInitInstanceInContext(instance);
      new QInstanceEnricher(instance).enrich();
   }

}
