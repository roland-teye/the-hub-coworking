package com.amalitech.hub.persistence;

public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String email, Throwable cause) {
        super("A member with email " + email + " already exists", cause);
    }
}
