package com.amalitech.hub.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import com.amalitech.hub.model.Member;
import com.amalitech.hub.model.NewMember;

public final class JdbcMemberDao implements MemberDao {

    private static final String COLUMNS = "member_id, full_name, email, company_id, joined_on";

    private static final String INSERT_SQL =
            "INSERT INTO member (full_name, email, company_id, joined_on) VALUES (?, ?, ?, ?) "
                    + "RETURNING " + COLUMNS;
    private static final String SELECT_BY_ID_SQL =
            "SELECT " + COLUMNS + " FROM member WHERE member_id = ?";
    private static final String SELECT_BY_EMAIL_SQL =
            "SELECT " + COLUMNS + " FROM member WHERE email = CAST(? AS citext)";
    private static final String SELECT_ALL_SQL =
            "SELECT " + COLUMNS + " FROM member ORDER BY full_name";
    private static final String UPDATE_SQL =
            "UPDATE member SET full_name = ?, email = ?, company_id = ?, joined_on = ? "
                    + "WHERE member_id = ?";
    private static final String DELETE_SQL = "DELETE FROM member WHERE member_id = ?";

    private final DataSource dataSource;

    public JdbcMemberDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Member create(NewMember newMember) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
            bindDetails(statement, newMember.fullName(), newMember.email(),
                    newMember.companyId(), newMember.joinedOn());
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return toMember(resultSet);
            }
        } catch (SQLException e) {
            throw conflictingEmail(e, newMember.email(), "Could not create member " + newMember.email());
        }
    }

    @Override
    public Optional<Member> findById(long id) {
        return findOne(SELECT_BY_ID_SQL, id, "Could not read member " + id);
    }

    @Override
    public Optional<Member> findByEmail(String email) {
        return findOne(SELECT_BY_EMAIL_SQL, email, "Could not read member " + email);
    }

    @Override
    public List<Member> findAll() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            List<Member> members = new ArrayList<>();
            while (resultSet.next()) {
                members.add(toMember(resultSet));
            }
            return members;
        } catch (SQLException e) {
            throw new DataAccessException("Could not list members", e);
        }
    }

    @Override
    public boolean update(Member member) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPDATE_SQL)) {
            bindDetails(statement, member.fullName(), member.email(),
                    member.companyId(), member.joinedOn());
            statement.setLong(5, member.id());
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw conflictingEmail(e, member.email(), "Could not update member " + member.id());
        }
    }

    @Override
    public boolean delete(long id) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_SQL)) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            if (SqlStates.FOREIGN_KEY_VIOLATION.equals(e.getSQLState())) {
                throw new MemberHasHistoryException(id, e);
            }
            throw new DataAccessException("Could not delete member " + id, e);
        }
    }

    private Optional<Member> findOne(String sql, Object key, String failureMessage) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, key);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(toMember(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException(failureMessage, e);
        }
    }

    private static void bindDetails(PreparedStatement statement, String fullName, String email,
                                    Long companyId, LocalDate joinedOn) throws SQLException {
        statement.setString(1, fullName);
        statement.setString(2, email);
        statement.setObject(3, companyId, Types.BIGINT);
        statement.setObject(4, joinedOn);
    }

    private static Member toMember(ResultSet resultSet) throws SQLException {
        return new Member(
                resultSet.getLong("member_id"),
                resultSet.getString("full_name"),
                resultSet.getString("email"),
                resultSet.getObject("company_id", Long.class),
                resultSet.getObject("joined_on", LocalDate.class));
    }

    private static RuntimeException conflictingEmail(SQLException e, String email, String failureMessage) {
        if (SqlStates.UNIQUE_VIOLATION.equals(e.getSQLState())) {
            return new DuplicateEmailException(email, e);
        }
        return new DataAccessException(failureMessage, e);
    }
}
