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

package com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** Protect audit table egress using the policy of the table whose data changed.
 *******************************************************************************/
public final class AuditFieldAccess
{
   private static final int OWNERSHIP_LOOKUP_PAGE_SIZE = 1000;



   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private AuditFieldAccess()
   {
   }



   /*******************************************************************************
    ** What has been looked up so far to tell which audited table audit rows
    ** belong to:
    ** - the audited table's name by audit id - null for an audit whose table could
    **   not be resolved (its rows are withheld);
    ** - the stored row of an audit detail by its id (as a string) - for a detail
    **   row that does not carry its audit id and field name.
    ** One of these can be shared by calls that apply field access to the records
    ** of one result a record at a time, so that they look each audit up once.
    *******************************************************************************/
   static final class Ownership
   {
      private final Map<Serializable, String> tableNames = new HashMap<>();
      private final Map<String, QRecord>      details    = new HashMap<>();
   }



   /*******************************************************************************
    ** The table prefixes under which a set of records carries audit and audit
    ** detail values.
    *******************************************************************************/
   private record Prefixes(Set<String> auditDetail, Set<String> audit, boolean isAuditTable)
   {
      /*******************************************************************************
       ** Whether the records carry no audit values at all.
       *******************************************************************************/
      private boolean isEmpty()
      {
         return (auditDetail.isEmpty() && audit.isEmpty());
      }
   }



   /*******************************************************************************
    ** Called only at enforced read boundaries, after ordinary query post-processing.
    *******************************************************************************/
   public static void apply(String tableName, List<QueryJoin> joins, List<QRecord> records) throws QException
   {
      apply(tableName, joins, records, new Ownership());
   }



   /*******************************************************************************
    ** Resolve, with a fixed number of lookups, the table of every audit that a
    ** set of records names - for a caller that then applies field access to those
    ** records one at a time, sharing the ownership.
    *******************************************************************************/
   static void resolveOwnership(String tableName, List<QueryJoin> joins, List<QRecord> records, Ownership ownership) throws QException
   {
      Prefixes prefixes = prefixesOf(tableName, joins, records);
      if(!prefixes.isEmpty())
      {
         resolveOwnership(prefixes, records, ownership);
      }
   }



   /*******************************************************************************
    ** As apply, using (and adding to) what is already known of audit ownership.
    *******************************************************************************/
   static void apply(String tableName, List<QueryJoin> joins, List<QRecord> records, Ownership ownership) throws QException
   {
      Prefixes prefixes = prefixesOf(tableName, joins, records);
      if(prefixes.isEmpty())
      {
         return;
      }

      //////////////////////////////////////////////////////////////////////////////
      // look up the table of every audit in the records at once, rather than one //
      // audit at a time as the records are walked                                //
      //////////////////////////////////////////////////////////////////////////////
      resolveOwnership(prefixes, records, ownership);

      boolean           auditTable    = prefixes.isAuditTable();
      Set<String>       auditPrefixes = prefixes.audit();
      Iterator<QRecord> iterator      = records.iterator();
      while(iterator.hasNext())
      {
         QRecord record = iterator.next();
         if(record == null)
         {
            continue;
         }
         boolean keep = true;
         for(String prefix : prefixes.auditDetail())
         {
            Serializable auditId = record.getValue(prefix + "auditId");
            String fieldName = record.getValueString(prefix + "fieldName");
            boolean projectedFieldName = fieldName == null;
            if(needsStoredDetail(record, prefix))
            {
               QRecord fullDetail = storedDetail(record.getValue(prefix + "id"), ownership);
               if(fullDetail != null)
               {
                  auditId = fullDetail.getValue("auditId");
                  fieldName = fullDetail.getValueString("fieldName");
               }
            }
            if(auditId == null && auditTable)
            {
               auditId = record.getValue("id");
            }
            String auditedTableName = tableNameForAudit(auditId, ownership);
            if(auditedTableName == null)
            {
               keep = false;
               break;
            }
            record.setValue(prefix + "fieldName", fieldName);
            List<QRecord> singleton = new ArrayList<>(List.of(record));
            FieldAccessHelper.applyToAuditDetails(auditedTableName, singleton, prefix);
            if(projectedFieldName)
            {
               record.getValues().remove(prefix + "fieldName");
            }
            if(singleton.isEmpty())
            {
               keep = false;
               break;
            }
            if((fieldName == null || !QContext.getQInstance().getTable(auditedTableName).getFields().containsKey(fieldName)) && restricted(auditedTableName))
            {
               record.setValue(prefix + "oldValue", FieldValueMasker.MASK);
               record.setValue(prefix + "newValue", FieldValueMasker.MASK);
               record.setDisplayValue(prefix + "oldValue", FieldValueMasker.MASK);
               record.setDisplayValue(prefix + "newValue", FieldValueMasker.MASK);
               record.setValue(prefix + "message", null);
               record.setDisplayValue(prefix + "message", null);
            }
         }
         for(String prefix : auditPrefixes)
         {
            String auditedTableName = tableNameForAudit(record.getValue(prefix + "id"), ownership);
            if(auditedTableName == null)
            {
               keep = false;
            }
            else if(restricted(auditedTableName))
            {
               record.setValue(prefix + "message", null);
               record.setDisplayValue(prefix + "message", null);
               record.setRecordLabel(null);
            }
         }
         if(!keep)
         {
            iterator.remove();
         }
      }
   }



   /*******************************************************************************
    ** Under which prefixes these records carry audit and audit detail values.
    *******************************************************************************/
   private static Prefixes prefixesOf(String tableName, List<QueryJoin> joins, List<QRecord> records)
   {
      Set<String> prefixes = new LinkedHashSet<>();
      boolean auditTable = AuditsMetaDataProvider.TABLE_NAME_AUDIT.equals(tableName);
      Set<String> auditPrefixes = new LinkedHashSet<>();
      if(auditTable)
      {
         auditPrefixes.add("");
      }
      if(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL.equals(tableName))
      {
         prefixes.add("");
      }
      for(QueryJoin join : CollectionUtils.nonNullList(joins))
      {
         if(join == null)
         {
            continue;
         }
         if(AuditsMetaDataProvider.TABLE_NAME_AUDIT.equals(join.getJoinTable()))
         {
            auditPrefixes.add(join.getJoinTableOrItsAlias() + ".");
         }
         if(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL.equals(join.getJoinTable()))
         {
            prefixes.add(join.getJoinTableOrItsAlias() + ".");
         }
      }
      // Trusted process/custom-source records may retain table-prefixed joins without a QueryInput.
      for(QRecord record : records)
      {
         if(record == null)
         {
            continue;
         }
         Set<String> keys = new LinkedHashSet<>(CollectionUtils.nonNullMap(record.getValues()).keySet());
         keys.addAll(CollectionUtils.nonNullMap(record.getDisplayValues()).keySet());
         if(keys.stream().anyMatch(key -> key.startsWith(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL + ".")))
         {
            prefixes.add(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL + ".");
         }
         if(keys.stream().anyMatch(key -> key.startsWith(AuditsMetaDataProvider.TABLE_NAME_AUDIT + ".")))
         {
            auditPrefixes.add(AuditsMetaDataProvider.TABLE_NAME_AUDIT + ".");
         }
      }
      return (new Prefixes(prefixes, auditPrefixes, auditTable));
   }



   /*******************************************************************************
    ** Look up what is not yet known of these records' ownership, in a number of
    ** lookups that does not depend on how many records there are: the stored rows
    ** of the details that do not carry their audit id and field name, then the
    ** audits that the records name, then those audits' audit tables.
    *******************************************************************************/
   private static void resolveOwnership(Prefixes prefixes, List<QRecord> records, Ownership ownership) throws QException
   {
      Set<Serializable> detailIds = new LinkedHashSet<>();
      for(QRecord record : records)
      {
         for(String prefix : prefixes.auditDetail())
         {
            if(record != null && needsStoredDetail(record, prefix) && !ownership.details.containsKey(String.valueOf(record.getValue(prefix + "id"))))
            {
               detailIds.add(record.getValue(prefix + "id"));
            }
         }
      }
      for(QRecord detail : queryByIds(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, detailIds))
      {
         ownership.details.put(String.valueOf(detail.getValue("id")), detail);
      }

      Set<Serializable> auditIds = new LinkedHashSet<>();
      for(QRecord record : records)
      {
         if(record == null)
         {
            continue;
         }
         for(String prefix : prefixes.auditDetail())
         {
            Serializable auditId = record.getValue(prefix + "auditId");
            if(needsStoredDetail(record, prefix))
            {
               QRecord fullDetail = ownership.details.get(String.valueOf(record.getValue(prefix + "id")));
               if(fullDetail != null)
               {
                  auditId = fullDetail.getValue("auditId");
               }
            }
            if(auditId == null && prefixes.isAuditTable())
            {
               auditId = record.getValue("id");
            }
            addIfUnknown(auditIds, auditId, ownership);
         }
         for(String prefix : prefixes.audit())
         {
            addIfUnknown(auditIds, record.getValue(prefix + "id"), ownership);
         }
      }
      resolveTableNames(auditIds, ownership.tableNames);
   }



   /*******************************************************************************
    ** Whether a detail row must be read again from its table, because the record
    ** does not carry its audit id and field name (a detail may also simply have
    ** no field name - which a record cannot tell apart from one not selected).
    *******************************************************************************/
   private static boolean needsStoredDetail(QRecord record, String prefix)
   {
      return ((record.getValue(prefix + "auditId") == null || record.getValueString(prefix + "fieldName") == null) && record.getValue(prefix + "id") != null);
   }



   /*******************************************************************************
    ** The stored row of an audit detail - looked up once.
    *******************************************************************************/
   private static QRecord storedDetail(Serializable detailId, Ownership ownership) throws QException
   {
      String key = String.valueOf(detailId);
      if(!ownership.details.containsKey(key))
      {
         ownership.details.put(key, get(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL, detailId));
      }
      return (ownership.details.get(key));
   }



   /*******************************************************************************
    ** Collect an audit id whose table is not yet known.
    *******************************************************************************/
   private static void addIfUnknown(Set<Serializable> auditIds, Serializable auditId, Ownership ownership)
   {
      if(auditId != null && !ownership.tableNames.containsKey(auditId))
      {
         auditIds.add(auditId);
      }
   }



   /*******************************************************************************
    ** Look up the audited table of each of these audits - inside the caller's
    ** authorized scope, from the audit rows themselves (never from values the
    ** records carry).
    **
    ** Only what these lookups found is recorded: an audit and its audit table
    ** (whose name is recorded as unknown - null - if it is not a table of this
    ** instance, or the audit names no table).  An audit, or an audit table, that
    ** they did not return - a row that does not exist, or an id written in a form
    ** that the backend would convert for a single lookup (a string for a number)
    ** - is left to the lookup of one audit, which decides as it always did.
    *******************************************************************************/
   private static void resolveTableNames(Collection<Serializable> auditIds, Map<Serializable, String> tableNames) throws QException
   {
      if(auditIds.isEmpty())
      {
         return;
      }

      Map<String, Serializable> auditTableIdByAuditId = new HashMap<>();
      for(QRecord audit : queryByIds(AuditsMetaDataProvider.TABLE_NAME_AUDIT, auditIds))
      {
         auditTableIdByAuditId.put(String.valueOf(audit.getValue("id")), audit.getValue("auditTableId"));
      }

      Set<Serializable> auditTableIds = new LinkedHashSet<>(auditTableIdByAuditId.values());
      auditTableIds.remove(null);
      Map<String, String> nameByAuditTableId = new HashMap<>();
      for(QRecord auditTable : queryByIds(AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE, auditTableIds))
      {
         nameByAuditTableId.put(String.valueOf(auditTable.getValue("id")), auditTable.getValueString("name"));
      }

      for(Serializable auditId : auditIds)
      {
         String auditKey = String.valueOf(auditId);
         if(!auditTableIdByAuditId.containsKey(auditKey))
         {
            continue;
         }

         Serializable auditTableId = auditTableIdByAuditId.get(auditKey);
         if(auditTableId != null && !nameByAuditTableId.containsKey(String.valueOf(auditTableId)))
         {
            continue;
         }

         String name = auditTableId == null ? null : nameByAuditTableId.get(String.valueOf(auditTableId));
         tableNames.put(auditId, name == null || QContext.getQInstance().getTable(name) == null ? null : name);
      }
   }



   /*******************************************************************************
    ** The records of a table with these primary keys, inside the caller's
    ** authorized scope.  As a lookup of one record would, it fails if the instance
    ** does not have the table (the caller then withholds the rows).
    *******************************************************************************/
   private static List<QRecord> queryByIds(String tableName, Collection<Serializable> ids) throws QException
   {
      List<QRecord> records = new ArrayList<>();
      if(ids.isEmpty())
      {
         return (records);
      }

      QTableMetaData table = QContext.getQInstance().getTable(tableName);
      if(table == null)
      {
         throw (new QException("Table [" + tableName + "] is not defined in this instance."));
      }

      String primaryKeyField = table.getPrimaryKeyField();
      try(com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer.AuthorizedScope ignored = com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer.openAuthorizedScope())
      {
         for(List<Serializable> page : CollectionUtils.getPages(ids, OWNERSHIP_LOOKUP_PAGE_SIZE))
         {
            QueryInput queryInput = new QueryInput(tableName).withFilter(new QQueryFilter(new QFilterCriteria(primaryKeyField, QCriteriaOperator.IN, page)));
            records.addAll(CollectionUtils.nonNullList(new QueryAction().execute(queryInput).getRecords()));
         }
      }
      return (records);
   }



   /*******************************************************************************
    ** Resolve ownership once per audit in each result batch; unknown ownership is withheld.
    ** (The audits that a batch's records name were already resolved together; this
    ** looks up only one that was not, e.g. one named by a detail's stored row.)
    *******************************************************************************/
   private static String tableNameForAudit(Serializable auditId, Ownership ownership) throws QException
   {
      Map<Serializable, String> tableNames = ownership.tableNames;
      if(!tableNames.containsKey(auditId))
      {
         QRecord audit = get(AuditsMetaDataProvider.TABLE_NAME_AUDIT, auditId);
         QRecord auditTable = audit == null ? null : get(AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE, audit.getValue("auditTableId"));
         String name = auditTable == null ? null : auditTable.getValueString("name");
         tableNames.put(auditId, name == null || QContext.getQInstance().getTable(name) == null ? null : name);
      }
      return (tableNames.get(auditId));
   }



   /*******************************************************************************
    ** Free-text audit messages cannot safely preserve values for restricted tables.
    *******************************************************************************/
   private static boolean restricted(String tableName)
   {
      return (FieldAccessHelper.getTiers(QContext.getQInstance().getTable(tableName)).values().stream().anyMatch(tier -> tier != FieldAccessTier.FULL));
   }


   /*******************************************************************************
    ** Resolve audit ownership inside the caller's authorized scope.
    *******************************************************************************/
   private static QRecord get(String tableName, Serializable id) throws QException
   {
      try(com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer.AuthorizedScope ignored = com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer.openAuthorizedScope())
      {
         return (id == null ? null : new GetAction().executeForRecord(new GetInput(tableName).withPrimaryKey(id)));
      }
   }
}
