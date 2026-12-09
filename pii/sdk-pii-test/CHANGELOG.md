# Changelog — sdk-pii-test

## 1.0.0

### Added
- `PiiAssertions.assertNoValueLeak`: fails when a `toString()` rendering contains a planted secret
  or misses an expected fragment; messages carry the index only.
- `PiiCase`: one masking check, rendered as `PiiCase(<SimpleName>)`.
- `PlantedValues.marker(kind)`: unique `pii-<kind>-<UUID>` markers.
- `ValueHolderScanner` and `PiiCompleteness.assertEveryValueHolderHasCase`: every value-holding
  class in the scanned packages must have a `PiiCase` (Kotlin-aware class filter).
- `LogCapture`: Logback root-logger capture over message, arguments, MDC, key-value pairs and the
  throwable chain.
- `SpanCapture`: recording OpenTelemetry `SpanExporter` plus a Micrometer `SpanExportingPredicate`
  raw-key inventory, with `arm()` / `disarm()` / `flush()`.
- `OutboxLeakScan`: parameter-bound scan of an outbox table's text, json and bytea columns on
  PostgreSQL; findings read `<table>.<column>:#<index>`.
