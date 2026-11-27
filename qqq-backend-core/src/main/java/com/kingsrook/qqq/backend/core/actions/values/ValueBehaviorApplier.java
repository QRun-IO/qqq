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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.ClassifiedValues;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QSubQuery;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.expressions.AbstractFilterExpression;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.FieldBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.FieldDisplayBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.FieldFilterBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;


/*******************************************************************************
 ** Utility class to apply value behaviors to records.
 *******************************************************************************/
public class ValueBehaviorApplier
{
   //////////////////////////////////////////////////////////////////////////////////
   // the instant of the insert or update whose behaviors this thread is applying //
   //////////////////////////////////////////////////////////////////////////////////
   private static final ThreadLocal<Instant> APPLICATION_INSTANT = new ThreadLocal<>();



   /*******************************************************************************
    **
    *******************************************************************************/
   public enum Action
   {
      INSERT,
      UPDATE,
      READ,
      FORMATTING
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static void applyFieldBehaviors(Action action, QInstance instance, QTableMetaData table, List<QRecord> recordList, Set<FieldBehavior<?>> behaviorsToOmit)
   {
      if(CollectionUtils.nullSafeIsEmpty(recordList))
      {
         return;
      }

      ////////////////////////////////////////////////////////////////////////////////////
      // an insert or an update happens at one instant: the behaviors that set dates    //
      // (create date, modify date) all read it, so a new record's two dates are equal //
      ////////////////////////////////////////////////////////////////////////////////////
      Instant outerApplicationInstant = APPLICATION_INSTANT.get();
      if(action == Action.INSERT || action == Action.UPDATE)
      {
         APPLICATION_INSTANT.set(now());
      }

      try
      {
         applyFieldBehaviorsToRecords(action, instance, table, recordList, behaviorsToOmit);
      }
      finally
      {
         if(outerApplicationInstant == null)
         {
            APPLICATION_INSTANT.remove();
         }
         else
         {
            APPLICATION_INSTANT.set(outerApplicationInstant);
         }
      }
   }



   /*******************************************************************************
    ** The instant of the insert or update whose field behaviors are being applied
    ** on this thread - one clock reading for the whole application, so that every
    ** date it sets is the same instant (a new record's create date equals its
    ** modify date).  Outside of an application: the current time.
    *******************************************************************************/
   public static Instant getApplicationInstant()
   {
      Instant applicationInstant = APPLICATION_INSTANT.get();
      return (applicationInstant == null ? now() : applicationInstant);
   }



   /*******************************************************************************
    ** The clock, to the microsecond.  A JVM's clock can be finer (nanoseconds),
    ** but microseconds are the finest a PostgreSQL or MySQL date-time column keeps
    ** and what an H2 one keeps by default, and a database rounds what it is given.
    ** A date that had more digits than its column would not equal the value read
    ** back - and a table's modify date is its record version, so the version an
    ** insert returned would not be the row's version.
    *******************************************************************************/
   private static Instant now()
   {
      return (Instant.now().truncatedTo(ChronoUnit.MICROS));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void applyFieldBehaviorsToRecords(Action action, QInstance instance, QTableMetaData table, List<QRecord> recordList, Set<FieldBehavior<?>> behaviorsToOmit)
   {
      for(QFieldMetaData field : table.getFields().values())
      {
         for(FieldBehavior<?> fieldBehavior : CollectionUtils.nonNullCollection(field.getBehaviors()))
         {
            boolean applyBehavior = true;
            if(behaviorsToOmit != null && behaviorsToOmit.contains(fieldBehavior))
            {
               /////////////////////////////////////////////////////////////////////////////////////////
               // if we're given a set of behaviors to omit, and this behavior is in there, then skip //
               /////////////////////////////////////////////////////////////////////////////////////////
               applyBehavior = false;
            }

            if(Action.FORMATTING == action && !(fieldBehavior instanceof FieldDisplayBehavior<?>))
            {
               ////////////////////////////////////////////////////////////////////////////////////////////////
               // for the formatting action, do not apply the behavior unless it is a field-display-behavior //
               ////////////////////////////////////////////////////////////////////////////////////////////////
               applyBehavior = false;
            }
            else if(Action.FORMATTING != action && fieldBehavior instanceof FieldDisplayBehavior<?>)
            {
               /////////////////////////////////////////////////////////////////////////////////////////////
               // for non-formatting actions, do not apply the behavior IF it is a field-display-behavior //
               /////////////////////////////////////////////////////////////////////////////////////////////
               applyBehavior = false;
            }

            if(applyBehavior)
            {
               ValueUtils.withFieldConversionContext(table, field, () ->
               {
                  fieldBehavior.apply(action, recordList, instance, table, field);
                  return null;
               });
            }
         }

         if((action == Action.INSERT || action == Action.UPDATE) && ClassifiedValues.isClassified(table, field.getName()))
         {
            for(QRecord record : recordList)
            {
               ValueUtils.getValueAsFieldType(table, field, record.getValue(field.getName()));
            }
         }
      }
   }



   /*******************************************************************************
    ** apply field behaviors (of FieldFilterBehavior type) to a QQueryFilter.
    ** note that, we don't like to ever edit a QQueryFilter itself (e.g., as it might
    ** have come from meta-data, or it might have some immutable structures in it).
    ** So, if any changes are needed, they'll be returned in a clone.
    ** So, either way, you should use this method like:
    *
    ** QQueryFilter myFilter = // wherever I got my filter from
    ** myFilter = ValueBehaviorApplier.applyFieldBehaviorsToFilter(QContext.getInstance, table, myFilter, null);
    ** // e.g., always re-assign over top of your filter.
    *******************************************************************************/
   public static QQueryFilter applyFieldBehaviorsToFilter(QInstance instance, QTableMetaData table, QQueryFilter filter, Set<FieldBehavior<?>> behaviorsToOmit)
   {
      ////////////////////////////////////////////////
      // for null or empty filter, return the input //
      ////////////////////////////////////////////////
      if(filter == null || !filter.hasAnyCriteria())
      {
         return (filter);
      }

      ///////////////////////////////////////////////////////////////////
      // track if we need to make & return a clone.                    //
      // which will be the case if we get back any different criteria, //
      // or any different sub-filters, than what we originally had.    //
      ///////////////////////////////////////////////////////////////////
      boolean needToUseClone = false;

      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // make a new criteria list, and a new subFilter list - either null, if the source was null, or a new array list //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      List<QFilterCriteria> newCriteriaList = filter.getCriteria() == null ? null : new ArrayList<>();
      List<QQueryFilter>    newSubFilters   = filter.getSubFilters() == null ? null : new ArrayList<>();

      //////////////////////////////////////////////////////////////////////////////
      // for each criteria, if its field has any applicable behaviors, apply them //
      //////////////////////////////////////////////////////////////////////////////
      for(QFilterCriteria criteria : CollectionUtils.nonNullList(filter.getCriteria()))
      {
         QTableMetaData fieldTable = table;
         QFieldMetaData field = table.getFields().get(criteria.getFieldName());
         if(field == null && criteria.getFieldName() != null && criteria.getFieldName().contains("."))
         {
            String[] parts = criteria.getFieldName().split("\\.");
            if(parts.length == 2)
            {
               QTableMetaData joinTable = instance.getTable(parts[0]);
               if(joinTable != null)
               {
                  field = joinTable.getFields().get(parts[1]);
                  fieldTable = joinTable;
               }
            }
         }

         QFilterCriteria criteriaToUse = criteria;
         if(field != null && CollectionUtils.nonNullList(criteria.getValues()).stream().noneMatch(value -> value instanceof QSubQuery))
         {
            for(FieldBehavior<?> fieldBehavior : CollectionUtils.nonNullCollection(field.getBehaviors()))
            {
               boolean applyBehavior = true;
               if(behaviorsToOmit != null && behaviorsToOmit.contains(fieldBehavior))
               {
                  applyBehavior = false;
               }

               if(applyBehavior && fieldBehavior instanceof FieldFilterBehavior<?> filterBehavior)
               {
                  //////////////////////////////////////////////////////////////////////
                  // call to apply the behavior on the criteria - which will return a //
                  // new criteria if any values are changed, else the input criteria  //
                  //////////////////////////////////////////////////////////////////////
                  criteriaToUse = apply(criteriaToUse, instance, fieldTable, field, filterBehavior);

                  ////////////////////////////////////////////////////////////////////////////////////////////////////////////
                  // if the new criteria is not the same as the old criteria, mark that we need to make and return a clone. //
                  ////////////////////////////////////////////////////////////////////////////////////////////////////////////
                  if(criteriaToUse != criteria)
                  {
                     needToUseClone = true;
                  }
               }
            }
         }

         if(field != null)
         {
            validateClassifiedCriteriaValues(criteriaToUse, fieldTable, field);
         }
         newCriteriaList.add(criteriaToUse);
      }

      /////////////////////////////////////////////////////////////////////////////////////////////////
      // similar to above - iterate over the subfilters, making a recursive call, and tracking if we //
      // got back the same object (in which case, there are no changes, and we don't need to clone), //
      // or a different object (in which case, we do need a clone, because there were changes).      //
      /////////////////////////////////////////////////////////////////////////////////////////////////
      for(QQueryFilter subFilter : CollectionUtils.nonNullList(filter.getSubFilters()))
      {
         QQueryFilter newSubFilter = applyFieldBehaviorsToFilter(instance, table, subFilter, behaviorsToOmit);
         if(newSubFilter != subFilter)
         {
            newSubFilters.add(newSubFilter);
            needToUseClone = true;
         }
         else
         {
            newSubFilters.add(subFilter);
         }
      }

      //////////////////////////////////////////////////////////////////////////////////////////////////
      // if we need to return a clone, then do so, replacing the lists with the ones we built in here //
      //////////////////////////////////////////////////////////////////////////////////////////////////
      if(needToUseClone)
      {
         QQueryFilter cloneFilter = filter.clone();
         cloneFilter.setCriteria(newCriteriaList);
         cloneFilter.setSubFilters(newSubFilters);
         return (cloneFilter);
      }

      /////////////////////////////////////////////////////////////////////////////
      // else, if no clone needed (e.g., no changes), return the original filter //
      /////////////////////////////////////////////////////////////////////////////
      return (filter);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static QFilterCriteria apply(QFilterCriteria criteria, QInstance instance, QTableMetaData table, QFieldMetaData field, FieldFilterBehavior<?> filterBehavior)
   {
      if(criteria == null || CollectionUtils.nullSafeIsEmpty(criteria.getValues()))
      {
         return (criteria);
      }

      List<Serializable> newValues  = new ArrayList<>();
      boolean            changedAny = false;

      for(Serializable value : criteria.getValues())
      {
         Serializable newValue = ValueUtils.withFieldConversionContext(table, field, () -> filterBehavior.applyToFilterCriteriaValue(value, instance, table, field));
         if(!Objects.equals(value, newValue))
         {
            newValues.add(newValue);
            changedAny = true;
         }
         else
         {
            newValues.add(value);
         }
      }

      if(changedAny)
      {
         QFilterCriteria clone = criteria.clone();
         clone.setValues(newValues);
         return (clone);
      }
      else
      {
         return (criteria);
      }
   }



   /*******************************************************************************
    ** Reject invalid classified operands before a backend can report raw values.
    ** Expressions, virtual fields and functions retain their backend semantics.
    *******************************************************************************/
   private static void validateClassifiedCriteriaValues(QFilterCriteria criteria, QTableMetaData table, QFieldMetaData field)
   {
      if(field instanceof QVirtualFieldMetaData || criteria.getFieldFunction() != null
         || !ClassifiedValues.isClassified(table, field.getName()))
      {
         return;
      }
      switch(criteria.getOperator())
      {
         case EQUALS, NOT_EQUALS, NOT_EQUALS_OR_IS_NULL, IN, NOT_IN, IS_NULL_OR_IN,
            GREATER_THAN, GREATER_THAN_OR_EQUALS, LESS_THAN, LESS_THAN_OR_EQUALS, BETWEEN, NOT_BETWEEN ->
         {
            for(Serializable value : CollectionUtils.nonNullList(criteria.getValues()))
            {
               if(!(value instanceof AbstractFilterExpression<?>) && !(value instanceof QSubQuery) && !"${currentUser}".equals(value))
               {
                  ValueUtils.getValueAsFieldType(table, field, value);
               }
            }
         }
         default ->
         {
         }
      }
   }
}
