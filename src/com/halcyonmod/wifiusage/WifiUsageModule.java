/*
 * Daily network usage pill for the Quick Settings panel.
 *
 * Runs inside com.android.systemui through Vector/LSPosed and inserts a small
 * pill in the empty slot left of the Quick Settings page dots, above the
 * brightness slider. It shows today's traffic for whichever network is up
 * (Wi-Fi or mobile data). The tally is read from the system network statistics
 * for the current calendar day, so it survives reboots and resets by itself
 * when the day changes.
 */

package com.halcyonmod.wifiusage;

import android.view.ViewGroup;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class WifiUsageModule implements IXposedHookLoadPackage {

    static final String TAG = "[WifiUsage] ";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) {
            return;
        }
        try {
            Class<?> qsController = XposedHelpers.findClass(
                    "com.android.systemui.shade.QuickSettingsControllerImpl",
                    lpparam.classLoader);
            XposedBridge.hookAllMethods(qsController, "setExpansionHeight",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object self = param.thisObject;
                                float height = XposedHelpers.getFloatField(
                                        self, "mExpansionHeight");
                                int min = XposedHelpers.getIntField(
                                        self, "mMinExpansionHeight");
                                int max = XposedHelpers.getIntField(
                                        self, "mMaxExpansionHeight");
                                if (max > min) {
                                    float fraction = (height - min) / (max - min);
                                    QsCardInstaller.setExpansionFraction(fraction);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + "qs expansion hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "failed to hook qs expansion: " + t);
        }

        try {
            Class<?> shadeView = XposedHelpers.findClass(
                    "com.android.systemui.shade.NotificationShadeWindowView",
                    lpparam.classLoader);
            XposedBridge.hookAllConstructors(shadeView, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (self instanceof ViewGroup) {
                        QsCardInstaller.attachShade((ViewGroup) self);
                    }
                }
            });
            XposedBridge.log(TAG + "shade hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "failed to hook shade view: " + t);
        }
    }
}
