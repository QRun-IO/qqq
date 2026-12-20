/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.audits;


import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.audits.AuditAction;
import com.kingsrook.qqq.backend.core.actions.metadata.personalization.ExamplePersonalizer;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionEnforcement;
import com.kingsrook.qqq.backend.core.actions.permissions.SystemTablePermissions;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditInput;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditSingleInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunProcessOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterOrderBy;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.backend.core.serviceidentity.LocalServiceIdentityProvider;
import com.kingsrook.qqq.backend.core.serviceidentity.QServicePrincipalMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.ExceptionUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import com.kingsrook.qqq.backend.core.utils.lambdas.UnsafeVoidVoidMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit test for GetAuditsForRecordProcess 
 *******************************************************************************/
class GetAuditsForRecordProcessTest extends BaseTest
{
   private Integer recordId = 1701;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new AuditsMetaDataProvider().defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);

      String userName = "John Doe";
      QContext.init(qInstance, new QSession().withUser(new QUser().withFullName(userName)));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testSimple() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit", List.of(
         new QRecord().withValue("message", "My Detail")
      ));

      RunProcessInput input = new RunProcessInput();
      input.setProcessName(GetAuditsForRecordProcess.NAME);
      input.addValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue("recordId", recordId);
      RunProcessOutput runProcessOutput = new RunProcessAction().execute(input);
      List<QRecord>    audits           = (List<QRecord>) runProcessOutput.getValue("audits");

      assertEquals(1, audits.size());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testMany() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit A", List.of(
         new QRecord().withValue("message", "Detail 1"),
         new QRecord().withValue("message", "Detail 2")
      ));

      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit B", List.of(
         new QRecord().withValue("message", "Detail 3"),
         new QRecord().withValue("message", "Detail 4")
      ));

      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit C", List.of(
         new QRecord().withValue("message", "Detail 5")
      ));

      //////////////////////////////////////////////////////////////////////
      // run with limit smaller than the number of details we've inserted //
      //////////////////////////////////////////////////////////////////////
      RunProcessInput input = new RunProcessInput();
      input.setProcessName(GetAuditsForRecordProcess.NAME);
      input.addValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue("recordId", recordId);
      input.addValue("limit", 4);
      input.addValue("isSortAscending", true);
      RunProcessOutput runProcessOutput = new RunProcessAction().execute(input);

      List<QRecord> audits = (List<QRecord>) runProcessOutput.getValue("audits");
      assertEquals(4, audits.size());
      assertThat(audits).anyMatch(qRecord -> qRecord.getValue("auditDetail.message").equals("Detail 1"));
      assertThat(audits).allMatch(qRecord -> qRecord.getDisplayValue("auditUserId").equals("John Doe"));
      assertThat(audits).noneMatch(qRecord -> qRecord.getValue("auditDetail.message").equals("Detail 5"));
      assertEquals(5, runProcessOutput.getValueInteger("distinctCount"));

      //////////////////////////////////
      // run again with reversed sort //
      //////////////////////////////////
      input.addValue("isSortAscending", false);
      runProcessOutput = new RunProcessAction().execute(input);
      audits = (List<QRecord>) runProcessOutput.getValue("audits");
      assertEquals(4, audits.size());
      assertThat(audits).anyMatch(qRecord -> qRecord.getValue("auditDetail.message").equals("Detail 5"));

      //////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // a somewhat sloppy mid-audit pagination break issue puts Detail 1 in this result... but we'll lve with it //
      //////////////////////////////////////////////////////////////////////////////////////////////////////////////
      assertThat(audits).noneMatch(qRecord -> qRecord.getValue("auditDetail.message").equals("Detail 2"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testStrippedFieldDetails() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit A", List.of(
         new QRecord().withValue("message", "Detail 1"),
         new QRecord().withValue("message", "Detail 2").withValue("fieldName", "firstName").withValue("newValue", "John"),
         new QRecord().withValue("message", "Detail 3").withValue("fieldName", "noSuchField").withValue("newValue", "Xyz"),
         new QRecord().withValue("message", "Detail 4").withValue("fieldName", "lastName").withValue("newValue", "Doe")
      ));

      RunProcessInput input = new RunProcessInput();
      input.setProcessName(GetAuditsForRecordProcess.NAME);
      input.addValue("tableName", TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue("recordId", recordId);
      RunProcessOutput runProcessOutput = new RunProcessAction().execute(input);

      /////////////////////////////////////////////////////////////////////////////////////
      // assert we got the audit details for the valid fields, and the one with no field //
      /////////////////////////////////////////////////////////////////////////////////////
      List<QRecord> audits = (List<QRecord>) runProcessOutput.getValue("audits");
      assertEquals(3, audits.size());
      assertThat(audits).anyMatch(qRecord -> "firstName".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).noneMatch(qRecord -> "noSuchField".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).anyMatch(qRecord -> "lastName".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).anyMatch(qRecord -> qRecord.getValue("auditDetail.fieldName") == null);

      ////////////////////////////////////////////////////
      // personalize table to take away firstName field //
      ////////////////////////////////////////////////////
      ExamplePersonalizer.registerInQInstance();
      ExamplePersonalizer.addCustomizableTable(TestUtils.TABLE_NAME_PERSON_MEMORY);
      ExamplePersonalizer.addFieldToRemoveForUserId(TestUtils.TABLE_NAME_PERSON_MEMORY, "firstName", "jdoe");
      QContext.setQSession(new QSession().withUser(new QUser().withIdReference("jdoe")));

      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      // assert we got the audit details for the valid fields, but not the one we can't see (firstName), and the one with no field //
      ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////
      runProcessOutput = new RunProcessAction().execute(input);
      audits = (List<QRecord>) runProcessOutput.getValue("audits");
      assertEquals(2, audits.size());
      assertThat(audits).noneMatch(qRecord -> "firstName".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).noneMatch(qRecord -> "noSuchField".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).anyMatch(qRecord -> "lastName".equals(qRecord.getValue("auditDetail.fieldName")));
      assertThat(audits).anyMatch(qRecord -> qRecord.getValue("auditDetail.fieldName") == null);
   }



   /*******************************************************************************
    ** a record's audits need read permission on its table, and a known table.
    *******************************************************************************/
   @Test
   void testRequiresReadPermissionOnTheAuditedTable() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit", List.of(new QRecord().withValue("message", "My Detail")));
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY).setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_WRITE_PERMISSIONS));

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("No Person Read")));
      assertDenied(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY));

      QContext.init(QContext.getQInstance(), new QSession().withPermission(TestUtils.TABLE_NAME_PERSON_MEMORY + ".read"));
      assertEquals(1, ((List<QRecord>) new RunProcessAction().execute(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getValue("audits")).size());

      assertDenied(auditsInput("noSuchTable"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private RunProcessInput auditsInput(String tableName)
   {
      RunProcessInput input = new RunProcessInput();
      input.setProcessName(GetAuditsForRecordProcess.NAME);
      input.addValue("tableName", tableName);
      input.addValue("recordId", recordId);
      return (input);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void assertDenied(RunProcessInput input)
   {
      assertThatThrownBy(() -> new RunProcessAction().execute(input))
         .satisfies(e -> assertNotNull(ExceptionUtils.findClassInRootChain(e, QPermissionDeniedException.class)));
   }


   /*******************************************************************************
    ** An app that never declared audit permissions (an unprotected instance)
    ** keeps record history for everyone who can read the record - even with core
    ** permission enforcement on, and although the audit table itself now needs
    ** audit.read to query directly.
    *******************************************************************************/
   @Test
   void testHistoryNeedsNoAuditPermission() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit", List.of(new QRecord().withValue("message", "My Detail")));
      QContext.getQInstance().setEnforcePermissionsInCoreActions(true);
      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("No Permissions")));

      RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.withPermissionEnforcement(PermissionEnforcement.ENFORCE);
      assertEquals(1, ((List<QRecord>) new RunProcessAction().execute(input).getValue("audits")).size());

      assertThatThrownBy(() -> new QueryAction().execute(new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT)))
         .satisfies(e -> assertNotNull(ExceptionUtils.findClassInRootChain(e, QPermissionDeniedException.class)));
   }



   /*******************************************************************************
    ** On a table with record security locks, history needs the record itself to
    ** be readable by the caller.
    *******************************************************************************/
   @Test
   void testRecordLockedTableNeedsTheRecordReadable() throws QException
   {
      QContext.withTemporaryContext(new CapturedContext(QContext.getQInstance(), new QSystemUserSession()), () ->
         new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_ORDER).withRecords(List.of(
            new QRecord().withValue("id", 1).withValue("storeId", 1),
            new QRecord().withValue("id", 2).withValue("storeId", 2)))));
      AuditAction.execute(TestUtils.TABLE_NAME_ORDER, 1, Map.of(TestUtils.SECURITY_KEY_TYPE_STORE, 1), "Order 1 audit", List.of());

      RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_ORDER);
      input.addValue("recordId", 1);

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("Store 1")).withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 1));
      assertEquals(1, ((List<QRecord>) new RunProcessAction().execute(input).getValue("audits")).size());

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("Store 2")).withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 2));
      assertDenied(input);
   }



   /*******************************************************************************
    ** Service principal sessions follow the same rule: read on the record's
    ** table gives its history; no read, no history.
    *******************************************************************************/
   @Test
   void testServicePrincipalSessions() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit", List.of());
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY).setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_WRITE_PERMISSIONS));

      QContext.init(QContext.getQInstance(), new LocalServiceIdentityProvider().sessionFor(QContext.getQInstance(),
         new QServicePrincipalMetaData().withName("reader").withLocalPermissions(TestUtils.TABLE_NAME_PERSON_MEMORY + ".read")));
      assertEquals(1, ((List<QRecord>) new RunProcessAction().execute(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY)).getValue("audits")).size());

      QContext.init(QContext.getQInstance(), new LocalServiceIdentityProvider().sessionFor(QContext.getQInstance(),
         new QServicePrincipalMetaData().withName("other").withLocalPermissions("someOtherTable.read")));
      assertDenied(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY));
   }



   /*******************************************************************************
    ** The opt-in stricter rule: history only for audit.read holders.
    *******************************************************************************/
   @Test
   void testOptInToAuditTablePermission() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Test Audit", List.of());
      assertEquals(PermissionLevel.NOT_PROTECTED, QContext.getQInstance().getProcess(GetAuditsForRecordProcess.NAME).getPermissionRules().getLevel());
      GetAuditsForRecordProcess.setProcessPermissionToBeBasedOnAuditTableReadPermission(QContext.getQInstance().getProcess(GetAuditsForRecordProcess.NAME));

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("No Audit Read")));
      RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.withPermissionEnforcement(PermissionEnforcement.ENFORCE);
      assertDenied(input);

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("Auditor")).withPermission(SystemTablePermissions.AUDIT_READ_PERMISSION));
      assertEquals(1, ((List<QRecord>) new RunProcessAction().execute(input).getValue("audits")).size());
   }


   /*******************************************************************************
    ** A caller that asks for a page gets that many audits, newest first, each with
    ** every one of its details; the next page starts where this one ended, and the
    ** number of audits the record has comes with every page.
    *******************************************************************************/
   @Test
   void testPagesOfAuditsNewestFirst() throws QException
   {
      insertAudits(recordId, 7, 2);

      RunProcessOutput firstPage = runPage(recordId, 3, 0, false);
      assertEquals(List.of("Audit 7", "Audit 7", "Audit 6", "Audit 6", "Audit 5", "Audit 5"), messagesOf(firstPage));
      assertEquals(List.of("Detail 7.1", "Detail 7.2", "Detail 6.1", "Detail 6.2", "Detail 5.1", "Detail 5.2"), detailMessagesOf(firstPage));
      assertEquals(7, firstPage.getValueInteger("auditCount"));
      assertEquals(true, firstPage.getValueBoolean("hasMore"));
      assertEquals(3, firstPage.getValueInteger("pageSize"));
      assertEquals(0, firstPage.getValueInteger("skip"));
      assertThat(auditsOf(firstPage)).allMatch(row -> "John Doe".equals(row.getDisplayValue("auditUserId")));

      RunProcessOutput secondPage = runPage(recordId, 3, 3, false);
      assertEquals(List.of("Audit 4", "Audit 4", "Audit 3", "Audit 3", "Audit 2", "Audit 2"), messagesOf(secondPage));
      assertEquals(7, secondPage.getValueInteger("auditCount"));
      assertEquals(true, secondPage.getValueBoolean("hasMore"));

      RunProcessOutput lastPage = runPage(recordId, 3, 6, false);
      assertEquals(List.of("Audit 1", "Audit 1"), messagesOf(lastPage));
      assertEquals(7, lastPage.getValueInteger("auditCount"));
      assertEquals(false, lastPage.getValueBoolean("hasMore"));

      RunProcessOutput pastTheEnd = runPage(recordId, 3, 9, false);
      assertEquals(List.of(), messagesOf(pastTheEnd));
      assertEquals(7, pastTheEnd.getValueInteger("auditCount"));
      assertEquals(false, pastTheEnd.getValueBoolean("hasMore"));
   }



   /*******************************************************************************
    ** Oldest first is the same pages, read from the other end.
    *******************************************************************************/
   @Test
   void testPagesOfAuditsOldestFirst() throws QException
   {
      insertAudits(recordId, 5, 1);

      RunProcessOutput firstPage = runPage(recordId, 2, 0, true);
      assertEquals(List.of("Audit 1", "Audit 2"), messagesOf(firstPage));
      assertEquals(5, firstPage.getValueInteger("auditCount"));
      assertEquals(true, firstPage.getValueBoolean("hasMore"));

      RunProcessOutput lastPage = runPage(recordId, 2, 4, true);
      assertEquals(List.of("Audit 5"), messagesOf(lastPage));
      assertEquals(false, lastPage.getValueBoolean("hasMore"));
   }



   /*******************************************************************************
    ** Audits written at the same instant still have one order (by their ids), so
    ** pages neither repeat nor drop one of them.
    *******************************************************************************/
   @Test
   void testAuditsOfTheSameInstantHaveAStableOrder() throws QException
   {
      Instant    sameInstant = Instant.parse("2026-01-02T03:04:05Z");
      AuditInput auditInput  = new AuditInput();
      for(int i = 1; i <= 6; i++)
      {
         auditInput.addAuditSingleInput(new AuditSingleInput()
            .withAuditTableName(TestUtils.TABLE_NAME_PERSON_MEMORY)
            .withRecordId(recordId)
            .withMessage("Audit " + i)
            .withTimestamp(sameInstant)
            .withAuditUserName("John Doe"));
      }
      new AuditAction().execute(auditInput);

      List<String> newestFirst = new ArrayList<>();
      for(int skip = 0; skip < 6; skip += 2)
      {
         newestFirst.addAll(messagesOf(runPage(recordId, 2, skip, false)));
      }
      assertEquals(List.of("Audit 6", "Audit 5", "Audit 4", "Audit 3", "Audit 2", "Audit 1"), newestFirst);
   }



   /*******************************************************************************
    ** A page holds every detail of its audits - however many each has, an audit
    ** is never cut - and no detail of any other audit, or other record.
    *******************************************************************************/
   @Test
   void testPageHoldsTheDetailsOfItsAuditsOnly() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Old audit", details("Old", 4));
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "No details", List.of());
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId + 1, Map.of(), "Another record", details("Other", 3));
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Many details", details("Many", 5));

      RunProcessOutput page = runPage(recordId, 2, 0, false);
      assertEquals(List.of("Many details", "Many details", "Many details", "Many details", "Many details", "No details"), messagesOf(page));
      assertEquals(Arrays.asList("Detail Many.1", "Detail Many.2", "Detail Many.3", "Detail Many.4", "Detail Many.5", null), detailMessagesOf(page));
      assertEquals(3, page.getValueInteger("auditCount"));
      assertEquals(true, page.getValueBoolean("hasMore"));

      /////////////////////////////////////////////////////////////////////////////
      // the read of audits with their details was of the page's two audits only //
      /////////////////////////////////////////////////////////////////////////////
      MemoryRecordStore.setCollectStatistics(true);
      MemoryRecordStore.resetStatistics();
      try
      {
         runPage(recordId, 2, 0, false);
         List<QueryInput> readsOfDetails = MemoryRecordStore.getActionInputs().get(QueryInput.class).stream().map(input -> (QueryInput) input)
            .filter(input -> AuditsMetaDataProvider.TABLE_NAME_AUDIT.equals(input.getTableName()) && CollectionUtils.nullSafeHasContents(input.getQueryJoins()))
            .toList();
         assertEquals(1, readsOfDetails.size());
         QFilterCriteria criteria = readsOfDetails.get(0).getFilter().getCriteria().get(0);
         assertEquals("id", criteria.getFieldName());
         assertEquals(QCriteriaOperator.IN, criteria.getOperator());
         assertEquals(2, criteria.getValues().size());
      }
      finally
      {
         MemoryRecordStore.setCollectStatistics(false);
         MemoryRecordStore.resetStatistics();
      }
   }



   /*******************************************************************************
    ** A first page that is not full is the whole history; a record with no audits
    ** (even of a table that was never audited) has an empty one.
    *******************************************************************************/
   @Test
   void testShortAndEmptyHistories() throws QException
   {
      RunProcessOutput neverAudited = runPage(recordId, 10, 0, false);
      assertEquals(List.of(), messagesOf(neverAudited));
      assertEquals(0, neverAudited.getValueInteger("auditCount"));
      assertEquals(false, neverAudited.getValueBoolean("hasMore"));

      insertAudits(recordId, 2, 1);

      RunProcessOutput wholeHistory = runPage(recordId, 10, 0, false);
      assertEquals(List.of("Audit 2", "Audit 1"), messagesOf(wholeHistory));
      assertEquals(2, wholeHistory.getValueInteger("auditCount"));
      assertEquals(false, wholeHistory.getValueBoolean("hasMore"));

      RunProcessOutput otherRecord = runPage(recordId + 1, 10, 0, false);
      assertEquals(List.of(), messagesOf(otherRecord));
      assertEquals(0, otherRecord.getValueInteger("auditCount"));
   }



   /*******************************************************************************
    ** A page size or skip that makes no sense is brought within bounds, and the
    ** values that were used are in the output.
    *******************************************************************************/
   @Test
   void testPageSizeAndSkipAreBounded() throws QException
   {
      insertAudits(recordId, 3, 1);

      RunProcessOutput tooSmall = runPage(recordId, 0, -5, false);
      assertEquals(List.of("Audit 3"), messagesOf(tooSmall));
      assertEquals(1, tooSmall.getValueInteger("pageSize"));
      assertEquals(0, tooSmall.getValueInteger("skip"));

      RunProcessOutput tooLarge = runPage(recordId, GetAuditsForRecordProcess.MAX_PAGE_SIZE + 1, 0, false);
      assertEquals(List.of("Audit 3", "Audit 2", "Audit 1"), messagesOf(tooLarge));
      assertEquals(GetAuditsForRecordProcess.MAX_PAGE_SIZE, tooLarge.getValueInteger("pageSize"));
   }



   /*******************************************************************************
    ** A caller that asks for no page gets what this process always returned: the
    ** first "limit" rows - exactly the rows of one read of the whole history in
    ** its order - and, only when the limit was reached, the number of rows the
    ** history has.  It can now also read "hasMore".
    *******************************************************************************/
   @Test
   void testNoPageSizeKeepsTheRowLimitedResponse() throws QException
   {
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Audit A", details("A", 3));
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Audit B", List.of());
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId + 1, Map.of(), "Another record", details("Other", 2));
      AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Audit C", details("C", 4));

      for(boolean isSortAscending : List.of(true, false))
      {
         List<QRecord> wholeHistory = queryWholeHistoryAsOneRead(isSortAscending);
         assertEquals(8, wholeHistory.size());

         for(int limit : List.of(1, 2, 5, 7, 8, 9, 1000, GetAuditsForRecordProcess.MAX_PAGE_SIZE + 1))
         {
            RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
            input.addValue("limit", limit);
            input.addValue("isSortAscending", isSortAscending);
            RunProcessOutput output = new RunProcessAction().execute(input);

            List<QRecord> expected = wholeHistory.subList(0, Math.min(limit, wholeHistory.size()));
            assertEquals(rowKeysOf(expected), rowKeysOf(auditsOf(output)), "limit " + limit + ", ascending " + isSortAscending);
            assertEquals(expected.stream().map(QRecord::getValues).toList(), auditsOf(output).stream().map(QRecord::getValues).toList());
            assertEquals(expected.stream().map(QRecord::getDisplayValues).toList(), auditsOf(output).stream().map(QRecord::getDisplayValues).toList());

            if(limit <= 8)
            {
               assertEquals(8, output.getValueInteger("distinctCount"), "limit " + limit);
            }
            else
            {
               assertNull(output.getValue("distinctCount"), "limit " + limit);
            }
            assertEquals(limit < 8, output.getValueBoolean("hasMore"), "limit " + limit);
            assertNull(output.getValue("auditCount"));
            assertNull(output.getValue("pageSize"));
         }
      }

      ///////////////////////////////////////////////////////////////////////////////
      // a limit of no rows is reached by no rows - also those of a table that was //
      // never audited                                                             //
      ///////////////////////////////////////////////////////////////////////////////
      for(String tableName : List.of(TestUtils.TABLE_NAME_PERSON_MEMORY, TestUtils.TABLE_NAME_SHAPE))
      {
         RunProcessInput noRows = auditsInput(tableName);
         noRows.addValue("limit", 0);
         RunProcessOutput noRowsOutput = new RunProcessAction().execute(noRows);
         assertEquals(List.of(), auditsOf(noRowsOutput), tableName);
         assertEquals(TestUtils.TABLE_NAME_SHAPE.equals(tableName) ? 0 : 8, noRowsOutput.getValueInteger("distinctCount"), tableName);
      }

      ////////////////////////////////////////////////////////////////////
      // and with no limit either: the default one, and the same answer //
      ////////////////////////////////////////////////////////////////////
      RunProcessOutput output = new RunProcessAction().execute(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY));
      assertEquals(rowKeysOf(queryWholeHistoryAsOneRead(false)), rowKeysOf(auditsOf(output)));
      assertEquals(false, output.getValueBoolean("hasMore"));
   }



   /*******************************************************************************
    ** Asking for a page changes nothing about who may see a history: no read
    ** permission on the audited table, no page of its audits.
    *******************************************************************************/
   @Test
   void testPageRequiresReadPermissionOnTheAuditedTable() throws QException
   {
      insertAudits(recordId, 3, 1);
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY).setPermissionRules(new QPermissionRules().withLevel(PermissionLevel.READ_WRITE_PERMISSIONS));

      for(int skip : List.of(0, 1, 100))
      {
         RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
         input.addValue("pageSize", 2);
         input.addValue("skip", skip);

         QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("No Person Read")));
         assertDenied(input);

         QContext.init(QContext.getQInstance(), new QSession().withPermission("someOtherTable.read"));
         assertDenied(input);
      }

      QContext.init(QContext.getQInstance(), new QSession().withPermission(TestUtils.TABLE_NAME_PERSON_MEMORY + ".read"));
      assertEquals(List.of("Audit 3", "Audit 2"), messagesOf(runPage(recordId, 2, 0, false)));

      RunProcessInput unknownTable = auditsInput("noSuchTable");
      unknownTable.addValue("pageSize", 2);
      assertDenied(unknownTable);
   }



   /*******************************************************************************
    ** ... and on a table with record security locks, no page of the audits of a
    ** record that the caller may not read.
    *******************************************************************************/
   @Test
   void testPageNeedsTheRecordReadable() throws QException
   {
      QContext.withTemporaryContext(new CapturedContext(QContext.getQInstance(), new QSystemUserSession()), () ->
         new InsertAction().execute(new InsertInput(TestUtils.TABLE_NAME_ORDER).withRecords(List.of(
            new QRecord().withValue("id", 1).withValue("storeId", 1),
            new QRecord().withValue("id", 2).withValue("storeId", 2)))));
      AuditAction.execute(TestUtils.TABLE_NAME_ORDER, 1, Map.of(TestUtils.SECURITY_KEY_TYPE_STORE, 1), "Order 1 audit", List.of());
      AuditAction.execute(TestUtils.TABLE_NAME_ORDER, 1, Map.of(TestUtils.SECURITY_KEY_TYPE_STORE, 1), "Order 1 second audit", List.of());
      AuditAction.execute(TestUtils.TABLE_NAME_ORDER, 2, Map.of(TestUtils.SECURITY_KEY_TYPE_STORE, 2), "Order 2 audit", List.of());

      RunProcessInput orderOne = auditsInput(TestUtils.TABLE_NAME_ORDER);
      orderOne.addValue("recordId", 1);
      orderOne.addValue("pageSize", 1);
      orderOne.addValue("skip", 1);

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("Store 1")).withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 1));
      RunProcessOutput output = new RunProcessAction().execute(orderOne);
      assertEquals(List.of("Order 1 audit"), messagesOf(output));
      assertEquals(2, output.getValueInteger("auditCount"));

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("Store 2")).withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 2));
      assertDenied(orderOne);

      QContext.init(QContext.getQInstance(), new QSession().withUser(new QUser().withFullName("No Store")));
      assertDenied(orderOne);
   }



   /*******************************************************************************
    ** What a page costs does not depend on how long the history is, nor on how
    ** many audits are on the page - with or without field access being enforced
    ** (which used to look up each audit of the result, one at a time).
    *******************************************************************************/
   @Test
   void testQueriesForAPageDoNotGrowWithTheHistoryOrThePage() throws QException
   {
      insertAudits(recordId, 3, 2);
      insertAudits(recordId + 1, 60, 2);

      for(boolean enforced : List.of(false, true))
      {
         QContext.getQInstance().setEnforcePermissionsInCoreActions(enforced);

         int queriesForAShortHistory = countQueries(() -> assertEquals(6, auditsOf(runPage(recordId, 3, 0, false)).size()));
         int queriesForALongHistory  = countQueries(() -> assertEquals(6, auditsOf(runPage(recordId + 1, 3, 0, false)).size()));
         int queriesForALaterPage    = countQueries(() -> assertEquals(6, auditsOf(runPage(recordId + 1, 3, 30, false)).size()));
         int queriesForALargePage    = countQueries(() -> assertEquals(100, auditsOf(runPage(recordId + 1, 50, 0, false)).size()));

         assertEquals(queriesForAShortHistory, queriesForALongHistory, "enforced: " + enforced);
         assertEquals(queriesForALongHistory, queriesForALaterPage, "enforced: " + enforced);
         assertEquals(queriesForALongHistory, queriesForALargePage, "enforced: " + enforced);
         assertThat(queriesForALargePage).as("enforced: " + enforced).isLessThanOrEqualTo(12);

         /////////////////////////////////////////////////////////////////////////////////
         // nor does the response that asks for no page - whose rows are 6 and 100 here //
         /////////////////////////////////////////////////////////////////////////////////
         int queriesForFewRows  = countQueries(() -> assertEquals(6, auditsOf(new RunProcessAction().execute(auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY))).size()));
         int queriesForManyRows = countQueries(() ->
         {
            RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
            input.addValue("recordId", recordId + 1);
            input.addValue("limit", 100);
            assertEquals(100, auditsOf(new RunProcessAction().execute(input)).size());
         });
         assertThat(queriesForManyRows).as("enforced: " + enforced).isLessThanOrEqualTo(queriesForFewRows + 1);
      }
   }



   /*******************************************************************************
    ** Write a record's audits "Audit 1" to "Audit n", each with its details
    ** "Detail i.1" to "Detail i.m".
    *******************************************************************************/
   private void insertAudits(Integer recordId, int auditCount, int detailsPerAudit)
   {
      for(int i = 1; i <= auditCount; i++)
      {
         AuditAction.execute(TestUtils.TABLE_NAME_PERSON_MEMORY, recordId, Map.of(), "Audit " + i, details(String.valueOf(i), detailsPerAudit));
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<QRecord> details(String auditLabel, int count)
   {
      List<QRecord> details = new ArrayList<>();
      for(int i = 1; i <= count; i++)
      {
         details.add(new QRecord().withValue("message", "Detail " + auditLabel + "." + i).withValue("fieldName", i % 2 == 0 ? "lastName" : "firstName").withValue("newValue", "Value " + i));
      }
      return (details);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private RunProcessOutput runPage(Integer recordId, Integer pageSize, Integer skip, boolean isSortAscending) throws QException
   {
      RunProcessInput input = auditsInput(TestUtils.TABLE_NAME_PERSON_MEMORY);
      input.addValue("recordId", recordId);
      input.addValue("pageSize", pageSize);
      input.addValue("skip", skip);
      input.addValue("isSortAscending", isSortAscending);
      return (new RunProcessAction().execute(input));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @SuppressWarnings("unchecked")
   private static List<QRecord> auditsOf(RunProcessOutput output)
   {
      return ((List<QRecord>) output.getValue("audits"));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<String> messagesOf(RunProcessOutput output)
   {
      return (auditsOf(output).stream().map(row -> row.getValueString("message")).toList());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<String> detailMessagesOf(RunProcessOutput output)
   {
      return (auditsOf(output).stream().map(row -> row.getValueString("auditDetail.message")).toList());
   }



   /*******************************************************************************
    ** Which audit and which detail each row is.
    *******************************************************************************/
   private static List<String> rowKeysOf(List<QRecord> rows)
   {
      return (rows.stream().map(row -> row.getValue("id") + "/" + row.getValue("auditDetail.id")).toList());
   }



   /*******************************************************************************
    ** The whole history of the test record as this process read it before it read
    ** a page at a time: one query of the audits joined to their details.
    *******************************************************************************/
   private List<QRecord> queryWholeHistoryAsOneRead(boolean isSortAscending) throws QException
   {
      return (new QueryAction().execute(new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT)
         .withShouldGenerateDisplayValues(true)
         .withShouldTranslatePossibleValues(true)
         .withQueryJoin(new QueryJoin(AuditsMetaDataProvider.TABLE_NAME_AUDIT_DETAIL).withSelect(true).withType(QueryJoin.Type.LEFT))
         .withFilter(new QQueryFilter()
            .withCriteria(new QFilterCriteria(AuditsMetaDataProvider.TABLE_NAME_AUDIT_TABLE + ".name", QCriteriaOperator.EQUALS, TestUtils.TABLE_NAME_PERSON_MEMORY))
            .withCriteria(new QFilterCriteria("recordId", QCriteriaOperator.EQUALS, recordId))
            .withOrderBy(new QFilterOrderBy("timestamp", isSortAscending))
            .withOrderBy(new QFilterOrderBy("id", isSortAscending))
            .withOrderBy(new QFilterOrderBy("auditDetail.id", true)))).getRecords());
   }



   /*******************************************************************************
    ** How many queries the memory backend ran for some code.
    *******************************************************************************/
   private static int countQueries(UnsafeVoidVoidMethod<QException> code) throws QException
   {
      MemoryRecordStore.setCollectStatistics(true);
      MemoryRecordStore.resetStatistics();
      try
      {
         code.run();
         return (MemoryRecordStore.getStatistics().getOrDefault(MemoryRecordStore.STAT_QUERIES_RAN, 0));
      }
      finally
      {
         MemoryRecordStore.setCollectStatistics(false);
         MemoryRecordStore.resetStatistics();
      }
   }

}
