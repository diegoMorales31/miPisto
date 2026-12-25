package com.mipisto.service.impl;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What the category rules read in a bank's text.
 *
 * @param full normalized merchant and description
 * @param shop the shop in a card payment ("PAGO MOVIL EN CIEN MONTADITOS, SANTANDER ES, TARJ. …" →
 *             "CIEN MONTADITOS"); null when the bank sends the merchant apart or the text has another shape
 */
record TransactionText(String full, String shop) {

    /** Card payments and their refunds; the shop ends at the first comma, before the town. */
    private static final Pattern CARD_PAYMENT = Pattern.compile(
            "^(?:DEVOLUCION (?:DE )?)?(?:PAGO MOVIL EN|COMPRA(?: INTERNET)?(?: EN)?) ([^,]+)");
    private static final Pattern PURCHASE_REFUND = Pattern.compile("^DEVOLUCION (?:DE )?COMPRA\\b");
    private static final Pattern TRANSFER = Pattern.compile("\\b(?:BIZUM|TRANSFERENCIA|TRASPASO)\\b");
    /** Words that say how the money moved, not where: on their own they identify nothing. */
    private static final Set<String> GENERIC = Set.of("COMPRA", "PAGO", "MOVIL", "INTERNET", "TARJETA", "TARJ",
            "COMISION", "DEVOLUCION", "RECIBO", "ADEUDO", "CARGO", "ABONO", "INGRESO", "CAJERO", "AUTOMATICO",
            "EFECTIVO", "RETIRADA", "REINTEGRO", "IMPUESTO", "OPERACION", "REF", "REFERENCIA", "MANDATO", "NUM",
            "PAN", "CONCEPTO", "BIZUM", "TRANSFERENCIA", "TRASPASO", "INMEDIATA", "FAVOR",
            "EN", "DE", "DEL", "EL", "LA", "LOS", "LAS", "CON", "POR", "ES", "NO");

    static TransactionText of(String description, String merchant) {
        String full = normalize((merchant == null ? "" : merchant) + " " + description);
        String shop = null;
        if (normalize(merchant).isEmpty()) {
            Matcher payment = CARD_PAYMENT.matcher(plain(description));
            if (payment.find()) {
                shop = normalize(payment.group(1));
                if (isGeneric(shop)) {
                    shop = null;
                }
            }
        }
        return new TransactionText(full, shop);
    }

    boolean isTransfer() {
        return TRANSFER.matcher(full).find();
    }

    boolean isPurchaseRefund() {
        return PURCHASE_REFUND.matcher(full).find();
    }

    /** True for a text with the payment wording in it, as rules were learned before shop names were. */
    static boolean isWholePaymentText(String keyword) {
        return CARD_PAYMENT.matcher(keyword).find();
    }

    static boolean isGeneric(String keyword) {
        return Arrays.stream(keyword.split("[^\\p{L}\\p{N}]+"))
                .allMatch(word -> word.length() < 2 || GENERIC.contains(word));
    }

    /**
     * Upper case, no accents, and without tokens containing digits (card numbers, dates, references),
     * so "Compra tarj. 5402XXXX1234 Mercadona" and "COMPRA TARJ. 9999XXXX0000 MERCADONA" look the same.
     * Rules are stored and matched in this form.
     */
    static String normalize(String text) {
        return Arrays.stream(plain(text).split(" "))
                .filter(token -> !token.isEmpty() && token.chars().noneMatch(Character::isDigit))
                .collect(Collectors.joining(" "));
    }

    private static String plain(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
