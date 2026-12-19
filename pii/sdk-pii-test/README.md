# sdk-pii-test

Test-time checks that no document value (a name, an IBAN, a file name) leaks out of a service
through `toString()`, logs, spans or the outbox. Each check plants unique marker values, renders or
captures what the service emits, and fails when a marker shows up.

```kotlin
testImplementation("io.codehunters:sdk-pii-test")
```

The version comes from `sdk-bom`. This is a test library: never put it on the main classpath.

Failure messages name an index, a class or a column, never the leaked text, so a failing check
cannot itself copy the value into CI logs.

## Planted values

```java
String iban = PlantedValues.marker("iban"); // pii-iban-<random UUID>
```

Markers are unique per call and obviously synthetic. Use them instead of realistic data.

## `toString()` gate

`PiiAssertions.assertNoValueLeak(subject, secrets, expectedFragments)` fails when the rendering
contains a secret (`toString() leaks secret #<i>`) or misses an expected fragment
(`toString() misses fragment #<i>`). The fragments make an empty or constant `toString()` fail.

`PiiCompleteness.assertEveryValueHolderHasCase` makes the gate complete: every value-holding class
in the scanned packages must have a `PiiCase`, so a new record cannot slip past it.

```java
class PiiToStringTest {

  private static final String[] PACKAGES = {"com.example.platform.domain"};

  static Map<Class<?>, Supplier<PiiCase>> registry() {
    String name = PlantedValues.marker("name");
    return Map.of(
        Customer.class,
        () -> new PiiCase(new Customer(name), List.of(name), List.of("Customer")));
  }

  @ParameterizedTest(name = "{argumentSetName}")
  @MethodSource("cases")
  void should_not_leak_document_values_when_a_value_holding_type_is_rendered(
      Supplier<PiiCase> factory) {
    PiiCase pii = factory.get();
    PiiAssertions.assertNoValueLeak(pii.subject(), pii.secrets(), pii.expectedFragments());
  }

  @Test
  void should_have_a_case_for_every_value_holding_type() {
    PiiCompleteness.assertEveryValueHolderHasCase(
        ValueHolderScanner.productionClasses(), registry().keySet(), PACKAGES);
  }

  static Stream<Arguments> cases() {
    return registry().entrySet().stream()
        .map(e -> Arguments.argumentSet(e.getKey().getSimpleName(), e.getValue()));
  }
}
```

`Arguments.argumentSet` names each test after the class, and `PiiCase.toString()` prints only
`PiiCase(<SimpleName>)`, so the report never renders a secret.

`ValueHolderScanner` keeps records and classes with an instance field. It skips enums, interfaces,
anonymous and synthetic classes, Kotlin-generated classes (`$WhenMappings`, `$DefaultImpls`,
`$Companion`, `$$`) and Kotlin `object`s (a static `INSTANCE` field).
`ValueHolderScanner.productionClasses()` skips test classes; `including(ImportOption...)` applies
exactly the options given.

## Outbound channels

Each channel helper needs its stack on the test classpath; a service that uses the channel already
has it. Every `assertNoneContain` also fails when nothing was captured, since a check over no
events proves nothing.

| Helper | Needs | Searches |
|---|---|---|
| `LogCapture` | Logback | formatted and raw message, arguments, MDC values, key-value pairs, the whole throwable chain |
| `SpanCapture` | OpenTelemetry SDK (`inventory()`: Micrometer Tracing) | span name, attribute values, event names and attributes, status description |
| `OutboxLeakScan` | `spring-jdbc`, PostgreSQL | every text, varchar, char, json, jsonb and bytea column of the outbox table |

### Logs

```java
try (LogCapture logs = LogCapture.start()) {
  service.handle(commandWith(iban));
  logs.assertNoneContain(List.of(iban)); // log channel leaks marker #0
}
```

### Spans

Register the capture on the real export path, so it sees what OTLP would see after every span
filter:

```java
@TestConfiguration(proxyBeanMethods = false)
class SpanCaptureConfig {
  @Bean SpanCapture spanCapture() { return new SpanCapture(); }
  @Bean SpanExporter recordingSpanExporter(SpanCapture capture) { return capture.exporter(); }
  @Bean SpanExportingPredicate rawKeyInventory(SpanCapture capture) { return capture.inventory(); }
}
```

```java
spans.arm();
service.handle(commandWith(iban));
spans.flush(tracerProvider);
spans.assertNoneContain(List.of(iban)); // span channel leaks marker #0
spans.rawKeys();                         // attribute keys seen before the filters
spans.disarm();
```

### Outbox

```java
new OutboxLeakScan(jdbcClient).assertClean(List.of(iban));
// outbox channel leaks: [outbox_message.payload:#0]
```

`new OutboxLeakScan(jdbcClient, "other_table")` scans another table of the current schema. Table
and column names must match `[a-z_][a-z0-9_]*` and are quoted; markers are bound as parameters. A
table with no scannable column fails instead of passing. `assertClean` also fails with `outbox
channel has no row` when the table is empty, because a scan over no row proves nothing.
