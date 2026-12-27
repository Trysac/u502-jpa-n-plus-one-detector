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

Then depend on `io.github.trysac:jpa-n-plus-one-detector:0.1.0` with test scope. It requires Java 21 or later and Hibernate ORM 7.1 or later on the classpath. The library's compile-time dependencies are Hibernate Core and the Jakarta Persistence API, both declared in its `pom.xml`; add `hibernate-core` and `jakarta.persistence-api` to your own project as well, and `h2` if you use the example below (H2 is only a test dependency of this library).

## Usage

```java
import io.github.trysac.jpa_n_plus_one_detector.NPlusOneDetector;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;

public class NPlusOneExample {

  @Entity(name = "Author")
  static class Author {
    @Id long id;
    String name;
  }

  public static void main(String[] args) {
    Map<String, Object> settings = new HashMap<>();
    settings.put("jakarta.persistence.jdbc.url", "jdbc:h2:mem:example;DB_CLOSE_DELAY=-1");
    settings.put("jakarta.persistence.jdbc.user", "sa");
    settings.put("hibernate.hbm2ddl.auto", "create-drop");
    NPlusOneDetector detector =
        NPlusOneDetector.attach(settings).withThreshold(3).ignoring("audit_log");
    try (SessionFactory factory =
        new MetadataSources(new StandardServiceRegistryBuilder().applySettings(settings).build())
            .addAnnotatedClass(Author.class)
            .buildMetadata()
            .buildSessionFactory()) {
      detector.assertNoNPlusOne(
          () -> {
            try (var session = factory.openSession()) {
              session.createQuery("select a from Author a", Author.class).getResultList();
            }
          });
    }
  }
}
```

Replace the body of the action with the code under test; `assertNoNPlusOne` throws `AssertionError` when a select repeats at least the threshold number of times.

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

A plain total of statements also counts unrelated queries. This library groups selects by their normalized SQL and reports only the groups that repeat, with the place in the code that caused them. No other approach is compared here.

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
