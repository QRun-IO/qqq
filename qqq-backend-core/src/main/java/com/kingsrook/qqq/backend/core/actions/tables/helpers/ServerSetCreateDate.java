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


import java.util.List;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;


/*******************************************************************************
 ** The date a record was created is set by the server when the record is
 ** inserted, whatever the insert carried for it.  An update left the field as
 ** it was sent, so an update could change it.
 **
 ** A person's update (an input whose source is QInputSource.USER) does not set
 ** a create date that the table says is not editable: what was sent for it is
 ** taken out before a customizer sees the record or it is stored.  It is taken
 ** out, not refused, as the value an insert carries is: a client that sends a
 ** whole record back keeps working.  An update by the system is not touched.
 *******************************************************************************/
public final class ServerSetCreateDate
{

   /*******************************************************************************
    ** private constructor - static utility class.
    *******************************************************************************/
   private ServerSetCreateDate()
   {
   }



   /*******************************************************************************
    ** Take the create date a person sent out of every record of their update.
    *******************************************************************************/
   public static void removeFromAPersonsUpdate(UpdateInput input, QTableMetaData table)
   {
      if(input == null || table == null || input.getInputSource() != QInputSource.USER)
      {
         return;
      }

      List<QRecord> records = input.getRecords();
      if(CollectionUtils.nullSafeIsEmpty(records) || table.getFields() == null)
      {
         return;
      }

      for(QFieldMetaData field : table.getFields().values())
      {
         if(!field.getIsEditable() && field.getBehaviorOnlyIfSet(DynamicDefaultValueBehavior.class) == DynamicDefaultValueBehavior.CREATE_DATE)
         {
            for(QRecord record : records)
            {
               if(record != null)
               {
                  record.removeValue(field.getName());
               }
            }
         }
      }
   }

}
