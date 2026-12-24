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

package com.kingsrook.qqq.backend.core.utils.lambdas;


import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Sanity tests for the Unsafe* functional-interface wrappers.
 **
 ** These interfaces exist to let callers pass lambdas that declare checked
 ** exceptions into APIs that accept them.  The tests verify:
 ** 1.  Each interface is assignable from the equivalent lambda.
 ** 2.  A checked exception thrown inside the lambda propagates to the caller.
 *******************************************************************************/
class UnsafeLambdasTest
{

   /*******************************************************************************
    ** UnsafeFunction — assignable from a lambda; return value is forwarded.
    *******************************************************************************/
   @Test
   void testUnsafeFunction_happyPath_returnsValue() throws Exception
   {
      UnsafeFunction<String, Integer, IOException> fn = s -> s.length();

      assertThat(fn.apply("hello")).isEqualTo(5);
   }



   /*******************************************************************************
    ** UnsafeFunction — checked exception thrown in the lambda propagates to caller.
    *******************************************************************************/
   @Test
   void testUnsafeFunction_checkedExceptionPropagates()
   {
      UnsafeFunction<String, Integer, IOException> fn = s ->
      {
         throw new IOException("read error");
      };

      assertThatThrownBy(() -> fn.apply("x"))
         .isInstanceOf(IOException.class)
         .hasMessage("read error");
   }



   /*******************************************************************************
    ** UnsafeConsumer — lambda body executes; checked exception propagates.
    *******************************************************************************/
   @Test
   void testUnsafeConsumer_happyPath_bodyExecuted() throws Exception
   {
      AtomicBoolean ran = new AtomicBoolean(false);

      UnsafeConsumer<String, IOException> consumer = s -> ran.set(true);
      consumer.run("anything");

      assertThat(ran).isTrue();
   }



   /*******************************************************************************
    ** UnsafeConsumer — checked exception thrown inside propagates.
    *******************************************************************************/
   @Test
   void testUnsafeConsumer_checkedExceptionPropagates()
   {
      UnsafeConsumer<String, IOException> consumer = s ->
      {
         throw new IOException("write error");
      };

      assertThatThrownBy(() -> consumer.run("x"))
         .isInstanceOf(IOException.class)
         .hasMessage("write error");
   }



   /*******************************************************************************
    ** UnsafeSupplier — lambda body executes and returns the value.
    *******************************************************************************/
   @Test
   void testUnsafeSupplier_happyPath_returnsValue() throws Exception
   {
      UnsafeSupplier<String, IOException> supplier = () -> "produced";

      assertThat(supplier.get()).isEqualTo("produced");
   }



   /*******************************************************************************
    ** UnsafeSupplier — checked exception thrown in the lambda propagates.
    *******************************************************************************/
   @Test
   void testUnsafeSupplier_checkedExceptionPropagates()
   {
      UnsafeSupplier<String, IOException> supplier = () ->
      {
         throw new IOException("supply error");
      };

      assertThatThrownBy(supplier::get)
         .isInstanceOf(IOException.class)
         .hasMessage("supply error");
   }



   /*******************************************************************************
    ** UnsafeVoidVoidMethod — interface can accept a no-arg lambda that throws.
    *******************************************************************************/
   @Test
   void testUnsafeVoidVoidMethod_happyPath_bodyExecuted() throws Exception
   {
      AtomicBoolean ran = new AtomicBoolean(false);

      UnsafeVoidVoidMethod<IOException> method = () -> ran.set(true);
      method.run();

      assertThat(ran).isTrue();
   }



   /*******************************************************************************
    ** UnsafeVoidVoidMethod — checked exception propagates to caller.
    *******************************************************************************/
   @Test
   void testUnsafeVoidVoidMethod_checkedExceptionPropagates()
   {
      UnsafeVoidVoidMethod<IOException> method = () ->
      {
         throw new IOException("run error");
      };

      assertThatThrownBy(method::run)
         .isInstanceOf(IOException.class)
         .hasMessage("run error");
   }

}
