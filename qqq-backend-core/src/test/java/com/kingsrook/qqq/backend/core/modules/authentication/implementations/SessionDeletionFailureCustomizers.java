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


package com.kingsrook.qqq.backend.core.modules.authentication.implementations;


import java.util.List;
import com.kingsrook.qqq.backend.core.actions.customizers.AbstractPreDeleteCustomizer;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.statusmessages.BadInputStatusMessage;


/*******************************************************************************
 ** Pre-delete customizers that make a session deletion fail, used to prove
 ** logout never reports success when the session row survives.
 *******************************************************************************/
public final class SessionDeletionFailureCustomizers
{
   /*******************************************************************************
    ** Not instantiable.
    *******************************************************************************/
   private SessionDeletionFailureCustomizers()
   {
   }



   /*******************************************************************************
    ** Keep every record and report an ordinary record-level deletion error.
    *******************************************************************************/
   public static class RejectDelete extends AbstractPreDeleteCustomizer
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<QRecord> apply(List<QRecord> records)
      {
         records.forEach(record -> record.addError(new BadInputStatusMessage("Synthetic deletion failure")));
         return (records);
      }
   }



   /*******************************************************************************
    ** Fail the whole deletion with a thrown exception.
    *******************************************************************************/
   public static class ThrowingDelete extends AbstractPreDeleteCustomizer
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<QRecord> apply(List<QRecord> records) throws QException
      {
         throw (new QException("Synthetic internal storage failure"));
      }
   }
}
