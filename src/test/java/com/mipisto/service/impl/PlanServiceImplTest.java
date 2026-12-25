package com.mipisto.service.impl;

import com.mipisto.dto.BalanceSummaryDto;
import com.mipisto.dto.PlanDto;
import com.mipisto.dto.PlanFundsDto;
import com.mipisto.dto.PlanDto.PlanStatus;
import com.mipisto.dto.PlanRequest;
import com.mipisto.entity.SavingPlan;
import com.mipisto.exception.PlanException;
import com.mipisto.repository.BudgetSettingsRepository;
import com.mipisto.repository.SavingPlanRepository;
import com.mipisto.service.BalanceService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanServiceImplTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    /** "Today" is 10 Dec 2026. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), MADRID);
    private final SavingPlanRepository repository = mock(SavingPlanRepository.class);
    private final BalanceService balanceService = mock(BalanceService.class);
    private final PlanServiceImpl service = new PlanServiceImpl(repository, balanceService,
            mock(BudgetSettingsRepository.class), clock);

    {
        noBalanceKnown();
    }

    private void noBalanceKnown() {
        when(balanceService.getSummary()).thenReturn(new BalanceSummaryDto(Map.of(), List.of(), null, false));
    }

    /** Bank balance of `balance` € with `setApart` € already in plans. */
    private void balance(String balance, String setApart) {
        when(balanceService.getSummary()).thenReturn(new BalanceSummaryDto(
                Map.of("EUR", new BigDecimal(balance)), List.of(), Instant.parse("2026-12-10T07:00:00Z"), false));
        when(repository.totalSaved()).thenReturn(new BigDecimal(setApart));
    }

    private SavingPlan plan(String name, String target, String saved, String due) {
        return new SavingPlan(name, new BigDecimal(target), new BigDecimal(saved),
                due == null ? null : LocalDate.parse(due), clock.instant());
    }

    @Test
    void figuresForAnActivePlan() {
        PlanDto dto = service.toDto(plan("Japan", "5000.00", "3200.00", "2027-06-15"));
        assertThat(dto.progress()).isEqualTo(64);
        assertThat(dto.remaining()).isEqualByComparingTo("1800.00");
        assertThat(dto.daysLeft()).isEqualTo(187);
        assertThat(dto.status()).isEqualTo(PlanStatus.ACTIVE);
        // 187 days ≈ 6.1 months → 7 months to go, rounded up so the plan is met: 1800 / 7 = 257.15
        assertThat(dto.monthlyNeeded()).isEqualByComparingTo("257.15");
    }

    @Test
    void overdueReachedAndNoDate() {
        PlanDto overdue = service.toDto(plan("Bike", "800", "300", "2026-11-28"));
        assertThat(overdue.status()).isEqualTo(PlanStatus.OVERDUE);
        assertThat(overdue.daysLeft()).isEqualTo(-12);
        assertThat(overdue.monthlyNeeded()).isNull();

        PlanDto reached = service.toDto(plan("Phone", "500", "650", "2027-01-01"));
        assertThat(reached.status()).isEqualTo(PlanStatus.REACHED);
        assertThat(reached.progress()).isEqualTo(100);
        assertThat(reached.remaining()).isEqualByComparingTo("0");

        PlanDto open = service.toDto(plan("Rainy day", "1000", "0", null));
        assertThat(open.daysLeft()).isNull();
        assertThat(open.monthlyNeeded()).isNull();
        assertThat(open.progress()).isZero();
    }

    @Test
    void dueThisMonthAsksForTheWholeRemainderAtOnce() {
        assertThat(service.toDto(plan("Gift", "100", "40", "2026-12-20")).monthlyNeeded()).isEqualByComparingTo("60.00");
    }

    @Test
    void progressRoundsDownSoItNeverShows100BeforeReachingTheGoal() {
        assertThat(service.toDto(plan("Almost", "1000", "999.99", null)).progress()).isEqualTo(99);
    }

    @Test
    void sortsByDueDateThenUndatedThenReached() {
        when(repository.findAll()).thenReturn(List.of(
                plan("Reached", "10", "10", "2026-12-12"),
                plan("No date", "10", "1", null),
                plan("Later", "10", "1", "2027-05-01"),
                plan("Sooner", "10", "1", "2027-01-01")));
        assertThat(service.findAll()).extracting(PlanDto::name).containsExactly("Sooner", "Later", "No date", "Reached");
    }

    @Test
    void addAndTakeOutMoneyButNeverBelowZero() {
        SavingPlan p = plan("Japan", "5000", "100", null);
        when(repository.findById(1L)).thenReturn(Optional.of(p));

        assertThat(service.addMoney(1L, new BigDecimal("250.50")).savedAmount()).isEqualByComparingTo("350.50");
        assertThat(service.addMoney(1L, new BigDecimal("-50.50")).savedAmount()).isEqualByComparingTo("300.00");
        assertThatThrownBy(() -> service.addMoney(1L, new BigDecimal("-300.01")))
                .isInstanceOf(PlanException.class).hasMessageContaining("at most 300.00");
        assertThatThrownBy(() -> service.addMoney(1L, BigDecimal.ZERO)).isInstanceOf(PlanException.class);
        assertThat(p.getSavedAmount()).isEqualByComparingTo("300.00");
    }

    @Test
    void createTrimsTheNameAndDefaultsSavedToZero() {
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        PlanDto dto = service.create(new PlanRequest("  New car  ", new BigDecimal("9000"), null, null, null));
        assertThat(dto.name()).isEqualTo("New car");
        assertThat(dto.savedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void cannotSetApartMoreThanTheBalanceAcrossAllPlans() {
        balance("3240.57", "2000.00");
        SavingPlan p = plan("Japan", "5000", "2000", null);
        when(repository.findById(1L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.addMoney(1L, new BigDecimal("1240.58")))
                .isInstanceOf(PlanException.class)
                .hasMessage("You can set apart at most 1.240,57 € more: your balance is 3.240,57 € and 2.000,00 € is already set apart in your plans.");
        assertThat(p.getSavedAmount()).isEqualByComparingTo("2000");

        assertThat(service.addMoney(1L, new BigDecimal("1240.57")).savedAmount()).isEqualByComparingTo("3240.57");
    }

    @Test
    void takingMoneyOutIsAlwaysAllowedEvenWhenOverTheBalance() {
        balance("100.00", "500.00"); // spent since setting apart: more set apart than in the account
        SavingPlan p = plan("Japan", "5000", "500", null);
        when(repository.findById(1L)).thenReturn(Optional.of(p));
        assertThat(service.addMoney(1L, new BigDecimal("-50")).savedAmount()).isEqualByComparingTo("450");
        assertThatThrownBy(() -> service.addMoney(1L, new BigDecimal("0.01"))).hasMessageContaining("at most 0,00 € more");
    }

    @Test
    void createAndEditCountOnlyTheIncrease() {
        balance("1000.00", "600.00");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        assertThatThrownBy(() -> service.create(new PlanRequest("Bike", new BigDecimal("800"), new BigDecimal("400.01"), null, null)))
                .hasMessageContaining("at most 400,00 € more");
        assertThat(service.create(new PlanRequest("Bike", new BigDecimal("800"), new BigDecimal("400"), null, null)).savedAmount())
                .isEqualByComparingTo("400");

        SavingPlan p = plan("Japan", "5000", "600", null); // these 600 are part of the 600 set apart
        when(repository.findById(2L)).thenReturn(Optional.of(p));
        assertThat(service.update(2L, new PlanRequest("Japan", new BigDecimal("5000"), new BigDecimal("1000"), null, null)).savedAmount())
                .isEqualByComparingTo("1000");
        assertThatThrownBy(() -> service.update(2L, new PlanRequest("Japan", new BigDecimal("5000"), new BigDecimal("1400.01"), null, null)))
                .isInstanceOf(PlanException.class);
    }

    @Test
    void withoutABankBalanceThereIsNoLimit() {
        noBalanceKnown();
        SavingPlan p = plan("Japan", "5000", "0", null);
        when(repository.findById(1L)).thenReturn(Optional.of(p));
        assertThat(service.addMoney(1L, new BigDecimal("99999")).savedAmount()).isEqualByComparingTo("99999");
    }

    @Test
    void fundsShowBalanceSetApartAndFree() {
        balance("3240.57", "2000.00");
        PlanFundsDto funds = service.funds();
        assertThat(funds.balance()).isEqualByComparingTo("3240.57");
        assertThat(funds.setApart()).isEqualByComparingTo("2000.00");
        assertThat(funds.free()).isEqualByComparingTo("1240.57");

        noBalanceKnown();
        when(repository.totalSaved()).thenReturn(new BigDecimal("300"));
        assertThat(service.funds().balance()).isNull();
        assertThat(service.funds().free()).isNull();
    }
}
