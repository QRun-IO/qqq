/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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


import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import org.bson.BsonBinary;
import org.bson.BsonDateTime;
import org.bson.BsonDecimal128;
import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;


/*******************************************************************************
 ** Converts values decoded by the MongoDB driver into the plain Java values that
 ** QQQ expects, without depending on the JVM's default time-zone.
 **
 ** Two steps are involved:
 ** - {@link #normalize(Object)} unwraps BSON-specific classes (Decimal128,
 **   Binary, ObjectId, java.util.Date, ...) - recursively through documents and
 **   lists - so that they are never exposed to callers.
 ** - {@link #toFieldType(QFieldType, Object)} / {@link #normalizeForField(QFieldType, Object)}
 **   additionally apply a declared QQQ field type.  Civil values (DATE and TIME)
 **   are stored by the MongoDB driver's java.time codecs as UTC instants (a
 **   LocalDate as midnight UTC, a LocalTime on 1970-01-01 UTC), so they are
 **   read back by interpreting the instant in UTC - never in the host's zone.
 *******************************************************************************/
public final class MongoDBValueConverter
{

   /*******************************************************************************
    ** utility class - no instances
    *******************************************************************************/
   private MongoDBValueConverter()
   {
   }



   /*******************************************************************************
    ** Unwrap BSON driver types (recursively through documents, maps and lists)
    ** into plain Java values.
    *******************************************************************************/
   public static Object normalize(Object value)
   {
      if(value == null)
      {
         return (null);
      }
      else if(value instanceof ObjectId objectId)
      {
         return (objectId.toString());
      }
      else if(value instanceof Decimal128 decimal128)
      {
         return (decimal128ToJava(decimal128));
      }
      else if(value instanceof BsonDecimal128 bsonDecimal128)
      {
         return (decimal128ToJava(bsonDecimal128.getValue()));
      }
      else if(value instanceof Binary binary)
      {
         return (binary.getData());
      }
      else if(value instanceof BsonBinary bsonBinary)
      {
         return (bsonBinary.getData());
      }
      else if(value instanceof java.util.Date date)
      {
         return (date.toInstant());
      }
      else if(value instanceof BsonDateTime bsonDateTime)
      {
         return (Instant.ofEpochMilli(bsonDateTime.getValue()));
      }
      else if(value instanceof Document document)
      {
         return (normalizeMap(document));
      }
      else if(value instanceof Map<?, ?> map)
      {
         return (normalizeMap(map));
      }
      else if(value instanceof List<?> list)
      {
         ArrayList<Serializable> rs = new ArrayList<>(list.size());
         for(Object element : list)
         {
            rs.add(toSerializable(normalize(element)));
         }
         return (rs);
      }
      return (value);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static LinkedHashMap<String, Serializable> normalizeMap(Map<?, ?> map)
   {
      LinkedHashMap<String, Serializable> rs = new LinkedHashMap<>();
      for(Map.Entry<?, ?> entry : map.entrySet())
      {
         rs.put(String.valueOf(entry.getKey()), toSerializable(normalize(entry.getValue())));
      }
      return (rs);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Serializable toSerializable(Object value)
   {
      if(value == null || value instanceof Serializable)
      {
         return ((Serializable) value);
      }
      return (String.valueOf(value));
   }



   /*******************************************************************************
    ** A finite Decimal128 becomes a BigDecimal; negative zero (which has no
    ** BigDecimal form) becomes zero, and NaN/Infinity (which have none either)
    ** keep their canonical string form.
    *******************************************************************************/
   private static Serializable decimal128ToJava(Decimal128 decimal128)
   {
      if(decimal128.isNaN() || decimal128.isInfinite())
      {
         return (decimal128.toString());
      }

      try
      {
         return (decimal128.bigDecimalValue());
      }
      catch(ArithmeticException e)
      {
         return (BigDecimal.ZERO);
      }
   }



   /*******************************************************************************
    ** Normalize a value read for a field that declares the given type, but do not
    ** otherwise coerce it - only DATE and TIME (which MongoDB can only hold as
    ** instants) are converted, to host-independent civil values.
    *******************************************************************************/
   public static Object normalizeForField(QFieldType type, Object value)
   {
      Object normalized = normalize(value);
      if(type != null && normalized instanceof Instant instant)
      {
         if(type == QFieldType.DATE)
         {
            return (LocalDate.ofInstant(instant, ZoneOffset.UTC));
         }
         else if(type == QFieldType.TIME)
         {
            return (LocalTime.ofInstant(instant, ZoneOffset.UTC));
         }
      }
      return (normalized);
   }



   /*******************************************************************************
    ** Normalize a value and then coerce it to the given type (as aggregate results
    ** require), using UTC for civil values.
    *******************************************************************************/
   public static Serializable toFieldType(QFieldType type, Object value)
   {
      return (ValueUtils.getValueAsFieldType(type, normalizeForField(type, value)));
   }

}
