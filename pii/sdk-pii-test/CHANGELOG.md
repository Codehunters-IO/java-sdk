# Changelog — sdk-pii-test

## 1.0.0

### Added
- `PiiAssertions.assertNoValueLeak`: fails when a `toString()` rendering contains a planted secret
  or misses an expected fragment; messages carry the index only.
- `PiiCase`: one masking check, rendered as `PiiCase(<SimpleName>)`.
- `PlantedValues.marker(kind)`: unique `pii-<kind>-<UUID>` markers.
- `ValueHolderScanner` and `PiiCompleteness.assertEveryValueHolderHasCase`: every value-holding
  class in the scanned packages must have a `PiiCase` (Kotlin-aware class filter).
