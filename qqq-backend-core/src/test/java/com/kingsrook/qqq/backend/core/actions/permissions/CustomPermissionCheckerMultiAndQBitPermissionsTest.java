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


import java.util.Collection;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.DeclaredPermissionsMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithName;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Tests for multi-permission {@link CustomPermissionChecker#buildAvailablePermissions},
 ** {@link DeclaredPermissionsMetaData} fluent helpers, and {@link QBitMetaData}
 ** declared-permission auto-wiring into {@link PermissionsHelper}.
 *******************************************************************************/
class CustomPermissionCheckerMultiAndQBitPermissionsTest extends BaseTest
{

   /*******************************************************************************
    ** Checker declaring multiple permissions via buildAvailablePermissions.
    *******************************************************************************/
   public static class MultiPermissionChecker implements CustomPermissionChecker
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(!QContext.getQSession().hasPermission("printing_admin") && !QContext.getQSession().hasPermission("printing_operator"))
         {
            throw (new QPermissionDeniedException("Requires printing_admin or printing_operator"));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public boolean handlesBuildAvailablePermission()
      {
         return (true);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Collection<AvailablePermission> buildAvailablePermissions(
         QPermissionRules rules,
         PermissionSubType permissionSubType,
         String baseName,
         MetaDataWithName metaDataWithName,
         String objectType)
      {
         return (List.of(
            new AvailablePermission().withName("printing_admin").withObjectName(metaDataWithName.getLabel()).withObjectType(objectType).withPermissionType("Admin"),
            new AvailablePermission().withName("printing_operator").withObjectName(metaDataWithName.getLabel()).withObjectType(objectType).withPermissionType("Operator")));
      }
   }



   /*******************************************************************************
    ** Legacy checker implementing only single buildAvailablePermission.
    *******************************************************************************/
   public static class LegacySinglePermissionChecker implements CustomPermissionChecker
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(!QContext.getQSession().hasPermission("legacy.custom.only"))
         {
            throw (new QPermissionDeniedException("Denied"));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public boolean handlesBuildAvailablePermission()
      {
         return (true);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public AvailablePermission buildAvailablePermission(QPermissionRules rules, PermissionSubType permissionSubType, String baseName, MetaDataWithName metaDataWithName, String objectType)
      {
         return (buildBaseAvailablePermission(rules, permissionSubType, metaDataWithName, objectType).withName("legacy.custom.only"));
      }
   }



   /*******************************************************************************
    ** PermissionsHelper discovers all permissions returned by
    ** buildAvailablePermissions and stays backwards compatible with
    ** buildAvailablePermission.
    *******************************************************************************/
   @Test
   void testMultiPermissionCheckerAndLegacySingleChecker()
   {
      QInstance qInstance = new QInstance();
      qInstance.addApp(new QAppMetaData()
         .withName("printingApp")
         .withLabel("Printing")
         .withPermissionRules(new QPermissionRules()
            .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
            .withCustomPermissionChecker(new QCodeReference(MultiPermissionChecker.class))));

      qInstance.addApp(new QAppMetaData()
         .withName("legacyApp")
         .withLabel("Legacy")
         .withPermissionRules(new QPermissionRules()
            .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
            .withCustomPermissionChecker(new QCodeReference(LegacySinglePermissionChecker.class))));

      Collection<String> names = PermissionsHelper.getAllAvailablePermissionNames(qInstance);
      assertThat(names).contains("printing_admin", "printing_operator", "legacy.custom.only");
      assertThat(names).doesNotContain("printingApp.hasAccess", "legacyApp.hasAccess");
   }



   /*******************************************************************************
    ** QBitMetaData declared permissions auto-register into
    ** DeclaredPermissionsMetaData when QInstance.addQBit is called, regardless
    ** of builder call order.
    *******************************************************************************/
   @Test
   void testQBitDeclaredPermissionsAutoRegisterIntoDeclaredPermissionsMetaData()
   {
      QInstance qInstance = new QInstance();

      /////////////////////////////////////////////////////////////////////////
      // Intentionally call withDeclaredPermissionNames BEFORE group/artifact //
      /////////////////////////////////////////////////////////////////////////
      QBitMetaData qBit = new QBitMetaData()
         .withDeclaredPermissionNames(List.of("assistant.hasAccess", "assistant.admin"))
         .withDeclaredPermission(new AvailablePermission()
            .withName("assistant.audit")
            .withObjectName("Assistant")
            .withObjectType("QBit")
            .withPermissionType("Audit"))
         .withGroupId("com.kingsrook.qqq")
         .withArtifactId("qbit-assistant")
         .withVersion("1.0.0");

      qInstance.addQBit(qBit);

      Collection<AvailablePermission> allPermissions = PermissionsHelper.getAllAvailablePermissions(qInstance);
      assertThat(allPermissions)
         .extracting(AvailablePermission::getName)
         .contains("assistant.hasAccess", "assistant.admin", "assistant.audit");

      AvailablePermission hasAccess = allPermissions.stream()
         .filter(p -> "assistant.hasAccess".equals(p.getName()))
         .findFirst()
         .orElseThrow();
      assertThat(hasAccess.getObjectName()).isEqualTo("com.kingsrook.qqq:qbit-assistant");
      assertThat(hasAccess.getObjectType()).isEqualTo("QBit");
   }



   /*******************************************************************************
    ** DeclaredPermissionsMetaData fluent helpers deduplicate by name and clone
    ** cleanly without sharing mutable state.
    *******************************************************************************/
   @Test
   void testDeclaredPermissionsMetaDataFluentHelpers()
   {
      QInstance qInstance = new QInstance();
      DeclaredPermissionsMetaData declared = DeclaredPermissionsMetaData.ofOrWithNew(qInstance)
         .withPermission("perm.one", "Feature", "Module", "Admin")
         .withPermissionNames(List.of("perm.two", "perm.three"), "Feature", "Module")
         .withPermissions(List.of(new AvailablePermission().withName("perm.two").withObjectName("Feature").withObjectType("Module").withPermissionType("Operator")));

      assertThat(declared.getPermissions())
         .extracting(AvailablePermission::getName)
         .containsExactly("perm.one", "perm.three", "perm.two");

      DeclaredPermissionsMetaData cloned = declared.clone();
      cloned.withPermission("perm.four", "Feature", "Module", "Custom");
      assertThat(declared.getPermissions()).hasSize(3);
      assertThat(cloned.getPermissions()).hasSize(4);
   }

}
