# Changelog

All notable changes to QQQ will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 4.3.1

API requests and discovery now use the active application graph. Check host cookie,
CORS and CSRF settings when upgrading. Keep field read restrictions in place
for filters and record actions.

The release runs Maven verification with the project's existing checks.
The standalone style goal selected incompatible defaults in the prior tag
build. No runtime code changed in this packaging correction.

This publication uses a signed source tag, reproducible JARs, checksums and
an aggregate dependency inventory under EX-0022. Separate build provenance
and inventory attestations are unavailable. Compare downloads with the
independent build recorded in the
[release checklist](https://git.kof22.com/QRun-IO/qqq/issues/1414).

## [Unreleased]

> **Required host step before deploying this version: add the standard date columns to core's tables.** Every table core declares now has `createDate` and `modifyDate` (see *Standard dates on every core table* under Added). An application creates these tables, so it adds the columns - `docs/migration/standard-dates/postgresql.sql` and `mysql.sql`, summarized under Migration - **before** it runs this version. **An application started against a database without them refuses to start**: `QApplicationJavalinServer.start()` checks the tables the instance has, once, before anything listens or runs, and fails with one message that names every missing column and the scripts (`StandardDateColumnsCheck`). An application that starts some other way and does not call the check does not fail cleanly on a missing column, it loses data quietly: an audit that cannot be inserted is logged (`Error performing an audit`) and dropped while the audited write succeeds; inside a caller's transaction on PostgreSQL the failed audit insert aborts the transaction, so the caller's own write is not stored although the insert reported success and the commit returned normally; job status transitions roll back, job events and logs are dropped, workers cannot register, health results, API logs and query statistics stop, and OAuth2 sign-in fails where a redirect-state table is used. The columns are nullable with a default, so the previous version keeps working against the migrated database while a rolling deployment finishes.

### Security
- **Operation-specific credential boundaries (#1269).** Credential scopes can restrict named path objects per canonical UI operation without constraining authorized process internals. Mixed bearer/session-cookie requests return 403; bearer requests remain stateless, session creation refuses bearer conversion, and operation-scoped credentials cannot bypass their boundary through legacy or application API routes. See `docs/OPERATION-CREDENTIAL-SCOPES.md`.
- **System table permission hardening.** QQQ's own system tables now need an explicit permission to read directly, through every API (UI API table query/get/count/export, the model API, the legacy routes, saved reports and standalone possible values), even in an instance whose default rules leave its tables unprotected:
  - the audit tables (`audit`, `auditDetail`, `auditTable`, `auditUser`) need `audit.read`, and the query statistics tables (`queryStat`, `queryStatJoinTable`, `queryStatCriteriaField`, `queryStatOrderByField`) need `queryStat.read` (one permission per group; an instance whose default rules are protected keeps its level, e.g. `audit.hasAccess` under `HAS_ACCESS_PERMISSION`). Holders see them as ordinary tables. Apps that granted the per-table names (`auditDetail.read`, ...) grant `audit.read` instead;
  - `userSession` and `redirectState` are hidden and locked to every role, admins included, like `userSessionRefreshToken` already was (`UserSessionMetaDataProducer`, `RedirectStateMetaDataProducer`; the enricher locks an OAuth2 instance's own session and state tables that have no rules). The authentication modules keep reading and writing them as the system user (Auth0's session bookkeeping marks its inputs as a permission bypass);
  - record history is unchanged for users: `GetAuditsForRecord` is no longer protected by a permission of its own. It checks that the caller may read the record (table READ; on a table with record security locks, the record itself) and then reads that record's audit rows past the audit tables' rules, so apps that never declared audit permissions keep record history. `setProcessPermissionToBeBasedOnAuditTableReadPermission` remains as an opt-in to the stricter rule;
  - writing audits (`AuditAction`) and query statistics never needs these permissions, even with core permission enforcement on;
  - rendering a saved report now needs READ on its table and joined tables (the report's queries run trusted);
  - the assistant's `get_record_history` tool keeps its stricter rule (READ on the audit table, plus the host's assistant audit opt-in), so it now needs `audit.read`.

  The rules are set by the tables' meta-data providers (`SystemTablePermissions`); an application that sets its own permission rules on one of these tables after defining it replaces them.
- `QMetaDataVariableInterpreter` has an explicit trusted/untrusted input mode (`setTrustedInput`). An interpreter that handles user-supplied values (one with value maps, such as the ones for query filter criteria and report formulas, which now set it explicitly) does not resolve `${env.X}`, `${prop.X}` or `${file.PATH}` references; they stay literal text. Metadata-time interpretation is unchanged, and `${input.X}` and the other value-map references behave as before. Applications that relied on env or prop references in filter or report values must resolve them in trusted code instead.
- Durable jobs can no longer be launched (or auto-diverted) from an access-token session: a scoped credential (`QCredentialScope`, e.g. a PAT) or a bearer request. A worker could not hold the job to the token's scope, expiry or revocation, so a scoped token could otherwise start work that ran with the user's full permissions and outlived the token (review finding N1). Launch from an interactive sign-in instead; that path uses job grants.

### Added
- **Server-mediated terminal login (UI API 1.13.0, feature `terminalLogin`).** CLI and TUI clients sign in through the browser on every QQQ deployment with zero extra identity provider clients, redirect URIs or Java configuration: the terminal starts a PKCE-bound challenge (`POST /qqq/v1/terminalLogin`), the user confirms its `XXXX-XXXX` code in the Next UI (`/terminal-login`) or the built-in page (`/qqq/v1/terminalLogin/authorize`), and the terminal polls for a new session of its own. The Next UI completes with its own OAuth2 code (or Auth0 token), creating an independent session (own `userSession` row and refresh token) without touching the browser's cookies; other dashboards approve from the signed-in session (`X-QQQ-Terminal-Approve: 1`). Poll tokens are stored only as SHA-256 hashes, challenges expire after 5 minutes and are consumed once, and every route is rate limited per client. On by default; `QApplicationJavalinServer.withTerminalLoginEnabled(false)` turns it off. Authentication modules gain `createTerminalSession` (implemented for OAuth2, Auth0, TABLE_BASED, MOCK and FULLY_ANONYMOUS). Pending logins are held in the memory of one node: a multi-node deployment routes `/qqq/v1/terminalLogin` with sticky sessions. See `docs/UI-API-CLIENTS.md` section 7.
- **`StoredRowsRead`: the rows of a table as the backend holds them.** A query, also a raw read (`QueryInput.withRawRead`), is a session's view: record locks leave out the rows the session holds no key for, and the table's post-query customizer may drop rows, change them or refuse the reader. A backup needs the stored data instead, and found the difference the hard way: a scheduled backup, running as the system session, read a table whose lock's key type names no all-access key as empty and reported success, and a customizer that wanted a signed-in person ended its run. `StoredRowsRead.authorize(table, RawReadReason)` then `StoredRowsRead.read(grant, filter, transaction)`, or `KeysetPager.withStoredRows(RawReadReason)` for a paged read, return what was written: no record lock, no post-query customizer, nothing hidden or masked, heavy fields fetched, no virtual field, no value behavior, nothing translated.
  - **Gated and narrow.** The reason's permission check must pass (there is no unchecked form) and the read is logged and audited, once for a whole paged read. Only `StoredRowsRead` can make the grant a backend accepts, so a backend's `QueryInterface.readStoredRows` cannot be reached around the check, following the pattern of `UniqueKeyLookup` and `AssociatedRecordDiscovery`.
  - **Backends opt in.** The RDBMS backends (and so PostgreSQL and SQLite) and the memory backend implement it. Any other backend refuses with "Backend does not implement stored-row reads"; it never answers with a session's view.
  - **Nothing else changes.** `QueryAction`, `withRawRead` and every existing read keep their behavior; a raw read still applies record locks, as before.
- **Standard dates on every core table.** Every table core declares for an application has `createDate` and `modifyDate`: `DATE_TIME`, not editable, maintained by QQQ (`DynamicDefaultValueBehavior.CREATE_DATE` / `MODIFY_DATE`). The tables that gained a field: `audit` and `auditDetail` (both); `jobs_event`, `jobs_row_error` and `jobs_upload` (`modifyDate`), `jobs_log` and `jobs_worker` (both); `health_check`, `health_check_result` and `health_component` (both); `redirectState` (`modifyDate`); `output_delivery` and `delivery_log` (both); `queryStat`, `queryStatJoinTable`, `queryStatCriteriaField` and `queryStatOrderByField` (both); `apiLog` (qqq-middleware-api) and `outboundApiLog` (qqq-backend-module-api) (both); in qqq-esb the processed-message table (both) and the outbox (`modifyDate`; its `createDate` field is the existing `created_at` column). No field or column is renamed: a table's own times (`audit.timestamp`, `jobs_log.loggedAt`, `jobs_worker.startedAt` / `heartbeatAt`, `health_check.lastRunAt`, ...) stay as they are. `reportStorage` is a storage table (a reference and its contents), not a table of records, and has no dates.
  - **Written in the statements core already runs.** Rows written through QQQ's insert and update actions get the dates from the field behaviors, in that insert or update. The jobs kernel's and the health runner's conditional updates (claims, heartbeats, checkpoints, progress, fencing, lease expiry, resolving a failed row) are not update actions, so each now carries `modifyDate` in its own statement: a heartbeat or a claim that moves a row moves its `modifyDate`. No statement, query or lock is added.
  - **An audit row is written once.** `audit` and `auditDetail` rows get both dates in the bulk inserts `AuditAction` already makes, as the same instant, and are never updated. `audit.timestamp` is still the time of the event. `AuditActionCustomizerInterface.customizeRecord` is handed the same record as before (the dates are set afterwards, in the insert). A record's history (`GetAuditsForRecord`) returns every field of the audit rows, as it always has, so each row now also carries `createDate`, `modifyDate`, `auditDetail.createDate` and `auditDetail.modifyDate`; its rows, order, counts and paging are unchanged.
  - **Record version.** A `DATE_TIME` field with the `MODIFY_DATE` behavior is its table's record version, so these tables now have one (`PATCH /table/{tableName}/{primaryKey}` with `expectedVersion` is refused with 409 when the row changed). Core's own writes never send an expected version and are never refused. `health_check` is the exception: the runner rewrites a check's row on every run while people edit its settings, so it opts out (`recordVersionField` empty) and an edit is not refused because the check ran, as before.
  - **Record screens.** With `AuditsMetaDataProvider.withDefineRecordScreens(true)`, `audit` and `auditDetail` get a `dates` section; the other tables list the new fields in a section they already had.
  - **Checked at startup.** `StandardDateColumnsCheck.verify(qInstance)` asks the database, once, whether each of these tables that the instance has holds its new columns, and throws naming every missing one. `QApplicationJavalinServer.start()` calls it before anything listens; qqq-esb's runtime service checks the two ESB tables an application enabled. An application with another launcher calls `verify` itself. The check runs in the instance's own context, so it uses the application's connection pool. Only a backend with columns to ask about answers (`QBackendModuleInterface.findMissingColumns`, implemented by the RDBMS module with one statement per column that returns no rows and gives up after five seconds, which is not configurable). Only the database's own "no such column" answer counts as missing (SQLState `42703` on PostgreSQL, `42S22` on MySQL and H2). What the check does **not** cover, each time without refusing to start: a table on a memory, API or other backend without columns (not looked at); **a backend that uses variants (never checked: there is no variant to connect with when the application starts)**; a table the database does not have at all; **a table the application's account cannot read, or a column it cannot read, or a table locked by another session (logged at WARN as not checked, with the table's name and the SQLState)**; and a database that cannot be reached at that moment (asked once per backend, then logged at WARN that the check was skipped for that backend and that an unmigrated database would lose audits silently).
  - **`jobs_row_error.resolved` is editable by people and the table now has a record version**, so a save that carries the version read before the kernel resolved the row (or pointed it at a retry job) is refused with 409 and the row is read again.
- **Record history is read a page at a time** (`GetAuditsForRecord`, the process behind a record's audit dialog). New optional inputs `pageSize` (audits on a page, 1 to 1000) and `skip` (audits before the page, default 0) return every detail of exactly those audits, in a stable order (timestamp, then audit id; newest first unless `isSortAscending`), with new outputs `auditCount` (the number of audits the record has), `hasMore`, and the `pageSize` and `skip` that were used. The next page is at `skip + pageSize`. An audit is never cut between pages, and only the details of the page's audits are read. The row shape of `audits` is unchanged (one row per audit detail, its fields under `auditDetail.`). Who may see a history is unchanged: READ on the audited table and, on a table with record security locks, the record itself.
  - A caller that sends no `pageSize` gets what it always got: the first `limit` rows (default 1000, a row being an audit detail) and, only when that limit was reached, `distinctCount` (the rows the history has). It now also gets `hasMore`. The rows are the same ones as before; the database no longer joins and sorts the record's whole history to find them (a `limit` over 1000 is still read as one query).
  - A client can tell a server without pages from the response: it ignores `pageSize` and returns no `auditCount`.
- **Automatic logoff after user inactivity** (OAuth2 stored sessions; `UserInactivitySupport`). `OAuth2AuthenticationMetaData.withUserInactivityTimeoutSeconds(n)` ends a session once `n` seconds have passed since the last user action its client stated in the `X-QQQ-User-Activity-Age` request header; requests alone no longer keep such a session alive, and the check runs before a cached session is used or the access token is renewed. Needs the opt-in `userSessionActivity` table (`UserSessionActivityMetaDataProducer`; columns `id`, `create_date`, `modify_date`, `session_uuid` unique, `last_user_activity_at`); instance validation refuses a timeout without it or under 60 seconds. Sessions that exist when a host switches it on have no recorded user action and end at their next request. UI API 1.12.0 publishes the timeout. Off by default: hosts that set nothing are unchanged.
- **Memory-pressure probes and `/live`** (`docs/DEPLOYMENT-MODES.md#memory-pressure`). Two core checks watch this JVM's heap after GC and GC pause time (`JvmMemoryPressure`): `core.jvm.memory_pressure` (READINESS, on `/ready`) is DEGRADED while pressured, and DOWN after 15 s when the host sets `QQQ_HEALTH_MEMORY_READINESS_ACTION=down` (multi-replica only; the single-node default never leaves the load balancer); `core.jvm.memory_pressure_sustained` (LIVENESS) is DOWN after 120 s of pressure. The new `GET /live` route runs only checks flagged `includeInLivenessProbe`, so pointing a Kubernetes liveness probe at it restarts a JVM stuck in GC thrash (a kof22 web pod served 4-6 s responses for about a minute before OutOfMemoryError on 2026-10-16) without ever restarting for a database or provider outage. Thresholds: `QQQ_HEALTH_HEAP_AFTER_GC_PERCENT` (85), `QQQ_HEALTH_HEAP_RECOVER_PERCENT` (75), `QQQ_HEALTH_GC_TIME_PERCENT` (30), `QQQ_HEALTH_MEMORY_WINDOW_SECONDS` (30), `QQQ_HEALTH_MEMORY_READINESS_AFTER_SECONDS` (15), `QQQ_HEALTH_MEMORY_LIVENESS_AFTER_SECONDS` (120); `QQQ_HEALTH_MEMORY_PRESSURE_ENABLED=false` removes both. `HealthCheckMetaData` gains `includeInLivenessProbe` and `probeCache` (false: `/ready` runs the check live instead of using the runner's last result).
- **Pod restarts on System Health** (opt-in): with `QQQ_HEALTH_POD_RESTARTS_SELECTOR` set and a mounted service account token that may list pods, `core.kubernetes.pod_restarts` (DEPENDENCY, 60 s) reads the app's pods from the Kubernetes API and is DEGRADED when a container restarted in the last hour, naming the cause (JVM out of memory = exit 3, OOMKilled), and DOWN in CrashLoopBackOff, so crashes raise the standard `health.check.*` alerts.
- **Service identities, owner decision 2026-10-16 (D2 amended):** work a principal does on behalf of a user now has exactly that user's current access by default: every permission (processes, writes and deletes included) and every record-lock key. `QServicePrincipalMetaData.DelegatedAccess.INTERSECT_WITH_PRINCIPAL` keeps the narrower behavior. User-owned durable jobs without a grant run on the user's behalf through the declared `scheduler` principal, instead of a token-less automated session.
- **Service identities** (`docs/SERVICE-IDENTITY.md`): background work can run as a named service principal instead of the system user or a token-less session. Declare one with `ServiceIdentitiesMetaData.declare(qInstance, new QServicePrincipalMetaData().withName("scheduler"))`, then call `ServiceIdentities.run("scheduler", ...)`, or `runOnBehalfOf("scheduler", userId, ...)` for work done for a user.
  - **OAuth2:** the principal's service account (`QQQ_SERVICE_{NAME}_USERNAME` / `_SECRET`, from the environment only) gets a real access token with `client_credentials` (Authentik: username + app-password token). The session is built through the existing bearer path, so issuer, signature, audience, lifetime and the customizer's policy all apply, and OAuth2 gains no new way to accept a session. The instance needs `bearerTokensEnabled`; validation fails without it.
  - **Token cache:** tokens are cached per node in memory for at most 5 minutes and never handed out with less than 60 s left. A key-only `ClusterCaches` invalidate (`serviceIdentity.tokens`) drops a principal's token on every node. Refusals back off (30 s doubling to 5 min) and raise the `service_identity.unavailable` alert; there is never a fallback to the system user.
  - **Local modules (TABLE_BASED, MOCK, fully anonymous):** a `QServiceSession` carries exactly the principal's declared local permissions and keys. It is valid only when this JVM minted it, and OAuth2 and Auth0 never accept it.
  - **On behalf of a user:** the user's current access (from `createAutomatedSessionForUser`) intersected with the principal's permissions, with all-access keys the principal lacks dropped. The session is valid only while the principal's own session is.
  - **Audit:** rows record `service:{name}`, or `{user} via service:{name}`.
  - Nothing changes until a principal is declared.
  - **Core call sites:** when a principal named `scheduler` is declared, scheduled reports and output deliveries (`DeliverySessions.forOwner`) run on behalf of their owner through it (deliveries made by another principal go through that principal). `DurableJobsMetaData.withScheduledJobsServicePrincipal("scheduler")` makes the principal own scheduled durable jobs (job owner `service:scheduler`). Workers re-mint its session at every claim, and service sessions are not treated as token sessions for job launches. Unfinished scheduler jobs still owned by the old `scheduledJobsUserId` move to the principal once per node. An unavailable principal fails the tick instead of falling back.
  - **Health and guardrail:** each declared principal gets a `service_identity.{name}` health check (category IDENTITY, every 5 min, through the same token cache). It is UP while the principal can authenticate and DOWN otherwise, and never echoes the error. An ArchUnit rule (`SystemSessionAllowListArchitectureTest`) holds core's `QSystemUserSession` construction to an allow-list of plumbing classes, each with its reason (design section 6.3, D6).
- **User profile and avatars** (UI API 1.8.0, QQQ 4.1.0-RC.17, `docs/USER-PROFILE-AVATARS.md`): `new UserProfileMetaDataProvider().defineAll(qInstance, backendName, avatarStorageTableName)` installs the `user_profile` table and a core **Profile** preferences section (photo, display name, and a per-user Gravatar choice when the app sets `withGravatarOptIn(true)`; off by default, so no third-party request is made). Photos are uploaded with `POST /uploads`; the type is detected from magic bytes (PNG, JPEG, GIF, WebP; SVG and everything else refused), the size (5 MB) and dimensions (40 MP) are bounded before decoding, and the image is centre-cropped, turned upright (EXIF orientation) and re-encoded as PNG at 32/64/128/256 px, which strips EXIF/GPS and all other metadata. Images live in the app's storage table at `avatars/{key}/{size}.png` (content-keyed; replaced or removed photos and the consumed upload are deleted; no temporary files). `GET /qqq/v1/avatars/{avatarId}` (opaque id) serves them to signed-in users and `POST /qqq/v1/avatars/lookup` maps user ids to avatar URLs; a chosen Gravatar is fetched and re-encoded by the server; `manageSession` adds `values.user.avatarUrl` and `displayName`. The table is protected (table permissions plus an owner record lock, key type `user_profile_user`; `user_profile_admin` sees all): hosts call `UserProfiles.applyToSession(session)` at sign-in. Decodes are limited to 2 at once per node and 10 photo changes a minute per user. New dependency: `com.twelvemonkeys.imageio:imageio-webp` (WebP decoding).

  Migration (PostgreSQL; applications own the DDL):
  ```sql
  CREATE TABLE user_profile (
     id INTEGER GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
     user_id VARCHAR(255) NOT NULL,
     avatar_id VARCHAR(32),
     display_name VARCHAR(100),
     avatar_key VARCHAR(64),
     avatar_updated_at TIMESTAMPTZ,
     use_gravatar BOOLEAN,
     gravatar_hash VARCHAR(64),
     create_date TIMESTAMPTZ,
     modify_date TIMESTAMPTZ
  );
  CREATE UNIQUE INDEX uq_user_profile_user_id ON user_profile (user_id);
  CREATE UNIQUE INDEX uq_user_profile_avatar_id ON user_profile (avatar_id);
  -- rows written before avatar_id existed (pre-release builds): give each an opaque id
  UPDATE user_profile SET avatar_id = md5(random()::text || clock_timestamp()::text || id::text) WHERE avatar_id IS NULL;
  ```
  Sessions get the profile lock keys centrally: every UI API and legacy request (`ExecutorSessionUtils`, `QJavalinImplementation.setupSession`) and every automated session (jobs, scheduled jobs, deliveries, scheduled reports) through `UserProfiles.applyIfInstalled`. A chosen Gravatar is converted once per version and kept in the avatar storage table (`gravatars/{avatarId}/{version}/{size}.png`) with its own decode permit; a missing one is remembered for ten minutes.
- **Deployment modes, documented and tested** (`docs/DEPLOYMENT-MODES.md`): the exact configuration for a single node (the default, nothing to set), a single node with ESB, and HA on several nodes, plus how to go back to one node. CI job `sample_multinode_acceptance` runs `SampleSingleNodeDefaultsTest`, which checks the single-node defaults end to end with no environment set, and `SampleMultiNodeIT`, which runs packaged sample JVMs on a shared H2 TCP database and broker. That test covers a wizard continuing on another node, cross-node status polls and cancels, one-time secrets, ClusterCaches invalidation over `EsbClusterBus`, a killed node reported as stopped, `/ready` 503 while draining, and a worker node without the web role. The sample adds an opt-in `SAMPLE_CLUSTER_MODE` (off by default). `qqq-middleware-health` becomes a compile dependency of the sample.
- **S3 session credentials** (#1165): `S3BackendMetaData` gains `sessionToken`, so `S3ClientFactory` builds clients that sign with temporary (STS) credentials (`AwsSessionCredentials`), and `credentialsProviderCode`, a `QCodeReference` to an application `AwsCredentialsProvider` for credentials that refresh themselves. Precedence: provider, then keys with a session token, then plain keys, then the SDK default chain. A session token without both keys fails fast. The token and the provider are part of the client cache key. `S3ClientFactory.buildCredentialsProvider` is now public, so callers such as presigners can sign with the same credentials.
- **`${file.PATH}` secret references** (#1165): `QMetaDataVariableInterpreter` reads the trimmed contents of an orchestrator-mounted secret file (Kubernetes secret volume, Docker secret), read-only and re-read on each interpretation. The path must be absolute and, after symbolic links resolve, inside an allowed root: `/var/run/secrets` and `/run/secrets` by default, or `qqq.fileReference.roots` / `QQQ_FILE_REFERENCE_ROOTS` (comma-separated). Files over 1 MiB are refused, and contents are never logged. An interpreter with value maps (user-supplied `${input.X}` values in filters and report formulas) does not read files unless `setFileReferencesEnabled(true)` is called. `S3BackendMetaData.sessionToken` is interpreted like the keys. See `docs/metaData/Backends.adoc`.
- **ESB transactional outbox (qqq-esb)**: with `EsbInstanceMetaData.withOutbox(new EsbOutboxConfig().withEnabled(true))`, table record-change events are written to an outbox table in the same backend transaction as the record write. A failed outbox write fails the write. A relay on every node claims rows with a lease (`FOR UPDATE SKIP LOCKED` on PostgreSQL) and publishes them in order per destination, with backoff retries. A row goes `DEAD` after `maxAttempts`; broker outages don't count as attempts. `SENT` rows are purged after `retentionDays`. Messages carry the row uuid as the `qqq_message_id` JMS property (at-least-once delivery). The `core.esb.outbox` health check reports DEAD and stale PENDING rows. Off by default. See `docs/esb/index.adoc`.
- **ESB idempotent triggers (qqq-esb)**: with `EsbInstanceMetaData.withDedupe(new EsbDedupeConfig().withEnabled(true))`, triggers record processed message ids (`qqq_message_id`, else `ce_id`) in a processed-message table. They skip redelivered messages from failovers, lost commits and outbox re-sends. Off by default.
- **ESB single-broker or HA through config (qqq-esb)**: an Artemis failover url such as `(tcp://a:61616,tcp://b:61616)?ha=true&reconnectAttempts=-1&retryInterval=1000` passes through untouched, and `callFailoverTimeout` defaults to 30 s. A client failover (`FAILOVER`) no longer tears down the connection: the manager keeps it and fires its listeners so triggers rebuild their consumers. A direct publish whose commit a failover rolled back or left in doubt, or whose session went stale, is retried once on a fresh session.
- `RecordChangeEvent.getNotificationsSuppressed()`: true when a write omitted record change events, so a required listener can skip its notification part.
- **Several nodes as one application** (spec `docs/specs/2026-10-15-cluster-ha-design.md`). All of it is opt-in; a single node behaves as before.
  - Shared process and async-job state: `StateProviderMetaData` plus the built-in `TableStateProvider` (any backend, gzip, AES-GCM with `QQQ_STATE_ENCRYPTION_KEY`, which is required once state is shared, TTL plus a sweeper). Any node can serve any process step, status poll, records page or cancel, so sticky sessions are optional. Progress writes are throttled. A cancel made on any node reaches the running job. A job whose node died reports "server stopped" instead of hanging. One-time secrets hand off across nodes only through the encrypted store.
  - Node roles: `QQQ_NODE_ROLES` = web, worker, scheduler, esb, or all (the default), with per-feature flags `QQQ_HTTP_ENABLED`, `QQQ_SCHEDULE_MANAGER_ENABLED`, `QQQ_ESB_TRIGGERS_ENABLED` and `QQQ_JOBS_WORKER_THREADS`. Health reports standby, not down.
  - Graceful drain: `/ready` answers 503 while draining. On SIGTERM, in-flight async steps and requests finish first (`QQQ_DRAIN_DELAY_SECONDS`, `QQQ_ASYNC_DRAIN_SECONDS`, `QQQ_HTTP_DRAIN_SECONDS`), using Jetty `GracefulHandler`.
  - `ClusterBus` control events (session-ended, metadata-overlay-changed, setting-changed, memo-invalidate) over a pluggable transport. qqq-esb adds `EsbClusterBus` (topic `qqq.cluster.control`). `ClusterCaches` registers every static cache, and `ClusterCacheAudit` fails a test when one is not registered. Logout clears token caches and session-store entries on every node.
  - Job grants: with `QQQ_JOB_GRANT_KEY`, a durable job launched from a user sign-in runs on a worker as that user, from the same sign-in and with current permissions intersected with the launch scope, audited on channel `job`. A signed-out or revoked sign-in fails the job and never escalates.
  - Test mode `qqq.state.roundTrip` / `QQQ_STATE_ROUND_TRIP` serializes in-memory state, to catch values a shared store could not hold.
- C3P0 connection pool hardening (`C3P0PooledConnectionProvider`): pool gauges (`connectionsTotal`, `connectionsBusy`, `connectionsIdle`, `threadsAwaitingCheckout`, `maxPoolSize`, `checkoutTimeouts`, `suspectedLeaks`) on the RDBMS backend health check (DEGRADED while threads wait for a checkout or a connection looks leaked) and as `qqq_health_check_metric{...,metric="pool_*"}` on the Prometheus `/metrics` route. New `ConnectionPoolSettings.leakDetectionThresholdSeconds` (log a connection held longer than this, with its checkout stack trace, without reclaiming it) and `unreturnedConnectionTimeoutSeconds` (C3P0 hard reclaim, off by default). `ConnectionManager.closeConnectionProviders()` closes every pool at the end of an application's shutdown, and `ConnectionProviderInterface` gains default `getPoolMetrics()` and `close()`.
- Statement execution listeners (`com.kingsrook.qqq.backend.core.instrumentation`): an opt-in SPI that every RDBMS action (query, count, aggregate, insert, update, delete, conditional update) reports to, with backend, table, operation, parameterized SQL (never parameter values), elapsed nanoseconds, row count and success. Core opens units of work for HTTP requests (named by route template), scheduled jobs and processes, so listeners can attribute database time and find N+1 patterns (`onUnitOfWorkEnd`). With no listener registered the hooks cost one volatile read; listener errors are caught and rate-limited. Used by qbit-db-performance.
- Insert, update and delete inputs now offer `omitRecordChangeEvents` (default false) for trusted system writes of derived values. Optional event listeners are suppressed while required integrity listeners and normal security and validation still run.
- Classpath help bundles with CORE/QBIT/HOST precedence, audited three-way synchronization, user-edit provenance, upstream review actions and background startup sync. Live metadata references render at the server boundary, and `HelpBundleAssertions` gates coverage without JUnit. Core ships `help/qqq-core.yaml`. See `docs/HELP-CONTENT.md` section 5.
- Data-driven in-app help now supports summaries, permission/client-channel targeting, process/report/possible-value-source slots, author coverage, ranked search, and typed `/qqq/v1` help payloads. The AI `search_help` tool shares candidate collection and retains its exposure restrictions.
- Help edits on other nodes are detected using count/max-modifyDate, at most once per 30 seconds per instance (`QInstanceHelpContentManager.setReloadIntervalMillis`). Explicit reloads preserve code-declared help, including declarations overridden by a data row. Help tables enable field audit when the audit, auditDetail, auditTable, and auditUser tables are already registered.
- Optional rich core messaging input (templates, variables, idempotency, category, linked record, audit sender and locale), delivery statuses, provider capability discovery and required-feature guards. Qbits can send through `SendMessageAction` by provider name without importing another qbit. Existing EMAIL and SES sending is unchanged and now returns `SENT`. See `docs/MESSAGING.md`.
- Per-user Preferences: validated supplemental sections, a provider SPI with fixed row lists, an audited key-value store, and typed `/qqq/v1/preferences` list, get and partial-update operations. See `docs/USER-PREFERENCES.md`.
- Optional AI table/field `DataClassification` (`PUBLIC`, `CONFIDENTIAL`, `PII`, `PHI`) and null-safe `AiDataClassifications` lookup/aggregation helpers. Existing exposure defaults and frontend metadata are unchanged.
- Core aggregate analysis extensions: variance/deviation, percentiles, correlation, null/blank counts, string lengths, date/numeric buckets, dialect capabilities, opt-in paged fallback with row limits, and main-table sampling. SQL pushdown supports H2/MySQL and PostgreSQL according to advertised capabilities; existing aggregate callers retain their defaults.

### Migration
- **Generic contracts moved out of consumer-named packages (#1156).** Update imports; nothing else changes.
  - `com.kingsrook.qqq.backend.core.actions.collaboration` to `actions.records.references`: `RecordAccessCheckerInterface`, `RecordReferenceSecurityHelper`, `RecordReferenceCleanupInterface`, `RecordReferenceChangeListener`, `UserSessionProviderInterface`.
  - `actions.collaboration` to `actions.records.features`: `RecordFeatureOverrideProviderInterface`, `RecordFeaturePermissions`, `RecordFeaturePermissionsRegistrar`, `RecordFeatureSummaryHelper`, `RecordFeatureSummaryProviderInterface`, `RecordFeaturesResolver`.
  - `actions.ai.DataClassification` to `model.metadata.security.DataClassification`.
  - Followers (`RecordFollowers`, `RecordFollowersProviderInterface`) and the runtime metadata overlay (`RuntimeMetaDataOverlay`, `RuntimeMetaDataProviderInterface`) stay in `actions.collaboration`.
- **The legacy unversioned middleware API is off by default (#1152).** `QApplicationJavalinServer.serveLegacyUnversionedMiddlewareAPI` now defaults to `false`, so `/metaData`, `/data/...`, `/processes/...`, `/widget/...`, `/possibleValues/...`, `/download/...`, `/reports/...`, `/serverInfo` and `/manageSession` answer 404 unless the application opts in. The Next dashboard and other `/qqq/v1` clients need no change. An application that serves the Material Dashboard, or has other clients of those routes, calls `withServeLegacyUnversionedMiddlewareAPI(true)`; the server logs a warning when it serves the Material Dashboard without them.
- **A person's update no longer changes a field that is not editable. Creating a record is unchanged.**
  - *Refused:* an update made for a person (a save on a table route, the command line, a bulk edit, a record with a key sent with its parent) that carries, for a field the table's meta data says is not editable, a value that differs from the stored one: 400 with `<Label> cannot be changed.`, and nothing of that record is stored. A client shows such a field read-only where a record is edited and leaves it out of what it sends, or sends the stored value back. A field a person is meant to change on a stored record must be editable in the table's meta data. Code of yours that updates with `QInputSource.USER` a record it has filled in itself either updates as the system, after its own checks, or names the fields it decided: `updateInput.withServerDecidedFields(Set.of("status"))`. A table customizer that refused or took out such a field of a person's update is no longer reached when the value differs: core refuses first, with its own message. A customizer that let a person change such a field no longer can: make the field editable and keep the customizer as the guard, or do it in a process that writes as the system.
  - *Not refused:* an insert. A create, a copy that carries the values of the record it was made from, a child created with the key of its parent, a record without a key sent with its parent, a bulk load and the related record picker store a value for a field that is not editable as they did before; nothing changes for them, and a field does not have to be editable to be given a value when its record is created. A value equal to the stored one is not refused either: a client that sends a whole record back keeps working, for a record the person can read and fields they are shown.
- **The tables of a streamed process are the process's own: a request does not name them.** `sourceTable` and `destinationTable` of a process built on `StreamedETLWithFrontendProcess` are declared by the process (`defineProcessMetaData(sourceTableName, destinationTableName, ...)`, the defaults map, or the builder's `withSourceTable` / `withDestinationTable`) or set by one of its backend steps (`runBackendStepInput.addValue(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, ...)`, as core's `PrepareBulkEditStep` and `RunRecordScriptExtractStep` do). A request made for a person (input source `USER`, which the process routes set) that carries either of them as a value is refused, `Process input [destinationTable] is configured by the server and cannot be supplied by a user.`, when the process is started and at each of its steps (400 on the legacy process routes; the UI API process routes answer with their error response, `type` `ERROR`). If a screen of yours sends one of them: declare the table in the process's meta data; or, where the table is chosen when the process runs, send the choice under a name of your own and have a backend step of the process check it (that it is a table the process is meant for, and that the person may do to it what the process does) and set the value. Code that runs a process as the system (the default input source of a `RunProcessInput`) passes them as before, a scheduled process that runs inline among it. Code or a test that runs one `RunProcessInput` with `QInputSource.USER` for step after step of a run (set `startAfterStep`, call `execute` again) needs no change: the tables the action left in that input are the run's own; a value for one that the code changes between the calls is a supplied value, and is refused. The same holds for the tables of the filesystem importer process (`FilesystemImporterProcessMetaDataBuilder`: `sourceTable`, `importFileTable`, `importRecordTable`, `archiveTableName`), which its builder declares.
- **A background job runs on the tables of its process, whatever it is launched with.** The values a job is launched with (`POST /qqq/v1/processes/{processName}/jobs`, `DurableJobs.launch`) do not set an input the process says the server configures (one a step declares not editable; `sourceTable` and `destinationTable` of any process that does not declare them as editable inputs; and an input the process declares a code reference for, such as `extract`, `transform` and `load`): what a launch gives for one is left out, and what the process declares for it is used. Nothing is refused, so a client that launches with the values a run already holds ("Run in background") needs no change. That holds for every launch (a scheduled run that becomes a job, a job that is run again, a retry of failed rows) and for a stored job when it is run. If code of yours launches a job with such an input among its values, declare the value in the process's meta data, or pass your choice under a name of your own for a backend step of the process to check and set. A job that begins after a step (`startAfterStep`) is given what the process declares for such an input, not what an earlier step of the run set for it: a process whose backend step sets one of them, and that is sent to the background from a later screen, declares it instead.
- **A launch of a background job says whose its values are.** `LaunchRequest` has `inputSource`, `QInputSource.USER` unless the code that makes the launch says otherwise, which is what the launch route sets. If your application has a field access resolver, a person's launch is held, when it is made, to what that person's run of the process is held to where it begins: a filter (the launch's own, or one among its values) on a field they may not use, or a bulk edit of a field they may not set, is refused with `QPermissionDeniedException` (403 on the launch route) and no job is stored. Code of yours that launches a job with values the server already holds, not what a person sent, says so: `new LaunchRequest(name).withInputSource(QInputSource.SYSTEM)`.
- **A table without an insert, update or delete capability no longer takes that write from a person.** Check any table you declared `withoutCapabilities(...)`: if a person is meant to write it through a table route, the command line, the related record picker or a bulk process, give the table the capability (`withCapability(Capability.TABLE_UPDATE)`) and keep your permission rules and customizers as the guard; if only your own code is meant to write it, make that write as the system (the default input source of an input), after your code's own checks. Code and tests that call the write actions with `QInputSource.USER` for such a table now get a `QPermissionDeniedException` where they got the action's result (for example a delete count of 0 after a customizer's refusal, or the customizer's own message). No schema or configuration change.
- **Records a person sends with a parent are held to their own table.** A screen or a client that sends a parent's update with its `associations` (child records) is refused with 403 when a child's table does not take that write from a person: insert for a child without a key, update for a child with a key (changed or not), delete for a stored child that the association is sent without. For a child table that a person is not meant to write, do not send its association with the parent (an association that is not sent is left alone); for one a person is meant to write with its parent, give the table the capability. Writes your code makes as the system are not held.
- **A write capability that a table personalizer takes away from a person is held.** If your `TableMetaDataPersonalizerInterface` returns a table without `TABLE_INSERT`, `TABLE_UPDATE` or `TABLE_DELETE` for a person, that person's write of that kind is refused, as it is for a table declared without the capability. Check a personalizer that removes capabilities against what its people are meant to write.
- **An input source of your own that stands for a person says so.** `InputSource` has `isAPerson()` (default `false`; `QInputSource.USER` returns `true`). If your application defines an `InputSource` for requests a person makes, override it to return `true` to have those writes held to the table's capabilities; a source that does not is treated as the system, as before.
- **Standard dates: add the columns before deploying (required).** `docs/migration/standard-dates/postgresql.sql` and `mysql.sql` hold the statements, one block per table. For an application that derives snake_case names, on PostgreSQL each block has this shape (both columns of a table in one `ALTER`):
  ```sql
  ALTER TABLE audit ADD COLUMN IF NOT EXISTS create_date TIMESTAMP, ADD COLUMN IF NOT EXISTS modify_date TIMESTAMP;
  ALTER TABLE audit ALTER COLUMN create_date SET DEFAULT (now() AT TIME ZONE 'UTC'), ALTER COLUMN modify_date SET DEFAULT (now() AT TIME ZONE 'UTC');
  UPDATE audit SET create_date = COALESCE(create_date, "timestamp", (now() AT TIME ZONE 'UTC')), modify_date = COALESCE(modify_date, "timestamp", (now() AT TIME ZONE 'UTC')) WHERE create_date IS NULL OR modify_date IS NULL;
  ```
  Both columns: `audit`, `audit_detail`, `jobs_log`, `jobs_worker`, `health_check`, `health_check_result`, `health_component`, `esb_processed_message`, and, where the application defines them, `output_delivery`, `delivery_log`, `query_stat`, `query_stat_join_table`, `query_stat_criteria_field`, `query_stat_order_by_field`, `api_log`, `outbound_api_log`. `modify_date` only: `jobs_event`, `jobs_row_error`, `jobs_upload`, `esb_outbox`, `redirect_state`.
  - The columns are added nullable with no default, then given a default of the current time for rows the previous version writes from then on, then rows without a value are filled from the table's own time where it has one. The script can be run again and resumed in id ranges: an `UPDATE` touches only rows whose new column is still `NULL`, never a row either version wrote. No table is rewritten. It sets a `lock_timeout`; an `ALTER` refused for it changed nothing and is run again.
  - **Type.** Each block names the column whose type the new columns take (`audit."timestamp"`, `jobs_event.create_date`, ...). `TIMESTAMP` holding UTC is written; where that column is `TIMESTAMPTZ`, write `TIMESTAMPTZ DEFAULT now()`. The jobs kernel's strict admission accepts only a zone-less `TIMESTAMP` for `jobs_event`; core's own PostgreSQL test schema for the jobs tables uses `TIMESTAMPTZ`.
  - **Write-once audit tables.** An application that refuses `UPDATE` on `audit` and `audit_detail` (a tamper-evident audit store) cannot run their two backfills, and in one transaction the refusal rolls the `ALTER` back too. It adds the two columns with the default in the `ADD COLUMN` (a non-volatile default: no row is written, existing rows show the time of the migration) and omits those two `UPDATE`s. The scripts put the audit tables in their own step, to be committed separately.
  - **MySQL.** `mysql.sql` adds the columns as `TIMESTAMP(6)`: a plain `TIMESTAMP` keeps whole seconds and MySQL rounds, so the modify date an insert returns would not be the stored one and two writes within a second would share a record version. It runs its backfills under `READ COMMITTED` (under MySQL's default isolation an open backfill `UPDATE` blocks every `INSERT` into the table, an audit on every record change, until it ends) and one id range per run: after each `UPDATE` it prints how many rows of the table still have no dates and the id the next range starts at.
  - An application that does not derive names uses the field names (`createDate`, `modifyDate`) as column names, and its own table names where it renamed a table. The ESB statements are also Liquibase changesets `qqq:esb-outbox-2` and `qqq:esb-processed-message-2` in `docs/esb/index.adoc`.
- **Standard dates: field sections.** An application that gave one of these tables its own field sections lists the new fields in one of them (instance validation refuses a table with sections that leave a field out). Core's own sections already do.
- Record history reads the audit tables by two indexes, which an application creates with its audit tables (QQQ does not create them): `audit (audit_table_id, record_id, timestamp, id)`, which gives a page of a record's audits already in order, and `audit_detail (audit_id)`. With only `audit (audit_table_id, record_id)` the read is correct and sorts that record's audits for each page. Column names are the ones your `backendDetailEnricher` gives the `auditTableId`, `recordId`, `timestamp`, `id` and `auditId` fields.
- ESB outbox and dedupe tables are needed only when enabled. Add them with `EsbOutboxTable.defineTable(name, backend)` and `EsbProcessedMessageTable.defineTable(name, backend)`, and create `esb_outbox` / `esb_processed_message` in your migrations. The PostgreSQL Liquibase DDL is in `docs/esb/index.adoc`. Put the outbox on the same backend as the publishing tables.
- Shared state needs a table (only when `StateProviderMetaData` names one): `qqq_state(state_key varchar(100) primary key, state_type varchar(40), payload text, node_id varchar(250), create_date timestamp, modify_date timestamp, expires_at timestamp)`, plus an index on `expires_at`. `TableStateProvider.defineTable(name, backend)` defines the meta data.
- `ProcessState` no longer holds `Optional` fields (the getters are unchanged). `ProcessState.stateAccess` and `AsyncJobStatus.stateAccess` are now serialized. `FieldAdornment`, `FieldSecurityLock`, `FieldBehavior`, `OneTimeSecret`, `ProcessMetaDataAdjustment`, `BulkLoadProfileField` and `AiFieldMetaData` are now `Serializable`. Supplemental field meta data that is not serializable is left out when a `QFieldMetaData` is Java-serialized.
- Help provenance adds nullable `source` (varchar 20), `bundleId` (varchar 100), `bundleVersion` (varchar 50), `lastSeededHash` (varchar 64), `upstreamStatus` (varchar 30), `upstreamSummary` (varchar 500), `upstreamContent` (text), and `modifiedBy` (varchar 100). Existing installations may use `withProvenanceFields(false)` until migrated. This is separate from targeting opt-out. No `/qqq/v1` payload schema changed.
- Existing physical `helpContent` tables need nullable `summary` (varchar 500), `permissionName` (varchar 250), and `clientChannel` (varchar 100) columns. Until migrated, use `new HelpContentMetaDataProvider().withTargetingFields(false)`; this omits all three fields and the targeting section. Summary values over 500 characters are rejected. Channel targeting uses the session channel name (for example `web`, without `/detail`).
- Markdown help escapes raw HTML and sanitizes unsafe links. Explicit HTML help remains unchanged for clients to sanitize. The content editor now uses Markdown mode.
- **Durable jobs: `jobs_job.notifyOnSuccess` column (required).** Hosts with durable jobs enabled must add a nullable boolean column before deploying this version, because the job table meta data now includes the field: `ALTER TABLE jobs_job ADD COLUMN notify_on_success BOOLEAN NULL` (use your backend's column naming; with `snakeCaseColumnNames()` it is `notify_on_success`). No backfill is needed: rows with no value use the defaults (background jobs notify on success, inline and tracked jobs do not).

### Changed
- **Behaviour change: quieter database health checks.** The generated `core.database.<backend>` checks now need 3 consecutive non-UP results to leave UP and 2 UP results to recover (was 1 and 1), so one slow ping no longer opens an alert that resolves 30 seconds later. Tune with `HealthMonitoringMetaData.withDatabaseFailureThreshold` / `withDatabaseRecoveryThreshold`, or per check on the `health_check` row as before.
- **Behaviour change: DEGRADED health is alert-only.** `QAlertTypeMetaData` has a new `notify` flag (`withNotify`, default true); `health.check.degraded` sets it to false, so a degraded check still shows on the alert and health screens but does not reach the notification bell. `health.check.down` and `health.check.flapping` still notify. Alerts implementations should seed their per-type notify switch from this flag.
- **Behaviour change: quieter job completion notices.** A job that completes cleanly notifies its owner only when it asked to: `notifyOnSuccess` (new on `LaunchRequest`, default true, and on `TrackedJobRequest`, default false) or `notifyEmail`. Tracked jobs (`JobTracking`) and inline processes watched in the Jobs tray no longer send a "<label> finished" notification by default. Jobs that complete with errors or fail notify as before. Retries keep the original job's setting.
- **Behaviour change: a person's insert, update or delete is held to the table's capabilities, in the write actions.** `InsertAction`, `UpdateAction`, `DeleteAction`, `ReplaceAction` and `ConditionalUpdateAction` refuse a write whose input source is `QInputSource.USER` when the table does not have `TABLE_INSERT`, `TABLE_UPDATE` or `TABLE_DELETE` for it (`TableWriteCapabilities`; a capability the backend turns off counts, unless the table turns it on; and the table is the one that person is shown, so a capability a table personalizer takes away from them counts too). Whether a write is a person's is asked of its source (`InputSource.isAPerson()`), so a source an application defines for a person can be held the same way. The refusal is a `QPermissionDeniedException` that says which write the table does not take ("Records of Orders cannot be changed."), thrown after the table permission check and before a record is read, a customizer is called or anything is written.
  - *Where a person's write is made, it goes through these actions with that source:* the UI API table routes (`POST /qqq/v1/table/{tableName}`, `PATCH` and `DELETE /qqq/v1/table/{tableName}/{primaryKey}`) and the legacy `/data/{table}` routes answer 403 with the message; the command line prints it; the related record picker and the bulk insert, bulk edit and bulk delete processes are refused as a whole, at their first step that validates or writes. The application API is unchanged: it already answers 404 for a table without the capability, before it reaches an action. The public `performValidations` methods of the three actions, which a caller uses to show a person what a write will do, refuse the same way.
  - *Not checked: a write by the system* (`QInputSource.SYSTEM`, which an input has unless a caller says otherwise). A table without a capability is still written by the code that owns it. That includes processes built on the generic steps, which write as the system: `LoadViaInsertStep`, `LoadViaUpdateStep`, `LoadViaInsertOrUpdateStep`, `LoadViaDeleteStep`, `MergeDuplicatesLoadStep`; and `EditSharedRecordProcess`, `InsertSharedRecordProcess`, `StoreSavedBulkLoadProfileProcess`, `StoreScriptRevisionProcessStep` and the script API. (The bulk steps write as a person: they override `getInputSource`.)
  - *Records a person sends with a parent are held to their own table.* An associated record sent in a parent's insert or update needs its own table's capability: insert for a record without a key, update for a record with a key, and delete for a stored record that the association is sent without (an update replaces the association it is sent, so that record would be deleted; the stored records are looked for only when the table takes no delete). The same holds for the records under those records, however deep. All of it is looked at before the parent is written: a refusal is a `QPermissionDeniedException` (403 on the table routes) that names the table, and the parent and every record under it are what they were. An association that is not sent is left alone.
  - *What a delete takes with it is part of that delete.* The records under a record that is deleted go with it by the decision of the table whose record is deleted; their own tables are not asked.
  - *A preview is validated as the write is.* The public `performValidations` methods of `InsertAction` and `UpdateAction` validate against the table as `execute` uses it (the one the caller is shown, with what a personalizer changes for them) and hold the records sent with a parent the same way.
  - A replace needs insert and update, and delete when it performs deletes; the records sent with its records are held to their own tables.
- **Behaviour change: a person's update does not change a field that is not editable; a save that tries to is refused. Creating a record is as it was.** `UpdateAction` holds an update whose input source is a person's (`QInputSource.USER`) to a field's `isEditable = false` (`NonEditableFields`), so it holds wherever such an update is made: the UI API table routes, the legacy `/data` routes, the command line, bulk edit and an edit from a bulk load file.
  - *Refused:* a record of an update that carries, for a field that is not editable, a value that differs from the stored one. It gets a `FieldBadInputStatusMessage` (a `BadInputStatusMessage`) that names the field by its label and does not repeat the value (`Status cannot be changed.`); nothing of it is written, not even its other fields, and no customizer is handed it. The table routes answer 400, the UI API with the field named in `fieldErrors`. The stored record is read for this as the update itself reads it (as the person, by key), and only when a record carries a value for such a field. A value that cannot be compared is refused whatever it is: when the person may not read the table, and when the field is one they are not shown (hidden, or kept from them by a field security lock), so the answer says nothing of a value they are not shown. A changed create date is refused like any other such field. A record there is no stored record for is answered as an update answers a record it does not find (`NotFoundStatusMessage`), the same with such a value as without. Each record is held by itself: the refused ones are put back at their place among the records returned, with their errors, and the others are written. A record with a key sent with its parent is an update of its own table: when it is refused its parent is not written (`A record of orderLine that was sent with it was refused.`). A person's `ConditionalUpdateAction` that names such a field throws `QBadRequestException`. Bulk edit told to change such a field changes no record. A preview (`UpdateAction.performValidations`) says the same as the update for records that are still as the person sent them; a caller that runs the table's customizer on the records first holds them to the rule before it does (`NonEditableFields.refuseOnUpdate`).
  - *Not refused:* an insert, whatever it carries. `InsertAction` does not look at whether a field is editable: a create on a table route, a copy, a child created with the key of its parent, a record without a key sent with its parent, a bulk load and the related record picker store a value for a field that is not editable as they did before, the server still sets the fields it sets itself (the create date, the modify date) and a table's customizers decide what they decide. On an update: a value equal to the stored one (a client may send a whole record back), which is taken out of the record while the rest is stored, compared as the type of the field, a decimal by its value, a date-time to microseconds or to what the backend stores if that is less, text whatever its line endings (a form sends a line break as CR LF), no value and blank text as the same; the primary key; the modify date, which the server sets; an update by the system (the default input source); and the fields the updating code says it decided itself, `UpdateInput.serverDecidedFields`, which core sets for a saved view's `viewJson`, `tableName` and `userId` (`StoreSavedViewProcess`), the name of an uploaded file (the table routes), the field that joins a record to the parent it was sent with, and an edit from a bulk load file once its transform step has held the file to the rule (`BulkEditLoadStep`, through the `LoadViaUpdateStep.getServerDecidedFields` hook). The application API leaves a field that is not editable out of a record of an update before an action is reached, as it always has for one record and now for several (`PATCH /{table}/bulk`, which reads each record's key and no other such field).
  - Whether a write is a person's is asked of its source (`InputSource.isAPerson()`), as for the table's capabilities.
  - *The tables of a streamed process are not a request's to name.* The `sourceTable` and `destinationTable` inputs of `StreamedETLWithFrontendProcess` are marked as configured by the server (not editable), so `RunProcessAction` refuses a person's request that carries one, at the start and at each step (400 on the legacy process routes, the error response of the UI API process routes); the process's own declaration and its backend steps set them as before. The filesystem importer's table inputs are marked the same way. An input that the action has run before holds the values of its run: a caller that runs one input for step after step is not refused for them, and is refused for one it has changed. See Migration.
  - *A background job takes the inputs the server configures from its process.* `DurableJobs.launch` leaves out what a launch gives for such an input and uses what the process declares (`ServerConfiguredProcessInputs.asDeclared`): the inputs a step declares not editable, the tables of a streamed process (declared or not, unless declared editable), and the inputs the process declares a code reference for. The job is stored with those values, and the plans that run a stored job (`ChunkedProcessPlan`, `StepsJobPlan`, and an inline run that is run again) apply the same to the values they read. The state a job of steps checkpoints is the run's own and is resumed as it is. A launch that sends back the values a run holds, the tables and the code references of the process among them, does the work of the process: before, a launch that carried the code references a run holds failed when the job ran.
  - *What holds a job a person launched.* The launch is refused for a process the person may not run or that cannot run as a job, and a person's launch (`LaunchRequest.inputSource`, `USER` unless said otherwise) is held to their field access where a field access resolver is installed, as a run of the process is where it begins. The job then runs the process's own steps, as its owner: the bulk insert, edit and delete steps write as a person in a job as they do in a run over the process routes, so a table's write capabilities and its fields that are not editable hold there; the generic load steps (`LoadViaInsertStep`, `LoadViaUpdateStep`, `LoadViaInsertOrUpdateStep`, `LoadViaDeleteStep`) write as the system in both, to the table the process declares, so a job does to that table what the person's run of the same process does.
- **Behaviour change:** a new record's create date and modify date are the same instant, in whole microseconds. `ValueBehaviorApplier` reads the clock once for an insert (or an update), truncated to the microsecond, and the `CREATE_DATE` and `MODIFY_DATE` behaviors use that reading (`ValueBehaviorApplier.getApplicationInstant()`). Each used to read the clock itself, so the two values of one insert differed by microseconds, and the clock's nanoseconds went into the record an insert returns while the database kept microseconds (the finest a PostgreSQL or MySQL date-time column keeps, and H2's default): the modify date an insert returned was not the row's record version, and an update that carried it back was refused. A row that is inserted and never updated now keeps `modifyDate` equal to `createDate`, and the version an insert returns is accepted by an immediate update. Outside UTC, a column *with* a time zone still stores these dates shifted (see the record-version entry under Fixed), so there the returned value still differs from the stored one.
- **Behaviour change:** `C3P0PooledConnectionProvider` now bounds checkout waits at 30 seconds (`DEFAULT_CHECKOUT_TIMEOUT_SECONDS`) when `checkoutTimeoutSeconds` is not set; C3P0's own default waited forever. A timed-out checkout throws an `SQLException` that names the backend and the pool state (max, busy, idle, waiting). Set `checkoutTimeoutSeconds` to keep a different bound.
- Removed the per-RC Next waiver owner-approval gate by owner decision on 2026-10-13; releases no longer require a comment on #798. The seven Next-owned successor features report missing/pending acceptance evidence without blocking releases. Failed tests and invalid supplied receipts still block strict coverage; non-Next requirements are unchanged.

### Fixed
- **Record security on joined tables (#887):** a query that explicitly joins, or filters through, a table whose own record security lock walks a join chain the main table's lock also uses no longer writes that lock's criteria into an ON clause that references an alias defined later in the FROM clause. Scoped (non-all-access) sessions got `missing FROM-clause entry` on PostgreSQL (`Column ... not found` on H2). `JoinsContext` now re-uses a query join for that chain only when it hangs off the alias being walked, puts the criteria on the join that defines the alias, and gives a colliding security join a prefixed unique alias (`sj2_<alias>`). Also released as 4.0.1.
- **Model/table API: a malformed primary key in the path (`GET /api/v1/order/none`) returns 404.** A key that cannot be a value of a numeric (integer or long) primary key field names no record. `get`, `update` and `delete` threw a backend query error and answered 500; they now throw `QNotFoundException` before reaching the backend.
- **MongoDB results are typed, and no longer depend on the host's time zone** (#520, #530). Query and Aggregate no longer hand back BSON wrapper classes: `Decimal128` is a `BigDecimal` and `Binary` is a `byte[]` (also inside nested documents and lists). A `DATE` or `TIME` value, which MongoDB holds as a UTC instant, is read back as a `LocalDate`/`LocalTime` interpreted in UTC, so the same stored value reads the same on every host. An aggregate's average of an `INTEGER` or `LONG` field is a decimal unless the `Aggregate` names a type, which is now honored as given; a `COUNT` of a temporal or boolean field is a number.
- **MongoDB Aggregate honors `AggregateInput.limit`, orders by what it groups by, and cleans up its timeout** (#521, #522). The limit is applied to the grouped results (zero returns none; a negative limit is refused). A plain order-by on a group-by field sorts on the group key, an order-by on an aggregate that was not selected is still computed for the sort, and an order-by on a field that is not a selected group-by is refused rather than silently ignored. The timeout task is cancelled when the aggregate returns nothing or fails, not only after a first result.
- **CLI criteria keep values that contain spaces** (#548). `--criteria "name EQUALS Export Ω"` compares against the whole `Export Ω`, not `Export`. Operators that take no value (`IS_BLANK`, `IS_NOT_BLANK`, `TRUE`, `FALSE`) can be given as `field OPERATOR`; a malformed criterion (missing operator or value, unknown operator, a value given to an operator that takes none) is refused with a message, where it used to fail with an array-index error or use a partial value.
- **An update that carries an expected record version is no longer refused for a row nobody changed, outside UTC.** A table's modify date is its record version, and the RDBMS update compared it by binding the expected version the way every `DATE_TIME` is bound: as a zone-less UTC wall clock. PostgreSQL and H2 convert a zone-less parameter to a column *with* a time zone (`TIMESTAMP WITH TIME ZONE`) through the session's time zone, which their drivers take from the JVM's, so on a host whose JVM (or session) zone is not UTC the version just read never matched the row it was read from: every `PATCH /table/{tableName}/{primaryKey}` with `expectedVersion` on such a table got 409, with an empty body. The version is now compared as the instant it is (`RDBMSActionStrategyInterface.getInstantEqualsExpression`; on PostgreSQL and H2 the column's epoch, which is the instant of a column with a time zone and the UTC wall clock of one without - the two ways QQQ reads them), in any JVM zone and any session zone, for both kinds of column. A UTC host compares exactly what it compared before. On a non-UTC host, rows already written to a column with a time zone keep the value they have (see the note below) and are now editable; nothing is rewritten. Other databases compare as before.
  - A refusal made by the update statement itself (the row changed after the check that precedes it) now carries the row's current version, who changed it and when, as that earlier check's refusal does: the 409 body is no longer empty.
  - Not changed: on a host whose JVM or session zone is not UTC, QQQ still *writes* a `DATE_TIME` into a column with a time zone as the UTC wall clock read in the session's zone, so the stored instant is off by the zone's offset (values written that way are consistent with one another, and read back with that offset). QQQ's convention is a zone-less column holding UTC, which is not affected. Correcting the write would change what such a host stores from then on and leave its existing rows offset against new ones, so it needs its own migration and is left for a separate change. Until then such a host should use zone-less columns or run in UTC.
- **A record a person sends reaches table customizers with the types of the table's fields, as the same write made in Java does** (`UserSuppliedValueTypes`). A record built from a request carried what the request carried: the primary key of an update comes from the path, so it was text; every value of a form body was text; a JSON number was an `Integer`, a `Long` or a `Double` whatever the field. QQQ handed the record to pre-insert and pre-update customizers like that. A customizer that paired a record with its stored row by the record's key, in the map QQQ offers for that (`oldRecordListToMap(...).get(record.getValue("id"))`), found the row for a write made in Java and missed it for the same write made over HTTP on every table with an `INTEGER` or `LONG` key, and then judged a partial update as if it were a whole new record.
  - `InsertAction` and `UpdateAction` now give a record's values the types of their fields first, before the old-record fetch, the version check, the validations and the customizers, for every write whose input source is `QInputSource.USER`. The primary key is typed first; then every value that is text, a number or a boolean; then the same for the associated records the record carries, and for the keys and versions of `expectedVersions`.
  - **Which writes are covered: those made with input source `USER`.** That is the UI API's table insert and update and the legacy data routes (`TableInsertExecutor`, `TableUpdateExecutor`, `QJavalinImplementation`), the child records sent with them, the application API (`ApiImplementation`), the command line (`QPicoCliImplementation`), and bulk edit and bulk load (their transform and load steps). **Not covered: a write that takes a person's values and writes them as `SYSTEM`.** Core has several: the generic `LoadViaInsertStep`, `LoadViaUpdateStep` and `LoadViaInsertOrUpdateStep` (whatever process uses them), `MergeDuplicatesLoadStep`, `EditSharedRecordProcess`, `InsertSharedRecordProcess`, `StoreSavedBulkLoadProfileProcess`, `StoreScriptRevisionProcessStep`, the file archive of `ProcessSpecUtilsV1`, and the script API. Their customizers are handed what they were handed before.
  - **A write made by code is not touched** (`QInputSource.SYSTEM`, the default): a customizer is handed what its caller built, as before.
  - **The rules, by type.** Blank text is no value (null) for every type that is not text: on an update it clears the field; on an insert the field is stored empty, or gets its default if it has one, exactly as for null (the UI API already turned a blank top-level field into null; a child record in the legacy `associations` format and the application API did not, and there `""` for a field with a default was stored as NULL: it now gets the default). A whole number, a decimal, a date, a time and a date-time are read as `ValueUtils` reads them. A JSON number with a fraction becomes the decimal that was written (`24.1`, not the binary fraction nearest to it). A date-time is kept to microseconds, which is what a database keeps, so the record a write returns holds what a read returns after it. **A boolean** is true for `true`, `yes`, `y` and `1` and false for `false`, `no`, `n` and `0`, as text of any case or as the numbers 1 and 0: the forms QQQ's own clients and loaders write one in (a form and JSON send `true` and `false`; a record screen shows Yes and No; the bulk load reads `y` and `n` as a boolean column). Anything else is not a boolean and is refused. `ValueUtils.getValueAsBoolean` reads every other text, and every number, as false and never refuses; with it a JSON `1` (a type error at a database before) would have been stored as false.
  - **A value that cannot be given the type of its field refuses its record**, as bad input: the record gets a `BadInputStatusMessage` that names the field and does not repeat the value (`Quantity must be a whole number.`). **A refused record is never written:** the actions hold it out of everything that follows (no customizer is handed it, no backend is asked to store it) and put it back, with its error, at its place among the records they return. So the refusal does not depend on a customizer keeping the errors of the records it is handed (one that returns new records drops them), nor on the backend checking types (the memory backend does not). The value is left in the record as it came. A customizer that validates the records of a write as a whole (a total across them, or that none is missing) is handed only the records that were not refused: it no longer sees one refused for the type of a value, and should not conclude from the list it is handed that those are all the records of the request. The UI API answers 400 `BAD_REQUEST`. Before, the value was passed on as it came (the memory backend stored the text), and a primary key that was no key of the table (`PATCH /table/order/abc`) was answered with 500 and the key repeated in the message.
  - **Of several records in one insert or update, the good ones are written and the refused ones are returned with their errors.** A database backend used to fail the whole call on the first value it could not bind. A replace (which must write all or nothing) still fails as a whole.
  - **A version check that was asked for is never dropped.** An `expectedVersion` that is no version of the table refuses the record it was sent for. An expected version for a key that is no key of the table, or one that is not valid for a record the update does not hold, refuses the whole update (400) before anything is written, unless the record that carried that key was itself refused for it. An expected version is compared as it was sent: it is not cut to microseconds.
  - Left as they are: a value of a field the table does not have, a `BLOB`, a value already of its field's type, and a value that is none of text, number or boolean (a list, a map, bytes). Nothing changes for a table whose key is text: `007` stays `007`.
  - **What an application's customizer sees that it did not see before, for a covered write:** `record.getValue("quantity")` is an `Integer` where it was the `String` `"7"` (a form) or already an `Integer` (JSON); a `BOOLEAN` is a `Boolean` where it was `"true"`; a `DATE_TIME` is an `Instant` where it was the text that was sent; a `DECIMAL` is a `BigDecimal`. `getValueString`, `getValueInteger` and the other typed getters return what they returned. Code that cast a value to `String`, or compared it with text (`"true".equals(record.getValue("active"))`), was already wrong for a write made in Java or sent as JSON, and now sees the typed value over a form as well. A customizer is no longer handed a record whose value is not of its field's type. The record a write returns (the body of `POST` and `PATCH /table/...`) carries the typed values too: `"quantity": 7` where a form's `"7"` was echoed.
  - Tests: `UserSuppliedValueTypesTest` (the types; blank text and booleans by type; code's writes left alone; refusals; associated records; expected versions; records held out and put back; the insert, update and preview paths; a customizer that rebuilds its records), `TableWriteTypedValuesSpecV1Test` (over HTTP: a pre-update customizer on a table with an `INTEGER` and one with a `LONG` key is handed the typed key and finds its stored record; a partial update with `expectedVersion`, and 409 from a stale one; every field type from a form and from JSON, on insert and update; a text key unchanged; refusals that store nothing), `PostgreSQLUserSuppliedValueTypesTest` (on PostgreSQL and on the memory backend: behind a customizer that rebuilds its records nothing of a refused record is stored, on insert and update; the numbers 1 and 0, blank text and text that is no boolean for a `BOOLEAN`; a date-time with nanoseconds).
- **Record history no longer runs a query for every row it returns when field access is enforced** (an instance with `enforcePermissionsInCoreActions`, or a field access resolver). To apply the audited table's field policy to audit rows, QQQ looked up each row's audit and audit table one row at a time: twice per audit in `GetAuditsForRecord`, and twice more per row when the UI API wrote the response. A response of 1,000 rows took about 2,700 statements. `AuditFieldAccess` now looks up the audits of a result together (a fixed number of statements, whatever the number of rows), as does `FieldAccessHelper.applyToProcessRecords` for the audit rows among a process's records; the UI API hands a list of records to it as one list. A detail row with no field name is read again from its table together with the others as well. The policy applied to each row, and what is withheld when an audit's table cannot be resolved, are unchanged.
- **RDBMS sub-queries compare an integer key with a text column as text on PostgreSQL, SQLite and H2.** A `QSubQuery` criterion whose field is `INTEGER` or `LONG` and whose selected field is a string (a link table that keeps the keys of any table as text), or the reverse, was rendered as a bare `id IN (SELECT record_id ...)`. PostgreSQL refused it (`operator does not exist: integer = character varying`), and H2 failed as soon as the sub-query returned text that is not a number. On those databases the integer side is now rendered as text through a new strategy hook, `RDBMSActionStrategyInterface.getIntegerAsStringExpression` (PostgreSQL and SQLite `CAST(x AS TEXT)`; H2 and the interface default `CAST(x AS VARCHAR(20))`). The string column stays bare and keeps its index; `NOT IN`, nested sub-queries, sub-queries under OR and record security locks behave as before; fields of one type, and every other pair of types, produce exactly the SQL they did. The integer column's own index does not serve the comparison, so a small sub-query over a large outer table scans the outer table; on PostgreSQL, where the statement did not run at all before, an index on the same expression (`CREATE INDEX ... ((CAST(id AS TEXT)))`) gives index access. **Behaviour to know:** compared as text, a number key matches only the canonical decimal text of the number; stored text such as `01`, `+1`, `-0`, `1_000` or a number with surrounding spaces no longer matches (on H2, `01`, `+1`, `-0` and surrounding spaces matched before). The rule goes by the field types in the meta-data, so a field declared as a string over a column that is really an integer now fails on PostgreSQL in this comparison; declare its real type. **MySQL, Aurora MySQL and MariaDB are unchanged** (any vendor name that contains `mysql` or `mariadb`): the base strategy returns the expression as given for them, so they generate the same SQL as before and keep the database's implicit comparison. That comparison is fast (it uses the integer column's index) but is made in floating point, so it can match wrongly in rare cases: text that is not a number matches key 0, and a key beyond 2^53 matches its neighbours. The hook lets a dialect opt in later. See `docs/misc/RecordFeatures.adoc`.
- Application API requests now authenticate against their own instance when the legacy unversioned middleware API is disabled (#1268). Existing legacy session helper overloads retain their behavior.
- **ESB listeners no longer publish from the JMS listener thread (qqq-esb)**: `EsbClusterBus`, `EsbRealtimeBus` and the ESB control channel now only parse a message on the JMS client thread and run subscribers on their own ordered worker (`EsbListenerDispatcher`), with the instance in `QContext`. Before, a cluster event handler that published (for example a realtime hint after another node changed the runtime metadata overlay) closed its JMS session on the listener thread, which Artemis refuses (AMQ139006): the message went out but each one leaked a broker session and logged a warning. Pausing or restarting an ESB trigger from a control message had the same problem. Cluster event handlers, `TableStateProvider`, the ESB outbox relay and `JobLogWriter` now build their system session with the instance, so it has its all-access keys on threads without a `QContext`. `SampleMultiNodeIT` checks that realtime hints cross nodes (directly, and from a cluster event handler on another node) with neither error logged; the sample's cluster mode now uses `EsbRealtimeBus`.
- The cluster bus, the table state provider and the server's SIGTERM drain hook no longer hold a `QInstance` (or the server) strongly. Dropped instances were kept alive for the life of the JVM, which grew test suites that build many instances.
- **Cluster:** with shared state, a one-time secret is handed out only once. The producing node used to keep a local copy and could hand the secret out again after another node's status poll had taken it from the shared store.
- **Cluster:** a cancel requested on another node is no longer lost. The node running an async step re-read the stored cancel flag and then rewrote the status row, so a cancel stored between that read and the write was overwritten. Cancels now also write a separate marker that only cancels write.
- **ESB outbox:** a row whose destination is no longer configured now counts attempts and goes `DEAD` after `maxAttempts`. Before, it was treated as a broker outage: it stayed `PENDING` forever, blocked its destination and logged a warning on every pass.
- Help bundle sync no longer rewrites (and audits) rows that did not change. A new bundle version with the same text is not a write (`bundleVersion` now records the version that last seeded the row's text), and decisions are made again from freshly read rows just before each batch is written, so replicas that sync at startup together no longer each update every changed row. On kof22 production, deploys that bumped qbit versions were writing about 5,000 audited `helpContent` edits per deploy, about 1,800 of them twice.
- **Qbit configs no longer leak into JSON.** `SourceQBitAware.getSourceQBit()` and `getSourceQBitConfig()` are now `@JsonIgnore`. Before, any serialized table or process meta-data, such as `ChildRecordListData.childTableMetaData`, carried the qbit's server-side config. A config whose runtime pointed back at it (qbit-alerts) made every child list for that qbit fail with "Error in JSON Serialization" at Jackson's 1000-level nesting limit.
- **JsonUtils names reference cycles.** When serialization exceeds the nesting limit, the `IllegalArgumentException` message now names the repeating reference chain, for example `reference cycle in ChildRecordListData: ... -> AlertsQBitConfig.runtime -> AlertsRuntime.config -> AlertsQBitConfig.runtime (repeats)`. It used to be the bare "Error in JSON Serialization".

## [4.1.0-RC.6] — candidate (2026-10-13)

Same Next pairing as RC.4/RC.5 (`1.0.0-RC.14`, BOM-managed). Core hooks for the backups qbit
([design #1091](https://github.com/QRun-IO/qqq/pull/1091)); every hook is opt-in and existing behavior is unchanged.

### Added
- **Consistent read transactions ([#1116](https://github.com/QRun-IO/qqq/pull/1116))** — `QBackendModuleInterface.openConsistentReadTransaction(ConsistentReadInput)`
  (default `Optional.empty()`) opens a read-only transaction in which every read reflects one instant, reporting its
  `ConsistencyGuarantee` (`ONE_INSTANT`, `PER_TABLE`, `BEST_EFFORT`) and, on PostgreSQL, an exportable snapshot id that
  other transactions can import. Implemented for PostgreSQL, MySQL/MariaDB, SQLite, H2, MongoDB and the memory backend.
- **`KeysetPager` and raw reads ([#1114](https://github.com/QRun-IO/qqq/pull/1114))** — resumable keyset paging
  (`pk > lastKey ORDER BY pk LIMIT n`) with a supplied transaction; `QueryInput.withRawRead(RawReadReason)` reads hidden,
  password and heavy fields without display values, always permission-checked (`requiringPermission` or `checkedBy`)
  and audited. Record and field security locks still apply.
- **Restore-mode writes ([#1111](https://github.com/QRun-IO/qqq/pull/1111))** — `RestoreWriteFlag` on insert, update and
  replace keeps supplied create/modify dates and can suppress automations, customizers, per-record audits and event
  publication. It requires `RestoreWriteFlag.REQUIRED_PERMISSION`; record and field security, unique keys and required
  fields still apply.
- **Sequence resync ([#1112](https://github.com/QRun-IO/qqq/pull/1112))** — `QBackendModuleInterface.resyncKeySequences(backend, tables)`
  advances generated-key sequences past the largest key after explicit-ID inserts (PostgreSQL `setval`, H2
  `RESTART WITH`; MySQL, MariaDB and SQLite need nothing), returning a `SequenceResyncResult` per table.
- **Table schema fingerprints ([#1113](https://github.com/QRun-IO/qqq/pull/1113))** — `TableSchemaFingerprint` (stable SHA-256 over a
  canonical descriptor, ignoring cosmetic metadata) and `SchemaDiff` (added, removed and changed fields and table properties).
- **Key provider SPI and streaming artifact encryption ([#1107](https://github.com/QRun-IO/qqq/pull/1107))** — a key provider SPI and a
  Tink-based streaming cipher for large artifacts (backups). Adds `com.google.crypto.tink:tink` 1.23.0; `protobuf-java`
  moves 4.33.3 → 4.33.6 (patch; the security override for the mysql-connector-j transitive stays in place).

### Changed
- **PostgreSQL large-result streaming ([#1106](https://github.com/QRun-IO/qqq/pull/1106))** — queries hinted as potentially large set a
  cursor fetch size (default 1000; settable, 0 disables) when run inside a transaction, so pgjdbc streams instead of
  buffering every row. MySQL is unchanged.

## [4.1.0-RC.5] — candidate (2026-10-12)

Same Next pairing as RC.4 (`1.0.0-RC.14`, BOM-managed). **Breaking for code that touches AWS SDK types:** the S3 backend
moves to AWS SDK for Java v2 (see Changed and [Adopting QQQ 4.1 features](docs/migration/4.1.adoc)).

### Security
- **System sessions no longer lose their all-access keys ([#1101](https://github.com/QRun-IO/qqq/pull/1101))** — `QSystemUserSession`
  cached the all-access key names JVM-wide on first use; a system session created against a keyless example instance at
  Javalin startup could prime it empty, after which system writes to record-locked tables failed. Keys are now computed
  from the intended instance per session; new `QSystemUserSession(QInstance)` constructor; schedulers install the
  instance before creating sessions.
- Upgrade jsoup from 1.23.1 to 1.23.2 for GHSA-65r4-943x-97jj, and manage RabbitMQ AMQP client at 5.37.0
  (previously 5.35.0 via RabbitMQ JMS 3.9.0) for GHSA-7822-rcf6-97fx and GHSA-cqgh-8p3p-mx4m.

### Changed
- **Create/Modify Date fields are non-editable by default ([#1103](https://github.com/QRun-IO/qqq/pull/1103))** — `QInstanceEnricher` marks table
  fields with the `CREATE_DATE`/`MODIFY_DATE` dynamic default behavior `isEditable=false`;
  `withConfigMakeSystemDateFieldsNonEditable(false)` restores the old behavior. Server-side writes are unaffected.
- **S3 backend moves to AWS SDK for Java v2 (breaking for code that touches SDK types)** — AWS SDK for Java v1 reached
  end of support on 2025-12-31, so `qqq-backend-module-filesystem` now uses `software.amazon.awssdk:s3` (v2, via the
  same `2.41.10` BOM as core) and no longer depends on `com.amazonaws:aws-java-sdk-s3`. Public type changes:
  `S3Utils.getAmazonS3()`/`setAmazonS3(AmazonS3)` are replaced by `getS3Client()`/`setS3Client(S3Client)`;
  `AbstractS3Action.buildAmazonS3ClientFromBackendMetaData` is now `buildS3ClientFromBackendMetaData` (returns a shared,
  cached `S3Client` — do not close it); the S3 "file" type (`AbstractBaseFilesystemAction<FILE>`, `listFiles`,
  `listObjectsInBucketMatchingGlob`, `getObjectAsInputStream`) is now QQQ's own
  `com.kingsrook.qqq.backend.module.filesystem.s3.model.S3ObjectSummary` (same getters, but `getLastModified()` returns
  an `Instant`); `S3UploadOutputStream` takes an `S3Client`; SDK exceptions surface as v2 types (`S3Exception`,
  `SdkClientException`) instead of `AmazonS3Exception` / `AmazonClientException`. Apps that only declare
  `S3BackendMetaData` and use QQQ actions need no code change; apps that relied on the v1 SDK arriving transitively
  must now declare it themselves.
- **S3-compatible stores** — `S3BackendMetaData` gains `endpoint`, `pathStyleAccess`, `checksumMode`, `tlsVerify`,
  `caCertificatesPem`, `connectTimeoutMillis`, `socketTimeoutMillis` and `maxListedObjects`, so the backend works with
  MinIO, Garage, Cloudflare R2, Backblaze B2, Wasabi, DigitalOcean Spaces, Ceph RGW and others, not only AWS. With an
  `endpoint` set, `checksumMode` defaults to `WHEN_REQUIRED`, because the SDK v2 2.30+ default (`WHEN_SUPPORTED`,
  trailing CRC32 checksums) breaks several S3-compatible stores. Clients are built and cached per distinct settings by
  the new `S3ClientFactory`. Timeouts default to 10 s connect / 50 s socket (the v1 defaults).
- **Capped S3 listings** — a listing that matches more than `maxListedObjects` objects (default 100,000) now fails with
  a clear `FilesystemException` instead of loading the whole result into memory. Raise the value on the backend, or set
  zero or a negative number to disable the cap.
- **`S3StorageAction.makePublic`** still uses an object ACL, but its error now says to use a bucket policy where the
  bucket or store does not support object ACLs (new AWS buckets, R2, Garage).
- **Tests** — the S3 module's tests run against MinIO (Testcontainers) instead of LocalStack.

### Added
- **API virtual fields ([#1092](https://github.com/QRun-IO/qqq/pull/1092))** — a virtual (computed) field with explicit api field meta data
  (and an `initialVersion`) is now emitted in API record output and as a `readOnly` property in the OpenAPI schema. It
  never appears in request bodies, filters, `orderBy` or counts. Opt in per lookup with
  `GetTableApiFieldsInput.withIncludeVirtualFields(true)`; existing callers are unchanged.
- **Record picker for large possible value sources ([#1099](https://github.com/QRun-IO/qqq/pull/1099))** — `QPossibleValuePicker` on a
  table-type `QPossibleValueSource` declares a searchable, filterable, paged picker; `SearchPossibleValueSourceAction`
  serves picker requests; the v1 possible-values body accepts a `picker` object and the response adds `values`,
  `displayValues` and `hasMore`; v1 field metadata carries `picker` and `pickerTableName`. See
  [Record Picker](docs/misc/RecordPicker.adoc). Next UI renders it from the RC.16 line.
- **Too-long behavior and rejecting value ranges for frontends ([#1100](https://github.com/QRun-IO/qqq/pull/1100))** — `ValueTooLongBehavior`
  is listed in a field's frontend `behaviors`, and frontend/v1 field metadata gain `minValue`/`maxValue` from a
  `ValueRangeBehavior` whose bound rejects (`ERROR`) and is inclusive.
- **Audit record screens, opt-in ([#1103](https://github.com/QRun-IO/qqq/pull/1103))** — `AuditsMetaDataProvider.withDefineRecordScreens(true)`
  (or `defineStandardAuditScreens` after `defineAll`) gives audit records named sections, Table/User labels and a Field
  Changes child list.
- **AI tool registry ([#1096](https://github.com/QRun-IO/qqq/pull/1096))** — `AiToolRegistry` supplemental meta-data lets qbits register
  `READ` and `NAVIGATION` `AbstractAiTool`s that every `AiToolKernel` over the instance offers next to the built-ins, on
  the same permission-checked path. `WRITE_PROPOSAL` tools and names shadowing built-ins are refused.
- **`StartOfPeriod` filter expression ([#1115](https://github.com/QRun-IO/qqq/pull/1115))** — the start of the current period (day, week,
  month, quarter, year) in the session's time zone, for date filters and presets.
- **Public-internet APIs (`qqq-middleware-api`)** — `ApiInstanceMetaData.httpPolicy` (`ApiHttpPolicy`): anonymous
  `GET`/`HEAD` 200s get shared-cache headers (`Cache-Control` with `s-maxage`, `stale-while-revalidate`,
  `stale-if-error`; RFC 9213 `CDN-Cache-Control`), a weak `ETag` and `304` on `If-None-Match`; everything else is
  `private, no-store`. CORS: public reads `Access-Control-Allow-Origin: *` without credentials or `Vary`, other requests
  only for the allowed origins; preflights answer 204. `publicPath` (spec paths, docs page and its assets when a proxy
  maps the mount path), `semanticVersions` (spec `info.version`, `versions.json`), `allowsAnonymousAccess` (optional
  security in the spec). Instances without a policy behave as before.
- **Scoped authentication modules** — `QAuthenticationMetaData.moduleCodeReference` names the module class for a
  provider (new type `CUSTOM` requires one), so an API scope can use an application's module;
  `QAuthenticationModuleInterface.createSession(instance, metaData, context)` receives the resolved provider.
- **API processes** — `HttpApiResponse.headers`; request metadata (`ApiProcessUtils.REQUEST_REMOTE_ADDRESS`,
  `REQUEST_FORWARDED_FOR`, `REQUEST_USER_AGENT`) in every API process run's values.
- **Alerts producer SPI ([#1108](https://github.com/QRun-IO/qqq/pull/1108); design #1090)** — `QAlerts.raise` / `resolve` /
  `heartbeat` let any qbit or app report "a person should do something" with no dependency beyond core.
  `QAlertTypeMetaData` declares alert types (validated, stored in the supplemental `AlertsInstanceMetaData`), and
  `AlertProcessMetaData` gives any process "alert when this fails" and "alert when this didn't run" by meta-data. Calls
  never throw into the caller, are deferred until the transaction commits (dropped on rollback), and go to a
  rate-limited `LoggingAlertSink` unless an alerts implementation (such as `qbit-alerts`) registers its sink. See
  [Alerts](docs/misc/Alerts.adoc).
- **Webhook signing and an SSRF-safe HTTP client ([#1109](https://github.com/QRun-IO/qqq/pull/1109))** — `utils.webhooks`
  signs and verifies in the Standard Webhooks format (`webhook-id`/`-timestamp`/`-signature`, HMAC-SHA256, multi-secret
  rotation, 5-minute tolerance, constant-time compare). `utils.http.SafeHttpClient` sends to user-entered URLs: HTTPS
  only by default, private/loopback/link-local/metadata and other reserved ranges refused (every DNS answer checked and
  the connection pinned to them), redirects never followed, TLS 1.2+, timeouts and a response size cap, with an
  admin-only allowlist. Shared by qbit-webhooks, alerts and CDN (qbit-webhooks design D2). See
  [Webhook Signing and Safe HTTP](docs/utilities/WebhookSigningAndSafeHttp.adoc). httpclient 4.5.14 / httpcore 4.4.16
  are declared explicitly.

### Fixed
- **Table sync ([#1097](https://github.com/QRun-IO/qqq/pull/1097))** — overriding `SYNC_TABLE_PERFORM_UPDATES_KEY` no longer replaces
  `performInserts`, and records skipped because inserts or updates are disabled are counted on the right summary line.
- **`ThisOrLastPeriod` across DST ([#1115](https://github.com/QRun-IO/qqq/pull/1115))** — period boundaries no longer shift by an hour
  when the range crosses a daylight-saving change.
- OpenAPI: insert/update operation flags were swapped; field-security-locked fields were dropped from the published
  model; processes without an output threw; the schema closure never ended when an association child had its own API
  table name (the spec request hung). Required fields are noted in descriptions.
- API: an empty association array (`"lines": []`) on update now clears the child list; process input values were lost
  for fields with a `backendName`; an empty process body is no values and a non-object body a `400`; JSON responses
  carry `Content-Type: application/json`; the `POST_RUN` process customizer declared the wrong interface.

## [4.1.0-RC.4] — candidate (2026-10-12)


The BOM and sample move the Next dashboard (`qqq-frontend-next`) from `1.0.0-RC.11` to `1.0.0-RC.14`; the 4.1.0-RC.4
Next acceptance-receipt waiver is bound to that exact artifact. See the [release procedure](docs/release/4.1.adoc).

### Security
- **Permission enforcement in core actions ([#1061](https://github.com/QRun-IO/qqq/issues/1061),
  [#1062](https://github.com/QRun-IO/qqq/issues/1062))** — `QueryAction`, `GetAction`, `CountAction`, `AggregateAction`,
  `InsertAction`, `UpdateAction`, `DeleteAction`, `ReplaceAction`, `ExportAction`, `RunProcessAction`,
  `RenderWidgetAction` and `GenerateReportAction` can now check the session's table/process/widget/report permissions
  themselves (previously only the middlewares did, so MCP servers, assistants, custom routes and scripts skipped them),
  and `FieldSecurityLock` is now enforced: denied fields are removed from read output and table meta data, and
  filtering, sorting, grouping on or writing to them is a permission error. Per call, `PermissionEnforcement.ENFORCE`
  always checks and `withPermissionBypass(reason)` never does; otherwise outermost calls are checked when
  `QInstance.enforcePermissionsInCoreActions` (or `-Dqqq.enforcePermissionsInCoreActions` /
  `QQQ_ENFORCE_PERMISSIONS_IN_CORE_ACTIONS`) is true. Calls nested inside an action (process steps, customizers, widget
  renderers, possible-value lookups, async children) stay trusted, and `QSystemUserSession` passes as before; the
  scheduler, polling automations and SQS poller mark their runs as system bypasses. **Off by default in 4.1.x** (no
  behavior change unless enabled); planned to default on in 4.2. See
  [Permission Enforcement in Core Actions](docs/misc/CorePermissionEnforcement.adoc).

### Added
- **Consistent read transactions** — `QBackendModuleInterface.openConsistentReadTransaction(ConsistentReadInput)`
  (default: unsupported) returns a read-only transaction through which every table read reflects one instant, for
  exports, backups and migrations. `QBackendTransaction.openConsistentReadFor(input)` is the convenience entry;
  `getConsistencyGuarantee()` says what you actually got (`ONE_INSTANT`, `PER_TABLE`, `BEST_EFFORT`) and
  `getExportedSnapshotId()` is the id other connections can attach to via `ConsistentReadInput.withImportSnapshotId`.
  PostgreSQL uses `REPEATABLE READ, READ ONLY` plus `pg_export_snapshot()` / `SET TRANSACTION SNAPSHOT`; MySQL/MariaDB
  `START TRANSACTION WITH CONSISTENT SNAPSHOT` (non-InnoDB tables report `BEST_EFFORT`); SQLite and H2 snapshot reads;
  MongoDB a snapshot-read-concern session (replica set, best effort, falls back to `PER_TABLE`); the memory backend a
  copy-on-read snapshot. Opt-in; nothing existing changes.
- **`dryRun` on `InsertInput` / `UpdateInput` / `DeleteInput`** — runs pre-customizers (as a preview) and all
  validations, returns would-be records (or `DeleteOutput.dryRunPrimaryKeys`), and stores nothing.
- **`QFieldMetaData.isSensitive`** — marks PII/secret fields; `ExportAction` leaves them out unless
  `ExportInput.withIncludeSensitiveFields(true)`, frontend field meta data carries the flag, and AI/MCP integrations must
  not send their values to a model.

## [4.1.0-RC.3] — candidate (2026-10-12)

Same Next `1.0.0-RC.11` pairing and retained limitations as RC.1/RC.2; see the [release procedure](docs/release/4.1.adoc).
Next `1.0.0-RC.13` or later renders the two features below. Adoption guide: [Adopting QQQ 4.1 features](docs/migration/4.1.adoc).

### Added
- **Assistant developer panel** — `AiDeveloperPanelProvider` shows, on a record's developer view, what the QQQ
  Assistant may read and propose for that record under the current user's permissions (table and field exposure, tool
  applicability and reasons, from `AiToolKernel.describeAccess`) with an "Ask the assistant about this record" deep
  link.  Not registered by core: the assistant qbit registers it (spec QRun-IO/qqq#1054 §5.7).
- **Record developer panels** — a generic contract for modules and qbits to contribute panels to a record's developer
  view: implement `DeveloperPanelProviderInterface` (id, title, order, icon, `isAvailable`, `build`) and register it in
  the new `DeveloperPanelsMetaData` supplemental instance meta-data.  Panels are lists of generic blocks (key/values,
  text, code, table, links, process actions), served by the new `GET /qqq/v1/table/{table}/{pk}/developer/panels`
  (table read permission; record security applies; a failing provider yields an error panel, not a failed request).
  Built in: **Record Security** (each lock, and why the current user can see the record).  `qqq-esb` adds **ESB
  Events** (CloudEvents type/source/subject, destinations, subscribed triggers with dead letters, a sample event for
  the record).  See [Record Developer Panels](docs/misc/DeveloperPanels.adoc).
- **Record search details: highlights, paging, sort, per-table status (`POST /qqq/v1/search`)** — additive and
  backward compatible. Requests may send `offset` (per table, for paging one table; at most 1000) and `sort`
  (`RELEVANCE`, the default, or `RECENT`: most recently modified first, by the table's `MODIFY_DATE` field). Each result
  may now carry `score` (from a record search provider), `updatedAt` (ISO-8601, from the `MODIFY_DATE` field when the
  user may see it), `highlights` (plain-text snippets of the matching non-label search fields with `matches` as
  `{start, end}` character offsets - never markup) and `details` (other search field values). The response adds
  `tables` (`tableName`, `tableLabel`, `resultCount`, `hasMore`, `totalCount`, and `source`: `PROVIDER`, `DEFAULT` or
  `FALLBACK`) and `provider` (`status` `OK`/`FAILED`/`NONE`, `failureClass` - the simple class name of the root cause -
  and, for user-facing errors only, `message`), so clients can say when a failed search index left the default search
  to answer. Highlights, details and dates use only fields the user can see. `RecordSearchProviderInterface` providers
  receive `offset` and `sort`, and may return `score`, `highlights` (validated, used only for visible fields core found
  no match in) and `RecordSearchOutput.totalCountByTable`.
- **`FILE_PREVIEW` field adornment** — `AdornmentType.FILE_PREVIEW`, with value keys in
  `AdornmentType.FilePreviewValues`, asks frontends to show a field as a thumbnail (images) or a file-type icon (other
  files) that opens a preview: the full-size image with zoom, a PDF, a video or audio player, or open/download links,
  with the file's name, type, size and dimensions and arrow-key navigation across the values on screen. Optional values
  name fields of the same record holding the thumbnail URL (`thumbnailUrlField`), the full-size URL
  (`fullSizeUrlField`), the file name, MIME type, alt text, caption, width, height and size, plus `defaultMimeType`,
  `thumbnailMaxSize` (16-512 px, default 40) and `previewable` (default `true`). `QInstanceValidator` checks the field
  names and values; the adornment is included in v1 table meta-data and the v1 OpenAPI `FieldAdornment.type` enum.
  Existing adornments are unchanged. See [Field Adornments](docs/metaData/Fields.adoc).
- **Instance home app ([#1059](https://github.com/QRun-IO/qqq/issues/1059))** — `QInstance.withHomeAppName("home")`
  designates the app whose dashboard a frontend shows as the instance's home page (Next UI renders it at `/app/` and
  links its logo and breadcrumb root there). Validation requires the name to be an app in the instance. Metadata
  (`MetaDataOutput.homeAppName`, v1 `metaData` response `homeAppName`) publishes it only to users who may access that
  app; otherwise it is omitted and frontends keep their default home page.

## [4.1.0-RC.2] — candidate (2026-10-11)

Same Next `1.0.0-RC.11` pairing and retained limitations as RC.1; see the [release procedure](docs/release/4.1.adoc).
Adoption guide: [Adopting QQQ 4.1 features](docs/migration/4.1.adoc).

### Security
- **OAuth2 refresh tokens encrypted at rest ([#1048](https://github.com/QRun-IO/qqq/issues/1048))** — refresh tokens
  in the `userSessionRefreshToken` table (#1041) are now encrypted with AES-256-GCM, using a random nonce per value
  and the session's uuid and `userId` as associated data, so a copied database, replica or backup no longer holds
  usable tokens. The key comes from the new `OAuth2AuthenticationMetaData.refreshTokenEncryptionKey`, a base64
  32-byte key from `openssl rand -base64 32` (`${env.X}` references are resolved). `refreshTokenEncryptionKeyId` and
  `previousRefreshTokenEncryptionKeys` support rotation: values under a previous key are re-encrypted on their next
  write. Instance validation fails when the table is defined and refresh is enabled but no valid key is set;
  `allowPlaintextRefreshTokens` (default `false`) is a local-development escape hatch and logs a warning. A value
  that can't be decrypted ends its session with the usual 401. The table now requires a dedicated permission that no
  role is granted, so the v1 table API, export, reports and the UI deny it to every user. **Upgrade:** apps that
  enabled the table from `develop` must set a key, and their existing plaintext rows end at the next refresh. See
  [OAuth2 refresh tokens](docs/misc/OAuth2RefreshTokens.adoc).

### Added
- **OAuth2 refresh tokens ([#1041](https://github.com/QRun-IO/qqq/issues/1041))** — `OAuth2AuthenticationModule`
  stores the refresh token from the code exchange (e.g., with the `offline_access` scope) server-side, in the new
  opt-in `userSessionRefreshToken` table (`UserSessionRefreshToken`, `UserSessionRefreshTokenMetaDataProducer`).
  Session resume and `isSessionValid` then renew an expired or nearly expired access token with
  `grant_type=refresh_token` and save rotated tokens. Concurrent requests for one session cause a single refresh.
  `invalid_grant` ends the session; logout revokes (when a `revocation_endpoint` is advertised) and deletes the token,
  and back-channel logout deletes it. New `OAuth2AuthenticationMetaData` options: `refreshTokensEnabled` (default
  `true`), `refreshTokenSkewSeconds` (default 60), `maxSessionLifetimeSeconds` and `refreshTokenTableName`. Refresh
  tokens are never sent to clients or logged. Apps without the table are unchanged; see
  [OAuth2 refresh tokens](docs/misc/OAuth2RefreshTokens.adoc).
- **Record search providers** — `QInstance.withRecordSearchProvider(QCodeReference)` registers a
  `RecordSearchProviderInterface` (`claimsTable(QTableMetaData)`, `search(RecordSearchInput)`) that
  `RecordSearchAction`, and so `POST /qqq/v1/search`, uses for the tables it claims, such as a
  search-index module ([qbit-quick-search](https://github.com/QRun-IO/qbit-quick-search)). Unclaimed
  tables keep the default search over `searchFields`; results are merged in the existing response shape.
  Provider hits are read again through `QueryAction`, so table permissions and record security locks
  still apply; if the provider fails, its tables fall back to the default search with a warning.
  `QInstanceValidator` checks the code reference. Without a provider, search is unchanged.

### Fixed
- **Partial updates under joined record-security locks ([#1073](https://github.com/QRun-IO/qqq/issues/1073))** — an
  update that did not send the foreign key a joined write lock walks through (for example, editing only a line item's
  `sku` when the line item is locked through its order) was always denied with "the referenced ... was not found".
  `UpdateAction` now validates the write locks against each record as it will be after the update: its stored values
  overlaid with the values being written. Fields that are sent, including nulls, are still validated as written, and
  rows whose stored values fail the write locks are denied generically, so an error never names a stored lock value.
- **Quartz schedules on a fresh persistent job store ([#1044](https://github.com/QRun-IO/qqq/issues/1044))** —
  `QScheduleManager.start()` now creates the jobs for every schedulable (processes, queues, table automations,
  scheduled-job records) when Quartz uses a persistent store such as a clustered `JobStoreTX` on PostgreSQL.
  Before, `QuartzScheduler` skipped startup setup for persistent stores, so a fresh `qrtz_*` schema stayed empty
  until someone ran **Reschedule All Jobs**. Startup still only adds jobs that are missing and never replaces
  existing ones, so restarts and other cluster nodes booting leave stored jobs and triggers unchanged; a node
  that loses the race to add a job keeps the other node's copy. RAM job stores and `SimpleScheduler` are
  unchanged. Apps that called `setupAllSchedules()` again after `start()` as a workaround no longer need to.

## [4.1.0-RC.1] — candidate

Pairs QQQ 4.1 with Next `1.0.0-RC.11`. Publication and verification are tracked in
[#798](https://github.com/QRun-IO/qqq/issues/798) and
[#921](https://github.com/QRun-IO/qqq/issues/921); this source entry is not a claim of public availability.
The candidate retains the approved browser/tablet, report/query and input parity, sub-path hosting,
real-provider and visual limitations documented in the [release procedure](docs/release/4.1.adoc).
The seven affected Next contracts remain pending. Stable `4.0.0` remains available.

### Added
- **Enterprise Service Bus ([#739](https://github.com/QRun-IO/qqq/issues/739))** — `qqq-esb` publishes
  committed table changes and process lifecycle events as CloudEvents directly to ActiveMQ Artemis or
  RabbitMQ. Queue and shared durable topic triggers run QQQ processes with concurrency, retries and
  dead-letter handling. Consumers use at-least-once delivery; no new production tables or database outbox are added.
- **ESB administration in Next ([PR #19](https://github.com/QRun-IO/qqq-frontend-next/pull/19),
  [#986](https://github.com/QRun-IO/qqq/issues/986), originally Next #10)** — permission-scoped Developer
  views, status, subscription browsing, trigger controls and confirmed dead-letter replay; queue actions
  respect broker capabilities. Frontend and framework versions remain independent.
- **Next dashboard by default ([#649](https://github.com/QRun-IO/qqq/issues/649))** — `QApplicationJavalinServer`
  serves the `com.kingsrook.qqq:qqq-frontend-next` dashboard at `/` when its jar is on the classpath
  (`NextDashboardRouteProvider`; API routes and their own 404 responses are never shadowed). `qqq-bom-pom`
  manages `qqq-frontend-next`. New `withServeFrontendNext(boolean)` and JVM property
  `qqq.javalin.frontend` (`next`, `material` or `none`).
- **v1 branding ([#539](https://github.com/QRun-IO/qqq/issues/539))** — `GET /qqq/v1/metaData` includes the
  instance `branding` (names, logo, icon, accent colors, banners). The published v1 OpenAPI document was
  regenerated, which also brings in previously unpublished schema additions (associations, OAuth2
  authentication values, back-channel logout).
- **Fail-fast meta-data producers ([#763](https://github.com/QRun-IO/qqq/issues/763))** — with
  `QInstance.withFailOnMetaDataProducerError(true)` or JVM property `qqq.metaData.failOnProducerError=true`,
  `MetaDataProducerHelper` throws a `QException` wherever it would log a warning and drop a producer: a class
  it can't use as a producer (no no-arg constructor, a constructor that throws, or wrong producer annotations),
  or a producer that fails to run. `QBitMetaDataProducer` honors the instance flag for its
  own producers. The default (warn and skip) is unchanged.
- **Application launcher ([#762](https://github.com/QRun-IO/qqq/issues/762))** — `QApplicationLauncher.run(application,
  config)` starts the application's `QApplicationJavalinServer`, then the `QScheduleManager` when anything is
  scheduled, then each runtime service registered with `QInstance.withRuntimeService` (new `QRuntimeServiceInterface`),
  all on the one instance the server builds; a JVM shutdown hook stops them in reverse order, and a failed start
  stops the ones already started. `QApplicationJavalinServer.getQInstance()` exposes that instance, and
  `AbstractMetaDataProducerBasedQQQApplication.withFailOnMetaDataProducerError` (also on `QApplicationLauncherConfig`)
  makes the instance it defines fail-fast.

### Changed
- The sample application and quickstart serve the Next dashboard from the sample itself on port 8000;
  the quickstart no longer needs Docker. `QQQ_FRONTEND=material bash quickstart.sh` opens the Material
  Dashboard. The sample's branding icon now lives in its overlay folder.

### Fixed
- **ESB sample/API integration ([#980](https://github.com/QRun-IO/qqq/pull/980))** — register the stock
  sample's ESB app, widget, management processes and routes ([#976](https://github.com/QRun-IO/qqq/issues/976));
  prevent application API documentation routes from intercepting ESB endpoints
  ([#977](https://github.com/QRun-IO/qqq/issues/977)); expose nullable subscription and dead-letter queue
  paused state so Next can show supported pause/resume controls ([#975](https://github.com/QRun-IO/qqq/issues/975)).

### Compatibility
- Applications that depend only on `qqq-frontend-material-dashboard` keep serving it at its configured
  path, unchanged. With both dashboard jars present, Next is served unless Material is selected
  explicitly; `withServeFrontendMaterialDashboard(true)` alone keeps Material (Next is then not served
  at the same root). Hosting both requires Material at another path. Deep links differ: Material uses
  `/<app>/<table>/<id>`, Next uses `/app/<table>/<id>`.

## [4.0.1] - 2026-10-23

### Fixed
- **Record security on joined tables (#887):** a query that explicitly joins, or filters through, a table whose own record security lock walks a join chain the main table's lock also uses no longer writes that lock's criteria into an ON clause that references an alias defined later in the FROM clause. Scoped (non-all-access) sessions got `missing FROM-clause entry` on PostgreSQL (`Column ... not found` on H2). `JoinsContext` now re-uses a query join for that chain only when it hangs off the alias being walked, puts the criteria on the join that defines the alias, and gives a colliding security join a prefixed unique alias (`sj2_<alias>`).

## [4.0.0] - 2026-09-24

### Breaking Changes

**Package renames:**
- **BREAK-01 (qqq-middleware-javalin)** — `com.kingsrook.qqq.backend.javalin.*` renamed to
  `com.kingsrook.qqq.middleware.javalin.*`. All 16 classes (including `QJavalinImplementation`,
  `QJavalinMetaData`, `QJavalinProcessHandler`, `QJavalinScriptsHandler`, `QJavalinAccessLogger`,
  `QJavalinUtils`, etc.) now live under the new root package. Update all import statements.
  See [Migration Guide](docs/migration/4.0.adoc#javalin-imports).
- **BREAK-02 (qqq-middleware-picocli)** — `com.kingsrook.qqq.frontend.picocli.*` renamed to
  `com.kingsrook.qqq.middleware.picocli.*`. Affected classes: `QPicoCliImplementation`,
  `QCommandBuilder`, `PicoCliProcessCallback`. If your `pom.xml` has a `<mainClass>` referencing
  `frontend.picocli`, update that as well. See [Migration Guide](docs/migration/4.0.adoc#picocli-imports).

**Removed deprecated APIs (BREAK-03):**
- **BREAK-03-A** — `QBackendMetaData` deprecated elements removed: 2 private fields
  (`variantOptionsTableTypeField`, `variantOptionsTableTypeValue`), 20 deprecated
  `variantOptionsTable*` accessors, and the `LegacyBackendVariantSetting` enum.
  See [Migration Guide](docs/migration/4.0.adoc#removed-deprecated-apis).
- **BREAK-03-B** — Miscellaneous zero-caller deprecated elements removed from 5 files:
  `ExtractViaQueryStep.customizeInputPreQuery(QueryInput)` 1-arg overload,
  `QRecordListMetaData.addField()`, `QRecordEntity.toQRecordOnlyChangedFields()` 0-arg overload,
  `BaseAPIActionUtil.setSession()`, and `ApiFieldCustomValueMapper.customizeFilterCriteria()` vararg
  overload.
- **BREAK-03-C** — `qqq-openapi`: `Parameter.setIn(String)` / `withIn(String)` and
  `Schema.setType(String)` / `withType(String)` type-narrowed from `String` to enum.
  Use the `com.kingsrook.qqq.openapi.model.In` and `Type` enum overloads that already existed.

**API-shape cleanups (BREAK-04):**
- **BREAK-04-01** — `qqq-bom`: Added 5 previously-unmanaged modules
  (`qqq-backend-module-sqlite`, `qqq-backend-module-postgres`, `qqq-middleware-lambda`,
  `qqq-middleware-health`, `qqq-utility-lambdas`). Update your BOM import; remove any manual
  version pins for these modules.
- **BREAK-04-02** — `qqq-utility-lambdas` promoted from Java 11 to Java 21 compiler target.
- **BREAK-04-03** — `qqq-middleware-javalin` annotation-processor compiler block now inherits
  the Java 21 compiler target; the former Java 11 override is removed.
- **BREAK-04-04** — Qodana static analysis aligned from JDK 17 to JDK 21.
- **BREAK-04-06** — `JsonUtils.toJson(Object, Consumer<ObjectMapper>)` removed.
  Use `toJsonCustomized(Object, Consumer<JsonMapper.Builder>)` for builder-level config or
  `toJsonWithMapper(Object, Consumer<JsonMapper>)` for post-build mapper config.
- **BREAK-04-07** — `YamlUtils.toYaml(Object, Consumer<ObjectMapper>)` removed.
  Use `toYamlCustomized(Object, Consumer<YAMLMapper.Builder>)`.
- **BREAK-04-08** — `AbstractActionInput.getInstance()` and `getSession()` removed.
  Use `QContext.getQInstance()` and `QContext.getQSession()`.
- **BREAK-04-09** — `QQueryFilter.interpretValues(FilterUseCase, Map)` 2-arg overload removed.
  Use `interpretValues(Map, FilterUseCase)` with a map of named value maps.
- **BREAK-04-10** — `NowWithOffset.minus/plus(int, TimeUnit)` factories removed.
  Use `NowWithOffset.minus/plus(int, ChronoUnit)`.
- **BREAK-04-11** — `QInstance.setAuthentication(QAuthenticationMetaData)` removed.
  Use `qInstance.registerAuthenticationProvider(AuthScope.instanceDefault(), authMetaData)`.
  Add import: `com.kingsrook.qqq.backend.core.model.metadata.authentication.AuthScope`.
- **BREAK-04-12** — `QInstance.metaDataFilter` property and accessors removed.
  Use `qInstance.setMetaDataActionCustomizer(codeRef)`.
- **BREAK-04-13** — `QBrandingMetaData.environmentBannerText` / `environmentBannerColor`
  fields and accessors removed. Use `withBanner(slot, new Banner().withMessageText(...))` with a frontend-supported `BannerSlot`.
- **BREAK-04-14** — `QProcessMetaData.addStep(QStepMetaData)` and `addStep(int, QStepMetaData)`
  removed. Use `withStep(step)` and `withStep(index, step)`.
- **BREAK-04-15** — `QProcessMetaData.addOptionalStep()` removed. Use `withOptionalStep(step)`.
- **BREAK-04-16** — `QFunctionInputMetaData.addField()` removed. Use `withField(field)`.
- **BREAK-04-17** — `AbstractHTMLWidgetRenderer` input-taking `linkRecordEdit`, `linkProcessForFilter`,
  and `linkProcessForRecord` overloads removed.
  Use the 2-arg forms without the `input` parameter.
- **BREAK-04-18** — `RecordCustomizerUtilityInterface.getValueFromRecordOrOldRecord()` removed.
  Use `getValueFromRecordElseFromOldRecord()` with `ValueUtils` for type conversion.
- **BREAK-04-19** — `RecordAutomationHandler` abstract class deleted.
  Implement `RecordAutomationHandlerInterface` directly.
- **BREAK-04-20** — `AllowAllMetaDataFilter` class and `MetaDataFilterInterface` deleted.
  Implement the `metaDataActionCustomizer` `CodeReference` pattern instead.
- **BREAK-04-21** — `RenderTemplateAction.renderVelocity(ActionInput, ...)` overloads removed.
  Use the overloads without the `actionInput` parameter.
- **BREAK-04-22** — `BaseAPIActionUtil.executeOAuthTokenRequest(CloseableHttpClient, HttpPost)`
  overload removed. Use the generic `HttpRequestBase` overload.
- **BREAK-04-23** — `AbstractBaseFilesystemAction.writeFile(backend, path, contents)` 3-arg
  overload removed. Use `writeFile(backend, table, record, path, contents)`.
- **BREAK-04-24** — `QApplicationJavalinServer.withAdditionalRouteProvider(instance)` removed.
  Use `withAdditionalRouteProviders(List.of(instance))`.
- **BREAK-04-25** — `ApiQueryFilterUtils.manageCriteriaFields(...)` deprecated 5-arg overload
  removed. Use the 6-arg form with `apiVersion`.
- **BREAK-04-26** — `GetTableApiFieldsAction.getTableApiFieldMap/getTableApiFieldList(ApiNameVersionAndTableName)`
  overloads removed along with the `ApiNameVersionAndTableName` inner record.
  Use `GetTableApiFieldsInput` directly.

### Fixed

- Material parent widgets skip child metadata hidden by permissions, preserving permitted children and the surrounding dashboard ([#558](https://github.com/QRun-IO/qqq/issues/558)).

- Application API custom process permission checks now see mapped/defaulted/customized inputs before execution. This closes a configured named-report authorization bypass ([#455](https://github.com/QRun-IO/qqq/issues/455)); standard denial remains before pre-run customization.

- Metadata directory loading now rejects missing directories, invalid properties and mapping errors instead of reporting partial success. Packaged sample launchers share the same guarded H2 bootstrap and bundled Person YAML.
- Isolated SPA authentication rejection stops endpoint execution, including requests to the bare protected path.
- `DynamicDefaultValueBehavior.USER_ID` applies only during insert/update; reading a stored null no longer fabricates the current reader's ID.
- PicoCLI now runs with its own authenticated session and restores the caller's context on completion or failure. Separate CLI instances no longer share static instance/session state.
- String truncation preserves supplementary Unicode characters at UTF-16 boundaries and handles ellipsis limits shorter than the suffix.
- The sample CLI initializes its disposable H2 data in a fresh process. Sample reset refuses any other database, including a cached connection provider with the same backend name; obsolete external MySQL reset configuration and unused Liquibase bootstrap/dependencies were removed.

- `QBackendMetaData.withoutCapabilities(Set<Capability>)` now disables the supplied capabilities, matching the varargs overload. Previously it enabled them, so tables could retain operations the backend configuration intended to exclude.

**Resolved bugs:**
- **#331** — `MockAuthenticationModule` now calls `customizeSession()` when a session customizer
  is configured, consistent with `Auth0AuthenticationModule` and `OAuth2AuthenticationModule`.
  Applications using MockAuth in dev mode to pin user IDs or set security keys now work correctly.
- **#357** — Child record list widgets now default to `NOT_PROTECTED` permission rules, fixing
  a visibility defect where child record list tabs were invisibly filtered out when the QInstance
  had restrictive default permission rules.

- Endpoint specifications with no tag now generate their OpenAPI method without a null-pointer
  exception. Tags remain optional; tagged endpoints retain their existing behavior.
- Invalid sharing scopes now identify the rejected input in the validation message instead of
  reporting `[null]`.

### Security

- Cron widgets now require source-table READ permission and preserve caller personalization when loading a record; expression-only descriptions and trusted internal calls retain their behavior ([#563](https://github.com/QRun-IO/qqq/issues/563)).

- Child-record widgets now enforce parent, child and joined-table READ rules for user requests and keep paginated totals within personalized record visibility ([#561](https://github.com/QRun-IO/qqq/issues/561)).

- No-code query/count widget values now preserve caller context and enforce source-table and joined-table READ rules ([#557](https://github.com/QRun-IO/qqq/issues/557)); trusted internal SYSTEM calls retain their existing behavior.

- Align Jackson modules on 2.21.5 and Netty modules on 4.1.137.Final through their BOMs.
- Update Log4j to 2.25.5, jsoup to 1.23.1, PostgreSQL JDBC to 42.7.12,
  c3p0 to 0.14.0, mchange-commons to 0.6.0, and Plexus Utils to 4.0.3.
- Update affected test dependencies: AssertJ 3.27.7, HttpClient 5.6.3,
  HttpCore 5.4.3, and Handlebars 4.5.2.
- Migrate the HTTP stack to Javalin 7.2.3 and Jetty 12.1.13, aligned through
  the Jetty core and EE10 BOMs.

### Known Issues / Deferred Bugs

- [#562](https://github.com/QRun-IO/qqq/issues/562): the current local Material sample grid displays a missing-license watermark (Low; deferred). Grid data and navigation work; public deployment license state is not established by this local observation.

- [#560](https://github.com/QRun-IO/qqq/issues/560): the Material US map displays fixed demo locations and ignores supplied markers (Medium; deferred).

- [#559](https://github.com/QRun-IO/qqq/issues/559): parent-widget tabs do not restore the saved selection after refresh (Low; deferred). Live tab switching works.

- [#550](https://github.com/QRun-IO/qqq/issues/550): Next dashboard lacks canonical multi-statistics, table, stacked-bar, stepper, small-line and composite-child widget compatibility (Medium; deferred). Core workflows and selected chart rendering do not establish full Material/Next parity.
- [#553](https://github.com/QRun-IO/qqq/issues/553): Material has incomplete empty/error indicators for some widget types, and deliberately malformed widget responses can blank the dashboard (Medium; deferred). The valid-empty stacked-bar crash is separately fixed under [#552](https://github.com/QRun-IO/qqq/issues/552).
- [#554](https://github.com/QRun-IO/qqq/issues/554): Material forwards dropdown/date selection persistence through parent widgets; ordinary HTML widgets do not save selections despite `storeDropdownSelections=true` (Medium; deferred).
- [#555](https://github.com/QRun-IO/qqq/issues/555): The native frontend widget metadata response omits `collapsible`, so declared widget collapse controls and persistence are unavailable through that response (Medium; deferred).
- [#556](https://github.com/QRun-IO/qqq/issues/556): Input-field blocks can render a visible label whose target does not match the input's generated ID (Low; deferred).

The September 23 triage defers Medium/Low issues to future releases:

- [#444](https://github.com/QRun-IO/qqq/issues/444): dashboard sharing truncates recipient IDs containing colons (Medium).
- [#445](https://github.com/QRun-IO/qqq/issues/445): report preview fails when a grid column has no field metadata (Medium).
- [#371](https://github.com/QRun-IO/qqq/issues/371) and [#332](https://github.com/QRun-IO/qqq/issues/332): remaining mock identity/display behavior (Medium/Low).
- [#447](https://github.com/QRun-IO/qqq/issues/447): saved-report deletion/retention policy investigation (Low; not a confirmed defect).

Candidate guard issue [#446](https://github.com/QRun-IO/qqq/issues/446) is also deferred (Medium): its newly introduced render policy requires clarification in [#451](https://github.com/QRun-IO/qqq/issues/451). Related contract investigations are [#448](https://github.com/QRun-IO/qqq/issues/448), [#452](https://github.com/QRun-IO/qqq/issues/452) and [#453](https://github.com/QRun-IO/qqq/issues/453). Confirmed Medium process-cache/session findings [#449](https://github.com/QRun-IO/qqq/issues/449) and [#450](https://github.com/QRun-IO/qqq/issues/450) are deferred. The additional rendering guard (#446 and part of #451), scheduled ownership/nested policy (#452), and Medium cache/session fixes (#449/#450) have been removed from the candidate and preserved for future work. API provenance (#451), protected storage inputs (#453) and automatic saved-source policy (#448) have also been removed from the candidate with their new dependent assertions preserved. Application API async state ownership remains explicit and independent of SYSTEM process provenance. The mandatory atomic storage API ([#459](https://github.com/QRun-IO/qqq/issues/459)), history validation/error-handling changes ([#460](https://github.com/QRun-IO/qqq/issues/460)) and rendering-only COMPLETE status ([#461](https://github.com/QRun-IO/qqq/issues/461)) are also deferred and extracted. Saved-report generation now completes before opening destination storage ([#458](https://github.com/QRun-IO/qqq/issues/458)); the existing streaming API and render-and-deliver failure status remain. The repeated-close memory storage fix ([#462](https://github.com/QRun-IO/qqq/issues/462)) and SFTP action-reuse investigation ([#463](https://github.com/QRun-IO/qqq/issues/463)) are Medium and deferred; their candidate changes and new memory tests are preserved outside the active release. Report count/reuse/query-preparation changes ([#464](https://github.com/QRun-IO/qqq/issues/464)) are Medium and extracted with their eight new assertions preserved for a future release. XLSX bounds, destination ownership, cleanup API, exception causes and unused allocation findings are tracked in [#465](https://github.com/QRun-IO/qqq/issues/465), [#466](https://github.com/QRun-IO/qqq/issues/466), [#467](https://github.com/QRun-IO/qqq/issues/467), [#468](https://github.com/QRun-IO/qqq/issues/468) and [#469](https://github.com/QRun-IO/qqq/issues/469); their candidate patches and dependent new assertions are extracted and preserved for future work; the established exporter interface and destination behavior remain. CSV/TSV title/header escaping ([#471](https://github.com/QRun-IO/qqq/issues/471), Medium) and streamed POI numeric styling/report-column overrides ([#472](https://github.com/QRun-IO/qqq/issues/472), Low) are extracted and deferred with their new tests preserved. Medium summary findings [#475](https://github.com/QRun-IO/qqq/issues/475), [#476](https://github.com/QRun-IO/qqq/issues/476) and [#477](https://github.com/QRun-IO/qqq/issues/477) are extracted with their new tests preserved; repeated/transformed summary inputs, shared total maps and hidden-total formula limitations remain. Medium producer findings [#473](https://github.com/QRun-IO/qqq/issues/473) and [#474](https://github.com/QRun-IO/qqq/issues/474) are extracted with the coupled process/report/ETL cancellation changes [#478](https://github.com/QRun-IO/qqq/issues/478), [#479](https://github.com/QRun-IO/qqq/issues/479) and [#480](https://github.com/QRun-IO/qqq/issues/480). Low malformed-UUID diagnostics [#481](https://github.com/QRun-IO/qqq/issues/481) are also deferred. Candidate patches/new assertions are preserved; original optional-hook, callback and transaction contracts remain alongside independent access protections. The selected deferrals and future work are tracked in [#534](https://github.com/QRun-IO/qqq/issues/534). AWS SDK v1/v2 consolidation remains deferred (BREAK-04-05); existing SDK usage is unchanged in this release.

Additional known Medium/Low findings are deferred to later versions under the same impact-based policy:

- [#470](https://github.com/QRun-IO/qqq/issues/470): Investigate intermittent empty HTTP response in saved-report sample test.
- [#482](https://github.com/QRun-IO/qqq/issues/482): Report view customization is TABLE-only and occurs after output preparation.
- [#483](https://github.com/QRun-IO/qqq/issues/483): Cloned report views share mutable QReportField objects.
- [#484](https://github.com/QRun-IO/qqq/issues/484): Native XLSX pivots have source-range, cache XML and SUMMARY-source limitations.
- [#485](https://github.com/QRun-IO/qqq/issues/485): Validate missing or incomplete runtime report views before output.
- [#486](https://github.com/QRun-IO/qqq/issues/486): Summary subtotals can become detached from their detail groups.
- [#487](https://github.com/QRun-IO/qqq/issues/487): JSON report keys reuse another view label for the same field name.
- [#488](https://github.com/QRun-IO/qqq/issues/488): Export preparation mutates caller filters and discards query-only limits.
- [#489](https://github.com/QRun-IO/qqq/issues/489): Header-free LIST_OF_MAPS export fails in the test-only collector.
- [#490](https://github.com/QRun-IO/qqq/issues/490): Internal LIST_OF_MAPS format returns HTTP500 through file-report routes.
- [#491](https://github.com/QRun-IO/qqq/issues/491): Single-record pipe postprocessing cannot remove or expand results correctly.
- [#492](https://github.com/QRun-IO/qqq/issues/492): RecordPipe termination can accept or count writes after cancellation.
- [#494](https://github.com/QRun-IO/qqq/issues/494): Clarify core export authorization and private-field predicate policies.
- [#495](https://github.com/QRun-IO/qqq/issues/495): Hidden USER export columns remain in spreadsheet headers.
- [#496](https://github.com/QRun-IO/qqq/issues/496): Spreadsheet export preflight counts rows outside USER personalization.
- [#497](https://github.com/QRun-IO/qqq/issues/497): Define failure delivery for partially streamed direct HTTP reports.
- [#502](https://github.com/QRun-IO/qqq/issues/502): Scheduled execution failures are swallowed instead of reaching Quartz listeners.
- [#503](https://github.com/QRun-IO/qqq/issues/503): Scheduled report synchronization lacks scheduler selection and per-record failure feedback.
- [#504](https://github.com/QRun-IO/qqq/issues/504): Saved asset deletion leaves dependent shares and quick-view preferences.
- [#505](https://github.com/QRun-IO/qqq/issues/505): OAuth session validation throws for absent or malformed token state.
- [#511](https://github.com/QRun-IO/qqq/issues/511): Define aggregate private-operand policy without changing trusted-source behavior implicitly.
- [#512](https://github.com/QRun-IO/qqq/issues/512): Define stricter Aggregate descriptor validation separately from existing execution contracts.
- [#513](https://github.com/QRun-IO/qqq/issues/513): Get-to-Query conversion drops read-only routing hints.
- [#514](https://github.com/QRun-IO/qqq/issues/514): Aggregate table widget column identities collide for null and reserved text values.
- [#515](https://github.com/QRun-IO/qqq/issues/515): RDBMS Aggregate COUNT decodes some operands using their source type.
- [#516](https://github.com/QRun-IO/qqq/issues/516): RDBMS Query and Aggregate leave statements open on caller-owned connections.
- [#517](https://github.com/QRun-IO/qqq/issues/517): RDBMS Aggregate group-only null lists and typed ordering have compatibility gaps.
- [#518](https://github.com/QRun-IO/qqq/issues/518): Memory Aggregate applies Query windows before grouping and differs on empty scalar results.
- [#519](https://github.com/QRun-IO/qqq/issues/519): Memory Aggregate decimal and binary equality and AVG precision differ from native SQL.
- [#520](https://github.com/QRun-IO/qqq/issues/520): MongoDB Aggregate result conversion mishandles BSON numeric/binary/civil-time values and AVG defaults.
- [#521](https://github.com/QRun-IO/qqq/issues/521): MongoDB Aggregate ignores result limits and has incomplete group/aggregate ordering.
- [#522](https://github.com/QRun-IO/qqq/issues/522): MongoDB Aggregate does not cancel its timeout task on empty or failed execution.
- [#523](https://github.com/QRun-IO/qqq/issues/523): Query and Aggregate cancellation delegates lack explicit cross-thread publication.
- [#524](https://github.com/QRun-IO/qqq/issues/524): MongoDB Aggregate can ignore unsupported joins or use missing virtual computations.
- [#527](https://github.com/QRun-IO/qqq/issues/527): Sharing-enabled saved-view providers omit generic sharing metadata.
- [#528](https://github.com/QRun-IO/qqq/issues/528): Typed JSON literal-null values raise ClassCastException.
- [#529](https://github.com/QRun-IO/qqq/issues/529): Query skip-only windows are ignored and negative-window handling varies by provider.
- [#530](https://github.com/QRun-IO/qqq/issues/530): Mongo Query exposes BSON wrappers and host-dependent civil value conversions.
- [#531](https://github.com/QRun-IO/qqq/issues/531): RDBMS qualified virtual-only projections can omit the requested values.
- [#532](https://github.com/QRun-IO/qqq/issues/532): Unknown middleware routes can fall through to the automatic dashboard SPA.
- [#535](https://github.com/QRun-IO/qqq/issues/535): ChildTable.joinFieldName is unused during child join metadata production.
- [#536](https://github.com/QRun-IO/qqq/issues/536): Memory Query fails sorting a weekday virtual field containing null values.
- [#538](https://github.com/QRun-IO/qqq/issues/538): Next omits declared app and section icons from live v1 metadata.
- [#539](https://github.com/QRun-IO/qqq/issues/539): v1 metadata omits application branding, leaving Next with default identity.
- [#541](https://github.com/QRun-IO/qqq/issues/541): Next can show Resource not found after a successful record deletion.
- [#542](https://github.com/QRun-IO/qqq/issues/542): TableSync skip summaries reverse insert and update labels.
- [#543](https://github.com/QRun-IO/qqq/issues/543): Versioned process init and step advertise uploads but do not deliver files.
- [#544](https://github.com/QRun-IO/qqq/issues/544): Table PVS selected-value lookup ignores overrideIdField.
- [#545](https://github.com/QRun-IO/qqq/issues/545): CacheOf advertises unimplemented key modes and source-miss caching.
- [#546](https://github.com/QRun-IO/qqq/issues/546): Disabled capability flags do not reject direct table HTTP operations.
- [#548](https://github.com/QRun-IO/qqq/issues/548): CLI criteria truncate values containing spaces.

The remaining 48 source-stage coverage groups, the published-stage BOM evidence group ([#627](https://github.com/QRun-IO/qqq/issues/627)), and other future work are tracked in [#534](https://github.com/QRun-IO/qqq/issues/534). These gaps remain open; the selected release acceptance does not claim complete feature coverage.

### Migration

See [docs/migration/4.0.adoc](docs/migration/4.0.adoc) for step-by-step migration guidance
covering all four breaking-change categories.

## [0.40.0] - 2026-03-29

### Breaking Changes
- **TableBasedAuthenticationModule** - Removed SHA1 backward compatibility for password hashing. Only SHA256 format (`sha256:iterations:salt:hash`) is now supported. Users with legacy SHA1-hashed passwords must reset their passwords.

### Added
- **Field Functions** - Virtual computed fields with backend-specific implementations (core, RDBMS, PostgreSQL, MongoDB). Supports `StringLength`, `WeekdayOfDate`, and more.
- **OAuth2 externalBaseUrl** - Split internal/external URL deployments for Kubernetes environments where pods cannot reach LoadBalancer VIPs
- **Collapsible Elements** - New `Collapsible` metadata class applied to `QFieldSection` and `QWidgetMetaData`
- **SpotBugs + PMD** - Static analysis integrated into CI pipeline via `qqq-orb/static_analysis` job
- **Branding** - `accentColorLight` and `gravatarDefault` fields added to branding metadata
- **Virtual Fields as PVS** - Virtual fields supported in possible value sources and `TableMetaData` API
- **Join Validation** - `JoinGraph` tracks flipped joins, `matchesJoinPath` considers flipped joins for matching
- **Saved Views** - `QuerySavedViewProcess` single-view mode adds quick-view attributes

### Fixed
- **JoinsContext** - Clone incoming `QueryJoin` objects to prevent shared-state mutation; prevent double-flip of multi-hop security join metadata; exclude implicit security lock joins from join cross product
- **MemoryRecordStore** - Clear stale display values on queried records; add virtual fields after stripping unrecognized fields; use `JoinsContext` query joins for cross product
- **RDBMS** - Paginate over primary keys in `doDeleteList` to avoid oversized queries; fix param binding in set-operation queries with virtual fields; fix order-by for grouped fields with field functions
- **Joins** - Normalize self-joins correctly by comparing fields; flipped joins respect `joinOn` fields
- **TableMetaDataAction** - Exclude deeply-nested exposed joins from response
- **MetaData Production** - Add class name tie-breaking for stable producer ordering

### Changed
- **Theme Refactor** - `QThemeMetaData` moved from `qqq-backend-core` to `qqq-frontend-material-dashboard` (frontend-specific)
- **License** - Migrated from AGPL-3.0 to Apache-2.0

### Security
- **Jetty 11.0.26** - Upgraded from 11.0.25 to fix HTTP/2 vulnerability (HIGH)
- **WireMock 3.13.2** - Upgraded from 3.13.0 to fix commons-fileupload vulnerability (HIGH)
- **commons-lang 2.x removed** - Migrated to commons-lang3 3.20.0 (no fix available for 2.x MEDIUM CVE)
- **iq80 snappy excluded** - Excluded vulnerable snappy from checkstyle plugin dependencies (MEDIUM)
- **mysql-connector-j 8.4.0** - Migrated from deprecated mysql:mysql-connector-java 8.0.30 (HIGH)
- **protobuf-java 3.25.5** - Override to fix DoS vulnerability (HIGH)
- **PasswordHasher SHA1 removed** - Eliminated weak cryptographic algorithm (CodeQL alert)
- **RapiDoc XSS hardened** - Strengthened URL validation with origin checking

### Notes
- commons-lang3 alert dismissed - already at 3.20.0
- commons-beanutils alerts dismissed - already at fix version 1.11.0
- jetty-http alerts dismissed - requires Jetty 12.x (Javalin 7.x)

## [0.35.0] - 2025-12-28

### Changed

#### Platform
- **Java 21 LTS** - Migrated from Java 17 to Java 21 LTS

#### Dependencies - Major Updates
- **JUnit Jupiter** 5.8.1 → 6.0.1 (major version upgrade)
- **Checkstyle** 10.16.0 → 12.2.0 (major version upgrade)
- **Mockito** 5.14.2 → 5.21.0
- **ByteBuddy** 1.15.4 → 1.18.3

#### Dependencies - Build Plugins
- maven-compiler-plugin 3.10.1 → 3.14.1
- maven-surefire-plugin 3.5.3 → 3.5.4
- maven-jar-plugin 3.4.2 → 3.5.0
- central-publishing-maven-plugin 0.8.0 → 0.9.0

#### Dependencies - Runtime
- MongoDB Driver 5.5.1 → 5.6.2
- SQLite JDBC 3.47.1.0 → 3.51.1.0
- AWS SDK BOM 2.40.13 → 2.40.16
- AWS Lambda Java Core 1.2.3 → 1.4.0
- AWS Lambda Java Events 3.14.0 → 3.16.1
- AWS Lambda Runtime Interface Client 2.6.0 → 2.8.7
- Commons Validator 1.9.0 → 1.10.1
- Jakarta Mail 2.0.1 → 2.0.2
- Angus Activation 2.0.2 → 2.0.3
- Nashorn Core 15.6 → 15.7
- SLF4J API 2.0.16 → 2.0.17
- Kotlin Stdlib 2.2.21 → 2.3.0

#### Dependencies - Test
- H2 Database 2.2.220 → 2.4.240
- Unirest Java 3.13.12 → 3.14.5

### Added
- Enhanced documentation wiki with comprehensive guides
- Improved GitHub templates and contribution process
- Better cross-references between documentation pages
- Health check middleware module (qqq-middleware-health)

## [0.27.0] - 2024-01-XX

### Added
- Comprehensive documentation wiki
- Enhanced development workflow guides
- Improved testing and code review standards
- Better contribution guidelines and templates

### Changed
- Streamlined documentation for QQQ framework developers
- Improved cross-references between wiki pages
- Enhanced GitHub project structure and templates

## [0.26.1] - 2024-01-XX

### Fixed
- Various bug fixes and improvements
- Enhanced stability and performance

## [0.26.0] - 2024-01-XX

### Added
- Core QQQ framework capabilities
- Backend modules for RDBMS, filesystem, MongoDB, SQLite
- Middleware support for Javalin, PicoCLI, Lambda, Slack
- React dashboard framework with Material-UI
- Comprehensive testing and quality standards

### Changed
- Initial public release of QQQ framework
- Established development workflow and standards
- Created modular architecture foundation

---

## 📚 For Detailed Information

**📖 [Complete Documentation Wiki](https://github.com/Kingsrook/qqq/wiki)** - Start here for comprehensive guides

- **[🏠 Home](https://github.com/Kingsrook/qqq/wiki/Home)** - Project overview and quick start
- **[🚀 Release Flow](https://github.com/Kingsrook/qqq/wiki/Release-Flow)** - Detailed release process
- **[🏷️ Changelog & Tagging](https://github.com/Kingsrook/qqq/wiki/Changelog-and-Tagging)** - Commit conventions and release notes
- **[🔧 Developer Onboarding](https://github.com/Kingsrook/qqq/wiki/Developer-Onboarding)** - Setup and contribution guide

## 🔄 Version Compatibility

QQQ follows semantic versioning:
- **MAJOR** versions may contain breaking changes
- **MINOR** versions add new functionality (backward compatible)
- **PATCH** versions contain bug fixes (backward compatible)

For detailed compatibility information, see [Compatibility Matrix](https://github.com/Kingsrook/qqq/wiki/Compatibility-Matrix).

---

**Thank you for using QQQ!** 🚀
