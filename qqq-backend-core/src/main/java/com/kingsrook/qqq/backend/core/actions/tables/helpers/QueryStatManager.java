/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QMetaDataVariableInterpreter;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStat;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStatCriteriaField;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStatJoinTable;
import com.kingsrook.qqq.backend.core.model.querystats.QueryStatOrderByField;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.tables.QQQTableTableManager;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.PrefixedDefaultThreadFactory;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import org.apache.logging.log4j.Level;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Singleton, which starts a thread, to store query stats into a table.
 **
 ** Supports these systemProperties or ENV_VARS:
 ** qqq.queryStatManager.enabled / QQQ_QUERY_STAT_MANAGER_ENABLED
 ** qqq.queryStatManager.minMillisToStore / QQQ_QUERY_STAT_MANAGER_MIN_MILLIS_TO_STORE
 ** qqq.queryStatManager.jobPeriodSeconds / QQQ_QUERY_STAT_MANAGER_JOB_PERIOD_SECONDS
 ** qqq.queryStatManager.jobInitialDelay / QQQ_QUERY_STAT_MANAGER_JOB_INITIAL_DELAY
 *******************************************************************************/
public class QueryStatManager
{
   private static final QLogger LOG = QLogger.getLogger(QueryStatManager.class);

   private static QueryStatManager queryStatManager = null;

   private QInstance          qInstance;
   private Supplier<QSession> sessionSupplier;

   private final ThreadLocal<Boolean> storingStats = new ThreadLocal<>();
   private final ReentrantLock        flushLock    = new ReentrantLock();
   private long                       generation;

   private boolean         active     = false;
   private List<QueryStat> queryStats = new ArrayList<>();

   private ScheduledExecutorService executorService;

   private int jobPeriodSeconds = 60;
   private int jobInitialDelay  = 60;
   private int minMillisToStore = 0;

   private Level emptyActionStackLogLevel = Level.OFF;

   private List<QueryStatConsumerInterface> queryStatConsumers = new ArrayList<>();


   /*******************************************************************************
    ** Singleton constructor
    *******************************************************************************/
   private QueryStatManager()
   {

   }



   /*******************************************************************************
    ** Singleton accessor
    *******************************************************************************/
   public static synchronized QueryStatManager getInstance()
   {
      if(queryStatManager == null)
      {
         queryStatManager = new QueryStatManager();

         QMetaDataVariableInterpreter interpreter = new QMetaDataVariableInterpreter();

         Integer propertyMinMillisToStore = interpreter.getIntegerFromPropertyOrEnvironment("qqq.queryStatManager.minMillisToStore", "QQQ_QUERY_STAT_MANAGER_MIN_MILLIS_TO_STORE", null);
         if(propertyMinMillisToStore != null)
         {
            queryStatManager.setMinMillisToStore(propertyMinMillisToStore);
         }

         Integer propertyJobPeriodSeconds = interpreter.getIntegerFromPropertyOrEnvironment("qqq.queryStatManager.jobPeriodSeconds", "QQQ_QUERY_STAT_MANAGER_JOB_PERIOD_SECONDS", null);
         if(propertyJobPeriodSeconds != null)
         {
            queryStatManager.setJobPeriodSeconds(propertyJobPeriodSeconds);
         }

         Integer propertyJobInitialDelay = interpreter.getIntegerFromPropertyOrEnvironment("qqq.queryStatManager.jobInitialDelay", "QQQ_QUERY_STAT_MANAGER_JOB_INITIAL_DELAY", null);
         if(propertyJobInitialDelay != null)
         {
            queryStatManager.setJobInitialDelay(propertyJobInitialDelay);
         }

      }
      return (queryStatManager);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static QueryStat newQueryStat(QBackendMetaData backend, QTableMetaData table, QQueryFilter filter, String backendActionName)
   {
      QueryStat queryStat = null;

      if(table.isCapabilityEnabled(backend, Capability.QUERY_STATS))
      {
         queryStat = new QueryStat();
         queryStat.setTableName(table.getName());
         queryStat.setQueryFilter(Objects.requireNonNullElse(filter, new QQueryFilter()));
         queryStat.setStartTimestamp(Instant.now());
         queryStat.setBackendAction(backendActionName);
      }

      return (queryStat);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void start(QInstance qInstance, Supplier<QSession> sessionSupplier)
   {
      flushLock.lock();
      try
      {
         stop();
         if(!isEnabled())
         {
            LOG.info("Not starting QueryStatManager per settings.");
            return;
         }

         LOG.info("Starting QueryStatManager");
         synchronized(this)
         {
            this.qInstance = qInstance;
            this.sessionSupplier = sessionSupplier;
            active = true;
         }
         executorService = Executors.newSingleThreadScheduledExecutor(new PrefixedDefaultThreadFactory(this));
         executorService.scheduleAtFixedRate(new QueryStatManagerInsertJob(), jobInitialDelay, jobPeriodSeconds, TimeUnit.SECONDS);
      }
      finally
      {
         flushLock.unlock();
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isEnabled()
   {
      return new QMetaDataVariableInterpreter().getBooleanFromPropertyOrEnvironment("qqq.queryStatManager.enabled", "QQQ_QUERY_STAT_MANAGER_ENABLED", true);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void stop()
   {
      flushLock.lock();
      try
      {
         synchronized(this)
         {
            active = false;
            generation++;
            queryStats.clear();
         }
         if(executorService != null)
         {
            executorService.shutdownNow();
            executorService = null;
         }
      }
      finally
      {
         flushLock.unlock();
      }
   }



   /*******************************************************************************
    ** Query stats are readable by holders of queryStat.read, so they must never
    ** carry a usable session credential.  Store a domain-separated SHA-256 digest
    ** of the session UUID instead:  stats from one session still correlate, but the
    ** stored value cannot be replayed as (or reversed into) a session id.  The
    ** digest is truncated to 128 bits so it fits the existing 36-char column.
    *******************************************************************************/
   static String hashSessionId(String sessionUuid)
   {
      if(sessionUuid == null)
      {
         return (null);
      }

      try
      {
         byte[] digest = MessageDigest.getInstance("SHA-256")
            .digest(("qqq.queryStat.session.v1:" + sessionUuid).getBytes(StandardCharsets.UTF_8));
         return (HexFormat.of().formatHex(digest, 0, 16));
      }
      catch(NoSuchAlgorithmException e)
      {
         return (null);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void add(QueryStat queryStat)
   {
      try
      {
         long collectedGeneration;
         synchronized(this)
         {
            if(queryStat == null || !active || QContext.getQInstance() != qInstance || Boolean.TRUE.equals(storingStats.get()))
            {
               return;
            }
            collectedGeneration = generation;
         }

         ////////////////////////////////////////////////////////////////////////////////////////
         // set fields that we need to capture now (rather than when the thread to store runs) //
         ////////////////////////////////////////////////////////////////////////////////////////
         if(queryStat.getFirstResultTimestamp() == null)
         {
            queryStat.setFirstResultTimestamp(Instant.now());
         }

         if(queryStat.getStartTimestamp() != null && queryStat.getFirstResultTimestamp() != null && queryStat.getFirstResultMillis() == null)
         {
            long millis = queryStat.getFirstResultTimestamp().toEpochMilli() - queryStat.getStartTimestamp().toEpochMilli();
            queryStat.setFirstResultMillis((int) millis);
         }

         if(queryStat.getSessionId() == null && QContext.getQSession() != null)
         {
            queryStat.setSessionId(hashSessionId(QContext.getQSession().getUuid()));
         }

         if(queryStat.getAction() == null)
         {
            if(QContext.getActionStack() != null && !QContext.getActionStack().isEmpty())
            {
               queryStat.setAction(QContext.getActionStack().peek().getActionIdentity());
            }
            else
            {
               if(!Objects.equals(emptyActionStackLogLevel, Level.OFF))
               {
                  boolean   expected = false;
                  Exception e        = new Exception("Unexpected empty action stack");
                  for(StackTraceElement stackTraceElement : e.getStackTrace())
                  {
                     String className = stackTraceElement.getClassName();
                     if(className.contains(QueryStatManagerInsertJob.class.getName()))
                     {
                        expected = true;
                        break;
                     }
                  }

                  if(!expected)
                  {
                     LOG.log(emptyActionStackLogLevel, e);
                  }
               }
            }
         }

         ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // send the query stat through any consumers that exist                                                                       //
         // note we do that regardless of the minMillisToStore - which only applies to this class's own storage of query stat records. //
         ////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         if(CollectionUtils.nullSafeHasContents(queryStatConsumers))
         {
            processConsumers(queryStat);
         }

         if(queryStat.getFirstResultMillis() != null && queryStat.getFirstResultMillis() < minMillisToStore)
         {
            //////////////////////////////////////////////////////////////
            // discard this record if it's under the min millis setting //
            //////////////////////////////////////////////////////////////
            return;
         }

         synchronized(this)
         {
            if(active && generation == collectedGeneration)
            {
               queryStats.add(queryStat);
            }
         }
      }
      catch(Exception e)
      {
         LOG.debug("Error adding query stat", e);
      }
   }



   /***************************************************************************
    * send the query stat through any consumers that we have.
    ***************************************************************************/
   private void processConsumers(QueryStat queryStat)
   {
      for(QueryStatConsumerInterface queryStatConsumer : queryStatConsumers)
      {
         try
         {
            queryStatConsumer.accept(queryStat);
         }
         catch(Exception e)
         {
            LOG.warn("Error processing query stat consumer", e, logPair("consumerClass", queryStatConsumer.getClass().getName()));
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private synchronized List<QueryStat> getListAndReset()
   {
      if(queryStats.isEmpty())
      {
         return Collections.emptyList();
      }

      List<QueryStat> returnList = queryStats;
      queryStats = new ArrayList<>();
      return (returnList);
   }



   /*******************************************************************************
    ** force stats to be stored right now (rather than letting the scheduled job do it)
    *******************************************************************************/
   public void storeStatsNow()
   {
      QueryStatManagerInsertJob job;
      flushLock.lock();
      try
      {
         job = new QueryStatManagerInsertJob();
      }
      finally
      {
         flushLock.unlock();
      }
      job.run();
   }



   /*******************************************************************************
    ** Runnable that gets scheduled to periodically reset and store the list of collected stats
    *******************************************************************************/
   private class QueryStatManagerInsertJob implements Runnable
   {
      private static final QLogger LOG = QLogger.getLogger(QueryStatManagerInsertJob.class);

      private final long               jobGeneration      = generation;
      private final QInstance          jobInstance        = qInstance;
      private final Supplier<QSession> jobSessionSupplier = sessionSupplier;



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void run()
      {
         if(Boolean.TRUE.equals(storingStats.get()))
         {
            return;
         }
         try
         {
            flushLock.lockInterruptibly();
            try
            {
               if(active && jobGeneration == generation)
               {
                  store();
               }
            }
            finally
            {
               flushLock.unlock();
            }
         }
         catch(InterruptedException e)
         {
            Thread.currentThread().interrupt();
         }
      }



      /*******************************************************************************
       ** Keep both caller context and collection suppression scoped to this flush.
       *******************************************************************************/
      private void store()
      {
         CapturedContext           callerContext = QContext.capture();
         Map<String, Serializable> callerObjects = QContext.getObjects();
         storingStats.set(true);
         try
         {
            QContext.setObjects(null);

            /////////////////////////////////////////////////////////////////////////////////////
            // every time we re-run, check if we've been turned off - if so, stop the service. //
            /////////////////////////////////////////////////////////////////////////////////////
            if(!isEnabled())
            {
               LOG.info("Stopping QueryStatManager.");
               stop();
               return;
            }

            QContext.init(jobInstance, jobSessionSupplier.get());
            if(!active || jobGeneration != generation)
            {
               return;
            }

            List<QueryStat> list = getListAndReset();

            LOG.info(logPair("queryStatListSize", list.size()));

            if(list.isEmpty())
            {
               return;
            }

            ////////////////////////////////////
            // prime the entities for storing //
            ////////////////////////////////////
            List<QRecord> queryStatQRecordsToInsert = new ArrayList<>();
            for(QueryStat queryStat : list)
            {
               try
               {
                  //////////////////////
                  // set the table id //
                  //////////////////////
                  Integer qqqTableId = QQQTableTableManager.getQQQTableId(jobInstance, queryStat.getTableName());
                  queryStat.setQqqTableId(qqqTableId);

                  //////////////////////////////
                  // build join-table records //
                  //////////////////////////////
                  if(CollectionUtils.nullSafeHasContents(queryStat.getJoinTableNames()))
                  {
                     List<QueryStatJoinTable> queryStatJoinTableList = new ArrayList<>();
                     for(String joinTableName : queryStat.getJoinTableNames())
                     {
                        queryStatJoinTableList.add(new QueryStatJoinTable().withQqqTableId(QQQTableTableManager.getQQQTableId(jobInstance, joinTableName)));
                     }
                     queryStat.setQueryStatJoinTableList(queryStatJoinTableList);
                  }

                  ////////////////////////////
                  // build criteria records //
                  ////////////////////////////
                  if(queryStat.getQueryFilter() != null && queryStat.getQueryFilter().hasAnyCriteria())
                  {
                     List<QueryStatCriteriaField> queryStatCriteriaFieldList = new ArrayList<>();
                     processCriteriaFromFilter(qqqTableId, queryStatCriteriaFieldList, queryStat.getQueryFilter());
                     queryStat.setQueryStatCriteriaFieldList(queryStatCriteriaFieldList);
                  }

                  if(CollectionUtils.nullSafeHasContents(queryStat.getQueryFilter().getOrderBys()))
                  {
                     List<QueryStatOrderByField> queryStatOrderByFieldList = new ArrayList<>();
                     processOrderByFromFilter(qqqTableId, queryStatOrderByFieldList, queryStat.getQueryFilter());
                     queryStat.setQueryStatOrderByFieldList(queryStatOrderByFieldList);
                  }

                  queryStatQRecordsToInsert.add(queryStat.toQRecord());
               }
               catch(Exception e)
               {
                  //////////////////////
                  // skip this record //
                  //////////////////////
                  LOG.warn("Error priming a query stat for storing", e);
               }
            }

            try
            {
               if(!active || jobGeneration != generation)
               {
                  return;
               }
               InsertInput insertInput = new InsertInput();
               insertInput.setTableName(QueryStat.TABLE_NAME);
               insertInput.setRecords(queryStatQRecordsToInsert);
               insertInput.withPermissionBypass("query statistics bookkeeping (queryStat.read guards reading them, not writing)");
               new InsertAction().execute(insertInput);
            }
            catch(Exception e)
            {
               LOG.error("Error inserting query stats", e);
            }
         }
         catch(Exception e)
         {
            LOG.warn("Error storing query stats", e);
         }
         finally
         {
            storingStats.remove();
            QContext.clear();
            if(callerObjects != null)
            {
               QContext.setObjects(callerObjects);
            }
            if(callerContext.qInstance() != null || callerContext.qSession() != null || callerContext.qBackendTransaction() != null || callerContext.actionStack() != null)
            {
               QContext.init(callerContext);
            }
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      private void processCriteriaFromFilter(Integer qqqTableId, List<QueryStatCriteriaField> queryStatCriteriaFieldList, QQueryFilter queryFilter) throws QException
      {
         for(QFilterCriteria criteria : CollectionUtils.nonNullList(queryFilter.getCriteria()))
         {
            String                 fieldName              = criteria.getFieldName();
            QueryStatCriteriaField queryStatCriteriaField = new QueryStatCriteriaField();
            queryStatCriteriaField.setOperator(String.valueOf(criteria.getOperator()));

            if(criteria.getValues() != null)
            {
               queryStatCriteriaField.setValues(StringUtils.join(",", criteria.getValues()));
            }

            if(fieldName.contains("."))
            {
               String[] parts = fieldName.split("\\.");
               if(parts.length > 1)
               {
                  queryStatCriteriaField.setQqqTableId(QQQTableTableManager.getQQQTableId(jobInstance, parts[0]));
                  queryStatCriteriaField.setName(parts[1]);
               }
            }
            else
            {
               queryStatCriteriaField.setQqqTableId(qqqTableId);
               queryStatCriteriaField.setName(fieldName);
            }

            queryStatCriteriaFieldList.add(queryStatCriteriaField);
         }

         for(QQueryFilter subFilter : CollectionUtils.nonNullList(queryFilter.getSubFilters()))
         {
            processCriteriaFromFilter(qqqTableId, queryStatCriteriaFieldList, subFilter);
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      private void processOrderByFromFilter(Integer qqqTableId, List<QueryStatOrderByField> queryStatOrderByFieldList, QQueryFilter queryFilter) throws QException
      {
         for(QFilterOrderBy orderBy : CollectionUtils.nonNullList(queryFilter.getOrderBys()))
         {
            String                fieldName             = orderBy.getFieldName();
            QueryStatOrderByField queryStatOrderByField = new QueryStatOrderByField();

            if(fieldName != null)
            {
               if(fieldName.contains("."))
               {
                  String[] parts = fieldName.split("\\.");
                  if(parts.length > 1)
                  {
                     queryStatOrderByField.setQqqTableId(QQQTableTableManager.getQQQTableId(jobInstance, parts[0]));
                     queryStatOrderByField.setName(parts[1]);
                  }
               }
               else
               {
                  queryStatOrderByField.setQqqTableId(qqqTableId);
                  queryStatOrderByField.setName(fieldName);
               }

               queryStatOrderByFieldList.add(queryStatOrderByField);
            }
         }
      }
   }



   /*******************************************************************************
    ** Getter for jobPeriodSeconds
    *******************************************************************************/
   public int getJobPeriodSeconds()
   {
      return (this.jobPeriodSeconds);
   }



   /*******************************************************************************
    ** Setter for jobPeriodSeconds
    *******************************************************************************/
   public void setJobPeriodSeconds(int jobPeriodSeconds)
   {
      this.jobPeriodSeconds = jobPeriodSeconds;
   }



   /*******************************************************************************
    ** Fluent setter for jobPeriodSeconds
    *******************************************************************************/
   public QueryStatManager withJobPeriodSeconds(int jobPeriodSeconds)
   {
      this.jobPeriodSeconds = jobPeriodSeconds;
      return (this);
   }



   /*******************************************************************************
    ** Getter for jobInitialDelay
    *******************************************************************************/
   public int getJobInitialDelay()
   {
      return (this.jobInitialDelay);
   }



   /*******************************************************************************
    ** Setter for jobInitialDelay
    *******************************************************************************/
   public void setJobInitialDelay(int jobInitialDelay)
   {
      this.jobInitialDelay = jobInitialDelay;
   }



   /*******************************************************************************
    ** Fluent setter for jobInitialDelay
    *******************************************************************************/
   public QueryStatManager withJobInitialDelay(int jobInitialDelay)
   {
      this.jobInitialDelay = jobInitialDelay;
      return (this);
   }



   /*******************************************************************************
    ** Getter for minMillisToStore
    *******************************************************************************/
   public int getMinMillisToStore()
   {
      return (this.minMillisToStore);
   }



   /*******************************************************************************
    ** Setter for minMillisToStore
    *******************************************************************************/
   public void setMinMillisToStore(int minMillisToStore)
   {
      this.minMillisToStore = minMillisToStore;
   }



   /*******************************************************************************
    ** Fluent setter for minMillisToStore
    *******************************************************************************/
   public QueryStatManager withMinMillisToStore(int minMillisToStore)
   {
      this.minMillisToStore = minMillisToStore;
      return (this);
   }


   /***************************************************************************
    * package-private accessor to current list of query stats.
    * originally adding for tests to access.
    ***************************************************************************/
   List<QueryStat> getQueryStats()
   {
      return (queryStats);
   }


   /*******************************************************************************
    * Getter for queryStatConsumers
    * @see #withQueryStatConsumers(List)
    *******************************************************************************/
   public List<QueryStatConsumerInterface> getQueryStatConsumers()
   {
      return (this.queryStatConsumers);
   }



   /*******************************************************************************
    * Setter for queryStatConsumers
    * @see #withQueryStatConsumers(List)
    *******************************************************************************/
   public void setQueryStatConsumers(List<QueryStatConsumerInterface> queryStatConsumers)
   {
      this.queryStatConsumers = queryStatConsumers;
   }



   /*******************************************************************************
    * Fluent setter for queryStatConsumers
    *
    * @param queryStatConsumers
    * List of instances of QueryStateConsumerInterface - e.g., classes that want to
    * be invoked when a query stat object is being added to the manager here (e.g.,
    * after its query is complete).
    * @return this
    *******************************************************************************/
   public QueryStatManager withQueryStatConsumers(List<QueryStatConsumerInterface> queryStatConsumers)
   {
      this.queryStatConsumers = queryStatConsumers;
      return (this);
   }



   /***************************************************************************
    * add one query stat consumer to the list.
    * @see #withQueryStatConsumers(List)
    ***************************************************************************/
   public void addQueryStatConsumer(QueryStatConsumerInterface queryStatConsumer)
   {
      if(this.queryStatConsumers == null)
      {
         this.queryStatConsumers = new ArrayList<>();
      }
      this.queryStatConsumers.add(queryStatConsumer);
   }



   /*******************************************************************************
    * Getter for emptyActionStackLogLevel
    * @see #withEmptyActionStackLogLevel(Level)
    *******************************************************************************/
   public Level getEmptyActionStackLogLevel()
   {
      return (this.emptyActionStackLogLevel);
   }



   /*******************************************************************************
    * Setter for emptyActionStackLogLevel
    * @see #withEmptyActionStackLogLevel(Level)
    *******************************************************************************/
   public void setEmptyActionStackLogLevel(Level emptyActionStackLogLevel)
   {
      this.emptyActionStackLogLevel = emptyActionStackLogLevel;
   }



   /*******************************************************************************
    * Fluent setter for emptyActionStackLogLevel
    *
    * @param emptyActionStackLogLevel
    * log level to use to log out if there's ever a query stat being recorded when
    * the actionStack in QContext is empty.
    * <p>Originally that was thought to be an unexpected condition, so it used to
    * always warn.  but, it turns out to be more common maybe, and not necessarily
    * of any concern, so the default level is OFF - but it can be upgraded by setting
    * this property.</p>
    * @return this
    *******************************************************************************/
   public QueryStatManager withEmptyActionStackLogLevel(Level emptyActionStackLogLevel)
   {
      this.emptyActionStackLogLevel = emptyActionStackLogLevel;
      return (this);
   }


}
