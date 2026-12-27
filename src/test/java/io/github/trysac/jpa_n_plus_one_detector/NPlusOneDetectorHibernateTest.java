package io.github.trysac.jpa_n_plus_one_detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.hibernate.Hibernate;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests with a real Hibernate session on an H2 in-memory database. */
class NPlusOneDetectorHibernateTest {

  private static void readAuthors(SessionFactory factory, boolean loadBooks) {
    try (Session session = factory.openSession()) {
      List<Author> authors =
          session.createQuery("select a from Author a", Author.class).getResultList();
      if (loadBooks) {
        for (Author author : authors) {
          Hibernate.initialize(author.books);
        }
      }
    }
  }

  private static void joinFetch(SessionFactory factory) {
    try (Session session = factory.openSession()) {
      List<Author> authors =
          session
              .createQuery("select distinct a from Author a join fetch a.books", Author.class)
              .getResultList();
      assertEquals(TestDb.AUTHORS, authors.size());
    }
  }

  @Test
  void statementsAreCaptured() {
    Map<String, Object> settings = new HashMap<>();
    NPlusOneDetector detector = NPlusOneDetector.attach(settings);
    try (SessionFactory factory = TestDb.open(settings)) {
      NPlusOneReport report = detector.run(() -> readAuthors(factory, false));
      assertEquals(1, report.statementCount());
      assertTrue(factory.isOpen());
    }
  }

  @Test
  void lazyLoadsGiveOneFinding() {
    Map<String, Object> settings = new HashMap<>();
    NPlusOneDetector detector = NPlusOneDetector.attach(settings);
    try (SessionFactory factory = TestDb.open(settings)) {
      NPlusOneReport report = detector.run(() -> readAuthors(factory, true));
      assertEquals(1, report.findings().size());
      Finding finding = report.findings().get(0);
      assertEquals(5, finding.count());
      assertEquals("books", finding.table());
      assertTrue(finding.location().contains("NPlusOneDetectorHibernateTest."));
      assertTrue(finding.location().contains("(NPlusOneDetectorHibernateTest.java:"));
    }
  }

  @Test
  void joinFetchGivesNoFinding() {
    Map<String, Object> settings = new HashMap<>();
    NPlusOneDetector detector = NPlusOneDetector.attach(settings);
    try (SessionFactory factory = TestDb.open(settings)) {
      NPlusOneReport report = detector.run(() -> joinFetch(factory));
      assertEquals(0, report.findings().size());
    }
  }

  @Test
  void assertNoNPlusOneNamesTheCause() {
    Map<String, Object> settings = new HashMap<>();
    NPlusOneDetector detector = NPlusOneDetector.attach(settings);
    try (SessionFactory factory = TestDb.open(settings)) {
      AssertionError error =
          assertThrows(
              AssertionError.class,
              () -> detector.assertNoNPlusOne(() -> readAuthors(factory, true)));
      String message = error.getMessage();
      assertTrue(message.startsWith("N+1 detected: "));
      assertTrue(message.contains("from books"));
      assertTrue(message.contains("count=5"));
      assertTrue(message.contains("NPlusOneDetectorHibernateTest."));
      assertTrue(!message.contains("org.hibernate."));
      assertTrue(!message.contains("at java."));
      assertTrue(!message.contains("at jdk."));
    }
  }

  @Test
  @DisplayName("two detectors never mix their statements")
  void twoDetectorsNeverMixTheirStatements() throws Exception {
    Map<String, Object> settingsA = new HashMap<>();
    Map<String, Object> settingsB = new HashMap<>();
    NPlusOneDetector detectorA = NPlusOneDetector.attach(settingsA);
    NPlusOneDetector detectorB = NPlusOneDetector.attach(settingsB);
    try (SessionFactory factoryA = TestDb.open(settingsA);
        SessionFactory factoryB = TestDb.open(settingsB)) {
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      try {
        Future<Integer> a = pool.submit(rounds(start, detectorA, factoryA, true));
        Future<Integer> b = pool.submit(rounds(start, detectorB, factoryB, false));
        start.countDown();
        assertEquals(50, a.get(120, TimeUnit.SECONDS));
        assertEquals(50, b.get(120, TimeUnit.SECONDS));
      } finally {
        pool.shutdownNow();
      }
    }
  }

  private static Callable<Integer> rounds(
      CountDownLatch start, NPlusOneDetector detector, SessionFactory factory, boolean lazy) {
    return () -> {
      start.await();
      int verified = 0;
      for (int round = 0; round < 50; round++) {
        NPlusOneReport report = detector.run(() -> readAuthors(factory, lazy));
        assertEquals(lazy ? 6 : 1, report.statementCount());
        assertEquals(lazy ? 1 : 0, report.findings().size());
        verified++;
      }
      return verified;
    };
  }
}
