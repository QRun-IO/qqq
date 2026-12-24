/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.kingsrook.qqq.backend.core.scheduler.schedulable.identity;


import com.kingsrook.qqq.backend.core.actions.automation.AutomationStatus;
import com.kingsrook.qqq.backend.core.actions.automation.polling.PollingAutomationPerTableRunner;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueMetaData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit tests for SchedulableIdentityFactory — verifies the identity and
 ** description format produced for each schedulable entity type (process, queue,
 ** tableAutomations).  The ScheduledJob overload requires a live QContext and is
 ** covered by scheduler integration tests.
 *******************************************************************************/
class SchedulableIdentityFactoryTest
{

   /*******************************************************************************
    ** Process identity must use "process:{name}" key and a human-readable description.
    *******************************************************************************/
   @Test
   void testOf_process_identityAndDescriptionFormat()
   {
      QProcessMetaData    process = new QProcessMetaData().withName("importOrdersProcess");
      SchedulableIdentity id      = SchedulableIdentityFactory.of(process);

      assertThat(id.getIdentity()).isEqualTo("process:importOrdersProcess");
      assertThat(id.getDescription()).contains("importOrdersProcess");
   }



   /*******************************************************************************
    ** Two QProcessMetaData with the same name must produce equal identities so
    ** schedulers can detect duplicates.
    *******************************************************************************/
   @Test
   void testOf_process_sameNameProducesEqualIdentities()
   {
      QProcessMetaData    p1 = new QProcessMetaData().withName("syncJob");
      QProcessMetaData    p2 = new QProcessMetaData().withName("syncJob");
      SchedulableIdentity a  = SchedulableIdentityFactory.of(p1);
      SchedulableIdentity b  = SchedulableIdentityFactory.of(p2);

      assertThat(a).isEqualTo(b);
   }



   /*******************************************************************************
    ** Queue identity must use "queue:{name}" key.
    *******************************************************************************/
   @Test
   void testOf_queue_identityAndDescriptionFormat()
   {
      QQueueMetaData      queue = new QQueueMetaData().withName("orderQueue");
      SchedulableIdentity id    = SchedulableIdentityFactory.of(queue);

      assertThat(id.getIdentity()).isEqualTo("queue:orderQueue");
      assertThat(id.getDescription()).contains("orderQueue");
   }



   /*******************************************************************************
    ** TableActionsInterface identity must encode both table name and automation
    ** status so two automations on the same table (PENDING vs RUNNING) get
    ** distinct keys.
    *******************************************************************************/
   @Test
   void testOf_tableActions_encodesBothTableNameAndStatus()
   {
      PollingAutomationPerTableRunner.TableActions pending = new PollingAutomationPerTableRunner.TableActions("orderTable", null, AutomationStatus.PENDING_INSERT_AUTOMATIONS);
      PollingAutomationPerTableRunner.TableActions running = new PollingAutomationPerTableRunner.TableActions("orderTable", null, AutomationStatus.RUNNING_INSERT_AUTOMATIONS);

      SchedulableIdentity pendingId = SchedulableIdentityFactory.of(pending);
      SchedulableIdentity runningId = SchedulableIdentityFactory.of(running);

      assertThat(pendingId.getIdentity()).isEqualTo("tableAutomations:orderTable.PENDING_INSERT_AUTOMATIONS");
      assertThat(runningId.getIdentity()).isEqualTo("tableAutomations:orderTable.RUNNING_INSERT_AUTOMATIONS");
      assertThat(pendingId).isNotEqualTo(runningId);
   }



   /*******************************************************************************
    ** Different tables with the same status must also produce distinct identities.
    *******************************************************************************/
   @Test
   void testOf_tableActions_differentTables_distinctIdentities()
   {
      PollingAutomationPerTableRunner.TableActions orders = new PollingAutomationPerTableRunner.TableActions("orders", null, AutomationStatus.PENDING_INSERT_AUTOMATIONS);
      PollingAutomationPerTableRunner.TableActions items  = new PollingAutomationPerTableRunner.TableActions("lineItems", null, AutomationStatus.PENDING_INSERT_AUTOMATIONS);

      assertThat(SchedulableIdentityFactory.of(orders)).isNotEqualTo(SchedulableIdentityFactory.of(items));
   }

}
