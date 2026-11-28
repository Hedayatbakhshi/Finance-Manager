package com.financemanager.app.ui.onboarding;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.financemanager.app.FinanceManagerApp;
import com.financemanager.app.R;
import com.financemanager.app.databinding.ActivityOnboardingBinding;
import com.financemanager.app.databinding.ItemOnboardingPageBinding;
import com.financemanager.app.security.SettingsRepository;
import com.financemanager.app.ui.MainActivity;
import com.financemanager.app.utils.LanguageHelper;
import com.financemanager.app.utils.ThemeHelper;
import com.google.android.material.color.MaterialColors;

/**
 * First-run introduction. The app language is asked first, followed by three
 * short feature pages. Returning users are forwarded straight to the dashboard
 * without drawing any UI.
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final String STATE_LANGUAGE_CHOSEN = "language_chosen";

    private static final int PAGE_COUNT = 3;

    private static final int[] ICONS = {
            R.drawable.ic_account_wallet,
            R.drawable.ic_action_pie_chart,
            R.drawable.ic_action_lock
    };
    private static final int[] TITLES = {
            R.string.onboarding_title_1,
            R.string.onboarding_title_2,
            R.string.onboarding_title_3
    };
    private static final int[] BODIES = {
            R.string.onboarding_body_1,
            R.string.onboarding_body_2,
            R.string.onboarding_body_3
    };

    private SettingsRepository settings;
    private ActivityOnboardingBinding binding;
    private PagerSnapHelper snapHelper;
    private int page;
    private boolean languageStep;
    private boolean finished;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        settings = ((FinanceManagerApp) getApplication()).container().settings();
        ThemeHelper.applyAccent(this, settings.getAccent());
        super.onCreate(savedInstanceState);
        LanguageHelper.syncDefaultLocale();

        if (settings.isOnboardingDone()) {
            launchMain();
            return;
        }

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyWindowInsets();

        // A language change recreates this activity; keep the user past that step.
        languageStep = !settings.isLanguageChosen()
                && (savedInstanceState == null
                || !savedInstanceState.getBoolean(STATE_LANGUAGE_CHOSEN, false));
        applyStepVisibility();
        setUpLanguageStep();
        setUpPager();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (languageStep) {
                    chooseLanguage(LanguageHelper.SYSTEM);
                } else if (page > 0) {
                    binding.pager.smoothScrollToPosition(page - 1);
                } else {
                    finishIntro();
                }
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_LANGUAGE_CHOSEN, !languageStep);
    }

    private void applyStepVisibility() {
        binding.languageStep.setVisibility(languageStep ? View.VISIBLE : View.GONE);
        binding.introContent.setVisibility(languageStep ? View.GONE : View.VISIBLE);
    }

    private void setUpLanguageStep() {
        binding.languageSystem.setOnClickListener(v -> chooseLanguage(LanguageHelper.SYSTEM));
        binding.languageEnglish.setOnClickListener(v -> chooseLanguage(LanguageHelper.ENGLISH));
        binding.languagePersian.setOnClickListener(v -> chooseLanguage(LanguageHelper.PERSIAN));
    }

    private void chooseLanguage(String code) {
        if (!languageStep) {
            return;
        }
        languageStep = false;
        applyStepVisibility();
        settings.markLanguageChosen();
        LanguageHelper.apply(code);
        // AppCompat usually recreates on a locale change, but force it so a
        // "follow system" choice also refreshes every string immediately.
        recreate();
    }

    private void setUpPager() {
        LinearLayoutManager layoutManager =
                new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false);
        binding.pager.setLayoutManager(layoutManager);
        binding.pager.setAdapter(new PageAdapter());
        snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(binding.pager);
        binding.pager.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    syncPage();
                }
            }
        });

        binding.skip.setOnClickListener(v -> finishIntro());
        binding.next.setOnClickListener(v -> {
            if (page >= PAGE_COUNT - 1) {
                finishIntro();
            } else {
                binding.pager.smoothScrollToPosition(page + 1);
            }
        });

        // Layout is not ready during onCreate, so centre the indicator afterwards.
        binding.pager.post(this::syncPage);
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    private void syncPage() {
        if (snapHelper == null) {
            return;
        }
        View snap = snapHelper.findSnapView(binding.pager.getLayoutManager());
        int position = snap == null ? 0 : binding.pager.getChildAdapterPosition(snap);
        if (position == RecyclerView.NO_POSITION) {
            position = 0;
        }
        page = position;
        binding.next.setText(page == PAGE_COUNT - 1
                ? R.string.onboarding_start : R.string.onboarding_next);

        int active = MaterialColors.getColor(
                binding.dots, androidx.appcompat.R.attr.colorPrimary);
        int inactive = MaterialColors.getColor(
                binding.dots, com.google.android.material.R.attr.colorOutlineVariant);
        for (int i = 0; i < binding.dots.getChildCount(); i++) {
            binding.dots.getChildAt(i).setBackgroundTintList(
                    ColorStateList.valueOf(i == page ? active : inactive));
        }
    }

    private void finishIntro() {
        if (finished) {
            return;
        }
        finished = true;
        settings.markOnboardingDone();
        launchMain();
    }

    private void launchMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private class PageAdapter extends RecyclerView.Adapter<PageViewHolder> {

        @NonNull
        @Override
        public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemOnboardingPageBinding item = ItemOnboardingPageBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new PageViewHolder(item);
        }

        @Override
        public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
            holder.binding.icon.setImageResource(ICONS[position]);
            holder.binding.title.setText(TITLES[position]);
            holder.binding.body.setText(BODIES[position]);
        }

        @Override
        public int getItemCount() {
            return PAGE_COUNT;
        }
    }

    private static class PageViewHolder extends RecyclerView.ViewHolder {
        final ItemOnboardingPageBinding binding;

        PageViewHolder(@NonNull ItemOnboardingPageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
