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

package com.kingsrook.qqq.backend.module.mongodb.actions;


import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.actions.interfaces.AggregateInterface;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.ActionTimeoutHelper;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.Aggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateResult;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.GroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByAggregate;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.QFilterOrderByGroupBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.functions.FieldFunction;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.module.mongodb.fieldfunctions.MongoDBFieldFunctionAdapterInterface;
import com.kingsrook.qqq.backend.module.mongodb.model.metadata.MongoDBBackendMetaData;
import com.mongodb.client.AggregateIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.BsonField;
import org.bson.Document;
import org.bson.conversions.Bson;


/*******************************************************************************
 **
 *******************************************************************************/
public class MongoDBAggregateAction extends AbstractMongoDBAction implements AggregateInterface
{
   private static final QLogger LOG = QLogger.getLogger(MongoDBAggregateAction.class);



   /*******************************************************************************
    **
    *******************************************************************************/
   public AggregateOutput execute(AggregateInput aggregateInput) throws QException
   {
      if(aggregateInput.getQueryJoins() != null && !aggregateInput.getQueryJoins().isEmpty())
      {
         throw new QException("MongoDB explicit query joins are not supported");
      }

      MongoClientContainer mongoClientContainer = null;
      ActionTimeoutHelper  actionTimeoutHelper  = null;

      Long       queryStartTime = System.currentTimeMillis();
      List<Bson> queryToLog     = new ArrayList<>();

      try
      {
         AggregateOutput        aggregateOutput  = new AggregateOutput();
         QTableMetaData         table            = aggregateInput.getTable();
         String                 backendTableName = getBackendTableName(table);
         MongoDBBackendMetaData backend          = (MongoDBBackendMetaData) aggregateInput.getBackend();

         mongoClientContainer = openClient(backend, aggregateInput.getTransaction());
         MongoDatabase             database   = mongoClientContainer.getMongoClient().getDatabase(backend.getDatabaseName());
         MongoCollection<Document> collection = database.getCollection(backendTableName);

         QQueryFilter filter = aggregateInput.getFilter();

         Integer limit = aggregateInput.getLimit();
         if(limit != null && limit < 0)
         {
            throw new QException("Aggregate limit must not be negative: " + limit);
         }

         ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // set up & start an actionTimeoutHelper (note, internally it'll deal with the time being null or negative as meaning not to timeout) //
         ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         actionTimeoutHelper = new ActionTimeoutHelper(aggregateInput.getTimeoutSeconds(), TimeUnit.SECONDS, new TimeoutCanceller(mongoClientContainer));
         actionTimeoutHelper.start();

         ////////////////////////////////////////////////////////////////////////
         // Filter original documents before adding the group and sort stages. //
         ////////////////////////////////////////////////////////////////////////
         List<Bson> bsonList = makeFilterPipeline(table, backend, filter, mongoClientContainer);
         setQueryInQueryStat(new Document("pipeline", bsonList));
         queryToLog = bsonList;

         //////////////////////////////////////////////////////////////////////////////////////
         // if there are group-by fields, then we need to build a document with those fields //
         // not sure what the whole name, $name is, but, go go mongo                         //
         //////////////////////////////////////////////////////////////////////////////////////
         Document groupValueDocument = new Document();
         if(CollectionUtils.nullSafeHasContents(aggregateInput.getGroupBys()))
         {
            for(GroupBy groupBy : aggregateInput.getGroupBys())
            {
               QVirtualFieldMetaData virtualField = table.getVirtualField(groupBy.getFieldName());
               if(virtualField != null)
               {
                  FieldFunction fieldFunction = virtualField.getFieldFunction();
                  MongoDBFieldFunctionAdapterInterface adapter = backend.getFieldFunctionAdapter(fieldFunction.getFunctionTypeIdentifier());
                  if(adapter != null)
                  {
                     String fieldReference = getFieldReference(table, fieldFunction.getFieldName());
                     groupValueDocument.append(virtualField.getName(), adapter.getExpression(fieldReference, fieldFunction, fn -> getFieldReference(table, fn)));
                  }
               }
               else
               {
                  String name = getFieldBackendName(table.getField(groupBy.getFieldName()));
                  groupValueDocument.append(name, "$" + name);
               }
            }
         }

         ////////////////////////////////////////////////////////////////////
         // next build a list of accumulator fields - for aggregate values //
         ////////////////////////////////////////////////////////////////////
         List<BsonField> bsonFields = new ArrayList<>();
         for(Aggregate aggregate : aggregateInput.getAggregates())
         {
            bsonFields.add(makeAccumulator(table, backend, aggregate));
         }

         ////////////////////////////////////////////////////////////////////////////////////////////
         // if the order-bys refer to aggregates that were not selected, the group stage must still //
         // compute them (they are not copied into the results).                                    //
         ////////////////////////////////////////////////////////////////////////////////////////////
         if(filter != null)
         {
            Set<String> accumulatorNames = new HashSet<>();
            aggregateInput.getAggregates().forEach(aggregate -> accumulatorNames.add(getAggregateKey(aggregate)));

            for(QFilterOrderBy orderBy : CollectionUtils.nonNullList(filter.getOrderBys()))
            {
               if(orderBy instanceof QFilterOrderByAggregate orderByAggregate && accumulatorNames.add(getAggregateKey(orderByAggregate.getAggregate())))
               {
                  bsonFields.add(makeAccumulator(table, backend, orderByAggregate.getAggregate()));
               }
            }
         }

         ///////////////////////////////////////////////////////////////////////////////////
         // add the group-by fields and the aggregates in the group stage of the pipeline //
         ///////////////////////////////////////////////////////////////////////////////////
         bsonList.add(Aggregates.group(groupValueDocument, bsonFields));

         //////////////////////////////////////////////
         // if there are any order-bys, add them too //
         //////////////////////////////////////////////
         if(filter != null && CollectionUtils.nullSafeHasContents(filter.getOrderBys()))
         {
            Document sortValue = new Document();
            for(QFilterOrderBy orderBy : filter.getOrderBys())
            {
               String fieldName;
               if(orderBy instanceof QFilterOrderByAggregate orderByAggregate)
               {
                  fieldName = getAggregateKey(orderByAggregate.getAggregate());
               }
               else if(orderBy instanceof QFilterOrderByGroupBy orderByGroupBy)
               {
                  fieldName = getSelectedGroupKey(table, aggregateInput, orderByGroupBy.getGroupBy().getFieldName());
               }
               else
               {
                  /////////////////////////////////////////////////////////////////////////////
                  // a plain order-by must name a selected group-by: grouped results only    //
                  // have the group keys (under _id), not the source documents' fields.      //
                  /////////////////////////////////////////////////////////////////////////////
                  fieldName = getSelectedGroupKey(table, aggregateInput, orderBy.getFieldName());
               }

               sortValue.append(fieldName, orderBy.getIsAscending() ? 1 : -1);
            }

            bsonList.add(new Document("$sort", sortValue));
         }

         ///////////////////////////////////////////////////////////////////////////
         // a limit of zero means no results, so there's no need to query for any //
         ///////////////////////////////////////////////////////////////////////////
         if(limit != null && limit > 0)
         {
            bsonList.add(Aggregates.limit(limit));
         }

         ////////////////////////////////////////////////////////
         // todo - system property to control (like print-sql) //
         ////////////////////////////////////////////////////////
         // LOG.debug(bsonList.toString());

         ///////////////////////////
         // execute the aggregate //
         ///////////////////////////
         List<AggregateResult> results = new ArrayList<>();
         aggregateOutput.setResults(results);

         if(limit != null && limit == 0)
         {
            return (aggregateOutput);
         }

         AggregateIterable<Document> aggregates = collection.aggregate(mongoClientContainer.getMongoSession(), bsonList);

         /////////////////////
         // process results //
         /////////////////////
         for(Document document : aggregates)
         {
            /////////////////////////////////////////////////////////////////////////
            // once we've started getting results, go ahead and cancel the timeout //
            /////////////////////////////////////////////////////////////////////////
            actionTimeoutHelper.cancel();
            setQueryStatFirstResultTime();

            AggregateResult result = new AggregateResult();
            results.add(result);

            ////////////////////////////////////////////////////////////////
            // get group by values (if there are any) out of the document //
            ////////////////////////////////////////////////////////////////
            for(GroupBy groupBy : CollectionUtils.nonNullList(aggregateInput.getGroupBys()))
            {
               Document idDocument = (Document) document.get("_id");

               ///////////////////////////////////////////////////////////////////////////////////////////////
               // for virtual fields, the key in _id is the virtual field name;                             //
               // for regular fields, the key is the field's backend name (which may differ from the name). //
               ///////////////////////////////////////////////////////////////////////////////////////////////
               QVirtualFieldMetaData vf = table.getVirtualField(groupBy.getFieldName());
               String idKey;
               if(vf != null)
               {
                  idKey = vf.getName();
               }
               else
               {
                  idKey = getFieldBackendName(table.getField(groupBy.getFieldName()));
               }

               Object value = idDocument.get(idKey);
               result.withGroupByValue(groupBy, MongoDBValueConverter.toFieldType(groupBy.getType(), value));
            }

            //////////////////////////////////////////
            // get aggregate values out of document //
            //////////////////////////////////////////
            for(Aggregate aggregate : aggregateInput.getAggregates())
            {
               QFieldMetaData field = table.getFieldOrVirtualField(aggregate.getFieldName());

               ////////////////////////////////////////////////////////////////////////////////
               // an explicit type on the aggregate is always honored.  otherwise, default   //
               // to the field's type - except an average of integers is a decimal, and a    //
               // count of temporal or boolean values is a number.                           //
               ////////////////////////////////////////////////////////////////////////////////
               QFieldType fieldType = aggregate.getFieldType();
               if(fieldType == null)
               {
                  fieldType = field.getType();
                  if((fieldType == QFieldType.INTEGER || fieldType == QFieldType.LONG) && aggregate.getOperator() == AggregateOperator.AVG)
                  {
                     fieldType = QFieldType.DECIMAL;
                  }
                  else if((fieldType.isTemporal() || fieldType == QFieldType.BOOLEAN) && aggregate.getOperator() == AggregateOperator.COUNT)
                  {
                     fieldType = QFieldType.INTEGER;
                  }
               }

               Object value = document.get(getAggregateKey(aggregate));
               result.withAggregateValue(aggregate, MongoDBValueConverter.toFieldType(fieldType, value));
            }
         }

         return (aggregateOutput);
      }
      catch(Exception e)
      {
         if(actionTimeoutHelper != null && actionTimeoutHelper.getDidTimeout())
         {
            setQueryStatFirstResultTime();
            throw (new QUserFacingException("Aggregate timed out."));
         }

         /*
         /////////////////////////////////////////////////////////////////////////////////////
         // this was copied from RDBMS - not sure where/how/if it's being used there though //
         /////////////////////////////////////////////////////////////////////////////////////
         if(isCancelled)
         {
            throw (new QUserFacingException("Aggregate was cancelled."));
         }
         */

         LOG.warn("Error executing aggregate", e);
         throw new QException("Error executing aggregate", e);
      }
      finally
      {
         ////////////////////////////////////////////////////////////////////////////////
         // always cancel the timeout - e.g., when there were no results, or the       //
         // aggregate failed - so it can't fire later against a closed client.         //
         ////////////////////////////////////////////////////////////////////////////////
         if(actionTimeoutHelper != null)
         {
            actionTimeoutHelper.cancel();
         }

         logQuery(getBackendTableName(aggregateInput.getTable()), "aggregate", queryToLog, queryStartTime);

         if(mongoClientContainer != null)
         {
            mongoClientContainer.closeIfNeeded();
         }
      }
   }



   /*******************************************************************************
    ** name of the key for an aggregate's accumulator in the grouped documents.
    *******************************************************************************/
   private static String getAggregateKey(Aggregate aggregate)
   {
      return (aggregate.getFieldName() + "_" + aggregate.getOperator().toString().toLowerCase());
   }



   /*******************************************************************************
    ** build the group-stage accumulator for an aggregate.
    *******************************************************************************/
   private BsonField makeAccumulator(QTableMetaData table, MongoDBBackendMetaData backend, Aggregate aggregate) throws QException
   {
      String fieldName = getAggregateKey(aggregate);

      /////////////////////////////////////////////////////////////////////
      // determine the expression - for virtual fields, use the adapter //
      /////////////////////////////////////////////////////////////////////
      Object                expression;
      QVirtualFieldMetaData virtualField = table.getVirtualField(aggregate.getFieldName());
      if(virtualField != null)
      {
         FieldFunction                        fieldFunction = virtualField.getFieldFunction();
         MongoDBFieldFunctionAdapterInterface adapter       = backend.getFieldFunctionAdapter(fieldFunction.getFunctionTypeIdentifier());
         if(adapter != null)
         {
            String fieldReference = getFieldReference(table, fieldFunction.getFieldName());
            expression = adapter.getExpression(fieldReference, fieldFunction, fn -> getFieldReference(table, fn));
         }
         else
         {
            expression = "$" + virtualField.getName();
         }
      }
      else
      {
         expression = "$" + getFieldBackendName(table.getField(aggregate.getFieldName()));
      }

      return (switch(aggregate.getOperator())
      {
         case COUNT -> Accumulators.sum(fieldName, 1); // count... do a sum of 1's
         case COUNT_DISTINCT -> throw new QException("Count Distinct is not supported for MongoDB tables at this time.");
         case SUM -> Accumulators.sum(fieldName, expression);
         case MIN -> Accumulators.min(fieldName, expression);
         case MAX -> Accumulators.max(fieldName, expression);
         case AVG -> Accumulators.avg(fieldName, expression);
         default -> throw new QException("Aggregate operator is not supported by MongoDB: " + aggregate.getOperator());
      });
   }



   /*******************************************************************************
    ** get the sort key (under _id) for a field that must be one of the group-bys
    ** selected by the aggregate input.
    *******************************************************************************/
   private String getSelectedGroupKey(QTableMetaData table, AggregateInput aggregateInput, String fieldName) throws QException
   {
      boolean selected = CollectionUtils.nonNullList(aggregateInput.getGroupBys()).stream().anyMatch(groupBy -> fieldName != null && fieldName.equals(groupBy.getFieldName()));
      if(!selected)
      {
         throw new QException("Cannot order an aggregate by [" + fieldName + "], because it is not one of the selected group-by fields.");
      }

      QVirtualFieldMetaData virtualField = table.getVirtualField(fieldName);
      return ("_id." + (virtualField != null ? virtualField.getName() : getFieldBackendName(table.getField(fieldName))));
   }

}
