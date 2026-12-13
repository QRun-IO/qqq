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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin;


import java.util.List;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizerInterface;
import com.kingsrook.qqq.backend.core.actions.customizers.TableCustomizers;
import com.kingsrook.qqq.backend.core.actions.processes.BackendStep;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepInput;
import com.kingsrook.qqq.backend.core.model.actions.processes.RunBackendStepOutput;
import com.kingsrook.qqq.backend.core.model.actions.tables.QueryOrGetInputInterface;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** Regression tests (Auth Review A-12, A-13) on the standalone legacy server:
 ** a wrapped permission failure in a legacy process is a 403 (not an ordinary
 ** 200 process result), and a permission failure found before a download
 ** streams is a 403 through the common error mapping - with no internal detail
 ** and no download headers.
 *******************************************************************************/
class QJavalinLegacyAuthErrorMappingTest extends QJavalinTestBase
{
   private static final String INTERNAL_DETAIL = "internal-wrapper-detail-7d1f";
   private static final String PROCESS_NAME    = "wrappedPermissionDenied";



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void setUpClient()
   {
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterEach
   void tearDown()
   {
      QJavalinImplementation.getQInstance().getTable("person").getCustomizers().remove(TableCustomizers.POST_QUERY_RECORD.getRole());
      QJavalinImplementation.getQInstance().getProcesses().remove(PROCESS_NAME);
      Unirest.config().reset().clearDefaultHeaders().enableCookieManagement(false);
   }



   /*******************************************************************************
    ** A legacy process step that fails with a wrapped permission failure answers
    ** 403 with the safe public message only.
    *******************************************************************************/
   @Test
   void wrappedPermissionFailureInLegacyProcessIs403()
   {
      QJavalinImplementation.getQInstance().addProcess(new QProcessMetaData()
         .withName(PROCESS_NAME)
         .withStep(new QBackendStepMetaData().withName("deny").withCode(new QCodeReference(WrappedDenyStep.class))));

      HttpResponse<String> response = Unirest.post(BASE_URL + "/processes/" + PROCESS_NAME + "/init")
         .header("Cookie", "sessionId=" + UUID.randomUUID()).asString();
      assertThat(response.getStatus()).as(response.getBody()).isEqualTo(403);
      assertThat(response.getBody()).doesNotContain(INTERNAL_DETAIL).doesNotContain("QException");
      assertThat(new JSONObject(response.getBody()).getString("error")).isEqualTo("Permission denied for this data.");
   }



   /*******************************************************************************
    ** A permission failure before the first byte of a legacy export is a 403
    ** JSON error, not a 200 download carrying an error message.
    *******************************************************************************/
   @Test
   void preStreamPermissionFailureInLegacyExportIs403()
   {
      QJavalinImplementation.getQInstance().getTable("person").withCustomizer(TableCustomizers.POST_QUERY_RECORD, new QCodeReference(WrappedDenyPostQuery.class));

      HttpResponse<String> response = Unirest.get(BASE_URL + "/data/person/export?format=csv&omitHeaderRow=true").asString();
      assertThat(response.getStatus()).as(response.getBody()).isEqualTo(403);
      assertThat(response.getHeaders().getFirst("Content-Disposition")).isEmpty();
      assertThat(response.getBody()).doesNotContain(INTERNAL_DETAIL).doesNotContain("Error generating report");
      assertThat(new JSONObject(response.getBody()).getString("error")).isEqualTo("Permission denied for this data.");
   }



   /*******************************************************************************
    ** Fails with a permission failure wrapped in an internal exception.
    *******************************************************************************/
   public static class WrappedDenyStep implements BackendStep
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public void run(RunBackendStepInput input, RunBackendStepOutput output) throws QException
      {
         throw (new QException(INTERNAL_DETAIL, new QPermissionDeniedException("Permission denied for this data.")));
      }
   }



   /*******************************************************************************
    ** Fails every query of the table with a wrapped permission failure.
    *******************************************************************************/
   public static class WrappedDenyPostQuery implements TableCustomizerInterface
   {
      /*******************************************************************************
       **
       *******************************************************************************/
      @Override
      public List<QRecord> postQuery(QueryOrGetInputInterface queryInput, List<QRecord> records) throws QException
      {
         throw (new QException(INTERNAL_DETAIL, new QPermissionDeniedException("Permission denied for this data.")));
      }
   }
}
