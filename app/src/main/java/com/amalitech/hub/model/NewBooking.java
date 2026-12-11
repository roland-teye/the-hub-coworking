package com.amalitech.hub.model;

import java.time.LocalDateTime;
import java.util.Objects;

public record NewBooking(
        long memberId,
        long resourceId,
        LocalDateTime startsAt,
        LocalDateTime endsAt) {

    public NewBooking {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
    }
}
