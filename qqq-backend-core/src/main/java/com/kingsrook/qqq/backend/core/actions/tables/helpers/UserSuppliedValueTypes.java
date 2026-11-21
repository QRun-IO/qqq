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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QValueException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.BadInputStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.QErrorMessage;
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
 ** input source is {@link QInputSource#USER}: the primary key first, then
 ** every other value that is text, a number or a boolean, and the same for the
 ** associated records the record carries. After it, such a record is as a
 ** Java caller would have built it, however it arrived.
 **
 ** The rules, by type of field:
 **
 ** - blank text is no value (null) for every type that is not text;
 ** - a whole number, a decimal, a date, a time and a date-time are read as
 **   {@link ValueUtils} reads them; a JSON number with a fraction becomes the
 **   decimal that was written, and a date-time keeps microseconds, which is
 **   what a database keeps;
 ** - a boolean is true for {@code true}, {@code yes}, {@code y} and 1, false
 **   for {@code false}, {@code no}, {@code n} and 0, in text of any case or as
 **   a number; nothing else is a boolean.
 **
 ** A value that cannot be given the type of its field (text in a number
 ** field) refuses its record: the record gets a {@link BadInputStatusMessage}
 ** that names the field and does not repeat the value, and {@link #apply}
 ** returns it. The actions hold a refused record out of everything that
 ** follows - validations, customizers, the backend - and put it back among the
 ** records they return, so the refusal does not depend on a customizer
 ** keeping the record's errors or on the backend checking types. The value is
 ** left in the record as it came.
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
    ** @return the records that were refused (the same objects, in their order);
    ** empty for a write that is not a person's
    *******************************************************************************/
   public static List<QRecord> apply(AbstractTableActionInput input, QTableMetaData table, List<QRecord> records)
   {
      List<QRecord> refused = new ArrayList<>();
      if(input == null || input.getInputSource() != QInputSource.USER || table == null)
      {
         return (refused);
      }

      Set<QRecord> seen = Collections.newSetFromMap(new IdentityHashMap<>());
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         if(!apply(table, record, seen))
         {
            refused.add(record);
         }
      }
      return (refused);
   }



   /*******************************************************************************
    ** Give the versions a person's update expects (primary key to the version
    ** read) the types of the key and of the version field, as the records'
    ** own keys were.
    **
    ** A version check a person asked for never goes away silently. A version
    ** that is no version of the table refuses the record it was sent for. A key
    ** that is no key of the table, and a version that is no version sent for a
    ** record this update does not hold, refuse the whole update - unless the
    ** record that carried the key was itself refused for it.
    **
    ** A version is compared exactly as it was sent: it is not cut to
    ** microseconds as a value being stored is.
    **
    ** @param input the update
    ** @param table the table as this action uses it
    ** @param refused the records {@link #apply} refused; records refused here
    ** are added to it
    ** @throws QBadRequestException for an expected version that belongs to no
    ** record of the update
    *******************************************************************************/
   public static void applyToExpectedVersions(UpdateInput input, QTableMetaData table, List<QRecord> refused) throws QBadRequestException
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
            if(refused.stream().noneMatch(record -> Objects.equals(String.valueOf(record.getValue(key.getName())), String.valueOf(entry.getKey()))))
            {
               throw (new QBadRequestException("A version was expected for a record whose key is not a key of " + label(table) + "."));
            }
            continue;
         }

         Serializable typedVersion;
         try
         {
            typedVersion = typedIfScalar(table, version, entry.getValue());
         }
         catch(RuntimeException e)
         {
            if(!refuseRecordsOfKey(input, key, typedKey, refused))
            {
               throw (new QBadRequestException("A version that is not valid was expected for a record this update does not hold."));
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
    ** Refuse the records of an update that have this key, for the version that
    ** was expected of them.
    **
    ** @return whether the update holds such a record
    *******************************************************************************/
   private static boolean refuseRecordsOfKey(UpdateInput input, QFieldMetaData key, Serializable typedKey, List<QRecord> refused)
   {
      boolean found = false;
      for(QRecord record : CollectionUtils.nonNullList(input.getRecords()))
      {
         if(record != null && Objects.equals(typedKey, record.getValue(key.getName())))
         {
            found = true;
            addErrorOnce(record, "The version this change was made from is not valid.");
            if(refused.stream().noneMatch(other -> other == record))
            {
               refused.add(record);
            }
         }
      }
      return (found);
   }



   /*******************************************************************************
    ** The records that were not refused, in their order.
    **
    ** @param records the records that came in
    ** @param refused the refused ones among them
    *******************************************************************************/
   public static List<QRecord> without(List<QRecord> records, List<QRecord> refused)
   {
      Set<QRecord> out = Collections.newSetFromMap(new IdentityHashMap<>());
      out.addAll(refused);
      List<QRecord> accepted = new ArrayList<>();
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         if(!out.contains(record))
         {
            accepted.add(record);
         }
      }
      return (accepted);
   }



   /*******************************************************************************
    ** Put the refused records back among the records an action is returning:
    ** each at the place it had among the records that came in, when the action
    ** returned one record for each record it was given; after them otherwise
    ** (a customizer may return any list).
    **
    ** @param records the records that came in, refused ones included
    ** @param refused the refused ones
    ** @param written what the action is returning for the others
    *******************************************************************************/
   public static List<QRecord> withRefused(List<QRecord> records, List<QRecord> refused, List<QRecord> written)
   {
      List<QRecord> rest   = new ArrayList<>(CollectionUtils.nonNullList(written));
      List<QRecord> result = new ArrayList<>();
      if(rest.size() != CollectionUtils.nonNullList(records).size() - refused.size())
      {
         result.addAll(rest);
         result.addAll(refused);
         return (result);
      }

      Set<QRecord> out = Collections.newSetFromMap(new IdentityHashMap<>());
      out.addAll(refused);
      int next = 0;
      for(QRecord record : records)
      {
         if(out.contains(record))
         {
            result.add(record);
         }
         else
         {
            result.add(rest.get(next));
            next++;
         }
      }
      return (result);
   }



   /*******************************************************************************
    ** One record, and the associated records it carries.
    **
    ** @return false when the record, or a record it carries, was refused
    *******************************************************************************/
   private static boolean apply(QTableMetaData table, QRecord record, Set<QRecord> seen)
   {
      if(record == null || record.getValues() == null || !seen.add(record))
      {
         return (true);
      }

      /////////////////////////////////////////////////////////////////////////
      // the primary key first: it is what a record is matched to its stored //
      // row by, and on an update route it is always text (from the path)    //
      /////////////////////////////////////////////////////////////////////////
      boolean accepted   = true;
      String  primaryKey = table.getPrimaryKeyField();
      if(primaryKey != null && record.getValues().containsKey(primaryKey))
      {
         accepted = apply(table, record, primaryKey);
      }
      for(String fieldName : new ArrayList<>(record.getValues().keySet()))
      {
         if(!fieldName.equals(primaryKey) && !apply(table, record, fieldName))
         {
            accepted = false;
         }
      }

      for(Map.Entry<String, List<QRecord>> entry : CollectionUtils.nonNullMap(record.getAssociatedRecords()).entrySet())
      {
         QTableMetaData associatedTable = associatedTable(table, entry.getKey());
         if(associatedTable != null)
         {
            for(QRecord associated : CollectionUtils.nonNullList(entry.getValue()))
            {
               if(!apply(associatedTable, associated, seen))
               {
                  ////////////////////////////////////////////////////////////////
                  // a record is not written without a record it was sent with //
                  ////////////////////////////////////////////////////////////////
                  accepted = false;
                  addErrorOnce(record, "A record of " + entry.getKey() + " that was sent with it was refused.");
               }
            }
         }
      }
      return (accepted);
   }



   /*******************************************************************************
    ** One value.
    **
    ** @return false when the value cannot be given the type of its field
    *******************************************************************************/
   private static boolean apply(QTableMetaData table, QRecord record, String fieldName)
   {
      QFieldMetaData field = table.getFields() == null ? null : table.getFields().get(fieldName);
      Serializable   value = record.getValue(fieldName);
      if(field == null)
      {
         return (true);
      }

      try
      {
         Serializable typed = typedIfScalar(table, field, value);
         if(typed != value)
         {
            ///////////////////////////////////////////////////////////////////////////
            // a date-time being stored keeps microseconds: what a database keeps, //
            // so what this write returns is what a read returns after it          //
            ///////////////////////////////////////////////////////////////////////////
            record.setValue(fieldName, typed instanceof Instant instant ? instant.truncatedTo(ChronoUnit.MICROS) : typed);
         }
         return (true);
      }
      catch(RuntimeException e)
      {
         ////////////////////////////////////////////////////////////////////////////////
         // the message does not repeat the value: it may be one the application      //
         // keeps safe. the value stays in the record as it came: the record is held //
         // out of the write, and if it ever were not, a backend would fail on it as //
         // it did before rather than store the record without the value.            //
         ////////////////////////////////////////////////////////////////////////////////
         addErrorOnce(record, refusal(field));
         return (false);
      }
   }



   /*******************************************************************************
    ** The value as the type of its field, when it is text, a number or a
    ** boolean and the field is not a BLOB; otherwise the value as it is.
    *******************************************************************************/
   private static Serializable typedIfScalar(QTableMetaData table, QFieldMetaData field, Serializable value)
   {
      QFieldType type = field.getType();
      if(type == null || type == QFieldType.BLOB || !(value instanceof String || value instanceof Number || value instanceof Boolean))
      {
         return (value);
      }
      if(type == QFieldType.STRING || type == QFieldType.TEXT || type == QFieldType.HTML || type == QFieldType.PASSWORD)
      {
         return (ValueUtils.getValueAsFieldType(table, field, value));
      }

      //////////////////////////////////////////////////////////////////////////////////
      // blank text is no value for a type that is not text, whatever the type would //
      // make of it (ValueUtils reads blank text as the boolean false)               //
      //////////////////////////////////////////////////////////////////////////////////
      if(value instanceof String text && !StringUtils.hasContent(text))
      {
         return (null);
      }
      if(type == QFieldType.BOOLEAN)
      {
         return (ValueUtils.withFieldConversionContext(table, field, () -> typedBoolean(value)));
      }

      /////////////////////////////////////////////////////////////////////////////////////
      // a json number with a fraction is a double by the time it gets here; it becomes //
      // the decimal a person wrote (19.99), not the binary fraction nearest to it      //
      /////////////////////////////////////////////////////////////////////////////////////
      if(type == QFieldType.DECIMAL && (value instanceof Double || value instanceof Float))
      {
         return (new BigDecimal(String.valueOf(value)));
      }
      return (ValueUtils.getValueAsFieldType(table, field, value));
   }



   /*******************************************************************************
    ** A boolean, from the forms QQQ's own clients and loaders write one in:
    ** true and false (what a form and JSON send), yes and no (what a record
    ** screen shows, and ValueUtils reads), y and n (what the bulk load reads as
    ** a boolean column), and 1 and 0, as text or as a number. ValueUtils reads
    ** every other text as false; here it is refused, so that "maybe", or the
    ** number 1 meant as true, is never stored as false.
    *******************************************************************************/
   private static Boolean typedBoolean(Serializable value)
   {
      if(value instanceof Boolean bool)
      {
         return (bool);
      }
      if(value instanceof Number number)
      {
         BigDecimal decimal = new BigDecimal(String.valueOf(number));
         if(decimal.compareTo(BigDecimal.ZERO) == 0 || decimal.compareTo(BigDecimal.ONE) == 0)
         {
            return (decimal.compareTo(BigDecimal.ONE) == 0);
         }
         throw (new QValueException("A number that is not 0 or 1 is not a boolean."));
      }
      return (switch(String.valueOf(value).trim().toLowerCase(Locale.ROOT))
      {
         case "true", "yes", "y", "1" -> Boolean.TRUE;
         case "false", "no", "n", "0" -> Boolean.FALSE;
         default -> throw (new QValueException("Text that is not true or false is not a boolean."));
      });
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
         case BOOLEAN -> " must be true or false.";
         case DATE -> " must be a date.";
         case TIME -> " must be a time.";
         case DATE_TIME -> " must be a date and time.";
         default -> " has a value that is not valid.";
      });
   }



   /*******************************************************************************
    ** Add an error to a record unless it already has that one (a record may be
    ** looked at twice: when its action executes and when it validates).
    *******************************************************************************/
   private static void addErrorOnce(QRecord record, String message)
   {
      for(QErrorMessage error : CollectionUtils.nonNullList(record.getErrors()))
      {
         if(error instanceof BadInputStatusMessage && message.equals(error.getMessage()))
         {
            return;
         }
      }
      record.addError(new BadInputStatusMessage(message));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String label(QTableMetaData table)
   {
      return (StringUtils.hasContent(table.getLabel()) ? table.getLabel() : table.getName());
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
