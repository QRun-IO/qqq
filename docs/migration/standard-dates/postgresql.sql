-- QQQ core (qqq-backend-core, qqq-esb, qqq-middleware-api, qqq-backend-module-api): standard dates on core's tables, for PostgreSQL.
--
-- RUN THIS BEFORE DEPLOYING THE RELEASE. Core reads and writes every field of a table it declares, so once an
-- application runs this core, a table without its new column fails every read and write of that table (audits on
-- every audited record change, the jobs kernel, the health runner, ...).
--
-- What it does: adds create_date and/or modify_date to each table below and gives existing rows a value.
--   * The columns are nullable with a default, so the PREVIOUS release keeps working against the same database
--     while a rolling deployment finishes (rows it inserts get the default; it never names the new columns).
--   * PostgreSQL 11 and later add a column with a non-volatile default (now() is STABLE) without rewriting the
--     table: the ALTER is a catalog change behind a brief ACCESS EXCLUSIVE lock.
--   * The UPDATE that follows gives existing rows the table's own time where it has one. It takes row locks only,
--     but it writes every row: on a very large table (audit, audit_detail, jobs_log, query statistics, API logs)
--     run it in primary-key ranges (add "AND id BETWEEN :from AND :to"), or leave it out - rows then keep the time
--     of the migration.
--
-- Names. Tables and columns are written as an application gets them when it derives snake_case names from
-- QQQ's table and field names (auditDetail -> audit_detail, createDate -> create_date). An application that
-- does not derive names uses the field names as column names; each block says so in a comment. An application
-- that gave a table another name (a prefix, for example) uses its own name.
--
-- Type. TIMESTAMP (without time zone) holding UTC, which is what the jobs kernel's strict admission requires of
-- the jobs tables and what the ESB tables already use; the default is therefore (now() AT TIME ZONE 'UTC').
-- If a table's other date-time columns are TIMESTAMPTZ, declare the new columns TIMESTAMPTZ DEFAULT now()
-- instead (not on the jobs tables under strict admission). Keep a new column the same type as the column its
-- value is copied from, so that the copy below is exact.
--
-- Run each block once (a second run fails on the ALTER, before it could overwrite newer values). Skip the block
-- of a table the application does not have.

-- ---------------------------------------------------------------------------------------------------------------
-- Audits (AuditsMetaDataProvider). audit_table and audit_user already have both columns.
-- ---------------------------------------------------------------------------------------------------------------

-- audit: createDate, modifyDate. (Without derived names: table "audit", columns "createDate", "modifyDate".)
-- An audit row is written once; both dates are the time it was written. "timestamp" stays the time of the event.
ALTER TABLE audit ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE audit ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE audit SET create_date = "timestamp", modify_date = "timestamp" WHERE "timestamp" IS NOT NULL;

-- audit_detail: createDate, modifyDate. (Without derived names: table "auditDetail", columns "createDate",
-- "modifyDate", and "auditId" for audit_id.) A detail has no time of its own: it takes its audit's.
ALTER TABLE audit_detail ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE audit_detail ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE audit_detail SET create_date = audit."timestamp", modify_date = audit."timestamp" FROM audit WHERE audit.id = audit_detail.audit_id AND audit."timestamp" IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Durable jobs (DurableJobsMetaDataProvider). jobs_job, jobs_chunk and jobs_effect already have both columns.
-- Under strict admission (transactionalAdmissionEnabled) jobs_event.modify_date must be TIMESTAMP, as here.
-- ---------------------------------------------------------------------------------------------------------------

-- jobs_event: modifyDate. (Without derived names: columns "modifyDate", "createDate".)
ALTER TABLE jobs_event ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE jobs_event SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_row_error: modifyDate. (Without derived names: columns "modifyDate", "createDate".)
ALTER TABLE jobs_row_error ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE jobs_row_error SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_upload: modifyDate. (Without derived names: columns "modifyDate", "createDate".)
ALTER TABLE jobs_upload ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE jobs_upload SET modify_date = create_date WHERE create_date IS NOT NULL;

-- jobs_log: createDate, modifyDate. (Without derived names: columns "createDate", "modifyDate", "loggedAt".)
ALTER TABLE jobs_log ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE jobs_log ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE jobs_log SET create_date = logged_at, modify_date = logged_at WHERE logged_at IS NOT NULL;

-- jobs_worker: createDate, modifyDate. (Without derived names: columns "createDate", "modifyDate", "startedAt",
-- "heartbeatAt".)
ALTER TABLE jobs_worker ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE jobs_worker ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE jobs_worker SET create_date = COALESCE(started_at, create_date), modify_date = COALESCE(heartbeat_at, started_at, modify_date);

-- ---------------------------------------------------------------------------------------------------------------
-- Health (HealthMetaDataProvider). The provider names these columns itself: create_date and modify_date whether
-- or not the application derives names.
-- ---------------------------------------------------------------------------------------------------------------

-- health_check: createDate, modifyDate. A check has no creation time of its own: create_date is the migration's.
ALTER TABLE health_check ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE health_check ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE health_check SET modify_date = last_run_at WHERE last_run_at IS NOT NULL;

-- health_check_result: createDate, modifyDate.
ALTER TABLE health_check_result ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE health_check_result ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE health_check_result SET create_date = started_at, modify_date = COALESCE(finished_at, started_at) WHERE started_at IS NOT NULL;

-- health_component: createDate, modifyDate. A component has no creation time of its own: create_date is the
-- migration's.
ALTER TABLE health_component ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE health_component ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE health_component SET modify_date = updated_at WHERE updated_at IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- ESB (qqq-esb: EsbOutboxTable, EsbProcessedMessageTable). The tables name these columns themselves. The same
-- statements are Liquibase changesets qqq:esb-outbox-2 and qqq:esb-processed-message-2 in docs/esb/index.adoc.
-- ---------------------------------------------------------------------------------------------------------------

-- esb_outbox: modifyDate. Its createDate field is the existing created_at column, which is not renamed: there is
-- no create_date column to add.
ALTER TABLE esb_outbox ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE esb_outbox SET modify_date = COALESCE(sent_at, created_at);

-- esb_processed_message: createDate, modifyDate.
ALTER TABLE esb_processed_message ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE esb_processed_message ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE esb_processed_message SET create_date = processed_at, modify_date = processed_at;

-- ---------------------------------------------------------------------------------------------------------------
-- OAuth2 redirect state (RedirectStateMetaDataProducer; table redirectState).
-- ---------------------------------------------------------------------------------------------------------------

-- redirect_state: modifyDate. (Without derived names: table "redirectState", columns "modifyDate", "createDate".)
ALTER TABLE redirect_state ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE redirect_state SET modify_date = create_date WHERE create_date IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Output deliveries (DeliveryMetaDataProvider). Only an application that defines them has these tables.
-- ---------------------------------------------------------------------------------------------------------------

-- output_delivery: createDate, modifyDate. (Without derived names: columns "createDate", "modifyDate",
-- "lastDeliveredAt".) A delivery choice has no creation time of its own: create_date is the migration's.
ALTER TABLE output_delivery ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE output_delivery ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE output_delivery SET modify_date = last_delivered_at WHERE last_delivered_at IS NOT NULL;

-- delivery_log: createDate, modifyDate. (Without derived names: columns "createDate", "modifyDate", "createdAt",
-- "deliveredAt".) Its createdAt field stays; the standard dates are added beside it.
ALTER TABLE delivery_log ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE delivery_log ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE delivery_log SET create_date = created_at, modify_date = COALESCE(delivered_at, created_at) WHERE created_at IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- Query statistics (QueryStatMetaDataProvider). Only an application that defines them has these tables.
-- ---------------------------------------------------------------------------------------------------------------

-- query_stat: createDate, modifyDate. (Without derived names: table "queryStat", columns "createDate",
-- "modifyDate", "startTimestamp".)
ALTER TABLE query_stat ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE query_stat ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE query_stat SET create_date = start_timestamp, modify_date = start_timestamp WHERE start_timestamp IS NOT NULL;

-- query_stat_join_table: createDate, modifyDate. (Without derived names: table "queryStatJoinTable", columns
-- "createDate", "modifyDate", "queryStatId".) A child row takes its query statistic's time.
ALTER TABLE query_stat_join_table ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE query_stat_join_table ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE query_stat_join_table SET create_date = query_stat.start_timestamp, modify_date = query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_join_table.query_stat_id AND query_stat.start_timestamp IS NOT NULL;

-- query_stat_criteria_field: createDate, modifyDate. (Without derived names: table "queryStatCriteriaField",
-- columns "createDate", "modifyDate", "queryStatId".)
ALTER TABLE query_stat_criteria_field ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE query_stat_criteria_field ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE query_stat_criteria_field SET create_date = query_stat.start_timestamp, modify_date = query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_criteria_field.query_stat_id AND query_stat.start_timestamp IS NOT NULL;

-- query_stat_order_by_field: createDate, modifyDate. (Without derived names: table "queryStatOrderByField",
-- columns "createDate", "modifyDate", "queryStatId".)
ALTER TABLE query_stat_order_by_field ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE query_stat_order_by_field ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE query_stat_order_by_field SET create_date = query_stat.start_timestamp, modify_date = query_stat.start_timestamp FROM query_stat WHERE query_stat.id = query_stat_order_by_field.query_stat_id AND query_stat.start_timestamp IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------
-- API logs (qqq-middleware-api: ApiInstanceMetaDataProvider; qqq-backend-module-api:
-- OutboundAPILogMetaDataProvider). Only an application that defines them has these tables. api_log_user already
-- has both columns.
-- ---------------------------------------------------------------------------------------------------------------

-- api_log: createDate, modifyDate. (Without derived names: table "apiLog", columns "createDate", "modifyDate".)
ALTER TABLE api_log ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE api_log ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE api_log SET create_date = "timestamp", modify_date = "timestamp" WHERE "timestamp" IS NOT NULL;

-- outbound_api_log: createDate, modifyDate. (Without derived names: table "outboundApiLog", columns "createDate",
-- "modifyDate".)
ALTER TABLE outbound_api_log ADD COLUMN create_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
ALTER TABLE outbound_api_log ADD COLUMN modify_date TIMESTAMP DEFAULT (now() AT TIME ZONE 'UTC');
UPDATE outbound_api_log SET create_date = "timestamp", modify_date = "timestamp" WHERE "timestamp" IS NOT NULL;
