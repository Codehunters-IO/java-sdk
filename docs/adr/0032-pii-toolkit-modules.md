# 0032 — Document-value scrubbing lives in sdk-pii and sdk-pii-test

- Status: accepted
- Date: 2026-12-09

## Context

Services that read documents (bank statements, ID documents) hold values that must never leave the
process: the text read from a page, an account number, a name. Three outbound channels can carry
them by accident:

- **Spans**: instrumentation tags, exception events and recorded errors are exported as they are.
- **Logs**: a message argument, an MDC value or an exception message reaches the encoder verbatim.
- **Outbox events**: a payload is serialized and stored, then published to every consumer.

The OCR service solved this for itself: a default-deny span filter, value types whose `toString()`
masks their content, a `toString()` leak gate with a completeness scan, and integration tests that
plant markers and search each channel. Each new service that handles documents was about to copy
those classes, and each copy would drift.

## Decision

Two modules, one for the runtime and one for the proof, both at 1.0.0.

**`io.codehunters:sdk-pii`** (package `io.codehunters.pii`), added with `implementation` scope.
Every piece activates only when its stack is on the class path; `codehunters.pii.enabled=false`
turns all of them off.

- `PiiScrubbingSpanFilter`: a Micrometer `SpanFilter` with an exact-match, default-deny tag
  allowlist (`codehunters.pii.span.allowed-keys` adds reviewed keys). Exception events are dropped
  and a recorded error is replaced by one carrying only its type.
- `Redactor`: framework-free masking rules (MRZ lines, IBAN-like numbers, email addresses, digit
  runs), extended with `codehunters.pii.log.extra-patterns`.
- Logs, through two Logback-level mechanisms: a Spring Boot structured-logging members customizer,
  registered in `META-INF/spring.factories`, that runs the redactor as a value processor over every
  JSON member except timestamps and trace correlation ids; and a `%piiMsg` conversion word
  (`PiiMessageConverter`) for pattern layouts.
- `EventPayloadGuard.check(payload)`: serializes the payload with the application's `JsonMapper` and
  rejects a denied field name (`codehunters.pii.event.denied-fields`, at any depth) or an over-long
  string with a `PiiGuardViolation` that names the JSON path, never the value. The service's outbox
  adapter calls it explicitly, right before `OutboxWriter.save`, inside the same transaction, so a
  violation rolls the business write back with it.

**`io.codehunters:sdk-pii-test`** (package `io.codehunters.pii.testing`), added with
`testImplementation` scope:

- `PiiAssertions.assertNoValueLeak` and `PiiCase`: a `toString()` must expose no planted secret and
  must still carry an expected fragment, so an empty rendering does not pass.
- `ValueHolderScanner` and `PiiCompleteness`: every value-holding type in the service's packages
  needs a registered case; adding one without a case fails the build.
- `PlantedValues.marker(kind)`: unique, obviously synthetic markers.
- `LogCapture`, `SpanCapture` and `OutboxLeakScan`: search raw Logback events, spans on the real
  export path (after every filter) and the outbox table's text, JSON and binary columns for planted
  markers. Each fails on an empty capture, and no failure message echoes the captured text.

The proof is part of the decision. A test-scope sample service in `sdk-pii` logs, traces and
publishes a planted value; the three channel scans find nothing; a denied payload field leaves no
outbox row; and a negative control shows the gate failing when a value type renders its text or a
value holder has no case.

## Consequences

- A service gets the three channels covered by adding `sdk-pii`, setting its reviewed span keys and
  denied field names, calling the guard in its outbox adapter and, for pattern layouts, replacing
  `%msg` with `%piiMsg`. It proves the result with `sdk-pii-test` in its own build.
- Masking is defence in depth. Patterns cannot recognise every document value, so value types whose
  `toString()` masks their content stay the binding control, proven by the completeness scan.
- `%piiMsg` masks the message only; MDC values and stack traces in a pattern layout are not
  rewritten. The span status description is out of reach of a `SpanFilter`, so exception messages
  must not carry document values in the first place.
- The OCR service keeps its own copy until Phase 28 of the platform restructure, which replaces it
  with these modules.
- `sdk-bom` must list both modules before they are released.

## Alternatives considered

- **A Logback `TurboFilter`.** It runs before the event is built and can only accept or drop it; it
  cannot rewrite a message, an argument or an MDC value. Dropping events loses the log line.
- **Proxying `OutboxWriter` to run the guard implicitly.** The JDBC adapter is both the
  `OutboxWriter` and the `OutboxDispatchStore`; wrapping one interface hides the other from the
  dispatcher's auto-configuration, and an implicit check is easy to bypass unnoticed. An explicit
  call in the adapter is visible in review and in the stack trace.
- **A published samples module.** Every released module must be listed in `sdk-bom`
  (`verifyBomConstraints`); a module that exists only to demonstrate would ship to consumers. The
  sample lives in `sdk-pii`'s test sources instead.
- **Prefix-matching allowlists** (`messaging.*`, `http.*`). A new key under an allowed prefix (a
  record key, a message id) would be exported without review. Keys match exactly.
