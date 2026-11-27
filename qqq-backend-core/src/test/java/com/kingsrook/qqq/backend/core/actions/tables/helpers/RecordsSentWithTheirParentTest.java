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

package com.kingsrook.qqq.backend.core.actions.tables.helpers;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.DeleteAction;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.ReplaceAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.tables.InputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.delete.DeleteInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.replace.ReplaceInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.tables.Capability;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.UniqueKey;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Records a person sends with a parent are held to their own table: one
 ** without a key needs its table's insert, one with a key its table's update,
 ** and an association sent without a record that is stored under the parent
 ** needs its table's delete.  A refusal comes before the parent is written:
 ** the parent, and every record under it, is what it was.
 **
 ** What a delete takes with it is the decision of the table whose record is
 ** deleted, and the system is not held.
 *******************************************************************************/
class RecordsSentWithTheirParentTest extends BaseTest
{
   private static final String ORDER     = TestUtils.TABLE_NAME_ORDER;
   private static final String LINE      = TestUtils.TABLE_NAME_LINE_ITEM;
   private static final String EXTRINSIC = TestUtils.TABLE_NAME_LINE_ITEM_EXTRINSIC;

   private static final List<Capability> WRITES = List.of(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);



   /*******************************************************************************
    ** A source of an application's own that stands for a person.
    *******************************************************************************/
   private static class AKiosk implements InputSource
   {
      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public boolean shouldValidateRequiredFields()
      {
         return (true);
      }



      /***************************************************************************
       **
       ***************************************************************************/
      @Override
      public boolean isAPerson()
      {
         return (true);
      }
   }



   /*******************************************************************************
    ** Written by the system: order 1 with lines 11 (which has extrinsic 111) and
    ** 12, and order 2 with line 21.
    *******************************************************************************/
   @BeforeEach
   void twoOrders() throws QException
   {
      QContext.getQSession().withSecurityKeyValue(TestUtils.SECURITY_KEY_TYPE_STORE, 1);
      TestUtils.insertRecords(table(ORDER), List.of(
         new QRecord().withValue("id", 1).withValue("storeId", 1).withValue("orderNo", "ONE"),
         new QRecord().withValue("id", 2).withValue("storeId", 1).withValue("orderNo", "TWO")));
      TestUtils.insertRecords(table(LINE), List.of(
         new QRecord().withValue("id", 11).withValue("orderId", 1).withValue("sku", "A").withValue("quantity", 1),
         new QRecord().withValue("id", 12).withValue("orderId", 1).withValue("sku", "B").withValue("quantity", 2),
         new QRecord().withValue("id", 21).withValue("orderId", 2).withValue("sku", "C").withValue("quantity", 3)));
      TestUtils.insertRecords(table(EXTRINSIC), List.of(
         new QRecord().withValue("id", 111).withValue("lineItemId", 11).withValue("key", "color").withValue("value", "red")));
   }



   /*******************************************************************************
    ** A new order sent with a line: the line is an insert into the lines' table.
    *******************************************************************************/
   @Test
   void aRecordSentWithANewParentNeedsItsTablesInsert() throws QException
   {
      table(LINE).withoutCapability(Capability.TABLE_INSERT);
      List<String> before = everything();

      assertThatThrownBy(() -> new InsertAction().execute(insertOf(QInputSource.USER, order(null, "THREE").withAssociatedRecord("orderLine", line(null, "X", 9)))))
         .isInstanceOf(QPermissionDeniedException.class).hasMessageContaining("cannot be added to");
      assertThat(everything()).as("neither the order nor its line was written").isEqualTo(before);

      InsertInput preview = insertOf(QInputSource.USER, order(null, "THREE").withAssociatedRecord("orderLine", line(null, "X", 9)));
      assertThatThrownBy(() -> new InsertAction().performValidations(preview, true, false)).as("a preview refuses the same").isInstanceOf(QPermissionDeniedException.class);

      assertThat(new InsertAction().execute(insertOf(QInputSource.USER, order(null, "THREE"))).getRecords().get(0).getErrors()).as("an order without lines is the person's to add").isEmpty();

      assertThat(new InsertAction().execute(insertOf(QInputSource.SYSTEM, order(null, "FOUR").withAssociatedRecord("orderLine", line(null, "X", 9)))).getRecords().get(0).getErrors())
         .as("the system is not held").isEmpty();
      assertThat(everything()).contains("line X 9");
   }



   /*******************************************************************************
    ** An order sent with a line that has no key: an insert into the lines' table.
    *******************************************************************************/
   @Test
   void aRecordWithoutAKeySentWithItsParentNeedsItsTablesInsert() throws QException
   {
      table(LINE).withoutCapability(Capability.TABLE_INSERT);
      List<String> before = everything();

      assertThatThrownBy(() -> new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED")
         .withAssociatedRecord("orderLine", line(11, "A", 1)).withAssociatedRecord("orderLine", line(12, "B", 2)).withAssociatedRecord("orderLine", line(null, "X", 9)))))
         .isInstanceOf(QPermissionDeniedException.class).hasMessageContaining("cannot be added to");
      assertThat(everything()).as("the order and its lines are what they were").isEqualTo(before);
   }



   /*******************************************************************************
    ** An order sent with a line that has a key: an update of the lines' table.
    *******************************************************************************/
   @Test
   void aRecordWithAKeySentWithItsParentNeedsItsTablesUpdate() throws QException
   {
      table(LINE).withoutCapability(Capability.TABLE_UPDATE);
      List<String> before = everything();

      UpdateInput update = updateOf(QInputSource.USER, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)).withAssociatedRecord("orderLine", line(12, "B", 2)));
      assertThatThrownBy(() -> new UpdateAction().execute(update)).isInstanceOf(QPermissionDeniedException.class).hasMessageContaining("cannot be changed");
      assertThat(everything()).as("the order and its lines are what they were").isEqualTo(before);

      UpdateInput preview = updateOf(QInputSource.USER, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)).withAssociatedRecord("orderLine", line(12, "B", 2)));
      assertThatThrownBy(() -> new UpdateAction().performValidations(preview, Optional.empty(), true)).as("a preview refuses the same").isInstanceOf(QPermissionDeniedException.class);

      assertThat(new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED"))).getRecords().get(0).getErrors()).as("the order without its lines is the person's to change").isEmpty();
      assertThat(everything()).contains("order 1 ONE-CHANGED", "line A 1");
   }



   /*******************************************************************************
    ** An order sent with its lines, without one that is stored: a delete from the
    ** lines' table.  Sent with every stored line, nothing is deleted, and the
    ** update is made.
    *******************************************************************************/
   @Test
   void anAssociationSentWithoutAStoredRecordNeedsItsTablesDelete() throws QException
   {
      table(LINE).withoutCapability(Capability.TABLE_DELETE);
      List<String> before = everything();

      assertThatThrownBy(() -> new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)))))
         .as("line 12 is left out").isInstanceOf(QPermissionDeniedException.class).hasMessageContaining("cannot be deleted");
      assertThat(everything()).as("the order, the line that was sent and the one that was not are what they were").isEqualTo(before);

      QRecord noLines = order(1, "ONE-CHANGED");
      noLines.withAssociatedRecords("orderLine", new ArrayList<>());
      assertThatThrownBy(() -> new UpdateAction().execute(updateOf(QInputSource.USER, noLines))).as("every line is left out").isInstanceOf(QPermissionDeniedException.class);
      assertThat(everything()).isEqualTo(before);

      //////////////////////////////////////////////////////////////////////////////
      // two orders in one update: the second leaves its line out, so neither is //
      // written                                                                 //
      //////////////////////////////////////////////////////////////////////////////
      QRecord second = order(2, "TWO-CHANGED");
      second.withAssociatedRecords("orderLine", new ArrayList<>());
      assertThatThrownBy(() -> new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED"), second))).isInstanceOf(QPermissionDeniedException.class);
      assertThat(everything()).as("the order sent with it is not written either").isEqualTo(before);

      assertThat(new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)).withAssociatedRecord("orderLine", line(12, "B", 2))))
         .getRecords().get(0).getErrors()).as("sent with every stored line, nothing is deleted").isEmpty();
      assertThat(everything()).contains("order 1 ONE-CHANGED", "line A 5", "line B 2");
   }



   /*******************************************************************************
    ** The records under a record that is sent with its parent are held too, by
    ** their own table.
    *******************************************************************************/
   @Test
   void recordsUnderARecordSentWithItsParentAreHeldToo() throws QException
   {
      for(Capability off : WRITES)
      {
         table(EXTRINSIC).withCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE).withoutCapability(off);
         List<String> before = everything();

         QRecord line = line(11, "A", 5);
         switch(off)
         {
            case TABLE_INSERT -> line.withAssociatedRecord("extrinsics", new QRecord().withValue("id", 111).withValue("value", "red")).withAssociatedRecord("extrinsics", new QRecord().withValue("key", "size").withValue("value", "L"));
            case TABLE_UPDATE -> line.withAssociatedRecord("extrinsics", new QRecord().withValue("id", 111).withValue("value", "blue"));
            default -> line.withAssociatedRecords("extrinsics", new ArrayList<>());
         }

         assertThatThrownBy(() -> new UpdateAction().execute(updateOf(QInputSource.USER, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line).withAssociatedRecord("orderLine", line(12, "B", 2)))))
            .as("without " + off).isInstanceOf(QPermissionDeniedException.class);
         assertThat(everything()).as("nothing was written, without " + off).isEqualTo(before);
      }

      table(EXTRINSIC).withCapabilities(Capability.TABLE_UPDATE, Capability.TABLE_DELETE).withoutCapability(Capability.TABLE_INSERT);
      assertThatThrownBy(() -> new InsertAction().execute(insertOf(QInputSource.USER, order(null, "THREE")
         .withAssociatedRecord("orderLine", line(null, "X", 9).withAssociatedRecord("extrinsics", new QRecord().withValue("key", "size").withValue("value", "L"))))))
         .as("under a new line of a new order").isInstanceOf(QPermissionDeniedException.class);
      assertThat(everything()).doesNotContain("order 3 THREE", "line X 9");
   }



   /*******************************************************************************
    ** The records a delete takes with it are part of that delete: a person who
    ** may delete an order deletes it with its lines, whatever the lines' table
    ** says of a line by itself.
    *******************************************************************************/
   @Test
   void whatADeleteTakesWithItIsTheParentsDecision() throws QException
   {
      table(LINE).withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);
      table(EXTRINSIC).withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);

      DeleteInput deleteLine = new DeleteInput(LINE).withPrimaryKeys(new ArrayList<>(List.<Serializable>of(12)));
      deleteLine.setInputSource(QInputSource.USER);
      assertThatThrownBy(() -> new DeleteAction().execute(deleteLine)).as("a line by itself").isInstanceOf(QPermissionDeniedException.class);

      DeleteInput deleteOrder = new DeleteInput(ORDER).withPrimaryKeys(new ArrayList<>(List.<Serializable>of(1)));
      deleteOrder.setInputSource(QInputSource.USER);
      assertThat(new DeleteAction().execute(deleteOrder).getDeletedRecordCount()).isEqualTo(1);
      assertThat(everything()).as("order 1 is gone with everything under it").containsExactly("line C 3", "order 2 TWO");
   }



   /*******************************************************************************
    ** The system writes records with their parent whatever their tables say, and
    ** a source of an application's own that says it is a person's is held as
    ** QInputSource.USER is.
    *******************************************************************************/
   @Test
   void theSystemIsNotHeldAndAnApplicationsOwnSourceForAPersonIs() throws QException
   {
      table(LINE).withoutCapabilities(Capability.TABLE_INSERT, Capability.TABLE_UPDATE, Capability.TABLE_DELETE);
      List<String> before = everything();

      assertThatThrownBy(() -> new UpdateAction().execute(updateOf(new AKiosk(), order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)).withAssociatedRecord("orderLine", line(null, "X", 9)))))
         .isInstanceOf(QPermissionDeniedException.class);
      assertThat(everything()).isEqualTo(before);

      assertThat(new UpdateAction().execute(updateOf(QInputSource.SYSTEM, order(1, "ONE-CHANGED").withAssociatedRecord("orderLine", line(11, "A", 5)).withAssociatedRecord("orderLine", line(null, "X", 9))))
         .getRecords().get(0).getErrors()).isEmpty();
      assertThat(everything()).as("line 11 changed, line 12 deleted, a line added").containsExactly("extrinsic 111 red", "line A 5", "line C 3", "line X 9", "order 1 ONE-CHANGED", "order 2 TWO");
   }



   /*******************************************************************************
    ** A replace inserts and updates through the same actions: the records sent
    ** with its records are held to their own tables.
    *******************************************************************************/
   @Test
   void aReplaceHoldsTheRecordsSentWithItsRecords() throws QException
   {
      table(LINE).withoutCapability(Capability.TABLE_INSERT);
      List<String> before = everything();

      ReplaceInput input = new ReplaceInput();
      input.setTableName(ORDER);
      input.setInputSource(QInputSource.USER);
      input.setKey(new UniqueKey("storeId", "orderNo"));
      input.setOmitDmlAudit(true);
      input.setPerformDeletes(false);
      input.setRecords(new ArrayList<>(List.of(order(null, "THREE").withAssociatedRecord("orderLine", line(null, "X", 9)))));

      assertThatThrownBy(() -> new ReplaceAction().execute(input)).satisfies(e -> assertThat(rootOf(e)).isInstanceOf(QPermissionDeniedException.class));
      assertThat(everything()).isEqualTo(before);
   }



   /*******************************************************************************
    ** The first cause of an exception, or the exception itself.
    *******************************************************************************/
   private static Throwable rootOf(Throwable e)
   {
      while(e.getCause() != null && e.getCause() != e)
      {
         e = e.getCause();
      }
      return (e);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static InsertInput insertOf(InputSource source, QRecord... records)
   {
      InsertInput input = new InsertInput(ORDER).withInputSource(source);
      input.setRecords(new ArrayList<>(List.of(records)));
      return (input);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static UpdateInput updateOf(InputSource source, QRecord... records)
   {
      UpdateInput input = new UpdateInput(ORDER).withInputSource(source);
      input.setRecords(new ArrayList<>(List.of(records)));
      return (input);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord order(Integer id, String orderNo)
   {
      QRecord record = new QRecord().withValue("storeId", 1).withValue("orderNo", orderNo);
      return (id == null ? record : record.withValue("id", id));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QRecord line(Integer id, String sku, Integer quantity)
   {
      QRecord record = new QRecord().withValue("sku", sku).withValue("quantity", quantity);
      return (id == null ? record : record.withValue("id", id));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static QTableMetaData table(String name)
   {
      return (QContext.getQInstance().getTable(name));
   }



   /*******************************************************************************
    ** Every order, line and extrinsic, read as the system.
    *******************************************************************************/
   private static List<String> everything() throws QException
   {
      List<String> rows = new ArrayList<>();
      TestUtils.queryTable(ORDER).forEach(record -> rows.add("order " + record.getValue("id") + " " + record.getValueString("orderNo")));
      TestUtils.queryTable(LINE).forEach(record -> rows.add("line " + record.getValueString("sku") + " " + record.getValue("quantity")));
      TestUtils.queryTable(EXTRINSIC).forEach(record -> rows.add("extrinsic " + record.getValue("id") + " " + record.getValueString("value")));
      return (rows.stream().sorted().toList());
   }

}
