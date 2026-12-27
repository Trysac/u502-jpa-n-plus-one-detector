# Capture statements per calling thread of each detector

Status: accepted (generated, pending human review)

## Context

The detector must tell apart the statements of concurrent tests and of several detectors, and an exception in the observed code must not leak statements into the next run.

## Decision

Each detector owns its own StatementInspector and a ThreadLocal capture that exists only while run is active on that thread. Hibernate calls the inspector on the thread that executes the statement, so the capture needs no shared mutable state. The capture is removed in a finally block, which also restores an outer capture for nested runs.

## Consequences

Statements run on other threads started by the action are not captured. Concurrent detectors and threads never mix statements, and a failing action leaves nothing behind. Capture is capped at 10000 statements per run.
