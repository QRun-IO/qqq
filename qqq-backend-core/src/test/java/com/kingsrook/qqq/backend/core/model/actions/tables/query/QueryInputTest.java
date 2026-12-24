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

package com.kingsrook.qqq.backend.core.model.actions.tables.query;


import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.tables.QueryHint;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for QueryInput — covering clone() defensive copies, hint management,
 ** flag management, and fluent join accumulation.
 *******************************************************************************/
class QueryInputTest extends BaseTest
{

   /*******************************************************************************
    ** clone() with no mutable fields set returns a non-null copy with same tableName.
    *******************************************************************************/
   @Test
   void testClone_minimal_returnsEquivalentObject() throws CloneNotSupportedException
   {
      QueryInput original = new QueryInput("myTable");

      QueryInput clone = original.clone();

      assertNotNull(clone);
      assertNotSame(original, clone);
      assertEquals("myTable", clone.getTableName());
   }



   /*******************************************************************************
    ** clone() creates an independent list for queryJoins — adding to the clone
    ** must not affect the original.
    *******************************************************************************/
   @Test
   void testClone_queryJoins_isIndependentCopy() throws CloneNotSupportedException
   {
      QueryInput original = new QueryInput("t")
         .withQueryJoin(new QueryJoin("tableA").withAlias("a"));

      QueryInput clone = original.clone();
      clone.withQueryJoin(new QueryJoin("tableB").withAlias("b"));

      assertEquals(1, original.getQueryJoins().size(), "original queryJoins should remain size 1");
      assertEquals(2, clone.getQueryJoins().size());
   }



   /*******************************************************************************
    ** clone() creates an independent set for fieldsToTranslatePossibleValues.
    *******************************************************************************/
   @Test
   void testClone_fieldsToTranslatePossibleValues_isIndependentCopy() throws CloneNotSupportedException
   {
      Set<String> fields = new HashSet<>(Set.of("status"));
      QueryInput original = new QueryInput("t")
         .withFieldsToTranslatePossibleValues(fields);

      QueryInput clone = original.clone();
      clone.getFieldsToTranslatePossibleValues().add("extra");

      assertFalse(original.getFieldsToTranslatePossibleValues().contains("extra"),
         "clone modification must not bleed into original");
   }



   /*******************************************************************************
    ** clone() creates an independent EnumSet for queryHints.
    *******************************************************************************/
   @Test
   void testClone_queryHints_isIndependentCopy() throws CloneNotSupportedException
   {
      QueryInput original = new QueryInput("t")
         .withQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS);

      QueryInput clone = original.clone();
      clone.withQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND);

      assertFalse(original.hasQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND),
         "adding hint to clone must not affect original");
   }



   /*******************************************************************************
    ** hasQueryHint() returns false when hints set is null (default state).
    *******************************************************************************/
   @Test
   void testHasQueryHint_nullSet_returnsFalse()
   {
      QueryInput input = new QueryInput();
      input.setQueryHints(null);

      assertFalse(input.hasQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS));
   }



   /*******************************************************************************
    ** hasQueryHint() returns true only for hints that were added.
    *******************************************************************************/
   @Test
   void testHasQueryHint_hintPresent_returnsTrue()
   {
      QueryInput input = new QueryInput()
         .withQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS);

      assertTrue(input.hasQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS));
      assertFalse(input.hasQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND));
   }



   /*******************************************************************************
    ** withoutQueryHint() removes the specified hint; others remain.
    *******************************************************************************/
   @Test
   void testWithoutQueryHint_removesOnlySpecifiedHint()
   {
      QueryInput input = new QueryInput()
         .withQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS)
         .withQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND);

      input.withoutQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS);

      assertFalse(input.hasQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS));
      assertTrue(input.hasQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND));
   }



   /*******************************************************************************
    ** withoutQueryHint() on a null set is a safe no-op.
    *******************************************************************************/
   @Test
   void testWithoutQueryHint_nullSet_noException()
   {
      QueryInput input = new QueryInput();
      input.setQueryHints(null);

      input.withoutQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS);

      assertFalse(input.hasQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS));
   }



   /*******************************************************************************
    ** withQueryJoin() lazily initialises the list and accumulates joins.
    *******************************************************************************/
   @Test
   void testWithQueryJoin_multipleCallsAccumulate()
   {
      QueryInput input = new QueryInput("orders");
      assertNull(input.getQueryJoins(), "list should start null");

      input.withQueryJoin(new QueryJoin("customer").withAlias("c"));
      input.withQueryJoin(new QueryJoin("address").withAlias("a"));

      assertNotNull(input.getQueryJoins());
      assertEquals(2, input.getQueryJoins().size());
      assertThat(input.getQueryJoins()).extracting(QueryJoin::getAlias)
         .containsExactly("c", "a");
   }



   /*******************************************************************************
    ** hasFlag() returns false when flags is null (default state).
    *******************************************************************************/
   @Test
   void testHasFlag_nullFlags_returnsFalse()
   {
      QueryInput input = new QueryInput();
      assertNull(input.getFlags());

      assertFalse(input.hasFlag(SampleActionFlag.FLAG_A));
   }



   /*******************************************************************************
    ** withFlag() lazily creates the set; hasFlag() detects it; a different flag is not present.
    *******************************************************************************/
   @Test
   void testWithFlag_andHasFlag_detectsCorrectly()
   {
      QueryInput input = new QueryInput()
         .withFlag(SampleActionFlag.FLAG_A);

      assertTrue(input.hasFlag(SampleActionFlag.FLAG_A));
      assertFalse(input.hasFlag(SampleActionFlag.FLAG_B));
   }



   /*******************************************************************************
    ** fieldNamesToInclude: null means "include all" (default).
    *******************************************************************************/
   @Test
   void testFieldNamesToInclude_defaultIsNull()
   {
      QueryInput input = new QueryInput();
      assertNull(input.getFieldNamesToInclude(),
         "null fieldNamesToInclude signals include-all to backends");
   }



   /*******************************************************************************
    ** withFieldNamesToInclude stores and returns the set via getter.
    *******************************************************************************/
   @Test
   void testWithFieldNamesToInclude_storedAndRetrievable()
   {
      Set<String> wanted = Set.of("id", "name");
      QueryInput input = new QueryInput()
         .withFieldNamesToInclude(wanted);

      assertThat(input.getFieldNamesToInclude()).containsExactlyInAnyOrder("id", "name");
   }



   /*******************************************************************************
    ** Minimal ActionFlag enum used by flag tests — avoids pulling in production
    ** flag definitions that may change.
    *******************************************************************************/
   private enum SampleActionFlag implements com.kingsrook.qqq.backend.core.model.actions.tables.ActionFlag
   {
      FLAG_A,
      FLAG_B
   }

}
