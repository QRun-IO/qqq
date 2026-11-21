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

package com.kingsrook.qqq.middleware.javalin;


import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.instances.AbstractQQQApplication;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.audits.AuditsMetaDataProvider;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.C3P0PooledConnectionProvider;
import com.kingsrook.qqq.backend.module.rdbms.jdbc.ConnectionManager;
import com.kingsrook.qqq.backend.module.rdbms.model.metadata.RDBMSBackendMetaData;
import org.json.JSONArray;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The startup check asks the database through the application's own
 ** connection pool.  An application starts on a thread with no QContext; a
 ** connection taken there, outside the instance's context, comes from a second
 ** pool that the application never uses again and that nothing closes.
 *******************************************************************************/
class StandardDateColumnsCheckPoolTest
{
   private static final String URL = "jdbc:h2:mem:standard_dates_pool;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE";



   /*******************************************************************************
    ** After the application started and ran a query there is one pool for its
    ** backend, the instance's; after it stopped there is none.
    *******************************************************************************/
   @Test
   void testOnePoolPerBackendAfterStartAndNoneAfterStop() throws Exception
   {
      /////////////////////////////////////////////////////////////////////////////////
      // starting a server sets process-wide state that other tests read: put it back //
      /////////////////////////////////////////////////////////////////////////////////
      boolean sessionCookieHttpOnly = QJavalinImplementation.getSessionCookieHttpOnly();
      try(Connection keepAlive = DriverManager.getConnection(URL, "sa", ""); Statement statement = keepAlive.createStatement())
      {
         statement.execute("CREATE TABLE `audit` (`id` BIGINT AUTO_INCREMENT PRIMARY KEY, `auditTableId` INT, `auditUserId` INT, `recordId` INT, `message` VARCHAR(250), `timestamp` TIMESTAMP, `createDate` TIMESTAMP, `modifyDate` TIMESTAMP)");
         statement.execute("CREATE TABLE `auditDetail` (`id` BIGINT AUTO_INCREMENT PRIMARY KEY, `auditId` BIGINT, `message` VARCHAR(250), `fieldName` VARCHAR(100), `oldValue` VARCHAR(250), `newValue` VARCHAR(250), `createDate` TIMESTAMP, `modifyDate` TIMESTAMP)");
         statement.execute("CREATE TABLE `auditTable` (`id` INT AUTO_INCREMENT PRIMARY KEY, `name` VARCHAR(250), `label` VARCHAR(250), `createDate` TIMESTAMP, `modifyDate` TIMESTAMP)");
         statement.execute("CREATE TABLE `auditUser` (`id` INT AUTO_INCREMENT PRIMARY KEY, `name` VARCHAR(250), `createDate` TIMESTAMP, `modifyDate` TIMESTAMP)");

         AbstractQQQApplication application = new AbstractQQQApplication()
         {
            /***************************************************************************
             *
             ***************************************************************************/
            @Override
            public QInstance defineQInstance() throws QException
            {
               QInstance            instance = new QInstance();
               RDBMSBackendMetaData backend  = new RDBMSBackendMetaData().withName("database").withVendor(RDBMSBackendMetaData.VENDOR_H2).withUsername("sa").withPassword("");
               backend.setJdbcUrl(URL);
               backend.setConnectionProvider(new QCodeReference(C3P0PooledConnectionProvider.class));
               instance.addBackend(backend);
               instance.registerAuthenticationProvider(AuthScope.instanceDefault(), new QAuthenticationMetaData().withName("anon").withType(QAuthenticationType.FULLY_ANONYMOUS));
               new AuditsMetaDataProvider().defineAll(instance, "database", null);
               return (instance);
            }
         };

         /////////////////////////////////////////////////////////////////////////
         // as an application starts: nothing in the context of this thread    //
         /////////////////////////////////////////////////////////////////////////
         ConnectionManager.resetConnectionProviders();
         QContext.clear();
         assertThat(ConnectionManager.dumpConnectionProviderDebug().length()).isZero();

         QApplicationLauncher launcher = QApplicationLauncher.run(application, new QApplicationLauncherConfig()
            .withRegisterShutdownHook(false)
            .withServerCustomizer(server -> server.withPort(6297).withServeFrontendMaterialDashboard(false).withServeFrontendNext(false)));
         try
         {
            QInstance instance = launcher.getQInstance();
            QContext.init(instance, new QSystemUserSession(instance));
            new QueryAction().execute(new QueryInput(AuditsMetaDataProvider.TABLE_NAME_AUDIT_USER));
            QContext.clear();

            JSONArray pools = ConnectionManager.dumpConnectionProviderDebug();
            assertThat(pools.length()).as("pools after start and one query: " + pools).isEqualTo(1);
            assertThat(ConnectionManager.dumpConnectionProviderDebug(instance).length()).as("the one pool is the instance's").isEqualTo(1);
         }
         finally
         {
            launcher.stop();
         }

         assertThat(ConnectionManager.dumpConnectionProviderDebug().length()).as("pools after stop: " + ConnectionManager.dumpConnectionProviderDebug()).isZero();
      }
      finally
      {
         ConnectionManager.resetConnectionProviders();
         QJavalinImplementation.setSessionCookieHttpOnly(sessionCookieHttpOnly);
      }
   }
}
