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

package com.kingsrook.qqq.backend.core.model.savedviews;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.sharing.ShareableTableMetaData;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;


/*******************************************************************************
 ** Unit test for SavedViewsMetaDataProvider
 *******************************************************************************/
class SavedViewsMetaDataProviderTest extends BaseTest
{

   /*******************************************************************************
    ** With sharing enabled, the saved view table carries the generic sharing
    ** metadata the built-in sharing processes require (#527) - and the instance
    ** validates.  Without sharing, it carries none.
    *******************************************************************************/
   @Test
   void testShareableTableMetaData() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      new SavedViewsMetaDataProvider().withIsShareSavedViewEnabled(true).defineAll(qInstance, TestUtils.MEMORY_BACKEND_NAME, null);
      new QInstanceValidator().validate(qInstance);

      ShareableTableMetaData shareable = qInstance.getTable(SavedView.TABLE_NAME).getShareableTableMetaData();
      assertNotNull(shareable);
      assertEquals(SharedSavedView.TABLE_NAME, shareable.getSharedRecordTableName());
      assertEquals("savedViewId", shareable.getAssetIdFieldName());
      assertEquals("scope", shareable.getScopeFieldName());
      assertEquals("userId", shareable.getThisTableOwnerIdFieldName());
      assertNotNull(shareable.getAudienceTypes().get("user"));

      QInstance unshared = TestUtils.defineInstance();
      new SavedViewsMetaDataProvider().withIsShareSavedViewEnabled(false).defineAll(unshared, TestUtils.MEMORY_BACKEND_NAME, null);
      assertNull(unshared.getTable(SavedView.TABLE_NAME).getShareableTableMetaData());
   }

}
