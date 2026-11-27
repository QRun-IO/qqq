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

package com.kingsrook.qqq.backend.core.modules.backend;


import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.actions.interfaces.AggregateInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.ConditionalUpdateInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.CountInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.DeleteInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.GetInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.InsertInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.QStorageInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.QueryInterface;
import com.kingsrook.qqq.backend.core.actions.interfaces.UpdateInterface;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.health.HealthCheck;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.consistentread.ConsistentReadInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryLockMode;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableBackendDetails;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;


/*******************************************************************************
 ** Interface that a QBackendModule must implement.
 **
 ** Note, all methods have a default version, which throws a 'not implemented'
 ** exception.
 **
 *******************************************************************************/
public interface QBackendModuleInterface
{
   /*******************************************************************************
    ** Optional backend readiness probe, registered by central health monitoring.
    *******************************************************************************/
   default HealthCheck getHealthCheck(QBackendMetaData backend)
   {
      return (null);
   }



   /*******************************************************************************
    ** Optional JVM-local resource check, sampled independently on every runner.
    *******************************************************************************/
   default HealthCheck getNodeLocalHealthCheck(QBackendMetaData backend)
   {
      return (null);
   }



   /*******************************************************************************
    ** Whether query, count and aggregate can translate same-backend sub-queries.
    *******************************************************************************/
   default boolean supportsSubQueries(QBackendMetaData backend)
   {
      return (false);
   }



   /*******************************************************************************
    ** Method where a backend module must be able to provide its type (name).
    *******************************************************************************/
   String getBackendType();

   /*******************************************************************************
    ** Method to identify the class used for backend meta data for this module.
    *******************************************************************************/
   default Class<? extends QBackendMetaData> getBackendMetaDataClass()
   {
      return (QBackendMetaData.class);
   }



   /*******************************************************************************
    ** Capabilities this module can never provide (for example, writes on a
    ** read-only module).  The instance enricher disables them on every backend of
    ** this type, unless the backend explicitly enables them, so tables, their
    ** generated bulk processes, permissions and frontends all agree.
    *******************************************************************************/
   default Set<Capability> getUnsupportedCapabilities()
   {
      return (Set.of());
   }

   /*******************************************************************************
    ** Method to identify the class used for table-backend details for this module.
    *******************************************************************************/
   default Class<? extends QTableBackendDetails> getTableBackendDetailsClass()
   {
      return QTableBackendDetails.class;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default CountInterface getCountInterface()
   {
      throwNotImplemented("Count");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default QueryInterface getQueryInterface()
   {
      throwNotImplemented("Query");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default GetInterface getGetInterface()
   {
      throwNotImplemented("Get");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default InsertInterface getInsertInterface()
   {
      throwNotImplemented("Insert");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default UpdateInterface getUpdateInterface()
   {
      throwNotImplemented("Update");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default DeleteInterface getDeleteInterface()
   {
      throwNotImplemented("Delete");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default AggregateInterface getAggregateInterface()
   {
      throwNotImplemented("Aggregate");
      return null;
   }


   /*******************************************************************************
    ** The CONDITIONAL_UPDATE capability (atomic compare-and-set update), or null
    ** when the backend does not support it (the default).
    *******************************************************************************/
   default ConditionalUpdateInterface getConditionalUpdateInterface()
   {
      return (null);
   }



   /*******************************************************************************
    ** Whether queries against this backend can take the given row locks
    ** (QueryInput.lockMode). False by default.
    *******************************************************************************/
   default boolean supportsQueryLockMode(QBackendMetaData backendMetaData, QueryLockMode lockMode)
   {
      return (false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   default QStorageInterface getStorageInterface()
   {
      throwNotImplemented("StorageInterface");
      return null;
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default QBackendTransaction openTransaction(AbstractTableActionInput input) throws QException
   {
      return (new QBackendTransaction());
   }

   /*******************************************************************************
    ** Open a read-only transaction through which every table read (passed as the
    ** transaction on the read's input) reflects one instant - see ConsistencyScope
    ** and ConsistencyGuarantee (QBackendTransaction.getConsistencyGuarantee).
    ** Where the backend can share the snapshot, the transaction's
    ** getExportedSnapshotId is set, and other transactions may attach to it via
    ** ConsistentReadInput.importSnapshotId (while this one stays open).
    **
    ** The default - for backends with no such support - is Optional.empty().
    ** The caller owns the returned transaction, and must close it.
    *******************************************************************************/
   default Optional<QBackendTransaction> openConsistentReadTransaction(ConsistentReadInput input) throws QException
   {
      return (Optional.empty());
   }



   /*******************************************************************************
    ** Advance each table's generated-key sequence past the largest key now in the
    ** table, so the next generated insert gets max+1.  Needed after rows were
    ** inserted with explicit (preserved) primary keys, e.g., a restore or a data
    ** migration.
    **
    ** The default does nothing, and returns an empty list: backends without
    ** generated key sequences have nothing to resync.
    *******************************************************************************/
   default List<SequenceResyncResult> resyncKeySequences(QBackendMetaData backend, Collection<QTableMetaData> tables) throws QException
   {
      return (List.of());
   }



   /*******************************************************************************
    ** The columns the backend's database lacks for the given fields of a table,
    ** each as the backend names it (table.column) - asked of the database itself,
    ** outside of any session or request.  Used once, as an application starts, to
    ** refuse a database that was not migrated (StandardDateColumnsCheck).
    **
    ** The default - for a backend with no columns to ask about - is an empty list.
    ** Only a column the database says it does not have is reported.  A table that
    ** is not there at all has no missing columns; a table that could not be
    ** checked (the account may not read it, it is locked, the question timed out)
    ** is logged by the backend, by name, and reports nothing.  A database that
    ** cannot be reached is an exception: the caller stops asking that backend.
    *******************************************************************************/
   default List<String> findMissingColumns(QBackendMetaData backend, QTableMetaData table, Collection<String> fieldNames) throws QException
   {
      return (List.of());
   }



   /*******************************************************************************
    ** Release resources owned by this application after all request/scheduler/runtime
    ** stops and service finalizers have been attempted. Failed stops may leave work
    ** running; this hook does not extend their deadlines. Called once per
    ** configured backend type, including rollback after partial startup.
    ** Implementations must be idempotent and leave other applications untouched.
    *******************************************************************************/
   default void afterApplicationStop(QInstance instance) throws QException
   {
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void throwNotImplemented(String actionName)
   {
      throw new IllegalStateException(actionName + " is not implemented in this module: " + this.getClass().getSimpleName());
   }

}
