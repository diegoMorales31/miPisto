package com.mipisto.repository;

import com.mipisto.entity.FixedExpense;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FixedExpenseRepository extends JpaRepository<FixedExpense, Long> {

    /** Largest first, so the big commitments (rent) lead the list. */
    @EntityGraph(attributePaths = "category")
    List<FixedExpense> findAllByOrderByAmountDescNameAsc();
}
