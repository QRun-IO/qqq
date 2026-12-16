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

package com.kingsrook.qqq.backend.core.actions.templates;


import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.templates.ConvertHtmlToPdfInput;
import com.kingsrook.qqq.backend.core.model.actions.templates.RenderTemplateInput;
import com.kingsrook.qqq.backend.core.model.actions.templates.RenderTemplateOutput;
import com.kingsrook.qqq.backend.core.model.templates.TemplateType;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit test for ConvertHtmlToPdfAction
 *******************************************************************************/
class ConvertHtmlToPdfActionTest extends BaseTest
{

   /*******************************************************************************
    **
    *******************************************************************************/
   @Test
   void testRenderTemplateWithStandardAndCustomFonts() throws QException, IOException
   {
      RenderTemplateInput renderTemplateInput = new RenderTemplateInput();
      renderTemplateInput.setCode("""
         <html>
             <head>
                 <style>
                     .center_div {
                         border: 1px solid gray;
                         margin-left: auto;
                         margin-right: auto;
                         width: 90%;
                         background-color: #d0f0f6;
                         text-align: left;
                         padding: 8px;
                         font-family: Helvetica;
                     }
                 </style>
                 <link href="styles/styles.css" rel="stylesheet">
             </head>
             <body>
                 <div class="center_div">
                     <h1>
                        <img src="images/qqq-logo-2.png" width=50>
                        Hello, $name
                     </h1>
                     <div class="myclass">
                         <p>This is a test of converting HTML to PDF!!</p>
                         <p>This is &nbsp; a line with &bull; some entities &lt;</p>
                         <p style="font-family: SF-Pro; font-size: 24px;">(btw, is this in SF-Pro???)</p>
                     </div>
                 </div>
             </body>
         </html>
         """);
      renderTemplateInput.setTemplateType(TemplateType.VELOCITY);
      renderTemplateInput.setContext(Map.of("name", "Darin"));
      RenderTemplateOutput renderTemplateOutput = new RenderTemplateAction().execute(renderTemplateInput);

      ConvertHtmlToPdfInput input = new ConvertHtmlToPdfInput();
      input.setHtml(renderTemplateOutput.getResult());

      ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
      input.setOutputStream(outputStream);

      String resourceDir = "src/test/resources/actions/templates";
      input.withCustomFont("SF-Pro", Path.of(resourceDir + "/fonts/SF-Pro-Rounded-Regular.otf"));
      input.withBasePath(Path.of(resourceDir));

      new ConvertHtmlToPdfAction().execute(input);
      try(PDDocument pdf = PDDocument.load(outputStream.toByteArray()))
      {
         String text = new PDFTextStripper().getText(pdf);
         assertTrue(text.contains("Hello, Darin"));
         assertTrue(text.contains("SF-Pro"));
      }
   }

}
