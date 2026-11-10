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

package com.kingsrook.qqq.middleware.javalin.specs.v1.utils;


import java.util.List;
import com.kingsrook.qqq.backend.core.model.metadata.help.QHelpContent;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.HelpContentV1;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


/*******************************************************************************
 ** Help text is converted once per distinct HTML, and to exactly what the plain
 ** conversion gives.
 *******************************************************************************/
class HtmlTextTest
{
   /*******************************************************************************
    ** The kept conversion is the plain conversion.
    *******************************************************************************/
   @Test
   void recurringHtmlGivesTheSameTextAsThePlainConversion()
   {
      for(String html : List.of("", "plain", "<p>One &amp; two.</p><p>Three.</p>", "<ul><li>a</li><li>b</li></ul>", "<p>x<script>alert(1)</script></p>", "a&nbsp;b   \n\n\n\nc"))
      {
         assertEquals(HtmlText.fromHtml(html), HtmlText.fromRecurringHtml(html));
         assertEquals(HtmlText.fromHtml(html), HtmlText.fromRecurringHtml(html));
      }
      assertNull(HtmlText.fromRecurringHtml(null));
   }



   /*******************************************************************************
    ** The same HTML is converted once: the second answer is the first object.
    ** HTML over the size bound is converted each time and not kept.
    *******************************************************************************/
   @Test
   void recurringHtmlIsConvertedOncePerDistinctHtml()
   {
      String html = "<p>converted once " + System.nanoTime() + "</p>";
      assertSame(HtmlText.fromRecurringHtml(html), HtmlText.fromRecurringHtml(new String(html)));

      String large = "<p>" + "x".repeat(HtmlText.MAX_MEMOIZED_HTML_LENGTH) + "</p>";
      String first = HtmlText.fromRecurringHtml(large);
      assertEquals(first, HtmlText.fromRecurringHtml(large));
      assertNotSame(first, HtmlText.fromRecurringHtml(large));
   }



   /*******************************************************************************
    ** The public help contract is unchanged: its text is the text of its HTML.
    *******************************************************************************/
   @Test
   void helpContentTextIsTheTextOfItsHtml()
   {
      HelpContentV1 help = new HelpContentV1(new QHelpContent().withContentAsMarkdown("**Bold** and [a link](https://example.test).\n\n- one\n- two"));
      assertEquals("<p><strong>Bold</strong> and <a rel=\"nofollow\" href=\"https://example.test\">a link</a>.</p>\n<ul>\n<li>one</li>\n<li>two</li>\n</ul>\n", help.getContentAsHtml());
      assertEquals(HtmlText.fromHtml(help.getContentAsHtml()), help.getContentAsText());
      assertEquals(help.getContentAsText(), new HelpContentV1(new QHelpContent().withContentAsMarkdown("**Bold** and [a link](https://example.test).\n\n- one\n- two")).getContentAsText());
      assertNull(new HelpContentV1(new QHelpContent()).getContentAsText());
   }
}
