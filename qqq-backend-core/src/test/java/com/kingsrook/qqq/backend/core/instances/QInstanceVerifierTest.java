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


import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.dashboard.widgets.DefaultWidgetRenderer;
import com.kingsrook.qqq.backend.core.actions.permissions.AvailablePermission;
import com.kingsrook.qqq.backend.core.actions.permissions.CustomPermissionChecker;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionSubType;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.JsonPathStorage;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithName;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportDataSource;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportField;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportView;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.ReportType;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableBackendDetails;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for {@link QInstanceVerifier}.
 *******************************************************************************/
class QInstanceVerifierTest extends BaseTest
{

   /*******************************************************************************
    ** Checker testing an undeclared permission string (does not override
    ** handlesBuildAvailablePermission).
    *******************************************************************************/
   public static class UndeclaredPermissionChecker implements CustomPermissionChecker
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(!QContext.getQSession().hasPermission("secret.undeclared.admin"))
         {
            throw (new QPermissionDeniedException("Missing secret.undeclared.admin"));
         }
      }
   }



   /*******************************************************************************
    ** Checker declaring its custom permissions via buildAvailablePermissions.
    *******************************************************************************/
   public static class DeclaredMultiPermissionChecker implements CustomPermissionChecker
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(!QContext.getQSession().hasPermission("declared.admin") && !QContext.getQSession().hasPermission("declared.user"))
         {
            throw (new QPermissionDeniedException("Denied"));
         }
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public boolean handlesBuildAvailablePermission()
      {
         return (true);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public Collection<AvailablePermission> buildAvailablePermissions(
         QPermissionRules rules,
         PermissionSubType permissionSubType,
         String baseName,
         MetaDataWithName metaDataWithName,
         String objectType)
      {
         return (List.of(
            new AvailablePermission().withName("declared.admin").withObjectName(metaDataWithName.getLabel()).withObjectType(objectType).withPermissionType("Admin"),
            new AvailablePermission().withName("declared.user").withObjectName(metaDataWithName.getLabel()).withObjectType(objectType).withPermissionType("User")));
      }
   }



   /*******************************************************************************
    ** Checker requiring a session security key populated by a provider.
    *******************************************************************************/
   public static class SessionKeyRequiringChecker implements CustomPermissionChecker
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException
      {
         if(QContext.getQSession().getSecurityKeyValues("tenantKey").isEmpty())
         {
            throw (new QPermissionDeniedException("Missing tenantKey session security key"));
         }
      }
   }



   /*******************************************************************************
    ** Test backend details exposing getTableName() like RDBMSTableBackendDetails.
    *******************************************************************************/
   public static class NamedTableBackendDetails extends QTableBackendDetails
   {
      private String tableName;



      /*******************************************************************************
       **
       *******************************************************************************/
      public NamedTableBackendDetails withTableName(String tableName)
      {
         this.tableName = tableName;
         return (this);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      public String getTableName()
      {
         return (this.tableName);
      }



      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      protected QTableBackendDetails finishClone(QTableBackendDetails cloned)
      {
         ((NamedTableBackendDetails) cloned).tableName = this.tableName;
         return (cloned);
      }
   }



   /*******************************************************************************
    ** verifyAllObjectsAccessibleWithAllPermissions catches undeclared custom
    ** permissions and passes once declared via QBitMetaData or
    ** CustomPermissionChecker.buildAvailablePermissions.
    *******************************************************************************/
   @Test
   void testVerifyAllObjectsAccessibleCatchesUndeclaredAndPassesWhenDeclared() throws QException
   {
      QInstance qInstance = buildProtectedInstance();

      qInstance.getApp("assistantAdmin").setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
         .withCustomPermissionChecker(new QCodeReference(UndeclaredPermissionChecker.class)));
      qInstance.getProcess("secretProcess").setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
         .withCustomPermissionChecker(new QCodeReference(UndeclaredPermissionChecker.class)));

      List<String> failuresBefore = QInstanceVerifier.verifyAllObjectsAccessibleWithAllPermissions(qInstance);
      assertThat(failuresBefore)
         .hasSize(2)
         .anyMatch(msg -> msg.contains("App [assistantAdmin]"))
         .anyMatch(msg -> msg.contains("Process [secretProcess]"));

      /////////////////////////////////////////////////////////////////////////
      // Declaring the permission on QBitMetaData resolves both failures!    //
      /////////////////////////////////////////////////////////////////////////
      qInstance.addQBit(new QBitMetaData()
         .withGroupId("com.example")
         .withArtifactId("qbit-assistant")
         .withVersion("1.0.0")
         .withDeclaredPermissionNames(List.of("secret.undeclared.admin")));

      List<String> failuresAfterQBit = QInstanceVerifier.verifyAllObjectsAccessibleWithAllPermissions(qInstance);
      assertThat(failuresAfterQBit).isEmpty();

      /////////////////////////////////////////////////////////////////////////
      // Multi-permission checker via buildAvailablePermissions also passes  //
      /////////////////////////////////////////////////////////////////////////
      qInstance.getTable("orders").setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS)
         .withCustomPermissionChecker(new QCodeReference(DeclaredMultiPermissionChecker.class)));
      assertThat(QInstanceVerifier.verifyAllObjectsAccessibleWithAllPermissions(qInstance)).isEmpty();
   }



   /*******************************************************************************
    ** verifyAllObjectsAccessibleWithAllPermissions applies registered
    ** SessionSecurityKeyProvidersMetaData and handles DurableJobsMetaDataProvider
    ** kernel tables without false positives.
    *******************************************************************************/
   @Test
   void testVerifyAppliesSessionKeyProvidersAndHandlesDurableJobsKernelTables() throws QException
   {
      QInstance qInstance = buildProtectedInstance();
      new DurableJobsMetaDataProvider().defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);

      qInstance.getReport("salesReport").setPermissionRules(new QPermissionRules()
         .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
         .withCustomPermissionChecker(new QCodeReference(SessionKeyRequiringChecker.class)));

      /////////////////////////////////////////////////////////////////////////
      // Fails before session key provider is registered                     //
      /////////////////////////////////////////////////////////////////////////
      assertThat(QInstanceVerifier.verifyAllObjectsAccessibleWithAllPermissions(qInstance))
         .anyMatch(msg -> msg.contains("Report [salesReport]"));

      /////////////////////////////////////////////////////////////////////////
      // Passes once QBit registers its session security key provider        //
      /////////////////////////////////////////////////////////////////////////
      qInstance.addQBit(new QBitMetaData()
         .withGroupId("com.example")
         .withArtifactId("qbit-tenant")
         .withVersion("1.0.0")
         .withSessionSecurityKeyProvider((instance, session) -> session.withSecurityKeyValue("tenantKey", "tenant-1")));

      new QInstanceEnricher(qInstance).enrich();
      assertThat(QInstanceVerifier.verifyAllObjectsAccessibleWithAllPermissions(qInstance)).isEmpty();
   }



   /*******************************************************************************
    ** verifyRecordSecurityLocksRegistered catches unregistered security key
    ** types, including locks nested inside MultiRecordSecurityLock.
    *******************************************************************************/
   @Test
   void testVerifyRecordSecurityLocksRegistered()
   {
      QInstance qInstance = new QInstance();
      qInstance.addSecurityKeyType(new QSecurityKeyType().withName("registeredKey"));

      QTableMetaData goodTable = new QTableMetaData()
         .withName("goodTable")
         .withRecordSecurityLock(new RecordSecurityLock().withSecurityKeyType("registeredKey").withFieldName("ownerId"));
      qInstance.addTable(goodTable);

      assertThat(QInstanceVerifier.verifyRecordSecurityLocksRegistered(qInstance)).isEmpty();

      QTableMetaData badTable = new QTableMetaData()
         .withName("badTable")
         .withRecordSecurityLock(new MultiRecordSecurityLock()
            .withOperator(MultiRecordSecurityLock.BooleanOperator.OR)
            .withLock(new RecordSecurityLock().withSecurityKeyType("registeredKey").withFieldName("ownerId"))
            .withLock(new RecordSecurityLock().withSecurityKeyType("missingKey").withFieldName("orgId")));
      qInstance.addTable(badTable);

      List<String> failures = QInstanceVerifier.verifyRecordSecurityLocksRegistered(qInstance);
      assertThat(failures)
         .hasSize(1)
         .first()
         .asString()
         .contains("badTable")
         .contains("missingKey");
   }



   /*******************************************************************************
    ** verifyRdbmsSchemaColumnParity verifies tables and columns against an
    ** in-memory H2 JDBC database (catching missing tables & missing columns,
    ** while supporting backendName, JsonPathStorage, hidden/virtual skips, and
    ** custom physical table names).
    *******************************************************************************/
   @Test
   void testVerifyRdbmsSchemaColumnParityAgainstH2() throws Exception
   {
      String dbUrl = "jdbc:h2:mem:verifier_test_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
      try(Connection connection = DriverManager.getConnection(dbUrl, "sa", ""))
      {
         try(Statement stmt = connection.createStatement())
         {
            stmt.execute("CREATE TABLE customer_orders (id INT PRIMARY KEY, order_number VARCHAR(50), custom_json CLOB)");
         }

         QInstance qInstance = new QInstance();
         QTableMetaData orders = new QTableMetaData()
            .withName("orders")
            .withBackendName("rdbms")
            .withBackendDetails(new NamedTableBackendDetails().withTableName("customer_orders"))
            .withField(new QFieldMetaData("id", QFieldType.INTEGER))
            .withField(new QFieldMetaData("orderNumber", QFieldType.STRING).withBackendName("order_number"))
            .withField(new QFieldMetaData("customTag", QFieldType.STRING).withBackendStorage(new JsonPathStorage().withColumnName("custom_json").withKey("tag")))
            .withField(new QFieldMetaData("hiddenField", QFieldType.STRING).withIsHidden(true))
            .withVirtualField(new QVirtualFieldMetaData("computedTotal", QFieldType.DECIMAL));
         qInstance.addTable(orders);

         QTableMetaData memoryOnly = new QTableMetaData()
            .withName("memoryOnly")
            .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
            .withField(new QFieldMetaData("id", QFieldType.INTEGER));
         qInstance.addTable(memoryOnly);

         assertThat(QInstanceVerifier.verifyRdbmsSchemaColumnParity(qInstance, "rdbms", connection)).isEmpty();

         /////////////////////////////////////////////////////////////////////////
         // Add a missing physical column and a missing physical table          //
         /////////////////////////////////////////////////////////////////////////
         orders.addField(new QFieldMetaData("missingColumn", QFieldType.STRING).withBackendName("does_not_exist"));
         qInstance.addTable(new QTableMetaData()
            .withName("ghostTable")
            .withBackendName("rdbms")
            .withField(new QFieldMetaData("id", QFieldType.INTEGER)));

         List<String> failures = QInstanceVerifier.verifyRdbmsSchemaColumnParity(qInstance, "rdbms", connection);
         assertThat(failures)
            .hasSize(2)
            .anyMatch(msg -> msg.contains("orders") && msg.contains("does_not_exist"))
            .anyMatch(msg -> msg.contains("ghostTable"));
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QInstance buildProtectedInstance()
   {
      QInstance qInstance = new QInstance();
      qInstance.setDefaultPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_INSERT_EDIT_DELETE_PERMISSIONS));
      qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData()
         .withName("anon")
         .withType(QAuthenticationType.FULLY_ANONYMOUS));
      qInstance.addBackend(new QBackendMetaData().withName(TestUtils.MEMORY_BACKEND_NAME));

      QTableMetaData orders = new QTableMetaData()
         .withName("orders")
         .withLabel("Orders")
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("name", QFieldType.STRING));
      qInstance.addTable(orders);

      QProcessMetaData process = new QProcessMetaData()
         .withName("secretProcess")
         .withLabel("Secret Process")
         .withStep(new QBackendStepMetaData().withName("step1").withCode(new QCodeReference(RunProcessTest.NoopBackendStep.class)));
      qInstance.addProcess(process);

      QReportMetaData report = new QReportMetaData()
         .withName("salesReport")
         .withLabel("Sales Report")
         .withDataSource(new QReportDataSource().withName("ds").withSourceTable("orders"))
         .withView(new QReportView().withName("main").withType(ReportType.TABLE).withDataSourceName("ds").withColumn(new QReportField().withName("name")));
      qInstance.addReport(report);

      QWidgetMetaData widget = new QWidgetMetaData()
         .withName("summaryWidget")
         .withLabel("Summary")
         .withCodeReference(new QCodeReference(DefaultWidgetRenderer.class));
      qInstance.addWidget(widget);

      QAppMetaData app = new QAppMetaData()
         .withName("assistantAdmin")
         .withLabel("Assistant Admin")
         .withChild(orders)
         .withChild(process)
         .withChild(report);
      qInstance.addApp(app);

      new QInstanceEnricher(qInstance).enrich();
      return (qInstance);
   }

}
