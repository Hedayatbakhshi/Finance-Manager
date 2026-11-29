package com.financemanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.financemanager.app.data.FinanceDatabase;
import com.financemanager.app.data.FinanceRepository;
import com.financemanager.app.data.dao.AccountDao;
import com.financemanager.app.data.entity.Account;
import com.financemanager.app.models.AccountType;
import com.financemanager.app.ui.accounts.AccountEditorViewModel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Guards that an account's explicitly chosen currency is saved and never guessed. */
@RunWith(AndroidJUnit4.class)
public class AccountCurrencyDatabaseTest {

    private FinanceDatabase database;
    private AccountDao accounts;
    private FinanceRepository repository;
    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase.class)
                .allowMainThreadQueries()
                .build();
        accounts = database.accountDao();
        repository = new FinanceRepository(database, context);
    }

    @After
    public void tearDown() {
        database.close();
    }

    private long account(String name, String currency, long openingMinor) {
        Account account = new Account();
        account.name = name;
        account.currency = currency;
        account.initialBalanceMinor = openingMinor;
        account.type = AccountType.CASH;
        account.color = "#3E6DB5";
        account.icon = "account_cash";
        account.createdAt = System.currentTimeMillis();
        account.updatedAt = account.createdAt;
        return accounts.insert(account);
    }

    @Test
    public void chosenCurrencyIsPersistedInsteadOfDefault() throws Exception {
        AccountEditorViewModel viewModel = new AccountEditorViewModel(repository, "USD");
        viewModel.currency = "AFN";
        AtomicLong savedId = new AtomicLong(-1);
        CountDownLatch latch = new CountDownLatch(1);
        viewModel.save("Chosen AFN cash", "0", new FinanceRepository.Callback<Long>() {
            @Override
            public void onSuccess(Long value) {
                savedId.set(value);
                latch.countDown();
            }

            @Override
            public void onError(String message) {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertTrue(savedId.get() > 0);
        assertEquals("AFN", accounts.getById(savedId.get()).currency);
    }

    @Test
    public void userPickedCurrencySurvivesLateAccountLoad() throws Exception {
        long existing = account("Existing", "AFN", 0);
        AccountEditorViewModel viewModel = new AccountEditorViewModel(repository, "USD");
        viewModel.accountId = existing;

        CountDownLatch loaded = new CountDownLatch(1);
        viewModel.getLoaded().observeForever(value -> {
            if (value != null) {
                loaded.countDown();
            }
        });
        viewModel.load(existing);
        assertTrue(loaded.await(5, TimeUnit.SECONDS));
        assertEquals("AFN", viewModel.currency);

        // The picker callback can run while the load is still in flight.
        viewModel.markCurrencyTouched();
        viewModel.currency = "EUR";
        CountDownLatch saved = new CountDownLatch(1);
        viewModel.save("Existing", "0", new FinanceRepository.Callback<Long>() {
            @Override
            public void onSuccess(Long value) {
                saved.countDown();
            }

            @Override
            public void onError(String message) {
                saved.countDown();
            }
        });
        assertTrue(saved.await(5, TimeUnit.SECONDS));
        assertEquals(1, accounts.count());
        assertEquals("EUR", accounts.getById(existing).currency);
    }

    @Test
    public void saveBeforeLoadDoesNotInsertDefaultCurrencyDuplicate() throws Exception {
        long existing = account("Existing", "AFN", 0);
        AccountEditorViewModel viewModel = new AccountEditorViewModel(repository, "USD");
        viewModel.accountId = existing;
        AtomicReference<String> error = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        viewModel.save("Existing", "0", new FinanceRepository.Callback<Long>() {
            @Override
            public void onSuccess(Long value) {
                latch.countDown();
            }

            @Override
            public void onError(String message) {
                error.set(message);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNotNull(error.get());
        assertEquals(1, accounts.count());
        assertEquals("AFN", accounts.getById(existing).currency);
    }
}
