package com.mipisto.service.impl;

import com.mipisto.dto.CategoryRuleDto;
import com.mipisto.entity.CategoryRule;
import com.mipisto.entity.RuleSource;
import com.mipisto.entity.Transaction;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.CategoryRuleRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.CategoryRuleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class CategoryRuleServiceImpl implements CategoryRuleService {

    private final CategoryRuleRepository ruleRepository;
    private final TransactionRepository transactionRepository;
    private final CategorizationService categorizationService;

    public CategoryRuleServiceImpl(CategoryRuleRepository ruleRepository, TransactionRepository transactionRepository,
                                   CategorizationService categorizationService) {
        this.ruleRepository = ruleRepository;
        this.transactionRepository = transactionRepository;
        this.categorizationService = categorizationService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryRuleDto> findMine() {
        return ruleRepository.findAllWithCategory().stream()
                .filter(r -> r.getSource() == RuleSource.USER)
                .sorted(Comparator.comparing(CategoryRule::getKeyword))
                .map(CategoryRuleDto::from)
                .toList();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        CategoryRule rule = ruleRepository.findById(id)
                .filter(r -> r.getSource() == RuleSource.USER)
                .orElseThrow(() -> new ResourceNotFoundException("Rule", id));
        List<Transaction> affected = transactionRepository.findByCategoryManuallySetFalse().stream()
                .filter(t -> categorizationService.matches(rule, t.getDescription(), t.getMerchant()))
                .toList();
        categorizationService.delete(rule);
        affected.forEach(t -> t.assignCategory(
                categorizationService.categorize(t.getDescription(), t.getMerchant(), t.getAmount())));
    }
}
