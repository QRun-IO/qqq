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

package com.kingsrook.qqq.backend.core.model.metadata.fields;


import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import com.kingsrook.qqq.backend.core.utils.Pair;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for FieldAdornment
 *******************************************************************************/
class FieldAdornmentTest
{

   /*******************************************************************************
    ** Default constructor leaves type null and values empty map.
    *******************************************************************************/
   @Test
   void testDefaultConstructor_typeNullValuesEmpty()
   {
      FieldAdornment adornment = new FieldAdornment();
      assertNull(adornment.getType());
      assertNotNull(adornment.getValues());
      assertTrue(adornment.getValues().isEmpty());
   }



   /*******************************************************************************
    ** Single-arg constructor sets type; values map is initialized.
    *******************************************************************************/
   @Test
   void testConstructorWithType_setsType()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE);
      assertEquals(AdornmentType.SIZE, adornment.getType());
      assertNotNull(adornment.getValues());
   }



   /*******************************************************************************
    ** Two-arg constructor sets both type and values.
    *******************************************************************************/
   @Test
   void testConstructorWithTypeAndValues_setsBoth()
   {
      Map<String, java.io.Serializable> values = new HashMap<>();
      values.put("width", 200);
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE, values);

      assertEquals(AdornmentType.SIZE, adornment.getType());
      assertEquals(1, adornment.getValues().size());
      assertEquals(200, adornment.getValues().get("width"));
   }



   /*******************************************************************************
    ** getValue() returns the value when key exists.
    *******************************************************************************/
   @Test
   void testGetValue_existingKey_returnsValue()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE)
         .withValue("width", 100);

      Optional<java.io.Serializable> result = adornment.getValue("width");
      assertTrue(result.isPresent());
      assertEquals(100, result.get());
   }



   /*******************************************************************************
    ** getValue() returns empty Optional when key is absent.
    *******************************************************************************/
   @Test
   void testGetValue_missingKey_returnsEmpty()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE);
      assertFalse(adornment.getValue("nonexistent").isPresent());
   }



   /*******************************************************************************
    ** getValue() with null key returns empty Optional, not NPE.
    *******************************************************************************/
   @Test
   void testGetValue_nullKey_returnsEmpty()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE)
         .withValue("width", 100);

      assertFalse(adornment.getValue(null).isPresent());
   }



   /*******************************************************************************
    ** getValue() when values map is null (set explicitly) returns empty Optional.
    *******************************************************************************/
   @Test
   void testGetValue_nullValuesMap_returnsEmpty()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE);
      adornment.setValues(null);

      assertFalse(adornment.getValue("width").isPresent());
   }



   /*******************************************************************************
    ** withValue(Pair) delegates to withValue(String, Serializable).
    *******************************************************************************/
   @Test
   void testWithValuePair_storesValue()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE)
         .withValue(Pair.of("height", 50));

      assertTrue(adornment.getValue("height").isPresent());
      assertEquals(50, adornment.getValue("height").get());
   }



   /*******************************************************************************
    ** withValues(Pair...) stores all entries.
    *******************************************************************************/
   @Test
   @SuppressWarnings("unchecked")
   void testWithValuesPairVarargs_storesAll()
   {
      Pair<String, java.io.Serializable> w = Pair.of("width", 100);
      Pair<String, java.io.Serializable> h = Pair.of("height", 200);
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE)
         .withValues(w, h);

      assertEquals(100, adornment.getValue("width").get());
      assertEquals(200, adornment.getValue("height").get());
   }



   /*******************************************************************************
    ** withValue initialises the map lazily when it was previously null.
    *******************************************************************************/
   @Test
   void testWithValue_nullMapInitialisedLazily()
   {
      FieldAdornment adornment = new FieldAdornment(AdornmentType.SIZE);
      adornment.setValues(null);

      adornment.withValue("key", "value");

      assertNotNull(adornment.getValues());
      assertEquals("value", adornment.getValue("key").get());
   }



   /*******************************************************************************
    ** Fluent setters return the same instance (method-chaining contract).
    *******************************************************************************/
   @Test
   void testFluentSetters_returnThis()
   {
      FieldAdornment adornment = new FieldAdornment();
      assertThat(adornment.withType(AdornmentType.SIZE)).isSameAs(adornment);
      assertThat(adornment.withValue("k", "v")).isSameAs(adornment);
      assertThat(adornment.withValues(new HashMap<>())).isSameAs(adornment);
   }

}
