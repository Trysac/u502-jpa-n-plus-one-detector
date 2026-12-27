# Project record

## Objective

Detect JPA and Hibernate N+1 queries in tests and report the entity, the association and the line of code that caused them, so that the test fails before the problem reaches production data.

## Scope

- In scope: the public API documented in [README.md](../README.md): `NPlusOneDetector`, `NPlusOneReport`, `Finding`, `SqlNormalizer` and `NPlusOneException`, with tests on a real Hibernate session over H2 in memory.
- Out of scope: production monitoring, other JPA providers, automatic fixes and second-level cache analysis.

## Timeline

| Date | Event                                                 |
| ---- | ----------------------------------------------------- |
| 2026 | Repository created from the factory utility template. |

## Effort metrics

Measured values only; a value that has not been measured stays "pending measurement".

| Metric                  | Value               |
| ----------------------- | ------------------- |
| Tokens (input / output) | 190938 / 187577     |
| Hours (human)           | pending measurement |
| Cost (USD)              | 1.0707              |
