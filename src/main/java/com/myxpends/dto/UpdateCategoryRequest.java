package com.myxpends.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateCategoryRequest(@NotNull Long categoryId) {
}
