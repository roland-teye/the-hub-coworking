package com.amalitech.hub.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.postgresql.util.PSQLException;

import com.amalitech.hub.model.Booking;
import com.amalitech.hub.model.BookingStatus;
import com.amalitech.hub.model.NewBooking;

public final class JdbcBookingDao implements BookingDao {

    private static final String COLUMNS = "booking_id, member_id, resource_id, starts_at, "
            + "ends_at, status, cancelled_at, created_at";

    private static final String INSERT_SQL =
            "INSERT INTO booking (member_id, resource_id, starts_at, ends_at) VALUES (?, ?, ?, ?) "
                    + "RETURNING " + COLUMNS;
    private static final String SELECT_BY_ID_SQL =
            "SELECT " + COLUMNS + " FROM booking WHERE booking_id = ?";
    private static final String SELECT_BY_MEMBER_SQL =
            "SELECT " + COLUMNS + " FROM booking WHERE member_id = ? ORDER BY starts_at";
    private static final String UPDATE_SQL =
            "UPDATE booking SET member_id = ?, resource_id = ?, starts_at = ?, ends_at = ? "
                    + "WHERE booking_id = ? AND status = 'ACTIVE'";
    private static final String CANCEL_SQL =
            "UPDATE booking SET status = 'CANCELLED', cancelled_at = now() "
                    + "WHERE booking_id = ? AND status = 'ACTIVE'";

    private final DataSource dataSource;
    private final AuditedTransaction auditedTransaction;

    public JdbcBookingDao(DataSource dataSource) {
        this.dataSource = dataSource;
        this.auditedTransaction = new AuditedTransaction(dataSource);
    }

    @Override
    public Booking create(NewBooking newBooking, long actingStaffId) {
        try {
            return auditedTransaction.run(actingStaffId,
                    connection -> insert(connection, newBooking));
        } catch (SQLException e) {
            throw translate(e, newBooking.resourceId(), "Could not create booking");
        }
    }

    @Override
    public Optional<Booking> findById(long id) {
        List<Booking> bookings = query(SELECT_BY_ID_SQL, id, "Could not read booking " + id);
        return bookings.stream().findFirst();
    }

    @Override
    public List<Booking> findByMember(long memberId) {
        return query(SELECT_BY_MEMBER_SQL, memberId,
                "Could not list bookings of member " + memberId);
    }

    @Override
    public boolean update(Booking booking, long actingStaffId) {
        try {
            return auditedTransaction.run(actingStaffId,
                    connection -> updateRow(connection, booking));
        } catch (SQLException e) {
            throw translate(e, booking.resourceId(), "Could not update booking " + booking.id());
        }
    }

    @Override
    public boolean cancel(long id, long actingStaffId) {
        try {
            return auditedTransaction.run(actingStaffId, connection -> cancelRow(connection, id));
        } catch (SQLException e) {
            throw new DataAccessException("Could not cancel booking " + id, e);
        }
    }

    private static Booking insert(Connection connection, NewBooking newBooking)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
            bindDetails(statement, newBooking.memberId(), newBooking.resourceId(),
                    newBooking.startsAt(), newBooking.endsAt());
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return toBooking(resultSet);
            }
        }
    }

    private static boolean updateRow(Connection connection, Booking booking) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_SQL)) {
            bindDetails(statement, booking.memberId(), booking.resourceId(),
                    booking.startsAt(), booking.endsAt());
            statement.setLong(5, booking.id());
            return statement.executeUpdate() == 1;
        }
    }

    private static boolean cancelRow(Connection connection, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(CANCEL_SQL)) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    private List<Booking> query(String sql, long key, String failureMessage) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, key);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<Booking> bookings = new ArrayList<>();
                while (resultSet.next()) {
                    bookings.add(toBooking(resultSet));
                }
                return bookings;
            }
        } catch (SQLException e) {
            throw new DataAccessException(failureMessage, e);
        }
    }

    private static void bindDetails(PreparedStatement statement, long memberId, long resourceId,
                                    LocalDateTime startsAt, LocalDateTime endsAt)
            throws SQLException {
        statement.setLong(1, memberId);
        statement.setLong(2, resourceId);
        statement.setObject(3, startsAt);
        statement.setObject(4, endsAt);
    }

    private static Booking toBooking(ResultSet resultSet) throws SQLException {
        return new Booking(
                resultSet.getLong("booking_id"),
                resultSet.getLong("member_id"),
                resultSet.getLong("resource_id"),
                resultSet.getObject("starts_at", LocalDateTime.class),
                resultSet.getObject("ends_at", LocalDateTime.class),
                BookingStatus.valueOf(resultSet.getString("status")),
                resultSet.getObject("cancelled_at", OffsetDateTime.class),
                resultSet.getObject("created_at", OffsetDateTime.class));
    }

    /** Turns the database's refusal of a booking into an exception the caller can act on. */
    private static RuntimeException translate(SQLException e, long resourceId,
                                              String failureMessage) {
        String sqlState = e.getSQLState();
        if (SqlStates.EXCLUSION_VIOLATION.equals(sqlState)) {
            return new BookingConflictException(resourceId, e);
        }
        if (SqlStates.CHECK_VIOLATION.equals(sqlState) || isBookingForeignKey(e)) {
            return new BookingRuleException(reasonFrom(e), e);
        }
        return new DataAccessException(failureMessage, e);
    }

    private static boolean isBookingForeignKey(SQLException e) {
        return SqlStates.FOREIGN_KEY_VIOLATION.equals(e.getSQLState())
                && constraintName(e).startsWith("booking_");
    }

    /** The database's one-line reason. */
    private static String reasonFrom(SQLException e) {
        if (e instanceof PSQLException psqlException
                && psqlException.getServerErrorMessage() != null) {
            return psqlException.getServerErrorMessage().getMessage();
        }
        return e.getMessage();
    }

    private static String constraintName(SQLException e) {
        if (e instanceof PSQLException psqlException
                && psqlException.getServerErrorMessage() != null
                && psqlException.getServerErrorMessage().getConstraint() != null) {
            return psqlException.getServerErrorMessage().getConstraint();
        }
        return "";
    }
}
