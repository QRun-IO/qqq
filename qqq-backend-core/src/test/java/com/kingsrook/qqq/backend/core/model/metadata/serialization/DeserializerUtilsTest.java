/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.model.metadata.serialization;


import java.io.IOException;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for DeserializerUtils.
 **
 ** Covers the reflective type-conversion branches (String, Integer, Long,
 ** BigDecimal, Boolean, Enum), the null-value path, the missing-key IOException,
 ** the wrong-type IOException, and the unexpected-field IOException.
 *******************************************************************************/
class DeserializerUtilsTest extends BaseTest
{
   private static final ObjectMapper MAPPER = new ObjectMapper();


   ///////////////////////////////////////////////////////////////////////////
   // Simple POJO used as the deserialization target in reflective tests.   //
   ///////////////////////////////////////////////////////////////////////////
   public static class SimpleBean
   {
      private String     name;
      private Integer    count;
      private Long       bigNumber;
      private BigDecimal price;
      private Boolean    active;
      private BeanType   type;


      public void setName(String name) { this.name = name; }
      public String getName() { return name; }

      public void setCount(Integer count) { this.count = count; }
      public Integer getCount() { return count; }

      public void setBigNumber(Long bigNumber) { this.bigNumber = bigNumber; }
      public Long getBigNumber() { return bigNumber; }

      public void setPrice(BigDecimal price) { this.price = price; }
      public BigDecimal getPrice() { return price; }

      public void setActive(Boolean active) { this.active = active; }
      public Boolean getActive() { return active; }

      public void setType(BeanType type) { this.type = type; }
      public BeanType getType() { return type; }
   }


   public enum BeanType
   {
      ALPHA, BETA
   }



   /*******************************************************************************
    ** readTextValue — valid TextNode returns the string.
    *******************************************************************************/
   @Test
   void testReadTextValue_validTextNode_returnsText() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("myKey", "hello");

      // Act
      String result = DeserializerUtils.readTextValue(node, "myKey");

      // Assert
      assertEquals("hello", result);
   }



   /*******************************************************************************
    ** readTextValue — missing key throws IOException with descriptive message.
    *******************************************************************************/
   @Test
   void testReadTextValue_missingKey_throwsIOException()
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();

      // Act + Assert
      assertThatThrownBy(() -> DeserializerUtils.readTextValue(node, "notHere"))
         .isInstanceOf(IOException.class)
         .hasMessageContaining("notHere");
   }



   /*******************************************************************************
    ** readTextValue — NullNode for the key throws IOException.
    *******************************************************************************/
   @Test
   void testReadTextValue_nullNode_throwsIOException()
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.putNull("myKey");

      // Act + Assert
      assertThatThrownBy(() -> DeserializerUtils.readTextValue(node, "myKey"))
         .isInstanceOf(IOException.class)
         .hasMessageContaining("myKey");
   }



   /*******************************************************************************
    ** readTextValue — non-text node (number) throws IOException mentioning the type.
    *******************************************************************************/
   @Test
   void testReadTextValue_nonTextNode_throwsIOException()
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("myKey", 42);

      // Act + Assert
      assertThatThrownBy(() -> DeserializerUtils.readTextValue(node, "myKey"))
         .isInstanceOf(IOException.class)
         .hasMessageContaining("is not a string value");
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — String field mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_stringField_mappedCorrectly() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("name", "Alice");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertEquals("Alice", bean.getName());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — Integer field mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_integerField_mappedCorrectly() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("count", "7");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertEquals(7, bean.getCount());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — Long field mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_longField_mappedCorrectly() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("bigNumber", "9999999999");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertEquals(9_999_999_999L, bean.getBigNumber());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — BigDecimal field mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_bigDecimalField_mappedCorrectly() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("price", "19.99");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertThat(bean.getPrice()).isEqualByComparingTo(new BigDecimal("19.99"));
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — Boolean field with text "true" mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_booleanTextField_mappedTrue() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("active", "true");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertTrue(bean.getActive());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — Boolean field with native boolean node mapped correctly.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_booleanNativeNode_mappedTrue() throws IOException
   {
      // Arrange — use put(key, boolean) which creates a BooleanNode
      ObjectNode node = MAPPER.createObjectNode();
      node.put("active", true);

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertTrue(bean.getActive());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — Enum field resolved via valueOf reflection.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_enumField_resolvedCorrectly() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("type", "BETA");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertEquals(BeanType.BETA, bean.getType());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — NullNode in JSON maps to null field.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_nullValue_setsFieldNull() throws IOException
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("name", "initial");
      node.putNull("count");

      // Act
      SimpleBean bean = DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node);

      // Assert
      assertNull(bean.getCount());
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — field present in JSON that has no matching setter
    ** throws IOException.
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_unexpectedField_throwsIOException()
   {
      // Arrange
      ObjectNode node = MAPPER.createObjectNode();
      node.put("noSuchField", "oops");

      // Act + Assert
      assertThatThrownBy(() -> DeserializerUtils.reflectivelyDeserialize(SimpleBean.class, node))
         .isInstanceOf(IOException.class)
         .hasMessageContaining("noSuchField");
   }



   /*******************************************************************************
    ** reflectivelyDeserialize — ArrayNode passed for a List field is accepted as
    ** an empty list (the TODO in the source intentionally leaves items unpopulated).
    *******************************************************************************/
   @Test
   void testReflectivelyDeserialize_arrayNode_acceptedAsEmptyList() throws IOException
   {
      // Arrange — BeanWithList has a List setter we can target
      ObjectNode node = MAPPER.createObjectNode();
      node.putArray("items");

      // Act — BeanWithList is a dedicated target class below
      BeanWithList result = DeserializerUtils.reflectivelyDeserialize(BeanWithList.class, node);

      // Assert — list is set (empty, since the TODO leaves items unpopulated)
      assertThat(result.getItems()).isNotNull().isEmpty();
   }



   ///////////////////////////////////////////////////////////////////////////
   // Secondary target POJO for the array test.                            //
   ///////////////////////////////////////////////////////////////////////////
   public static class BeanWithList
   {
      private java.util.List<String> items;

      public void setItems(java.util.List<String> items) { this.items = items; }
      public java.util.List<String> getItems() { return items; }
   }

}
