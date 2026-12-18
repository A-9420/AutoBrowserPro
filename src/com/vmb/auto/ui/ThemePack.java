package com.vmb.auto.ui;

import java.util.Locale;

/**
 * 4.18.0 城市主题包。
 * 只描述颜色、纹样族和城市名，不包含任何坐标。
 */
public final class ThemePack {
    public final String id;
    public final String city;
    public final String province;
    public final String family;
    public final String motif;

    public final int bgTop, bgMid, bgBottom;
    public final int glow1, glow2;
    public final int surface, surface2, card, cardSoft;
    public final int stroke, strokeSoft;
    public final int text, textDim, textFaint;
    public final int accent, accent2;
    public final int success, warn, danger, onAccent;

    private ThemePack(String id, String city, String province, String family, String motif,
                      int bgTop, int bgMid, int bgBottom, int glow1, int glow2,
                      int surface, int surface2, int card, int cardSoft,
                      int stroke, int strokeSoft,
                      int text, int textDim, int textFaint,
                      int accent, int accent2,
                      int success, int warn, int danger, int onAccent) {
        this.id = id;
        this.city = city == null ? "" : city;
        this.province = province == null ? "" : province;
        this.family = family;
        this.motif = motif;
        this.bgTop = bgTop;
        this.bgMid = bgMid;
        this.bgBottom = bgBottom;
        this.glow1 = glow1;
        this.glow2 = glow2;
        this.surface = surface;
        this.surface2 = surface2;
        this.card = card;
        this.cardSoft = cardSoft;
        this.stroke = stroke;
        this.strokeSoft = strokeSoft;
        this.text = text;
        this.textDim = textDim;
        this.textFaint = textFaint;
        this.accent = accent;
        this.accent2 = accent2;
        this.success = success;
        this.warn = warn;
        this.danger = danger;
        this.onAccent = onAccent;
    }

    public String title() {
        if (city.length() == 0) return "山河云纹";
        return city + " · " + motif;
    }

    public boolean located() {
        return city.length() > 0;
    }

    public static ThemePack generic() {
        return new ThemePack("generic", "", "", "generic", "山河云纹",
                0xFF05070D, 0xFF0A1020, 0xFF111A2E,
                0x334E7DFF, 0x267A4DFF,
                0xF21A2230, 0xE6161F2B, 0xF21C2534, 0xCC161E2A,
                0x55FFFFFF, 0x22FFFFFF,
                0xFFF1F5FB, 0xFFAEBBCE, 0xFF6F7E94,
                0xFF7B92FF, 0xFF66E0FF,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF0B1020);
    }

    public static ThemePack chongqing() {
        return new ThemePack("cq", "重庆", "重庆", "mountain", "山城雾都",
                0xFF05060A, 0xFF0A101C, 0xFF111B2A,
                0x33FF7A59, 0x2E5AD8FF,
                0xF21C1E25, 0xE6151920, 0xF2202430, 0xCC151A22,
                0x55FFD9B0, 0x22FFFFFF,
                0xFFF8F3EA, 0xFFC9B9A6, 0xFF83766B,
                0xFFFFB86B, 0xFF6FD6FF,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF6B81, 0xFF1B140C);
    }

    public static ThemePack jiangnan() {
        return new ThemePack("jn", "江南", "江南", "water", "江南水乡",
                0xFF05090B, 0xFF081514, 0xFF0C2221,
                0x335EEAD0, 0x2E6C8CFF,
                0xF2182524, 0xE6132020, 0xF21B2A29, 0xCC131F1F,
                0x55D8FFF0, 0x22FFFFFF,
                0xFFF0FAF6, 0xFFB5CCC4, 0xFF6F8B84,
                0xFF7FE3C0, 0xFF8FB7FF,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF07120F);
    }

    public static ThemePack capital() {
        return new ThemePack("cap", "京城", "北京", "palace", "京城皇城",
                0xFF080506, 0xFF160B0C, 0xFF24100F,
                0x33FF6B5A, 0x2EFFC46B,
                0xF2281B1A, 0xE61F1414, 0xF22A1D1C, 0xCC1F1413,
                0x55FFE1C2, 0x22FFFFFF,
                0xFFFFF5EC, 0xFFD4B9A6, 0xFF8D7466,
                0xFFFF8A7A, 0xFFFFD27A,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF6B81, 0xFF21100D);
    }

    public static ThemePack coast() {
        return new ThemePack("coast", "海派", "上海", "skyline", "海派天际",
                0xFF050610, 0xFF0B0D1E, 0xFF141633,
                0x33A78BFA, 0x2E5EE7FF,
                0xF21B1C30, 0xE6151727, 0xF21E2038, 0xCC151726,
                0x55D9D6FF, 0x22FFFFFF,
                0xFFF4F2FF, 0xFFC2BFD9, 0xFF7C7898,
                0xFFA78BFA, 0xFF5EE7FF,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF0D0B1B);
    }

    public static ThemePack lingnan() {
        return new ThemePack("ln", "岭南", "广州", "arcade", "岭南骑楼",
                0xFF050907, 0xFF0A1610, 0xFF12251A,
                0x338FE3A0, 0x2EFFC46B,
                0xF2182620, 0xE613211B, 0xF21B2C24, 0xCC13211A,
                0x55D9FFE6, 0x22FFFFFF,
                0xFFF1FAF2, 0xFFB6D2BA, 0xFF6F8D75,
                0xFF8FE3A0, 0xFFFFC46B,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF0A1710);
    }

    public static ThemePack plateau() {
        return new ThemePack("plateau", "高原", "拉萨", "snow", "高原雪山",
                0xFF05070E, 0xFF0A1222, 0xFF101E36,
                0x337FE0FF, 0x2EFFD98A,
                0xF2182232, 0xE6131C2A, 0xF21C2638, 0xCC141D2B,
                0x55D8F4FF, 0x22FFFFFF,
                0xFFF2F8FF, 0xFFB8C6D8, 0xFF718094,
                0xFF7FE0FF, 0xFFFFD98A,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF0B1424);
    }

    public static ThemePack island() {
        return new ThemePack("island", "海岛", "三亚", "palm", "海岛椰风",
                0xFF04100F, 0xFF07201E, 0xFF0B302C,
                0x335FE3D0, 0x2EFF9E8A,
                0xF2152825, 0xE611221F, 0xF2192B28, 0xCC11221F,
                0x55D8FFF6, 0x22FFFFFF,
                0xFFF0FFFB, 0xFFB4D8D0, 0xFF6C918A,
                0xFF5FE3D0, 0xFFFF9E8A,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF06211D);
    }

    public static ThemePack desert() {
        return new ThemePack("desert", "大漠", "敦煌", "dune", "大漠边关",
                0xFF0A0705, 0xFF19100A, 0xFF2A1A0F,
                0x33FFC46B, 0x2EFF8A5B,
                0xF2281E16, 0xE61E1711, 0xF22B2118, 0xCC1F1812,
                0x55FFE7C4, 0x22FFFFFF,
                0xFFFFF8EE, 0xFFD8C0A6, 0xFF8E7760,
                0xFFFFC46B, 0xFFFF8A5B,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF24170D);
    }

    /** 城市/省份 -> 纹样族，未收录城市回退通用主题 */
    public static ThemePack forCity(String city, String province) {
        String c = norm(city);
        String p = norm(province);
        if (c.contains("重庆") || p.contains("重庆")) return chongqing();
        if (containsAny(c, "苏州", "杭州", "无锡", "绍兴", "嘉兴", "湖州", "扬州", "南京")
                || containsAny(p, "江苏", "浙江")) return withCity(jiangnan(), city, province);
        if (containsAny(c, "北京", "西安", "洛阳", "开封", "郑州", "太原", "大同")
                || containsAny(p, "北京", "陕西", "河南", "山西")) return withCity(capital(), city, province);
        if (containsAny(c, "上海", "深圳", "天津", "青岛", "大连")
                || containsAny(p, "上海", "天津")) return withCity(coast(), city, province);
        if (containsAny(c, "广州", "厦门", "海口", "北海", "珠海", "佛山", "东莞")
                || containsAny(p, "广东", "福建", "海南", "广西")) return withCity(lingnan(), city, province);
        if (containsAny(c, "拉萨", "昆明", "大理", "丽江", "西宁", "贵阳")
                || containsAny(p, "西藏", "云南", "青海", "贵州")) return withCity(plateau(), city, province);
        if (containsAny(c, "三亚", "舟山", "威海", "烟台")
                || containsAny(p, "海南")) return withCity(island(), city, province);
        if (containsAny(c, "敦煌", "兰州", "银川", "乌鲁木齐", "呼和浩特")
                || containsAny(p, "甘肃", "宁夏", "新疆", "内蒙古")) return withCity(desert(), city, province);
        if (c.length() == 0 && p.length() == 0) return generic();
        return new ThemePack("city_" + Integer.toHexString((c + p).hashCode()),
                city == null ? "" : city.trim(), province == null ? "" : province.trim(),
                "generic", "山河云纹",
                generic().bgTop, generic().bgMid, generic().bgBottom,
                generic().glow1, generic().glow2,
                generic().surface, generic().surface2, generic().card, generic().cardSoft,
                generic().stroke, generic().strokeSoft,
                generic().text, generic().textDim, generic().textFaint,
                generic().accent, generic().accent2,
                generic().success, generic().warn, generic().danger, generic().onAccent);
    }

    public static ThemePack forId(String id) {
        if (id == null) return generic();
        if (id.equals("cq")) return chongqing();
        if (id.equals("jn")) return jiangnan();
        if (id.equals("cap")) return capital();
        if (id.equals("coast")) return coast();
        if (id.equals("ln")) return lingnan();
        if (id.equals("plateau")) return plateau();
        if (id.equals("island")) return island();
        if (id.equals("desert")) return desert();
        return generic();
    }

    private static ThemePack withCity(ThemePack base, String city, String province) {
        String c = city == null ? "" : city.trim();
        String p = province == null ? "" : province.trim();
        return new ThemePack(base.id, c, p, base.family, base.motif,
                base.bgTop, base.bgMid, base.bgBottom, base.glow1, base.glow2,
                base.surface, base.surface2, base.card, base.cardSoft,
                base.stroke, base.strokeSoft, base.text, base.textDim, base.textFaint,
                base.accent, base.accent2, base.success, base.warn, base.danger, base.onAccent);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String s, String... keys) {
        if (s.length() == 0) return false;
        for (String k : keys) if (s.contains(k.toLowerCase(Locale.ROOT))) return true;
        return false;
    }
}
