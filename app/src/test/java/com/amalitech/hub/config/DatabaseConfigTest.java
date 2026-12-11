package com.amalitech.hub.config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

    private static final Map<String, String> COMPLETE_SETTINGS = Map.of(
            "HUB_DB_URL", "jdbc:postgresql://localhost:5433/hub",
            "HUB_DB_USER", "hub_app",
            "HUB_DB_PASSWORD", "s3cret-value");

    @Test
    void readsAllThreeSettings() {
        DatabaseConfig config = DatabaseConfig.fromVariables(COMPLETE_SETTINGS);

        assertAll(
                () -> assertEquals("jdbc:postgresql://localhost:5433/hub", config.url()),
                () -> assertEquals("hub_app", config.user()),
                () -> assertEquals("s3cret-value", config.password()));
    }

    @Test
    void missingSettingIsNamedInTheError() {
        Map<String, String> withoutPassword = Map.of(
                "HUB_DB_URL", "jdbc:postgresql://localhost:5433/hub",
                "HUB_DB_USER", "hub_app");

        MissingConfigurationException error = assertThrows(MissingConfigurationException.class,
                () -> DatabaseConfig.fromVariables(withoutPassword));

        assertTrue(error.getMessage().contains("HUB_DB_PASSWORD"));
    }

    @Test
    void blankSettingCountsAsMissing() {
        Map<String, String> blankUser = Map.of(
                "HUB_DB_URL", "jdbc:postgresql://localhost:5433/hub",
                "HUB_DB_USER", "  ",
                "HUB_DB_PASSWORD", "s3cret-value");

        assertThrows(MissingConfigurationException.class,
                () -> DatabaseConfig.fromVariables(blankUser));
    }

    @Test
    void toStringHidesThePassword() {
        String text = DatabaseConfig.fromVariables(COMPLETE_SETTINGS).toString();

        assertFalse(text.contains("s3cret-value"));
    }
}
