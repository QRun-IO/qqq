-- QQQ core (qqq-backend-core, qqq-esb, qqq-middleware-api, qqq-backend-module-api): standard dates on core's tables, for MySQL 8.
--
-- RUN THIS BEFORE DEPLOYING THE RELEASE. Core reads and writes every field of a table it declares, so once an
-- application runs this core, a table without its new column fails every read and write of that table.
--
-- The MySQL counterpart of postgresql.sql (read its header for what each block does and how names are derived).
--   * The columns are nullable with a default of the current time, so the previous release keeps working against
--     the same database while a rolling deployment finishes.
--   * TIMESTAMP is the type core's own MySQL tests use for a DATE_TIME field; if a table's other date-time
--     columns are DATETIME (or carry a precision, TIMESTAMP(6)), declare the new columns the same way.
--   * On a large table, check the algorithm MySQL chooses for the ALTER (ALGORITHM=INSTANT where your version
--     allows it for this column) and run the UPDATE in primary-key ranges.
--
-- Run each block once. Skip the block of a table the application does not have.

-- ---------------------------------------------------------------------------------------------------------------
-- Audits (AuditsMetaDataProvider). audit_table and audit_user already have both columns.
-- ---------------------------------------------------------------------------------------------------------------

-- audit: createDate, modifyDate. (Without derived names: table `audit`, columns `createDate", `modifyDate`.)
-- An audit row is written once; both dates are the time it was written. `timestamp` stays the time of the event.
ALTER TABLE audit ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE audit ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE audit SET create_date = `timestamp`, modify_date = `timestamp` WHERE `timestamp` IS NOT NULL;

-- audit_detail: createDate, modifyDate. (Without derived names: table `auditDetail`, columns `createDate",
-- `modifyDate`, and `auditId` for audit_id.) A detail has no time of its own: it takes its audit's.
ALTER TABLE audit_detail ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE audit_detail ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE audit_detail JOIN audit ON audit.id = audit_detail.audit_id SET audit_detail.create_date = audit.`timestamp`, audit_detail.modify_date = audit.`timestamp` WHERE audit.`timestamp` IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Durable jobs (DurableJobsMetaDataProvider). jobs_job, jobs_chunk and jobs_effect already have both columns.
-- Under strict admission (transactionalAdmissionEnabled) jobs_event.modify_date must be TIMESTAMP, as here.
-- ---------------------------------------------------------------------------------------------------------------

-- jobs_event: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
ALTER TABLE jobs_event ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE jobs_event SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_row_error: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
ALTER TABLE jobs_row_error ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE jobs_row_error SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_upload: modifyDate. (Without derived names: columns `modifyDate`, `createDate`.)
ALTER TABLE jobs_upload ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE jobs_upload SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_log: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `loggedAt`.)
ALTER TABLE jobs_log ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE jobs_log ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE jobs_log SET create_date = logged_at, modify_date = logged_at WHERE logged_at IS NOT NULL;

-- jobs_worker: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `startedAt`,
-- `heartbeatAt`.)
ALTER TABLE jobs_worker ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE jobs_worker ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE jobs_worker SET create_date = COALESCE(started_at, create_date), modify_date = COALESCE(heartbeat_at, started_at, modify_date);

-- ---------------------------------------------------------------------------------------------------------------
-- Health (HealthMetaDataProvider). The provider names these columns itself: create_date and modify_date whether
-- or not the application derives names.
-- ---------------------------------------------------------------------------------------------------------------

-- health_check: createDate, modifyDate. A check has no creation time of its own: create_date is the migration's.
ALTER TABLE health_check ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE health_check ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE health_check SET modify_date = last_run_at WHERE last_run_at IS NOT NULL;

-- health_check_result: createDate, modifyDate.
ALTER TABLE health_check_result ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE health_check_result ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE health_check_result SET create_date = started_at, modify_date = COALESCE(finished_at, started_at) WHERE started_at IS NOT NULL;

-- health_component: createDate, modifyDate. A component has no creation time of its own: create_date is the
-- migration's.
ALTER TABLE health_component ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE health_component ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE health_component SET modify_date = updated_at WHERE updated_at IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- ESB (qqq-esb: EsbOutboxTable, EsbProcessedMessageTable). The tables name these columns themselves. The
-- PostgreSQL statements are Liquibase changesets in docs/esb/index.adoc.
-- ---------------------------------------------------------------------------------------------------------------

-- esb_outbox: modifyDate. Its createDate field is the existing created_at column, which is not renamed: there is
-- no create_date column to add.
ALTER TABLE esb_outbox ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE esb_outbox SET modify_date = COALESCE(sent_at, created_at);

-- esb_processed_message: createDate, modifyDate.
ALTER TABLE esb_processed_message ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE esb_processed_message ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE esb_processed_message SET create_date = processed_at, modify_date = processed_at;

-- ---------------------------------------------------------------------------------------------------------------
-- OAuth2 redirect state (RedirectStateMetaDataProducer; table redirectState).
-- ---------------------------------------------------------------------------------------------------------------

-- redirect_state: modifyDate. (Without derived names: table `redirectState`, columns `modifyDate", `createDate`.)
ALTER TABLE redirect_state ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE redirect_state SET modify_date = create_date WHERE create_date IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Output deliveries (DeliveryMetaDataProvider). Only an application that defines them has these tables.
-- ---------------------------------------------------------------------------------------------------------------

-- output_delivery: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`,
-- `lastDeliveredAt`.) A delivery choice has no creation time of its own: create_date is the migration's.
ALTER TABLE output_delivery ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE output_delivery ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE output_delivery SET modify_date = last_delivered_at WHERE last_delivered_at IS NOT NULL;

-- delivery_log: createDate, modifyDate. (Without derived names: columns `createDate`, `modifyDate`, `createdAt`,
-- `deliveredAt`.) Its createdAt field stays; the standard dates are added beside it.
ALTER TABLE delivery_log ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE delivery_log ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE delivery_log SET create_date = created_at, modify_date = COALESCE(delivered_at, created_at) WHERE created_at IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Query statistics (QueryStatMetaDataProvider). Only an application that defines them has these tables.
-- ---------------------------------------------------------------------------------------------------------------

-- query_stat: createDate, modifyDate. (Without derived names: table `queryStat`, columns `createDate",
-- `modifyDate`, `startTimestamp`.)
ALTER TABLE query_stat ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE query_stat ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE query_stat SET create_date = start_timestamp, modify_date = start_timestamp WHERE start_timestamp IS NOT NULL;

-- query_stat_join_table: createDate, modifyDate. (Without derived names: table `queryStatJoinTable", columns
-- `createDate`, `modifyDate`, `queryStatId`.) A child row takes its query statistic's time.
ALTER TABLE query_stat_join_table ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE query_stat_join_table ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE query_stat_join_table JOIN query_stat ON query_stat.id = query_stat_join_table.query_stat_id SET query_stat_join_table.create_date = query_stat.start_timestamp, query_stat_join_table.modify_date = query_stat.start_timestamp WHERE query_stat.start_timestamp IS NOT NULL;

-- query_stat_criteria_field: createDate, modifyDate. (Without derived names: table `queryStatCriteriaField",
-- columns `createDate`, `modifyDate`, `queryStatId`.)
ALTER TABLE query_stat_criteria_field ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE query_stat_criteria_field ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE query_stat_criteria_field JOIN query_stat ON query_stat.id = query_stat_criteria_field.query_stat_id SET query_stat_criteria_field.create_date = query_stat.start_timestamp, query_stat_criteria_field.modify_date = query_stat.start_timestamp WHERE query_stat.start_timestamp IS NOT NULL;

-- query_stat_order_by_field: createDate, modifyDate. (Without derived names: table `queryStatOrderByField",
-- columns `createDate`, `modifyDate`, `queryStatId`.)
ALTER TABLE query_stat_order_by_field ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE query_stat_order_by_field ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE query_stat_order_by_field JOIN query_stat ON query_stat.id = query_stat_order_by_field.query_stat_id SET query_stat_order_by_field.create_date = query_stat.start_timestamp, query_stat_order_by_field.modify_date = query_stat.start_timestamp WHERE query_stat.start_timestamp IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- API logs (qqq-middleware-api: ApiInstanceMetaDataProvider; qqq-backend-module-api:
-- OutboundAPILogMetaDataProvider). Only an application that defines them has these tables. api_log_user already
-- has both columns.
-- ---------------------------------------------------------------------------------------------------------------

-- api_log: createDate, modifyDate. (Without derived names: table `apiLog`, columns `createDate", `modifyDate`.)
ALTER TABLE api_log ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE api_log ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE api_log SET create_date = `timestamp`, modify_date = `timestamp` WHERE `timestamp` IS NOT NULL;

-- outbound_api_log: createDate, modifyDate. (Without derived names: table `outboundApiLog`, columns `createDate",
-- `modifyDate`.)
ALTER TABLE outbound_api_log ADD COLUMN create_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE outbound_api_log ADD COLUMN modify_date TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE outbound_api_log SET create_date = `timestamp`, modify_date = `timestamp` WHERE `timestamp` IS NOT NULL;
