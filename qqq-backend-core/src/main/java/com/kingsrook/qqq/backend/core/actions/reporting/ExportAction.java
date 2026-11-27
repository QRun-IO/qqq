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

package com.kingsrook.qqq.backend.core.actions.reporting;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import com.kingsrook.qqq.backend.core.actions.ActionHelper;
import com.kingsrook.qqq.backend.core.actions.async.AsyncJobManager;
import com.kingsrook.qqq.backend.core.actions.async.AsyncJobState;
import com.kingsrook.qqq.backend.core.actions.async.AsyncJobStatus;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionEnforcement;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QReportingException;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportOutput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.QueryHint;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.JoinsContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportView;
import com.kingsrook.qqq.backend.core.model.metadata.tables.ExposedJoin;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleInterface;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.SleepUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** Action to generate an export from a table
 **
 ** At this time (future may change?), this action starts a new thread to run
 ** the query in the backend module.  As records are produced by the query,
 ** they are put into a RecordPipe, which the ReportStreamer pulls from, to write
 ** to the report output stream.  This action will block until the query job
 ** is complete, and the final records have been consumed from the pipe, at which
 ** time the report outputStream can be closed.
 **
 *******************************************************************************/
public class ExportAction
{
   private static final QLogger LOG = QLogger.getLogger(ExportAction.class);

   private boolean preExecuteRan       = false;
   private Integer countFromPreExecute = null;

   private static final int TIMEOUT_AFTER_NO_RECORDS_MS = 10 * 60 * 1000;
   private static final int MAX_SLEEP_MS                = 1000;
   private static final int INIT_SLEEP_MS               = 10;



   /*******************************************************************************
    ** Validation logic, that will run before the action is executed -- ideally, if
    ** a caller is going to run the execution in a thread, they'd call this method
    ** first, in their thread, to catch any validation errors before they start
    ** the thread (which they may abandon).
    *******************************************************************************/
   public void preExecute(ExportInput exportInput) throws QException
   {
      if(CorePermissionEnforcer.checkTablePermissions(exportInput, TablePermissionSubType.READ))
      {
         PermissionsHelper.checkJoinedTableReadPermissions(exportInput, getQueryJoins(exportInput), exportInput.getQueryFilter());
      }
      if(CorePermissionEnforcer.shouldEnforceFieldAccess(exportInput))
      {
         FieldAccessHelper.assertSelectedFieldsAllowed(exportInput.getTableName(), getQueryJoins(exportInput), exportInput.getFieldNames());
         FieldAccessHelper.assertCriteriaAllowed(exportInput.getTableName(), getQueryJoins(exportInput), exportInput.getQueryFilter(), null, false);
      }
      QTableMetaData table = TableMetaDataPersonalizerAction.execute(exportInput);
      exportInput.setTableMetaData(table);

      ActionHelper.validateSession(exportInput);

      QBackendModuleDispatcher qBackendModuleDispatcher = new QBackendModuleDispatcher();
      QBackendModuleInterface  backendModule            = qBackendModuleDispatcher.getQBackendModule(exportInput.getBackend());

      ///////////////////////////////////
      // verify field names (if given) //
      ///////////////////////////////////
      if(CollectionUtils.nullSafeHasContents(exportInput.getFieldNames()))
      {
         Map<String, QTableMetaData> joinTableMap = getJoinTableMap(exportInput, table, getQueryJoins(exportInput));

         List<String> notFoundFieldNames     = new ArrayList<>();
         List<String> notQueryableFieldNames = new ArrayList<>();
         for(String fieldName : exportInput.getFieldNames())
         {
            try
            {
               QFieldMetaData fieldMetaData;
               if(fieldName.contains("."))
               {
                  String[] parts = fieldName.split("\\.", 2);
                  fieldMetaData = joinTableMap.get(parts[0]).getFieldOrVirtualField(parts[1]);
               }
               else
               {
                  fieldMetaData = table.getFieldOrVirtualField(fieldName);
               }

               if(fieldMetaData instanceof QVirtualFieldMetaData virtualFieldMetaData)
               {
                  if(!virtualFieldMetaData.getIsQuerySelectable())
                  {
                     notQueryableFieldNames.add(fieldName);
                  }
               }
            }
            catch(Exception e)
            {
               notFoundFieldNames.add(fieldName);
            }
         }

         if(!notFoundFieldNames.isEmpty() || !notQueryableFieldNames.isEmpty())
         {
            List<String> errorParts = new ArrayList<>();

            if(notFoundFieldNames.size() == 1)
            {
               errorParts.add("Field name " + notFoundFieldNames.get(0) + " was not found on the " + table.getLabel() + " table.");
            }
            else if(notFoundFieldNames.size() > 1)
            {
               errorParts.add("Fields names " + StringUtils.joinWithCommasAndAnd(notFoundFieldNames) + " were not found on the " + table.getLabel() + " table.");
            }

            if(notQueryableFieldNames.size() == 1)
            {
               errorParts.add("Field name " + notQueryableFieldNames.get(0) + " is not queryable on the " + table.getLabel() + " table.");
            }
            else if(notQueryableFieldNames.size() > 1)
            {
               errorParts.add("Fields names " + StringUtils.joinWithCommasAndAnd(notQueryableFieldNames) + " are not queryable on the " + table.getLabel() + " table.");
            }

            QBadRequestException badRequestException = new QBadRequestException(String.join(" ", errorParts));
            notFoundFieldNames.forEach(fieldName -> badRequestException.withFieldError("fieldNames", "Field name " + fieldName + " was not found on the " + table.getLabel() + " table."));
            notQueryableFieldNames.forEach(fieldName -> badRequestException.withFieldError("fieldNames", "Field name " + fieldName + " is not queryable on the " + table.getLabel() + " table."));
            throw (badRequestException);
         }
      }

      /////////////////////////////////////////////////////////////////////
      // the joins must be resolvable from the table, before the export  //
      // (which streams in another thread) starts                        //
      /////////////////////////////////////////////////////////////////////
      List<QueryJoin> queryJoins = getQueryJoins(exportInput);
      if(!queryJoins.isEmpty())
      {
         JoinsContext joinsContext;
         try
         {
            joinsContext = new JoinsContext(QContext.getQInstance(), exportInput.getTableName(), queryJoins, new QQueryFilter());
         }
         catch(QException e)
         {
            throw (new QBadRequestException("Unable to join the requested tables to the " + table.getLabel() + " table: " + e.getMessage(), e)
               .withFieldError("joins", e.getMessage()));
         }

         for(QueryJoin queryJoin : joinsContext.getQueryJoins())
         {
            if(queryJoin.getJoinMetaData() == null)
            {
               String message = "No join was found from the " + table.getLabel() + " table to " + queryJoin.getJoinTableOrItsAlias() + ".";
               throw (new QBadRequestException(message).withFieldError("joins", message));
            }
         }
      }

      if(exportInput.getInputSource() == QInputSource.USER)
      {
         PermissionsHelper.checkJoinedTableReadPermissions(exportInput, getQueryJoins(exportInput), exportInput.getQueryFilter());
      }

      ///////////////////////////////////////////////////////////////////////////////////////////////////////////
      // check if this report format has a max-rows limit -- if so, do a count to verify we're under the limit //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////
      ReportFormat reportFormat = exportInput.getReportDestination().getReportFormat();
      verifyCountUnderMax(exportInput, backendModule, reportFormat);

      preExecuteRan = true;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Map<String, QTableMetaData> getJoinTableMap(ExportInput exportInput, QTableMetaData table, List<QueryJoin> queryJoins) throws QException
   {
      Map<String, QTableMetaData> joinTableMap = new HashMap<>();
      for(ExposedJoin exposedJoin : CollectionUtils.nonNullList(table.getExposedJoins()))
      {
         QTableMetaData joinTable = TableMetaDataPersonalizerAction.execute(new ExportInput().withTableName(exposedJoin.getJoinTable()).withInputSource(exportInput.getInputSource()));
         joinTableMap.put(exposedJoin.getJoinTable(), joinTable);
      }

      ////////////////////////////////////////////////////////////////////////
      // and the tables of the query's joins, by their alias or table name //
      // (whether the joins can be made is checked separately)              //
      ////////////////////////////////////////////////////////////////////////
      for(QueryJoin queryJoin : CollectionUtils.nonNullList(queryJoins))
      {
         String name = queryJoin.getJoinTableOrItsAlias();
         if(name != null && !joinTableMap.containsKey(name) && QContext.getQInstance().getTable(queryJoin.getJoinTable()) != null)
         {
            QTableMetaData joinTable = TableMetaDataPersonalizerAction.execute(new ExportInput().withTableName(queryJoin.getJoinTable()).withInputSource(exportInput.getInputSource()));
            if(joinTable != null)
            {
               joinTableMap.put(name, joinTable);
            }
         }
      }
      return joinTableMap;
   }



   /*******************************************************************************
    ** Run the report.
    *******************************************************************************/
   public ExportOutput execute(ExportInput exportInput) throws QException
   {
      ////////////////////////////////////////////////////////////////////////////
      // when enforcing permissions: READ on the table, READ on joined tables,  //
      // and no filter / field reference to fields denied by a security lock.   //
      // The export's query (run below, in an async job) is told to enforce too //
      // so the same rules apply to the records it streams.                     //
      ////////////////////////////////////////////////////////////////////////////
      boolean enforce = false;
      if(exportInput.getTableName() != null && exportInput.getTable() != null)
      {
         enforce = CorePermissionEnforcer.checkTablePermissions(exportInput, TablePermissionSubType.READ);
         if(CorePermissionEnforcer.shouldEnforceFieldAccess(exportInput))
         {
            FieldAccessHelper.assertSelectedFieldsAllowed(exportInput.getTableName(), getQueryJoins(exportInput), exportInput.getFieldNames());
            FieldAccessHelper.assertCriteriaAllowed(exportInput.getTableName(), getQueryJoins(exportInput), exportInput.getQueryFilter(), null, false);
         }
      }

      QTableMetaData table = TableMetaDataPersonalizerAction.execute(exportInput, CorePermissionEnforcer.shouldEnforceFieldAccess(exportInput));
      exportInput.setTableMetaData(table);

      if(!preExecuteRan)
      {
         /////////////////////////////////////
         // ensure that pre-execute has ran //
         /////////////////////////////////////
         preExecute(exportInput);
      }

      QBackendModuleDispatcher qBackendModuleDispatcher = new QBackendModuleDispatcher();
      QBackendModuleInterface  backendModule            = qBackendModuleDispatcher.getQBackendModule(exportInput.getBackend());

      //////////////////////////
      // set up a query input //
      //////////////////////////
      QueryAction queryAction = new QueryAction();
      QueryInput  queryInput  = new QueryInput();
      queryInput.setTableName(exportInput.getTableName());
      queryInput.setFilter(exportInput.getQueryFilter() == null ? null : exportInput.getQueryFilter().clone());
      queryInput.setInputSource(exportInput.getInputSource());
      if(enforce)
      {
         queryInput.setPermissionEnforcement(PermissionEnforcement.ENFORCE);
      }
      else if(exportInput.getPermissionEnforcement() == PermissionEnforcement.SKIP)
      {
         queryInput.withPermissionBypass(exportInput.getPermissionBypassReason());
      }

      queryInput.setQueryJoins(getQueryJoins(exportInput));

      if(queryInput.getFilter() == null)
      {
         queryInput.setFilter(new QQueryFilter());
      }
      queryInput.getFilter().setLimit(getEffectiveLimit(exportInput));
      queryInput.setShouldTranslatePossibleValues(true);
      queryInput.withQueryHint(QueryHint.POTENTIALLY_LARGE_NUMBER_OF_RESULTS);
      queryInput.withQueryHint(QueryHint.MAY_USE_READ_ONLY_BACKEND);

      if(CollectionUtils.nullSafeHasContents(exportInput.getFieldNames()))
      {
         queryInput.withFieldNamesToInclude(new HashSet<>(exportInput.getFieldNames()));
      }

      if(exportInput.getInputSource() == QInputSource.USER)
      {
         PermissionsHelper.checkJoinedTableReadPermissions(queryInput, queryInput.getQueryJoins(), queryInput.getFilter());
      }

      /////////////////////////////////////////////////////////////////
      // tell this query that it needs to put its output into a pipe //
      /////////////////////////////////////////////////////////////////
      RecordPipe recordPipe = new BufferedRecordPipe(500);
      queryInput.setRecordPipe(recordPipe);

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // set up a report streamer, which will read rows from the pipe, and write formatted report rows to the output stream //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      ReportFormat            reportFormat   = exportInput.getReportDestination().getReportFormat();
      ExportStreamerInterface reportStreamer = reportFormat.newReportStreamer();
      List<QFieldMetaData>    fields         = getFields(exportInput);

      //////////////////////////////////////////////////////////
      // it seems we can pass a view with just a name in here //
      //////////////////////////////////////////////////////////
      List<QReportView> views = new ArrayList<>();
      views.add(new QReportView()
         .withName("export"));

      ExportOutput exportOutput;

      ////////////////////////////////////////////////////////////////////////
      // the streamer is closed (its resources released) whether the export  //
      // succeeds or fails - a close error never replaces the primary error. //
      ////////////////////////////////////////////////////////////////////////
      try
      {
         reportStreamer.preRun(exportInput.getReportDestination(), views);
         reportStreamer.start(exportInput, fields, "Sheet 1", views.get(0));

         //////////////////////////////////////////
         // run the query action as an async job //
         //////////////////////////////////////////
         ////////////////////////////////////////////////////////////////////////
         // the query job gets its own callback, so cancelling the job (e.g.,  //
         // when the export's parent job is cancelled) reaches the query.      //
         ////////////////////////////////////////////////////////////////////////
         AsyncJobManager asyncJobManager = new AsyncJobManager();
         String queryJobUUID = asyncJobManager.startJob("ReportAction>QueryAction", (status) ->
         {
            queryInput.setAsyncJobCallback(status);
            return (queryAction.execute(queryInput, "export"));
         });
         LOG.info("Started query job [" + queryJobUUID + "] for report");

         long recordCount     = 0;
         long reportStartTime = System.currentTimeMillis();

         try
         {
            recordCount = consumeQueryJob(exportInput, asyncJobManager, queryJobUUID, recordPipe, reportStreamer, fields);
         }
         catch(QException | RuntimeException | Error e)
         {
            ////////////////////////////////////////////////////////////////////////
            // if consuming fails (or is cancelled), stop the producer:  cancel   //
            // its job, and terminate the pipe so it can't block on a full pipe.  //
            ////////////////////////////////////////////////////////////////////////
            recordPipe.terminate();
            try
            {
               asyncJobManager.cancelJob(queryJobUUID);
            }
            catch(RuntimeException cancellationFailure)
            {
               e.addSuppressed(cancellationFailure);
            }
            throw (e);
         }

         long reportEndTime = System.currentTimeMillis();
         LOG.info((countFromPreExecute != null
            ? String.format("Processed %,d of %,d records", recordCount, countFromPreExecute)
            : String.format("Processed %,d records", recordCount))
            + String.format(" at end of report in %,d ms (%.2f records/second).", (reportEndTime - reportStartTime), 1000d * (recordCount / (.001d + (reportEndTime - reportStartTime)))));

         //////////////////////////////////////////////////////////////////
         // Critical:  we must close the stream here as our final action //
         //////////////////////////////////////////////////////////////////
         reportStreamer.finish();

         try
         {
            exportInput.getReportDestination().getReportOutputStream().close();
         }
         catch(Exception e)
         {
            throw (new QReportingException("Error completing report", e));
         }

         exportOutput = new ExportOutput();
         exportOutput.setRecordCount(recordCount);
      }
      catch(QException | RuntimeException | Error e)
      {
         ExportAction.closeStreamer(reportStreamer, e);
         throw (e);
      }
      ExportAction.closeStreamer(reportStreamer, null);

      return (exportOutput);
   }



   /*******************************************************************************
    ** Close an export streamer (see ExportStreamerInterface.close).  If the export
    ** already failed (primary != null), a close failure is attached to it as
    ** suppressed (and the primary error is what propagates); otherwise a close
    ** failure is thrown.
    *******************************************************************************/
   static void closeStreamer(ExportStreamerInterface streamer, Throwable primary) throws QReportingException
   {
      if(streamer == null)
      {
         return;
      }

      try
      {
         streamer.close();
      }
      catch(Exception e)
      {
         if(primary != null)
         {
            primary.addSuppressed(e);
            return;
         }
         throw (e instanceof QReportingException qre ? qre : new QReportingException("Error closing report streamer", e));
      }
   }



   /*******************************************************************************
    ** Consume the query job's records from the pipe into the streamer, until the
    ** job ends - failing if the job fails (rather than writing a truncated export
    ** as a success), or if the export's own (parent) job is cancelled.
    *******************************************************************************/
   private long consumeQueryJob(ExportInput exportInput, AsyncJobManager asyncJobManager, String queryJobUUID, RecordPipe recordPipe, ExportStreamerInterface reportStreamer, List<QFieldMetaData> fields) throws QException
   {
      AsyncJobState  queryJobState  = AsyncJobState.RUNNING;
      AsyncJobStatus asyncJobStatus = null;

      long recordCount           = 0;
      int  nextSleepMillis       = INIT_SLEEP_MS;
      long lastReceivedRecordsAt = System.currentTimeMillis();

      while(queryJobState.equals(AsyncJobState.RUNNING))
      {
         throwIfParentCancelled(exportInput);

         if(recordPipe.countAvailableRecords() == 0)
         {
            ///////////////////////////////////////////////////////////
            // if the pipe is empty, sleep to let the producer work. //
            // todo - smarter sleep?  like get notified vs. sleep?   //
            ///////////////////////////////////////////////////////////
            LOG.info("No records are available in the pipe. Sleeping [" + nextSleepMillis + "] ms to give producer a chance to work");
            SleepUtils.sleep(nextSleepMillis, TimeUnit.MILLISECONDS);
            nextSleepMillis = Math.min(nextSleepMillis * 2, MAX_SLEEP_MS);

            long timeSinceLastReceivedRecord = System.currentTimeMillis() - lastReceivedRecordsAt;
            if(timeSinceLastReceivedRecord > TIMEOUT_AFTER_NO_RECORDS_MS)
            {
               throw (new QReportingException("Query action appears to have stopped producing records (last record received " + timeSinceLastReceivedRecord + " ms ago)."));
            }
         }
         else
         {
            ////////////////////////////////////////////////////////////////////////////////////////////////////////
            // if the pipe has records, consume them.  reset the sleep timer so if we sleep again it'll be short. //
            ////////////////////////////////////////////////////////////////////////////////////////////////////////
            lastReceivedRecordsAt = System.currentTimeMillis();
            nextSleepMillis = INIT_SLEEP_MS;

            List<QRecord> records = recordPipe.consumeAvailableRecords();
            processRecords(reportStreamer, fields, records);
            recordCount += records.size();

            LOG.info(countFromPreExecute != null
               ? String.format("Processed %,d of %,d records so far", recordCount, countFromPreExecute)
               : String.format("Processed %,d records so far", recordCount));
         }

         ////////////////////////////////////
         // refresh the query job's status //
         ////////////////////////////////////
         Optional<AsyncJobStatus> optionalAsyncJobStatus = asyncJobManager.getJobStatus(queryJobUUID);
         if(optionalAsyncJobStatus.isEmpty())
         {
            /////////////////////////////////////////////////
            // todo - ... maybe some version of try-again? //
            /////////////////////////////////////////////////
            throw (new QException("Could not get status of report query job [" + queryJobUUID + "]"));
         }
         asyncJobStatus = optionalAsyncJobStatus.get();
         queryJobState = asyncJobStatus.getState();
      }

      LOG.info("Query job [" + queryJobUUID + "] for report completed with status: " + asyncJobStatus);

      ///////////////////////////////////////////////////////////////////////
      // a failed query must fail the export - not finish it as a success //
      ///////////////////////////////////////////////////////////////////////
      if(asyncJobStatus != null && AsyncJobState.ERROR.equals(asyncJobStatus.getState()))
      {
         throw (new QReportingException("Error running the query for the export", asyncJobStatus.getCaughtException()));
      }
      throwIfParentCancelled(exportInput);

      ///////////////////////////////////////////////////
      // send the final records to the report streamer //
      ///////////////////////////////////////////////////
      List<QRecord> records = recordPipe.consumeAvailableRecords();
      processRecords(reportStreamer, fields, records);
      recordCount += records.size();

      return (recordCount);
   }



   /*******************************************************************************
    ** If the export is running within a job that has been asked to cancel, stop.
    *******************************************************************************/
   private static void throwIfParentCancelled(AbstractActionInput input) throws QException
   {
      if(input.hasAsyncJobCallback() && input.getAsyncJobCallback().wasCancelRequested())
      {
         throw (new QUserFacingException("The export was cancelled."));
      }
   }



   /*******************************************************************************
    ** The limit for the export's query:  the query filter's own limit, narrowed
    ** by the export's limit (when given) - never discarded or widened by it.
    *******************************************************************************/
   static Integer getEffectiveLimit(ExportInput exportInput)
   {
      Integer filterLimit = exportInput.getQueryFilter() == null ? null : exportInput.getQueryFilter().getLimit();
      Integer exportLimit = exportInput.getLimit();
      if(filterLimit == null)
      {
         return (exportLimit);
      }
      if(exportLimit == null)
      {
         return (filterLimit);
      }
      return (Math.min(filterLimit, exportLimit));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void processRecords(ExportStreamerInterface reportStreamer, List<QFieldMetaData> fields, List<QRecord> records) throws QReportingException
   {
      for(QFieldMetaData field : fields)
      {
         if(field.getName().endsWith(":possibleValueLabel"))
         {
            String effectiveFieldName = field.getName().replace(":possibleValueLabel", "");
            for(QRecord record : records)
            {
               String displayValue = record.getDisplayValue(effectiveFieldName);
               record.setValue(field.getName(), displayValue);
            }
         }
      }

      reportStreamer.addRecords(records);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private List<QFieldMetaData> getFields(ExportInput exportInput) throws QException
   {
      QTableMetaData              table        = exportInput.getTable();
      Map<String, QTableMetaData> joinTableMap = getJoinTableMap(exportInput, table, getQueryJoins(exportInput));

      List<QFieldMetaData> fieldList;
      if(exportInput.getFieldNames() != null)
      {
         fieldList = new ArrayList<>();
         for(String fieldName : exportInput.getFieldNames())
         {
            if(fieldName.contains("."))
            {
               String[]       parts     = fieldName.split("\\.", 2);
               QTableMetaData joinTable = joinTableMap.get(parts[0]);
               QFieldMetaData field     = joinTable.getFieldOrVirtualField(parts[1]).clone();
               field.setName(fieldName);
               field.setLabel(joinTable.getLabel() + ": " + field.getLabel());
               fieldList.add(field);
            }
            else
            {
               fieldList.add(table.getFieldOrVirtualField(fieldName));
            }
         }
      }
      else
      {
         fieldList = new ArrayList<>(table.getFields().values());
      }

      List<QFieldMetaData> returnList = new ArrayList<>();
      for(QFieldMetaData field : fieldList)
      {
         /////////////////////////////////////////////////////////////////////////////////////////
         // skip heavy fields.  they aren't fetched, and we generally think we don't want them. //
         /////////////////////////////////////////////////////////////////////////////////////////
         if(field.getIsHeavy())
         {
            continue;
         }

         ///////////////////////////////////////////////////////////////////
         // skip sensitive fields, unless the input explicitly wants them //
         ///////////////////////////////////////////////////////////////////
         if(field.getIsSensitive() && !exportInput.getIncludeSensitiveFields())
         {
            continue;
         }

         ////////////////////////////////////////////////////////////////////////////
         // skip hidden fields for USER exports - the query omits their values, so //
         // they'd only be empty columns (whose headers still disclose the field). //
         ////////////////////////////////////////////////////////////////////////////
         if(field.getIsHidden() && QInputSource.USER.equals(exportInput.getInputSource()))
         {
            continue;
         }

         returnList.add(field);

         //////////////////////////////////////////
         // add fields for possible value labels //
         //////////////////////////////////////////
         if(StringUtils.hasContent(field.getPossibleValueSourceName())
            && (!(field instanceof QVirtualFieldMetaData virtualField) || virtualField.getShouldTranslatePossibleValues()))
         {
            returnList.add(new QFieldMetaData(field.getName() + ":possibleValueLabel", QFieldType.STRING).withLabel(field.getLabel() + " Name"));
         }
      }

      return (returnList);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void verifyCountUnderMax(ExportInput exportInput, QBackendModuleInterface backendModule, ReportFormat reportFormat) throws QException
   {
      if(reportFormat.getMaxCols() != null)
      {
         List<QFieldMetaData> fields = getFields(exportInput);
         if(fields.size() > reportFormat.getMaxCols())
         {
            throw (new QUserFacingException("The requested report would include more columns ("
               + String.format("%,d", fields.size()) + ") than the maximum allowed ("
               + String.format("%,d", reportFormat.getMaxCols()) + ") for the selected file format (" + reportFormat + ")."));
         }
      }

      if(reportFormat.getMaxRows() != null)
      {
         ///////////////////////////////////////////////////////////////////////
         // the sheet's title and header rows use some of its maximum rows   //
         ///////////////////////////////////////////////////////////////////////
         int layoutRows  = (StringUtils.hasContent(exportInput.getTitleRow()) ? 1 : 0) + (exportInput.getIncludeHeaderRow() ? 1 : 0);
         int maxDataRows = reportFormat.getMaxRows() - layoutRows;

         Integer effectiveLimit = getEffectiveLimit(exportInput);
         if(effectiveLimit == null || effectiveLimit > maxDataRows)
         {
            //////////////////////////////////////////////////////////////////////////
            // count as the export's query will read:  through CountAction, with   //
            // the export's input source (so USER row policy applies) and joins -  //
            // then apply the query's skip & limit (count ignores them).           //
            //////////////////////////////////////////////////////////////////////////
            CountInput countInput = new CountInput();
            countInput.setTableName(exportInput.getTableName());
            countInput.setFilter(exportInput.getQueryFilter() == null ? null : exportInput.getQueryFilter().clone());
            countInput.setInputSource(exportInput.getInputSource());
            countInput.setQueryJoins(getQueryJoins(exportInput));
            if(exportInput.getPermissionEnforcement() == PermissionEnforcement.SKIP)
            {
               countInput.withPermissionBypass(exportInput.getPermissionBypassReason());
            }
            CountOutput countOutput = new CountAction().execute(countInput);

            int count = Objects.requireNonNullElse(countOutput.getCount(), 0);
            Integer skip = exportInput.getQueryFilter() == null ? null : exportInput.getQueryFilter().getSkip();
            if(skip != null && skip > 0)
            {
               count = Math.max(0, count - skip);
            }
            if(effectiveLimit != null)
            {
               count = Math.min(count, effectiveLimit);
            }

            countFromPreExecute = count;
            if(countFromPreExecute > maxDataRows)
            {
               throw (new QUserFacingException("The requested report would include more rows ("
                  + String.format("%,d", countFromPreExecute) + ") than the maximum allowed ("
                  + String.format("%,d", maxDataRows) + ") for the selected file format (" + reportFormat + ")."));
            }
         }
      }
   }



   /*******************************************************************************
    ** Resolve selected joins consistently for authorization and query execution.
    *******************************************************************************/
   private List<QueryJoin> getQueryJoins(ExportInput exportInput)
   {
      List<QueryJoin>        queryJoins     = new ArrayList<>();
      Map<String, QueryJoin> addedJoinNames = new HashMap<>();

      ///////////////////////////////////////////////////////////
      // start with the joins the caller gave (as in a query) //
      ///////////////////////////////////////////////////////////
      for(QueryJoin queryJoin : CollectionUtils.nonNullList(exportInput.getQueryJoins()))
      {
         queryJoins.add(queryJoin);
         addedJoinNames.put(queryJoin.getJoinTableOrItsAlias(), queryJoin);
      }

      if(CollectionUtils.nullSafeHasContents(exportInput.getFieldNames()))
      {
         /////////////////////////////////////////////////////////////////////////////////////////////
         // make sure that any tables being selected from are included as (LEFT) joins in the query //
         // (and that a given join whose fields are exported is selected)                           //
         /////////////////////////////////////////////////////////////////////////////////////////////
         for(String fieldName : exportInput.getFieldNames())
         {
            if(fieldName.contains("."))
            {
               String[] parts         = fieldName.split("\\.", 2);
               String   joinTableName = parts[0];
               if(addedJoinNames.containsKey(joinTableName))
               {
                  addedJoinNames.get(joinTableName).setSelect(true);
               }
               else
               {
                  QueryJoin queryJoin = new QueryJoin(joinTableName).withType(QueryJoin.Type.LEFT).withSelect(true);
                  queryJoins.add(queryJoin);
                  addedJoinNames.put(joinTableName, queryJoin);
               }
            }
         }
      }

      return queryJoins;
   }
}
