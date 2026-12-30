package tech.kayys.numou.businessclosing.persistence.jdbc;

/** Raised when a tenant reuses an idempotency key for a different request. */
public final class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String message) {
        super(message);
    }
}
