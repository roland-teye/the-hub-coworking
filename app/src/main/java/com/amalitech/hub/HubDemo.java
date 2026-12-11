package com.amalitech.hub;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import javax.sql.DataSource;

import com.amalitech.hub.config.DatabaseConfig;
import com.amalitech.hub.persistence.DataAccessException;

public class HubDemo {
    
    public static void main(String[] args) {
        DataSource dataSource = DatabaseConfig.fromEnvironment().createDataSource();
        System.out.println("Connected to " + describeServer(dataSource));
    }

    private static String describeServer(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            return metaData.getDatabaseProductName() + " " + metaData.getDatabaseProductVersion();
        } catch (SQLException e) {
            throw new DataAccessException("Could not connect to the Hub database", e);
        }
    }
}
