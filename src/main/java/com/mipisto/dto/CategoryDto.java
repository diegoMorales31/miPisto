package com.mipisto.dto;

import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;

public record CategoryDto(Long id, String name, String color, CategoryType type) {

    public static CategoryDto from(Category c) {
        return new CategoryDto(c.getId(), c.getName(), c.getColor(), c.getType());
    }
}
