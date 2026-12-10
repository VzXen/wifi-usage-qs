package com.halcyonmod.wifiusage;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XposedBridge;

/**
 * Android 16 Quick Settings is drawn with Compose, so there is no QSPanel view
 * to append to. The pill is parked in the real {@code qs_frame} FrameLayout (a
 * sibling of the ComposeView) and positioned in the empty slot left of the
 * page dots, above the brightness slider, using the panel geometry of this
 * ROM.
 *
 * <p>During a swipe the pill fades in/out instead of being toggled abruptly.
 * The target visibility is debounced so a jumpy expansion signal cannot make
 * it flicker, and the actual alpha is animated over a few frames.
 */
final class QsCardInstaller {

    private static final String CARD_TAG = "halcyon_wifi_usage_card";
    private static final Map<ViewGroup, Boolean> WATCHED =
            Collections.synchronizedMap(new WeakHashMap<ViewGroup, Boolean>());

    /** Fully expanded Quick Settings reference geometry (1080x2460 device). */
    private static final float BRIGHTNESS_LEFT = 63f / 1080f;
    /** Middle of the free row between the tiles and the brightness slider. */
    private static final float PILL_CENTER_Y = 1345f / 2460f;
    /** Keep the pill clear of the centered page dots. */
    private static final float PILL_MAX_WIDTH = 0.40f;

    /**
     * The pill fades with the expansion, but only over this narrow top band.
     * Below {@link #FADE_OUT_AT} it is fully invisible so it never floats over
     * a half-collapsed panel.
     */
    private static final float FADE_OUT_AT = 0.94f;
    private static final float FADE_IN_AT = 0.99f;
    /** Per-frame low-pass factor for the expansion signal. */
    private static final float SMOOTHING = 0.35f;

    private static Integer sQsFrameId;

    private static ViewGroup sHost;
    private static WifiUsageCard sCard;
    private static volatile float sFraction;

    private static float sSmoothFraction = 0f;
    private static boolean sVisible;

    private QsCardInstaller() {
    }

    static void attachShade(final ViewGroup shade) {
        if (shade == null) {
            return;
        }
        XposedBridge.log(WifiUsageModule.TAG + "shade constructed: "
                + shade.getClass().getName());
        if (!watch(shade)) {
            return;
        }
        shade.post(new Runnable() {
            @Override
            public void run() {
                ensure(shade);
            }
        });
    }

    static void setExpansionFraction(float fraction) {
        sFraction = fraction;
    }

    private static boolean watch(final ViewGroup root) {
        synchronized (WATCHED) {
            if (WATCHED.containsKey(root)) {
                return false;
            }
            WATCHED.put(root, Boolean.TRUE);
        }

        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                registerPreDraw(root);
                startTicker(root);
                root.post(new Runnable() {
                    @Override
                    public void run() {
                        ensure(root);
                    }
                });
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });

        if (root.isAttachedToWindow()) {
            registerPreDraw(root);
            startTicker(root);
        }
        return true;
    }

    private static ViewTreeObserver sObserver;

    private static void registerPreDraw(final ViewGroup root) {
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (observer == null || !observer.isAlive() || observer == sObserver) {
            return;
        }
        sObserver = observer;
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ensure(root);
                return true;
            }
        });
    }

    private static boolean sTicking;

    private static void startTicker(final ViewGroup root) {
        if (sTicking) {
            return;
        }
        sTicking = true;
        root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!root.isAttachedToWindow()) {
                    sTicking = false;
                    return;
                }
                ensure(root);
                root.postDelayed(this, 1000L);
            }
        }, 1000L);
    }

    private static void ensure(ViewGroup root) {
        try {
            if (sHost == null || sHost.getParent() == null) {
                sHost = findQsFrame(root);
                sCard = null;
                if (sHost == null) {
                    return;
                }
            }
            int width = sHost.getWidth();
            int height = sHost.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }

            if (sCard == null || sCard.getParent() == null) {
                sCard = createCard(sHost);
                sCard.setTag(CARD_TAG);
                sHost.addView(sCard, new FrameLayout.LayoutParams(0, 0));
                sCard.setVisibility(View.GONE);
                sVisible = false;
            }

            sSmoothFraction += (sFraction - sSmoothFraction) * SMOOTHING;
            float alpha = (sSmoothFraction - FADE_OUT_AT)
                    / (FADE_IN_AT - FADE_OUT_AT);
            alpha = Math.max(0f, Math.min(1f, alpha));
            if (!sCard.isActive()) {
                alpha = 0f;
            }

            if (sSmoothFraction > 0.70f || sVisible) {
                sCard.measure(
                        View.MeasureSpec.makeMeasureSpec(
                                Math.round(width * PILL_MAX_WIDTH),
                                View.MeasureSpec.AT_MOST),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int cardWidth = sCard.getMeasuredWidth();
                int cardHeight = sCard.getMeasuredHeight();
                int left = Math.round(width * BRIGHTNESS_LEFT);
                int centerY = Math.round(height * PILL_CENTER_Y);
                int cardTop = Math.max(0, centerY - cardHeight / 2);
                sCard.layout(left, cardTop, left + cardWidth, cardTop + cardHeight);
            }

            boolean show = alpha > 0.01f;
            if (show) {
                if (sCard.getVisibility() != View.VISIBLE) {
                    sCard.setVisibility(View.VISIBLE);
                }
                sCard.setAlpha(alpha);
            } else {
                if (sCard.getVisibility() != View.INVISIBLE) {
                    sCard.setVisibility(View.INVISIBLE);
                }
                sCard.setAlpha(0f);
            }
            if (show != sVisible) {
                sVisible = show;
                XposedBridge.log(WifiUsageModule.TAG + "card visible=" + show
                        + " fraction=" + sFraction);
            }
        } catch (Throwable t) {
            XposedBridge.log(WifiUsageModule.TAG + "ensure failed: " + t);
        }
    }

    private static int qsFrameId(View view) {
        if (sQsFrameId == null) {
            sQsFrameId = view.getResources().getIdentifier(
                    "qs_frame", "id", "com.android.systemui");
        }
        return sQsFrameId;
    }

    private static ViewGroup findQsFrame(ViewGroup root) {
        int id = qsFrameId(root);
        if (id == 0) {
            return null;
        }
        View view = root.findViewById(id);
        return view instanceof ViewGroup ? (ViewGroup) view : null;
    }

    private static WifiUsageCard createCard(ViewGroup host) {
        WifiUsageCard card = new WifiUsageCard(host.getContext());
        // The ComposeView sibling sits above in Z order, so raise the pill to
        // keep it drawn (it still lets touches through because it is not
        // clickable). Drop the outline to avoid a shadow.
        card.setElevation(dp(host, 4));
        card.setOutlineProvider(null);
        return card;
    }

    private static int dp(View view, int value) {
        return Math.round(view.getResources().getDisplayMetrics().density * value);
    }
}
