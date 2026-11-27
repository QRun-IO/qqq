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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.ActionHelper;
import com.kingsrook.qqq.backend.core.actions.interfaces.AggregateInterface;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.records.references.RecordReferenceSecurityHelper;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.CurrentUserFilterHelper;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.QueryStatManager;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.SelectionValidationHelper;
import com.kingsrook.qqq.backend.core.actions.tables.query.QueryFilterPreprocessor;
import com.kingsrook.qqq.backend.core.actions.values.ValueBehaviorApplier;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateCapability;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByAggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByGroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStat;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleInterface;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.aggregates.AggregateAnalysis;


/*******************************************************************************
 ** Action to run an aggregate against a table.
 **
 *******************************************************************************/
public class AggregateAction
{
   private static final QLogger LOG = QLogger.getLogger(AggregateAction.class);

   private volatile AggregateInterface aggregateInterface;



   /*******************************************************************************
    **
    *******************************************************************************/
   public AggregateOutput execute(AggregateInput aggregateInput) throws QException
   {
      boolean enforce = false;
      if(aggregateInput.getTableName() != null && aggregateInput.getTable() != null)
      {
         CorePermissionEnforcer.checkTablePermissions(aggregateInput, TablePermissionSubType.READ);
         enforce = CorePermissionEnforcer.shouldEnforceFieldAccess(aggregateInput);
         if(enforce)
         {
            CorePermissionEnforcer.checkReadCriteria(aggregateInput, aggregateInput.getQueryJoins(), aggregateInput.getFilter(), getAggregateAndGroupByFieldNames(aggregateInput));
         }
      }

      try(CorePermissionEnforcer.AuthorizedScope ignored = CorePermissionEnforcer.openAuthorizedScope())
      {
         return (executeInAuthorizedScope(aggregateInput, enforce));
      }
   }



   /*******************************************************************************
    ** The aggregate itself - after any permission enforcement owed to the caller.
    *******************************************************************************/
   private AggregateOutput executeInAuthorizedScope(AggregateInput aggregateInput, boolean enforce) throws QException
   {
      ActionHelper.validateSession(aggregateInput);

      if(aggregateInput.getTableName() == null)
      {
         throw (new QException("Table name was not specified in aggregate input"));
      }

      QTableMetaData table = aggregateInput.getTable();
      if(table == null)
      {
         throw (new QException("A table named [" + aggregateInput.getTableName() + "] was not found in the active QInstance"));
      }

      table = TableMetaDataPersonalizerAction.execute(aggregateInput, enforce);
      if(table == null)
      {
         throw (new QException("Table is not available for aggregate input"));
      }
      aggregateInput.setTableMetaData(table);
      aggregateInput.setFilter(RecordReferenceSecurityHelper.secureFilter(table, aggregateInput.getFilter(), aggregateInput.getTransaction()));

      QueryFilterPreprocessor.prepare(aggregateInput);
      validateFieldNames(aggregateInput);
      AggregateAnalysis.validate(aggregateInput);

      QBackendMetaData backend = aggregateInput.getBackend();

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // apply any available field behaviors to the filter (noting that, if anything changes, a new filter is returned) //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      aggregateInput.setFilter(CurrentUserFilterHelper.resolve(aggregateInput, aggregateInput.getFilter()));
      aggregateInput.setFilter(ValueBehaviorApplier.applyFieldBehaviorsToFilter(QContext.getQInstance(), table, aggregateInput.getFilter(), Collections.emptySet()));

      QueryStat queryStat = QueryStatManager.newQueryStat(backend, table, aggregateInput.getFilter(), AggregateAction.class.getSimpleName());

      QBackendModuleDispatcher qBackendModuleDispatcher = new QBackendModuleDispatcher();
      QBackendModuleInterface  qModule                  = qBackendModuleDispatcher.getQBackendModule(aggregateInput.getBackend());

      aggregateInterface = qModule.getAggregateInterface();
      aggregateInterface.setQueryStat(queryStat);
      Set<AggregateCapability> supported = aggregateInterface.getSupportedCapabilities(aggregateInput);
      Set<AggregateCapability> missing = AggregateAnalysis.requiredCapabilities(aggregateInput);
      missing.removeAll(supported);
      if(!missing.isEmpty() && !aggregateInput.getAllowStreamedFallback())
      {
         throw (new QUserFacingException("Backend does not support aggregate capabilities: " + missing));
      }
      AggregateOutput aggregateOutput = missing.isEmpty() ? aggregateInterface.execute(aggregateInput)
         : new StreamedAggregateEvaluator().execute(aggregateInput, aggregateInput.getStreamedRowLimit(), supported.contains(AggregateCapability.SAMPLING));
      if(!supported.contains(AggregateCapability.SAMPLING))
      {
         aggregateOutput.setSampled(false);
         aggregateOutput.setSamplePercent(null);
      }

      // todo, maybe, not real important? ValueBehaviorApplier.applyFieldBehaviors(ValueBehaviorApplier.Action.READ, QContext.getQInstance(), table, aggregateOutput.getResults(), null);
      //  issue being, the signature there... it takes a list of QRecords, which aren't what we have...
      //  do we want to ... idk, refactor all these behavior deals?  hmm... maybe a new interface/ for ones that do reads?  not sure.

      if(queryStat != null)
      {
         queryStat.setRecordCount(aggregateOutput.getResults().size());
         QueryStatManager.getInstance().add(queryStat);
      }

      return aggregateOutput;
   }



   /***************************************************************************
    * make sure field names in the aggregate and group by sections are valid.
    ***************************************************************************/
   private static void validateFieldNames(AggregateInput aggregateInput) throws QException
   {
      Set<String> inputFieldNames = getAggregateAndGroupByFieldNames(aggregateInput);

      if(CollectionUtils.nullSafeHasContents(inputFieldNames))
      {
         List<String> unrecognizedFieldNames = SelectionValidationHelper.getUnrecognizedFieldNames(aggregateInput, inputFieldNames);
         if(CollectionUtils.nullSafeHasContents(unrecognizedFieldNames))
         {
            throw (new QException("AggregateInput contained " + unrecognizedFieldNames.size() + " unrecognized field name" + StringUtils.plural(unrecognizedFieldNames) + ": " + StringUtils.join(",", unrecognizedFieldNames)));
         }
      }
   }



   /***************************************************************************
    * the field names used by the input's aggregates and group-bys.
    ***************************************************************************/
   private static Set<String> getAggregateAndGroupByFieldNames(AggregateInput aggregateInput)
   {
      Set<String> inputFieldNames = new LinkedHashSet<>();
      for(Aggregate aggregate : CollectionUtils.nonNullList(aggregateInput.getAggregates()))
      {
         CollectionUtils.addIfNotNull(inputFieldNames, aggregate.getFieldName());
         CollectionUtils.addIfNotNull(inputFieldNames, aggregate.getOtherFieldName());
      }

      for(GroupBy groupBy : CollectionUtils.nonNullList(aggregateInput.getGroupBys()))
      {
         CollectionUtils.addIfNotNull(inputFieldNames, groupBy.getFieldName());
      }
      addOrderByFields(aggregateInput.getFilter(), inputFieldNames);
      return (inputFieldNames);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void cancel()
   {
      ////////////////////////////////////////////////////////////////////////
      // read the volatile delegate once - cancel is called from other threads //
      ////////////////////////////////////////////////////////////////////////
      AggregateInterface delegate = aggregateInterface;
      if(delegate == null)
      {
         LOG.warn("aggregateInterface object was null when requested to cancel");
         return;
      }

      delegate.cancelAction();
   }



   /*******************************************************************************
    ** Order-only aggregate operands must receive the same field security checks.
    *******************************************************************************/
   private static void addOrderByFields(QQueryFilter filter, Set<String> fields)
   {
      if(filter == null)
      {
         return;
      }
      for(QFilterOrderBy order : CollectionUtils.nonNullList(filter.getOrderBys()))
      {
         if(order instanceof QFilterOrderByAggregate sort && sort.getAggregate() != null)
         {
            CollectionUtils.addIfNotNull(fields, sort.getAggregate().getFieldName());
            CollectionUtils.addIfNotNull(fields, sort.getAggregate().getOtherFieldName());
         }
         else if(order instanceof QFilterOrderByGroupBy sort && sort.getGroupBy() != null)
         {
            CollectionUtils.addIfNotNull(fields, sort.getGroupBy().getFieldName());
         }
      }
      for(QQueryFilter subFilter : CollectionUtils.nonNullList(filter.getSubFilters()))
      {
         addOrderByFields(subFilter, fields);
      }
   }
}
