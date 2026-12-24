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

package com.kingsrook.qqq.backend.core.logging;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeSupplier;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for LogPair — covering all toString() branches.
 *******************************************************************************/
class LogPairTest extends BaseTest
{

   /*******************************************************************************
    ** toString() with a null key should render the key literal as "null".
    *******************************************************************************/
   @Test
   void testToString_nullKey_rendersNullLiteral()
   {
      LogPair logPair = new LogPair(null, "someValue");
      // assert that toString() contains "null": (i.e. key portion is "\"null\":")
      assertThat(logPair.toString()).startsWith("\"null\":");
   }



   /*******************************************************************************
    ** toString() with a double-quote character in the key should replace it with '.'.
    *******************************************************************************/
   @Test
   void testToString_doubleQuoteInKey_replacedWithDot()
   {
      LogPair logPair = new LogPair("my\"key", "value");
      // assert that toString() does not contain a literal " in the key portion, and contains 'my.key'
      assertThat(logPair.toString()).contains("my.key");
   }



   /*******************************************************************************
    ** toString() with a null value should render the value as the unquoted literal null.
    *******************************************************************************/
   @Test
   void testToString_nullValue_rendersNullLiteral()
   {
      LogPair logPair = new LogPair("key", null);
      // assert that toString() ends with ":null" (unquoted)
      assertThat(logPair.toString()).isEqualTo("\"key\":null");
   }



   /*******************************************************************************
    ** toString() with a Number value should render it unquoted.
    *******************************************************************************/
   @Test
   void testToString_numberValue_renderedUnquoted()
   {
      LogPair logPair = new LogPair("count", 42);
      // assert that toString() is "count":42 with no surrounding quotes on the number
      assertThat(logPair.toString()).isEqualTo("\"count\":42");
   }



   /*******************************************************************************
    ** toString() with a String value should render it quoted, and internal
    ** double-quotes should be escaped as \".
    *******************************************************************************/
   @Test
   void testToString_stringValue_quotedAndInternalQuotesEscaped()
   {
      LogPair logPair = new LogPair("msg", "say \"hello\"");
      // assert that the value portion is wrapped in quotes and internal " become \"
      assertThat(logPair.toString()).isEqualTo("\"msg\":\"say \\\"hello\\\"\"");
   }



   /*******************************************************************************
    ** toString() with a nested LogPair value should wrap the nested pair in { }.
    *******************************************************************************/
   @Test
   void testToString_nestedLogPairValue_wrappedInBraces()
   {
      LogPair inner = new LogPair("inner", "val");
      LogPair outer = new LogPair("outer", inner);
      // assert that the outer toString() contains {\"inner\":\"val\"}
      assertThat(outer.toString()).isEqualTo("\"outer\":{\"inner\":\"val\"}");
   }



   /*******************************************************************************
    ** toString() with a LogPair[] value should render each non-null pair inside
    ** { } and filter out null entries in the array.
    *******************************************************************************/
   @Test
   void testToString_logPairArrayValue_multipleKeysWithNullsFiltered()
   {
      LogPair[] pairs = new LogPair[] {
         new LogPair("a", 1),
         null,
         new LogPair("b", 2)
      };
      LogPair logPair = new LogPair("group", pairs);
      // assert that toString() renders {\"a\":1,\"b\":2} — null entry is omitted
      assertThat(logPair.toString()).isEqualTo("\"group\":{\"a\":1,\"b\":2}");
   }



   /*******************************************************************************
    ** toString() with an UnsafeSupplier value should call the supplier lazily and
    ** render the supplied value.
    *******************************************************************************/
   @Test
   void testToString_unsafeSupplierValue_supplierCalledAndValueRendered()
   {
      UnsafeSupplier<Object, Exception> supplier = () -> "lazyValue";
      LogPair logPair = new LogPair("lazy", supplier);
      // assert that toString() resolves to the supplied string, properly quoted
      assertThat(logPair.toString()).isEqualTo("\"lazy\":\"lazyValue\"");
   }



   /*******************************************************************************
    ** toString() with an UnsafeSupplier that throws should produce the sentinel
    ** string "LogValueError" (unquoted) as the value.
    *******************************************************************************/
   @Test
   void testToString_unsafeSupplierThatThrows_producesLogValueError()
   {
      UnsafeSupplier<Object, Exception> throwingSupplier = () ->
      {
         throw new RuntimeException("boom");
      };
      LogPair logPair = new LogPair("bad", throwingSupplier);
      // assert that toString() contains LogValueError as the value portion
      assertThat(logPair.toString()).isEqualTo("\"bad\":LogValueError");
   }



   /*******************************************************************************
    ** Getter/setter/fluent-setter round-trip for key.
    *******************************************************************************/
   @Test
   void testGetSetWithKey_roundTrip()
   {
      LogPair logPair = new LogPair("original", "v");
      logPair.setKey("updated");
      // assert that getKey() returns the new value
      assertThat(logPair.getKey()).isEqualTo("updated");

      LogPair fluent = logPair.withKey("fluent");
      // assert that withKey() returns the same instance and updates the key
      assertThat(fluent).isSameAs(logPair);
      assertThat(logPair.getKey()).isEqualTo("fluent");
   }



   /*******************************************************************************
    ** Getter/setter/fluent-setter round-trip for value.
    *******************************************************************************/
   @Test
   void testGetSetWithValue_roundTrip()
   {
      LogPair logPair = new LogPair("k", "original");
      logPair.setValue("updated");
      // assert that getValue() returns the new value
      assertThat(logPair.getValue()).isEqualTo("updated");

      LogPair fluent = logPair.withValue("fluent");
      // assert that withValue() returns the same instance and updates the value
      assertThat(fluent).isSameAs(logPair);
      assertThat(logPair.getValue()).isEqualTo("fluent");
   }

}
