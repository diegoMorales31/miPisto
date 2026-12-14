package com.mipisto.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** A bank ("Account Servicing Payment Service Provider") as listed by GET /aspsps. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AspspDto(
        String name,
        String country,
        @JsonProperty("psu_types") List<String> psuTypes,
        /** Longest consent the bank accepts, in seconds. */
        @JsonProperty("maximum_consent_validity") Long maximumConsentValidity,
        Boolean beta,
        /** PSU headers this bank needs to treat a read as "user present"; null or empty when it names none. */
        @JsonProperty("required_psu_headers") List<String> requiredPsuHeaders) {

    public boolean supports(String psuType) {
        return psuTypes == null || psuTypes.contains(psuType);
    }
}
