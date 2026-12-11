package com.amalitech.hub.persistence;

/**
 * A database operation failed. Wraps the {@link java.sql.SQLException} with a description
 * of what was being done, so callers are not tied to JDBC's checked exception.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
