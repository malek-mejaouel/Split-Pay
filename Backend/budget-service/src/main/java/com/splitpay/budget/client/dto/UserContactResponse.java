package com.splitpay.budget.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

/** Only what a transaction title needs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserContactResponse(UUID id, String firstName, String lastName) {

    public String fullName() {
        String name = ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
        return name.isEmpty() ? "another member" : name;
    }
}
