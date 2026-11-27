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

package com.kingsrook.qqq.backend.core.jobs;


import java.util.List;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.jobs.progress.JobLogPermissions;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.metadata.TableMetaDataInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.aggregate.AggregateInput;
import com.kingsrook.qqq.backend.core.model.metadata.frontend.QFrontendTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** The job checkers know a write by the permission sub-type they are told, not
 ** by the class of the input: a question asked on a write's behalf (the meta
 ** data's insert, edit and delete flags) is answered as the write is, and a read
 ** is a read whatever input asks it.
 *******************************************************************************/
class JobPermissionsBySubTypeTest extends DurableJobsTestBase
{
   private static final List<TablePermissionSubType> WRITES = List.of(TablePermissionSubType.INSERT, TablePermissionSubType.EDIT, TablePermissionSubType.DELETE);



   /*******************************************************************************
    ** A person is refused every write sub-type of a kernel table with any input;
    ** a read passes with any input; the kernel's system session passes all.
    *******************************************************************************/
   @Test
   void jobTableWritesAreRefusedBySubType() throws Exception
   {
      JobTablePermissions permissions = new JobTablePermissions();
      QTableMetaData      table       = instance.getTable(DurableJobsTables.TABLE_JOB);
      QContext.getQSession().withPermissions("jobs_admin", "jobs_job.read", "jobs_job.insert", "jobs_job.edit", "jobs_job.delete");

      for(TablePermissionSubType write : WRITES)
      {
         assertThatThrownBy(() -> permissions.checkPermissionsThrowing(new MetaDataInput(), table, write)).as(write.name()).isInstanceOf(QPermissionDeniedException.class);
         assertThatThrownBy(() -> permissions.checkPermissionsThrowing(new RunBackendStepInput(), table, write)).as(write.name()).isInstanceOf(QPermissionDeniedException.class);
      }
      permissions.checkPermissionsThrowing(new MetaDataInput(), table, TablePermissionSubType.READ);
      permissions.checkPermissionsThrowing(new AggregateInput(DurableJobsTables.TABLE_JOB), table, TablePermissionSubType.READ);
      permissions.checkPermissionsThrowing(new RunBackendStepInput(), table, TablePermissionSubType.READ);

      QContext.setQSession(new QSystemUserSession());
      for(TablePermissionSubType write : WRITES)
      {
         permissions.checkPermissionsThrowing(new MetaDataInput(), table, write);
      }
   }



   /*******************************************************************************
    ** The same for the job log, whose reads follow the job table's READ.
    *******************************************************************************/
   @Test
   void jobLogWritesAreRefusedBySubType() throws Exception
   {
      JobLogPermissions permissions = new JobLogPermissions();
      QTableMetaData    table       = instance.getTable(DurableJobsTables.TABLE_LOG);
      QContext.getQSession().withPermissions("jobs_admin", "jobs_job.read", "jobs_log.insert", "jobs_log.edit", "jobs_log.delete");

      for(TablePermissionSubType write : WRITES)
      {
         assertThatThrownBy(() -> permissions.checkPermissionsThrowing(new MetaDataInput(), table, write)).as(write.name()).isInstanceOf(QPermissionDeniedException.class);
      }
      permissions.checkPermissionsThrowing(new MetaDataInput(), table, TablePermissionSubType.READ);
      permissions.checkPermissionsThrowing(new AggregateInput(DurableJobsTables.TABLE_LOG), table, TablePermissionSubType.READ);
   }



   /*******************************************************************************
    ** What the interface is told about the kernel tables: read them, write none.
    *******************************************************************************/
   @Test
   void theInterfaceIsToldNoWriteOfAKernelTable()
   {
      QContext.getQSession().withPermissions("jobs_admin", "jobs_job.read", "jobs_job.insert", "jobs_job.edit", "jobs_job.delete", "jobs_log.insert", "jobs_log.edit", "jobs_log.delete");
      for(String name : List.of(DurableJobsTables.TABLE_JOB, DurableJobsTables.TABLE_LOG))
      {
         QTableMetaData     table = instance.getTable(name);
         TableMetaDataInput input = new TableMetaDataInput();
         input.setTableName(name);
         QFrontendTableMetaData told = new QFrontendTableMetaData(input, instance.getBackendForTable(name), table, true, false);
         assertThat(told.getReadPermission()).as(name).isTrue();
         assertThat(told.getInsertPermission()).as(name).isFalse();
         assertThat(told.getEditPermission()).as(name).isFalse();
         assertThat(told.getDeletePermission()).as(name).isFalse();
         for(TablePermissionSubType write : WRITES)
         {
            assertThat(PermissionsHelper.hasTablePermission(input, name, write)).as(name + " " + write).isFalse();
         }
      }
   }
}
