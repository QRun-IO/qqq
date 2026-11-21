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

package com.kingsrook.qqq.backend.core.instances;


import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.QBackendModuleDispatcher;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** A check made once, when an application starts: the tables that core declares
 ** and that gained a standard date field (createDate, modifyDate) have the
 ** column for it in the application's database.
 **
 ** An application creates these tables, so it adds the columns - before it runs
 ** a core that has the fields.  Without this check a database that was not
 ** migrated does not stop the application; it loses data quietly instead: an
 ** audit that cannot be inserted is logged and dropped, and inside a caller's
 ** transaction on PostgreSQL the failed audit insert leaves that transaction
 ** unable to store the caller's own write.  So the application refuses to
 ** start, with one message that names every missing column.
 **
 ** Only a table the instance has is checked, and only on a backend that has
 ** columns to ask about (QBackendModuleInterface.findMissingColumns): a table
 ** on a memory or an API backend is not looked at.  A database that cannot be
 ** asked when the application starts (it is unreachable, or the table is not
 ** there at all) is not a finding of this check.
 *******************************************************************************/
public final class StandardDateColumnsCheck
{
   private static final QLogger LOG = QLogger.getLogger(StandardDateColumnsCheck.class);

   public static final String MIGRATION_SCRIPTS = "docs/migration/standard-dates/postgresql.sql or mysql.sql in the QQQ repository (the statements are also in its changelog)";

   private static final List<String> BOTH        = List.of("createDate", "modifyDate");
   private static final List<String> MODIFY_DATE = List.of("modifyDate");

   ////////////////////////////////////////////////////////////////////////////////////
   // the tables that gained a standard date field, by the names their providers    //
   // give them (the last two are declared by qqq-middleware-api and by             //
   // qqq-backend-module-api; qqq-esb checks its own two tables, whose names an     //
   // application chooses, when its runtime starts)                                 //
   ////////////////////////////////////////////////////////////////////////////////////
   private static final Map<String, List<String>> TABLES = new LinkedHashMap<>();

   static
   {
      TABLES.put("audit", BOTH);
      TABLES.put("auditDetail", BOTH);
      TABLES.put("jobs_event", MODIFY_DATE);
      TABLES.put("jobs_row_error", MODIFY_DATE);
      TABLES.put("jobs_upload", MODIFY_DATE);
      TABLES.put("jobs_log", BOTH);
      TABLES.put("jobs_worker", BOTH);
      TABLES.put("health_check", BOTH);
      TABLES.put("health_check_result", BOTH);
      TABLES.put("health_component", BOTH);
      TABLES.put("redirectState", MODIFY_DATE);
      TABLES.put("output_delivery", BOTH);
      TABLES.put("delivery_log", BOTH);
      TABLES.put("queryStat", BOTH);
      TABLES.put("queryStatJoinTable", BOTH);
      TABLES.put("queryStatCriteriaField", BOTH);
      TABLES.put("queryStatOrderByField", BOTH);
      TABLES.put("apiLog", BOTH);
      TABLES.put("outboundApiLog", BOTH);
   }



   /*******************************************************************************
    ** not instantiable
    *******************************************************************************/
   private StandardDateColumnsCheck()
   {
   }



   /*******************************************************************************
    ** Refuse (by throwing) when a table of the instance that gained a standard
    ** date field has no column for it.  Called once as the application starts.
    *******************************************************************************/
   public static void verify(QInstance instance) throws QException
   {
      verify(instance, TABLES);
   }



   /*******************************************************************************
    ** The same check for the given tables (table name to field names), for a
    ** module that declares tables of its own.
    *******************************************************************************/
   public static void verify(QInstance instance, Map<String, List<String>> fieldNamesByTableName) throws QException
   {
      List<String> missingColumns = new ArrayList<>();
      for(Map.Entry<String, List<String>> entry : fieldNamesByTableName.entrySet())
      {
         QTableMetaData table = instance.getTable(entry.getKey());
         if(table == null || table.getFields() == null)
         {
            continue;
         }

         QBackendMetaData backend    = instance.getBackend(table.getBackendName());
         List<String>     fieldNames = entry.getValue().stream().filter(table.getFields()::containsKey).toList();
         if(backend == null || fieldNames.isEmpty())
         {
            continue;
         }

         try
         {
            missingColumns.addAll(new QBackendModuleDispatcher().getQBackendModule(backend).findMissingColumns(backend, table, fieldNames));
         }
         catch(Exception e)
         {
            ///////////////////////////////////////////////////////////////////////////////
            // the database could not be asked: that is another failure, with its own   //
            // signals - it is not a finding that a column is missing                   //
            ///////////////////////////////////////////////////////////////////////////////
            LOG.warn("Could not check a table for its standard date columns as the application starts", e, logPair("tableName", table.getName()));
         }
      }

      if(!missingColumns.isEmpty())
      {
         throw (new QException("This application cannot start: its database has not been migrated for this version of QQQ. Missing columns: "
            + String.join(", ", missingColumns)
            + ". Every table QQQ declares has a create date and a modify date; add the columns with " + MIGRATION_SCRIPTS
            + ", then start the application again."));
      }
   }
}
