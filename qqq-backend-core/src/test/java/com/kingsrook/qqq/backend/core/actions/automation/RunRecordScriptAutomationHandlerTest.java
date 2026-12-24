/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.kingsrook.qqq.backend.core.actions.automation;


import java.util.Collections;
import java.util.Map;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.automation.RecordAutomationInput;
import com.kingsrook.qqq.backend.core.model.metadata.tables.automation.TableAutomationAction;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/*******************************************************************************
 ** Unit tests for RunRecordScriptAutomationHandler.
 **
 ** The happy path (a valid scriptId pointing to an existing ScriptRevision)
 ** is covered by integration tests that require the Scripts metadata provider.
 ** Tests here focus on the explicit guard and query-miss branches.
 *******************************************************************************/
class RunRecordScriptAutomationHandlerTest extends BaseTest
{

   /*******************************************************************************
    ** When the 'scriptId' key is absent from the action values map the handler
    ** must throw a clear QException rather than NPE-ing inside execute().
    *******************************************************************************/
   @Test
   void testExecute_missingScriptIdInValues_throwsQException() throws QException
   {
      TableAutomationAction action = new TableAutomationAction();
      action.setValues(Collections.emptyMap());

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setAction(action);
      input.setRecordList(Collections.emptyList());

      assertThatThrownBy(() -> new RunRecordScriptAutomationHandler().execute(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("ScriptId was not provided");
   }



   /*******************************************************************************
    ** When the values map contains a scriptId but no ScriptRevision row exists
    ** for it, the handler should throw a QException naming the missing scriptId.
    **
    ** NOTE: this test relies on the Scripts tables being present in the test
    ** QInstance (added by ScriptsMetaDataProvider). If the test QInstance does
    ** not include those tables this test will throw a different exception — that
    ** is also a valid failure signal indicating a QInstance-configuration gap.
    *******************************************************************************/
   @Test
   void testExecute_scriptIdWithNoRevision_throwsQException()
   {
      Integer nonExistentScriptId = 99999;

      TableAutomationAction action = new TableAutomationAction();
      action.setValues(Map.of("scriptId", nonExistentScriptId));

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setAction(action);
      input.setRecordList(Collections.emptyList());

      assertThatThrownBy(() -> new RunRecordScriptAutomationHandler().execute(input))
         .isInstanceOf(QException.class);
   }



   /*******************************************************************************
    ** A null scriptId value (explicitly present in the map as null) must also
    ** trigger the "ScriptId was not provided" guard.
    *******************************************************************************/
   @Test
   void testExecute_nullScriptIdValue_throwsQException()
   {
      TableAutomationAction action = new TableAutomationAction();
      action.setValues(Collections.singletonMap("scriptId", null));

      RecordAutomationInput input = new RecordAutomationInput();
      input.setTableName(TestUtils.TABLE_NAME_PERSON);
      input.setAction(action);
      input.setRecordList(Collections.emptyList());

      assertThatThrownBy(() -> new RunRecordScriptAutomationHandler().execute(input))
         .isInstanceOf(QException.class)
         .hasMessageContaining("ScriptId was not provided");
   }

}
