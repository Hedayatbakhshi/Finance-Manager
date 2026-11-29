package com.financemanager.app.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Adds an explicit currency to budgets and savings goals. */
public final class Migration3To4 extends Migration {

    public Migration3To4() {
        super(3, 4);
    }

    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        // XXX marks legacy records until startup assigns the user's current default
        // currency. Their historical currency was not stored by earlier versions.
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'XXX'");
        db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'XXX'");
    }
}
