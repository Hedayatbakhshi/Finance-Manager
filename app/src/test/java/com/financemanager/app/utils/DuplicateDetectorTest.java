package com.financemanager.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.financemanager.app.data.entity.TransactionEntity;
import com.financemanager.app.models.TransactionType;
import com.financemanager.app.models.TransactionWithDetails;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Collections;

/** Matching rules for the advisory duplicate-transaction warning. */
public class DuplicateDetectorTest {

    private static final long DAY = DateUtils.startOfDay(LocalDate.of(2026, 11, 24));
    private static final long OTHER_DAY = DateUtils.startOfDay(LocalDate.of(2026, 11, 25));

    private DuplicateDetector.Criteria expenseCriteria() {
        DuplicateDetector.Criteria criteria = new DuplicateDetector.Criteria();
        criteria.type = TransactionType.EXPENSE;
        criteria.amountMinor = 50_000L;
        criteria.currency = "AFN";
        criteria.accountId = 1L;
        criteria.categoryId = 10L;
        criteria.date = DAY;
        criteria.title = "Coffee";
        criteria.description = "Morning coffee";
        return criteria;
    }

    private TransactionWithDetails expenseCandidate() {
        TransactionEntity entity = new TransactionEntity();
        entity.id = 7L;
        entity.type = TransactionType.EXPENSE;
        entity.amountMinor = 50_000L;
        entity.accountId = 1L;
        entity.categoryId = 10L;
        entity.date = DAY;
        entity.title = "Coffee";
        entity.description = "Morning coffee";
        TransactionWithDetails details = new TransactionWithDetails();
        details.transaction = entity;
        details.accountCurrency = "AFN";
        return details;
    }

    private DuplicateDetector.Criteria transferCriteria(long destinationId) {
        DuplicateDetector.Criteria criteria = new DuplicateDetector.Criteria();
        criteria.type = TransactionType.TRANSFER;
        criteria.amountMinor = 100_000L;
        criteria.currency = "AFN";
        criteria.accountId = 1L;
        criteria.toAccountId = destinationId;
        criteria.date = DAY;
        criteria.title = "Rent";
        return criteria;
    }

    private TransactionWithDetails transferCandidate(long destinationId) {
        TransactionEntity entity = new TransactionEntity();
        entity.id = 9L;
        entity.type = TransactionType.TRANSFER;
        entity.amountMinor = 100_000L;
        entity.accountId = 1L;
        entity.toAccountId = destinationId;
        entity.date = DAY;
        entity.title = "Rent";
        TransactionWithDetails details = new TransactionWithDetails();
        details.transaction = entity;
        details.accountCurrency = "AFN";
        return details;
    }

    @Test
    public void identicalTransactionIsDetected() {
        assertTrue(DuplicateDetector.matches(expenseCriteria(), expenseCandidate()));
    }

    @Test
    public void differentAmountIsNotDetected() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        criteria.amountMinor = 50_001L;
        assertFalse(DuplicateDetector.matches(criteria, expenseCandidate()));
    }

    @Test
    public void differentAccountIsNotDetected() {
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.accountId = 2L;
        assertFalse(DuplicateDetector.matches(expenseCriteria(), candidate));
    }

    @Test
    public void differentCurrencyIsNotDetected() {
        TransactionWithDetails candidate = expenseCandidate();
        candidate.accountCurrency = "USD";
        assertFalse(DuplicateDetector.matches(expenseCriteria(), candidate));
    }

    @Test
    public void differentDateIsNotDetected() {
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.date = OTHER_DAY;
        assertFalse(DuplicateDetector.matches(expenseCriteria(), candidate));
    }

    @Test
    public void differentCategoryIsNotDetected() {
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.categoryId = 11L;
        assertFalse(DuplicateDetector.matches(expenseCriteria(), candidate));
    }

    @Test
    public void differentTypeIsNotDetected() {
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.type = TransactionType.INCOME;
        assertFalse(DuplicateDetector.matches(expenseCriteria(), candidate));
    }

    @Test
    public void editingSameTransactionDoesNotDetectItself() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        criteria.excludeId = 7L;
        assertFalse(DuplicateDetector.matches(criteria, expenseCandidate()));

        TransactionWithDetails other = expenseCandidate();
        other.transaction.id = 8L;
        assertTrue(DuplicateDetector.matches(criteria, other));
    }

    @Test
    public void transferBetweenSameAccountsIsDetected() {
        assertTrue(DuplicateDetector.matches(transferCriteria(2L), transferCandidate(2L)));
    }

    @Test
    public void transferWithDifferentDestinationIsNotDetected() {
        assertFalse(DuplicateDetector.matches(transferCriteria(3L), transferCandidate(2L)));
    }

    @Test
    public void transferIsNotConfusedWithExpense() {
        DuplicateDetector.Criteria criteria = transferCriteria(2L);
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.amountMinor = 100_000L;
        candidate.transaction.title = "Rent";
        candidate.transaction.description = "Rent";
        assertFalse(DuplicateDetector.matches(criteria, candidate));

        DuplicateDetector.Criteria expense = expenseCriteria();
        TransactionWithDetails transfer = transferCandidate(2L);
        transfer.transaction.amountMinor = 50_000L;
        transfer.transaction.title = "Coffee";
        assertFalse(DuplicateDetector.matches(expense, transfer));
    }

    @Test
    public void titleNormalizationIgnoresCaseWhitespaceAndSqlWildcards() {
        assertTrue(DuplicateDetector.similar("  COFFEE   SHOP ", "coffee shop"));
        assertTrue(DuplicateDetector.similar("%coffee_", "coffee"));
        assertTrue(DuplicateDetector.similar("Weekly groceries", "groceries"));
        assertFalse(DuplicateDetector.similar("ab", "abc"));
        assertFalse(DuplicateDetector.similar("", "coffee"));
    }

    @Test
    public void descriptionSimilarityCanIdentifyADuplicate() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        criteria.title = "Purchase";
        criteria.description = "Monthly electricity bill";
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.title = "Payment";
        candidate.transaction.description = "Monthly electricity bill";
        assertTrue(DuplicateDetector.matches(criteria, candidate));
    }

    @Test
    public void savingWithoutWarningAndAfterWarningAreBothAllowed() {
        TransactionWithDetails duplicate = expenseCandidate();

        assertEquals(DuplicateDetector.Decision.SAVE,
                DuplicateDetector.decide(Collections.emptyList()));
        assertTrue(DuplicateDetector.shouldPersist(DuplicateDetector.Decision.SAVE, false));

        assertEquals(DuplicateDetector.Decision.CONFIRM,
                DuplicateDetector.decide(Collections.singletonList(duplicate)));
        assertFalse(DuplicateDetector.shouldPersist(DuplicateDetector.Decision.CONFIRM, false));
        assertTrue(DuplicateDetector.shouldPersist(DuplicateDetector.Decision.CONFIRM, true));
    }

    @Test
    public void warningDoesNotMutateTheEnteredOrExistingTransaction() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        TransactionWithDetails duplicate = expenseCandidate();

        assertTrue(DuplicateDetector.matches(criteria, duplicate));
        assertEquals("Coffee", criteria.title);
        assertEquals("Morning coffee", criteria.description);
        assertEquals("Coffee", duplicate.transaction.title);
        assertEquals(50_000L, duplicate.transaction.amountMinor);
        assertEquals(5, DuplicateDetector.MAX_CANDIDATES);
    }

    @Test
    public void zwnjIsRemovedButAnOrdinarySpaceIsPreserved() {
        assertEquals(DuplicateDetector.normalize("خانه\u200Cاش"),
                DuplicateDetector.normalize("خانهاش"));
        assertNotEquals(DuplicateDetector.normalize("خانه اش"),
                DuplicateDetector.normalize("خانهاش"));
    }

    @Test
    public void persianAndArabicYehAreEquivalent() {
        assertEquals(DuplicateDetector.normalize("امروز يادم بود"),
                DuplicateDetector.normalize("امروز یادم بود"));
        assertEquals("ی", DuplicateDetector.normalize("ي"));
    }

    @Test
    public void persianAndArabicKeAreEquivalent() {
        assertEquals(DuplicateDetector.normalize("كتاب"),
                DuplicateDetector.normalize("کتاب"));
    }

    @Test
    public void persianArabicAndAsciiDigitsAreEquivalent() {
        assertEquals(DuplicateDetector.normalize("۱۲۳"), DuplicateDetector.normalize("123"));
        assertEquals(DuplicateDetector.normalize("١٢٣"), DuplicateDetector.normalize("123"));
        assertEquals(DuplicateDetector.normalize("پرداخت ۴۵"),
                DuplicateDetector.normalize("پرداخت 45"));
    }

    @Test
    public void alefVariantsAreEquivalent() {
        assertEquals("ا", DuplicateDetector.normalize("أ"));
        assertEquals("ا", DuplicateDetector.normalize("إ"));
        assertEquals("ا", DuplicateDetector.normalize("آ"));
        assertEquals("ا", DuplicateDetector.normalize("ٱ"));
        assertEquals(DuplicateDetector.normalize("مدرسة"),
                DuplicateDetector.normalize("مدرسه"));
    }

    @Test
    public void persianVariantTitleIsDetectedAsDuplicate() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        criteria.title = "قهوه\u200Cفروشی";
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.title = "قهوه فروشی";
        assertTrue(DuplicateDetector.matches(criteria, candidate));
    }

    @Test
    public void blankTextNeverProducesAWarning() {
        DuplicateDetector.Criteria criteria = expenseCriteria();
        criteria.title = "";
        criteria.description = "";
        TransactionWithDetails candidate = expenseCandidate();
        candidate.transaction.title = "";
        candidate.transaction.description = "";
        assertFalse(DuplicateDetector.matches(criteria, candidate));
    }

    @Test
    public void transferDestinationMustMatchExactly() {
        assertFalse(DuplicateDetector.matches(transferCriteria(3L), transferCandidate(2L)));
        assertTrue(DuplicateDetector.matches(transferCriteria(2L), transferCandidate(2L)));
    }

    @Test
    public void transferIsNotConfusedWithIncomeOrExpense() {
        DuplicateDetector.Criteria transfer = transferCriteria(2L);
        TransactionWithDetails expense = expenseCandidate();
        expense.transaction.amountMinor = 100_000L;
        expense.transaction.title = "Rent";
        expense.transaction.description = "Rent";
        assertFalse(DuplicateDetector.matches(transfer, expense));

        TransactionWithDetails income = expenseCandidate();
        income.transaction.type = TransactionType.INCOME;
        income.transaction.amountMinor = 100_000L;
        income.transaction.title = "Rent";
        income.transaction.categoryId = null;
        assertFalse(DuplicateDetector.matches(transfer, income));
    }
}
