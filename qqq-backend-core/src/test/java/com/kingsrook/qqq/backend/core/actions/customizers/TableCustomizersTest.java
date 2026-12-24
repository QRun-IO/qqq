/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.customizers;


import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for TableCustomizers enum.
 **
 ** forRole() is the only logic-bearing method — callers that don't null-check
 ** will NPE if an unknown role string arrives.  These tests lock down the
 ** contract so a rename or typo in the role string is immediately caught.
 *******************************************************************************/
class TableCustomizersTest
{

   /*******************************************************************************
    ** Every declared enum constant round-trips through forRole().
    *******************************************************************************/
   @Test
   void testForRole_knownRoles_returnsMatchingConstant()
   {
      for(TableCustomizers tc : TableCustomizers.values())
      {
         TableCustomizers found = TableCustomizers.forRole(tc.getRole());
         assertNotNull(found, "forRole should return non-null for role: " + tc.getRole());
         assertEquals(tc, found, "forRole should return the same constant for role: " + tc.getRole());
      }
   }



   /*******************************************************************************
    ** forRole returns null for an unrecognised role string — callers must null-check.
    *******************************************************************************/
   @Test
   void testForRole_unknownRole_returnsNull()
   {
      assertNull(TableCustomizers.forRole("doesNotExist"));
   }



   /*******************************************************************************
    ** forRole returns null for null input without throwing.
    *******************************************************************************/
   @Test
   void testForRole_null_returnsNull()
   {
      assertNull(TableCustomizers.forRole(null));
   }



   /*******************************************************************************
    ** forRole is case-sensitive — wrong case must not match.
    *******************************************************************************/
   @Test
   void testForRole_wrongCase_returnsNull()
   {
      assertNull(TableCustomizers.forRole("PostQueryRecord"));
      assertNull(TableCustomizers.forRole("POSTQUERYRECORD"));
   }



   /*******************************************************************************
    ** Every constant exposes a non-null expectedType that is an interface or class.
    *******************************************************************************/
   @Test
   void testGetExpectedType_allConstantsHaveNonNullType()
   {
      for(TableCustomizers tc : TableCustomizers.values())
      {
         assertNotNull(tc.getExpectedType(), "expectedType should not be null for: " + tc);
      }
   }

}
