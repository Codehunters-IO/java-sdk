# Changelog — sdk-pii

## 1.0.1

### Security
- `Redactor` masks an email followed by a period, comma, closing parenthesis or angle bracket
  (`mail a@b.com.` was left unchanged).
- `Redactor` matches emails in linear time: the local part is bounded at 256 characters, domain
  labels at 63, at most 9 labels and a TLD of 2 to 24 letters, and the rule is skipped on text
  without `@`. A 100,000-character run took about 50 s before; it now takes milliseconds.
- `Redactor` no longer overflows the stack on a very long digit run split by dashes or spaces.
- `PiiGuardViolation` messages no longer copy map keys that do not look like property names: a key
  prints only if it starts with a lower-case letter, has only letters, digits or `_`, and is at
  most 40 characters; every other key prints as `<key#N>`. Keys are also checked against the
  length limit and the denied names.

### Added
- `EventPayloadGuard.DEFAULT_DENIED_FIELDS`: the five names always denied.

### Changed
- Configured `codehunters.pii.event.denied-fields` now extend the defaults instead of replacing them.
- Denied field names match ignoring case, `_` and `-`: `ocr_text`, `RAW_TEXT` and `raw-text` are
  rejected.
- `EventPayloadGuard` rejects binary data longer than `max-string-length` bytes, and nodes it cannot
  inspect (raw JSON values, other embedded objects).
- `EventPayloadGuard` rejects a key longer than `max-string-length`.
- The digit-run rule keeps UUIDs and ISO dates, which were masked before. A rule with a named group
  `keep` leaves `keep` matches unchanged.
- An email local part longer than 256 characters is masked from its 256th-last character onward.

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
