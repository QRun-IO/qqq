# My Dashboards · QBit design

Approved design · 15 December 2026 · Artifact `com.kingsrook.qbits:qbit-dashboards`

A dispatcher can open **My Dashboards**, start with a blank page, add an order count from a saved
view, an at-risk count from a report, pickup capacity from an API and a pivot by site and stage.
They can build it in the terminal, finish it on an iPhone, publish and share it with Dispatch. Each person
sees the figures their own account can see. Nobody needs to write code or redeploy the app to
build, change or share a dashboard.

[Interactive example](qbit-dashboards/dispatch.html) · [Vocabulary](qbit-dashboards/GLOSSARY.md)
· [QQQ home standard](../DASHBOARD-STANDARD.md) · [UI API contracts](../UI-API-CLIENTS.md)

The example is an offline design study. Try **View as → Dispatch role**, open a Ready count,
then switch to **Taylor → Edit** and add a widget. **Save draft** and check the Dispatch view.
Switch back, **Publish**, and check again. Try the same record in the other client previews.
The study simulates one shared dashboard and one private workspace per person with sample values.
The browser controls exercise the design without a QQQ server or any real grants.

## 1. Scope and decisions

| Decided with the owner | Consequence |
|---|---|
| Add **My Dashboards** alongside the existing homes. | Keep one landing Dashboard, role layouts, app homes, Admin home and `homeAppName` intact. Saved dashboards are records. Adding 100 of them adds zero navigation entries. |
| Share with **users and roles** as viewers or editors. Allow private copies. | Reuse QQQ sharing. A link identifies a record. The recipient must independently qualify for access. |
| The gallery contains **built-in and app-provided widgets only** for now. | Authors configure their instances from scratch, duplicate them within a dashboard and copy dashboards. They cannot publish widgets into the gallery. |
| Separate **Save draft** and **Publish**. | Viewers see only the last explicitly published design. A save never releases a change to viewers. |
| Use authorized tables, saved views, reports, widgets and registered APIs with explicit relationships. | Authors choose from a permission-filtered catalog. Each filter and relationship is deliberate. The server owns connectors and credentials. |
| CLI, TUI, Next UI and iOS all support creation, configuration, use and sharing. | Ship every authoring operation on all four. Platforms can choose different input controls and chart representations. Material Dashboard has no implementation or parity target for this QBit. |

The rest is proposed. The [Dashboard Standard](../DASHBOARD-STANDARD.md) D1, D6 and D7 continue
to govern homes. My Dashboards can be a standard primary table in an existing data app or a QBit
app with a fixed, metadata-defined library home. Its **Mine**, **Shared with me** and **Favorites**
filters open the same permission-scoped list. Follow the normal app rubric if the host installs
a home. Keep all user layout choices inside saved records. No new global layout preference.

If a host also has an app builder such as QBit Studio, it can register approved sources and
app-provided widgets. Day-to-day dashboard creation stays available through My Dashboards without
app design privileges. Changes to a host field or relationship trigger dependency validation
when opening or running an affected dashboard.

## 2. The experience

### Build a dashboard from scratch

1. Choose **New dashboard**, name it and start blank. A starter is optional. Add a section, or
   accept the first unnamed section. The author can change the title, description, display order,
   widths, control defaults and refresh preference.
2. Choose **Add widget**. Search the gallery by question, source or display. Start from a display
   such as *Trend* or a source such as *Orders*. Also offer **Add to dashboard** from a table
   query, saved view, report, analysis or portable app widget. Both entry points use the same editor.
3. The editor asks **What data?** and **What should it show?**. Pick the source, a row or summary
   grain, fields, measures, groups, date buckets, series, comparisons, sort and limits. Browse
   exposed joins by their relationship labels. Explain the effect of a many-side join before
   accepting it. Show only relevant choices. For example, a sum needs a numeric field.
4. **Choose display** shows compatible presentations with a short explanation for unavailable
   ones. Switching a bar chart to a pivot preserves compatible selections, identifies missing
   dimensions and asks before removing settings. Use labels, formats, units and possible values
   from QQQ. An author can set a title, precision, legend, goal, good direction and thresholds.
5. **Connect filters** explicitly binds page controls to source fields or inputs. Preview shows
   the actual result as the author, the applied filters, scope exceptions, freshness, limits and
   a text/table alternative. **Add** places the widget. Undo changes locally or cancel the edit.
6. **Arrange** offers Move before/after, Move to section, Resize, Duplicate and Remove. Dragging is
   optional. Ordered sections and ordered widget IDs determine reading order. Widths use QQQ
   `gridColumns` of 3, 4, 6, 8 or 12. Pack in order, wrap at 12, widen on small screens and stack
   when necessary. A phone edit preserves the wide layout. Never persist pixel coordinates.
7. **Save draft** and preview the exact revision. **Publish** shows what changed and who will
   see it. Confirm to make that design current. Publishing a private dashboard keeps it private.
8. Choose **Share**. Search the host's users and roles, select **Can view** or **Can edit**,
   review access and copy a deep link. Explain that figures can differ for each viewer. The owner
   can change or revoke either grant later. Access changes take effect independently of publishing.

### Use it during a shift

In *Dispatch today*, choose **Joliet**. The same site ID goes to the orders filter, the report's
warehouse parameter and the pickup operation's site input. A network-wide widget marked **All
sites** keeps its own scope. Select the **Ready** bar to open the matching orders, then go back
without losing the filter. A pivot cell drills to the intersection of its row, column and active
filters. **Reset** restores the saved defaults. **Make a copy** creates a new private design.

If one site goes offline, the pickup widget can show a retry while the rest stays usable. If a user
loses access to the report, that slot becomes **Unavailable**. It never shows the previous count,
a misleading zero, a hidden source name or a link to restricted data.

## 3. Gallery and display contract

The gallery is a searchable compatibility matrix. Each entry supplies a stable key, localized
label, purpose, compatible result shapes, required and optional field roles, cardinality limits,
configuration fields, supported interactions and a precise table representation. Example previews
use clearly labelled illustrative data until the user chooses a permitted source. Blank dashboards
never contain invented business results.

**Catalog ownership.** The QBit supplies general displays, such as a blank trend or pivot.
Installed apps and QBits can contribute named portable widgets through metadata. Users control
all choices on the dashboard itself. There is no user submission, linked user widget or
widget-level sharing operation in this release. A saved view or report is a source, never
automatically a gallery item.

| Question | Displays | Required data and equivalent text/table |
|---|---|---|
| How are we doing? | KPI, grouped summary, change, sparkline, bullet, progress and gauge | Value with unit, time, optional target and comparison. Read the number, direction, baseline and gap. |
| What changed? | Line, area, stepped line, stacked area, combo and small multiples | Ordered time buckets with labelled series. Preserve missing intervals and expose every bucket. |
| Which categories matter? | Ranked and grouped bars, stacked or 100% bars, Pareto, waterfall, funnel | Ordered categories and measures. Show counts, shares, cumulative change or step conversion with denominators. |
| How is the whole divided? | Donut, pie, treemap and sunburst | Nonnegative parts or explicit hierarchy. Show the category path, value, percentage and parent total. Recommend bars for many slices. |
| What is the distribution? | Histogram, box plot, scatter, bubble and heat map | Bins, quantiles, paired values or matrix. Show intervals, coordinates, sizes, cell values and sample status. |
| How do dimensions intersect? | Pivot, crosstab and pivot heat map | Row and column hierarchies, multiple measures, subtotals, grand totals, suppression and drill actions. Offer a long-form table. |
| What connects or where is it? | Relationship graph, flow diagram and map | Declared source/target/weight or location and measure. Offer an edge list or ranked location table. |
| What needs action? | Detail table, ranked list, grouped summary, time line and calendar | Typed rows, date/time, status and authorized links. Preserve sort, pagination and actions. |
| What explains the page? | Heading, plain text note, divider and internal link | Literal text or validated QQQ target. No executable expressions, HTML or arbitrary embeds. |

Use existing QQQ `WidgetData` shapes when they fit. New display families consume typed data, with
the table, units, summary and actions always available. A client with an unfamiliar display uses
the table, preserves display settings on unrelated edits and explains the limitation. All four
clients still let authors select and configure it. An image, a browser redirect or raw JSON alone
does not meet parity. The table above is the target catalog. Section 9 separates the first build
from the complete product.

## 4. Where data comes from

### A QBit with a small public interface

Use `DashboardsQBitProducer implements QBitMetaDataProducer<DashboardsQBitConfig>` in
`com.kingsrook.qbits.dashboards`, with `QBitCategory.DATA_SEARCH`. Register normal tables,
joins, possible values, table actions, permission rules, help, session security keys and UI API
specs at instance construction. Config supplies the storage backend, optional parent app, host
user and role bindings, permitted sources, source providers and budgets. Validate the instance
for missing audience sources, unsafe defaults, duplicate source IDs and invalid references.
A user saving a widget never mutates the shared `QInstance` or registers a route.

The proposed source interface has two operations. **Describe** returns the current user's typed
inputs, fields, allowed relationships, grain, measures, display options, policy, limits and
drill capabilities. **Execute** accepts a validated selection, bindings and a budget in the
request's `QContext`. It produces typed results with exactness, freshness and allowed actions.
Preview, run and drill all use this interface. Implementations own source-specific permission
checks, filtering and aggregation. The QBit owns composition, versioning and presentation rules.
Adding a provider that returns a known result shape requires no client changes.

| Source | Implementation and limits |
|---|---|
| QQQ table, including API-backed tables | Derive choices from permitted `QTableMetaData`, readable fields, possible values, `ExposedJoin` and backend capabilities. Use `QueryAction` for rows and standard aggregate operations for supported measures. Pass explicit `PermissionEnforcement.ENFORCE` on user-directed actions, including nested calls. |
| Saved view | Resolve the view by ID as the viewer on every run. Compose its `QQueryFilter` with local and page filters using AND around each existing group. Respect selected columns, exposed aliases and stable ordering. A missing or revoked view blocks the widget. Never silently query the whole table. |
| Analysis and pivot | Reuse `qbit-data-analysis` capabilities, `DataAnalysisService.pivot`, profiles, comparisons and saved analysis execution. Preserve its `.analyze` permission, disclosure thresholds, suppression, estimate and drill rules. Use the same policy for alternate displays. An unavailable analysis capability cannot fall back to a less restricted aggregate. |
| Defined report | Choose a named `QReportMetaData` and typed view. Check run permission, bind declared inputs, and use `GenerateReportAction` with `ReportInput.withOverrideExportStreamerSupplier` to collect bounded fields, records and totals via `ExportStreamerInterface`. `runReport` streams a file. A download-only view stays a link until a safe structured output exists. |
| Saved report | Read the shared record as the viewer. Use `SavedReportToReportMetaDataAdapter` to interpret its selected fields, filter, exposed joins and `PivotTableDefinition`. Compile supported definitions to the authorized table or analysis path. Avoid running delivery, emailing files, writing history on every refresh or passing ad hoc metadata as an authorized named report. |
| Existing QQQ widget | Opt in a registered `QWidgetMetaData` with declared inputs, read-only behavior and portable output. Reuse `RenderWidgetAction` and its widget permission. Allow only published parameters and fixed output projections. Require a portable data alternative for web embeds and custom components. Process-launching, recursive and unbounded renderers stay out of the automatic refresh path. |
| Registered API | Prefer an existing QQQ API-backed table. Otherwise register a read operation with a stable source key, input/output schema, policy, mapping, deadlines and page bounds. For a UI API operation use its spec and `UiApiInvoker` with caller credentials and channel preserved. For upstream APIs use the host's configured connector and per-viewer policy. Never accept a URL, arbitrary operation, request headers, secret, SQL or code from an author. |

**Analysis dependency.** Include Data Analysis in the full distribution for pivots and statistical
displays. A host without it can still use ordinary rows, permitted summaries and already shaped
reports or API data. Advertise exactly what works. For sources outside QQQ tables, support
aggregation or pivot only when the provider can produce a complete, policy-checked result at the
requested grain. No client groups a truncated first page or reconstructs suppressed totals.

### Relationships and correctness

- A dashboard can contain independent sources. A widget starts at one source and can follow only
  relationships the host exposes. For tables this means the named path, including its alias,
  direction, keys and cardinality. Other sources declare equivalent named dimensions or a prepared
  dataset. Two fields both called `id` never imply a join.
- Example with two orders worth $40 and $60, the first with three lines and the second with one.
  Counting lines gives 4. Counting distinct order IDs gives 2. Summing order revenue gives $100.
  A raw join would give $180. Require the author to choose the grain. Pre-aggregate or use a
  supported parent-grain plan, otherwise reject that measure with a field-level explanation.
  `SUM(DISTINCT amount)` would also fail when two different orders have the same amount.
- Controls have stable IDs, QQQ field types, possible values, requiredness and optional defaults.
  Each widget explicitly maps a control to a field, parameter or **Ignore** with a visible scope
  label. Type-check IDs, units and cardinality. Block missing required values and obsolete mappings
  instead of dropping a predicate. Source policy and record locks always apply.
- Resolve relative periods once per run in the designated timezone, including daylight-saving
  changes. Use half-open timestamp intervals. Keep exact decimals and stable category IDs separate
  from display strings. Null, zero, missing, suppressed and unavailable have different meanings.
  A zero comparison baseline has no percentage change. Totals for distinct counts, percentages and
  averages come from the provider.
- Drill-through carries the effective controls, local conditions and selected mark or cell.
  Revalidate the current dashboard revision, source and audience. Use an authorized QQQ record,
  table query, report or provider detail action. If no safe detail exists, offer **View data**
  for the permitted result. Never widen a filtered drill to an unfiltered list.

## 5. Records, sharing and concurrency

Use a transactional QQQ backend for the definitions. A host's other backends remain available
as sources. Follow the [QBit repository standard](../QRUN-QBIT-REPO-STANDARD.md) and
[navigation conventions](NAVIGATION-IA.md). Physical table names match their QQQ names. Use
normal entity metadata, timestamps, audit attribution, permission rules, locks and customizers.

| Proposed table | Purpose and rules |
|---|---|
| `dashboards_saved` | Primary library record with ID, tenant scope, owner ID, published summary and nullable `publishedRevision`. Before first publication only the owner and editors can see the record. Index owner, tenant and publication date. Use standard record favorites when available. |
| `dashboards_revision` | Immutable definition document per save, including name, description, schema version, author, time and optional note. Unique on dashboard ID and revision. The latest revision is the working version. Restrict draft and history access to authorized editing operations. |
| `dashboards_share` | Child of a dashboard. Exactly one of `userId` or `roleId`, a `scope`, and a server-derived audience key. Unique on tenant, dashboard and audience key. Never move a grant to a different parent. |

**Why a document per revision?** The page, controls, bindings, layout and display settings form
one consistent edit. Commit them together. Search, ownership, security and sharing remain normal
relational records. Store references and user choices only. Rendered rows, tokens, credentials,
query results and private viewer state stay out of definitions, audits and gallery entries.

### How a grant works

Attach `ShareableTableMetaData` to the library record with the owner field, share table,
parent ID, scope and two `ShareableAudienceType` entries for user and role. Use host-supplied
user and role possible values, with stable IDs and authorized tenant membership. Resolve roles
from the host, normally `qbit-user-role-permissions`. Reuse the four processes advertised
through `clientCapabilities.sharing`. Register core sharing once if needed. Validate target IDs,
tenant, scope, ownership and the stored parent on **every** mutation. The UI's choices are hints.

| Effective access, subject to host permissions | Use, filter, drill | Private copy | Save draft | Publish (proposed) | Manage access or delete |
|---|---|---|---|---|---|
| Owner | Yes | Yes | Yes | With permission | Yes |
| Editor · `READ_WRITE` | Yes | Yes | Yes | With permission | No |
| Viewer · `READ_ONLY` | Yes | Yes | No | No | No |
| No matching grant | No | No | No | No | No |

Use the standard table permission set and `dashboards.share`. Copy also requires create access.
Within a tenant the highest matching current grant wins. Removing a direct editor grant may leave
role-based view access. Show that effect before revocation. Changing roles must invalidate stale
audience keys. A grant gives **zero** new permissions on reports, tables, fields, rows, API
operations, analyses, widgets or underlying saved views. Check dependencies separately during
discovery, editing, rendering, copying and drilling.

**Enforcement detail.** `ShareScope` describes the grant. The core sharing processes manage rows.
The QBit still has to enforce their effect. Use a `QSessionSecurityKeyProvider` for owner and
audience keys, plus `MultiRecordSecurityLock` for tenant AND (owner OR editor OR
published-and-shared-with-viewer). Derive the viewer's read match only for published records.
Compute separate read and write audience matches on each share row. Only an editor grant can
match the write key. A viewer match on one row and another person's editor scope on a different
row must never combine. Enforce uniqueness in query and count results. Keep share administration
owner-only. Use server-side table customizers for ownership, immutable fields and share invariants,
including direct CRUD and bulk paths. Menu visibility grants no authority.

**Viewing and copying.** List through `queryTable` on the discovered library table. Return only
published summary fields to viewers. Enrich the owner's and editors' lists with draft details
through the authorized projection. A viewer copies the current published design. Editors may
explicitly choose the draft. A copy starts private and unpublished. An inaccessible widget
becomes an opaque, revision-bound slot. The server carries unchanged slots through an edit and
rejects forged references. Redact dependent controls, defaults and source labels too. A copy
rechecks sources, warns about excluded slots and omits their definitions. Generate new IDs, reset
ownership, grants, history and personal state. Keep permitted source references live. Losing
access to a source affects existing copies on the next run. A removed share invalidates subsequent
requests to the original. An independent copy survives.

### Draft and publication lifecycle

**Proposed default.** Owners and editors work on one saved draft. Both may publish if they also
hold `dashboards.publish`. Grant this permission to ordinary dashboard authors by default.
The server advertises `canPublish` for each record. A host can reserve the permission for
reviewers who also have edit access. Only the owner manages grants and deletion.

| Action | Owner and editors | Viewers |
|---|---|---|
| Create or make a copy | Private working version 1. The owner can invite editors before first publication. | No listing, name, count or deep-link visibility until a version is published and shared. |
| Save draft 5 over published 4 | Resume draft 5 from any client. Unsaved local changes remain local. | Keep version 4, including its title, controls and links. |
| Publish 5 | Review the diff, revalidate and confirm revision 5. Change the published pointer and summary together. | Reopen or refresh to see version 5 with live data under the viewer's permissions. |
| Restore 4 | Write its definition as draft 6. Recheck dependencies. Grants remain unchanged. | Keep version 5 until someone publishes 6. |

On save, lock the parent in a transaction, recheck access and `expectedRevision`, validate the
definition and append one immutable revision with audit attribution. Exclude draft-only labels,
timestamps and counts from viewer search, exports, history, favorites and notifications.
On publish, require the reviewed draft number and the previous published number. Lock the same
record, recheck current edit and publish permissions, dependencies, mappings and schema. Refuse
an incomplete or invalid definition with field errors. A failed publish leaves the old version
live. Publish only the reviewed revision and emit a change event after commit. The version fixes
layout and source references. Data still refreshes independently under each viewer's identity.
Revocations apply immediately to both versions.

On competing saves or stale publication return `409 CONFLICT` and offer review, reload or
Save as private copy. Return the existing result for a repeat publication of the same current
revision. A viewer requesting an unpublished revision by ID receives a 404. A request for an
outdated published version after a switch must reopen the dashboard before the next run.
Use an owner-only delete action with explicit confirmation and transactional removal of shares.
Internal writes are limited to the authorized operation. Deny direct edits to history, owner and
revision pointers through ordinary table, process, import and bulk paths.

## 6. One semantic UI API

The proposed `dashboards` extension starts at `1.0.0` under `/qqq/v1/qbit/dashboards`.
Follow [UI API extensions](../UI-API-EXTENSIONS.md). Register a `MiddlewareSpecExtension` via
`MiddlewareSpecExtensionsMetaData`, with `AbstractJsonEndpointSpec` where appropriate, named
`Dashboards…V1` schemas, concrete request/response types and stable operation IDs. Commit the
generated `openapi/qqq-v1/dashboards.yaml` fragment in the QBit and run
`UiApiContractAssertions.assertExtensionMatchesCommitted`. Use ordinary QQQ actions inside.
No unspecced routes, second authentication system or per-client query builders.

Clients negotiate `getVersion`, sign in, then use `getMetaData` and capabilities. If absent,
show the ordinary QQQ application. If installed, discover table, process and possible-value names
from metadata and the catalog. Keep core table query, favorites, sharing and delete operations.
The new operations below handle only behavior specific to dashboard composition.

| Proposed operation ID | Method and suffix | Contract |
|---|---|---|
| `dashboardsCatalog` | `GET /catalog` | Returns permission-filtered gallery, feature flags, table references, actions, limits, accepted definition versions and supported displays. |
| `dashboardsSources` | `POST /sources` | Search by text, kind or display, with a cursor. Return authorized IDs, labels and capabilities. |
| `dashboardsDescribe` | `POST /describe` | Given a source and partial choices, return allowed next fields, roles, joins, controls, possible values and reasons a display is incompatible. |
| `dashboardsPreview` | `POST /preview` | Validate a working definition, return field paths, compatibility warnings and bounded results for selected widgets. No persistence. |
| `dashboardsSave` | `POST /save` | Create a private draft or save changes with ID and expected revision. Return ID, draft revision, published revision and allowed actions. |
| `dashboardsPublish` | `POST /{id}/publish` | Accept `draftRevision` and `expectedPublishedRevision` (null on first publish). Return the new published revision after the atomic switch. |
| `dashboardsOpen` | `GET /{id}` | Default to the current publication. Editors may request `version=draft` or a historical revision. Return safe definition, revision, actions and defaults. No result data. |
| `dashboardsRun` | `POST /{id}/run` | Accept revision, requested widget IDs, control values and optional page cursors. Check publication or draft access first. Return independent results keyed by widget ID and a run context. |
| `dashboardsDrill` | `POST /{id}/drill` | Recheck a server-issued action for a selected mark or cell. Return a typed, authorized navigation target or detail page. |
| `dashboardsCopy` | `POST /{id}/copy` | Copy a specific visible revision with a new title. Require acknowledgement of omissions before creating the private copy. |
| `dashboardsHistory` | `GET /{id}/history` | Page revision summaries for editors and owner only. Retrieve a safe historical definition through `dashboardsOpen` and restore as a draft via `dashboardsSave`. |

**Authoring model.** Describe configuration as ordered sections of typed field descriptors,
defaults, choices, validation, dependencies, possible-value lookups and repeatable groups.
Reuse QQQ field, filter, sort, pivot and picker semantics. A measure, encoding, widget reference
or relationship path is selected as structured data. Expose stable IDs and labels, so CLI flags,
TUI lists, web forms and SwiftUI pickers edit the same thing. A provider cannot require a custom
web form for setup. Every save re-resolves author-supplied IDs and field access.

For a bar chart, the server can describe a category picker restricted to groupable fields,
a measure list with permitted operations for each field, an optional series and a sort order.
Choosing **Order total** enables Sum and Average. Choosing **Stage** instead leaves Count and
Count distinct. If a changed source invalidates a binding, the response names the widget ID,
the affected control and the choices that can repair it. Each client can build that sequence
from the contract without knowing any order-related names.

### Example contract

These are proposed wire examples for a small dashboard on a fictitious host. IDs refer to
that host's metadata. `schemaVersion` governs persisted definitions independently of the
extension version and the optimistic concurrency counter.

```json
{
  "id": 42,
  "expectedRevision": 3,
  "name": "Dispatch today",
  "definition": {
    "schemaVersion": 1,
    "controls": [
      {"id": "site", "label": "Warehouse", "type": "INTEGER", "required": false,
       "possibleValueSourceName": "warehouse"}
    ],
    "sections": [{
      "id": "dispatch", "label": "Open work",
      "widgets": [
        {
          "id": "stages", "title": "Orders by stage", "gridColumns": 6,
          "source": {"kind": "savedView", "tableName": "orders", "id": 18},
          "bindings": [{"controlId": "site", "fieldName": "warehouseId"}],
          "dimensions": [{"fieldName": "stage"}],
          "measures": [{"id": "orders", "operator": "COUNT_DISTINCT", "fieldName": "id"}],
          "display": {"kind": "bar", "category": "stage", "value": "orders"}
        },
        {
          "id": "pickups", "title": "Pickup slots", "gridColumns": 6,
          "source": {"kind": "api", "key": "dispatch.pickupAvailability"},
          "bindings": [{"controlId": "site", "inputName": "siteId"}],
          "display": {"kind": "kpi", "value": "availableSlots"}
        }
      ]
    }]
  }
}
```

Saving returns draft 4. Viewers still see 3. After reviewing the changes, a publisher sends the
following body to `POST /42/publish` under the extension prefix.

```json
{"draftRevision":4,"expectedPublishedRevision":3}
```

Now a viewer requests published revision 4. The server takes source choices from the stored
definition. Only the preview operation accepts an unsaved query plan for execution.

```json
{"revision":4,"widgetIds":["stages","pickups"],"controls":{"site":7}}
```

```json
{
  "revision": 4,
  "runId": "demo-run",
  "results": [
    {
      "widgetId": "stages", "state": "ready", "asOf": "2026-12-15T14:40:00Z",
      "summary": "84 open orders in Joliet. 38 are being picked.",
      "shape": "series", "exact": true,
      "columns": [
        {"key": "stage", "label": "Stage", "type": "STRING"},
        {"key": "orders", "label": "Orders", "type": "INTEGER"}
      ],
      "rows": [
        {"values": {"stage": "NEW", "orders": 18}, "displayValues": {"stage": "New"}},
        {"values": {"stage": "PICKING", "orders": 38}, "displayValues": {"stage": "Picking"}},
        {"values": {"stage": "READY", "orders": 28}, "displayValues": {"stage": "Ready"},
         "actions": [{"kind": "drill", "label": "Open ready orders", "id": "demo-action"}]}
      ]
    },
    {"widgetId": "pickups", "state": "unavailable", "summary": "Unavailable"}
  ]
}
```

**Render once, adapt locally.** Return one authoritative set of values. A result can carry
a scalar, records, series, pivot cells with headers and totals, a hierarchy, edges, locations
or a compatible existing `WidgetData` payload. Project each to a labelled accessible table
without another query. Include units, formats, precision, null and suppression markers,
provenance when allowed, status, as-of time, exactness, truncation and actions. A drill ID is a
short-lived reference bound to the viewer, revision, filter context and widget. It grants no
access. Cursor and run context follow the same rules. Never trust a client's replacement filter.

Return standard `BasicErrorResponseV1` for a whole-request failure. Use 400 with `fieldErrors`
for invalid choices, 401 for sign-in, 403 for a refused operation, 404 for a dashboard hidden
from this user, 409 for a stale revision and 429 for excessive requests. A single failed widget
has its own safe state and trace ID without failing its siblings. Keep permission denials free
of restricted labels, numbers, query details and stale payloads.

## 7. Client parity is a release requirement

All clients can list, search, create blank, start from a source, pick a gallery item, configure
measures and pivots, preview, change display, bind filters, reorder, resize, save drafts, compare,
publish, reopen, run, refresh, drill, copy, share, change access, revoke, review history,
restore and delete when
authorized. Keep a local unsaved draft while switching editor steps. A permission or validation
failure preserves permitted edits. Mark unsupported settings read-only without discarding them.

| Client | Authoring and viewing | Integration point |
|---|---|---|
| Next UI | Gallery drawer, canvas, property editor and preview. Drag handles have move buttons and keyboard equivalents. Use the existing sharing dialog and table/record targets. | `qqq-frontend-next` extension discovery, `WidgetRenderer`, filter controls, `PivotBuilder` and `PivotResult`. Vendor the extension document. |
| CLI | Guided prompts and fully scriptable verbs for every edit. Human text, structured `--json`, labelled tables, stable IDs and predictable errors. Support a definition file for automation without requiring authors to write JSON. | `qqq-cli` generated UI API client, extension registry, shared kernel, render blocks and record sharing. Keep `qqq apps show … --widgets` and `qqq widget get` intact. |
| TUI | Searchable gallery, keyboard wizard, preview pane, numbered sections, move/resize commands and share picker. Bars, sparklines, pivot navigation, exact values and a linear reader mode at 80×24. | Same kernel as CLI, existing form, filter, picker, command palette and sharing controls. |
| iOS | Native gallery, step-by-step sheets, pickers, move actions and preview. Single-column phone and adaptive iPad. Charts, accessible lists, expandable pivots, VoiceOver actions and Dynamic Type. | `qqq-ios` generated QQQAPI, `QQQCore` extension registry, `RecordSharing` and `RenderBlock`, `QQQUI` native views. Follow the pinned spec and conformance-vector generation workflow. |

Illustrative CLI grammar for the proposed capability. Each interactive operation has equivalent
flags. `--interactive` takes the user through the source, field, display, filter and layout choices.
Create, add and edit write draft revisions. In this example those revisions are 1, 2 and 3.

```sh
qqq dashboard create --name "Dispatch today"
qqq dashboard gallery --source savedView:18
qqq dashboard add 42 --interactive
qqq dashboard edit 42 --widget stages --display bar --width 6
qqq dashboard preview 42 --draft --set site=7
qqq dashboard publish 42 --draft-revision 3 --first-publication
qqq dashboard show 42 --set site=7 --json
qqq dashboard share 42 --role dispatch --access view
qqq dashboard share 42 --user taylor --access edit
qqq dashboard copy 42 --name "My shift"
qqq dashboard revoke 42 --role dispatch
```

Use `X-QQQ-Client` for `next-ui`, `cli`, `tui` or `ios`. Honor channel denials and credential
scopes through every adapter. Follow the host UI API's session, CSRF and error conventions.
Generate native and TypeScript types from the published contract. Test Swift against the CLI
kernel's conformance vectors. No Material-specific metadata, component bundle or fallback.
Retiring unrelated legacy routes or removing historical schemas is a separate migration.

## 8. Runtime behavior

- Load structure first and run visible widgets in bounded batches. Resolve controls once per
  refresh and reuse a run context for later batches. Deduplicate equivalent work **only within
  the same authorized run**. Bind every response to revision and active filters. Discard
  late responses after a filter change, navigation, revocation or logout.
- Start with manual refresh and an opt-in 60-second visible refresh, subject to each source's
  minimum interval. Pause when hidden or backgrounded. The CLI runs once unless asked to watch.
  Coalesce refreshes, cancel superseded work and back off on 429. Use a revision notification
  where supported, with a recheck on refocus. Never overwrite an editor's working copy.
- Provisional limits for load tests are 24 widgets per dashboard, 4 concurrent executions per
  viewer, 100 preview rows, 500 detail rows per page, 2,000 pivot cells and a 10-second
  interactive deadline. Also cap bytes, scanned rows, distinct groups, join depth and upstream
  calls. Apply the stricter source or host limit. Show partial and estimated results explicitly.
  Use existing QQQ jobs for a supported longer calculation or ask the user to narrow the scope.
- Keep results out of persistent dashboard storage and shared caches. Clear visible data and
  cancel requests on access loss. No offline copy of private results. Log source kind, duration,
  error code and trace ID without raw values, credentials or query bodies.
- Announce loading, empty, filtered-out, unavailable, needs setup, stale and failed independently.
  Provide relevant actions, timestamps and retries. Text conveys every color state. All
  authoring is usable with a keyboard or assistive technology. Deep links identify the dashboard
  and optional widget. Include only explicitly shareable control values, never credentials or
  private literals. A link always rechecks access.

## 9. Build sequence and proof

| Step | Deliverable | Exit test |
|---|---|---|
| 1. First working dashboard | New QBit following the repo standard, one host fixture, generated contract, saved drafts, publication and sharing. Blank dashboard, saved view, KPI, bar, binding, preview, move, edit, private copy and drill on **all four** clients. | Create in CLI, edit in TUI, publish and share in Next UI, filter and copy on iOS. Repeat with each client as creator, publisher and access manager. No client requires a browser to finish. |
| 2. Mixed sources | Defined and saved reports, app-provided widgets and registered APIs, exposed joins, analysis pivots, comparisons and version history. | Run the Dispatch example on every client. Agree on values, scope, denied results, totals, exactness and available actions. |
| 3. Full gallery | Remaining display families, setup hints, linked control interactions, quality and performance work. | One positive and one invalid example per display on every client, including accessible text/table, drill where permitted and a round trip through another client. |

The first step proves the design. A complete release requires the four-client matrix across
all agreed source and display types. Test with local fixtures and a QQQ sample host.

| Acceptance scenario | Required observation |
|---|---|
| Different audiences | Owner sees two sites. A viewer with access to one sees one site's total. A second tenant cannot discover the name by ID, search, count, export or history. |
| Role overlap | User has direct read and role edit. Removing the role removes edit on the next authorized request. A different user's edit grant cannot combine with this user's read grant. |
| Source changes | Remove a field, saved view, widget or API. The affected tile is safe, the remaining widgets still run, and no filter is silently widened. Opaque slots survive unrelated edits. |
| Adversarial inputs | Forged owner, audience, IDs, relationship, unregistered operation, oversized pivot and raw table writes fail through every entry point. Tokens and response rows never enter history. |
| Publish | Change title and remove a tile in draft 5. Viewers see version 4 through list, deep link, run and copy. Failed publication leaves 4 active. On success every subsequent viewer request resolves to 5. A restored draft also requires publication. |
| Gallery | Only built-in and app-provided choices appear. Saving, copying, publishing or sharing a configured dashboard never adds anything to the gallery. |
| Concurrency | Two saves against one revision yield one success and one conflict. Publishing a superseded draft fails. A revoked editor cannot finish a stale save or publish. |
| Computation | Exercise duplicate amounts, many-side joins, empty sets, nulls, DST boundaries, relative dates, suppressed cells, zero baselines, timeouts and out-of-order refreshes. |
| Four-client round trip | The same definition and sample results survive CLI → TUI → Next UI → iPhone → iPad → CLI. No drift in IDs, order, widths, units, permissions, table equivalents or actions. |
| Installation | An application without the QBit keeps its current navigation. With it, validate `QInstance`, run `QNavigationLinter`, compare generated OpenAPI, check channel rules and re-run home checks. |

### Evidence for implementation

Checked against the local QQQ `develop` snapshot `46313221b`, whose committed UI API is
`1.14.0`, plus Next UI `36fea881`, CLI/TUI `54bf880` and iOS `fde7911`. For Data Analysis,
the local checked-out branch contained a template. Its `origin/develop` snapshot `51fca7d`
contains the working pivot implementation. Recheck versions when starting implementation.

- [Sharing example](../../qqq-sample-project/src/main/java/com/kingsrook/sampleapp/metadata/SampleSharingMetaDataProvider.java),
  [sharing processes](../../qqq-backend-core/src/main/java/com/kingsrook/qqq/backend/core/processes/implementations/sharing)
  and [record metadata](../../qqq-backend-core/src/main/java/com/kingsrook/qqq/backend/core/model/metadata/sharing)
- [Report execution](../../qqq-backend-core/src/main/java/com/kingsrook/qqq/backend/core/actions/reporting/GenerateReportAction.java),
  [saved report adapter](../../qqq-backend-core/src/main/java/com/kingsrook/qqq/backend/core/processes/implementations/savedreports/SavedReportToReportMetaDataAdapter.java)
  and [analysis policy](../DATA-ANALYSIS.md)
- [Client channels](../UI-API-CLIENT-CHANNELS.md), [committed OpenAPI](../../qqq-middleware-javalin/src/main/resources/openapi/v1/openapi.yaml)
  and [UI API change history](../UI-API-CHANGELOG.md)
