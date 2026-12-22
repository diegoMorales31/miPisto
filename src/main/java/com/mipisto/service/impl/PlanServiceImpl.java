package com.mipisto.service.impl;

import com.mipisto.dto.PlanDto;
import com.mipisto.dto.PlanFundsDto;
import com.mipisto.dto.PlanDto.PlanStatus;
import com.mipisto.dto.PlanRequest;
import com.mipisto.entity.BudgetSettings;
import com.mipisto.entity.SavingPlan;
import com.mipisto.exception.PlanException;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.BudgetSettingsRepository;
import com.mipisto.repository.SavingPlanRepository;
import com.mipisto.service.BalanceService;
import com.mipisto.service.PlanService;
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
    private final BudgetSettingsRepository budgetSettingsRepository;
    private final Clock clock;

    public PlanServiceImpl(SavingPlanRepository repository, BalanceService balanceService,
                           BudgetSettingsRepository budgetSettingsRepository, Clock clock) {
        this.budgetSettingsRepository = budgetSettingsRepository;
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
        oneChangeAtATime();
        checkCanSetApart(orZero(request.savedAmount()));
        SavingPlan plan = new SavingPlan(request.name().trim(), request.targetAmount(),
                orZero(request.savedAmount()), request.dueDate(), clock.instant());
        return toDto(repository.save(plan));
    }

    @Override
    @Transactional
    public PlanDto update(Long id, PlanRequest request) {
        oneChangeAtATime();
        SavingPlan plan = find(id);
        if (request.version() != null && request.version() != plan.getVersion()) {
            throw new PlanException("This plan has changed since you opened it. Close this form and open it again to see the latest figures.");
        }
        checkCanSetApart(orZero(request.savedAmount()).subtract(plan.getSavedAmount()));
        plan.update(request.name().trim(), request.targetAmount(), orZero(request.savedAmount()),
                request.dueDate(), clock.instant());
        return saved(plan);
    }

    @Override
    @Transactional
    public PlanDto addMoney(Long id, BigDecimal amount) {
        if (amount == null || amount.signum() == 0) {
            throw new PlanException("Enter an amount other than 0.");
        }
        oneChangeAtATime();
        SavingPlan plan = find(id);
        checkCanSetApart(amount);
        plan.addMoney(amount, clock.instant());
        return saved(plan);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        oneChangeAtATime();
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
     * Makes simultaneous plan changes wait for each other until this one is saved: the balance limit is on
     * all plans together, so one shared row is locked. Call it before reading any plan.
     */
    private void oneChangeAtATime() {
        budgetSettingsRepository.lock(BudgetSettings.ID);
    }

    /** Writes the change first, so the answer carries the new version. */
    private PlanDto saved(SavingPlan plan) {
        repository.flush();
        return toDto(plan);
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
                progress, remaining, daysLeft, monthlyNeeded, status, p.getVersion());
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
