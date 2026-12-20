/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.middleware.javalin.specs;


import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryRecordStore;
import com.kingsrook.qqq.middleware.javalin.QJavalinImplementation;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.v1.MiddlewareVersionV1;
import io.javalin.Javalin;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;


/*******************************************************************************
 **
 *******************************************************************************/
public abstract class SpecTestBase
{
   protected static int PORT;

   protected static Javalin service;
   protected QInstance serverQInstance;



   /***************************************************************************
    **
    ***************************************************************************/
   protected abstract AbstractEndpointSpec<?, ?, ?> getSpec();



   /***************************************************************************
    **
    ***************************************************************************/
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return (Collections.emptyList());
   }



   /***************************************************************************
    **
    ***************************************************************************/
   protected abstract String getVersion();



   /***************************************************************************
    **
    ***************************************************************************/
   protected String getBaseUrlAndPath()
   {
      return "http://localhost:" + PORT + "/qqq/" + getVersion();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   @AfterEach
   void beforeAndAfterEach()
   {
      MemoryRecordStore.fullReset();

      /////////////////////////////////////////////////////////////////////////
      // session cookies are a JVM-wide static, and QApplicationJavalinServer //
      // .start() turns HttpOnly on (e.g. in QApplicationLauncherTest); put   //
      // the default back so a spec sees the same cookies in any test order. //
      // A test that wants HttpOnly sets it itself.                           //
      /////////////////////////////////////////////////////////////////////////
      QJavalinImplementation.setSessionCookieHttpOnly(false);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @BeforeEach
   void beforeEach() throws Exception
   {
      //////////////////////////////////////////////////////////////////////
      // Restart each fixture and let the OS reserve an available port.  //
      // A guessed or incremented port may belong to an unrelated server. //
      //////////////////////////////////////////////////////////////////////
      if(service != null)
      {
         service.stop();
         service = null;
      }

      if(service == null)
      {
         service = Javalin.create(config ->
            {
               try
               {
                  serverQInstance = defineQInstance();
                  primeTestData(serverQInstance);
               }
               catch(Exception e)
               {
                  throw new RuntimeException(e);
               }

               AtomicReference<AbstractMiddlewareVersion> middlewareVersionRef = new AtomicReference<>();
               QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
                  middlewareVersionRef.set(getMiddlewareVersion()));
               AbstractMiddlewareVersion middlewareVersion = middlewareVersionRef.get();

               AbstractEndpointSpec<?, ?, ?> spec = getSpec();
               spec.setQInstance(serverQInstance);

               String versionBasePath = middlewareVersion.getVersionBasePath();
               config.routes.apiBuilder(() -> spec.defineRoute(middlewareVersion, versionBasePath));

               for(AbstractEndpointSpec<?, ?, ?> additionalSpec : getAdditionalSpecs())
               {
                  additionalSpec.setQInstance(serverQInstance);
                  config.routes.apiBuilder(() -> additionalSpec.defineRoute(middlewareVersion, versionBasePath));
               }
            }
         ).start(0);
         PORT = service.port();
      }
   }



   /***************************************************************************
    **
    ***************************************************************************/
   protected void primeTestData(QInstance qInstance) throws Exception
   {
      TestUtils.primeTestDatabase();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   protected AbstractMiddlewareVersion getMiddlewareVersion()
   {
      // todo - when we introduce v2, idk...
      // there is getVersion method in the specs, i guess we could switch on that...
      return new MiddlewareVersionV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   protected QInstance defineQInstance() throws QException
   {
      return (TestUtils.defineInstance());
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @AfterAll
   static void afterAll()
   {
      if(service != null)
      {
         service.stop();
         service = null;
      }
   }

}
