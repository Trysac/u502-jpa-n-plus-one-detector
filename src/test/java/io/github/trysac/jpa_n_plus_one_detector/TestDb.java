package io.github.trysac.jpa_n_plus_one_detector;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;

/** Builds a session factory on a private H2 in-memory database holding 5 authors with 2 books. */
final class TestDb {
  static final int AUTHORS = 5;

  private static final AtomicInteger COUNTER = new AtomicInteger();

  private TestDb() {}

  static SessionFactory open(Map<String, Object> settings) {
    Map<String, Object> all = new HashMap<>(settings);
    String url = "jdbc:h2:mem:nplusone" + COUNTER.incrementAndGet() + ";DB_CLOSE_DELAY=-1";
    all.put("jakarta.persistence.jdbc.url", url);
    all.put("jakarta.persistence.jdbc.user", "sa");
    all.put("jakarta.persistence.jdbc.password", "");
    all.put("hibernate.hbm2ddl.auto", "create-drop");
    StandardServiceRegistry registry =
        new StandardServiceRegistryBuilder().applySettings(all).build();
    try {
      SessionFactory factory =
          new MetadataSources(registry)
              .addAnnotatedClass(Author.class)
              .addAnnotatedClass(Book.class)
              .buildMetadata()
              .buildSessionFactory();
      seed(factory);
      return factory;
    } catch (RuntimeException e) {
      StandardServiceRegistryBuilder.destroy(registry);
      throw e;
    }
  }

  private static void seed(SessionFactory factory) {
    try (Session session = factory.openSession()) {
      Transaction tx = session.beginTransaction();
      for (long i = 1; i <= AUTHORS; i++) {
        Author author = new Author(i, "author" + i);
        session.persist(author);
        session.persist(new Book(i * 10, "book a" + i, author));
        session.persist(new Book(i * 10 + 1, "book b" + i, author));
      }
      tx.commit();
    }
  }
}
