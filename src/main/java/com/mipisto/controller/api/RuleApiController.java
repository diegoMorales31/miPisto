package com.mipisto.controller.api;

import com.mipisto.dto.CategoryRuleDto;
import com.mipisto.service.CategoryRuleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** "My rules": what the app learned from your category corrections. */
@RestController
@RequestMapping("/api/rules")
public class RuleApiController {

    private final CategoryRuleService ruleService;

    public RuleApiController(CategoryRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    public List<CategoryRuleDto> list() {
        return ruleService.findMine();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        ruleService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
