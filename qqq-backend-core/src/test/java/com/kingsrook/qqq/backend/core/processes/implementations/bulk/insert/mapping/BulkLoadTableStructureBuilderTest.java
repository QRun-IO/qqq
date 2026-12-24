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

package com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert.mapping;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.processes.implementations.bulk.insert.model.BulkLoadTableStructure;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for BulkLoadTableStructureBuilder.
 **
 ** Exercises the main-table path, the association-building path, and the
 ** bulk-edit flag that adds the primary key field to the editable set.
 *******************************************************************************/
class BulkLoadTableStructureBuilderTest extends BaseTest
{

   /*******************************************************************************
    ** The "order" table has editable fields and two associations.
    ** buildTableStructure(tableName) should mark the result as main, not-many,
    ** and include only isEditable fields.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_mainTable_flagsAndEditableFields() throws QException
   {
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER);

      // Assert — top-level flags
      assertTrue(structure.getIsMain());
      assertFalse(structure.getIsMany());
      assertNull(structure.getAssociationPath());

      // Assert — only editable fields are included (id/createDate/modifyDate are isEditable=false)
      List<String> fieldNames = structure.getFields().stream()
         .map(f -> f.getName())
         .toList();

      assertThat(fieldNames).doesNotContain("id", "createDate", "modifyDate");
      assertThat(fieldNames).contains("orderNo", "orderDate", "storeId");
   }



   /*******************************************************************************
    ** The "order" table has two direct associations (orderLine, extrinsics).
    ** The builder should include their structures nested under the main structure.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_includesChildAssociations() throws QException
   {
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER);

      // Assert — should have at least the "orderLine" and "extrinsics" associations
      assertNotNull(structure.getAssociations());
      assertFalse(structure.getAssociations().isEmpty());

      List<String> assocPaths = structure.getAssociations().stream()
         .map(BulkLoadTableStructure::getAssociationPath)
         .toList();
      assertThat(assocPaths).contains("orderLine", "extrinsics");
   }



   /*******************************************************************************
    ** A child association structure should be marked as not-main.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_childAssociation_isNotMain() throws QException
   {
      // Act
      BulkLoadTableStructure orderStructure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER);

      // Find the orderLine child
      BulkLoadTableStructure orderLine = orderStructure.getAssociations().stream()
         .filter(a -> "orderLine".equals(a.getAssociationPath()))
         .findFirst()
         .orElseThrow(() -> new AssertionError("orderLine association not found"));

      // Assert
      assertFalse(orderLine.getIsMain());
   }



   /*******************************************************************************
    ** When isBulkEdit=true the primary key field should appear in the field list.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_bulkEditTrue_includesPrimaryKey() throws QException
   {
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER, true);

      // Assert — "id" must be present even though it is normally isEditable=false
      List<String> fieldNames = structure.getFields().stream()
         .map(f -> f.getName())
         .toList();
      assertThat(fieldNames).contains("id");
   }



   /*******************************************************************************
    ** When isBulkEdit=true associations should NOT be added (not supported for bulk-edit).
    *******************************************************************************/
   @Test
   void testBuildTableStructure_bulkEditTrue_noAssociations() throws QException
   {
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER, true);

      // Assert — associations list must be null or empty
      assertTrue(structure.getAssociations() == null || structure.getAssociations().isEmpty());
   }



   /*******************************************************************************
    ** A simple table with no associations should produce an empty association list.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_tableWithNoAssociations_emptyAssocList() throws QException
   {
      // "person" table has no associations in TestUtils
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_PERSON);

      // Assert
      assertTrue(structure.getAssociations() == null || structure.getAssociations().isEmpty());
   }



   /*******************************************************************************
    ** The table label should be populated from the table metadata.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_labelIsPopulated() throws QException
   {
      // Act
      BulkLoadTableStructure structure = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER);

      // Assert — label comes from QTableMetaData.getLabel(); should not be null/blank
      assertNotNull(structure.getLabel());
      assertFalse(structure.getLabel().isBlank());
   }



   /*******************************************************************************
    ** buildTableStructure(tableName) overload defaults to isBulkEdit=false.
    *******************************************************************************/
   @Test
   void testBuildTableStructure_defaultOverload_isBulkEditFalse() throws QException
   {
      // Act
      BulkLoadTableStructure def   = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER);
      BulkLoadTableStructure explicit = BulkLoadTableStructureBuilder.buildTableStructure(TestUtils.TABLE_NAME_ORDER, false);

      // Assert — both should have same field count (id excluded in both)
      assertEquals(
         def.getFields().stream().map(f -> f.getName()).sorted().toList(),
         explicit.getFields().stream().map(f -> f.getName()).sorted().toList()
      );
   }

}
