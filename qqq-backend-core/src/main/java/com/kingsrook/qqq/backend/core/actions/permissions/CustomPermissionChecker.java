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

package com.kingsrook.qqq.backend.core.actions.permissions;


import java.util.Collection;
import java.util.List;
import com.kingsrook.qqq.backend.core.exceptions.QPermissionDeniedException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.AbstractActionInput;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithName;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.MetaDataWithPermissionRules;
import com.kingsrook.qqq.backend.core.model.metadata.permissions.QPermissionRules;


/*******************************************************************************
 * For special cases of applying permissions, an application can implement a
 * custom permission checker via this interface - and place it on a table, process,
 * report, app, or widget via
 * {@link QPermissionRules#withCustomPermissionChecker(QCodeReference)}.
 *******************************************************************************/
public interface CustomPermissionChecker
{
   QLogger LOG = QLogger.getLogger(CustomPermissionChecker.class);

   /*******************************************************************************
    * This is the primary method of the interface, which is called when it's time
    * to check if a user (current session) has permission.
    *
    * <p>QQQ reaches it through the three-argument overload below, which also
    * says what kind of permission is asked for.  Implement that one to decide by
    * the kind of permission; this one then answers a caller that has none.
    *
    * @param actionInput generally the input data container for the action being
    *                    performed - e.g., an InsertInput or RunProcessInput
    * @param metaDataWithPermissionRules the table/process/etc that is being requested
    *                                    by a user.
    * @throws QPermissionDeniedException to indicate the user does not have permission.
    * The method should return without exception to indicate permission granted,
    *******************************************************************************/
   void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules) throws QPermissionDeniedException;


   /*******************************************************************************
    * The method QQQ calls: the same question as
    * {@link #checkPermissionsThrowing(AbstractActionInput, MetaDataWithPermissionRules)},
    * with the kind of permission being asked for, so that an implementation never
    * has to work it out from the Java class of the action input.
    *
    * <p>QQQ asks {@link TablePermissionSubType#READ} of a table for every way of
    * reading it - query, get, count, aggregate, export, record search, a
    * possible-value search, listing the table in the meta data, and a read check
    * made on behalf of another action (a record's audit history, a saved report,
    * a joined table) - and {@link TablePermissionSubType#INSERT},
    * {@link TablePermissionSubType#EDIT} or {@link TablePermissionSubType#DELETE}
    * for a write, including when it only asks whether to offer one (the insert,
    * edit and delete flags of the table's meta data).  The action input differs
    * between those callers, and new callers are added over time; the sub-type
    * does not.  An implementation that allows reads and refuses writes should
    * therefore decide by the sub-type:
    *
    * <pre>
    * if(permissionSubType != TablePermissionSubType.READ) { throw ... }
    * </pre>
    *
    * and look at the action input only for what the sub-type cannot say (a
    * filter, the records of a write).
    *
    * <p>The default implementation calls the two-argument method, so an
    * implementation written before this method existed behaves exactly as it
    * did.  An implementation that wraps another checker must override this
    * method and pass the sub-type on, or the wrapped checker never sees it.
    *
    * @param actionInput generally the input data container for the action being
    *                    performed - e.g., an InsertInput or RunProcessInput
    * @param metaDataWithPermissionRules the table/process/etc that is being requested
    *                                    by a user.
    * @param permissionSubType what is being asked for: a
    *                          {@link TablePermissionSubType} for a table; for a
    *                          process, report, app or widget, the sub-type whose
    *                          {@link PermissionSubType#getPermissionSuffix()} is
    *                          "hasAccess".
    * @throws QPermissionDeniedException to indicate the user does not have permission.
    * The method should return without exception to indicate permission granted,
    *******************************************************************************/
   default void checkPermissionsThrowing(AbstractActionInput actionInput, MetaDataWithPermissionRules metaDataWithPermissionRules, PermissionSubType permissionSubType) throws QPermissionDeniedException
   {
      checkPermissionsThrowing(actionInput, metaDataWithPermissionRules);
   }


   /***************************************************************************
    * To assist with {@link PermissionsHelper#getAllAvailablePermissions(QInstance)}
    * this method indicates that this implementation of this interface has implemented
    * {@link #buildAvailablePermission(QPermissionRules, PermissionSubType, String, MetaDataWithName, String)}
    * or {@link #buildAvailablePermissions(QPermissionRules, PermissionSubType, String, MetaDataWithName, String)}.
    *
    * @return in the default implementation, false is returned.
    ***************************************************************************/
   default boolean handlesBuildAvailablePermission()
   {
      return (false);
   }


   /***************************************************************************
    * To assist with {@link PermissionsHelper#getAllAvailablePermissions(QInstance)}
    * this method lets the application return a specialized {@link AvailablePermission}
    * object, e.g., with the name that the permission name that the custom checker
    * will use.
    *
    * @return an {@link AvailablePermission} object to add to the set of all
    * available permissions.  If null, then no permission is added to that result.
    * @see #buildAvailablePermissions(QPermissionRules, PermissionSubType, String, MetaDataWithName, String)
    * @see #buildBaseAvailablePermission(QPermissionRules, PermissionSubType, MetaDataWithName, String)
    ***************************************************************************/
   default AvailablePermission buildAvailablePermission(QPermissionRules rules, PermissionSubType permissionSubType, String baseName, MetaDataWithName metaDataWithName, String objectType)
   {
      if(handlesBuildAvailablePermission())
      {
         LOG.warn("An instance of CustomPermissionChecker stated that it handlesBuildAddEffectiveAvailablePermission, but did not implement buildAvailablePermission (or else it called super)");
      }

      return (null);
   }


   /***************************************************************************
    * To assist with {@link PermissionsHelper#getAllAvailablePermissions(QInstance)}
    * this method lets a custom permission checker that checks more than one
    * permission name (e.g., an admin permission or an operator permission)
    * declare all of them.
    *
    * <p>The default implementation delegates to
    * {@link #buildAvailablePermission(QPermissionRules, PermissionSubType, String, MetaDataWithName, String)}
    * for full backwards compatibility.</p>
    *
    * @return zero or more {@link AvailablePermission} objects to add to the set
    * of all available permissions.
    ***************************************************************************/
   default Collection<AvailablePermission> buildAvailablePermissions(
      QPermissionRules rules,
      PermissionSubType permissionSubType,
      String baseName,
      MetaDataWithName metaDataWithName,
      String objectType)
   {
      AvailablePermission single = buildAvailablePermission(rules, permissionSubType, baseName, metaDataWithName, objectType);
      return (single == null ? List.of() : List.of(single));
   }


   /***************************************************************************
    * Helper method for implementors of buildAvailablePermission - that creates
    * an {@link AvailablePermission} with all fields set *other* than `name`
    * (e.g., the name of the permission).
    ***************************************************************************/
   default AvailablePermission buildBaseAvailablePermission(QPermissionRules rules, PermissionSubType permissionSubType, MetaDataWithName metaDataWithName, String objectType)
   {
      PermissionSubType effectivePermissionSubType = PermissionsHelper.getEffectivePermissionSubType(rules, permissionSubType);
      if(effectivePermissionSubType == null)
      {
         return (null);
      }

      return (new AvailablePermission()
         .withObjectName(metaDataWithName.getLabel())
         .withObjectType(effectivePermissionSubType.toString())
         .withPermissionType(effectivePermissionSubType.toString())
         .withObjectType(objectType));
   }

}
