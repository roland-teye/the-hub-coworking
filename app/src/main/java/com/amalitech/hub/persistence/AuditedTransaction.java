package com.amalitech.hub.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * Runs changes to audited tables in one transaction that first tells the database which
 * staff member is acting. The audit trigger reads that setting and refuses changes
 * without it. The setting is local to the transaction, so it never leaks to the next
 * user of the same connection.
 */
final class AuditedTransaction {

    private static final String IDENTIFY_STAFF_SQL = "SELECT set_config('app.staff_id', ?, true)";

    private final DataSource dataSource;

    AuditedTransaction(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    <T> T run(long actingStaffId, SqlWork<T> work) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                identifyStaff(connection, actingStaffId);
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                rollbackQuietly(connection, e);
                throw e;
            }
        }
    }

    private static void identifyStaff(Connection connection, long actingStaffId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(IDENTIFY_STAFF_SQL)) {
            statement.setString(1, Long.toString(actingStaffId));
            statement.execute();
        }
    }

    /** Keeps the original failure as the main exception if the rollback also fails. */
    private static void rollbackQuietly(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }
}
