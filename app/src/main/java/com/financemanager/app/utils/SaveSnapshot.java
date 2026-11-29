package com.financemanager.app.utils;

import com.financemanager.app.data.entity.TransactionEntity;

/**
 * Immutable copy of the values used for both the duplicate check and the final write.
 *
 * <p>The Fragment captures it once when the user taps Save; later edits to the form or
 * a rotation cannot change what will be persisted.</p>
 */
public final class SaveSnapshot {

    public final TransactionEntity entity;
    public final boolean editing;
    public final boolean copy;
    public final String currency;

    public SaveSnapshot(TransactionEntity source, boolean editing, boolean copy, String currency) {
        TransactionEntity frozen = new TransactionEntity();
        frozen.id = source.id;
        frozen.title = source.title;
        frozen.amountMinor = source.amountMinor;
        frozen.type = source.type;
        frozen.categoryId = source.categoryId;
        frozen.accountId = source.accountId;
        frozen.toAccountId = source.toAccountId;
        frozen.date = source.date;
        frozen.description = source.description;
        frozen.notes = source.notes;
        frozen.recurringId = source.recurringId;
        frozen.householdId = source.householdId;
        frozen.householdCategoryId = source.householdCategoryId;
        frozen.householdMemberId = source.householdMemberId;
        frozen.receiptPath = source.receiptPath;
        frozen.createdAt = source.createdAt;
        frozen.updatedAt = source.updatedAt;
        this.entity = frozen;
        this.editing = editing;
        this.copy = copy;
        this.currency = currency;
    }
}
