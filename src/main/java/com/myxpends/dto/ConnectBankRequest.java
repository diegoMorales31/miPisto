package com.myxpends.dto;

import jakarta.validation.constraints.NotBlank;

public record ConnectBankRequest(@NotBlank String bankName) {
}
