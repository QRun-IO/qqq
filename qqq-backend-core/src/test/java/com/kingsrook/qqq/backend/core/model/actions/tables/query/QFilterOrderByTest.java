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

package com.kingsrook.qqq.backend.core.model.actions.tables.query;


import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;


/*******************************************************************************
 ** Unit tests for QFilterOrderBy
 *******************************************************************************/
class QFilterOrderByTest extends BaseTest
{

   /*******************************************************************************
    ** Default constructor leaves fieldName null and isAscending = true.
    *******************************************************************************/
   @Test
   void testDefaultConstructor_ascendingByDefault()
   {
      QFilterOrderBy orderBy = new QFilterOrderBy();
      assertNull(orderBy.getFieldName());
      assertTrue(orderBy.getIsAscending());
   }



   /*******************************************************************************
    ** Single-arg constructor sets fieldName; isAscending remains true.
    *******************************************************************************/
   @Test
   void testFieldNameConstructor_ascendingByDefault()
   {
      QFilterOrderBy orderBy = new QFilterOrderBy("lastName");
      assertEquals("lastName", orderBy.getFieldName());
      assertTrue(orderBy.getIsAscending());
   }



   /*******************************************************************************
    ** Two-arg constructor sets both fieldName and isAscending.
    *******************************************************************************/
   @Test
   void testFullConstructor_descendingDirection()
   {
      QFilterOrderBy orderBy = new QFilterOrderBy("createdDate", false);
      assertEquals("createdDate", orderBy.getFieldName());
      assertFalse(orderBy.getIsAscending());
   }



   /*******************************************************************************
    ** Fluent setter withFieldName returns the same object for chaining.
    *******************************************************************************/
   @Test
   void testWithFieldName_fluent()
   {
      QFilterOrderBy orderBy = new QFilterOrderBy();
      QFilterOrderBy returned = orderBy.withFieldName("age");
      assertEquals("age", orderBy.getFieldName());
      assertEquals(orderBy, returned);
   }



   /*******************************************************************************
    ** Fluent setter withIsAscending flips the direction.
    *******************************************************************************/
   @Test
   void testWithIsAscending_fluent()
   {
      QFilterOrderBy orderBy = new QFilterOrderBy("score", true);
      QFilterOrderBy returned = orderBy.withIsAscending(false);
      assertFalse(orderBy.getIsAscending());
      assertEquals(orderBy, returned);
   }



   /*******************************************************************************
    ** toString produces "fieldName ASC" for ascending orders.
    *******************************************************************************/
   @Test
   void testToString_ascending()
   {
      assertEquals("lastName ASC", new QFilterOrderBy("lastName", true).toString());
   }



   /*******************************************************************************
    ** toString produces "fieldName DESC" for descending orders.
    *******************************************************************************/
   @Test
   void testToString_descending()
   {
      assertEquals("createdDate DESC", new QFilterOrderBy("createdDate", false).toString());
   }



   /*******************************************************************************
    ** clone() returns a new object that is equal in content but not the same reference.
    *******************************************************************************/
   @Test
   void testClone_isIndependentCopy()
   {
      QFilterOrderBy original = new QFilterOrderBy("firstName", false);
      QFilterOrderBy cloned   = original.clone();

      assertNotSame(original, cloned);
      assertEquals(original.getFieldName(), cloned.getFieldName());
      assertEquals(original.getIsAscending(), cloned.getIsAscending());
   }



   /*******************************************************************************
    ** Mutating the clone should not affect the original.
    *******************************************************************************/
   @Test
   void testClone_mutationIsIsolated()
   {
      QFilterOrderBy original = new QFilterOrderBy("firstName", true);
      QFilterOrderBy cloned   = original.clone();

      cloned.setFieldName("lastName");
      cloned.setIsAscending(false);

      assertEquals("firstName", original.getFieldName());
      assertTrue(original.getIsAscending());
   }

}
