package io.codehunters.pii.sample.leaky;

/**
 * The planted mistake of the negative control: a document value with the default record {@code
 * toString()}, which renders the text. Never registered with a {@code PiiCase}.
 *
 * @param text the document text
 */
public record LeakingDocumentValue(String text) {}
