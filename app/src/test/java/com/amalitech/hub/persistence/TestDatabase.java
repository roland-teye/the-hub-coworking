package com.amalitech.hub.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.postgresql.ds.PGSimpleDataSource;

/**
 * A separate test database, rebuilt from the project's own schema and seed scripts before
 * each test so every test starts from the same known data. Configured with the
 * HUB_TEST_DB_* environment variables; it refuses any database whose name does not
 * contain "test", because rebuilding deletes everything in it.
 */
final class TestDatabase {

    private static final Path DB_DIRECTORY = Path.of("..", "db");
    private static final DataSource DATA_SOURCE = createDataSource();

    private TestDatabase() {
    }

    static DataSource dataSource() {
        return DATA_SOURCE;
    }

    static void rebuild() {
        for (Path script : rebuildScripts()) {
            runScript(script);
        }
    }

    static long memberId(String email) {
        return lookUpId("SELECT member_id FROM member WHERE email = CAST(? AS citext)", email);
    }

    static long resourceId(String name) {
        return lookUpId("SELECT resource_id FROM resource WHERE name = CAST(? AS citext)", name);
    }

    static long managerStaffId() {
        return lookUpId("SELECT staff_id FROM staff WHERE email = CAST(? AS citext)",
                "manager@thehub.example");
    }

    static long auditEntryCount(String tableName, long rowKey, long staffId) {
        return lookUpId("SELECT count(*) FROM audit_entry "
                        + "WHERE table_name = ? AND row_key = ? AND changed_by = ?",
                tableName, Long.toString(rowKey), staffId);
    }

    private static List<Path> rebuildScripts() {
        try (Stream<Path> schemaScripts = Files.list(DB_DIRECTORY.resolve("schema"))) {
            List<Path> schema = schemaScripts.sorted().toList();
            return Stream.of(
                            Stream.of(DB_DIRECTORY.resolve("reset.sql")),
                            schema.stream(),
                            Stream.of(DB_DIRECTORY.resolve("seed").resolve("01_seed_data.sql")))
                    .flatMap(scripts -> scripts)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not list the schema scripts", e);
        }
    }

    private static void runScript(Path script) {
        try (Connection connection = DATA_SOURCE.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(script));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + script, e);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not run " + script, e);
        }
    }

    private static long lookUpId(String sql, Object... parameters) {
        try (Connection connection = DATA_SOURCE.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException("No row for " + List.of(parameters));
                }
                return resultSet.getLong(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Test lookup failed: " + sql, e);
        }
    }

    private static DataSource createDataSource() {
        String url = requiredVariable("HUB_TEST_DB_URL");
        if (!url.contains("test")) {
            throw new IllegalStateException("HUB_TEST_DB_URL must name a test database "
                    + "(its name must contain \"test\"); the tests delete all its data");
        }
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(requiredVariable("HUB_TEST_DB_USER"));
        dataSource.setPassword(requiredVariable("HUB_TEST_DB_PASSWORD"));
        return dataSource;
    }

    private static String requiredVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Set " + name + " to run the database tests; "
                    + "see README.md");
        }
        return value;
    }
}
