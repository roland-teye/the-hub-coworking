package com.amalitech.hub.model;

import java.time.LocalDate;
import java.util.Objects;

public record NewMember(String fullName, String email, Long companyId, LocalDate joinedOn) {

    public NewMember {
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(joinedOn, "joinedOn");
    }
}
