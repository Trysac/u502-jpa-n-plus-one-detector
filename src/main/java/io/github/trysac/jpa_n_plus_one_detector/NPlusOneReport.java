package io.github.trysac.jpa_n_plus_one_detector;

import java.util.List;

/**
 * The result of one detector run.
 *
 * @param findings the groups of repeated selects at or above the threshold, most repeated first
 * @param statementCount how many statements were captured
 * @param truncated whether capture stopped because the per-run limit was reached
 */
public record NPlusOneReport(List<Finding> findings, int statementCount, boolean truncated) {

  /** Copies the findings and validates the count. */
  public NPlusOneReport {
    findings = List.copyOf(findings);
    if (statementCount < 0) {
      throw new NPlusOneException("invalid_count", "statementCount must not be negative");
    }
  }
}
