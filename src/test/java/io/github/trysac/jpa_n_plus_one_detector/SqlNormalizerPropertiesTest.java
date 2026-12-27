package io.github.trysac.jpa_n_plus_one_detector;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/** Property tests of {@link SqlNormalizer}. */
class SqlNormalizerPropertiesTest {

  @Provide
  Arbitrary<String> sqlish() {
    return Arbitraries.strings().withChars("abcINin12 (),=?".toCharArray()).ofMaxLength(40);
  }

  @Property
  void normalizingTwiceChangesNothing(@ForAll("sqlish") String sql) {
    String once = SqlNormalizer.normalize(sql);
    assertEquals(once, SqlNormalizer.normalize(once));
  }

  @Property
  void anyIdentifierValueGivesTheSameShape(@ForAll @IntRange(min = 0, max = 1_000_000) int id) {
    assertEquals(
        "select * from t where id=?", SqlNormalizer.normalize("select * from t where id=" + id));
  }

  @Property
  void anyStringValueGivesTheSameShape(@ForAll("sqlish") String value) {
    String text = value.replace("'", "''");
    assertEquals("name=?", SqlNormalizer.normalize("name='" + text + "'"));
  }
}
