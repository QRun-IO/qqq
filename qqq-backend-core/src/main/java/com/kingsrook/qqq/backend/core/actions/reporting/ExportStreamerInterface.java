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

package com.kingsrook.qqq.backend.core.actions.reporting;


import java.util.List;
import java.util.Map;
import com.kingsrook.qqq.backend.core.exceptions.QReportingException;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ExportInput;
import com.kingsrook.qqq.backend.core.model.actions.reporting.ReportDestination;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportView;


/*******************************************************************************
 ** Interface for various export formats to implement.
 *******************************************************************************/
public interface ExportStreamerInterface extends AutoCloseable
{

   /*******************************************************************************
    ** Called once, before any sheets are actually being produced.
    *******************************************************************************/
   default void preRun(ReportDestination reportDestination, List<QReportView> views) throws QReportingException
   {
      // noop in base class
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default void setDisplayFormats(Map<String, String> displayFormats)
   {
      // noop in base class
   }

   /***************************************************************************
    **
    ***************************************************************************/
   default void setExportStyleCustomizer(ExportStyleCustomizerInterface exportStyleCustomizer)
   {
      // noop in base class
   }

   /*******************************************************************************
    ** Called once per sheet, before any rows are available.  Meant to write a
    ** header, for example.
    **
    ** If multiple sheets are being created, there is no separate end-sheet call.
    ** Rather, a new one will just get started...
    *******************************************************************************/
   void start(ExportInput exportInput, List<QFieldMetaData> fields, String label, QReportView view) throws QReportingException;

   /*******************************************************************************
    ** Called as records flow into the pipe.
    ******************************************************************************/
   void addRecords(List<QRecord> recordList) throws QReportingException;

   /*******************************************************************************
    **
    *******************************************************************************/
   default void addTotalsRow(QRecord record) throws QReportingException
   {
      addRecords(List.of(record));
   }

   /*******************************************************************************
    ** Called after all sheets are complete.  Meant to do a final write, or close
    ** resources, for example.
    *******************************************************************************/
   void finish() throws QReportingException;



   /*******************************************************************************
    ** Release any resources the streamer holds.  Called once, after the export
    ** completes - whether it succeeded (after finish) or failed (at any point
    ** after the streamer was created, including before or instead of finish).
    ** Implementations must tolerate being called without finish having run, and
    ** must not close the report destination's output stream (the caller owns it,
    ** e.g., so a failed report is never published to storage).  Errors here do not
    ** replace an export's own (primary) error.
    *******************************************************************************/
   @Override
   default void close() throws QReportingException
   {
      // noop in base class
   }

}
