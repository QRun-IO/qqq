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

package com.kingsrook.qqq.backend.core.model.metadata.reporting;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;


/*******************************************************************************
 ** Unit test for QReportView
 *******************************************************************************/
class QReportViewTest extends BaseTest
{

   /*******************************************************************************
    ** Mutating a cloned view's columns must not change the original view (#483).
    *******************************************************************************/
   @Test
   void testCloneIsolatesColumns()
   {
      QReportView original = new QReportView().withName("v").withColumns(List.of(new QReportField("name").withLabel("Original Name")));
      QReportView clone    = original.clone();

      assertNotSame(original.getColumns().get(0), clone.getColumns().get(0));
      clone.getColumns().get(0).setLabel("Custom Name");
      clone.getColumns().add(new QReportField("extra"));

      assertEquals("Original Name", original.getColumns().get(0).getLabel());
      assertEquals(1, original.getColumns().size());
      assertEquals("Custom Name", clone.getColumns().get(0).getLabel());
   }

}
