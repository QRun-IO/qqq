/*
 * Copyright (c) 2026 QRunIO, LLC
 * SPDX-License-Identifier: Apache-2.0
 */

package com.example;

import java.util.List;
import com.kingsrook.qbits.cdn.CdnQBitConfig;
import com.kingsrook.qbits.cdn.CdnQBitProducer;
import com.kingsrook.qbits.cdn.model.CdnTables;
import com.kingsrook.qbits.cdn.processes.CdnProcesses;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.model.metadata.QAuthenticationType;
import com.kingsrook.qqq.backend.core.model.metadata.QBackendMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.QAuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.modules.backend.implementations.memory.MemoryBackendModule;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Validate the packaged CDN integration against its transitive Core dependency. */
class CdnConsumerTest
{
   /** Check both JAR origins and the version exposed to the host. */
   @Test
   void resolvesTheExpectedLibraries()
   {
      assertTrue(QInstance.class.getProtectionDomain().getCodeSource().getLocation().getPath()
         .endsWith("/qqq-backend-core-4.3.0-RC.1.jar"));
      assertTrue(CdnQBitProducer.class.getProtectionDomain().getCodeSource().getLocation().getPath()
         .endsWith("/qbit-cdn-0.2.0-RC.1.jar"));
      assertEquals("0.2.0-RC.1", new CdnQBitProducer().getQBitMetaData().getVersion());
   }

   /** Build a memory-backed application and verify the CDN metadata. */
   @Test
   void registersPurgeActionsInARealInstance() throws Exception
   {
      QInstance instance = new QInstance();
      instance.withInstanceDefaultAuthentication(new QAuthenticationMetaData()
         .withName("anonymous").withType(QAuthenticationType.FULLY_ANONYMOUS));
      instance.addBackend(new QBackendMetaData().withName("memory").withBackendType(MemoryBackendModule.class));
      instance.addTable(new QTableMetaData().withName("article").withBackendName("memory")
         .withPrimaryKeyField("id").withField(new QFieldMetaData("id", QFieldType.INTEGER)));
      new CdnQBitProducer().withQBitConfig(new CdnQBitConfig().withBackendName("memory")
         .withPurgeableTables(List.of("article")).withOpenWhenAnonymous(true)).produce(instance);
      new QInstanceValidator().validate(instance);
      assertEquals(9, CdnTables.ALL.size());
      for(String table : CdnTables.ALL)
      {
         assertNotNull(instance.getTable(table), table);
      }
      assertEquals("article", instance.getProcess(CdnProcesses.PURGE_PREFIX + "article").getTableName());
      assertFalse(instance.getRecordChangeListeners().isEmpty());
   }
}
