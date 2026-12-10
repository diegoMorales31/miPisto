package com.myxpends.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Body of POST /auth: asks for a bank login URL. */
public record AuthRequest(
        Access access,
        Aspsp aspsp,
        String state,
        @JsonProperty("redirect_url") String redirectUrl,
        @JsonProperty("psu_type") String psuType) {

    /** @param validUntil ISO-8601 timestamp, e.g. 2027-05-25T10:00:00Z */
    public record Access(@JsonProperty("valid_until") String validUntil) {
    }

    public record Aspsp(String name, String country) {
    }
}
