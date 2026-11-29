package com.financemanager.app.models;

/** A reusable starting point for a new income or expense transaction. */
public class TransactionTemplate {
    public final String name;
    public final String title;
    public final long amountMinor;
    public final TransactionType type;
    public final long categoryId;
    public final long accountId;
    public final String description;
    public final String notes;

    public TransactionTemplate(String name, String title, long amountMinor,
                               TransactionType type, long categoryId, long accountId,
                               String description, String notes) {
        this.name = name;
        this.title = title;
        this.amountMinor = amountMinor;
        this.type = type;
        this.categoryId = categoryId;
        this.accountId = accountId;
        this.description = description;
        this.notes = notes;
    }
}
