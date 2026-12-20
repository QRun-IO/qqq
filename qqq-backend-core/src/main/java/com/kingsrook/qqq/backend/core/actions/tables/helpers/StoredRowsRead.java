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


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.actions.audits.AuditAction;
import com.kingsrook.qqq.backend.core.actions.interfaces.QueryInterface;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.RawReadReason;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** The rows of a table as the backend holds them, for a caller whose job is
 ** the stored data itself (a backup, a migration check) and not what a session
 ** may see of it.
 **
 ** A query, also a raw read (QueryInput.withRawRead), is a session's view:
 ** record locks leave out the rows the session holds no key for, and the
 ** table's post-query customizer may drop rows, change them or refuse the
 ** reader. That is right for a person and wrong for a backup: a scheduled
 ** backup read a table whose lock has no all-access key as empty, and reported
 ** success; a customizer that wants a signed-in person ended its run.
 **
 ** A stored-row read applies none of that. Record locks are not applied, the
 ** post-query customizer is not run, no field is hidden or masked, heavy fields
 ** are fetched, no virtual field is filled, no value behavior is applied and
 ** nothing is translated: what comes back is what was written to the backend.
 **
 ** So it is gated, and narrow:
 **
 **   - authorize() must be called first, with a RawReadReason: the session must
 **     pass the reason's permission check (there is no "no check"), and the read
 **     is logged and audited, once, with the reason;
 **   - only this class can make the Grant that a backend accepts, so a backend's
 **     readStoredRows cannot be reached around the check;
 **   - a backend that does not implement it refuses (the default), it never
 **     falls back to a session's view.
 **
 ** It is not a way around table permissions for ordinary code: use a query.
 *******************************************************************************/
public final class StoredRowsRead
{
   private static final QLogger LOG = QLogger.getLogger(StoredRowsRead.class);



   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private StoredRowsRead()
   {
   }



   /*******************************************************************************
    ** Check that the current session may read the stored rows of the table for the
    ** given reason, and log and audit that it will.
    **
    ** @throws com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException
    **         if the reason's check does not pass
    *******************************************************************************/
   public static Grant authorize(String tableName, RawReadReason rawReadReason) throws QException
   {
      QInstance      instance = QContext.getQInstance();
      QTableMetaData table    = instance == null || tableName == null ? null : instance.getTable(tableName);
      if(table == null)
      {
         throw (new QException("A table named [" + tableName + "] was not found in the active QInstance"));
      }
      if(rawReadReason == null)
      {
         throw (new QException("A reason is required for a stored-row read"));
      }

      rawReadReason.checkPermission(new QueryInput(tableName), table);

      String userName = QContext.getQSession() == null || QContext.getQSession().getUser() == null ? null : QContext.getQSession().getUser().getIdReference();
      LOG.info("Stored-row read of table", logPair("tableName", table.getName()), logPair("reason", rawReadReason.getReason()), logPair("user", userName));
      CorePermissionEnforcer.runTrusted("audit of a stored-row read", () ->
      {
         AuditAction.execute(table.getName(), null, null, "Stored-row read of table (record locks and the read customizer not applied; hidden, password and heavy fields included): " + rawReadReason.getReason());
         return (null);
      });
      return (new Grant(table.getName(), rawReadReason.getReason()));
   }



   /*******************************************************************************
    ** Read the stored rows that match the filter (its criteria, order and limit),
    ** in the given transaction (which may be null).
    *******************************************************************************/
   public static List<QRecord> read(Grant grant, QQueryFilter filter, QBackendTransaction transaction) throws QException
   {
      if(grant == null)
      {
         throw (new QException("A stored-row read was not authorized"));
      }
      QInstance      instance = QContext.getQInstance();
      QTableMetaData table    = instance == null ? null : instance.getTable(grant.getTableName());
      if(table == null)
      {
         throw (new QException("A table named [" + grant.getTableName() + "] was not found in the active QInstance"));
      }

      QBackendMetaData backend        = instance.getBackendForTable(table.getName());
      QueryInterface   queryInterface = new QBackendModuleDispatcher().getQBackendModule(backend).getQueryInterface();
      List<QRecord>    records        = queryInterface.readStoredRows(new Input(grant, table, filter, transaction));
      return (records == null ? new ArrayList<>() : records);
   }



   /*******************************************************************************
    ** Proof that a session was allowed the stored rows of one table, and that it
    ** was audited. Only authorize() makes one.
    *******************************************************************************/
   public static final class Grant
   {
      private final String tableName;
      private final String reason;



      /*******************************************************************************
       **
       *******************************************************************************/
      private Grant(String tableName, String reason)
      {
         this.tableName = tableName;
         this.reason = reason;
      }



      /*******************************************************************************
       ** The table the grant is for.
       *******************************************************************************/
      public String getTableName()
      {
         return (tableName);
      }



      /*******************************************************************************
       ** The reason that was checked and audited.
       *******************************************************************************/
      public String getReason()
      {
         return (reason);
      }
   }



   /*******************************************************************************
    ** What a backend is given to read: an authorized table, a filter and a
    ** transaction. Only read() makes one.
    *******************************************************************************/
   public static final class Input
   {
      private final Grant               grant;
      private final QTableMetaData      table;
      private final QQueryFilter        filter;
      private final QBackendTransaction transaction;



      /*******************************************************************************
       **
       *******************************************************************************/
      private Input(Grant grant, QTableMetaData table, QQueryFilter filter, QBackendTransaction transaction)
      {
         this.grant = grant;
         this.table = table;
         this.filter = filter == null ? new QQueryFilter() : filter.clone();
         this.transaction = transaction;
      }



      /*******************************************************************************
       ** The grant this read was authorized by.
       *******************************************************************************/
      public Grant getGrant()
      {
         return (grant);
      }



      /*******************************************************************************
       ** Native adapters alone omit record locks for this read. The query asks for
       ** every stored field as it is: nothing hidden, masked, translated or left out
       ** for being heavy.
       *******************************************************************************/
      public QueryInput newQueryInput()
      {
         QueryInput queryInput = new QueryInput(table.getName());
         queryInput.setTableMetaData(table);
         queryInput.setFilter(filter.clone());
         queryInput.setTransaction(transaction);
         queryInput.setShouldOmitHiddenFields(false);
         queryInput.setShouldMaskPasswords(false);
         queryInput.setShouldFetchHeavyFields(true);
         queryInput.setShouldTranslatePossibleValues(false);
         queryInput.setShouldGenerateDisplayValues(false);
         return (queryInput);
      }
   }
}
