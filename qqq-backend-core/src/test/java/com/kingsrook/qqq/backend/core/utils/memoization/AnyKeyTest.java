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

package com.kingsrook.qqq.backend.core.utils.memoization;


import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for AnyKey — a singleton memoization key for no-arg functions.
 *******************************************************************************/
class AnyKeyTest extends BaseTest
{

   /*******************************************************************************
    ** getInstance() never returns null.
    *******************************************************************************/
   @Test
   void testGetInstance_returnsNonNull()
   {
      assertNotNull(AnyKey.getInstance());
   }



   /*******************************************************************************
    ** Repeated calls to getInstance() return the same object reference — it is a
    ** true singleton.
    *******************************************************************************/
   @Test
   void testGetInstance_isSingleton()
   {
      AnyKey first  = AnyKey.getInstance();
      AnyKey second = AnyKey.getInstance();
      assertSame(first, second);
   }



   /*******************************************************************************
    ** equals() returns true only when the other reference is the same instance
    ** (identity equality).
    *******************************************************************************/
   @Test
   void testEquals_sameInstance_returnsTrue()
   {
      AnyKey key = AnyKey.getInstance();
      assertTrue(key.equals(key));
   }



   /*******************************************************************************
    ** equals() returns false for any object that is not the singleton itself.
    *******************************************************************************/
   @Test
   void testEquals_differentObject_returnsFalse()
   {
      AnyKey key = AnyKey.getInstance();
      assertFalse(key.equals("anything"));
      assertFalse(key.equals(null));
      assertFalse(key.equals(new Object()));
   }



   /*******************************************************************************
    ** hashCode() always returns 1, making AnyKey safe as a map key and consistent
    ** across calls.
    *******************************************************************************/
   @Test
   void testHashCode_alwaysOne()
   {
      assertEquals(1, AnyKey.getInstance().hashCode());
      assertEquals(1, AnyKey.getInstance().hashCode());
   }



   /*******************************************************************************
    ** AnyKey works as a Memoization key for a zero-argument function — the
    ** memoized supplier should be invoked only once across multiple lookups.
    *******************************************************************************/
   @Test
   void testUsedAsMemoizationKey_invokedOnlyOnce() throws Exception
   {
      Memoization<AnyKey, String> memo     = new Memoization<>();
      int[]                       callCount = { 0 };

      for(int i = 0; i < 5; i++)
      {
         memo.getResult(AnyKey.getInstance(), key ->
         {
            callCount[0]++;
            return "value";
         });
      }

      assertEquals(1, callCount[0]);
   }

}
