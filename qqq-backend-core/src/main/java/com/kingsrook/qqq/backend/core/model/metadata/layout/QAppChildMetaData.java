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

package com.kingsrook.qqq.backend.core.model.metadata.layout;


import com.kingsrook.qqq.backend.core.model.metadata.QMetaDataObject;


/*******************************************************************************
 ** Interface shared by meta-data objects which can be placed into an App.
 ** e.g., Tables, Processes, and Apps themselves (since they can be nested)
 *******************************************************************************/
public interface QAppChildMetaData extends QMetaDataObject
{
   /*******************************************************************************
    **
    *******************************************************************************/
   String getName();

   /*******************************************************************************
    **
    *******************************************************************************/
   String getLabel();

   /*******************************************************************************
    ** Optional short sidebar label (when set, sidebars display this instead of the
    ** full label, while headers, breadcrumbs, and search continue using label).
    *******************************************************************************/
   default String getNavLabel()
   {
      return (null);
   }

   /*******************************************************************************
    ** Effective label for sidebar navigation: navLabel when non-blank, else label.
    *******************************************************************************/
   default String getEffectiveNavLabel()
   {
      String navLabel = getNavLabel();
      return (navLabel != null && !navLabel.isBlank() ? navLabel : getLabel());
   }

   /*******************************************************************************
    **
    *******************************************************************************/
   default QIcon getIcon()
   {
      return (null);
   }

}
