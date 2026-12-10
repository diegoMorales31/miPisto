package com.myxpends.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Response of GET /accounts/{uid}/balances. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BalancesResponse(List<ApiBalance> balances) {
}
