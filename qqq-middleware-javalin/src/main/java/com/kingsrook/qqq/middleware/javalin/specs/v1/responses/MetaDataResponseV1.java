/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.middleware.javalin.specs.v1.responses;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataOutput;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendWidgetMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.middleware.javalin.executors.io.MetaDataOutputInterface;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.ToSchema;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIDescription;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIExclude;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIListItems;
import com.kingsrook.qqq.middleware.javalin.schemabuilder.annotations.OpenAPIMapValueType;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.AppMetaData;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.AppTreeNode;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.Branding;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.HelpContentV1;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.ProcessMetaDataLight;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.ReportMetaData;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.SupplementalInstanceMetaData;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.TableMetaDataLight;


/*******************************************************************************
 **
 *******************************************************************************/
public class MetaDataResponseV1 implements MetaDataOutputInterface, ToSchema
{
   private Long metaDataGeneration;

   ///////////////////////////////////////////////////////////////////////////////
   // the environment values published to frontends (QRun-IO/qqq#730): exactly  //
   // these names, plus any name in the analytics namespace (ANALYTICS_*), which //
   // analytics provider plugins and the frontends' analytics opt-ins use.       //
   // Google Picker client IDs and browser API keys are public settings.         //
   // The APP_* names and QQQ_VERSION are the build facts a frontend shows a     //
   // signed-in user in its About dialog (which release of the application is    //
   // running): the application sets them, as QQQ_ENV_* or in code.              //
   ///////////////////////////////////////////////////////////////////////////////
   @OpenAPIExclude()
   public static final Set<String> PUBLISHED_ENVIRONMENT_VALUE_NAMES = Set.of(
      "ANALYTICS_PROVIDERS", "ANALYTICS_PLUGIN_SCRIPTS", "ANALYTICS_PLUGIN_SCRIPT_URLS",
      "GOOGLE_ANALYTICS_ENABLED", "GOOGLE_ANALYTICS_TRACKING_ID",
      "GOOGLE_APP_CLIENT_ID", "GOOGLE_APP_API_KEY",
      "POSTHOG_ENABLED", "POSTHOG_API_KEY", "POSTHOG_PROJECT_API_KEY", "POSTHOG_HOST",
      "APP_ENVIRONMENT", "APP_VERSION", "APP_COMMIT", "APP_BUILT_AT", "APP_STARTED_AT", "QQQ_VERSION");

   @OpenAPIExclude()
   public static final String PUBLISHED_ENVIRONMENT_VALUE_PREFIX = "ANALYTICS_";

   @OpenAPIDescription("Map of all apps within the QQQ Instance (that the user has permission to see that they exist).")
   @OpenAPIMapValueType(value = AppMetaData.class, useRef = true)
   private Map<String, AppMetaData> apps;

   @OpenAPIDescription("Tree of apps within the QQQ Instance, sorted and organized hierarchically, for presentation to a user.")
   @OpenAPIListItems(value = AppTreeNode.class, useRef = true)
   private List<AppTreeNode> appTree;

   @OpenAPIDescription("Map of all tables within the QQQ Instance (that the user has permission to see that they exist).")
   @OpenAPIMapValueType(value = TableMetaDataLight.class, useRef = true)
   private Map<String, TableMetaDataLight> tables;

   @OpenAPIDescription("Map of all processes within the QQQ Instance (that the user has permission to see that they exist).")
   @OpenAPIMapValueType(value = ProcessMetaDataLight.class, useRef = true)
   private Map<String, ProcessMetaDataLight> processes;

   @OpenAPIDescription("Map of all widgets within the QQQ Instance (that the user has permission to see that they exist).")
   @OpenAPIMapValueType(value = WidgetMetaData.class)
   private Map<String, WidgetMetaData> widgets;

   @OpenAPIDescription("Map of all reports within the QQQ Instance (that the user has permission to see that they exist).")
   @OpenAPIMapValueType(value = ReportMetaData.class)
   private Map<String, ReportMetaData> reports;

   @OpenAPIDescription("Application identity (names, logo, icon, accent colors and banners), when the instance defines it.")
   private Branding branding;

   @OpenAPIDescription("Settings from supplemental modules that a frontend may use (an explicit allow-list - not the supplemental meta-data objects themselves).  Omitted when the instance defines none of them.")
   private SupplementalInstanceMetaData supplementalInstanceMetaData;

   @OpenAPIDescription("Instance-level help content, by slot name (for example the query screen's bulkAddFilterValues and bulkAddFilterValuesPossibleValueSource slots).  Omitted when the instance defines none.")
   @OpenAPIMapValueType(value = HelpContentV1.class, useRef = true, array = true)
   private Map<String, List<HelpContentV1>> helpContents;
   @OpenAPIDescription("Environment values a frontend may use: Google Picker public browser settings GOOGLE_APP_CLIENT_ID and GOOGLE_APP_API_KEY, and the analytics settings (ANALYTICS_PROVIDERS, ANALYTICS_PLUGIN_SCRIPTS, ANALYTICS_PLUGIN_SCRIPT_URLS, GOOGLE_ANALYTICS_ENABLED, GOOGLE_ANALYTICS_TRACKING_ID, POSTHOG_ENABLED, POSTHOG_API_KEY, POSTHOG_PROJECT_API_KEY, POSTHOG_HOST, and any other ANALYTICS_* value), and the build facts of the running application for an About dialog (APP_ENVIRONMENT: the deployment's name; APP_VERSION: the application's release as deployed; APP_COMMIT: the commit it was built from; APP_BUILT_AT and APP_STARTED_AT: ISO-8601 instants of the build and of the server's start; QQQ_VERSION), from the instance's QQQ_ENV_* environment.  An explicit allow-list - never the whole environment.  Omitted when none are set.")
   @OpenAPIMapValueType(String.class)
   private Map<String, String> environmentValues;

   @OpenAPIDescription("Name of the app whose dashboard a frontend shows as the instance's home page (for example at /app/), when the instance designates one and the user may access that app.  Omitted otherwise, in which case the frontend uses its own default home page.")
   private String homeAppName;



   /*******************************************************************************
    ** The allow-listed environment values, sorted by name, or null when there are
    ** none (so the property is omitted).
    *******************************************************************************/
   static Map<String, String> publishedEnvironmentValues(Map<String, String> environmentValues)
   {
      Map<String, String> published = new TreeMap<>();
      for(Map.Entry<String, String> entry : CollectionUtils.nonNullMap(environmentValues).entrySet())
      {
         String name = entry.getKey();
         if(name != null && entry.getValue() != null && (PUBLISHED_ENVIRONMENT_VALUE_NAMES.contains(name) || name.startsWith(PUBLISHED_ENVIRONMENT_VALUE_PREFIX)))
         {
            published.put(name, entry.getValue());
         }
      }
      return (published.isEmpty() ? null : published);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void setMetaDataOutput(MetaDataOutput metaDataOutput)
   {
      metaDataGeneration = metaDataOutput.getMetaDataGeneration();
      apps = new HashMap<>();
      for(QFrontendAppMetaData app : CollectionUtils.nonNullMap(metaDataOutput.getApps()).values())
      {
         apps.put(app.getName(), new AppMetaData(app));
      }

      appTree = new ArrayList<>();
      for(com.kingsrook.qqq.backend.core.model.metadata.frontend.AppTreeNode app : CollectionUtils.nonNullList(metaDataOutput.getAppTree()))
      {
         appTree.add(new AppTreeNode(app));
      }

      tables = new HashMap<>();
      for(QFrontendTableMetaData table : CollectionUtils.nonNullMap(metaDataOutput.getTables()).values())
      {
         tables.put(table.getName(), new TableMetaDataLight(table));
      }

      processes = new HashMap<>();
      for(QFrontendProcessMetaData process : CollectionUtils.nonNullMap(metaDataOutput.getProcesses()).values())
      {
         processes.put(process.getName(), new ProcessMetaDataLight(process));
      }

      widgets = new HashMap<>();
      for(QFrontendWidgetMetaData widget : CollectionUtils.nonNullMap(metaDataOutput.getWidgets()).values())
      {
         widgets.put(widget.getName(), new WidgetMetaData(widget));
      }

      reports = new HashMap<>();
      for(QFrontendReportMetaData report : CollectionUtils.nonNullMap(metaDataOutput.getReports()).values())
      {
         reports.put(report.getName(), new ReportMetaData(report));
      }

      branding = metaDataOutput.getBranding() == null ? null : new Branding(metaDataOutput.getBranding());

      supplementalInstanceMetaData = SupplementalInstanceMetaData.of(metaDataOutput);

      helpContents = CollectionUtils.nullSafeHasContents(metaDataOutput.getHelpContents()) ? HelpContentV1.of(metaDataOutput.getHelpContents()) : null;
      environmentValues = publishedEnvironmentValues(metaDataOutput.getEnvironmentValues());
      homeAppName = metaDataOutput.getHomeAppName();
   }



   /*******************************************************************************
    ** Fluent setter for MetaDataOutput
    **
    *******************************************************************************/
   public MetaDataResponseV1 withMetaDataOutput(MetaDataOutput metaDataOutput)
   {
      setMetaDataOutput(metaDataOutput);
      return (this);
   }



   /*******************************************************************************
    ** Getter for apps
    **
    *******************************************************************************/
   public Map<String, AppMetaData> getApps()
   {
      return apps;
   }



   /*******************************************************************************
    ** Getter for appTree
    **
    *******************************************************************************/
   public List<AppTreeNode> getAppTree()
   {
      return appTree;
   }



   /*******************************************************************************
    ** Getter for tables
    **
    *******************************************************************************/
   public Map<String, TableMetaDataLight> getTables()
   {
      return tables;
   }



   /*******************************************************************************
    ** Getter for processes
    **
    *******************************************************************************/
   public Map<String, ProcessMetaDataLight> getProcesses()
   {
      return processes;
   }



   /*******************************************************************************
    ** Getter for widgets
    **
    *******************************************************************************/
   public Map<String, WidgetMetaData> getWidgets()
   {
      return widgets;
   }



   /*******************************************************************************
    ** Getter for reports
    **
    *******************************************************************************/
   public Map<String, ReportMetaData> getReports()
   {
      return reports;
   }



   /*******************************************************************************
    ** Getter for branding
    **
    *******************************************************************************/
   public Branding getBranding()
   {
      return branding;
   }



   /*******************************************************************************
    ** Getter for supplementalInstanceMetaData
    **
    *******************************************************************************/
   public SupplementalInstanceMetaData getSupplementalInstanceMetaData()
   {
      return supplementalInstanceMetaData;
   }



   /*******************************************************************************
    ** Getter for helpContents
    **
    *******************************************************************************/
   @JsonInclude(JsonInclude.Include.NON_NULL)
   public Map<String, List<HelpContentV1>> getHelpContents()
   {
      return helpContents;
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
    ** Getter for homeAppName
    **
    *******************************************************************************/
   public String getHomeAppName()
   {
      return homeAppName;
   }




   /*******************************************************************************
    ** Getter for metaDataGeneration
    *******************************************************************************/
   public Long getMetaDataGeneration()
   {
      return (this.metaDataGeneration);
   }



   /*******************************************************************************
    ** Setter for metaDataGeneration
    *******************************************************************************/
   public void setMetaDataGeneration(Long metaDataGeneration)
   {
      this.metaDataGeneration = metaDataGeneration;
   }



   /*******************************************************************************
    ** Fluent setter for metaDataGeneration
    *******************************************************************************/
   public MetaDataResponseV1 withMetaDataGeneration(Long metaDataGeneration)
   {
      setMetaDataGeneration(metaDataGeneration);
      return (this);
   }
}
