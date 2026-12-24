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

package com.kingsrook.qqq.backend.core.scheduler.schedulable.identity;


import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Unit tests for BasicSchedulableIdentity — covers null/empty identity guard,
 ** accessor methods, equals/hashCode contract, and toString.
 *******************************************************************************/
class BasicSchedulableIdentityTest
{

   /*******************************************************************************
    ** Null identity string must be rejected at construction time.
    *******************************************************************************/
   @Test
   void testConstructor_nullIdentity_throwsIllegalArgument()
   {
      assertThatThrownBy(() -> new BasicSchedulableIdentity(null, "some description"))
         .isInstanceOf(IllegalArgumentException.class)
         .hasMessageContaining("Identity may not be null or empty");
   }



   /*******************************************************************************
    ** Empty identity string must also be rejected.
    *******************************************************************************/
   @Test
   void testConstructor_emptyIdentity_throwsIllegalArgument()
   {
      assertThatThrownBy(() -> new BasicSchedulableIdentity("", "some description"))
         .isInstanceOf(IllegalArgumentException.class)
         .hasMessageContaining("Identity may not be null or empty");
   }



   /*******************************************************************************
    ** Blank (whitespace-only) identity must be rejected.
    *******************************************************************************/
   @Test
   void testConstructor_blankIdentity_throwsIllegalArgument()
   {
      assertThatThrownBy(() -> new BasicSchedulableIdentity("   ", "desc"))
         .isInstanceOf(IllegalArgumentException.class);
   }



   /*******************************************************************************
    ** Valid identity and description should be accessible through getters.
    *******************************************************************************/
   @Test
   void testGetters_returnConstructorValues()
   {
      BasicSchedulableIdentity id = new BasicSchedulableIdentity("process:myJob", "My Job");

      assertThat(id.getIdentity()).isEqualTo("process:myJob");
      assertThat(id.getDescription()).isEqualTo("My Job");
   }



   /*******************************************************************************
    ** toString() must return the identity string (used in log output).
    *******************************************************************************/
   @Test
   void testToString_returnsIdentity()
   {
      BasicSchedulableIdentity id = new BasicSchedulableIdentity("queue:myQueue", "desc");

      assertThat(id.toString()).isEqualTo("queue:myQueue");
   }



   /*******************************************************************************
    ** Two instances with the same identity are equal regardless of description —
    ** equality is identity-keyed, not description-keyed.
    *******************************************************************************/
   @Test
   void testEquals_sameIdentityDifferentDescription_areEqual()
   {
      BasicSchedulableIdentity a = new BasicSchedulableIdentity("process:foo", "Foo Process");
      BasicSchedulableIdentity b = new BasicSchedulableIdentity("process:foo", "Renamed Foo");

      assertThat(a).isEqualTo(b);
      assertThat(a.hashCode()).isEqualTo(b.hashCode());
   }



   /*******************************************************************************
    ** Two instances with different identities must not be equal.
    *******************************************************************************/
   @Test
   void testEquals_differentIdentity_notEqual()
   {
      BasicSchedulableIdentity a = new BasicSchedulableIdentity("process:foo", "desc");
      BasicSchedulableIdentity b = new BasicSchedulableIdentity("process:bar", "desc");

      assertThat(a).isNotEqualTo(b);
   }



   /*******************************************************************************
    ** An instance must be equal to itself (reflexivity).
    *******************************************************************************/
   @Test
   void testEquals_sameInstance_isEqual()
   {
      BasicSchedulableIdentity id = new BasicSchedulableIdentity("process:foo", "Foo");

      assertThat(id).isEqualTo(id);
   }



   /*******************************************************************************
    ** Not equal to null or a different class.
    *******************************************************************************/
   @Test
   void testEquals_nullAndDifferentClass_notEqual()
   {
      BasicSchedulableIdentity id = new BasicSchedulableIdentity("process:foo", "Foo");

      assertThat(id).isNotEqualTo(null);
      assertThat(id).isNotEqualTo("process:foo");
   }



   /*******************************************************************************
    ** Equal instances must hash to the same bucket — HashSet deduplication test.
    *******************************************************************************/
   @Test
   void testHashCode_equalObjectsInSet_deduplicatesCorrectly()
   {
      BasicSchedulableIdentity a = new BasicSchedulableIdentity("process:foo", "Original");
      BasicSchedulableIdentity b = new BasicSchedulableIdentity("process:foo", "Copy");
      BasicSchedulableIdentity c = new BasicSchedulableIdentity("process:bar", "Different");

      Set<BasicSchedulableIdentity> set = new HashSet<>();
      set.add(a);
      set.add(b);
      set.add(c);

      assertThat(set).hasSize(2);
   }

}
