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

package com.kingsrook.qqq.backend.core.model.actions.tables;


/*******************************************************************************
 ** QQQ standard input sources -- the system, or users.
 *******************************************************************************/
public enum QInputSource implements InputSource
{
   SYSTEM(true),
   USER(true);


   private final boolean shouldValidateRequiredFields;



   /*******************************************************************************
    **
    *******************************************************************************/
   QInputSource(boolean shouldValidateRequiredFields)
   {
      this.shouldValidateRequiredFields = shouldValidateRequiredFields;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public boolean shouldValidateRequiredFields()
   {
      return (this.shouldValidateRequiredFields);
   }



   /*******************************************************************************
    ** A write with the source USER is a person's; one with SYSTEM is not.
    *******************************************************************************/
   @Override
   public boolean isAPerson()
   {
      return (this == USER);
   }
}
