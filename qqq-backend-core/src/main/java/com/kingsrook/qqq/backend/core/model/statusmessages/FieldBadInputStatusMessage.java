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

package com.kingsrook.qqq.backend.core.model.statusmessages;


/*******************************************************************************
 ** Bad input that is about one field of the record: a client can show the
 ** message by that field.
 *******************************************************************************/
public class FieldBadInputStatusMessage extends BadInputStatusMessage
{
   private final String fieldName;



   /*******************************************************************************
    ** Constructor
    **
    ** @param fieldName the name of the field the message is about
    ** @param message what a person is told
    *******************************************************************************/
   public FieldBadInputStatusMessage(String fieldName, String message)
   {
      super(message);
      this.fieldName = fieldName;
   }



   /*******************************************************************************
    ** Getter for fieldName
    *******************************************************************************/
   public String getFieldName()
   {
      return (this.fieldName);
   }

}
