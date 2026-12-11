package com.myxpends.controller.api;

import com.myxpends.dto.AddMoneyRequest;
import com.myxpends.dto.PlanDto;
import com.myxpends.dto.PlanFundsDto;
import com.myxpends.dto.PlanRequest;
import com.myxpends.service.PlanService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** "My plans": savings goals with money set apart and an optional due date. */
@RestController
@RequestMapping("/api/plans")
public class PlanApiController {

    private final PlanService planService;

    public PlanApiController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public List<PlanDto> list() {
        return planService.findAll();
    }

    /** Bank balance, total set apart and what is free to set apart or spend. */
    @GetMapping("/funds")
    public PlanFundsDto funds() {
        return planService.funds();
    }

    @PostMapping
    public ResponseEntity<PlanDto> create(@Valid @RequestBody PlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.create(request));
    }

    @PutMapping("/{id}")
    public PlanDto update(@PathVariable Long id, @Valid @RequestBody PlanRequest request) {
        return planService.update(id, request);
    }

    /** Set money apart (positive) or take some out (negative). */
    @PostMapping("/{id}/money")
    public PlanDto addMoney(@PathVariable Long id, @Valid @RequestBody AddMoneyRequest request) {
        return planService.addMoney(id, request.amount());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        planService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
