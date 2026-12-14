package com.mipisto.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateCategoryRequest(@NotNull Long categoryId) {
}
