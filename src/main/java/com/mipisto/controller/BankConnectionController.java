package com.mipisto.controller;

import com.mipisto.dto.SyncResultDto;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.exception.BankNotConfiguredException;
import com.mipisto.integration.PsuContext;
import com.mipisto.service.BankConnectionService;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * End of the Enable Banking login round trip. The bank redirects the browser here (the registered
 * redirect URL); the result is handed to the React Bank page as ?connected=…&imported=…[&notice=…] or ?error=….
 */
@Controller
public class BankConnectionController {

    /** Absent when enablebanking.app-id is not set. */
    private final ObjectProvider<BankConnectionService> bankConnectionService;
    private final TransactionSyncService transactionSyncService;

    public BankConnectionController(ObjectProvider<BankConnectionService> bankConnectionService,
                                    TransactionSyncService transactionSyncService) {
        this.bankConnectionService = bankConnectionService;
        this.transactionSyncService = transactionSyncService;
    }

    @GetMapping("/bank/callback")
    public String callback(@RequestParam(required = false) String code,
                           @RequestParam(required = false) String state,
                           @RequestParam(required = false) String error,
                           @RequestParam(name = "error_description", required = false) String errorDescription,
                           HttpServletRequest request) {
        Map<String, Object> result = new LinkedHashMap<>();
        BankConnectionService service = bankConnectionService.getIfAvailable();
        if (service == null) {
            result.put("error", new BankNotConfiguredException().getMessage());
        } else {
            try {
                int accounts = service.completeConnection(code, state, error, errorDescription);
                SyncResultDto sync = transactionSyncService.sync(SyncReason.AFTER_CONNECT, PsuContext.from(request));
                result.put("connected", accounts);
                result.put("imported", sync.imported());
                if (!sync.problems().isEmpty()) {
                    result.put("notice", String.join(" ", sync.problems()));
                }
            } catch (BankConnectionException e) {
                result.put("error", e.getMessage());
            }
        }
        return "redirect:/bank?" + query(result);
    }

    /**
     * Strictly encoded query string. Bank error messages may contain JSON; unencoded braces would be
     * read as URI template variables by the redirect and fail with a 500.
     */
    private static String query(Map<String, Object> params) {
        return params.entrySet().stream()
                .map(e -> e.getKey() + "=" + UriUtils.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
