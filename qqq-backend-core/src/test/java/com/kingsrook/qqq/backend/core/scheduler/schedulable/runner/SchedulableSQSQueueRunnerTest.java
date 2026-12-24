/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.scheduler.schedulable.runner;


import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueProviderMetaData;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.BasicSchedulableIdentity;
import com.kingsrook.qqq.backend.core.scheduler.schedulable.identity.SchedulableIdentity;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;


/*******************************************************************************
 ** Unit tests for SchedulableSQSQueueRunner.validateParams and getDescription.
 **
 ** Note: run() delegates to QuartzScheduler.getInstance() which requires a live
 ** Quartz environment; those paths belong in scheduler integration tests.
 ** validateParams() uses QContext and is fully controllable in unit tests.
 *******************************************************************************/
class SchedulableSQSQueueRunnerTest extends BaseTest
{
   /////////////////////////////////////////////////////////////////////////////////////
   // TestUtils.TEST_SQS_QUEUE has a built-in schedule, so we add a second            //
   // queue without one for the happy-path validateParams test.                        //
   /////////////////////////////////////////////////////////////////////////////////////
   private static final String UNSCHEDULED_QUEUE = "unscheduledQueue";

   private SchedulableIdentity identity;


   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setUp() throws QException
   {
      QInstance instance = TestUtils.defineInstance();

      instance.addQueue(new QQueueMetaData()
         .withName(UNSCHEDULED_QUEUE)
         .withProviderName(TestUtils.DEFAULT_QUEUE_PROVIDER));

      reInitInstanceInContext(instance);

      identity = new BasicSchedulableIdentity("testJob", "1");
   }



   /*******************************************************************************
    ** validateParams: missing queueName must throw with a clear message.
    *******************************************************************************/
   @Test
   void testValidateParams_missingQueueName_throwsQException()
   {
      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of()))
         .isInstanceOf(QException.class)
         .hasMessageContaining("queueName");
   }



   /*******************************************************************************
    ** validateParams: unknown queueName must throw naming the bad value.
    *******************************************************************************/
   @Test
   void testValidateParams_unknownQueueName_throwsQException()
   {
      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("queueName", "noSuchQueue")))
         .isInstanceOf(QException.class)
         .hasMessageContaining("noSuchQueue");
   }



   /*******************************************************************************
    ** validateParams: a queue backed by a non-SQS provider must be rejected.
    *******************************************************************************/
   @Test
   void testValidateParams_nonSQSProvider_throwsQException() throws QException
   {
      QInstance instance = QContext.getQInstance();

      instance.addQueueProvider(new QQueueProviderMetaData()
         .withName("otherProvider"));

      instance.addQueue(new QQueueMetaData()
         .withName("nonSqsQueue")
         .withProviderName("otherProvider"));

      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("queueName", "nonSqsQueue")))
         .isInstanceOf(QException.class)
         .hasMessageContaining("unsupported queue provider");
   }



   /*******************************************************************************
    ** validateParams: a queue that already has a built-in schedule must be rejected
    ** — it should not also be dynamically scheduled via the scheduler table.
    ** TestUtils.TEST_SQS_QUEUE is defined with a schedule, so it hits this branch.
    *******************************************************************************/
   @Test
   void testValidateParams_queueWithBuiltInSchedule_throwsQException()
   {
      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      assertThatThrownBy(() -> runner.validateParams(identity, Map.of("queueName", TestUtils.TEST_SQS_QUEUE)))
         .isInstanceOf(QException.class)
         .hasMessageContaining("schedule");
   }



   /*******************************************************************************
    ** validateParams: happy path — known SQS-backed queue without a built-in
    ** schedule must not throw.
    *******************************************************************************/
   @Test
   void testValidateParams_validSQSQueue_doesNotThrow()
   {
      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      assertDoesNotThrow(() -> runner.validateParams(identity, Map.of("queueName", UNSCHEDULED_QUEUE)));
   }



   /*******************************************************************************
    ** getDescription must surface the queueName from the params map.
    *******************************************************************************/
   @Test
   void testGetDescription_returnsQueueName()
   {
      SchedulableSQSQueueRunner runner = new SchedulableSQSQueueRunner();

      String description = runner.getDescription(Map.of("queueName", "myQueue"));

      assertThat(description).contains("myQueue");
   }

}
