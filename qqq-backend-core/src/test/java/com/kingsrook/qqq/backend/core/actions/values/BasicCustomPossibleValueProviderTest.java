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

package com.kingsrook.qqq.backend.core.actions.values;


import java.io.Serializable;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.values.SearchPossibleValueSourceInput;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValue;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for BasicCustomPossibleValueProvider.
 **
 ** Uses a simple in-memory concrete subclass to exercise the template-method
 ** logic in getPossibleValue() and search() without any external dependencies.
 *******************************************************************************/
class BasicCustomPossibleValueProviderTest extends BaseTest
{

   /*******************************************************************************
    ** Minimal concrete provider backed by a static map of id → label.
    *******************************************************************************/
   private static class ColorProvider extends BasicCustomPossibleValueProvider<String, Integer>
   {
      private static final Map<Integer, String> COLORS = Map.of(1, "Red", 2, "Green", 3, "Blue");



      @Override
      protected QPossibleValue<Integer> makePossibleValue(String label)
      {
         Integer id = COLORS.entrySet().stream()
            .filter(e -> e.getValue().equals(label))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElseThrow();
         return new QPossibleValue<>(id, label);
      }



      @Override
      protected String getSourceObject(Serializable id) throws QException
      {
         return COLORS.get(Integer.valueOf(id.toString()));
      }



      @Override
      protected List<String> getAllSourceObjects() throws QException
      {
         return List.copyOf(COLORS.values());
      }
   }



   /*******************************************************************************
    ** getPossibleValue should return the mapped QPossibleValue for a known id.
    *******************************************************************************/
   @Test
   void testGetPossibleValue_knownId_returnsMappedValue() throws QException
   {
      ColorProvider provider = new ColorProvider();

      QPossibleValue<Integer> pv = provider.getPossibleValue(1);

      assertThat(pv).isNotNull();
      assertThat(pv.getId()).isEqualTo(1);
      assertThat(pv.getLabel()).isEqualTo("Red");
   }



   /*******************************************************************************
    ** getPossibleValue should return null (not throw) when getSourceObject returns
    ** null for an unknown id, allowing callers to handle the miss gracefully.
    *******************************************************************************/
   @Test
   void testGetPossibleValue_unknownId_returnsNull() throws QException
   {
      ColorProvider provider = new ColorProvider();

      QPossibleValue<Integer> pv = provider.getPossibleValue(999);

      assertThat(pv).isNull();
   }



   /*******************************************************************************
    ** search() must return all possible values when no filter term is provided.
    *******************************************************************************/
   @Test
   void testSearch_noFilter_returnsAllValues() throws QException
   {
      ColorProvider                   provider = new ColorProvider();
      SearchPossibleValueSourceInput  input    = new SearchPossibleValueSourceInput();

      List<QPossibleValue<Integer>> results = provider.search(input);

      assertThat(results).hasSize(3);
      assertThat(results).extracting(QPossibleValue::getLabel)
         .containsExactlyInAnyOrder("Red", "Green", "Blue");
   }



   /*******************************************************************************
    ** search() with a searchTerm filters by label prefix (startsWith, case-insensitive).
    ** "Re" matches "Red" only — "Green" starts with "G", not "Re".
    *******************************************************************************/
   @Test
   void testSearch_withLabelFilter_returnsStartsWithMatch() throws QException
   {
      ColorProvider                  provider = new ColorProvider();
      SearchPossibleValueSourceInput input    = new SearchPossibleValueSourceInput();
      input.setSearchTerm("Re");

      List<QPossibleValue<Integer>> results = provider.search(input);

      assertThat(results).hasSize(1);
      assertThat(results.get(0).getLabel()).isEqualTo("Red");
   }



   /*******************************************************************************
    ** search() with an idList should return only the entry whose id is in the list.
    *******************************************************************************/
   @Test
   void testSearch_withIdFilter_returnsSingleMatch() throws QException
   {
      ColorProvider                  provider = new ColorProvider();
      SearchPossibleValueSourceInput input    = new SearchPossibleValueSourceInput();
      input.setIdList(List.of((java.io.Serializable) 2));

      List<QPossibleValue<Integer>> results = provider.search(input);

      assertThat(results).hasSize(1);
      assertThat(results.get(0).getLabel()).isEqualTo("Green");
   }

}
