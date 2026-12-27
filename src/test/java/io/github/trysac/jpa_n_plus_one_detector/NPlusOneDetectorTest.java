package io.github.trysac.jpa_n_plus_one_detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests of the detector without a database. */
class NPlusOneDetectorTest {

  private static final String BOOKS = "select * from books where author_id=";

  private final Map<String, Object> settings = new HashMap<>();
  private final NPlusOneDetector detector = NPlusOneDetector.attach(settings);

  private void repeat(String prefix, int times) {
    for (int i = 0; i < times; i++) {
      detector.inspector().inspect(prefix + i);
    }
  }

  @Test
  void attachRegistersTheInspector() {
    assertSame(detector.inspector(), settings.get(AvailableSettings.STATEMENT_INSPECTOR));
  }

  @Test
  void repeatedSelectsGiveOneFinding() {
    NPlusOneReport report = detector.run(() -> repeat(BOOKS, 5));
    assertEquals(1, report.findings().size());
    Finding finding = report.findings().get(0);
    assertEquals(5, finding.count());
    assertEquals("books", finding.table());
    assertEquals("select * from books where author_id=?", finding.sql());
    assertEquals(5, report.statementCount());
    assertFalse(report.truncated());
    assertTrue(finding.location().startsWith(NPlusOneDetectorTest.class.getName() + "."));
    assertTrue(finding.location().contains("(NPlusOneDetectorTest.java:"));
  }

  @Test
  void belowTheThresholdIsNotAFinding() {
    assertEquals(0, detector.run(() -> repeat(BOOKS, 1)).findings().size());
    NPlusOneReport report =
        detector.run(
            () -> {
              detector.inspector().inspect("select * from a");
              detector.inspector().inspect("select * from b");
            });
    assertEquals(0, report.findings().size());
  }

  @Test
  void thresholdOneIsRejected() {
    NPlusOneException error =
        assertThrows(NPlusOneException.class, () -> detector.withThreshold(1));
    assertEquals("threshold must be at least 2", error.getMessage());
    assertEquals("invalid_threshold", error.code());
    assertThrows(IllegalArgumentException.class, () -> detector.withThreshold(1));
  }

  @Test
  void customThresholdApplies() {
    detector.withThreshold(3);
    assertEquals(0, detector.run(() -> repeat(BOOKS, 2)).findings().size());
    assertEquals(1, detector.run(() -> repeat(BOOKS, 3)).findings().size());
  }

  @Test
  void assertNoNPlusOneFailsWithDetails() {
    AssertionError error =
        assertThrows(AssertionError.class, () -> detector.assertNoNPlusOne(() -> repeat(BOOKS, 5)));
    String message = error.getMessage();
    assertTrue(message.startsWith("N+1 detected: "));
    assertTrue(message.contains("select * from books where author_id=?"));
    assertTrue(message.contains("count=5"));
    assertTrue(message.contains("NPlusOneDetectorTest.repeat(NPlusOneDetectorTest.java:"));
  }

  @Test
  void locationHasTheExactFormat() {
    NPlusOneReport report = detector.run(() -> repeat(BOOKS, 2));
    assertTrue(
        report
            .findings()
            .get(0)
            .location()
            .matches(
                "io\\.github\\.trysac\\.jpa_n_plus_one_detector\\.NPlusOneDetectorTest"
                    + "\\.repeat\\(NPlusOneDetectorTest\\.java:\\d+\\)"));
  }

  @Test
  void assertNoNPlusOnePassesWithoutRepeats() {
    detector.assertNoNPlusOne(() -> repeat(BOOKS, 1));
  }

  @Test
  @DisplayName("an ignored table gives no finding")
  void anIgnoredTableGivesNoFinding() {
    detector.ignoring("BOOKS");
    NPlusOneReport report =
        detector.run(
            () -> {
              repeat(BOOKS, 3);
              repeat("select * from reviews where id=", 2);
            });
    assertEquals(1, report.findings().size());
    assertEquals("reviews", report.findings().get(0).table());
  }

  @Test
  void mostRepeatedFindingComesFirst() {
    NPlusOneReport report =
        detector.run(
            () -> {
              repeat("select * from a where id=", 2);
              repeat("select * from b where id=", 3);
            });
    assertEquals("b", report.findings().get(0).table());
    assertEquals("a", report.findings().get(1).table());
  }

  @Test
  void quotedAndUnknownTables() {
    NPlusOneReport quoted =
        detector.run(() -> repeat("select * from public.\"Books\" b where b.x=", 2));
    assertEquals("books", quoted.findings().get(0).table());
    NPlusOneReport unknown = detector.run(() -> repeat("select 1+", 2));
    assertEquals("unknown", unknown.findings().get(0).table());
  }

  @Test
  void nonSelectStatementsAreCountedButNeverFindings() {
    NPlusOneReport report = detector.run(() -> repeat("insert into books values (", 3));
    assertEquals(3, report.statementCount());
    assertEquals(0, report.findings().size());
  }

  @Test
  void anExceptionReachesTheCallerAndTheNextRunStartsEmpty() {
    IllegalStateException boom = new IllegalStateException("boom");
    IllegalStateException thrown =
        assertThrows(
            IllegalStateException.class,
            () ->
                detector.run(
                    () -> {
                      repeat(BOOKS, 3);
                      throw boom;
                    }));
    assertSame(boom, thrown);
    detector.inspector().inspect("select 1");
    NPlusOneReport next = detector.run(() -> {});
    assertEquals(0, next.statementCount());
  }

  @Test
  void nestedRunsKeepTheirOwnStatements() {
    NPlusOneReport[] inner = new NPlusOneReport[1];
    NPlusOneReport outer =
        detector.run(
            () -> {
              repeat("select * from a where id=", 2);
              inner[0] = detector.run(() -> repeat(BOOKS, 3));
            });
    assertEquals(2, outer.statementCount());
    assertEquals(3, inner[0].statementCount());
  }

  @Test
  void captureStopsAtTheLimit() {
    NPlusOneReport report =
        detector.run(() -> repeat("select 1 from t where x=", NPlusOneDetector.MAX_STATEMENTS + 1));
    assertTrue(report.truncated());
    assertEquals(NPlusOneDetector.MAX_STATEMENTS, report.statementCount());
  }

  @Test
  void veryLongStatementsAreBounded() {
    String longSql = "select * from t where x='" + "a".repeat(SqlNormalizer.MAX_LENGTH * 2) + "'";
    NPlusOneReport report =
        detector.run(
            () -> {
              detector.inspector().inspect(longSql);
              detector.inspector().inspect(longSql);
            });
    assertEquals(1, report.findings().size());
  }

  @Test
  void oneDetectorKeepsThreadsApart() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<Integer> a = pool.submit(roundsOf(5));
      Future<Integer> b = pool.submit(roundsOf(2));
      assertEquals(50, a.get(60, TimeUnit.SECONDS));
      assertEquals(50, b.get(60, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }
  }

  private Callable<Integer> roundsOf(int statements) {
    return () -> {
      int verified = 0;
      for (int round = 0; round < 50; round++) {
        NPlusOneReport report = detector.run(() -> repeat(BOOKS, statements));
        assertEquals(statements, report.statementCount());
        verified++;
      }
      return verified;
    };
  }

  @Test
  void anExistingInspectorIsChained() {
    Map<String, Object> chained = new HashMap<>();
    StatementInspector existing = sql -> sql + " /* x */";
    chained.put(AvailableSettings.STATEMENT_INSPECTOR, existing);
    NPlusOneDetector other = NPlusOneDetector.attach(chained);
    StatementInspector registered =
        (StatementInspector) chained.get(AvailableSettings.STATEMENT_INSPECTOR);
    String[] seen = new String[1];
    NPlusOneReport report = other.run(() -> seen[0] = registered.inspect("select 1"));
    assertEquals("select 1 /* x */", seen[0]);
    assertEquals(1, report.statementCount());
  }

  @Test
  void aDelegateReturningNullKeepsTheOriginalSql() {
    Map<String, Object> chained = new HashMap<>();
    StatementInspector existing = sql -> null;
    chained.put(AvailableSettings.STATEMENT_INSPECTOR, existing);
    NPlusOneDetector other = NPlusOneDetector.attach(chained);
    assertEquals("select 1", other.inspector().inspect("select 1"));
  }

  @Test
  void aNonInstanceInspectorSettingIsRejected() {
    Map<String, Object> bad = new HashMap<>();
    bad.put(AvailableSettings.STATEMENT_INSPECTOR, "some.Class");
    NPlusOneException error =
        assertThrows(NPlusOneException.class, () -> NPlusOneDetector.attach(bad));
    assertEquals("unsupported_inspector", error.code());
  }

  @Test
  void nullArgumentsAreRejected() {
    assertThrows(NullPointerException.class, () -> NPlusOneDetector.attach(null));
    assertThrows(NullPointerException.class, () -> detector.run(null));
    assertThrows(NullPointerException.class, () -> detector.ignoring((String[]) null));
    assertThrows(NullPointerException.class, () -> detector.ignoring((String) null));
  }
}
