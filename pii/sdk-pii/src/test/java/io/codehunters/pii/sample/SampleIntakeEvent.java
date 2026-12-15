package io.codehunters.pii.sample;

import java.util.UUID;

/**
 * The event the sample publishes: identifiers and sizes only, never the text.
 *
 * @param documentId the document's id
 * @param textLength the number of characters read
 */
public record SampleIntakeEvent(UUID documentId, int textLength) {}
