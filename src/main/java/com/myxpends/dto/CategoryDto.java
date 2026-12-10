package com.myxpends.dto;

import com.myxpends.entity.Category;

public record CategoryDto(Long id, String name, String color, boolean countsAsSpending) {

    public static CategoryDto from(Category c) {
        return new CategoryDto(c.getId(), c.getName(), c.getColor(), c.isCountsAsSpending());
    }
}
