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

package com.kingsrook.sampleapp;


import java.util.function.Consumer;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.AbstractQQQApplication;
import com.kingsrook.qqq.esb.connection.EsbConnectionManager;
import com.kingsrook.qqq.esb.runtime.QEsbRuntime;
import com.kingsrook.qqq.middleware.javalin.QApplicationJavalinServer;
import com.kingsrook.sampleapp.cluster.SampleClusterMode;
import com.kingsrook.sampleapp.metadata.SampleMetaDataProvider;
import io.javalin.config.JavalinConfig;
import org.apache.activemq.artemis.core.config.Configuration;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import static com.kingsrook.sampleapp.metadata.SampleMetaDataProvider.primeTestDatabase;


/*******************************************************************************
 ** Runs the sample application with a freshly populated sample database.
 *******************************************************************************/
public class SampleJavalinServer extends QApplicationJavalinServer
{
   private EmbeddedActiveMQ embeddedBroker;

   /*******************************************************************************
    **
    *******************************************************************************/
   public SampleJavalinServer()
   {
      this(new SampleMetaDataProvider());
   }



   /*******************************************************************************
    ** Sample modes share the same owned database and startup lifecycle.
    *******************************************************************************/
   public SampleJavalinServer(AbstractQQQApplication application)
   {
      super(application);
      setPort(Integer.getInteger("qqq.sample.port", 8000));

      ///////////////////////////////////////////////////////////////////////
      // the legacy unversioned API is off by default (#1152); the sample  //
      // serves it, for the Material Dashboard (-Dqqq.javalin.frontend=    //
      // material) and for its tests of the legacy API contract            //
      ///////////////////////////////////////////////////////////////////////
      setServeLegacyUnversionedMiddlewareAPI(true);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public static void main(String[] args) throws QException
   {
      new SampleJavalinServer().start();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void start() throws QException
   {
      try
      {
         //////////////////////////////////////////////////////////////////
         // in cluster mode, only the node told to prime the shared      //
         // database does so (SampleClusterMode); the others join it     //
         //////////////////////////////////////////////////////////////////
         if(SampleClusterMode.shouldPrimeDatabase())
         {
            primeTestDatabase("prime-test-database.sql");
            if(Boolean.getBoolean("qqq.sample.sharing"))
            {
               primeTestDatabase("prime-sharing-database.sql");
            }
            if(SampleClusterMode.isEnabled())
            {
               primeTestDatabase("prime-cluster-database.sql");
            }
         }
      }
      catch(Exception e)
      {
         throw new QException("Failed to initialize the sample database.", e);
      }

      try
      {
         int port = Integer.getInteger("qqq.sample.esb.port", 61616);
         String dataDirectory = "target/embedded-artemis-sample";
         Configuration configuration = new ConfigurationImpl()
            .setPersistenceEnabled(false)
            .setSecurityEnabled(false)
            .setJMXManagementEnabled(false)
            .setBindingsDirectory(dataDirectory + "/bindings")
            .setJournalDirectory(dataDirectory + "/journal")
            .setPagingDirectory(dataDirectory + "/paging")
            .setLargeMessagesDirectory(dataDirectory + "/largemessages")
            .addAcceptorConfiguration("tcp", "tcp://127.0.0.1:" + port);
         //////////////////////////////////////////////////////////////////////
         // the broker is embedded unless this node uses another node's       //
         // (qqq.sample.esb.embedded=false, cluster mode); it then connects   //
         // to qqq.sample.esb.port                                            //
         //////////////////////////////////////////////////////////////////////
         if(!"false".equalsIgnoreCase(System.getProperty("qqq.sample.esb.embedded")))
         {
            embeddedBroker = new EmbeddedActiveMQ().setConfiguration(configuration);
            embeddedBroker.start();
         }
         Consumer<JavalinConfig> customizer = getJavalinConfigCustomizer();
         if(Integer.valueOf(0).equals(getPort()))
         {
            setJavalinConfigCustomizer(config ->
            {
               //////////////////////////////////////////////////////////////////////////////
               // A wildcard ephemeral bind can overlap the broker's loopback port on macOS. //
               //////////////////////////////////////////////////////////////////////////////
               config.jetty.host = "127.0.0.1";
               if(customizer != null)
               {
                  customizer.accept(config);
               }
            });
         }
         try
         {
            super.start();
         }
         finally
         {
            setJavalinConfigCustomizer(customizer);
         }
         QEsbRuntime.getInstance().start(getQInstance());
      }
      catch(RuntimeException e)
      {
         stop();
         throw e;
      }
      catch(Exception e)
      {
         stop();
         throw new QException("Failed to start the sample server with embedded Artemis.", e);
      }
   }



   /*******************************************************************************
    ** Stop consumers before the server and broker they use.
    *******************************************************************************/
   @Override
   public void stop()
   {
      QEsbRuntime.getInstance().stop();
      EsbConnectionManager.getInstance().closeAll();
      super.stop();
      if(embeddedBroker != null)
      {
         try
         {
            embeddedBroker.stop();
         }
         catch(Exception e)
         {
            throw new IllegalStateException("Failed to stop the sample Artemis broker.", e);
         }
         finally
         {
            embeddedBroker = null;
         }
      }
   }
}
