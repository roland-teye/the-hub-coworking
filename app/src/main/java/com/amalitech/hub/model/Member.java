package com.amalitech.hub.model;

import java.time.LocalDate;
import java.util.Objects;

public record Member(long id, String fullName, String email, Long companyId, LocalDate joinedOn) {

    public Member {
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(joinedOn, "joinedOn");
    }
}
