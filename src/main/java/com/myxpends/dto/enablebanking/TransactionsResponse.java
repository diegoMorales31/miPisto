package com.myxpends.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** One page of GET /accounts/{uid}/transactions; a non-empty continuation key means more pages. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransactionsResponse(
        List<ApiTransaction> transactions,
        @JsonProperty("continuation_key") String continuationKey) {
}
