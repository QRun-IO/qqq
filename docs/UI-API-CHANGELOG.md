# UI API changelog (`/qqq/v1`)
## 1.14.0 — two-tier logout, central CSRF protection, secure cookie defaults

`POST /logout` answers two new optional properties (null ones are omitted; `nativeLogoutData` is unchanged):

- `status`: `LOGGED_OUT`, only after the server session is invalidated. A failed invalidation is a 5xx error,
  never a 200.
- `endSessionUrl`: the identity provider's browser logout URL (OIDC RP-Initiated Logout `end_session_endpoint`
  with `client_id`, or Auth0 `/v2/logout`), absent when the provider has none or its discovery is unavailable.
  An app sign-out ignores it; a company / switch-user sign-out sends the browser to it after the response.

An optional `postLogoutRedirectUri` (query parameter, or top-level JSON body property) is added to
`endSessionUrl` (OIDC `post_logout_redirect_uri`, Auth0 `returnTo`). It must be an `https` URL (`http` only on a
loopback host), without user-info or fragment, on the server's own origin, a CORS allowed origin, or one of
`QApplicationJavalinServer.withAllowedPostLogoutRedirectUris(...)`; anything else is refused with 400
(`fieldErrors` names `postLogoutRedirectUri`) and nothing is invalidated, so the endpoint is never an open
redirect.

Every cookie-authenticated `POST`, `PUT`, `PATCH` and `DELETE` (a request carrying `sessionUUID` or `sessionId`,
without `Authorization: Bearer`) now passes a central CSRF guard. A refused request gets 403 with code
`CSRF_REJECTED`. The OIDC back-channel logout is exempt. The guard applies one precedence matrix: the first
rule that matches decides, and a weaker signal never overrides a stronger one.

| # | Request signals | Decision |
|---|-----------------|----------|
| 1 | `Sec-Fetch-Site: cross-site` | Passes only when `Origin` is an explicitly configured CORS allowed origin; otherwise refused, whatever else it sends (not the server's own origin, not an anti-CSRF header, not a trusted `Referer`). |
| 2 | `Sec-Fetch-Site: same-origin` | Passes (the browser sets it; a page cannot forge it). |
| 3 | `Origin` present | Passes only when it is the server's own origin or a CORS allowed origin; otherwise refused. An anti-CSRF header does not rescue an untrusted `Origin`. |
| 4 | No `Origin`, `Referer` present | Passes only when the referer's origin is trusted as in rule 3; otherwise refused. An anti-CSRF header does not rescue an untrusted `Referer`. |
| 5 | Anti-CSRF header: `X-QQQ-CSRF: 1`, `X-QQQ-Terminal-Approve: 1` or any `X-Requested-With` | Passes. |
| 6 | No browser signal at all (CLI, script) | Passes, unless the server is in strict mode (`QApplicationJavalinServer.withCsrfStrict(true)` or `-Dqqq.javalin.csrfStrict=true`), which then requires the anti-CSRF header. |

Browser clients should send `X-QQQ-CSRF: 1` on every mutation. A native mobile client sends its `Origin`
(which must be a CORS allowed origin, e.g. `capacitor://localhost`) plus `X-QQQ-CSRF: 1`, and passes at rule 1
or 3. `X-QQQ-CSRF`, `X-QQQ-Association-Format` and `Last-Event-ID` are in the default CORS allowed headers.

The server's own origin is the request's scheme and `Host` header. `X-Forwarded-Host` and `X-Forwarded-Proto`
are ignored unless proxy trust is turned on (`QApplicationJavalinServer.withTrustForwardedHeaders(true)` or
`-Dqqq.javalin.trustForwardedHeaders=true`), which only a deployment behind a reverse proxy that overwrites
client-supplied forwarded headers should do. A deployment can instead name its canonical public origin with
`QApplicationJavalinServer.withPublicOrigin("https://app.example.com")` or `-Dqqq.javalin.publicOrigin=...`.
The same rule applies to post-logout redirects and to the terminal-login `verificationUrl`.

On the legacy unversioned API (Material Dashboard), the routes that start, run or cancel a process
(`/processes/{name}/init`, `/processes/{name}/run`, `/processes/{name}/{uuid}/cancel`) are now `POST` only, so
the CSRF guard sees them. A `GET` to them is answered 405 with `Allow: POST`.

Session cookies (`sessionUUID`, `sessionId`) stay `SameSite=Lax` and are now `Secure` on every request except
plain HTTP to a loopback host, unless configured (`QApplicationJavalinServer.withSessionCookieSecure(...)` or
`-Dqqq.javalin.sessionCookieSecure=true|false|auto`); before, they were `Secure` only on HTTPS requests. A
`QJavalinCorsPolicy` with a wildcard or otherwise non-explicit origin, or a plain-`http` non-loopback origin
with credentials, now fails at server start. An authentication failure is 401 and a permission failure 403
wherever it sits in the cause chain (wrapped ones were 500), including on report and export downloads and in
legacy process results (which used to be a 200 with an error). A 401 or 403 body carries only a safe public
message; internal exception detail stays in the server log. A report or export download finishes its
authorization before it sends any download header, so a failure there is an ordinary JSON error. A failure
after streaming has started only truncates the file; the server never writes an exception message into it.

Session cookies are now `HttpOnly` by default on both `QApplicationJavalinServer` and the standalone
`QJavalinImplementation` server, including when the Material Dashboard is served. The Material Dashboard reads
`sessionUUID` in the browser, so a deployment that still serves it must opt out explicitly with
`withSessionCookieHttpOnly(false)` or `-Dqqq.javalin.sessionCookieHttpOnly=false`. The server logs a warning when
the Material Dashboard is served with `HttpOnly` cookies.

## 1.13.0 — server-mediated terminal login

New feature `terminalLogin` (advertised by `GET /version` unless the server turned it off with
`QApplicationJavalinServer.withTerminalLoginEnabled(false)`): a CLI or TUI signs in through the
browser with no identity provider client, redirect URI or configuration of its own, on every
authentication type. New operations, all under the Authentication tag and answered with
`Cache-Control: no-store`:

- `POST /terminalLogin` (unauthenticated): start with a PKCE S256 `codeChallenge`; answers
  `pollToken`, `userCode` (`XXXX-XXXX`), `verificationPath`, `verificationUrl`, `expiresIn` (300)
  and `interval` (2). A client channel (`X-QQQ-Client`) the application disallows is refused (403).
- `GET /terminalLogin/lookup?userCode=` (unauthenticated): the pending login's client name, host
  and channel; 404 when unknown, no longer pending or expired. Never the poll token or a session.
- `POST /terminalLogin/complete` (unauthenticated): approve with the browser's fresh OAuth2
  `code`/`codeVerifier`/`redirectUri` (or Auth0 `accessToken`); the server creates a new,
  independent session for the terminal and sets no cookie.
- `POST /terminalLogin/approve` (signed in, header `X-QQQ-Terminal-Approve: 1`): approve from the
  browser's session; the terminal gets a new session of its own (never the browser's refresh token).
- `POST /terminalLogin/deny` (unauthenticated): refuse.
- `POST /terminalLogin/poll` (unauthenticated): `{pollToken, codeVerifier}`; PENDING with
  `interval`, or once only DENIED, EXPIRED, or APPROVED with `sessionUUID`, `authType` and `user`.
- `GET /terminalLogin/authorize?code=` (HTML): the built-in approval page, or a 302 to the Next UI's
  `/terminal-login?code=` when it is served.

Everything is additive; existing routes are unchanged. See section 7 of
[UI-API-CLIENTS.md](UI-API-CLIENTS.md).

## 1.12.0 — automatic logoff after user inactivity; widget collapsible and branding gravatarDefault

Optional `userInactivityTimeoutSeconds` in the OAuth2 values of `GET /metaData/authentication`: the seconds without
a user action after which the server ends a stored session. Absent means the server has no such timeout and nothing
changes. A client of a server that has one states its user's activity on every request in the request header
`X-QQQ-User-Activity-Age`: whole, non-negative seconds since the last key, pointer, touch or scan it saw. The server
keeps the latest such time per session. A request without the header states nothing and does not count as activity,
so polling, heartbeats and session renewals cannot hold a session open. Past the timeout the next request, whoever
sent it, ends the session: 401, the session and its refresh token are gone. A client should run the same timer
itself, warn its user shortly before, and sign out when it runs out; the server is the backstop, not the user
experience. The header is ignored without a timeout, is reserved in `UiApiInvoker`, and is not a credential.

Also additive: `metaData` widgets carry `collapsible` (`isCollapsible`, `initiallyOpen`) when the
widget declares collapsible behavior, so a dashboard can draw its collapse control and initial state
(QRun-IO/qqq#555).  `branding` carries `gravatarDefault`, the Gravatar default-image style the
instance declares for user avatars, matching legacy `/metaData` (QRun-IO/qqq#539).  Both are omitted
when not declared.

Behavior fixes with no schema change: an unknown route anywhere under `/qqq` is a JSON 404 even when a
dashboard is served at `/` (QRun-IO/qqq#532); `table/{table}/query` and `table/{table}/{id}` answer
403 for a table without the TABLE_QUERY / TABLE_GET capability, as count and export already did for
theirs (QRun-IO/qqq#546); export and report routes answer 400 for the in-memory `LIST_OF_MAPS` format
(QRun-IO/qqq#490).

## 1.11.0 — explicit native callback nonce policies

Opt-in `nativeSessionCallbackNoncePolicies` advertises a configured exact-callback exception map. `nativeSessionLogin.nonceValidation` is the default policy; `nonceValidationOverrides` maps configured callback URIs to `OPTIONAL`. Unlisted callbacks retain REQUIRED. An OPTIONAL callback permits the legacy four-field PKCE session exchange; a supplied expectedNonce is always validated. The extension is absent unless explicitly configured, preserving existing hosts. An opted-in configured callback cannot bypass native validation by omitting authenticationFlow. OAuth authorization codes remain bound to their exact redirect URI and PKCE verifier at the identity provider. This does not establish executable identity or grant scanner/device permissions.

Documented values only (no structural change, no version bump): `metaData.environmentValues` also publishes the build facts
of the running application, for a frontend's About dialog: `APP_ENVIRONMENT`, `APP_VERSION`, `APP_COMMIT`, `APP_BUILT_AT`,
`APP_STARTED_AT` (ISO-8601 instants) and `QQQ_VERSION`. The application sets them (`QQQ_ENV_<NAME>`, or the instance's
environment values in code); none is published unless set, and they reach signed-in users only. A client treats each as
optional text and leaves out what is absent.

## 1.10.0 — optional native provider logout and nonce validation

Adds conditional `nativeSessionLogout` and typed authentication metadata with explicit
`postLogoutRedirectUris`. An opt-in `POST /logout` request can return sensitive
`nativeLogoutData` for the authenticated cookie session after local invalidation.
Empty/legacy/TABLE logout stays local-only. Enabling this requires the private optional
session column, encryption configuration and explicit provider post-logout registration;
see [native provider logout](NATIVE-PROVIDER-LOGOUT.md). API 1.9 native login alone does
not promise this capability. Provider failure never substitutes for local invalidation.

Optional `nativeSessionLogin.requireNonceValidation` advertises
`nativeSessionNonceValidation` and `nativeSessionLogin.nonceValidation: REQUIRED`.
Native manageSession then requires the original `expectedNonce` and validates the
direct HTTPS ID-token response and matching access-token subject before session
creation. Existing web/TABLE and disabled-policy behavior remains unchanged.

Bug fix: when a backend step throws, the run keeps its original process ownership and step
list, so its owner can still resubmit the step or cancel it; another session stays denied.
The failure response is unchanged, and the failed step's partial values, records, one-time
secrets and audits are still discarded. This is not a rollback: values and records stored
before the failed step are not preserved either. No API or version change.

Record history (`POST /processes/GetAuditsForRecord/init`, the process named by
`clientCapabilities.audits.processName`) is read a page at a time. A client asks for a page with
the process values `pageSize` (audits on a page, 1 to 1000) and `skip` (audits before the page,
default 0). The response values then hold `audits` (unchanged shape: one row per audit detail,
its fields under `auditDetail.`; every detail of exactly the page's audits, newest first unless
`isSortAscending`), `auditCount` (the audits the record has), `hasMore`, and the `pageSize` and
`skip` that were used. The next page is at `skip + pageSize`. A client that sends no `pageSize`
is answered as before: the first `limit` rows (default 1000) and `distinctCount` (the rows the
history has) only when that limit was reached; it now also gets `hasMore`. A server without
pages ignores `pageSize` and returns no `auditCount`, which is how a client tells. With field
access enforced, the response no longer costs two lookups per row. Process values are not part
of the OpenAPI document: no API or version change.

Bug fix: the record of a write (`POST /table/{tableName}`, `PATCH /table/{tableName}/{primaryKey}`)
reaches the application's table customizers and validations with the types of the table's
fields, whatever the request carried: the primary key from the path and the values of a
multipart body are no longer handed over as text. A value that cannot be given the type of its
field is answered with 400 `BAD_REQUEST` and a message that names the field and does not repeat
the value, and nothing is stored; so is a `primaryKey` that is no key of the table (it was 500)
and an `expectedVersion` that is no version of it. A `BOOLEAN` field takes `true`, `false`,
`yes`, `no`, `y`, `n`, `1` and `0` (text of any case, or the numbers 1 and 0); other text and
other numbers are refused, where text was stored as false. Blank text for a field that is not
text is no value. The `record.values` a write returns are the typed values (`"quantity": 7`
where a form's `"7"` was echoed, a date-time to microseconds), as a read returns them.
Behaviour change: a write of a table that does not have the capability for it
(`POST /table/{tableName}` without `TABLE_INSERT`, `PATCH /table/{tableName}/{primaryKey}` without
`TABLE_UPDATE`, `DELETE /table/{tableName}/{primaryKey}` without `TABLE_DELETE`) is answered with
403 and a message that says which write the table does not take; nothing is read or written and
no customizer is called. The table's metadata has always listed its capabilities, and a client
that offers only the writes listed there never makes such a request. The capabilities listed are
the ones this session has: one a table personalizer takes away is not listed and its write is
answered with 403. Records sent in `associations` are held to their own table's capabilities
(insert for a record without a key, update for one with a key, delete for a stored record the
association is sent without): the request is answered with 403 naming the table, and neither the
parent nor any record under it is written. A client does not send the association of a table
whose metadata does not list the write.
No change to the document: no API or version change.

Behaviour change: a save does not change a field the table's metadata says is not editable
(`isEditable: false`). Refused: `PATCH /table/{tableName}/{primaryKey}` with a value for such a
field that differs from the stored one is answered with 400 `BAD_REQUEST`, `<Label> cannot be
changed.` (the value is not repeated) and a `fieldErrors` entry that names the field, and nothing
of the save is stored. A value that cannot be compared is answered with the same 400, whatever it
is: for a table the session may not read, and a field it is not shown. An associated record with
a key in the same request is held to the same rule and refuses its parent. A record that does
not exist, or that the session cannot read, is answered with 404 as it is without such a value.
Not refused: a value equal to the stored one, which is accepted and ignored, so a client that
sends a whole record back keeps working (text is compared whatever its line endings: a form sends
a line break as CR LF); the primary key and the modify date; and `POST /table/{tableName}`, which
is not held to the rule: a create, a copy and an associated record without a key are stored with
the values they carry for such a field, as before (the server still sets the create date and the
modify date, and the name of an uploaded file is still set by the route). A client shows such a
field read-only where a record is edited.
Behaviour change: `POST /processes/{processName}/init` and `POST
/processes/{processName}/{processUUID}/step/{stepName}` answer with their error response (`type`
`ERROR`, `Process input [destinationTable] is configured by the server and cannot be supplied by
a user.`) to a request whose `values` carry `sourceTable` or `destinationTable`, for a process built on the streamed
ETL process (the bulk insert, edit and delete of a table among them): the tables of such a process
are declared by the process. The values are still in the process state a response carries. No change to the document: no API or
version change.

Behaviour change: `POST /processes/{processName}/jobs` runs the job on the tables of its process.
What the request's `values` carry for an input the process says the server configures
(`sourceTable` and `destinationTable` of a streamed process, the code references `extract`,
`transform` and `load`, and any input the process declares not editable) is not used: the job is
stored and run with what the process declares. The request is not refused for carrying them, so
a client may send back the values a run of the process holds, as "Run in background" does (a
launch that carried the code references of a run used to fail when the job ran). Where the
application has a field access resolver, a launch whose `filter` (or a filter among its `values`)
uses a field the session may not use, or whose `values` name such a field for a bulk edit, is
answered with 403 and no job is stored, as the same values are refused by `init`. No change to
the document: no API or version change.

The UI/UX API is `/qqq/v1` (`qqq-middleware-javalin`, `specs/v1`). It is the only API that drives a
UI (Next today; CLI, TUI and native iOS clients later), and it is semantically versioned
independently of QQQ's own release version.

## Rules

- **Version format.** `info.version` in `openapi/v1/openapi.yaml`, `GET /qqq/v1/version`
  (`apiVersion`) and `MiddlewareVersionV1.SEMANTIC_VERSION` are all `MAJOR.MINOR.PATCH`.
  MAJOR always equals the URL version: every `1.x.y` is served at `/qqq/v1`.
- **MINOR: additive changes.** New operations, new optional parameters, new response properties,
  new schemas, new enum values, and new extensions. A client built against `1.x` keeps working with
  any server `1.y` where `y >= x`.
- **PATCH: fixes.** Behaviour fixes and corrections to the document that change no structure, such
  as descriptions or examples. A PATCH bump is optional for documentation-only changes, which the
  contract test does not count as a change.
- **Breaking changes need a new URL version (`/qqq/v2`).** These include removing or renaming an
  operation, parameter, property, schema, enum value or response code; changing a type or format;
  and making something required that was optional. v1 and v2 are then served side by side, and v1
  gets a sunset date here.
- **One bump per QQQ release, not per PR.** All additive changes between two releases share one
  MINOR. The contract test compares against the last *released* document (`baseline.yaml`), so
  the version only has to be above the released one. Later PRs in the same release add their notes
  to the open entry below.
- **Clients must tolerate additions.** Ignore unknown properties, and treat unknown enum values as
  "other" (see `UI-API-CLIENTS.md`).
- **Extensions.** Each extension (module or qbit, registered through
  `MiddlewareSpecExtensionsMetaData`) carries its own semver under the same rules. Its document
  is committed in its own repo at `src/main/resources/openapi/qqq-v1/{name}.yaml` and checked with
  `UiApiContract.check(...)`. `GET /qqq/v1/version` lists every registered extension with its
  version.

## Enforcement

`UiApiContractTest` (qqq-middleware-javalin) runs in every build. It fails when:
1. the committed `openapi.yaml` differs from the document generated from the code (regenerate with
   `PublishAPI -r <repo root>`);
2. any change from `openapi/v1/baseline.yaml` (the document as of the last release) to
   `openapi.yaml` is breaking (`OpenApiCompatibilityChecker`);
3. the document changed structurally since the baseline but `info.version` was not raised above
   the baseline's;
4. `info.version` is not semver, or its MAJOR is not 1.

The API-aware routes (`ApiAwareMiddlewareVersionV1`, qqq-middleware-api) serve the same core
operations under `/qqq/v1/{applicationApiPath}/{applicationApiVersion}/`, so any change to a core
operation also changes `qqq-middleware-api/src/main/resources/openapi/v1/api-aware.yaml`.
`ApiAwareUiApiContractTest` fails until it is regenerated: run it with
`-Dqqq.uiApi.regenerate=true`.

When cutting an RC or GA, the release captain refreshes the baseline with
`PublishAPI -r <repo root> --baseline`. Several additive PRs between releases can share one MINOR
bump.

Raw routes under `/qqq/v1` that have no spec are detected at startup (`UiApiRouteAuditor`).
Since 1.3.0 (#1159) such routes fail startup by default (strict mode). `withStrictUiApiRoutes(false)`
or `QQQ_UI_API_STRICT_ROUTES=false` only logs them, as a temporary opt-out.

## Extensions

| Extension | Prefix | Version | Owner |
|---|---|---|---|
| esb | `/esb` | 1.1.0 | qqq-esb (`EsbJavalinMetaDataProducer`) |
| health | `/health` | 1.1.0 | qqq-middleware-javalin (`HealthJavalinMetaDataProducer`) |

## Legacy unversioned routes (deprecated)

The unversioned `QJavalinImplementation` routes (`/metaData`, `/data/...`, `/processes/...`,
`/widget/...`, `/possibleValues/...`, `/download/...`, `/reports/...`, `/serverInfo`,
`/manageSession`) are the Material Dashboard's API. They are **deprecated as of 2026-10-13**.
Next UI makes no calls to them (see `UI-API-AUDIT.md`).

- Every response from them carries `Deprecation: @1760313600` (RFC 9745) and
  `Link: </qqq/v1/openapi.html>; rel="successor-version"`.
- The first call to each route family is logged at INFO.
- **Off by default** (QRun-IO/qqq#1152): `QApplicationJavalinServer.serveLegacyUnversionedMiddlewareAPI`
  defaults to false, so a server that does not opt in answers 404 on these routes. An application
  that serves the Material Dashboard must opt in with `withServeLegacyUnversionedMiddlewareAPI(true)`;
  the server logs a warning when it serves the Material Dashboard without them.
- **Sunset:** they are removed together with the Material Dashboard. No date is set yet; it will be
  announced here.

## Versions

### 1.9.0 (unreleased) - explicit native cookie-session login

- `GET /metaData/authentication` optionally includes typed `values.nativeSessionLogin`
  for configured OAuth2 applications: fixed `AUTHORIZATION_CODE_PKCE_SESSION` flow,
  `S256`, fixed `prompt: login`, explicit public HTTPS issuer/discovery URL and an exact callback allowlist.
  It uses existing `values.clientId` and `values.scopes`; it is distinct from the
  separate native bearer client. No configuration means no descriptor or
  `nativeSessionLogin` feature in `GET /version`.
- `POST /manageSession` accepts optional `authenticationFlow` to select that
  advertised flow. Unknown/unconfigured flows, invalid PKCE verifiers, unlisted
  callbacks and mixed credentials are rejected before provider exchange. Requests
  without the marker retain existing web, TABLE_BASED, Auth0 and resume behavior.
- See [NATIVE-SESSION-LOGIN.md](NATIVE-SESSION-LOGIN.md) for configuration and the
  native client contract. Existing release baselines remain unchanged.
### 1.9.0 (next QQQ 4.1 release) - terminal client findings and native-client contract fixes

Fixes for issues found while building the terminal clients (`qqq-cli`) and native clients.

- **`tableVariant` on insert, update and delete** (#1351): `POST /table/{tableName}`,
  `PATCH /table/{tableName}/{primaryKey}` and `DELETE /table/{tableName}/{primaryKey}` accept the
  optional `tableVariant` query parameter (a JSON object with `type` and `id`, as on get) and write
  to that variant. A value that is not a JSON object answers 400.
- **Export request errors are 400** (#1345, behaviour fix, no schema change): `POST
  /table/{tableName}/export` answers 400 `BAD_REQUEST` (was 500) for an unsupported or missing
  `format` and for an unknown or unqueryable name in `fieldNames`, with `fieldErrors` naming
  `format` or `fieldNames`. `fieldErrors` is now filled for any bad request that names its fields.
- **Export joins** (#1352): the `exportTable` body accepts `joins` (QueryJoin objects, as in
  query requests), and `fieldNames` may name a joined field as `joinTableOrAlias.fieldName`. A
  joined name whose table is not among the joins is joined automatically (LEFT) when the instance
  can join it (before, only exposed joins worked, so e.g. `pet.name` on `person` answered 500); a
  table that cannot be joined answers 400 with a `joins` field error.
- **Possible-value ids are checked** (#1338, behaviour fix, no schema change): an `ids` entry
  that is not a number, for a table source whose id field is numeric, answers 400 with an `ids`
  field error (was a 500 from the failed query on RDBMS backends).
- **Malformed process UUID on cancel is 400** (#1346, behaviour fix): `POST
  /processes/{processName}/{processUUID}/cancel` answers 400 with a `processUUID` field error (was
  500) when the UUID is malformed. A cancelled run keeps its state, but cancelling is terminal: a
  further step on it answers 400 ("This process was cancelled, so it cannot run any more steps.")
  and cancelling it again is a no-op (see `SampleProcessCancellationContractTest`).
- **`stepProcess` declares `isStepBack`** (#1347): the optional boolean query parameter it already
  honored (go back: restart at the named back step).
- **Url-encoded process bodies** (#1336): `initProcess` and `stepProcess` also declare an
  `application/x-www-form-urlencoded` body (the multipart fields without file uploads), and read
  it; before, a url-encoded `values` was silently ignored. The in-process invoker
  (`UiApiInvoker`) still sends form fields to them as multipart.
- **`GET /version` features reflect what is installed** (#1337, #1343, behaviour fix):
  `durableJobs` is listed only when the durable jobs tables are installed (the `/jobs` routes are
  bound only then), and `recordSearch` only when a record search provider is configured or some
  table declares search fields. Deployments that have them see no change.
- **Null process values** (#1356, behaviour fix): a JSON `null` in a process init or step `values`
  is a cleared value (was a 500 "Non-serializable value in param map").
- **Criteria `options`** (#1358): `FilterCriteria` declares `options`, an array of option names
  (today `CASE_INSENSITIVE`, which makes string operators such as `CONTAINS` match regardless of
  case on any backend), and the server reads it (before, it was silently dropped). An unknown name
  answers 400 with an `options` field error.
- **Realtime events keep empty values** (#1354, behaviour fix, no schema change): the stream
  serialises event data omitting only nulls, so an empty list (e.g. `presence.changed`
  `viewers: []`, or an empty `fields` on `record.*`), an empty object or an empty string is sent
  instead of the key being dropped.
- **`WidgetDataMultiStatistics.statisticsGroupData`** is typed (#1353): each group has `header`,
  `subheader`, `icon`, `iconColor` and `statisticList` (`label`, `value`, `url`). The list name is
  `statisticList`, singular, as the server has always sent it and the web UI reads it; no payload
  changed.
- **`TABLE_BASED` native sign-in** (#1342, behaviour fix, no schema change): after
  `POST /manageSession` with `Authorization: Basic`, a client may send the session uuid as
  `Authorization: Bearer {uuid}` (before, only the `sessionUUID`/`sessionId` cookies were read).
  The `manageSession` description and `UI-API-CLIENTS.md` section 7 give the recipe.
- **Possible-value search ignores case for table sources** (#1339, behaviour fix): `searchTerm`
  matched a table source's search fields by prefix with the backend's own case rule, so on H2 and
  PostgreSQL `can` did not find `Canada`. Table sources now match by prefix ignoring case, as enum
  and default custom sources already did. Matching stays by prefix (picker requests match
  anywhere), and the operations' `searchTerm` description now states the rule.
- **Documentation:** `getRecord` wraps its record as `{ record }` while `queryTable` lists bare
  records in `records` (#1340).

### 1.8.0 (QQQ 4.1.0-RC.17) - profiles and avatars
See [USER-PROFILE-AVATARS.md](USER-PROFILE-AVATARS.md).

- **`GET /avatars/{avatarId}`** (`getAvatar`): an avatar by its opaque id as a square PNG (`size` 32,
  64, 128 or 256; default 128) for any signed-in user; 404 when none (clients draw initials). A
  user's chosen Gravatar is fetched and re-encoded by the server. `v` (the version in an
  `avatarUrl`) makes it cacheable for a year; otherwise five minutes with an `ETag` (304).
  Hardened: `nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`, `Content-Disposition:
  inline`.
- **`POST /avatars/lookup`** (`lookupAvatars`): avatar URLs by user id (at most 200 per call).
- **`POST /manageSession`**: `values.user` adds `avatarUrl` and `displayName` when the application
  installs user profiles (`UserProfileMetaDataProvider`).
- **Preferences section `profile`** (core): `avatar` (photo), `displayName`, and `useGravatar` when
  the application allows Gravatar.
- **`FieldAdornment.values`** for FILE_UPLOAD: `valueIsUploadRef` (upload with `POST /uploads`, send
  the ref as the value; the value read back is a URL), `accept`, `maxBytes` and `imageShape`.
- `GET /version` features add `avatars`, but only when the application installs user profiles.

### 1.7.0 (QQQ 4.1.0-RC.16) - navigation sections and search aliases

- Published `AppSection.apps` for child app names.
- Added `AppSection.role` (PRIMARY/HISTORY/SETTINGS/GROUP) and `collapsedByDefault`.
- Added `keywords` on `AppTreeNode` and `AppMetaData`.
- Validator accepts apps-only sections and checks child app membership and uniqueness.
- Client rules: a GROUP section is a heading, never a destination (no page, URL or breadcrumb level).
  Clients never re-sort server order. SETTINGS is collapsed unless the user expands it (honor an explicit
  `collapsedByDefault` override). Match search on label + keywords + ancestor labels; never display keywords as labels.
- Standard preference section `keyboard` (`singleKeyShortcuts`, default on) for WCAG 2.1.4, served by the
  existing `/preferences` operations when an application registers it (`KeyboardPreferences`); no new operation.

### Next release (QQQ 4.1.0-RC.16; merges into that release's version entry)

- **Audits capability (behaviour fix, no schema change).** `clientCapabilities.audits.available`
  no longer requires an audit level other than `NONE`: it requires that the user can read the
  table, and can run `GetAuditsForRecord` or read the `audit` table. `level` is informational (a
  table at level `NONE` gets no automatic audits, but code can still write audits for its
  records).
- **Security fix: audits required table read permission only on paper.** `GetAuditsForRecord`
  returned a record's audit rows (who changed it, when, messages) to any user allowed to run
  the process, even without read permission on the audited table; only field-level details were
  filtered. It now refuses (permission denied, HTTP 403) a table the user may not read, or an
  unknown table.

### 1.6.0 (QQQ 4.1.0-RC.15) - native clients
Ready for CLI, TUI and native clients (see `UI-API-CLIENTS.md`).

- Typed widget scalars, chart datasets and subheaders, child records and metadata, process metadata, records, and composite styles.
- Documented adornment and frontend-component values, menu values, weekday arguments and realtime event data.
- Added `Icon.semanticName` and `iconSemanticName` beside Material UI names; unknown names have no semantic mapping.
- Added server-computed `footerText`, `text`, `contentAsText` and `overlayText` alongside display HTML.
- Added `supplementalInstanceMetaData.uiSettings` for process, record-view, weekday and color/font settings; legacy Material Dashboard settings are deprecated in the schema.
- Retained documented extension maps and added an explicit open-map regression allow-list. [Validation record](UI-API-TYPED-SESSION.md).

- **Bearer authentication.** Every secured operation now accepts any one of three security
  schemes: the `sessionUuidCookie` (web), `bearerAuth` (`Authorization: Bearer <token>`) and
  `oauth2` (documented flows). A bearer token is either an OAuth2 access token (JWT) from the app's
  provider, verified against the provider's JWKS (signature with RS/PS/ES algorithms only, exact
  issuer, audience, `exp`/`nbf`), or a session UUID from `POST /manageSession`. A JWT gives the same
  user, permissions and credential scope as a web sign-in (the same authentication customizer runs).
  Bearer sessions are stateless: no cookie is set, and they end at the token's `exp`. Bearer JWTs are
  **opt-in** (`OAuth2AuthenticationMetaData.bearerTokensEnabled`, default false). Only access tokens
  are accepted (ID tokens, with `nonce`/`at_hash` or without `scope`/`azp`/`client_id`, are refused),
  with a bounded lifetime (`bearerTokenMaxLifetimeSeconds`, default one day). The token's issuer must
  be configured before any discovery, a discovered issuer must equal the configured one, and failed
  discovery is cached with backoff. `POST /manageSession` never turns a bearer JWT into a cookie
  session. Machine tokens without `sub` need `bearerMachineTokenUsernameSubject`.
- `GET /metaData/authentication` OAuth2 values add `nativeClientId` and `nativeClientBaseUrl` (the
  public client and issuer for native clients) and `bearerTokensAccepted`.
- **operationIds.** Every operation has a stable `operationId` (core names in `UiApiOperationIds`;
  extension operations get one derived from method and path). The contract check now fails on a
  missing, duplicate or non-camelCase operationId, and on any change to a released operationId.
  A credential scope's `operationIds` may name operations by either form (`METHOD /path` or the
  operationId).
- **Tags and servers.** The document lists its `tags` (extension operations are tagged with the
  extension name) and a relative `servers` entry.
- **One error schema.** `BasicErrorResponseV1` is the error body of every operation, core and
  extensions: `error` (kept), plus `code` (BAD_REQUEST, UNAUTHENTICATED, PERMISSION_DENIED,
  NOT_FOUND, CONFLICT, RATE_LIMITED, INTERNAL_ERROR, ERROR), `message`, `fieldErrors[]` and
  `traceId` (also the `X-QQQ-Trace-Id` response header; a safe client `X-Request-Id` is reused).
  Every operation declares 400, 404, 409 and 429, and secured operations 401 and 403, with this
  schema. Every extension document carries the schema.
- Added `GET /branding/{role}` (`logo`, `icon`; no session): the app's declared branding image, so a
  login screen or a standalone frontend server needs no route outside `/qqq/v1` (#1035).
- The contract check also fails on a dangling `$ref`; this fixed the API-aware document, whose
  bulk-load schemas were missing, and the `$ref: null` that content-less responses (204) had.
- Fixed: `GET /metaData/authentication` `values` is an `anyOf` (was `oneOf`, which no OAuth2 or
  Auth0 answer could satisfy, because the empty shape matches every object).
- An unknown path under `/qqq/v1` answers a JSON 404 (`BasicErrorResponseV1`, code `NOT_FOUND`)
  instead of the single-page app's HTML, so API clients can parse every answer.
- Extensions esb and health 1.1.0: operationIds, tags and the standard error responses.
- **Typed table capabilities.** `GET /metaData/table/{tableName}` adds `clientCapabilities`
  (`TableCapabilitiesV1`): `savedViews` (query/store/delete process names), `audits` (level, and the
  process or the audit tables to read them with), `sharing` (list/insert/edit/delete process
  names, for shareable tables) and `bulkInsert`/`bulkEdit`/`bulkEditWithFile`/`bulkDelete`
  (`ProcessCapabilityV1`). Each is computed for the current user, so clients no longer hard-code
  process names. (The existing `capabilities` list of backend capabilities is unchanged.)
- **Field validation rules.** Each field adds `validation` (`FieldValidationV1`): `required`,
  `maxLength` with `tooLongBehavior`, `minValue`/`maxValue` with `minInclusive`/`maxInclusive`
  (only ranges the server refuses), and `pattern` with `patternMessage`. Core adds
  `ValuePatternBehavior` (a field must match a regular expression), enforced on insert and update.

### 1.5.0 (QQQ 4.1.0-RC.9)
- Fixed: `GET /table/{tableName}/apis` answered 500 on a server, because `GET /table/{tableName}/{primaryKey}`
  was registered first and took the request (Javalin matches routes in registration order). The
  table APIs operation is now registered before the record get, and `MiddlewareVersionV1RouteOrderTest`
  fails the build whenever a parameter route would shadow a later literal route.
- Output delivery:
  - Added `GET /delivery/destinations`, `POST /delivery/destinations/{name}/targets`
    (`{chosen: {...}}`), and `GET /delivery/output/{logId}`. Discovery and target
    selection use the authenticated user's permissions; hidden and unknown names
    both return 404.
  - Stored output is available only to its owner or `output_delivery.admin`.
    Responses stream directly from storage, with multiple files streamed as ZIP.
  - Added the `delivery` feature and reserved core route prefix. Published complete
    request, destination, target-step and binary-response schemas.
- `baseline.yaml` is now the RC.8 document (1.4.0).

### 1.4.0 (QQQ 4.1.0-RC.8)
- Added `GET /jobs`, `GET /jobs/{jobId}`, `GET /jobs/{jobId}/progress`,
  `POST /jobs/{jobId}/cancel`, `POST /jobs/{jobId}/retry`, and `POST /jobs/track`.
  These routes require the durable jobs tables, `jobs_job.read`, and the owner record lock.
  `scope=all` requires `jobs_admin`; hidden jobs return 404 and invalid transitions return 409.
  `/jobs` is reserved for core routes.
- Added `JobSummaryV1`, `JobDetailV1`, `JobProgressV1`, `JobPhaseV1`, `JobLogLineV1`,
  `JobListResponseV1`, `JobProgressPollV1`, `JobTrackRequestV1`, and `JobActionResponseV1`.
  Poll responses include a twenty-id overlap; clients deduplicate lines by id.
- Added weighted phases, byte/count progress, monotonic attempt percentages, and sliding-window ETA.
  `jobs_job.percentDone` is an INTEGER rounded down; snapshots retain fractional precision.
  `jobs_log` inherits the job lock and is append-only for users. Every line is redacted.
  Oldest INFO/DEBUG entries over `logMaxLines` (default 2000) are pruned and counted in `logDropped`;
  WARN/ERROR are retained even if they alone exceed the cap.
- Progress and log flushes use a separate lease-fenced transaction. Reclaim preserves attempt
  logs and resets live progress to committed work; completion adds a final line and 100 percent.
- Added `INLINE` tracking of already-running foreground processes. The owning pod mirrors status
  each second; loss of its heartbeat fails the job with an explanation that foreground work cannot
  resume. Chunk workers never claim INLINE jobs.
- Running process status gains optional `progress` and redacted `logTail` (last 200 lines).
  Existing async callbacks adapt to durable progress. `RealtimeJobProgressEventV1` includes
  optional `currentPhase`, `percent`, `message`, `bytesDone`, `bytesTotal`, and `logSeq`.
- Added the core extension `health` 1.0.0 (central health monitoring, `docs/specs/HEALTH.md`):
  `GET /health/summary`, `GET /health/components/{name}`, `GET /health/checks/{name}/history` and
  `POST /health/checks/{name}/run`, with `Health...V1` schemas. It is registered when an app adds
  `HealthMonitoringMetaData`; `/health` joins `ESTABLISHED_PREFIXES`. The core document is unchanged.
- Added `POST /table/{tableName}/formAdjuster/{identifier}/{event}` (tag `Tables`, #1152): runs a
  table form's on-load or on-change adjuster and returns `FormAdjusterOutputV1`. It replaces the
  Material Dashboard module's unversioned `POST /material-dashboard-backend/form-adjuster/...`
  route for v1 clients. The adjuster runs in the caller's session (the legacy route runs it as the
  system user, unauthenticated), and the caller must be allowed to insert or edit records in the
  table. It answers 404 when the application registers no form adjusters.
- Added `GET /table/{tableName}/apis` (tag `Tables`, #1152): the application APIs that expose a
  table, with each API's versions, semantic versions and the path of the table's OpenAPI document
  in each (`TableApisResponseV1`). It replaces the unversioned `/apis.json?tableName=` and
  `{api}/versions.json` for v1 clients. Modules contribute through `TableApisProviderInterface`
  (found with `ServiceLoader`); `qqq-middleware-api` provides one. The caller must be allowed to
  read the table.
- Added `GET /table/{tableName}/apis/{apiName}/{version}/openapi` (tag `Tables`): the table's
  OpenAPI document in one version of an application API, through the UI API (replaces fetching
  `{api.path}{version}/{table}/openapi.json` from the API middleware). `TableApisProviderInterface`
  gains `getTableSpecJson`.
- The API-aware routes (`/qqq/v1/{applicationApiPath}/{applicationApiVersion}/...`,
  `ApiAwareMiddlewareVersionV1` in qqq-middleware-api) now have a committed document,
  `qqq-middleware-api/src/main/resources/openapi/v1/api-aware.yaml`, checked by
  `ApiAwareUiApiContractTest`, so clients can vendor it.
- `baseline.yaml` is now the RC.7 document (1.3.0).

### 1.3.0 (QQQ 4.1.0-RC.7)
- Added `UiApiRequest.withHeader(name, value)` for custom invocation headers; null values remove headers, and the invoker drops reserved credential, client-channel and request-metadata headers case-insensitively.
- Strict UI API routes are the default (#1159): startup fails when a route under `/qqq/v1` has no
  spec (core or extension). `QQQ_UI_API_STRICT_ROUTES=false` (or `withStrictUiApiRoutes(false)`)
  opts out temporarily. Applications must run the spec'd alerts, assistant and sql-workbench qbit
  releases.
- The assistant wall denies `audit*` (reads and writes) by default again; `withAssistantAuditReads()`
  is the host opt-in for reads. See the security record in UI-API-CLIENT-CHANNELS.md.
- Durable jobs (docs/specs/DURABLE-JOBS-AND-ASSISTED-BULK-LOAD.md):
  - Added `POST /processes/{processName}/jobs`: launch an eligible process as a durable background
    job (`ProcessJobLaunchResponseV1 {jobId, status}`). Over the per-user queue cap it returns
    429. From the `assistant` client channel the job is created `AWAITING_CONFIRMATION`.
  - Jobs are the standard tables `jobs_job`, `jobs_chunk`, `jobs_row_error`, `jobs_event` and
    `jobs_worker`, read with the table operations. Control actions are the record-action processes
    `jobsStart`, `jobsPause`, `jobsResume`, `jobsCancel`, `jobsRetryFailed`, `jobsRestart` and
    `jobsRunAgain`, run with the process operations.
  - The core feature `durableJobs` is listed by `GET /version`.
  - Added `POST /uploads` (multipart with one file, or the raw body plus a `fileName` query
    parameter): streams the file into the uploads storage table and returns `UploadRefResponseV1
    {ref, fileName, sizeBytes, contentType, expiresAt}`. The ref is opaque, bound to the caller, and
    expires (default 7 days); pass it in `uploadRefs` when launching a job.
  - Process metadata gains `durableJobEligible` and `durableJobAlways`, so clients can offer
    "Run in background".
  - A process run over `durableThresholdRows` (or `alwaysDurable`) no longer runs its execute step
    inline: the step returns at once with the value `durableJobId` and a summary line, and the job
    does the work.
- Process init/step responses now optionally include `oneTimeSecrets` using the shared
  `PreferenceSecretV1` schema, with `Cache-Control: no-store`. A synchronous step returns them
  in its own response; a step that went async hands them, once, to the first status poll that
  sees the job complete. Stored state exposes only `values.oneTimeSecretsMasked`.
  See `docs/misc/ProcessBackendSteps.adoc`.
- Extended preferences with `POST /preferences/{sectionName}/actions/{actionName}` and
  `PreferenceActionRequestV1`, `PreferenceActionResponseV1`, `PreferenceActionV1`, and
  `PreferenceSecretV1`. Section actions support SECTION/LIST/ROW scopes, typed inputs,
  confirmations and destructive styling; rows expose nullable `actionNames` permissions.
  Action input ENUM choices are included in section `possibleValues`. Responses include the
  reloaded section and optional one-time secrets with `Cache-Control: no-store`; clients must
  not store or log secrets. ROW actions can target only allowed rows loaded for the session user.
  Secrets use shared core `OneTimeSecret`; `PreferenceSecretV1` exposes `label`, `value`,
  `masked` and multiline `usageText` (replacing `help`). Sections publish `showInUserMenu`
  (default false) so clients can add a label/icon menu entry opening the section.
  Provider validation and storage share the trusted scope with the original session.
  The example `access-tokens` section is owned by qbit-authentik.
  Core also exposes the session-derived `getUserEmailAddress()` for preference providers.
- Added per-user preferences (`docs/USER-PREFERENCES.md`): `GET /preferences`,
  `GET /preferences/{sectionName}` and `PATCH /preferences/{sectionName}`. The schemas
  `PreferencesResponseV1`, `PreferenceSectionV1`, `PreferenceListV1`, `PreferenceRowV1`
  and `PreferenceSectionPatchRequestV1` describe typed fields, fixed rows, inline ENUM
  choices and partial updates scoped to the signed-in user. `preferences` is a core
  feature and `/preferences` is reserved by core.
- AI tool kernel data access goes through the UI API. `AiToolKernelSettings.withDataGateway(new UiApiAiDataGateway(...))` makes every query, count, get, search and widget render a `/qqq/v1` call, made as the user through the assistant channel. `CoreAiDataGateway` remains the default for other kernels. The assistant wall keeps `audit*` hidden by default; a host opts in to reads with `withAssistantAuditReads()`, and audits are never writable by the assistant (see UI-API-CLIENT-CHANNELS.md, security record).
- Scoped credentials: `QSession.credentialScope` (`QCredentialScope`) narrows a session to the apps, tables, processes, reports, widgets and operations it lists, optionally read-only.
  - It is intersected with the user's live permissions.
  - The session's client channel is `token:<id>`; "token" is a new default channel.
  - Access tokens from qbit-authentik set it.
- In-app help (docs/HELP-CONTENT.md):
  - Typed `HelpContentV1` entries and slot maps across all existing help properties; new `helpContents` maps on apps, processes and reports. Targeting fields remain server-only.
  - Added secured `GET /help/search?q=&limit=` with ranked results, canonical keys, summaries, long help and application-relative links (default 20, maximum 50).
  - Added `GET /help/coverage?kind=&missingOnly=&parentKey=` for users with INSERT or EDIT permission on `helpContent`; includes hidden targets and scoped totals before the missing-only filter.
  - Per-session permission and client-channel targeting, safe Markdown rendering and cross-node reload. `GET /version` advertises the `help` feature.
- Added JVM-local loopback-only session tokens, streamed responses and multipart uploads to `UiApiInvoker`.
- Added the assisted bulk-load operations (tag `Bulk Load`, design spec #1171 section 3.2):
  `GET /bulkLoad/uploads/{uploadRef}/profile`, `POST /bulkLoad/{tableName}/suggestMapping` and
  `POST /bulkLoad/{tableName}/validate` (a dry run through the table's bulk-insert process; nothing
  is stored). Uploads are read through `BulkLoadUploadSources` by their opaque ref, as the session
  user. The `X-QQQ-AI-Route: hipaa` request header allows sample values of classified and unmapped
  columns; without it they are left out.
- Added contingent field metadata: `possibleValueSourceDependsOn` lists explicit and
  inferred input dependencies; `possibleValueSourceDependencyBehavior` defaults to
  `DISABLE_UNTIL_SET`. Both properties are absent for non-contingent fields.
- Added `SHOW_ALL_UNTIL_SET`: FORM searches omit missing-input criteria while
  retaining criteria for supplied inputs. FILTER searches remain unrestricted by
  missing inputs; use-case parsing is consistent and case-insensitive.
- User-sourced table writes validate contingent choices in batches, including
  partial updates and custom providers; fields can opt out with
  `validatePossibleValueSourceOnWrite(false)`. SYSTEM writes are excluded.
  See [Contingent possible values](CONTINGENT-POSSIBLE-VALUES.md) for examples,
  frontend obligations, sample fixtures and the process-step validation limitation.
- `baseline.yaml` was the RC.6 document (1.2.0) for this release; the in-app help, invoker, bulk-load
  and contingent-field additions above were first listed under 1.2.0 but merged after RC.6 was cut.

### 1.2.0 (QQQ 4.1.0-RC.6)
1.1.0 was never released; its additions ship here.
- Added typed `recordFeatures.ownership` and `builtInViews` to table metadata for
  ASSIGNMENT-enabled tables. The "My records" filter preserves `CurrentUser`
  expression objects (`type: CurrentUser`, displayed as "Me"). Core also resolves
  `${currentUser}` filter values per session; a missing user matches no records.
- Secured data (field access tiers, docs/SECURED-DATA.md):
  - Field policy enforcement is independent of table-permission opt-in, and the assistant uses the same field decision with its default channel policy.
  - Field metadata adds `accessTier` (FULL, REVEALABLE, MASKED, HIDDEN),
    `allowedFilterOperators`, and `isSortable`; table metadata adds `hasRestrictedFields`.
    HIDDEN fields are omitted and restricted fields are not editable.
  - Disallowed filters and sorting return 403 using the standard error body; exact-match
    policy refusals preserve the resolver's user-facing message.
  - Masked values and display values are strings, regardless of the underlying field type;
    masking applies to records, process results, structured widgets, exports, and audit details.
- Added `GET /version` (unsecured): the API semver, base path, supported majors, core features
  and registered extensions.
- Added the extension point: modules and qbits register endpoint specs
  (`MiddlewareSpecExtensionsMetaData`, `AbstractJsonEndpointSpec`); they are served under
  `/qqq/v1/qbit/{name}/...` (or an established prefix: `/esb`, `/alerts`, `/assistant`,
  `/sql-workbench`) and included in the served OpenAPI document. `UiApiInvoker` invokes spec'd
  operations in-process with the caller's credentials.
- `info.version` is now semver (it was `v1`).
- `POST /widget/{name}`: its response is now typed as `WidgetData`, a discriminated union (by
  `type`) of one schema per widget type, built from the backend's widget data classes. The request
  body is documented as string inputs, which may also be sent as query parameters.
  - This corrects the document to what the server always returned: the data itself, not a
    `{widgetData}` wrapper.
  - The contract test accepts the `$ref` change as a correction (`accepted-breaking-changes.txt`).
- `FieldAdornment.type` now lists every adornment type (adds FILE_UPLOAD and TOOLTIP).
  `FieldAdornment.values` documents its known keys.
- `FrontendComponent.type` now lists every component type (adds the three BULK_LOAD forms).
- Client channels (`docs/UI-API-CLIENT-CHANNELS.md`):
  - the `X-QQQ-Client: <channel>[/<detail>]` request header, checked against
    `ClientChannelsMetaData` (an unknown channel gets 400);
  - `GET /version` lists the accepted channels in `clientChannels`;
  - the channel is stored on the session and in audits (`audit.clientChannel`, opt-in);
  - channel deny rules: `QPermissionRules.withDeniedClients`, plus denied objects and patterns, with a
    default wall that keeps the assistant away from its own configuration, identity, permissions,
    audits, API keys, credentials and secrets.
- Added `docs/UI-API-CLIENTS.md`: how web, CLI, TUI and iOS clients render each type.
- Record collaboration (docs/COLLABORATION.md):
  - Table metadata gains `recordFeatures` (`RecordFeaturesV1`), and the metadata responses gain
    `metaDataGeneration`.
  - Added `GET /table/{tableName}/{primaryKey}/features` (`RecordFeatureSummaryV1`).
  - Added `GET /realtime/stream` (Server-Sent Events), with one schema per event type, and
    `POST /realtime/subscriptions`.
  - `PATCH /table/{tableName}/{primaryKey}` accepts an optional `expectedVersion`. A stale
    version returns 409 `RecordConflictV1`.
  - Core features `recordFeatures` and `realtime` are listed by `GET /version`.
- Added related-record pickers (`docs/RELATED-RECORD-PICKER.md`): the operations
  `POST /table/{tableName}/relatedRecordPicker/{pickerName}/query|prepare|add|remove` with the
  `RelatedRecordPicker{Query,Prepare,Add,Remove}ResponseV1` schemas, and the table metadata
  properties `relatedRecordPickers` (`RelatedRecordPicker` schema) and `quickCreateSectionName`.

**Accepted corrections.** A change the checker reports as breaking can be accepted only when it
corrects the document to the server's actual, unchanged behaviour. List it, with the reason, in
`openapi/v1/accepted-breaking-changes.txt`. The list is cleared when the baseline is refreshed.

### 1.0.0 (baseline)
- The 32 operations of QQQ 4.1.0-RC.5: authentication, session, metaData, tables (query, count,
  get, insert, update, delete, variants, export, possible values, developer mode), record search,
  widgets, processes (init, step, status, records, cancel, possible values), reports and
  downloads.
