# QQQ threat model

Release candidate 4.3.0 · [Release checklist](https://git.kof22.com/QRun-IO/qqq/issues/1414)

## What needs protection

QQQ turns application metadata into navigation, APIs, record actions and processes.
The most damaging failure would be serving one user's records, fields or process
rights to another user after a change of session, permissions or application graph.

## Actors and data flow

```mermaid
flowchart LR
    User[Web, terminal, mobile or API client] --> Handler[Host authentication and API handler]
    Handler --> Graph[Current request instance and metadata]
    Graph --> Action[QQQ actions and processes]
    Action --> Backend[(Configured backends)]
    Action --> Jobs[Background jobs and connectors]
```

The host controls authentication, session lifetime, trusted plugins, credentials and
backend selection. A signed-in user may submit arbitrary table names, IDs, field
lists, predicates, files and process input. Host code running inside the JVM can
access the application's backends. Install only trusted modules.

## External interfaces and assets

- UI and application APIs receive session cookies or scoped credentials and return
  metadata, records, files, job results and API descriptions. Protect credentials,
  user identity, field values and the existence of restricted tables.
- Application configuration, record backends, queues and external services cross
  deployment boundaries. Protect connection settings, process input and audit data.
  Restrict outbound connectors and isolate development credentials from production.
- Applications upgrading their schema must follow the
  [standard date migration](../../CHANGELOG.md) before starting upgraded processes.

## Threats by trust boundary

| Boundary | STRIDE category | Failure and impact | Control or verification |
| --- | --- | --- | --- |
| Client to API | Spoofing | A bearer caller acquires session privileges. High. | Keep credential scope through routing. Reject ambiguous bearer and cookie requests. See [operation scopes](../OPERATION-CREDENTIAL-SCOPES.md). |
| Filters to actions | Tampering | A nested condition broadens the requested records. High. | Intersect predicates with read locks. Compare query and count with an independently computed [allowed set](fuzzing.md). |
| Process to jobs | Repudiation | A background change loses its actor. High. | Keep the submitting identity, operation and result correlated in host audit records. Limit access to audit data. |
| Graph to response | Information disclosure | A cached description exposes another graph's fields. High. | Resolve the current instance for each request. Exercise API and discovery after switching instances in ApiImplementationTest. |
| Client to backend | Denial of service | Expensive searches or exports exhaust resources. High. | Configure request limits, backend timeouts and worker capacity. Fuzz tests exercise filter correctness within bounded inputs. |
| Record to process | Elevation of privilege | A client reuses an old action after revocation. Critical. | Recheck the current session, operation, record and field access at execution. Treat navigation as discoverability only. |

## Residual risk and evidence

A host can supply stale metadata or give trusted custom code excessive backend
rights. Review cross-session isolation, connection scope and direct API access on
each deployment. Exercise denied reads as well as allowed reads. An in-memory
filter check cannot establish database or HTTP behavior. Record any risk
acceptance and scan disposition in the release checklist. This review grants none.

## Review log

| Date | Candidate | Reviewer | Scope |
| --- | --- | --- | --- |
| 2026-12-19 | [cb69a090](https://git.kof22.com/QRun-IO/qqq/commit/cb69a090e8d6dc7150bdd38036b735f635886442) | OpenAI Codex, automated review | Request-scoped metadata, read restrictions and migration risk. Maintainer assessment tracked in #1414. |
