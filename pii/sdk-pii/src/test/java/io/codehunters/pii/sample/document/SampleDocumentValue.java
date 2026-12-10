package io.codehunters.pii.sample.document;

import java.util.Objects;

/**
 * Text read from a document. The binding control: {@link #toString()} reports the length only, so
 * logging or concatenating the value never copies the text.
 *
 * @param text the document text
 */
public record SampleDocumentValue(String text) {

  /** Rejects a missing text. */
  public SampleDocumentValue {
    Objects.requireNonNull(text, "text");
  }

  @Override
  public String toString() {
    return "SampleDocumentValue[length=" + text.length() + "]";
  }
}
