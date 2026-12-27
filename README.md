# jpa-n-plus-one-detector

Detects JPA and Hibernate N+1 queries in tests and fails the build with the entity, the association and the line that caused them.

## The problem

An N+1 query passes every functional test and only hurts with real data. This library counts the statements that a block of test code sends through Hibernate, groups the repeated selects and reports the first frame outside Hibernate and the JDK that caused them.

## Install

The package is not published. Install it from the repository:

```
git clone https://github.com/Trysac/u502-jpa-n-plus-one-detector
cd u502-jpa-n-plus-one-detector
mvn install
```

Then depend on `io.github.trysac:jpa-n-plus-one-detector:0.1.0` with test scope. It requires Hibernate ORM 7.1 or later, Java 21 or later, and has no other runtime dependency beyond the standard library.

## Usage

```java
Map<String, Object> settings = new HashMap<>();
NPlusOneDetector detector = NPlusOneDetector.attach(settings).withThreshold(3).ignoring("audit_log");
// build the SessionFactory from these settings, then in a test:
detector.assertNoNPlusOne(() -> service.loadAuthorsWithBooks());
```

## Public API

- `NPlusOneDetector.attach(settings)` registers a Hibernate `StatementInspector` in the settings map. An inspector already present is chained; a non-instance value throws `NPlusOneException` with code `unsupported_inspector`.
- `withThreshold(int)` sets the number of repeated selects that makes a finding. The default is 2. A value below 2 throws `NPlusOneException` with code `invalid_threshold`.
- `ignoring(String...)` leaves out findings on the named tables; names compare without case.
- `run(Runnable)` returns an `NPlusOneReport` with `findings()`, `statementCount()` and `truncated()`. Each `Finding` has `sql()`, `table()`, `count()` and `location()`. Exceptions from the action propagate unchanged.
- `assertNoNPlusOne(Runnable)` throws `AssertionError` whose message starts with `N+1 detected: `.
- `SqlNormalizer.normalize(String)` masks string and number literals with `?` and collapses IN lists to `in (?)`. It throws `NPlusOneException` with code `sql_too_long` above 100000 characters.

## Limits

- Statements are captured only on the thread that calls `run`.
- At most 10000 statements are kept per run; beyond that the report is marked `truncated`.
- Only statements beginning with `select` can become findings.
- Each finding location is the first stack frame outside `org.hibernate.`, `java.`, `jdk.` and the detector itself.

## Why not a query-count assertion

The specification does not name a best-known alternative, so no comparison is made here.

## Out of scope

Production monitoring, other JPA providers, automatic fixes and second-level cache analysis.

## How to verify

```
mvn test
java scripts/Check.java
```

The tests run a real Hibernate session on an H2 in-memory database; no network is used.

## Security

See [docs/SECURITY.md](docs/SECURITY.md).

## License

MIT.
