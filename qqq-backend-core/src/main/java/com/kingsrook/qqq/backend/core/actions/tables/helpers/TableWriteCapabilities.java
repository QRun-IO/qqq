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


import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.AbstractTableActionInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** A table says, with its insert, update and delete capabilities, what may be
 ** done to its records.  A person's write (an input whose source is
 ** QInputSource.USER, which every route sets for a person's request) is held
 ** to that here, in the write actions, so that it holds on every route.
 **
 ** A write made by the system (the default input source) is not checked: a
 ** table without a capability is still written by the code that owns it.
 **
 ** The actions check the write a caller asks for.  Records written along with
 ** it (associated records sent with their parent, and the records a delete
 ** takes with it) belong to that write and are not checked again against
 ** their own tables.
 *******************************************************************************/
public final class TableWriteCapabilities
{

   /*******************************************************************************
    ** private constructor - static utility class.
    *******************************************************************************/
   private TableWriteCapabilities()
   {
   }



   /*******************************************************************************
    ** Refuse a person's write of a table that lacks any of the capabilities.
    ** Nothing has been read or written when this throws.  An unknown table is
    ** left to the action, which reports it.
    *******************************************************************************/
   public static void checkThrowing(AbstractTableActionInput input, Capability... capabilities) throws QPermissionDeniedException
   {
      if(input == null || input.getInputSource() != QInputSource.USER || !StringUtils.hasContent(input.getTableName()))
      {
         return;
      }

      QInstance instance = QContext.getQInstance();
      if(instance == null)
      {
         return;
      }

      QTableMetaData table = input.getTable();
      if(table == null)
      {
         return;
      }

      QBackendMetaData backend = instance.getBackend(table.getBackendName());
      for(Capability capability : capabilities)
      {
         if(!table.isCapabilityEnabled(backend, capability))
         {
            throw (new QPermissionDeniedException(message(table, capability)));
         }
      }
   }



   /*******************************************************************************
    ** What a person is told, by the kind of write that was refused.
    *******************************************************************************/
   private static String message(QTableMetaData table, Capability capability)
   {
      String label = StringUtils.hasContent(table.getLabel()) ? table.getLabel() : table.getName();
      return (switch(capability)
      {
         case TABLE_INSERT -> "Records cannot be added to " + label + ".";
         case TABLE_DELETE -> "Records of " + label + " cannot be deleted.";
         default -> "Records of " + label + " cannot be changed.";
      });
   }

}
