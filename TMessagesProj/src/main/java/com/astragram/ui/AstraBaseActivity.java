package com.astragram.ui;

import android.content.Context;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * Base screen for the astraGram settings section: themed ActionBar, glass-aware backdrop,
 * scrollable centred content that stays readable on tablets, foldables and in landscape.
 */
public abstract class AstraBaseActivity extends BaseFragment {

    protected ActionBar actionBar;
    protected LinearLayout content;
    protected ScrollView scrollView;
    protected FrameLayout root;
    protected AstraBackdropView backdrop;
    private FrameLayout scrollContent;
    private boolean built;

    protected abstract String getTitle();

    protected abstract void buildContent(LinearLayout content);

    @Override
    public View createView(Context context) {
        root = new FrameLayout(context);
        root.setBackgroundColor(AstraTheme.pageBackground());

        backdrop = new AstraBackdropView(context);
        root.addView(backdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollContent = new FrameLayout(context);
        scrollView.addView(scrollContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        contentParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        scrollContent.addView(content, contentParams);

        root.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        actionBar = new ActionBar(context);
        actionBar.setBackgroundColor(AstraTheme.alpha(AstraTheme.pageBackground(), 0.94f));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getTitle());
        actionBar.setTitleColor(AstraTheme.textPrimary());
        actionBar.setItemsColor(AstraTheme.textPrimary(), false);
        actionBar.setItemsBackgroundColor(AstraTheme.alpha(AstraTheme.outline(), 0.4f), false);
        actionBar.setCastShadows(false);
        actionBar.setAddToContainer(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        root.addView(actionBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final int horizontal = AndroidUtilities.dp(16);
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width <= 0) {
                return;
            }
            AstraUi.fitContentWidth(content, width);
            int topPadding = AndroidUtilities.statusBarHeight
                    + ActionBar.getCurrentActionBarHeight() + AndroidUtilities.dp(10);
            int bottomPadding = AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(28);
            if (content.getPaddingTop() != topPadding || content.getPaddingBottom() != bottomPadding
                    || content.getPaddingLeft() != horizontal) {
                content.setPadding(horizontal, topPadding, horizontal, bottomPadding);
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }

        fragmentView = root;
        built = true;
        buildContent(content);
        return root;
    }

    protected void rebuild() {
        if (!built || content == null) {
            return;
        }
        content.removeAllViews();
        buildContent(content);
        if (backdrop != null) {
            backdrop.refresh();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (built) {
            rebuild();
        }
    }

    protected void setScreenTitle(CharSequence title) {
        if (actionBar != null) {
            actionBar.setTitle(title);
        }
    }

    protected void open(BaseFragment fragment) {
        presentFragment(fragment);
    }
}
