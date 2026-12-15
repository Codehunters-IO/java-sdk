package io.codehunters.pii.sample;

import io.codehunters.pii.sample.document.SampleDocumentValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/**
 * A service that touches every outbound channel with a document value: it logs the value as an
 * argument and in MDC, tags a span with the raw text, fails once with an exception that names the
 * value, and writes an outbox event. Only the value type's masked {@code toString()} and sdk-pii
 * stand between the text and the channels.
 */
@Service
public class SampleIntakeService {

  /** The observation, and span, name. */
  public static final String OBSERVATION = "sample.intake";

  /** The span tag that carries the raw text and that the span filter must drop. */
  public static final String TEXT_KEY = "document.text";

  /** The outbox topic. */
  public static final String TOPIC = "sample.document.received";

  private static final Logger log = LoggerFactory.getLogger(SampleIntakeService.class);
  private static final String MDC_KEY = "document";

  private final ObservationRegistry observations;
  private final SampleOutboxAdapter outbox;

  /**
   * Creates the service.
   *
   * @param observations the registry spans are opened on
   * @param outbox the guarded outbox adapter
   */
  public SampleIntakeService(ObservationRegistry observations, SampleOutboxAdapter outbox) {
    this.observations = observations;
    this.outbox = outbox;
  }

  /**
   * Takes a document in and announces it on the outbox.
   *
   * @param document the document value
   * @return the id assigned to the document
   */
  public UUID intake(SampleDocumentValue document) {
    UUID documentId = UUID.randomUUID();
    try (var ignored = MDC.putCloseable(MDC_KEY, String.valueOf(document))) {
      log.info("Received document {}", document);
      parseObserved(document);
      outbox.publish(TOPIC, new SampleIntakeEvent(documentId, document.text().length()));
    }
    return documentId;
  }

  private void parseObserved(SampleDocumentValue document) {
    var observation =
        Observation.createNotStarted(OBSERVATION, observations)
            .highCardinalityKeyValue(TEXT_KEY, document.text());
    try {
      observation.observe(() -> parse(document));
    } catch (IllegalStateException e) {
      log.warn("Parsing failed for {}, kept for review", document, e);
    }
  }

  private static void parse(SampleDocumentValue document) {
    throw new IllegalStateException("could not parse " + document);
  }
}
