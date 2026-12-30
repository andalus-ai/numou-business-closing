package tech.kayys.numou.businessclosing.application;

import java.time.Instant;

/**
 * Transport-driven lease heartbeat. A publisher should invoke this while a
 * delivery is in progress when its transport can safely provide heartbeat
 * opportunities. False means ownership was lost and publication must stop.
 */
@FunctionalInterface
public interface OutboxLeaseHeartbeat {
    boolean renew(Instant now);
}
