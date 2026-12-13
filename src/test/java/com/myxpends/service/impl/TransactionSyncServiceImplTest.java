package com.myxpends.service.impl;

import com.myxpends.service.BalanceService;
import com.myxpends.dto.ImportedTransaction;
import com.myxpends.dto.SourceResult;
import com.myxpends.dto.SyncResultDto;
import com.myxpends.entity.Category;
import com.myxpends.entity.Transaction;
import com.myxpends.integration.TransactionSource;
import com.myxpends.repository.TransactionRepository;
import com.myxpends.service.CategorizationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionSyncServiceImplTest {

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final CategorizationService categorization = mock(CategorizationService.class);
    private final BalanceService balanceService = mock(BalanceService.class);
    private final Category groceries = new Category("Groceries", "#000000", true);
    private final LocalDate from = LocalDate.of(2026, 11, 1);
    private final LocalDate to = LocalDate.of(2026, 11, 30);

    private static TransactionSource source(String name, List<ImportedTransaction> transactions) {
        TransactionSource s = mock(TransactionSource.class);
        when(s.name()).thenReturn(name);
        when(s.fetchTransactions(any(), any())).thenReturn(SourceResult.ok(transactions));
        return s;
    }

    private static ImportedTransaction imported(String id) {
        return new ImportedTransaction(id, LocalDate.of(2026, 11, 3), new BigDecimal("-64.35"),
                "EUR", "MERCADONA VALENCIA", "MERCADONA");
    }

    @Test
    void storesOnlyNewTransactionsCategorized() {
        when(repository.existsBySourceAndExternalId("bank", "a")).thenReturn(true);
        when(categorization.categorize(any(), any(), any())).thenReturn(groceries);
        var service = new TransactionSyncServiceImpl(
                List.of(source("bank", List.of(imported("a"), imported("b")))), repository, categorization, balanceService);

        SyncResultDto result = service.sync(from, to);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.problems()).isEmpty();
        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(repository).save(saved.capture());
        verify(balanceService).refreshBalances();
        assertThat(saved.getValue().getExternalId()).isEqualTo("b");
        assertThat(saved.getValue().getCategory()).isSameAs(groceries);
    }

    @Test
    void failingSourceDoesNotBlockOthers() {
        TransactionSource broken = mock(TransactionSource.class);
        when(broken.name()).thenReturn("broken");
        when(broken.fetchTransactions(any(), any())).thenThrow(new IllegalStateException("bank down"));
        when(categorization.categorize(any(), any(), any())).thenReturn(groceries);
        var service = new TransactionSyncServiceImpl(
                List.of(broken, source("bank", List.of(imported("x")))), repository, categorization, balanceService);

        SyncResultDto result = service.sync(from, to);
        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.problems()).containsExactly("Could not read transactions from broken. Try again later.");
        verify(repository, times(1)).save(any());
    }

    @Test
    void problemsReportedByASourceReachTheResultInsteadOfUpToDate() {
        TransactionSource bank = mock(TransactionSource.class);
        when(bank.name()).thenReturn("enablebanking");
        when(bank.fetchTransactions(any(), any())).thenReturn(new SourceResult(List.of(),
                List.of("Banco Santander: bank access has expired. Reconnect your bank to keep syncing.")));
        var service = new TransactionSyncServiceImpl(List.of(bank), repository, categorization, balanceService);

        SyncResultDto result = service.sync(from, to);

        assertThat(result.imported()).isZero();
        assertThat(result.problems()).singleElement().asString().startsWith("Banco Santander: bank access has expired");
        verify(balanceService).refreshBalances();
    }
}
