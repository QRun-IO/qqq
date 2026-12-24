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

package com.kingsrook.qqq.backend.core.actions.automation;


import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for AutomationStatus enum.
 *******************************************************************************/
class AutomationStatusTest extends BaseTest
{

   /*******************************************************************************
    ** getById returns the correct constant for each known id.
    *******************************************************************************/
   @Test
   void testGetById_knownIds_returnsMatchingConstant()
   {
      assertEquals(AutomationStatus.PENDING_INSERT_AUTOMATIONS, AutomationStatus.getById(1));
      assertEquals(AutomationStatus.RUNNING_INSERT_AUTOMATIONS, AutomationStatus.getById(2));
      assertEquals(AutomationStatus.FAILED_INSERT_AUTOMATIONS, AutomationStatus.getById(3));
      assertEquals(AutomationStatus.PENDING_UPDATE_AUTOMATIONS, AutomationStatus.getById(4));
      assertEquals(AutomationStatus.RUNNING_UPDATE_AUTOMATIONS, AutomationStatus.getById(5));
      assertEquals(AutomationStatus.FAILED_UPDATE_AUTOMATIONS, AutomationStatus.getById(6));
      assertEquals(AutomationStatus.OK, AutomationStatus.getById(7));
   }



   /*******************************************************************************
    ** getById returns null for an id that is not assigned to any constant.
    *******************************************************************************/
   @Test
   void testGetById_unknownId_returnsNull()
   {
      assertNull(AutomationStatus.getById(99));
      assertNull(AutomationStatus.getById(0));
      assertNull(AutomationStatus.getById(-1));
   }



   /*******************************************************************************
    ** getById(null) returns null, not a NullPointerException.
    *******************************************************************************/
   @Test
   void testGetById_nullId_returnsNull()
   {
      assertNull(AutomationStatus.getById(null));
   }



   /*******************************************************************************
    ** Every constant round-trips through getById — getId → getById gives back the same constant.
    *******************************************************************************/
   @ParameterizedTest
   @EnumSource(AutomationStatus.class)
   void testGetById_roundTrip_returnsOriginalConstant(AutomationStatus status)
   {
      assertEquals(status, AutomationStatus.getById(status.getId()));
   }



   /*******************************************************************************
    ** Insert-group constants report "Insert"; update-group report "Update"; OK is "".
    *******************************************************************************/
   @Test
   void testGetInsertOrUpdate_classification()
   {
      assertThat(AutomationStatus.PENDING_INSERT_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Insert");
      assertThat(AutomationStatus.RUNNING_INSERT_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Insert");
      assertThat(AutomationStatus.FAILED_INSERT_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Insert");
      assertThat(AutomationStatus.PENDING_UPDATE_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Update");
      assertThat(AutomationStatus.RUNNING_UPDATE_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Update");
      assertThat(AutomationStatus.FAILED_UPDATE_AUTOMATIONS.getInsertOrUpdate()).isEqualTo("Update");
      assertThat(AutomationStatus.OK.getInsertOrUpdate()).isEqualTo("");
   }



   /*******************************************************************************
    ** PossibleValueEnum contract — getId/getLabel are consistent with getPossibleValue counterparts.
    *******************************************************************************/
   @ParameterizedTest
   @EnumSource(AutomationStatus.class)
   void testPossibleValueContract_idAndLabelMatchGetters(AutomationStatus status)
   {
      assertEquals(status.getId(), status.getPossibleValueId());
      assertEquals(status.getLabel(), status.getPossibleValueLabel());
      assertThat(status.getLabel()).isNotBlank();
   }



   /*******************************************************************************
    ** Each constant has a unique id — no two constants share the same id.
    *******************************************************************************/
   @Test
   void testAllIds_areUnique()
   {
      long distinctIds = java.util.Arrays.stream(AutomationStatus.values())
         .map(AutomationStatus::getId)
         .distinct()
         .count();

      assertEquals(AutomationStatus.values().length, distinctIds);
   }

}
