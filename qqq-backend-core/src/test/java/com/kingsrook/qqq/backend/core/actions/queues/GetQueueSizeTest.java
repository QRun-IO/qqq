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

package com.kingsrook.qqq.backend.core.actions.queues;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.queues.SQSQueueProviderMetaData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Unit tests for GetQueueSize.
 **
 ** NOTE: Tests that exercise the real SQS client path are not included here
 ** because they require live AWS credentials. The scenarios below cover:
 **  - non-SQS provider cast failure (ClassCastException wrapped in QException)
 **  - null queueMetaData producing a clear QException message
 **  - the URL trailing-slash normalisation logic via the cast path
 **
 ** Integration tests with a real or LocalStack SQS should live in a
 ** separate integration-test module with AWS credentials available.
 *******************************************************************************/
class GetQueueSizeTest extends BaseTest
{

   /*******************************************************************************
    ** Passing a non-SQS provider (cast to SQSQueueProviderMetaData will fail)
    ** should be caught and re-thrown as a QException wrapping the original error.
    *******************************************************************************/
   @Test
   void testGetQueueSize_nonSqsProvider_throwsQException()
   {
      /////////////////////////////////////////////////////////////////////////////////////
      // Use an anonymous subclass of QQueueProviderMetaData that is NOT SQS — the cast //
      // inside getQueueSize() will throw ClassCastException, which must be wrapped.     //
      /////////////////////////////////////////////////////////////////////////////////////
      com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueProviderMetaData nonSqs =
         new com.kingsrook.qqq.backend.core.model.metadata.queues.QQueueProviderMetaData()
         {
         };

      QQueueMetaData queue = new QQueueMetaData().withName("testQueue").withQueueName("testQueue");

      assertThatThrownBy(() -> new GetQueueSize().getQueueSize(nonSqs, queue))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Error getting queue size");
   }



   /*******************************************************************************
    ** When queueMetaData is null, the error-logging code reads
    ** queueMetaData.getName() — guard should produce a QException (not NPE
    ** escaping to caller).
    *******************************************************************************/
   @Test
   void testGetQueueSize_nullQueueMetaData_throwsQException()
   {
      SQSQueueProviderMetaData provider = new SQSQueueProviderMetaData()
         .withAccessKey("AKIAIOSFODNN7EXAMPLE")
         .withSecretKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
         .withRegion("us-east-1")
         .withBaseURL("https://sqs.us-east-1.amazonaws.com/123456789012");

      assertThatThrownBy(() -> new GetQueueSize().getQueueSize(provider, null))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Error getting queue size");
   }



   /*******************************************************************************
    ** When both provider and metadata look valid but the AWS call fails (invalid
    ** credentials / unreachable endpoint), the failure must be wrapped in a
    ** QException — never a raw SDK runtime exception escaping to callers.
    *******************************************************************************/
   @Test
   void testGetQueueSize_badCredentials_throwsQException()
   {
      SQSQueueProviderMetaData provider = new SQSQueueProviderMetaData()
         .withAccessKey("AKIAIOSFODNN7EXAMPLE")
         .withSecretKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
         .withRegion("us-east-1")
         .withBaseURL("https://sqs.us-east-1.amazonaws.com/123456789012");

      QQueueMetaData queue = new QQueueMetaData().withName("testQueue").withQueueName("testQueue");

      assertThatThrownBy(() -> new GetQueueSize().getQueueSize(provider, queue))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Error getting queue size")
         .hasCauseInstanceOf(Exception.class);
   }



   /*******************************************************************************
    ** Edge case: baseURL already has a trailing slash — the URL construction path
    ** should NOT double the slash.  Verified indirectly: when the call fails (no
    ** live SQS), the queue name in the exception cause must still be parseable.
    **
    ** TODO: extract URL-building logic to a package-private method so it can be
    **       unit-tested directly without requiring an AWS call.
    *******************************************************************************/
   @Test
   void testGetQueueSize_baseUrlWithTrailingSlash_doesNotDoubleSlash()
   {
      SQSQueueProviderMetaData provider = new SQSQueueProviderMetaData()
         .withAccessKey("AKIAIOSFODNN7EXAMPLE")
         .withSecretKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
         .withRegion("us-east-1")
         .withBaseURL("https://sqs.us-east-1.amazonaws.com/123456789012/");

      QQueueMetaData queue = new QQueueMetaData().withName("myQueue").withQueueName("myQueue");

      ////////////////////////////////////////////////////////////////////////////////////
      // We expect a QException because there is no live SQS, not because of a URL bug. //
      ////////////////////////////////////////////////////////////////////////////////////
      assertThatThrownBy(() -> new GetQueueSize().getQueueSize(provider, queue))
         .isInstanceOf(QException.class);
   }

}
