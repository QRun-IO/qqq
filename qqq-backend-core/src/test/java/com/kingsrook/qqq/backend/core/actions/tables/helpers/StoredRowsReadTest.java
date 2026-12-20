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

package com.kingsrook.qqq.backend.core.actions.tables.helpers;


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.interfaces.QueryInterface;
import com.kingsrook.qqq.backend.core.actions.tables.KeysetPager;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.tables.QueryOrGetInputInterface;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.RawReadReason;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test (on the memory backend) for StoredRowsRead: the rows as stored,
 ** where a query gives a session's view of them.  Two things make the two
 ** differ, and both are here: a record lock whose key type has no all-access
 ** key (which even the system session reads as no rows), and a post-query
 ** customizer that drops rows, changes them, or refuses the reader.
 *******************************************************************************/
class StoredRowsReadTest extends BaseTest
{
   private static final String TABLE_TENANT_THING = "tenantThing";
   private static final String KEY_TYPE_TENANT    = "tenantWithNoAllAccessKey";

   private static final RawReadReason BACKUP = RawReadReason.requiringPermission("nightly backup", "backups.run");

   /** What the customizer of the person table does in a test: nothing, drop and change rows, or refuse the reader. */
   private static volatile String customizerMode = "none";



   /*******************************************************************************
    ** A table locked by a tenant whose key type names no all-access key, three
    ** rows of two tenants in it, and eleven people.
    *******************************************************************************/
   @BeforeEach
   void seed() throws Exception
   {
      customizerMode = "none";
      new AuditsMetaDataProvider().defineAll(QContext.getQInstance(), TestUtils.MEMORY_BACKEND_NAME, null);

      QContext.getQInstance().addSecurityKeyType(new QSecurityKeyType().withName(KEY_TYPE_TENANT));
      QContext.getQInstance().addTable(new QTableMetaData()
         .withName(TABLE_TENANT_THING)
         .withBackendName(TestUtils.MEMORY_BACKEND_NAME)
         .withPrimaryKeyField("id")
         .withRecordSecurityLock(new RecordSecurityLock().withSecurityKeyType(KEY_TYPE_TENANT).withFieldName("tenantId"))
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("tenantId", QFieldType.STRING))
         .withField(new QFieldMetaData("name", QFieldType.STRING))
         .withField(new QFieldMetaData("secret", QFieldType.STRING).withIsHidden(true)));

      QContext.setQSession(new QSession().withSecurityKeyValue(KEY_TYPE_TENANT, "a").withSecurityKeyValue(KEY_TYPE_TENANT, "b"));
      TestUtils.insertRecords(QContext.getQInstance().getTable(TABLE_TENANT_THING), List.of(
         new QRecord().withValue("tenantId", "a").withValue("name", "one").withValue("secret", "kept one"),
         new QRecord().withValue("tenantId", "a").withValue("name", "two").withValue("secret", "kept two"),
         new QRecord().withValue("tenantId", "b").withValue("name", "three").withValue("secret", "kept three")));

      List<QRecord> people = new ArrayList<>();
      for(int i = 1; i <= 11; i++)
      {
         people.add(new QRecord().withValue("firstName", "First" + i).withValue("lastName", "Last" + i));
      }
      TestUtils.insertRecords(QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY), people);
      QContext.getQInstance().getTable(TestUtils.TABLE_NAME_PERSON_MEMORY).withCustomizer(TableCustomizers.POST_QUERY_RECORD, new QCodeReference(PersonReadRule.class));
   }



   /*******************************************************************************
    ** What the test's customizer does to the people a query returns.
    *******************************************************************************/
   public static class PersonReadRule implements TableCustomizerInterface
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<QRecord> postQuery(QueryOrGetInputInterface queryInput, List<QRecord> records) throws QException
      {
         if("refuse".equals(customizerMode))
         {
            throw (new QPermissionDeniedException("Sign in to read people."));
         }
         if("dropAndChange".equals(customizerMode))
         {
            List<QRecord> kept = new ArrayList<>();
            for(QRecord record : records)
            {
               if(record.getValueInteger("id") % 2 == 0)
               {
                  kept.add(new QRecord(record).withValue("lastName", null));
               }
            }
            return (kept);
         }
         return (records);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static List<QRecord> all(KeysetPager pager) throws QException
   {
      List<QRecord> records = new ArrayList<>();
      pager.forEachPage(records::addAll);
      return (records);
   }



   /*******************************************************************************
    ** A lock whose key type has no all-access key: the system session, which holds
    ** every all-access key there is, reads no row through a query; the stored-row
    ** read returns all of them, with a hidden field as it was written.
    *******************************************************************************/
   @Test
   void testALockNobodyHoldsHidesEveryRowFromAQueryAndNoneFromAStoredRowRead() throws QException
   {
      QContext.setQSession(new QSystemUserSession(QContext.getQInstance()));
      assertEquals(0, new QueryAction().execute(new QueryInput(TABLE_TENANT_THING)).getRecords().size(), "the session's view: no key, no rows");
      assertEquals(0, all(KeysetPager.forTable(TABLE_TENANT_THING)).size());

      List<QRecord> stored = all(KeysetPager.forTable(TABLE_TENANT_THING).withPageSize(2).withStoredRows(BACKUP));
      assertEquals(List.of("one", "two", "three"), stored.stream().map(r -> r.getValueString("name")).toList());
      assertEquals(List.of("a", "a", "b"), stored.stream().map(r -> r.getValueString("tenantId")).toList());
      assertEquals("kept three", stored.get(2).getValueString("secret"), "a hidden field, as stored");
   }



   /*******************************************************************************
    ** A customizer that drops rows and blanks a field, and one that refuses the
    ** reader: neither touches a stored-row read.
    *******************************************************************************/
   @Test
   void testAReadCustomizerDoesNotDecideWhatAStoredRowReadReturns() throws QException
   {
      QContext.setQSession(new QSession().withPermission("backups.run"));

      customizerMode = "dropAndChange";
      List<QRecord> viewed = all(KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY));
      assertEquals(5, viewed.size(), "the session's view: only the even ids");
      assertTrue(viewed.stream().allMatch(r -> r.getValueString("lastName") == null));

      List<QRecord> stored = all(KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY).withPageSize(4).withStoredRows(BACKUP));
      assertEquals(11, stored.size());
      assertTrue(stored.stream().allMatch(r -> r.getValueString("lastName") != null && r.getValueString("lastName").startsWith("Last")));

      customizerMode = "refuse";
      assertThrows(QPermissionDeniedException.class, () -> all(KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY)));
      assertEquals(11, all(KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY).withStoredRows(BACKUP)).size());
   }



   /*******************************************************************************
    ** It is gated: a session that does not pass the reason's check gets nothing and
    ** nothing is audited as a read; one that does is audited once for the whole
    ** paged read, with the reason.
    *******************************************************************************/
   @Test
   void testItNeedsThePermissionAndIsAuditedOnce() throws QException
   {
      QContext.setQSession(new QSession());
      assertThrows(QPermissionDeniedException.class, () -> all(KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY).withStoredRows(BACKUP)));
      assertThrows(QPermissionDeniedException.class, () -> StoredRowsRead.authorize(TABLE_TENANT_THING, BACKUP));
      assertTrue(TestUtils.queryTable("audit").isEmpty(), "a refused stored-row read is not audited as a read");

      QContext.setQSession(new QSession().withPermission("backups.run"));
      KeysetPager pager = KeysetPager.forTable(TestUtils.TABLE_NAME_PERSON_MEMORY).withPageSize(3).withStoredRows(BACKUP);
      assertEquals(11, all(pager).size());
      assertEquals(4, pager.getPagesRead());

      List<QRecord> audits = TestUtils.queryTable("audit");
      assertEquals(1, audits.size(), "one audit for the paged read, not one a page");
      assertTrue(audits.get(0).getValueString("message").contains("Stored-row read") && audits.get(0).getValueString("message").contains("nightly backup"));
   }



   /*******************************************************************************
    ** The filter, the order and the limit are the caller's; resuming after a key
    ** works as for any keyset paging.
    *******************************************************************************/
   @Test
   void testFilterAndResume() throws QException
   {
      QContext.setQSession(new QSession().withPermission("backups.run"));
      StoredRowsRead.Grant grant = StoredRowsRead.authorize(TABLE_TENANT_THING, BACKUP);
      assertEquals(TABLE_TENANT_THING, grant.getTableName());
      assertEquals("nightly backup", grant.getReason());

      List<QRecord> tenantA = StoredRowsRead.read(grant, new QQueryFilter(new QFilterCriteria("tenantId", QCriteriaOperator.EQUALS, "a")), null);
      assertEquals(2, tenantA.size());

      List<QRecord> afterFirst = all(KeysetPager.forTable(TABLE_TENANT_THING).startingAfter(tenantA.get(0).getValue("id")).withStoredRows(BACKUP));
      assertEquals(List.of("two", "three"), afterFirst.stream().map(r -> r.getValueString("name")).toList());
   }



   /*******************************************************************************
    ** What it refuses: no reason, no grant, an unknown table, a query input
    ** customizer beside it, and a backend that does not implement it (which must
    ** never answer with a session's view).
    *******************************************************************************/
   @Test
   void testWhatItRefuses() throws QException
   {
      QContext.setQSession(new QSession().withPermission("backups.run"));
      assertThrows(IllegalArgumentException.class, () -> KeysetPager.forTable(TABLE_TENANT_THING).withStoredRows(null));
      assertEquals("A reason is required for a stored-row read", assertThrows(QException.class, () -> StoredRowsRead.authorize(TABLE_TENANT_THING, null)).getMessage());
      assertEquals("A stored-row read was not authorized", assertThrows(QException.class, () -> StoredRowsRead.read(null, null, null)).getMessage());
      assertTrue(assertThrows(QException.class, () -> StoredRowsRead.authorize("noSuchTable", BACKUP)).getMessage().contains("was not found"));
      assertTrue(assertThrows(QException.class, () -> all(KeysetPager.forTable(TABLE_TENANT_THING).withQueryInputCustomizer(input -> input.setShouldFetchHeavyFields(false)).withStoredRows(BACKUP)))
         .getMessage().contains("can't be combined with a stored-row read"));

      QueryInterface backendWithoutIt = new QueryInterface()
      {
         @Override
         public QueryOutput execute(QueryInput queryInput)
         {
            return (new QueryOutput(queryInput));
         }
      };
      QException refused = assertThrows(QException.class, () -> backendWithoutIt.readStoredRows(null));
      assertNotNull(refused.getMessage());
      assertEquals("Backend does not implement stored-row reads", refused.getMessage());
   }
}
