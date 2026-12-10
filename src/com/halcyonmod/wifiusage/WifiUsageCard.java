package com.halcyonmod.wifiusage;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Small pill shown in the empty slot left of the Quick Settings page dots,
 * just above the brightness slider.
 *
 * <p>It shows exactly one line for the network that is currently up:
 * "Wi-Fi 6,94 GB" when Wi-Fi is connected, or "Data 387 MB" when mobile data
 * is the active network. Traffic is read from the system network statistics
 * for the current calendar day.
 */
final class WifiUsageCard extends LinearLayout {

    private final TextView mLabel;
    private final TextView mValue;
    private final GradientDrawable mBackground = new GradientDrawable();
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private int mNetwork = DailyWifiUsage.NET_NONE;

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            refresh();
            mHandler.postDelayed(this, 1000L);
        }
    };

    WifiUsageCard(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(14), dp(7), dp(14), dp(7));
        setFocusable(false);
        setClickable(false);

        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int primary = night ? 0xFFFFFFFF : 0xFF1B1B1B;
        int secondary = night ? 0xB3FFFFFF : 0x99000000;

        mBackground.setColor(night ? 0xFF26272B : 0xFFE7E9EB);
        setBackground(mBackground);

        mLabel = makeText(13f, secondary, false);
        mValue = makeText(13.5f, primary, true);
        addView(mLabel, new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        valueParams.leftMargin = dp(6);
        addView(mValue, valueParams);

        setVisibility(GONE);
        refresh();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mBackground.setCornerRadius(h / 2f);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mHandler.removeCallbacks(mTick);
        mHandler.post(mTick);
    }

    @Override
    protected void onDetachedFromWindow() {
        mHandler.removeCallbacks(mTick);
        super.onDetachedFromWindow();
    }

    /** True when some network is up, so the pill has something to show. */
    boolean isActive() {
        return mNetwork != DailyWifiUsage.NET_NONE;
    }

    private void refresh() {
        int network = DailyWifiUsage.activeNetwork(getContext());
        mNetwork = network;
        if (network == DailyWifiUsage.NET_NONE) {
            setTextIfChanged(mLabel, "");
            setTextIfChanged(mValue, "");
            return;
        }
        boolean mobile = network == DailyWifiUsage.NET_CELLULAR;
        DailyWifiUsage.Result usage = mobile
                ? DailyWifiUsage.readMobile(getContext())
                : DailyWifiUsage.readWifi(getContext());
        setTextIfChanged(mLabel, mobile ? "Data" : "Wi-Fi");
        if (!usage.available) {
            setTextIfChanged(mValue, "\u2014");
            return;
        }
        setTextIfChanged(mValue, compactText(usage.total()));
    }

    private static String compactText(long total) {
        if (total <= 0L) {
            return "0 B";
        }
        if (total >= 1024L * 1024L * 1024L) {
            double gb = total / (1024.0 * 1024.0 * 1024.0);
            return String.format(Locale.getDefault(), "%.2f GB", gb);
        }
        long mb = total / (1024L * 1024L);
        if (mb >= 1L) {
            return String.format(Locale.getDefault(), "%,d MB", mb);
        }
        long kb = total / 1024L;
        if (kb >= 1L) {
            return String.format(Locale.getDefault(), "%,d KB", kb);
        }
        return total + " B";
    }

    private static void setTextIfChanged(TextView view, String text) {
        if (!text.contentEquals(view.getText())) {
            view.setText(text);
        }
    }

    private TextView makeText(float sizeSp, int color, boolean bold) {
        TextView view = new TextView(getContext());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) {
            view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
