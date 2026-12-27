# Security notes

## Threat model

`io.github.trysac:jpa-n-plus-one-detector` is a library without network or file I/O. It runs inside the caller's test JVM and observes SQL text that Hibernate passes to its statement inspector.

Defended:

- **Oversized input**: `SqlNormalizer.normalize` rejects SQL longer than 100000 characters with `NPlusOneException` (code `sql_too_long`); the detector truncates recorded statements to the same bound.
- **Unbounded memory per run**: at most 10000 statements are kept per run; the rest are counted as truncated.
- **Pathological IN lists**: the normalizer is a linear scanner without recursive regular expressions.
- **Cross-thread leakage**: captures are keyed by thread and by detector, so concurrent detectors do not see each other's statements.
- **Error messages**: exception messages do not echo input text.

Not defended:

- **Sensitive data in SQL**: the findings and assertion messages include normalized SQL, which can contain identifiers from the test data. Literals are masked, but identifiers are not.
- **Hostile statement inspectors**: a delegate inspector passed through `attach` runs inside the caller's code path and is trusted.
- **Malicious callers of the test API**: the library does not authenticate or sandbox the action passed to `run`.
- **Production use**: the library is for tests; it does not guard a running service.

Supply chain: the library depends on Hibernate ORM and the Jakarta Persistence API, pinned in `pom.xml`. H2 is used only by the tests and is not passed on to consumers. Dependency vulnerability scanning and secret scanning are described in the build gates, which are not reproduced here.

## Publishing

Releases are git tags. The package is not published to a registry; publishing would need a namespace account and a signing key, which are never stored in the repository.

To report a vulnerability, see [SECURITY.md](../SECURITY.md).
