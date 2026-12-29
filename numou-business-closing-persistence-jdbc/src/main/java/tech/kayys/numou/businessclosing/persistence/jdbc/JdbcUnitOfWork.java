package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.UnitOfWork;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Transaction boundary shared by JDBC repositories on the calling thread.
 * Nested calls join the outer transaction; a nested failure marks it rollback-only.
 */
public final class JdbcUnitOfWork implements UnitOfWork {
    private final DataSource dataSource;
    private final ThreadLocal<Connection> current = new ThreadLocal<>();
    private final ThreadLocal<Throwable> rollbackOnly = new ThreadLocal<>();

    public JdbcUnitOfWork(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    Connection connection() {
        Connection connection = current.get();
        if (connection == null) throw new IllegalStateException("JDBC repository access requires an active UnitOfWork");
        return connection;
    }

    @Override
    public <T> T execute(Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        if (current.get() != null) {
            try {
                return work.get();
            } catch (RuntimeException | Error failure) {
                if (rollbackOnly.get() == null) rollbackOnly.set(failure);
                throw failure;
            }
        }
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            current.set(connection);
            try {
                T result = work.get();
                Throwable failure = rollbackOnly.get();
                if (failure != null) {
                    throw new JdbcPersistenceException("Transaction marked rollback-only by nested work", failure);
                }
                try {
                    connection.commit();
                } catch (SQLException commitFailure) {
                    rollback(connection, commitFailure);
                    throw new JdbcPersistenceException("JDBC transaction commit failed", commitFailure);
                }
                return result;
            } catch (RuntimeException | Error failure) {
                rollback(connection, failure);
                throw failure;
            } finally {
                current.remove();
                rollbackOnly.remove();
                try { connection.setAutoCommit(previousAutoCommit); }
                catch (SQLException ignored) { /* connection is closed by try-with-resources */ }
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("JDBC unit of work failed", failure);
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try { connection.rollback(); }
        catch (SQLException rollbackFailure) { original.addSuppressed(rollbackFailure); }
    }
}
