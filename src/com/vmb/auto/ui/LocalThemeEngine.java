package com.vmb.auto.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.Locale;

/**
 * 位置 -> 城市主题。
 * 精确位置只在内存里用于一次反地理编码，坐标不写盘；只保存城市名和省份。
 */
public final class LocalThemeEngine {
    public static final int REQ_LOCATION = 1201;

    public interface Callback {
        void onResult(ThemePack pack, boolean located, String message);
    }

    private LocalThemeEngine() { }

    public static boolean hasPermission(Context c) {
        try {
            return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                    || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void requestPermission(Activity a) {
        try {
            a.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
        } catch (Throwable ignored) { }
    }

    public static ThemePack saved(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences("ab_ui", 0);
            String city = sp.getString("local_city", "");
            String province = sp.getString("local_province", "");
            if (city.length() > 0) return ThemePack.forCity(city, province);
        } catch (Throwable ignored) { }
        return ThemePack.generic();
    }

    public static boolean hasSavedCity(Context c) {
        try {
            return c.getSharedPreferences("ab_ui", 0).getString("local_city", "").length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clearSaved(Context c) {
        try {
            c.getSharedPreferences("ab_ui", 0).edit()
                    .remove("local_city").remove("local_province").apply();
        } catch (Throwable ignored) { }
    }

    public static ThemePack applyManual(Context c, String city, String province) {
        ThemePack p = ThemePack.forCity(city, province);
        try {
            c.getSharedPreferences("ab_ui", 0).edit()
                    .putString("local_city", city == null ? "" : city.trim())
                    .putString("local_province", province == null ? "" : province.trim())
                    .apply();
        } catch (Throwable ignored) { }
        UiTheme.apply(p);
        return p;
    }

    /** 先申请权限；已有权限直接定位。结果只回主线程。 */
    public static void locate(final Activity a, final Callback cb) {
        if (a == null) return;
        if (!hasPermission(a)) {
            if (cb != null) cb.onResult(ThemePack.generic(), false, "没有定位权限");
            return;
        }
        final Handler main = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};
        final LocationManager lm = (LocationManager) a.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            if (cb != null) cb.onResult(ThemePack.generic(), false, "系统定位服务不可用");
            return;
        }
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
        } catch (Throwable ignored) { }

        final Location seed = best;
        final LocationListener[] listener = new LocationListener[1];
        final Runnable finish = new Runnable() {
            public void run() {
                if (done[0]) return;
                done[0] = true;
                try {
                    if (listener[0] != null) lm.removeUpdates(listener[0]);
                } catch (Throwable ignored) { }
                Location got = seed;
                if (listener[0] != null && lastLoc[0] != null) got = lastLoc[0];
                lastLoc[0] = null;
                resolveCity(a, got, cb);
            }
        };

        if (seed != null && System.currentTimeMillis() - seed.getTime() < 30L * 60L * 1000L) {
            resolveCity(a, seed, cb);
            return;
        }

        String provider = null;
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) provider = LocationManager.GPS_PROVIDER;
            else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) provider = LocationManager.NETWORK_PROVIDER;
        } catch (Throwable ignored) { }
        if (provider == null) {
            finish.run();
            return;
        }
        Listener l = new Listener(finish);
        listener[0] = l;
        try {
            lm.requestLocationUpdates(provider, 0L, 0f, l, Looper.getMainLooper());
        } catch (Throwable ignored) { }
        main.postDelayed(finish, 8000L);
    }

    private static final Location[] lastLoc = new Location[]{null};

    private static final class Listener implements LocationListener {
        private final Runnable finish;
        Listener(Runnable r) { finish = r; }
        public void onLocationChanged(Location l) { lastLoc[0] = l; finish.run(); }
        public void onProviderDisabled(String p) { }
        public void onProviderEnabled(String p) { }
        public void onStatusChanged(String p, int s, Bundle b) { }
    }

    private static void resolveCity(final Activity a, final Location loc, final Callback cb) {
        if (loc == null) {
            if (cb != null) cb.onResult(ThemePack.generic(), false, "没有拿到位置，使用通用主题");
            return;
        }
        final double lat = loc.getLatitude();
        final double lon = loc.getLongitude();
        new Thread(new Runnable() {
            public void run() {
                String city = "";
                String province = "";
                try {
                    if (Geocoder.isPresent()) {
                        Geocoder g = new Geocoder(a, Locale.CHINA);
                        List<Address> list = g.getFromLocation(lat, lon, 1);
                        if (list != null && list.size() > 0) {
                            Address ad = list.get(0);
                            city = first(ad.getLocality(), ad.getSubAdminArea(), ad.getAdminArea());
                            province = first(ad.getAdminArea(), ad.getSubAdminArea(), "");
                        }
                    }
                } catch (Throwable ignored) { }
                final String fc = city;
                final String fp = province;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        ThemePack p;
                        if (fc.length() > 0) {
                            p = applyManual(a, fc, fp);
                            if (cb != null) cb.onResult(p, true, "已切换为 " + p.title());
                        } else {
                            p = ThemePack.generic();
                            UiTheme.apply(p);
                            if (cb != null) cb.onResult(p, false, "城市识别失败，使用通用主题");
                        }
                    }
                });
            }
        }, "ab-geocode").start();
    }

    private static String first(String... v) {
        for (String s : v) if (s != null && s.trim().length() > 0) return s.trim();
        return "";
    }

    /** 手动可选城市；只保存城市名，不涉及坐标 */
    public static final String[][] CITY_OPTIONS = {
            {"重庆", "重庆"}, {"成都", "四川"}, {"北京", "北京"}, {"上海", "上海"},
            {"广州", "广东"}, {"深圳", "广东"}, {"杭州", "浙江"}, {"苏州", "江苏"},
            {"南京", "江苏"}, {"西安", "陕西"}, {"洛阳", "河南"}, {"武汉", "湖北"},
            {"长沙", "湖南"}, {"厦门", "福建"}, {"青岛", "山东"}, {"天津", "天津"},
            {"昆明", "云南"}, {"大理", "云南"}, {"丽江", "云南"}, {"拉萨", "西藏"},
            {"三亚", "海南"}, {"海口", "海南"}, {"桂林", "广西"}, {"北海", "广西"},
            {"敦煌", "甘肃"}, {"兰州", "甘肃"}, {"银川", "宁夏"}, {"哈尔滨", "黑龙江"},
            {"沈阳", "辽宁"}, {"乌鲁木齐", "新疆"}
    };
}
