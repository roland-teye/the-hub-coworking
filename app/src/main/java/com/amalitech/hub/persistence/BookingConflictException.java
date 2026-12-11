package com.amalitech.hub.persistence;

public class BookingConflictException extends RuntimeException {

    public BookingConflictException(long resourceId, Throwable cause) {
        super("Resource " + resourceId + " is already booked for that time", cause);
    }
}
