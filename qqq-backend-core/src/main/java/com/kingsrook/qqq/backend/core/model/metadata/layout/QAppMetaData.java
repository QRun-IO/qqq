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

package com.kingsrook.qqq.backend.core.model.metadata.layout;


import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.instances.QInstanceHelpContentManager;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.TopLevelMetaDataInterface;
import com.kingsrook.qqq.backend.core.model.metadata.help.HelpRole;
import com.kingsrook.qqq.backend.core.model.metadata.help.QHelpContent;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** MetaData definition of an App - an entity that organizes tables & processes
 ** and can be arranged hierarchically (e.g, apps can contain other apps).
 *******************************************************************************/
public class QAppMetaData implements QAppChildMetaData, MetaDataWithPermissionRules, TopLevelMetaDataInterface
{
   private List<String> keywords;

   public static final Integer DEFAULT_SORT_ORDER = 500;

   private String name;
   private String label;
   private String navLabel;

   private Integer sortOrder = DEFAULT_SORT_ORDER;

   private QPermissionRules permissionRules;

   private List<QAppChildMetaData> children;

   private String parentAppName;
   private QIcon  icon;

   private List<String>      widgets;
   private List<QAppSection> sections;

   private Map<String, Integer> childAppAffinities;

   private   Map<String, QSupplementalAppMetaData> supplementalMetaData;
   protected Map<String, List<QHelpContent>>       helpContent;



   /*******************************************************************************
    **
    *******************************************************************************/
   public QAppMetaData()
   {
   }



   /*******************************************************************************
    ** Getter for name
    **
    *******************************************************************************/
   public String getName()
   {
      return name;
   }



   /*******************************************************************************
    ** Setter for name
    **
    *******************************************************************************/
   public void setName(String name)
   {
      this.name = name;
   }



   /*******************************************************************************
    ** Fluent setter for name
    **
    *******************************************************************************/
   public QAppMetaData withName(String name)
   {
      this.name = name;
      return (this);
   }



   /*******************************************************************************
    ** Getter for label
    **
    *******************************************************************************/
   public String getLabel()
   {
      return label;
   }



   /*******************************************************************************
    ** Setter for label
    **
    *******************************************************************************/
   public void setLabel(String label)
   {
      this.label = label;
   }



   /*******************************************************************************
    ** Fluent setter for label
    **
    *******************************************************************************/
   public QAppMetaData withLabel(String label)
   {
      this.label = label;
      return (this);
   }



   /*******************************************************************************
    ** Getter for children
    **
    *******************************************************************************/
   public List<QAppChildMetaData> getChildren()
   {
      return children;
   }



   /*******************************************************************************
    ** Setter for children
    **
    *******************************************************************************/
   public void setChildren(List<QAppChildMetaData> children)
   {
      if(CollectionUtils.nullSafeHasContents(children))
      {
         for(QAppChildMetaData child : children)
         {
            addChild(child);
         }
      }
   }



   /*******************************************************************************
    ** Add a child to this app.
    **
    *******************************************************************************/
   public void addChild(QAppChildMetaData child)
   {
      if(this.children == null)
      {
         this.children = new ArrayList<>();
      }
      this.children.add(child);

      if(child instanceof QAppMetaData childApp)
      {
         childApp.setParentAppName(this.getName());
      }
   }



   /*******************************************************************************
    ** Fluently add a child to this app.
    **
    *******************************************************************************/
   public QAppMetaData withChild(QAppChildMetaData child)
   {
      addChild(child);
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for children
    **
    *******************************************************************************/
   public QAppMetaData withChildren(List<QAppChildMetaData> children)
   {
      setChildren(children);
      return (this);
   }



   /*******************************************************************************
    ** Getter for parentAppName
    **
    *******************************************************************************/
   public String getParentAppName()
   {
      return parentAppName;
   }



   /*******************************************************************************
    ** Setter for parentAppName
    **
    *******************************************************************************/
   public void setParentAppName(String parentAppName)
   {
      this.parentAppName = parentAppName;
   }



   /*******************************************************************************
    ** Getter for icon
    **
    *******************************************************************************/
   public QIcon getIcon()
   {
      return icon;
   }



   /*******************************************************************************
    ** Setter for icon
    **
    *******************************************************************************/
   public void setIcon(QIcon icon)
   {
      this.icon = icon;
   }



   /*******************************************************************************
    ** Fluent setter for icon
    **
    *******************************************************************************/
   public QAppMetaData withIcon(QIcon icon)
   {
      this.icon = icon;
      return (this);
   }



   /*******************************************************************************
    ** Getter for widgets
    **
    *******************************************************************************/
   public List<String> getWidgets()
   {
      return widgets;
   }



   /*******************************************************************************
    ** Setter for widgets
    **
    *******************************************************************************/
   public void setWidgets(List<String> widgets)
   {
      this.widgets = widgets;
   }



   /*******************************************************************************
    ** Fluent setter for widgets
    **
    *******************************************************************************/
   public QAppMetaData withWidgets(List<String> widgets)
   {
      this.widgets = widgets;
      return (this);
   }



   /*******************************************************************************
    ** Getter for sections
    **
    *******************************************************************************/
   public List<QAppSection> getSections()
   {
      return sections;
   }



   /*******************************************************************************
    ** Setter for sections
    **
    *******************************************************************************/
   public void setSections(List<QAppSection> sections)
   {
      this.sections = sections;
   }



   /*******************************************************************************
    ** Fluent setter for sections
    **
    *******************************************************************************/
   public QAppMetaData withSections(List<QAppSection> sections)
   {
      this.sections = sections;
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void addSection(QAppSection section)
   {
      if(this.sections == null)
      {
         this.sections = new ArrayList<>();
      }
      this.sections.add(section);
   }



   /*******************************************************************************
    ** Fluent setter for sections
    **
    *******************************************************************************/
   public QAppMetaData withSection(QAppSection section)
   {
      this.addSection(section);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QAppMetaData withSectionOfChildren(QAppSection section, Collection<? extends QAppChildMetaData> children)
   {
      this.addSection(section);

      for(QAppChildMetaData child : CollectionUtils.nonNullCollection(children))
      {
         withChild(child);
         if(child instanceof QTableMetaData)
         {
            section.withTable(child.getName());
         }
         else if(child instanceof QProcessMetaData)
         {
            section.withProcess(child.getName());
         }
         else if(child instanceof QReportMetaData)
         {
            section.withReport(child.getName());
         }
         else
         {
            throw new IllegalArgumentException("Unrecognized child type: " + child.getName());
         }
      }

      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QAppMetaData withSectionOfChildren(QAppSection section, QAppChildMetaData... children)
   {
      return (withSectionOfChildren(section, children == null ? null : Arrays.stream(children).toList()));
   }



   /*******************************************************************************
    ** Getter for permissionRules
    *******************************************************************************/
   public QPermissionRules getPermissionRules()
   {
      return (this.permissionRules);
   }



   /*******************************************************************************
    ** Setter for permissionRules
    *******************************************************************************/
   public void setPermissionRules(QPermissionRules permissionRules)
   {
      this.permissionRules = permissionRules;
   }



   /*******************************************************************************
    ** Fluent setter for permissionRules
    *******************************************************************************/
   public QAppMetaData withPermissionRules(QPermissionRules permissionRules)
   {
      this.permissionRules = permissionRules;
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void addSelfToInstance(QInstance qInstance)
   {
      qInstance.addApp(this);
   }



   /*******************************************************************************
    ** Getter for sortOrder
    *******************************************************************************/
   public Integer getSortOrder()
   {
      return (this.sortOrder);
   }



   /*******************************************************************************
    ** Setter for sortOrder
    *******************************************************************************/
   public void setSortOrder(Integer sortOrder)
   {
      this.sortOrder = sortOrder;
   }



   /*******************************************************************************
    ** Fluent setter for sortOrder
    *******************************************************************************/
   public QAppMetaData withSortOrder(Integer sortOrder)
   {
      this.sortOrder = sortOrder;
      return (this);
   }



   /*******************************************************************************
    ** Getter for supplementalMetaData
    *******************************************************************************/
   public Map<String, QSupplementalAppMetaData> getSupplementalMetaData()
   {
      return (this.supplementalMetaData);
   }



   /*******************************************************************************
    ** Setter for supplementalMetaData
    *******************************************************************************/
   public void setSupplementalMetaData(Map<String, QSupplementalAppMetaData> supplementalMetaData)
   {
      this.supplementalMetaData = supplementalMetaData;
   }



   /*******************************************************************************
    ** Fluent setter for supplementalMetaData
    *******************************************************************************/
   public QAppMetaData withSupplementalMetaData(QSupplementalAppMetaData supplementalMetaData)
   {
      if(this.supplementalMetaData == null)
      {
         this.supplementalMetaData = new HashMap<>();
      }
      this.supplementalMetaData.put(supplementalMetaData.getType(), supplementalMetaData);
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for supplementalMetaData
    *******************************************************************************/
   public QAppMetaData withSupplementalMetaData(Map<String, QSupplementalAppMetaData> supplementalMetaData)
   {
      this.supplementalMetaData = supplementalMetaData;
      return (this);
   }



   /***************************************************************************
    * set an appAffinity for a child.  Higher values are higher affinity, with
    * null (the default) considered the lowest. Tiebreaking behavior is not
    * specified and may differ by use-case (e.g., by front-end), though app
    * sort-order is recommended.
    *
    * <p>The purpose of this appAffinity is not about ordering the children of this
    * app - but rather - for cases where the same object (e.g. a table) is
    * referenced by multiple apps, and we want to control which app should be
    * displayed first when the object is referenced.</p>
    *
    * @param childName name of child (e.g., a table name) to set appAffinity for
    * @param appAffinity appAffinity level, or null to clear any existing appAffinity.
    *                 Higher values are higher affinity.  null is lowest.
    ***************************************************************************/
   public void setChildAppAffinity(String childName, Integer appAffinity)
   {
      if(this.childAppAffinities == null)
      {
         this.childAppAffinities = new HashMap<>();
      }

      this.childAppAffinities.put(childName, appAffinity);
   }



   /***************************************************************************
    * get the appAffinity assigned to this child (by name) for this app - null if not set.
    *
    * @param childName name of child (e.g., a table name) to get appAffinity for
    * @return appAffinity level, or null if not set.
    ***************************************************************************/
   public Integer getChildAppAffinity(String childName)
   {
      return (this.childAppAffinities == null ? null : this.childAppAffinities.get(childName));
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
   public QAppMetaData withHelpContent(Map<String, List<QHelpContent>> helpContent)
   {
      this.helpContent = helpContent;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for adding 1 helpContent (for a slot)
    *******************************************************************************/
   public QAppMetaData withHelpContent(String slot, QHelpContent helpContent)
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
    ** Search aliases: other words people use for this (old labels, jargon, vendor names).
    ** Clients match search on label, keywords and ancestor labels. Never displayed as the label.
    *******************************************************************************/
   public List<String> getKeywords()
   {
      return (this.keywords);
   }



   /*******************************************************************************
    ** Setter for keywords
    *******************************************************************************/
   public void setKeywords(List<String> keywords)
   {
      this.keywords = keywords;
   }



   /*******************************************************************************
    ** Fluent setter for keywords
    *******************************************************************************/
   public QAppMetaData withKeywords(List<String> keywords)
   {
      this.keywords = keywords;
      return (this);
   }



   /*******************************************************************************
    ** Append a search alias.
    *******************************************************************************/
   public QAppMetaData withKeyword(String keyword)
   {
      if(keywords == null)
      {
         keywords = new ArrayList<>();
      }
      keywords.add(keyword);
      return (this);
   }



   /*******************************************************************************
    ** Getter for navLabel
    *******************************************************************************/
   @Override
   public String getNavLabel()
   {
      return (this.navLabel);
   }



   /*******************************************************************************
    ** Setter for navLabel
    *******************************************************************************/
   public void setNavLabel(String navLabel)
   {
      this.navLabel = navLabel;
   }



   /*******************************************************************************
    ** Fluent setter for navLabel
    *******************************************************************************/
   public QAppMetaData withNavLabel(String navLabel)
   {
      this.navLabel = navLabel;
      return (this);
   }

}
