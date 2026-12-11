package com.amalitech.hub.persistence;

public class BookingRuleException extends RuntimeException {

    public BookingRuleException(String reason, Throwable cause) {
        super("Booking refused: " + reason, cause);
    }
}
