/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2023.  Kingsrook, LLC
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


package com.kingsrook.qqq.api.model.metadata.processes;


import com.kingsrook.qqq.api.BaseTest;
import com.kingsrook.qqq.api.TestUtils;
import com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaData;
import com.kingsrook.qqq.api.model.metadata.ApiInstanceMetaDataContainer;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QNotFoundException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;


/*******************************************************************************
 ** Unit test for ApiProcessUtils
 *******************************************************************************/
class ApiProcessUtilsTest extends BaseTest
{

   /*******************************************************************************
    ** Two QInstances with the same api name and version each resolve their own
    ** process metadata - a lookup in one never returns the other's (#449).
    *******************************************************************************/
   @Test
   void testProcessLookupIsIsolatedPerInstance() throws Exception
   {
      QInstance firstInstance  = TestUtils.defineInstance();
      QInstance secondInstance = TestUtils.defineInstance();

      QProcessMetaData firstProcess  = firstInstance.getProcess(TestUtils.PROCESS_NAME_GET_PERSON_INFO);
      QProcessMetaData secondProcess = secondInstance.getProcess(TestUtils.PROCESS_NAME_GET_PERSON_INFO);
      assertNotSame(firstProcess, secondProcess);

      ///////////////////////////////////////////////////////////////////
      // resolve in the first instance (populating any cache), then in //
      // the second, then back in the first                            //
      ///////////////////////////////////////////////////////////////////
      assertSame(firstProcess, resolve(firstInstance, TestUtils.PROCESS_NAME_GET_PERSON_INFO));
      assertSame(secondProcess, resolve(secondInstance, TestUtils.PROCESS_NAME_GET_PERSON_INFO));
      assertSame(firstProcess, resolve(firstInstance, TestUtils.PROCESS_NAME_GET_PERSON_INFO));

      ///////////////////////////////////////////////////////////////////////
      // a process only one instance exposes is not found in the other one //
      ///////////////////////////////////////////////////////////////////////
      QInstance thirdInstance = TestUtils.defineInstance();
      thirdInstance.getProcesses().remove(TestUtils.PROCESS_NAME_GET_PERSON_INFO);
      assertThrows(QNotFoundException.class, () -> resolve(thirdInstance, TestUtils.PROCESS_NAME_GET_PERSON_INFO));
      assertSame(firstProcess, resolve(firstInstance, TestUtils.PROCESS_NAME_GET_PERSON_INFO));
   }



   /*******************************************************************************
    ** resolve a process by api name in the given instance
    *******************************************************************************/
   private QProcessMetaData resolve(QInstance qInstance, String processApiName) throws QNotFoundException
   {
      QContext.init(qInstance, new QSession());
      ApiInstanceMetaData apiInstanceMetaData = ApiInstanceMetaDataContainer.of(qInstance).getApiInstanceMetaData(TestUtils.API_NAME);
      return (ApiProcessUtils.getProcessMetaDataPair(apiInstanceMetaData, TestUtils.CURRENT_API_VERSION, processApiName).getB());
   }
}
