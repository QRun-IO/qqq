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

package com.kingsrook.qqq.backend.core.model.metadata;


import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.LogPair;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.data.QField;
import com.kingsrook.qqq.backend.core.model.data.QRecordEntity;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.possiblevalues.PossibleValueEnum;
import com.kingsrook.qqq.backend.core.model.metadata.producers.ChildJoinFromRecordEntityGenericMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.producers.ChildRecordListWidgetFromRecordEntityGenericMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.producers.MetaDataCustomizerInterface;
import com.kingsrook.qqq.backend.core.model.metadata.producers.PossibleValueSourceOfEnumGenericMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.producers.PossibleValueSourceOfTableGenericMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.producers.RecordEntityToTableGenericMetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.producers.annotations.ChildRecordListWidget;
import com.kingsrook.qqq.backend.core.model.metadata.producers.annotations.ChildTable;
import com.kingsrook.qqq.backend.core.model.metadata.producers.annotations.QMetaDataProducingEntity;
import com.kingsrook.qqq.backend.core.model.metadata.producers.annotations.QMetaDataProducingPossibleValueEnum;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.ClassPathUtils;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import org.apache.commons.lang3.BooleanUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 * Help work with MetaDataProducers.
 *
 * <p>Note that all of the public methods here use {@code sortMetaDataProducers},
 * which by default will sort by the sortOrder specified in the producer objects,
 * then by the type that they return, and finally by their class simple name, then
 * full name.</p>
 *
 * <p>But - this sorting by class names was added in 0.40.0. Prior to that,
 * there was no tie breaker on the sort.  To restore the previous behavior, set
 * the system property {@code qqq.MetaDataProducerHelper.disableNameTiebreaker}
 * to {@code true}.</p>
 *
 * <p>By default, a class that can't be used as a producer (e.g., it has no
 * no-arg constructor, its constructor throws, or its annotations are wrong), or
 * a producer that fails while running, is logged as a warning and skipped.  To
 * fail fast instead (throw a QException), set
 * {@code QInstance.withFailOnMetaDataProducerError(true)}, or the system
 * property {@code qqq.metaData.failOnProducerError} to {@code true}.</p>
 *
 *******************************************************************************/
public class MetaDataProducerHelper
{
   private static final QLogger LOG = QLogger.getLogger(MetaDataProducerHelper.class);

   public static final String FAIL_ON_PRODUCER_ERROR_PROPERTY = "qqq.metaData.failOnProducerError";

   private static Map<Class<?>, Integer> comparatorValuesByType = new HashMap<>();
   private static Integer                defaultComparatorValue;

   private static boolean didLogAboutDisabledTiebreaker = false;

   static
   {
      ////////////////////////////////////////////////////////////////////////////////////////
      // define how we break ties in sort-order based on the meta-data type.  e.g., do apps //
      // after all other types (as apps often try to get other types from the instance)     //
      // also - do backends earlier than others (e.g., tables may expect backends to exist) //
      // any types not in the map get the default value.                                    //
      ////////////////////////////////////////////////////////////////////////////////////////
      comparatorValuesByType.put(QBackendMetaData.class, 1);

      /////////////////////////////////////
      // unspecified ones will come here //
      /////////////////////////////////////
      defaultComparatorValue = 10;

      comparatorValuesByType.put(QJoinMetaData.class, 21);
      comparatorValuesByType.put(QWidgetMetaData.class, 22);
      comparatorValuesByType.put(QAppMetaData.class, 23);
   }

   ////////////////////////////////////////////////////////////////////////////////////////
   // todo - maybe make this an attribute in the QInstance, or a thread-local - as being //
   // static is an anti-pattern for us (which can lead to unintended behavior, e.g., if  //
   // multiple threads are hot-swapping in parallel, etc.                                //
   ////////////////////////////////////////////////////////////////////////////////////////
   private static MetaDataCustomizerInterface<QTableMetaData> tableMetaDataCustomizer = null;



   /*******************************************************************************
    ** Recursively find all classes in the given package, that implement MetaDataProducerInterface
    ** run them, and add their output to the given qInstance - using the provided
    ** tableMetaDataCustomizer to help with all RecordEntity's that
    ** are configured to make tables.
    **
    ** Note - they'll be sorted by the sortOrder they provide.
    *******************************************************************************/
   public static void processAllMetaDataProducersInPackage(QInstance instance, String packageName, MetaDataCustomizerInterface<QTableMetaData> tableMetaDataCustomizer) throws QException
   {
      MetaDataProducerHelper.tableMetaDataCustomizer = tableMetaDataCustomizer;
      try
      {
         processAllMetaDataProducersInPackage(instance, packageName);
      }
      finally
      {
         MetaDataProducerHelper.tableMetaDataCustomizer = null;
      }
   }



   /***************************************************************************
    * Find (but do not run) the meta-data producers in (and under) a package.
    * With no QInstance, only the system property can turn on fail-fast - see
    * {@link #isFailOnProducerError(QInstance)}.
    ***************************************************************************/
   public static List<MetaDataProducerInterface<?>> findProducers(String packageName) throws QException
   {
      return (findProducers(null, packageName));
   }



   /***************************************************************************
    * Find (but do not run) the meta-data producers in (and under) a package.
    *
    * <p>A class that can't be used as a producer (e.g., it has no no-arg
    * constructor, its constructor throws, or its annotations are wrong) is
    * logged as a warning and skipped - unless fail-fast is on for the given
    * instance (see {@link #isFailOnProducerError(QInstance)}), in which case a
    * QException is thrown.</p>
    *
    * @param instance only used to check if fail-fast is on.  May be null.
    ***************************************************************************/
   public static List<MetaDataProducerInterface<?>> findProducers(QInstance instance, String packageName) throws QException
   {
      boolean failOnProducerError = isFailOnProducerError(instance);

      List<Class<?>> classesInPackage;
      try
      {
         ////////////////////////////////////////////////////////////////////////
         // find all the meta data producer classes in (and under) the package //
         ////////////////////////////////////////////////////////////////////////
         classesInPackage = ClassPathUtils.getClassesInPackage(packageName);
      }
      catch(Exception e)
      {
         throw (new QException("Error getting classes in package [" + packageName + "]", e));
      }
      List<MetaDataProducerInterface<?>> producers = new ArrayList<>();

      ////////////////////////////////////////////////////////////////////////////////////////
      // loop over classes, processing them based on either their type or their annotations //
      ////////////////////////////////////////////////////////////////////////////////////////
      for(Class<?> aClass : classesInPackage)
      {
         try
         {
            if(Modifier.isAbstract(aClass.getModifiers()))
            {
               continue;
            }

            /////////////////////////////////////////////////////////////////////
            // handle classes which are themselves MetaDataProducerInterface's //
            /////////////////////////////////////////////////////////////////////
            if(MetaDataProducerInterface.class.isAssignableFrom(aClass))
            {
               CollectionUtils.addIfNotNull(producers, processMetaDataProducer(aClass, failOnProducerError));
            }

            /////////////////////////////////////////////////////////////////////////
            // handle classes that have the @QMetaDataProducingEntity annotation - //
            // record entities that should produce meta-data                       //
            /////////////////////////////////////////////////////////////////////////
            if(aClass.isAnnotationPresent(QMetaDataProducingEntity.class))
            {
               producers.addAll(processMetaDataProducingEntity(aClass, failOnProducerError));
            }

            //////////////////////////////////////////////////////////////////
            // handle classes with the @QMetaDataProducingPossibleValueEnum //
            // enums that are PVS's                                         //
            //////////////////////////////////////////////////////////////////
            if(aClass.isAnnotationPresent(QMetaDataProducingPossibleValueEnum.class))
            {
               QMetaDataProducingPossibleValueEnum qMetaDataProducingPossibleValueEnum = aClass.getAnnotation(QMetaDataProducingPossibleValueEnum.class);
               if(qMetaDataProducingPossibleValueEnum.producePossibleValueSource())
               {
                  CollectionUtils.addIfNotNull(producers, processMetaDataProducingPossibleValueEnum(aClass, failOnProducerError));
               }
            }

         }
         catch(Exception e)
         {
            if(failOnProducerError)
            {
               throw (new QException("Error evaluating a possible meta-data producer class [" + aClass.getName() + "]", e));
            }

            LOG.warn("Error evaluating a possible meta-data producer class", e, logPair("class", aClass.getSimpleName()));
         }
      }

      /////////////////////////////////////////////////////////////////////////////////////////////
      // sort them by sort order, then by the type that they return, as set up in the static map //
      /////////////////////////////////////////////////////////////////////////////////////////////
      sortMetaDataProducers(producers);

      return (producers);
   }



   /***************************************************************************
    * sort a list of producers: First by the sortOrder specified in the producer objects.
    * Second based on their types, so kinds that depend on other kinds come later.
    * Third, by class simple name, and 4th by full class name, to give stable ordering
    * (unless opt'ed out by system property).
    *
    * <p>Note, we use simple name before full name, in case, for some reason, you
    * wanted to control the sort by naming your classes a certain way - easier
    * to change Simple names than packages.</p>
    ***************************************************************************/
   public static void sortMetaDataProducers(List<MetaDataProducerInterface<?>> producers)
   {
      Comparator<MetaDataProducerInterface<?>> comparator = Comparator
         .comparing((MetaDataProducerInterface<?> p) -> p.getSortOrder())
         .thenComparing((MetaDataProducerInterface<?> p) ->
         {
            try
            {
               Class<?> outputType = p.getClass().getMethod("produce", QInstance.class).getReturnType();
               return comparatorValuesByType.getOrDefault(outputType, defaultComparatorValue);
            }
            catch(Exception e)
            {
               return (0);
            }
         });

      //////////////////////////////////////////////////////////////////////////
      // read this system property each time this method is called.           //
      // normally we might read it once into a static var - but, e.g., tests  //
      // might need to change the value over time.  and this isn't a hot code //
      // path at all, so we can bear the cost each time we're called in here. //
      //////////////////////////////////////////////////////////////////////////
      String  propertyName          = "qqq.MetaDataProducerHelper.disableNameTiebreaker";
      boolean disableNameTiebreaker = Boolean.getBoolean(propertyName);
      if(disableNameTiebreaker)
      {
         if(!didLogAboutDisabledTiebreaker)
         {
            didLogAboutDisabledTiebreaker = true;
            LOG.warn("Name tiebreaker is disabled for MetaDataProducerHelper.sortMetaDataProducers.  This is legacy behavior, activated by system property [" + propertyName + "], which may be removed in a future release.");
         }
      }
      else
      {
         comparator = comparator
            .thenComparing(p -> p.getClass().getSimpleName())
            .thenComparing(p -> p.getClass().getName());
      }

      producers.sort(comparator);
   }



   /*******************************************************************************
    ** Recursively find all classes in the given package, that implement MetaDataProducerInterface
    ** run them, and add their output to the given qInstance.
    **
    ** Note - they'll be sorted by the sortOrder they provide.
    **
    ** A producer that fails is logged as a warning and skipped - unless fail-fast
    ** is on for the instance (see isFailOnProducerError), in which case a
    ** QException is thrown.
    *******************************************************************************/
   public static void processAllMetaDataProducersInPackage(QInstance instance, String packageName) throws QException
   {
      List<MetaDataProducerInterface<?>> producers = findProducers(instance, packageName);

      ///////////////////////////////////////////////////////////////////////////
      // execute each one (if enabled), adding their meta data to the instance //
      ///////////////////////////////////////////////////////////////////////////
      for(MetaDataProducerInterface<?> producer : producers)
      {
         if(producer.isEnabled())
         {
            try
            {
               MetaDataProducerOutput metaData = producer.produce(instance);
               if(metaData != null)
               {
                  metaData.addSelfToInstance(instance);
               }
            }
            catch(Exception e)
            {
               if(isFailOnProducerError(instance))
               {
                  throw (new QException("Error executing metaDataProducer [" + producer.getClass().getName() + "]", e));
               }

               LOG.warn("error executing metaDataProducer", e, logPair("producer", producer.getClass().getSimpleName()));
            }
         }
         else
         {
            LOG.debug("Not using producer which is not enabled", logPair("producer", producer.getClass().getSimpleName()));
         }
      }
   }



   /***************************************************************************
    * Check if producer errors should fail fast (throw a QException) instead of
    * being logged as warnings: true if the instance's
    * failOnMetaDataProducerError flag is on, or if the system property
    * {@code qqq.metaData.failOnProducerError} is {@code true}.
    *
    * <p>The system property is read on every call (not cached), so tests can
    * change it - and this isn't a hot code path.</p>
    *
    * @param instance may be null, in which case only the system property is
    * checked.
    ***************************************************************************/
   public static boolean isFailOnProducerError(QInstance instance)
   {
      if(instance != null && BooleanUtils.isTrue(instance.getFailOnMetaDataProducerError()))
      {
         return (true);
      }

      return (Boolean.getBoolean(FAIL_ON_PRODUCER_ERROR_PROPERTY));
   }



   /***************************************************************************
    * For a class that can't be used as a producer: log a warning (and the
    * caller then skips it) - or, if fail-fast is on, throw a QException with
    * the warning's message instead.
    ***************************************************************************/
   private static void warnOrThrow(boolean failOnProducerError, String message, LogPair... logPairs) throws QException
   {
      if(failOnProducerError)
      {
         throw (new QException(message));
      }

      LOG.warn(message, logPairs);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @SuppressWarnings("unchecked")
   private static <T extends Serializable & PossibleValueEnum<T>> MetaDataProducerInterface<?> processMetaDataProducingPossibleValueEnum(Class<?> sourceClass, boolean failOnProducerError) throws QException
   {
      String warningPrefix = "Found a class annotated as @" + QMetaDataProducingPossibleValueEnum.class.getSimpleName();
      if(!PossibleValueEnum.class.isAssignableFrom(sourceClass))
      {
         warnOrThrow(failOnProducerError, warningPrefix + ", but which is not a " + PossibleValueEnum.class.getSimpleName() + ", so it will not be used.", logPair("class", sourceClass.getSimpleName()));
         return null;
      }

      PossibleValueEnum<?>[] values = (PossibleValueEnum<?>[]) sourceClass.getEnumConstants();
      PossibleValueSourceOfEnumGenericMetaDataProducer<T> producer = new PossibleValueSourceOfEnumGenericMetaDataProducer<>(sourceClass.getSimpleName(), (PossibleValueEnum<T>[]) values);
      producer.setSourceClass(sourceClass);
      return producer;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static List<MetaDataProducerInterface<?>> processMetaDataProducingEntity(Class<?> sourceClass, boolean failOnProducerError) throws Exception
   {
      List<MetaDataProducerInterface<?>> rs = new ArrayList<>();

      QMetaDataProducingEntity qMetaDataProducingEntity = sourceClass.getAnnotation(QMetaDataProducingEntity.class);
      String                   warningPrefix            = "Found a class annotated as @" + QMetaDataProducingEntity.class.getSimpleName();

      ///////////////////////////////////////////////////////////
      // make sures class is QRecordEntity and cast it as such //
      ///////////////////////////////////////////////////////////
      if(!QRecordEntity.class.isAssignableFrom(sourceClass))
      {
         warnOrThrow(failOnProducerError, warningPrefix + ", but which is not a " + QRecordEntity.class.getSimpleName() + ", so it will not be used.", logPair("class", sourceClass.getSimpleName()));
         return (rs);
      }

      @SuppressWarnings("unchecked") // safe per the check above.
      Class<? extends QRecordEntity> recordEntityClass = (Class<? extends QRecordEntity>) sourceClass;

      ////////////////////////////////////////////////
      // get TABLE_NAME static field from the class //
      ////////////////////////////////////////////////
      Field tableNameField = recordEntityClass.getDeclaredField("TABLE_NAME");
      if(!tableNameField.getType().equals(String.class))
      {
         warnOrThrow(failOnProducerError, warningPrefix + ", but whose TABLE_NAME field is not a String, so it will not be used.", logPair("class", recordEntityClass.getSimpleName()));
         return (rs);
      }

      String tableNameValue = (String) tableNameField.get(null);

      //////////////////////////////////////////
      // add table producer, if so configured //
      //////////////////////////////////////////
      if(qMetaDataProducingEntity.produceTableMetaData())
      {
         try
         {
            Class<? extends MetaDataCustomizerInterface<?>>              genericMetaProductionCustomizer   = (Class<? extends MetaDataCustomizerInterface<?>>) qMetaDataProducingEntity.tableMetaDataCustomizer();
            Class<? extends MetaDataCustomizerInterface<QTableMetaData>> tableMetaDataProductionCustomizer = null;
            if(!genericMetaProductionCustomizer.equals(MetaDataCustomizerInterface.NoopMetaDataCustomizer.class))
            {
               tableMetaDataProductionCustomizer = (Class<? extends MetaDataCustomizerInterface<QTableMetaData>>) genericMetaProductionCustomizer;
            }

            RecordEntityToTableGenericMetaDataProducer producer = new RecordEntityToTableGenericMetaDataProducer(tableNameValue, recordEntityClass, tableMetaDataProductionCustomizer);
            producer.setSourceClass(recordEntityClass);

            if(tableMetaDataCustomizer != null)
            {
               producer.addRecordEntityTableMetaDataProductionCustomizer(tableMetaDataCustomizer);
            }

            rs.add(producer);
         }
         catch(Exception e)
         {
            throw new QException("Error processing table meta data producer for entity class: " + recordEntityClass.getName(), e);
         }
      }

      ////////////////////////////////////////
      // add PVS producer, if so configured //
      ////////////////////////////////////////
      if(qMetaDataProducingEntity.producePossibleValueSource())
      {
         PossibleValueSourceOfTableGenericMetaDataProducer producer = new PossibleValueSourceOfTableGenericMetaDataProducer(tableNameValue);
         producer.setSourceClass(recordEntityClass);
         rs.add(producer);
      }

      //////////////////////////
      // process child tables //
      //////////////////////////
      for(ChildTable childTable : qMetaDataProducingEntity.childTables())
      {
         Class<? extends QRecordEntity> childEntityClass = childTable.childTableEntityClass();
         if(childTable.childJoin().enabled())
         {
            CollectionUtils.addIfNotNull(rs, processChildJoin(recordEntityClass, childTable, failOnProducerError));

            if(childTable.childRecordListWidget().enabled())
            {
               CollectionUtils.addIfNotNull(rs, processChildRecordListWidget(recordEntityClass, childTable));
            }
         }
         else
         {
            if(childTable.childRecordListWidget().enabled())
            {
               //////////////////////////////////////////////////////////////////////////
               // if not doing the join, can't do the child-widget, so warn about that //
               //////////////////////////////////////////////////////////////////////////
               warnOrThrow(failOnProducerError, warningPrefix + " requested to produce a ChildRecordListWidget, but not produce a Join - which is not allowed (must do join to do widget). ", logPair("class", recordEntityClass.getSimpleName()), logPair("childEntityClass", childEntityClass.getSimpleName()));
            }
         }
      }

      return (rs);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static MetaDataProducerInterface<?> processChildRecordListWidget(Class<? extends QRecordEntity> sourceClass, ChildTable childTable) throws Exception
   {
      Class<? extends QRecordEntity> childEntityClass = childTable.childTableEntityClass();
      String                         parentTableName  = getTableNameStaticFieldValue(sourceClass);
      String                         childTableName   = getTableNameStaticFieldValue(childEntityClass);

      ChildRecordListWidget                                        childRecordListWidget = childTable.childRecordListWidget();
      ChildRecordListWidgetFromRecordEntityGenericMetaDataProducer producer              = new ChildRecordListWidgetFromRecordEntityGenericMetaDataProducer(childTableName, parentTableName, childRecordListWidget);
      producer.setSourceClass(sourceClass);
      return producer;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static String findPossibleValueField(Class<? extends QRecordEntity> entityClass, String possibleValueSourceName)
   {
      for(Field field : entityClass.getDeclaredFields())
      {
         if(field.isAnnotationPresent(QField.class))
         {
            QField qField = field.getAnnotation(QField.class);
            if(qField.possibleValueSourceName().equals(possibleValueSourceName))
            {
               return field.getName();
            }
         }
      }

      return (null);
   }



   /***************************************************************************
    ** does the entity class (or a superclass) declare a @QField with this name?
    ***************************************************************************/
   private static boolean hasQFieldNamed(Class<?> entityClass, String fieldName)
   {
      for(Class<?> c = entityClass; c != null && !Object.class.equals(c); c = c.getSuperclass())
      {
         for(Field field : c.getDeclaredFields())
         {
            if(field.getName().equals(fieldName) && field.isAnnotationPresent(QField.class))
            {
               return (true);
            }
         }
      }

      return (false);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static MetaDataProducerInterface<?> processChildJoin(Class<? extends QRecordEntity> entityClass, ChildTable childTable, boolean failOnProducerError) throws Exception
   {
      Class<? extends QRecordEntity> childEntityClass = childTable.childTableEntityClass();

      String parentTableName = getTableNameStaticFieldValue(entityClass);
      String childTableName  = getTableNameStaticFieldValue(childEntityClass);

      ////////////////////////////////////////////////////////////////////////////
      // an explicit joinFieldName selects the child's join field; else, find   //
      // the child field whose possibleValueSource references the parent table. //
      ////////////////////////////////////////////////////////////////////////////
      String possibleValueFieldName;
      if(StringUtils.hasContent(childTable.joinFieldName()))
      {
         possibleValueFieldName = childTable.joinFieldName();
         if(!hasQFieldNamed(childEntityClass, possibleValueFieldName))
         {
            warnOrThrow(failOnProducerError, "ChildTable joinFieldName [" + possibleValueFieldName + "] is not a @QField in [" + childEntityClass.getSimpleName() + "]");
            return (null);
         }
      }
      else
      {
         possibleValueFieldName = findPossibleValueField(childEntityClass, parentTableName);
         if(!StringUtils.hasContent(possibleValueFieldName))
         {
            warnOrThrow(failOnProducerError, "Could not find field in [" + childEntityClass.getSimpleName() + "] with possibleValueSource referencing table [" + entityClass.getSimpleName() + "]");
            return (null);
         }
      }

      ChildJoinFromRecordEntityGenericMetaDataProducer producer = new ChildJoinFromRecordEntityGenericMetaDataProducer(childTableName, parentTableName, possibleValueFieldName, childTable.childJoin().orderBy(), childTable.childJoin().isOneToOne());
      producer.setSourceClass(entityClass);
      return producer;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static MetaDataProducerInterface<?> processMetaDataProducer(Class<?> sourceCClass, boolean failOnProducerError) throws Exception
   {
      for(Constructor<?> constructor : sourceCClass.getConstructors())
      {
         if(constructor.getParameterCount() == 0)
         {
            Object o = constructor.newInstance();
            MetaDataProducerInterface<?> producer = (MetaDataProducerInterface<?>) o;
            producer.setSourceClass(sourceCClass);
            return producer;
         }
      }

      warnOrThrow(failOnProducerError, "Found a class which implements MetaDataProducerInterface, but it does not have a no-arg constructor, so it cannot be used.", logPair("class", sourceCClass.getSimpleName()));
      return null;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static String getTableNameStaticFieldValue(Class<?> aClass) throws NoSuchFieldException, IllegalAccessException
   {
      Field tableNameField = aClass.getDeclaredField("TABLE_NAME");
      if(!tableNameField.getType().equals(String.class))
      {
         return (null);
      }

      String tableNameValue = (String) tableNameField.get(null);
      return (tableNameValue);
   }



   /*******************************************************************************
    ** Getter for tableMetaDataCustomizer
    *******************************************************************************/
   public MetaDataCustomizerInterface<QTableMetaData> getTableMetaDataCustomizer()
   {
      return (MetaDataProducerHelper.tableMetaDataCustomizer);
   }



   /*******************************************************************************
    ** Setter for tableMetaDataCustomizer
    *******************************************************************************/
   public void setTableMetaDataCustomizer(MetaDataCustomizerInterface<QTableMetaData> tableMetaDataCustomizer)
   {
      MetaDataProducerHelper.tableMetaDataCustomizer = tableMetaDataCustomizer;
   }



   /*******************************************************************************
    ** Fluent setter for tableMetaDataCustomizer
    *******************************************************************************/
   public void withTableMetaDataCustomizer(MetaDataCustomizerInterface<QTableMetaData> tableMetaDataCustomizer)
   {
      MetaDataProducerHelper.tableMetaDataCustomizer = tableMetaDataCustomizer;
   }

}
