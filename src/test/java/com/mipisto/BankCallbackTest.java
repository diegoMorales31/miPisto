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
        when(sync.sync(org.mockito.ArgumentMatchers.eq(SyncReason.AFTER_CONNECT), any())).thenReturn(new com.mipisto.dto.SyncResultDto(57, java.util.List.of()));
        assertThat(controller(service).callback("code", "state", null, null, new org.springframework.mock.web.MockHttpServletRequest()))
                .isEqualTo("redirect:/bank?connected=2&imported=57");
    }

    @Test
    void problemsInTheFirstSyncAreShownToo() {
        when(service.completeConnection("code", "state", null, null)).thenReturn(1);
        when(sync.sync(org.mockito.ArgumentMatchers.eq(SyncReason.AFTER_CONNECT), any()))
                .thenReturn(new com.mipisto.dto.SyncResultDto(3, java.util.List.of("Bank: 1 skipped.")));
        assertThat(controller(service).callback("code", "state", null, null, new org.springframework.mock.web.MockHttpServletRequest()))
                .isEqualTo("redirect:/bank?connected=1&imported=3&notice=Bank%3A%201%20skipped.");
    }

    @Test
    void failureMessageIsEncodedForTheUrl() {
        when(service.completeConnection(any(), any(), any(), any()))
                .thenThrow(new BankConnectionException("Bank said: {\"error\":\"denied\"} & stop"));
        assertThat(controller(service).callback(null, "s", "access_denied", null, new org.springframework.mock.web.MockHttpServletRequest()))
                .startsWith("redirect:/bank?error=")
                .doesNotContain(" ", "{", "\"", "& stop");
    }

    @Test
    void notConfiguredSaysSo() {
        assertThat(controller(null).callback("c", "s", null, null, new org.springframework.mock.web.MockHttpServletRequest())).contains("error=Enable%20Banking%20is%20not%20configured");
    }

    @Test
    void theSyncAfterABankLoginIsUserPresent() {
        when(service.completeConnection("code", "state", null, null)).thenReturn(1);
        when(sync.sync(org.mockito.ArgumentMatchers.eq(SyncReason.AFTER_CONNECT), any()))
                .thenReturn(new com.mipisto.dto.SyncResultDto(0, java.util.List.of()));
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");

        controller(service).callback("code", "state", null, null, request);

        org.mockito.Mockito.verify(sync).sync(org.mockito.ArgumentMatchers.eq(SyncReason.AFTER_CONNECT),
                org.mockito.ArgumentMatchers.argThat(psu -> psu != null && "127.0.0.1".equals(psu.ipAddress())));
    }
}
