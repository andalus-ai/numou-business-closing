package tech.kayys.numou.businessclosing.application;

import tech.kayys.numou.businessclosing.domain.ClosingPeriod;
import tech.kayys.numou.businessclosing.domain.ClosingPeriodId;

import java.util.Optional;

public interface ClosingPeriodRepository {
    Optional<ClosingPeriod> getForUpdate(String tenantId, ClosingPeriodId periodId);
    void save(ClosingPeriod period, long expectedRevision);
}
