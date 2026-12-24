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

package com.kingsrook.qqq.backend.core.actions.scripts.logging;


import com.kingsrook.qqq.backend.core.model.actions.scripts.ExecuteCodeInput;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for the lightweight script execution loggers:
 **   NoopCodeExecutionLogger, SystemOutExecutionLogger, Log4jCodeExecutionLogger.
 *******************************************************************************/
class ScriptExecutionLoggersTest
{

   /////////////////////////////////////////////////////////////////////////////
   // Shared helper                                                           //
   /////////////////////////////////////////////////////////////////////////////

   private ExecuteCodeInput buildInput(String scriptName)
   {
      ExecuteCodeInput input = new ExecuteCodeInput();
      input.setCodeReference(new QCodeReference().withName(scriptName));
      return (input);
   }



   ///////////////////////////////////////////////////////////////////////////
   // NoopCodeExecutionLogger                                                //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** All NoopCodeExecutionLogger methods are no-ops — none should throw.
    *******************************************************************************/
   @Test
   void testNoop_allMethodsCompleteWithoutException()
   {
      NoopCodeExecutionLogger logger = new NoopCodeExecutionLogger();
      assertDoesNotThrow(() ->
      {
         logger.acceptExecutionStart(buildInput("testScript"));
         logger.acceptLogLine("a log line");
         logger.acceptException(new RuntimeException("boom"));
         logger.acceptExecutionEnd("result");
      });
   }



   /*******************************************************************************
    ** NoopCodeExecutionLogger accepts null arguments without throwing.
    *******************************************************************************/
   @Test
   void testNoop_nullArguments_noException()
   {
      NoopCodeExecutionLogger logger = new NoopCodeExecutionLogger();
      assertDoesNotThrow(() ->
      {
         logger.acceptLogLine(null);
         logger.acceptException(null);
         logger.acceptExecutionEnd(null);
      });
   }



   ///////////////////////////////////////////////////////////////////////////
   // SystemOutExecutionLogger                                               //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** SystemOutExecutionLogger.acceptExecutionStart does not throw.
    *******************************************************************************/
   @Test
   void testSystemOut_acceptExecutionStart_noException()
   {
      SystemOutExecutionLogger logger = new SystemOutExecutionLogger();
      assertDoesNotThrow(() -> logger.acceptExecutionStart(buildInput("myScript")));
   }



   /*******************************************************************************
    ** acceptLogLine prints to stdout without throwing.
    *******************************************************************************/
   @Test
   void testSystemOut_acceptLogLine_noException()
   {
      SystemOutExecutionLogger logger = new SystemOutExecutionLogger();
      logger.acceptExecutionStart(buildInput("myScript"));

      assertDoesNotThrow(() -> logger.acceptLogLine("line one"));
   }



   /*******************************************************************************
    ** acceptException prints to stdout/stderr without throwing.
    *******************************************************************************/
   @Test
   void testSystemOut_acceptException_noException()
   {
      SystemOutExecutionLogger logger = new SystemOutExecutionLogger();
      logger.acceptExecutionStart(buildInput("myScript"));

      assertDoesNotThrow(() -> logger.acceptException(new RuntimeException("script error")));
   }



   /*******************************************************************************
    ** acceptExecutionEnd logs output without throwing.
    *******************************************************************************/
   @Test
   void testSystemOut_acceptExecutionEnd_noException()
   {
      SystemOutExecutionLogger logger = new SystemOutExecutionLogger();
      logger.acceptExecutionStart(buildInput("myScript"));

      assertDoesNotThrow(() -> logger.acceptExecutionEnd("done"));
   }



   ///////////////////////////////////////////////////////////////////////////
   // Log4jCodeExecutionLogger                                               //
   ///////////////////////////////////////////////////////////////////////////

   /*******************************************************************************
    ** includeUUID defaults to true; withIncludeUUID(false) changes it.
    *******************************************************************************/
   @Test
   void testLog4j_includeUUID_defaultTrueCanBeDisabled()
   {
      Log4jCodeExecutionLogger logger = new Log4jCodeExecutionLogger();
      assertTrue(logger.getIncludeUUID());

      logger.withIncludeUUID(false);
      assertFalse(logger.getIncludeUUID());
   }



   /*******************************************************************************
    ** Full lifecycle with UUID enabled completes without exception.
    *******************************************************************************/
   @Test
   void testLog4j_fullLifecycleWithUuid_noException()
   {
      Log4jCodeExecutionLogger logger = new Log4jCodeExecutionLogger();
      assertDoesNotThrow(() ->
      {
         logger.acceptExecutionStart(buildInput("testScript"));
         logger.acceptLogLine("doing something");
         logger.acceptExecutionEnd("success");
      });
   }



   /*******************************************************************************
    ** Full lifecycle with UUID disabled completes without exception.
    *******************************************************************************/
   @Test
   void testLog4j_fullLifecycleWithoutUuid_noException()
   {
      Log4jCodeExecutionLogger logger = new Log4jCodeExecutionLogger().withIncludeUUID(false);
      assertDoesNotThrow(() ->
      {
         logger.acceptExecutionStart(buildInput("testScript"));
         logger.acceptLogLine("log line");
         logger.acceptException(new RuntimeException("oops"));
         logger.acceptExecutionEnd(null);
      });
   }



   /*******************************************************************************
    ** setIncludeUUID(boolean) is equivalent to withIncludeUUID(boolean).
    *******************************************************************************/
   @Test
   void testLog4j_setIncludeUUID_sameAsWithIncludeUUID()
   {
      Log4jCodeExecutionLogger logger = new Log4jCodeExecutionLogger();
      logger.setIncludeUUID(false);
      assertFalse(logger.getIncludeUUID());

      logger.setIncludeUUID(true);
      assertTrue(logger.getIncludeUUID());
   }

}
