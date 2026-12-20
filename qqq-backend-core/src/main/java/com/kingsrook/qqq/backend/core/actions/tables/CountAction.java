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

package com.kingsrook.qqq.backend.core.actions.tables;


import java.util.Collections;
import com.kingsrook.qqq.backend.core.actions.ActionHelper;
import com.kingsrook.qqq.backend.core.actions.interfaces.CountInterface;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.records.references.RecordReferenceSecurityHelper;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.CurrentUserFilterHelper;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.QueryStatManager;
import com.kingsrook.qqq.backend.core.actions.tables.query.QueryFilterPreprocessor;
import com.kingsrook.qqq.backend.core.actions.values.ValueBehaviorApplier;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStat;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleInterface;


/*******************************************************************************
 ** Action to run a count against a table.
 **
 *******************************************************************************/
public class CountAction
{
   private static final QLogger LOG = QLogger.getLogger(CountAction.class);

   private volatile CountInterface countInterface;



   /*******************************************************************************
    **
    *******************************************************************************/
   public CountOutput execute(CountInput countInput) throws QException
   {
      FieldAccessHelper.PendingExactMatch exactMatch = null;
      boolean enforce = false;
      if(countInput.getTableName() != null && countInput.getTable() != null)
      {
         CorePermissionEnforcer.checkTablePermissions(countInput, TablePermissionSubType.READ);
         enforce = CorePermissionEnforcer.shouldEnforceFieldAccess(countInput);
         if(enforce)
         {
            exactMatch = CorePermissionEnforcer.checkReadCriteria(countInput, countInput.getQueryJoins(), countInput.getFilter(), null);
         }
      }

      try(CorePermissionEnforcer.AuthorizedScope ignored = CorePermissionEnforcer.openAuthorizedScope())
      {
         CountOutput output = executeInAuthorizedScope(countInput, enforce);
         if(exactMatch != null)
         {
            exactMatch.complete(output.getCount(), "count");
         }
         return (output);
      }
   }



   /*******************************************************************************
    ** The count itself - after any permission enforcement owed to the caller.
    *******************************************************************************/
   private CountOutput executeInAuthorizedScope(CountInput countInput, boolean enforce) throws QException
   {
      ActionHelper.validateSession(countInput);

      if(countInput.getTableName() == null)
      {
         throw (new QException("Table name was not specified in count input"));
      }

      QTableMetaData table = countInput.getTable();
      if(table == null)
      {
         throw (new QException("A table named [" + countInput.getTableName() + "] was not found in the active QInstance"));
      }

      table = TableMetaDataPersonalizerAction.execute(countInput, enforce);
      if(table == null)
      {
         throw (new QException("Count table is not available"));
      }
      countInput.setTableMetaData(table);
      countInput.setFilter(RecordReferenceSecurityHelper.secureFilter(table, countInput.getFilter(), countInput.getTransaction()));

      QueryFilterPreprocessor.prepare(countInput);

      QBackendMetaData backend = countInput.getBackend();

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // apply any available field behaviors to the filter (noting that, if anything changes, a new filter is returned) //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      countInput.setFilter(CurrentUserFilterHelper.resolve(countInput, countInput.getFilter()));
      countInput.setFilter(ValueBehaviorApplier.applyFieldBehaviorsToFilter(QContext.getQInstance(), table, countInput.getFilter(), Collections.emptySet()));

      QueryStat queryStat = QueryStatManager.newQueryStat(backend, table, countInput.getFilter(), CountAction.class.getSimpleName());

      QBackendModuleDispatcher qBackendModuleDispatcher = new QBackendModuleDispatcher();
      QBackendModuleInterface  qModule                  = qBackendModuleDispatcher.getQBackendModule(countInput.getBackend());

      countInterface = qModule.getCountInterface();
      countInterface.setQueryStat(queryStat);
      CountOutput countOutput = countInterface.execute(countInput);

      if(queryStat != null)
      {
         queryStat.setRecordCount(1);
         QueryStatManager.getInstance().add(queryStat);
      }

      return countOutput;
   }



   /*******************************************************************************
    ** shorthand way to call for the most common use-case, when you just want the
    ** count to be returned, and you just want to pass in a table name and filter.
    *******************************************************************************/
   public static Integer execute(String tableName, QQueryFilter filter) throws QException
   {
      CountAction countAction = new CountAction();
      CountInput  countInput  = new CountInput();
      countInput.setTableName(tableName);
      countInput.setFilter(filter);
      CountOutput countOutput = countAction.execute(countInput);
      return (countOutput.getCount());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void cancel()
   {
      if(countInterface == null)
      {
         LOG.warn("countInterface object was null when requested to cancel");
         return;
      }

      countInterface.cancelAction();
   }
}
