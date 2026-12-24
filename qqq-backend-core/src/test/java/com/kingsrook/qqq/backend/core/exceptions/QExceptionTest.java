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

package com.kingsrook.qqq.backend.core.exceptions;


import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/*******************************************************************************
 ** Unit tests for QException — focused on the hasLoggedLevel / setHasLoggedLevel
 ** state machine that QLogger uses for log-deduplication.
 *******************************************************************************/
class QExceptionTest
{

   /*******************************************************************************
    ** New exception should have no logged levels set.
    *******************************************************************************/
   @Test
   void testInitialState_noLevelsLogged()
   {
      QException e = new QException("test");
      assertFalse(e.getHasLoggedWarning());
      assertFalse(e.getHasLoggedError());
      assertFalse(e.hasLoggedLevel(Level.WARN));
      assertFalse(e.hasLoggedLevel(Level.ERROR));
   }



   /*******************************************************************************
    ** setHasLoggedWarning(true) should be reflected by hasLoggedLevel(WARN).
    *******************************************************************************/
   @Test
   void testSetHasLoggedWarning_reflectedByHasLoggedLevel()
   {
      QException e = new QException("test");
      e.setHasLoggedWarning(true);

      assertTrue(e.getHasLoggedWarning());
      assertTrue(e.hasLoggedLevel(Level.WARN));
      assertFalse(e.getHasLoggedError());
      assertFalse(e.hasLoggedLevel(Level.ERROR));
   }



   /*******************************************************************************
    ** setHasLoggedLevel(WARN) should set hasLoggedWarning.
    *******************************************************************************/
   @Test
   void testSetHasLoggedLevel_warn_setsWarningFlag()
   {
      QException e = new QException("test");
      assertFalse(e.hasLoggedLevel(Level.WARN));

      e.setHasLoggedLevel(Level.WARN);

      assertTrue(e.hasLoggedLevel(Level.WARN));
      assertTrue(e.getHasLoggedWarning());
      assertFalse(e.hasLoggedLevel(Level.ERROR));
   }



   /*******************************************************************************
    ** setHasLoggedLevel(ERROR) should set hasLoggedError.
    *******************************************************************************/
   @Test
   void testSetHasLoggedLevel_error_setsErrorFlag()
   {
      QException e = new QException("test");
      e.setHasLoggedLevel(Level.ERROR);

      assertTrue(e.hasLoggedLevel(Level.ERROR));
      assertTrue(e.getHasLoggedError());
      assertFalse(e.hasLoggedLevel(Level.WARN));
   }



   /*******************************************************************************
    ** hasLoggedLevel for an unrecognised level (e.g. DEBUG) should return false.
    *******************************************************************************/
   @Test
   void testHasLoggedLevel_unrecognisedLevel_returnsFalse()
   {
      QException e = new QException("test");
      e.setHasLoggedLevel(Level.WARN);
      e.setHasLoggedLevel(Level.ERROR);

      assertFalse(e.hasLoggedLevel(Level.DEBUG));
      assertFalse(e.hasLoggedLevel(Level.INFO));
      assertFalse(e.hasLoggedLevel(Level.FATAL));
   }



   /*******************************************************************************
    ** Fluent withHasLoggedWarning returns the same instance.
    *******************************************************************************/
   @Test
   void testWithHasLoggedWarning_fluentReturnsThis()
   {
      QException e = new QException("test");
      QException returned = e.withHasLoggedWarning(true);

      assertTrue(returned.getHasLoggedWarning());
      assertEquals(e, returned);
   }



   /*******************************************************************************
    ** Fluent withHasLoggedError returns the same instance.
    *******************************************************************************/
   @Test
   void testWithHasLoggedError_fluentReturnsThis()
   {
      QException e = new QException("test");
      QException returned = e.withHasLoggedError(true);

      assertTrue(returned.getHasLoggedError());
      assertEquals(e, returned);
   }



   /*******************************************************************************
    ** Constructor that wraps a Throwable should copy the message.
    *******************************************************************************/
   @Test
   void testConstructor_wrapsThrowable_copiesMessage()
   {
      RuntimeException cause = new RuntimeException("root cause");
      QException       e     = new QException(cause);

      assertEquals("root cause", e.getMessage());
      assertEquals(cause, e.getCause());
   }



   /*******************************************************************************
    ** Constructor with message and cause should preserve both.
    *******************************************************************************/
   @Test
   void testConstructor_messageAndCause()
   {
      RuntimeException cause = new RuntimeException("cause");
      QException       e     = new QException("wrapper", cause);

      assertEquals("wrapper", e.getMessage());
      assertEquals(cause, e.getCause());
   }

}
