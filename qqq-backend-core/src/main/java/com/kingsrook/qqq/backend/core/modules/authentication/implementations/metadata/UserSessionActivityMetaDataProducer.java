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

package com.kingsrook.qqq.backend.core.modules.authentication.implementations.metadata;


import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.MetaDataProducer;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.audits.AuditLevel;
import com.kingsrook.qqq.backend.core.model.metadata.audits.QAuditRules;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.DenyBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.PermissionLevel;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.UniqueKey;
import com.kingsrook.qqq.backend.core.modules.authentication.implementations.UserInactivitySupport;


/*******************************************************************************
 ** Meta Data Producer for the userSessionActivity table: one row per stored
 ** OAuth2 session with the time of the user's last action, as stated by the
 ** client.  An app that sets userInactivityTimeoutSeconds on its OAuth2
 ** authentication must define this table (instance validation says so).
 **
 ** Kept in its own table, like userSessionRefreshToken, so existing userSession
 ** schemas need no migration.  It is hidden, not audited and locked down the
 ** same way: only the authentication module (as the system user) reads or
 ** writes it.
 *******************************************************************************/
public class UserSessionActivityMetaDataProducer extends MetaDataProducer<QTableMetaData>
{
   public static final String NO_ACCESS_PERMISSION_BASE_NAME = "qqq.internal.userSessionActivity.noAccess";

   private final String backendName;



   /*******************************************************************************
    ** Constructor
    **
    *******************************************************************************/
   public UserSessionActivityMetaDataProducer(String backendName)
   {
      this.backendName = backendName;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public QTableMetaData produce(QInstance qInstance) throws QException
   {
      return (new QTableMetaData()
         .withName(UserInactivitySupport.TABLE_NAME)
         .withBackendName(backendName)
         .withIsHidden(true)
         .withRecordLabelFormat("%s")
         .withRecordLabelFields("id")
         .withPrimaryKeyField("id")
         .withUniqueKey(new UniqueKey(UserInactivitySupport.SESSION_UUID_FIELD))
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withIsEditable(false))
         .withField(new QFieldMetaData("createDate", QFieldType.DATE_TIME).withIsEditable(false))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withIsEditable(false))
         .withField(new QFieldMetaData(UserInactivitySupport.SESSION_UUID_FIELD, QFieldType.STRING).withMaxLength(40).withIsEditable(false).withIsHidden(true))
         .withField(new QFieldMetaData(UserInactivitySupport.LAST_USER_ACTIVITY_FIELD, QFieldType.DATE_TIME).withIsEditable(false))
         .withAuditRules(new QAuditRules().withAuditLevel(AuditLevel.NONE))
         .withPermissionRules(new QPermissionRules()
            .withLevel(PermissionLevel.HAS_ACCESS_PERMISSION)
            .withPermissionBaseName(NO_ACCESS_PERMISSION_BASE_NAME)
            .withDenyBehavior(DenyBehavior.HIDDEN)));
   }

}
