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

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.actions.audits.AuditAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleCustomizerInterface;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.processes.implementations.audits.GetAuditsForRecordProcess;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** A record's audit history through the UI API (/qqq/v1), as a client reads it:
 ** POST /processes/GetAuditsForRecord/init - in an instance that enforces
 ** permissions in core actions (so field access is applied to what a process
 ** hands back):
 ** - a client that asks for a page of audits gets it;
 ** - a client that asks for no page gets the rows it always got;
 ** - a person who may not read the record gets none of its history;
 ** - what the server reads for a response does not grow with the response.
 *******************************************************************************/
class RecordAuditHistorySpecV1Test extends SpecTestBase
{
   private static final String READER   = "reader";
   private static final String STRANGER = "stranger";

   private static final int PERSON_WITH_A_LONG_HISTORY  = 1;
   private static final int PERSON_WITH_A_SHORT_HISTORY = 2;



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new ProcessInitSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The standard test instance, with: the audit tables; permissions enforced
    ** in core actions; and the person table readable only with person.read
    ** (granted, by a session customizer, to the session with id "reader").
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new AuditsMetaDataProvider().defineAll(qInstance, TestUtils.BACKEND_NAME_MEMORY, null);
      qInstance.getTable(TestUtils.TABLE_NAME_PERSON).setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_WRITE_PERMISSIONS));
      qInstance.setEnforcePermissionsInCoreActions(true);
      qInstance.getAuthentication().withCustomizer(new QCodeReference(Permissions.class));
      return (qInstance);
   }



   /***************************************************************************
    ** Twelve audits of person 1 and two of person 2, each of two field changes.
    ***************************************************************************/
   @Override
   protected void primeTestData(QInstance qInstance) throws Exception
   {
      super.primeTestData(qInstance);
      QContext.withTemporaryContext(new CapturedContext(qInstance, new QSession().withUser(new QUser().withIdReference("editor").withFullName("Editor"))), () ->
      {
         for(int i = 1; i <= 12; i++)
         {
            AuditAction.execute(TestUtils.TABLE_NAME_PERSON, PERSON_WITH_A_LONG_HISTORY, Map.of(), "Edit " + i + " of person 1", changes(i));
         }
         for(int i = 1; i <= 2; i++)
         {
            AuditAction.execute(TestUtils.TABLE_NAME_PERSON, PERSON_WITH_A_SHORT_HISTORY, Map.of(), "Edit " + i + " of person 2", changes(i));
         }
      });
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<QRecord> changes(int i)
   {
      return (List.of(
         new QRecord().withValue("fieldName", "firstName").withValue("oldValue", "First " + (i - 1)).withValue("newValue", "First " + i),
         new QRecord().withValue("fieldName", "lastName").withValue("oldValue", "Last " + (i - 1)).withValue("newValue", "Last " + i)));
   }



   /*******************************************************************************
    ** Grant permissions by the session id cookie.
    *******************************************************************************/
   public static class Permissions implements QAuthenticationModuleCustomizerInterface
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void customizeSession(QInstance instance, QSession session, Map<String, Object> context)
      {
         if(READER.equals(session.getUuid()))
         {
            session.withPermission(TestUtils.TABLE_NAME_PERSON + ".read");
         }
      }
   }



   /*******************************************************************************
    ** A client that asks for pages: newest first, every change of each audit,
    ** the count of the record's audits, and whether more follow.
    *******************************************************************************/
   @Test
   void testPagesOfAudits()
   {
      JSONObject firstPage = valuesOf(init(READER, Map.of("recordId", "1", "pageSize", 5)));
      assertEquals(List.of("Edit 12 of person 1", "Edit 11 of person 1", "Edit 10 of person 1", "Edit 9 of person 1", "Edit 8 of person 1"), auditMessagesOf(firstPage));
      assertEquals(10, firstPage.getJSONArray("audits").length());
      assertEquals(12, firstPage.getInt("auditCount"));
      assertTrue(firstPage.getBoolean("hasMore"));

      JSONObject firstRow = firstPage.getJSONArray("audits").getJSONObject(0);
      assertEquals("firstName", firstRow.getJSONObject("values").getString("auditDetail.fieldName"));
      assertEquals("First 12", firstRow.getJSONObject("values").getString("auditDetail.newValue"));
      assertEquals("Editor", firstRow.getJSONObject("displayValues").getString("auditUserId"));

      JSONObject secondPage = valuesOf(init(READER, Map.of("recordId", "1", "pageSize", 5, "skip", 5)));
      assertEquals(List.of("Edit 7 of person 1", "Edit 6 of person 1", "Edit 5 of person 1", "Edit 4 of person 1", "Edit 3 of person 1"), auditMessagesOf(secondPage));
      assertEquals(12, secondPage.getInt("auditCount"));
      assertTrue(secondPage.getBoolean("hasMore"));

      JSONObject lastPage = valuesOf(init(READER, Map.of("recordId", "1", "pageSize", 5, "skip", 10)));
      assertEquals(List.of("Edit 2 of person 1", "Edit 1 of person 1"), auditMessagesOf(lastPage));
      assertEquals(12, lastPage.getInt("auditCount"));
      assertFalse(lastPage.getBoolean("hasMore"));

      JSONObject oldestFirst = valuesOf(init(READER, Map.of("recordId", "1", "pageSize", 2, "isSortAscending", true)));
      assertEquals(List.of("Edit 1 of person 1", "Edit 2 of person 1"), auditMessagesOf(oldestFirst));
   }



   /*******************************************************************************
    ** A client that asks for no page (one built before there were pages): its
    ** "limit" is of rows, a row being one field change; "distinctCount" - the
    ** rows the history has - is there only when that limit was reached.
    *******************************************************************************/
   @Test
   void testClientThatAsksForNoPage()
   {
      JSONObject limited = valuesOf(init(READER, Map.of("recordId", "1", "limit", 5)));
      assertEquals(5, limited.getJSONArray("audits").length());
      assertEquals(List.of("Edit 12 of person 1", "Edit 11 of person 1", "Edit 10 of person 1"), auditMessagesOf(limited));
      assertEquals(24, limited.getInt("distinctCount"));
      assertTrue(limited.getBoolean("hasMore"));
      assertFalse(limited.has("auditCount"));

      JSONObject whole = valuesOf(init(READER, Map.of("recordId", "1")));
      assertEquals(24, whole.getJSONArray("audits").length());
      assertEquals(12, auditMessagesOf(whole).size());
      assertFalse(whole.has("distinctCount"));
      assertFalse(whole.getBoolean("hasMore"));
   }



   /*******************************************************************************
    ** A person who may not read the record gets no history of it - whatever
    ** they ask for - where a person who may read it gets it.
    *******************************************************************************/
   @Test
   void testNoHistoryForAPersonWhoMayNotReadTheRecord()
   {
      List<Map<String, Object>> requests = List.of(
         Map.of("recordId", "1"),
         Map.of("recordId", "1", "limit", 5),
         Map.of("recordId", "1", "pageSize", 5),
         Map.of("recordId", "1", "pageSize", 5, "skip", 5),
         Map.of("recordId", "2", "pageSize", 1000));

      for(Map<String, Object> request : requests)
      {
         HttpResponse<String> denied = init(STRANGER, request);
         assertThat(denied.getBody()).as(String.valueOf(request)).doesNotContain("of person").doesNotContain("First ").doesNotContain("Last ").doesNotContain("auditCount");
         JSONObject body = JsonUtils.toJSONObject(denied.getBody());
         assertEquals("ERROR", body.optString("type"), denied.getBody());
         assertFalse(body.has("values") && body.getJSONObject("values").has("audits"), denied.getBody());

         HttpResponse<String> allowed = init(READER, request);
         assertThat(allowed.getBody()).as(String.valueOf(request)).contains("of person");
      }
   }



   /*******************************************************************************
    ** What the server reads to answer does not grow with the answer: a response
    ** of 24 rows of 12 audits takes the queries that one of 4 rows of 2 audits
    ** takes - for a client that asks for a page, and for one that does not.
    ** (Field access used to look up the audit of each row, one at a time: once
    ** in the process, and again as the response was written.)
    *******************************************************************************/
   @Test
   void testQueriesDoNotGrowWithTheResponse()
   {
      ///////////////////////////////////////////////////////////////////////////
      // a full page of each history (a page that is not full needs no count), //
      // then each history as a client that asks for no page gets it           //
      ///////////////////////////////////////////////////////////////////////////
      List<Map<String, Object>> shortHistoryRequests = List.of(Map.of("recordId", "2", "pageSize", 2), Map.of("recordId", "2"));
      List<Map<String, Object>> longHistoryRequests  = List.of(Map.of("recordId", "1", "pageSize", 12), Map.of("recordId", "1"));

      for(int i = 0; i < shortHistoryRequests.size(); i++)
      {
         Map<String, Object> shortHistoryRequest = shortHistoryRequests.get(i);
         Map<String, Object> longHistoryRequest  = longHistoryRequests.get(i);

         int queriesForAShortHistory = countQueries(() -> assertEquals(4, valuesOf(init(READER, shortHistoryRequest)).getJSONArray("audits").length()));
         int queriesForALongHistory  = countQueries(() -> assertEquals(24, valuesOf(init(READER, longHistoryRequest)).getJSONArray("audits").length()));

         assertEquals(queriesForAShortHistory, queriesForALongHistory, String.valueOf(longHistoryRequest));
         assertThat(queriesForALongHistory).as(String.valueOf(longHistoryRequest)).isLessThanOrEqualTo(16);
      }
   }



   /*******************************************************************************
    ** Start the record history process as a client does.
    *******************************************************************************/
   private HttpResponse<String> init(String sessionId, Map<String, Object> values)
   {
      Map<String, Object> allValues = new LinkedHashMap<>(values);
      allValues.put("tableName", TestUtils.TABLE_NAME_PERSON);
      return (Unirest.post(getBaseUrlAndPath() + "/processes/" + GetAuditsForRecordProcess.NAME + "/init")
         .cookie("sessionId", sessionId)
         .multiPartContent()
         .field("values", JsonUtils.toJson(allValues))
         .field("stepTimeoutMillis", "25000")
         .asString());
   }



   /*******************************************************************************
    ** The values of a completed run.
    *******************************************************************************/
   private static JSONObject valuesOf(HttpResponse<String> response)
   {
      assertEquals(200, response.getStatus(), response.getBody());
      JSONObject body = JsonUtils.toJSONObject(response.getBody());
      assertEquals("COMPLETE", body.optString("type"), response.getBody());
      return (body.getJSONObject("values"));
   }



   /*******************************************************************************
    ** The messages of the audits in a response, in its order (an audit has a row
    ** for each of its field changes).
    *******************************************************************************/
   private static List<String> auditMessagesOf(JSONObject values)
   {
      List<String> messages = new ArrayList<>();
      JSONArray    audits   = values.getJSONArray("audits");
      for(int i = 0; i < audits.length(); i++)
      {
         String message = audits.getJSONObject(i).getJSONObject("values").getString("message");
         if(messages.isEmpty() || !messages.get(messages.size() - 1).equals(message))
         {
            messages.add(message);
         }
      }
      return (messages);
   }



   /*******************************************************************************
    ** How many queries the memory backend (where the audit tables are) ran for
    ** some requests.
    *******************************************************************************/
   private static int countQueries(Runnable requests)
   {
      MemoryRecordStore.setCollectStatistics(true);
      MemoryRecordStore.resetStatistics();
      try
      {
         requests.run();
         return (MemoryRecordStore.getStatistics().getOrDefault(MemoryRecordStore.STAT_QUERIES_RAN, 0));
      }
      finally
      {
         MemoryRecordStore.setCollectStatistics(false);
         MemoryRecordStore.resetStatistics();
      }
   }

}
