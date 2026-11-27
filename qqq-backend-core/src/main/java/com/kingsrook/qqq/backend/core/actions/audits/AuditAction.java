/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.audits;


import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import com.kingsrook.qqq.backend.core.actions.AbstractQActionFunction;
import com.kingsrook.qqq.backend.core.actions.customizers.QCodeLoader;
import com.kingsrook.qqq.backend.core.actions.permissions.CorePermissionEnforcer;
import com.kingsrook.qqq.backend.core.actions.tables.GetAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.context.RequestIds;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditInput;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditOutput;
import com.kingsrook.qqq.backend.core.model.actions.audits.AuditSingleInput;
import com.kingsrook.qqq.backend.core.model.actions.audits.ProcessedAuditHandlerInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.get.GetOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertOutput;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLockFilters;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QUser;
import com.kingsrook.qqq.backend.core.serviceidentity.ServiceIdentities;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.Pair;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Insert 1 or more audits (and optionally their children, auditDetails)
 **
 ** Takes care of managing the foreign key tables (auditTable, auditUser).
 **
 ** Enforces that security key values are provided, if the table has any.  Note that
 ** might mean a null is given for a particular key, but at least the key must be present.
 *******************************************************************************/
public class AuditAction extends AbstractQActionFunction<AuditInput, AuditOutput>
{
   private static final QLogger LOG = QLogger.getLogger(AuditAction.class);

   private Map<Pair<String, String>, Integer> cachedFetches = new HashMap<>();

   private static boolean warnedAboutAuditMissingTables = false;

   private static AuditActionCustomizerInterface defaultAuditActionCustomizerInterface = new AuditActionCustomizerInterface() {};


   /*******************************************************************************
    ** Execute to insert 1 audit, with no details (child records)
    *******************************************************************************/
   public static void execute(String tableName, Serializable recordId, Map<String, Serializable> securityKeyValues, String message)
   {
      execute(tableName, recordId, securityKeyValues, message, null);
   }



   /*******************************************************************************
    ** Execute to insert 1 audit, with a list of detail child records provided as just string messages
    *******************************************************************************/
   public static void executeWithStringDetails(String tableName, Serializable recordId, Map<String, Serializable> securityKeyValues, String message, List<String> detailMessages)
   {
      List<QRecord> detailRecords = null;
      if(CollectionUtils.nullSafeHasContents(detailMessages))
      {
         detailRecords = detailMessages.stream().map(m -> new QRecord().withValue("message", m)).toList();
      }
      execute(tableName, recordId, securityKeyValues, message, detailRecords);
   }



   /*******************************************************************************
    ** Execute to insert 1 audit, with a list of detail child records
    *******************************************************************************/
   public static void execute(String tableName, Serializable recordId, Map<String, Serializable> securityKeyValues, String message, List<QRecord> details)
   {
      new AuditAction().execute(new AuditInput().withAuditSingleInput(new AuditSingleInput()
         .withAuditTableName(tableName)
         .withRecordId(recordId)
         .withSecurityKeyValues(securityKeyValues)
         .withMessage(message)
         .withDetails(details)
      ));
   }



   /*******************************************************************************
    ** Simple overload that internally figures out primary key and security key values
    **
    ** Be aware - if the record doesn't have its security key values set (say it's a
    ** partial record as part of an update), then those values won't be in the
    ** security key map...  This should probably be considered a bug.
    *******************************************************************************/
   public static void appendToInput(AuditInput auditInput, QTableMetaData table, QRecord record, String auditMessage)
   {
      appendToInput(auditInput, table.getName(), record.getValue(table.getPrimaryKeyField()), getRecordSecurityKeyValues(table, record, Optional.empty()), auditMessage);
   }



   /*******************************************************************************
    ** Add 1 auditSingleInput to an AuditInput object - with no details (child records).
    *******************************************************************************/
   public static void appendToInput(AuditInput auditInput, String tableName, Serializable recordId, Map<String, Serializable> securityKeyValues, String message)
   {
      appendToInput(auditInput, tableName, recordId, securityKeyValues, message, null);
   }



   /*******************************************************************************
    ** Add 1 auditSingleInput to an AuditInput object - with a list of details (child records).
    *******************************************************************************/
   public static AuditInput appendToInput(AuditInput auditInput, String tableName, Serializable recordId, Map<String, Serializable> securityKeyValues, String message, List<QRecord> details)
   {
      if(auditInput == null)
      {
         auditInput = new AuditInput();
      }

      return auditInput.withAuditSingleInput(new AuditSingleInput()
         .withAuditTableName(tableName)
         .withRecordId(recordId)
         .withSecurityKeyValues(securityKeyValues)
         .withMessage(message)
         .withDetails(details)
      );
   }



   /*******************************************************************************
    ** For a given record, from a given table, build a map of the record's security
    ** key values.
    **
    ** If, in case, the record has null value(s), and the oldRecord is given (e.g.,
    ** for the case of an update, where the record may not have all fields set, and
    ** oldRecord should be known for doing field-diffs), then try to get the value(s)
    ** from oldRecord.
    **
    ** Currently, will leave values null if they aren't found after that.
    **
    ** An alternative could be to re-fetch the record from its source if needed...
    *******************************************************************************/
   public static Map<String, Serializable> getRecordSecurityKeyValues(QTableMetaData table, QRecord record, Optional<QRecord> oldRecord)
   {
      Map<String, Serializable> securityKeyValues = new HashMap<>();
      for(RecordSecurityLock recordSecurityLock : RecordSecurityLockFilters.filterForReadLocks(CollectionUtils.nonNullList(table.getRecordSecurityLocks())))
      {
         getRecordSecurityKeyValues(table, record, oldRecord, recordSecurityLock, securityKeyValues);
      }
      return securityKeyValues;
   }



   /***************************************************************************
    ** recursive implementation of getRecordSecurityKeyValues, for dealing with
    ** multi-locks
    ***************************************************************************/
   private static void getRecordSecurityKeyValues(QTableMetaData table, QRecord record, Optional<QRecord> oldRecord, RecordSecurityLock recordSecurityLock, Map<String, Serializable> securityKeyValues)
   {
      //////////////////////////////////////////////////////
      // special case with recursive call for multi-locks //
      //////////////////////////////////////////////////////
      if(recordSecurityLock instanceof MultiRecordSecurityLock multiRecordSecurityLock)
      {
         for(RecordSecurityLock subLock : RecordSecurityLockFilters.filterForReadLocks(CollectionUtils.nonNullList(multiRecordSecurityLock.getLocks())))
         {
            getRecordSecurityKeyValues(table, record, oldRecord, subLock, securityKeyValues);
         }

         return;
      }

      ///////////////////////////////////////////
      // by default, deal with non-multi locks //
      ///////////////////////////////////////////
      Serializable keyValue = record == null ? null : record.getValue(recordSecurityLock.getFieldName());

      if(keyValue == null && oldRecord.isPresent())
      {
         LOG.debug("Table with a securityLock, but value not found in field", logPair("table", table.getName()), logPair("field", recordSecurityLock.getFieldName()));
         keyValue = oldRecord.get().getValue(recordSecurityLock.getFieldName());
      }

      if(keyValue == null)
      {
         LOG.debug("Table with a securityLock, but value not found in field", logPair("table", table.getName()), logPair("field", recordSecurityLock.getFieldName()), logPair("oldRecordIsPresent", oldRecord.isPresent()));
      }

      securityKeyValues.put(recordSecurityLock.getSecurityKeyType(), keyValue);
   }



   /*******************************************************************************
    ** Store audits.  Writing them is the framework's own bookkeeping, done for
    ** whoever made the change - so it runs trusted: the audit tables' permission
    ** rules (audit.read - see SystemTablePermissions) never stop an audit from
    ** being written, even when core permission enforcement is on.
    *******************************************************************************/
   @Override
   public AuditOutput execute(AuditInput input)
   {
      try(CorePermissionEnforcer.AuthorizedScope ignored = CorePermissionEnforcer.openAuthorizedScope())
      {
         return (executeTrusted(input));
      }
   }



   /*******************************************************************************
    ** The audit writing itself, inside an authorized scope.
    *******************************************************************************/
   private AuditOutput executeTrusted(AuditInput input)
   {
      AuditOutput auditOutput = new AuditOutput();

      if(CollectionUtils.nullSafeHasContents(input.getAuditSingleInputList()))
      {
         if(QContext.getQInstance().getTable("audit") == null)
         {
            if(!warnedAboutAuditMissingTables)
            {
               warnedAboutAuditMissingTables = true;
               LOG.info("Audit table not found, so won't be able to store audit records...");
            }
            for(AuditSingleInput auditSingleInput : CollectionUtils.nonNullList(input.getAuditSingleInputList()))
            {
               LOG.info("audit",
                  logPair("tableName", auditSingleInput.getAuditTableName()),
                  logPair("recordId", auditSingleInput.getRecordId()),
                  logPair("userName", auditSingleInput.getAuditUserName()),
                  logPair("details", auditSingleInput.getDetails()),
                  logPair("message", auditSingleInput.getMessage()));
            }
            return (auditOutput);
         }

         try
         {
            List<QRecord> auditRecords = new ArrayList<>();

            AuditActionCustomizerInterface auditActionCustomizer = getAuditActionCustomizer();

            for(AuditSingleInput auditSingleInput : CollectionUtils.nonNullList(input.getAuditSingleInputList()))
            {
               ///////////////////////////////////////////////////
               // allow customizer a chance to adjust the input //
               ///////////////////////////////////////////////////
               auditActionCustomizer.customizeInput(auditSingleInput);

               /////////////////////////////////////////
               // validate table is known in instance //
               /////////////////////////////////////////
               QTableMetaData table = QContext.getQInstance().getTable(auditSingleInput.getAuditTableName());
               if(table == null)
               {
                  throw (new QException("Requested audit for an unrecognized table name: " + auditSingleInput.getAuditTableName()));
               }

               ///////////////////////////////////////////////////////
               // validate security keys on the table are given     //
               // originally, this case threw...                    //
               // but i think it's better to record the audit, just //
               // missing its security key value, then to fail...   //
               // but, maybe should be configurable, etc...         //
               ///////////////////////////////////////////////////////
               if(!validateSecurityKeys(auditSingleInput, table))
               {
                  LOG.debug("Missing securityKeyValue in audit request", logPair("table", auditSingleInput.getAuditTableName()), logPair("auditMessage", auditSingleInput.getMessage()), logPair("recordId", auditSingleInput.getRecordId()));
               }

               ////////////////////////////////////////////////
               // map names to ids and handle default values //
               ////////////////////////////////////////////////
               Integer auditTableId = getIdForName("auditTable", auditSingleInput.getAuditTableName());
               Integer auditUserId  = getIdForName("auditUser", Objects.requireNonNullElse(auditSingleInput.getAuditUserName(), getSessionUserName()));
               Instant timestamp    = Objects.requireNonNullElse(auditSingleInput.getTimestamp(), Instant.now());

               //////////////////
               // build record //
               //////////////////
               QRecord record = new QRecord()
                  .withValue("auditTableId", auditTableId)
                  .withValue("auditUserId", auditUserId)
                  .withValue("timestamp", timestamp)
                  .withValue("message", auditSingleInput.getMessage())
                  .withValue("recordId", auditSingleInput.getRecordId());

               ///////////////////////////////////////////////////////////////////////////
               // which client made the change (when the audit table has the field) -   //
               // the session's channel, e.g. next-ui or assistant/<turnId>; the actor  //
               // (auditUserId) is always the human user                                //
               ///////////////////////////////////////////////////////////////////////////
               if(auditTableHasClientChannel())
               {
                  String clientChannel = auditSingleInput.getClientChannel() != null ? auditSingleInput.getClientChannel()
                     : (QContext.getQSession() == null ? null : QContext.getQSession().getClientChannel());
                  record.setValue(AuditsMetaDataProvider.FIELD_CLIENT_CHANNEL, clientChannel);
               }

               /////////////////////////////////////////////////////////////////////
               // which middleware request made the change (when the audit table //
               // has the field) - links a request's logs to its data changes.   //
               /////////////////////////////////////////////////////////////////////
               if(auditTableHasField(AuditsMetaDataProvider.FIELD_REQUEST_ID))
               {
                  record.setValue(AuditsMetaDataProvider.FIELD_REQUEST_ID, RequestIds.current());
               }

               if(auditSingleInput.getSecurityKeyValues() != null)
               {
                  for(Map.Entry<String, Serializable> entry : auditSingleInput.getSecurityKeyValues().entrySet())
                  {
                     record.setValue(entry.getKey(), entry.getValue());
                  }
               }

               ///////////////////////////////////////////////////////////
               // allow customizer to perform adjustments to the record //
               ///////////////////////////////////////////////////////////
               auditActionCustomizer.customizeRecord(record, auditSingleInput);

               auditRecords.add(record);
            }

            /////////////////////////////
            // do a single bulk insert //
            /////////////////////////////
            InsertInput insertInput = new InsertInput();
            insertInput.setTableName("audit");
            insertInput.setTransaction(input.getTransaction());
            insertInput.setRecords(auditRecords);
            InsertOutput insertOutput = new InsertAction().execute(insertInput);

            //////////////////////////////////////////
            // now look for children (auditDetails) //
            //////////////////////////////////////////
            int           i                  = 0;
            List<QRecord> auditDetailRecords = new ArrayList<>();
            for(AuditSingleInput auditSingleInput : CollectionUtils.nonNullList(input.getAuditSingleInputList()))
            {
               Long auditId = insertOutput.getRecords().get(i++).getValueLong("id");
               if(auditId == null)
               {
                  LOG.warn("Missing an id for inserted audit - so won't be able to store its child details...");
                  continue;
               }

               for(QRecord detail : CollectionUtils.nonNullList(auditSingleInput.getDetails()))
               {
                  auditDetailRecords.add(detail.withValue("auditId", auditId));
               }
            }

            if(!auditDetailRecords.isEmpty())
            {
               insertInput = new InsertInput();
               insertInput.setTableName("auditDetail");
               insertInput.setTransaction(input.getTransaction());
               insertInput.setRecords(auditDetailRecords);
               new InsertAction().execute(insertInput);
            }

            ////////////////////////////////
            // execute processed handlers //
            ////////////////////////////////
            executeProcessedHandlers(input.getAuditSingleInputList());
         }
         catch(Exception e)
         {
            LOG.warn("Error performing an audit", e);
         }
      }

      return (auditOutput);
   }



   /*******************************************************************************
    ** Execute processed audit handlers for the given audit single inputs.
    ** Handlers are grouped by table name since each handler registration
    ** may be for specific tables.
    *******************************************************************************/
   private void executeProcessedHandlers(List<AuditSingleInput> auditSingleInputs)
   {
      if(CollectionUtils.nullSafeIsEmpty(auditSingleInputs))
      {
         return;
      }

      try
      {
         //////////////////////////////////////////////////////////////////////
         // group audit inputs by table name to call handlers appropriately //
         //////////////////////////////////////////////////////////////////////
         Map<String, List<AuditSingleInput>> inputsByTable = new HashMap<>();
         for(AuditSingleInput auditSingleInput : auditSingleInputs)
         {
            inputsByTable.computeIfAbsent(auditSingleInput.getAuditTableName(), k -> new ArrayList<>()).add(auditSingleInput);
         }

         AuditHandlerExecutor executor = new AuditHandlerExecutor();
         Instant              now      = Instant.now();

         for(Map.Entry<String, List<AuditSingleInput>> entry : inputsByTable.entrySet())
         {
            String                  tableName = entry.getKey();
            List<AuditSingleInput>  inputs    = entry.getValue();

            ProcessedAuditHandlerInput handlerInput = new ProcessedAuditHandlerInput()
               .withAuditSingleInputs(inputs)
               .withTimestamp(now)
               .withSession(QContext.getQSession())
               .withSourceType("AuditAction");

            executor.executeProcessedHandlers(tableName, handlerInput);
         }
      }
      catch(Exception e)
      {
         LOG.warn("Error executing processed audit handlers", e);
      }
   }



   /***************************************************************************
    * if the instance has a customizer on it, get an instance - else - return
    * the default no-op implementation.
    ***************************************************************************/
   private AuditActionCustomizerInterface getAuditActionCustomizer()
   {
      QCodeReference customizerCodeReference = QContext.getQInstance().getSupplementalCustomizer(AuditActionCustomizerInterface.CUSTOMIZER_TYPE);
      if(customizerCodeReference == null)
      {
         return defaultAuditActionCustomizerInterface;
      }
      else
      {
         return QCodeLoader.getAdHoc(AuditActionCustomizerInterface.class, customizerCodeReference);
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   static boolean validateSecurityKeys(AuditSingleInput auditSingleInput, QTableMetaData table)
   {
      boolean allAreValid = true;
      for(RecordSecurityLock recordSecurityLock : RecordSecurityLockFilters.filterForReadLocks(CollectionUtils.nonNullList(table.getRecordSecurityLocks())))
      {
         boolean lockIsValid = validateSecurityKeysForLock(auditSingleInput, recordSecurityLock);
         if(!lockIsValid)
         {
            allAreValid = false;
         }
      }

      return (allAreValid);
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private static boolean validateSecurityKeysForLock(AuditSingleInput auditSingleInput, RecordSecurityLock recordSecurityLock)
   {
      if(recordSecurityLock instanceof MultiRecordSecurityLock multiRecordSecurityLock)
      {
         boolean allSubLocksAreValid = true;
         boolean anySubLocksAreValid = false;
         for(RecordSecurityLock lock : RecordSecurityLockFilters.filterForReadLocks(CollectionUtils.nonNullList(multiRecordSecurityLock.getLocks())))
         {
            boolean subLockIsValid = validateSecurityKeysForLock(auditSingleInput, lock);
            if(subLockIsValid)
            {
               anySubLocksAreValid = true;
            }
            else
            {
               allSubLocksAreValid = false;
            }
         }

         if(multiRecordSecurityLock.getOperator().equals(MultiRecordSecurityLock.BooleanOperator.OR))
         {
            return (anySubLocksAreValid);
         }
         else if(multiRecordSecurityLock.getOperator().equals(MultiRecordSecurityLock.BooleanOperator.AND))
         {
            return (allSubLocksAreValid);
         }
      }
      else
      {
         if(auditSingleInput.getSecurityKeyValues() == null || !auditSingleInput.getSecurityKeyValues().containsKey(recordSecurityLock.getSecurityKeyType()))
         {
            return (false);
         }
      }

      return (true);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static String getSessionUserName()
   {
      ///////////////////////////////////////////////////////////////////////
      // service principals: service:{name}, or {user} via service:{name}  //
      ///////////////////////////////////////////////////////////////////////
      String serviceAttribution = ServiceIdentities.attributionName(QContext.getQSession());
      if(serviceAttribution != null)
      {
         return (serviceAttribution);
      }

      QUser user = QContext.getQSession().getUser();
      if(user == null)
      {
         return ("Unknown");
      }
      return (user.getFullName());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private Integer getIdForName(String tableName, String nameValue) throws QException
   {
      Pair<String, String> key = new Pair<>(tableName, nameValue);
      if(!cachedFetches.containsKey(key))
      {

         Integer id = fetchIdFromName(tableName, nameValue);
         if(id != null)
         {
            cachedFetches.put(key, id);
            return id;
         }

         try
         {
            LOG.debug("Inserting " + tableName + " named " + nameValue);
            InsertInput insertInput = new InsertInput();
            insertInput.setTableName(tableName);
            QRecord record = new QRecord().withValue("name", nameValue);

            if(tableName.equals("auditTable"))
            {
               QTableMetaData table = QContext.getQInstance().getTable(nameValue);
               if(table != null)
               {
                  record.setValue("label", table.getLabel());
               }
            }

            insertInput.setRecords(List.of(record));
            InsertOutput insertOutput = new InsertAction().execute(insertInput);
            id = insertOutput.getRecords().get(0).getValueInteger("id");
            if(id != null)
            {
               cachedFetches.put(key, id);
               return id;
            }
         }
         catch(Exception e)
         {
            ////////////////////////////////////////////////////////////////////
            // assume this may mean a dupe-key - so - try another fetch below //
            ////////////////////////////////////////////////////////////////////
            LOG.debug("Caught error inserting " + tableName + " named " + nameValue + " - will try to re-fetch", e);
         }

         id = fetchIdFromName(tableName, nameValue);
         if(id != null)
         {
            cachedFetches.put(key, id);
            return id;
         }

         /////////////
         // give up //
         /////////////
         throw (new QException("Unable to get id for " + tableName + " named " + nameValue));
      }

      return (cachedFetches.get(key));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private Integer fetchIdFromName(String tableName, String nameValue) throws QException
   {
      GetInput getInput = new GetInput();
      getInput.setTableName(tableName);
      getInput.setUniqueKey(Map.of("name", nameValue));
      GetOutput getOutput = new GetAction().execute(getInput);
      if(getOutput.getRecord() != null)
      {
         return (getOutput.getRecord().getValueInteger("id"));
      }

      return (null);
   }



   /*******************************************************************************
    ** Whether the audit table has the clientChannel field
    ** (AuditsMetaDataProvider.withClientChannelField).
    *******************************************************************************/
   private static boolean auditTableHasClientChannel()
   {
      return (auditTableHasField(AuditsMetaDataProvider.FIELD_CLIENT_CHANNEL));
   }



   /*******************************************************************************
    ** Whether the audit table has the named (optional) field.
    *******************************************************************************/
   private static boolean auditTableHasField(String fieldName)
   {
      QTableMetaData auditTable = QContext.getQInstance() == null ? null : QContext.getQInstance().getTable(AuditsMetaDataProvider.TABLE_NAME_AUDIT);
      return (auditTable != null && auditTable.getFields().containsKey(fieldName));
   }
}
