package io.codehunters.pii.testing;

import java.util.Collection;
import java.util.List;

/** Shared marker checks for the channel helpers. */
final class Leaks {

  private Leaks() {}

  static void requireMarkers(List<String> markers) {
    if (markers.isEmpty()) {
      throw new IllegalArgumentException("markers must not be empty");
    }
    if (markers.stream().anyMatch(String::isEmpty)) {
      throw new IllegalArgumentException("markers must not contain empty strings");
    }
  }

  /** Index of the first marker found in any text, or -1. */
  static int firstLeaked(List<String> markers, Collection<String> texts) {
    for (int i = 0; i < markers.size(); i++) {
      String marker = markers.get(i);
      if (texts.stream().anyMatch(text -> text.contains(marker))) {
        return i;
      }
    }
    return -1;
  }
}
