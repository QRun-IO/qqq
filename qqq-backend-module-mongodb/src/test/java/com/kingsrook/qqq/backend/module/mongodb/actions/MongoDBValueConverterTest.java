/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */


package com.kingsrook.qqq.backend.module.mongodb.actions;


import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.bson.BsonBinary;
import org.bson.BsonDecimal128;
import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit test for MongoDBValueConverter - needs no MongoDB server.
 *******************************************************************************/
class MongoDBValueConverterTest
{
   private TimeZone originalDefault;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach()
   {
      originalDefault = TimeZone.getDefault();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      TimeZone.setDefault(originalDefault);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testBsonWrappersAreUnwrapped()
   {
      assertNull(MongoDBValueConverter.normalize(null));
      assertEquals(new BigDecimal("12.50"), MongoDBValueConverter.normalize(Decimal128.parse("12.50")));
      assertEquals(new BigDecimal("12.50"), MongoDBValueConverter.normalize(new BsonDecimal128(Decimal128.parse("12.50"))));
      assertArrayEquals(new byte[] { 1, 2, 3 }, (byte[]) MongoDBValueConverter.normalize(new Binary(new byte[] { 1, 2, 3 })));
      assertArrayEquals(new byte[] { 4, 5 }, (byte[]) MongoDBValueConverter.normalize(new BsonBinary(new byte[] { 4, 5 })));
      assertEquals(Instant.ofEpochMilli(86_400_000L), MongoDBValueConverter.normalize(new java.util.Date(86_400_000L)));

      ObjectId objectId = new ObjectId();
      assertEquals(objectId.toString(), MongoDBValueConverter.normalize(objectId));
   }



   /*******************************************************************************
    ** Decimal128 values that have no BigDecimal form must not throw.
    *******************************************************************************/
   @Test
   void testNonFiniteDecimal128()
   {
      assertEquals("NaN", MongoDBValueConverter.normalize(Decimal128.NaN));
      assertEquals("Infinity", MongoDBValueConverter.normalize(Decimal128.POSITIVE_INFINITY));
      assertEquals("-Infinity", MongoDBValueConverter.normalize(Decimal128.NEGATIVE_INFINITY));
      assertEquals(BigDecimal.ZERO, MongoDBValueConverter.normalize(Decimal128.NEGATIVE_ZERO));
   }



   /*******************************************************************************
    ** Nested documents and lists must not leak BSON wrappers either.
    *******************************************************************************/
   @Test
   void testNestedValuesAreNormalized()
   {
      Document nested = new Document("amount", Decimal128.parse("1.25"))
         .append("blob", new Binary(new byte[] { 9 }))
         .append("list", new ArrayList<>(List.of(Decimal128.parse("2.5"), new Document("when", new java.util.Date(0L)))));

      Object normalized = MongoDBValueConverter.normalize(nested);
      Map<?, ?> map = assertInstanceOf(Map.class, normalized);
      assertEquals(new BigDecimal("1.25"), map.get("amount"));
      assertArrayEquals(new byte[] { 9 }, (byte[]) map.get("blob"));

      List<?> list = assertInstanceOf(List.class, map.get("list"));
      assertEquals(new BigDecimal("2.5"), list.get(0));
      assertEquals(Map.of("when", Instant.EPOCH), list.get(1));
   }



   /*******************************************************************************
    ** DATE and TIME values are stored by the driver as UTC instants, so they must
    ** be read back in UTC - whatever the host's default zone is.
    *******************************************************************************/
   @Test
   void testCivilValuesAreHostZoneIndependent()
   {
      Instant midnightUtc      = Instant.parse("2024-03-15T00:00:00Z");
      Instant tenThirtyOnEpoch = Instant.parse("1970-01-01T10:30:15Z");

      for(String zone : List.of("UTC", "America/Los_Angeles", "Pacific/Kiritimati", "Asia/Kolkata"))
      {
         TimeZone.setDefault(TimeZone.getTimeZone(zone));

         assertEquals(LocalDate.of(2024, 3, 15), MongoDBValueConverter.toFieldType(QFieldType.DATE, java.util.Date.from(midnightUtc)), zone);
         assertEquals(LocalDate.of(2024, 3, 15), MongoDBValueConverter.normalizeForField(QFieldType.DATE, java.util.Date.from(midnightUtc)), zone);
         assertEquals(LocalTime.of(10, 30, 15), MongoDBValueConverter.toFieldType(QFieldType.TIME, java.util.Date.from(tenThirtyOnEpoch)), zone);
         assertEquals(midnightUtc, MongoDBValueConverter.toFieldType(QFieldType.DATE_TIME, java.util.Date.from(midnightUtc)), zone);
      }
   }



   /*******************************************************************************
    ** Values are only coerced to civil types when a field declares one.
    *******************************************************************************/
   @Test
   void testUndeclaredOrNonCivilFieldsStayInstants()
   {
      Instant instant = Instant.parse("2024-03-15T00:00:00Z");
      assertEquals(instant, MongoDBValueConverter.normalizeForField(null, java.util.Date.from(instant)));
      assertEquals(instant, MongoDBValueConverter.normalizeForField(QFieldType.DATE_TIME, java.util.Date.from(instant)));
      assertEquals("abc", MongoDBValueConverter.normalizeForField(QFieldType.DATE, "abc"));
   }

}
