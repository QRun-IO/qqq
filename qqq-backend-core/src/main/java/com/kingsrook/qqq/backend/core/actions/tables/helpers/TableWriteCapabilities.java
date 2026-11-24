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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** A table says, with its insert, update and delete capabilities, what may be
 ** done to its records.  A person's write (an input whose source says it is a
 ** person's: {@link InputSource#isAPerson()}, as QInputSource.USER is, which
 ** every route sets for a person's request) is held to that here, in the write
 ** actions, so that it holds on every route.
 **
 ** The table is the one the person is shown: a capability that a table
 ** personalizer takes away from them is held as one the table does not have.
 **
 ** A write made by the system (the default input source) is not checked: a
 ** table without a capability is still written by the code that owns it.
 **
 ** Records a person sends with a parent are held to their own tables: a record
 ** without a key needs its table's insert, a record with a key its table's
 ** update, and an association that is sent without a record that is stored
 ** under the parent needs its table's delete.  All of it is looked at before
 ** the parent is written.  What a delete takes with it (the records under the
 ** record that is deleted) is part of that delete: it is the decision of the
 ** table whose record is deleted.
 *******************************************************************************/
public final class TableWriteCapabilities
{

   /*******************************************************************************
    ** Whose write an insert or an update action is making.
    *******************************************************************************/
   public enum WriteOf
   {
      /////////////////////////////////////////////////////////////////////////////////
      // the write a caller asks an action for: its table, and the records sent     //
      // with its records, are held                                                 //
      /////////////////////////////////////////////////////////////////////////////////
      THE_CALLER,

      /////////////////////////////////////////////////////////////////////////////////
      // an insert or update a replace makes: the replace has held the table; the   //
      // records sent with its records are held by the insert and the update        //
      /////////////////////////////////////////////////////////////////////////////////
      A_REPLACE,

      /////////////////////////////////////////////////////////////////////////////////
      // records being written with their parent: they were held, with everything   //
      // sent under them, before the parent was written                             //
      /////////////////////////////////////////////////////////////////////////////////
      RECORDS_SENT_WITH_THEIR_PARENT
   }



   /*******************************************************************************
    ** private constructor - static utility class.
    *******************************************************************************/
   private TableWriteCapabilities()
   {
   }



   /*******************************************************************************
    ** Whether the write an input asks for is one this rule holds: a person's.
    *******************************************************************************/
   public static boolean isAPersonsWrite(AbstractTableActionInput input)
   {
      return (input != null && input.getInputSource() != null && input.getInputSource().isAPerson());
   }



   /*******************************************************************************
    ** Refuse a person's write of a table that lacks any of the capabilities.
    ** Nothing has been read or written when this throws.  An unknown table is
    ** left to the action, which reports it.
    *******************************************************************************/
   public static void checkThrowing(AbstractTableActionInput input, Capability... capabilities) throws QException
   {
      if(!isAPersonsWrite(input) || !StringUtils.hasContent(input.getTableName()))
      {
         return;
      }

      QInstance instance = QContext.getQInstance();
      if(instance == null)
      {
         return;
      }

      ///////////////////////////////////////////////////////////////////////////////////
      // the table as this person is shown it: what a personalizer takes away from    //
      // them is not in the metadata their screen gets, and is not theirs to do       //
      ///////////////////////////////////////////////////////////////////////////////////
      QTableMetaData table = TableMetaDataPersonalizerAction.execute(input, false);
      if(table == null)
      {
         return;
      }

      for(Capability capability : capabilities)
      {
         require(table, capability);
      }
   }



   /*******************************************************************************
    ** Hold the records a person sends with the records of an insert to their own
    ** tables: every one of them is an insert, however deep.  Nothing is read.
    **
    ** @param input the insert
    ** @param table the table as the insert uses it
    ** @param records the records the insert will write
    *******************************************************************************/
   public static void checkRecordsSentWithThrowing(InsertInput input, QTableMetaData table, List<QRecord> records) throws QException
   {
      if(isAPersonsWrite(input) && table != null && QContext.getQInstance() != null)
      {
         checkRecordsSentWithAnInsert(input.getInputSource(), table, records);
      }
   }



   /*******************************************************************************
    ** Hold the records a person sends with the records of an update to their own
    ** tables: one without a key is an insert, one with a key is an update, and an
    ** association that is sent without a record stored under the parent is a
    ** delete of that record.  Stored records are looked for only for a table that
    ** takes no delete.
    **
    ** @param input the update
    ** @param table the table as the update uses it
    ** @param records the records the update will write, as the update will read
    ** them (for a person's, with the types of their fields)
    *******************************************************************************/
   public static void checkRecordsSentWithThrowing(UpdateInput input, QTableMetaData table, List<QRecord> records) throws QException
   {
      if(isAPersonsWrite(input) && table != null && QContext.getQInstance() != null)
      {
         checkRecordsSentWithAnUpdate(input.getInputSource(), input.getTransaction(), table, records);
      }
   }



   /*******************************************************************************
    ** As the insert action writes them: the records under each association of the
    ** table, with the association's own table, and so on down.
    *******************************************************************************/
   private static void checkRecordsSentWithAnInsert(InputSource source, QTableMetaData table, List<QRecord> records) throws QException
   {
      for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
      {
         List<QRecord> children = new ArrayList<>();
         for(QRecord record : CollectionUtils.nonNullList(records))
         {
            if(record != null && record.getAssociatedRecords() != null)
            {
               for(QRecord child : CollectionUtils.nonNullList(record.getAssociatedRecords().get(association.getName())))
               {
                  if(child != null)
                  {
                     children.add(child);
                  }
               }
            }
         }

         if(!children.isEmpty())
         {
            QTableMetaData childTable = asAPersonIsShownIt(new InsertInput(), association, source);
            if(childTable != null)
            {
               require(childTable, Capability.TABLE_INSERT);
               checkRecordsSentWithAnInsert(source, childTable, children);
            }
         }
      }
   }



   /*******************************************************************************
    ** As the update action writes them: under each association a record carries
    ** (an association that was not sent is left alone), the records without a key
    ** are inserted, the ones with a key are updated, and the stored ones that
    ** were not sent are deleted.
    *******************************************************************************/
   private static void checkRecordsSentWithAnUpdate(InputSource source, QBackendTransaction transaction, QTableMetaData table, List<QRecord> records) throws QException
   {
      Map<QRecord, AssociatedRecordUpdate.Values> storedValues = null;
      List<QRecord>                               parents      = null;
      for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
      {
         QTableMetaData declaredChildTable = QContext.getQInstance().getTable(association.getAssociatedTableName());
         if(declaredChildTable == null)
         {
            continue;
         }

         boolean       wasSent = false;
         List<QRecord> inserts = new ArrayList<>();
         List<QRecord> updates = new ArrayList<>();
         for(QRecord record : CollectionUtils.nonNullList(records))
         {
            if(record == null || record.getAssociatedRecords() == null || !record.getAssociatedRecords().containsKey(association.getName()))
            {
               continue;
            }

            wasSent = true;
            for(QRecord child : CollectionUtils.nonNullList(record.getAssociatedRecords().get(association.getName())))
            {
               if(child != null)
               {
                  (child.getValue(declaredChildTable.getPrimaryKeyField()) == null ? inserts : updates).add(child);
               }
            }
         }

         if(!wasSent)
         {
            continue;
         }

         if(!inserts.isEmpty())
         {
            QTableMetaData childTable = asAPersonIsShownIt(new InsertInput(), association, source);
            require(childTable, Capability.TABLE_INSERT);
            checkRecordsSentWithAnInsert(source, childTable, inserts);
         }

         if(!updates.isEmpty())
         {
            QTableMetaData childTable = asAPersonIsShownIt(new UpdateInput(), association, source);
            require(childTable, Capability.TABLE_UPDATE);
            checkRecordsSentWithAnUpdate(source, transaction, childTable, updates);
         }

         //////////////////////////////////////////////////////////////////////////////////
         // the stored records that were not sent would be deleted.  a table that takes //
         // deletes needs no look; for one that does not, look, as the update will      //
         //////////////////////////////////////////////////////////////////////////////////
         QTableMetaData childTable = asAPersonIsShownIt(new DeleteInput(), association, source);
         if(!isEnabled(childTable, Capability.TABLE_DELETE))
         {
            if(storedValues == null)
            {
               parents = copiesOf(records);
               storedValues = AssociatedRecordUpdate.prepare(table, parents, transaction);
            }

            if(leavesOutAStoredRecord(table, association, declaredChildTable, parents, storedValues, transaction))
            {
               throw (new QPermissionDeniedException(message(childTable, Capability.TABLE_DELETE)));
            }
         }
      }
   }



   /*******************************************************************************
    ** Whether a record stored under one of the parents, for this association, is
    ** not among the records the parent was sent with: found as the update finds
    ** the records it deletes.
    *******************************************************************************/
   private static boolean leavesOutAStoredRecord(QTableMetaData table, Association association, QTableMetaData declaredChildTable, List<QRecord> parents,
      Map<QRecord, AssociatedRecordUpdate.Values> storedValues, QBackendTransaction transaction) throws QException
   {
      QTableMetaData  physicalTable = AssociatedRecordDiscovery.physicalParentTable(table);
      AssociationJoin join          = AssociationJoin.resolve(physicalTable, association);

      List<AssociatedRecordDiscovery.Parent> parentsToLookUnder = new ArrayList<>();
      for(QRecord parent : parents)
      {
         AssociatedRecordUpdate.Values values = storedValues.get(parent);
         if(values == null || parent.getAssociatedRecords() == null || !parent.getAssociatedRecords().containsKey(association.getName())
            || join.parentValues(values.before()).contains(null))
         {
            continue;
         }

         List<Serializable> keysThatWereSent = new ArrayList<>();
         for(QRecord child : CollectionUtils.nonNullList(parent.getAssociatedRecords().get(association.getName())))
         {
            Serializable key = child == null ? null : child.getValue(declaredChildTable.getPrimaryKeyField());
            if(key != null)
            {
               keysThatWereSent.add(key);
            }
         }
         parentsToLookUnder.add(new AssociatedRecordDiscovery.Parent(values.before().getValues(), keysThatWereSent));
      }

      for(List<AssociatedRecordDiscovery.Parent> page : CollectionUtils.getPages(parentsToLookUnder, 500))
      {
         if(!AssociatedRecordDiscovery.findPrimaryKeys(physicalTable, association, page, transaction).isEmpty())
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Copies to look at stored records with: what the look finds wrong with a
    ** record is the update's to report, on the record it was sent.
    *******************************************************************************/
   private static List<QRecord> copiesOf(List<QRecord> records)
   {
      List<QRecord> copies = new ArrayList<>();
      for(QRecord record : CollectionUtils.nonNullList(records))
      {
         if(record != null)
         {
            QRecord copy = new QRecord();
            copy.setTableName(record.getTableName());
            copy.setValues(new HashMap<>(CollectionUtils.nonNullMap(record.getValues())));
            copy.setErrors(new ArrayList<>(CollectionUtils.nonNullList(record.getErrors())));
            copy.setAssociatedRecords(record.getAssociatedRecords());
            copies.add(copy);
         }
      }
      return (copies);
   }



   /*******************************************************************************
    ** The table of an association as the person is shown it, for the kind of write
    ** the given (new) input is.
    *******************************************************************************/
   private static QTableMetaData asAPersonIsShownIt(AbstractTableActionInput ofTheKindOfWrite, Association association, InputSource source) throws QException
   {
      if(QContext.getQInstance().getTable(association.getAssociatedTableName()) == null)
      {
         return (null);
      }

      ofTheKindOfWrite.setTableName(association.getAssociatedTableName());
      ofTheKindOfWrite.setInputSource(source);
      return (TableMetaDataPersonalizerAction.execute(ofTheKindOfWrite, false));
   }



   /*******************************************************************************
    ** Whether a table (with its backend) has a capability.
    *******************************************************************************/
   private static boolean isEnabled(QTableMetaData table, Capability capability)
   {
      QBackendMetaData backend = QContext.getQInstance().getBackend(table.getBackendName());
      return (table.isCapabilityEnabled(backend, capability));
   }



   /*******************************************************************************
    ** Refuse, for a table that lacks the capability.
    *******************************************************************************/
   private static void require(QTableMetaData table, Capability capability) throws QPermissionDeniedException
   {
      if(!isEnabled(table, capability))
      {
         throw (new QPermissionDeniedException(message(table, capability)));
      }
   }



   /*******************************************************************************
    ** What a person is told, by the kind of write that was refused.
    *******************************************************************************/
   private static String message(QTableMetaData table, Capability capability)
   {
      String label = StringUtils.hasContent(table.getLabel()) ? table.getLabel() : table.getName();
      return (switch(capability)
      {
         case TABLE_INSERT -> "Records cannot be added to " + label + ".";
         case TABLE_DELETE -> "Records of " + label + " cannot be deleted.";
         default -> "Records of " + label + " cannot be changed.";
      });
   }

}
