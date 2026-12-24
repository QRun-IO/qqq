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

package com.kingsrook.qqq.backend.core.actions.async;


import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for JobGoingAsyncException — verifying that the constructor stores
 ** the jobUUID and that getJobUUID() returns it.
 *******************************************************************************/
class JobGoingAsyncExceptionTest extends BaseTest
{

   /*******************************************************************************
    ** Constructor should store the jobUUID passed as an argument.
    *******************************************************************************/
   @Test
   void testConstructor_storesJobUUID()
   {
      String uuid = "550e8400-e29b-41d4-a716-446655440000";
      JobGoingAsyncException exception = new JobGoingAsyncException(uuid);
      // assert that getJobUUID() returns exactly the UUID supplied to the constructor
      assertThat(exception.getJobUUID()).isEqualTo(uuid);
   }



   /*******************************************************************************
    ** getJobUUID() should return null when the constructor received null.
    *******************************************************************************/
   @Test
   void testGetJobUUID_nullUUID_returnsNull()
   {
      JobGoingAsyncException exception = new JobGoingAsyncException(null);
      // assert that getJobUUID() is null when null was passed to the constructor
      assertThat(exception.getJobUUID()).isNull();
   }



   /*******************************************************************************
    ** JobGoingAsyncException must extend Exception (it is a signal, not a Runtime).
    *******************************************************************************/
   @Test
   void testClassHierarchy_extendsException()
   {
      JobGoingAsyncException exception = new JobGoingAsyncException("any-uuid");
      // assert that the exception is an instance of java.lang.Exception (checked)
      assertThat(exception).isInstanceOf(Exception.class);
      assertThat(exception).isNotInstanceOf(RuntimeException.class);
   }

}
