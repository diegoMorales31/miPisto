package com.mipisto.service;

import com.mipisto.dto.CategoryRuleDto;

import java.util.List;

/** The rules learned from your corrections. */
public interface CategoryRuleService {

    List<CategoryRuleDto> findMine();

    /** Transactions the rule had sorted are sorted again without it; those set by hand stay. */
    void delete(Long id);
}
