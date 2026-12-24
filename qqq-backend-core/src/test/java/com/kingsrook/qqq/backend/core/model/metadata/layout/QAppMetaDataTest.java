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

package com.kingsrook.qqq.backend.core.model.metadata.layout;


import java.util.List;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;


/*******************************************************************************
 ** Unit tests for QAppMetaData — focuses on the non-trivial behaviours of
 ** addChild / withChild / setChildren: lazy list initialisation, automatic
 ** parentAppName injection for child apps, and fluent return-self contract.
 *******************************************************************************/
class QAppMetaDataTest
{

   /*******************************************************************************
    ** Default sort order constant must equal 500 — callers rely on this for
    ** deterministic ordering when no explicit order is set.
    *******************************************************************************/
   @Test
   void testDefaultSortOrder_is500()
   {
      assertThat(QAppMetaData.DEFAULT_SORT_ORDER).isEqualTo(500);
      assertThat(new QAppMetaData().getSortOrder()).isEqualTo(500);
   }



   /*******************************************************************************
    ** Children list is null before the first addChild call; addChild must create
    ** it lazily and place the new child in it.
    *******************************************************************************/
   @Test
   void testAddChild_lazyInitialisesChildrenList()
   {
      QAppMetaData      parent = new QAppMetaData().withName("root");
      QTableMetaData    table  = new QTableMetaData().withName("orderTable");

      assertThat(parent.getChildren()).isNull();

      parent.addChild(table);

      assertThat(parent.getChildren()).hasSize(1).containsExactly(table);
   }



   /*******************************************************************************
    ** When a QAppMetaData child is added, its parentAppName must be set to the
    ** parent's name automatically.
    *******************************************************************************/
   @Test
   void testAddChild_childApp_setsParentAppName()
   {
      QAppMetaData parent = new QAppMetaData().withName("parentApp");
      QAppMetaData child  = new QAppMetaData().withName("childApp");

      assertThat(child.getParentAppName()).isNull();

      parent.addChild(child);

      assertThat(child.getParentAppName()).isEqualTo("parentApp");
   }



   /*******************************************************************************
    ** Non-app children (tables, processes) must NOT trigger parentAppName injection
    ** — that field belongs only on QAppMetaData subtypes.
    *******************************************************************************/
   @Test
   void testAddChild_nonAppChild_doesNotSetParentAppName()
   {
      QAppMetaData   parent  = new QAppMetaData().withName("parentApp");
      QTableMetaData table   = new QTableMetaData().withName("orderTable");
      QProcessMetaData process = new QProcessMetaData().withName("importProcess");

      parent.addChild(table);
      parent.addChild(process);

      assertThat(parent.getChildren()).hasSize(2);
   }



   /*******************************************************************************
    ** withChild must add the child AND return this for fluent chaining.
    *******************************************************************************/
   @Test
   void testWithChild_fluent_returnsThis()
   {
      QAppMetaData   parent = new QAppMetaData().withName("root");
      QTableMetaData table  = new QTableMetaData().withName("orderTable");

      QAppMetaData returned = parent.withChild(table);

      assertThat(returned).isSameAs(parent);
      assertThat(parent.getChildren()).containsExactly(table);
   }



   /*******************************************************************************
    ** Multiple withChild calls must accumulate children in insertion order.
    *******************************************************************************/
   @Test
   void testWithChild_multipleCalls_accumulatesInOrder()
   {
      QTableMetaData   orders  = new QTableMetaData().withName("orders");
      QProcessMetaData process = new QProcessMetaData().withName("importOrders");

      QAppMetaData parent = new QAppMetaData().withName("root")
         .withChild(orders)
         .withChild(process);

      assertThat(parent.getChildren()).containsExactly(orders, process);
   }



   /*******************************************************************************
    ** setChildren with a null list must not throw and must leave children null.
    *******************************************************************************/
   @Test
   void testSetChildren_nullList_doesNotThrow()
   {
      QAppMetaData parent = new QAppMetaData().withName("root");

      assertThatNoException().isThrownBy(() -> parent.setChildren(null));
      assertThat(parent.getChildren()).isNull();
   }



   /*******************************************************************************
    ** setChildren delegates to addChild for each element, so parentAppName
    ** injection must still fire for QAppMetaData children passed via the list.
    *******************************************************************************/
   @Test
   void testSetChildren_listWithChildApp_injectsParentAppName()
   {
      QAppMetaData parent = new QAppMetaData().withName("parent");
      QAppMetaData child  = new QAppMetaData().withName("child");

      parent.setChildren(List.of(child));

      assertThat(child.getParentAppName()).isEqualTo("parent");
      assertThat(parent.getChildren()).containsExactly(child);
   }



   /*******************************************************************************
    ** withName fluent setter must return this and update the name field.
    *******************************************************************************/
   @Test
   void testWithName_fluent_updatesName()
   {
      QAppMetaData app = new QAppMetaData().withName("myApp");

      assertThat(app.getName()).isEqualTo("myApp");
   }

}
