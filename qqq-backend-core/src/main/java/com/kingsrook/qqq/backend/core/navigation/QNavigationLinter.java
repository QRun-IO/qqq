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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppChildMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSection;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSectionRole;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessNavVisibility;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableNavRole;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** Enforceable Information Architecture (IA) linter for QQQ navigation trees.
 **
 ** Call {@link #lint(QInstance)} in unit/integration tests to prevent sidebar
 ** regressions such as bloated primary menus, stray scheduled or record-bound
 ** processes, exposed composition child tables, missing widgets, or overly long
 ** sidebar labels.
 *******************************************************************************/
public final class QNavigationLinter
{
   public static final int DEFAULT_MAX_PRIMARY_ITEMS    = 7;
   public static final int DEFAULT_MAX_HUB_CHILDREN     = 9;
   public static final int DEFAULT_MAX_NAV_LABEL_LENGTH = 26;

   public static final String RULE_MAX_PRIMARY_ITEMS      = "NAV001";
   public static final String RULE_MAX_HUB_CHILDREN       = "NAV002";
   public static final String RULE_NON_SIDEBAR_PROCESS    = "NAV003";
   public static final String RULE_CHILD_LINE_IN_PRIMARY  = "NAV004";
   public static final String RULE_NAV_LABEL_TOO_LONG     = "NAV005";
   public static final String RULE_MISSING_APP_WIDGETS    = "NAV006";
   public static final String RULE_DANGLING_SECTION_REF   = "NAV007";



   /*******************************************************************************
    ** Utility class; use static methods.
    *******************************************************************************/
   private QNavigationLinter()
   {
   }



   /*******************************************************************************
    ** Severity of a navigation lint finding.
    *******************************************************************************/
   public enum Severity
   {
      ERROR,
      WARNING
   }



   /*******************************************************************************
    ** Configurable IA budget thresholds.
    *******************************************************************************/
   public static class Budgets
   {
      private int     maxPrimaryItems             = DEFAULT_MAX_PRIMARY_ITEMS;
      private int     maxHubChildren              = DEFAULT_MAX_HUB_CHILDREN;
      private int     maxNavLabelLength           = DEFAULT_MAX_NAV_LABEL_LENGTH;
      private boolean disallowNonSidebarProcesses = true;
      private boolean disallowChildLineInPrimary  = true;
      private boolean requireWidgetsOnApps        = true;



      /*******************************************************************************
       ** Default IA budgets.
       *******************************************************************************/
      public static Budgets defaults()
      {
         return (new Budgets());
      }



      /*******************************************************************************
       ** Getter for maxPrimaryItems.
       *******************************************************************************/
      public int getMaxPrimaryItems()
      {
         return (maxPrimaryItems);
      }



      /*******************************************************************************
       ** Fluent setter for maxPrimaryItems.
       *******************************************************************************/
      public Budgets withMaxPrimaryItems(int maxPrimaryItems)
      {
         this.maxPrimaryItems = maxPrimaryItems;
         return (this);
      }



      /*******************************************************************************
       ** Getter for maxHubChildren.
       *******************************************************************************/
      public int getMaxHubChildren()
      {
         return (maxHubChildren);
      }



      /*******************************************************************************
       ** Fluent setter for maxHubChildren.
       *******************************************************************************/
      public Budgets withMaxHubChildren(int maxHubChildren)
      {
         this.maxHubChildren = maxHubChildren;
         return (this);
      }



      /*******************************************************************************
       ** Getter for maxNavLabelLength.
       *******************************************************************************/
      public int getMaxNavLabelLength()
      {
         return (maxNavLabelLength);
      }



      /*******************************************************************************
       ** Fluent setter for maxNavLabelLength.
       *******************************************************************************/
      public Budgets withMaxNavLabelLength(int maxNavLabelLength)
      {
         this.maxNavLabelLength = maxNavLabelLength;
         return (this);
      }



      /*******************************************************************************
       ** Getter for disallowNonSidebarProcesses.
       *******************************************************************************/
      public boolean isDisallowNonSidebarProcesses()
      {
         return (disallowNonSidebarProcesses);
      }



      /*******************************************************************************
       ** Fluent setter for disallowNonSidebarProcesses.
       *******************************************************************************/
      public Budgets withDisallowNonSidebarProcesses(boolean disallowNonSidebarProcesses)
      {
         this.disallowNonSidebarProcesses = disallowNonSidebarProcesses;
         return (this);
      }



      /*******************************************************************************
       ** Getter for disallowChildLineInPrimary.
       *******************************************************************************/
      public boolean isDisallowChildLineInPrimary()
      {
         return (disallowChildLineInPrimary);
      }



      /*******************************************************************************
       ** Fluent setter for disallowChildLineInPrimary.
       *******************************************************************************/
      public Budgets withDisallowChildLineInPrimary(boolean disallowChildLineInPrimary)
      {
         this.disallowChildLineInPrimary = disallowChildLineInPrimary;
         return (this);
      }



      /*******************************************************************************
       ** Getter for requireWidgetsOnApps.
       *******************************************************************************/
      public boolean isRequireWidgetsOnApps()
      {
         return (requireWidgetsOnApps);
      }



      /*******************************************************************************
       ** Fluent setter for requireWidgetsOnApps.
       *******************************************************************************/
      public Budgets withRequireWidgetsOnApps(boolean requireWidgetsOnApps)
      {
         this.requireWidgetsOnApps = requireWidgetsOnApps;
         return (this);
      }
   }



   /*******************************************************************************
    ** A single IA lint finding.
    *******************************************************************************/
   public record Finding(Severity severity, String ruleId, String appName, String itemName, String message)
   {
      @Override
      public String toString()
      {
         String target = itemName == null || itemName.isBlank() ? appName : appName + "/" + itemName;
         return ("[" + severity + " " + ruleId + "] " + target + ": " + message);
      }
   }



   /*******************************************************************************
    ** Aggregated lint report for a QInstance.
    *******************************************************************************/
   public static class Report
   {
      private final List<Finding> findings;



      /*******************************************************************************
       ** Constructor.
       *******************************************************************************/
      public Report(List<Finding> findings)
      {
         this.findings = List.copyOf(findings);
      }



      /*******************************************************************************
       ** All findings (errors and warnings).
       *******************************************************************************/
      public List<Finding> getFindings()
      {
         return (findings);
      }



      /*******************************************************************************
       ** Error-severity findings.
       *******************************************************************************/
      public List<Finding> getErrors()
      {
         return (findings.stream().filter(f -> f.severity() == Severity.ERROR).toList());
      }



      /*******************************************************************************
       ** Warning-severity findings.
       *******************************************************************************/
      public List<Finding> getWarnings()
      {
         return (findings.stream().filter(f -> f.severity() == Severity.WARNING).toList());
      }



      /*******************************************************************************
       ** True when any ERROR-severity finding is present.
       *******************************************************************************/
      public boolean hasErrors()
      {
         return (findings.stream().anyMatch(f -> f.severity() == Severity.ERROR));
      }



      /*******************************************************************************
       ** True when neither errors nor warnings were reported.
       *******************************************************************************/
      public boolean isClean()
      {
         return (findings.isEmpty());
      }



      /*******************************************************************************
       ** Human-readable multiline summary of all findings.
       *******************************************************************************/
      public String formatSummary()
      {
         if(findings.isEmpty())
         {
            return ("Navigation lint passed with 0 findings.");
         }
         return (findings.stream().map(Finding::toString).collect(Collectors.joining(System.lineSeparator())));
      }



      /*******************************************************************************
       ** Throw an AssertionError if any ERROR-level IA violations were found.
       *******************************************************************************/
      public void assertNoErrors()
      {
         List<Finding> errors = getErrors();
         if(!errors.isEmpty())
         {
            String details = errors.stream().map(Finding::toString).collect(Collectors.joining(System.lineSeparator()));
            throw (new AssertionError("Navigation IA lint failed with " + errors.size() + " error(s):" + System.lineSeparator() + details));
         }
      }
   }



   /*******************************************************************************
    ** Lint a QInstance against default IA budgets.
    *******************************************************************************/
   public static Report lint(QInstance qInstance)
   {
      return (lint(qInstance, Budgets.defaults()));
   }



   /*******************************************************************************
    ** Lint a QInstance against custom IA budgets.
    *******************************************************************************/
   public static Report lint(QInstance qInstance, Budgets budgets)
   {
      List<Finding> findings = new ArrayList<>();
      if(qInstance == null || qInstance.getApps() == null || qInstance.getApps().isEmpty())
      {
         return (new Report(findings));
      }

      Budgets effective = budgets == null ? Budgets.defaults() : budgets;
      Set<String> compositionChildTables = QSmartNavigation.findCompositionChildTables(qInstance);

      for(QAppMetaData app : qInstance.getApps().values())
      {
         lintApp(qInstance, app, effective, compositionChildTables, findings);
      }
      return (new Report(findings));
   }



   /*******************************************************************************
    ** Lint one app against all IA rules.
    *******************************************************************************/
   private static void lintApp(
      QInstance qInstance,
      QAppMetaData app,
      Budgets budgets,
      Set<String> compositionChildTables,
      List<Finding> findings)
   {
      checkLabelLength(app.getName(), null, app.getEffectiveNavLabel(), budgets, findings);

      List<QAppChildMetaData> children = CollectionUtils.nonNullList(app.getChildren());
      if(children.isEmpty())
      {
         return;
      }

      if(budgets.isRequireWidgetsOnApps() && CollectionUtils.nullSafeIsEmpty(app.getWidgets()))
      {
         findings.add(new Finding(Severity.WARNING, RULE_MISSING_APP_WIDGETS, app.getName(), null,
            "Navigable app has " + children.size() + " child item(s) but no dashboard widgets."));
      }

      Set<String> childTableNames = new HashSet<>();
      Set<String> childProcessNames = new HashSet<>();
      Set<String> childReportNames = new HashSet<>();
      Set<String> childAppNames = new HashSet<>();

      for(QAppChildMetaData child : children)
      {
         checkLabelLength(app.getName(), child.getName(), child.getEffectiveNavLabel(), budgets, findings);

         if(child instanceof QTableMetaData table)
         {
            childTableNames.add(table.getName());
         }
         else if(child instanceof QProcessMetaData process)
         {
            childProcessNames.add(process.getName());
            if(budgets.isDisallowNonSidebarProcesses())
            {
               QProcessNavVisibility visibility = QSmartNavigation.inferProcessNavVisibility(process);
               if(visibility != QProcessNavVisibility.SIDEBAR)
               {
                  findings.add(new Finding(Severity.ERROR, RULE_NON_SIDEBAR_PROCESS, app.getName(), process.getName(),
                     "Process has visibility " + visibility + " and should not appear in sidebar navigation."));
               }
            }
         }
         else if(child instanceof QReportMetaData report)
         {
            childReportNames.add(report.getName());
         }
         else if(child instanceof QAppMetaData childApp)
         {
            childAppNames.add(childApp.getName());
         }
      }

      List<QAppSection> sections = CollectionUtils.nonNullList(app.getSections());
      boolean hasGroupSections = sections.stream().anyMatch(s -> s.getEffectiveRole() == QAppSectionRole.GROUP);

      if(!childAppNames.isEmpty() && !hasGroupSections && childAppNames.size() > budgets.getMaxHubChildren())
      {
         findings.add(new Finding(Severity.ERROR, RULE_MAX_HUB_CHILDREN, app.getName(), null,
            "Hub app has " + childAppNames.size() + " direct child apps without GROUP sections (budget: " + budgets.getMaxHubChildren() + ")."));
      }

      Set<String> collapsedNames = new HashSet<>();
      Set<String> primarySectionNames = new HashSet<>();

      for(QAppSection section : sections)
      {
         validateSectionRefs(app.getName(), section, childTableNames, childProcessNames, childReportNames, childAppNames, findings);

         QAppSectionRole role = section.getEffectiveRole();
         boolean collapsed = Boolean.TRUE.equals(section.getEffectiveCollapsedByDefault());
         List<String> allInSection = new ArrayList<>();
         allInSection.addAll(CollectionUtils.nonNullList(section.getTables()));
         allInSection.addAll(CollectionUtils.nonNullList(section.getProcesses()));
         allInSection.addAll(CollectionUtils.nonNullList(section.getReports()));
         allInSection.addAll(CollectionUtils.nonNullList(section.getApps()));

         if(role == QAppSectionRole.PRIMARY)
         {
            primarySectionNames.addAll(allInSection);
         }
         else if(collapsed || role == QAppSectionRole.HISTORY || role == QAppSectionRole.SETTINGS)
         {
            collapsedNames.addAll(allInSection);
         }
      }

      ////////////////////////////////////////////////////////////////////////////
      // Evaluate leaf-level primary item count (non-app children not in        //
      // collapsed HISTORY/SETTINGS sections)                                   //
      ////////////////////////////////////////////////////////////////////////////
      int primaryLeafCount = 0;
      for(QAppChildMetaData child : children)
      {
         if(child instanceof QAppMetaData)
         {
            continue;
         }
         boolean inCollapsed = collapsedNames.contains(child.getName());
         if(!inCollapsed)
         {
            primaryLeafCount++;
            if(budgets.isDisallowChildLineInPrimary() && child instanceof QTableMetaData table)
            {
               QTableNavRole role = QSmartNavigation.inferTableNavRole(qInstance, table, compositionChildTables);
               if(role == QTableNavRole.CHILD_LINE)
               {
                  findings.add(new Finding(Severity.ERROR, RULE_CHILD_LINE_IN_PRIMARY, app.getName(), table.getName(),
                     "Composition child table is exposed in primary sidebar navigation instead of parent record child list."));
               }
            }
         }
      }

      if(primaryLeafCount > budgets.getMaxPrimaryItems())
      {
         findings.add(new Finding(Severity.ERROR, RULE_MAX_PRIMARY_ITEMS, app.getName(), null,
            "App has " + primaryLeafCount + " uncollapsed primary sidebar items (budget: " + budgets.getMaxPrimaryItems()
               + "). Split into focused workspaces or move tables to collapsed HISTORY/SETTINGS sections."));
      }
   }



   /*******************************************************************************
    ** Verify that every item listed in a section exists among the app's children.
    *******************************************************************************/
   private static void validateSectionRefs(
      String appName,
      QAppSection section,
      Set<String> childTables,
      Set<String> childProcesses,
      Set<String> childReports,
      Set<String> childApps,
      List<Finding> findings)
   {
      for(String t : CollectionUtils.nonNullList(section.getTables()))
      {
         if(!childTables.contains(t))
         {
            findings.add(new Finding(Severity.ERROR, RULE_DANGLING_SECTION_REF, appName, t,
               "Section '" + section.getName() + "' references table '" + t + "' which is not a child of this app."));
         }
      }
      for(String p : CollectionUtils.nonNullList(section.getProcesses()))
      {
         if(!childProcesses.contains(p))
         {
            findings.add(new Finding(Severity.ERROR, RULE_DANGLING_SECTION_REF, appName, p,
               "Section '" + section.getName() + "' references process '" + p + "' which is not a child of this app."));
         }
      }
      for(String r : CollectionUtils.nonNullList(section.getReports()))
      {
         if(!childReports.contains(r))
         {
            findings.add(new Finding(Severity.ERROR, RULE_DANGLING_SECTION_REF, appName, r,
               "Section '" + section.getName() + "' references report '" + r + "' which is not a child of this app."));
         }
      }
      for(String a : CollectionUtils.nonNullList(section.getApps()))
      {
         if(!childApps.contains(a))
         {
            findings.add(new Finding(Severity.ERROR, RULE_DANGLING_SECTION_REF, appName, a,
               "Section '" + section.getName() + "' references child app '" + a + "' which is not a child of this app."));
         }
      }
   }



   /*******************************************************************************
    ** Warn when an effective sidebar label exceeds the configured character budget.
    *******************************************************************************/
   private static void checkLabelLength(
      String appName,
      String itemName,
      String effectiveLabel,
      Budgets budgets,
      List<Finding> findings)
   {
      if(effectiveLabel != null && effectiveLabel.length() > budgets.getMaxNavLabelLength())
      {
         findings.add(new Finding(Severity.WARNING, RULE_NAV_LABEL_TOO_LONG, appName, itemName,
            "Effective nav label '" + effectiveLabel + "' is " + effectiveLabel.length()
               + " chars (budget: " + budgets.getMaxNavLabelLength() + "); set a shorter navLabel or label."));
      }
   }

}
