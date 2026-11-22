/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.model.actions.tables.insert;


import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.ActionFlag;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.data.QRecordEntity;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** Input data for the Insert action
 **
 *******************************************************************************/
public class InsertInput extends AbstractTableActionInput
{
   private QBackendTransaction transaction;
   private List<QRecord>       records;

   private boolean skipUniqueKeyCheck = false;

   /*******************************************************************************
    ** For inserts whose row-level errors are an expected outcome (for example a
    ** losing writer in a race on a unique key), so InsertAction need not log them.
    ** The errors are still returned on the records.
    *******************************************************************************/
   private boolean quietRecordErrors = false;

   private boolean dryRun = false;

   /*******************************************************************************
    ** For trusted system writes of derived values (counters, denormalized totals)
    ** that are not business events. Required integrity listeners still run.
    ** Record locks, field security, validation and permissions are unchanged.
    *******************************************************************************/
   private boolean omitRecordChangeEvents = false;

   private boolean omitDmlAudit = false;
   private String  auditContext = null;

   private Set<ActionFlag> flags;

   private Set<String> serverDecidedFields;



   /*******************************************************************************
    **
    *******************************************************************************/
   public InsertInput()
   {
   }



   /*******************************************************************************
    ** Constructor
    **
    *******************************************************************************/
   public InsertInput(String tableName)
   {
      setTableName(tableName);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public InsertInput withTableName(String tableName)
   {
      super.withTableName(tableName);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public InsertInput withRecord(QRecord record)
   {
      if(records == null)
      {
         records = new ArrayList<>();
      }

      records.add(record);

      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public InsertInput withRecordEntity(QRecordEntity recordEntity)
   {
      return (withRecord(recordEntity.toQRecord()));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public InsertInput withRecordEntities(List<? extends QRecordEntity> recordEntityList)
   {
      for(QRecordEntity recordEntity : CollectionUtils.nonNullList(recordEntityList))
      {
         withRecordEntity(recordEntity);
      }

      return (this);
   }



   /*******************************************************************************
    ** Getter for transaction
    **
    *******************************************************************************/
   public QBackendTransaction getTransaction()
   {
      return transaction;
   }



   /*******************************************************************************
    ** Setter for transaction
    **
    *******************************************************************************/
   public void setTransaction(QBackendTransaction transaction)
   {
      this.transaction = transaction;
   }



   /*******************************************************************************
    ** Fluent setter for transaction
    **
    *******************************************************************************/
   public InsertInput withTransaction(QBackendTransaction transaction)
   {
      this.transaction = transaction;
      return (this);
   }



   /*******************************************************************************
    ** Getter for records
    **
    *******************************************************************************/
   public List<QRecord> getRecords()
   {
      return records;
   }



   /*******************************************************************************
    ** Setter for records
    **
    *******************************************************************************/
   public void setRecords(List<QRecord> records)
   {
      this.records = records;
   }



   /*******************************************************************************
    ** Getter for skipUniqueKeyCheck
    **
    *******************************************************************************/
   public boolean getSkipUniqueKeyCheck()
   {
      return skipUniqueKeyCheck;
   }



   /*******************************************************************************
    ** Setter for skipUniqueKeyCheck
    **
    *******************************************************************************/
   public void setSkipUniqueKeyCheck(boolean skipUniqueKeyCheck)
   {
      this.skipUniqueKeyCheck = skipUniqueKeyCheck;
   }



   /*******************************************************************************
    ** Getter for quietRecordErrors
    *******************************************************************************/
   public boolean getQuietRecordErrors()
   {
      return (quietRecordErrors);
   }



   /*******************************************************************************
    ** Setter for quietRecordErrors
    *******************************************************************************/
   public void setQuietRecordErrors(boolean quietRecordErrors)
   {
      this.quietRecordErrors = quietRecordErrors;
   }



   /*******************************************************************************
    ** Fluent setter for quietRecordErrors
    *******************************************************************************/
   public InsertInput withQuietRecordErrors(boolean quietRecordErrors)
   {
      this.quietRecordErrors = quietRecordErrors;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for skipUniqueKeyCheck
    **
    *******************************************************************************/
   public InsertInput withSkipUniqueKeyCheck(boolean skipUniqueKeyCheck)
   {
      this.skipUniqueKeyCheck = skipUniqueKeyCheck;
      return (this);
   }



   /*******************************************************************************
    ** Getter for omitRecordChangeEvents
    *******************************************************************************/
   public boolean getOmitRecordChangeEvents()
   {
      return (this.omitRecordChangeEvents);
   }



   /*******************************************************************************
    ** Setter for omitRecordChangeEvents
    *******************************************************************************/
   public void setOmitRecordChangeEvents(boolean omitRecordChangeEvents)
   {
      this.omitRecordChangeEvents = omitRecordChangeEvents;
   }



   /*******************************************************************************
    ** Fluent setter for omitRecordChangeEvents
    *******************************************************************************/
   public InsertInput withOmitRecordChangeEvents(boolean omitRecordChangeEvents)
   {
      this.omitRecordChangeEvents = omitRecordChangeEvents;
      return (this);
   }



   /*******************************************************************************
    ** Getter for omitDmlAudit
    *******************************************************************************/
   public boolean getOmitDmlAudit()
   {
      return (this.omitDmlAudit);
   }



   /*******************************************************************************
    ** Setter for omitDmlAudit
    *******************************************************************************/
   public void setOmitDmlAudit(boolean omitDmlAudit)
   {
      this.omitDmlAudit = omitDmlAudit;
   }



   /*******************************************************************************
    ** Fluent setter for omitDmlAudit
    *******************************************************************************/
   public InsertInput withOmitDmlAudit(boolean omitDmlAudit)
   {
      this.omitDmlAudit = omitDmlAudit;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for records
    *******************************************************************************/
   public InsertInput withRecords(List<QRecord> records)
   {
      this.records = records;
      return (this);
   }




   /*******************************************************************************
    ** Fluent setter for inputSource
    *******************************************************************************/
   public InsertInput withInputSource(InputSource inputSource)
   {
      setInputSource(inputSource);
      return (this);
   }



   /*******************************************************************************
    ** Getter for auditContext
    *******************************************************************************/
   public String getAuditContext()
   {
      return (this.auditContext);
   }



   /*******************************************************************************
    ** Setter for auditContext
    *******************************************************************************/
   public void setAuditContext(String auditContext)
   {
      this.auditContext = auditContext;
   }



   /*******************************************************************************
    ** Fluent setter for auditContext
    *******************************************************************************/
   public InsertInput withAuditContext(String auditContext)
   {
      this.auditContext = auditContext;
      return (this);
   }



   /*******************************************************************************
    ** Getter for flags
    *******************************************************************************/
   public Set<ActionFlag> getFlags()
   {
      return (this.flags);
   }



   /*******************************************************************************
    ** Setter for flags
    *******************************************************************************/
   public void setFlags(Set<ActionFlag> flags)
   {
      this.flags = flags;
   }



   /*******************************************************************************
    ** Fluent setter for flags
    *******************************************************************************/
   public InsertInput withFlags(Set<ActionFlag> flags)
   {
      this.flags = flags;
      return (this);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public InsertInput withFlag(ActionFlag flag)
   {
      if(this.flags == null)
      {
         this.flags = new HashSet<>();
      }
      this.flags.add(flag);
      return (this);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   public boolean hasFlag(ActionFlag flag)
   {
      if(this.flags == null)
      {
         return (false);
      }

      return (this.flags.contains(flag));
   }


   /*******************************************************************************
    ** Getter for dryRun - if true, run the pre-insert customizers (with isPreview=true) and all validations
    ** (required fields, unique keys, record security locks, field security locks and
    ** permissions if enforced) but do NOT store anything: no backend insert, no
    ** associations, audits, record change listeners or post-insert customizers.  The
    ** output records are the would-be inserted records (without generated keys),
    ** carrying any errors/warnings.
    *******************************************************************************/
   public boolean getDryRun()
   {
      return (this.dryRun);
   }



   /*******************************************************************************
    ** Setter for dryRun - see getDryRun.
    *******************************************************************************/
   public void setDryRun(boolean dryRun)
   {
      this.dryRun = dryRun;
   }



   /*******************************************************************************
    ** Fluent setter for dryRun - see getDryRun.
    *******************************************************************************/
   public InsertInput withDryRun(boolean dryRun)
   {
      this.dryRun = dryRun;
      return (this);
   }


   /*******************************************************************************
    ** Getter for serverDecidedFields - the names of the fields whose values, in
    ** this input's records, were decided by the code that makes this write and
    ** not sent by the person it is made for.  A person's write does not set a
    ** field that is not editable (NonEditableFields); a field named here is not
    ** held to that.  Code that writes for a person names here exactly the fields
    ** it filled in itself.
    *******************************************************************************/
   public Set<String> getServerDecidedFields()
   {
      return (this.serverDecidedFields);
   }



   /*******************************************************************************
    ** Setter for serverDecidedFields - see getServerDecidedFields.
    *******************************************************************************/
   public void setServerDecidedFields(Set<String> serverDecidedFields)
   {
      this.serverDecidedFields = serverDecidedFields;
   }



   /*******************************************************************************
    ** Fluent setter for serverDecidedFields - see getServerDecidedFields.
    *******************************************************************************/
   public InsertInput withServerDecidedFields(Set<String> serverDecidedFields)
   {
      this.serverDecidedFields = serverDecidedFields;
      return (this);
   }

}
