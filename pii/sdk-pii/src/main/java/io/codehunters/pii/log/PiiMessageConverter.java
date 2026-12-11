package io.codehunters.pii.log;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.List;

/**
 * Logback {@code %piiMsg}: the formatted message with document values masked by a {@link Redactor}.
 * Register it in {@code logback-spring.xml} and use it instead of {@code %msg}:
 *
 * <pre>{@code
 * <conversionRule conversionWord="piiMsg" class="io.codehunters.pii.log.PiiMessageConverter"/>
 * }</pre>
 *
 * <p>Options ({@code %piiMsg{CASE-[0-9]+}}) add patterns on top of the defaults. A Logback turbo
 * filter is not used because it can only drop an event, never rewrite it.
 */
public final class PiiMessageConverter extends ClassicConverter {

  private Redactor redactor = Redactor.defaults();

  /** Creates the converter. Instantiated by Logback. */
  public PiiMessageConverter() {}

  @Override
  public void start() {
    List<String> options = getOptionList();
    redactor = Redactor.defaults().withExtra(options == null ? List.of() : options);
    super.start();
  }

  @Override
  public String convert(ILoggingEvent event) {
    String message = event.getFormattedMessage();
    return message == null ? "" : redactor.redact(message);
  }
}
