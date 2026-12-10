package com.myxpends.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One balance of an account as returned by Enable Banking.
 * balanceType is an ISO 20022 code, e.g. "CLAV" (closing available) or "CLBD" (closing booked).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ApiBalance(
        String name,
        @JsonProperty("balance_amount") ApiTransaction.Amount balanceAmount,
        @JsonProperty("balance_type") String balanceType) {
}
