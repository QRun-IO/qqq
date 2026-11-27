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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinOn;
import com.kingsrook.qqq.backend.core.model.metadata.joins.JoinType;
import com.kingsrook.qqq.backend.core.model.metadata.joins.QJoinMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSTableBackendDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** An explicit INNER join to a record-locked table must not make that table's
 ** lock-chain joins INNER when the lock (an OR of ALLOW-null sub-locks, or an
 ** all-access key) lets a null foreign key in the chain through (#1093).  The
 ** INNER and LEFT explicit joins must return the rows the lock allows.
 *******************************************************************************/
class ExplicitInnerJoinToLockedTableTest extends RDBMSActionTest
{
   private static final String OWNER  = "lockChainOwner";
   private static final String GRP    = "lockChainGrp";
   private static final String PARENT = "lockChainParent";
   private static final String CHILD  = "lockChainChild";

   private static final String KEY_VISIBLE  = "lockChainVisible";
   private static final String KEY_OWNER    = "lockChainOwnerKey";
   private static final String KEY_NO_OWNER = "lockChainNoOwnerKey";



   /*******************************************************************************
    ** grp 1 has no owner; grp 2 is owned by owner 5.  parent 10 is in grp 1,
    ** parent 20 in grp 2; child 100 belongs to parent 10, child 200 to parent 20.
    *******************************************************************************/
   @BeforeEach
   void seed() throws Exception
   {
      primeTestDatabase();
      executeSql("CREATE TABLE lock_chain_owner (id INT PRIMARY KEY)");
      executeSql("CREATE TABLE lock_chain_grp (id INT PRIMARY KEY, owner_id INT)");
      executeSql("CREATE TABLE lock_chain_parent (id INT PRIMARY KEY, group_id INT, is_visible BOOLEAN)");
      executeSql("CREATE TABLE lock_chain_child (id INT PRIMARY KEY, parent_id INT NOT NULL)");
      executeSql("INSERT INTO lock_chain_owner (id) VALUES (5)");
      executeSql("INSERT INTO lock_chain_grp (id, owner_id) VALUES (1, NULL), (2, 5)");
      executeSql("INSERT INTO lock_chain_parent (id, group_id, is_visible) VALUES (10, 1, TRUE), (20, 2, TRUE)");
      executeSql("INSERT INTO lock_chain_child (id, parent_id) VALUES (100, 10), (200, 20)");

      QInstance qInstance = QContext.getQInstance();
      for(String key : List.of(KEY_VISIBLE, KEY_OWNER, KEY_NO_OWNER))
      {
         qInstance.addSecurityKeyType(new QSecurityKeyType().withName(key).withAllAccessKeyName(key + "AllAccess"));
      }

      qInstance.addJoin(new QJoinMetaData().withName("grpJoinParent").withLeftTable(GRP).withRightTable(PARENT)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "groupId")));
      qInstance.addJoin(new QJoinMetaData().withName("ownerJoinGrp").withLeftTable(OWNER).withRightTable(GRP)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "ownerId")));
      qInstance.addJoin(new QJoinMetaData().withName("parentJoinChild").withLeftTable(PARENT).withRightTable(CHILD)
         .withType(JoinType.ONE_TO_MANY).withJoinOn(new JoinOn("id", "parentId")));

      qInstance.addTable(table(OWNER, "lock_chain_owner"));
      qInstance.addTable(table(GRP, "lock_chain_grp")
         .withField(new QFieldMetaData("ownerId", QFieldType.INTEGER).withBackendName("owner_id")));
      qInstance.addTable(table(PARENT, "lock_chain_parent")
         .withField(new QFieldMetaData("groupId", QFieldType.INTEGER).withBackendName("group_id"))
         .withField(new QFieldMetaData("isVisible", QFieldType.BOOLEAN).withBackendName("is_visible"))
         .withRecordSecurityLock(new RecordSecurityLock().withSecurityKeyType(KEY_VISIBLE).withFieldName("isVisible")
            .withNullValueBehavior(RecordSecurityLock.NullValueBehavior.DENY))
         .withRecordSecurityLock(new MultiRecordSecurityLock().withOperator(MultiRecordSecurityLock.BooleanOperator.OR).withLocks(List.of(
            new RecordSecurityLock().withSecurityKeyType(KEY_OWNER).withFieldName(OWNER + ".id")
               .withJoinNameChain(List.of("ownerJoinGrp", "grpJoinParent"))
               .withNullValueBehavior(RecordSecurityLock.NullValueBehavior.ALLOW),
            new RecordSecurityLock().withSecurityKeyType(KEY_NO_OWNER).withFieldName(GRP + ".ownerId")
               .withJoinNameChain(List.of("grpJoinParent"))
               .withNullValueBehavior(RecordSecurityLock.NullValueBehavior.ALLOW)))));
      qInstance.addTable(table(CHILD, "lock_chain_child")
         .withField(new QFieldMetaData("parentId", QFieldType.INTEGER).withBackendName("parent_id"))
         .withRecordSecurityLock(new RecordSecurityLock().withSecurityKeyType(KEY_VISIBLE).withFieldName(PARENT + ".isVisible")
            .withJoinNameChain(List.of("parentJoinChild"))
            .withNullValueBehavior(RecordSecurityLock.NullValueBehavior.DENY)));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void removeFixture() throws Exception
   {
      for(String table : List.of("lock_chain_child", "lock_chain_parent", "lock_chain_grp", "lock_chain_owner"))
      {
         executeSql("DROP TABLE IF EXISTS " + table);
      }
   }



   /*******************************************************************************
    ** the issue's case: a session with every all-access key sees both children,
    ** whether the parent is joined INNER, LEFT, or not at all.
    *******************************************************************************/
   @Test
   void testAllAccessSessionInnerAndLeftJoinsAgree() throws Exception
   {
      QContext.setQSession(new QSession()
         .withSecurityKeyValue(KEY_VISIBLE + "AllAccess", true)
         .withSecurityKeyValue(KEY_OWNER + "AllAccess", true)
         .withSecurityKeyValue(KEY_NO_OWNER + "AllAccess", true));

      assertChildIds(null, 100, 200);
      assertChildIds(QueryJoin.Type.LEFT, 100, 200);
      assertChildIds(QueryJoin.Type.INNER, 100, 200);
   }



   /*******************************************************************************
    ** without all-access keys, the lock criteria still do the filtering: the
    ** null-owner chain is ALLOWed; the owned group needs its owner's key.
    ** (Without the explicit join, only the child's own lock - the parent's
    ** isVisible - applies; the parent's owner locks apply once it is joined.)
    *******************************************************************************/
   @Test
   void testLockCriteriaStillFilterUnderInnerJoin() throws Exception
   {
      ////////////////////////////////////////////////////////////////////////
      // visible, but no owner keys: only the ownerless (ALLOW null) chain  //
      ////////////////////////////////////////////////////////////////////////
      QContext.setQSession(new QSession().withSecurityKeyValue(KEY_VISIBLE, true));
      assertChildIds(null, 100, 200);
      assertChildIds(QueryJoin.Type.LEFT, 100);
      assertChildIds(QueryJoin.Type.INNER, 100);

      //////////////////////////////////////////////
      // with owner 5's key: both chains are open //
      //////////////////////////////////////////////
      QContext.setQSession(new QSession().withSecurityKeyValue(KEY_VISIBLE, true).withSecurityKeyValue(KEY_OWNER, 5));
      assertChildIds(null, 100, 200);
      assertChildIds(QueryJoin.Type.LEFT, 100, 200);
      assertChildIds(QueryJoin.Type.INNER, 100, 200);

      ////////////////////////////////////////////////////////////
      // with another owner's key: the owned group stays closed //
      ////////////////////////////////////////////////////////////
      QContext.setQSession(new QSession().withSecurityKeyValue(KEY_VISIBLE, true).withSecurityKeyValue(KEY_OWNER, 6));
      assertChildIds(null, 100, 200);
      assertChildIds(QueryJoin.Type.LEFT, 100);
      assertChildIds(QueryJoin.Type.INNER, 100);

      ////////////////////////////////////////////
      // without the visible key, nothing at all //
      ////////////////////////////////////////////
      QContext.setQSession(new QSession().withSecurityKeyValue(KEY_OWNER, 5));
      assertChildIds(null);
      assertChildIds(QueryJoin.Type.LEFT);
      assertChildIds(QueryJoin.Type.INNER);
   }



   /*******************************************************************************
    ** query the child table, optionally joining (and selecting) its parent
    *******************************************************************************/
   private void assertChildIds(QueryJoin.Type parentJoinType, Integer... expectedIds) throws Exception
   {
      QueryInput queryInput = new QueryInput(CHILD);
      if(parentJoinType != null)
      {
         queryInput.withQueryJoin(new QueryJoin(PARENT).withSelect(true).withType(parentJoinType));
      }

      List<Integer> ids = new QueryAction().execute(queryInput).getRecords().stream().map(r -> r.getValueInteger("id")).toList();
      assertThat(ids).as("join type " + parentJoinType).containsExactlyInAnyOrder(expectedIds);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QTableMetaData table(String name, String physicalName)
   {
      return new QTableMetaData().withName(name).withBackendName(TestUtils.DEFAULT_BACKEND_NAME)
         .withBackendDetails(new RDBMSTableBackendDetails().withTableName(physicalName)).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private void executeSql(String sql) throws Exception
   {
      try(Connection connection = ConnectionManager.getConnection(TestUtils.defineBackend());
          Statement statement = connection.createStatement())
      {
         statement.execute(sql);
      }
   }
}
