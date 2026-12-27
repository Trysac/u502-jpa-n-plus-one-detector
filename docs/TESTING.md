# Testing

## Running

```sh
mvn test                  # JUnit 5 and jqwik tests
java scripts/Check.java   # the local gate runner
```

## Existing tests

All tests live in `src/test/java/io/github/trysac/jpa_n_plus_one_detector/`.

- `NPlusOneDetectorTest.java`: the detector without a database, using synthetic SQL strings. It covers attachment and inspector chaining, thresholds, ignored tables, ordering, quoted and unknown table names, non-select statements, exceptions and nested runs, the statement limit, long statements, two threads on one detector, and null arguments.
- `NPlusOneDetectorHibernateTest.java`: a real Hibernate session over H2 in memory. It covers statement capture, one finding from five lazy loads, no finding with `join fetch`, the assertion message, and two detectors on two threads with 50 rounds each.
- `SqlNormalizerTest.java`: literal masking, IN list collapsing, escaped quotes, decimals, identifiers with digits, whitespace and case, unterminated quotes, the length limit and long IN lists.
- `SqlNormalizerPropertiesTest.java`: jqwik properties: idempotence, and identical shape for any identifier or string value.
- `ModelTest.java`: `Finding` description and null checks, the defensive copy in `NPlusOneReport`, and rejection of negative counts.
- `TestDb.java` builds the H2 session factory with five authors and two books each; `Author.java` and `Book.java` are the test entities.

## Policy

- Tests exercise the public API and assert returned values, thrown exceptions and their messages.
- Tests use no network and no wall clock.

## Layout

Test sources are in `src/test/java/` in the library's package. No fixtures directory is present.
