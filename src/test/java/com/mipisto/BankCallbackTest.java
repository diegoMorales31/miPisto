package com.mipisto;

import com.mipisto.controller.BankConnectionController;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.service.BankConnectionService;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The bank's redirect ends on the React Bank page with the outcome in the query string. */
class BankCallbackTest {

    private final BankConnectionService service = mock(BankConnectionService.class);
    private final TransactionSyncService sync = mock(TransactionSyncService.class);

    @SuppressWarnings("unchecked")
    private BankConnectionController controller(BankConnectionService available) {
        ObjectProvider<BankConnectionService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(available);
        return new BankConnectionController(provider, sync);
    }

    @Test
    void successReportsAccountsAndImportedTransactions() {
        when(service.completeConnection("code", "state", null, null)).thenReturn(2);
        when(sync.sync(SyncReason.AFTER_CONNECT)).thenReturn(new com.mipisto.dto.SyncResultDto(57, java.util.List.of()));
        assertThat(controller(service).callback("code", "state", null, null))
                .isEqualTo("redirect:/bank?connected=2&imported=57");
    }

    @Test
    void failureMessageIsEncodedForTheUrl() {
        when(service.completeConnection(any(), any(), any(), any()))
                .thenThrow(new BankConnectionException("Bank said: {\"error\":\"denied\"} & stop"));
        assertThat(controller(service).callback(null, "s", "access_denied", null))
                .startsWith("redirect:/bank?error=")
                .doesNotContain(" ", "{", "\"", "& stop");
    }

    @Test
    void notConfiguredSaysSo() {
        assertThat(controller(null).callback("c", "s", null, null)).contains("error=Enable%20Banking%20is%20not%20configured");
    }
}
