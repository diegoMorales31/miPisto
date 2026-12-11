package com.myxpends.service.impl;

import com.myxpends.dto.PlanDto;
import com.myxpends.dto.PlanDto.PlanStatus;
import com.myxpends.dto.PlanRequest;
import com.myxpends.entity.SavingPlan;
import com.myxpends.exception.PlanException;
import com.myxpends.repository.SavingPlanRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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
    private final PlanServiceImpl service = new PlanServiceImpl(repository, clock);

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
        PlanDto dto = service.create(new PlanRequest("  New car  ", new BigDecimal("9000"), null, null));
        assertThat(dto.name()).isEqualTo("New car");
        assertThat(dto.savedAmount()).isEqualByComparingTo("0");
    }
}
