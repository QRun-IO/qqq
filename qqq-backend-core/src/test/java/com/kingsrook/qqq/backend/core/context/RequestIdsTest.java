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

package com.kingsrook.qqq.backend.core.context;


import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.audits.AuditAction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.processes.utils.GeneralProcessUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for RequestIds (#1232)
 *******************************************************************************/
class RequestIdsTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      RequestIds.clear();
   }



   /*******************************************************************************
    ** valid incoming ids are reused; anything else is replaced by a generated id
    *******************************************************************************/
   @Test
   void testValidationAndGeneration()
   {
      assertTrue(RequestIds.isValid("abc-123_4.5:6"));
      assertFalse(RequestIds.isValid(null));
      assertFalse(RequestIds.isValid("short"));
      assertFalse(RequestIds.isValid("has space in it"));
      assertFalse(RequestIds.isValid("x".repeat(129)));
      assertFalse(RequestIds.isValid("evil\nlog-injection"));

      assertEquals("client-request-0001", RequestIds.reuseOrGenerate("client-request-0001"));
      String generated = RequestIds.reuseOrGenerate("bad id");
      assertTrue(RequestIds.isValid(generated));
      assertNotEquals(generated, RequestIds.reuseOrGenerate(null));
   }



   /*******************************************************************************
    ** the thread's id is in the log context; the session carries it onward
    *******************************************************************************/
   @Test
   void testThreadAndSessionValues()
   {
      assertNull(RequestIds.current());

      RequestIds.begin("request-id-0001");
      assertEquals("request-id-0001", ThreadContext.get(RequestIds.LOG_CONTEXT_KEY));
      assertEquals("request-id-0001", RequestIds.current());

      QSession session = new QSession();
      RequestIds.applyToSession(session);
      assertEquals("request-id-0001", session.getRequestId());

      RequestIds.clear();
      assertNull(ThreadContext.get(RequestIds.LOG_CONTEXT_KEY));

      ////////////////////////////////////////////////////////////////////////
      // e.g., in an async job:  no thread value, but the session carries it //
      ////////////////////////////////////////////////////////////////////////
      QContext.init(QContext.getQInstance(), session);
      assertEquals("request-id-0001", RequestIds.current());
   }



   /*******************************************************************************
    ** with the audit table's requestId field enabled, audits store the id
    *******************************************************************************/
   @Test
   void testAuditRecordsTheRequestId() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new AuditsMetaDataProvider().withRequestIdField(true).withDefineRecordScreens(true).defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);
      assertThat(qInstance.getTable("audit").getFields()).containsKey(AuditsMetaDataProvider.FIELD_REQUEST_ID);

      QContext.init(qInstance, new QSession().withUser(new QUser().withFullName("Jane Admin")));
      RequestIds.begin("request-id-1701");
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, 1701, Map.of(), "Changed in a request");
      RequestIds.clear();
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, 1702, Map.of(), "Changed outside any request");

      QRecord inRequest  = GeneralProcessUtils.getRecordByFieldOrElseThrow("audit", "recordId", 1701);
      QRecord outRequest = GeneralProcessUtils.getRecordByFieldOrElseThrow("audit", "recordId", 1702);
      assertEquals("request-id-1701", inRequest.getValueString(AuditsMetaDataProvider.FIELD_REQUEST_ID));
      assertNull(outRequest.getValueString(AuditsMetaDataProvider.FIELD_REQUEST_ID));

      ///////////////////////////////////////////
      // the field is opt-in (off by default) //
      ///////////////////////////////////////////
      QInstance plain = TestUtils.defineInstance();
      new AuditsMetaDataProvider().defineAll(plain, TestUtils.MEMORY_BACKEND_NAME, null);
      assertThat(plain.getTable("audit").getFields()).doesNotContainKey(AuditsMetaDataProvider.FIELD_REQUEST_ID);
   }

}
