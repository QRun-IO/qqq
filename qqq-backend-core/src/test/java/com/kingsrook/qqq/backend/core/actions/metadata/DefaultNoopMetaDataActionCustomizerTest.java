/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.actions.metadata;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.metadata.MetaDataInput;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.reporting.QReportMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for DefaultNoopMetaDataActionCustomizer.
 **
 ** Every allow* method must return true unconditionally — the noop customizer
 ** is the "open-by-default" fallback used when no customizer is registered.
 *******************************************************************************/
class DefaultNoopMetaDataActionCustomizerTest extends BaseTest
{

   private final DefaultNoopMetaDataActionCustomizer customizer = new DefaultNoopMetaDataActionCustomizer();
   private final MetaDataInput                        input      = new MetaDataInput();



   /*******************************************************************************
    ** allowTable always returns true.
    *******************************************************************************/
   @Test
   void testAllowTable_alwaysReturnsTrue()
   {
      assertTrue(customizer.allowTable(input, new QTableMetaData().withName("anyTable")));
   }



   /*******************************************************************************
    ** allowProcess always returns true.
    *******************************************************************************/
   @Test
   void testAllowProcess_alwaysReturnsTrue()
   {
      assertTrue(customizer.allowProcess(input, new QProcessMetaData().withName("anyProcess")));
   }



   /*******************************************************************************
    ** allowReport always returns true.
    *******************************************************************************/
   @Test
   void testAllowReport_alwaysReturnsTrue()
   {
      assertTrue(customizer.allowReport(input, new QReportMetaData().withName("anyReport")));
   }



   /*******************************************************************************
    ** allowApp always returns true.
    *******************************************************************************/
   @Test
   void testAllowApp_alwaysReturnsTrue()
   {
      assertTrue(customizer.allowApp(input, new QAppMetaData().withName("anyApp")));
   }



   /*******************************************************************************
    ** allowWidget always returns true.
    *******************************************************************************/
   @Test
   void testAllowWidget_alwaysReturnsTrue()
   {
      assertTrue(customizer.allowWidget(input, new QWidgetMetaData().withName("anyWidget")));
   }



   /*******************************************************************************
    ** null metadata objects are accepted without NPE — the noop never inspects the
    ** argument, so callers with optional metadata are safe.
    *******************************************************************************/
   @Test
   void testAllowMethods_nullArguments_noException()
   {
      assertTrue(customizer.allowTable(input, null));
      assertTrue(customizer.allowProcess(input, null));
      assertTrue(customizer.allowReport(input, null));
      assertTrue(customizer.allowApp(input, null));
      assertTrue(customizer.allowWidget(input, null));
   }

}
