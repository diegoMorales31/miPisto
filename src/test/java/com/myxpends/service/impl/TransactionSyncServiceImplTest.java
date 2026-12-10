package com.myxpends.service.impl;

import com.myxpends.service.BalanceService;
import com.myxpends.dto.ImportedTransaction;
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
        when(s.fetchTransactions(any(), any())).thenReturn(transactions);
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

        int count = service.sync(from, to);

        assertThat(count).isEqualTo(1);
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

        assertThat(service.sync(from, to)).isEqualTo(1);
        verify(repository, times(1)).save(any());
    }
}
