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

package com.kingsrook.qqq.api.actions;


import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;


/*******************************************************************************
 ** Keep one graph's derived metadata per cache. A late request can keep using
 ** its original map, but can never populate the next graph's map. Retention
 ** is bounded even when a host frequently replaces its published metadata.
 *******************************************************************************/
final class ApiGraphCache<T>
{
   private final Supplier<T> factory;
   private final AtomicReference<Map<QInstance, T>> bindings = new AtomicReference<>(Collections.emptyMap());



   /*******************************************************************************
    ** Construct a cache whose value is built lazily for the request's instance.
    *******************************************************************************/
   ApiGraphCache(Supplier<T> factory)
   {
      this.factory = factory;
   }



   /*******************************************************************************
    ** Return the matching cache, replacing it on a graph change.
    *******************************************************************************/
   T current()
   {
      QInstance requested = QContext.getQInstance();
      T value = bindings.get().get(requested);
      if(value == null)
      {
         // Publish a complete identity binding in one write. Concurrent misses
         // may allocate separate empty caches, each valid for its own request.
         value = factory.get();
         Map<QInstance, T> next = new IdentityHashMap<>(1);
         next.put(requested, value);
         bindings.set(Collections.unmodifiableMap(next));
      }
      return (value);
   }



   /*******************************************************************************
    ** Discard derived state, including when tests edit metadata in place.
    *******************************************************************************/
   void clear()
   {
      bindings.set(Collections.emptyMap());
   }
}
