package tech.kayys.numou.businessclosing.application;

/** External transport adapter. Delivery is at-least-once; consumers must deduplicate by eventId. */
public interface OutboxEventPublisher {
    void publish(OutboxMessage message);
    /**
     * Heartbeat-aware extension point. Legacy publishers remain compatible.
     * Long-running transports should override this method and call heartbeat.renew(now)
     * periodically; false means ownership was lost and publication must stop.
     */
    default void publish(OutboxMessage message, OutboxLeaseHeartbeat heartbeat) { publish(message); }
}
