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

package com.kingsrook.qqq.api.model.metadata;


import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.api.BaseTest;
import com.kingsrook.qqq.api.TestUtils;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceEnricher;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Unit test for ApiInstanceMetaDataProvider
 *******************************************************************************/
class ApiInstanceMetaDataProviderTest extends BaseTest
{

   /*******************************************************************************
    ** Every table the provider declares (found by what it adds to the instance)
    ** has the two standard dates, and a log row written through QQQ's insert
    ** action gets both, as the same instant.
    *******************************************************************************/
   @Test
   void testTablesHaveTheStandardDates() throws QException
   {
      QInstance   qInstance = QContext.getQInstance();
      Set<String> before    = new HashSet<>(qInstance.getTables().keySet());
      ApiInstanceMetaDataProvider.defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);
      new QInstanceEnricher(qInstance).enrich();

      Set<String> declared = new HashSet<>(qInstance.getTables().keySet());
      declared.removeAll(before);
      assertThat(declared).containsExactlyInAnyOrder(ApiInstanceMetaDataProvider.TABLE_NAME_API_LOG, ApiInstanceMetaDataProvider.TABLE_NAME_API_LOG_USER);

      for(String tableName : declared)
      {
         for(Map.Entry<String, DynamicDefaultValueBehavior> standardDate : Map.of("createDate", DynamicDefaultValueBehavior.CREATE_DATE, "modifyDate", DynamicDefaultValueBehavior.MODIFY_DATE).entrySet())
         {
            QFieldMetaData field = qInstance.getTable(tableName).getFields().get(standardDate.getKey());
            assertThat(field).as(tableName + "." + standardDate.getKey()).isNotNull();
            assertThat(field.getType()).as(tableName + "." + field.getName()).isEqualTo(QFieldType.DATE_TIME);
            assertThat(field.getIsEditable()).as(tableName + "." + field.getName()).isFalse();
            assertThat(field.getBehaviorOnlyIfSet(DynamicDefaultValueBehavior.class)).as(tableName + "." + field.getName()).isEqualTo(standardDate.getValue());
         }

         QRecord inserted = new InsertAction().execute(new InsertInput(tableName).withRecord(new QRecord().withValue("name", "standard dates"))).getRecords().get(0);
         assertThat(inserted.getErrors()).as(tableName).isEmpty();
         assertThat(inserted.getValueInstant("createDate")).as(tableName).isNotNull();
         assertThat(inserted.getValueInstant("modifyDate")).as(tableName).isEqualTo(inserted.getValueInstant("createDate"));
      }
   }
}
