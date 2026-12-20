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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin.executors;


import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.jobs.DurableJobsTables;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.authentication.OAuth2AuthenticationMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.ClientChannelsMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.profile.UserProfilesMetaData;
import com.kingsrook.qqq.backend.core.utils.CollectionUtils;
import com.kingsrook.qqq.middleware.javalin.executors.io.VersionInput;
import com.kingsrook.qqq.middleware.javalin.executors.io.VersionOutputInterface;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractMiddlewareVersion;
import com.kingsrook.qqq.middleware.javalin.specs.extensions.MiddlewareSpecExtension;
import com.kingsrook.qqq.middleware.javalin.specs.v1.responses.components.UiApiExtensionInfo;
import com.kingsrook.qqq.middleware.javalin.terminallogin.TerminalLoginStore;


/*******************************************************************************
 ** Executor for the version endpoint: describes the API's semantic version,
 ** features and registered extensions, so clients can check compatibility
 ** before they sign in.
 *******************************************************************************/
public class VersionExecutor extends AbstractMiddlewareExecutor<VersionInput, VersionOutputInterface>
{
   private static final String FEATURE_AVATARS       = "avatars";
   private static final String FEATURE_DURABLE_JOBS  = "durableJobs";
   private static final String FEATURE_RECORD_SEARCH = "recordSearch";
   private static final String FEATURE_TERMINAL_LOGIN = "terminalLogin";

   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   public void execute(VersionInput input, VersionOutputInterface output) throws QException
   {
      AbstractMiddlewareVersion version = input.getMiddlewareVersion();
      String                    semver  = version.getSemanticVersion();

      output.setApiVersion(semver);
      output.setBasePath(("/qqq/" + version.getVersionBasePath()).replaceAll("/+", "/").replaceFirst("/$", ""));
      output.setSupportedMajorVersions(List.of(majorOf(semver)));
      output.setFeatures(advertisedFeatures(version.getFeatures()));

      List<UiApiExtensionInfo> extensions = new ArrayList<>();
      for(MiddlewareSpecExtension extension : version.getExtensions().values())
      {
         extensions.add(new UiApiExtensionInfo()
            .withName(extension.getName())
            .withVersion(extension.getSemanticVersion())
            .withPathPrefix(extension.getEffectivePathPrefix())
            .withDescription(extension.getDescription()));
      }
      output.setExtensions(extensions);
      output.setClientChannels(new ArrayList<>(ClientChannelsMetaData.of(QContext.getQInstance()).getChannels().keySet()));
   }



   /***************************************************************************
    ** The version's features, less those that need something this instance
    ** has not installed: "avatars" is advertised only when user profiles
    ** (the profile table and the avatar storage behind GET /avatars) are
    ** installed; "durableJobs" only when the durable jobs tables (which the
    ** /jobs routes are bound for) are installed; and "recordSearch" only when
    ** there is something to search - a record search provider, or a table
    ** with search fields.  The native session features are advertised only
    ** when the OAuth2 native session login policy is valid ("nativeSessionLogin"),
    ** requires nonce validation ("nativeSessionNonceValidation"), or has provider
    ** logout configured ("nativeSessionLogout").
    ***************************************************************************/
   static List<String> advertisedFeatures(List<String> features)
   {
      QInstance qInstance            = QContext.getQInstance();
      boolean   profilesInstalled    = UserProfilesMetaData.of(qInstance) != null;
      boolean   durableJobsInstalled = qInstance.getTable(DurableJobsTables.TABLE_JOB) != null && qInstance.getTable(DurableJobsTables.TABLE_LOG) != null;
      boolean   recordSearchBacked   = qInstance.getRecordSearchProvider() != null
         || CollectionUtils.nonNullMap(qInstance.getTables()).values().stream().anyMatch(table -> CollectionUtils.nullSafeHasContents(table.getSearchFields()));
      boolean nativeSessionLogin = qInstance.getAuthentication() instanceof OAuth2AuthenticationMetaData oauth2
         && oauth2.getNativeSessionLogin() != null && oauth2.getNativeSessionLogin().isValid();
      boolean nativeNonce = nativeSessionLogin && ((OAuth2AuthenticationMetaData) qInstance.getAuthentication()).getNativeSessionLogin().getRequireNonceValidation();

      boolean callbackPolicies = nativeNonce && !((OAuth2AuthenticationMetaData) qInstance.getAuthentication()).getNativeSessionLogin().getNonceValidationOverrides().isEmpty();

      return (features.stream()
         .filter(feature -> profilesInstalled || !FEATURE_AVATARS.equals(feature))
         .filter(feature -> durableJobsInstalled || !FEATURE_DURABLE_JOBS.equals(feature))
         .filter(feature -> recordSearchBacked || !FEATURE_RECORD_SEARCH.equals(feature))
         .filter(feature -> nativeSessionLogin || !"nativeSessionLogin".equals(feature))
         .filter(feature -> nativeNonce || !"nativeSessionNonceValidation".equals(feature))
         .filter(feature -> callbackPolicies || !"nativeSessionCallbackNoncePolicies".equals(feature))
         .filter(feature -> TerminalLoginStore.isEnabled() || !FEATURE_TERMINAL_LOGIN.equals(feature))
         .filter(feature -> !"nativeSessionLogout".equals(feature) || com.kingsrook.qqq.backend.core.modules.authentication.implementations.NativeSessionLogoutSupport.isConfigured(qInstance))
         .toList());
   }



   /***************************************************************************
    ** The MAJOR of a semantic version (1 when it has none, e.g. "v1").
    ***************************************************************************/
   static int majorOf(String semver)
   {
      String major = semver == null ? "" : semver.replaceFirst("\\..*", "").replaceAll("\\D", "");
      try
      {
         return (major.isEmpty() ? 1 : Integer.parseInt(major));
      }
      catch(NumberFormatException e)
      {
         return (1);
      }
   }
}
