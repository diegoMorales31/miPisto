package com.mipisto.dto;

import jakarta.validation.constraints.NotBlank;

public record ConnectBankRequest(@NotBlank String bankName) {
}
