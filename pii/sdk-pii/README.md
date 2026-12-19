# sdk-pii

Runtime scrubbing of document values (names, account numbers, ID document lines, OCR text) from
the three channels a service emits: spans, logs and outbox events.

```kotlin
implementation("io.codehunters:sdk-pii")
```

The version comes from `sdk-bom`. Every piece is auto-configured under `codehunters.pii.*` and
activates only when its stack is already on the classpath; the module adds no runtime dependency
of its own.

## What it protects, and what it does not

Masking is defence in depth. A pattern cannot recognise every document value, and a guard can only
reject what its rules name. The binding controls stay:

1. Value types whose `toString()` masks their content.
2. The `sdk-pii-test` scans that prove no planted value leaks through `toString()`, logs, spans or
   the outbox.

`sdk-pii` narrows what slips past those controls; it does not replace them.

## Channels

### Spans

`PiiScrubbingSpanFilter` is a Micrometer `SpanFilter`, registered when
`io.micrometer.tracing.exporter.SpanFilter` is on the classpath. Boot's tracing exporter applies it
before every export.

- **Default-deny allowlist.** Only tag keys in `PiiScrubbingSpanFilter.DEFAULT_ALLOWED_KEYS` plus
  `codehunters.pii.span.allowed-keys` survive. Keys match exactly, never by prefix: a new
  `messaging.*` key added by an instrumentation is dropped until someone reviews it.
- **Events.** Names stay, attributes go; `exception` events are dropped.
- **Errors.** A recorded error is replaced by one carrying only its type name: no message, no stack
  trace, no cause.
- Name, trace id, span id, parent id and timestamps are untouched, so traces still join up.

Generic allowlist: `http.request.method`, `method`, `uri`, `status`, `exception`, `error`,
`spring.kafka.listener.id`, `messaging.system`, `messaging.operation`,
`messaging.destination.name`, `messaging.destination.kind`, `messaging.source.name`,
`messaging.source.kind`, `messaging.partition`.

Add the low-cardinality keys of the service's own observations:

```yaml
codehunters:
  pii:
    span:
      allowed-keys: provider,model,document_type,operation,outcome
```

### Logs

`Redactor` replaces every match of its rules with `[REDACTED]`. Default rules:

| Rule | Pattern |
|------|---------|
| Digit runs of 8 or more, single spaces or dashes allowed (cards, accounts); UUIDs and ISO dates are kept | `\d(?:[ -]?\d){7,}+` |
| Email addresses | local part (up to 256) `@` domain labels (up to 63 each, at most 9) and a TLD of 2 to 24 letters |
| IBAN-like numbers | `[A-Z]{2}\d{2}[A-Z0-9]{10,30}` |
| MRZ lines | `[A-Z0-9<]{30,}` |

`codehunters.pii.log.extra-patterns` adds regular expressions on top. A rule with a named group
`keep` leaves the text of a `keep` match unchanged; the digit-run rule uses it for UUIDs and ISO
dates. Patterns without a `keep` group mask every match.

**Structured JSON logs** (`logging.structured.format.console` / `.file`): `PiiStructuredLoggingCustomizer`
is a `StructuredLoggingJsonMembersCustomizer` registered in `META-INF/spring.factories`. Boot loads
it while logging starts, before any bean exists, so it reads `codehunters.pii.enabled` and
`codehunters.pii.log.extra-patterns` from the `Environment`. It masks every string value except
timestamps and trace correlation ids (`@timestamp`, `timestamp`, `traceId`, `spanId`, `trace.id`,
`span.id`, ...). Nothing to configure.

**Pattern logs**: use `%piiMsg` instead of `%msg` in `logback-spring.xml`:

```xml
<conversionRule conversionWord="piiMsg" class="io.codehunters.pii.log.PiiMessageConverter"/>

<appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">
  <encoder>
    <pattern>%d %-5level [%X{traceId}] %logger{36} - %piiMsg%n</pattern>
  </encoder>
</appender>
```

`%piiMsg` uses the default rules; options add patterns (`%piiMsg{CASE-[0-9]+}`). The converter is
created by Logback, not Spring, so `codehunters.pii.log.extra-patterns` does not reach it.

A Logback `TurboFilter` is not used: it can only drop an event, never rewrite it.

The `Redactor` bean (default rules plus `extra-patterns`) is also available for code that masks text
itself.

### Outbox events

`EventPayloadGuard.check(payload)` serializes the payload with the application's `JsonMapper` and
walks every object and array. It throws `PiiGuardViolation` when:

- a field name is denied, at any depth: `payload field $.document.value is not allowed`. Denied
  names are `EventPayloadGuard.DEFAULT_DENIED_FIELDS` plus `codehunters.pii.event.denied-fields`,
  matched ignoring case, `_` and `-` (`raw_text`, `RAW_TEXT` and `raw-text` all match `rawText`)
- a string is longer than `codehunters.pii.event.max-string-length`:
  `payload field $.pages[2].summary exceeds 1024 characters`
- a key is longer than the same limit: `payload key under $.balances exceeds 1024 characters`
- binary data is longer than the limit in bytes: `payload field $.page exceeds 1024 bytes`
- a node cannot be inspected (a raw JSON value or another embedded object):
  `payload field $.blob cannot be inspected`

The message names the JSON path, never the value. A map key can itself be data, so a key appears
in the path only when it looks like a property name: a lower-case letter first, then only letters,
digits or `_`, at most 40 characters. Every other key appears as `<key#N>`, N being its 0-based
position in its object: `payload field $.balances.<key#0>.note exceeds 1024 characters`. The bean is registered when a `JsonMapper` bean
exists.

Call it explicitly in the service's outbox adapter, right before `OutboxWriter.save`, inside the
same transaction, so a violation rolls the business write back (fail closed):

```java
@Transactional
public void publish(DocumentClassified event) {
  eventPayloadGuard.check(event);
  outboxWriter.save(outboxEventFactory.create(
      OutboxEvent.to("documents").key(event.documentId()).type("DocumentClassified").payload(event)));
}
```

Do not wrap or proxy the `OutboxWriter` bean: the JDBC adapter that implements it is also the
`OutboxDispatchStore` the dispatcher uses, and a proxy on one interface breaks the other.

## Properties

| Property | Default | Meaning |
|----------|---------|---------|
| `codehunters.pii.enabled` | `true` | `false` registers nothing and turns the structured log customizer into a no-op |
| `codehunters.pii.span.allowed-keys` | empty | Span tag keys exported on top of the generic allowlist, exact match |
| `codehunters.pii.log.extra-patterns` | empty | Regular expressions masked on top of the default rules |
| `codehunters.pii.event.denied-fields` | `value,rawText,text,content,ocrText` | JSON field names a payload must never carry, added to the defaults (setting it never removes them); matched ignoring case, `_` and `-` |
| `codehunters.pii.event.max-string-length` | `1024` | Longest string a payload may carry; must be > 0 |

There are no property aliases (ADR 0021).

## Limits

- The span **status description** is outside a `SpanFilter`'s reach; the tracing bridge fills it
  with the exception message. Exception messages must never carry document values.
- Log rules are heuristics. Values without a recognisable shape (a name, an address) are not
  masked. UUIDs and ISO dates such as `2026-12-09` are kept; a date followed by more digits is part
  of a digit run and is masked.
- The email local part is bounded at 256 characters (RFC 5321 allows 64). A longer local part is
  masked from its 256th-last character onward; the characters before stay. The bound keeps
  matching linear: 100,000 characters are scanned in milliseconds.
- Denied field names are matched after lower-casing and removing `_` and `-`. A name that only
  contains a denied name (`textLength`, `contentType`) is allowed.
- A lower-camel map key that is a value, such as a surname (`smith`), still looks like a property
  name and is printed in guard messages. Value-keyed payloads are forbidden by ADR 0006/0009; the
  guard is defence in depth.
- `%piiMsg` masks the message only; MDC values, key-value pairs and stack traces in a pattern layout
  are written as Logback renders them.
