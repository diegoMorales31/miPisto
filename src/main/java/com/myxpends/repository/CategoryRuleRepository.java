package com.myxpends.repository;

import com.myxpends.entity.CategoryRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {

    Optional<CategoryRule> findByKeyword(String keyword);

    @Query("select r from CategoryRule r join fetch r.category")
    List<CategoryRule> findAllWithCategory();
}
