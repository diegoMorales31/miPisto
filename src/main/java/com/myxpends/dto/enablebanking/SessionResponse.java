package com.myxpends.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** Response of POST /sessions (after the user approved access at the bank). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SessionResponse(
        @JsonProperty("session_id") String sessionId,
        List<Account> accounts,
        Access access) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Access(@JsonProperty("valid_until") String validUntil) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Account(
            String uid,
            @JsonProperty("account_id") AccountId accountId,
            String name,
            String currency,
            @JsonProperty("identification_hash") String identificationHash) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AccountId(String iban) {
    }
}
