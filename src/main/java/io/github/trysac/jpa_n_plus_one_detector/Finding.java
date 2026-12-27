package io.github.trysac.jpa_n_plus_one_detector;

import java.util.Objects;

/**
 * One group of repeated selects.
 *
 * @param sql the normalized SQL that was repeated
 * @param table the table the statement reads from, lower-cased, or {@code unknown}
 * @param count how many times the statement ran
 * @param location the first frame outside Hibernate and the JDK, as Class.method(File.java:line)
 */
public record Finding(String sql, String table, int count, String location) {

  /** Validates the components. */
  public Finding {
    Objects.requireNonNull(sql, "sql");
    Objects.requireNonNull(table, "table");
    Objects.requireNonNull(location, "location");
  }

  /**
   * Describes the finding on one line.
   *
   * @return the description with SQL, count, table and location
   */
  public String describe() {
    return sql + " (count=" + count + ", table=" + table + ", at " + location + ")";
  }
}
