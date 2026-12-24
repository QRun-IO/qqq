/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.kingsrook.qqq.backend.core.model.actions.tables.query.expressions;


import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QUserFacingException;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit tests for FilterVariableExpression.
 **
 ** evaluate(field) always throws because variables must be resolved by
 ** evaluateInputValues(map) before execution.  That method guards on missing
 ** key and on empty-string values.
 *******************************************************************************/
class FilterVariableExpressionTest extends BaseTest
{

   /*******************************************************************************
    ** evaluate(field) must always throw QUserFacingException — variable values are
    ** not available at the expression level and must be resolved upstream.
    *******************************************************************************/
   @Test
   void testEvaluate_alwaysThrowsQUserFacingException()
   {
      FilterVariableExpression expr = new FilterVariableExpression()
         .withVariableName("myVar");

      assertThatThrownBy(() -> expr.evaluate(new QFieldMetaData("f", QFieldType.STRING)))
         .isInstanceOf(QUserFacingException.class)
         .hasMessageContaining("Missing variable value");
   }



   /*******************************************************************************
    ** evaluate(null) also throws — field type is irrelevant for this branch.
    *******************************************************************************/
   @Test
   void testEvaluate_nullField_alsoThrows()
   {
      assertThatThrownBy(() -> new FilterVariableExpression().evaluate(null))
         .isInstanceOf(QUserFacingException.class);
   }



   /*******************************************************************************
    ** evaluateInputValues with the variable key present and non-empty returns value.
    *******************************************************************************/
   @Test
   void testEvaluateInputValues_presentNonEmptyValue_returnsIt() throws Exception
   {
      FilterVariableExpression expr = new FilterVariableExpression()
         .withVariableName("customerId");

      Map<String, Serializable> inputs = new HashMap<>();
      inputs.put("customerId", 42);

      Serializable result = expr.evaluateInputValues(inputs);

      assertEquals(42, result);
   }



   /*******************************************************************************
    ** evaluateInputValues when key is absent must throw with the variable name in
    ** the message so users know which variable is missing.
    *******************************************************************************/
   @Test
   void testEvaluateInputValues_missingKey_throwsWithVariableName()
   {
      FilterVariableExpression expr = new FilterVariableExpression()
         .withVariableName("startDate");

      assertThatThrownBy(() -> expr.evaluateInputValues(new HashMap<>()))
         .isInstanceOf(QUserFacingException.class)
         .hasMessageContaining("startDate");
   }



   /*******************************************************************************
    ** An empty string value is treated as missing — same exception path as absent key.
    *******************************************************************************/
   @Test
   void testEvaluateInputValues_emptyStringValue_throwsQUserFacingException()
   {
      FilterVariableExpression expr = new FilterVariableExpression()
         .withVariableName("region");

      Map<String, Serializable> inputs = new HashMap<>();
      inputs.put("region", "");

      assertThatThrownBy(() -> expr.evaluateInputValues(inputs))
         .isInstanceOf(QUserFacingException.class)
         .hasMessageContaining("region");
   }



   /*******************************************************************************
    ** Fluent setters and getters round-trip for all four properties.
    *******************************************************************************/
   @Test
   void testFluentSetters_roundTrip()
   {
      FilterVariableExpression expr = new FilterVariableExpression()
         .withVariableName("v")
         .withFieldName("orderDate")
         .withOperator("GREATER_THAN")
         .withValueIndex(2);

      assertThat(expr.getVariableName()).isEqualTo("v");
      assertThat(expr.getFieldName()).isEqualTo("orderDate");
      assertThat(expr.getOperator()).isEqualTo("GREATER_THAN");
      assertThat(expr.getValueIndex()).isEqualTo(2);
   }



   /*******************************************************************************
    ** Default constructor leaves all fields null / 0.
    *******************************************************************************/
   @Test
   void testDefaultConstructor_fieldsAreDefaulted()
   {
      FilterVariableExpression expr = new FilterVariableExpression();

      assertNull(expr.getVariableName());
      assertNull(expr.getFieldName());
      assertNull(expr.getOperator());
      assertEquals(0, expr.getValueIndex());
   }

}
