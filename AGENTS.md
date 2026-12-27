# qqq

Level: Installed by others

## Before editing

Read [README.md](README.md), [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_STYLE.md](CODE_STYLE.md) for setup and conventions on this branch.
For vulnerability reports, follow [SECURITY.md](SECURITY.md).

## Where to work

Key files and directories include `qqq-backend-core/`, `qqq-backend-module-api/`, `qqq-bom/`, `qqq-dev-tools/`.
For a shared API change, check its consumers and the affected module tests before verifying the full reactor.

## Checks

Check active profiles in `pom.xml` and use the test procedure for the affected module.
Update `CHANGELOG.md` for user-visible changes.
Run `git diff --check` and report failed or skipped checks, including any missing prerequisites.

## Differences

Check `.gitea/workflows/` and `.github/workflows/` separately before changing automation.
