package com.vmb.auto.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 4.21.0 定位引擎（完整版）。
 *
 * 一条完整链路，缺一段都不算完：
 *   权限三态 → 系统定位开关 → 缓存快路径 → 多源实时取点（GPS/网络/被动）
 *   → 超时收口 → 反地理编码（系统 Geocoder → 离线城市库最近邻）
 *   → 全量落盘（城市/省/区/坐标/精度/来源/时间）→ 应用城市主题
 *
 * 隐私边界：坐标只落本机 SharedPreferences，不上传、不写日志；网页定位单独授权，
 * 并且可以强制返回城市中心坐标，不把真实位置给网页。
 */
public final class LocalThemeEngine {
    public static final int REQ_LOCATION = 1201;

    public static final int PERM_UNKNOWN = 0;
    public static final int PERM_GRANTED = 1;
    public static final int PERM_DENIED = 2;
    public static final int PERM_BLOCKED = 3;

    /** 缓存有效期：30 分钟内直接可用，超过 7 天标记过期提示刷新。 */
    public static final long CACHE_FRESH_MS = 30L * 60L * 1000L;
    public static final long CACHE_STALE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final long FIX_TIMEOUT_MS = 12000L;
    private static final float GOOD_ACC_M = 800f;

    private static final String SP = "ab_geo";

    private LocalThemeEngine() { }

    /* ---------------- 定位结果 ---------------- */

    public static final class Fix {
        public String city = "";
        public String province = "";
        public String district = "";
        public double lat;
        public double lon;
        public float acc = -1f;
        public String provider = "";
        public String source = "";        // gps / network / passive / cache / manual / city
        public long time;
        public boolean cached;

        public boolean valid() { return city != null && city.length() > 0; }

        public String accText() {
            if (acc < 0f) return "未知";
            if (acc == 0f) return "城市中心";
            if (acc < 1000f) return Math.round(acc) + " 米";
            return String.format(Locale.CHINA, "%.1f 公里", acc / 1000f);
        }

        public String sourceText() {
            if ("manual".equals(source)) return "手动选择";
            if ("city".equals(source)) return "城市中心";
            if ("cache".equals(source)) return "上次定位";
            if ("gps".equals(source)) return "GPS";
            if ("network".equals(source)) return "网络定位";
            if ("passive".equals(source)) return "被动定位";
            return "未知";
        }

        public String coordText() {
            if (lat == 0d && lon == 0d) return "未记录";
            return String.format(Locale.CHINA, "%.4f, %.4f", lat, lon);
        }

        public String agoText() {
            if (time <= 0L) return "从未定位";
            long d = System.currentTimeMillis() - time;
            if (d < 60L * 1000L) return "刚刚";
            if (d < 60L * 60L * 1000L) return (d / (60L * 1000L)) + " 分钟前";
            if (d < 24L * 60L * 60L * 1000L) return (d / (60L * 60L * 1000L)) + " 小时前";
            return (d / (24L * 60L * 60L * 1000L)) + " 天前";
        }

        public boolean stale() {
            return time > 0L && System.currentTimeMillis() - time > CACHE_STALE_MS;
        }

        public boolean fresh() {
            return time > 0L && System.currentTimeMillis() - time <= CACHE_FRESH_MS;
        }

        public Fix copy() {
            Fix f = new Fix();
            f.city = city; f.province = province; f.district = district;
            f.lat = lat; f.lon = lon; f.acc = acc;
            f.provider = provider; f.source = source; f.time = time; f.cached = cached;
            return f;
        }
    }

    public interface Callback {
        /** 阶段提示：0 权限 / 1 取点 / 2 反查 / 3 应用。 */
        void onStage(int stage, String text);
        void onResult(Fix fix, ThemePack pack, boolean located, String message);
    }

    /* ---------------- 权限 ---------------- */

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

    /** 0 未申请 / 1 已授权 / 2 拒绝但可再问 / 3 永久拒绝（只能去系统设置）。 */
    public static int permissionState(Activity a) {
        if (a == null) return PERM_UNKNOWN;
        if (hasPermission(a)) return PERM_GRANTED;
        boolean asked;
        try {
            asked = sp(a).getBoolean("perm_asked", false);
        } catch (Throwable t) {
            asked = false;
        }
        if (!asked) return PERM_UNKNOWN;
        try {
            boolean rationale = a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                    || a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);
            return rationale ? PERM_DENIED : PERM_BLOCKED;
        } catch (Throwable t) {
            return PERM_DENIED;
        }
    }

    public static void requestPermission(Activity a) {
        if (a == null) return;
        try {
            sp(a).edit().putBoolean("perm_asked", true).apply();
            a.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
        } catch (Throwable ignored) { }
    }

    /** 系统定位总开关（GPS 或网络任一开启即可）。 */
    public static boolean serviceEnabled(Context c) {
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return false;
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openLocationSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
    }

    public static void openAppSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + c.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
    }

    /* ---------------- 落盘 ---------------- */

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(SP, 0);
    }

    public static Fix loadFix(Context c) {
        Fix f = new Fix();
        try {
            SharedPreferences p = sp(c);
            f.city = p.getString("fix_city", "");
            f.province = p.getString("fix_province", "");
            f.district = p.getString("fix_district", "");
            f.lat = Double.longBitsToDouble(p.getLong("fix_lat", Double.doubleToLongBits(0d)));
            f.lon = Double.longBitsToDouble(p.getLong("fix_lon", Double.doubleToLongBits(0d)));
            f.acc = p.getFloat("fix_acc", -1f);
            f.provider = p.getString("fix_provider", "");
            f.source = p.getString("fix_source", "");
            f.time = p.getLong("fix_time", 0L);
        } catch (Throwable ignored) { }
        return f;
    }

    private static void saveFix(Context c, Fix f) {
        if (c == null || f == null || !f.valid()) return;
        try {
            sp(c).edit()
                    .putString("fix_city", f.city)
                    .putString("fix_province", f.province)
                    .putString("fix_district", f.district)
                    .putLong("fix_lat", Double.doubleToLongBits(f.lat))
                    .putLong("fix_lon", Double.doubleToLongBits(f.lon))
                    .putFloat("fix_acc", f.acc)
                    .putString("fix_provider", f.provider)
                    .putString("fix_source", f.source)
                    .putLong("fix_time", f.time)
                    .apply();
        } catch (Throwable ignored) { }
    }

    public static ThemePack saved(Context c) {
        Fix f = loadFix(c);
        if (f.valid()) return ThemePack.forCity(f.city, f.province, f.district);
        return ThemePack.generic();
    }

    public static boolean hasSavedCity(Context c) {
        return loadFix(c).valid();
    }

    public static void clearSaved(Context c) {
        try {
            sp(c).edit().remove("fix_city").remove("fix_province").remove("fix_district")
                    .remove("fix_lat").remove("fix_lon").remove("fix_acc")
                    .remove("fix_provider").remove("fix_source").remove("fix_time").apply();
        } catch (Throwable ignored) { }
        UiTheme.apply(ThemePack.generic());
    }

    /** 手动选城市：写盘 + 立即应用。 */
    public static ThemePack applyManual(Context c, String city, String province) {
        return applyManual(c, city, province, "");
    }

    public static ThemePack applyManual(Context c, String city, String province, String district) {
        Fix f = new Fix();
        f.city = city == null ? "" : city.trim();
        f.province = province == null ? "" : province.trim();
        f.district = district == null ? "" : district.trim();
        if (f.province.length() == 0) f.province = CityGeo.provinceOf(f.city);
        f.source = "manual";
        f.time = System.currentTimeMillis();
        CityGeo.City g = CityGeo.of(f.city, f.province);
        if (g != null) { f.lat = g.lat; f.lon = g.lon; f.provider = "city"; }
        saveFix(c, f);
        ThemePack p = ThemePack.forCity(f.city, f.province, f.district);
        UiTheme.apply(p);
        return p;
    }

    /* ---------------- 定位主链路 ---------------- */

    private static int token = 0;
    private static LocationListener activeListener;
    private static LocationManager activeLm;
    private static Handler activeHandler;

    public static void cancel() {
        token++;
        try {
            if (activeLm != null && activeListener != null) activeLm.removeUpdates(activeListener);
        } catch (Throwable ignored) { }
        try {
            if (activeHandler != null) activeHandler.removeCallbacksAndMessages(null);
        } catch (Throwable ignored) { }
        activeLm = null;
        activeListener = null;
        activeHandler = null;
    }

    public static void locate(final Activity a, final Callback cb) {
        if (a == null) return;
        cancel();
        final int tk = ++token;

        if (!hasPermission(a)) {
            emitStage(cb, 0, "还没有定位权限");
            Fix old = loadFix(a);
            boolean blocked = permissionState(a) == PERM_BLOCKED;
            emitResult(cb, old,
                    old.valid() ? ThemePack.forCity(old.city, old.province, old.district) : ThemePack.generic(),
                    old.valid(),
                    blocked ? "定位权限被永久拒绝，请到系统设置里打开" : "没有定位权限，先授权再定位");
            return;
        }

        if (!serviceEnabled(a)) {
            emitStage(cb, 1, "系统定位开关是关的");
            Fix old = loadFix(a);
            emitResult(cb, old,
                    old.valid() ? ThemePack.forCity(old.city, old.province, old.district) : ThemePack.generic(),
                    old.valid(), "系统定位已关闭，请打开后再试；也可以手动选城市");
            return;
        }

        final Fix cached = loadFix(a);
        if (cached.valid() && cached.fresh()) {
            /* 30 分钟内的缓存：先给结果，再后台刷新，不让用户干等 */
            emitStage(cb, 2, "先用 30 分钟内的定位结果");
            emitResult(cb, cached, ThemePack.forCity(cached.city, cached.province, cached.district),
                    true, "使用 " + cached.agoText() + " 的定位");
        } else {
            emitStage(cb, 1, "正在获取坐标…");
        }

        final LocationManager lm = (LocationManager) a.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            emitResult(cb, cached,
                    cached.valid() ? ThemePack.forCity(cached.city, cached.province, cached.district) : ThemePack.generic(),
                    cached.valid(), "系统定位服务不可用");
            return;
        }
        activeLm = lm;

        activeHandler = new Handler(Looper.getMainLooper());
        final Location[] best = new Location[]{null};
        final boolean[] settled = {false};

        final Runnable finish = new Runnable() {
            public void run() {
                if (settled[0] || tk != token) return;
                settled[0] = true;
                try {
                    if (activeListener != null) lm.removeUpdates(activeListener);
                } catch (Throwable ignored) { }
                Location got = best[0];
                if (got == null) got = bestLastKnown(lm);
                if (got == null) {
                    Fix old = cached.valid() ? cached : loadFix(a);
                    emitResult(cb, old,
                            old.valid() ? ThemePack.forCity(old.city, old.province, old.district) : ThemePack.generic(),
                            old.valid(), "没有拿到坐标，可用手动选城市");
                    return;
                }
                emitStage(cb, 2, "坐标已拿到，正在反查城市…");
                resolveCity(a, got, cached, cb, tk);
            }
        };

        activeListener = new LocationListener() {
            public void onLocationChanged(Location l) {
                if (settled[0] || l == null) return;
                if (best[0] == null || better(l, best[0])) best[0] = l;
                if (l.hasAccuracy() && l.getAccuracy() <= GOOD_ACC_M) finish.run();
            }
            public void onProviderDisabled(String p) { }
            public void onProviderEnabled(String p) { }
            public void onStatusChanged(String p, int s, Bundle b) { }
        };

        boolean any = false;
        String[] want = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER};
        for (int i = 0; i < want.length; i++) {
            try {
                if (!lm.isProviderEnabled(want[i])) continue;
                lm.requestLocationUpdates(want[i], 0L, 0f, activeListener, Looper.getMainLooper());
                any = true;
            } catch (Throwable ignored) { }
        }
        if (!any) {
            try {
                lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 0L, 0f, activeListener,
                        Looper.getMainLooper());
            } catch (Throwable ignored) { }
        }
        activeHandler.postDelayed(finish, FIX_TIMEOUT_MS);
    }

    private static boolean better(Location a, Location b) {
        if (a == null) return false;
        if (b == null) return true;
        boolean accA = a.hasAccuracy(), accB = b.hasAccuracy();
        if (accA && accB && Math.abs(a.getAccuracy() - b.getAccuracy()) > 30f) {
            return a.getAccuracy() < b.getAccuracy();
        }
        return a.getTime() > b.getTime();
    }

    private static Location bestLastKnown(LocationManager lm) {
        Location best = null;
        try {
            List<String> all = lm.getAllProviders();
            if (all == null) return null;
            for (int i = 0; i < all.size(); i++) {
                Location l;
                try { l = lm.getLastKnownLocation(all.get(i)); } catch (Throwable t) { continue; }
                if (l == null) continue;
                if (System.currentTimeMillis() - l.getTime() > 24L * 60L * 60L * 1000L) continue;
                if (best == null || better(l, best)) best = l;
            }
        } catch (Throwable ignored) { }
        return best;
    }

    private static void resolveCity(final Activity a, final Location loc, final Fix cached,
                                    final Callback cb, final int tk) {
        final double lat = loc.getLatitude();
        final double lon = loc.getLongitude();
        final String provider = loc.getProvider() == null ? "" : loc.getProvider();
        final float acc = loc.hasAccuracy() ? loc.getAccuracy() : -1f;
        new Thread(new Runnable() {
            public void run() {
                String city = "", province = "", district = "";
                boolean fromGeo = false;
                try {
                    if (Geocoder.isPresent()) {
                        Geocoder g = new Geocoder(a, Locale.CHINA);
                        List<Address> list = g.getFromLocation(lat, lon, 1);
                        if (list != null && !list.isEmpty()) {
                            Address ad = list.get(0);
                            city = trim(first(ad.getLocality(), ad.getSubAdminArea(), ""));
                            district = trim(first(ad.getSubLocality(), ad.getFeatureName(), ""));
                            province = trim(first(ad.getAdminArea(), ""));
                            if (city.length() > 0) fromGeo = true;
                        }
                    }
                } catch (Throwable ignored) { }

                /* 系统反查不可用（国产 AOSP/模拟器常见）：走离线城市库最近邻 */
                if (!fromGeo) {
                    CityGeo.City near = CityGeo.nearest(lat, lon);
                    if (near != null) {
                        city = near.name;
                        province = near.province;
                        district = "";
                    }
                }
                if (province.length() == 0) province = CityGeo.provinceOf(city);

                final String fc = city, fp = province, fd = district;
                final boolean geo = fromGeo;
                final Fix fix = new Fix();
                fix.city = fc;
                fix.province = fp;
                fix.district = fd;
                fix.lat = lat;
                fix.lon = lon;
                fix.acc = acc;
                fix.provider = provider;
                fix.source = fixSource(provider);
                fix.time = System.currentTimeMillis();

                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (tk != token) return;
                        if (fix.city.length() == 0) {
                            Fix old = cached;
                            emitResult(cb, old,
                                    old.valid() ? ThemePack.forCity(old.city, old.province, old.district) : ThemePack.generic(),
                                    old.valid(), "城市识别失败，可用手动选城市");
                            return;
                        }
                        saveFix(a, fix);
                        ThemePack p = ThemePack.forCity(fix.city, fix.province, fix.district);
                        UiTheme.apply(p);
                        emitStage(cb, 3, "已应用 " + p.title());
                        emitResult(cb, fix, p, true,
                                (geo ? "已定位 " : "已定位（离线库）") + fix.city
                                        + "，精度 " + fix.accText());
                    }
                });
            }
        }, "ab-geocode").start();
    }

    private static String fixSource(String provider) {
        if (provider == null) return "";
        if (provider.contains("gps")) return "gps";
        if (provider.contains("network")) return "network";
        if (provider.contains("passive")) return "passive";
        return provider;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String first(String... v) {
        for (int i = 0; i < v.length; i++) {
            String s = v[i];
            if (s != null && s.trim().length() > 0) return s.trim();
        }
        return "";
    }

    private static void emitStage(Callback cb, int stage, String text) {
        try { if (cb != null) cb.onStage(stage, text); } catch (Throwable ignored) { }
    }

    private static void emitResult(Callback cb, Fix f, ThemePack p, boolean located, String msg) {
        try { if (cb != null) cb.onResult(f, p, located, msg); } catch (Throwable ignored) { }
    }

    /* ---------------- 网页定位授权 ---------------- */

    /** 网页定位总开关（默认关：不主动把位置给任何网页）。 */
    public static boolean webGeoAllowed(Context c) {
        try { return sp(c).getBoolean("web_geo_on", false); } catch (Throwable t) { return false; }
    }

    public static void setWebGeoAllowed(Context c, boolean on) {
        try { sp(c).edit().putBoolean("web_geo_on", on).apply(); } catch (Throwable ignored) { }
    }

    /** true = 网页只拿到城市中心坐标，不暴露真实位置。默认开。 */
    public static boolean webGeoCityOnly(Context c) {
        try { return sp(c).getBoolean("web_geo_city", true); } catch (Throwable t) { return true; }
    }

    public static void setWebGeoCityOnly(Context c, boolean on) {
        try { sp(c).edit().putBoolean("web_geo_city", on).apply(); } catch (Throwable ignored) { }
    }

    /** 站点授权：0 未决定 / 1 允许 / 2 拒绝。 */
    public static int sitePolicy(Context c, String host) {
        if (host == null || host.length() == 0) return 0;
        try { return sp(c).getInt("site_" + host, 0); } catch (Throwable t) { return 0; }
    }

    public static void setSitePolicy(Context c, String host, int policy) {
        if (host == null || host.length() == 0) return;
        try { sp(c).edit().putInt("site_" + host, policy).apply(); } catch (Throwable ignored) { }
    }

    public static int siteGrantCount(Context c) {
        try {
            int n = 0;
            for (String k : sp(c).getAll().keySet()) if (k.startsWith("site_")) n++;
            return n;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void clearSites(Context c) {
        try {
            SharedPreferences p = sp(c);
            SharedPreferences.Editor e = p.edit();
            for (String k : new ArrayList<String>(p.getAll().keySet())) {
                if (k.startsWith("site_")) e.remove(k);
            }
            e.apply();
        } catch (Throwable ignored) { }
    }

    /** 给网页的坐标：城市中心模式返回城市坐标，否则返回真实定位。 */
    public static double[] webGeoPoint(Context c) {
        Fix f = loadFix(c);
        if (!webGeoCityOnly(c) && (f.lat != 0d || f.lon != 0d)) {
            return new double[]{f.lat, f.lon, f.acc <= 0f ? 50d : f.acc};
        }
        CityGeo.City g = CityGeo.of(f.city, f.province);
        if (g != null) return new double[]{g.lat, g.lon, 5000d};
        return new double[]{39.9042d, 116.4074d, 5000d};
    }

    /** 兼容旧调用的城市清单（由离线城市库生成）。 */
    public static String[][] cityOptions() {
        return CityGeo.optionRows();
    }

    /** 4.18~4.20 只存了 local_city / local_province，这里一次性迁到完整定位记录。 */
    public static void migrate(Context c) {
        try {
            Fix f = loadFix(c);
            if (f.valid()) return;
            SharedPreferences old = c.getSharedPreferences("ab_ui", 0);
            String city = old.getString("local_city", "");
            if (city == null || city.trim().length() == 0) return;
            String province = old.getString("local_province", "");
            Fix nf = new Fix();
            nf.city = city.trim();
            nf.province = province == null ? "" : province.trim();
            if (nf.province.length() == 0) nf.province = CityGeo.provinceOf(nf.city);
            nf.source = "manual";
            nf.time = System.currentTimeMillis();
            CityGeo.City g = CityGeo.of(nf.city, nf.province);
            if (g != null) { nf.lat = g.lat; nf.lon = g.lon; nf.provider = "city"; }
            saveFix(c, nf);
            old.edit().remove("local_city").remove("local_province").apply();
        } catch (Throwable ignored) { }
    }
}
