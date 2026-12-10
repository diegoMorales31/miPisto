package com.myxpends.dto;

import java.util.List;

/** The bank page: whether Enable Banking is set up, and the active connections. */
public record BankOverviewDto(boolean configured, List<BankConnectionDto> connections) {
}
