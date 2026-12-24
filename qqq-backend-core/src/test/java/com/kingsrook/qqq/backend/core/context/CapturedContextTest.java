/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2024.  Kingsrook, LLC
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

package com.kingsrook.qqq.backend.core.context;


import java.util.Stack;
import com.kingsrook.qqq.backend.core.BaseTest;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.utils.TestUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


/*******************************************************************************
 ** Unit tests for CapturedContext — covers both constructors and record
 ** component access.
 *******************************************************************************/
class CapturedContextTest extends BaseTest
{

   /*******************************************************************************
    ** Two-arg constructor stores instance and session; transaction and stack are null.
    *******************************************************************************/
   @Test
   void testTwoArgConstructor_nullTransactionAndStack()
   {
      QInstance qInstance = TestUtils.defineInstance();
      QSession  qSession  = new QSession();

      CapturedContext ctx = new CapturedContext(qInstance, qSession);

      assertSame(qInstance, ctx.qInstance());
      assertSame(qSession, ctx.qSession());
      assertNull(ctx.qBackendTransaction());
      assertNull(ctx.actionStack());
   }



   /*******************************************************************************
    ** Four-arg constructor preserves all four components exactly.
    *******************************************************************************/
   @Test
   void testFourArgConstructor_allComponentsReturned()
   {
      QInstance                qInstance    = TestUtils.defineInstance();
      QSession                 qSession     = new QSession();
      Stack<AbstractActionInput> actionStack = new Stack<>();

      CapturedContext ctx = new CapturedContext(qInstance, qSession, null, actionStack);

      assertSame(qInstance, ctx.qInstance());
      assertSame(qSession, ctx.qSession());
      assertNull(ctx.qBackendTransaction());
      assertSame(actionStack, ctx.actionStack());
   }



   /*******************************************************************************
    ** QContext.capture() produces a CapturedContext matching the live context.
    *******************************************************************************/
   @Test
   void testQContextCapture_matchesActiveContext()
   {
      QInstance qInstance = QContext.getQInstance();
      QSession  qSession  = QContext.getQSession();

      CapturedContext captured = QContext.capture();

      assertNotNull(captured);
      assertSame(qInstance, captured.qInstance());
      assertSame(qSession, captured.qSession());
   }



   /*******************************************************************************
    ** QContext.init(CapturedContext) restores the session captured before a clear.
    *******************************************************************************/
   @Test
   void testQContextInit_fromCapturedContext_restoresSession()
   {
      QSession originalSession = QContext.getQSession();
      String   originalUuid    = originalSession.getUuid();

      CapturedContext captured = QContext.capture();
      QContext.clear();

      assertNull(QContext.getQSession(), "session should be null after clear");

      QContext.init(captured);
      assertEquals(originalUuid, QContext.getQSession().getUuid(),
         "init from captured context must restore the original session uuid");
   }

}
