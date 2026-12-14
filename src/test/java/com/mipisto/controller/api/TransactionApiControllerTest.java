package com.mipisto.controller.api;

import com.mipisto.integration.PsuContext;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionService;
import com.mipisto.service.TransactionSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Without ?month=, the API shows the current month as the app clock (Madrid) sees it. */
class TransactionApiControllerTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final TransactionService transactions = mock(TransactionService.class);
    private final TransactionSyncService sync = mock(TransactionSyncService.class);

    private TransactionApiController at(String instant) {
        return new TransactionApiController(transactions, sync, Clock.fixed(Instant.parse(instant), MADRID));
    }

    @Test
    void lateOnNewYearsEveInMadridIsStillDecember() {
        at("2026-12-31T22:30:00Z").transactions(null);   // 23:30 in Madrid
        verify(transactions).findByMonth(YearMonth.of(2026, 12));
    }

    @Test
    void justAfterMidnightInMadridIsAlreadyJanuaryWhileUtcIsStillDecember() {
        at("2026-12-31T23:30:00Z").summary(null);        // 00:30 on 1 Jan in Madrid
        verify(transactions).summarize(YearMonth.of(2027, 1));
    }

    @Test
    void theSyncButtonAndOpeningTheAppSyncAsTheUserWithTheirBrowserDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("User-Agent", "Mozilla/5.0 Test");
        TransactionApiController controller = at("2026-12-14T10:00:00Z");

        controller.sync(null, request);
        controller.sync("open", request);

        PsuContext expected = new PsuContext("127.0.0.1", "Mozilla/5.0 Test", null, null, null, null, null);
        verify(sync).sync(SyncReason.MANUAL, expected);
        verify(sync).sync(SyncReason.ON_OPEN, expected);
    }
}
