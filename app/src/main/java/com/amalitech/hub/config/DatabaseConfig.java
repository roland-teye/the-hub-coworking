package com.amalitech.hub.config;

import java.util.Map;

import javax.sql.DataSource;

import org.postgresql.ds.PGSimpleDataSource;

public record DatabaseConfig(String url, String user, String password) {

    static final String URL_VARIABLE = "HUB_DB_URL";
    static final String USER_VARIABLE = "HUB_DB_USER";
    static final String PASSWORD_VARIABLE = "HUB_DB_PASSWORD";

    public static DatabaseConfig fromEnvironment() {
        return fromVariables(System.getenv());
    }

    static DatabaseConfig fromVariables(Map<String, String> variables) {
        return new DatabaseConfig(
                required(variables, URL_VARIABLE),
                required(variables, USER_VARIABLE),
                required(variables, PASSWORD_VARIABLE));
    }

    public DataSource createDataSource() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(user);
        dataSource.setPassword(password);
        return dataSource;
    }

    @Override
    public String toString() {
        return "DatabaseConfig[url=" + url + ", user=" + user + ", password=****]";
    }

    private static String required(Map<String, String> variables, String name) {
        String value = variables.get(name);
        if (value == null || value.isBlank()) {
            throw new MissingConfigurationException(
                    "Environment variable " + name + " is not set; see .env");
        }
        return value;
    }
}
