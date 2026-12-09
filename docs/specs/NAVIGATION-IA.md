# Great-by-Default Navigation Information Architecture: Design Spec

Status: **Approved & Implementing** · drafted 2026-12-06 · Author: James Maes
Targets: QQQ 4.3.x core (`qqq-backend-core`, `qqq-middleware-javalin`, `qqq-middleware-health`), `qqq-cli` TUI (`packages/core`, `packages/tui`), and QBit app catalogs (`qbit-oms`, `qbit-wms`).

> Owner, 2026-12-06: "all nav menus should be 100% well designed with information architecture and UI UX.
> this is just random with too many options and no org and no ability to find anything etc. ... we need a
> set of rules and system that makes these navigations great by default instead of terrible by default."

## 0. Problem Statement

Today, every QQQ application that installs multiple QBits (OMS, WMS, Billing, CMS, Security, Operations) inherits a sidebar that is **bad by default**:

1. **Flat dumping of every table and process.** QBit app catalogs dump 40–100+ items into a single app (`omsOperations`: 60 items, `wmsOperations`: 109 items), mixing day-to-day operational tables with `*_line` composition child tables, read-only history logs, lookup/config tables, record-bound row actions, and scheduled cron jobs.
2. **No automatic domain grouping.** Each QBit registers one or more top-level apps with no shared taxonomy, forcing every consuming application to hand-write a custom `AppsProducer` just to get a coherent top-level navigation tree.
3. **Web UI vs. TUI rendering mismatch.** `qqq-frontend-next` honors `QAppSection` (`PRIMARY`, `HISTORY`, `SETTINGS`, `GROUP`) and `collapsedByDefault`, whereas `qqq-cli`'s TUI sidebar flattens `appTree` children directly and ignores `sections`, turning every organized app back into an uncollapsible wall of items.
4. **Long labels get truncated in narrow sidebars.** Labels such as `Omnichannel Order Management`, `Customer Service and Returns`, or `Woodshop Material Transactions` truncate awkwardly in 28–36 char web and terminal sidebars.
5. **No automated guardrail against nav regressions.** Adding a new table, process, or QBit silently bloats the sidebar with no CI check catching budget violations.
6. **Central System Health requires manual boilerplate.** Even when an app extends `HealthMetaDataProducer` and already has an RDBMS backend, `HealthMonitoringMetaData` and `HealthMetaDataProvider` are not wired by default, causing deployments to ship without the `System Health` operational dashboard.

## 1. Design Decisions

| # | Decision | Layer |
|---|---|---|
| N1 | **Metadata-first navigation roles (`QTableNavRole`, `QProcessNavVisibility`) with safe automatic inference.** Explicit annotations always win; unannotated metadata infers clean defaults from existing structural facts (schedules, `tableName`/`minInputRecords`, composition joins, write capabilities, naming). | `qqq-backend-core` |
| N2 | **Optional concise `navLabel` alongside full `label`.** `label` remains the canonical full title for page headings, breadcrumbs, and search; `navLabel` (≤ 26 chars) is used by sidebars when set. Both are indexed for search alongside `keywords`. | `qqq-backend-core`, `qqq-middleware-javalin`, `qqq-cli` |
| N3 | **`QBitCategory` on `QBitMetaData` + `QSmartNavigation` automatic organizer.** QBits declare their functional domain; `QSmartNavigation.organize(qInstance)` curates each app's sections (`PRIMARY`, collapsed `HISTORY`, collapsed `SETTINGS`), strips non-sidebar items, and optionally assembles category hubs with `systemHealth` pinned first under Operations. | `qqq-backend-core` |
| N4 | **Web UI and TUI section parity.** `qqq-cli` TUI renders `PRIMARY` inline and `HISTORY` / `SETTINGS` / `GROUP` as collapsible virtual folders (never navigable) respecting `collapsedByDefault`, `isHidden`, `navLabel`, and `keywords` search. | `qqq-cli` |
| N5 | **Enforceable IA budgets via `QNavigationLinter`.** Applications run `QNavigationLinter.lint(qInstance)` in JUnit tests to catch bloated primary lists, stray scheduled/record processes, exposed composition child tables, missing dashboard widgets, and truncated sidebar labels before merge. | `qqq-backend-core` |
| N6 | **Central System Health on by default.** `HealthMetaDataProducer` automatically installs `HealthMonitoringMetaData` and `HealthMetaDataProvider` when health checks are enabled and an RDBMS backend is present, with a clean opt-out (`HealthMonitoringMetaData.withEnabled(false)`). | `qqq-backend-core`, `qqq-middleware-health` |

## 2. Part 1 — Table & Process Navigation Defaults

### 2.1 `QTableNavRole`

Added to `com.kingsrook.qqq.backend.core.model.metadata.tables.QTableNavRole` and stored on `QTableMetaData.navRole`:

| Value | Meaning | Default Sidebar Placement |
|---|---|---|
| `PRIMARY` | Core entities operators create, triage, or work on daily. | Visible inline in the app's `PRIMARY` section. |
| `CHILD_LINE` | Composition child / line-item / detail tables edited inside a parent record's child-list widget (`order_line`, `shipment_line`, `po_line`, etc.). | Omitted from sidebar navigation (still fully registered, queryable, searchable via Cmd+K, and embedded in parent record screens). |
| `HISTORY` | System-written append-only logs, audit trails, ledgers, runs, deliveries, and tracking events. | Placed in a `HISTORY` section (`collapsedByDefault = true`). |
| `SETTINGS` | Configuration, rules, templates, rates, schedules, types, categories, and reference lookups. | Placed in a `SETTINGS` section (`collapsedByDefault = true`). |
| `HIDDEN` | Internal join/system tables not meant for sidebar menus. | Omitted from sidebar navigation. |

**Automatic inference** (`QSmartNavigation.inferTableNavRole(QInstance, QTableMetaData)`):
1. If `table.getNavRole() != null`, return it.
2. If `table.getIsHidden()`, return `HIDDEN`.
3. **Composition child detection:** if the table's name ends with a line/child suffix (`_line`, `_lines`, `_item`, `_items`, `_entry`, `_entries`, `_detail`, `_details`, `_placement`, `_placements`, `_content`, `_contents`) AND another table in the same instance defines a `ONE_TO_MANY` association pointing to this table, classify as `CHILD_LINE`.
4. **History detection:** if the table lacks `TABLE_INSERT` and `TABLE_UPDATE` capabilities (read-only system table) OR its name matches history/log conventions (`_log`, `_logs`, `_event`, `_events`, `_history`, `_audit`, `_ledger`, `_trace`, `_traces`, `_run`, `_runs`, `_delivery`, `_deliveries`, `_breach`, `_breaches`, `_transaction`, `_transactions`, `_result`, `_results`, `_attempt`, `_attempts`, `_turn`, `_turns`), classify as `HISTORY`.
5. **Settings detection:** if its name matches configuration/reference conventions (`_rule`, `_rules`, `_config`, `_configuration`, `_setting`, `_settings`, `_type`, `_types`, `_category`, `_categories`, `_rate`, `_rates`, `_template`, `_templates`, `_plan`, `_plans`, `_mapping`, `_mappings`, `_override`, `_overrides`, `_credential`, `_credentials`, `_profile`, `_profiles`, `_unit`, `_units`, `_uom`, `_zone`, `_zones`, `_location`, `_locations`, `_region`, `_regions`, `_alias`, `_aliases`, `_schedule`, `_schedules`, `_policy`, `_policies`, `_tier`, `_tiers`, `_status`, `_statuses`, `_reason`, `_reasons`), classify as `SETTINGS`.
6. Otherwise `PRIMARY`.

### 2.2 `QProcessNavVisibility`

Added to `com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessNavVisibility` and stored on `QProcessMetaData.navVisibility`:

| Value | Meaning | Sidebar Placement |
|---|---|---|
| `ACTION_ONLY` | Record-bound or bulk table action invoked from a table's row/selection menu. | Omitted from sidebar (still bound to its table's action menu and callable via API/Cmd+K). |
| `SCHEDULED_ONLY` | Background/cron/sweep process invoked by the scheduler or Jobs console. | Omitted from sidebar (managed under Jobs / Schedules). |
| `SIDEBAR` | Standalone operator wizard or ad-hoc tool meant to be launched directly from an app sidebar. | Shown in the app's sidebar. |

**Automatic inference** (`QSmartNavigation.inferProcessNavVisibility(QProcessMetaData)`):
1. If `process.getNavVisibility() != null`, return it.
2. If `process.getIsHidden()` or `process.getSchedule() != null`, return `SCHEDULED_ONLY`.
3. If `process.getTableName() != null` or `(process.getMinInputRecords() != null && process.getMinInputRecords() > 0)`, return `ACTION_ONLY`.
4. Otherwise `SIDEBAR`.

### 2.3 Concise Sidebar Labels (`navLabel`)

- `QAppChildMetaData` adds `default String getNavLabel()` and `default String getEffectiveNavLabel()` (returning `navLabel` when non-blank, else `label`).
- `QAppMetaData`, `QTableMetaData`, and `QProcessMetaData` store optional `navLabel`.
- `AppTreeNode`, `QFrontendAppMetaData`, `QFrontendTableMetaData`, `QFrontendProcessMetaData`, and their Javalin V1 response wrappers expose optional `navLabel` (omitted from JSON when null).
- Frontends display `navLabel ?? label` in the sidebar, keep full `label` in page headers and breadcrumbs, and index `label`, `navLabel`, and `keywords` in search.

## 3. Part 2 — `QBitCategory` & `QSmartNavigation`

### 3.1 `QBitCategory`

Added to `com.kingsrook.qqq.backend.core.model.metadata.qbits.QBitCategory` and stored on `QBitMetaData.category`:

- `BUSINESS` — Core application/domain workspace
- `COMMERCE` — Orders, billing, payments, carts, subscriptions
- `FULFILLMENT` — Warehouse, inventory, shipping, returns, supply chain
- `CONTENT_GROWTH` — CMS, blog, marketing, email, community, support
- `IDENTITY_SECURITY` — Users, roles, tenants, security, compliance
- `OPERATIONS` — General platform operations
- `MONITORING` — System health, alerts, audits, traces, diagnostics
- `INFRASTRUCTURE` — Cluster, database, cache, backups, storage
- `DATA_SEARCH` — Quick search, analytics, reporting, SQL
- `AI_PRODUCTIVITY` — AI assistant, workflows, collaboration, custom apps

### 3.2 `QSmartNavigation`

`com.kingsrook.qqq.backend.core.navigation.QSmartNavigation` provides composable, idempotent curation:

1. **`curateAppSections(QInstance, QAppMetaData)`**:
   - Classifies every direct table and process child via `inferTableNavRole` / `inferProcessNavVisibility`.
   - Removes `CHILD_LINE` / `HIDDEN` tables and `ACTION_ONLY` / `SCHEDULED_ONLY` processes from the app's sidebar children and sections (while keeping them registered on `QInstance` for parent child-lists, record action menus, Jobs, and API calls).
   - Builds clean `PRIMARY`, `HISTORY` (`collapsedByDefault = true`), and `SETTINGS` (`collapsedByDefault = true`) `QAppSection`s when an app has no explicit sections (or cleans/prunes existing sections when `pruneExistingSections = true`).
   - Preserves `QAppSectionRole.GROUP` child-app sections untouched.
2. **`organize(QInstance, Options)`**:
   - Curates leaf apps across the instance.
   - Optionally groups unparented QBit apps by `QBitCategory` into standard pillar hubs (e.g. `Commerce & Orders`, `Fulfillment`, `Content & Growth`, `Identity & Access`, `System & Operations` with `GROUP` sub-sections for Monitoring, Automation, Infrastructure, and AI & Tools).
   - Pins `systemHealth` as the first entry under `System & Operations` whenever present.

## 4. Part 3 — Web UI & TUI Section Parity (`qqq-cli`)

`qqq-cli/packages/tui/src/screens/sidebar.tsx` mirrors `qqq-frontend-next/src/lib/hooks/use-routes.ts`:

- Hidden nodes (`isHidden === true` on the referenced table/process/report/app) are omitted from the sidebar tree.
- Node labels render `node.navLabel ?? metaEntry?.navLabel ?? node.label`.
- When an `APP` node has `meta.apps[name].sections`:
  - `PRIMARY` section items appear inline directly beneath the app.
  - `HISTORY`, `SETTINGS`, and `GROUP` sections appear as collapsible virtual folder rows (`▸ History (4)`, `▸ Settings (5)`, `▸ Observability & Audit (3)`), never navigable (`Return`/`Space`/`Right`/`Left`/click toggles open/closed without calling `openNode`).
  - Default collapsed state honors `section.collapsedByDefault ?? (role === 'SETTINGS')`.
  - Any children not listed in a declared section fall back into the `PRIMARY` inline group so nothing is silently dropped.
- `MetaDataIndex` (`packages/core/src/metadata/index.ts`) indexes `keywords` and `navLabel` alongside `label`, `name`, and ancestor path so filter-as-you-type matches aliases immediately.

## 5. Part 4 — Enforceable IA Budgets (`QNavigationLinter`)

`com.kingsrook.qqq.backend.core.navigation.QNavigationLinter` audits a built `QInstance` against concrete IA rules:

| Rule ID | Default Budget | Default Severity | Description |
|---|---|---|---|
| `NAV001` | `MAX_PRIMARY_ITEMS = 7` | `ERROR` | A leaf app has too many uncollapsed primary sidebar items (split into focused workspaces or move tables to `HISTORY`/`SETTINGS`). |
| `NAV002` | `MAX_HUB_CHILDREN = 9` | `ERROR` | A hub app has too many direct child apps without `GROUP` sections. |
| `NAV003` | `0` | `ERROR` | A scheduled or record-bound (`ACTION_ONLY` / `SCHEDULED_ONLY`) process is listed in sidebar navigation. |
| `NAV004` | `0` | `ERROR` | A composition child (`CHILD_LINE`) table is listed in a `PRIMARY` sidebar section. |
| `NAV005` | `MAX_NAV_LABEL_LENGTH = 26` | `WARNING` | A sidebar item's effective nav label exceeds 26 characters and will truncate in standard web/TUI sidebars. |
| `NAV006` | `>= 1` widget | `WARNING` | A navigable app with children has no dashboard widgets configured. |
| `NAV007` | `0` | `ERROR` | A `QAppSection` references a table, process, report, or app that is not a child of that app (or does not exist). |

Usage in any project's test suite:

```java
QNavigationLinter.Report report = QNavigationLinter.lint(qInstance);
report.assertNoErrors();
```

## 6. Part 5 — Central System Health Enabled By Default

`HealthMonitoringMetaData` adds `enabled` (default `true`). When an application extends `HealthMetaDataProducer` and returns an enabled `HealthCheckMetaData`:

1. If `HealthMonitoringMetaData` is explicitly configured with `enabled == false`, central health tables/app are not installed.
2. Otherwise, `HealthMetaDataProducer` resolves the target backend in priority order:
   - explicit `HealthMonitoringMetaData.getBackendName()`,
   - a `DatabaseHealthIndicator.getBackendName()` configured on `HealthCheckMetaData` that exists on `qInstance`,
   - an RDBMS backend registered on `qInstance` (preferring `"rdbms"` if present).
3. If a backend is resolved and `health_check` is not yet defined, `HealthMetaDataProducer` automatically installs `HealthMonitoringMetaData` and invokes `HealthMetaDataProvider.defineAll(qInstance, backendName, null)`, giving every database-backed QQQ deployment the `System Health` dashboard, tables, widgets, runner, and `/qqq/v1/health/*` endpoints out of the box.

## 7. QBit Source Fixes (`qbit-oms`, `qbit-wms`)

- **`qbit-oms` (`OmsAppCatalog`)**: Splits `omsOperations` (60 items) into `omsOperations` ("OMS Orders", 5 primary tables + collapsed History & Settings) and `omsCatalog` ("OMS Catalog & ATP", 6 primary tables + collapsed History & Settings); curates `omsFinance` ("OMS Billing & AR"), `omsCustomerService` ("OMS Support & Returns"), and `omsB2bPortal` ("B2B Buyer Portal") to 3–6 primary tables each with zero record/scheduled processes or `*_line` tables in the sidebar, crisp labels ≤ 22 chars, and rich search `keywords`.
- **`qbit-wms` (`WmsAppCatalog`)**: Splits `wmsOperations` (109 items) into `wmsOperations` ("Outbound & Shipping"), `wmsInbound` ("Inbound & Receiving"), `wmsInventory` ("Inventory & Tasks"), `wmsReturns` ("Returns & Kitting"), and `wmsSetup` ("Warehouse Setup"), plus curates `wmsBilling` ("3PL Billing"), `wmsClientPortal` ("3PL Client Portal"), and `wmsSupplierPortal` ("Supplier Portal") under the same budgets.
