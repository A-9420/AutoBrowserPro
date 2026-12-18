package com.vmb.auto.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.DisplayMetrics;

/** 全局主题入口：所有 UI 只从这里取颜色和尺寸 */
public final class UiTheme {
    private static ThemePack pack = ThemePack.generic();
    private static float density = 3f;
    private static int widthPx = 1080;

    private UiTheme() { }

    public static void init(Context c) {
        if (c == null) return;
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            density = dm.density <= 0 ? 3f : dm.density;
            widthPx = dm.widthPixels;
            SharedPreferences sp = c.getSharedPreferences("ab_ui", 0);
            String city = sp.getString("local_city", "");
            String province = sp.getString("local_province", "");
            if (city.length() > 0) pack = ThemePack.forCity(city, province);
        } catch (Throwable ignored) { }
    }

    public static void apply(ThemePack p) {
        if (p != null) pack = p;
    }

    public static ThemePack pack() { return pack; }

    public static float density() { return density; }
    public static int widthPx() { return widthPx; }
    public static int dp(float v) { return (int) (v * density + 0.5f); }
    public static int dp(Context c, float v) {
        if (c == null) return dp(v);
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static int blend(int base, int over, float ratio) {
        int a = Color.alpha(base);
        int r = (int) (Color.red(base) + (Color.red(over) - Color.red(base)) * ratio);
        int g = (int) (Color.green(base) + (Color.green(over) - Color.green(base)) * ratio);
        int b = (int) (Color.blue(base) + (Color.blue(over) - Color.blue(base)) * ratio);
        return Color.argb(a, clamp(r), clamp(g), clamp(b));
    }

    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int darken(int color, float ratio) {
        int a = Color.alpha(color);
        int r = (int) (Color.red(color) * (1f - ratio));
        int g = (int) (Color.green(color) * (1f - ratio));
        int b = (int) (Color.blue(color) * (1f - ratio));
        return Color.argb(a, clamp(r), clamp(g), clamp(b));
    }

    /** 把旧页面里写死的深色/白色/蓝色映射到当前主题，保持红绿黄等状态色不变 */
    public static int map(int color) {
        int a = Color.alpha(color);
        if (a == 0) return color;
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        if (r < 0x46 && g < 0x46 && b < 0x50) {
            return a >= 0xE0 ? pack.surface : alpha(pack.card, a);
        }
        if (r > 0xDC && g > 0xDC && b > 0xDC) {
            return a >= 0xE0 ? pack.text : alpha(pack.text, a);
        }
        if (b > r + 0x18 && b > g + 0x08 && r < 0xA0) {
            return alpha(pack.accent, a);
        }
        return color;
    }

    public static int mapStroke(int color) {
        int a = Color.alpha(color);
        if (a == 0) return color;
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        if (r > 0x60 && g > 0x60 && b > 0x60 && Math.abs(r - g) < 0x30 && Math.abs(g - b) < 0x40) {
            return alpha(pack.text, Math.min(a, 0x66));
        }
        return map(color);
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
}
