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

package com.kingsrook.qqq.backend.core.modules.authentication;


import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.session.QSession;


/*******************************************************************************
 ** SPI hook that populates record-security keys on a user session after
 ** authentication.
 **
 ** <p>Core modules and QBits register their provider via
 ** {@link com.kingsrook.qqq.backend.core.model.metadata.authentication.SessionSecurityKeyProvidersMetaData}
 ** or {@link com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitMetaData},
 ** so host applications do not have to manually wire every module's
 ** {@code applyToSession(...)} call in their authentication customizer.</p>
 *******************************************************************************/
@FunctionalInterface
public interface QSessionSecurityKeyProvider
{

   /*******************************************************************************
    ** Populate security key values on the given session for the given instance.
    **
    ** @param qInstance the active QInstance
    ** @param qSession the user session being finalized
    *******************************************************************************/
   void applySessionKeys(QInstance qInstance, QSession qSession);

}
