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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import java.util.List;
import java.util.Set;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryJoin;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QVirtualFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.functions.FieldFunction;
import com.kingsrook.qqq.backend.core.model.metadata.fields.functions.implementations.StringLengthFunction;
import com.kingsrook.qqq.backend.module.rdbms.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;


/*******************************************************************************
 ** A selected join whose only requested fields are virtual still selects them,
 ** and a join table's virtual fields are requested by their qualified name
 ** (#531).
 *******************************************************************************/
class QualifiedVirtualProjectionTest extends RDBMSActionTest
{
   private static final String ID_CARD           = TestUtils.TABLE_NAME_PERSONAL_ID_CARD;
   private static final String ID_NUMBER_LENGTH  = "idNumberLength";
   private static final String QUALIFIED_VIRTUAL = ID_CARD + "." + ID_NUMBER_LENGTH;



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      super.primeTestDatabase();
      QContext.getQInstance().getTable(ID_CARD).withVirtualField(new QVirtualFieldMetaData(ID_NUMBER_LENGTH, QFieldType.INTEGER)
         .withIsQuerySelectable(true)
         .withFieldFunction(new FieldFunction().withFieldName("idNumber").withFunctionTypeIdentifier(StringLengthFunction.IDENTIFIER)));
   }



   /*******************************************************************************
    ** only the join's (qualified) virtual field is requested from the join
    *******************************************************************************/
   @Test
   void testVirtualOnlyJoinProjection() throws Exception
   {
      QRecord record = queryPersonOne(Set.of("id", "firstName", QUALIFIED_VIRTUAL));
      assertEquals(1, record.getValueInteger("id"));
      assertEquals("Darin", record.getValueString("firstName"));
      assertEquals(8, record.getValueInteger(QUALIFIED_VIRTUAL));
      assertFalse(record.getValues().containsKey(ID_CARD + ".idNumber"));
   }



   /*******************************************************************************
    ** physical and virtual join fields together, physical only, and everything
    *******************************************************************************/
   @Test
   void testMixedAndUnqualifiedRequests() throws Exception
   {
      QRecord mixed = queryPersonOne(Set.of("id", ID_CARD + ".idNumber", QUALIFIED_VIRTUAL));
      assertEquals("19800531", mixed.getValueString(ID_CARD + ".idNumber"));
      assertEquals(8, mixed.getValueInteger(QUALIFIED_VIRTUAL));

      ///////////////////////////////////////////////////////////////////////
      // physical join field only: the join's virtual field is not selected //
      ///////////////////////////////////////////////////////////////////////
      QRecord physicalOnly = queryPersonOne(Set.of("id", ID_CARD + ".idNumber"));
      assertEquals("19800531", physicalOnly.getValueString(ID_CARD + ".idNumber"));
      assertFalse(physicalOnly.getValues().containsKey(QUALIFIED_VIRTUAL));

      //////////////////////////////////////////////////////////////////////
      // with no field list, every selectable field (virtual too) is read //
      //////////////////////////////////////////////////////////////////////
      QRecord all = queryPersonOne(null);
      assertEquals("19800531", all.getValueString(ID_CARD + ".idNumber"));
      assertEquals(8, all.getValueInteger(QUALIFIED_VIRTUAL));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private QRecord queryPersonOne(Set<String> fieldNamesToInclude) throws Exception
   {
      QueryInput queryInput = new QueryInput(TestUtils.TABLE_NAME_PERSON)
         .withFilter(new QQueryFilter(new QFilterCriteria("id", QCriteriaOperator.EQUALS, 1)))
         .withQueryJoin(new QueryJoin(ID_CARD).withSelect(true).withType(QueryJoin.Type.LEFT))
         .withFieldNamesToInclude(fieldNamesToInclude);

      List<QRecord> records = new QueryAction().execute(queryInput).getRecords();
      assertEquals(1, records.size());
      return (records.get(0));
   }
}
