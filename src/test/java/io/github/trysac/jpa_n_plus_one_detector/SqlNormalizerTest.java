package io.github.trysac.jpa_n_plus_one_detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Tests of {@link SqlNormalizer}. */
class SqlNormalizerTest {

  @Test
  void masksStringAndNumberLiterals() {
    assertEquals(
        "select * from t where id=? and name=?",
        SqlNormalizer.normalize("select * from t where id=7 and name='x'"));
  }

  @Test
  void collapsesInLists() {
    assertEquals("in (?)", SqlNormalizer.normalize("in (1,2,3)"));
    assertEquals("in (?)", SqlNormalizer.normalize("in (?,?)"));
    assertEquals(
        "select * from t where id in (?)",
        SqlNormalizer.normalize("select * from t where id in (1,2,3)"));
    assertEquals("id not in (?)", SqlNormalizer.normalize("id not in ( 1 , 2 )"));
    assertEquals("id in (?)", SqlNormalizer.normalize("id IN(5)"));
  }

  @Test
  void leavesOtherListsAlone() {
    assertEquals("x in (a, b)", SqlNormalizer.normalize("x in (a, b)"));
    assertEquals("x in (?, a)", SqlNormalizer.normalize("x in (1, a)"));
    assertEquals("select * from a join (b)", SqlNormalizer.normalize("select * from a join (b)"));
    assertEquals("x in (?", SqlNormalizer.normalize("x in (1"));
    assertEquals("x in (?,", SqlNormalizer.normalize("x in (1,"));
  }

  @Test
  void handlesEscapedQuotesAndDecimals() {
    assertEquals("name=?", SqlNormalizer.normalize("name='it''s'"));
    assertEquals("price=?", SqlNormalizer.normalize("price=1.50"));
    assertEquals("limit ? offset ?", SqlNormalizer.normalize("limit 10 offset 20"));
    assertEquals("id=-?", SqlNormalizer.normalize("id=-5"));
  }

  @Test
  void keepsIdentifiersWithDigits() {
    assertEquals(
        "select a1_0.id from t1 a1_0", SqlNormalizer.normalize("select a1_0.id from t1 a1_0"));
    assertEquals("t12 where x=12abc", SqlNormalizer.normalize("t12 where x=12abc"));
  }

  @Test
  void collapsesWhitespaceAndCase() {
    assertEquals("select * from t", SqlNormalizer.normalize("  SELECT  *\n FROM T "));
  }

  @Test
  void keepsAnUnterminatedQuote() {
    assertEquals("name='abc 5", SqlNormalizer.normalize("name='abc 5"));
  }

  @Test
  void rejectsNullAndOversizedInput() {
    assertThrows(NullPointerException.class, () -> SqlNormalizer.normalize(null));
    String atLimit = "a".repeat(SqlNormalizer.MAX_LENGTH);
    assertEquals(atLimit, SqlNormalizer.normalize(atLimit));
    String tooLong = "a".repeat(SqlNormalizer.MAX_LENGTH + 1);
    NPlusOneException error =
        assertThrows(NPlusOneException.class, () -> SqlNormalizer.normalize(tooLong));
    assertEquals("sql_too_long", error.code());
  }

  @Test
  void handlesLongInLists() {
    String list = "id in (" + "1,".repeat(20_000) + "2)";
    assertEquals("id in (?)", SqlNormalizer.normalize(list));
  }
}
