# Changelog — sdk-pii

## 1.0.0

### Added
- `PiiScrubbingSpanFilter`: default-deny, exact-match span tag allowlist (generic base plus
  `codehunters.pii.span.allowed-keys`); `exception` events dropped, errors reduced to their type.
- `Redactor`: framework-free masking of digit runs, email addresses, IBAN-like numbers and MRZ
  lines, with `codehunters.pii.log.extra-patterns`.
- `PiiStructuredLoggingCustomizer`: masks string values in Spring Boot structured JSON logs,
  registered through `META-INF/spring.factories`.
- `PiiMessageConverter`: Logback `%piiMsg` conversion word for pattern layouts.
- `EventPayloadGuard` and `PiiGuardViolation`: reject outbox payloads with a denied field or an
  over-long string before `OutboxWriter.save`, naming the JSON path only.
- `PiiAutoConfiguration` and `PiiProperties` under `codehunters.pii.*`; each piece activates only
  when its stack is on the classpath, and `codehunters.pii.enabled=false` turns them off.
