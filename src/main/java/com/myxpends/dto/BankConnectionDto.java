package com.myxpends.dto;

import com.myxpends.entity.BankConnection;
import com.myxpends.entity.ConnectionStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record BankConnectionDto(
        Long id,
        String bankName,
        ConnectionStatus status,
        Instant validUntil,
        /** Days of access left; negative when expired, null when not active. */
        Long daysLeft,
        List<String> accounts) {

    public static BankConnectionDto from(BankConnection c, Instant now) {
        Long daysLeft = c.getValidUntil() == null ? null : Duration.between(now, c.getValidUntil()).toDays();
        List<String> accounts = c.getAccounts().stream()
                .map(a -> (a.getName() != null ? a.getName() + " · " : "")
                        + (a.getIbanMasked() != null ? a.getIbanMasked() : a.getUid()))
                .toList();
        return new BankConnectionDto(c.getId(), c.getAspspName(), c.getStatus(), c.getValidUntil(), daysLeft, accounts);
    }

    public boolean isActive() {
        return status == ConnectionStatus.ACTIVE && daysLeft != null && daysLeft >= 0;
    }

    public boolean isExpiringSoon() {
        return isActive() && daysLeft < 14;
    }

    /** Past its end date, or ended early by the bank. */
    public boolean isExpired() {
        return status == ConnectionStatus.EXPIRED
                || status == ConnectionStatus.ACTIVE && daysLeft != null && daysLeft < 0;
    }
}
