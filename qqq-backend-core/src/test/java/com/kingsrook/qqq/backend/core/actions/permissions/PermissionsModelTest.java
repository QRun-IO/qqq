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


import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for the permission model classes:
 **   TablePermissionSubType, PermissionCheckResult, AvailablePermission.
 *******************************************************************************/
class PermissionsModelTest
{

   ///////////////////////////////////////////////////////////////////////////
   // TablePermissionSubType                                                 //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Each constant must have the documented permission suffix string.
    *******************************************************************************/
   @Test
   void testTablePermissionSubType_permissionSuffixes_matchDocumented()
   {
      assertEquals("read",   TablePermissionSubType.READ.getPermissionSuffix());
      assertEquals("insert", TablePermissionSubType.INSERT.getPermissionSuffix());
      assertEquals("edit",   TablePermissionSubType.EDIT.getPermissionSuffix());
      assertEquals("delete", TablePermissionSubType.DELETE.getPermissionSuffix());
   }



   /*******************************************************************************
    ** All four constants are reachable via valueOf.
    *******************************************************************************/
   @Test
   void testTablePermissionSubType_allValuesAvailable()
   {
      assertEquals(TablePermissionSubType.READ,   TablePermissionSubType.valueOf("READ"));
      assertEquals(TablePermissionSubType.INSERT, TablePermissionSubType.valueOf("INSERT"));
      assertEquals(TablePermissionSubType.EDIT,   TablePermissionSubType.valueOf("EDIT"));
      assertEquals(TablePermissionSubType.DELETE, TablePermissionSubType.valueOf("DELETE"));
   }



   /*******************************************************************************
    ** TablePermissionSubType implements PermissionSubType (sealed interface).
    *******************************************************************************/
   @Test
   void testTablePermissionSubType_implementsPermissionSubType()
   {
      assertThat(TablePermissionSubType.READ).isInstanceOf(PermissionSubType.class);
   }



   /*******************************************************************************
    ** values() must return exactly the declared constants.
    *******************************************************************************/
   @Test
   void testTablePermissionSubType_valuesCount()
   {
      assertEquals(4, TablePermissionSubType.values().length);
   }



   ///////////////////////////////////////////////////////////////////////////
   // PermissionCheckResult                                                  //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** All three constants must be reachable via valueOf.
    *******************************************************************************/
   @Test
   void testPermissionCheckResult_allValuesAvailable()
   {
      assertEquals(PermissionCheckResult.ALLOW,        PermissionCheckResult.valueOf("ALLOW"));
      assertEquals(PermissionCheckResult.DENY_HIDE,    PermissionCheckResult.valueOf("DENY_HIDE"));
      assertEquals(PermissionCheckResult.DENY_DISABLE, PermissionCheckResult.valueOf("DENY_DISABLE"));
   }



   /*******************************************************************************
    ** values() returns exactly 3 constants.
    *******************************************************************************/
   @Test
   void testPermissionCheckResult_valuesCount()
   {
      assertEquals(3, PermissionCheckResult.values().length);
   }



   /*******************************************************************************
    ** ALLOW and DENY_HIDE must be distinct constants (sanity for callers that
    ** compare with ==).
    *******************************************************************************/
   @Test
   void testPermissionCheckResult_distinctConstants()
   {
      assertThat(PermissionCheckResult.ALLOW).isNotEqualTo(PermissionCheckResult.DENY_HIDE);
      assertThat(PermissionCheckResult.ALLOW).isNotEqualTo(PermissionCheckResult.DENY_DISABLE);
      assertThat(PermissionCheckResult.DENY_HIDE).isNotEqualTo(PermissionCheckResult.DENY_DISABLE);
   }



   ///////////////////////////////////////////////////////////////////////////
   // AvailablePermission — construction and getters                         //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Fields default to null on construction.
    *******************************************************************************/
   @Test
   void testAvailablePermission_defaultValues_allNull()
   {
      AvailablePermission perm = new AvailablePermission();

      assertNull(perm.getName());
      assertNull(perm.getObjectName());
      assertNull(perm.getObjectType());
      assertNull(perm.getPermissionType());
   }



   /*******************************************************************************
    ** Fluent setters return the same instance and update each field.
    *******************************************************************************/
   @Test
   void testAvailablePermission_fluentSetters_returnSelfAndUpdateFields()
   {
      AvailablePermission perm = new AvailablePermission()
         .withName("order.read")
         .withObjectName("order")
         .withObjectType("TABLE")
         .withPermissionType("READ");

      assertEquals("order.read", perm.getName());
      assertEquals("order",      perm.getObjectName());
      assertEquals("TABLE",      perm.getObjectType());
      assertEquals("READ",       perm.getPermissionType());
   }



   /*******************************************************************************
    ** Mutable setters update each field.
    *******************************************************************************/
   @Test
   void testAvailablePermission_mutableSetters_updateFields()
   {
      AvailablePermission perm = new AvailablePermission();

      perm.setName("order.edit");
      perm.setObjectName("order");
      perm.setObjectType("TABLE");
      perm.setPermissionType("EDIT");

      assertEquals("order.edit", perm.getName());
      assertEquals("order",      perm.getObjectName());
      assertEquals("TABLE",      perm.getObjectType());
      assertEquals("EDIT",       perm.getPermissionType());
   }



   ///////////////////////////////////////////////////////////////////////////
   // AvailablePermission — equals / hashCode                               //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** Two permissions with identical field values must be equal.
    *******************************************************************************/
   @Test
   void testAvailablePermission_equals_sameFields_true()
   {
      AvailablePermission a = new AvailablePermission()
         .withName("order.read")
         .withObjectName("order")
         .withObjectType("TABLE")
         .withPermissionType("READ");

      AvailablePermission b = new AvailablePermission()
         .withName("order.read")
         .withObjectName("order")
         .withObjectType("TABLE")
         .withPermissionType("READ");

      assertEquals(a, b);
      assertEquals(a.hashCode(), b.hashCode());
   }



   /*******************************************************************************
    ** Permissions differing by name must not be equal.
    *******************************************************************************/
   @Test
   void testAvailablePermission_equals_differentName_false()
   {
      AvailablePermission a = new AvailablePermission().withName("order.read").withObjectType("TABLE");
      AvailablePermission b = new AvailablePermission().withName("order.edit").withObjectType("TABLE");

      assertNotEquals(a, b);
   }



   /*******************************************************************************
    ** A permission is equal to itself.
    *******************************************************************************/
   @Test
   void testAvailablePermission_equals_sameInstance_true()
   {
      AvailablePermission perm = new AvailablePermission().withName("order.delete");
      assertEquals(perm, perm);
   }



   /*******************************************************************************
    ** A permission is not equal to null.
    *******************************************************************************/
   @Test
   void testAvailablePermission_equals_null_false()
   {
      AvailablePermission perm = new AvailablePermission().withName("order.read");
      assertNotEquals(null, perm);
   }



   /*******************************************************************************
    ** A permission is not equal to an object of a different type.
    *******************************************************************************/
   @Test
   void testAvailablePermission_equals_differentType_false()
   {
      AvailablePermission perm = new AvailablePermission().withName("order.read");
      assertNotEquals("order.read", perm);
   }

}
