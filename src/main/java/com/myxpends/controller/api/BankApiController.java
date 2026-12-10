package com.myxpends.controller.api;

import com.myxpends.dto.BankOverviewDto;
import com.myxpends.dto.ConnectBankRequest;
import com.myxpends.dto.ConnectBankResponse;
import com.myxpends.dto.enablebanking.AspspDto;
import com.myxpends.exception.BankNotConfiguredException;
import com.myxpends.service.BankConnectionService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bank")
public class BankApiController {

    /** Absent when enablebanking.app-id is not set. */
    private final ObjectProvider<BankConnectionService> bankConnectionService;

    public BankApiController(ObjectProvider<BankConnectionService> bankConnectionService) {
        this.bankConnectionService = bankConnectionService;
    }

    @GetMapping("/connections")
    public BankOverviewDto connections() {
        BankConnectionService service = bankConnectionService.getIfAvailable();
        return service == null
                ? new BankOverviewDto(false, List.of())
                : new BankOverviewDto(true, service.findActive());
    }

    /** Banks that can be connected (from Enable Banking). */
    @GetMapping("/banks")
    public List<AspspDto> banks() {
        return service().availableBanks();
    }

    /** Starts a bank login; the browser then goes to the returned URL. */
    @PostMapping("/connect")
    public ConnectBankResponse connect(@Valid @RequestBody ConnectBankRequest request) {
        return new ConnectBankResponse(service().startConnection(request.bankName()));
    }

    private BankConnectionService service() {
        BankConnectionService service = bankConnectionService.getIfAvailable();
        if (service == null) {
            throw new BankNotConfiguredException();
        }
        return service;
    }
}
