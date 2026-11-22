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

package com.kingsrook.qqq.middleware.javalin.executors.io;


import java.io.Serializable;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.TableVariant;


/*******************************************************************************
 **
 *******************************************************************************/
public class TableInsertInput extends AbstractMiddlewareInput
{
   private String                    tableName;
   private TableVariant tableVariant;
   private Map<String, Serializable> recordValues;
   private QRecord record;

   private Set<String> serverDecidedFields;



   /*******************************************************************************
    ** Getter for tableName
    **
    *******************************************************************************/
   public String getTableName()
   {
      return tableName;
   }



   /*******************************************************************************
    ** Setter for tableName
    **
    *******************************************************************************/
   public void setTableName(String tableName)
   {
      this.tableName = tableName;
   }



   /*******************************************************************************
    ** Fluent setter for tableName
    **
    *******************************************************************************/
   public TableInsertInput withTableName(String tableName)
   {
      this.tableName = tableName;
      return (this);
   }



   /*******************************************************************************
    ** Getter for recordValues
    **
    *******************************************************************************/
   public Map<String, Serializable> getRecordValues()
   {
      return recordValues;
   }



   /*******************************************************************************
    ** Setter for recordValues
    **
    *******************************************************************************/
   public void setRecordValues(Map<String, Serializable> recordValues)
   {
      this.recordValues = recordValues;
   }



   /*******************************************************************************
    ** Fluent setter for recordValues
    **
    *******************************************************************************/
   public TableInsertInput withRecordValues(Map<String, Serializable> recordValues)
   {
      this.recordValues = recordValues;
      return (this);
   }



   /*******************************************************************************
    ** Getter for record
    *******************************************************************************/
   public QRecord getRecord()
   {
      return (record);
   }



   /*******************************************************************************
    ** Setter for record
    *******************************************************************************/
   public void setRecord(QRecord record)
   {
      this.record = record;
   }



   /*******************************************************************************
    ** Fluent setter for record
    *******************************************************************************/
   public TableInsertInput withRecord(QRecord record)
   {
      this.record = record;
      return (this);
   }



   /*******************************************************************************
    ** Getter for tableVariant
    *******************************************************************************/
   public TableVariant getTableVariant()
   {
      return (tableVariant);
   }



   /*******************************************************************************
    ** Setter for tableVariant
    *******************************************************************************/
   public void setTableVariant(TableVariant tableVariant)
   {
      this.tableVariant = tableVariant;
   }



   /*******************************************************************************
    ** Fluent setter for tableVariant
    *******************************************************************************/
   public TableInsertInput withTableVariant(TableVariant tableVariant)
   {
      this.tableVariant = tableVariant;
      return (this);
   }



   /*******************************************************************************
    ** Getter for serverDecidedFields - the fields of the record that the route
    ** filled in itself (the name of an uploaded file), which the write says it
    ** decided (InsertInput and UpdateInput: serverDecidedFields).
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
   public TableInsertInput withServerDecidedFields(Set<String> serverDecidedFields)
   {
      this.serverDecidedFields = serverDecidedFields;
      return (this);
   }

}
