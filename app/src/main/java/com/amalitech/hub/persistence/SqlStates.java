package com.amalitech.hub.persistence;

/** PostgreSQL error codes the data-access layer turns into business exceptions. */
final class SqlStates {

    static final String UNIQUE_VIOLATION = "23505";
    static final String FOREIGN_KEY_VIOLATION = "23503";
    static final String EXCLUSION_VIOLATION = "23P01";
    static final String CHECK_VIOLATION = "23514";

    private SqlStates() {
    }
}