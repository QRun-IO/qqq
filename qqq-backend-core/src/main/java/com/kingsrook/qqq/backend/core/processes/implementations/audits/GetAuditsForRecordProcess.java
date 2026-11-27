/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.audits;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.UseTablePermissionCustomPermissionChecker;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.metadata.personalization.TableMetaDataPersonalizerInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.MetaDataProducerInterface;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QFunctionInputMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import org.apache.commons.lang3.BooleanUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** MetaDataProducer and BackendStep for GetAuditsForRecordProcess: the audit
 ** history of one record, for whoever may read that record.
 **
 ** The history is read a page at a time, in a stable order (timestamp, then
 ** audit id - newest first unless isSortAscending), and only the details of
 ** the audits on the page are read.  Output value "audits" has one row per
 ** audit detail (the audit's own fields, plus its detail's under the
 ** "auditDetail." prefix); an audit with no details is one row.
 **
 ** A caller asks for a page of audits with:
 ** - pageSize: the number of audits on a page (1 to MAX_PAGE_SIZE);
 ** - skip: the number of audits before the page (default 0).
 ** and gets back every detail of exactly those audits, plus "auditCount" (the
 ** number of audits the record has), "hasMore" (whether audits follow this
 ** page), and the pageSize and skip that were used.  The next page is at
 ** skip + pageSize.  With a pageSize, limit is not used.
 **
 ** A caller that sends no pageSize gets the first page as it always did: the
 ** first "limit" rows (default 1000 - a row being an audit detail), plus
 ** "distinctCount" (the number of rows the whole history has) only when that
 ** limit was reached, and "hasMore".
 *******************************************************************************/
public class GetAuditsForRecordProcess implements MetaDataProducerInterface<QProcessMetaData>, BackendStep
{
   private static final QLogger LOG  = QLogger.getLogger(GetAuditsForRecordProcess.class);
   public static final  String  NAME = "GetAuditsForRecord";

   public static final int DEFAULT_ROW_LIMIT = 1000;
   public static final int MAX_PAGE_SIZE     = 1000;

   private static final String HISTORY_READ_REASON = "record history: the caller may read the audited record";



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public QProcessMetaData produce(QInstance qInstance) throws QException
   {
      ////////////////////////////////////////////////////////////////////////
      // not protected by a permission of its own: run() lets the caller see //
      // a record's history only if they may read that record                //
      ////////////////////////////////////////////////////////////////////////
      return (new QProcessMetaData()
         .withName(NAME)
         .withPermissionRules(new QPermissionRules().withLevel(PermissionLevel.NOT_PROTECTED))
         .withStep(new QBackendStepMetaData()
            .withName("execute")
            .withCode(new QCodeReference(getClass()))
            .withInputData(new QFunctionInputMetaData()
               .withField(new QFieldMetaData("tableName", QFieldType.STRING).withIsRequired(true))
               .withField(new QFieldMetaData("recordId", QFieldType.STRING).withIsRequired(true))
               .withField(new QFieldMetaData("isSortAscending", QFieldType.BOOLEAN).withDefaultValue("false"))
               .withField(new QFieldMetaData("limit", QFieldType.INTEGER).withDefaultValue(String.valueOf(DEFAULT_ROW_LIMIT)))
               .withField(new QFieldMetaData("pageSize", QFieldType.INTEGER))
               .withField(new QFieldMetaData("skip", QFieldType.INTEGER).withDefaultValue("0"))
               .withField(new QFieldMetaData("includeChildren", QFieldType.BOOLEAN).withDefaultValue("false"))
            )
         ));
   }



   /***************************************************************************
    * Opt in to a stricter rule: only users who may read the audit table
    * directly (audit.read - see SystemTablePermissions) may see any record's
    * history.  By default the process is not protected, and shows a record's
    * history to whoever may read that record.
    ***************************************************************************/
   public static void setProcessPermissionToBeBasedOnAuditTableReadPermission(QProcessMetaData process)
   {
      process.setPermissionRules(new QPermissionRules()
         .withCustomPermissionChecker(UseTablePermissionCustomPermissionChecker.build(AuditsMetaDataProvider.TABLE_NAME_AUDIT, TablePermissionSubType.READ)));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void run(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
   {
      boolean isSortAscending = BooleanUtils.isTrue(runBackendStepInput.getValueBoolean("isSortAscending"));
      Integer limit           = Objects.requireNonNullElse(runBackendStepInput.getValueInteger("limit"), DEFAULT_ROW_LIMIT);
      Integer pageSize        = runBackendStepInput.getValueInteger("pageSize");
      String  tableName       = runBackendStepInput.getValueString("tableName");

      /////////////////////////////////////////////////////////////////////////////
      // a record's audits are visible only to users who may read its table:     //
      // the audit rows name the table and record, and carry its old/new values  //
      /////////////////////////////////////////////////////////////////////////////
      if(!StringUtils.hasContent(tableName) || QContext.getQInstance().getTable(tableName) == null
         || !PermissionsHelper.hasTablePermission(runBackendStepInput, tableName, TablePermissionSubType.READ))
      {
         throw (new QPermissionDeniedException("Permission denied."));
      }

      ////////////////////////////////////////////////////////////////////////////
      // on a table with record security locks, the record itself must also be //
      // readable by the caller (their keys apply to this get), so a record     //
      // they can't see has no visible history either                           //
      ////////////////////////////////////////////////////////////////////////////
      if(!isRecordReadable(tableName, runBackendStepInput.getValue("recordId")))
      {
         throw (new QPermissionDeniedException("Permission denied."));
      }

      QueryJoin          auditDetailJoin = new QueryJoin(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL).withSelect(true).withType(QueryJoin.Type.LEFT);
      ArrayList<QRecord> auditRecords;
      if(pageSize == null)
      {
         auditRecords = readFirstRows(runBackendStepInput, runBackendStepOutput, tableName, isSortAscending, limit, auditDetailJoin);
      }
      else
      {
         auditRecords = readPageOfAudits(runBackendStepInput, runBackendStepOutput, tableName, isSortAscending, pageSize, auditDetailJoin);
      }

      ////////////////////////////////////////////////////////////////////////////
      // make sure user personalization is applied to the table - e.g., so user //
      // doesn't see values for changes to fields they aren't allowed to see    //
      ////////////////////////////////////////////////////////////////////////////
      QTableMetaData table = TableMetaDataPersonalizerAction.execute(new TableMetaDataPersonalizerInput().withTableName(tableName).withInputSource(QInputSource.USER));

      Iterator<QRecord> iterator = auditRecords.iterator();
      while(iterator.hasNext())
      {
         QRecord record = iterator.next();

         String fieldName = record.getValueString(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL + ".fieldName");
         if(StringUtils.hasContent(fieldName))
         {
            if(table == null || !table.getFields().containsKey(fieldName))
            {
               ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
               // if user doesn't have this field (or if it's just a non-existing field), remove this record from the result set //
               ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
               iterator.remove();
            }
         }
      }

      if(runBackendStepInput.isFieldAccessEnforced() || CorePermissionEnforcer.shouldEnforceFieldAccess(runBackendStepInput))
      {
         FieldAccessHelper.applyToRecords(AuditsMetaDataProvider.TABLE_NAME_AUDIT, List.of(auditDetailJoin), auditRecords, "process");
      }
      runBackendStepOutput.addValue("audits", auditRecords);
   }



   /*******************************************************************************
    ** For a caller that asked for no page: the first "limit" rows of the history
    ** (a row being an audit detail), as this process always returned them - and,
    ** only if that limit was reached, the count of all the history's rows (so the
    ** caller can tell that there are more).
    **
    ** The first "limit" rows can only belong to the first "limit" audits, so only
    ** those audits' details are read, rather than every detail of the record
    ** (unless the limit is more than a page of audits may be - then the history
    ** is read as one query, as it used to be).
    *******************************************************************************/
   private ArrayList<QRecord> readFirstRows(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput, String tableName, boolean isSortAscending, Integer limit, QueryJoin auditDetailJoin) throws QException
   {
      QQueryFilter recordFilter = buildRecordFilter(tableName, runBackendStepInput.getValueString("recordId"));
      if(recordFilter == null)
      {
         //////////////////////////////////////////////////////////////////////////
         // no rows - which, for a limit of no rows, is that limit being reached //
         //////////////////////////////////////////////////////////////////////////
         if(limit.equals(0))
         {
            runBackendStepOutput.addValue("distinctCount", 0);
         }
         runBackendStepOutput.addValue("hasMore", false);
         return (new ArrayList<>());
      }

      QQueryFilter auditsFilter = recordFilter;
      if(limit >= 1 && limit <= MAX_PAGE_SIZE)
      {
         auditsFilter = buildAuditIdsFilter(queryAuditIds(recordFilter, isSortAscending, limit, null));
      }
      ArrayList<QRecord> auditRecords = queryAuditsWithDetails(auditsFilter, isSortAscending, limit, auditDetailJoin);

      boolean hasMore = false;
      if(limit.equals(auditRecords.size()))
      {
         CountInput countInput = new CountInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT).withFilter(recordFilter).withQueryJoin(auditDetailJoin);
         countInput.withPermissionBypass(HISTORY_READ_REASON);
         Integer distinctCount = new CountAction().execute(countInput).getCount();
         runBackendStepOutput.addValue("distinctCount", distinctCount);
         hasMore = distinctCount != null && distinctCount > auditRecords.size();
      }
      runBackendStepOutput.addValue("hasMore", hasMore);

      return (auditRecords);
   }



   /*******************************************************************************
    ** For a caller that asked for a page: every detail of the pageSize audits
    ** after the first "skip" ones, and the number of audits the record has.
    *******************************************************************************/
   private ArrayList<QRecord> readPageOfAudits(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput, String tableName, boolean isSortAscending, Integer requestedPageSize, QueryJoin auditDetailJoin) throws QException
   {
      int pageSize = Math.max(1, Math.min(requestedPageSize, MAX_PAGE_SIZE));
      int skip     = Math.max(0, Objects.requireNonNullElse(runBackendStepInput.getValueInteger("skip"), 0));

      QQueryFilter       recordFilter = buildRecordFilter(tableName, runBackendStepInput.getValueString("recordId"));
      List<Serializable> auditIds     = recordFilter == null ? List.of() : queryAuditIds(recordFilter, isSortAscending, pageSize, skip);
      ArrayList<QRecord> auditRecords = queryAuditsWithDetails(buildAuditIdsFilter(auditIds), isSortAscending, null, auditDetailJoin);

      //////////////////////////////////////////////////////////////////////////////
      // a first page that is not full is the whole history - no need to count it //
      //////////////////////////////////////////////////////////////////////////////
      int auditCount = auditIds.size();
      if(recordFilter != null && (skip > 0 || auditIds.size() == pageSize))
      {
         CountInput countInput = new CountInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT).withFilter(recordFilter);
         countInput.withPermissionBypass(HISTORY_READ_REASON);
         auditCount = Objects.requireNonNullElse(new CountAction().execute(countInput).getCount(), 0);
      }

      runBackendStepOutput.addValue("pageSize", pageSize);
      runBackendStepOutput.addValue("skip", skip);
      runBackendStepOutput.addValue("auditCount", auditCount);
      runBackendStepOutput.addValue("hasMore", skip + auditIds.size() < auditCount);

      return (auditRecords);
   }



   /*******************************************************************************
    ** The filter for one record's audits - by the id(s) of its table's row in the
    ** auditTable table, rather than by a join to it, so that the audit table can
    ** be read through one index: (auditTableId, recordId, timestamp, id) gives the
    ** rows of a page already in order.  Null if the table has never been audited.
    *******************************************************************************/
   private QQueryFilter buildRecordFilter(String tableName, String recordId) throws QException
   {
      QueryInput auditTableQueryInput = new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE)
         .withFilter(new QQueryFilter(new QFilterCriteria("name", QCriteriaOperator.EQUALS, tableName)));
      auditTableQueryInput.withPermissionBypass(HISTORY_READ_REASON);

      List<Serializable> auditTableIds = new ArrayList<>();
      for(QRecord auditTable : CollectionUtils.nonNullList(new QueryAction().execute(auditTableQueryInput).getRecords()))
      {
         auditTableIds.add(auditTable.getValue("id"));
      }

      if(auditTableIds.isEmpty())
      {
         return (null);
      }

      return (new QQueryFilter()
         .withCriteria(auditTableIds.size() == 1
            ? new QFilterCriteria("auditTableId", QCriteriaOperator.EQUALS, auditTableIds.get(0))
            : new QFilterCriteria("auditTableId", QCriteriaOperator.IN, auditTableIds))
         .withCriteria(new QFilterCriteria("recordId", QCriteriaOperator.EQUALS, recordId)));
   }



   /*******************************************************************************
    ** The ids of some of a record's audits, in the history's order.
    **
    ** The caller may read the record, so they may see its history - but they need
    ** not hold audit.read: the reads of this process (of only this record's audit
    ** rows) bypass the audit tables' own permission rules, and nothing else.
    *******************************************************************************/
   private List<Serializable> queryAuditIds(QQueryFilter recordFilter, boolean isSortAscending, Integer limit, Integer skip) throws QException
   {
      QQueryFilter filter = recordFilter.clone()
         .withOrderBy(new QFilterOrderBy("timestamp", isSortAscending))
         .withOrderBy(new QFilterOrderBy("id", isSortAscending))
         .withLimit(limit)
         .withSkip(skip);

      QueryInput auditIdQueryInput = new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT).withFilter(filter);
      auditIdQueryInput.withPermissionBypass(HISTORY_READ_REASON);

      List<Serializable> auditIds = new ArrayList<>();
      for(QRecord audit : CollectionUtils.nonNullList(new QueryAction().execute(auditIdQueryInput).getRecords()))
      {
         auditIds.add(audit.getValue("id"));
      }
      return (auditIds);
   }



   /*******************************************************************************
    ** The filter for exactly these audits - null if there are none.
    *******************************************************************************/
   private QQueryFilter buildAuditIdsFilter(List<Serializable> auditIds)
   {
      if(auditIds.isEmpty())
      {
         return (null);
      }

      return (new QQueryFilter(new QFilterCriteria("id", QCriteriaOperator.IN, auditIds)));
   }



   /*******************************************************************************
    ** The audits that match a filter, each with its details: one row per detail,
    ** in the history's order (and an audit's details in the order they were
    ** written).  A null filter matches no audits.
    *******************************************************************************/
   private ArrayList<QRecord> queryAuditsWithDetails(QQueryFilter auditsFilter, boolean isSortAscending, Integer limit, QueryJoin auditDetailJoin) throws QException
   {
      if(auditsFilter == null)
      {
         return (new ArrayList<>());
      }

      QQueryFilter filter = auditsFilter.clone()
         .withOrderBy(new QFilterOrderBy("timestamp", isSortAscending))
         .withOrderBy(new QFilterOrderBy("id", isSortAscending))
         .withOrderBy(new QFilterOrderBy(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL + ".id", true))
         .withLimit(limit);

      QueryInput auditQueryInput = new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
         .withShouldGenerateDisplayValues(true)
         .withShouldTranslatePossibleValues(true)
         .withQueryJoin(auditDetailJoin)
         .withFilter(filter);
      auditQueryInput.withPermissionBypass(HISTORY_READ_REASON);

      return (new ArrayList<>(CollectionUtils.nonNullList(new QueryAction().execute(auditQueryInput).getRecords())));
   }



   /*******************************************************************************
    ** Whether the caller may read the record whose history is asked for.  Table
    ** READ was already checked; on a table without record security locks that is
    ** enough (so the history of a deleted record stays visible), otherwise the
    ** record must come back from a get under the caller's session.
    *******************************************************************************/
   private static boolean isRecordReadable(String tableName, Serializable recordId) throws QException
   {
      QTableMetaData table = QContext.getQInstance().getTable(tableName);
      if(CollectionUtils.nullSafeIsEmpty(table.getRecordSecurityLocks()))
      {
         return (true);
      }

      if(recordId == null)
      {
         return (false);
      }

      Serializable primaryKey = recordId;
      try
      {
         QFieldMetaData primaryKeyField = table.getField(table.getPrimaryKeyField());
         primaryKey = ValueUtils.getValueAsFieldType(primaryKeyField.getType(), recordId);
      }
      catch(Exception e)
      {
         LOG.debug("Could not convert a record id to its table's primary key type", e, logPair("tableName", tableName));
      }

      return (new GetAction().executeForRecord(new GetInput(tableName).withPrimaryKey(primaryKey)) != null);
   }

}
