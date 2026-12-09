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

package com.kingsrook.qqq.backend.core.navigation;


import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppChildMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSection;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSectionRole;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QIcon;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessNavVisibility;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitCategory;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableNavRole;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** Great-by-default navigation organizer for QQQ instances.
 **
 ** Automatically classifies tables into PRIMARY / CHILD_LINE / HISTORY / SETTINGS
 ** and processes into ACTION_ONLY / SCHEDULED_ONLY / SIDEBAR, curates each app
 ** into clean sections with HISTORY and SETTINGS collapsed by default, removes
 ** composition child tables and record/scheduled processes from sidebar menus,
 ** and optionally groups top-level QBit apps by QBitCategory with systemHealth
 ** pinned first under System & Operations.
 *******************************************************************************/
public final class QSmartNavigation
{
   public static final String SYSTEM_HEALTH_APP_NAME   = "systemHealth";
   public static final String OPERATIONS_HUB_APP_NAME  = "platformOperations";
   public static final String COMMERCE_HUB_APP_NAME    = "commerceHub";
   public static final String FULFILLMENT_HUB_APP_NAME = "fulfillmentHub";
   public static final String GROWTH_HUB_APP_NAME      = "contentGrowthHub";
   public static final String IDENTITY_HUB_APP_NAME    = "identityAccessHub";

   private static final List<String> CHILD_LINE_SUFFIXES = List.of(
      "_line", "_lines", "_item", "_items", "_entry", "_entries",
      "_detail", "_details", "_placement", "_placements", "_content", "_contents"
   );

   private static final List<String> HISTORY_SUFFIXES = List.of(
      "_log", "_logs", "_event", "_events", "_history", "_audit", "_audits",
      "_ledger", "_trace", "_traces", "_run", "_runs", "_delivery", "_deliveries",
      "_breach", "_breaches", "_transaction", "_transactions", "_result", "_results",
      "_attempt", "_attempts", "_turn", "_turns", "_snapshot", "_snapshots"
   );

   private static final List<String> SETTINGS_SUFFIXES = List.of(
      "_rule", "_rules", "_config", "_configuration", "_configurations",
      "_setting", "_settings", "_type", "_types", "_category", "_categories",
      "_rate", "_rates", "_template", "_templates", "_plan", "_plans",
      "_mapping", "_mappings", "_override", "_overrides", "_credential", "_credentials",
      "_profile", "_profiles", "_unit", "_units", "_uom", "_zone", "_zones",
      "_location", "_locations", "_region", "_regions", "_alias", "_aliases",
      "_schedule", "_schedules", "_policy", "_policies", "_tier", "_tiers",
      "_status", "_statuses", "_reason", "_reasons", "_standard", "_standards"
   );



   /*******************************************************************************
    ** Utility class; use static methods.
    *******************************************************************************/
   private QSmartNavigation()
   {
   }



   /*******************************************************************************
    ** Configuration options for QSmartNavigation.organize().
    *******************************************************************************/
   public static class Options
   {
      private boolean curateLeafAppSections               = true;
      private boolean pruneNonSidebarFromExistingSections = true;
      private boolean rebuildExistingSections             = false;
      private boolean groupByCategory                     = false;
      private boolean pinSystemHealthFirst                = true;
      private Set<String> preservedRootAppNames           = new HashSet<>();



      /*******************************************************************************
       ** Default safe options: curate leaf app sections and prune non-sidebar clutter,
       ** leaving custom top-level app hierarchy intact.
       *******************************************************************************/
      public static Options defaults()
      {
         return (new Options());
      }



      /*******************************************************************************
       ** Full automatic organization: curate leaf sections and group QBit apps by
       ** QBitCategory into standard top-level hubs.
       *******************************************************************************/
      public static Options fullAuto()
      {
         return (new Options().withGroupByCategory(true));
      }



      /*******************************************************************************
       ** Getter for curateLeafAppSections.
       *******************************************************************************/
      public boolean isCurateLeafAppSections()
      {
         return (curateLeafAppSections);
      }



      /*******************************************************************************
       ** Fluent setter for curateLeafAppSections.
       *******************************************************************************/
      public Options withCurateLeafAppSections(boolean curateLeafAppSections)
      {
         this.curateLeafAppSections = curateLeafAppSections;
         return (this);
      }



      /*******************************************************************************
       ** Getter for pruneNonSidebarFromExistingSections.
       *******************************************************************************/
      public boolean isPruneNonSidebarFromExistingSections()
      {
         return (pruneNonSidebarFromExistingSections);
      }



      /*******************************************************************************
       ** Fluent setter for pruneNonSidebarFromExistingSections.
       *******************************************************************************/
      public Options withPruneNonSidebarFromExistingSections(boolean pruneNonSidebarFromExistingSections)
      {
         this.pruneNonSidebarFromExistingSections = pruneNonSidebarFromExistingSections;
         return (this);
      }



      /*******************************************************************************
       ** Getter for rebuildExistingSections.
       *******************************************************************************/
      public boolean isRebuildExistingSections()
      {
         return (rebuildExistingSections);
      }



      /*******************************************************************************
       ** Fluent setter for rebuildExistingSections.
       *******************************************************************************/
      public Options withRebuildExistingSections(boolean rebuildExistingSections)
      {
         this.rebuildExistingSections = rebuildExistingSections;
         return (this);
      }



      /*******************************************************************************
       ** Getter for groupByCategory.
       *******************************************************************************/
      public boolean isGroupByCategory()
      {
         return (groupByCategory);
      }



      /*******************************************************************************
       ** Fluent setter for groupByCategory.
       *******************************************************************************/
      public Options withGroupByCategory(boolean groupByCategory)
      {
         this.groupByCategory = groupByCategory;
         return (this);
      }



      /*******************************************************************************
       ** Getter for pinSystemHealthFirst.
       *******************************************************************************/
      public boolean isPinSystemHealthFirst()
      {
         return (pinSystemHealthFirst);
      }



      /*******************************************************************************
       ** Fluent setter for pinSystemHealthFirst.
       *******************************************************************************/
      public Options withPinSystemHealthFirst(boolean pinSystemHealthFirst)
      {
         this.pinSystemHealthFirst = pinSystemHealthFirst;
         return (this);
      }



      /*******************************************************************************
       ** Getter for preservedRootAppNames.
       *******************************************************************************/
      public Set<String> getPreservedRootAppNames()
      {
         return (preservedRootAppNames);
      }



      /*******************************************************************************
       ** Fluent setter for preservedRootAppNames.
       *******************************************************************************/
      public Options withPreservedRootAppNames(Set<String> preservedRootAppNames)
      {
         this.preservedRootAppNames = preservedRootAppNames == null ? new HashSet<>() : new HashSet<>(preservedRootAppNames);
         return (this);
      }
   }



   /*******************************************************************************
    ** Organize navigation for a QInstance using default safe options.
    *******************************************************************************/
   public static void organize(QInstance qInstance)
   {
      organize(qInstance, Options.defaults());
   }



   /*******************************************************************************
    ** Organize navigation for a QInstance with the given options.
    *******************************************************************************/
   public static void organize(QInstance qInstance, Options options)
   {
      if(qInstance == null || qInstance.getApps() == null || qInstance.getApps().isEmpty())
      {
         return;
      }
      Options effective = options == null ? Options.defaults() : options;
      Set<String> compositionChildTables = findCompositionChildTables(qInstance);

      if(effective.isCurateLeafAppSections())
      {
         for(QAppMetaData app : new ArrayList<>(qInstance.getApps().values()))
         {
            curateApp(qInstance, app, effective, compositionChildTables);
         }
      }

      if(effective.isGroupByCategory())
      {
         groupTopLevelAppsByCategory(qInstance, effective);
      }

      if(effective.isPinSystemHealthFirst())
      {
         pinSystemHealthInOperationsHub(qInstance);
      }
   }



   /*******************************************************************************
    ** Infer the sidebar navigation role for a table.
    ** Explicit table.getNavRole() always wins.
    *******************************************************************************/
   public static QTableNavRole inferTableNavRole(QInstance qInstance, QTableMetaData table)
   {
      return (inferTableNavRole(qInstance, table, findCompositionChildTables(qInstance)));
   }



   /*******************************************************************************
    ** Infer the sidebar navigation role for a table using precomputed composition
    ** child-table names.
    *******************************************************************************/
   static QTableNavRole inferTableNavRole(QInstance qInstance, QTableMetaData table, Set<String> compositionChildTables)
   {
      if(table == null)
      {
         return (QTableNavRole.HIDDEN);
      }
      if(table.getNavRole() != null)
      {
         return (table.getNavRole());
      }
      if(table.getIsHidden())
      {
         return (QTableNavRole.HIDDEN);
      }

      String normalized = normalizeIdentifier(table.getName());
      if(compositionChildTables.contains(table.getName()) && matchesAnySuffix(normalized, CHILD_LINE_SUFFIXES))
      {
         return (QTableNavRole.CHILD_LINE);
      }
      if(isReadOnlyTable(qInstance, table) || matchesAnySuffix(normalized, HISTORY_SUFFIXES))
      {
         return (QTableNavRole.HISTORY);
      }
      if(matchesAnySuffix(normalized, SETTINGS_SUFFIXES))
      {
         return (QTableNavRole.SETTINGS);
      }
      return (QTableNavRole.PRIMARY);
   }



   /*******************************************************************************
    ** Infer sidebar visibility for a process.
    ** Explicit process.getNavVisibility() always wins.
    *******************************************************************************/
   public static QProcessNavVisibility inferProcessNavVisibility(QProcessMetaData process)
   {
      if(process == null)
      {
         return (QProcessNavVisibility.ACTION_ONLY);
      }
      if(process.getNavVisibility() != null)
      {
         return (process.getNavVisibility());
      }
      if(process.getIsHidden() || process.getSchedule() != null)
      {
         return (QProcessNavVisibility.SCHEDULED_ONLY);
      }
      if((process.getTableName() != null && !process.getTableName().isBlank())
         || (process.getMinInputRecords() != null && process.getMinInputRecords() > 0))
      {
         return (QProcessNavVisibility.ACTION_ONLY);
      }
      return (QProcessNavVisibility.SIDEBAR);
   }



   /*******************************************************************************
    ** Curate a single app's children and sections so CHILD_LINE/HIDDEN tables and
    ** ACTION_ONLY/SCHEDULED_ONLY processes stay out of sidebar menus, and HISTORY
    ** and SETTINGS are grouped into collapsed sections.
    *******************************************************************************/
   public static void curateApp(QInstance qInstance, QAppMetaData app)
   {
      curateApp(qInstance, app, Options.defaults(), findCompositionChildTables(qInstance));
   }



   /*******************************************************************************
    ** Curate a single app using precomputed composition child-table names.
    *******************************************************************************/
   static void curateApp(QInstance qInstance, QAppMetaData app, Options options, Set<String> compositionChildTables)
   {
      if(app == null || CollectionUtils.nullSafeIsEmpty(app.getChildren()))
      {
         return;
      }

      List<QAppChildMetaData> keptChildren = new ArrayList<>();
      Set<String> keptTableNames = new LinkedHashSet<>();
      Set<String> keptProcessNames = new LinkedHashSet<>();
      Set<String> keptReportNames = new LinkedHashSet<>();
      Set<String> keptAppNames = new LinkedHashSet<>();

      List<String> primaryTables = new ArrayList<>();
      List<String> historyTables = new ArrayList<>();
      List<String> settingsTables = new ArrayList<>();
      List<String> sidebarProcesses = new ArrayList<>();
      List<String> reports = new ArrayList<>();

      for(QAppChildMetaData child : app.getChildren())
      {
         if(child instanceof QTableMetaData table)
         {
            QTableNavRole role = inferTableNavRole(qInstance, table, compositionChildTables);
            if(role == QTableNavRole.CHILD_LINE || role == QTableNavRole.HIDDEN)
            {
               continue;
            }
            if(keptTableNames.add(table.getName()))
            {
               keptChildren.add(table);
               if(role == QTableNavRole.HISTORY)
               {
                  historyTables.add(table.getName());
               }
               else if(role == QTableNavRole.SETTINGS)
               {
                  settingsTables.add(table.getName());
               }
               else
               {
                  primaryTables.add(table.getName());
               }
            }
         }
         else if(child instanceof QProcessMetaData process)
         {
            QProcessNavVisibility visibility = inferProcessNavVisibility(process);
            if(visibility != QProcessNavVisibility.SIDEBAR)
            {
               continue;
            }
            if(keptProcessNames.add(process.getName()))
            {
               keptChildren.add(process);
               sidebarProcesses.add(process.getName());
            }
         }
         else if(child instanceof QReportMetaData report)
         {
            if(keptReportNames.add(report.getName()))
            {
               keptChildren.add(report);
               reports.add(report.getName());
            }
         }
         else if(child instanceof QAppMetaData childApp)
         {
            if(keptAppNames.add(childApp.getName()))
            {
               keptChildren.add(childApp);
            }
         }
      }

      ////////////////////////////////////////////////////////////////////////////
      // Clear before re-adding: QAppMetaData.setChildren() appends to the list //
      ////////////////////////////////////////////////////////////////////////////
      app.getChildren().clear();
      app.setChildren(keptChildren);

      boolean hasExistingSections = CollectionUtils.nullSafeHasContents(app.getSections());
      boolean hasGroupSections = hasExistingSections && app.getSections().stream()
         .anyMatch(section -> section.getEffectiveRole() == QAppSectionRole.GROUP);

      if(hasExistingSections && !options.isRebuildExistingSections())
      {
         if(options.isPruneNonSidebarFromExistingSections())
         {
            pruneSections(app, keptTableNames, keptProcessNames, keptReportNames, keptAppNames);
         }
         return;
      }

      if(hasGroupSections)
      {
         if(options.isPruneNonSidebarFromExistingSections())
         {
            pruneSections(app, keptTableNames, keptProcessNames, keptReportNames, keptAppNames);
         }
         return;
      }

      boolean hasSecondarySections = !historyTables.isEmpty() || !settingsTables.isEmpty();
      if(!hasSecondarySections)
      {
         if(options.isRebuildExistingSections())
         {
            app.setSections(null);
         }
         return;
      }

      List<QAppSection> builtSections = new ArrayList<>();
      if(!primaryTables.isEmpty() || !sidebarProcesses.isEmpty() || !reports.isEmpty())
      {
         QAppSection primary = new QAppSection()
            .withName("primary")
            .withLabel("")
            .withRole(QAppSectionRole.PRIMARY)
            .withCollapsedByDefault(false);
         if(!primaryTables.isEmpty())
         {
            primary.withTables(primaryTables);
         }
         if(!sidebarProcesses.isEmpty())
         {
            primary.withProcesses(sidebarProcesses);
         }
         if(!reports.isEmpty())
         {
            primary.withReports(reports);
         }
         builtSections.add(primary);
      }

      if(!historyTables.isEmpty())
      {
         builtSections.add(new QAppSection()
            .withName("history")
            .withLabel("History")
            .withRole(QAppSectionRole.HISTORY)
            .withCollapsedByDefault(true)
            .withTables(historyTables));
      }

      if(!settingsTables.isEmpty())
      {
         builtSections.add(new QAppSection()
            .withName("settings")
            .withLabel("Settings")
            .withRole(QAppSectionRole.SETTINGS)
            .withCollapsedByDefault(true)
            .withTables(settingsTables));
      }

      app.setSections(builtSections);
   }



   /*******************************************************************************
    ** Remove pruned items from existing sections and drop empty sections.
    *******************************************************************************/
   private static void pruneSections(
      QAppMetaData app,
      Set<String> keptTables,
      Set<String> keptProcesses,
      Set<String> keptReports,
      Set<String> keptApps)
   {
      List<QAppSection> cleaned = new ArrayList<>();
      for(QAppSection section : CollectionUtils.nonNullList(app.getSections()))
      {
         List<String> tables = filterList(section.getTables(), keptTables);
         List<String> processes = filterList(section.getProcesses(), keptProcesses);
         List<String> reports = filterList(section.getReports(), keptReports);
         List<String> apps = filterList(section.getApps(), keptApps);

         if(!tables.isEmpty() || !processes.isEmpty() || !reports.isEmpty() || !apps.isEmpty())
         {
            QAppSection copy = section.clone();
            copy.setTables(tables.isEmpty() ? null : tables);
            copy.setProcesses(processes.isEmpty() ? null : processes);
            copy.setReports(reports.isEmpty() ? null : reports);
            copy.setApps(apps.isEmpty() ? null : apps);
            cleaned.add(copy);
         }
      }
      app.setSections(cleaned.isEmpty() ? null : cleaned);
   }



   /*******************************************************************************
    ** Filter a list of names to only those present in the allowed set.
    *******************************************************************************/
   private static List<String> filterList(List<String> names, Set<String> allowed)
   {
      if(CollectionUtils.nullSafeIsEmpty(names))
      {
         return (List.of());
      }
      List<String> out = new ArrayList<>();
      for(String name : names)
      {
         if(allowed.contains(name))
         {
            out.add(name);
         }
      }
      return (out);
   }



   /*******************************************************************************
    ** Infer the QBitCategory of an app from its children's source QBits or well-known
    ** built-in app names.
    *******************************************************************************/
   public static QBitCategory inferAppCategory(QInstance qInstance, QAppMetaData app)
   {
      if(app == null)
      {
         return (null);
      }
      if(SYSTEM_HEALTH_APP_NAME.equals(app.getName()))
      {
         return (QBitCategory.MONITORING);
      }
      if(qInstance == null || CollectionUtils.nullSafeIsEmpty(qInstance.getQBits()))
      {
         return (null);
      }

      Map<String, QBitMetaData> qbitsByName = new HashMap<>();
      for(QBitMetaData qbit : qInstance.getQBits().values())
      {
         qbitsByName.put(qbit.getName(), qbit);
      }

      for(QAppChildMetaData child : CollectionUtils.nonNullList(app.getChildren()))
      {
         String sourceQBit = null;
         if(child instanceof QTableMetaData table)
         {
            sourceQBit = table.getSourceQBitName();
         }
         else if(child instanceof QProcessMetaData process)
         {
            sourceQBit = process.getSourceQBitName();
         }
         if(sourceQBit != null)
         {
            QBitMetaData qbit = qbitsByName.get(sourceQBit);
            if(qbit != null && qbit.getCategory() != null)
            {
               return (qbit.getCategory());
            }
         }
      }
      return (null);
   }



   /*******************************************************************************
    ** Group unparented QBit apps by QBitCategory into clean top-level hubs.
    *******************************************************************************/
   private static void groupTopLevelAppsByCategory(QInstance qInstance, Options options)
   {
      Map<QBitCategory, List<QAppMetaData>> grouped = new EnumMap<>(QBitCategory.class);
      Set<String> hubNames = Set.of(
         COMMERCE_HUB_APP_NAME, FULFILLMENT_HUB_APP_NAME, GROWTH_HUB_APP_NAME,
         IDENTITY_HUB_APP_NAME, OPERATIONS_HUB_APP_NAME
      );

      for(QAppMetaData app : new ArrayList<>(qInstance.getApps().values()))
      {
         if(app.getParentAppName() != null || hubNames.contains(app.getName())
            || options.getPreservedRootAppNames().contains(app.getName()))
         {
            continue;
         }
         QBitCategory category = inferAppCategory(qInstance, app);
         if(category == null || category == QBitCategory.BUSINESS)
         {
            continue;
         }
         grouped.computeIfAbsent(category, ignored -> new ArrayList<>()).add(app);
      }

      attachCategoryHub(qInstance, COMMERCE_HUB_APP_NAME, "Commerce & Orders", new QIcon("shopping_cart"), 200,
         grouped.getOrDefault(QBitCategory.COMMERCE, List.of()));
      attachCategoryHub(qInstance, FULFILLMENT_HUB_APP_NAME, "Fulfillment", new QIcon("local_shipping"), 300,
         grouped.getOrDefault(QBitCategory.FULFILLMENT, List.of()));
      attachCategoryHub(qInstance, GROWTH_HUB_APP_NAME, "Content & Growth", new QIcon("campaign"), 400,
         grouped.getOrDefault(QBitCategory.CONTENT_GROWTH, List.of()));
      attachCategoryHub(qInstance, IDENTITY_HUB_APP_NAME, "Identity & Access", new QIcon("admin_panel_settings"), 500,
         grouped.getOrDefault(QBitCategory.IDENTITY_SECURITY, List.of()));

      Map<QBitCategory, List<QAppMetaData>> opsGroups = new LinkedHashMap<>();
      opsGroups.put(QBitCategory.MONITORING, grouped.getOrDefault(QBitCategory.MONITORING, List.of()));
      opsGroups.put(QBitCategory.OPERATIONS, grouped.getOrDefault(QBitCategory.OPERATIONS, List.of()));
      opsGroups.put(QBitCategory.INFRASTRUCTURE, grouped.getOrDefault(QBitCategory.INFRASTRUCTURE, List.of()));
      opsGroups.put(QBitCategory.DATA_SEARCH, grouped.getOrDefault(QBitCategory.DATA_SEARCH, List.of()));
      opsGroups.put(QBitCategory.AI_PRODUCTIVITY, grouped.getOrDefault(QBitCategory.AI_PRODUCTIVITY, List.of()));

      int totalOpsApps = opsGroups.values().stream().mapToInt(List::size).sum();
      if(totalOpsApps == 0)
      {
         return;
      }

      QAppMetaData opsHub = qInstance.getApp(OPERATIONS_HUB_APP_NAME);
      if(opsHub == null)
      {
         opsHub = new QAppMetaData()
            .withName(OPERATIONS_HUB_APP_NAME)
            .withLabel("System & Operations")
            .withIcon(new QIcon("tune"))
            .withSortOrder(900);
         qInstance.addApp(opsHub);
      }

      List<QAppSection> opsSections = new ArrayList<>();
      for(Map.Entry<QBitCategory, List<QAppMetaData>> entry : opsGroups.entrySet())
      {
         List<QAppMetaData> apps = entry.getValue();
         if(apps.isEmpty())
         {
            continue;
         }
         List<String> sectionAppNames = new ArrayList<>();
         for(QAppMetaData childApp : apps)
         {
            if(SYSTEM_HEALTH_APP_NAME.equals(childApp.getName()))
            {
               opsHub.addChild(childApp);
               sectionAppNames.add(0, childApp.getName());
            }
            else
            {
               opsHub.addChild(childApp);
               sectionAppNames.add(childApp.getName());
            }
         }
         if(totalOpsApps > 5)
         {
            opsSections.add(new QAppSection()
               .withName(opsSectionName(entry.getKey()))
               .withLabel(opsSectionLabel(entry.getKey()))
               .withRole(QAppSectionRole.GROUP)
               .withCollapsedByDefault(entry.getKey() != QBitCategory.MONITORING)
               .withApps(sectionAppNames));
         }
      }
      if(!opsSections.isEmpty())
      {
         opsHub.setSections(opsSections);
      }
   }



   /*******************************************************************************
    ** Attach child apps to a domain hub when 2 or more apps exist for that domain
    ** (single apps stay directly at top level to avoid redundant 1-item wrappers).
    *******************************************************************************/
   private static void attachCategoryHub(
      QInstance qInstance,
      String hubName,
      String hubLabel,
      QIcon icon,
      int sortOrder,
      List<QAppMetaData> apps)
   {
      if(apps.size() < 2)
      {
         return;
      }
      QAppMetaData hub = qInstance.getApp(hubName);
      if(hub == null)
      {
         hub = new QAppMetaData()
            .withName(hubName)
            .withLabel(hubLabel)
            .withIcon(icon)
            .withSortOrder(sortOrder);
         qInstance.addApp(hub);
      }
      for(QAppMetaData childApp : apps)
      {
         hub.addChild(childApp);
      }
   }



   /*******************************************************************************
    ** Ensure systemHealth is pinned first in whichever parent operations hub holds it.
    *******************************************************************************/
   private static void pinSystemHealthInOperationsHub(QInstance qInstance)
   {
      QAppMetaData healthApp = qInstance.getApp(SYSTEM_HEALTH_APP_NAME);
      if(healthApp == null || healthApp.getParentAppName() == null)
      {
         return;
      }
      QAppMetaData parent = qInstance.getApp(healthApp.getParentAppName());
      if(parent == null || CollectionUtils.nullSafeIsEmpty(parent.getChildren()))
      {
         return;
      }
      List<QAppChildMetaData> children = parent.getChildren();
      int idx = -1;
      for(int i = 0; i < children.size(); i++)
      {
         if(children.get(i) instanceof QAppMetaData a && SYSTEM_HEALTH_APP_NAME.equals(a.getName()))
         {
            idx = i;
            break;
         }
      }
      if(idx > 0)
      {
         QAppChildMetaData item = children.remove(idx);
         children.add(0, item);
      }
   }



   /*******************************************************************************
    ** Find all tables referenced as the right-hand side of a ONE_TO_MANY association.
    *******************************************************************************/
   static Set<String> findCompositionChildTables(QInstance qInstance)
   {
      Set<String> childTables = new HashSet<>();
      if(qInstance == null || qInstance.getTables() == null)
      {
         return (childTables);
      }
      for(QTableMetaData table : qInstance.getTables().values())
      {
         for(Association association : CollectionUtils.nonNullList(table.getAssociations()))
         {
            String associatedTable = association.getAssociatedTableName();
            if(associatedTable == null || associatedTable.equals(table.getName()))
            {
               continue;
            }
            if(association.getJoinName() != null)
            {
               QJoinMetaData join = qInstance.getJoin(association.getJoinName());
               if(join == null || join.getType() == JoinType.ONE_TO_MANY)
               {
                  childTables.add(associatedTable);
               }
            }
            else
            {
               childTables.add(associatedTable);
            }
         }
      }
      return (childTables);
   }



   /*******************************************************************************
    ** Check whether a table explicitly disables both INSERT and UPDATE capabilities
    ** (characteristic of system-written append-only logs and audit trails).
    *******************************************************************************/
   private static boolean isReadOnlyTable(QInstance qInstance, QTableMetaData table)
   {
      QBackendMetaData backend = qInstance == null ? null : qInstance.getBackendForTable(table.getName());
      if(backend != null)
      {
         return (!table.isCapabilityEnabled(backend, Capability.TABLE_INSERT)
            && !table.isCapabilityEnabled(backend, Capability.TABLE_UPDATE));
      }
      Set<Capability> disabled = table.getDisabledCapabilities();
      return (disabled != null
         && disabled.contains(Capability.TABLE_INSERT)
         && disabled.contains(Capability.TABLE_UPDATE));
   }



   /*******************************************************************************
    ** Convert camelCase or snake_case identifier to lowercase snake_case for suffix matching.
    *******************************************************************************/
   private static String normalizeIdentifier(String name)
   {
      if(name == null)
      {
         return ("");
      }
      return (name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT));
   }



   /*******************************************************************************
    ** Check whether a normalized identifier ends with any of the candidate suffixes.
    *******************************************************************************/
   private static boolean matchesAnySuffix(String normalized, List<String> suffixes)
   {
      for(String suffix : suffixes)
      {
         if(normalized.endsWith(suffix))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Map operations category to a clean section name.
    *******************************************************************************/
   private static String opsSectionName(QBitCategory category)
   {
      return switch(category)
      {
         case MONITORING -> "monitoring";
         case OPERATIONS -> "automation";
         case INFRASTRUCTURE -> "infrastructure";
         case DATA_SEARCH -> "dataSearch";
         case AI_PRODUCTIVITY -> "aiProductivity";
         default -> category.name().toLowerCase(Locale.ROOT);
      };
   }



   /*******************************************************************************
    ** Map operations category to a concise section label.
    *******************************************************************************/
   private static String opsSectionLabel(QBitCategory category)
   {
      return switch(category)
      {
         case MONITORING -> "Monitoring & Audit";
         case OPERATIONS -> "Automation & Jobs";
         case INFRASTRUCTURE -> "Infrastructure";
         case DATA_SEARCH -> "Data & Search";
         case AI_PRODUCTIVITY -> "AI & Productivity";
         default -> category.name();
      };
   }

}
