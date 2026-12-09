package com.barry.budgetmanagement.sync;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;

/**
 * Prevents two syncs of the same account at the same time (scheduled task and "refresh" button), with a
 * PostgreSQL advisory lock.
 *
 * <p>The lock is taken with {@code pg_try_advisory_xact_lock} in a transaction of its own, on a dedicated
 * connection, held for the whole sync: the sync itself writes in other transactions and calls the bank
 * outside any. Ending that transaction releases the lock, even if the sync fails; if the application dies,
 * PostgreSQL releases it with the connection.
 */
@Component
class SyncLock {

    /**
     * First key of the lock, so that sync locks never collide with other advisory locks ("SYNC").
     */
    private static final int NAMESPACE = 0x53594E43;
    private static final String TRY_LOCK = "SELECT pg_try_advisory_xact_lock(?, hashtext(?))";

    private final DataSource dataSource;

    /**
     * Creates the lock.
     *
     * @param dataSource source of the dedicated connection
     */
    SyncLock(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Runs a task if no other one holds the lock of the account, without waiting.
     *
     * @param accountId account to lock
     * @param task      work to run while holding the lock
     * @param <T>       result of the task
     * @return the result, or empty if the account is already locked
     */
    <T> Optional<T> runIfFree(UUID accountId, Supplier<T> task) {
        // Not DataSourceUtils: the lock must live in its own transaction, outside any Spring-managed one.
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                return tryLock(connection, accountId) ? Optional.of(task.get()) : Optional.empty();
            } finally {
                connection.rollback();
            }
        } catch (SQLException e) {
            throw new DataAccessResourceFailureException("Sync lock unavailable", e);
        }
    }

    private static boolean tryLock(Connection connection, UUID accountId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(TRY_LOCK)) {
            statement.setInt(1, NAMESPACE);
            statement.setString(2, accountId.toString());
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }
}
