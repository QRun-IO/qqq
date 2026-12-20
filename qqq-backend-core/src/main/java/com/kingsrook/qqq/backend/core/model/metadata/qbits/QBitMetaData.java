/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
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


import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kingsrook.qqq.backend.core.actions.permissions.AvailablePermission;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.TopLevelMetaDataInterface;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.modules.authentication.QSessionSecurityKeyProvider;
import com.kingsrook.qqq.backend.core.utils.StringUtils;


/*******************************************************************************
 ** Meta-data to define an active QBit in a QQQ Instance.
 **
 ** The unique "name" for the QBit is composed of its groupId and artifactId
 ** (maven style).  There is also a version - but it is not part of the unique
 ** name.  But - there is also a namespace attribute, which IS part of the
 ** unique name.  This will (eventually?) allow us to have multiple instances
 ** of the same qbit in a qInstance at the same time (e.g., 2 versions of some
 ** table, which should be namespace-prefixed);
 **
 ** QBitMetaData also retains the QBitConfig that was used to produce the QBit.
 **
 ** Some meta-data objects are aware of the fact that they may have come from a
 ** QBit - see SourceQBitAware interface.  These objects can get their source
 ** QBitMetaData (this object) and its config,via that interface.
 *******************************************************************************/
public class QBitMetaData implements TopLevelMetaDataInterface
{
   private String groupId;
   private String artifactId;
   private String version;
   private String namespace;
   private QBitCategory category;

   private QBitConfig config;

   private List<AvailablePermission> declaredPermissions;

   private QCodeReference sessionSecurityKeyProvider;

   @JsonIgnore
   private transient QSessionSecurityKeyProvider sessionSecurityKeyProviderInstance;



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public String getName()
   {
      String name = groupId + ":" + artifactId;
      if(StringUtils.hasContent(namespace))
      {
         name += ":" + namespace;
      }
      return name;
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void addSelfToInstance(QInstance qInstance)
   {
      qInstance.addQBit(this);
   }



   /*******************************************************************************
    ** Getter for config
    *******************************************************************************/
   public QBitConfig getConfig()
   {
      return (this.config);
   }



   /*******************************************************************************
    ** Setter for config
    *******************************************************************************/
   public void setConfig(QBitConfig config)
   {
      this.config = config;
   }



   /*******************************************************************************
    ** Fluent setter for config
    *******************************************************************************/
   public QBitMetaData withConfig(QBitConfig config)
   {
      this.config = config;
      return (this);
   }



   /*******************************************************************************
    ** Getter for groupId
    *******************************************************************************/
   public String getGroupId()
   {
      return (this.groupId);
   }



   /*******************************************************************************
    ** Setter for groupId
    *******************************************************************************/
   public void setGroupId(String groupId)
   {
      this.groupId = groupId;
   }



   /*******************************************************************************
    ** Fluent setter for groupId
    *******************************************************************************/
   public QBitMetaData withGroupId(String groupId)
   {
      this.groupId = groupId;
      return (this);
   }



   /*******************************************************************************
    ** Getter for artifactId
    *******************************************************************************/
   public String getArtifactId()
   {
      return (this.artifactId);
   }



   /*******************************************************************************
    ** Setter for artifactId
    *******************************************************************************/
   public void setArtifactId(String artifactId)
   {
      this.artifactId = artifactId;
   }



   /*******************************************************************************
    ** Fluent setter for artifactId
    *******************************************************************************/
   public QBitMetaData withArtifactId(String artifactId)
   {
      this.artifactId = artifactId;
      return (this);
   }



   /*******************************************************************************
    ** Getter for version
    *******************************************************************************/
   public String getVersion()
   {
      return (this.version);
   }



   /*******************************************************************************
    ** Setter for version
    *******************************************************************************/
   public void setVersion(String version)
   {
      this.version = version;
   }



   /*******************************************************************************
    ** Fluent setter for version
    *******************************************************************************/
   public QBitMetaData withVersion(String version)
   {
      this.version = version;
      return (this);
   }



   /*******************************************************************************
    ** Getter for namespace
    *******************************************************************************/
   public String getNamespace()
   {
      return (this.namespace);
   }



   /*******************************************************************************
    ** Setter for namespace
    *******************************************************************************/
   public void setNamespace(String namespace)
   {
      this.namespace = namespace;
   }



   /*******************************************************************************
    ** Fluent setter for namespace
    *******************************************************************************/
   public QBitMetaData withNamespace(String namespace)
   {
      this.namespace = namespace;
      return (this);
   }



   /*******************************************************************************
    ** Getter for declaredPermissions
    *******************************************************************************/
   public List<AvailablePermission> getDeclaredPermissions()
   {
      return (this.declaredPermissions);
   }



   /*******************************************************************************
    ** Setter for declaredPermissions
    *******************************************************************************/
   public void setDeclaredPermissions(List<AvailablePermission> declaredPermissions)
   {
      this.declaredPermissions = declaredPermissions;
   }



   /*******************************************************************************
    ** Fluently declare a custom permission contributed by this QBit.
    *******************************************************************************/
   public QBitMetaData withDeclaredPermission(AvailablePermission permission)
   {
      if(permission == null || !StringUtils.hasContent(permission.getName()))
      {
         return (this);
      }
      if(this.declaredPermissions == null)
      {
         this.declaredPermissions = new ArrayList<>();
      }
      this.declaredPermissions.removeIf(existing -> Objects.equals(existing.getName(), permission.getName()));
      this.declaredPermissions.add(permission);
      return (this);
   }



   /*******************************************************************************
    ** Fluently declare a collection of custom permissions contributed by this QBit.
    *******************************************************************************/
   public QBitMetaData withDeclaredPermissions(Collection<AvailablePermission> permissions)
   {
      if(permissions != null)
      {
         for(AvailablePermission permission : permissions)
         {
            withDeclaredPermission(permission);
         }
      }
      return (this);
   }



   /*******************************************************************************
    ** Fluently declare custom permission names contributed by this QBit.
    *******************************************************************************/
   public QBitMetaData withDeclaredPermissionNames(Collection<String> names)
   {
      if(names != null)
      {
         String objectName = (StringUtils.hasContent(groupId) && StringUtils.hasContent(artifactId)) ? getName() : artifactId;
         for(String name : names)
         {
            if(StringUtils.hasContent(name))
            {
               withDeclaredPermission(new AvailablePermission()
                  .withName(name)
                  .withObjectName(objectName)
                  .withObjectType("QBit")
                  .withPermissionType("Custom"));
            }
         }
      }
      return (this);
   }



   /*******************************************************************************
    ** Getter for sessionSecurityKeyProvider
    *******************************************************************************/
   public QCodeReference getSessionSecurityKeyProvider()
   {
      return (this.sessionSecurityKeyProvider);
   }



   /*******************************************************************************
    ** Setter for sessionSecurityKeyProvider
    *******************************************************************************/
   public void setSessionSecurityKeyProvider(QCodeReference sessionSecurityKeyProvider)
   {
      this.sessionSecurityKeyProvider = sessionSecurityKeyProvider;
   }



   /*******************************************************************************
    ** Fluent setter for sessionSecurityKeyProvider (code reference)
    *******************************************************************************/
   public QBitMetaData withSessionSecurityKeyProvider(QCodeReference sessionSecurityKeyProvider)
   {
      this.sessionSecurityKeyProvider = sessionSecurityKeyProvider;
      return (this);
   }



   /*******************************************************************************
    ** Getter for transient programmatic sessionSecurityKeyProviderInstance
    *******************************************************************************/
   @JsonIgnore
   public QSessionSecurityKeyProvider getSessionSecurityKeyProviderInstance()
   {
      return (this.sessionSecurityKeyProviderInstance);
   }



   /*******************************************************************************
    ** Setter for transient programmatic sessionSecurityKeyProviderInstance
    *******************************************************************************/
   @JsonIgnore
   public void setSessionSecurityKeyProviderInstance(QSessionSecurityKeyProvider sessionSecurityKeyProviderInstance)
   {
      this.sessionSecurityKeyProviderInstance = sessionSecurityKeyProviderInstance;
   }



   /*******************************************************************************
    ** Fluent setter for programmatic sessionSecurityKeyProvider
    *******************************************************************************/
   public QBitMetaData withSessionSecurityKeyProvider(QSessionSecurityKeyProvider sessionSecurityKeyProvider)
   {
      this.sessionSecurityKeyProviderInstance = sessionSecurityKeyProvider;
      return (this);
   }



   /*******************************************************************************
    ** Getter for category
    *******************************************************************************/
   public QBitCategory getCategory()
   {
      return (this.category);
   }



   /*******************************************************************************
    ** Setter for category
    *******************************************************************************/
   public void setCategory(QBitCategory category)
   {
      this.category = category;
   }



   /*******************************************************************************
    ** Fluent setter for category
    *******************************************************************************/
   public QBitMetaData withCategory(QBitCategory category)
   {
      this.category = category;
      return (this);
   }

}
