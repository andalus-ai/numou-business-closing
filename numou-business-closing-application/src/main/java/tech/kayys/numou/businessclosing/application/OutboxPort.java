package tech.kayys.numou.businessclosing.application;

import tech.kayys.numou.businessclosing.domain.ClosingPeriodOpened;

public interface OutboxPort {
    /** Persist the event in the same transaction as aggregate and idempotency changes. */
    void append(ClosingPeriodOpened event);
}
