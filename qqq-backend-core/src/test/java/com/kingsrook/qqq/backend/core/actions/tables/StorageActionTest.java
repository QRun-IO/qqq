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

package com.kingsrook.qqq.backend.core.actions.tables;


import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.storage.StorageInput;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/*******************************************************************************
 ** Unit tests for StorageAction
 *******************************************************************************/
class StorageActionTest extends BaseTest
{

   /*******************************************************************************
    ** createOutputStream should throw when tableName is null.
    *******************************************************************************/
   @Test
   void testCreateOutputStream_nullTableName_throws()
   {
      StorageInput input = new StorageInput(null).withReference("ref1");

      assertThatThrownBy(() -> new StorageAction().createOutputStream(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Table name was not specified");
   }



   /*******************************************************************************
    ** getInputStream should throw when tableName does not match any table in the
    ** active QInstance.
    *******************************************************************************/
   @Test
   void testGetInputStream_unknownTable_throws()
   {
      StorageInput input = new StorageInput("noSuchTable").withReference("ref1");

      assertThatThrownBy(() -> new StorageAction().getInputStream(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("noSuchTable");
   }



   /*******************************************************************************
    ** Happy-path round-trip: write bytes via createOutputStream, read them back
    ** via getInputStream — both using the in-memory storage backend.
    *******************************************************************************/
   @Test
   void testRoundTrip_writeAndReadBack() throws QException, IOException
   {
      String       content      = "hello storage";
      String       reference    = "testRef";
      StorageInput storageInput = new StorageInput(TestUtils.TABLE_NAME_MEMORY_STORAGE).withReference(reference);

      OutputStream outputStream = new StorageAction().createOutputStream(storageInput);
      outputStream.write(content.getBytes(StandardCharsets.UTF_8));
      outputStream.close();

      InputStream inputStream = new StorageAction().getInputStream(storageInput);
      assertNotNull(inputStream);
      byte[] readBytes = inputStream.readAllBytes();
      assertArrayEquals(content.getBytes(StandardCharsets.UTF_8), readBytes);
   }



   /*******************************************************************************
    ** getDownloadURL should throw when tableName is null (exercising the same
    ** preAction validation path as the other methods).
    *******************************************************************************/
   @Test
   void testGetDownloadURL_nullTableName_throws()
   {
      StorageInput input = new StorageInput(null).withReference("ref1");

      assertThatThrownBy(() -> new StorageAction().getDownloadURL(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Table name was not specified");
   }



   /*******************************************************************************
    ** makePublic should throw when tableName is null.
    *******************************************************************************/
   @Test
   void testMakePublic_nullTableName_throws()
   {
      StorageInput input = new StorageInput(null).withReference("ref1");

      assertThatThrownBy(() -> new StorageAction().makePublic(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("Table name was not specified");
   }



   /*******************************************************************************
    ** createOutputStream should return a non-null OutputStream for a valid table.
    *******************************************************************************/
   @Test
   void testCreateOutputStream_validTable_returnsStream() throws QException
   {
      StorageInput input = new StorageInput(TestUtils.TABLE_NAME_MEMORY_STORAGE).withReference("ref2");

      OutputStream outputStream = new StorageAction().createOutputStream(input);
      assertThat(outputStream).isNotNull();
   }

}
