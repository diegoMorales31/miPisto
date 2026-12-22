package com.mipisto.integration.enablebanking;

import java.util.regex.Pattern;

/** Hides the card number some banks write in the description: "TARJETA 5402…1234" → "TARJETA ****1234". */
public final class CardNumbers {

    /** 13 to 19 digits, maybe in groups, after a word for "card"; other long numbers (mandates) are left alone. */
    private static final Pattern CARD = Pattern.compile(
            "(?i)\\b((?:TARJETA|TARJ\\.?|PAN)(?: DE)?(?: CREDITO| CRÉDITO| DEBITO| DÉBITO)?[ :.]*)(?:\\d[ -]?){9,15}(\\d{4})(?!\\d)");

    private CardNumbers() {
    }

    public static String mask(String text) {
        return text == null ? null : CARD.matcher(text).replaceAll("$1****$2");
    }
}
