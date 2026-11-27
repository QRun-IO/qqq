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

package com.kingsrook.qqq.backend.core.jobs;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.actions.tables.UpdateAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.jobs.model.JobStatus;
import com.kingsrook.qqq.backend.core.jobs.model.LaunchRequest;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.actions.tables.QInputSource;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QFilterCriteria;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSession;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.modules.authentication.QAuthenticationModuleDispatcher;
import com.kingsrook.qqq.backend.core.serviceidentity.ServiceIdentities;
import com.kingsrook.qqq.backend.core.utils.StringUtils;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** Scheduled processes as durable jobs (spec section 2.4, "Scheduled").
 **
 ** A scheduled run becomes a job when durable jobs are on, the instance's
 ** scheduledRunsAsJobs is true (the default), and the process opted in: it is
 ** alwaysDurable, explicitly eligible in its durable meta data, or named in the
 ** instance's eligibleProcessNames. (Processes that are only eligible by kind,
 ** such as any streamed ETL, keep running inline when scheduled.)
 **
 ** The job is owned by the scheduler's user, or, when the scheduler runs as the
 ** system user, by DurableJobsMetaData.scheduledJobsUserId. Without an owner the
 ** run stays inline, as it was before durable jobs.
 *******************************************************************************/
public final class ScheduledJobs
{
   private static final QLogger LOG = QLogger.getLogger(ScheduledJobs.class);

   public static final String CHANNEL_SCHEDULER = "scheduler";

   private static final Set<String>          MIGRATED_LEGACY_OWNER = ConcurrentHashMap.newKeySet();
   private static final List<Serializable> UNFINISHED_STATUSES   = List.of(JobStatus.AWAITING_CONFIRMATION.getPossibleValueId(), JobStatus.QUEUED.getPossibleValueId(),
      JobStatus.PLANNING.getPossibleValueId(), JobStatus.RUNNING.getPossibleValueId(), JobStatus.PAUSING.getPossibleValueId(), JobStatus.PAUSED.getPossibleValueId(),
      JobStatus.NEEDS_REVIEW.getPossibleValueId());

   private static final Set<String> WARNED_NO_OWNER = ConcurrentHashMap.newKeySet();



   /*******************************************************************************
    ** Static helpers only.
    *******************************************************************************/
   private ScheduledJobs()
   {
   }



   /*******************************************************************************
    ** Whether a scheduled run of this process becomes a job.
    *******************************************************************************/
   public static boolean runsAsJob(QProcessMetaData process)
   {
      DurableJobsMetaData settings = DurableJobsMetaData.of(QContext.getQInstance());
      if(settings == null || process == null || !Boolean.TRUE.equals(settings.getScheduledRunsAsJobs()))
      {
         return (false);
      }
      DurableProcessMetaData durable = DurableProcessMetaData.of(process);
      if(durable != null && Boolean.FALSE.equals(durable.getEligible()))
      {
         return (false);
      }
      boolean optedIn = (durable != null && (Boolean.TRUE.equals(durable.getAlwaysDurable()) || Boolean.TRUE.equals(durable.getEligible())))
         || settings.getEligibleProcessNames().contains(process.getName());
      return (optedIn && DurableJobs.isEligible(process));
   }



   /*******************************************************************************
    ** When a scheduled run of the process should be a job, launch it and return
    ** the job id. Null means: run it inline, as before. A launch that fails (for
    ** example, over the queue cap) throws; the caller logs it and skips this run,
    ** the next schedule tick tries again.
    *******************************************************************************/
   public static Integer launchIfDurable(QProcessMetaData process, Map<String, Serializable> values) throws QException
   {
      if(!runsAsJob(process))
      {
         return (null);
      }

      QInstance instance = QContext.getQInstance();
      QSession  owner    = ownerSession(instance);
      if(owner == null)
      {
         if(WARNED_NO_OWNER.add(process.getName()))
         {
            LOG.warn("Scheduled process runs inline: it would run as a durable job, but the scheduler runs as the system user and durable jobs have no scheduledJobsUserId",
               logPair("processName", process.getName()));
         }
         return (null);
      }
      if(!StringUtils.hasContent(owner.getClientChannel()))
      {
         owner.setClientChannel(CHANNEL_SCHEDULER);
      }

      Integer[] jobId = new Integer[1];
      QContext.<QException>withTemporaryContext(new CapturedContext(instance, owner), () ->
      {
         jobId[0] = DurableJobs.launch(new LaunchRequest(process.getName()).withValues(values).withInputSource(QInputSource.SYSTEM));
      });
      LOG.info("Scheduled process launched as a durable job", logPair("processName", process.getName()), logPair("jobId", jobId[0]));
      return (jobId[0]);
   }



   /*******************************************************************************
    ** Once per node: unfinished scheduler-launched jobs still owned by the old
    ** scheduledJobsUserId move to the service principal, so their next claims
    ** (which re-mint the owner's session) do not fail after the upgrade.
    *******************************************************************************/
   static void migrateLegacyOwner(QInstance instance, String principal)
   {
      String legacyUserId = DurableJobsMetaData.of(instance).getScheduledJobsUserId();
      if(!StringUtils.hasContent(legacyUserId) || !MIGRATED_LEGACY_OWNER.add(System.identityHashCode(instance) + ":" + principal))
      {
         return;
      }
      try
      {
         Integer moved = SystemScope.call(() ->
         {
            List<QRecord> jobs = new QueryAction().execute(new QueryInput(DurableJobsTables.TABLE_JOB).withFilter(new QQueryFilter()
               .withCriteria(new QFilterCriteria("userId", QCriteriaOperator.EQUALS, legacyUserId))
               .withCriteria(new QFilterCriteria("clientChannel", QCriteriaOperator.EQUALS, CHANNEL_SCHEDULER))
               .withCriteria(new QFilterCriteria("status", QCriteriaOperator.IN, UNFINISHED_STATUSES)))).getRecords();
            if(jobs.isEmpty())
            {
               return (0);
            }
            List<QRecord> updates = new ArrayList<>();
            for(QRecord job : jobs)
            {
               updates.add(new QRecord().withValue("id", job.getValue("id")).withValue("userId", ServiceIdentities.PRINCIPAL_ID_PREFIX + principal));
            }
            if(DurableJobsMetaData.of(instance).isTransactionalAdmissionEnabled())
            {
               return (JobAdmission.transaction(DurableJobsMetaData.of(instance), null, transaction ->
               {
                  var store = new com.kingsrook.qqq.backend.core.jobs.store.DurableJobStore(DurableJobsMetaData.of(instance), transaction);
                  int count = 0;
                  for(QRecord update : updates)
                  {
                     QRecord current = store.getJob(update.getValueInteger("id"));
                     if(current != null && legacyUserId.equals(current.getValueString("userId"))
                        && CHANNEL_SCHEDULER.equals(current.getValueString("clientChannel")) && UNFINISHED_STATUSES.contains(current.getValueString("status")))
                     {
                        store.updateJob(update.getValueInteger("id"), Map.of("userId", ServiceIdentities.PRINCIPAL_ID_PREFIX + principal));
                        count++;
                     }
                  }
                  return (count);
               }));
            }
            new UpdateAction().execute(new UpdateInput(DurableJobsTables.TABLE_JOB).withRecords(updates));
            return (updates.size());
         });
         if(moved > 0)
         {
            LOG.info("Moved unfinished scheduled jobs to the service principal", logPair("count", moved), logPair("principal", principal), logPair("previousOwner", legacyUserId));
         }
      }
      catch(Exception e)
      {
         MIGRATED_LEGACY_OWNER.remove(System.identityHashCode(instance) + ":" + principal);
         LOG.warn("Could not move unfinished scheduled jobs to the service principal; will retry", e, logPair("principal", principal));
      }
   }



   /*******************************************************************************
    ** The session that owns a scheduled job: the scheduler's own user, else the
    ** configured scheduledJobsUserId's automated session, else null.
    *******************************************************************************/
   static QSession ownerSession(QInstance instance) throws QException
   {
      QSession current = QContext.getQSession();
      if(current != null && !(current instanceof QSystemUserSession) && StringUtils.hasContent(DurableJobsSecurity.userId(current)))
      {
         return (current);
      }

      //////////////////////////////////////////////////////////////////////////
      // a declared service principal owns scheduled jobs (no fallback to a  //
      // user or the system user when it is unavailable: the tick fails and  //
      // the principal's alert is raised)                                    //
      //////////////////////////////////////////////////////////////////////////
      String principal = DurableJobsMetaData.of(instance).getScheduledJobsServicePrincipal();
      if(StringUtils.hasContent(principal))
      {
         migrateLegacyOwner(instance, principal);
         QSession session = ServiceIdentities.session(instance, principal);
         DurableJobsSecurity.applyToSession(session);
         return (session);
      }

      String userId = DurableJobsMetaData.of(instance).getScheduledJobsUserId();
      if(!StringUtils.hasContent(userId))
      {
         return (null);
      }
      QSession session = new QAuthenticationModuleDispatcher().getQModule(instance.getAuthentication()).createAutomatedSessionForUser(instance, userId);
      if(session == null || session instanceof QSystemUserSession || !userId.equals(DurableJobsSecurity.userId(session)))
      {
         LOG.warn("Could not create the session of the scheduled jobs user", logPair("scheduledJobsUserId", userId));
         return (null);
      }
      com.kingsrook.qqq.backend.core.actions.profile.UserProfiles.applyIfInstalled(instance, session);
      return (session);
   }
}
