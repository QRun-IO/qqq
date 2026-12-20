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

package com.kingsrook.qqq.backend.core.model.actions.tables.query;


/*******************************************************************************
 ** Specialization of a QueryJoin, for when the join is added to the query,
 ** not by the caller, but by the framework, because it is implicitly needed
 ** to provide a security lock.
 *******************************************************************************/
public class ImplicitQueryJoinForSecurityLock extends QueryJoin
{

   /*******************************************************************************
    ** package-private constructor - to make so outside users should not create
    ** instances.
    *******************************************************************************/
   ImplicitQueryJoinForSecurityLock()
   {
   }



   /////////////////////////////////////////////////////////////////////////////
   // true when this join is outer because of the lock itself - it sits under //
   // an OR in the security filter (its criteria are written in the WHERE), or //
   // the session holds the lock's all-access key.  such a join must stay     //
   // outer even under an INNER explicit join: an INNER join would drop rows  //
   // (e.g., a null foreign key in the chain) that the lock criteria allow.   //
   /////////////////////////////////////////////////////////////////////////////
   private boolean isOuterForLockSemantics = false;



   /*******************************************************************************
    ** Getter for isOuterForLockSemantics
    *******************************************************************************/
   boolean getIsOuterForLockSemantics()
   {
      return (this.isOuterForLockSemantics);
   }



   /*******************************************************************************
    ** Setter for isOuterForLockSemantics
    *******************************************************************************/
   void setIsOuterForLockSemantics(boolean isOuterForLockSemantics)
   {
      this.isOuterForLockSemantics = isOuterForLockSemantics;
   }

}
