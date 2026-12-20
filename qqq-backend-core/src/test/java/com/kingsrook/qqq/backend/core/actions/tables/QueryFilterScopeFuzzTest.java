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

package com.kingsrook.qqq.backend.core.actions.tables;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.count.CountInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.security.QSecurityKeyType;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Check the JSON filter boundary against independently computed row identities.
 *******************************************************************************/
class QueryFilterScopeFuzzTest extends BaseTest
{
   private static final String TABLE = "filterScope";
   private static final String KEY = "permittedOwner";
   private static final int ROWS = 8;
   private static final int MAX_DEPTH = 3;



   /*******************************************************************************
    ** The scope changes between requests, including revocation of every key.
    *******************************************************************************/
   @Test
   void generatedFiltersRespectReadLocks() throws Exception
   {
      seedRows();
      int iterations = Integer.getInteger("qqq.filterFuzzIterations", 256);
      long seed = Long.getLong("qqq.filterFuzzSeed", 20261218L);
      assertTrue(iterations > 0 && iterations <= 65536);
      SplittableRandom random = new SplittableRandom(seed);

      for(int i = 0; i < iterations; i++)
      {
         int grants = i % 4;
         QContext.getQSession().clearSecurityKeyValues();
         for(int owner = 1; owner <= 2; owner++)
         {
            if(allowed(grants, owner))
            {
               QContext.getQSession().withSecurityKeyValue(KEY, owner);
            }
         }

         Sample sample = generate(random, MAX_DEPTH);
         String json = JsonUtils.toJson(sample.filter());
         String replay = "seed=" + seed + " iteration=" + i + " filter=" + json;
         List<Integer> expected = new ArrayList<>();
         for(int id = 1; id <= ROWS; id++)
         {
            if(allowed(grants, ownerOf(id)) && sample.matches().contains(id))
            {
               expected.add(id);
            }
         }

         QueryInput query = new QueryInput(TABLE).withFilter(JsonUtils.toObject(json, QQueryFilter.class));
         List<QRecord> records = new QueryAction().execute(query).getRecords();
         assertEquals(expected, records.stream().map(record -> record.getValueInteger("id")).sorted().toList(), replay);

         CountInput count = new CountInput(TABLE).withFilter(JsonUtils.toObject(json, QQueryFilter.class));
         assertEquals(expected.size(), new CountAction().execute(count).getCount(), replay);
      }
   }



   /*******************************************************************************
    ** Each owner has four records with distinct IDs.
    *******************************************************************************/
   private void seedRows() throws QException
   {
      QTableMetaData table = new QTableMetaData().withName(TABLE).withBackendName(TestUtils.MEMORY_BACKEND_NAME).withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER))
         .withField(new QFieldMetaData("owner", QFieldType.INTEGER));
      QContext.getQInstance().addTable(table);
      QContext.getQInstance().addSecurityKeyType(new QSecurityKeyType().withName(KEY));
      table.withRecordSecurityLock(new RecordSecurityLock().withFieldName("owner").withSecurityKeyType(KEY).withLockScope(RecordSecurityLock.LockScope.READ));

      List<QRecord> rows = new ArrayList<>();
      for(int id = 1; id <= ROWS; id++)
      {
         rows.add(new QRecord().withValue("id", id).withValue("owner", ownerOf(id)));
      }
      List<QRecord> inserted = new InsertAction().execute(new InsertInput(TABLE).withOmitDmlAudit(true).withRecords(rows)).getRecords();
      assertEquals(ROWS, inserted.size());
      assertTrue(inserted.stream().allMatch(record -> record.getErrors().isEmpty()));
   }



   /*******************************************************************************
    ** Derive expected matches directly from the generated expression, independent of
    ** QQQ parsing, query planning and record evaluation.
    *******************************************************************************/
   private Sample generate(SplittableRandom random, int depth)
   {
      boolean ownerField = random.nextBoolean();
      int target = random.nextInt(1, ownerField ? 4 : ROWS + 2);
      boolean or = random.nextBoolean();
      List<Sample> children = new ArrayList<>();
      int childCount = depth == 0 ? 0 : random.nextInt(3);
      for(int i = 0; i < childCount; i++)
      {
         children.add(generate(random, depth - 1));
      }

      List<Integer> matches = new ArrayList<>();
      for(int id = 1; id <= ROWS; id++)
      {
         boolean match = (ownerField ? ownerOf(id) : id) == target;
         for(Sample child : children)
         {
            match = or ? match || child.matches().contains(id) : match && child.matches().contains(id);
         }
         if(match)
         {
            matches.add(id);
         }
      }

      var criterion = Map.of("fieldName", ownerField ? "owner" : "id", "operator", "EQUALS", "values", List.of(target));
      return new Sample(Map.of("booleanOperator", or ? "OR" : "AND", "criteria", List.of(criterion),
         "subFilters", children.stream().map(Sample::filter).toList()), matches);
   }



   /*******************************************************************************
    ** Alternate between the two owners as the record ID increases.
    *******************************************************************************/
   private int ownerOf(int id)
   {
      return 1 + (id - 1) % 2;
   }



   /*******************************************************************************
    ** The low two bits describe the allowed owners for the independent comparison.
    *******************************************************************************/
   private boolean allowed(int grants, int owner)
   {
      return (grants & (1 << (owner - 1))) != 0;
   }



   /*******************************************************************************
    ** Synthetic filter object and its matching keys without any access restriction.
    *******************************************************************************/
   private record Sample(Map<String, Object> filter, List<Integer> matches)
   {
   }
}
