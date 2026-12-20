/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.model.metadata.help;


import java.util.List;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


/*******************************************************************************
 ** Unit test for QHelpContent 
 *******************************************************************************/
class QHelpContentTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testGetContentAsHtml()
   {
      assertNull(new QHelpContent().withFormat(null).withContent(null).getContentAsHtml());
      assertNull(new QHelpContent().withFormat(HelpFormat.MARKDOWN).withContent(null).getContentAsHtml());
      assertNull(new QHelpContent().withFormat(HelpFormat.HTML).withContent(null).getContentAsHtml());
      assertNull(new QHelpContent().withFormat(HelpFormat.TEXT).withContent(null).getContentAsHtml());

      assertEquals("<p><em>hi</em></p>\n", new QHelpContent().withFormat(HelpFormat.MARKDOWN).withContent("*hi*").getContentAsHtml());
      assertEquals("<i>hi</i>", new QHelpContent().withFormat(HelpFormat.HTML).withContent("<i>hi</i>").getContentAsHtml());
      assertEquals("hi", new QHelpContent().withFormat(HelpFormat.TEXT).withContent("hi").getContentAsHtml());
      assertEquals("*hi*", new QHelpContent().withFormat(HelpFormat.TEXT).withContent("*hi*").getContentAsHtml());
      assertEquals("*hi*", new QHelpContent().withFormat(null).withContent("*hi*").getContentAsHtml());
   }



   /*******************************************************************************
    ** Markdown escapes raw HTML and drops unsafe link schemes.
    *******************************************************************************/
   @Test
   void safeMarkdownAndDerivedSummaries()
   {
      String html = new QHelpContent().withContentAsMarkdown("<script>alert(1)</script>\n\n[click](javascript:alert(1))").getContentAsHtml();
      assertThat(html).contains("&lt;script&gt;").doesNotContain("<script>", "href=\"javascript:");
      assertEquals("First sentence.", new QHelpContent().withContentAsMarkdown("**First** sentence. Second sentence.").getSummaryOrDerived());
      assertEquals("One & two.", new QHelpContent().withContentAsHTML("<p>One &amp; two.</p><p>Three.</p>").getSummaryOrDerived());
      assertEquals("Explicit", new QHelpContent("Long body").withSummary("Explicit").getSummaryOrDerived());
      assertThat(new QHelpContent("a".repeat(250)).getSummaryOrDerived()).hasSize(200).endsWith("…");
      assertEquals("", new QHelpContent().getSummaryOrDerived());
      QHelpContent original = new QHelpContent("body").withSummary("summary").withPermissionName("private").withClientChannel("web");
      assertEquals("summary", original.clone().getSummary());
      assertEquals("private", original.clone().getPermissionName());
      assertThat(JsonUtils.toJson(original)).doesNotContain("permissionName", "clientChannel");
   }



   /*******************************************************************************
    ** The same Markdown is rendered once (the second answer is the first object),
    ** other text is rendered on its own, and text over the size bound is rendered
    ** each time and not kept.
    *******************************************************************************/
   @Test
   void markdownIsRenderedOncePerDistinctText()
   {
      String markdown = "*rendered once* " + System.nanoTime();
      String first    = new QHelpContent().withContentAsMarkdown(markdown).getContentAsHtml();
      assertEquals("<p><em>rendered once</em> " + markdown.substring(markdown.lastIndexOf(' ') + 1) + "</p>\n", first);
      assertSame(first, new QHelpContent().withContentAsMarkdown(new String(markdown)).getContentAsHtml());
      assertEquals("<p><strong>other</strong></p>\n", new QHelpContent().withContentAsMarkdown("**other**").getContentAsHtml());

      String large      = "a ".repeat(QHelpContent.MAX_MEMOIZED_MARKDOWN_LENGTH);
      String largeFirst = new QHelpContent().withContentAsMarkdown(large).getContentAsHtml();
      assertEquals(largeFirst, new QHelpContent().withContentAsMarkdown(large).getContentAsHtml());
      assertNotSame(largeFirst, new QHelpContent().withContentAsMarkdown(large).getContentAsHtml());
   }



   /*******************************************************************************
    ** Keeping rendered Markdown never freezes a reference: the text is resolved
    ** against the live metadata first, so a changed label gives new HTML. Text
    ** without a reference comes back as the same String.
    *******************************************************************************/
   @Test
   void referencesAreResolvedBeforeTheKeptRendering()
   {
      QInstance      instance = QContext.getQInstance();
      QTableMetaData table    = instance.getTable(TestUtils.TABLE_NAME_PERSON_MEMORY);
      QHelpContent   raw      = new QHelpContent().withContentAsMarkdown("Open **{{label:" + table.getName() + "}}**.");

      table.setLabel("People");
      assertEquals("<p>Open <strong>People</strong>.</p>\n", HelpContentVisibility.filter(List.of(raw)).getFirst().getContentAsHtml());
      assertEquals("<p>Open <strong>People</strong>.</p>\n", HelpContentVisibility.filter(List.of(raw)).getFirst().getContentAsHtml());
      table.setLabel("Folks");
      assertEquals("<p>Open <strong>Folks</strong>.</p>\n", HelpContentVisibility.filter(List.of(raw)).getFirst().getContentAsHtml());
      assertEquals("Open **{{label:" + table.getName() + "}}**.", raw.getContent());

      HelpTextRenderer renderer = new HelpTextRenderer(instance);
      String           plain    = "No reference here, only a { brace } or two.";
      assertSame(plain, renderer.render(plain));
      assertNull(renderer.render(null));
   }
}
