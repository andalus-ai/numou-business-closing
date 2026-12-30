package tech.kayys.numou.businessclosing.application;

/** External transport adapter. Delivery is at-least-once; consumers must deduplicate by eventId. */
public interface OutboxEventPublisher {
    void publish(OutboxMessage message);
}
