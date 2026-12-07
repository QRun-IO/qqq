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

package com.kingsrook.qqq.backend.core.model.metadata;


import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.metadata.JoinGraph;
import com.kingsrook.qqq.backend.core.actions.metadata.MetaDataAction;
import com.kingsrook.qqq.backend.core.actions.permissions.AvailablePermission;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceHelpContentManager;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidationKey;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidationState;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataOutput;
import com.kingsrook.qqq.backend.core.model.metadata.audits.AuditHandlerType;
import com.kingsrook.qqq.backend.core.model.metadata.audits.QAuditHandlerMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.audits.QAuditRules;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.automation.QAutomationProviderMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.branding.QBrandingMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaDataInterface;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.AppTreeNode;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.AppTreeNodeType;
import com.kingsrook.qqq.backend.core.model.metadata.help.HelpRole;
import com.kingsrook.qqq.backend.core.model.metadata.help.QHelpContent;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.messaging.QMessagingProviderMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.DeclaredPermissionsMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValueSource;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueProviderMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QSchedulerMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.SchedulableType;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.ListingHash;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import io.github.cdimascio.dotenv.Dotenv;
import io.github.cdimascio.dotenv.DotenvEntry;
import org.apache.commons.lang3.BooleanUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Container for all meta-data in a running instance of a QQQ application.
 **
 *******************************************************************************/
public class QInstance
{
   private static final QLogger LOG = QLogger.getLogger(QInstance.class);

   ///////////////////////////////////////////////////////////////////////////////
   // Do not let the backend data be serialized - e.g., sent to a frontend user //
   ///////////////////////////////////////////////////////////////////////////////
   @JsonIgnore
   private Map<String, QBackendMetaData> backends = new HashMap<>();

   private QAuthenticationMetaData                  authentication      = null;
   private QBrandingMetaData                        branding            = null;
   private Map<String, QAutomationProviderMetaData> automationProviders = new HashMap<>();
   private Map<String, QMessagingProviderMetaData>  messagingProviders  = new HashMap<>();

   ////////////////////////////////////////////////////////////////////////////////////////////
   // Scoped authentication providers - keyed by AuthScope, preserves registration order    //
   ////////////////////////////////////////////////////////////////////////////////////////////
   @JsonIgnore
   private Map<AuthScope, QAuthenticationMetaData> scopedAuthenticationProviders = new LinkedHashMap<>();

   ////////////////////////////////////////////////////////////////////////////////////////////
   // Important to use LinkedHashmap here, to preserve the order in which entries are added. //
   ////////////////////////////////////////////////////////////////////////////////////////////
   private Map<String, QBitMetaData>             qBits                = new LinkedHashMap<>();
   private volatile Map<String, QTableMetaData>  tables               = new LinkedHashMap<>();
   private Map<String, QJoinMetaData>            joins                = new LinkedHashMap<>();
   private Map<String, QPossibleValueSource>     possibleValueSources = new LinkedHashMap<>();
   private Map<String, QProcessMetaData>         processes            = new LinkedHashMap<>();
   private Map<String, QAppMetaData>             apps                 = new LinkedHashMap<>();
   private Map<String, QReportMetaData>          reports              = new LinkedHashMap<>();
   private Map<String, QSecurityKeyType>         securityKeyTypes     = new LinkedHashMap<>();
   private Map<String, QWidgetMetaDataInterface> widgets              = new LinkedHashMap<>();
   private Map<String, QQueueProviderMetaData>   queueProviders       = new LinkedHashMap<>();
   private Map<String, QQueueMetaData>           queues               = new LinkedHashMap<>();

   private Map<SupplementalCustomizerType, QCodeReference> supplementalCustomizers = new LinkedHashMap<>();

   private Map<String, QSchedulerMetaData>     schedulers       = new LinkedHashMap<>();
   private Map<String, SchedulableType>       schedulableTypes = new LinkedHashMap<>();
   private Map<String, QAuditHandlerMetaData> auditHandlers    = new LinkedHashMap<>();

   private Map<String, QSupplementalInstanceMetaData> supplementalMetaData = new LinkedHashMap<>();

   protected Map<String, List<QHelpContent>> helpContent;

   private String              deploymentMode;
   private Map<String, String> environmentValues = new LinkedHashMap<>();

   //////////////////////////////////////////////////////////////////////////
   // the app whose dashboard a frontend shows as the instance's home page //
   // (e.g., at /app/).  null means the frontend's own default home.       //
   //////////////////////////////////////////////////////////////////////////
   private String homeAppName;
   private String              defaultTimeZoneId = "UTC";

   private QPermissionRules defaultPermissionRules = QPermissionRules.defaultInstance();
   private QAuditRules      defaultAuditRules      = QAuditRules.defaultInstanceLevelNone();

   private ListingHash<String, QCodeReference> tableCustomizers;

   private List<QCodeReference> recordChangeListeners = new ArrayList<>();

   private QCodeReference metaDataActionCustomizer = null;

   private List<QCodeReference> processLifecycleListeners = new ArrayList<>();

   private List<QCodeReference> runtimeServices = new ArrayList<>();

   private QCodeReference recordSearchProvider = null;

   ////////////////////////////////////////////////////////////////////////////////
   // if true, MetaDataProducerHelper throws when it can't use or run a          //
   // producer, instead of logging a warning and skipping it.  the system        //
   // property qqq.metaData.failOnProducerError=true turns this on too.          //
   ////////////////////////////////////////////////////////////////////////////////
   private Boolean failOnMetaDataProducerError = false;

   ////////////////////////////////////////////////////////////////////////////////////
   // if true, core actions (Query, Get, Count, Aggregate, Insert, Update, Delete,   //
   // Replace, RunProcess, RenderWidget, GenerateReport, Export) enforce the        //
   // session's table/process/widget/report permissions and field security locks   //
   // on their outermost (non-nested) calls - see CorePermissionEnforcer.  null     //
   // means "not configured": the system property                                   //
   // qqq.enforcePermissionsInCoreActions or the environment variable               //
   // QQQ_ENFORCE_PERMISSIONS_IN_CORE_ACTIONS is used if set, else OFF (in 4.1.x;   //
   // the default is planned to change to ON in 4.2).                               //
   ////////////////////////////////////////////////////////////////////////////////////
   private Boolean enforcePermissionsInCoreActions = null;

   //////////////////////////////////////////////////////////////////////////////////////
   // todo - lock down the object (no more changes allowed) after it's been validated? //
   //  if doing so, may need to copy all of the collections into read-only versions... //
   //////////////////////////////////////////////////////////////////////////////////////

   @JsonIgnore
   private volatile QInstanceValidationState validationState = QInstanceValidationState.PENDING;

   private Map<String, String> memoizedTablePaths   = new HashMap<>();
   private Map<String, String> memoizedProcessPaths = new HashMap<>();

   private ListingHash<String, PathWithAffinity> memoizedPathsMap = null;

   private JoinGraph joinGraph;



   /*******************************************************************************
    **
    *******************************************************************************/
   public QInstance()
   {
      loadEnvironmentValues();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void loadEnvironmentValues()
   {
      String prefix = "QQQ_ENV_";
      for(String name : System.getenv().keySet())
      {
         String value = System.getenv(name);
         addEnvironmentValueIfNameMatchesPrefix(prefix, name, value);
      }

      Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
      for(DotenvEntry entry : dotenv.entries())
      {
         addEnvironmentValueIfNameMatchesPrefix(prefix, entry.getKey(), entry.getValue());
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void addEnvironmentValueIfNameMatchesPrefix(String prefix, String name, String value)
   {
      if(name.startsWith(prefix))
      {
         name = name.replaceFirst(prefix, "");
         environmentValues.put(name, value);
      }
   }



   /*******************************************************************************
    ** Get the backend for a given table name
    *******************************************************************************/
   public QBackendMetaData getBackendForTable(String tableName)
   {
      QTableMetaData table = tables.get(tableName);
      if(table == null)
      {
         throw (new IllegalArgumentException("No table with name [" + tableName + "] found in this instance."));
      }

      //////////////////////////////////////////////////////////////////////////////////////////////
      // validation should already let us know that this is valid, so no need to check/throw here //
      //////////////////////////////////////////////////////////////////////////////////////////////
      return (backends.get(table.getBackendName()));
   }



   /*******************************************************************************
    ** Get the list of processes associated with a given table name
    *******************************************************************************/
   public List<QProcessMetaData> getProcessesForTable(String tableName)
   {
      List<QProcessMetaData> rs = new ArrayList<>();
      for(QProcessMetaData process : processes.values())
      {
         if(tableName.equals(process.getTableName()))
         {
            rs.add(process);
         }
      }
      return (rs);
   }



   /*******************************************************************************
    * Get the full path to a table - note - this will be regardless of whether or
    * not the active session/user has access to the table.  You may want to also call
    * PermissionsHelper.getPermissionCheckResult to confirm if user has permission.
    *******************************************************************************/
   public String getTablePath(String tableName) throws QException
   {
      if(!memoizedTablePaths.containsKey(tableName))
      {
         QContext.withTemporaryContext(new CapturedContext(QContext.getQInstance(), new QSystemUserSession()), () ->
         {
            ////////////////////////////////////////////////////////
            // get the (memoized) map of name to paths+affinities //
            ////////////////////////////////////////////////////////
            ListingHash<String, PathWithAffinity> memoizedPathsMap = getMemoizedPathsMap();

            //////////////////////////////////////////
            // get the list of paths for this table //
            //////////////////////////////////////////
            List<PathWithAffinity> pathWithAffinityList = memoizedPathsMap.get(tableName);
            if(CollectionUtils.nullSafeHasContents(pathWithAffinityList))
            {
               ///////////////////////////////////////////////////////////////////////////
               // sort the list of paths by affinity (desc), and return the first entry //
               ///////////////////////////////////////////////////////////////////////////
               pathWithAffinityList.sort(Comparator.comparing(PathWithAffinity::affinity).reversed());
               memoizedTablePaths.put(tableName, pathWithAffinityList.getFirst().path);
            }
            else
            {
               //////////////////////////////////////////////
               // else, if there are no paths, return null //
               //////////////////////////////////////////////
               memoizedTablePaths.put(tableName, null);
            }
         });
      }

      return (memoizedTablePaths.get(tableName));
   }



   /***************************************************************************
    * Get the memoizedPathsMap, building it if necessary.
    * @see #buildPathsMap()
    ***************************************************************************/
   private ListingHash<String, PathWithAffinity> getMemoizedPathsMap() throws QException
   {
      if(memoizedPathsMap == null)
      {
         memoizedPathsMap = buildPathsMap();
      }

      return memoizedPathsMap;
   }



   /***************************************************************************
    * build a map (ListingHash) keyed by object (e.g., table, process) names,
    * with values being lists (typically singletons, but for tables in multiple
    * apps, multi-valued) of records, containing the path to the table within
    * an app, and an appAffinity value - indicating which app is preferred to
    * be used for the table (e.g., in global contexts).
    *
    ***************************************************************************/
   private ListingHash<String, PathWithAffinity> buildPathsMap() throws QException
   {
      MetaDataInput                         input    = new MetaDataInput();
      MetaDataOutput                        output   = new MetaDataAction().execute(input);
      ListingHash<String, PathWithAffinity> pathsMap = new ListingHash<>();
      populatePathsMap(pathsMap, output.getAppTree(), "");
      return (pathsMap);
   }



   /***************************************************************************
    * recursive implementation used by buildPathsMap() to traverse the appTree
    * and populate the pathsMap.
    *
    * @param pathsMap the map to populate (output parameter)
    * @param appTreeNodes the nodes to process (for top-level call should be
    *                     the app tree root nodes (from MetaDataAction).
    * @param path the current path being built (e.g., accumulates entries with
    *             recursive calls)
    * @see #buildPathsMap()
    ***************************************************************************/
   private void populatePathsMap(ListingHash<String, PathWithAffinity> pathsMap, List<AppTreeNode> appTreeNodes, String path)
   {
      for(AppTreeNode appTreeNode : appTreeNodes)
      {
         if(appTreeNode.getType().equals(AppTreeNodeType.APP) && CollectionUtils.nullSafeHasContents(appTreeNode.getChildren()))
         {
            populatePathsMap(pathsMap, appTreeNode.getChildren(), path + "/" + appTreeNode.getName());
         }
         else
         {
            Integer affinity = Objects.requireNonNullElse(appTreeNode.getAppAffinity(), Integer.MIN_VALUE);
            pathsMap.add(appTreeNode.getName(), new PathWithAffinity(path + "/" + appTreeNode.getName(), affinity));
         }
      }
   }



   /***************************************************************************
    * private record to associate a path (through apps to a table, process, etc)
    * with an affinity value indicating which app is preferred to be used for
    * the table (e.g., in global contexts).
    ***************************************************************************/
   private record PathWithAffinity(String path, Integer affinity)
   {
   }



   /*******************************************************************************
    * Get the full path to a process - note - this will be regardless of whether or
    * not the active session/user has access to the process.  You may want to also call
    * PermissionsHelper.getPermissionCheckResult to confirm if user has permission.
    *******************************************************************************/
   public String getProcessPath(String processName) throws QException
   {
      if(!memoizedProcessPaths.containsKey(processName))
      {
         QContext.withTemporaryContext(new CapturedContext(QContext.getQInstance(), new QSystemUserSession()), () ->
         {
            MetaDataInput  input  = new MetaDataInput();
            MetaDataOutput output = new MetaDataAction().execute(input);
            memoizedProcessPaths.put(processName, searchAppTree(output.getAppTree(), processName, AppTreeNodeType.PROCESS, ""));
         });
      }
      return (memoizedProcessPaths.get(processName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private String searchAppTree(List<AppTreeNode> appTree, String tableName, AppTreeNodeType treeNodeType, String path)
   {
      if(appTree == null)
      {
         return (null);
      }

      for(AppTreeNode appTreeNode : appTree)
      {
         if(appTreeNode.getType().equals(treeNodeType) && appTreeNode.getName().equals(tableName))
         {
            return (path + "/" + tableName);
         }
         else if(appTreeNode.getType().equals(AppTreeNodeType.APP))
         {
            String subResult = searchAppTree(appTreeNode.getChildren(), tableName, treeNodeType, path + "/" + appTreeNode.getName());
            if(subResult != null)
            {
               return (subResult);
            }
         }
      }

      return (null);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addBackend(QBackendMetaData backend)
   {
      String name = backend.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a backend without a name."));
      }
      if(this.backends.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second backend with name: " + name));
      }
      this.backends.put(name, backend);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QBackendMetaData getBackend(String name)
   {
      if(this.backends == null)
      {
         return (null);
      }
      return (this.backends.get(name));
   }



   /*******************************************************************************
    ** Getter for backends
    **
    *******************************************************************************/
   public Map<String, QBackendMetaData> getBackends()
   {
      return backends;
   }



   /*******************************************************************************
    ** Setter for backends
    **
    *******************************************************************************/
   public void setBackends(Map<String, QBackendMetaData> backends)
   {
      this.backends = backends;
   }



   /*******************************************************************************
    ** Replace existing, validated tables atomically; keep startup validation state.
    *******************************************************************************/
   public synchronized void replaceTables(Map<String, QTableMetaData> replacements, QInstanceValidationKey key)
   {
      if(key == null || !tables.keySet().containsAll(replacements.keySet()))
      {
         throw (new IllegalArgumentException("Only validated replacements of existing tables are allowed"));
      }
      Map<String, QTableMetaData> updated = new LinkedHashMap<>(tables);
      updated.putAll(replacements);
      tables = updated;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addTable(QTableMetaData table)
   {
      String name = table.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a table without a name."));
      }
      if(this.tables.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second table with name: " + name));
      }
      this.tables.put(name, table);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QTableMetaData getTable(String name)
   {
      if(this.tables == null)
      {
         return (null);
      }

      return (this.tables.get(name));
   }



   /*******************************************************************************
    ** Getter for tables
    **
    *******************************************************************************/
   public Map<String, QTableMetaData> getTables()
   {
      return tables;
   }



   /*******************************************************************************
    ** Setter for tables
    **
    *******************************************************************************/
   public void setTables(Map<String, QTableMetaData> tables)
   {
      this.tables = tables;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addJoin(QJoinMetaData join)
   {
      String name = join.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a join without a name."));
      }
      if(this.joins.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second join with name: " + name));
      }
      this.joins.put(name, join);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QJoinMetaData getJoin(String name)
   {
      if(this.joins == null)
      {
         return (null);
      }

      return (this.joins.get(name));
   }



   /*******************************************************************************
    ** Getter for joins
    **
    *******************************************************************************/
   public Map<String, QJoinMetaData> getJoins()
   {
      return joins;
   }



   /*******************************************************************************
    ** Setter for joins
    **
    *******************************************************************************/
   public void setJoins(Map<String, QJoinMetaData> joins)
   {
      this.joins = joins;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addPossibleValueSource(QPossibleValueSource possibleValueSource)
   {
      String name = possibleValueSource.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a possibleValueSource without a name."));
      }
      if(this.possibleValueSources.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second possibleValueSource with name: " + name));
      }
      this.possibleValueSources.put(name, possibleValueSource);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QPossibleValueSource getPossibleValueSource(String name)
   {
      return (this.possibleValueSources.get(name));
   }



   /*******************************************************************************
    ** Getter for possibleValueSources
    **
    *******************************************************************************/
   public Map<String, QPossibleValueSource> getPossibleValueSources()
   {
      return possibleValueSources;
   }



   /*******************************************************************************
    ** Setter for possibleValueSources
    **
    *******************************************************************************/
   public void setPossibleValueSources(Map<String, QPossibleValueSource> possibleValueSources)
   {
      this.possibleValueSources = possibleValueSources;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QStepMetaData getProcessStep(String processName, String functionName)
   {
      QProcessMetaData qProcessMetaData = this.processes.get(processName);
      if(qProcessMetaData == null)
      {
         return (null);
      }

      return (qProcessMetaData.getStep(functionName));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addProcess(QProcessMetaData process)
   {
      String name = process.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a process without a name."));
      }
      if(this.processes.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second process with name: " + name));
      }
      this.processes.put(name, process);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QProcessMetaData getProcess(String name)
   {
      return (this.processes.get(name));
   }



   /*******************************************************************************
    ** Getter for processes
    **
    *******************************************************************************/
   public Map<String, QProcessMetaData> getProcesses()
   {
      return processes;
   }



   /*******************************************************************************
    ** Setter for processes
    **
    *******************************************************************************/
   public void setProcesses(Map<String, QProcessMetaData> processes)
   {
      this.processes = processes;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addApp(QAppMetaData app)
   {
      String name = app.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a app without a name."));
      }
      if(this.apps.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second app with name: " + name));
      }
      this.apps.put(name, app);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QAppMetaData getApp(String name)
   {
      return (this.apps.get(name));
   }



   /*******************************************************************************
    ** Getter for apps
    **
    *******************************************************************************/
   public Map<String, QAppMetaData> getApps()
   {
      return apps;
   }



   /*******************************************************************************
    ** Setter for apps
    **
    *******************************************************************************/
   public void setApps(Map<String, QAppMetaData> apps)
   {
      this.apps = apps;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addReport(QReportMetaData report)
   {
      String name = report.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a report without a name."));
      }
      if(this.reports.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second report with name: " + name));
      }
      this.reports.put(name, report);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QReportMetaData getReport(String name)
   {
      return (this.reports.get(name));
   }



   /*******************************************************************************
    ** Getter for reports
    **
    *******************************************************************************/
   public Map<String, QReportMetaData> getReports()
   {
      return reports;
   }



   /*******************************************************************************
    ** Setter for reports
    **
    *******************************************************************************/
   public void setReports(Map<String, QReportMetaData> reports)
   {
      this.reports = reports;
   }



   /*******************************************************************************
    * Getter for a supplemental customizer based on type
    * @see #withSupplementalCustomizers(Map)
    *******************************************************************************/
   public QCodeReference getSupplementalCustomizer(SupplementalCustomizerType type)
   {
      return (this.supplementalCustomizers.get(type));
   }



   /*******************************************************************************
    * Getter for supplementalCustomizers
    * @see #withSupplementalCustomizers(Map)
    *******************************************************************************/
   public Map<SupplementalCustomizerType, QCodeReference> getSupplementalCustomizers()
   {
      return (this.supplementalCustomizers);
   }



   /*******************************************************************************
    * Setter for supplementalCustomizers
    * @see #withSupplementalCustomizers(Map)
    *******************************************************************************/
   public void setSupplementalCustomizers(Map<SupplementalCustomizerType, QCodeReference> supplementalCustomizers)
   {
      this.supplementalCustomizers = supplementalCustomizers;
   }



   /*******************************************************************************
    * Fluent adder to supplementalCustomizers
    * @see #withSupplementalCustomizers(Map)
    *******************************************************************************/
   public QInstance addSupplementalCustomizer(SupplementalCustomizerType type, QCodeReference customizer)
   {
      if(this.supplementalCustomizers == null)
      {
         this.supplementalCustomizers = new LinkedHashMap<>();
      }
      if(this.supplementalCustomizers.containsKey(type) && !this.supplementalCustomizers.get(type).equals(customizer))
      {
         LOG.info("Replacing QInstance supplemental customizer.", logPair("oldCustomizer", this.supplementalCustomizers.get(type).getName()), logPair("newCustomizer", customizer.getName()));
      }

      this.supplementalCustomizers.put(type, customizer);
      return (this);
   }



   /*******************************************************************************
    * Fluent setter for supplementalCustomizers
    *
    * @param supplementalCustomizers
    * Map of supplemental customizer types to QCodeReference instances, allowing
    * customizers to be applied to various QQQ components, e.g. RunAdHocScriptCustomizers
    *
    * @return this
    *******************************************************************************/
   public QInstance withSupplementalCustomizers(Map<SupplementalCustomizerType, QCodeReference> supplementalCustomizers)
   {
      this.supplementalCustomizers = supplementalCustomizers;
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addSecurityKeyType(QSecurityKeyType securityKeyType)
   {
      String name = securityKeyType.getName();
      if(this.securityKeyTypes.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second securityKeyType with name: " + name));
      }
      this.securityKeyTypes.put(name, securityKeyType);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSecurityKeyType getSecurityKeyType(String name)
   {
      return (this.securityKeyTypes.get(name));
   }



   /*******************************************************************************
    ** Getter for securityKeyTypes
    **
    *******************************************************************************/
   public Map<String, QSecurityKeyType> getSecurityKeyTypes()
   {
      return securityKeyTypes;
   }



   /*******************************************************************************
    ** Setter for securityKeyTypes
    **
    *******************************************************************************/
   public void setSecurityKeyTypes(Map<String, QSecurityKeyType> securityKeyTypes)
   {
      this.securityKeyTypes = securityKeyTypes;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addAutomationProvider(QAutomationProviderMetaData automationProvider)
   {
      String name = automationProvider.getName();
      if(this.automationProviders.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second automationProvider with name: " + name));
      }
      this.automationProviders.put(name, automationProvider);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QAutomationProviderMetaData getAutomationProvider(String name)
   {
      return (this.automationProviders.get(name));
   }



   /*******************************************************************************
    ** Getter for automationProviders
    **
    *******************************************************************************/
   public Map<String, QAutomationProviderMetaData> getAutomationProviders()
   {
      return automationProviders;
   }



   /*******************************************************************************
    ** Setter for automationProviders
    **
    *******************************************************************************/
   public void setAutomationProviders(Map<String, QAutomationProviderMetaData> automationProviders)
   {
      this.automationProviders = automationProviders;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addMessagingProvider(QMessagingProviderMetaData messagingProvider)
   {
      String name = messagingProvider.getName();
      if(this.messagingProviders.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second messagingProvider with name: " + name));
      }
      this.messagingProviders.put(name, messagingProvider);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QMessagingProviderMetaData getMessagingProvider(String name)
   {
      return (this.messagingProviders.get(name));
   }



   /*******************************************************************************
    ** Getter for messagingProviders
    **
    *******************************************************************************/
   public Map<String, QMessagingProviderMetaData> getMessagingProviders()
   {
      return messagingProviders;
   }



   /*******************************************************************************
    ** Setter for messagingProviders
    **
    *******************************************************************************/
   public void setMessagingProviders(Map<String, QMessagingProviderMetaData> messagingProviders)
   {
      this.messagingProviders = messagingProviders;
   }



   /*******************************************************************************
    ** Getter for hasBeenValidated
    **
    *******************************************************************************/
   public boolean getHasBeenValidated()
   {
      return validationState.equals(QInstanceValidationState.COMPLETE);
   }



   /*******************************************************************************
    ** If pass a QInstanceValidationKey (which can only be instantiated by the validator),
    ** then the validationState will be set to COMPLETE.
    **
    ** Else, if passed a null, the validationState will be reset to PENDING.  e.g., to
    ** re-trigger validation (can be useful in tests).
    *******************************************************************************/
   public void setHasBeenValidated(QInstanceValidationKey key)
   {
      if(key == null)
      {
         this.validationState = QInstanceValidationState.PENDING;
      }
      else
      {
         this.validationState = QInstanceValidationState.COMPLETE;
      }
   }



   /*******************************************************************************
    ** If pass a QInstanceValidationKey (which can only be instantiated by the validator),
    ** then the validationState set to RUNNING.
    **
    *******************************************************************************/
   public void setValidationIsRunning(QInstanceValidationKey key)
   {
      if(key != null)
      {
         this.validationState = QInstanceValidationState.RUNNING;
      }
   }



   /*******************************************************************************
    ** check if the instance is currently running validation.
    **
    *******************************************************************************/
   public boolean getValidationIsRunning()
   {
      return validationState.equals(QInstanceValidationState.RUNNING);
   }



   /*******************************************************************************
    ** Getter for branding
    **
    *******************************************************************************/
   public QBrandingMetaData getBranding()
   {
      return branding;
   }



   /*******************************************************************************
    ** Setter for branding
    **
    *******************************************************************************/
   public void setBranding(QBrandingMetaData branding)
   {
      this.branding = branding;
   }



   /*******************************************************************************
    ** Getter for authentication
    **
    *******************************************************************************/
   public QAuthenticationMetaData getAuthentication()
   {
      return authentication;
   }



   /*******************************************************************************
    ** Fluent setter for instance default authentication.
    **
    ** <p>This is a convenience method that registers the authentication provider
    ** under the instance default scope. Equivalent to calling:
    ** {@code registerAuthenticationProvider(AuthScope.instanceDefault(), authMetaData)}</p>
    **
    ** @param authMetaData The authentication metadata to register as instance default
    ** @return This QInstance for method chaining
    *******************************************************************************/
   public QInstance withInstanceDefaultAuthentication(QAuthenticationMetaData authMetaData)
   {
      registerAuthenticationProvider(AuthScope.instanceDefault(), authMetaData);
      return (this);
   }


   /*******************************************************************************
    ** Register an authentication provider for a specific scope.
    **
    ** <p>Scopes allow different authentication providers to be registered for
    ** different parts of the application (instance default, specific APIs, or
    ** route providers). The resolver will check scopes in order of specificity
    ** when resolving authentication for a request.</p>
    **
    ** @param scope The scope to register the provider for (must not be null)
    ** @param authMetaData The authentication metadata to register (must not be null)
    *******************************************************************************/
   public void registerAuthenticationProvider(AuthScope scope, QAuthenticationMetaData authMetaData)
   {
      if(scope == null)
      {
         throw new IllegalArgumentException("scope must not be null");
      }
      if(authMetaData == null)
      {
         throw new IllegalArgumentException("authMetaData must not be null");
      }

      scopedAuthenticationProviders.put(scope, authMetaData);

      ///////////////////////////////////////////////////////////////////////////
      // If registering instance default, also update the legacy field       //
      // for backward compatibility                                           //
      ///////////////////////////////////////////////////////////////////////////
      if(scope instanceof AuthScope.InstanceDefault)
      {
         this.authentication = authMetaData;
      }

      LOG.info("Registered authentication provider for scope",
         logPair("scope", scope.toString()),
         logPair("authName", authMetaData.getName()),
         logPair("authType", authMetaData.getType() != null ? authMetaData.getType().getName() : "null"));
   }


   /*******************************************************************************
    ** Find an authentication provider for a specific scope.
    **
    ** @param scope The scope to look up (must not be null)
    ** @return Optional containing the authentication metadata if found, empty otherwise
    *******************************************************************************/
   public Optional<QAuthenticationMetaData> findAuthenticationProvider(AuthScope scope)
   {
      if(scope == null)
      {
         return Optional.empty();
      }
      return Optional.ofNullable(scopedAuthenticationProviders.get(scope));
   }



   /*******************************************************************************
    ** Get all registered scoped authentication providers.
    **
    ** @return Unmodifiable map of all scoped authentication providers
    *******************************************************************************/
   public Map<AuthScope, QAuthenticationMetaData> getScopedAuthenticationProviders()
   {
      return Collections.unmodifiableMap(scopedAuthenticationProviders);
   }



   /*******************************************************************************
    ** Getter for widgets
    **
    *******************************************************************************/
   public Map<String, QWidgetMetaDataInterface> getWidgets()
   {
      return widgets;
   }



   /*******************************************************************************
    ** Setter for widgets
    **
    *******************************************************************************/
   public void setWidgets(Map<String, QWidgetMetaDataInterface> widgets)
   {
      this.widgets = widgets;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addWidget(QWidgetMetaDataInterface widget)
   {
      String name = widget.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a widget without a name."));
      }
      if(this.widgets.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second widget with name: " + name));
      }
      this.widgets.put(name, widget);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QWidgetMetaDataInterface getWidget(String name)
   {
      return (this.widgets.get(name));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addQueueProvider(QQueueProviderMetaData queueProvider)
   {
      String name = queueProvider.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a queueProvider without a name."));
      }
      if(this.queueProviders.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second queueProvider with name: " + name));
      }
      this.queueProviders.put(name, queueProvider);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QQueueProviderMetaData getQueueProvider(String name)
   {
      return (this.queueProviders.get(name));
   }



   /*******************************************************************************
    ** Getter for queueProviders
    **
    *******************************************************************************/
   public Map<String, QQueueProviderMetaData> getQueueProviders()
   {
      return queueProviders;
   }



   /*******************************************************************************
    ** Setter for queueProviders
    **
    *******************************************************************************/
   public void setQueueProviders(Map<String, QQueueProviderMetaData> queueProviders)
   {
      this.queueProviders = queueProviders;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addQueue(QQueueMetaData queue)
   {
      String name = queue.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a queue without a name."));
      }
      if(this.queues.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second queue with name: " + name));
      }
      this.queues.put(name, queue);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QQueueMetaData getQueue(String name)
   {
      return (this.queues.get(name));
   }



   /*******************************************************************************
    ** Getter for queues
    **
    *******************************************************************************/
   public Map<String, QQueueMetaData> getQueues()
   {
      return queues;
   }



   /*******************************************************************************
    ** Setter for queues
    **
    *******************************************************************************/
   public void setQueues(Map<String, QQueueMetaData> queues)
   {
      this.queues = queues;
   }



   /*******************************************************************************
    ** Getter for environmentValues
    **
    *******************************************************************************/
   public Map<String, String> getEnvironmentValues()
   {
      return environmentValues;
   }



   /*******************************************************************************
    ** Setter for environmentValues
    **
    *******************************************************************************/
   public void setEnvironmentValues(Map<String, String> environmentValues)
   {
      this.environmentValues = environmentValues;
   }



   /*******************************************************************************
    ** Getter for homeAppName - the app whose dashboard a frontend shows as the
    ** instance's home page (e.g., at /app/); null for the frontend's own default.
    *******************************************************************************/
   public String getHomeAppName()
   {
      return (this.homeAppName);
   }



   /*******************************************************************************
    ** Setter for homeAppName
    *******************************************************************************/
   public void setHomeAppName(String homeAppName)
   {
      this.homeAppName = homeAppName;
   }



   /*******************************************************************************
    ** Fluent setter for homeAppName
    *******************************************************************************/
   public QInstance withHomeAppName(String homeAppName)
   {
      this.homeAppName = homeAppName;
      return (this);
   }



   /*******************************************************************************
    ** Getter for defaultPermissionRules
    *******************************************************************************/
   public QPermissionRules getDefaultPermissionRules()
   {
      return (this.defaultPermissionRules);
   }



   /*******************************************************************************
    ** Setter for defaultPermissionRules
    *******************************************************************************/
   public void setDefaultPermissionRules(QPermissionRules defaultPermissionRules)
   {
      this.defaultPermissionRules = defaultPermissionRules;
   }



   /*******************************************************************************
    ** Fluent setter for defaultPermissionRules
    *******************************************************************************/
   public QInstance withDefaultPermissionRules(QPermissionRules defaultPermissionRules)
   {
      this.defaultPermissionRules = defaultPermissionRules;
      return (this);
   }



   /*******************************************************************************
    ** Setter for defaultTimeZoneId
    *******************************************************************************/
   public void setDefaultTimeZoneId(String defaultTimeZoneId)
   {
      this.defaultTimeZoneId = defaultTimeZoneId;
   }



   /*******************************************************************************
    ** Fluent setter for defaultTimeZoneId
    *******************************************************************************/
   public QInstance withDefaultTimeZoneId(String defaultTimeZoneId)
   {
      this.defaultTimeZoneId = defaultTimeZoneId;
      return (this);
   }



   /*******************************************************************************
    ** Getter for defaultTimeZoneId
    *******************************************************************************/
   public String getDefaultTimeZoneId()
   {
      return (this.defaultTimeZoneId);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public Set<String> getAllowedSecurityKeyNames()
   {
      Set<String> rs = new LinkedHashSet<>();
      for(QSecurityKeyType securityKeyType : CollectionUtils.nonNullMap(getSecurityKeyTypes()).values())
      {
         rs.add(securityKeyType.getName());

         if(StringUtils.hasContent(securityKeyType.getAllAccessKeyName()))
         {
            rs.add(securityKeyType.getAllAccessKeyName());
         }

         if(StringUtils.hasContent(securityKeyType.getNullValueBehaviorKeyName()))
         {
            rs.add(securityKeyType.getNullValueBehaviorKeyName());
         }
      }
      return (rs);
   }



   /*******************************************************************************
    ** Getter for defaultAuditRules
    *******************************************************************************/
   public QAuditRules getDefaultAuditRules()
   {
      return (this.defaultAuditRules);
   }



   /*******************************************************************************
    ** Setter for defaultAuditRules
    *******************************************************************************/
   public void setDefaultAuditRules(QAuditRules defaultAuditRules)
   {
      this.defaultAuditRules = defaultAuditRules;
   }



   /*******************************************************************************
    ** Fluent setter for defaultAuditRules
    *******************************************************************************/
   public QInstance withDefaultAuditRules(QAuditRules defaultAuditRules)
   {
      this.defaultAuditRules = defaultAuditRules;
      return (this);
   }



   /*******************************************************************************
    ** Getter for supplementalMetaData
    *******************************************************************************/
   public Map<String, QSupplementalInstanceMetaData> getSupplementalMetaData()
   {
      return (this.supplementalMetaData);
   }



   /*******************************************************************************
    ** Getter for supplementalMetaData
    *******************************************************************************/
   public QSupplementalInstanceMetaData getSupplementalMetaData(String type)
   {
      if(this.supplementalMetaData == null)
      {
         return (null);
      }
      return this.supplementalMetaData.get(type);
   }



   /*******************************************************************************
    ** Setter for supplementalMetaData
    *******************************************************************************/
   public void setSupplementalMetaData(Map<String, QSupplementalInstanceMetaData> supplementalMetaData)
   {
      this.supplementalMetaData = supplementalMetaData;
   }



   /*******************************************************************************
    ** Fluent setter for supplementalMetaData
    *******************************************************************************/
   public QInstance withSupplementalMetaData(Map<String, QSupplementalInstanceMetaData> supplementalMetaData)
   {
      this.supplementalMetaData = supplementalMetaData;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for supplementalMetaData
    *******************************************************************************/
   public QInstance withSupplementalMetaData(QSupplementalInstanceMetaData supplementalMetaData)
   {
      if(this.supplementalMetaData == null)
      {
         this.supplementalMetaData = new HashMap<>();
      }
      this.supplementalMetaData.put(supplementalMetaData.getName(), supplementalMetaData);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public JoinGraph getJoinGraph()
   {
      return (this.joinGraph);
   }



   /*******************************************************************************
    ** Only the validation (and enrichment) code should set the instance's joinGraph
    ** so, we take a package-only-constructable validation key as a param along with
    ** the joinGraph - and we throw IllegalArgumentException if a non-null key is given.
    *******************************************************************************/
   public void setJoinGraph(QInstanceValidationKey key, JoinGraph joinGraph) throws IllegalArgumentException
   {
      if(key == null)
      {
         throw (new IllegalArgumentException("A ValidationKey must be provided"));
      }
      this.joinGraph = joinGraph;
   }



   /*******************************************************************************
    ** Getter for deploymentMode
    *******************************************************************************/
   public String getDeploymentMode()
   {
      return (this.deploymentMode);
   }



   /*******************************************************************************
    ** Setter for deploymentMode
    *******************************************************************************/
   public void setDeploymentMode(String deploymentMode)
   {
      this.deploymentMode = deploymentMode;
   }



   /*******************************************************************************
    ** Fluent setter for deploymentMode
    *******************************************************************************/
   public QInstance withDeploymentMode(String deploymentMode)
   {
      this.deploymentMode = deploymentMode;
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void add(TopLevelMetaDataInterface metaData)
   {
      metaData.addSelfToInstance(this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addScheduler(QSchedulerMetaData scheduler)
   {
      String name = scheduler.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a scheduler without a name."));
      }
      if(this.schedulers.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second scheduler with name: " + name));
      }
      this.schedulers.put(name, scheduler);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSchedulerMetaData getScheduler(String name)
   {
      return (this.schedulers.get(name));
   }



   /*******************************************************************************
    ** Getter for schedulers
    **
    *******************************************************************************/
   public Map<String, QSchedulerMetaData> getSchedulers()
   {
      return schedulers;
   }



   /*******************************************************************************
    ** Setter for schedulers
    **
    *******************************************************************************/
   public void setSchedulers(Map<String, QSchedulerMetaData> schedulers)
   {
      this.schedulers = schedulers;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addSchedulableType(SchedulableType schedulableType)
   {
      String name = schedulableType.getName();
      if(!StringUtils.hasContent(name))
      {
         throw (new IllegalArgumentException("Attempted to add a schedulableType without a name."));
      }
      if(this.schedulableTypes.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second schedulableType with name: " + name));
      }
      this.schedulableTypes.put(name, schedulableType);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public SchedulableType getSchedulableType(String name)
   {
      return (this.schedulableTypes.get(name));
   }



   /*******************************************************************************
    ** Getter for schedulableTypes
    **
    *******************************************************************************/
   public Map<String, SchedulableType> getSchedulableTypes()
   {
      return schedulableTypes;
   }



   /*******************************************************************************
    ** Setter for schedulableTypes
    **
    *******************************************************************************/
   public void setSchedulableTypes(Map<String, SchedulableType> schedulableTypes)
   {
      this.schedulableTypes = schedulableTypes;
   }



   /*******************************************************************************
    ** Getter for helpContent
    *******************************************************************************/
   public Map<String, List<QHelpContent>> getHelpContent()
   {
      return (this.helpContent);
   }



   /*******************************************************************************
    ** Setter for helpContent
    *******************************************************************************/
   public void setHelpContent(Map<String, List<QHelpContent>> helpContent)
   {
      this.helpContent = helpContent;
   }



   /*******************************************************************************
    ** Fluent setter for helpContent
    *******************************************************************************/
   public QInstance withHelpContent(Map<String, List<QHelpContent>> helpContent)
   {
      this.helpContent = helpContent;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for adding 1 helpContent (for a slot)
    *******************************************************************************/
   public QInstance withHelpContent(String slot, QHelpContent helpContent)
   {
      if(this.helpContent == null)
      {
         this.helpContent = new HashMap<>();
      }

      List<QHelpContent> listForSlot = this.helpContent.computeIfAbsent(slot, (k) -> new ArrayList<>());
      QInstanceHelpContentManager.putHelpContentInList(helpContent, listForSlot);

      return (this);
   }



   /*******************************************************************************
    ** remove a helpContent for a slot based on its set of roles
    *******************************************************************************/
   public void removeHelpContent(String slot, Set<HelpRole> roles)
   {
      if(this.helpContent == null)
      {
         return;
      }

      List<QHelpContent> listForSlot = this.helpContent.get(slot);
      if(listForSlot == null)
      {
         return;
      }

      QInstanceHelpContentManager.removeHelpContentByRoleSetFromList(roles, listForSlot);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addQBit(QBitMetaData qBitMetaData)
   {
      List<String> missingParts = new ArrayList<>();
      if(!StringUtils.hasContent(qBitMetaData.getGroupId()))
      {
         missingParts.add("groupId");
      }
      if(!StringUtils.hasContent(qBitMetaData.getArtifactId()))
      {
         missingParts.add("artifactId");
      }
      if(!StringUtils.hasContent(qBitMetaData.getVersion()))
      {
         missingParts.add("version");

      }
      if(!missingParts.isEmpty())
      {
         throw (new IllegalArgumentException("Attempted to add a qBit without a " + StringUtils.joinWithCommasAndAnd(missingParts)));
      }

      String name = qBitMetaData.getName();
      if(this.qBits.containsKey(name))
      {
         throw (new IllegalArgumentException("Attempted to add a second qBit with name (formed from 'groupId:artifactId:version[:namespace]'): " + name));
      }
      this.qBits.put(name, qBitMetaData);

      if(CollectionUtils.nullSafeHasContents(qBitMetaData.getDeclaredPermissions()))
      {
         DeclaredPermissionsMetaData declared = DeclaredPermissionsMetaData.ofOrWithNew(this);
         for(AvailablePermission permission : qBitMetaData.getDeclaredPermissions())
         {
            if(permission == null || !StringUtils.hasContent(permission.getName()))
            {
               continue;
            }
            if(StringUtils.hasContent(permission.getObjectName()))
            {
               declared.withPermission(permission);
            }
            else
            {
               declared.withPermission(new AvailablePermission()
                  .withName(permission.getName())
                  .withObjectName(name)
                  .withObjectType(StringUtils.hasContent(permission.getObjectType()) ? permission.getObjectType() : "QBit")
                  .withPermissionType(StringUtils.hasContent(permission.getPermissionType()) ? permission.getPermissionType() : "Custom"));
            }
         }
      }

      if(qBitMetaData.getSessionSecurityKeyProvider() != null)
      {
         SessionSecurityKeyProvidersMetaData.ofOrWithNew(this).withProvider(qBitMetaData.getSessionSecurityKeyProvider());
      }
      if(qBitMetaData.getSessionSecurityKeyProviderInstance() != null)
      {
         SessionSecurityKeyProvidersMetaData.ofOrWithNew(this).withProvider(qBitMetaData.getSessionSecurityKeyProviderInstance());
      }
   }



   /*******************************************************************************
    ** Getter for qBits
    *******************************************************************************/
   public Map<String, QBitMetaData> getQBits()
   {
      return (this.qBits);
   }



   /*******************************************************************************
    ** Setter for qBits
    *******************************************************************************/
   public void setQBits(Map<String, QBitMetaData> qBits)
   {
      this.qBits = qBits;
   }



   /*******************************************************************************
    ** Fluent setter for qBits
    *******************************************************************************/
   public QInstance withQBits(Map<String, QBitMetaData> qBits)
   {
      this.qBits = qBits;
      return (this);
   }



   /*******************************************************************************
    ** Getter for metaDataActionCustomizer
    *******************************************************************************/
   public QCodeReference getMetaDataActionCustomizer()
   {
      return (this.metaDataActionCustomizer);
   }



   /*******************************************************************************
    ** Setter for metaDataActionCustomizer
    *******************************************************************************/
   public void setMetaDataActionCustomizer(QCodeReference metaDataActionCustomizer)
   {
      this.metaDataActionCustomizer = metaDataActionCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for metaDataActionCustomizer
    *******************************************************************************/
   public QInstance withMetaDataActionCustomizer(QCodeReference metaDataActionCustomizer)
   {
      this.metaDataActionCustomizer = metaDataActionCustomizer;
      return (this);
   }



   /*******************************************************************************
    ** Getter for tableCustomizers
    *******************************************************************************/
   public ListingHash<String, QCodeReference> getTableCustomizers()
   {
      return (this.tableCustomizers);
   }



   /*******************************************************************************
    ** Setter for tableCustomizers
    *******************************************************************************/
   public void setTableCustomizers(ListingHash<String, QCodeReference> tableCustomizers)
   {
      this.tableCustomizers = tableCustomizers;
   }



   /*******************************************************************************
    ** Fluent setter for tableCustomizers
    *******************************************************************************/
   public QInstance withTableCustomizers(ListingHash<String, QCodeReference> tableCustomizers)
   {
      this.tableCustomizers = tableCustomizers;
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QInstance withTableCustomizer(String role, QCodeReference customizer)
   {
      if(this.tableCustomizers == null)
      {
         this.tableCustomizers = new ListingHash<>();
      }

      this.tableCustomizers.add(role, customizer);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QInstance withTableCustomizer(TableCustomizers tableCustomizer, QCodeReference customizer)
   {
      return (withTableCustomizer(tableCustomizer.getRole(), customizer));
   }



   /*******************************************************************************
    ** Getter for tableCustomizers
    *******************************************************************************/
   public List<QCodeReference> getTableCustomizers(TableCustomizers tableCustomizer)
   {
      if(this.tableCustomizers == null)
      {
         return (Collections.emptyList());
      }

      return (this.tableCustomizers.getOrDefault(tableCustomizer.getRole(), Collections.emptyList()));
   }



   /*******************************************************************************
    ** Getter for recordChangeListeners
    *******************************************************************************/
   public List<QCodeReference> getRecordChangeListeners()
   {
      return (this.recordChangeListeners);
   }



   /*******************************************************************************
    ** Setter for recordChangeListeners
    *******************************************************************************/
   public void setRecordChangeListeners(List<QCodeReference> recordChangeListeners)
   {
      this.recordChangeListeners = recordChangeListeners;
   }



   /*******************************************************************************
    ** Add a RecordChangeListenerInterface, which InsertAction, UpdateAction and
    ** DeleteAction call with the records they write successfully.
    *******************************************************************************/
   public QInstance withRecordChangeListener(QCodeReference recordChangeListener)
   {
      if(this.recordChangeListeners == null)
      {
         this.recordChangeListeners = new ArrayList<>();
      }

      this.recordChangeListeners.add(recordChangeListener);
      return (this);
   }



   /*******************************************************************************
    ** Add an audit handler to the instance.
    *******************************************************************************/
   public void addAuditHandler(QAuditHandlerMetaData handler)
   {
      String name = handler.getName();
      if(!StringUtils.hasContent(name))
      {
         throw new IllegalArgumentException("Attempted to add an audit handler without a name.");
      }
      if(this.auditHandlers.containsKey(name))
      {
         throw new IllegalArgumentException("Attempted to add a second audit handler with name: " + name);
      }
      this.auditHandlers.put(name, handler);
   }



   /*******************************************************************************
    ** Getter for auditHandlers
    *******************************************************************************/
   public Map<String, QAuditHandlerMetaData> getAuditHandlers()
   {
      return (this.auditHandlers);
   }



   /*******************************************************************************
    ** Setter for auditHandlers
    *******************************************************************************/
   public void setAuditHandlers(Map<String, QAuditHandlerMetaData> auditHandlers)
   {
      this.auditHandlers = auditHandlers;
   }



   /*******************************************************************************
    ** Fluent setter for auditHandlers
    *******************************************************************************/
   public QInstance withAuditHandlers(Map<String, QAuditHandlerMetaData> auditHandlers)
   {
      this.auditHandlers = auditHandlers;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter to add a single audit handler
    *******************************************************************************/
   public QInstance withAuditHandler(QAuditHandlerMetaData handler)
   {
      addAuditHandler(handler);
      return (this);
   }



   /*******************************************************************************
    ** Get audit handlers for a specific table and handler type.
    ** Returns global handlers (no tableNames set) plus handlers for this table.
    *******************************************************************************/
   public List<QAuditHandlerMetaData> getAuditHandlersForTable(String tableName, AuditHandlerType handlerType)
   {
      return auditHandlers.values().stream()
         .filter(h -> BooleanUtils.isTrue(h.getEnabled()))
         .filter(h -> handlerType.equals(h.getHandlerType()))
         .filter(h -> CollectionUtils.nullSafeIsEmpty(h.getTableNames())
                      || h.getTableNames().contains(tableName))
         .toList();
   }



   /*******************************************************************************
    ** Getter for processLifecycleListeners - code references to
    ** ProcessLifecycleListenerInterface implementations.
    *******************************************************************************/
   public List<QCodeReference> getProcessLifecycleListeners()
   {
      return (this.processLifecycleListeners);
   }



   /*******************************************************************************
    ** Setter for processLifecycleListeners
    *******************************************************************************/
   public void setProcessLifecycleListeners(List<QCodeReference> processLifecycleListeners)
   {
      this.processLifecycleListeners = processLifecycleListeners;
   }



   /*******************************************************************************
    ** Fluent setter for processLifecycleListeners
    *******************************************************************************/
   public QInstance withProcessLifecycleListeners(List<QCodeReference> processLifecycleListeners)
   {
      this.processLifecycleListeners = processLifecycleListeners;
      return (this);
   }



   /*******************************************************************************
    ** Fluent method to add one process lifecycle listener (a code reference to a
    ** ProcessLifecycleListenerInterface implementation).
    *******************************************************************************/
   public QInstance withProcessLifecycleListener(QCodeReference processLifecycleListener)
   {
      if(this.processLifecycleListeners == null)
      {
         this.processLifecycleListeners = new ArrayList<>();
      }
      this.processLifecycleListeners.add(processLifecycleListener);
      return (this);
   }



   /*******************************************************************************
    ** Getter for runtimeServices - code references to QRuntimeServiceInterface
    ** implementations, which an application launcher starts (in this order)
    ** after the server, and stops (in reverse order) at shutdown.
    *******************************************************************************/
   public List<QCodeReference> getRuntimeServices()
   {
      return (this.runtimeServices);
   }



   /*******************************************************************************
    ** Setter for runtimeServices
    *******************************************************************************/
   public void setRuntimeServices(List<QCodeReference> runtimeServices)
   {
      this.runtimeServices = runtimeServices;
   }



   /*******************************************************************************
    ** Fluent method to add one runtime service (a code reference to a
    ** QRuntimeServiceInterface implementation).
    *******************************************************************************/
   public QInstance withRuntimeService(QCodeReference runtimeService)
   {
      if(this.runtimeServices == null)
      {
         this.runtimeServices = new ArrayList<>();
      }
      this.runtimeServices.add(runtimeService);
      return (this);
   }



   /*******************************************************************************
    ** Getter for recordSearchProvider - a code reference to a
    ** RecordSearchProviderInterface implementation, which RecordSearchAction
    ** asks to search the tables it claims (null - the default - searches every
    ** table with the default search over its search fields).
    *******************************************************************************/
   public QCodeReference getRecordSearchProvider()
   {
      return (this.recordSearchProvider);
   }



   /*******************************************************************************
    ** Setter for recordSearchProvider
    *******************************************************************************/
   public void setRecordSearchProvider(QCodeReference recordSearchProvider)
   {
      this.recordSearchProvider = recordSearchProvider;
   }



   /*******************************************************************************
    ** Fluent setter for recordSearchProvider - a code reference to a
    ** RecordSearchProviderInterface implementation.
    *******************************************************************************/
   public QInstance withRecordSearchProvider(QCodeReference recordSearchProvider)
   {
      this.recordSearchProvider = recordSearchProvider;
      return (this);
   }



   /*******************************************************************************
    ** Getter for failOnMetaDataProducerError - if true, MetaDataProducerHelper
    ** throws when it can't use or run a meta-data producer, instead of logging
    ** a warning.
    *******************************************************************************/
   public Boolean getFailOnMetaDataProducerError()
   {
      return (this.failOnMetaDataProducerError);
   }



   /*******************************************************************************
    ** Setter for failOnMetaDataProducerError
    *******************************************************************************/
   public void setFailOnMetaDataProducerError(Boolean failOnMetaDataProducerError)
   {
      this.failOnMetaDataProducerError = failOnMetaDataProducerError;
   }



   /*******************************************************************************
    ** Fluent setter for failOnMetaDataProducerError - set to true before running
    ** MetaDataProducerHelper, so a failing producer stops startup instead of
    ** being logged as a warning and skipped.
    *******************************************************************************/
   public QInstance withFailOnMetaDataProducerError(Boolean failOnMetaDataProducerError)
   {
      this.failOnMetaDataProducerError = failOnMetaDataProducerError;
      return (this);
   }


   /*******************************************************************************
    ** Getter for enforcePermissionsInCoreActions (may be null, meaning "not
    ** configured" - see CorePermissionEnforcer.isInstanceEnforcementEnabled for
    ** the effective value).
    *******************************************************************************/
   public Boolean getEnforcePermissionsInCoreActions()
   {
      return (this.enforcePermissionsInCoreActions);
   }



   /*******************************************************************************
    ** Setter for enforcePermissionsInCoreActions
    *******************************************************************************/
   public void setEnforcePermissionsInCoreActions(Boolean enforcePermissionsInCoreActions)
   {
      this.enforcePermissionsInCoreActions = enforcePermissionsInCoreActions;
   }



   /*******************************************************************************
    ** Fluent setter for enforcePermissionsInCoreActions - set to true so that core
    ** actions enforce table/process/widget/report permissions and field security
    ** locks themselves, for every entry point (not only the middlewares).
    *******************************************************************************/
   public QInstance withEnforcePermissionsInCoreActions(Boolean enforcePermissionsInCoreActions)
   {
      this.enforcePermissionsInCoreActions = enforcePermissionsInCoreActions;
      return (this);
   }

}
