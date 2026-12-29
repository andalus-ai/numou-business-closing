package tech.kayys.numou.businessclosing.application;

import java.util.Optional;

public interface IdempotencyPort {
    /**
     * Return the prior result only when the stored request fingerprint matches.
     * A reused key with a different fingerprint must fail with an idempotency conflict.
     */
    Optional<OpenClosingPeriod.Result> find(String tenantId, String key, String requestFingerprint);
    void record(String tenantId, String key, String requestFingerprint, OpenClosingPeriod.Result result);
}
