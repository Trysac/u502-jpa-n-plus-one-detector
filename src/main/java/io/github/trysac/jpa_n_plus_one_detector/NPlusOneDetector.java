package io.github.trysac.jpa_n_plus_one_detector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Counts the statements that a block of test code sends through Hibernate and reports the selects
 * that repeat, which is the signature of an N+1 query.
 *
 * <p>Statements are captured only on the thread that calls {@link #run}, so detectors and threads
 * never mix their statements.
 */
public final class NPlusOneDetector {

  /** Default number of repeated selects that makes a finding. */
  public static final int DEFAULT_THRESHOLD = 2;

  /** Most statements kept for one run. */
  static final int MAX_STATEMENTS = 10_000;

  private static final StackWalker WALKER = StackWalker.getInstance();
  private static final String SELF = NPlusOneDetector.class.getName();
  private static final Pattern TABLE = Pattern.compile("\\bfrom\\s+([^\\s,()]+)");
  private static final String UNKNOWN = "unknown";

  private static final ThreadLocal<Map<NPlusOneDetector, Capture>> CAPTURES =
      ThreadLocal.withInitial(java.util.IdentityHashMap::new);

  private final StatementInspector inspector;
  private volatile int threshold = DEFAULT_THRESHOLD;
  private volatile Set<String> ignored = Set.of();

  private NPlusOneDetector(StatementInspector delegate) {
    this.inspector = new Inspector(delegate);
  }

  /**
   * Registers a detector as the Hibernate statement inspector in the given settings.
   *
   * @param settings the settings used to build the session factory; it is modified
   * @return the new detector
   * @throws NPlusOneException when the settings already hold an inspector that is not an instance
   * @throws NullPointerException when {@code settings} is null
   */
  public static NPlusOneDetector attach(Map<String, Object> settings) {
    Objects.requireNonNull(settings, "settings");
    Object existing = settings.get(AvailableSettings.STATEMENT_INSPECTOR);
    StatementInspector delegate = null;
    if (existing instanceof StatementInspector found) {
      delegate = found;
    } else if (existing != null) {
      throw new NPlusOneException(
          "unsupported_inspector", "an existing statement inspector must be an instance");
    }
    NPlusOneDetector detector = new NPlusOneDetector(delegate);
    settings.put(AvailableSettings.STATEMENT_INSPECTOR, detector.inspector);
    return detector;
  }

  /**
   * Sets how many repeated selects make a finding.
   *
   * @param value the threshold, at least 2
   * @return this detector
   * @throws NPlusOneException when the value is below 2
   */
  public NPlusOneDetector withThreshold(int value) {
    if (value < 2) {
      throw new NPlusOneException("invalid_threshold", "threshold must be at least 2");
    }
    threshold = value;
    return this;
  }

  /**
   * Leaves out the findings on the given tables; names compare without case.
   *
   * @param tables the table names to ignore
   * @return this detector
   */
  public NPlusOneDetector ignoring(String... tables) {
    Objects.requireNonNull(tables, "tables");
    Set<String> merged = new HashSet<>(ignored);
    for (String table : tables) {
      merged.add(Objects.requireNonNull(table, "table").toLowerCase(Locale.ROOT));
    }
    ignored = Set.copyOf(merged);
    return this;
  }

  /**
   * Runs the action and reports the repeated selects it caused on this thread. An exception from
   * the action reaches the caller unchanged and leaves no captured statements for the next run.
   *
   * @param action the code to observe
   * @return the report
   */
  public NPlusOneReport run(Runnable action) {
    Objects.requireNonNull(action, "action");
    Map<NPlusOneDetector, Capture> map = CAPTURES.get();
    Capture capture = new Capture();
    Capture previous = map.put(this, capture);
    try {
      action.run();
    } finally {
      if (previous == null) {
        map.remove(this);
      } else {
        map.put(this, previous);
      }
    }
    return report(capture);
  }

  /**
   * Runs the action and fails when it caused an N+1 query.
   *
   * @param action the code to observe
   * @throws AssertionError when a select repeated at least the threshold number of times
   */
  public void assertNoNPlusOne(Runnable action) {
    NPlusOneReport report = run(action);
    if (!report.findings().isEmpty()) {
      List<String> parts = new ArrayList<>();
      for (Finding finding : report.findings()) {
        parts.add(finding.describe());
      }
      throw new AssertionError("N+1 detected: " + String.join("; ", parts));
    }
  }

  /** Returns the inspector registered in the settings. */
  StatementInspector inspector() {
    return inspector;
  }

  private NPlusOneReport report(Capture capture) {
    Map<String, Integer> counts = new LinkedHashMap<>();
    Map<String, String> locations = new LinkedHashMap<>();
    for (Statement statement : capture.statements) {
      if (statement.select()) {
        String key = SqlNormalizer.normalize(statement.sql());
        counts.merge(key, 1, Integer::sum);
        locations.putIfAbsent(key, statement.location());
      }
    }
    int limit = threshold;
    Set<String> skipped = ignored;
    List<Finding> findings = new ArrayList<>();
    for (Map.Entry<String, Integer> entry : counts.entrySet()) {
      String sql = entry.getKey();
      int count = entry.getValue();
      String table = tableOf(sql);
      if (count >= limit && !skipped.contains(table)) {
        findings.add(new Finding(sql, table, count, locations.get(sql)));
      }
    }
    findings.sort(Comparator.comparingInt(Finding::count).reversed().thenComparing(Finding::sql));
    return new NPlusOneReport(findings, capture.statements.size(), capture.truncated);
  }

  private static String tableOf(String sql) {
    Matcher matcher = TABLE.matcher(sql);
    if (!matcher.find()) {
      return UNKNOWN;
    }
    String raw = matcher.group(1);
    StringBuilder cleaned = new StringBuilder();
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (c != '"' && c != '`' && c != '[' && c != ']') {
        cleaned.append(c);
      }
    }
    String name = cleaned.substring(cleaned.lastIndexOf(".") + 1);
    return name.isEmpty() ? UNKNOWN : name;
  }

  private static void record(Capture capture, String sql) {
    if (capture.statements.size() >= MAX_STATEMENTS) {
      capture.truncated = true;
      return;
    }
    String bounded =
        sql.length() > SqlNormalizer.MAX_LENGTH ? sql.substring(0, SqlNormalizer.MAX_LENGTH) : sql;
    boolean select = bounded.stripLeading().regionMatches(true, 0, "select", 0, 6);
    String location = select ? locate() : "";
    capture.statements.add(new Statement(bounded, select, location));
  }

  private static String locate() {
    Optional<StackWalker.StackFrame> frame =
        WALKER.walk(frames -> frames.filter(f -> !internal(f.getClassName())).findFirst());
    return frame
        .map(f -> describe(f.toStackTraceElement()))
        .orElse("Unknown.unknown(Unknown Source)");
  }

  private static boolean internal(String className) {
    return className.startsWith("org.hibernate.")
        || className.startsWith("java.")
        || className.startsWith("jdk.")
        || className.equals(SELF)
        || className.startsWith(SELF + "$");
  }

  private static String describe(StackTraceElement element) {
    String file = element.getFileName() == null ? "Unknown Source" : element.getFileName();
    String line = element.getLineNumber() >= 0 ? ":" + element.getLineNumber() : "";
    return element.getClassName() + "." + element.getMethodName() + "(" + file + line + ")";
  }

  private record Statement(String sql, boolean select, String location) {}

  private static final class Capture {
    private final List<Statement> statements = new ArrayList<>();
    private boolean truncated;
  }

  private final class Inspector implements StatementInspector {
    private static final long serialVersionUID = 1L;

    private final StatementInspector delegate;

    Inspector(StatementInspector delegate) {
      this.delegate = delegate;
    }

    @Override
    public String inspect(String sql) {
      String result = sql;
      if (delegate != null) {
        String rewritten = delegate.inspect(sql);
        if (rewritten != null) {
          result = rewritten;
        }
      }
      Capture capture = CAPTURES.get().get(NPlusOneDetector.this);
      if (capture != null && result != null) {
        record(capture, result);
      }
      return result;
    }
  }
}
