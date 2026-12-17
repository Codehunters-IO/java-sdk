package io.codehunters.pii.event;

import io.codehunters.pii.config.PiiProperties;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.POJONode;

/**
 * Rejects an outbox payload that could carry a document value, before it is stored. Call {@link
 * #check(Object)} in the outbox adapter right before {@code OutboxWriter.save}, inside the same
 * transaction, so a violation rolls the business write back with it (fail closed).
 *
 * <p>The payload is serialized with the application's {@link JsonMapper}, the way the outbox stores
 * it, and walked at every depth. A field whose name is denied, a key or string longer than the
 * limit, binary data longer than the limit, or a node that cannot be inspected raises a {@link
 * PiiGuardViolation} naming the JSON path, never the value.
 *
 * <p>Denied names are {@link #DEFAULT_DENIED_FIELDS} plus the configured ones, matched ignoring
 * case, {@code _} and {@code -}. A map key can be data, so a key is printed in a path only when it
 * looks like a property name: a lower-case letter first, then only letters, digits or {@code _}, at
 * most 40 characters. Every other key is printed as {@code <key#N>}, N being its 0-based position
 * in its object. A lower-camel key that happens to be a value, such as a surname, still prints;
 * value-keyed payloads are forbidden by design and this guard is defence in depth.
 */
public final class EventPayloadGuard {

  /** Field names always denied, whatever the configuration adds. */
  public static final Set<String> DEFAULT_DENIED_FIELDS =
      Set.of("value", "rawText", "text", "content", "ocrText");

  private static final String ROOT = "$";
  private static final Pattern SAFE_KEY = Pattern.compile("[a-z][A-Za-z0-9_]{0,39}");
  private static final Pattern SEPARATORS = Pattern.compile("[_-]");

  private final JsonMapper jsonMapper;
  private final Set<String> deniedFields;
  private final int maxStringLength;

  /**
   * Creates the guard.
   *
   * @param jsonMapper the mapper the outbox serializes payloads with
   * @param rules the denied field names added to {@link #DEFAULT_DENIED_FIELDS} and the length
   *     limit
   */
  public EventPayloadGuard(JsonMapper jsonMapper, PiiProperties.Event rules) {
    this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper");
    this.deniedFields =
        Stream.concat(DEFAULT_DENIED_FIELDS.stream(), rules.deniedFields().stream())
            .map(EventPayloadGuard::normalize)
            .collect(Collectors.toUnmodifiableSet());
    this.maxStringLength = rules.maxStringLength();
  }

  /**
   * Checks a payload.
   *
   * @param payload the event body about to be saved; never {@code null}
   * @throws PiiGuardViolation when a denied field, an over-long key, string or binary value, or a
   *     node that cannot be inspected is found
   */
  public void check(Object payload) {
    Objects.requireNonNull(payload, "payload");
    inspect(jsonMapper.valueToTree(payload), ROOT);
  }

  private void inspect(JsonNode node, String path) {
    if (node.isObject()) {
      inspectProperties(node, path);
    } else if (node.isArray()) {
      for (int index = 0; index < node.size(); index++) {
        inspect(node.get(index), path + "[" + index + "]");
      }
    } else {
      inspectLeaf(node, path);
    }
  }

  private void inspectProperties(JsonNode node, String path) {
    int position = 0;
    for (Map.Entry<String, JsonNode> field : node.properties()) {
      inspectField(field, path, position++);
    }
  }

  private void inspectLeaf(JsonNode node, String path) {
    if (node.isString() && node.stringValue().length() > maxStringLength) {
      throw new PiiGuardViolation(
          "payload field " + path + " exceeds " + maxStringLength + " characters");
    }
    if (node.isBinary() || node.isPojo()) {
      inspectEmbedded(node, path);
    }
  }

  private void inspectEmbedded(JsonNode node, String path) {
    if (!(embeddedValue(node) instanceof byte[] bytes)) {
      throw new PiiGuardViolation("payload field " + path + " cannot be inspected");
    }
    if (bytes.length > maxStringLength) {
      throw new PiiGuardViolation(
          "payload field " + path + " exceeds " + maxStringLength + " bytes");
    }
  }

  /** Jackson keeps a {@code byte[]} as a POJO node when it converts a value to a tree. */
  private static Object embeddedValue(JsonNode node) {
    return node instanceof POJONode pojo ? pojo.getPojo() : node.binaryValue();
  }

  private void inspectField(Map.Entry<String, JsonNode> field, String parent, int position) {
    String key = field.getKey();
    checkKeyLength(key, parent);
    String path = parent + "." + segment(key, position);
    if (deniedFields.contains(normalize(key))) {
      throw new PiiGuardViolation("payload field " + path + " is not allowed");
    }
    inspect(field.getValue(), path);
  }

  private void checkKeyLength(String key, String parent) {
    if (key.length() > maxStringLength) {
      throw new PiiGuardViolation(
          "payload key under " + parent + " exceeds " + maxStringLength + " characters");
    }
  }

  private static String segment(String key, int position) {
    return SAFE_KEY.matcher(key).matches() ? key : "<key#" + position + ">";
  }

  private static String normalize(String name) {
    return SEPARATORS.matcher(name.toLowerCase(Locale.ROOT)).replaceAll("");
  }
}
