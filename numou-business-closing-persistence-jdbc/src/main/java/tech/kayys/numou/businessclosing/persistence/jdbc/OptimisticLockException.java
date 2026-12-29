package tech.kayys.numou.businessclosing.persistence.jdbc;

public final class OptimisticLockException extends RuntimeException {
    public OptimisticLockException(String message) { super(message); }
}
