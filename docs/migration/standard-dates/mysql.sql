-- QQQ core (qqq-backend-core, qqq-esb, qqq-middleware-api, qqq-backend-module-api): standard dates on core's tables, for MySQL 8.
--
-- RUN THIS BEFORE DEPLOYING THE RELEASE. The MySQL counterpart of postgresql.sql: read that file's header for
-- what happens to an application that runs this core without the columns, and for how names are derived.
--
-- Per table: add the columns, nullable and with no default; give them a default of the current time (so the
-- previous release, which never names them, keeps working during a rolling deployment); fill the rows that
-- have no value yet from the table's own time where it has one, otherwise with the time of the migration.
--
-- The backfills run under READ COMMITTED (set below, for this session). Under MySQL's default, REPEATABLE READ,
-- an open backfill UPDATE holds gap locks on the range it scans and every concurrent INSERT into the table (an
-- audit on every record change) waits for it and fails with "Lock wait timeout exceeded".
--
-- EACH UPDATE FILLS ONE RANGE OF IDS PER RUN: it is written for ids 1 to 100000 and touches only rows whose new
-- column is still NULL. The SELECT after it prints, for that table, how many rows still have no dates and the
-- id the next range starts at. rows_still_without_dates = 0 means the table is done. Otherwise run that UPDATE
-- again with "BETWEEN <next_range_starts_at> AND <next_range_starts_at + 99999>", and again, until the SELECT
-- prints 0. An UPDATE can be repeated or resumed at will. A second run of an ALTER ... ADD COLUMN stops with
-- "Duplicate column name": the column is there, continue with the next statement.
--
-- Type. TIMESTAMP(6): the dates QQQ stamps have microseconds. A plain TIMESTAMP keeps whole seconds and MySQL
-- rounds what it is given, so the modify date an insert returns would not be the stored one (an update that
-- carries it back as the record version is refused) and two writes within a second would share a version.
-- Each block names the table's existing date-time column: if it is a DATETIME, declare the new columns
-- DATETIME(6). An application that wants the new columns at the whole-second precision of its existing ones
-- writes TIMESTAMP at that statement and accepts both effects. On a large table, check the algorithm MySQL
-- chooses for the ALTER.
--
-- Skip the block of a table the application does not have.

SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;

-- -------------------------------------------------------------------------------------------------------------
-- Step 1 of 2. The audit tables (AuditsMetaDataProvider), on their own: commit this step before the next.
-- audit_table and audit_user already have both columns.
--
-- An application that refuses UPDATE on audit and audit_detail (a write-once, tamper-evident audit store, for
-- example with a BEFORE UPDATE guard) cannot run the two UPDATEs of this step, and where they run in one
-- transaction with the ALTERs the refusal rolls the ALTERs back too. Such an application runs, in place of this
-- whole step, only (and commits):
--    ALTER TABLE audit ADD COLUMN create_date TIMESTAMP(6) NULL DEFAULT CURRENT_TIMESTAMP(6), ADD COLUMN modify_date TIMESTAMP(6) NULL DEFAULT CURRENT_TIMESTAMP(6);
--    ALTER TABLE audit_detail ADD COLUMN create_date TIMESTAMP(6) NULL DEFAULT CURRENT_TIMESTAMP(6), ADD COLUMN modify_date TIMESTAMP(6) NULL DEFAULT CURRENT_TIMESTAMP(6);
-- Its existing rows then show the time of the migration in both columns (the default is kept once in the catalog;
-- no row is written). `timestamp` remains the time of each event.
-- -------------------------------------------------------------------------------------------------------------

-- audit: createDate, modifyDate. (Without derived names: table `audit`, columns `createDate`, `modifyDate`.)
-- An audit row is written once: both dates are when it was written. `timestamp` stays the time of the event.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of audit.`timestamp` (a DATETIME there: write DATETIME(6)).
ALTER TABLE audit ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE audit ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE audit SET create_date = COALESCE(create_date, `timestamp`, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, `timestamp`, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'audit' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM audit WHERE create_date IS NULL OR modify_date IS NULL;

-- audit_detail: createDate, modifyDate. (Without derived names: table `auditDetail`, columns `createDate`, `modifyDate`, and `auditId` for audit_id.)
-- A detail has no time of its own: it takes its audit's.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of audit.`timestamp` (a DATETIME there: write DATETIME(6)).
ALTER TABLE audit_detail ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE audit_detail ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE audit_detail SET create_date = COALESCE(create_date, (SELECT audit.`timestamp` FROM audit WHERE audit.id = audit_detail.audit_id), CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, (SELECT audit.`timestamp` FROM audit WHERE audit.id = audit_detail.audit_id), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'audit_detail' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM audit_detail WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- Step 2 of 2. Everything else.
--
-- Durable jobs (DurableJobsMetaDataProvider). jobs_job, jobs_chunk and jobs_effect already have both columns.
-- -------------------------------------------------------------------------------------------------------------

-- jobs_event: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
-- The jobs kernel's strict admission (transactionalAdmissionEnabled) accepts only a zone-less TIMESTAMP here.
-- Core's own PostgreSQL test schema declares the jobs tables' dates TIMESTAMPTZ; an application that did the same
-- (and does not use strict admission) keeps to that.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of jobs_event.create_date (a DATETIME there: write DATETIME(6)).
ALTER TABLE jobs_event ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE jobs_event ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE jobs_event SET modify_date = COALESCE(modify_date, create_date, CURRENT_TIMESTAMP(6)) WHERE (modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'jobs_event' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM jobs_event WHERE modify_date IS NULL;

-- jobs_row_error: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of jobs_row_error.create_date (a DATETIME there: write DATETIME(6)).
ALTER TABLE jobs_row_error ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE jobs_row_error ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE jobs_row_error SET modify_date = COALESCE(modify_date, create_date, CURRENT_TIMESTAMP(6)) WHERE (modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'jobs_row_error' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM jobs_row_error WHERE modify_date IS NULL;

-- jobs_upload: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of jobs_upload.create_date (a DATETIME there: write DATETIME(6)).
ALTER TABLE jobs_upload ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE jobs_upload ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE jobs_upload SET modify_date = COALESCE(modify_date, create_date, CURRENT_TIMESTAMP(6)) WHERE (modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'jobs_upload' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM jobs_upload WHERE modify_date IS NULL;

-- jobs_log: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `loggedAt`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of jobs_log.logged_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE jobs_log ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE jobs_log ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE jobs_log SET create_date = COALESCE(create_date, logged_at, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, logged_at, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'jobs_log' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM jobs_log WHERE create_date IS NULL OR modify_date IS NULL;

-- jobs_worker: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `startedAt`, `heartbeatAt`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of jobs_worker.started_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE jobs_worker ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE jobs_worker ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE jobs_worker SET create_date = COALESCE(create_date, started_at, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, COALESCE(heartbeat_at, started_at), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'jobs_worker' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM jobs_worker WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- Health (HealthMetaDataProvider). The provider names these columns itself: create_date and modify_date whether
-- or not the application derives names.
-- -------------------------------------------------------------------------------------------------------------

-- health_check: createDate, modifyDate.
-- A check has no creation time of its own: create_date is the migration's.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of health_check.last_run_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE health_check ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE health_check ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE health_check SET create_date = COALESCE(create_date, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, last_run_at, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'health_check' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM health_check WHERE create_date IS NULL OR modify_date IS NULL;

-- health_check_result: createDate, modifyDate.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of health_check_result.started_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE health_check_result ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE health_check_result ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE health_check_result SET create_date = COALESCE(create_date, started_at, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, COALESCE(finished_at, started_at), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'health_check_result' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM health_check_result WHERE create_date IS NULL OR modify_date IS NULL;

-- health_component: createDate, modifyDate.
-- A component has no creation time of its own: create_date is the migration's.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of health_component.updated_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE health_component ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE health_component ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE health_component SET create_date = COALESCE(create_date, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, updated_at, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'health_component' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM health_component WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- ESB (qqq-esb: EsbOutboxTable, EsbProcessedMessageTable). The tables name these columns themselves. The
-- PostgreSQL statements are Liquibase changesets in docs/esb/index.adoc.
-- -------------------------------------------------------------------------------------------------------------

-- esb_outbox: modifyDate.
-- Its createDate field is the existing created_at column, which is not renamed: there is no create_date to add.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of esb_outbox.created_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE esb_outbox ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE esb_outbox ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE esb_outbox SET modify_date = COALESCE(modify_date, COALESCE(sent_at, created_at), CURRENT_TIMESTAMP(6)) WHERE (modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'esb_outbox' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM esb_outbox WHERE modify_date IS NULL;

-- esb_processed_message: createDate, modifyDate.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of esb_processed_message.processed_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE esb_processed_message ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE esb_processed_message ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE esb_processed_message SET create_date = COALESCE(create_date, processed_at, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, processed_at, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'esb_processed_message' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM esb_processed_message WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- OAuth2 redirect state (RedirectStateMetaDataProducer; table redirectState).
-- -------------------------------------------------------------------------------------------------------------

-- redirect_state: modifyDate. (Without derived names: table `redirectState`, columns `modifyDate`, `createDate`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of redirect_state.create_date (a DATETIME there: write DATETIME(6)).
ALTER TABLE redirect_state ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE redirect_state ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE redirect_state SET modify_date = COALESCE(modify_date, create_date, CURRENT_TIMESTAMP(6)) WHERE (modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'redirect_state' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM redirect_state WHERE modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- Output deliveries (DeliveryMetaDataProvider). Only an application that defines them has these tables.
-- -------------------------------------------------------------------------------------------------------------

-- output_delivery: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `lastDeliveredAt`.)
-- A delivery choice has no creation time of its own: create_date is the migration's.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of output_delivery.last_delivered_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE output_delivery ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE output_delivery ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE output_delivery SET create_date = COALESCE(create_date, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, last_delivered_at, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'output_delivery' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM output_delivery WHERE create_date IS NULL OR modify_date IS NULL;

-- delivery_log: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `createdAt`, `deliveredAt`.)
-- Its createdAt field stays; the standard dates are added beside it.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of delivery_log.created_at (a DATETIME there: write DATETIME(6)).
ALTER TABLE delivery_log ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE delivery_log ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE delivery_log SET create_date = COALESCE(create_date, created_at, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, COALESCE(delivered_at, created_at), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'delivery_log' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM delivery_log WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- Query statistics (QueryStatMetaDataProvider). Only an application that defines them has these tables.
-- -------------------------------------------------------------------------------------------------------------

-- query_stat: createDate, modifyDate. (Without derived names: table `queryStat`, columns `createDate`, `modifyDate`, `startTimestamp`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of query_stat.start_timestamp (a DATETIME there: write DATETIME(6)).
ALTER TABLE query_stat ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE query_stat ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE query_stat SET create_date = COALESCE(create_date, start_timestamp, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, start_timestamp, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'query_stat' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM query_stat WHERE create_date IS NULL OR modify_date IS NULL;

-- query_stat_join_table: createDate, modifyDate. (Without derived names: table `queryStatJoinTable`, columns `createDate`, `modifyDate`, `queryStatId`.)
-- A child row takes its query statistic's time.
-- Type: TIMESTAMP(6), microseconds, whatever the precision of query_stat.start_timestamp (a DATETIME there: write DATETIME(6)).
ALTER TABLE query_stat_join_table ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE query_stat_join_table ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE query_stat_join_table SET create_date = COALESCE(create_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_join_table.query_stat_id), CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_join_table.query_stat_id), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'query_stat_join_table' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM query_stat_join_table WHERE create_date IS NULL OR modify_date IS NULL;

-- query_stat_criteria_field: createDate, modifyDate. (Without derived names: table `queryStatCriteriaField`, columns `createDate`, `modifyDate`, `queryStatId`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of query_stat.start_timestamp (a DATETIME there: write DATETIME(6)).
ALTER TABLE query_stat_criteria_field ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE query_stat_criteria_field ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE query_stat_criteria_field SET create_date = COALESCE(create_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_criteria_field.query_stat_id), CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_criteria_field.query_stat_id), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'query_stat_criteria_field' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM query_stat_criteria_field WHERE create_date IS NULL OR modify_date IS NULL;

-- query_stat_order_by_field: createDate, modifyDate. (Without derived names: table `queryStatOrderByField`, columns `createDate`, `modifyDate`, `queryStatId`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of query_stat.start_timestamp (a DATETIME there: write DATETIME(6)).
ALTER TABLE query_stat_order_by_field ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE query_stat_order_by_field ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE query_stat_order_by_field SET create_date = COALESCE(create_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_order_by_field.query_stat_id), CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, (SELECT query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_order_by_field.query_stat_id), CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'query_stat_order_by_field' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM query_stat_order_by_field WHERE create_date IS NULL OR modify_date IS NULL;

-- -------------------------------------------------------------------------------------------------------------
-- API logs (qqq-middleware-api: ApiInstanceMetaDataProvider; qqq-backend-module-api:
-- OutboundAPILogMetaDataProvider). Only an application that defines them has these tables. api_log_user already
-- has both columns.
-- -------------------------------------------------------------------------------------------------------------

-- api_log: createDate, modifyDate. (Without derived names: table `apiLog`, columns `createDate`, `modifyDate`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of api_log.`timestamp` (a DATETIME there: write DATETIME(6)).
ALTER TABLE api_log ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE api_log ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE api_log SET create_date = COALESCE(create_date, `timestamp`, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, `timestamp`, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'api_log' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM api_log WHERE create_date IS NULL OR modify_date IS NULL;

-- outbound_api_log: createDate, modifyDate. (Without derived names: table `outboundApiLog`, columns `createDate`, `modifyDate`.)
-- Type: TIMESTAMP(6), microseconds, whatever the precision of outbound_api_log.`timestamp` (a DATETIME there: write DATETIME(6)).
ALTER TABLE outbound_api_log ADD COLUMN create_date TIMESTAMP(6) NULL, ADD COLUMN modify_date TIMESTAMP(6) NULL;
ALTER TABLE outbound_api_log ALTER COLUMN create_date SET DEFAULT (CURRENT_TIMESTAMP(6)), ALTER COLUMN modify_date SET DEFAULT (CURRENT_TIMESTAMP(6));
UPDATE outbound_api_log SET create_date = COALESCE(create_date, `timestamp`, CURRENT_TIMESTAMP(6)), modify_date = COALESCE(modify_date, `timestamp`, CURRENT_TIMESTAMP(6)) WHERE (create_date IS NULL OR modify_date IS NULL) AND id BETWEEN 1 AND 100000;
SELECT 'outbound_api_log' AS table_checked, COUNT(*) AS rows_still_without_dates, MIN(id) AS next_range_starts_at FROM outbound_api_log WHERE create_date IS NULL OR modify_date IS NULL;
