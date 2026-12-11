package com.myxpends.service.impl;

import com.myxpends.dto.PlanDto;
import com.myxpends.dto.PlanFundsDto;
import com.myxpends.dto.PlanDto.PlanStatus;
import com.myxpends.dto.PlanRequest;
import com.myxpends.entity.SavingPlan;
import com.myxpends.exception.PlanException;
import com.myxpends.exception.ResourceNotFoundException;
import com.myxpends.repository.SavingPlanRepository;
import com.myxpends.service.BalanceService;
import com.myxpends.service.PlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class PlanServiceImpl implements PlanService {

    /** Average month length, for "€ per month until the due date". */
    private static final double DAYS_PER_MONTH = 365.25 / 12;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Plans are in euros, so only the EUR balance limits them. */
    private static final String PLAN_CURRENCY = "EUR";

    private final SavingPlanRepository repository;
    private final BalanceService balanceService;
    private final Clock clock;

    @Autowired
    public PlanServiceImpl(SavingPlanRepository repository, BalanceService balanceService) {
        this(repository, balanceService, Clock.systemDefaultZone());
    }

    PlanServiceImpl(SavingPlanRepository repository, BalanceService balanceService, Clock clock) {
        this.repository = repository;
        this.balanceService = balanceService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlanDto> findAll() {
        return repository.findAll().stream()
                .sorted(Comparator
                        .comparing((SavingPlan p) -> isReached(p) ? 2 : p.getDueDate() == null ? 1 : 0)
                        .thenComparing(SavingPlan::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SavingPlan::getCreatedAt))
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public PlanDto create(PlanRequest request) {
        checkCanSetApart(orZero(request.savedAmount()));
        SavingPlan plan = new SavingPlan(request.name().trim(), request.targetAmount(),
                orZero(request.savedAmount()), request.dueDate(), clock.instant());
        return toDto(repository.save(plan));
    }

    @Override
    @Transactional
    public PlanDto update(Long id, PlanRequest request) {
        SavingPlan plan = find(id);
        checkCanSetApart(orZero(request.savedAmount()).subtract(plan.getSavedAmount()));
        plan.update(request.name().trim(), request.targetAmount(), orZero(request.savedAmount()),
                request.dueDate(), clock.instant());
        return toDto(plan);
    }

    @Override
    @Transactional
    public PlanDto addMoney(Long id, BigDecimal amount) {
        if (amount == null || amount.signum() == 0) {
            throw new PlanException("Enter an amount other than 0.");
        }
        SavingPlan plan = find(id);
        checkCanSetApart(amount);
        plan.addMoney(amount, clock.instant());
        return toDto(plan);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        repository.delete(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PlanFundsDto funds() {
        BigDecimal setApart = repository.totalSaved();
        BigDecimal balance = eurBalance();
        return new PlanFundsDto(balance, setApart, balance == null ? null : balance.subtract(setApart));
    }

    /**
     * Refuses to set apart more than the bank balance holds, across all plans. Taking money out (a
     * negative or zero increase) is always allowed, and without a known balance there is nothing to check.
     */
    private void checkCanSetApart(BigDecimal increase) {
        if (increase.signum() <= 0) {
            return;
        }
        BigDecimal balance = eurBalance();
        if (balance == null) {
            return;
        }
        BigDecimal setApart = repository.totalSaved();
        BigDecimal free = balance.subtract(setApart).max(BigDecimal.ZERO);
        if (increase.compareTo(free) > 0) {
            throw new PlanException("You can set apart at most " + euros(free) + " more: your balance is "
                    + euros(balance) + " and " + euros(setApart) + " is already set apart in your plans.");
        }
    }

    private BigDecimal eurBalance() {
        return balanceService.getSummary().totals().get(PLAN_CURRENCY);
    }

    /** 1240.5 → "1.240,50 €", as the app shows money. */
    static String euros(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-ES")));
        return format.format(amount) + " €";
    }

    PlanDto toDto(SavingPlan p) {
        LocalDate today = LocalDate.now(clock);
        BigDecimal remaining = p.getTargetAmount().subtract(p.getSavedAmount()).max(BigDecimal.ZERO);
        int progress = p.getSavedAmount().multiply(HUNDRED)
                .divide(p.getTargetAmount(), 0, RoundingMode.FLOOR).min(HUNDRED).intValue();
        Long daysLeft = p.getDueDate() == null ? null : ChronoUnit.DAYS.between(today, p.getDueDate());

        PlanStatus status = isReached(p) ? PlanStatus.REACHED
                : daysLeft != null && daysLeft < 0 ? PlanStatus.OVERDUE
                : PlanStatus.ACTIVE;

        BigDecimal monthlyNeeded = null;
        if (status == PlanStatus.ACTIVE && daysLeft != null) {
            long months = Math.max(1, (long) Math.ceil(daysLeft / DAYS_PER_MONTH));
            monthlyNeeded = remaining.divide(BigDecimal.valueOf(months), 2, RoundingMode.CEILING);
        }
        return new PlanDto(p.getId(), p.getName(), p.getTargetAmount(), p.getSavedAmount(), p.getDueDate(),
                progress, remaining, daysLeft, monthlyNeeded, status);
    }

    private static boolean isReached(SavingPlan p) {
        return p.getSavedAmount().compareTo(p.getTargetAmount()) >= 0;
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private SavingPlan find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Plan", id));
    }
}
