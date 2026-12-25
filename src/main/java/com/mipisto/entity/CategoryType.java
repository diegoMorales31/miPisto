package com.mipisto.entity;

/** What the money in a category means for the monthly figures. */
public enum CategoryType {
    /** Money out adds to spending; money in is a refund and reduces it. */
    SPENDING,
    INCOME,
    /** Neither spending nor income: transfers and Bizum. */
    IGNORED
}
