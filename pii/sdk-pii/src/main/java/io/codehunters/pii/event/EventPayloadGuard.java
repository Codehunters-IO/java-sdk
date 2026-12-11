package io.codehunters.pii.event;

import io.codehunters.pii.config.PiiProperties;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rejects an outbox payload that could carry a document value, before it is stored. Call {@link
 * #check(Object)} in the outbox adapter right before {@code OutboxWriter.save}, inside the same
 * transaction, so a violation rolls the business write back with it (fail closed).
 *
 * <p>The payload is serialized with the application's {@link JsonMapper}, the way the outbox stores
 * it, and walked at every depth. A field whose name is denied, or a string longer than the limit,
 * raises a {@link PiiGuardViolation} naming the JSON path, never the value.
 */
public final class EventPayloadGuard {

  private static final String ROOT = "$";

  private final JsonMapper jsonMapper;
  private final Set<String> deniedFields;
  private final int maxStringLength;

  /**
   * Creates the guard.
   *
   * @param jsonMapper the mapper the outbox serializes payloads with
   * @param rules the denied field names and the string length limit
   */
  public EventPayloadGuard(JsonMapper jsonMapper, PiiProperties.Event rules) {
    this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper");
    this.deniedFields = Set.copyOf(rules.deniedFields());
    this.maxStringLength = rules.maxStringLength();
  }

  /**
   * Checks a payload.
   *
   * @param payload the event body about to be saved; never {@code null}
   * @throws PiiGuardViolation when a denied field or an over-long string is found
   */
  public void check(Object payload) {
    Objects.requireNonNull(payload, "payload");
    inspect(jsonMapper.valueToTree(payload), ROOT);
  }

  private void inspect(JsonNode node, String path) {
    if (node.isObject()) {
      node.properties().forEach(field -> inspectField(field, path));
    } else if (node.isArray()) {
      for (int index = 0; index < node.size(); index++) {
        inspect(node.get(index), path + "[" + index + "]");
      }
    } else if (node.isString() && node.stringValue().length() > maxStringLength) {
      throw new PiiGuardViolation(
          "payload field " + path + " exceeds " + maxStringLength + " characters");
    }
  }

  private void inspectField(Map.Entry<String, JsonNode> field, String parent) {
    String path = parent + "." + field.getKey();
    if (deniedFields.contains(field.getKey())) {
      throw new PiiGuardViolation("payload field " + path + " is not allowed");
    }
    inspect(field.getValue(), path);
  }
}
