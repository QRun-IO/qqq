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

package com.kingsrook.qqq.backend.core.model.savedviews;


import java.util.List;
import java.util.function.Consumer;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.dashboard.widgets.ChildRecordListRenderer;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.audits.AuditLevel;
import com.kingsrook.qqq.backend.core.model.metadata.audits.QAuditRules;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaDataInterface;
import com.kingsrook.qqq.backend.core.model.metadata.fields.AdornmentType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.FieldAdornment;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QIcon;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.PVSValueFormatAndFields;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValueSource;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValueSourceType;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.sharing.ShareScopePossibleValueMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.sharing.ShareableAudienceType;
import com.kingsrook.qqq.backend.core.model.metadata.sharing.ShareableTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QFieldSection;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Tier;
import com.kingsrook.qqq.backend.core.model.metadata.tables.UniqueKey;
import com.kingsrook.qqq.backend.core.processes.implementations.savedviews.DeleteSavedViewProcess;
import com.kingsrook.qqq.backend.core.processes.implementations.savedviews.QuerySavedViewProcess;
import com.kingsrook.qqq.backend.core.processes.implementations.savedviews.StoreSavedViewProcess;


/*******************************************************************************
 * Define MetaData for the Saved Views functionality.
 *
 * <p>Optionally, sharing can be enabled (so a view created by one user can be
 * seen by other users (and or groups, etc, as defined by app-level customizations).
 * Similarly, an alternative presentation of some views as "Quick Saved Views" can
 * be enabled (e.g., show quick ones as one-tap buttons, vs. the rest in a dropdown
 * menu).</p>
 *
 * <p>An optional {@link RecordSecurityLock} is encouraged to be provided, to apply
 * to all the produced tables.  Applications may add additional fields
 * to these tables for custom security locks (in which case, they will need to
 * put their own {@link RecordSecurityLock} on the table)s.</p>
 *******************************************************************************/
public class SavedViewsMetaDataProvider
{
   public static final String SAVED_VIEW_JOIN_SHARED_SAVED_VIEW = "savedViewJoinSharedSavedView";
   public static final String SHARED_SAVED_VIEW_JOIN_SAVED_VIEW = "sharedSavedViewJoinSavedView";
   public static final String QUICK_SAVED_VIEW_JOIN_SAVED_VIEW = "quickSavedViewJoinSavedView";

   private boolean isShareSavedViewEnabled = true;
   private boolean isQuickSavedViewEnabled = false;

   private RecordSecurityLock userLevelRecordSecurityLock = null;


   /*******************************************************************************
    **
    *******************************************************************************/
   public void defineAll(QInstance instance, String backendName, Consumer<QTableMetaData> backendDetailEnricher) throws QException
   {
      instance.addTable(defineSavedViewTable(backendName, backendDetailEnricher));
      instance.addPossibleValueSource(defineSavedViewPossibleValueSource());
      instance.addProcess(QuerySavedViewProcess.getProcessMetaData());
      instance.addProcess(StoreSavedViewProcess.getProcessMetaData());
      instance.addProcess(DeleteSavedViewProcess.getProcessMetaData());

      if(isShareSavedViewEnabled)
      {
         instance.addTable(defineSharedSavedViewTable(backendName, backendDetailEnricher));
         instance.addJoin(defineSharedSavedViewJoinSavedView());
         instance.addJoin(defineSharedSavedViewJoinSavedView().flip().withName(SAVED_VIEW_JOIN_SHARED_SAVED_VIEW));
         instance.addWidget(defineSharedSavedViewJoinSavedViewWidget(instance));
         if(instance.getPossibleValueSource(ShareScopePossibleValueMetaDataProducer.NAME) == null)
         {
            instance.addPossibleValueSource(new ShareScopePossibleValueMetaDataProducer().produce(new QInstance()));
         }
      }

      if(isQuickSavedViewEnabled)
      {
         instance.addTable(defineQuickSavedViewTable(backendName, backendDetailEnricher));
         instance.addJoin(defineQuickSavedViewJoinSavedView());
         instance.addWidget(defineSavedViewJoinQuickSavedViewWidget(instance));
      }
   }



   /***************************************************************************
    *
    ***************************************************************************/
   private QWidgetMetaDataInterface defineSavedViewJoinQuickSavedViewWidget(QInstance instance)
   {
      return ChildRecordListRenderer.widgetMetaDataBuilder(instance.getJoin(QUICK_SAVED_VIEW_JOIN_SAVED_VIEW))
         .withLabel("Quick Views")
         .withFlipJoin(true)
         .withCanAddChildRecord(true)
         .getWidgetMetaData();
   }



   /***************************************************************************
    *
    ***************************************************************************/
   private QWidgetMetaDataInterface defineSharedSavedViewJoinSavedViewWidget(QInstance instance)
   {
      return ChildRecordListRenderer.widgetMetaDataBuilder(instance.getJoin(SHARED_SAVED_VIEW_JOIN_SAVED_VIEW))
         .withLabel("Shares")
         .withFlipJoin(true)
         .withCanAddChildRecord(true)
         .getWidgetMetaData();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QTableMetaData defineSavedViewTable(String backendName, Consumer<QTableMetaData> backendDetailEnricher) throws QException
   {
      RecordSecurityLock lock = null;
      if(userLevelRecordSecurityLock != null)
      {
         if(isShareSavedViewEnabled && !RecordSecurityLock.LockScope.WRITE.equals(userLevelRecordSecurityLock.getLockScope()))
         {
            RecordSecurityLock sharedUserIdLock = userLevelRecordSecurityLock.clone();
            sharedUserIdLock.setLockScope(RecordSecurityLock.LockScope.READ);
            sharedUserIdLock.setFieldName(SharedSavedView.TABLE_NAME + ".userId");
            sharedUserIdLock.setJoinNameChain(List.of(SHARED_SAVED_VIEW_JOIN_SAVED_VIEW));

            lock = new MultiRecordSecurityLock()
               .withOperator(MultiRecordSecurityLock.BooleanOperator.OR)
               .withLock(userLevelRecordSecurityLock)
               .withLock(sharedUserIdLock);
         }
         else
         {
            lock = userLevelRecordSecurityLock;
         }
      }

      QTableMetaData table = new QTableMetaData()
         .withName(SavedView.TABLE_NAME)
         .withLabel("View")
         .withIcon(new QIcon().withName("table_view"))
         .withRecordLabelFormat("%s")
         .withRecordLabelFields("label")
         .withBackendName(backendName)
         .withPrimaryKeyField("id")
         .withFieldsFromEntity(SavedView.class)
         .withRecordSecurityLock(lock)
         .withSection(new QFieldSection("identity", new QIcon().withName("badge"), Tier.T1, List.of("id", "label")))
         .withSection(new QFieldSection("data", new QIcon().withName("text_snippet"), Tier.T2, List.of("userId", "tableName", "viewJson")));

      if(isShareSavedViewEnabled)
      {
         table.withSection(new QFieldSection("shares", new QIcon().withName("share"), Tier.T2).withWidgetName(SHARED_SAVED_VIEW_JOIN_SAVED_VIEW));

         ////////////////////////////////////////////////////////////////////////
         // register the generic sharing metadata, so the built-in sharing     //
         // processes work with saved views (as with saved reports) - #527.    //
         ////////////////////////////////////////////////////////////////////////
         table.withShareableTableMetaData(new ShareableTableMetaData()
            .withSharedRecordTableName(SharedSavedView.TABLE_NAME)
            .withAssetIdFieldName("savedViewId")
            .withScopeFieldName("scope")
            .withThisTableOwnerIdFieldName("userId")
            .withAudienceType(new ShareableAudienceType().withName("user").withFieldName("userId")));
      }

      if(isQuickSavedViewEnabled)
      {
         table.withSection(new QFieldSection("quickViews", new QIcon().withName("dynamic_form"), Tier.T2).withWidgetName(QUICK_SAVED_VIEW_JOIN_SAVED_VIEW));
      }

      table.withSection(new QFieldSection("dates", new QIcon().withName("calendar_month"), Tier.T3, List.of("createDate", "modifyDate")));

      table.getField("viewJson").withFieldAdornment(new FieldAdornment(AdornmentType.CODE_EDITOR).withValue(AdornmentType.CodeEditorValues.languageMode("json")));

      table.withCustomizer(TableCustomizers.PRE_UPDATE_RECORD, new QCodeReference(SavedViewTableCustomizer.class));
      table.withCustomizer(TableCustomizers.PRE_DELETE_RECORD, new QCodeReference(SavedViewTableCustomizer.class));

      if(backendDetailEnricher != null)
      {
         backendDetailEnricher.accept(table);
      }

      return (table);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QPossibleValueSource defineSavedViewPossibleValueSource()
   {
      return new QPossibleValueSource()
         .withName(SavedView.TABLE_NAME)
         .withType(QPossibleValueSourceType.TABLE)
         .withTableName(SavedView.TABLE_NAME)
         .withValueFormatAndFields(PVSValueFormatAndFields.LABEL_ONLY)
         .withOrderByField("label");
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QTableMetaData defineSharedSavedViewTable(String backendName, Consumer<QTableMetaData> backendDetailEnricher) throws QException
   {
      RecordSecurityLock ownerLock = null;
      if(userLevelRecordSecurityLock != null)
      {
         ownerLock = userLevelRecordSecurityLock.clone()
            .withFieldName(SavedView.TABLE_NAME + ".userId")
            .withJoinNameChain(List.of(SAVED_VIEW_JOIN_SHARED_SAVED_VIEW));
      }

      QTableMetaData table = new QTableMetaData()
         .withName(SharedSavedView.TABLE_NAME)
         .withLabel("Shared View")
         .withIcon(new QIcon().withName("share"))
         .withRecordLabelFormat("%s")
         .withRecordLabelFields("savedViewId")
         .withBackendName(backendName)
         .withUniqueKey(new UniqueKey("savedViewId", "userId"))
         .withPrimaryKeyField("id")
         .withFieldsFromEntity(SharedSavedView.class)
         .withRecordSecurityLock(ownerLock)
         .withAuditRules(new QAuditRules().withAuditLevel(AuditLevel.FIELD))
         .withSection(new QFieldSection("identity", new QIcon().withName("badge"), Tier.T1, List.of("id", "savedViewId", "userId")))
         .withSection(new QFieldSection("data", new QIcon().withName("text_snippet"), Tier.T2, List.of("scope")))
         .withSection(new QFieldSection("dates", new QIcon().withName("calendar_month"), Tier.T3, List.of("createDate", "modifyDate")));

      if(backendDetailEnricher != null)
      {
         backendDetailEnricher.accept(table);
      }

      return (table);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QJoinMetaData defineSharedSavedViewJoinSavedView()
   {
      return (new QJoinMetaData()
         .withName(SHARED_SAVED_VIEW_JOIN_SAVED_VIEW)
         .withLeftTable(SharedSavedView.TABLE_NAME)
         .withRightTable(SavedView.TABLE_NAME)
         .withType(JoinType.MANY_TO_ONE)
         .withJoinOn(new JoinOn("savedViewId", "id")));
   }



   /***************************************************************************
    *
    ***************************************************************************/
   private QTableMetaData defineQuickSavedViewTable(String backendName, Consumer<QTableMetaData> backendDetailEnricher) throws QException
   {
      QTableMetaData table = new QTableMetaData()
         .withName(QuickSavedView.TABLE_NAME)
         .withLabel("Quick View")
         .withIcon(new QIcon().withName("dynamic_form"))
         .withRecordLabelFormat("%s")
         .withRecordLabelFields("label")
         .withBackendName(backendName)
         .withPrimaryKeyField("id")
         .withUniqueKey(new UniqueKey("savedViewId", "userId"))
         .withFieldsFromEntity(QuickSavedView.class)
         .withRecordSecurityLock(userLevelRecordSecurityLock)
         .withAuditRules(new QAuditRules().withAuditLevel(AuditLevel.FIELD))
         .withSection(new QFieldSection("identity", new QIcon().withName("badge"), Tier.T1, List.of("id", "label", "savedViewId")))
         .withSection(new QFieldSection("data", new QIcon().withName("text_snippet"), Tier.T2, List.of("userId", "sortOrder", "doCount")))
         .withSection(new QFieldSection("dates", new QIcon().withName("calendar_month"), Tier.T3, List.of("createDate", "modifyDate")));

      if(backendDetailEnricher != null)
      {
         backendDetailEnricher.accept(table);
      }

      return (table);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QJoinMetaData defineQuickSavedViewJoinSavedView()
   {
      return (new QJoinMetaData()
         .withName(QUICK_SAVED_VIEW_JOIN_SAVED_VIEW)
         .withLeftTable(QuickSavedView.TABLE_NAME)
         .withRightTable(SavedView.TABLE_NAME)
         .withType(JoinType.MANY_TO_ONE)
         .withJoinOn(new JoinOn("savedViewId", "id")));
   }



   /*******************************************************************************
    * Getter for isQuickSavedViewEnabled
    * @see #withIsQuickSavedViewEnabled(boolean)
    *******************************************************************************/
   public boolean getIsQuickSavedViewEnabled()
   {
      return (this.isQuickSavedViewEnabled);
   }



   /*******************************************************************************
    * Setter for isQuickSavedViewEnabled
    * @see #withIsQuickSavedViewEnabled(boolean)
    *******************************************************************************/
   public void setIsQuickSavedViewEnabled(boolean isQuickSavedViewEnabled)
   {
      this.isQuickSavedViewEnabled = isQuickSavedViewEnabled;
   }



   /*******************************************************************************
    * Fluent setter for isQuickSavedViewEnabled
    *
    * @param isQuickSavedViewEnabled
    * Controls if, when defineAll is called, whether to include Quick Saved Views
    * in the metadata definition.  default value is false
    * @return this
    *******************************************************************************/
   public SavedViewsMetaDataProvider withIsQuickSavedViewEnabled(boolean isQuickSavedViewEnabled)
   {
      this.isQuickSavedViewEnabled = isQuickSavedViewEnabled;
      return (this);
   }



   /*******************************************************************************
    * Getter for isShareSavedViewEnabled
    * @see #withIsShareSavedViewEnabled(boolean)
    *******************************************************************************/
   public boolean getIsShareSavedViewEnabled()
   {
      return (this.isShareSavedViewEnabled);
   }



   /*******************************************************************************
    * Setter for isShareSavedViewEnabled
    * @see #withIsShareSavedViewEnabled(boolean)
    *******************************************************************************/
   public void setIsShareSavedViewEnabled(boolean isShareSavedViewEnabled)
   {
      this.isShareSavedViewEnabled = isShareSavedViewEnabled;
   }



   /*******************************************************************************
    * Fluent setter for isShareSavedViewEnabled
    *
    * @param isShareSavedViewEnabled
    * Controls if, when defineAll is called, whether to include Shared Saved Views
    * in the metadata definition.  default value is true.
    * @return this
    *******************************************************************************/
   public SavedViewsMetaDataProvider withIsShareSavedViewEnabled(boolean isShareSavedViewEnabled)
   {
      this.isShareSavedViewEnabled = isShareSavedViewEnabled;
      return (this);
   }



   /*******************************************************************************
    * Getter for userLevelRecordSecurityLock
    * @see #withUserLevelRecordSecurityLock(RecordSecurityLock)
    *******************************************************************************/
   public RecordSecurityLock getUserLevelRecordSecurityLock()
   {
      return (this.userLevelRecordSecurityLock);
   }



   /*******************************************************************************
    * Setter for userLevelRecordSecurityLock
    * @see #withUserLevelRecordSecurityLock(RecordSecurityLock)
    *******************************************************************************/
   public void setUserLevelRecordSecurityLock(RecordSecurityLock userLevelRecordSecurityLock)
   {
      this.userLevelRecordSecurityLock = userLevelRecordSecurityLock;
   }



   /*******************************************************************************
    * Fluent setter for userLevelRecordSecurityLock
    *
    * @param userLevelRecordSecurityLock
    * @return this
    *******************************************************************************/
   public SavedViewsMetaDataProvider withUserLevelRecordSecurityLock(RecordSecurityLock userLevelRecordSecurityLock)
   {
      this.userLevelRecordSecurityLock = userLevelRecordSecurityLock;
      return (this);
   }


}
