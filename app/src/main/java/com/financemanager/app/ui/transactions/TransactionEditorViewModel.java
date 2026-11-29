package com.financemanager.app.ui.transactions;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import com.financemanager.app.data.FinanceRepository;
import com.financemanager.app.data.entity.Account;
import com.financemanager.app.data.entity.Category;
import com.financemanager.app.data.entity.TransactionEntity;
import com.financemanager.app.models.TransactionType;
import com.financemanager.app.models.TransactionWithDetails;
import com.financemanager.app.utils.DateUtils;
import com.financemanager.app.utils.DuplicateDetector;
import com.financemanager.app.utils.Money;
import com.financemanager.app.utils.SaveOperationGuard;
import com.financemanager.app.utils.SaveSnapshot;

import java.util.Collections;
import java.util.List;

/**
 * Holds editor selections so rotation does not lose a half-filled transaction.
 *
 * <p>The pending save, its form snapshot and the duplicate-check result live here, not in the
 * Fragment. The Fragment observes them with its view lifecycle, so a rotation neither drops
 * the save nor runs it twice.</p>
 */
public class TransactionEditorViewModel extends ViewModel {

    /** A decision waiting for the Fragment to show (or resolve) the warning. */
    public static final class SaveEvent {
        public final long id;
        public final DuplicateDetector.Decision decision;
        public final List<TransactionWithDetails> matches;

        SaveEvent(long id, DuplicateDetector.Decision decision,
                  List<TransactionWithDetails> matches) {
            this.id = id;
            this.decision = decision;
            this.matches = matches;
        }
    }

    /** Result of the single committed write. */
    public static final class SaveResult {
        public final long id;
        public final boolean success;
        public final String message;

        SaveResult(long id, boolean success, String message) {
            this.id = id;
            this.success = success;
            this.message = message;
        }
    }

    private final FinanceRepository repository;
    private final LiveData<List<Account>> accounts;
    private final MutableLiveData<TransactionType> categoryType =
            new MutableLiveData<>(TransactionType.EXPENSE);
    private final LiveData<List<Category>> categories;
    private final MutableLiveData<TransactionEntity> loaded = new MutableLiveData<>();
    private final MutableLiveData<Boolean> deleted = new MutableLiveData<>();
    private final MutableLiveData<SaveEvent> saveEvent = new MutableLiveData<>();
    private final MutableLiveData<SaveResult> saveResult = new MutableLiveData<>();
    private final SaveOperationGuard saveGuard = new SaveOperationGuard();

    private SaveSnapshot pending;
    private long nextResultId;
    private long lastConsumedResultId;

    public TransactionType type = TransactionType.EXPENSE;
    public long transactionId = -1;
    public long selectedAccountId = -1;
    public long selectedToAccountId = -1;
    public long selectedCategoryId = -1;
    public long selectedDate = DateUtils.todayStart();
    public TransactionEntity editing;

    public TransactionEditorViewModel(@NonNull FinanceRepository repository) {
        this.repository = repository;
        accounts = repository.database().accountDao().observeAll();
        categories = Transformations.switchMap(categoryType, repository::observeCategories);
    }

    public LiveData<List<Account>> getAccounts() {
        return accounts;
    }

    public LiveData<List<Category>> getCategories() {
        return categories;
    }

    public LiveData<TransactionEntity> getLoaded() {
        return loaded;
    }

    public LiveData<Boolean> getDeleted() {
        return deleted;
    }

    public LiveData<SaveEvent> getSaveEvent() {
        return saveEvent;
    }

    public LiveData<SaveResult> getSaveResult() {
        return saveResult;
    }

    /** True while a save/copy is awaiting its duplicate check, decision or write. */
    public boolean isSaveBusy() {
        return saveGuard.isInFlight();
    }

    /** True only while this event still needs a user decision; prevents double handling. */
    public boolean shouldHandle(SaveEvent event) {
        return event != null && saveGuard.isPendingEvent(event.id);
    }

    /** Consumes a result event exactly once, even across Fragment recreation. */
    public boolean consumeResult(SaveResult result) {
        if (result == null || result.id <= lastConsumedResultId) {
            return false;
        }
        lastConsumedResultId = result.id;
        return true;
    }

    public boolean isEditing() {
        return transactionId > 0;
    }

    public void setType(TransactionType newType) {
        if (type == newType) {
            return;
        }
        type = newType;
        // Categories are type-specific; start with no selection until the list arrives.
        selectedCategoryId = -1;
        categoryType.setValue(newType == TransactionType.INCOME
                ? TransactionType.INCOME : TransactionType.EXPENSE);
    }

    public void load(long id) {
        transactionId = id;
        repository.loadTransaction(id, new FinanceRepository.Callback<TransactionEntity>() {
            @Override
            public void onSuccess(TransactionEntity value) {
                if (value == null) {
                    return;
                }
                editing = value;
                type = value.type;
                selectedAccountId = value.accountId;
                selectedToAccountId = value.toAccountId == null ? -1 : value.toAccountId;
                selectedCategoryId = value.categoryId == null ? -1 : value.categoryId;
                selectedDate = value.date;
                categoryType.setValue(value.type == TransactionType.INCOME
                        ? TransactionType.INCOME : TransactionType.EXPENSE);
                loaded.setValue(value);
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    /**
     * Single entry point for every write from this screen (Save and explicit Copy).
     * The guard rejects a second request while one is pending, and the frozen snapshot is
     * used for both the duplicate query and the final insert/update.
     *
     * @return true when the operation was accepted.
     */
    public boolean beginSave(String title, String amountText, String description, String notes,
                             String currency, boolean copy) {
        if (!saveGuard.begin()) {
            return false;
        }
        Long amount = Money.parsePositive(amountText);
        if (amount == null) {
            saveGuard.finish();
            publishResult(false, "Enter an amount greater than zero");
            return false;
        }
        TransactionEntity entity = buildEntity(title, amount, description, notes);
        if (copy) {
            // An explicit copy is a new row, never an update of the edited one.
            entity.id = 0;
            entity.recurringId = null;
            entity.createdAt = 0;
        }
        SaveSnapshot snapshot = new SaveSnapshot(entity, isEditing(), copy, currency);
        pending = snapshot;
        if (copy) {
            // Deliberately no warning: the user explicitly asked for a copy.
            publishEvent(DuplicateDetector.Decision.SAVE, Collections.emptyList());
            return true;
        }

        DuplicateDetector.Criteria criteria = criteriaFrom(snapshot);
        repository.findPotentialDuplicates(criteria,
                new FinanceRepository.Callback<List<TransactionWithDetails>>() {
                    @Override
                    public void onSuccess(List<TransactionWithDetails> value) {
                        if (pending != snapshot) {
                            return; // a newer operation replaced this one
                        }
                        publishEvent(DuplicateDetector.decide(value), value);
                    }

                    @Override
                    public void onError(String message) {
                        if (pending != snapshot) {
                            return;
                        }
                        // Fail-open: keep the ordinary save behaviour on a query error.
                        publishEvent(DuplicateDetector.Decision.SAVE, Collections.emptyList());
                    }
                });
        return true;
    }

    private DuplicateDetector.Criteria criteriaFrom(SaveSnapshot snapshot) {
        TransactionEntity entity = snapshot.entity;
        DuplicateDetector.Criteria criteria = new DuplicateDetector.Criteria();
        criteria.type = entity.type;
        criteria.amountMinor = entity.amountMinor;
        criteria.currency = snapshot.currency;
        criteria.accountId = entity.accountId;
        criteria.toAccountId = entity.toAccountId;
        criteria.categoryId = entity.categoryId;
        criteria.date = entity.date;
        criteria.title = entity.title;
        criteria.description = entity.description;
        criteria.excludeId = snapshot.editing ? entity.id : -1;
        return criteria;
    }

    private void publishEvent(DuplicateDetector.Decision decision,
                              List<TransactionWithDetails> matches) {
        saveEvent.setValue(new SaveEvent(saveGuard.publishEvent(), decision, matches));
    }

    /**
     * Resolves the pending decision exactly once. {@code confirmed=false} cancels a warned
     * save; for a no-match (or fail-open) save it still commits, because shouldPersist(SAVE,
     * false) is true.
     */
    public void resolvePending(boolean confirmed) {
        SaveEvent event = saveEvent.getValue();
        if (pending == null || event == null || !saveGuard.consume(event.id)) {
            return;
        }
        if (!DuplicateDetector.shouldPersist(event.decision, confirmed)) {
            pending = null;
            saveGuard.finish();
            return; // Cancel: nothing is written.
        }
        SaveSnapshot snapshot = pending;
        pending = null;
        repository.saveTransaction(snapshot.entity, snapshot.copy || !snapshot.editing,
                new FinanceRepository.Callback<Long>() {
                    @Override
                    public void onSuccess(Long value) {
                        saveGuard.finish();
                        publishResult(true, null);
                    }

                    @Override
                    public void onError(String message) {
                        saveGuard.finish();
                        publishResult(false, message);
                    }
                });
    }

    private void publishResult(boolean success, String message) {
        saveResult.setValue(new SaveResult(++nextResultId, success, message));
    }

    private TransactionEntity buildEntity(String title, long amount, String description,
                                          String notes) {
        TransactionEntity entity = new TransactionEntity();
        if (editing != null) {
            entity.id = editing.id;
            entity.recurringId = editing.recurringId;
            entity.createdAt = editing.createdAt;
        }
        entity.title = title == null ? "" : title.trim();
        entity.amountMinor = amount;
        entity.type = type;
        entity.categoryId = type == TransactionType.TRANSFER || selectedCategoryId <= 0
                ? null : selectedCategoryId;
        entity.accountId = selectedAccountId;
        entity.toAccountId = type == TransactionType.TRANSFER && selectedToAccountId > 0
                ? selectedToAccountId : null;
        entity.date = selectedDate;
        entity.description = description == null ? "" : description.trim();
        entity.notes = notes == null ? "" : notes.trim();
        return entity;
    }

    public void delete(long id) {
        repository.deleteTransaction(id, new FinanceRepository.Callback<Void>() {
            @Override
            public void onSuccess(Void value) {
                deleted.setValue(true);
            }

            @Override
            public void onError(String message) {
                deleted.setValue(false);
            }
        });
    }

    public FinanceRepository repository() {
        return repository;
    }
}
