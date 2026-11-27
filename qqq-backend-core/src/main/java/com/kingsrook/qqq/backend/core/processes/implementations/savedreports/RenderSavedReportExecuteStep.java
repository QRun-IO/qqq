/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.processes.implementations.savedreports;


import java.io.InputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.actions.messaging.SendMessageAction;
import com.kingsrook.qqq.backend.core.actions.permissions.PermissionsHelper;
import com.kingsrook.qqq.backend.core.actions.permissions.TablePermissionSubType;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.actions.processes.ProcessFileDownload;
import com.kingsrook.qqq.backend.core.actions.reporting.GenerateReportAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.StorageAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.messaging.Content;
import com.kingsrook.qqq.backend.core.model.actions.messaging.MultiParty;
import com.kingsrook.qqq.backend.core.model.actions.messaging.Party;
import com.kingsrook.qqq.backend.core.model.actions.messaging.SendMessageInput;
import com.kingsrook.qqq.backend.core.model.actions.messaging.email.EmailContentRole;
import com.kingsrook.qqq.backend.core.model.actions.messaging.email.EmailPartyRole;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormat;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportFormatPossibleValueEnum;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.storage.StorageInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportDataSource;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.savedreports.RenderedReport;
import com.kingsrook.qqq.backend.core.model.savedreports.RenderedReportStatus;
import com.kingsrook.qqq.backend.core.model.savedreports.SavedReport;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.ExceptionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import com.kingsrook.qqq.backend.core.utils.ValidationUtils;
import org.apache.commons.io.output.CloseShieldOutputStream;
import org.jsoup.nodes.Element;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Process step to actually execute rendering a saved report.
 *******************************************************************************/
public class RenderSavedReportExecuteStep implements BackendStep
{
   private static final QLogger LOG = QLogger.getLogger(RenderSavedReportExecuteStep.class);



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void run(RunBackendStepInput runBackendStepInput, RunBackendStepOutput runBackendStepOutput) throws QException
   {
      QRecord renderedReportRecord = null;

      try
      {
         ////////////////////////////////
         // read inputs, set up params //
         ////////////////////////////////
         String       sesProviderName     = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.SES_PROVIDER_NAME);
         String       fromEmailAddress    = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FROM_EMAIL_ADDRESS);
         String       replyToEmailAddress = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.REPLY_TO_EMAIL_ADDRESS);
         String       storageTableName    = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FIELD_NAME_STORAGE_TABLE_NAME);
         ReportFormat reportFormat        = ReportFormat.fromString(runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FIELD_NAME_REPORT_FORMAT));
         String       sendToEmailAddress  = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FIELD_NAME_EMAIL_ADDRESS);
         String       emailSubject        = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FIELD_NAME_EMAIL_SUBJECT);
         SavedReport  savedReport         = new SavedReport(runBackendStepInput.getRecords().get(0));

         String downloadFileBaseName = getDownloadFileBaseName(runBackendStepInput, savedReport);
         String storageReference     = runBackendStepInput.getValueString(RenderSavedReportMetaDataProducer.FIELD_NAME_STORAGE_REFERENCE);
         if(!StringUtils.hasContent(storageReference))
         {
            storageReference = LocalDate.now() + "/" + LocalTime.now().toString().replaceAll(":", "").replaceFirst("\\..*", "") + "/" + UUID.randomUUID() + "/" + downloadFileBaseName + "." + reportFormat.getExtension();
         }

         //////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // if sending an email (or emails), validate the addresses before doing anything so user gets error and can fix //
         //////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         List<String> toEmailAddressList = new ArrayList<>();
         if(StringUtils.hasContent(sendToEmailAddress))
         {
            toEmailAddressList = ValidationUtils.parseAndValidateEmailAddresses(sendToEmailAddress);
         }

         StorageAction storageAction = new StorageAction();
         StorageInput  storageInput  = new StorageInput(storageTableName).withReference(storageReference);

         LOG.info("Starting to render a report", logPair("savedReportId", savedReport.getId()), logPair("tableName", savedReport.getTableName()), logPair("storageReference", storageReference));
         runBackendStepInput.getAsyncJobCallback().updateStatus("Generating Report");

         ////////////////////////////////////////////////////////////////////////////////////////////
         // convert the report record to report meta-data, which the GenerateReportAction works on //
         // - and make sure the caller may read every table it reads: the report runs its queries  //
         // trusted, and a saved report's table and joins are whatever its author chose            //
         ////////////////////////////////////////////////////////////////////////////////////////////
         QReportMetaData reportMetaData = new SavedReportToReportMetaDataAdapter().adapt(savedReport, reportFormat);
         checkTableReadPermissions(reportMetaData);

         //////////////////////////////////////////////////////////////////
         // insert a rendered-report record indicating that it's running //
         //////////////////////////////////////////////////////////////////
         QRecord insertedRenderedReport = new InsertAction().execute(new InsertInput(RenderedReport.TABLE_NAME).withRecordEntity(new RenderedReport()
            .withSavedReportId(savedReport.getId())
            .withStartTime(Instant.now())
            // todo .withJobUuid(runBackendStepInput.get)
            .withRenderedReportStatusId(RenderedReportStatus.RUNNING.getId())
            .withReportFormat(ReportFormatPossibleValueEnum.valueOf(reportFormat.name()).getPossibleValueId())
         )).getRecords().get(0);
         requireSuccessfulHistoryRecord(insertedRenderedReport, "inserting");
         renderedReportRecord = insertedRenderedReport;
         runBackendStepOutput.addValue("renderedReportId", renderedReportRecord.getValue("id"));

         /////////////////////////////////////
         // setup & run the generate action //
         /////////////////////////////////////
         ReportInput reportInput = new ReportInput();
         reportInput.setAsyncJobCallback(runBackendStepInput.getAsyncJobCallback());
         reportInput.setReportMetaData(reportMetaData);
         reportInput.setReportDestination(new ReportDestination()
            .withReportFormat(reportFormat));

         //////////////////////////////////////////////////////////
         // todo variable-values                                 //
         // actually, looks like they're coming in right here... //
         //////////////////////////////////////////////////////////
         Map<String, Serializable> values = runBackendStepInput.getValues();
         reportInput.setInputValues(values);

         ReportOutput reportOutput = generateAndStoreReport(reportInput, storageInput);


         ///////////////////////////////////
         // update record to show success //
         ///////////////////////////////////
         requireSuccessfulHistoryRecord(new UpdateAction().execute(new UpdateInput(RenderedReport.TABLE_NAME).withRecord(new QRecord()
            .withValue("id", renderedReportRecord.getValue("id"))
            .withValue("resultPath", storageReference)
            .withValue("renderedReportStatusId", RenderedReportStatus.COMPLETE.getPossibleValueId())
            .withValue("endTime", Instant.now())
            .withValue("rowCount", reportOutput.getTotalRecordCount())
         )).getRecords().get(0), "completing");

         String downloadFileName = downloadFileBaseName + "." + reportFormat.getExtension();
         ProcessFileDownload.registerStorage(storageInput);
         runBackendStepOutput.addValue("downloadFileName", downloadFileName);
         runBackendStepOutput.addValue("storageTableName", storageTableName);
         runBackendStepOutput.addValue("storageReference", storageReference);
         LOG.info("Completed rendering a report", logPair("savedReportId", savedReport.getId()), logPair("tableName", savedReport.getTableName()), logPair("storageReference", storageReference), logPair("rowCount", reportOutput.getTotalRecordCount()));

         if(!toEmailAddressList.isEmpty())
         {
            ///////////////////////////////////////////
            // error if no from address was provided //
            ///////////////////////////////////////////
            if(!StringUtils.hasContent(fromEmailAddress))
            {
               String message = "Could not send an email because no from email address was provided.";
               LOG.error(message);
               throw (new QException(message));
            }

            if(!StringUtils.hasContent(sesProviderName) || QContext.getQInstance().getMessagingProvider(sesProviderName) == null)
            {
               throw new QException("No messaging provider is configured for report delivery.");
            }

            ///////////////////////////////////////////////////////////
            // since sending email, make s3 file publicly accessible //
            ///////////////////////////////////////////////////////////

            storageAction.makePublic(storageInput);

            ////////////////////////////////////////////////
            // add multiparty in case multiple recipients //
            ////////////////////////////////////////////////
            MultiParty recipients = new MultiParty();
            for(String toAddress : toEmailAddressList)
            {
               recipients.addParty(new Party().withAddress(toAddress).withRole(EmailPartyRole.TO));
            }

            ///////////////
            // add froms //
            ///////////////
            MultiParty froms = new MultiParty();
            froms.addParty(new Party().withAddress(fromEmailAddress).withRole(EmailPartyRole.FROM));
            if(StringUtils.hasContent(replyToEmailAddress))
            {
               froms.addParty(new Party().withAddress(replyToEmailAddress).withRole(EmailPartyRole.REPLY_TO));
            }

            String downloadURL = storageAction.getDownloadURL(storageInput);

            new SendMessageAction().execute(new SendMessageInput()
               .withMessagingProviderName(sesProviderName)
               .withTo(recipients)
               .withFrom(froms)
               .withSubject(StringUtils.hasContent(emailSubject) ? emailSubject : downloadFileBaseName)
               .withContent(new Content().withContentRole(EmailContentRole.TEXT).withBody("To download your report, open this URL in your browser: " + downloadURL))
               .withContent(new Content().withContentRole(EmailContentRole.HTML).withBody("Link: " + new Element("a").attr("target", "_blank").attr("href", downloadURL).attr("download", "").text(downloadFileName).outerHtml()))
            );
         }
      }
      catch(Exception e)
      {
         if(renderedReportRecord != null)
         {
            //////////////////////////////////////////////////////////////////////////
            // record the failure in the history - but an error doing so must not   //
            // replace the report's own (primary) error:  keep it as suppressed.    //
            //////////////////////////////////////////////////////////////////////////
            try
            {
               requireSuccessfulHistoryRecord(new UpdateAction().execute(new UpdateInput(RenderedReport.TABLE_NAME).withRecord(new QRecord()
                  .withValue("id", renderedReportRecord.getValue("id"))
                  .withValue("renderedReportStatusId", RenderedReportStatus.FAILED.getPossibleValueId())
                  .withValue("endTime", Instant.now())
                  .withValue("errorMessage", ExceptionUtils.concatenateMessagesFromChain(e))
               )).getRecords().get(0), "recording the failure of");
            }
            catch(Exception historyException)
            {
               LOG.warn("Error recording a saved report's failure in its rendered report history", historyException);
               e.addSuppressed(historyException);
            }
         }

         LOG.warn("Error rendering saved report", e);
         if(e instanceof QException qException)
         {
            throw qException;
         }
         throw new QException("Error rendering saved report", e);
      }
   }



   /*******************************************************************************
    ** A rendered-report (history) write that comes back with errors (e.g., from a
    ** table customizer) is a failure - the history must not silently be missing
    ** or wrong while the report claims success.
    *******************************************************************************/
   static void requireSuccessfulHistoryRecord(QRecord record, String action) throws QException
   {
      if(record != null && CollectionUtils.nullSafeHasContents(record.getErrors()))
      {
         throw (new QException("Error " + action + " the rendered report history record: "
            + StringUtils.joinWithCommasAndAnd(record.getErrors().stream().map(error -> error.getMessage()).toList())));
      }
   }



   /*******************************************************************************
    ** The session must have READ on each data source's table, and on the tables
    ** its joins (explicit, or implied by its filter) read.
    *******************************************************************************/
   static void checkTableReadPermissions(QReportMetaData reportMetaData) throws QException
   {
      for(QReportDataSource dataSource : CollectionUtils.nonNullList(reportMetaData.getDataSources()))
      {
         if(StringUtils.hasContent(dataSource.getSourceTable()))
         {
            QueryInput permissionInput = new QueryInput(dataSource.getSourceTable());
            PermissionsHelper.checkTablePermissionThrowing(permissionInput, TablePermissionSubType.READ);
            PermissionsHelper.checkJoinedTableReadPermissions(permissionInput, dataSource.getQueryJoins(), dataSource.getQueryFilter());
         }
      }
   }



   /*******************************************************************************
    ** Stream into storage; close before deleting a failed output, and preserve
    ** the original exception if cleanup also fails.
    *******************************************************************************/
   private ReportOutput generateAndStoreReport(ReportInput reportInput, StorageInput storageInput) throws Exception
   {
      ///////////////////////////////////////////////////////////////////////////
      // stream into a staging object in the same storage table, and copy it  //
      // over the final reference only when the render succeeded: a failure   //
      // never touches an existing archive object (no local temp file).       //
      ///////////////////////////////////////////////////////////////////////////
      StorageInput staging = new StorageInput(storageInput.getTableName())
         .withReference(storageInput.getReference() + ".partial-" + UUID.randomUUID())
         .withContentType(storageInput.getContentType());
      ReportOutput reportOutput;
      try
      {
         try(OutputStream output = new StorageAction().createOutputStream(staging))
         {
            // The step owns closing storage, even when the report generator closes its destination.
            reportInput.getReportDestination().setReportOutputStream(CloseShieldOutputStream.wrap(output));
            reportOutput = new GenerateReportAction().execute(reportInput);
         }

         try(InputStream input = new StorageAction().getInputStream(staging); OutputStream output = new StorageAction().createOutputStream(storageInput))
         {
            input.transferTo(output);
         }
      }
      catch(Exception e)
      {
         try
         {
            new StorageAction().deleteObject(staging);
         }
         catch(Exception cleanupException)
         {
            e.addSuppressed(cleanupException);
            LOG.warn("Could not delete the staged report output", cleanupException, logPair("storageReference", staging.getReference()));
         }
         throw e;
      }

      try
      {
         new StorageAction().deleteObject(staging);
      }
      catch(Exception cleanupException)
      {
         LOG.warn("Could not delete the staged report output", cleanupException, logPair("storageReference", staging.getReference()));
      }
      return reportOutput;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static String getDownloadFileBaseName(RunBackendStepInput runBackendStepInput, SavedReport report)
   {
      DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm").withZone(ZoneId.systemDefault());
      String            datePart  = formatter.format(Instant.now());

      String downloadFileBaseName = runBackendStepInput.getValueString("downloadFileBaseName");
      if(!StringUtils.hasContent(downloadFileBaseName))
      {
         downloadFileBaseName = report.getLabel();
      }

      //////////////////////////////////////////////////
      // these chars have caused issues, so, disallow //
      //////////////////////////////////////////////////
      downloadFileBaseName = downloadFileBaseName.replaceAll("/", "-").replaceAll(",", "_");

      return (downloadFileBaseName + " - " + datePart);
   }
}
