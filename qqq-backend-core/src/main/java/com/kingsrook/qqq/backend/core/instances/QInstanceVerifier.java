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


import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.permissions.BulkTableActionProcessPermissionChecker;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.jobs.JobTablePermissions;
import com.kingsrook.qqq.backend.core.jobs.progress.JobLogPermissions;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaDataInterface;
import com.kingsrook.qqq.backend.core.model.metadata.fields.JsonPathStorage;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableBackendDetails;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** Reusable composition, permission, security-lock, and schema-parity verifier
 ** for any {@link QInstance}.
 **
 ** <p>Intended for use in host application build verification tests and startup
 ** health checks to catch undeclared custom permissions, missing security key
 ** types, or table/column drift between metadata and migrated RDBMS schemas.</p>
 *******************************************************************************/
public final class QInstanceVerifier
{
   private static final Set<String> SYSTEM_ONLY_WRITE_CHECKER_NAMES = Set.of(
      JobTablePermissions.class.getName(),
      JobLogPermissions.class.getName());



   /*******************************************************************************
    ** Utility class - not instantiable.
    *******************************************************************************/
   private QInstanceVerifier()
   {
   }



   /*******************************************************************************
    ** Verify that every app, non-hidden table, non-hidden process, report, and
    ** widget in the instance is accessible when a session holds every permission
    ** returned by {@link PermissionsHelper#getAllAvailablePermissionNames(QInstance)}
    ** and has all registered {@link SessionSecurityKeyProvidersMetaData} applied.
    **
    ** @param qInstance the instance to verify
    ** @return list of human-readable failure descriptions (empty when all pass)
    *******************************************************************************/
   public static List<String> verifyAllObjectsAccessibleWithAllPermissions(QInstance qInstance)
   {
      return (verifyAllObjectsAccessibleWithAllPermissions(qInstance, null));
   }



   /*******************************************************************************
    ** Verify that every app, non-hidden table, non-hidden process, report, and
    ** widget in the instance is accessible using the supplied base session
    ** augmented with all available permissions and all registered session
    ** security key providers.
    **
    ** @param qInstance   the instance to verify
    ** @param baseSession optional starting session (a fresh admin session is
    **                    created when null)
    ** @return list of human-readable failure descriptions (empty when all pass)
    *******************************************************************************/
   public static List<String> verifyAllObjectsAccessibleWithAllPermissions(QInstance qInstance, QSession baseSession)
   {
      List<String> failures = new ArrayList<>();
      if(qInstance == null)
      {
         failures.add("QInstance must not be null.");
         return (failures);
      }

      QSession  session        = prepareVerificationSession(qInstance, baseSession);
      QInstance beforeInstance = QContext.getQInstance();
      QSession  beforeSession  = QContext.getQSession();
      try
      {
         QContext.setQInstance(qInstance);
         QContext.setQSession(session);
         verifyApps(qInstance, failures);
         verifyTables(qInstance, failures);
         verifyProcesses(qInstance, failures);
         verifyReports(qInstance, failures);
         verifyWidgets(qInstance, failures);
      }
      finally
      {
         QContext.setQInstance(beforeInstance);
         QContext.setQSession(beforeSession);
      }

      return (failures);
   }



   /*******************************************************************************
    ** Verify that every {@link RecordSecurityLock} (including locks nested inside
    ** {@link MultiRecordSecurityLock}) on every table references a
    ** {@link com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType}
    ** registered in the instance.
    **
    ** @param qInstance the instance to verify
    ** @return list of failure descriptions (empty when all pass)
    *******************************************************************************/
   public static List<String> verifyRecordSecurityLocksRegistered(QInstance qInstance)
   {
      List<String> failures = new ArrayList<>();
      if(qInstance == null)
      {
         failures.add("QInstance must not be null.");
         return (failures);
      }

      for(QTableMetaData table : CollectionUtils.nonNullMap(qInstance.getTables()).values())
      {
         for(RecordSecurityLock lock : CollectionUtils.nonNullList(table.getRecordSecurityLocks()))
         {
            checkRecordSecurityLock(qInstance, table.getName(), lock, failures);
         }
      }

      return (failures);
   }



   /*******************************************************************************
    ** Verify that every table assigned to {@code backendName} exists in the
    ** database backing {@code connection}, and that every non-hidden, non-virtual
    ** field maps to an actual physical column.
    **
    ** <p>Handles both uppercase (e.g., H2) and lowercase (e.g., PostgreSQL)
    ** identifier folds via {@link DatabaseMetaData#getColumns}.</p>
    **
    ** @param qInstance   the instance whose tables should be verified
    ** @param backendName the QQQ backend name to filter tables by
    ** @param connection  an open JDBC connection to the migrated database
    ** @return list of missing table or missing column descriptions (empty when all pass)
    ** @throws SQLException if JDBC metadata retrieval fails
    *******************************************************************************/
   public static List<String> verifyRdbmsSchemaColumnParity(QInstance qInstance, String backendName, Connection connection) throws SQLException
   {
      List<String> failures = new ArrayList<>();
      if(qInstance == null)
      {
         failures.add("QInstance must not be null.");
         return (failures);
      }
      if(!StringUtils.hasContent(backendName))
      {
         failures.add("backendName must not be blank.");
         return (failures);
      }
      if(connection == null)
      {
         failures.add("JDBC Connection must not be null.");
         return (failures);
      }

      DatabaseMetaData metaData      = connection.getMetaData();
      String           catalog       = safeCatalog(connection);
      String           defaultSchema = safeSchema(connection);

      Map<String, Map<String, Set<String>>> columnsBySchemaAndTableLower = new HashMap<>();

      for(QTableMetaData table : CollectionUtils.nonNullMap(qInstance.getTables()).values())
      {
         if(!Objects.equals(backendName, table.getBackendName()))
         {
            continue;
         }

         String physicalTableName = resolvePhysicalTableName(table);
         String targetSchema      = defaultSchema;
         String bareTableName     = physicalTableName;
         int    dotIndex          = physicalTableName.indexOf('.');
         if(dotIndex > 0 && dotIndex < physicalTableName.length() - 1)
         {
            targetSchema = physicalTableName.substring(0, dotIndex);
            bareTableName = physicalTableName.substring(dotIndex + 1);
         }

         String schemaCacheKey = targetSchema == null ? "" : targetSchema.toLowerCase(Locale.ROOT);
         Map<String, Set<String>> columnsByTableLower = columnsBySchemaAndTableLower.get(schemaCacheKey);
         if(columnsByTableLower == null)
         {
            columnsByTableLower = loadColumnsForSchema(metaData, catalog, targetSchema);
            columnsBySchemaAndTableLower.put(schemaCacheKey, columnsByTableLower);
         }

         Set<String> physicalColumns = columnsByTableLower.get(bareTableName.toLowerCase(Locale.ROOT));
         if(physicalColumns == null)
         {
            failures.add("Table [" + table.getName() + "] (physical table [" + physicalTableName + "]) does not exist in backend [" + backendName + "].");
            continue;
         }

         Set<String> checkedColumns = new HashSet<>();
         for(QFieldMetaData field : CollectionUtils.nonNullMap(table.getFields()).values())
         {
            if(field == null || field.getIsHidden() || field instanceof QVirtualFieldMetaData)
            {
               continue;
            }

            String physicalColumnName = resolvePhysicalColumnName(field);
            if(!StringUtils.hasContent(physicalColumnName))
            {
               continue;
            }
            String normalizedColumn = physicalColumnName.toLowerCase(Locale.ROOT);
            if(checkedColumns.add(normalizedColumn) && !physicalColumns.contains(normalizedColumn))
            {
               failures.add("Table [" + table.getName() + "] field [" + field.getName() + "] expects column [" + physicalColumnName + "] in physical table [" + physicalTableName + "], but it was not found.");
            }
         }
      }

      return (failures);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QSession prepareVerificationSession(QInstance qInstance, QSession baseSession)
   {
      QSession session = baseSession == null ? new QSession() : baseSession;
      if(session.getUser() == null)
      {
         QUser user = new QUser();
         user.setIdReference("verifier-admin");
         user.setFullName("Verifier Admin");
         user.setEmail("verifier-admin@example.invalid");
         session.setUser(user);
      }

      Collection<String> allPermissions = PermissionsHelper.getAllAvailablePermissionNames(qInstance);
      Set<String>        merged         = new LinkedHashSet<>(CollectionUtils.nonNullCollection(session.getPermissions()));
      merged.addAll(allPermissions);
      session.setPermissions(merged);

      QInstance beforeInstance = QContext.getQInstance();
      QSession  beforeSession  = QContext.getQSession();
      try
      {
         QContext.setQInstance(qInstance);
         QContext.setQSession(session);
         SessionSecurityKeyProvidersMetaData.applyAll(qInstance, session);
      }
      finally
      {
         QContext.setQInstance(beforeInstance);
         QContext.setQSession(beforeSession);
      }

      return (session);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void verifyApps(QInstance qInstance, List<String> failures)
   {
      for(QAppMetaData app : CollectionUtils.nonNullMap(qInstance.getApps()).values())
      {
         if(!PermissionsHelper.hasAppPermission(new AbstractActionInput(), app.getName()))
         {
            failures.add("App [" + app.getName() + "] is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void verifyTables(QInstance qInstance, List<String> failures)
   {
      for(QTableMetaData table : CollectionUtils.nonNullMap(qInstance.getTables()).values())
      {
         if(table.getIsHidden())
         {
            continue;
         }

         QBackendMetaData backend            = qInstance.getBackend(table.getBackendName());
         boolean          systemOnlyWrites   = isSystemOnlyWriteTable(table, qInstance);
         boolean          canRead            = table.isCapabilityEnabled(backend, Capability.TABLE_QUERY) || table.isCapabilityEnabled(backend, Capability.TABLE_GET);

         if(canRead && !PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(table.getName(), TablePermissionSubType.READ), table.getName(), TablePermissionSubType.READ))
         {
            failures.add("Table [" + table.getName() + "] READ is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
         }

         if(!systemOnlyWrites)
         {
            if(table.isCapabilityEnabled(backend, Capability.TABLE_INSERT)
               && !PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(table.getName(), TablePermissionSubType.INSERT), table.getName(), TablePermissionSubType.INSERT))
            {
               failures.add("Table [" + table.getName() + "] INSERT is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
            }
            if(table.isCapabilityEnabled(backend, Capability.TABLE_UPDATE)
               && !PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(table.getName(), TablePermissionSubType.EDIT), table.getName(), TablePermissionSubType.EDIT))
            {
               failures.add("Table [" + table.getName() + "] EDIT is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
            }
            if(table.isCapabilityEnabled(backend, Capability.TABLE_DELETE)
               && !PermissionsHelper.hasTablePermission(PermissionsHelper.tableActionInputFor(table.getName(), TablePermissionSubType.DELETE), table.getName(), TablePermissionSubType.DELETE))
            {
               failures.add("Table [" + table.getName() + "] DELETE is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
            }
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void verifyProcesses(QInstance qInstance, List<String> failures)
   {
      for(QProcessMetaData process : CollectionUtils.nonNullMap(qInstance.getProcesses()).values())
      {
         if(process.getIsHidden())
         {
            continue;
         }
         if(isBulkWriteProcessForSystemOnlyWriteTable(process, qInstance))
         {
            continue;
         }

         if(!PermissionsHelper.hasProcessPermission(new RunProcessInput().withProcessName(process.getName()), process.getName()))
         {
            failures.add("Process [" + process.getName() + "] is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void verifyReports(QInstance qInstance, List<String> failures)
   {
      for(QReportMetaData report : CollectionUtils.nonNullMap(qInstance.getReports()).values())
      {
         if(!PermissionsHelper.hasReportPermission(new AbstractActionInput(), report.getName()))
         {
            failures.add("Report [" + report.getName() + "] is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void verifyWidgets(QInstance qInstance, List<String> failures)
   {
      for(QWidgetMetaDataInterface widget : CollectionUtils.nonNullMap(qInstance.getWidgets()).values())
      {
         if(!PermissionsHelper.hasWidgetPermission(new AbstractActionInput(), widget.getName()))
         {
            failures.add("Widget [" + widget.getName() + "] is denied even with all available permissions - check CustomPermissionChecker or DeclaredPermissionsMetaData.");
         }
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isSystemOnlyWriteTable(QTableMetaData table, QInstance qInstance)
   {
      QPermissionRules rules = PermissionsHelper.getEffectivePermissionRules(table, qInstance);
      if(rules == null || rules.getCustomPermissionChecker() == null)
      {
         return (false);
      }
      return (SYSTEM_ONLY_WRITE_CHECKER_NAMES.contains(rules.getCustomPermissionChecker().getName()));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isBulkWriteProcessForSystemOnlyWriteTable(QProcessMetaData process, QInstance qInstance)
   {
      QPermissionRules rules = PermissionsHelper.getEffectivePermissionRules(process, qInstance);
      if(rules == null || rules.getCustomPermissionChecker() == null)
      {
         return (false);
      }
      QCodeReference checker = rules.getCustomPermissionChecker();
      if(!BulkTableActionProcessPermissionChecker.class.getName().equals(checker.getName()))
      {
         return (false);
      }
      String processName = process.getName();
      if(processName == null || processName.indexOf('.') < 0)
      {
         return (false);
      }
      String         tableName = processName.substring(0, processName.indexOf('.'));
      QTableMetaData table     = qInstance.getTable(tableName);
      return (table != null && isSystemOnlyWriteTable(table, qInstance));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void checkRecordSecurityLock(QInstance qInstance, String tableName, RecordSecurityLock lock, List<String> failures)
   {
      if(lock == null)
      {
         failures.add("Table [" + tableName + "] has a null RecordSecurityLock.");
         return;
      }

      if(lock instanceof MultiRecordSecurityLock multiLock)
      {
         for(RecordSecurityLock nested : CollectionUtils.nonNullList(multiLock.getLocks()))
         {
            checkRecordSecurityLock(qInstance, tableName, nested, failures);
         }
         return;
      }

      String keyTypeName = lock.getSecurityKeyType();
      if(!StringUtils.hasContent(keyTypeName))
      {
         failures.add("Table [" + tableName + "] has a RecordSecurityLock with a missing securityKeyType.");
      }
      else if(qInstance.getSecurityKeyType(keyTypeName) == null)
      {
         failures.add("Table [" + tableName + "] RecordSecurityLock references unregistered QSecurityKeyType [" + keyTypeName + "].");
      }
   }



   /*******************************************************************************
    ** Resolve the physical SQL table name, inspecting {@link QTableBackendDetails}
    ** reflectively for {@code getTableName()} so core has no compile-time
    ** dependency on {@code qqq-backend-module-rdbms}.
    *******************************************************************************/
   private static String resolvePhysicalTableName(QTableMetaData table)
   {
      QTableBackendDetails details = table.getBackendDetails();
      if(details != null)
      {
         try
         {
            Method getTableName = details.getClass().getMethod("getTableName");
            Object result       = getTableName.invoke(details);
            if(result instanceof String tableName && StringUtils.hasContent(tableName))
            {
               return (tableName);
            }
         }
         catch(ReflectiveOperationException ignored)
         {
            // backend details without getTableName() fall back to table name
         }
      }
      return (table.getName());
   }



   /*******************************************************************************
    ** Resolve the physical SQL column name for a non-virtual field.
    *******************************************************************************/
   private static String resolvePhysicalColumnName(QFieldMetaData field)
   {
      if(field.getBackendStorage() instanceof JsonPathStorage jsonPathStorage)
      {
         return (jsonPathStorage.getColumnName());
      }
      return (StringUtils.hasContent(field.getBackendName()) ? field.getBackendName() : field.getName());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static Map<String, Set<String>> loadColumnsForSchema(DatabaseMetaData metaData, String catalog, String schema) throws SQLException
   {
      Map<String, Set<String>> columnsByTableLower = new HashMap<>();
      try(ResultSet rs = metaData.getColumns(catalog, schema, null, null))
      {
         while(rs.next())
         {
            String tableName  = rs.getString("TABLE_NAME");
            String columnName = rs.getString("COLUMN_NAME");
            if(StringUtils.hasContent(tableName) && StringUtils.hasContent(columnName))
            {
               columnsByTableLower
                  .computeIfAbsent(tableName.toLowerCase(Locale.ROOT), key -> new HashSet<>())
                  .add(columnName.toLowerCase(Locale.ROOT));
            }
         }
      }

      if(columnsByTableLower.isEmpty() && StringUtils.hasContent(schema))
      {
         String alternateSchema = schema.equals(schema.toUpperCase(Locale.ROOT))
            ? schema.toLowerCase(Locale.ROOT)
            : schema.toUpperCase(Locale.ROOT);
         try(ResultSet rs = metaData.getColumns(catalog, alternateSchema, null, null))
         {
            while(rs.next())
            {
               String tableName  = rs.getString("TABLE_NAME");
               String columnName = rs.getString("COLUMN_NAME");
               if(StringUtils.hasContent(tableName) && StringUtils.hasContent(columnName))
               {
                  columnsByTableLower
                     .computeIfAbsent(tableName.toLowerCase(Locale.ROOT), key -> new HashSet<>())
                     .add(columnName.toLowerCase(Locale.ROOT));
               }
            }
         }
      }

      return (columnsByTableLower);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String safeCatalog(Connection connection)
   {
      try
      {
         String catalog = connection.getCatalog();
         return (StringUtils.hasContent(catalog) ? catalog : null);
      }
      catch(SQLException | AbstractMethodError ignored)
      {
         return (null);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String safeSchema(Connection connection)
   {
      try
      {
         String schema = connection.getSchema();
         return (StringUtils.hasContent(schema) ? schema : null);
      }
      catch(SQLException | AbstractMethodError ignored)
      {
         return (null);
      }
   }

}
