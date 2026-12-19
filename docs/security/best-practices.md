# OpenSSF Best Practices assessment

QQQ is distributed as an open-source Product. Enrollment requires a verified project URL. No verified enrollment URL is recorded here. A maintainer must confirm the project identity and register or link the existing project. Record the URL in [assurance.json](assurance.json) and display its actual badge in the README. Do not claim a passing badge until the program confirms it.

| Area | Evidence for review | Remaining verification |
| --- | --- | --- |
| Participation | [Contributor instructions](../../CONTRIBUTING.md) and [license](../../LICENSE) | Review the public contribution path and governance. |
| Vulnerability reporting | [Security policy](../../SECURITY.md) | Check the private reporting channel and response process. |
| Testing | [Query and count checks](fuzzing.md) | Retain full reactor, database and browser results for the release commit. |
| Static analysis | [CI configuration](../../.gitea/workflows/build.yaml) | Confirm the hosted scanners ran on the candidate and triage their findings. |
| Release integrity | Pinned shared Maven release workflow | Verify the dependency tree, checksums, SBOM, rebuild and release records. |

The source repository and the public mirror have different visibility. Confirm the intended distribution policy before changing synchronization or disclosure settings.
