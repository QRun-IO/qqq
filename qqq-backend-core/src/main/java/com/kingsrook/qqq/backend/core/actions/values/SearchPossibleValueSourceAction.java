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

package com.kingsrook.qqq.backend.core.actions.values;


import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.kingsrook.qqq.backend.core.actions.customizers.QCodeLoader;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.permissions.FieldSecurityLockHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.SystemTablePermissions;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.FieldAccessHelper;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QBadRequestException;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.CriteriaOption;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryOutput;
import com.kingsrook.qqq.backend.core.model.actions.values.SearchPossibleValueSourceInput;
import com.kingsrook.qqq.backend.core.model.actions.values.SearchPossibleValueSourceOutput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValue;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValuePicker;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValueSource;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.QPossibleValueSourceType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Class responsible for looking up possible-values for fields/records and
 ** make them into display values.
 *******************************************************************************/
public class SearchPossibleValueSourceAction
{
   private static final QLogger LOG = QLogger.getLogger(SearchPossibleValueSourceAction.class);

   private static final int PICKER_MAX_LIMIT = 200;

   private static final Set<String> warnedAboutUnexpectedValueField                = Collections.synchronizedSet(new HashSet<>());
   private static final Set<String> warnedAboutUnexpectedNoOfFieldsToSearchByLabel = Collections.synchronizedSet(new HashSet<>());

   private QPossibleValueTranslator possibleValueTranslator;
   private boolean enforceFieldAccess;



   /*******************************************************************************
    **
    *******************************************************************************/
   public SearchPossibleValueSourceOutput execute(SearchPossibleValueSourceInput input) throws QException
   {
      ///////////////////////////////////////////////////////////////////////////////////
      // possible-value searches (e.g., dropdown options) are authorized by the caller //
      // (e.g., READ/EDIT on the table that has the field, or the process that has it) //
      // - not by permissions on the PVS's own table - so the lookups are trusted.     //
      ///////////////////////////////////////////////////////////////////////////////////
      ////////////////////////////////////////////////////////////////////////////
      // under ENFORCE, a caller-supplied filter still may not use fields that  //
      // a field security lock denies on the possible-value source's table.     //
      ////////////////////////////////////////////////////////////////////////////
      enforceFieldAccess = CorePermissionEnforcer.shouldEnforceFieldAccess(input);
      QPossibleValueSource possibleValueSource = QContext.getQInstance() == null ? null : QContext.getQInstance().getPossibleValueSource(input.getPossibleValueSourceName());
      if(enforceFieldAccess && possibleValueSource != null && possibleValueSource.getTableName() != null)
      {
         FieldAccessHelper.assertCriteriaAllowed(possibleValueSource.getTableName(), null, input.getDefaultQueryFilter(), null, false);
         FieldAccessHelper.assertCriteriaAllowed(possibleValueSource.getTableName(), null, input.getPickerFilter(), null, false);
      }

      //////////////////////////////////////////////////////////////////////////
      // except for QQQ's system tables (audit, query statistics, sessions):   //
      // a user's own search of a source over one of them (e.g., a standalone  //
      // possible-value request) needs READ on that table, so their contents   //
      // can't be listed through possible values by users who can't query them //
      //////////////////////////////////////////////////////////////////////////
      if(possibleValueSource != null && SystemTablePermissions.isSystemTable(possibleValueSource.getTableName())
         && QInputSource.USER.equals(input.getInputSource()) && QContext.getAuthorizedActionScopeDepth() == 0
         && !PermissionsHelper.hasTablePermission(input, possibleValueSource.getTableName(), TablePermissionSubType.READ))
      {
         throw (new QPermissionDeniedException("Permission denied."));
      }

      try(CorePermissionEnforcer.AuthorizedScope ignored = CorePermissionEnforcer.openAuthorizedScope())
      {
         return (executeInAuthorizedScope(input));
      }
   }



   /*******************************************************************************
    ** the search itself, inside an authorized scope.
    *******************************************************************************/
   private SearchPossibleValueSourceOutput executeInAuthorizedScope(SearchPossibleValueSourceInput input) throws QException
   {
      QInstance            qInstance           = QContext.getQInstance();
      QPossibleValueSource possibleValueSource = qInstance.getPossibleValueSource(input.getPossibleValueSourceName());
      if(possibleValueSource == null)
      {
         throw new QException("Missing possible value source named [" + input.getPossibleValueSourceName() + "]");
      }

      possibleValueTranslator = new QPossibleValueTranslator(QContext.getQInstance(), QContext.getQSession()).withFieldAccessEnforcement(enforceFieldAccess);
      SearchPossibleValueSourceOutput output = null;
      if(possibleValueSource.getType().equals(QPossibleValueSourceType.ENUM))
      {
         output = searchPossibleValueEnum(input, possibleValueSource);
      }
      else if(possibleValueSource.getType().equals(QPossibleValueSourceType.TABLE))
      {
         output = searchPossibleValueTable(input, possibleValueSource);
      }
      else if(possibleValueSource.getType().equals(QPossibleValueSourceType.CUSTOM))
      {
         output = searchPossibleValueCustom(input, possibleValueSource);
      }
      else
      {
         LOG.error("Unrecognized possibleValueSourceType [" + possibleValueSource.getType() + "] in PVS named [" + possibleValueSource.getName() + "]");
      }

      return (output);
   }



   /***************************************************************************
    ** record to store "computed" values as part of a possible-value search -
    ** e.g., ids type-convered, and lower-cased labels.
    ***************************************************************************/
   public record PreparedSearchPossibleValueSourceInput(Collection<?> inputIdsAsCorrectType, Collection<String> lowerCaseLabels, String searchTerm) {}



   /***************************************************************************
    **
    ***************************************************************************/
   public static PreparedSearchPossibleValueSourceInput prepareSearchPossibleValueSourceInput(SearchPossibleValueSourceInput input)
   {
      QPossibleValueSource possibleValueSource   = QContext.getQInstance().getPossibleValueSource(input.getPossibleValueSourceName());
      List<?>              inputIdsAsCorrectType = convertInputIdsToPossibleValueSourceIdType(possibleValueSource, input.getIdList());

      Set<String> lowerCaseLabels = null;
      if(input.getLabelList() != null)
      {
         lowerCaseLabels = input.getLabelList().stream()
            .filter(Objects::nonNull)
            .map(l -> l.toLowerCase())
            .collect(Collectors.toSet());
      }

      return (new PreparedSearchPossibleValueSourceInput(inputIdsAsCorrectType, lowerCaseLabels, input.getSearchTerm()));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private SearchPossibleValueSourceOutput searchPossibleValueEnum(SearchPossibleValueSourceInput input, QPossibleValueSource possibleValueSource)
   {
      PreparedSearchPossibleValueSourceInput preparedSearchPossibleValueSourceInput = prepareSearchPossibleValueSourceInput(input);

      SearchPossibleValueSourceOutput output      = new SearchPossibleValueSourceOutput();
      List<Serializable>              matchingIds = new ArrayList<>();

      for(QPossibleValue<?> possibleValue : possibleValueSource.getEnumValues())
      {
         boolean match = doesPossibleValueMatchSearchInput(possibleValue, preparedSearchPossibleValueSourceInput);

         if(match)
         {
            matchingIds.add(possibleValue.getId());
         }
      }

      List<QPossibleValue<?>> qPossibleValues = possibleValueTranslator.buildTranslatedPossibleValueList(possibleValueSource, matchingIds);
      output.setResults(qPossibleValues);

      return (output);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public static boolean doesPossibleValueMatchSearchInput(QPossibleValue<?> possibleValue, PreparedSearchPossibleValueSourceInput input)
   {
      boolean match = false;

      if(input.inputIdsAsCorrectType() != null)
      {
         if(input.inputIdsAsCorrectType().contains(possibleValue.getId()))
         {
            match = true;
         }
      }
      else if(input.lowerCaseLabels() != null)
      {
         if(input.lowerCaseLabels().contains(possibleValue.getLabel().toLowerCase()))
         {
            match = true;
         }
      }
      else
      {
         if(StringUtils.hasContent(input.searchTerm()))
         {
            match = (Objects.equals(ValueUtils.getValueAsString(possibleValue.getId()).toLowerCase(), input.searchTerm().toLowerCase())
               || possibleValue.getLabel().toLowerCase().startsWith(input.searchTerm().toLowerCase()));
         }
         else
         {
            match = true;
         }
      }
      return match;
   }



   /*******************************************************************************
    ** For a table source whose id field is numeric, convert the requested ids to
    ** that type - an id that is not a number is a bad request (rather than a
    ** failed query).  Ids for other id types are passed through unchanged.
    *******************************************************************************/
   private static List<Serializable> convertIdsToNumericIdFieldType(QTableMetaData table, String idFieldName, List<Serializable> idList) throws QBadRequestException
   {
      QFieldMetaData idField = table.getFields() == null ? null : table.getFields().get(idFieldName);
      if(idField == null || idField.getType() == null || !idField.getType().isNumeric())
      {
         return (idList);
      }

      List<Serializable> rs = new ArrayList<>();
      for(Serializable id : idList)
      {
         try
         {
            rs.add(ValueUtils.getValueAsFieldType(idField.getType(), id));
         }
         catch(Exception e)
         {
            String message = "Id [" + id + "] is not a valid " + idField.getType().name().toLowerCase(Locale.ROOT) + " id for " + table.getLabel() + ".";
            throw (new QBadRequestException(message, e).withFieldError("ids", message));
         }
      }
      return (rs);
   }



   /*******************************************************************************
    ** The input list of ids might come through as a type that isn't the same as
    ** the type of the ids in the enum (e.g., strings from a frontend, integers
    ** in an enum).  So, this method type-converts them.
    *******************************************************************************/
   private static List<Object> convertInputIdsToPossibleValueSourceIdType(QPossibleValueSource possibleValueSource, List<Serializable> inputIdList)
   {
      List<Object> rs = new ArrayList<>();

      if(inputIdList == null)
      {
         return (null);
      }
      else if(inputIdList.isEmpty())
      {
         return (rs);
      }

      QFieldType type = possibleValueSource.getIdType();

      for(Serializable inputId : inputIdList)
      {
         Object properlyTypedId = null;
         try
         {
            if(type.equals(QFieldType.INTEGER))
            {
               properlyTypedId = ValueUtils.getValueAsInteger(inputId);
            }
            else if(type.isStringLike())
            {
               properlyTypedId = ValueUtils.getValueAsString(inputId);
            }
            else if(type.equals(QFieldType.BOOLEAN))
            {
               properlyTypedId = ValueUtils.getValueAsBoolean(inputId);
            }
            else
            {
               LOG.warn("Unexpected type [" + type + "] for ids in enum: " + possibleValueSource.getName());
            }
         }
         catch(Exception e)
         {
            LOG.debug("Error converting possible value id to expected id type", e, logPair("value", inputId));
         }

         if(properlyTypedId != null)
         {
            rs.add(properlyTypedId);
         }
      }

      return (rs);
   }



   /*******************************************************************************
    ** OR a criteria per search field into the filter: strings by the given
    ** operator, ignoring case (as record search does - PostgreSQL's and H2's
    ** LIKE are case-sensitive; QRun-IO/qqq#1339), dates/date-times by
    ** equality, other types as integers.
    *******************************************************************************/
   private void addSearchCriteria(QQueryFilter queryFilter, QTableMetaData table, List<String> searchFields, String searchTerm, QCriteriaOperator stringOperator)
   {
      for(String valueField : CollectionUtils.nonNullList(searchFields))
      {
         if(enforceFieldAccess && !FieldAccessHelper.getTier(table, valueField).canQuickSearch())
         {
            continue;
         }
         try
         {
            QFieldMetaData field = table.getField(valueField);
            if(field.getType().equals(QFieldType.STRING))
            {
               queryFilter.addCriteria(new QFilterCriteria(valueField, stringOperator, List.of(searchTerm)).withOption(CriteriaOption.CASE_INSENSITIVE));
            }
            else if(field.getType().equals(QFieldType.DATE))
            {
               LocalDate searchDate = ValueUtils.getValueAsLocalDate(searchTerm);
               if(searchDate != null)
               {
                  queryFilter.addCriteria(new QFilterCriteria(valueField, QCriteriaOperator.EQUALS, searchDate));
               }
            }
            else if(field.getType().equals(QFieldType.DATE_TIME))
            {
               Instant searchDate = ValueUtils.getValueAsInstant(searchTerm);
               if(searchDate != null)
               {
                  queryFilter.addCriteria(new QFilterCriteria(valueField, QCriteriaOperator.EQUALS, searchDate));
               }
            }
            else
            {
               Integer valueAsInteger = ValueUtils.getValueAsInteger(searchTerm);
               if(valueAsInteger != null)
               {
                  queryFilter.addCriteria(new QFilterCriteria(valueField, QCriteriaOperator.EQUALS, List.of(valueAsInteger)));
               }
            }
         }
         catch(Exception e)
         {
            //////////////////////////////////////////////////////////////////////////////////////////
            // write a FALSE criteria upon exceptions (e.g., type conversion fails)                 //
            // Why are we doing this?  so a single-field query finds nothing instead of everything. //
            //////////////////////////////////////////////////////////////////////////////////////////
            queryFilter.addCriteria(new QFilterCriteria(valueField, QCriteriaOperator.IN, List.of()));
         }
      }
      if(!queryFilter.hasAnyCriteria())
      {
         queryFilter.addCriteria(new QFilterCriteria(table.getPrimaryKeyField(), QCriteriaOperator.IN, List.of()));
      }
   }



   /*******************************************************************************
    ** A record picker page: search (CONTAINS) within the field's own filter and
    ** the picker's filter, ordered by an offered sort, paged by keyset (primary
    ** key order) or skip, with limit + 1 rows read to know whether more follow -
    ** never a count.  Each option carries the picker's display values only.
    *******************************************************************************/
   private SearchPossibleValueSourceOutput searchPossibleValueTableForPicker(SearchPossibleValueSourceInput input, QPossibleValueSource possibleValueSource) throws QException
   {
      QPossibleValuePicker picker = possibleValueSource.getPicker();
      if(picker == null)
      {
         throw (new QBadRequestException("Possible value source " + possibleValueSource.getName() + " does not declare a picker."));
      }

      QTableMetaData table      = QContext.getQInstance().getTable(possibleValueSource.getTableName());
      String         primaryKey = table.getPrimaryKeyField();
      String         idField    = StringUtils.hasContent(possibleValueSource.getOverrideIdField()) ? possibleValueSource.getOverrideIdField() : primaryKey;

      QQueryFilter pickerFilter = input.getPickerFilter() == null ? new QQueryFilter() : input.getPickerFilter().clone();
      assertPickerFilterAllowed(picker, pickerFilter);
      List<QFilterOrderBy> orderBys = pickerOrderBys(picker, possibleValueSource, pickerFilter, primaryKey);
      pickerFilter.setOrderBys(new ArrayList<>());

      QQueryFilter queryFilter = new QQueryFilter();
      if(input.getDefaultQueryFilter() != null)
      {
         queryFilter.addSubFilter(input.getDefaultQueryFilter());
      }
      if(CollectionUtils.nullSafeHasContents(pickerFilter.getCriteria()) || CollectionUtils.nullSafeHasContents(pickerFilter.getSubFilters()))
      {
         queryFilter.addSubFilter(pickerFilter);
      }

      if(input.getIdList() != null)
      {
         queryFilter.addCriteria(new QFilterCriteria(idField, QCriteriaOperator.IN, convertIdsToNumericIdFieldType(table, idField, input.getIdList())));
      }
      else if(StringUtils.hasContent(input.getSearchTerm()))
      {
         List<String> searchFields = CollectionUtils.nullSafeHasContents(picker.getSearchFields()) ? picker.getSearchFields() : possibleValueSource.getSearchFields();
         QQueryFilter searchFilter = new QQueryFilter().withBooleanOperator(QQueryFilter.BooleanOperator.OR);
         addSearchCriteria(searchFilter, table, searchFields, input.getSearchTerm().trim(), QCriteriaOperator.CONTAINS);
         queryFilter.addSubFilter(searchFilter);
      }

      ///////////////////////////////////////////////////////////////////////////////
      // keyset paging: ordered by the primary key alone, continue after the last  //
      // id seen (an index range scan) instead of skipping rows (OFFSET).          //
      ///////////////////////////////////////////////////////////////////////////////
      int limit = Math.max(1, Math.min(PICKER_MAX_LIMIT, input.getLimit() == null ? picker.getPageSize() : input.getLimit()));
      if(input.getAfterId() != null && orderBys.size() == 1 && primaryKey.equals(orderBys.get(0).getFieldName()))
      {
         QCriteriaOperator operator = orderBys.get(0).getIsAscending() ? QCriteriaOperator.GREATER_THAN : QCriteriaOperator.LESS_THAN;
         queryFilter.addCriteria(new QFilterCriteria(primaryKey, operator, ValueUtils.getValueAsFieldType(table.getField(primaryKey).getType(), input.getAfterId())));
      }
      else
      {
         queryFilter.setSkip(input.getSkip() == null ? 0 : Math.max(0, input.getSkip()));
      }
      queryFilter.setLimit(limit + 1);
      queryFilter.setOrderBys(orderBys);

      QueryInput queryInput = new QueryInput();
      queryInput.setTableName(possibleValueSource.getTableName());
      queryInput.setFilter(queryFilter);
      queryInput.setShouldGenerateDisplayValues(true);
      queryInput.setShouldTranslatePossibleValues(true);
      FieldAccessHelper.PendingExactMatch exactMatch = enforceFieldAccess ? FieldAccessHelper.assertCriteriaAllowed(table.getName(), null, queryFilter, null) : null;
      List<QRecord> records = new QueryAction().execute(queryInput).getRecords();
      if(enforceFieldAccess)
      {
         FieldAccessHelper.applyToRecords(table.getName(), null, records, "search");
         exactMatch.complete(records.size(), "search");
      }

      SearchPossibleValueSourceOutput output = new SearchPossibleValueSourceOutput();
      output.setHasMore(records.size() > limit);
      if(records.size() > limit)
      {
         records = new ArrayList<>(records.subList(0, limit));
      }

      Set<String>                                  deniedFields  = enforceFieldAccess ? FieldSecurityLockHelper.getDeniedFieldNames(table) : Set.of();
      Map<Serializable, Map<String, Serializable>> values        = new LinkedHashMap<>();
      Map<Serializable, Map<String, String>>       displayValues = new LinkedHashMap<>();
      List<Serializable>                           ids           = new ArrayList<>();
      for(QRecord record : records)
      {
         Serializable id = record.getValue(idField);
         ids.add(id);
         Map<String, Serializable> recordValues  = new LinkedHashMap<>();
         Map<String, String>       recordDisplay = new LinkedHashMap<>();
         for(String fieldName : picker.getDisplayFieldNames())
         {
            if(deniedFields.contains(fieldName))
            {
               continue;
            }
            Serializable value = record.getValue(fieldName);
            recordValues.put(fieldName, value);
            String displayValue = record.getDisplayValue(fieldName);
            if(displayValue != null && !displayValue.equals(value == null ? null : String.valueOf(value)))
            {
               recordDisplay.put(fieldName, displayValue);
            }
         }
         values.put(id, recordValues);
         displayValues.put(id, recordDisplay);
      }

      output.setResults(possibleValueTranslator.buildTranslatedPossibleValueList(possibleValueSource, ids));
      output.setPickerValues(values);
      output.setPickerDisplayValues(displayValues);
      return (output);
   }



   /*******************************************************************************
    ** A picker request may only filter on the picker's filter fields (so other
    ** columns of the source table cannot be probed), by value - not by
    ** comparison to another field.
    *******************************************************************************/
   private static void assertPickerFilterAllowed(QPossibleValuePicker picker, QQueryFilter filter) throws QBadRequestException
   {
      Set<String> allowed = new HashSet<>(CollectionUtils.nonNullList(picker.getFilterFields()));
      for(QFilterCriteria criteria : CollectionUtils.nonNullList(filter.getCriteria()))
      {
         if(!allowed.contains(criteria.getFieldName()) || criteria.getOtherFieldName() != null)
         {
            throw (new QBadRequestException("The picker cannot filter on field: " + criteria.getFieldName()));
         }
      }
      for(QQueryFilter subFilter : CollectionUtils.nonNullList(filter.getSubFilters()))
      {
         assertPickerFilterAllowed(picker, subFilter);
      }
   }



   /*******************************************************************************
    ** The requested ordering when every field is an offered sort field (or the
    ** primary key, as a tie-breaker), else the picker's first sort, else the
    ** source's own ordering.
    *******************************************************************************/
   private static List<QFilterOrderBy> pickerOrderBys(QPossibleValuePicker picker, QPossibleValueSource possibleValueSource, QQueryFilter filter, String primaryKey) throws QBadRequestException
   {
      Set<String> allowed = new HashSet<>();
      allowed.add(primaryKey);
      CollectionUtils.nonNullList(picker.getSorts()).forEach(sort -> allowed.add(sort.getFieldName()));

      if(CollectionUtils.nullSafeHasContents(filter.getOrderBys()))
      {
         for(QFilterOrderBy orderBy : filter.getOrderBys())
         {
            if(!allowed.contains(orderBy.getFieldName()))
            {
               throw (new QBadRequestException("The picker cannot sort by field: " + orderBy.getFieldName()));
            }
         }
         return (new ArrayList<>(filter.getOrderBys()));
      }

      if(CollectionUtils.nullSafeHasContents(picker.getSorts()))
      {
         QPossibleValuePicker.Sort sort = picker.getSorts().get(0);
         return (new ArrayList<>(List.of(new QFilterOrderBy(sort.getFieldName(), sort.getIsAscending()))));
      }

      return (new ArrayList<>(CollectionUtils.nonNullList(possibleValueSource.getOrderByFields())));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private SearchPossibleValueSourceOutput searchPossibleValueTable(SearchPossibleValueSourceInput input, QPossibleValueSource possibleValueSource) throws QException
   {
      if(input.getPickerRequest())
      {
         return (searchPossibleValueTableForPicker(input, possibleValueSource));
      }

      SearchPossibleValueSourceOutput output = new SearchPossibleValueSourceOutput();

      QueryInput queryInput = new QueryInput();
      queryInput.setTableName(possibleValueSource.getTableName());

      QTableMetaData table = QContext.getQInstance().getTable(possibleValueSource.getTableName());

      //////////////////////////////////////////////////////////////////////////////
      // the id of a possible value is the overrideIdField when one is configured //
      // (else the primary key) - use that same field for selected-id lookups,    //
      // as is done for the ids extracted from the results below.                 //
      //////////////////////////////////////////////////////////////////////////////
      String idField = StringUtils.hasContent(possibleValueSource.getOverrideIdField()) ? possibleValueSource.getOverrideIdField() : table.getPrimaryKeyField();

      QQueryFilter queryFilter = new QQueryFilter();
      queryFilter.setBooleanOperator(QQueryFilter.BooleanOperator.OR);

      if(input.getIdList() != null)
      {
         queryFilter.addCriteria(new QFilterCriteria(idField, QCriteriaOperator.IN, convertIdsToNumericIdFieldType(table, idField, input.getIdList())));
      }
      else if(input.getLabelList() != null)
      {
         List<String> fieldNames = new ArrayList<>();

         ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // the 'value fields' will either be 'id' or 'label' (which means, use the fields from the tableMetaData's label fields) //
         ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         for(String valueField : possibleValueSource.getValueFields())
         {
            if("id".equals(valueField))
            {
               fieldNames.add(idField);
            }
            else if("label".equals(valueField))
            {
               if(table.getRecordLabelFields() != null)
               {
                  fieldNames.addAll(table.getRecordLabelFields());
               }
            }
            else
            {
               String message = "Unexpected valueField defined in possibleValueSource when searching possibleValueSource by label (required: 'id' or 'label')";
               if(!warnedAboutUnexpectedValueField.contains(possibleValueSource.getName()))
               {
                  LOG.warn(message, logPair("valueField", valueField), logPair("possibleValueSource", possibleValueSource.getName()));
                  warnedAboutUnexpectedValueField.add(possibleValueSource.getName());
               }
               output.setWarning(message);
            }
         }

         fieldNames.removeIf(name -> enforceFieldAccess && !FieldAccessHelper.getTier(table, name).canQuickSearch());
         if(fieldNames.isEmpty())
         {
            queryFilter.addCriteria(new QFilterCriteria(table.getPrimaryKeyField(), QCriteriaOperator.IN, List.of()));
         }
         else if(fieldNames.size() == 1)
         {
            queryFilter.addCriteria(new QFilterCriteria(fieldNames.get(0), QCriteriaOperator.IN, input.getLabelList()));
         }
         else
         {
            String message = "Unexpected number of fields found for searching possibleValueSource by label (required: 1, found: " + fieldNames.size() + ")";
            if(!warnedAboutUnexpectedNoOfFieldsToSearchByLabel.contains(possibleValueSource.getName()))
            {
               LOG.warn(message);
               warnedAboutUnexpectedNoOfFieldsToSearchByLabel.add(possibleValueSource.getName());
            }
            output.setWarning(message);
         }
      }
      else
      {
         String searchTerm = input.getSearchTerm();
         if(StringUtils.hasContent(searchTerm))
         {
            addSearchCriteria(queryFilter, table, possibleValueSource.getSearchFields(), searchTerm, QCriteriaOperator.STARTS_WITH);
         }
      }

      ///////////////////////////////////////////////////////////////////////////////////////////////////////
      // if given a default filter, make it the 'top level' filter and the one we just created a subfilter //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////
      if(input.getDefaultQueryFilter() != null)
      {
         input.getDefaultQueryFilter().addSubFilter(queryFilter);
         queryFilter = input.getDefaultQueryFilter();
      }

      queryFilter.setLimit(input.getLimit());
      queryFilter.setSkip(input.getSkip());

      queryFilter.setOrderBys(CollectionUtils.nonNullList(possibleValueSource.getOrderByFields()).stream().filter(order -> !enforceFieldAccess || FieldAccessHelper.getTier(table, order.getFieldName()).canSort()).toList());

      queryInput.setFilter(queryFilter);

      FieldAccessHelper.PendingExactMatch exactMatch = enforceFieldAccess ? FieldAccessHelper.assertCriteriaAllowed(table.getName(), null, queryFilter, null) : null;
      QueryOutput queryOutput = new QueryAction().execute(queryInput);
      if(exactMatch != null)
      {
         exactMatch.complete(queryOutput.getRecords().size(), "search");
      }

      List<Serializable>      ids             = queryOutput.getRecords().stream().map(r -> r.getValue(idField)).toList();
      List<QPossibleValue<?>> qPossibleValues = possibleValueTranslator.buildTranslatedPossibleValueList(possibleValueSource, ids);
      output.setResults(qPossibleValues);

      return (output);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @SuppressWarnings({ "rawtypes", "unchecked" })
   private SearchPossibleValueSourceOutput searchPossibleValueCustom(SearchPossibleValueSourceInput input, QPossibleValueSource possibleValueSource) throws QException
   {
      try
      {
         QCustomPossibleValueProvider customPossibleValueProvider = QCodeLoader.getAdHoc(QCustomPossibleValueProvider.class, possibleValueSource.getCustomCodeReference());
         List<QPossibleValue<?>>      possibleValues              = customPossibleValueProvider.search(input);

         SearchPossibleValueSourceOutput output = new SearchPossibleValueSourceOutput();
         output.setResults(possibleValues);
         return (output);
      }
      catch(Exception e)
      {
         String message = "Error searching custom possible value source [" + input.getPossibleValueSourceName() + "]";
         LOG.warn(message, e);
         throw (new QException(message, e));
      }
   }

}
