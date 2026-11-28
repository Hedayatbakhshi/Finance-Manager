package com.financemanager.app.ui.tutorial;

import android.graphics.PointF;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.financemanager.app.R;
import com.financemanager.app.databinding.ViewTutorialOverlayBinding;
import com.financemanager.app.ui.MainActivity;

/** A short guided tour that points at the real controls on the main screen. */
public final class TutorialOverlay {

    private static final class Step {
        final int targetId;
        final int navigateTo;
        final int route;
        final int title;
        final int body;

        Step(int targetId, int navigateTo, int title, int body) {
            this(targetId, navigateTo, 0, title, body);
        }

        /** A step on a non-top-level screen, opened through the NavController. */
        Step(int targetId, int navigateTo, int route, int title, int body) {
            this.targetId = targetId;
            this.navigateTo = navigateTo;
            this.route = route;
            this.title = title;
            this.body = body;
        }
    }

    private static final Step[] STEPS = {
            new Step(R.id.balance, 0,
                    R.string.tutorial_balance_title, R.string.tutorial_balance_body),
            new Step(R.id.toggle_balance, 0,
                    R.string.tutorial_hide_balance_title,
                    R.string.tutorial_hide_balance_body),
            new Step(R.id.income_amount, 0,
                    R.string.tutorial_income_expense_title,
                    R.string.tutorial_income_expense_body),
            new Step(R.id.transactions, 0,
                    R.string.tutorial_transaction_title, R.string.tutorial_transaction_body),
            new Step(R.id.search_input, R.id.transactions,
                    R.string.tutorial_search_title, R.string.tutorial_search_body),
            new Step(R.id.filter_button, 0,
                    R.string.tutorial_filter_title, R.string.tutorial_filter_body),
            new Step(R.id.fab, 0,
                    R.string.tutorial_add_transaction_title,
                    R.string.tutorial_add_transaction_body),
            new Step(R.id.budgets, 0,
                    R.string.tutorial_budget_title, R.string.tutorial_budget_body),
            new Step(R.id.fab, R.id.budgets,
                    R.string.tutorial_create_budget_title,
                    R.string.tutorial_create_budget_body),
            new Step(R.id.reports, 0,
                    R.string.tutorial_reports_title, R.string.tutorial_reports_body),
            new Step(R.id.period_group, R.id.reports,
                    R.string.tutorial_period_title, R.string.tutorial_period_body),
            new Step(R.id.more, 0,
                    R.string.tutorial_more_title, R.string.tutorial_more_body),
            new Step(R.id.profile_card, R.id.more,
                    R.string.tutorial_profile_title, R.string.tutorial_profile_body),
            new Step(R.id.photo_row, 0, R.id.settings,
                    R.string.tutorial_settings_photo_title,
                    R.string.tutorial_settings_photo_body),
            new Step(R.id.language_row, 0, 0,
                    R.string.tutorial_settings_language_title,
                    R.string.tutorial_settings_language_body),
            new Step(R.id.theme_row, 0, 0,
                    R.string.tutorial_settings_theme_title,
                    R.string.tutorial_settings_theme_body),
            new Step(R.id.app_lock_row, 0, 0,
                    R.string.tutorial_settings_lock_title,
                    R.string.tutorial_settings_lock_body),
            new Step(R.id.notif_budget_row, 0, 0,
                    R.string.tutorial_settings_alerts_title,
                    R.string.tutorial_settings_alerts_body),
            new Step(R.id.data_row, 0, 0,
                    R.string.tutorial_settings_backup_title,
                    R.string.tutorial_settings_backup_body),
            new Step(0, R.id.home,
                    R.string.tutorial_ready_title, R.string.tutorial_ready_body)
    };

    private final AppCompatActivity activity;
    private final ViewGroup root;
    private final ViewTutorialOverlayBinding binding;
    private final Runnable onDone;
    private final OnBackPressedCallback backCallback;
    private View overlay;
    private int index;
    private boolean navigated;

    public TutorialOverlay(AppCompatActivity activity, ViewGroup root, Runnable onDone) {
        this.activity = activity;
        this.root = root;
        this.onDone = onDone;
        binding = ViewTutorialOverlayBinding.inflate(LayoutInflater.from(activity), root, false);
        overlay = binding.getRoot();

        // Swallow touches so the highlighted control cannot be tapped mid-tour.
        overlay.setOnTouchListener((v, event) -> true);

        binding.next.setOnClickListener(v -> {
            index++;
            render();
        });
        binding.skip.setOnClickListener(v -> dismiss());

        backCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                dismiss();
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, backCallback);
    }

    public void show() {
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        render();
    }

    public void dismiss() {
        backCallback.remove();
        if (navigated && activity instanceof MainActivity) {
            ((MainActivity) activity).resetNavigation();
        }
        if (overlay.getParent() != null) {
            ((ViewGroup) overlay.getParent()).removeView(overlay);
        }
        onDone.run();
    }

    private void render() {
        if (index >= STEPS.length) {
            dismiss();
            return;
        }
        Step step = STEPS[index];
        if (step.route != 0 && activity instanceof MainActivity) {
            ((MainActivity) activity).navigate(step.route);
            activity.getSupportFragmentManager().executePendingTransactions();
            navigated = true;
        }
        if (step.navigateTo != 0 && activity instanceof MainActivity) {
            MainActivity main = (MainActivity) activity;
            if (main.getSelectedTopLevelId() != step.navigateTo) {
                main.navigateTopLevel(step.navigateTo);
                activity.getSupportFragmentManager().executePendingTransactions();
                navigated = true;
            }
        }
        View target = step.targetId == 0 ? null : activity.findViewById(step.targetId);
        if (step.targetId != 0 && target == null) {
            // A destination may not be attached yet; just move to the next tip.
            index++;
            render();
            return;
        }

        binding.step.setText(activity.getString(
                R.string.tutorial_step, index + 1, STEPS.length));
        binding.title.setText(step.title);
        binding.body.setText(step.body);
        binding.next.setText(index == STEPS.length - 1
                ? R.string.tutorial_done : R.string.tutorial_next);
        bringIntoView(target);
        overlay.post(() -> positionBubble(target));
    }

    /** Keeps a scrollable-screen target visible before the spotlight is drawn. */
    private void bringIntoView(View target) {
        View scroll = activity.findViewById(R.id.scroll);
        if (scroll == null) {
            scroll = activity.findViewById(R.id.settings_scroll);
        }
        if (scroll == null || target == null) {
            return;
        }
        ViewParent parent = target.getParent();
        boolean inside = false;
        while (parent instanceof View) {
            if (parent == scroll) {
                inside = true;
                break;
            }
            parent = parent.getParent();
        }
        if (!inside) {
            return;
        }
        int[] targetLocation = new int[2];
        int[] scrollLocation = new int[2];
        target.getLocationInWindow(targetLocation);
        scroll.getLocationInWindow(scrollLocation);
        int delta = targetLocation[1] - scrollLocation[1] + target.getHeight() / 2
                - scroll.getHeight() / 2;
        scroll.scrollBy(0, delta);
    }

    private void positionBubble(View target) {
        int width = overlay.getWidth();
        int height = overlay.getHeight();
        if (width == 0 || height == 0) {
            return;
        }

        int margin = dp(24);
        int bubbleWidth = Math.min(dp(360), width - 2 * margin);
        binding.bubble.measure(
                View.MeasureSpec.makeMeasureSpec(bubbleWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int bubbleHeight = binding.bubble.getMeasuredHeight();

        RectF hole = new RectF();
        PointF from = new PointF();
        PointF to = new PointF();
        boolean compact = false;
        int bubbleX;
        int bubbleY;

        if (target == null) {
            bubbleX = (width - bubbleWidth) / 2;
            bubbleY = (height - bubbleHeight) / 2;
        } else {
            RectF targetRect = boundsInOverlay(target);
            compact = isInsideBottomNavDock(target);
            if (compact) {
                // Match the nav item exactly and stay within the dock's own
                // rounded container, which clips its children.
                View dock = activity.findViewById(R.id.bottom_nav_dock);
                RectF dockRect = dock == null ? null : boundsInOverlay(dock);
                float inset = dp(2);
                hole.set(targetRect);
                if (dockRect != null) {
                    hole.left = Math.max(hole.left, dockRect.left + inset);
                    hole.top = Math.max(hole.top, dockRect.top + inset);
                    hole.right = Math.min(hole.right, dockRect.right - inset);
                    hole.bottom = Math.min(hole.bottom, dockRect.bottom - inset);
                    // The dock is clipped to a 28dp rounded shape, so a plain
                    // rectangle clamp still lets the ring escape at its corners.
                    float radius = dp(28);
                    float topInset = cornerInset(hole.top - dockRect.top, radius);
                    float bottomInset = cornerInset(dockRect.bottom - hole.bottom, radius);
                    float sideInset = Math.max(topInset, bottomInset);
                    hole.left = Math.max(hole.left, dockRect.left + sideInset);
                    hole.right = Math.min(hole.right, dockRect.right - sideInset);
                    if (hole.right - hole.left < dp(16)) {
                        float center = (hole.left + hole.right) / 2f;
                        hole.left = center - dp(8);
                        hole.right = center + dp(8);
                    }
                }
            } else {
                hole.set(targetRect.left - dp(6), targetRect.top - dp(6),
                        targetRect.right + dp(6), targetRect.bottom + dp(6));
            }
            hole.left = Math.max(0, hole.left);
            hole.top = Math.max(0, hole.top);
            hole.right = Math.min(width, hole.right);
            hole.bottom = Math.min(height, hole.bottom);

            float centerX = hole.centerX();
            boolean showBelow = hole.centerY() < height * 0.45f;
            bubbleX = clamp((int) (centerX - bubbleWidth / 2f), margin,
                    width - bubbleWidth - margin);
            int gap = dp(32);
            int landing = compact ? dp(10) : dp(18);
            if (showBelow) {
                bubbleY = clamp((int) (hole.bottom + gap), margin,
                        height - bubbleHeight - margin);
                from.set(bubbleX + bubbleWidth / 2f, bubbleY);
                // Land on the highlighted control, not just its outer edge.
                to.set(centerX, hole.bottom - landing);
            } else {
                bubbleY = clamp((int) (hole.top - bubbleHeight - gap), margin,
                        height - bubbleHeight - margin);
                from.set(bubbleX + bubbleWidth / 2f, bubbleY + bubbleHeight);
                to.set(centerX, hole.top + landing);
            }
        }

        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) binding.bubble.getLayoutParams();
        params.width = bubbleWidth;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        params.leftMargin = bubbleX;
        params.topMargin = bubbleY;
        binding.bubble.setLayoutParams(params);
        binding.spotlight.configure(hole, from, to, compact);
    }

    private RectF boundsInOverlay(View view) {
        int[] viewLocation = new int[2];
        int[] overlayLocation = new int[2];
        view.getLocationInWindow(viewLocation);
        overlay.getLocationInWindow(overlayLocation);
        float left = viewLocation[0] - overlayLocation[0];
        float top = viewLocation[1] - overlayLocation[1];
        return new RectF(left, top, left + view.getWidth(), top + view.getHeight());
    }

    private boolean isInsideBottomNavDock(View target) {
        View dock = activity.findViewById(R.id.bottom_nav_dock);
        if (dock == null) {
            return false;
        }
        ViewParent parent = target.getParent();
        while (parent instanceof View) {
            if (parent == dock) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    /** Horizontal cut of a rounded corner at the given vertical distance. */
    private static float cornerInset(float distanceFromEdge, float radius) {
        if (distanceFromEdge >= radius) {
            return 0f;
        }
        float dy = Math.max(0f, distanceFromEdge);
        return radius - (float) Math.sqrt(
                Math.max(0f, radius * radius - (radius - dy) * (radius - dy)));
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(value, max));
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics()));
    }
}
