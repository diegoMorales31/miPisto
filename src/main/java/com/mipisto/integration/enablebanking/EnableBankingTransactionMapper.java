package com.mipisto.integration.enablebanking;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.enablebanking.ApiTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Converts Enable Banking transactions into {@link ImportedTransaction}s. */
public final class EnableBankingTransactionMapper {

    private static final int MAX_DESCRIPTION = 500;
    private static final int MAX_MERCHANT = 255;
    private static final int MAX_EXTERNAL_ID = 255;
    /** A reference that is only "date.position" (e.g. 2026-12-14.0) shifts when the bank reorders a day. */
    private static final Pattern POSITIONAL_REFERENCE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}\\.\\d+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private EnableBankingTransactionMapper() {
    }

    /**
     * @param transactions the ones that could be read
     * @param unreadable   how many booked ones were left out: no valid date or amount, or no direction
     */
    public record Mapped(List<ImportedTransaction> transactions, int unreadable) {
    }

    /**
     * Keeps booked transactions only. {@code accountKey} must be stable across sessions
     * (the account's identification hash) so re-connecting does not duplicate transactions.
     * <p>
     * A movement is identified by the bank's own ID when it sends a real one. Otherwise, and when the
     * reference is only a position within the day, by its content: account, date, amount and description
     * (spacing and case ignored), plus #1, #2… for identical movements on the same day. That ID does not
     * change when the bank adds a reference later, reorders a day or re-spaces a description.
     */
    public static Mapped map(String accountKey, List<ApiTransaction> transactions) {
        List<ImportedTransaction> result = new ArrayList<>();
        int unreadable = 0;
        Map<String, Integer> seenContent = new HashMap<>();
        for (ApiTransaction t : transactions) {
            if (t.status() != null && !"BOOK".equals(t.status())) {
                continue;
            }
            LocalDate date = firstNonNull(t.bookingDate(), t.valueDate(), t.transactionDate());
            BigDecimal amount = signedAmount(t);
            if (date == null || amount == null) {
                unreadable++;
                continue;
            }
            boolean debit = amount.signum() < 0 || "DBIT".equals(t.creditDebitIndicator());
            String merchant = clean(name(debit ? t.creditor() : t.debtor()));
            String description = description(t, merchant);

            String text = truncate(clean(description), MAX_DESCRIPTION);
            String bankRef = stableReference(clean(t.transactionId()), clean(t.entryReference()));
            String externalId;
            if (bankRef != null) {
                externalId = referenceId(accountKey, bankRef);
            } else {
                // Identical movements on the same day get #1, #2… in the order the bank lists them.
                String key = contentKey(accountKey, date, amount, text);
                int occurrence = seenContent.merge(key, 1, Integer::sum);
                externalId = contentId(accountKey, date, amount, text, occurrence);
            }
            String currency = Objects.requireNonNullElse(t.transactionAmount().currency(), "EUR");
            // Hidden only now: the ID above comes from the bank's text, so it stays the same as before.
            result.add(new ImportedTransaction(externalId, date, amount, currency,
                    CardNumbers.mask(text), truncate(CardNumbers.mask(merchant), MAX_MERCHANT)));
        }
        return new Mapped(result, unreadable);
    }

    /** Negative for money out; null when the amount is not a number or nothing says which way it went. */
    private static BigDecimal signedAmount(ApiTransaction t) {
        if (t.transactionAmount() == null || t.transactionAmount().amount() == null) {
            return null;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(t.transactionAmount().amount().trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if ("DBIT".equals(t.creditDebitIndicator())) {
            return amount.abs().negate();
        }
        if ("CRDT".equals(t.creditDebitIndicator())) {
            return amount.abs();
        }
        // Without an indicator only a minus sign is clear; a plain amount could be either.
        return amount.signum() < 0 ? amount : null;
    }

    /** The ID from the bank's own reference, shortened to a hash when it would not fit the column. */
    private static String referenceId(String accountKey, String bankRef) {
        String id = accountKey + ":" + bankRef;
        return id.length() <= MAX_EXTERNAL_ID ? id : accountKey + ":ref:" + sha256(bankRef).substring(0, 32);
    }

    /** Without null characters, which PostgreSQL cannot store. */
    private static String clean(String s) {
        return s == null ? null : s.replace("\u0000", "");
    }

    /**
     * The content-based ID; {@code description} as stored (already truncated). Also used by the
     * V8 migration to re-key stored transactions, so both always agree.
     */
    public static String contentId(String accountKey, LocalDate date, BigDecimal amount, String description,
                                   int occurrence) {
        String fingerprint = sha256(contentKey(accountKey, date, amount, description));
        return accountKey + ":fp:" + fingerprint.substring(0, 32) + "#" + occurrence;
    }

    /** True for a stored external ID whose identity is positional or content-based (re-keyable). */
    public static boolean isContentOrPositionalId(String externalId) {
        int colon = externalId.indexOf(':');
        if (colon < 0) {
            return false;
        }
        String rest = externalId.substring(colon + 1);
        return rest.startsWith("fp:") || POSITIONAL_REFERENCE.matcher(rest).matches();
    }

    static String contentKey(String accountKey, LocalDate date, BigDecimal amount, String description) {
        return accountKey + "|" + date + "|" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString()
                + "|" + normalize(description);
    }

    private static String normalize(String description) {
        return WHITESPACE.matcher(description.strip()).replaceAll(" ").toUpperCase(Locale.ROOT);
    }

    /** The first of the bank's IDs that identifies the movement itself, not its position in the day. */
    private static String stableReference(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank() && !POSITIONAL_REFERENCE.matcher(c.trim()).matches()) {
                return c.trim();
            }
        }
        return null;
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
