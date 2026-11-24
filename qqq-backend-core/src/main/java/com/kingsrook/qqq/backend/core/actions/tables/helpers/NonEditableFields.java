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
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessTier;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.BadInputStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.FieldBadInputStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.NotFoundStatusMessage;
import com.kingsrook.qqq.backend.core.model.statusmessages.QErrorMessage;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;


/*******************************************************************************
 ** A field a table says is not editable is not set by a person.
 **
 ** A person's write (an input whose source says it is a person's, as
 ** QInputSource.USER is) is held to that here, for the write actions, so that
 ** it holds wherever such a write is made:
 **
 ** - an update that carries, for a field that is not editable, a value that
 **   differs from the stored one is refused: the record gets a bad-input error
 **   that names the field and does not repeat the value, and is not written.
 **   A value equal to the stored one is not an attempt to change it (a client
 **   may send a whole record back): it is taken out of the record and the rest
 **   of the update goes on.  Values are compared as the type of the field, a
 **   date-time to the precision that is stored, text whatever its line endings.
 **   The stored record is read as the update itself reads it.  A value that
 **   cannot be compared is refused, whatever it is: when the person may not
 **   read the table or the field (so that what is answered says nothing of a
 **   value they are not shown).  A record that was read for and not found is
 **   not written either: it is answered as the update answers a record it does
 **   not find, whatever was sent for it.
 ** - an insert that carries a value for such a field is refused the same way,
 **   unless the value is the field's own default.
 **
 ** Not held to it: the primary key (it names the record); a field whose value
 ** the server sets on this write whatever was sent (the modify date, and on an
 ** insert the create date); and the fields the code making the write says it
 ** decided itself (InsertInput and UpdateInput: serverDecidedFields).  A write
 ** by the system is not looked at.
 **
 ** Records sent with their parent are looked at with it: a parent is not
 ** written without a record that was refused.
 *******************************************************************************/
public final class NonEditableFields
{
   private static final List<ChronoUnit> PRECISIONS = List.of(ChronoUnit.MICROS, ChronoUnit.MILLIS, ChronoUnit.SECONDS);



   /*******************************************************************************
    ** private constructor - static utility class.
    *******************************************************************************/
   private NonEditableFields()
   {
   }



   /*******************************************************************************
    ** The names of the fields of a table that are not editable: what code that
    ** hands on records the server has already filled in declares as decided by
    ** the server.
    *******************************************************************************/
   public static Set<String> namesOf(QTableMetaData table)
   {
      Set<String> names = new LinkedHashSet<>();
      if(table != null && table.getFields() != null)
      {
         for(QFieldMetaData field : table.getFields().values())
         {
            if(!field.getIsEditable())
            {
               names.add(field.getName());
            }
         }
      }
      return (names);
   }



   /*******************************************************************************
    ** Refuse the records of a person's insert that carry a value for a field
    ** that is not editable.
    **
    ** @param input the insert
    ** @param table the table as the action uses it
    ** @param records the records being inserted, with their values typed
    ** @param refused the records already refused; records refused here are added
    *******************************************************************************/
   public static void refuseOnInsert(InsertInput input, QTableMetaData table, List<QRecord> records, List<QRecord> refused) throws QException
   {
      if(table == null || !TableWriteCapabilities.isAPersonsWrite(input))
      {
         return;
      }

      Set<QRecord> out = identitySet(refused);
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         if(record != null && !out.contains(record) && !insertIsAccepted(table, record, nonNull(input.getServerDecidedFields())))
         {
            refused.add(record);
         }
      }
   }



   /*******************************************************************************
    ** Refuse the records of a person's update that carry, for a field that is
    ** not editable, a value that differs from the stored one; take the values
    ** that equal the stored one out of the others.
    **
    ** @param input the update
    ** @param table the table as the action uses it
    ** @param records the records being updated, with their values typed
    ** @param stored the stored records, when the caller has them; they are read
    ** here otherwise, and only when a record carries such a value
    ** @param refused the records already refused; records refused here are added
    *******************************************************************************/
   public static void refuseOnUpdate(UpdateInput input, QTableMetaData table, List<QRecord> records, Optional<List<QRecord>> stored, List<QRecord> refused) throws QException
   {
      if(table == null || !TableWriteCapabilities.isAPersonsWrite(input))
      {
         return;
      }

      Set<QRecord>  out        = identitySet(refused);
      List<QRecord> candidates = new ArrayList<>();
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         if(record != null && !out.contains(record))
         {
            candidates.add(record);
         }
      }

      Reader reader = new Reader(input.getInputSource(), input.getTransaction(), input.getOmitModifyDateUpdate());
      refused.addAll(updatesRefused(reader, table, candidates, nonNull(input.getServerDecidedFields()), stored == null ? Optional.empty() : stored));
   }



   /*******************************************************************************
    ** Is this field one that a conditional update, which names fields and has no
    ** records to compare, may not set for a person?
    *******************************************************************************/
   public static boolean isHeldOnUpdate(QTableMetaData table, QFieldMetaData field)
   {
      return (isHeld(table, field, Set.of(), false, false));
   }



   /*******************************************************************************
    ** What a person is told about a field of an update.
    *******************************************************************************/
   public static String cannotBeChanged(QFieldMetaData field)
   {
      return (label(field) + " cannot be changed.");
   }



   /*******************************************************************************
    ** How the stored records are read: as the write is being made.
    **
    ** @param inputSource the source of the write
    ** @param transaction the transaction of the write, if it has one
    ** @param keepsModifyDate whether the update was told not to set the modify date
    *******************************************************************************/
   private record Reader(InputSource inputSource, QBackendTransaction transaction, boolean keepsModifyDate)
   {
   }



   /*******************************************************************************
    ** One record of an insert, and the records sent with it.
    *******************************************************************************/
   private static boolean insertIsAccepted(QTableMetaData table, QRecord record, Set<String> serverDecided) throws QException
   {
      boolean accepted = true;
      if(record.getValues() != null)
      {
         for(String fieldName : new ArrayList<>(record.getValues().keySet()))
         {
            QFieldMetaData field = table.getFields() == null ? null : table.getFields().get(fieldName);
            if(!isHeld(table, field, serverDecided, true, false))
            {
               continue;
            }

            Serializable value = record.getValue(fieldName);
            if(isNoValue(value) || isSame(table, field, value, field.getDefaultValue()))
            {
               continue;
            }

            addErrorOnce(record, new FieldBadInputStatusMessage(field.getName(), label(field) + " cannot be set."));
            accepted = false;
         }
      }

      for(Map.Entry<String, List<QRecord>> entry : CollectionUtils.nonNullMap(record.getAssociatedRecords()).entrySet())
      {
         Association association = association(table, entry.getKey());
         if(association == null)
         {
            continue;
         }

         QTableMetaData associatedTable = QContext.getQInstance().getTable(association.getAssociatedTableName());
         Set<String>    joinFields      = joinFields(table, association);
         for(QRecord associated : CollectionUtils.nonNullList(entry.getValue()))
         {
            if(associated != null && associatedTable != null && !insertIsAccepted(associatedTable, associated, joinFields))
            {
               addErrorOnce(record, "A record of " + entry.getKey() + " that was sent with it was refused.");
               accepted = false;
            }
         }
      }
      return (accepted);
   }



   /*******************************************************************************
    ** The records of an update (of one table) that are refused, with the
    ** records sent with them looked at too.
    *******************************************************************************/
   private static List<QRecord> updatesRefused(Reader reader, QTableMetaData table, List<QRecord> records, Set<String> serverDecided, Optional<List<QRecord>> stored) throws QException
   {
      Set<QRecord> refused    = Collections.newSetFromMap(new IdentityHashMap<>());
      String       primaryKey = table.getPrimaryKeyField();

      ////////////////////////////////////////////////////////////////////////////////
      // the stored rows are read only for records that carry a value to compare   //
      ////////////////////////////////////////////////////////////////////////////////
      Map<QRecord, List<QFieldMetaData>> held = new IdentityHashMap<>();
      for(QRecord record : records)
      {
         List<QFieldMetaData> fields = new ArrayList<>();
         for(String fieldName : record.getValues() == null ? List.<String>of() : new ArrayList<>(record.getValues().keySet()))
         {
            QFieldMetaData field = table.getFields() == null ? null : table.getFields().get(fieldName);
            if(isHeld(table, field, serverDecided, false, reader.keepsModifyDate()))
            {
               fields.add(field);
            }
         }
         if(!fields.isEmpty() && primaryKey != null && record.getValue(primaryKey) != null)
         {
            held.put(record, fields);
         }
      }

      if(!held.isEmpty())
      {
         Optional<Map<Serializable, QRecord>> read = storedByKey(reader, table, held, stored);
         for(Map.Entry<QRecord, List<QFieldMetaData>> entry : held.entrySet())
         {
            QRecord record       = entry.getKey();
            QRecord storedRecord = read.isPresent() ? read.get().get(key(table, record.getValue(primaryKey))) : null;
            if(read.isPresent() && storedRecord == null)
            {
               ///////////////////////////////////////////////////////////////////////////
               // the stored records were read as the update itself reads them, and    //
               // there is none for this record (none for this person, or none at     //
               // all): it is not written, and is answered as the update answers a    //
               // record it does not find - which says nothing of what was sent       //
               ///////////////////////////////////////////////////////////////////////////
               addNotFoundOnce(record, UpdateAction.notFoundToUpdate(table, key(table, record.getValue(primaryKey))));
               refused.add(record);
               continue;
            }

            for(QFieldMetaData field : entry.getValue())
            {
               ///////////////////////////////////////////////////////////////////////////
               // a value is let through only when it is seen to be the stored one: a //
               // person who may not read the table, and a stored value this person   //
               // is not shown, both refuse                                            //
               ///////////////////////////////////////////////////////////////////////////
               if(storedRecord != null && storedRecord.getValues() != null && isShownTo(table, field) && storedRecord.getValues().containsKey(field.getName())
                  && isSame(table, field, record.getValue(field.getName()), storedRecord.getValue(field.getName())))
               {
                  record.removeValue(field.getName());
               }
               else
               {
                  addErrorOnce(record, new FieldBadInputStatusMessage(field.getName(), cannotBeChanged(field)));
                  refused.add(record);
               }
            }
         }
      }

      ///////////////////////////////////////////////////////////////////////////////
      // the records sent with these: one with a key is an update of its own     //
      // table, one without is an insert; a record is not written without a      //
      // record that was sent with it                                             //
      ///////////////////////////////////////////////////////////////////////////////
      for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
      {
         QTableMetaData associatedTable = QContext.getQInstance().getTable(association.getAssociatedTableName());
         if(associatedTable == null)
         {
            continue;
         }

         Set<String>           joinFields = joinFields(table, association);
         Map<QRecord, QRecord> parentOf   = new IdentityHashMap<>();
         List<QRecord>         updates    = new ArrayList<>();
         for(QRecord record : records)
         {
            for(QRecord associated : CollectionUtils.nonNullList(CollectionUtils.nonNullMap(record.getAssociatedRecords()).get(association.getName())))
            {
               if(associated == null)
               {
                  continue;
               }

               parentOf.put(associated, record);
               if(associatedTable.getPrimaryKeyField() != null && associated.getValue(associatedTable.getPrimaryKeyField()) != null)
               {
                  updates.add(associated);
               }
               else if(!insertIsAccepted(associatedTable, associated, joinFields))
               {
                  addErrorOnce(record, "A record of " + association.getName() + " that was sent with it was refused.");
                  refused.add(record);
               }
            }
         }

         if(!updates.isEmpty())
         {
            for(QRecord associated : updatesRefused(reader, associatedTable, updates, joinFields, Optional.empty()))
            {
               QRecord parent = parentOf.get(associated);
               addErrorOnce(parent, "A record of " + association.getName() + " that was sent with it was refused.");
               refused.add(parent);
            }
         }
      }

      List<QRecord> inOrder = new ArrayList<>();
      for(QRecord record : records)
      {
         if(refused.contains(record))
         {
            inOrder.add(record);
         }
      }
      return (inOrder);
   }



   /*******************************************************************************
    ** The stored records of these records, by key: the ones the caller has, or
    ** read as the update itself reads the records it is about to write (as the
    ** person, so they compare only with records they can read, and with the key
    ** of each record kept whatever of it they are shown).  Empty, without a
    ** read, for a person who may not read the table: nothing is compared, and
    ** nothing is said of which records there are.
    *******************************************************************************/
   private static Optional<Map<Serializable, QRecord>> storedByKey(Reader reader, QTableMetaData table, Map<QRecord, List<QFieldMetaData>> held, Optional<List<QRecord>> stored) throws QException
   {
      String      primaryKey = table.getPrimaryKeyField();
      UpdateInput readInput  = new UpdateInput();
      readInput.setTableMetaData(table);
      readInput.setInputSource(reader.inputSource());
      readInput.setTransaction(reader.transaction());
      if(!PermissionsHelper.hasTablePermission(readInput, table.getName(), TablePermissionSubType.READ))
      {
         return (Optional.empty());
      }

      List<QRecord> storedRecords;
      if(stored.isPresent() && !stored.get().isEmpty())
      {
         storedRecords = stored.get();
      }
      else
      {
         Set<Serializable> keys  = new LinkedHashSet<>();
         boolean           heavy = false;
         for(Map.Entry<QRecord, List<QFieldMetaData>> entry : held.entrySet())
         {
            keys.add(key(table, entry.getKey().getValue(primaryKey)));
            heavy = heavy || entry.getValue().stream().anyMatch(QFieldMetaData::getIsHeavy);
         }
         keys.remove(null);
         if(keys.isEmpty())
         {
            return (Optional.empty());
         }

         List<QRecord> toRead = new ArrayList<>();
         for(Serializable key : keys)
         {
            toRead.add(new QRecord().withValue(primaryKey, key));
         }
         readInput.setRecords(toRead);
         storedRecords = UpdateAction.storedRecordsOf(readInput, heavy);
      }

      Map<Serializable, QRecord> byKey = new HashMap<>();
      for(QRecord storedRecord : CollectionUtils.nonNullList(storedRecords))
      {
         if(storedRecord != null && storedRecord.getValues() != null)
         {
            byKey.put(key(table, storedKeyOf(table, storedRecord)), storedRecord);
         }
      }
      byKey.remove(null);
      return (Optional.of(byKey));
   }



   /*******************************************************************************
    ** The key of a stored record: the one the read kept for it (a record read as
    ** the update reads it carries its key whatever of its values the person is
    ** shown), or its value of the key field.
    *******************************************************************************/
   private static Serializable storedKeyOf(QTableMetaData table, QRecord storedRecord)
   {
      try
      {
         return (storedRecord.resolvePrimaryKey(table));
      }
      catch(QException e)
      {
         return (storedRecord.getValue(table.getPrimaryKeyField()));
      }
   }



   /*******************************************************************************
    ** Is a value sent for this field one a person may not set?
    **
    ** @param isInsert on an insert the server sets the create date whatever
    ** was sent, so what was sent for it sets nothing
    ** @param keepsModifyDate an update that was told not to set the modify date
    ** stores the one it is sent
    *******************************************************************************/
   private static boolean isHeld(QTableMetaData table, QFieldMetaData field, Set<String> serverDecided, boolean isInsert, boolean keepsModifyDate)
   {
      if(field == null || field.getIsEditable() || field.getName().equals(table.getPrimaryKeyField()) || serverDecided.contains(field.getName()))
      {
         return (false);
      }

      DynamicDefaultValueBehavior behavior = field.getBehaviorOnlyIfSet(DynamicDefaultValueBehavior.class);
      if(behavior == DynamicDefaultValueBehavior.MODIFY_DATE && !keepsModifyDate)
      {
         return (false);
      }
      return (!(behavior == DynamicDefaultValueBehavior.CREATE_DATE && isInsert));
   }



   /*******************************************************************************
    ** Is the value of this field one the person of this session is shown?  A
    ** hidden field, and one a field security lock keeps from them (in part or
    ** whole), is not: what they send for it is not compared with what is stored.
    *******************************************************************************/
   private static boolean isShownTo(QTableMetaData table, QFieldMetaData field)
   {
      return (!field.getIsHidden() && FieldAccessHelper.getTier(table, field.getName()) == FieldAccessTier.FULL);
   }



   /*******************************************************************************
    ** Are these the same value of this field?  Compared as the type of the
    ** field; a date-time and a time to the precision of the stored one; text
    ** whatever its line endings (a form sends a line break as CR LF, whatever
    ** is stored); no value and blank text are the same.
    *******************************************************************************/
   static boolean isSame(QTableMetaData table, QFieldMetaData field, Serializable sent, Serializable stored)
   {
      Serializable a;
      Serializable b;
      try
      {
         a = isNoValue(sent) ? null : ValueUtils.getValueAsFieldType(table, field, sent);
         b = isNoValue(stored) ? null : ValueUtils.getValueAsFieldType(table, field, stored);
      }
      catch(RuntimeException e)
      {
         return (false);
      }

      if(isNoValue(a) || isNoValue(b))
      {
         return (isNoValue(a) && isNoValue(b));
      }
      if(a instanceof BigDecimal x && b instanceof BigDecimal y)
      {
         return (x.compareTo(y) == 0);
      }
      if(a instanceof Instant x && b instanceof Instant y)
      {
         return (isSameToThePrecisionStored(x, y));
      }
      if(a instanceof LocalTime x && b instanceof LocalTime y)
      {
         return (PRECISIONS.stream().anyMatch(unit -> x.truncatedTo(unit).equals(y.truncatedTo(unit)) && (unit == ChronoUnit.MICROS || y.equals(y.truncatedTo(unit)))));
      }
      if(a instanceof byte[] x && b instanceof byte[] y)
      {
         return (Arrays.equals(x, y));
      }
      if(a instanceof String x && b instanceof String y)
      {
         return (withOneLineEnding(x).equals(withOneLineEnding(y)));
      }
      return (a.equals(b));
   }



   /*******************************************************************************
    ** Text with every line break as a line feed.
    *******************************************************************************/
   private static String withOneLineEnding(String text)
   {
      return (text.indexOf('\r') < 0 ? text : text.replace("\r\n", "\n").replace('\r', '\n'));
   }



   /*******************************************************************************
    ** A date-time a person sends is kept to microseconds (as one being stored
    ** is), so that is the finest it is compared at; a backend that stores less
    ** is compared at what it stores (a date-time that was read and sent back may
    ** carry more digits than the backend kept).
    *******************************************************************************/
   private static boolean isSameToThePrecisionStored(Instant sent, Instant stored)
   {
      for(ChronoUnit unit : PRECISIONS)
      {
         if(sent.truncatedTo(unit).equals(stored.truncatedTo(unit)) && (unit == ChronoUnit.MICROS || stored.equals(stored.truncatedTo(unit))))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isNoValue(Serializable value)
   {
      return (value == null || (value instanceof String string && !StringUtils.hasContent(string)));
   }



   /*******************************************************************************
    ** A key as the type of the key field, so that a key that was sent and a key
    ** that was read find each other.
    *******************************************************************************/
   private static Serializable key(QTableMetaData table, Serializable value)
   {
      try
      {
         return (value == null ? null : ValueUtils.getValueAsFieldType(table, table.getField(table.getPrimaryKeyField()), value));
      }
      catch(RuntimeException e)
      {
         return (null);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Association association(QTableMetaData table, String name)
   {
      for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
      {
         if(name != null && name.equals(association.getName()))
         {
            return (association);
         }
      }
      return (null);
   }



   /*******************************************************************************
    ** The fields of an associated record that the actions set from its parent,
    ** whatever was sent for them.
    *******************************************************************************/
   public static Set<String> joinFields(QTableMetaData table, Association association) throws QException
   {
      ////////////////////////////////////////////////////////////////////////////////
      // the join is a fact of the table as it is declared, as the actions use it: //
      // a table personalized for a person may lack a field the join is on         //
      ////////////////////////////////////////////////////////////////////////////////
      QTableMetaData declared = QContext.getQInstance() == null ? null : QContext.getQInstance().getTable(table.getName());
      Set<String>    names    = new LinkedHashSet<>();
      AssociationJoin.resolve(declared == null ? table : declared, association).getJoinOns().forEach(joinOn -> names.add(joinOn.getRightField()));
      return (names);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Set<QRecord> identitySet(Collection<QRecord> records)
   {
      Set<QRecord> set = Collections.newSetFromMap(new IdentityHashMap<>());
      set.addAll(CollectionUtils.nonNullCollection(records));
      return (set);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Set<String> nonNull(Set<String> names)
   {
      return (names == null ? Set.of() : names);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String label(QFieldMetaData field)
   {
      return (StringUtils.hasContent(field.getLabel()) ? field.getLabel() : field.getName());
   }



   /*******************************************************************************
    ** Say a record was not found unless it says so already.
    *******************************************************************************/
   private static void addNotFoundOnce(QRecord record, NotFoundStatusMessage message)
   {
      for(QErrorMessage error : CollectionUtils.nonNullList(record.getErrors()))
      {
         if(error instanceof NotFoundStatusMessage)
         {
            return;
         }
      }
      record.addError(message);
   }



   /*******************************************************************************
    ** Add an error to a record unless it already has that one.
    *******************************************************************************/
   private static void addErrorOnce(QRecord record, String message)
   {
      addErrorOnce(record, new BadInputStatusMessage(message));
   }



   /*******************************************************************************
    ** Add an error to a record unless it already has that one.
    *******************************************************************************/
   private static void addErrorOnce(QRecord record, BadInputStatusMessage message)
   {
      for(QErrorMessage error : CollectionUtils.nonNullList(record.getErrors()))
      {
         if(error instanceof BadInputStatusMessage && message.getMessage().equals(error.getMessage()))
         {
            return;
         }
      }
      record.addError(message);
   }

}
