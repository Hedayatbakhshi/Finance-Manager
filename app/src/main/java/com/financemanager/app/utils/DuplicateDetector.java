package com.financemanager.app.utils;

import com.financemanager.app.data.entity.TransactionEntity;
import com.financemanager.app.models.TransactionType;
import com.financemanager.app.models.TransactionWithDetails;

import java.util.List;
import java.util.Objects;

/**
 * Advisory duplicate-transaction matching.
 *
 * <p>This class is deliberately pure Java: it performs no database or Android work so the
 * matching rules can be unit tested. Room is used only as a cheap pre-filter; the final
 * decision is made here, after which the UI merely warns the user. Nothing is ever deleted
 * or rewritten automatically.</p>
 *
 * <p>A candidate is considered a duplicate only when all of the following agree:
 * transaction type, exact amount in minor units, source account, account currency,
 * category (or destination account for transfers), local calendar day and a normalized
 * title or description.</p>
 */
public final class DuplicateDetector {

    /** Rows fetched by the SQL pre-filter; see TransactionDao.findDuplicateCandidates. */
    public static final int CANDIDATE_LIMIT = 20;

    /** Matches kept after the full comparison (and the count shown as "+N more"). */
    public static final int MAX_CANDIDATES = 5;

    /** Individual matches rendered in the warning dialog. */
    public static final int PREVIEW_LIMIT = 3;

    /** Shorter normalized texts are ignored by the substring rule to avoid noisy warnings. */
    private static final int MIN_SIMILAR_LENGTH = 4;

    private DuplicateDetector() {
    }

    /** What the editor should do after the pre-filter has been evaluated. */
    public enum Decision {
        SAVE,
        CONFIRM
    }

    /** Values currently entered in the editor. */
    public static final class Criteria {
        public TransactionType type = TransactionType.EXPENSE;
        public long amountMinor;
        public String currency;
        public long accountId;
        public Long toAccountId;
        public Long categoryId;
        public long date;
        public String title = "";
        public String description = "";
        /** Positive only while editing, so the edited row never matches itself. */
        public long excludeId = -1;
    }

    /**
     * Normalizes user text for comparison: Persian/Arabic digits to ASCII (reusing Money's
     * existing mapper), Persian orthographic variants unified, ZWNJ removed, lower-cased,
     * whitespace collapsed and SQL LIKE metacharacters discarded.
     */
    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String digits = Money.normalizeNumberCharacters(value);
        StringBuilder result = new StringBuilder(digits.length());
        boolean pendingSpace = false;
        for (int i = 0; i < digits.length(); i++) {
            char ch = mapPersianCharacter(Character.toLowerCase(digits.charAt(i)));
            if (ch == '\u200C') { // ZWNJ / half-space: remove, do not treat as a space
                continue;
            }
            if (Character.isWhitespace(ch) || ch == '%' || ch == '_' || ch == '\\') {
                pendingSpace = result.length() > 0;
            } else {
                if (pendingSpace) {
                    result.append(' ');
                    pendingSpace = false;
                }
                result.append(ch);
            }
        }
        return result.toString().trim();
    }

    /** Unifies the Persian/Arabic spelling variants most often produced by mobile keyboards. */
    private static char mapPersianCharacter(char ch) {
        switch (ch) {
            case '\u064A': // Arabic Yeh -> Persian Yeh
                return '\u06CC';
            case '\u0643': // Arabic Ke -> Persian Ke
                return '\u06A9';
            case '\u0623': // أ
            case '\u0625': // إ
            case '\u0622': // آ
            case '\u0671': // ٱ
                return '\u0627';
            case '\u0629': // ة -> ه
                return '\u0647';
            default:
                return ch;
        }
    }

    /**
     * Two texts are similar when their normalized forms are equal, or when one contains the
     * other and both are at least {@link #MIN_SIMILAR_LENGTH} characters long. Blank text
     * intentionally never matches: it cannot identify a duplicate and would warn about
     * unrelated legacy or imported rows.
     */
    public static boolean similar(String first, String second) {
        String a = normalize(first);
        String b = normalize(second);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        if (a.length() < MIN_SIMILAR_LENGTH || b.length() < MIN_SIMILAR_LENGTH) {
            return false;
        }
        return a.contains(b) || b.contains(a);
    }

    /** Title or description similarity is enough; a mismatch in either does not veto a match. */
    public static boolean textMatches(String firstTitle, String firstDescription,
                                      String secondTitle, String secondDescription) {
        return similar(firstTitle, secondTitle) || similar(firstDescription, secondDescription);
    }

    /** Final, deterministic duplicate decision for one candidate row. */
    public static boolean matches(Criteria criteria, TransactionWithDetails candidate) {
        if (criteria == null || candidate == null || candidate.transaction == null) {
            return false;
        }
        TransactionEntity existing = candidate.transaction;
        if (criteria.excludeId > 0 && existing.id == criteria.excludeId) {
            return false;
        }
        if (criteria.type == null || existing.type != criteria.type) {
            return false;
        }
        if (existing.amountMinor != criteria.amountMinor) {
            return false;
        }
        if (existing.accountId != criteria.accountId) {
            return false;
        }
        if (criteria.currency == null
                || !criteria.currency.equalsIgnoreCase(candidate.accountCurrency)) {
            return false;
        }
        if (criteria.type == TransactionType.TRANSFER) {
            // Transfers have no category; the destination account is the equivalent discriminator.
            if (existing.categoryId != null || criteria.categoryId != null
                    || criteria.toAccountId == null
                    || !Objects.equals(existing.toAccountId, criteria.toAccountId)) {
                return false;
            }
        } else if (!Objects.equals(existing.categoryId, criteria.categoryId)) {
            return false;
        }
        if (!DateUtils.isSameDay(existing.date, criteria.date)) {
            return false;
        }
        return textMatches(criteria.title, criteria.description,
                existing.title, existing.description);
    }

    /** No matches means save immediately; any match requires an explicit user confirmation. */
    public static Decision decide(List<TransactionWithDetails> matches) {
        return matches == null || matches.isEmpty() ? Decision.SAVE : Decision.CONFIRM;
    }

    /**
     * The warning is advisory: the user's confirmation always wins. This keeps "save anyway"
     * indistinguishable from the ordinary save path and never blocks a legitimate repeat.
     */
    public static boolean shouldPersist(Decision decision, boolean userConfirmed) {
        return decision == Decision.SAVE || userConfirmed;
    }
}
