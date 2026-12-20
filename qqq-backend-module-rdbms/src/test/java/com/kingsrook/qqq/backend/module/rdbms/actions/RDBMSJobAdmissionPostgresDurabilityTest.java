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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** The PostgreSQL storage durability decision over probed setting values, with
 ** no database. The aurora argument stands for the detection column of the
 ** settings statement; PostgresTransactionalJobsTest (opt-in, Docker) proves the
 ** statement and the detection against a real PostgreSQL 17 server.
 *******************************************************************************/
class RDBMSJobAdmissionPostgresDurabilityTest
{
   /*******************************************************************************
    ** Stock PostgreSQL: full_page_writes must be on.
    *******************************************************************************/
   @Test
   void stockPostgresRequiresFullPageWritesOn()
   {
      assertTrue(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "on", false));
      assertTrue(RDBMSJobAdmission.postgresStorageIsDurable("remote_apply", "on", "on", false));
      assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "off", false));
      assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("remote_apply", "on", "off", false));
   }



   /*******************************************************************************
    ** Amazon Aurora PostgreSQL: full_page_writes off is accepted, on stays accepted.
    *******************************************************************************/
   @Test
   void auroraAcceptsFullPageWritesOff()
   {
      assertTrue(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "off", true));
      assertTrue(RDBMSJobAdmission.postgresStorageIsDurable("remote_apply", "on", "off", true));
      assertTrue(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "on", true));
   }



   /*******************************************************************************
    ** Aurora relaxes nothing else: fsync and synchronous_commit stay required.
    *******************************************************************************/
   @Test
   void auroraStillRequiresFsyncAndSynchronousCommit()
   {
      assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "off", "off", true));
      assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "off", "on", true));
      for(String synchronousCommit : new String[] { "off", "local", "remote_write" })
      {
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable(synchronousCommit, "on", "off", true), synchronousCommit);
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable(synchronousCommit, "on", "on", true), synchronousCommit);
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable(synchronousCommit, "on", "on", false), synchronousCommit);
      }
   }



   /*******************************************************************************
    ** Missing or unexpected values fail closed on every server.
    *******************************************************************************/
   @Test
   void missingOrUnexpectedValuesAreRefused()
   {
      for(boolean aurora : new boolean[] { false, true })
      {
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable(null, "on", "on", aurora));
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", null, "on", aurora));
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", null, aurora));
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "", aurora));
         assertFalse(RDBMSJobAdmission.postgresStorageIsDurable("on", "on", "OFF", aurora));
      }
   }
}
