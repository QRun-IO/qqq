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

package com.kingsrook.qqq.backend.core.model.metadata.authentication;


import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kingsrook.qqq.backend.core.actions.customizers.QCodeLoader;
import com.kingsrook.qqq.backend.core.instances.QInstanceValidator;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.QSupplementalInstanceMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QSessionSecurityKeyProvider;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Registry of {@link QSessionSecurityKeyProvider} hooks installed on a
 ** {@link QInstance}.
 **
 ** <p>Supports both serializable {@link QCodeReference} entries (loaded via
 ** {@link QCodeLoader}) and programmatic transient provider instances (ignored
 ** during JSON serialization).  Authentication modules invoke
 ** {@link #applyAll(QInstance, QSession)} automatically during session
 ** finalization after any host authentication customizer runs.</p>
 *******************************************************************************/
public class SessionSecurityKeyProvidersMetaData implements QSupplementalInstanceMetaData, Cloneable
{
   public static final String NAME = "sessionSecurityKeyProviders";

   private static final long serialVersionUID = 1L;

   private static final QLogger LOG = QLogger.getLogger(SessionSecurityKeyProvidersMetaData.class);

   private List<QCodeReference> providerReferences = new ArrayList<>();

   @JsonIgnore
   private transient List<QSessionSecurityKeyProvider> providers = new ArrayList<>();



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public String getName()
   {
      return (NAME);
   }



   /*******************************************************************************
    ** Return the registry attached to the instance, or null if none exists.
    *******************************************************************************/
   public static SessionSecurityKeyProvidersMetaData of(QInstance instance)
   {
      if(instance == null)
      {
         return (null);
      }
      return (QSupplementalInstanceMetaData.of(instance, NAME));
   }



   /*******************************************************************************
    ** Return the registry attached to the instance, creating and attaching one
    ** if absent.
    *******************************************************************************/
   public static SessionSecurityKeyProvidersMetaData ofOrWithNew(QInstance instance)
   {
      return (QSupplementalInstanceMetaData.ofOrWithNew(instance, NAME, SessionSecurityKeyProvidersMetaData::new));
   }



   /*******************************************************************************
    ** Register a provider by {@link QCodeReference}, deduplicating by reference
    ** name and code type.
    *******************************************************************************/
   public SessionSecurityKeyProvidersMetaData withProvider(QCodeReference reference)
   {
      if(reference == null)
      {
         return (this);
      }
      if(providerReferences == null)
      {
         providerReferences = new ArrayList<>();
      }
      if(providerReferences.stream().noneMatch(existing -> isSameReference(existing, reference)))
      {
         providerReferences.add(reference);
      }
      return (this);
   }



   /*******************************************************************************
    ** Register a programmatic provider instance, deduplicating identical
    ** instances and repeated registrations of the same concrete class.
    *******************************************************************************/
   public SessionSecurityKeyProvidersMetaData withProvider(QSessionSecurityKeyProvider provider)
   {
      if(provider == null)
      {
         return (this);
      }
      if(providers == null)
      {
         providers = new ArrayList<>();
      }
      if(providers.stream().noneMatch(existing -> isSameProvider(existing, provider)))
      {
         providers.add(provider);
      }
      return (this);
   }



   /*******************************************************************************
    ** Register multiple provider references.
    *******************************************************************************/
   public SessionSecurityKeyProvidersMetaData withProviderReferences(Collection<QCodeReference> references)
   {
      if(references != null)
      {
         for(QCodeReference reference : references)
         {
            withProvider(reference);
         }
      }
      return (this);
   }



   /*******************************************************************************
    ** Register multiple programmatic provider instances.
    *******************************************************************************/
   public SessionSecurityKeyProvidersMetaData withProviders(Collection<QSessionSecurityKeyProvider> providerCollection)
   {
      if(providerCollection != null)
      {
         for(QSessionSecurityKeyProvider provider : providerCollection)
         {
            withProvider(provider);
         }
      }
      return (this);
   }



   /*******************************************************************************
    ** Whether any code-reference or programmatic providers are registered.
    *******************************************************************************/
   @JsonIgnore
   public boolean hasProviders()
   {
      return (CollectionUtils.nullSafeHasContents(providerReferences) || CollectionUtils.nullSafeHasContents(providers));
   }



   /*******************************************************************************
    ** Invoke every registered session security key provider on the given session.
    ** No-op for null instance, null session, or {@link QSystemUserSession}.
    *******************************************************************************/
   public static void applyAll(QInstance qInstance, QSession qSession)
   {
      if(qInstance == null || qSession == null || qSession instanceof QSystemUserSession)
      {
         return;
      }

      SessionSecurityKeyProvidersMetaData metaData = of(qInstance);
      if(metaData == null || !metaData.hasProviders())
      {
         return;
      }

      Set<String> appliedClassNames = new HashSet<>();

      for(QCodeReference reference : CollectionUtils.nonNullList(metaData.getProviderReferences()))
      {
         if(reference == null)
         {
            continue;
         }
         QSessionSecurityKeyProvider provider = QCodeLoader.getAdHoc(QSessionSecurityKeyProvider.class, reference);
         if(provider == null)
         {
            LOG.warn("Could not load session security key provider code reference", logPair("codeReference", reference));
            continue;
         }
         if(recordNonSyntheticClassIfNew(provider, appliedClassNames))
         {
            provider.applySessionKeys(qInstance, qSession);
         }
      }

      for(QSessionSecurityKeyProvider provider : CollectionUtils.nonNullList(metaData.getProviders()))
      {
         if(provider == null)
         {
            continue;
         }
         if(recordNonSyntheticClassIfNew(provider, appliedClassNames))
         {
            provider.applySessionKeys(qInstance, qSession);
         }
      }
   }



   /*******************************************************************************
    ** Validate all registered {@link QCodeReference} providers.
    *******************************************************************************/
   @Override
   public void validate(QInstance qInstance, QInstanceValidator validator)
   {
      for(QCodeReference reference : CollectionUtils.nonNullList(providerReferences))
      {
         if(validator.assertCondition(reference != null, "SessionSecurityKeyProvidersMetaData contains a null code reference."))
         {
            validator.validateSimpleCodeReference("SessionSecurityKeyProvidersMetaData provider: ", reference, QSessionSecurityKeyProvider.class);
         }
      }
   }



   /*******************************************************************************
    ** Getter for providerReferences
    *******************************************************************************/
   public List<QCodeReference> getProviderReferences()
   {
      return (this.providerReferences);
   }



   /*******************************************************************************
    ** Setter for providerReferences
    *******************************************************************************/
   public void setProviderReferences(List<QCodeReference> providerReferences)
   {
      this.providerReferences = providerReferences;
   }



   /*******************************************************************************
    ** Getter for transient programmatic providers
    *******************************************************************************/
   @JsonIgnore
   public List<QSessionSecurityKeyProvider> getProviders()
   {
      if(this.providers == null)
      {
         this.providers = new ArrayList<>();
      }
      return (this.providers);
   }



   /*******************************************************************************
    ** Setter for transient programmatic providers
    *******************************************************************************/
   @JsonIgnore
   public void setProviders(List<QSessionSecurityKeyProvider> providers)
   {
      this.providers = providers;
   }



   /*******************************************************************************
    ** Copy entries without sharing mutable list state.
    *******************************************************************************/
   @Override
   public SessionSecurityKeyProvidersMetaData clone()
   {
      try
      {
         SessionSecurityKeyProvidersMetaData clone = (SessionSecurityKeyProvidersMetaData) super.clone();
         clone.providerReferences = new ArrayList<>();
         for(QCodeReference reference : CollectionUtils.nonNullList(providerReferences))
         {
            clone.providerReferences.add(reference == null ? null : reference.clone());
         }
         clone.providers = new ArrayList<>(CollectionUtils.nonNullList(providers));
         return (clone);
      }
      catch(CloneNotSupportedException e)
      {
         throw (new AssertionError(e));
      }
   }



   /*******************************************************************************
    ** Re-initialize transient providers list after Java deserialization.
    *******************************************************************************/
   private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException
   {
      in.defaultReadObject();
      this.providers = new ArrayList<>();
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isSameReference(QCodeReference existing, QCodeReference candidate)
   {
      if(existing == null || candidate == null)
      {
         return (existing == null && candidate == null);
      }
      if(StringUtils.hasContent(existing.getName()) && StringUtils.hasContent(candidate.getName()))
      {
         return (Objects.equals(existing.getName(), candidate.getName()) && Objects.equals(existing.getCodeType(), candidate.getCodeType()));
      }
      return (existing.equals(candidate));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static boolean isSameProvider(QSessionSecurityKeyProvider existing, QSessionSecurityKeyProvider candidate)
   {
      if(existing == null || candidate == null)
      {
         return (existing == null && candidate == null);
      }
      return (Objects.equals(existing, candidate) || (!candidate.getClass().isSynthetic() && existing.getClass().equals(candidate.getClass())));
   }



   /*******************************************************************************
    ** Returns true if this provider should run (always true for synthetic
    ** lambdas; true once per concrete class name for named implementations).
    *******************************************************************************/
   private static boolean recordNonSyntheticClassIfNew(QSessionSecurityKeyProvider provider, Set<String> appliedClassNames)
   {
      Class<?> providerClass = provider.getClass();
      return (providerClass.isSynthetic() || appliedClassNames.add(providerClass.getName()));
   }

}
