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
