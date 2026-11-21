/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.tables.helpers;


import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.BadInputStatusMessage;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;


/*******************************************************************************
 ** Gives the values of a record that a person sent the types of the table's
 ** fields, before anything looks at them.
 **
 ** A record built from a request carries what the request carried: a primary
 ** key taken from a path is text, every value of a form is text, and a JSON
 ** number is whatever the parser made of it. Code that builds a record in
 ** Java puts an Integer in an INTEGER field. Everything that then looks at
 ** the record - core's validations, its matching of a record to the stored
 ** one, and above all an application's table customizers - used to see one or
 ** the other depending on how the write arrived, and a customizer that paired
 ** a record with its stored row by comparing the two keys found the row for a
 ** write made in Java and missed it for the same write made over HTTP.
 **
 ** So the insert and update actions call this first, for every write whose
 ** input source is {@link QInputSource#USER} (every route that takes a write
 ** from a person sets it): the primary key first, then every other value that
 ** is text, a number or a boolean, and the same for the associated records
 ** the record carries. After it, such a record is as a Java caller would have
 ** built it, however it arrived.
 **
 ** A value that cannot be given the type of its field (text in a number
 ** field) is not passed on: it is taken out of the record, and the record
 ** gets a {@link BadInputStatusMessage} that names the field and does not
 ** repeat the value. A record with an error is not stored.
 **
 ** What is left as it is: a value of a field the table does not have, a BLOB,
 ** a value that is already of its field's type, and a value that is none of
 ** text, number or boolean (a list, a map, bytes).
 *******************************************************************************/
public final class UserSuppliedValueTypes
{

   /*******************************************************************************
    ** Utility class - no instances.
    *******************************************************************************/
   private UserSuppliedValueTypes()
   {
   }



   /*******************************************************************************
    ** Give the values of these records the types of this table's fields, when
    ** the input is a person's.
    **
    ** @param input the insert or update the records belong to
    ** @param table the table as this action uses it
    ** @param records the records being written (changed in place)
    *******************************************************************************/
   public static void apply(AbstractTableActionInput input, QTableMetaData table, List<QRecord> records)
   {
      if(input == null || input.getInputSource() != QInputSource.USER || table == null)
      {
         return;
      }

      Set<QRecord> seen = Collections.newSetFromMap(new IdentityHashMap<>());
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         apply(table, record, seen);
      }
   }



   /*******************************************************************************
    ** Give the versions a person's update expects (primary key to the version
    ** read) the types of the key and of the version field, as the records'
    ** own keys were. A key that is no key of the table names no record, and is
    ** left out: the record that carried it was refused with it. A version that
    ** is no version of the table refuses the record it was sent for.
    **
    ** @param input the update
    ** @param table the table as this action uses it
    *******************************************************************************/
   public static void applyToExpectedVersions(UpdateInput input, QTableMetaData table)
   {
      Map<Serializable, Serializable> expected = input == null ? null : input.getExpectedVersions();
      if(expected == null || expected.isEmpty() || input.getInputSource() != QInputSource.USER || table == null || table.getFields() == null)
      {
         return;
      }
      QFieldMetaData key     = table.getPrimaryKeyField() == null ? null : table.getFields().get(table.getPrimaryKeyField());
      QFieldMetaData version = StringUtils.hasContent(table.getRecordVersionField()) ? table.getFields().get(table.getRecordVersionField()) : null;
      if(key == null || version == null)
      {
         return;
      }

      Map<Serializable, Serializable> typed = new LinkedHashMap<>();
      for(Map.Entry<Serializable, Serializable> entry : expected.entrySet())
      {
         Serializable typedKey;
         try
         {
            typedKey = typedIfScalar(table, key, entry.getKey());
         }
         catch(RuntimeException e)
         {
            continue;
         }

         Serializable typedVersion;
         try
         {
            typedVersion = typedIfScalar(table, version, entry.getValue());
         }
         catch(RuntimeException e)
         {
            for(QRecord record : CollectionUtils.nonNullList(input.getRecords()))
            {
               if(record != null && Objects.equals(typedKey, record.getValue(key.getName())))
               {
                  record.addError(new BadInputStatusMessage("The version this change was made from is not valid."));
               }
            }
            continue;
         }

         if(typed.containsKey(typedKey) && !Objects.equals(typed.get(typedKey), typedVersion))
         {
            ///////////////////////////////////////////////////////////////////////////////
            // two versions for one record: left as sent, for the version check to refuse //
            ///////////////////////////////////////////////////////////////////////////////
            return;
         }
         typed.put(typedKey, typedVersion);
      }
      input.setExpectedVersions(typed);
   }



   /*******************************************************************************
    ** One record, and the associated records it carries.
    *******************************************************************************/
   private static void apply(QTableMetaData table, QRecord record, Set<QRecord> seen)
   {
      if(record == null || record.getValues() == null || !seen.add(record))
      {
         return;
      }

      /////////////////////////////////////////////////////////////////////////
      // the primary key first: it is what a record is matched to its stored //
      // row by, and on an update route it is always text (from the path)    //
      /////////////////////////////////////////////////////////////////////////
      String primaryKey = table.getPrimaryKeyField();
      if(primaryKey != null && record.getValues().containsKey(primaryKey))
      {
         apply(table, record, primaryKey);
      }
      for(String fieldName : new ArrayList<>(record.getValues().keySet()))
      {
         if(!fieldName.equals(primaryKey))
         {
            apply(table, record, fieldName);
         }
      }

      for(Map.Entry<String, List<QRecord>> entry : CollectionUtils.nonNullMap(record.getAssociatedRecords()).entrySet())
      {
         QTableMetaData associatedTable = associatedTable(table, entry.getKey());
         if(associatedTable != null)
         {
            for(QRecord associated : CollectionUtils.nonNullList(entry.getValue()))
            {
               apply(associatedTable, associated, seen);
            }
         }
      }
   }



   /*******************************************************************************
    ** One value.
    *******************************************************************************/
   private static void apply(QTableMetaData table, QRecord record, String fieldName)
   {
      QFieldMetaData field = table.getFields() == null ? null : table.getFields().get(fieldName);
      Serializable   value = record.getValue(fieldName);
      if(field == null)
      {
         return;
      }

      try
      {
         Serializable typed = typedIfScalar(table, field, value);
         if(typed != value)
         {
            record.setValue(fieldName, typed);
         }
      }
      catch(RuntimeException e)
      {
         //////////////////////////////////////////////////////////////////////////
         // the value is not repeated: it may be one the application keeps safe //
         //////////////////////////////////////////////////////////////////////////
         record.removeValue(fieldName);
         record.addError(new BadInputStatusMessage(refusal(field)));
      }
   }



   /*******************************************************************************
    ** The value as the type of its field, when it is text, a number or a
    ** boolean and the field is not a BLOB; otherwise the value as it is. A JSON
    ** number with a fraction is a double by the time it gets here; it becomes
    ** the decimal a person wrote (19.99), not the binary fraction nearest to it.
    *******************************************************************************/
   private static Serializable typedIfScalar(QTableMetaData table, QFieldMetaData field, Serializable value)
   {
      if(field.getType() == null || field.getType() == QFieldType.BLOB || !(value instanceof String || value instanceof Number || value instanceof Boolean))
      {
         return (value);
      }
      if(field.getType() == QFieldType.DECIMAL && (value instanceof Double || value instanceof Float))
      {
         return (new BigDecimal(String.valueOf(value)));
      }
      return (ValueUtils.getValueAsFieldType(table, field, value));
   }



   /*******************************************************************************
    ** What a person is told about a value that is not of its field's type.
    *******************************************************************************/
   private static String refusal(QFieldMetaData field)
   {
      String label = StringUtils.hasContent(field.getLabel()) ? field.getLabel() : field.getName();
      return (label + switch(field.getType())
      {
         case INTEGER, LONG -> " must be a whole number.";
         case DECIMAL -> " must be a number.";
         case DATE -> " must be a date.";
         case TIME -> " must be a time.";
         case DATE_TIME -> " must be a date and time.";
         default -> " has a value that is not valid.";
      });
   }



   /*******************************************************************************
    ** The table of an association of this table, by the association's name.
    *******************************************************************************/
   private static QTableMetaData associatedTable(QTableMetaData table, String associationName)
   {
      for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
      {
         if(associationName != null && associationName.equals(association.getName()) && QContext.getQInstance() != null)
         {
            return (QContext.getQInstance().getTable(association.getAssociatedTableName()));
         }
      }
      return (null);
   }
}
