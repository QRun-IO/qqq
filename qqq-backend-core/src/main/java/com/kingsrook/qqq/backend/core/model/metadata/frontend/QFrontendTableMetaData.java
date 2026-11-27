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

package com.kingsrook.qqq.backend.core.model.metadata.frontend;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.kingsrook.qqq.backend.core.actions.collaboration.RuntimeMetaDataOverlay;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.TableMetaDataPersonalizerAction;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessTier;
import com.kingsrook.qqq.backend.core.actions.records.features.RecordFeatureSummaryHelper;
import com.kingsrook.qqq.backend.core.actions.tables.picker.RelatedRecordPickerAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.TableMetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.expressions.CurrentUser;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.collaboration.FrontendRecordFeatures;
import com.kingsrook.qqq.backend.core.model.metadata.collaboration.RecordFeature;
import com.kingsrook.qqq.backend.core.model.metadata.collaboration.RecordOwnership;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.help.HelpContentVisibility;
import com.kingsrook.qqq.backend.core.model.metadata.help.QHelpContent;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QIcon;
import com.kingsrook.qqq.backend.core.model.metadata.menus.QMenu;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.sharing.ShareableTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.ExposedJoin;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QFieldSection;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QSupplementalTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.picker.QRelatedRecordPicker;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 * Version of QTableMetaData that's meant for transmitting to a frontend.
 * e.g., it excludes backend-only details.
 *
 *******************************************************************************/
@JsonInclude(Include.NON_NULL)
public class QFrontendTableMetaData
{
   private FrontendRecordFeatures recordFeatures;
   private List<QFrontendBuiltInView> builtInViews;
   private Long metaDataGeneration;

   private static final QLogger LOG = QLogger.getLogger(QFrontendTableMetaData.class);

   private boolean hasRestrictedFields;

   private String  name;
   private String  label;
   private boolean isHidden;
   private String  primaryKeyField;
   private QIcon   icon;

   private Map<String, QFrontendFieldMetaData>        fields;
   private Map<String, QFrontendVirtualFieldMetaData> virtualFields;

   private List<QFieldSection>                     sections;
   private List<String>                            searchFields;
   private List<QFrontendExposedJoin>              exposedJoins;
   private List<QFrontendAssociation>              associations;
   private Map<String, QSupplementalTableMetaData> supplementalTableMetaData;
   private Set<String>                             capabilities;

   private boolean readPermission;
   private boolean insertPermission;
   private boolean editPermission;
   private boolean deletePermission;

   private boolean usesVariants;
   private String  variantTableLabel;

   private ShareableTableMetaData          shareableTableMetaData;
   private Map<String, List<QHelpContent>> helpContents;
   private List<QMenu>                     menus;

   private List<QFrontendRelatedRecordPicker> relatedRecordPickers;
   private String                             quickCreateSectionName;

   //////////////////////////////////////////////////////////////////////////////////
   // do not add setters.  take values from the source-object in the constructor!! //
   //////////////////////////////////////////////////////////////////////////////////

   /***************************************************************************
    ** standard constructor - uses all fields on the table.
    ***************************************************************************/
   public QFrontendTableMetaData(AbstractActionInput actionInput, QBackendMetaData backendForTable, QTableMetaData tableMetaData, boolean includeFullMetaData, boolean includeJoins)
   {
      this(actionInput, backendForTable, tableMetaData, includeFullMetaData, includeJoins, tableMetaData.getFields());
   }



   /*******************************************************************************
    ** alternative constructor - takes a map of fields to use (e.g., for an old
    ** api version of the table w/ different fields!)
    *******************************************************************************/
   public QFrontendTableMetaData(AbstractActionInput actionInput, QBackendMetaData backendForTable, QTableMetaData tableMetaData, boolean includeFullMetaData, boolean includeJoins, Map<String, QFieldMetaData> overrideFields)
   {
      boolean enforceFieldAccess = CorePermissionEnforcer.shouldEnforceFieldAccess(actionInput);
      this.recordFeatures = RecordFeatureSummaryHelper.frontend(QContext.getQInstance(), tableMetaData);
      if(recordFeatures != null && recordFeatures.getFeatures().contains(RecordFeature.ASSIGNMENT) && recordFeatures.getOwnership() != null)
      {
         RecordOwnership ownership = recordFeatures.getOwnership();
         QQueryFilter filter = new QQueryFilter().withBooleanOperator(QQueryFilter.BooleanOperator.OR);
         if(ownership.getOwnerFieldName() != null)
         {
            filter.addCriteria(new QFilterCriteria(ownership.getOwnerFieldName(), QCriteriaOperator.EQUALS, new CurrentUser()));
         }
         if(ownership.getAssigneeFieldName() != null)
         {
            filter.addCriteria(new QFilterCriteria(ownership.getAssigneeFieldName(), QCriteriaOperator.EQUALS, new CurrentUser()));
         }
         if(filter.hasAnyCriteria())
         {
            builtInViews = List.of(new QFrontendBuiltInView().withName("myRecords").withLabel("My records").withFilter(filter));
         }
      }
      this.metaDataGeneration = RuntimeMetaDataOverlay.getGeneration(QContext.getQInstance());
      this.name = tableMetaData.getName();
      QTableMetaData accessTable = QContext.getQInstance().getTable(tableMetaData.getName());
      this.hasRestrictedFields = enforceFieldAccess && FieldAccessHelper.getTiers(accessTable == null ? tableMetaData : accessTable).values().stream().anyMatch(tier -> tier != FieldAccessTier.FULL);
      this.label = tableMetaData.getLabel();
      this.isHidden = tableMetaData.getIsHidden();

      Map<String, QFieldMetaData> inputFields = overrideFields == null ? tableMetaData.getFields() : overrideFields;

      if(includeFullMetaData)
      {
         this.primaryKeyField = tableMetaData.getPrimaryKeyField();
         this.fields = new HashMap<>();
         for(String fieldName : inputFields.keySet())
         {
            QFieldMetaData field = inputFields.get(fieldName);
            if(!field.getIsHidden() && (!enforceFieldAccess || FieldAccessHelper.getDecision(tableMetaData, field).tier().isInMetaData()))
            {
               this.fields.put(fieldName, new QFrontendFieldMetaData(field, enforceFieldAccess ? FieldAccessHelper.getDecision(tableMetaData, field) : com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessDecision.FULL));
            }
         }

         this.virtualFields = new HashMap<>();
         for(Map.Entry<String, QVirtualFieldMetaData> entry : CollectionUtils.nonNullMap(tableMetaData.getVirtualFields()).entrySet())
         {
            QVirtualFieldMetaData field = entry.getValue();
            if(!field.getIsHidden() && (!enforceFieldAccess || FieldAccessHelper.getDecision(tableMetaData, field).tier().isInMetaData()))
            {
               this.virtualFields.put(entry.getKey(), new QFrontendVirtualFieldMetaData(field, enforceFieldAccess ? FieldAccessHelper.getDecision(tableMetaData, field) : com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessDecision.FULL));
            }
         }

         this.sections = new ArrayList<>();
         for(QFieldSection section : CollectionUtils.nonNullList(tableMetaData.getSections()))
         {
            QFieldSection copy = section.clone();
            copy.setHelpContents(HelpContentVisibility.filter(section.getHelpContents()));
            this.sections.add(copy);
         }
         this.associations = new ArrayList<>();
         for(Association association : CollectionUtils.nonNullList(tableMetaData.getAssociations()))
         {
            this.associations.add(new QFrontendAssociation(association, QContext.getQInstance().getJoin(association.getJoinName())));
         }

         this.shareableTableMetaData = tableMetaData.getShareableTableMetaData();

         this.menus = tableMetaData.getMenus();

         this.quickCreateSectionName = tableMetaData.getQuickCreateSectionName();
         setRelatedRecordPickers(actionInput, tableMetaData);
      }

      if(includeJoins)
      {
         QInstance qInstance = QContext.getQInstance();

         this.exposedJoins = new ArrayList<>();
         for(ExposedJoin exposedJoin : CollectionUtils.nonNullList(tableMetaData.getExposedJoins()))
         {
            try
            {
               QFrontendExposedJoin frontendExposedJoin = new QFrontendExposedJoin();

               QTableMetaData joinTable = qInstance.getTable(exposedJoin.getJoinTable());

               /////////////////////////////////////////////////////////////////////////////////////////////////////
               // apply personalizations to the exposed join table - so user only sees fields they're supposed to //
               /////////////////////////////////////////////////////////////////////////////////////////////////////
               TableMetaDataInput tableMetaDataInput = new TableMetaDataInput();
               tableMetaDataInput.setTableName(joinTable.getName());
               if(actionInput instanceof AbstractTableActionInput abstractTableActionInput)
               {
                  tableMetaDataInput.setInputSource(abstractTableActionInput.getInputSource());
               }
               joinTable = TableMetaDataPersonalizerAction.execute(tableMetaDataInput);

               frontendExposedJoin.setLabel(exposedJoin.getLabel());
               frontendExposedJoin.setIsMany(exposedJoin.getIsMany());
               frontendExposedJoin.setJoinTable(new QFrontendTableMetaData(actionInput, backendForTable, joinTable, includeFullMetaData, false));
               for(String joinName : exposedJoin.getJoinPath())
               {
                  frontendExposedJoin.addJoin(qInstance.getJoin(joinName));
               }

               this.exposedJoins.add(frontendExposedJoin);
            }
            catch(Exception e)
            {
               LOG.warn("Error setting up exposed join", e, logPair("tableName", tableMetaData.getName()), logPair("joinTable", exposedJoin.getJoinTable()));
            }
         }
      }

      ////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // include supplemental meta data, based on if it's meant for full or partial frontend meta-data requests //
      ////////////////////////////////////////////////////////////////////////////////////////////////////////////
      for(QSupplementalTableMetaData supplementalTableMetaData : CollectionUtils.nonNullMap(tableMetaData.getSupplementalMetaData()).values())
      {
         boolean include;
         if(includeFullMetaData)
         {
            include = supplementalTableMetaData.includeInFullFrontendMetaData();
         }
         else
         {
            include = supplementalTableMetaData.includeInPartialFrontendMetaData();
         }

         if(include)
         {
            this.supplementalTableMetaData = Objects.requireNonNullElseGet(this.supplementalTableMetaData, HashMap::new);
            this.supplementalTableMetaData.put(supplementalTableMetaData.getType(), supplementalTableMetaData);
         }
      }

      this.icon = tableMetaData.getIcon();

      setCapabilities(backendForTable, tableMetaData);

      readPermission = PermissionsHelper.hasTablePermission(actionInput, tableMetaData.getName(), TablePermissionSubType.READ);
      insertPermission = hasWritePermission(actionInput, tableMetaData, TablePermissionSubType.INSERT);
      editPermission = hasWritePermission(actionInput, tableMetaData, TablePermissionSubType.EDIT);
      deletePermission = hasWritePermission(actionInput, tableMetaData, TablePermissionSubType.DELETE);

      ///////////////////////////////////////////////////////////////////////////////
      // advertise search fields only to sessions that may search (read) the table //
      ///////////////////////////////////////////////////////////////////////////////
      if(readPermission && CollectionUtils.nullSafeHasContents(tableMetaData.getSearchFields()))
      {
         this.searchFields = new ArrayList<>(tableMetaData.getSearchFields());

         ////////////////////////////////////////////////////////////////////////
         // record search never matches restricted fields, so don't offer them //
         ////////////////////////////////////////////////////////////////////////
         if(enforceFieldAccess)
         {
            QTableMetaData searchAccessTable = accessTable == null ? tableMetaData : accessTable;
            this.searchFields.removeIf(fieldName -> !FieldAccessHelper.getTier(searchAccessTable, fieldName).canQuickSearch());
         }
      }

      QBackendMetaData backend = QContext.getQInstance().getBackend(tableMetaData.getBackendName());
      if(backend != null && backend.getUsesVariants())
      {
         usesVariants = true;
         variantTableLabel = QContext.getQInstance().getTable(backend.getBackendVariantsConfig().getOptionsTableName()).getLabel();
      }

      this.helpContents = HelpContentVisibility.filter(tableMetaData.getHelpContent());
   }



   /*******************************************************************************
    ** Whether to offer a write of the table.  A table with a custom permission
    ** checker is asked with an input of the kind the write itself uses (as the
    ** bulk processes ask), not with the input of the meta data request: a checker
    ** written before it was told the permission sub-type knows a write only by
    ** the class of its input, and answered this question as it answers a read -
    ** so the interface offered Create, Edit and Delete that the write then
    ** refused.  A checker that fails on the bare input is taken to refuse.
    *******************************************************************************/
   private static boolean hasWritePermission(AbstractActionInput actionInput, QTableMetaData tableMetaData, TablePermissionSubType permissionSubType)
   {
      QPermissionRules rules = PermissionsHelper.getEffectivePermissionRules(tableMetaData, QContext.getQInstance());
      if(rules == null || rules.getCustomPermissionChecker() == null)
      {
         return (PermissionsHelper.hasTablePermission(actionInput, tableMetaData.getName(), permissionSubType));
      }

      try
      {
         return (PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(tableMetaData.getName(), permissionSubType), tableMetaData.getName(), permissionSubType));
      }
      catch(RuntimeException e)
      {
         LOG.warn("Custom permission checker failed when asked whether to offer a write; not offering it", e, logPair("tableName", tableMetaData.getName()), logPair("permissionSubType", permissionSubType));
         return (false);
      }
   }



   /*******************************************************************************
    ** Publish the table's related-record pickers whose target this user may read.
    *******************************************************************************/
   private void setRelatedRecordPickers(AbstractActionInput actionInput, QTableMetaData tableMetaData)
   {
      for(QRelatedRecordPicker picker : CollectionUtils.nonNullMap(tableMetaData.getRelatedRecordPickers()).values())
      {
         RelatedRecordPickerAction.Resolved resolved = RelatedRecordPickerAction.resolve(QContext.getQInstance(), tableMetaData, picker);
         if(resolved != null && PermissionsHelper.hasTablePermission(actionInput, resolved.getTargetTable().getName(), TablePermissionSubType.READ))
         {
            this.relatedRecordPickers = Objects.requireNonNullElseGet(this.relatedRecordPickers, ArrayList::new);
            this.relatedRecordPickers.add(new QFrontendRelatedRecordPicker(actionInput, resolved));
         }
      }
   }



   /*******************************************************************************
    ** Getter for relatedRecordPickers
    *******************************************************************************/
   public List<QFrontendRelatedRecordPicker> getRelatedRecordPickers()
   {
      return (relatedRecordPickers);
   }



   /*******************************************************************************
    ** Getter for quickCreateSectionName
    *******************************************************************************/
   public String getQuickCreateSectionName()
   {
      return (quickCreateSectionName);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void setCapabilities(QBackendMetaData backend, QTableMetaData table)
   {
      Set<Capability> enabledCapabilities = new LinkedHashSet<>();
      for(Capability capability : Capability.values())
      {
         if(table.isCapabilityEnabled(backend, capability))
         {
            ///////////////////////////////////////
            // todo - check if user is allowed!! //
            ///////////////////////////////////////

            enabledCapabilities.add(capability);
         }
      }

      this.capabilities = enabledCapabilities.stream().map(Enum::name).collect(Collectors.toSet());
   }



   /*******************************************************************************
    ** Alternative fluent setter for a single disabledCapabilities
    **
    *******************************************************************************/
   public QFrontendTableMetaData withoutCapability(Capability capability)
   {
      if(this.capabilities == null)
      {
         this.capabilities = new HashSet<>();
      }

      this.capabilities.remove(capability.toString());

      return (this);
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
    ** Getter for label
    **
    *******************************************************************************/
   public String getLabel()
   {
      return label;
   }



   /*******************************************************************************
    ** Getter for primaryKeyField
    **
    *******************************************************************************/
   public String getPrimaryKeyField()
   {
      return primaryKeyField;
   }



   /*******************************************************************************
    ** Getter for fields
    **
    *******************************************************************************/
   public Map<String, QFrontendFieldMetaData> getFields()
   {
      return fields;
   }



   /*******************************************************************************
    ** Getter for sections
    **
    *******************************************************************************/
   public List<QFieldSection> getSections()
   {
      return sections;
   }



   /*******************************************************************************
    ** Getter for isHidden
    **
    *******************************************************************************/
   public boolean getIsHidden()
   {
      return isHidden;
   }



   /*******************************************************************************
    ** Getter for iconName
    **
    *******************************************************************************/
   public String getIconName()
   {
      return (icon == null ? null : icon.getName());
   }



   /*******************************************************************************
    ** Getter for capabilities
    **
    *******************************************************************************/
   public Set<String> getCapabilities()
   {
      return capabilities;
   }



   /*******************************************************************************
    ** Getter for readPermission
    **
    *******************************************************************************/
   public boolean getReadPermission()
   {
      return readPermission;
   }



   /*******************************************************************************
    ** Getter for insertPermission
    **
    *******************************************************************************/
   public boolean getInsertPermission()
   {
      return insertPermission;
   }



   /*******************************************************************************
    ** Getter for editPermission
    **
    *******************************************************************************/
   public boolean getEditPermission()
   {
      return editPermission;
   }



   /*******************************************************************************
    ** Getter for deletePermission
    **
    *******************************************************************************/
   public boolean getDeletePermission()
   {
      return deletePermission;
   }



   /*******************************************************************************
    ** Getter for usesVariants
    **
    *******************************************************************************/
   public boolean getUsesVariants()
   {
      return usesVariants;
   }



   /*******************************************************************************
    ** Getter for exposedJoins
    **
    *******************************************************************************/
   public List<QFrontendExposedJoin> getExposedJoins()
   {
      return exposedJoins;
   }



   /*******************************************************************************
    ** Getter for supplementalTableMetaData
    **
    *******************************************************************************/
   public Map<String, QSupplementalTableMetaData> getSupplementalTableMetaData()
   {
      return supplementalTableMetaData;
   }



   /*******************************************************************************
    ** Getter for variantTableLabel
    *******************************************************************************/
   public String getVariantTableLabel()
   {
      return (this.variantTableLabel);
   }



   /*******************************************************************************
    ** Getter for shareableTableMetaData
    **
    *******************************************************************************/
   public ShareableTableMetaData getShareableTableMetaData()
   {
      return shareableTableMetaData;
   }



   /*******************************************************************************
    ** Getter for helpContents
    **
    *******************************************************************************/
   public Map<String, List<QHelpContent>> getHelpContents()
   {
      return helpContents;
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
    ** Getter for virtualFields
    **
    *******************************************************************************/
   public Map<String, QFrontendVirtualFieldMetaData> getVirtualFields()
   {
      return virtualFields;
   }



   /*******************************************************************************
    ** Getter for menus
    **
    *******************************************************************************/
   public List<QMenu> getMenus()
   {
      return menus;
   }


   /*******************************************************************************
    ** Getter for associations
    *******************************************************************************/
   public List<QFrontendAssociation> getAssociations()
   {
      return (this.associations);
   }



   /*******************************************************************************
    ** Getter for searchFields - names of the fields record search matches for
    ** this table (null when the table is not searchable by this session).
    *******************************************************************************/
   public List<String> getSearchFields()
   {
      return (this.searchFields);
   }




   /*******************************************************************************
    ** Getter for recordFeatures
    *******************************************************************************/
   public FrontendRecordFeatures getRecordFeatures()
   {
      return (this.recordFeatures);
   }



   /*******************************************************************************
    ** Setter for recordFeatures
    *******************************************************************************/
   public void setRecordFeatures(FrontendRecordFeatures recordFeatures)
   {
      this.recordFeatures = recordFeatures;
   }



   /*******************************************************************************
    ** Fluent setter for recordFeatures
    *******************************************************************************/
   public QFrontendTableMetaData withRecordFeatures(FrontendRecordFeatures recordFeatures)
   {
      setRecordFeatures(recordFeatures);
      return (this);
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
   public QFrontendTableMetaData withMetaDataGeneration(Long metaDataGeneration)
   {
      setMetaDataGeneration(metaDataGeneration);
      return (this);
   }


   /*******************************************************************************
    ** Views supplied by core; not persisted as user-owned saved views.
    *******************************************************************************/
   public List<QFrontendBuiltInView> getBuiltInViews()
   {
      return (builtInViews);
   }



   /*******************************************************************************
    ** Whether this session has any restricted fields, including omitted fields.
    *******************************************************************************/
   public boolean getHasRestrictedFields()
   {
      return (hasRestrictedFields);
   }
}
