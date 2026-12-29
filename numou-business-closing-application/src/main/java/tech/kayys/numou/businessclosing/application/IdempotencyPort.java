package tech.kayys.numou.businessclosing.application;

import java.util.Optional;

public interface IdempotencyPort {
    Optional<OpenClosingPeriod.Result> find(String tenantId, String key);
    void record(String tenantId, String key, OpenClosingPeriod.Result result);
}
