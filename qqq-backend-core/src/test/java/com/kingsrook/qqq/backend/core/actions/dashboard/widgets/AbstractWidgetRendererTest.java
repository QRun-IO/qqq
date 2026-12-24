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
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetInput;
import com.kingsrook.qqq.backend.core.model.actions.widgets.RenderWidgetOutput;
import com.kingsrook.qqq.backend.core.model.dashboard.widgets.RawHTML;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.QWidgetMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.WidgetDropdownData;
import com.kingsrook.qqq.backend.core.model.metadata.dashboard.WidgetDropdownType;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for AbstractWidgetRenderer.setupDropdowns() — covers the
 ** DATE_PICKER required-selection validation path and the optional (non-required)
 ** happy path.  PVS-based paths require a fully configured QInstance and are
 ** covered by integration tests in the renderer subclass tests.
 *******************************************************************************/
class AbstractWidgetRendererTest extends BaseTest
{

   /////////////////////////////////////////////////////////////////////////////
   // Minimal concrete subclass so we can call the protected setupDropdowns() //
   // directly.                                                                //
   /////////////////////////////////////////////////////////////////////////////
   static class StubRenderer extends AbstractWidgetRenderer
   {
      @Override
      public RenderWidgetOutput render(RenderWidgetInput input) throws QException
      {
         return new RenderWidgetOutput(null);
      }

      /*******************************************************************************
       ** Expose the protected method for white-box testing.
       *******************************************************************************/
      boolean callSetupDropdowns(RenderWidgetInput input, QWidgetMetaData meta, RawHTML data) throws QException
      {
         return setupDropdowns(input, meta, data);
      }
   }


   /*******************************************************************************
    ** A required DATE_PICKER with no query param at all must return false and set
    ** a non-null dropdownNeedsSelectedText on the widget data.
    *******************************************************************************/
   @Test
   void testSetupDropdowns_requiredDatePicker_missingParam_returnsFalseWithMessage() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("startDate")
               .withLabel("Start Date")
               .withType(WidgetDropdownType.DATE_PICKER)
               .withIsRequired(true)));

      RenderWidgetInput input = new RenderWidgetInput();
      RawHTML           data  = new RawHTML();

      boolean result = renderer.callSetupDropdowns(input, meta, data);

      assertFalse(result, "Must return false when a required dropdown has no selection");
      assertNotNull(data.getDropdownNeedsSelectedText());
      assertThat(data.getDropdownNeedsSelectedText()).contains("Start Date");
   }



   /*******************************************************************************
    ** A required DATE_PICKER whose query param is blank (empty string) must also
    ** return false — blank is treated the same as absent.
    *******************************************************************************/
   @Test
   void testSetupDropdowns_requiredDatePicker_blankParam_returnsFalse() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("endDate")
               .withLabel("End Date")
               .withType(WidgetDropdownType.DATE_PICKER)
               .withIsRequired(true)));

      RenderWidgetInput input = new RenderWidgetInput();
      input.addQueryParam("endDate", "   ");
      RawHTML data = new RawHTML();

      boolean result = renderer.callSetupDropdowns(input, meta, data);

      assertFalse(result);
      assertThat(data.getDropdownNeedsSelectedText()).contains("End Date");
   }



   /*******************************************************************************
    ** A required DATE_PICKER with a valid (non-blank) param must return true and
    ** leave dropdownNeedsSelectedText null.
    *******************************************************************************/
   @Test
   void testSetupDropdowns_requiredDatePicker_validParam_returnsTrue() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("reportDate")
               .withLabel("Report Date")
               .withType(WidgetDropdownType.DATE_PICKER)
               .withIsRequired(true)));

      RenderWidgetInput input = new RenderWidgetInput();
      input.addQueryParam("reportDate", "2025-01-15");
      RawHTML data = new RawHTML();

      boolean result = renderer.callSetupDropdowns(input, meta, data);

      assertTrue(result);
      assertNull(data.getDropdownNeedsSelectedText());
   }



   /*******************************************************************************
    ** A non-required DATE_PICKER with no param must still return true — the
    ** widget can render without a selection.
    *******************************************************************************/
   @Test
   void testSetupDropdowns_optionalDatePicker_missingParam_returnsTrue() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("filterDate")
               .withLabel("Filter Date")
               .withType(WidgetDropdownType.DATE_PICKER)
               .withIsRequired(false)));

      RenderWidgetInput input = new RenderWidgetInput();
      RawHTML           data  = new RawHTML();

      boolean result = renderer.callSetupDropdowns(input, meta, data);

      assertTrue(result);
      assertNull(data.getDropdownNeedsSelectedText());
   }



   /*******************************************************************************
    ** When two required DATE_PICKER dropdowns are both missing their selections the
    ** message must name both labels joined with "and".
    *******************************************************************************/
   @Test
   void testSetupDropdowns_multipleRequiredDatePickers_bothMissing_messageNamesAll() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("fromDate").withLabel("From Date")
               .withType(WidgetDropdownType.DATE_PICKER).withIsRequired(true),
            new WidgetDropdownData()
               .withName("toDate").withLabel("To Date")
               .withType(WidgetDropdownType.DATE_PICKER).withIsRequired(true)));

      RenderWidgetInput input = new RenderWidgetInput();
      RawHTML           data  = new RawHTML();

      boolean result = renderer.callSetupDropdowns(input, meta, data);

      assertFalse(result);
      assertThat(data.getDropdownNeedsSelectedText())
         .contains("From Date")
         .contains("To Date")
         .contains("dropdowns");
   }



   /*******************************************************************************
    ** No dropdowns configured at all — must return true (nothing required).
    *******************************************************************************/
   @Test
   void testSetupDropdowns_noDropdowns_returnsTrue() throws QException
   {
      StubRenderer    renderer = new StubRenderer();
      QWidgetMetaData meta     = new QWidgetMetaData().withName("emptyWidget");
      RawHTML         data     = new RawHTML();

      boolean result = renderer.callSetupDropdowns(new RenderWidgetInput(), meta, data);

      assertTrue(result);
      assertNull(data.getDropdownNeedsSelectedText());
   }



   /*******************************************************************************
    ** The dropdown name, label, and data lists on the widget data must be
    ** populated even when setupDropdowns returns false.
    *******************************************************************************/
   @Test
   void testSetupDropdowns_listsPopulatedEvenOnFalseReturn() throws QException
   {
      StubRenderer renderer = new StubRenderer();

      QWidgetMetaData meta = new QWidgetMetaData()
         .withName("testWidget")
         .withDropdowns(List.of(
            new WidgetDropdownData()
               .withName("myDate").withLabel("My Date")
               .withType(WidgetDropdownType.DATE_PICKER).withIsRequired(true)));

      RenderWidgetInput input = new RenderWidgetInput();
      RawHTML           data  = new RawHTML();

      renderer.callSetupDropdowns(input, meta, data);

      assertThat(data.getDropdownNameList()).containsExactly("myDate");
      assertThat(data.getDropdownLabelList()).containsExactly("My Date");
      assertThat(data.getDropdownDataList()).hasSize(1);
   }

}
