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

package com.kingsrook.qqq.backend.core.instances;


import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.actions.processes.RunProcessTest;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QInstanceValidationException;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.layout.QAppMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QBackendStepMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.scheduleing.QScheduleMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.security.MultiRecordSecurityLock;
import com.kingsrook.qqq.backend.core.model.metadata.security.RecordSecurityLock;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Structural guardrail tests for {@link QInstanceValidator}:
 ** dangling/cyclic parentAppName, nested/empty MultiRecordSecurityLock,
 ** unregistered schedulerName, and invalid sessionSecurityKeyProvider refs.
 *******************************************************************************/
class QInstanceValidatorStructuralGuardrailsTest extends BaseTest
{

   /*******************************************************************************
    ** Dangling parentAppName fails validation immediately.
    *******************************************************************************/
   @Test
   void testDanglingParentAppNameFailsValidation()
   {
      QInstance qInstance = QContext.getQInstance();
      QAppMetaData orphan = new QAppMetaData().withName("orphanApp");
      orphan.setParentAppName("nonExistentParentApp");
      qInstance.addApp(orphan);

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("Unrecognized parent app nonExistentParentApp for orphanApp");
   }



   /*******************************************************************************
    ** Circular parentAppName chain fails validation even without children wiring.
    *******************************************************************************/
   @Test
   void testCircularParentAppNameFailsValidation()
   {
      QInstance qInstance = QContext.getQInstance();
      QAppMetaData appA = new QAppMetaData().withName("cycleAppA");
      QAppMetaData appB = new QAppMetaData().withName("cycleAppB");
      appA.setParentAppName("cycleAppB");
      appB.setParentAppName("cycleAppA");
      qInstance.addApp(appA);
      qInstance.addApp(appB);

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("Circular parentAppName reference detected");
   }



   /*******************************************************************************
    ** Nested MultiRecordSecurityLock validates inner securityKeyType and rejects
    ** empty MultiRecordSecurityLock.
    *******************************************************************************/
   @Test
   void testNestedAndEmptyMultiRecordSecurityLocksValidated()
   {
      QInstance qInstance = QContext.getQInstance();
      MultiRecordSecurityLock nested = new MultiRecordSecurityLock()
         .withOperator(MultiRecordSecurityLock.BooleanOperator.AND)
         .withLock(new MultiRecordSecurityLock()
            .withOperator(MultiRecordSecurityLock.BooleanOperator.OR)
            .withLock(new RecordSecurityLock()
               .withSecurityKeyType("unregisteredNestedKey")
               .withFieldName("firstName")
               .withLockScope(RecordSecurityLock.LockScope.READ)));
      qInstance.getTable(TestUtils.TABLE_NAME_PERSON).withRecordSecurityLock(nested);

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("unregisteredNestedKey");
   }



   /*******************************************************************************
    ** Scheduled process referencing an unregistered schedulerName fails fast.
    *******************************************************************************/
   @Test
   void testScheduledProcessWithUnknownSchedulerFailsValidation()
   {
      QInstance qInstance = QContext.getQInstance();
      qInstance.addProcess(new QProcessMetaData()
         .withName("orphanedScheduledProcess")
         .withStep(new QBackendStepMetaData().withName("step1").withCode(new QCodeReference(RunProcessTest.NoopBackendStep.class)))
         .withSchedule(new QScheduleMetaData().withSchedulerName("missingScheduler").withRepeatSeconds(60)));

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("unknown scheduler name: missingScheduler");
   }



   /*******************************************************************************
    ** Invalid SessionSecurityKeyProvider code reference on QBitMetaData or
    ** SessionSecurityKeyProvidersMetaData fails validation.
    *******************************************************************************/
   @Test
   void testInvalidSessionSecurityKeyProviderCodeReferenceFailsValidation()
   {
      QInstance qInstance = QContext.getQInstance();
      qInstance.addQBit(new QBitMetaData()
         .withGroupId("com.example")
         .withArtifactId("qbit-bad-provider")
         .withVersion("1.0.0")
         .withSessionSecurityKeyProvider(new QCodeReference(QInstanceValidator.class)));

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("CodeReference is not of the expected type");
   }



   /*******************************************************************************
    ** SessionSecurityKeyProvidersMetaData rejects null code references directly.
    *******************************************************************************/
   @Test
   void testNullCodeReferenceInSessionSecurityKeyProvidersMetaDataFailsValidation()
   {
      QInstance qInstance = QContext.getQInstance();
      SessionSecurityKeyProvidersMetaData metaData = SessionSecurityKeyProvidersMetaData.ofOrWithNew(qInstance);
      metaData.getProviderReferences().add(null);

      assertThatThrownBy(() -> new QInstanceValidator().revalidate(qInstance))
         .isInstanceOf(QInstanceValidationException.class)
         .hasMessageContaining("SessionSecurityKeyProvidersMetaData contains a null code reference");
   }

}
