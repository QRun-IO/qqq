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

package com.kingsrook.qqq.backend.core.model.metadata.qbits;


/*******************************************************************************
 ** Functional domain category for a QBit, used by smart navigation organizers
 ** to group QBit apps into coherent top-level pillars by default.
 *******************************************************************************/
public enum QBitCategory
{
   /*******************************************************************************
    ** Core application or business domain workspace.
    *******************************************************************************/
   BUSINESS,

   /*******************************************************************************
    ** Orders, billing, payments, shopping carts, subscriptions, and AR.
    *******************************************************************************/
   COMMERCE,

   /*******************************************************************************
    ** Warehouse, inventory, shipping, receiving, returns, and supply chain.
    *******************************************************************************/
   FULFILLMENT,

   /*******************************************************************************
    ** CMS, blog, marketing, email campaigns, community, and customer support.
    *******************************************************************************/
   CONTENT_GROWTH,

   /*******************************************************************************
    ** Users, roles, tenants, authentication, security, and compliance.
    *******************************************************************************/
   IDENTITY_SECURITY,

   /*******************************************************************************
    ** General platform operations, workflows, webhooks, jobs, and messaging.
    *******************************************************************************/
   OPERATIONS,

   /*******************************************************************************
    ** System health, alerts, audits, process traces, and diagnostics.
    *******************************************************************************/
   MONITORING,

   /*******************************************************************************
    ** Cluster, database performance, caches, backups, storage, and infrastructure.
    *******************************************************************************/
   INFRASTRUCTURE,

   /*******************************************************************************
    ** Quick search, analytics, reporting, and SQL tools.
    *******************************************************************************/
   DATA_SEARCH,

   /*******************************************************************************
    ** AI assistant, collaboration, saved views, and custom productivity apps.
    *******************************************************************************/
   AI_PRODUCTIVITY
}
