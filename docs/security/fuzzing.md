# Query filter and read permission checks

The UI API accepts nested JSON filter expressions. The [test](../../qqq-backend-core/src/test/java/com/kingsrook/qqq/backend/core/actions/tables/QueryFilterScopeFuzzTest.java) generates up to fifteen groups of equality predicates on integer IDs and owner fields. Groups combine their own predicate and up to two children with AND or OR. The depth limit is three edges. Inputs include values absent from the table.

Eight synthetic records alternate between two owners. The session cycles through no access, each single owner and both owners. For each expression the test computes matching IDs directly from the generated integers, intersects them with the current owner set and compares the sorted IDs against QueryAction. CountAction receives a fresh parse of the same JSON and must return exactly that many rows. The calculation uses no QQQ predicate evaluator. The memory backend exercises ordinary QQQ read locks. Database and HTTP enforcement require their own integration tests.

## Replay

Run the following command from the repository root with Java 21. The default seed is 20261218. Use the seed and iteration from a failing assertion, with an iteration count greater than the failing zero-based index. The test rejects counts outside 1 through 65,536.

```sh
mvn -B -ntp -pl qqq-backend-core -am \
  '-Dtest=QueryFilterScopeFuzzTest#generatedFiltersRespectReadLocks' \
  -Dsurefire.failIfNoSpecifiedTests=false \
  -Dqqq.filterFuzzIterations=16384 -Dqqq.filterFuzzSeed=20261218 test
```

The [Gitea workflow](../../.gitea/workflows/build.yaml) runs 4,096 cases in the regular Maven build on each push. Review branches use the same check. The weekly and version-tag campaigns use 16,384 cases and require a nonempty test report with no skips. The tag job requires both campaigns. Before each minor or major release retain the extended report with the candidate evidence.

Minimize any failing synthetic example, add a named regression case and correct the issue before merging. Send potential data exposure findings through [private reporting](../../SECURITY.md). Use synthetic rows and keys only.
