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

package com.kingsrook.qqq.backend.core.model.metadata.tables;


/*******************************************************************************
 ** Default sidebar navigation role of a table.
 *******************************************************************************/
public enum QTableNavRole
{
   /*******************************************************************************
    ** Core operational records people work on daily; shown inline in PRIMARY.
    *******************************************************************************/
   PRIMARY,

   /*******************************************************************************
    ** Composition child/line-item table edited within a parent record's child list;
    ** omitted from sidebar menus by default while remaining searchable and queryable.
    *******************************************************************************/
   CHILD_LINE,

   /*******************************************************************************
    ** System-written append-only logs, events, ledgers, runs, or audit trails;
    ** grouped under a collapsed HISTORY section.
    *******************************************************************************/
   HISTORY,

   /*******************************************************************************
    ** Configuration, rules, templates, rates, or reference lookup tables;
    ** grouped under a collapsed SETTINGS section.
    *******************************************************************************/
   SETTINGS,

   /*******************************************************************************
    ** Internal or technical table omitted from sidebar navigation.
    *******************************************************************************/
   HIDDEN
}
