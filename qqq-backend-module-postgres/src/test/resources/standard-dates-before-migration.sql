--
-- QQQ - Low-code Application Framework for Engineers.
-- Copyright (C) 2021-2026.  Kingsrook, LLC
-- 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
-- contact@kingsrook.com
-- https://github.com/Kingsrook/
--
-- Licensed under the Apache License, Version 2.0 (the "License");
-- you may not use this file except in compliance with the License.
-- You may obtain a copy of the License at
--
--     https://www.apache.org/licenses/LICENSE-2.0
--
-- Unless required by applicable law or agreed to in writing, software
-- distributed under the License is distributed on an "AS IS" BASIS,
-- WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
-- See the License for the specific language governing permissions and
-- limitations under the License.
--

-- The tables QQQ core gained standard date columns on, as they were before (docs/migration/standard-dates), with rows.
DROP TABLE IF EXISTS audit_detail CASCADE;
DROP TABLE IF EXISTS audit CASCADE;
DROP TABLE IF EXISTS jobs_event CASCADE;
DROP TABLE IF EXISTS jobs_row_error CASCADE;
DROP TABLE IF EXISTS jobs_upload CASCADE;
DROP TABLE IF EXISTS jobs_log CASCADE;
DROP TABLE IF EXISTS jobs_worker CASCADE;
DROP TABLE IF EXISTS health_check CASCADE;
DROP TABLE IF EXISTS health_check_result CASCADE;
DROP TABLE IF EXISTS health_component CASCADE;
DROP TABLE IF EXISTS esb_outbox CASCADE;
DROP TABLE IF EXISTS esb_processed_message CASCADE;
DROP TABLE IF EXISTS redirect_state CASCADE;
DROP TABLE IF EXISTS output_delivery CASCADE;
DROP TABLE IF EXISTS delivery_log CASCADE;
DROP TABLE IF EXISTS query_stat_join_table CASCADE;
DROP TABLE IF EXISTS query_stat_criteria_field CASCADE;
DROP TABLE IF EXISTS query_stat_order_by_field CASCADE;
DROP TABLE IF EXISTS query_stat CASCADE;
DROP TABLE IF EXISTS api_log CASCADE;
DROP TABLE IF EXISTS outbound_api_log CASCADE;
CREATE TABLE audit (id BIGSERIAL PRIMARY KEY, audit_table_id INTEGER, audit_user_id INTEGER, record_id VARCHAR(250), message VARCHAR(250), "timestamp" TIMESTAMP);
CREATE TABLE audit_detail (id BIGSERIAL PRIMARY KEY, audit_id BIGINT, message VARCHAR(250), field_name VARCHAR(100), old_value VARCHAR(250), new_value VARCHAR(250));
CREATE TABLE jobs_event (id SERIAL PRIMARY KEY, job_id INTEGER, type VARCHAR(30), create_date TIMESTAMP);
CREATE TABLE jobs_row_error (id SERIAL PRIMARY KEY, job_id INTEGER, create_date TIMESTAMP);
CREATE TABLE jobs_upload (id SERIAL PRIMARY KEY, ref VARCHAR(100), create_date TIMESTAMP);
CREATE TABLE jobs_log (id BIGSERIAL PRIMARY KEY, job_id INTEGER, logged_at TIMESTAMP NOT NULL, message VARCHAR(1000));
CREATE TABLE jobs_worker (id SERIAL PRIMARY KEY, pod_id VARCHAR(250), started_at TIMESTAMP, heartbeat_at TIMESTAMP);
CREATE TABLE health_check (id SERIAL PRIMARY KEY, name VARCHAR(255), last_run_at TIMESTAMP);
CREATE TABLE health_check_result (id SERIAL PRIMARY KEY, health_check_id INTEGER, started_at TIMESTAMP, finished_at TIMESTAMP);
CREATE TABLE health_component (id SERIAL PRIMARY KEY, name VARCHAR(255), updated_at TIMESTAMP);
CREATE TABLE esb_outbox (id BIGSERIAL PRIMARY KEY, uuid VARCHAR(36), created_at TIMESTAMP NOT NULL DEFAULT now(), sent_at TIMESTAMP);
CREATE TABLE esb_processed_message (id BIGSERIAL PRIMARY KEY, trigger_name VARCHAR(250), message_id VARCHAR(250), processed_at TIMESTAMP NOT NULL DEFAULT now());
CREATE TABLE redirect_state (id SERIAL PRIMARY KEY, state VARCHAR(45), create_date TIMESTAMP);
CREATE TABLE output_delivery (id SERIAL PRIMARY KEY, owner_user_id VARCHAR(100), last_delivered_at TIMESTAMP);
CREATE TABLE delivery_log (id SERIAL PRIMARY KEY, owner_user_id VARCHAR(100), created_at TIMESTAMP, delivered_at TIMESTAMP);
CREATE TABLE query_stat (id SERIAL PRIMARY KEY, start_timestamp TIMESTAMP);
CREATE TABLE query_stat_join_table (id SERIAL PRIMARY KEY, query_stat_id INTEGER);
CREATE TABLE query_stat_criteria_field (id SERIAL PRIMARY KEY, query_stat_id INTEGER);
CREATE TABLE query_stat_order_by_field (id SERIAL PRIMARY KEY, query_stat_id INTEGER);
CREATE TABLE api_log (id SERIAL PRIMARY KEY, "timestamp" TIMESTAMP);
CREATE TABLE outbound_api_log (id SERIAL PRIMARY KEY, "timestamp" TIMESTAMP);

INSERT INTO audit (audit_table_id, record_id, message, "timestamp") SELECT 1, g::text, 'm', TIMESTAMP '2026-01-01 00:00:00' + (g || ' minutes')::interval FROM generate_series(1, 1000) g;
INSERT INTO audit_detail (audit_id, message) SELECT (g % 1000) + 1, 'd' FROM generate_series(1, 3000) g;
INSERT INTO jobs_event (job_id, type, create_date) VALUES (1, 'LAUNCHED', '2026-02-01 10:00:00'), (1, 'COMPLETED', NULL);
INSERT INTO jobs_row_error (job_id, create_date) VALUES (1, '2026-02-01 10:00:00');
INSERT INTO jobs_upload (ref, create_date) VALUES ('r', '2026-02-01 10:00:00');
INSERT INTO jobs_log (job_id, logged_at, message) VALUES (1, '2026-02-01 10:00:01', 'line');
INSERT INTO jobs_worker (pod_id, started_at, heartbeat_at) VALUES ('a', '2026-02-01 09:00:00', '2026-02-01 10:30:00'), ('b', NULL, NULL);
INSERT INTO health_check (name, last_run_at) VALUES ('c1', '2026-02-01 11:00:00'), ('c2', NULL);
INSERT INTO health_check_result (health_check_id, started_at, finished_at) VALUES (1, '2026-02-01 11:00:00', '2026-02-01 11:00:02'), (1, '2026-02-01 11:01:00', NULL);
INSERT INTO health_component (name, updated_at) VALUES ('core', '2026-02-01 11:00:02');
INSERT INTO esb_outbox (uuid, created_at, sent_at) VALUES ('u1', '2026-02-01 12:00:00', '2026-02-01 12:00:05'), ('u2', '2026-02-01 12:01:00', NULL);
INSERT INTO esb_processed_message (trigger_name, message_id, processed_at) VALUES ('t', 'm1', '2026-02-01 12:00:06');
INSERT INTO redirect_state (state, create_date) VALUES ('s', '2026-02-01 13:00:00');
INSERT INTO output_delivery (owner_user_id, last_delivered_at) VALUES ('u', '2026-02-01 14:00:00'), ('u', NULL);
INSERT INTO delivery_log (owner_user_id, created_at, delivered_at) VALUES ('u', '2026-02-01 14:00:00', '2026-02-01 14:00:03');
INSERT INTO query_stat (start_timestamp) VALUES ('2026-02-01 15:00:00');
INSERT INTO query_stat_join_table (query_stat_id) VALUES (1);
INSERT INTO query_stat_criteria_field (query_stat_id) VALUES (1);
INSERT INTO query_stat_order_by_field (query_stat_id) VALUES (1);
INSERT INTO api_log ("timestamp") VALUES ('2026-02-01 16:00:00');
INSERT INTO outbound_api_log ("timestamp") VALUES ('2026-02-01 16:00:01');
