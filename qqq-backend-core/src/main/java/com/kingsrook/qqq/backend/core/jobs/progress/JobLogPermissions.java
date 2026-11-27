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


package com.kingsrook.qqq.backend.core.jobs.progress;


import com.kingsrook.qqq.backend.core.actions.permissions.CustomPermissionChecker;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionSubType;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsTables;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.ConditionalUpdateInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;


/*******************************************************************************
 ** Only kernel system sessions may mutate job log records.
 *******************************************************************************/
public class JobLogPermissions implements CustomPermissionChecker
{
   /*******************************************************************************
    ** Authorize reads by the jobs_job table's read permission; deny user writes
    ** regardless of role.  A write is known by the permission sub-type QQQ asks
    ** for, so a question asked on a write's behalf (the insert, edit and delete
    ** flags of the table's meta data) is answered as the write is.
    *******************************************************************************/
   @Override
   public void checkPermissionsThrowing(AbstractActionInput input, MetaDataWithPermissionRules metadata, PermissionSubType permissionSubType) throws QPermissionDeniedException
   {
      if(QContext.getQSession() instanceof QSystemUserSession)
      {
         return;
      }
      if((permissionSubType != null && permissionSubType.isWrite())
         || input instanceof InsertInput || input instanceof UpdateInput || input instanceof DeleteInput || input instanceof ConditionalUpdateInput
         || !PermissionsHelper.hasTablePermission(input, DurableJobsTables.TABLE_JOB, TablePermissionSubType.READ))
      {
         throw (new QPermissionDeniedException("Job logs are read-only."));
      }
   }



   /*******************************************************************************
    ** For a caller that names no sub-type: a write is known by its input.
    *******************************************************************************/
   @Override
   public void checkPermissionsThrowing(AbstractActionInput input, MetaDataWithPermissionRules metadata) throws QPermissionDeniedException
   {
      checkPermissionsThrowing(input, metadata, null);
   }
}
