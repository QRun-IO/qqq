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

package com.kingsrook.qqq.backend.core.scheduler.schedulable;


import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeType;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.runner.SchedulableProcessRunner;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for SchedulableType POJO — getter/setter and fluent-setter contracts.
 *******************************************************************************/
class SchedulableTypeTest
{

   /*******************************************************************************
    ** New instance should have null fields.
    *******************************************************************************/
   @Test
   void testDefaults_allNull()
   {
      SchedulableType type = new SchedulableType();

      assertNull(type.getName());
      assertNull(type.getRunner());
   }



   /*******************************************************************************
    ** setName / getName must round-trip correctly.
    *******************************************************************************/
   @Test
   void testSetName_getName_roundTrip()
   {
      SchedulableType type = new SchedulableType();
      type.setName("process");

      assertEquals("process", type.getName());
   }



   /*******************************************************************************
    ** withName must return the same instance (fluent setter contract).
    *******************************************************************************/
   @Test
   void testWithName_returnsSameInstance()
   {
      SchedulableType type     = new SchedulableType();
      SchedulableType returned = type.withName("queue");

      assertThat(returned).isSameAs(type);
      assertEquals("queue", type.getName());
   }



   /*******************************************************************************
    ** setRunner / getRunner must round-trip correctly.
    *******************************************************************************/
   @Test
   void testSetRunner_getRunner_roundTrip()
   {
      QCodeReference  ref  = new QCodeReference(SchedulableProcessRunner.class);
      SchedulableType type = new SchedulableType();
      type.setRunner(ref);

      assertThat(type.getRunner()).isSameAs(ref);
   }



   /*******************************************************************************
    ** withRunner must return the same instance (fluent setter contract).
    *******************************************************************************/
   @Test
   void testWithRunner_returnsSameInstance()
   {
      QCodeReference  ref     = new QCodeReference(SchedulableProcessRunner.class);
      SchedulableType type    = new SchedulableType();
      SchedulableType returned = type.withRunner(ref);

      assertThat(returned).isSameAs(type);
      assertThat(type.getRunner()).isSameAs(ref);
   }



   /*******************************************************************************
    ** All fluent setters chained together must yield the correct field values.
    *******************************************************************************/
   @Test
   void testFluentChain_allFields_correct()
   {
      QCodeReference ref  = new QCodeReference(SchedulableProcessRunner.class);
      SchedulableType type = new SchedulableType()
         .withName("myType")
         .withRunner(ref);

      assertEquals("myType", type.getName());
      assertThat(type.getRunner()).isSameAs(ref);
   }

}
