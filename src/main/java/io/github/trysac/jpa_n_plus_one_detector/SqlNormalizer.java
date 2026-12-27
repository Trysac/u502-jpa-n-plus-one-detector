package io.github.trysac.jpa_n_plus_one_detector;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Turns SQL text into a shape that ignores literal values, so repeated statements compare equal.
 */
public final class SqlNormalizer {

  /** Longest accepted SQL text, in characters. */
  public static final int MAX_LENGTH = 100_000;

  private static final String TOO_LONG = "sql is too long";
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  private SqlNormalizer() {}

  /**
   * Replaces string and number literals by {@code ?}, collapses IN lists to {@code in (?)},
   * collapses whitespace and lower-cases the text.
   *
   * @param sql the SQL text
   * @return the normalized SQL
   * @throws NPlusOneException when the text is longer than {@link #MAX_LENGTH}
   * @throws NullPointerException when {@code sql} is null
   */
  public static String normalize(String sql) {
    Objects.requireNonNull(sql, "sql");
    if (sql.length() > MAX_LENGTH) {
      throw new NPlusOneException("sql_too_long", TOO_LONG);
    }
    String masked = maskLiterals(sql);
    String collapsed = WHITESPACE.matcher(masked).replaceAll(" ").strip();
    return collapseInLists(collapsed.toLowerCase(Locale.ROOT));
  }

  private static String maskLiterals(String sql) {
    int length = sql.length();
    StringBuilder out = new StringBuilder(length);
    int i = 0;
    while (i < length) {
      char c = sql.charAt(i);
      if (c == '\'') {
        int end = closingQuote(sql, i);
        if (end < 0) {
          out.append(sql, i, length);
          break;
        }
        out.append('?');
        i = end + 1;
      } else if (isDigit(c) && (i == 0 || !isWord(sql.charAt(i - 1)))) {
        int end = numberEnd(sql, i);
        if (end < length && isWord(sql.charAt(end))) {
          out.append(sql, i, end);
        } else {
          out.append('?');
        }
        i = end;
      } else {
        out.append(c);
        i++;
      }
    }
    return out.toString();
  }

  private static int closingQuote(String sql, int open) {
    int i = open + 1;
    while (i < sql.length()) {
      if (sql.charAt(i) == '\'') {
        if (isAt(sql, i + 1, '\'')) {
          i += 2;
          continue;
        }
        return i;
      }
      i++;
    }
    return -1;
  }

  private static int numberEnd(String sql, int start) {
    int length = sql.length();
    int i = start;
    while (i < length && isDigit(sql.charAt(i))) {
      i++;
    }
    if (isAt(sql, i, '.') && i + 1 < length && isDigit(sql.charAt(i + 1))) {
      i++;
      while (i < length && isDigit(sql.charAt(i))) {
        i++;
      }
    }
    return i;
  }

  private static String collapseInLists(String sql) {
    int length = sql.length();
    StringBuilder out = new StringBuilder(length);
    int i = 0;
    while (i < length) {
      int end = inListEnd(sql, i);
      if (end > 0) {
        out.append("in (?)");
        i = end;
      } else {
        out.append(sql.charAt(i));
        i++;
      }
    }
    return out.toString();
  }

  /** Returns the index after an IN list of placeholders that starts at start, or -1. */
  private static int inListEnd(String sql, int start) {
    if (!sql.startsWith("in", start) || (start > 0 && isWord(sql.charAt(start - 1)))) {
      return -1;
    }
    int i = skipSpace(sql, start + 2);
    if (!isAt(sql, i, '(')) {
      return -1;
    }
    i = skipSpace(sql, i + 1);
    if (!isAt(sql, i, '?')) {
      return -1;
    }
    i++;
    boolean more = true;
    while (more) {
      int next = skipSpace(sql, i);
      if (isAt(sql, next, ',')) {
        next = skipSpace(sql, next + 1);
        if (isAt(sql, next, '?')) {
          i = next + 1;
        } else {
          more = false;
        }
      } else {
        more = false;
      }
    }
    i = skipSpace(sql, i);
    return isAt(sql, i, ')') ? i + 1 : -1;
  }

  private static int skipSpace(String sql, int index) {
    return isAt(sql, index, ' ') ? index + 1 : index;
  }

  private static boolean isAt(String sql, int index, char expected) {
    return index < sql.length() && sql.charAt(index) == expected;
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static boolean isWord(char c) {
    return Character.isLetterOrDigit(c) || c == '_';
  }
}
