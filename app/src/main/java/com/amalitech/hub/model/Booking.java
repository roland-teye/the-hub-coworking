package com.amalitech.hub.model;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Objects;

public record Booking(
        long id,
        long memberId,
        long resourceId,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        BookingStatus status,
        OffsetDateTime cancelledAt,
        OffsetDateTime createdAt) {

    public Booking {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
