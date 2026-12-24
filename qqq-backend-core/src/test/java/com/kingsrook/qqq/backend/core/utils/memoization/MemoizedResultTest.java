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


import java.time.Instant;
import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for MemoizedResult
 *******************************************************************************/
class MemoizedResultTest extends BaseTest
{

   /*******************************************************************************
    ** Constructor stores the given result value.
    *******************************************************************************/
   @Test
   void testGetResult_returnsStoredValue()
   {
      MemoizedResult<String> result = new MemoizedResult<>("hello");
      assertEquals("hello", result.getResult());
   }



   /*******************************************************************************
    ** Constructor supports null values (needed for mayStoreNullValues memoizations).
    *******************************************************************************/
   @Test
   void testGetResult_nullValue()
   {
      MemoizedResult<String> result = new MemoizedResult<>(null);
      assertNull(result.getResult());
   }



   /*******************************************************************************
    ** Constructor captures an Instant at creation time, not null.
    *******************************************************************************/
   @Test
   void testGetTime_capturedAtConstruction()
   {
      Instant             before = Instant.now();
      MemoizedResult<Integer> result = new MemoizedResult<>(42);
      Instant             after  = Instant.now();

      assertNotNull(result.getTime());
      assertThat(result.getTime()).isAfterOrEqualTo(before).isBeforeOrEqualTo(after);
   }



   /*******************************************************************************
    ** Works with any type parameter — Integer example.
    *******************************************************************************/
   @Test
   void testGenericType_integer()
   {
      MemoizedResult<Integer> result = new MemoizedResult<>(99);
      assertEquals(99, result.getResult());
   }



   /*******************************************************************************
    ** Two MemoizedResult instances for the same value have independent times.
    *******************************************************************************/
   @Test
   void testTwoInstances_independentTimes() throws InterruptedException
   {
      MemoizedResult<String> first = new MemoizedResult<>("a");
      Thread.sleep(2);
      MemoizedResult<String> second = new MemoizedResult<>("b");

      assertThat(second.getTime()).isAfterOrEqualTo(first.getTime());
   }

}
