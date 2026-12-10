package com.halcyonmod.wifiusage;

import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.util.Calendar;
import java.util.Locale;

/**
 * Daily traffic, asked straight from the system network statistics.
 *
 * <p>The query range is midnight of the current day until now, so the numbers
 * reset by themselves when the calendar day changes and they survive reboots
 * (the network stats database is persistent). Queries are cached for a few
 * seconds because the card refreshes every second.
 */
final class DailyWifiUsage {

    static final int NET_NONE = 0;
    static final int NET_WIFI = 1;
    static final int NET_CELLULAR = 2;

    static final class Result {
        final long download;
        final long upload;
        final boolean available;

        Result(long download, long upload, boolean available) {
            this.download = download;
            this.upload = upload;
            this.available = available;
        }

        long total() {
            return download + upload;
        }
    }

    private static final long QUERY_INTERVAL_MS = 4_000L;

    private static final Object LOCK = new Object();
    private static long sLastWifiQuery = Long.MIN_VALUE;
    private static long sLastMobileQuery = Long.MIN_VALUE;
    private static Result sWifi = new Result(0L, 0L, false);
    private static Result sMobile = new Result(0L, 0L, false);

    private DailyWifiUsage() {
    }

    static Result readWifi(Context context) {
        synchronized (LOCK) {
            long now = SystemClock.elapsedRealtime();
            if (sLastWifiQuery != Long.MIN_VALUE
                    && now - sLastWifiQuery < QUERY_INTERVAL_MS) {
                return sWifi;
            }
            sLastWifiQuery = now;
            sWifi = query(context, ConnectivityManager.TYPE_WIFI);
            return sWifi;
        }
    }

    static Result readMobile(Context context) {
        synchronized (LOCK) {
            long now = SystemClock.elapsedRealtime();
            if (sLastMobileQuery != Long.MIN_VALUE
                    && now - sLastMobileQuery < QUERY_INTERVAL_MS) {
                return sMobile;
            }
            sLastMobileQuery = now;
            sMobile = query(context, ConnectivityManager.TYPE_MOBILE);
            return sMobile;
        }
    }

    /** Which network is currently up: Wi-Fi is preferred when both are on. */
    static int activeNetwork(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) {
                return NET_NONE;
            }
            boolean wifi = false;
            boolean cellular = false;
            for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities caps = manager.getNetworkCapabilities(network);
                if (caps == null) {
                    continue;
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    wifi = true;
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    cellular = true;
                }
            }
            if (wifi) {
                return NET_WIFI;
            }
            return cellular ? NET_CELLULAR : NET_NONE;
        } catch (Throwable t) {
            return NET_NONE;
        }
    }

    private static Result query(Context context, int type) {
        try {
            NetworkStatsManager manager = (NetworkStatsManager)
                    context.getSystemService(Context.NETWORK_STATS_SERVICE);
            if (manager == null) {
                return new Result(0L, 0L, false);
            }
            Calendar start = Calendar.getInstance();
            start.set(Calendar.HOUR_OF_DAY, 0);
            start.set(Calendar.MINUTE, 0);
            start.set(Calendar.SECOND, 0);
            start.set(Calendar.MILLISECOND, 0);
            NetworkStats.Bucket bucket = manager.querySummaryForDevice(
                    type, null, start.getTimeInMillis(), System.currentTimeMillis());
            if (bucket == null) {
                return new Result(0L, 0L, false);
            }
            return new Result(Math.max(0L, bucket.getRxBytes()),
                    Math.max(0L, bucket.getTxBytes()), true);
        } catch (Throwable t) {
            return new Result(0L, 0L, false);
        }
    }

    static String formatBytes(long bytes) {
        if (bytes <= 0L) {
            return "0 B";
        }
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = 0;
        while (value >= 1024.0 && unit < units.length - 1) {
            value /= 1024.0;
            unit++;
        }
        String number;
        if (unit == 0) {
            number = String.format(Locale.getDefault(), "%.0f", value);
        } else if (value < 10.0) {
            number = String.format(Locale.getDefault(), "%.2f", value);
        } else if (value < 100.0) {
            number = String.format(Locale.getDefault(), "%.1f", value);
        } else {
            number = String.format(Locale.getDefault(), "%.0f", value);
        }
        return number + " " + units[unit];
    }
}
