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


import java.util.List;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSection;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppSectionRole;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessNavVisibility;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitCategory;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QScheduleMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableNavRole;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for {@link QSmartNavigation}.
 *******************************************************************************/
class QSmartNavigationTest
{

   /*******************************************************************************
    ** Table classification infers PRIMARY, CHILD_LINE, HISTORY, SETTINGS, HIDDEN
    ** and always honors explicit navRole overrides.
    *******************************************************************************/
   @Test
   void testInferTableNavRole_infersAllRolesAndHonorsExplicitOverride()
   {
      QInstance qInstance = new QInstance();

      QTableMetaData order = new QTableMetaData().withName("oms_order").withLabel("Orders")
         .withAssociation(new Association().withName("lines").withAssociatedTableName("oms_order_line").withJoinName("orderLines"));
      QTableMetaData orderLine = new QTableMetaData().withName("oms_order_line").withLabel("Order Lines");
      QTableMetaData orderEvent = new QTableMetaData().withName("oms_order_event").withLabel("Order Events");
      QTableMetaData routingRule = new QTableMetaData().withName("oms_routing_rule").withLabel("Routing Rules");
      QTableMetaData readOnlyLog = new QTableMetaData().withName("sync_telemetry").withLabel("Sync Telemetry")
         .withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE);
      QTableMetaData hiddenTable = new QTableMetaData().withName("internal_cache").withLabel("Internal").withIsHidden(true);
      QTableMetaData explicitPrimary = new QTableMetaData().withName("price_rule").withLabel("Promotions").withNavRole(QTableNavRole.PRIMARY);

      qInstance.addTable(order);
      qInstance.addTable(orderLine);
      qInstance.addTable(orderEvent);
      qInstance.addTable(routingRule);
      qInstance.addTable(readOnlyLog);
      qInstance.addTable(hiddenTable);
      qInstance.addTable(explicitPrimary);
      qInstance.addJoin(new QJoinMetaData().withName("orderLines").withLeftTable("oms_order").withRightTable("oms_order_line").withType(JoinType.ONE_TO_MANY));

      assertThat(QSmartNavigation.inferTableNavRole(qInstance, order)).isEqualTo(QTableNavRole.PRIMARY);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, orderLine)).isEqualTo(QTableNavRole.CHILD_LINE);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, orderEvent)).isEqualTo(QTableNavRole.HISTORY);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, readOnlyLog)).isEqualTo(QTableNavRole.HISTORY);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, routingRule)).isEqualTo(QTableNavRole.SETTINGS);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, hiddenTable)).isEqualTo(QTableNavRole.HIDDEN);
      assertThat(QSmartNavigation.inferTableNavRole(qInstance, explicitPrimary)).isEqualTo(QTableNavRole.PRIMARY);
   }



   /*******************************************************************************
    ** Process visibility inference keeps record actions and scheduled sweeps out
    ** of the sidebar while allowing standalone wizards and explicit overrides.
    *******************************************************************************/
   @Test
   void testInferProcessNavVisibility()
   {
      QProcessMetaData recordAction = new QProcessMetaData().withName("holdOrder").withLabel("Hold Order").withTableName("oms_order");
      QProcessMetaData scheduledSweep = new QProcessMetaData().withName("sweepSla").withLabel("Sweep SLA").withSchedule(new QScheduleMetaData());
      QProcessMetaData bulkAction = new QProcessMetaData().withName("bulkExport").withLabel("Bulk Export").withMinInputRecords(1);
      QProcessMetaData standaloneWizard = new QProcessMetaData().withName("importCatalog").withLabel("Import Catalog");
      QProcessMetaData forcedSidebar = new QProcessMetaData().withName("quickHold").withLabel("Quick Hold")
         .withTableName("oms_order").withNavVisibility(QProcessNavVisibility.SIDEBAR);

      assertThat(QSmartNavigation.inferProcessNavVisibility(recordAction)).isEqualTo(QProcessNavVisibility.ACTION_ONLY);
      assertThat(QSmartNavigation.inferProcessNavVisibility(scheduledSweep)).isEqualTo(QProcessNavVisibility.SCHEDULED_ONLY);
      assertThat(QSmartNavigation.inferProcessNavVisibility(bulkAction)).isEqualTo(QProcessNavVisibility.ACTION_ONLY);
      assertThat(QSmartNavigation.inferProcessNavVisibility(standaloneWizard)).isEqualTo(QProcessNavVisibility.SIDEBAR);
      assertThat(QSmartNavigation.inferProcessNavVisibility(forcedSidebar)).isEqualTo(QProcessNavVisibility.SIDEBAR);
   }



   /*******************************************************************************
    ** Curating a bloated flat app strips CHILD_LINE tables and non-sidebar
    ** processes and organizes remaining tables into PRIMARY / collapsed HISTORY /
    ** collapsed SETTINGS sections.
    *******************************************************************************/
   @Test
   void testCurateApp_buildsCleanSectionsAndStripsClutter()
   {
      QInstance qInstance = new QInstance();

      QTableMetaData order = new QTableMetaData().withName("order").withLabel("Orders")
         .withAssociation(new Association().withName("lines").withAssociatedTableName("order_line").withJoinName("orderLines"));
      QTableMetaData orderLine = new QTableMetaData().withName("order_line").withLabel("Order Lines");
      QTableMetaData orderEvent = new QTableMetaData().withName("order_event").withLabel("Order Events");
      QTableMetaData routingRule = new QTableMetaData().withName("routing_rule").withLabel("Routing Rules");
      QProcessMetaData holdOrder = new QProcessMetaData().withName("holdOrder").withLabel("Hold Order").withTableName("order");
      QProcessMetaData sweepCron = new QProcessMetaData().withName("sweepCron").withLabel("Sweep Cron").withSchedule(new QScheduleMetaData());
      QProcessMetaData wizard = new QProcessMetaData().withName("importWizard").withLabel("Import Wizard");

      qInstance.addTable(order);
      qInstance.addTable(orderLine);
      qInstance.addTable(orderEvent);
      qInstance.addTable(routingRule);
      qInstance.addJoin(new QJoinMetaData().withName("orderLines").withLeftTable("order").withRightTable("order_line").withType(JoinType.ONE_TO_MANY));
      qInstance.addProcess(holdOrder);
      qInstance.addProcess(sweepCron);
      qInstance.addProcess(wizard);

      QAppMetaData app = new QAppMetaData().withName("omsOrders").withLabel("Orders")
         .withChild(order)
         .withChild(orderLine)
         .withChild(orderEvent)
         .withChild(routingRule)
         .withChild(holdOrder)
         .withChild(sweepCron)
         .withChild(wizard);
      qInstance.addApp(app);

      QSmartNavigation.organize(qInstance);

      assertThat(app.getChildren()).extracting("name")
         .containsExactlyInAnyOrder("order", "order_event", "routing_rule", "importWizard");
      assertThat(app.getSections()).hasSize(3);

      QAppSection primary = app.getSections().get(0);
      QAppSection history = app.getSections().get(1);
      QAppSection settings = app.getSections().get(2);

      assertThat(primary.getEffectiveRole()).isEqualTo(QAppSectionRole.PRIMARY);
      assertThat(primary.getTables()).containsExactly("order");
      assertThat(primary.getProcesses()).containsExactly("importWizard");

      assertThat(history.getEffectiveRole()).isEqualTo(QAppSectionRole.HISTORY);
      assertThat(history.getEffectiveCollapsedByDefault()).isTrue();
      assertThat(history.getTables()).containsExactly("order_event");

      assertThat(settings.getEffectiveRole()).isEqualTo(QAppSectionRole.SETTINGS);
      assertThat(settings.getEffectiveCollapsedByDefault()).isTrue();
      assertThat(settings.getTables()).containsExactly("routing_rule");
   }



   /*******************************************************************************
    ** Full auto grouping clusters QBit apps by QBitCategory and pins systemHealth
    ** first under System & Operations.
    *******************************************************************************/
   @Test
   void testFullAuto_groupsByQBitCategoryAndPinsSystemHealthFirst()
   {
      QInstance qInstance = new QInstance();

      QBitMetaData omsQBit = new QBitMetaData().withGroupId("com.example").withArtifactId("qbit-oms").withVersion("1.0.0").withCategory(QBitCategory.COMMERCE);
      QBitMetaData billingQBit = new QBitMetaData().withGroupId("com.example").withArtifactId("qbit-billing").withVersion("1.0.0").withCategory(QBitCategory.COMMERCE);
      QBitMetaData auditsQBit = new QBitMetaData().withGroupId("com.example").withArtifactId("qbit-audits").withVersion("1.0.0").withCategory(QBitCategory.MONITORING);
      qInstance.addQBit(omsQBit);
      qInstance.addQBit(billingQBit);
      qInstance.addQBit(auditsQBit);

      QTableMetaData omsOrder = new QTableMetaData().withName("oms_order").withLabel("Orders").withSourceQBitName(omsQBit.getName());
      QTableMetaData invoice = new QTableMetaData().withName("invoice").withLabel("Invoices").withSourceQBitName(billingQBit.getName());
      QTableMetaData auditRow = new QTableMetaData().withName("audit_row").withLabel("Audits").withSourceQBitName(auditsQBit.getName());
      QTableMetaData healthCheck = new QTableMetaData().withName("health_check").withLabel("Health Checks");
      qInstance.addTable(omsOrder);
      qInstance.addTable(invoice);
      qInstance.addTable(auditRow);
      qInstance.addTable(healthCheck);

      QAppMetaData omsApp = new QAppMetaData().withName("omsOrders").withLabel("OMS Orders").withChild(omsOrder);
      QAppMetaData billingApp = new QAppMetaData().withName("billing").withLabel("Billing").withChild(invoice);
      QAppMetaData auditsApp = new QAppMetaData().withName("audits").withLabel("Audits").withChild(auditRow);
      QAppMetaData healthApp = new QAppMetaData().withName(QSmartNavigation.SYSTEM_HEALTH_APP_NAME).withLabel("System Health").withChild(healthCheck);

      qInstance.addApp(auditsApp);
      qInstance.addApp(omsApp);
      qInstance.addApp(billingApp);
      qInstance.addApp(healthApp);

      QSmartNavigation.organize(qInstance, QSmartNavigation.Options.fullAuto());

      QAppMetaData commerceHub = qInstance.getApp(QSmartNavigation.COMMERCE_HUB_APP_NAME);
      assertThat(commerceHub).isNotNull();
      assertThat(commerceHub.getChildren()).extracting("name").containsExactlyInAnyOrder("omsOrders", "billing");

      QAppMetaData opsHub = qInstance.getApp(QSmartNavigation.OPERATIONS_HUB_APP_NAME);
      assertThat(opsHub).isNotNull();
      assertThat(opsHub.getChildren().get(0).getName()).isEqualTo(QSmartNavigation.SYSTEM_HEALTH_APP_NAME);
      assertThat(opsHub.getChildren()).extracting("name").contains("audits");
   }



   /*******************************************************************************
    ** Verify navLabel falls back to label and overrides AppTreeNode display label.
    *******************************************************************************/
   @Test
   void testNavLabelFallbackAndOverride()
   {
      QAppMetaData appWithNav = new QAppMetaData().withName("oms").withLabel("Omnichannel Order Management").withNavLabel("OMS Orders");
      QAppMetaData appWithoutNav = new QAppMetaData().withName("billing").withLabel("Billing");

      assertThat(appWithNav.getEffectiveNavLabel()).isEqualTo("OMS Orders");
      assertThat(appWithNav.getLabel()).isEqualTo("Omnichannel Order Management");
      assertThat(appWithoutNav.getEffectiveNavLabel()).isEqualTo("Billing");

      com.kingsrook.qqq.backend.core.model.metadata.frontend.AppTreeNode node =
         new com.kingsrook.qqq.backend.core.model.metadata.frontend.AppTreeNode(appWithNav);
      assertThat(node.getLabel()).isEqualTo("OMS Orders");
   }
}
