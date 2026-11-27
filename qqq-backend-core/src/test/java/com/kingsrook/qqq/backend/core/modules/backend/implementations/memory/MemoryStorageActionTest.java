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

package com.kingsrook.qqq.backend.core.modules.backend.implementations.memory;


import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.tables.StorageAction;
import com.kingsrook.qqq.backend.core.model.actions.tables.storage.StorageInput;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;


/*******************************************************************************
 ** Unit test for MemoryStorageAction
 *******************************************************************************/
class MemoryStorageActionTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void afterEach()
   {
      MemoryRecordStore.setCollectStatistics(false);
   }



   /*******************************************************************************
    ** Closing a storage stream again does not persist it again (#462).
    *******************************************************************************/
   @Test
   void testRepeatedCloseStoresOnce() throws Exception
   {
      StorageInput storageInput = new StorageInput(TestUtils.TABLE_NAME_MEMORY_STORAGE).withReference("report.csv");
      OutputStream outputStream = new StorageAction().createOutputStream(storageInput);
      outputStream.write("a,b\n".getBytes(StandardCharsets.UTF_8));

      MemoryRecordStore.setCollectStatistics(true);
      MemoryRecordStore.resetStatistics();
      outputStream.close();
      outputStream.close();
      outputStream.close();
      assertEquals(1, MemoryRecordStore.getStatistics().get(MemoryRecordStore.STAT_INSERTS_RAN));

      try(InputStream inputStream = new StorageAction().getInputStream(storageInput))
      {
         assertEquals("a,b\n", new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
      }
   }

}
