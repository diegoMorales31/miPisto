package com.myxpends.integration.enablebanking;

import com.myxpends.dto.ImportedTransaction;
import com.myxpends.dto.enablebanking.ApiTransaction;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Converts Enable Banking transactions into {@link ImportedTransaction}s. */
public final class EnableBankingTransactionMapper {

    private static final int MAX_DESCRIPTION = 500;
    private static final int MAX_MERCHANT = 255;

    private EnableBankingTransactionMapper() {
    }

    /**
     * Keeps booked transactions only. {@code accountKey} must be stable across sessions
     * (the account's identification hash) so re-connecting does not duplicate transactions.
     */
    public static List<ImportedTransaction> map(String accountKey, List<ApiTransaction> transactions) {
        List<ImportedTransaction> result = new ArrayList<>();
        Map<String, Integer> seenFingerprints = new HashMap<>();
        for (ApiTransaction t : transactions) {
            if (t.status() != null && !"BOOK".equals(t.status())) {
                continue;
            }
            LocalDate date = firstNonNull(t.bookingDate(), t.valueDate(), t.transactionDate());
            if (date == null || t.transactionAmount() == null || t.transactionAmount().amount() == null) {
                continue;
            }
            boolean debit = "DBIT".equals(t.creditDebitIndicator());
            BigDecimal amount = new BigDecimal(t.transactionAmount().amount()).abs();
            if (debit) {
                amount = amount.negate();
            }
            String merchant = name(debit ? t.creditor() : t.debtor());
            String description = description(t, merchant);

            String bankRef = firstNonBlank(t.entryReference(), t.transactionId());
            String externalId;
            if (bankRef != null) {
                externalId = accountKey + ":" + bankRef;
            } else {
                // No bank reference: fingerprint the content; identical movements on the same day get #1, #2…
                String fingerprint = sha256(accountKey + "|" + date + "|" + amount.toPlainString() + "|" + description);
                int occurrence = seenFingerprints.merge(fingerprint, 1, Integer::sum);
                externalId = accountKey + ":fp:" + fingerprint.substring(0, 32) + "#" + occurrence;
            }
            String currency = Objects.requireNonNullElse(t.transactionAmount().currency(), "EUR");
            result.add(new ImportedTransaction(externalId, date, amount, currency,
                    truncate(description, MAX_DESCRIPTION), truncate(merchant, MAX_MERCHANT)));
        }
        return result;
    }

    private static String description(ApiTransaction t, String merchant) {
        String remittance = t.remittanceInformation() == null ? "" : t.remittanceInformation().stream()
                .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" "));
        if (!remittance.isEmpty()) {
            return remittance;
        }
        if (merchant != null) {
            return merchant;
        }
        if (t.bankTransactionCode() != null && t.bankTransactionCode().description() != null) {
            return t.bankTransactionCode().description();
        }
        return "(no description)";
    }

    private static String name(ApiTransaction.Party party) {
        return party == null || party.name() == null || party.name().isBlank() ? null : party.name().trim();
    }

    @SafeVarargs
    private static <T> T firstNonNull(T... values) {
        for (T v : values) {
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
