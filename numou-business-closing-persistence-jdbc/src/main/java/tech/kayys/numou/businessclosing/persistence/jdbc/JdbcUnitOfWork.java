package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.UnitOfWork;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Transaction boundary shared by JDBC repositories on the calling thread.
 * Nested calls join the outer transaction; only the outer boundary commits or rolls back.
 */
public final class JdbcUnitOfWork implements UnitOfWork {
    private final DataSource dataSource;
    private final ThreadLocal<Connection> current = new ThreadLocal<>();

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
        if (current.get() != null) return work.get();
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            current.set(connection);
            try {
                T result = work.get();
                connection.commit();
                return result;
            } catch (RuntimeException | Error failure) {
                rollback(connection, failure);
                throw failure;
            } finally {
                current.remove();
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
