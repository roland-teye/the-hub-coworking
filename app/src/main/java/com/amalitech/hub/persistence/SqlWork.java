package com.amalitech.hub.persistence;

import java.sql.Connection;
import java.sql.SQLException;

/** Database work to run on a connection inside a transaction. */
@FunctionalInterface
interface SqlWork<T> {

    T execute(Connection connection) throws SQLException;
}
