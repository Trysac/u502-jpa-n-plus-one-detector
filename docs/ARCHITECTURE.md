# Architecture

`jpa-n-plus-one-detector` has five public types in `io.github.trysac.jpa_n_plus_one_detector`.

- `NPlusOneDetector` registers a Hibernate `StatementInspector` through the settings map. The inspector records each statement into a per-thread, per-detector capture that exists only while `run` is active.
- `SqlNormalizer` turns SQL into a literal-free shape so that repeated statements compare equal.
- `NPlusOneReport` and `Finding` are immutable records.
- `NPlusOneException` is the base error with a stable `code`.

## Flow

1. `run(action)` opens a capture for the calling thread, runs the action and restores the previous capture in a `finally` block, so the next run starts empty even when the action throws.
2. For each captured select, the first stack frame outside `org.hibernate.`, `java.`, `jdk.` and the detector itself is stored as `Class.method(File.java:line)`.
3. Selects are grouped by normalized SQL; groups at or above the threshold, and not on an ignored table, become findings, sorted by count descending then SQL.

## Limits

- SQL text is truncated to 100000 characters before recording; `SqlNormalizer.normalize` rejects longer input.
- A run keeps at most 10000 statements and flags the report as truncated beyond that.

## Decisions

No architecture decision record is present in this repository.
