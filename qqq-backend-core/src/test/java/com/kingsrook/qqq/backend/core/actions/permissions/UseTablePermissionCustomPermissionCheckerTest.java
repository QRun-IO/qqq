/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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


import java.util.Collection;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for UseTablePermissionCustomPermissionChecker 
 *******************************************************************************/
class UseTablePermissionCustomPermissionCheckerTest extends BaseTest
{
   String tableName   = PermissionsHelperTest.TABLE_NAME;
   String processName = PermissionsHelperTest.PROCESS_NAME;



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTableHasAccessLevel()
   {
      RunProcessInput actionInput = new RunProcessInput().withProcessName(processName);

      ////////////////////////////////////////////////////////////////////////////////////////////////
      // give the table hasAccess level permission, and a process based on read access to the table //
      ////////////////////////////////////////////////////////////////////////////////////////////////
      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.getTable(tableName).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION));
      instance.getProcess(processName).setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(tableName, TablePermissionSubType.READ)));
      PermissionsHelperTest.enrich(instance);

      QContext.setQSession(new QSession());
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".hasAccess"));
      assertTrue(PermissionsHelper.hasProcessPermission(actionInput, processName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTableNotProtected()
   {
      RunProcessInput actionInput = new RunProcessInput().withProcessName(processName);

      ///////////////////////////////////////////////////////////////////////////////////////////////////
      // give the table notProtected level permission, and a process based on read access to the table //
      ///////////////////////////////////////////////////////////////////////////////////////////////////
      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.getTable(tableName).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.NOT_PROTECTED));
      instance.getProcess(processName).setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(tableName, TablePermissionSubType.READ)));
      PermissionsHelperTest.enrich(instance);

      QContext.setQSession(new QSession());
      assertTrue(PermissionsHelper.hasProcessPermission(actionInput, processName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTableReadWriteLevel()
   {
      RunProcessInput actionInput = new RunProcessInput().withProcessName(processName);

      ///////////////////////////////////////////////////////////////////////////////////////////////////
      // give the table read/write level permission, and a process based on insert access to the table //
      ///////////////////////////////////////////////////////////////////////////////////////////////////
      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.getTable(tableName).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.READ_WRITE_PERMISSIONS));
      instance.getProcess(processName).setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(tableName, TablePermissionSubType.INSERT)));
      PermissionsHelperTest.enrich(instance);

      QContext.setQSession(new QSession());
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".read"));
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".write"));
      assertTrue(PermissionsHelper.hasProcessPermission(actionInput, processName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTableReadInsertEditDeleteLevel()
   {
      RunProcessInput actionInput = new RunProcessInput().withProcessName(processName);

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // give the table read/insert/edit/delete level permission, and a process based on delete access to the table //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.getTable(tableName).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      instance.getProcess(processName).setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(tableName, TablePermissionSubType.DELETE)));
      PermissionsHelperTest.enrich(instance);

      QContext.setQSession(new QSession());
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".read"));
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".insert"));
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions(tableName + ".delete"));
      assertTrue(PermissionsHelper.hasProcessPermission(actionInput, processName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testTableWithCustomPermissionToo()
   {
      RunProcessInput actionInput = new RunProcessInput().withProcessName(processName);

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // give the table read/insert/edit/delete level permission, and a process based on delete access to the table //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.getTable(tableName).setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
         .withCustomPermissionChecker(UseOtherPermissionNameCustomPermissionChecker.build("somePermission")));
      instance.getProcess(processName).setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(tableName, TablePermissionSubType.EDIT)));
      PermissionsHelperTest.enrich(instance);

      QContext.setQSession(new QSession());
      assertFalse(PermissionsHelper.hasProcessPermission(actionInput, processName));

      QContext.setQSession(new QSession().withPermissions("somePermission"));
      assertTrue(PermissionsHelper.hasProcessPermission(actionInput, processName));
   }



   /*******************************************************************************
    ** A widget (or other object) that uses the permission of a table that is not
    ** in the instance - e.g., a health widget when the health module isn't
    ** installed - is left out of the available permissions (rather than the whole
    ** listing failing with an NPE), and is denied, as for any missing table.
    *******************************************************************************/
   @Test
   void testMissingTableIsSkippedInAvailablePermissions()
   {
      String missingTableName = "notAnInstalledTable";
      String widgetName       = "widgetUsingMissingTable";

      QInstance instance = PermissionsHelperTest.newQInstance();
      instance.setDefaultPermissionRules(new QPermissionRules().withLevel(PermissionLevel.HAS_ACCESS_PERMISSION));
      instance.addWidget(new QWidgetMetaData()
         .withName(widgetName)
         .withCodeReference(new QCodeReference(PermissionsHelperTest.WidgetRenderer.class))
         .withPermissionRules(new QPermissionRules()
            .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
            .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(missingTableName, TablePermissionSubType.READ))));
      PermissionsHelperTest.enrich(instance);

      Collection<String> permissionNames = PermissionsHelper.getAllAvailablePermissionNames(instance);
      assertThat(permissionNames)
         .contains(tableName + ".hasAccess", PermissionsHelperTest.WIDGET_NAME + ".hasAccess")
         .noneMatch(name -> name.startsWith(missingTableName) || name.startsWith(widgetName));

      QContext.setQSession(new QSession().withPermissions(missingTableName + ".read", widgetName + ".hasAccess"));
      assertFalse(PermissionsHelper.hasWidgetPermission(new RenderWidgetInput(), widgetName));
   }



   /*******************************************************************************
    ** The permission name for a table that is not in the instance is the standard
    ** one (there are no rules to give it another base name) - not an NPE.
    *******************************************************************************/
   @Test
   void testTablePermissionNameForMissingTable()
   {
      PermissionsHelperTest.enrich(PermissionsHelperTest.newQInstance());
      assertEquals("notAnInstalledTable.read", PermissionsHelper.getTablePermissionName("notAnInstalledTable", TablePermissionSubType.READ));
   }

}
