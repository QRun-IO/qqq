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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import java.io.Serializable;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.kingsrook.qqq.backend.core.actions.interfaces.UpdateInterface;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.RecordVersionCheck;
import com.kingsrook.qqq.backend.core.actions.tables.helpers.UpdateActionRecordSplitHelper;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instrumentation.StatementOperation;
import com.kingsrook.qqq.backend.core.instrumentation.StatementTimer;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateOutput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.JsonPathStorage;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.statusmessages.RecordVersionConflictError;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.ListingHash;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;


/*******************************************************************************
 ** Only the fields which exist in the record's values map will be updated.
 ** Note the difference between a field being in the value map, with a null value,
 ** vs. not being in the map.  If the field (its key) is in the value map, with a
 ** null value, then the field will be updated to NULL.  But if it's not in the
 ** map, then it'll be ignored.  This would be to do a PATCH type operation, vs a
 ** PUT.  See https://rapidapi.com/blog/put-vs-patch/
 *******************************************************************************/
public class RDBMSUpdateAction extends AbstractRDBMSAction implements UpdateInterface
{
   private static final QLogger LOG = QLogger.getLogger(RDBMSUpdateAction.class);
   private int statusCounter = 0;



   /*******************************************************************************
    ** Version predicates are applied by the same SQL statement that changes the row.
    *******************************************************************************/
   @Override
   public boolean supportsAtomicRecordVersions()
   {
      return (true);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public UpdateOutput execute(UpdateInput updateInput) throws QException
   {
      QTableMetaData table = updateInput.getTable();
      setBackendMetaData(updateInput.getBackend());

      UpdateActionRecordSplitHelper updateActionRecordSplitHelper = new UpdateActionRecordSplitHelper();
      updateActionRecordSplitHelper.init(updateInput);

      UpdateOutput rs = new UpdateOutput();
      rs.setRecords(updateActionRecordSplitHelper.getOutputRecords());

      if(!updateActionRecordSplitHelper.getHaveAnyWithoutErrors())
      {
         LOG.info("Exiting early - all records have some error.");
         return (rs);
      }

      try
      {
         Connection connection;
         boolean    needToCloseConnection = false;
         if(updateInput.getTransaction() != null && updateInput.getTransaction() instanceof RDBMSTransaction rdbmsTransaction)
         {
            connection = rdbmsTransaction.getConnection();
         }
         else
         {
            connection = getConnection(updateInput);
            needToCloseConnection = true;
         }

         try
         {
            /////////////////////////////////////////////////////////////////////////////////////////////
            // process each distinct list of fields being updated (e.g., each different SQL statement) //
            /////////////////////////////////////////////////////////////////////////////////////////////
            ListingHash<List<String>, QRecord> recordsByFieldBeingUpdated = updateActionRecordSplitHelper.getRecordsByFieldBeingUpdated();
            for(Map.Entry<List<String>, List<QRecord>> entry : recordsByFieldBeingUpdated.entrySet())
            {
               updateRecordsWithMatchingListOfFields(updateInput, connection, table, entry.getValue(), entry.getKey());
            }
            for(int i = 0; i < updateInput.getRecords().size(); i++)
            {
               rs.getRecords().get(i).setErrors(updateInput.getRecords().get(i).getErrors());
            }
         }
         finally
         {
            if(needToCloseConnection)
            {
               connection.close();
            }
         }

         return rs;
      }
      catch(Exception e)
      {
         // todo - how to communicate errors??? outputRecord.setErrors(new ArrayList<>(List.of(e)));
         throw new QException("Error executing update: " + e.getMessage(), e);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void updateRecordsWithMatchingListOfFields(UpdateInput updateInput, Connection connection, QTableMetaData table, List<QRecord> recordList, List<String> fieldsBeingUpdated) throws SQLException
   {
      if(fieldsBeingUpdated.isEmpty())
      {
         incrementStatus(updateInput, recordList.size());
         return;
      }

      if(updateInput.getExpectedVersions() != null && !updateInput.getExpectedVersions().isEmpty() && StringUtils.hasContent(table.getRecordVersionField()))
      {
         updateVersionedRecords(updateInput, connection, table, recordList, fieldsBeingUpdated);
         return;
      }

      ////////////////////////////////////////////////////////////////////////////////
      // check for an optimization - if all of the records have the same values for //
      // all fields being updated, just do 1 update, with an IN list on the ids.    //
      ////////////////////////////////////////////////////////////////////////////////
      boolean allAreTheSame = UpdateActionRecordSplitHelper.areAllValuesBeingUpdatedTheSame(updateInput, recordList, fieldsBeingUpdated);
      if(allAreTheSame)
      {
         updateRecordsWithMatchingValuesAndFields(updateInput, connection, table, recordList, fieldsBeingUpdated);
         return;
      }

      String sql = writeUpdateSQLPrefix(table, fieldsBeingUpdated) + " = ?";

      // todo sql customization? - let each table have custom sql and/or param list

      ////////////////////////////////////////////////////////
      // build the list of list of values, from the records //
      ////////////////////////////////////////////////////////
      List<List<Serializable>> values = new ArrayList<>();
      for(QRecord record : recordList)
      {
         if(CollectionUtils.nullSafeHasContents(record.getErrors()))
         {
            continue;
         }

         List<Serializable> rowValues = new ArrayList<>();
         values.add(rowValues);

         rowValues.addAll(updateValues(table, fieldsBeingUpdated, record));
         Serializable idValue = record.getValue(table.getPrimaryKeyField());
         idValue = scrubValue(table, table.getField(table.getPrimaryKeyField()), table.getField(table.getPrimaryKeyField()).getType(), idValue);
         rowValues.add(idValue);
      }

      if(values.isEmpty())
      {
         ////////////////////////////////////////////////////////////////////////////////
         // if all records had errors, so we didn't push any values, then return early //
         ////////////////////////////////////////////////////////////////////////////////
         return;
      }

      Long           mark           = System.currentTimeMillis();
      StatementTimer statementTimer = startStatementTimer(table.getName(), StatementOperation.UPDATE);

      ////////////////////////////////////////////////////////////////////////////////
      // let query manager do the batch updates - note that it will internally page //
      ////////////////////////////////////////////////////////////////////////////////
      try
      {
         getActionStrategy().executeBatchUpdate(connection, sql, values);
         statementTimer.succeeded(recordList.size());
         incrementStatus(updateInput, recordList.size());
      }
      finally
      {
         logSQL(sql, values, mark);
         statementTimer.finish(sql);
      }
   }

   /*******************************************************************************
    ** Preserve the ordinary column handling while making compare-and-write atomic.
    *******************************************************************************/
   private void updateVersionedRecords(UpdateInput input, Connection connection, QTableMetaData table, List<QRecord> records, List<String> fields) throws SQLException
   {
      Map<Object, Serializable> expected = com.kingsrook.qqq.backend.core.actions.tables.helpers.RecordVersionCheck.normalizedExpectedVersions(input);
      QFieldMetaData versionField = table.getField(table.getRecordVersionField());
      for(QRecord record : records)
      {
         if(CollectionUtils.nullSafeHasContents(record.getErrors()))
         {
            continue;
         }
         Serializable id = record.getValue(table.getPrimaryKeyField());
         List<Serializable> values = new ArrayList<>(updateValues(table, fields, record));
         values.add(scrubValue(table, table.getField(table.getPrimaryKeyField()), table.getField(table.getPrimaryKeyField()).getType(), id));
         String sql = writeUpdateSQLPrefix(table, fields) + " = ?";
         Object identity = com.kingsrook.qqq.backend.core.actions.tables.helpers.RecordVersionCheck.primaryKeyIdentity(table, id);
         boolean guarded = expected.containsKey(identity);
         if(guarded)
         {
            Serializable version = expected.get(identity);
            Serializable stored = version == null ? null : scrubValue(table, versionField, versionField.getType(), version);
            if(stored instanceof Instant instant)
            {
               ////////////////////////////////////////////////////////////////////////////////
               // a DATE_TIME version is compared as the instant it is: a parameter bound    //
               // the usual (zone-less) way is converted through the session's time zone     //
               // when the column has one, and then no row matches the version just read     //
               ////////////////////////////////////////////////////////////////////////////////
               sql += " AND " + getActionStrategy().getInstantEqualsExpression(fieldExpression(null, versionField), instant, (RDBMSBackendMetaData) input.getBackend(), values);
            }
            else
            {
               sql += " AND " + fieldExpression(null, versionField) + (version == null ? " IS NULL" : " = ?");
               if(version != null)
               {
                  values.add(stored);
               }
            }
         }
         int count = getActionStrategy().executeUpdateForRowCount(connection, sql, values.toArray());
         if(guarded && count == 0)
         {
            addVersionConflict(input, table, record);
         }
         incrementStatus(input, 1);
      }
   }



   /*******************************************************************************
    ** The guarded update matched no row: the record gets a version conflict that
    ** carries what the row holds now (its version, who changed it and when), as the
    ** check made before the statement does.  The row is read after the refusal; if
    ** it cannot be read (it is gone, or the read fails) the conflict carries nothing.
    *******************************************************************************/
   private void addVersionConflict(UpdateInput input, QTableMetaData table, QRecord record)
   {
      int errorsBefore = record.getErrors().size();
      try
      {
         QueryInput queryInput = new QueryInput();
         queryInput.setTransaction(input.getTransaction());
         queryInput.setTableName(input.getTableName());
         queryInput.setTableMetaData(table);
         queryInput.setInputSource(input.getInputSource());
         queryInput.setFilter(new QQueryFilter(new QFilterCriteria(table.getPrimaryKeyField(), QCriteriaOperator.EQUALS, record.getValue(table.getPrimaryKeyField()))));
         List<QRecord> rows = new QueryAction().execute(queryInput).getRecords();
         RecordVersionCheck.checkAtWrite(input, record, rows.isEmpty() ? null : rows.get(0));
      }
      catch(Exception e)
      {
         LOG.debug("Could not read the current version of a record after a version conflict", e);
      }

      if(record.getErrors().size() == errorsBefore)
      {
         record.addError(new RecordVersionConflictError(null, null, null, List.of()));
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private String writeUpdateSQLPrefix(QTableMetaData table, List<String> fieldsBeingUpdated)
   {
      String columns = JsonStorageValues.columns(fieldsBeingUpdated.stream().map(table::getField).toList()).stream()
         .map(field -> field.getBackendStorage() instanceof JsonPathStorage
            ? getActionStrategy().jsonMergeAssignment(escapeIdentifier(getColumnName(field)))
            : escapeIdentifier(getColumnName(field)) + " = ?")
         .collect(Collectors.joining(", "));

      String tableName = escapeIdentifier(getTableName(table));
      return ("UPDATE " + tableName
         + " SET " + columns
         + " WHERE " + escapeIdentifier(getColumnName(table.getField(table.getPrimaryKeyField()))) + " ");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void updateRecordsWithMatchingValuesAndFields(UpdateInput updateInput, Connection connection, QTableMetaData table, List<QRecord> recordList, List<String> fieldsBeingUpdated) throws SQLException
   {
      for(List<QRecord> page : CollectionUtils.getPages(recordList, getActionStrategy().getPageSize(updateInput)))
      {
         //////////////////////////////
         // skip records with errors //
         //////////////////////////////
         page = page.stream().filter(r -> CollectionUtils.nullSafeIsEmpty(r.getErrors())).collect(Collectors.toList());
         if(page.isEmpty())
         {
            continue;
         }

         String sql = writeUpdateSQLPrefix(table, fieldsBeingUpdated) + " IN (" + StringUtils.join(",", Collections.nCopies(page.size(), "?")) + ")";

         // todo sql customization? - let each table have custom sql and/or param list

         ////////////////////////////////////////////////////////////////
         // values in the update clause can come from the first record //
         ////////////////////////////////////////////////////////////////
         QRecord      record0 = page.get(0);
         List<Object> params  = new ArrayList<>();
         params.addAll(updateValues(table, fieldsBeingUpdated, record0));

         //////////////////////////////////////////////////////////////////////
         // values in the where clause (in list) are the id from each record //
         //////////////////////////////////////////////////////////////////////
         for(QRecord record : page)
         {
            Serializable idValue = record.getValue(table.getPrimaryKeyField());
            idValue = scrubValue(table, table.getField(table.getPrimaryKeyField()), table.getField(table.getPrimaryKeyField()).getType(), idValue);
            params.add(idValue);
         }

         Long           mark           = System.currentTimeMillis();
         StatementTimer statementTimer = startStatementTimer(table.getName(), StatementOperation.UPDATE);

         /////////////////////////////////////
         // let query manager do the update //
         /////////////////////////////////////
         try
         {
            getActionStrategy().executeUpdate(connection, sql, params);
            statementTimer.succeeded(page.size());
            incrementStatus(updateInput, page.size());
         }
         finally
         {
            logSQL(sql, params, mark);
            statementTimer.finish(sql);
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void incrementStatus(UpdateInput updateInput, int amount)
   {
      statusCounter += amount;
      updateInput.getAsyncJobCallback().updateStatusOnlyUpwards(statusCounter, updateInput.getRecords().size());
   }



   /*******************************************************************************
    ** Bind each physical column once; JSON merges include only submitted logical fields.
    *******************************************************************************/
   protected List<Serializable> updateValues(QTableMetaData table, List<String> fieldNames, QRecord record)
   {
      List<QFieldMetaData> fields = fieldNames.stream().map(table::getField).toList();
      List<Serializable> values = new ArrayList<>();
      for(QFieldMetaData field : JsonStorageValues.columns(fields))
      {
         if(field.getBackendStorage() instanceof JsonPathStorage storage)
         {
            values.add(JsonStorageValues.object(record, fields, storage.getColumnName()));
            values.add(JsonStorageValues.removedKeys(record, fields, storage.getColumnName()));
         }
         else
         {
            values.add(scrubValue(table, field, field.getType(), record.getValue(field.getName())));
         }
      }
      return (values);
   }

}
