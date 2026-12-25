package com.mipisto.dto;

import com.mipisto.entity.CategoryRule;

/** A rule of yours: transactions with this text get this category. */
public record CategoryRuleDto(Long id, String text, String categoryName, String categoryColor) {

    public static CategoryRuleDto from(CategoryRule r) {
        return new CategoryRuleDto(r.getId(), r.getKeyword(), r.getCategory().getName(), r.getCategory().getColor());
    }
}
