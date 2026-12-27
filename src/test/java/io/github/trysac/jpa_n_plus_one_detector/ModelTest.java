package io.github.trysac.jpa_n_plus_one_detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests of the report and finding records. */
class ModelTest {

  @Test
  void findingDescribesItself() {
    Finding finding = new Finding("select ?", "t", 3, "A.b(A.java:1)");
    assertEquals("select ? (count=3, table=t, at A.b(A.java:1))", finding.describe());
  }

  @Test
  void findingRejectsNulls() {
    assertThrows(NullPointerException.class, () -> new Finding(null, "t", 2, "x"));
    assertThrows(NullPointerException.class, () -> new Finding("s", null, 2, "x"));
    assertThrows(NullPointerException.class, () -> new Finding("s", "t", 2, null));
  }

  @Test
  void reportCopiesFindings() {
    List<Finding> source = new ArrayList<>();
    source.add(new Finding("s", "t", 2, "x"));
    NPlusOneReport report = new NPlusOneReport(source, 2, false);
    source.clear();
    assertEquals(1, report.findings().size());
    assertThrows(UnsupportedOperationException.class, () -> report.findings().clear());
  }

  @Test
  void reportRejectsNegativeCount() {
    NPlusOneException error =
        assertThrows(NPlusOneException.class, () -> new NPlusOneReport(List.of(), -1, false));
    assertEquals("invalid_count", error.code());
  }
}
