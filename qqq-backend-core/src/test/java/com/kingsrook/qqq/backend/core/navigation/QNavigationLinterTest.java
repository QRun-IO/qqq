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
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QScheduleMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Association;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Unit tests for {@link QNavigationLinter}.
 *******************************************************************************/
class QNavigationLinterTest
{

   /*******************************************************************************
    ** A well-curated app passes every IA budget with 0 errors and 0 warnings.
    *******************************************************************************/
   @Test
   void testLint_cleanCuratedAppPasses()
   {
      QInstance qInstance = new QInstance();
      QTableMetaData orders = new QTableMetaData().withName("oms_order").withLabel("Orders");
      QTableMetaData shipments = new QTableMetaData().withName("oms_shipment").withLabel("Shipments");
      QTableMetaData events = new QTableMetaData().withName("oms_order_event").withLabel("Order Events");
      QTableMetaData rules = new QTableMetaData().withName("oms_routing_rule").withLabel("Routing Rules");
      qInstance.addTable(orders);
      qInstance.addTable(shipments);
      qInstance.addTable(events);
      qInstance.addTable(rules);

      QAppMetaData app = new QAppMetaData()
         .withName("omsOrders")
         .withLabel("OMS Orders")
         .withWidgets(List.of("ordersSummary"))
         .withChild(orders)
         .withChild(shipments)
         .withChild(events)
         .withChild(rules)
         .withSections(List.of(
            new QAppSection().withName("primary").withLabel("").withRole(QAppSectionRole.PRIMARY).withTables(List.of("oms_order", "oms_shipment")),
            new QAppSection().withName("history").withLabel("History").withRole(QAppSectionRole.HISTORY).withCollapsedByDefault(true).withTables(List.of("oms_order_event")),
            new QAppSection().withName("settings").withLabel("Settings").withRole(QAppSectionRole.SETTINGS).withCollapsedByDefault(true).withTables(List.of("oms_routing_rule"))
         ));
      qInstance.addApp(app);

      QNavigationLinter.Report report = QNavigationLinter.lint(qInstance);
      assertThat(report.isClean()).isTrue();
      report.assertNoErrors();
   }



   /*******************************************************************************
    ** Bloated flat apps, record/scheduled processes, child line tables, dangling
    ** section references, missing widgets, and long labels are all caught.
    *******************************************************************************/
   @Test
   void testLint_catchesAllViolations()
   {
      QInstance qInstance = new QInstance();

      QAppMetaData bloated = new QAppMetaData()
         .withName("bloatedApp")
         .withLabel("Omnichannel Order Management and Fulfillment Workspace");
      for(int i = 0; i < 9; i++)
      {
         QTableMetaData t = new QTableMetaData().withName("entity_" + i).withLabel("Entity " + i);
         qInstance.addTable(t);
         bloated.withChild(t);
      }

      QTableMetaData line = new QTableMetaData().withName("entity_0_line").withLabel("Entity 0 Line");
      qInstance.getTable("entity_0").withAssociation(
         new Association().withName("lines").withAssociatedTableName("entity_0_line").withJoinName("entity0Lines"));
      qInstance.addTable(line);
      qInstance.addJoin(new QJoinMetaData().withName("entity0Lines").withLeftTable("entity_0").withRightTable("entity_0_line").withType(JoinType.ONE_TO_MANY));
      bloated.withChild(line);

      QProcessMetaData recordProc = new QProcessMetaData().withName("approveEntity").withLabel("Approve Entity").withTableName("entity_0");
      QProcessMetaData cronProc = new QProcessMetaData().withName("sweepEntities").withLabel("Sweep Entities").withSchedule(new QScheduleMetaData());
      qInstance.addProcess(recordProc);
      qInstance.addProcess(cronProc);
      bloated.withChild(recordProc).withChild(cronProc);

      bloated.withSections(List.of(
         new QAppSection().withName("primary").withLabel("").withRole(QAppSectionRole.PRIMARY)
            .withTables(List.of("entity_0", "does_not_exist"))
      ));
      qInstance.addApp(bloated);

      QNavigationLinter.Report report = QNavigationLinter.lint(qInstance);

      assertThat(report.hasErrors()).isTrue();
      assertThat(report.getErrors()).extracting(QNavigationLinter.Finding::ruleId)
         .contains(QNavigationLinter.RULE_MAX_PRIMARY_ITEMS, QNavigationLinter.RULE_NON_SIDEBAR_PROCESS,
            QNavigationLinter.RULE_CHILD_LINE_IN_PRIMARY, QNavigationLinter.RULE_DANGLING_SECTION_REF);
      assertThat(report.getWarnings()).extracting(QNavigationLinter.Finding::ruleId)
         .contains(QNavigationLinter.RULE_NAV_LABEL_TOO_LONG, QNavigationLinter.RULE_MISSING_APP_WIDGETS);

      assertThatThrownBy(report::assertNoErrors)
         .isInstanceOf(AssertionError.class)
         .hasMessageContaining(QNavigationLinter.RULE_MAX_PRIMARY_ITEMS);
   }



   /*******************************************************************************
    ** Hub apps exceeding MAX_HUB_CHILDREN without GROUP sections fail NAV002;
    ** adding GROUP sections clears NAV002.
    *******************************************************************************/
   @Test
   void testLint_hubChildBudgetAndGroupSections()
   {
      QInstance qInstance = new QInstance();
      QAppMetaData hub = new QAppMetaData().withName("opsHub").withLabel("Operations").withWidgets(List.of("opsWidget"));
      for(int i = 0; i < 10; i++)
      {
         QAppMetaData child = new QAppMetaData().withName("tool_" + i).withLabel("Tool " + i);
         qInstance.addApp(child);
         hub.withChild(child);
      }
      qInstance.addApp(hub);

      QNavigationLinter.Report before = QNavigationLinter.lint(qInstance);
      assertThat(before.getErrors()).extracting(QNavigationLinter.Finding::ruleId)
         .contains(QNavigationLinter.RULE_MAX_HUB_CHILDREN);

      hub.withSections(List.of(
         new QAppSection().withName("grp1").withLabel("Monitoring").withRole(QAppSectionRole.GROUP)
            .withApps(List.of("tool_0", "tool_1", "tool_2", "tool_3", "tool_4")),
         new QAppSection().withName("grp2").withLabel("Infrastructure").withRole(QAppSectionRole.GROUP)
            .withApps(List.of("tool_5", "tool_6", "tool_7", "tool_8", "tool_9"))
      ));

      QNavigationLinter.Report after = QNavigationLinter.lint(qInstance);
      assertThat(after.getErrors()).isEmpty();
   }
}
