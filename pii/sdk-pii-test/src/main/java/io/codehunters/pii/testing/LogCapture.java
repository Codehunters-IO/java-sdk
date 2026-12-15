package io.codehunters.pii.testing;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.opentest4j.AssertionFailedError;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;

/**
 * Captures every Logback event on the root logger and searches everything an encoder can write:
 * formatted and raw message, arguments, MDC values, key-value pairs and the whole throwable chain.
 * Needs Logback as the SLF4J backend. Close it (try-with-resources or {@code @AfterEach}).
 */
public final class LogCapture implements AutoCloseable {

  private final Logger root;
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  private LogCapture(Logger root) {
    this.root = root;
  }

  /**
   * Attaches a started appender to the root logger.
   *
   * @return the running capture
   */
  public static LogCapture start() {
    if (!(LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) instanceof Logger root)) {
      throw new IllegalStateException("LogCapture needs Logback as the SLF4J backend");
    }
    var capture = new LogCapture(root);
    capture.appender.start();
    root.addAppender(capture.appender);
    return capture;
  }

  /**
   * Returns every text the captured events carry, in capture order.
   *
   * @return the captured texts
   */
  public List<String> texts() {
    return events().stream().flatMap(LogCapture::textsOf).toList();
  }

  /**
   * Fails with {@code log channel leaks marker #<i>} when a marker appears in any captured text,
   * and when nothing was captured at all, since a check over no events proves nothing.
   *
   * @param markers planted values; none may be empty
   */
  public void assertNoneContain(List<String> markers) {
    Leaks.requireMarkers(markers);
    if (events().isEmpty()) {
      throw new AssertionFailedError("log channel captured no event");
    }
    int leaked = Leaks.firstLeaked(markers, texts());
    if (leaked >= 0) {
      throw new AssertionFailedError("log channel leaks marker #" + leaked);
    }
  }

  @Override
  public void close() {
    root.detachAppender(appender);
    appender.stop();
  }

  private List<ILoggingEvent> events() {
    synchronized (appender) {
      return List.copyOf(appender.list);
    }
  }

  private static Stream<String> textsOf(ILoggingEvent event) {
    return Stream.of(
            Stream.of(event.getFormattedMessage(), event.getMessage()),
            arguments(event),
            event.getMDCPropertyMap().values().stream(),
            keyValues(event),
            Stream.of(throwable(event.getThrowableProxy())))
        .flatMap(texts -> texts)
        .filter(Objects::nonNull);
  }

  private static Stream<String> arguments(ILoggingEvent event) {
    Object[] arguments = event.getArgumentArray();
    return arguments == null ? Stream.empty() : Stream.of(arguments).map(String::valueOf);
  }

  private static Stream<String> keyValues(ILoggingEvent event) {
    List<KeyValuePair> pairs = event.getKeyValuePairs();
    return pairs == null ? Stream.empty() : pairs.stream().map(pair -> pair.key + "=" + pair.value);
  }

  private static String throwable(IThrowableProxy proxy) {
    return proxy == null ? null : ThrowableProxyUtil.asString(proxy);
  }
}
