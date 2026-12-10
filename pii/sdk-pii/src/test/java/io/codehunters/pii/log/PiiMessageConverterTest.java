package io.codehunters.pii.log;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

class PiiMessageConverterTest {

  private static final String MASK = "[REDACTED]";
  private static final String EMAIL = "jane.doe@example.test";

  private final LoggerContext context = new LoggerContext();
  private final Logger logger = context.getLogger("pii-test");

  @Test
  void should_mask_message_when_pii_msg_converter_formats_an_event() {
    PiiMessageConverter converter = started(List.of());

    String rendered = converter.convert(event("sent to {}", EMAIL));

    assertThat(rendered).isEqualTo("sent to " + MASK);
  }

  @Test
  void should_apply_option_patterns_when_converter_has_options() {
    PiiMessageConverter converter = started(List.of("CASE-[0-9]{3}"));

    assertThat(converter.convert(event("opened {}", "CASE-123"))).isEqualTo("opened " + MASK);
  }

  @Test
  void should_render_empty_text_when_event_has_no_message() {
    PiiMessageConverter converter = started(List.of());

    assertThat(converter.convert(event(null))).isEmpty();
  }

  @Test
  void should_mask_through_a_pattern_layout_when_conversion_rule_is_registered() {
    PatternLayout layout = new PatternLayout();
    layout.setContext(context);
    layout.getInstanceConverterMap().put("piiMsg", PiiMessageConverter.class.getName());
    layout.setPattern("%level %piiMsg");
    layout.start();

    assertThat(layout.doLayout(event("sent to {}", EMAIL))).isEqualTo("INFO sent to " + MASK);
  }

  private PiiMessageConverter started(List<String> options) {
    PiiMessageConverter converter = new PiiMessageConverter();
    converter.setContext(context);
    converter.setOptionList(options);
    converter.start();
    return converter;
  }

  private LoggingEvent event(String message, Object... arguments) {
    return new LoggingEvent(
        PiiMessageConverterTest.class.getName(), logger, Level.INFO, message, null, arguments);
  }
}
