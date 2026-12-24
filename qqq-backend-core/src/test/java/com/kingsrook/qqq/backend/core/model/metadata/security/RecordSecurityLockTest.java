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

package com.kingsrook.qqq.backend.core.model.metadata.security;


import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for RecordSecurityLock
 *******************************************************************************/
class RecordSecurityLockTest
{

   /*******************************************************************************
    ** Defaults: nullValueBehavior=DENY, lockScope=READ_AND_WRITE, other fields null.
    *******************************************************************************/
   @Test
   void testDefaults_nullValueBehaviorDenyAndReadAndWriteScope()
   {
      RecordSecurityLock lock = new RecordSecurityLock();
      assertEquals(RecordSecurityLock.NullValueBehavior.DENY, lock.getNullValueBehavior());
      assertEquals(RecordSecurityLock.LockScope.READ_AND_WRITE, lock.getLockScope());
      assertNull(lock.getSecurityKeyType());
      assertNull(lock.getFieldName());
      assertNull(lock.getJoinNameChain());
   }



   /*******************************************************************************
    ** clone() should produce a distinct object with equal field values.
    *******************************************************************************/
   @Test
   void testClone_producesSeparateInstance()
   {
      RecordSecurityLock original = new RecordSecurityLock()
         .withSecurityKeyType("clientId")
         .withFieldName("order.clientId")
         .withNullValueBehavior(RecordSecurityLock.NullValueBehavior.ALLOW)
         .withLockScope(RecordSecurityLock.LockScope.WRITE)
         .withJoinNameChain(new ArrayList<>(List.of("orderJoin", "lineItemJoin")));

      RecordSecurityLock clone = original.clone();

      assertNotSame(original, clone);
      assertEquals(original.getSecurityKeyType(), clone.getSecurityKeyType());
      assertEquals(original.getFieldName(), clone.getFieldName());
      assertEquals(original.getNullValueBehavior(), clone.getNullValueBehavior());
      assertEquals(original.getLockScope(), clone.getLockScope());
      assertEquals(original.getJoinNameChain(), clone.getJoinNameChain());
   }



   /*******************************************************************************
    ** clone() joinNameChain must be a deep copy — mutating the clone must not
    ** affect the original.
    *******************************************************************************/
   @Test
   void testClone_joinNameChain_isDeepCopy()
   {
      RecordSecurityLock original = new RecordSecurityLock()
         .withJoinNameChain(new ArrayList<>(List.of("join1")));

      RecordSecurityLock clone = original.clone();
      clone.getJoinNameChain().add("join2");

      assertThat(original.getJoinNameChain()).hasSize(1);
      assertThat(clone.getJoinNameChain()).hasSize(2);
   }



   /*******************************************************************************
    ** clone() with null joinNameChain should leave clone's chain null.
    *******************************************************************************/
   @Test
   void testClone_nullJoinNameChain_remainsNull()
   {
      RecordSecurityLock original = new RecordSecurityLock();
      RecordSecurityLock clone    = original.clone();

      assertNull(clone.getJoinNameChain());
   }



   /*******************************************************************************
    ** NullValueBehavior.tryToGetFromString returns expected enum values.
    *******************************************************************************/
   @Test
   void testNullValueBehavior_tryToGetFromString_knownValues()
   {
      assertEquals(RecordSecurityLock.NullValueBehavior.ALLOW, RecordSecurityLock.NullValueBehavior.tryToGetFromString("allow"));
      assertEquals(RecordSecurityLock.NullValueBehavior.ALLOW, RecordSecurityLock.NullValueBehavior.tryToGetFromString("ALLOW"));
      assertEquals(RecordSecurityLock.NullValueBehavior.DENY, RecordSecurityLock.NullValueBehavior.tryToGetFromString("deny"));
      assertEquals(RecordSecurityLock.NullValueBehavior.ALLOW_WRITE_ONLY, RecordSecurityLock.NullValueBehavior.tryToGetFromString("allow_write_only"));
      assertEquals(RecordSecurityLock.NullValueBehavior.ALLOW_WRITE_ONLY, RecordSecurityLock.NullValueBehavior.tryToGetFromString("allowwriteonly"));
   }



   /*******************************************************************************
    ** NullValueBehavior.tryToGetFromString returns null for unknown strings.
    *******************************************************************************/
   @Test
   void testNullValueBehavior_tryToGetFromString_unknownReturnsNull()
   {
      assertNull(RecordSecurityLock.NullValueBehavior.tryToGetFromString("unknown"));
      assertNull(RecordSecurityLock.NullValueBehavior.tryToGetFromString(""));
      assertNull(RecordSecurityLock.NullValueBehavior.tryToGetFromString(null));
   }



   /*******************************************************************************
    ** toString includes all field values for diagnostics.
    *******************************************************************************/
   @Test
   void testToString_containsKeyFields()
   {
      RecordSecurityLock lock = new RecordSecurityLock()
         .withSecurityKeyType("clientId")
         .withFieldName("order.clientId")
         .withLockScope(RecordSecurityLock.LockScope.WRITE);

      String result = lock.toString();
      assertThat(result).contains("clientId");
      assertThat(result).contains("order.clientId");
      assertThat(result).contains("WRITE");
   }



   /*******************************************************************************
    ** Fluent setters return the same instance.
    *******************************************************************************/
   @Test
   void testFluentSetters_returnThis()
   {
      RecordSecurityLock lock = new RecordSecurityLock();
      assertThat(lock.withSecurityKeyType("k")).isSameAs(lock);
      assertThat(lock.withFieldName("f")).isSameAs(lock);
      assertThat(lock.withNullValueBehavior(RecordSecurityLock.NullValueBehavior.ALLOW)).isSameAs(lock);
      assertThat(lock.withLockScope(RecordSecurityLock.LockScope.READ)).isSameAs(lock);
      assertThat(lock.withJoinNameChain(new ArrayList<>())).isSameAs(lock);
   }



   /*******************************************************************************
    ** LockScope enum covers all three access-control modes.
    *******************************************************************************/
   @Test
   void testLockScope_allValuesExist()
   {
      assertNotNull(RecordSecurityLock.LockScope.READ_AND_WRITE);
      assertNotNull(RecordSecurityLock.LockScope.WRITE);
      assertNotNull(RecordSecurityLock.LockScope.READ);
   }

}
