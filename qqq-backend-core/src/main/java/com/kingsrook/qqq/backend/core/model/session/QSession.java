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

package com.kingsrook.qqq.backend.core.model.session;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.utils.ValueUtils;
import com.kingsrook.qqq.backend.core.utils.collections.MutableMap;


/*******************************************************************************
 **
 *******************************************************************************/
public class QSession implements Serializable, Cloneable
{
   private String idReference;
   private QUser  user;
   private String uuid;

   private Set<String> permissions;

   private Map<String, List<Serializable>> securityKeyValues;
   private Map<String, Serializable>       backendVariants;

   ///////////////////////////////////////////
   // implementation-specific custom values //
   ///////////////////////////////////////////
   private Map<String, String> values;

   /////////////////////////////////////////////
   // values meant to be passed to a frontend //
   /////////////////////////////////////////////
   private Map<String, Serializable> valuesForFrontend;

   ////////////////////////////////////////////////////////////////////////////////
   // which client made the request (e.g. next-ui, assistant/<turnId>) - set by  //
   // the server (UI API header, UiApiInvoker, or server-side code); extra       //
   // attribution for audit and client-channel deny rules - never grants access  //
   ////////////////////////////////////////////////////////////////////////////////
   private String clientChannel;

   //////////////////////////////////////////////////////////////////////////////
   // the correlation id of the middleware request this session serves (see   //
   // RequestIds) - carried so async work started by the request keeps it.    //
   //////////////////////////////////////////////////////////////////////////////
   private String requestId;

   //////////////////////////////////////////////////////////////////////////////
   // the scope of the credential (e.g. an access token) the session came from  //
   // - null when unrestricted.  Only ever narrows the user's permissions.      //
   //////////////////////////////////////////////////////////////////////////////
   private QCredentialScope credentialScope;

   public static final String VALUE_KEY_USER_TIMEZONE                = "UserTimezone";
   public static final String VALUE_KEY_USER_TIMEZONE_OFFSET_MINUTES = "UserTimezoneOffsetMinutes";
   public static final String CLIENT_IP_KEY                          = "clientIp";



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public QSession clone() throws CloneNotSupportedException
   {
      QSession clone = (QSession) super.clone();

      if(user != null)
      {
         clone.user = user.clone();
      }

      if(permissions != null)
      {
         clone.permissions = new HashSet<>();
         clone.permissions.addAll(permissions);
      }

      if(securityKeyValues != null)
      {
         clone.securityKeyValues = new HashMap<>();
         for(Map.Entry<String, List<Serializable>> entry : securityKeyValues.entrySet())
         {
            List<Serializable> cloneValues = entry.getValue() == null ? null : new ArrayList<>(entry.getValue());
            clone.securityKeyValues.put(entry.getKey(), cloneValues);
         }
      }

      if(backendVariants != null)
      {
         clone.backendVariants = new HashMap<>();
         clone.backendVariants.putAll(backendVariants);
      }

      if(values != null)
      {
         clone.values = new HashMap<>();
         clone.values.putAll(values);
      }

      if(valuesForFrontend != null)
      {
         clone.valuesForFrontend = new HashMap<>();
         clone.valuesForFrontend.putAll(valuesForFrontend);
      }

      if(credentialScope != null)
      {
         clone.credentialScope = credentialScope.clone();
      }

      return (clone);
   }



   /*******************************************************************************
    ** Default constructor, puts a uuid in the session
    **
    *******************************************************************************/
   public QSession()
   {
      this.uuid = UUID.randomUUID().toString();
   }



   /*******************************************************************************
    ** Getter for idReference
    **
    *******************************************************************************/
   public String getIdReference()
   {
      return idReference;
   }



   /*******************************************************************************
    ** Setter for idReference
    **
    *******************************************************************************/
   public void setIdReference(String idReference)
   {
      this.idReference = idReference;
   }



   /*******************************************************************************
    ** Getter for user
    **
    *******************************************************************************/
   public QUser getUser()
   {
      return user;
   }



   /*******************************************************************************
    ** Setter for user
    **
    *******************************************************************************/
   public void setUser(QUser user)
   {
      this.user = user;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public String getValue(String key)
   {
      if(values == null)
      {
         return null;
      }
      return values.get(key);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void setValue(String key, String value)
   {
      if(values == null)
      {
         values = new HashMap<>();
      }
      values.put(key, value);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void removeValue(String key)
   {
      if(values != null)
      {
         values.remove(key);
      }
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSession withValue(String key, String value)
   {
      if(values == null)
      {
         values = new HashMap<>();
      }
      values.put(key, value);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public Map<String, String> getValues()
   {
      return values;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public void setValues(Map<String, String> values)
   {
      this.values = values;
   }



   /*******************************************************************************
    ** Getter for clientChannel - the full channel, e.g. assistant/turn-123 (null
    ** when the request named no client).
    *******************************************************************************/
   public String getClientChannel()
   {
      return (this.clientChannel);
   }



   /*******************************************************************************
    ** The channel name: the client channel up to its first '/', lower-cased
    ** (e.g. assistant for assistant/turn-123); null when there is none.
    *******************************************************************************/
   public String getClientChannelName()
   {
      if(clientChannel == null || clientChannel.isBlank())
      {
         return (null);
      }
      return (clientChannel.strip().replaceFirst("[/:].*$", "").toLowerCase());
   }



   /*******************************************************************************
    ** Getter for credentialScope - the scope of the credential (e.g. access token)
    ** the session came from; null when unrestricted.
    *******************************************************************************/
   public QCredentialScope getCredentialScope()
   {
      return (this.credentialScope);
   }



   /*******************************************************************************
    ** Setter for credentialScope
    *******************************************************************************/
   public void setCredentialScope(QCredentialScope credentialScope)
   {
      this.credentialScope = credentialScope;
   }



   /*******************************************************************************
    ** Fluent setter for credentialScope - set by the authentication module's
    ** customizer for scoped credentials; it can only narrow access.
    *******************************************************************************/
   public QSession withCredentialScope(QCredentialScope credentialScope)
   {
      this.credentialScope = credentialScope;
      return (this);
   }



   /*******************************************************************************
    ** Getter for requestId
    *******************************************************************************/
   public String getRequestId()
   {
      return (this.requestId);
   }



   /*******************************************************************************
    ** Setter for requestId
    *******************************************************************************/
   public void setRequestId(String requestId)
   {
      this.requestId = requestId;
   }



   /*******************************************************************************
    ** Fluent setter for requestId
    *******************************************************************************/
   public QSession withRequestId(String requestId)
   {
      this.requestId = requestId;
      return (this);
   }



   /*******************************************************************************
    ** Setter for clientChannel
    *******************************************************************************/
   public void setClientChannel(String clientChannel)
   {
      this.clientChannel = clientChannel;
   }



   /*******************************************************************************
    ** Fluent setter for clientChannel
    *******************************************************************************/
   public QSession withClientChannel(String clientChannel)
   {
      this.clientChannel = clientChannel;
      return (this);
   }



   /*******************************************************************************
    ** Getter for uuid
    **
    *******************************************************************************/
   public String getUuid()
   {
      return uuid;
   }



   /*******************************************************************************
    ** Setter for uuid
    **
    *******************************************************************************/
   public void setUuid(String uuid)
   {
      this.uuid = uuid;
   }



   /*******************************************************************************
    ** Getter for securityKeyValues
    *******************************************************************************/
   public Map<String, List<Serializable>> getSecurityKeyValues()
   {
      return (this.securityKeyValues);
   }



   /*******************************************************************************
    ** Getter for securityKeyValues - the list under a given key - never null.
    *******************************************************************************/
   public List<Serializable> getSecurityKeyValues(String keyName)
   {
      List<Serializable> derived = derivedSecurityKeyValues(keyName);
      if(derived != null)
      {
         return (derived);
      }

      if(securityKeyValues == null)
      {
         return (new ArrayList<>());
      }

      return (Objects.requireNonNullElseGet(securityKeyValues.get(keyName), ArrayList::new));
   }



   /*******************************************************************************
    ** Getter for securityKeyValues - the list under a given key - as the expected tye - never null.
    *******************************************************************************/
   public List<Serializable> getSecurityKeyValues(String keyName, QFieldType type)
   {
      List<Serializable> derived = derivedSecurityKeyValues(keyName);
      if(derived != null)
      {
         return (derived);
      }

      if(securityKeyValues == null)
      {
         return (new ArrayList<>());
      }

      List<Serializable> rawValues = securityKeyValues.get(keyName);
      if(rawValues == null)
      {
         return (new ArrayList<>());
      }

      List<Serializable> valuesAsType = new ArrayList<>();
      for(Serializable rawValue : rawValues)
      {
         valuesAsType.add(ValueUtils.getValueAsFieldType(type, rawValue));
      }
      return (valuesAsType);
   }



   /*******************************************************************************
    ** Test if this session has a given value for a given key
    *******************************************************************************/
   public boolean hasSecurityKeyValue(String keyName, Serializable value)
   {
      List<Serializable> derived = derivedSecurityKeyValues(keyName);
      if(derived != null)
      {
         return (derived.contains(value));
      }

      if(securityKeyValues == null)
      {
         return (false);
      }

      if(!securityKeyValues.containsKey(keyName))
      {
         return (false);
      }

      List<Serializable> values = securityKeyValues.get(keyName);
      return (values != null && values.contains(value));
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public boolean hasSecurityKeyValue(String keyName, Serializable value, QFieldType fieldType)
   {
      List<Serializable> derived = derivedSecurityKeyValues(keyName);
      if(derived != null)
      {
         return (derived.contains(value));
      }

      if(securityKeyValues == null)
      {
         return (false);
      }

      if(!securityKeyValues.containsKey(keyName))
      {
         return (false);
      }

      List<Serializable> values = securityKeyValues.get(keyName);

      Serializable valueAsType;
      try
      {
         valueAsType = ValueUtils.getValueAsFieldType(fieldType, value);
      }
      catch(Exception e)
      {
         ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         // an exception in getValueAsFieldType would indicate, e.g., a non-number string trying to come back as integer. //
         // so - assume that any such mismatch means the value isn't in the session.                                      //
         ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         return (false);
      }

      for(Serializable keyValue : values)
      {
         Serializable keyValueAsType = null;
         try
         {
            keyValueAsType = ValueUtils.getValueAsFieldType(fieldType, keyValue);
         }
         catch(Exception e)
         {
            ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
            // an exception in getValueAsFieldType would indicate, e.g., a non-number string trying to come back as integer. //
            // so - assume that any such mismatch means this key isn't a match.
            ///////////////////////////////////////////////////////////////////////////////////////////////////////////////////
         }

         if(valueAsType != null && valueAsType.equals(keyValueAsType))
         {
            return (true);
         }
      }

      return (false);
   }



   /*******************************************************************************
    ** Setter for securityKeyValues
    *******************************************************************************/
   public void setSecurityKeyValues(Map<String, List<Serializable>> securityKeyValues)
   {
      this.securityKeyValues = new MutableMap<>(securityKeyValues);
   }



   /*******************************************************************************
    ** Fluent setter for securityKeyValues - replaces the map.
    *******************************************************************************/
   public QSession withSecurityKeyValues(Map<String, List<Serializable>> securityKeyValues)
   {
      this.securityKeyValues = new MutableMap<>(securityKeyValues);
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for securityKeyValues - add 1 value for 1 key.
    *******************************************************************************/
   public QSession withSecurityKeyValue(String keyName, Serializable value)
   {
      if(securityKeyValues == null)
      {
         securityKeyValues = new HashMap<>();
      }

      securityKeyValues.computeIfAbsent(keyName, (k) -> new ArrayList<>());

      try
      {
         securityKeyValues.get(keyName).add(value);
      }
      catch(UnsupportedOperationException uoe)
      {
         /////////////////////
         // grr, List.of... //
         /////////////////////
         securityKeyValues.put(keyName, new ArrayList<>(securityKeyValues.get(keyName)));
         securityKeyValues.get(keyName).add(value);
      }

      return (this);
   }



   /*******************************************************************************
    ** Clear the map of security key values in the session.
    *******************************************************************************/
   public void clearSecurityKeyValues()
   {
      if(securityKeyValues != null)
      {
         securityKeyValues.clear();
      }
   }



   /*******************************************************************************
    ** Setter for permissions
    **
    *******************************************************************************/
   public void setPermissions(Set<String> permissions)
   {
      this.permissions = permissions;
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSession withPermission(String permission)
   {
      if(this.permissions == null)
      {
         this.permissions = new HashSet<>();
      }
      this.permissions.add(permission);
      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSession withPermissions(String... permissionNames)
   {
      if(this.permissions == null)
      {
         this.permissions = new HashSet<>();
      }

      Collections.addAll(this.permissions, permissionNames);

      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public QSession withPermissions(Collection<String> permissionNames)
   {
      if(this.permissions == null)
      {
         this.permissions = new HashSet<>();
      }

      this.permissions.addAll(permissionNames);

      return (this);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   public boolean hasPermission(String permissionName)
   {
      return (permissions != null && permissions.contains(permissionName));
   }



   /*******************************************************************************
    ** Getter for permissions
    *******************************************************************************/
   public Set<String> getPermissions()
   {
      return (this.permissions);
   }



   /*******************************************************************************
    ** Fluent setter for user
    *******************************************************************************/
   public QSession withUser(QUser user)
   {
      this.user = user;
      return (this);
   }



   /*******************************************************************************
    ** Getter for backendVariants
    *******************************************************************************/
   public Map<String, Serializable> getBackendVariants()
   {
      return (this.backendVariants);
   }



   /*******************************************************************************
    ** Setter for backendVariants
    *******************************************************************************/
   public void setBackendVariants(Map<String, Serializable> backendVariants)
   {
      this.backendVariants = backendVariants;
   }



   /*******************************************************************************
    ** Fluent setter for backendVariants
    *******************************************************************************/
   public QSession withBackendVariants(Map<String, Serializable> backendVariants)
   {
      this.backendVariants = backendVariants;
      return (this);
   }



   /*******************************************************************************
    ** Getter for valuesForFrontend
    *******************************************************************************/
   public Map<String, Serializable> getValuesForFrontend()
   {
      return (this.valuesForFrontend);
   }



   /*******************************************************************************
    ** Setter for valuesForFrontend
    *******************************************************************************/
   public void setValuesForFrontend(Map<String, Serializable> valuesForFrontend)
   {
      this.valuesForFrontend = valuesForFrontend;
   }



   /*******************************************************************************
    ** Fluent setter for valuesForFrontend
    *******************************************************************************/
   public QSession withValuesForFrontend(Map<String, Serializable> valuesForFrontend)
   {
      this.valuesForFrontend = valuesForFrontend;
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for a single valuesForFrontend
    *******************************************************************************/
   public QSession withValueForFrontend(String key, Serializable value)
   {
      if(this.valuesForFrontend == null)
      {
         this.valuesForFrontend = new LinkedHashMap<>();
      }
      this.valuesForFrontend.put(key, value);
      return (this);
   }



   /*******************************************************************************
    ** Reserved session-relative keys cannot be overridden by captured key values.
    *******************************************************************************/
   private List<Serializable> derivedSecurityKeyValues(String keyName)
   {
      if("qqq.session.userId".equals(keyName))
      {
         return (getUser() == null || getUser().getIdReference() == null ? List.of() : List.of(getUser().getIdReference()));
      }
      if(keyName != null && keyName.startsWith("qqq.permission."))
      {
         return (hasPermission(keyName.substring("qqq.permission.".length())) ? List.of(true) : List.of());
      }
      return (null);
   }
}
