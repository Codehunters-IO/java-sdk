package io.codehunters.pii.sample;

import io.codehunters.messaging.OutboxMessage;
import io.codehunters.messaging.OutboxWriter;
import io.codehunters.pii.event.EventPayloadGuard;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * The outbox adapter a service writes: the guard runs right before the save, inside the same
 * transaction, so a rejected payload leaves no row behind.
 */
@Component
public class SampleOutboxAdapter {

  private final EventPayloadGuard guard;
  private final OutboxWriter writer;
  private final TransactionOperations transactions;

  /**
   * Creates the adapter.
   *
   * @param guard the payload guard from sdk-pii
   * @param writer the JDBC outbox writer
   * @param transactions the transaction the guard and the save share
   */
  public SampleOutboxAdapter(
      EventPayloadGuard guard, OutboxWriter writer, TransactionOperations transactions) {
    this.guard = guard;
    this.writer = writer;
    this.transactions = transactions;
  }

  /**
   * Saves {@code payload} to the outbox for {@code topic}, after the guard accepts it.
   *
   * @param topic the destination topic
   * @param payload the event body
   */
  public void publish(String topic, Object payload) {
    transactions.executeWithoutResult(status -> save(topic, payload));
  }

  private void save(String topic, Object payload) {
    guard.check(payload);
    writer.save(OutboxMessage.builder().topic(topic).message(payload).build());
  }
}
