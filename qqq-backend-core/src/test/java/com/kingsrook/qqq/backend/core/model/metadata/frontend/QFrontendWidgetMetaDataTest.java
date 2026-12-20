/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2022.  Kingsrook, LLC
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


package com.kingsrook.qqq.backend.core.model.metadata.frontend;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataInput;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.CollapsibleMetaData;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for QFrontendWidgetMetaData
 *******************************************************************************/
class QFrontendWidgetMetaDataTest extends BaseTest
{

   /*******************************************************************************
    ** A widget's declared collapsible behavior reaches the frontend (#555);
    ** a widget that declares none omits it.
    *******************************************************************************/
   @Test
   void testCollapsible()
   {
      QFrontendWidgetMetaData open = new QFrontendWidgetMetaData(new MetaDataInput(), new QWidgetMetaData().withName("open").withCollapsible(CollapsibleMetaData.INITIALLY_OPEN));
      assertSame(CollapsibleMetaData.INITIALLY_OPEN, open.getCollapsible());
      JSONObject openJson = new JSONObject(JsonUtils.toJson(open)).getJSONObject("collapsible");
      assertTrue(openJson.getBoolean("isCollapsible"));
      assertTrue(openJson.getBoolean("initiallyOpen"));

      QFrontendWidgetMetaData closed     = new QFrontendWidgetMetaData(new MetaDataInput(), new QWidgetMetaData().withName("closed").withCollapsible(CollapsibleMetaData.INITIALLY_CLOSED));
      JSONObject              closedJson = new JSONObject(JsonUtils.toJson(closed)).getJSONObject("collapsible");
      assertTrue(closedJson.getBoolean("isCollapsible"));
      assertFalse(closedJson.getBoolean("initiallyOpen"));

      QFrontendWidgetMetaData none = new QFrontendWidgetMetaData(new MetaDataInput(), new QWidgetMetaData().withName("none"));
      assertNull(none.getCollapsible());
      assertFalse(new JSONObject(JsonUtils.toJson(none)).has("collapsible"));
      assertEquals("none", none.getName());
   }
}
