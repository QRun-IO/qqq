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

package com.kingsrook.qqq.backend.core.actions.dashboard.widgets;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetInput;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetOutput;
import com.kingsrook.qqq.backend.core.model.dashboard.widgets.USMapWidgetData;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/*******************************************************************************
 ** Unit tests for USMapWidgetRenderer.
 *******************************************************************************/
class USMapWidgetRendererTest extends BaseTest
{

   /*******************************************************************************
    ** render() must return a non-null output wrapping USMapWidgetData.
    *******************************************************************************/
   @Test
   void testRender_returnsNonNullOutput() throws QException
   {
      RenderWidgetOutput output = new USMapWidgetRenderer().render(new RenderWidgetInput());

      assertNotNull(output);
      assertNotNull(output.getWidgetData());
      assertThat(output.getWidgetData()).isInstanceOf(USMapWidgetData.class);
   }



   /*******************************************************************************
    ** The default implementation always produces exactly one map marker at the
    ** Maryville, IL location.
    *******************************************************************************/
   @Test
   void testRender_defaultMarkerList_containsMaryville() throws QException
   {
      RenderWidgetOutput output = new USMapWidgetRenderer().render(new RenderWidgetInput());
      USMapWidgetData    data   = (USMapWidgetData) output.getWidgetData();

      List<USMapWidgetData.MapMarker> markers = data.getMapMarkerList();
      assertNotNull(markers);
      assertEquals(1, markers.size());

      USMapWidgetData.MapMarker marker = markers.get(0);
      assertEquals("maryville", marker.getName());
   }



   /*******************************************************************************
    ** USMapWidgetData should have a non-null height set by the renderer.
    *******************************************************************************/
   @Test
   void testRender_widgetData_hasHeight() throws QException
   {
      RenderWidgetOutput output = new USMapWidgetRenderer().render(new RenderWidgetInput());
      USMapWidgetData    data   = (USMapWidgetData) output.getWidgetData();

      assertNotNull(data.getHeight());
      assertThat(data.getHeight()).isNotBlank();
   }



   /*******************************************************************************
    ** generateMapMarkerList() is protected and overridable — subclass can replace
    ** it; default produces one marker.
    *******************************************************************************/
   @Test
   void testGenerateMapMarkerList_defaultReturnsOneMarker() throws QException
   {
      USMapWidgetRenderer renderer = new USMapWidgetRenderer();
      List<USMapWidgetData.MapMarker> markers = renderer.generateMapMarkerList();

      assertNotNull(markers);
      assertEquals(1, markers.size());
   }



   /*******************************************************************************
    ** A subclass that overrides generateMapMarkerList() sees its list used in render().
    *******************************************************************************/
   @Test
   void testRender_subclassCanOverrideMarkerList() throws QException
   {
      USMapWidgetRenderer customRenderer = new USMapWidgetRenderer()
      {
         @Override
         protected List<USMapWidgetData.MapMarker> generateMapMarkerList()
         {
            return (List.of());
         }
      };

      RenderWidgetOutput output = customRenderer.render(new RenderWidgetInput());
      USMapWidgetData    data   = (USMapWidgetData) output.getWidgetData();

      assertThat(data.getMapMarkerList()).isEmpty();
   }

}
