package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.IdempotencyPort;
import tech.kayys.numou.businessclosing.application.OpenClosingPeriod;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Durable, tenant-scoped idempotency records for the open-period command. */
public final class JdbcIdempotencyPort implements IdempotencyPort {
    private static final String OPERATION = "business-closing.period.open";
    private final JdbcUnitOfWork unitOfWork;

    public JdbcIdempotencyPort(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public Optional<OpenClosingPeriod.Result> find(String tenantId, String key, String requestFingerprint) {
        requireText(tenantId, "tenantId");
        requireText(key, "idempotencyKey");
        requireText(requestFingerprint, "requestFingerprint");
        String sql = """
                SELECT request_fingerprint, result_period_id, result_status, result_revision
                  FROM business_closing_idempotency
                 WHERE tenant_id = ? AND operation = ? AND idempotency_key = ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setString(2, OPERATION);
            statement.setString(3, key);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) return Optional.empty();
                verifyFingerprint(row.getString("request_fingerprint"), requestFingerprint);
                return Optional.of(result(row));
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to read idempotency record", failure);
        }
    }

    @Override
    public void record(String tenantId, String key, String requestFingerprint, OpenClosingPeriod.Result result) {
        requireText(tenantId, "tenantId");
        requireText(key, "idempotencyKey");
        requireText(requestFingerprint, "requestFingerprint");
        Objects.requireNonNull(result, "result");
        String insert = """
                INSERT INTO business_closing_idempotency
                    (tenant_id, operation, idempotency_key, request_fingerprint,
                     result_period_id, result_status, result_revision)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (tenant_id, operation, idempotency_key) DO NOTHING
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(insert)) {
            statement.setString(1, tenantId);
            statement.setString(2, OPERATION);
            statement.setString(3, key);
            statement.setString(4, requestFingerprint);
            statement.setObject(5, result.periodId().value());
            statement.setString(6, result.status());
            statement.setLong(7, result.revision());
            statement.executeUpdate();
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to record idempotency result", failure);
        }

        // A concurrent insert may have won. Read the canonical row and verify both
        // its fingerprint and result instead of silently accepting a mismatched key.
        Optional<OpenClosingPeriod.Result> canonical = find(tenantId, key, requestFingerprint);
        if (canonical.isEmpty() || !sameResult(canonical.get(), result)) {
            throw new IdempotencyConflictException("Idempotency key already has a different result");
        }
    }

    private static OpenClosingPeriod.Result result(ResultSet row) throws SQLException {
        return new OpenClosingPeriod.Result(
                new tech.kayys.numou.businessclosing.domain.ClosingPeriodId(
                        row.getObject("result_period_id", UUID.class)),
                row.getString("result_status"),
                row.getLong("result_revision"));
    }

    private static boolean sameResult(OpenClosingPeriod.Result left, OpenClosingPeriod.Result right) {
        return left.periodId().equals(right.periodId())
                && left.status().equals(right.status())
                && left.revision() == right.revision();
    }

    private static void verifyFingerprint(String stored, String requested) {
        if (!stored.equals(requested)) {
            throw new IdempotencyConflictException("Idempotency key was already used for a different request");
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
}
