package com.vmb.auto.ui;

import java.util.Locale;

/**
 * 4.21.0 城市主题包（定位完整版）。
 *
 * 只描述颜色、纹样族和地名，不包含任何实时坐标。
 * 4.21 起：
 * - 纹样族从 8 个扩到 15 个，覆盖全部省级行政区；
 * - 支持区县名（district），标题可显示「市 · 区 · 纹样」；
 * - 同一纹样族内的不同城市按城市名做确定性微调，避免所有江南城市一个色。
 */
public final class ThemePack {
    public final String id;
    public final String city;
    public final String province;
    public final String district;
    public final String family;
    public final String motif;

    public final int bgTop, bgMid, bgBottom;
    public final int glow1, glow2;
    public final int surface, surface2, card, cardSoft;
    public final int stroke, strokeSoft;
    public final int text, textDim, textFaint;
    public final int accent, accent2;
    public final int success, warn, danger, onAccent;

    private ThemePack(String id, String city, String province, String district, String family, String motif,
                      int bgTop, int bgMid, int bgBottom, int glow1, int glow2,
                      int surface, int surface2, int card, int cardSoft,
                      int stroke, int strokeSoft,
                      int text, int textDim, int textFaint,
                      int accent, int accent2,
                      int success, int warn, int danger, int onAccent) {
        this.id = id;
        this.city = city == null ? "" : city;
        this.province = province == null ? "" : province;
        this.district = district == null ? "" : district;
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
        if (district.length() > 0 && !district.equals(city) && !district.equals(province)) {
            return city + " · " + district + " · " + motif;
        }
        return city + " · " + motif;
    }

    /** 城市铭牌：省 · 市 · 区，用于页面副标题。 */
    public String area() {
        StringBuilder sb = new StringBuilder();
        if (province.length() > 0) sb.append(province);
        if (city.length() > 0 && !city.equals(province)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(city);
        }
        if (district.length() > 0 && !district.equals(city) && !district.equals(province)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(district);
        }
        return sb.length() == 0 ? "未设置位置" : sb.toString();
    }

    public boolean located() {
        return city.length() > 0;
    }

    public static ThemePack generic() {
        return new ThemePack("generic", "", "", "", "generic", "山河云纹",
                0xFF05070D, 0xFF0A1020, 0xFF111A2E,
                0x334E7DFF, 0x267A4DFF,
                0xF21A2230, 0xE6161F2B, 0xF21C2534, 0xCC161E2A,
                0x55FFFFFF, 0x22FFFFFF,
                0xFFF1F5FB, 0xFFAEBBCE, 0xFF6F7E94,
                0xFF7B92FF, 0xFF66E0FF,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, 0xFF0B1020);
    }

    /** 重庆 · 山城雾都 */
    public static ThemePack chongqing() {
        return build("cq", "mountain", "山城雾都",
                0xFF05060A, 0xFF0A101C, 0xFF111B2A,
                0x33FF7A59, 0x2E5AD8FF,
                0xF21C1E25, 0xE6151920, 0xF2202430, 0xCC151A22,
                0x55FFD9B0, 0x22FFFFFF,
                0xFFF8F3EA, 0xFFC9B9A6, 0xFF83766B,
                0xFFFFB86B, 0xFF6FD6FF);
    }

    /** 江南 · 水乡 */
    public static ThemePack jiangnan() {
        return build("jn", "water", "江南水乡",
                0xFF05090B, 0xFF081514, 0xFF0C2221,
                0x335EEAD0, 0x2E6C8CFF,
                0xF2182524, 0xE6132020, 0xF21B2A29, 0xCC131F1F,
                0x55D8FFF0, 0x22FFFFFF,
                0xFFF0FAF6, 0xFFB5CCC4, 0xFF6F8B84,
                0xFF7FE3C0, 0xFF8FB7FF);
    }

    /** 京城 · 皇城 */
    public static ThemePack capital() {
        return build("cap", "palace", "京城皇城",
                0xFF080506, 0xFF160B0C, 0xFF24100F,
                0x33FF6B5A, 0x2EFFC46B,
                0xF2281B1A, 0xE61F1414, 0xF22A1D1C, 0xCC1F1413,
                0x55FFE1C2, 0x22FFFFFF,
                0xFFFFF5EC, 0xFFD4B9A6, 0xFF8D7466,
                0xFFFF8A7A, 0xFFFFD27A);
    }

    /** 海派 · 天际 */
    public static ThemePack coast() {
        return build("coast", "skyline", "海派天际",
                0xFF050610, 0xFF0B0D1E, 0xFF141633,
                0x33A78BFA, 0x2E5EE7FF,
                0xF21B1C30, 0xE6151727, 0xF21E2038, 0xCC151726,
                0x55D9D6FF, 0x22FFFFFF,
                0xFFF4F2FF, 0xFFC2BFD9, 0xFF7C7898,
                0xFFA78BFA, 0xFF5EE7FF);
    }

    /** 岭南 · 骑楼 */
    public static ThemePack lingnan() {
        return build("ln", "arcade", "岭南骑楼",
                0xFF050907, 0xFF0A1610, 0xFF12251A,
                0x338FE3A0, 0x2EFFC46B,
                0xF2182620, 0xE613211B, 0xF21B2C24, 0xCC13211A,
                0x55D9FFE6, 0x22FFFFFF,
                0xFFF1FAF2, 0xFFB6D2BA, 0xFF6F8D75,
                0xFF8FE3A0, 0xFFFFC46B);
    }

    /** 高原 · 雪山 */
    public static ThemePack plateau() {
        return build("plateau", "snow", "高原雪山",
                0xFF05070E, 0xFF0A1222, 0xFF101E36,
                0x337FE0FF, 0x2EFFD98A,
                0xF2182232, 0xE6131C2A, 0xF21C2638, 0xCC141D2B,
                0x55D8F4FF, 0x22FFFFFF,
                0xFFF2F8FF, 0xFFB8C6D8, 0xFF718094,
                0xFF7FE0FF, 0xFFFFD98A);
    }

    /** 海岛 · 椰风 */
    public static ThemePack island() {
        return build("island", "palm", "海岛椰风",
                0xFF04100F, 0xFF07201E, 0xFF0B302C,
                0x335FE3D0, 0x2EFF9E8A,
                0xF2152825, 0xE611221F, 0xF2192B28, 0xCC11221F,
                0x55D8FFF6, 0x22FFFFFF,
                0xFFF0FFFB, 0xFFB4D8D0, 0xFF6C918A,
                0xFF5FE3D0, 0xFFFF9E8A);
    }

    /** 大漠 · 边关 */
    public static ThemePack desert() {
        return build("desert", "dune", "大漠边关",
                0xFF0A0705, 0xFF19100A, 0xFF2A1A0F,
                0x33FFC46B, 0x2EFF8A5B,
                0xF2281E16, 0xE61E1711, 0xF22B2118, 0xCC1F1812,
                0x55FFE7C4, 0x22FFFFFF,
                0xFFFFF8EE, 0xFFD8C0A6, 0xFF8E7760,
                0xFFFFC46B, 0xFFFF8A5B);
    }

    /** 巴蜀 · 烟火 */
    public static ThemePack bashu() {
        return build("bs", "lantern", "巴蜀烟火",
                0xFF07060A, 0xFF120C12, 0xFF1D1219,
                0x33FF6B8A, 0x2EFFB35C,
                0xF2201A22, 0xE6181319, 0xF2231D26, 0xCC18131A,
                0x55FFD2C2, 0x22FFFFFF,
                0xFFFBF3F2, 0xFFD2BAB8, 0xFF8C7674,
                0xFFFF6B8A, 0xFFFFB35C);
    }

    /** 湘楚 · 江湖 */
    public static ThemePack xiangchu() {
        return build("xc", "river", "湘楚江湖",
                0xFF05080A, 0xFF081318, 0xFF0D2029,
                0x3358C8FF, 0x2EE8C56B,
                0xF2172229, 0xE6111B21, 0xF21B262E, 0xCC121C22,
                0x55CFEBFF, 0x22FFFFFF,
                0xFFF0F7FA, 0xFFB2C6CE, 0xFF6C828C,
                0xFF58C8FF, 0xFFE8C56B);
    }

    /** 关东 · 雪原 */
    public static ThemePack guandong() {
        return build("gd", "frost", "关东雪原",
                0xFF05070C, 0xFF0A1120, 0xFF121C30,
                0x33B9D8FF, 0x2E7FE0FF,
                0xF21A2130, 0xE6141A26, 0xF21D2435, 0xCC141A26,
                0x55E4EEFF, 0x22FFFFFF,
                0xFFF6FAFF, 0xFFBAC8DC, 0xFF74839A,
                0xFFB9D8FF, 0xFF7FE0FF);
    }

    /** 齐鲁 · 海岱 */
    public static ThemePack qilu() {
        return build("ql", "terrace", "齐鲁海岱",
                0xFF05080A, 0xFF0A1215, 0xFF101E20,
                0x33FFCF7A, 0x2E62E6C8,
                0xF2182124, 0xE6131B1E, 0xF21C2629, 0xCC131B1E,
                0x55FFEBC9, 0x22FFFFFF,
                0xFFF7F8F0, 0xFFC6CBB6, 0xFF7C8270,
                0xFFFFCF7A, 0xFF62E6C8);
    }

    /** 草原 · 长风 */
    public static ThemePack grassland() {
        return build("gl", "steppe", "草原长风",
                0xFF040A07, 0xFF08160F, 0xFF0D2418,
                0x33A8E063, 0x2E6FD6FF,
                0xF216241B, 0xE6111F17, 0xF21A2A20, 0xCC111F17,
                0x55DDFFD2, 0x22FFFFFF,
                0xFFF2FBF1, 0xFFB6D4B6, 0xFF6E8F70,
                0xFFA8E063, 0xFF6FD6FF);
    }

    /** 徽州 · 黛瓦 */
    public static ThemePack huizhou() {
        return build("hz", "tile", "徽州黛瓦",
                0xFF06080A, 0xFF0D1116, 0xFF161C23,
                0x33D8E3F0, 0x2EBFA46B,
                0xF21B2028, 0xE6151A21, 0xF21F252E, 0xCC151A21,
                0x55E8EFF8, 0x22FFFFFF,
                0xFFF7F9FC, 0xFFBFC8D4, 0xFF7A838F,
                0xFFD8E3F0, 0xFFBFA46B);
    }

    /** 中原 · 厚土 */
    public static ThemePack zhongyuan() {
        return build("zy", "loess", "中原厚土",
                0xFF090705, 0xFF14100A, 0xFF20170F,
                0x33E8A55C, 0x2ED98F6B,
                0xF2221B14, 0xE61B150F, 0xF2261E16, 0xCC1B150F,
                0x55FFE2C0, 0x22FFFFFF,
                0xFFFBF6EE, 0xFFD3C2AB, 0xFF8B7C68,
                0xFFE8A55C, 0xFFD98F6B);
    }

    private static ThemePack build(String id, String family, String motif,
                                   int bgTop, int bgMid, int bgBottom, int glow1, int glow2,
                                   int surface, int surface2, int card, int cardSoft,
                                   int stroke, int strokeSoft,
                                   int text, int textDim, int textFaint,
                                   int accent, int accent2) {
        return new ThemePack(id, "", "", "", family, motif,
                bgTop, bgMid, bgBottom, glow1, glow2,
                surface, surface2, card, cardSoft, stroke, strokeSoft,
                text, textDim, textFaint, accent, accent2,
                0xFF63E6BE, 0xFFFFD166, 0xFFFF7B87, onAccentFor(accent));
    }

    /** 主按钮文字色：按主色亮度自动取深/浅，避免浅色主题上白字看不清。 */
    private static int onAccentFor(int accent) {
        return luma(accent) > 168 ? 0xFF0B1020 : 0xFFF7FAFF;
    }

    private static int luma(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    public static ThemePack forCity(String city, String province) {
        return forCity(city, province, "");
    }

    public static ThemePack forCity(String city, String province, String district) {
        String c = norm(city);
        String p = norm(province);
        ThemePack base = familyOf(c, p);
        return withDetail(base, city, province, district);
    }

    private static ThemePack familyOf(String c, String p) {
        /* 1) 城市级特例 */
        if (containsAny(c, "重庆")) return chongqing();
        if (containsAny(c, "北京")) return capital();
        if (containsAny(c, "天津", "上海")) return coast();
        if (containsAny(c, "香港", "澳门")) return lingnan();
        if (containsAny(c, "台北", "高雄", "台中", "台南", "三亚", "三沙", "儋州")) return island();
        if (containsAny(c, "敦煌", "嘉峪关", "酒泉")) return desert();
        if (containsAny(c, "拉萨", "日喀则", "林芝", "丽江", "大理", "香格里拉")) return plateau();
        if (containsAny(c, "苏州", "杭州", "绍兴", "嘉兴", "湖州", "扬州", "无锡", "镇江", "常州")) return jiangnan();
        if (containsAny(c, "黄山", "宣城", "婺源")) return huizhou();
        if (containsAny(c, "西安", "洛阳", "开封", "大同", "平遥", "郑州")) return zhongyuan();
        if (containsAny(c, "成都", "乐山", "绵阳", "自贡")) return bashu();
        if (containsAny(c, "武汉", "长沙", "南昌", "岳阳", "张家界")) return xiangchu();
        if (containsAny(c, "哈尔滨", "长春", "沈阳", "大连", "延边")) return guandong();
        if (containsAny(c, "青岛", "济南", "烟台", "威海", "泰安", "曲阜")) return qilu();
        if (containsAny(c, "呼和浩特", "呼伦贝尔", "锡林郭勒", "鄂尔多斯")) return grassland();
        if (containsAny(c, "广州", "深圳", "厦门", "福州", "海口", "南宁", "桂林", "珠海")) return lingnan();

        /* 2) 省级兜底：全部省级行政区都有归属 */
        if (containsAny(p, "重庆")) return chongqing();
        if (containsAny(p, "北京")) return capital();
        if (containsAny(p, "天津", "上海")) return coast();
        if (containsAny(p, "河北")) return capital();
        if (containsAny(p, "山西", "陕西", "河南")) return zhongyuan();
        if (containsAny(p, "江苏", "浙江")) return jiangnan();
        if (containsAny(p, "安徽")) return huizhou();
        if (containsAny(p, "山东")) return qilu();
        if (containsAny(p, "湖北", "湖南", "江西")) return xiangchu();
        if (containsAny(p, "广东", "广西", "福建", "香港", "澳门")) return lingnan();
        if (containsAny(p, "海南")) return island();
        if (containsAny(p, "四川")) return bashu();
        if (containsAny(p, "云南", "贵州", "西藏", "青海")) return plateau();
        if (containsAny(p, "甘肃", "宁夏", "新疆")) return desert();
        if (containsAny(p, "内蒙古")) return grassland();
        if (containsAny(p, "辽宁", "吉林", "黑龙江")) return guandong();
        if (containsAny(p, "台湾")) return island();

        if (c.length() == 0 && p.length() == 0) return generic();
        return generic();
    }

    /** 同一族内的城市按名字做确定性色调微调：同城颜色稳定，不同城互有区别。 */
    private static ThemePack withDetail(ThemePack base, String city, String province, String district) {
        String c = city == null ? "" : city.trim();
        String p = province == null ? "" : province.trim();
        String d = district == null ? "" : district.trim();
        if (c.length() == 0 && p.length() == 0) return base;
        int seed = (c + "|" + p + "|" + d).hashCode();
        boolean tuned = c.length() > 0 && !"generic".equals(base.id);
        int shift = tuned ? 10 : 0;
        return new ThemePack(base.id, c, p, d, base.family, base.motif,
                shiftColor(base.bgTop, seed, 1, shift),
                shiftColor(base.bgMid, seed, 2, shift),
                shiftColor(base.bgBottom, seed, 3, shift),
                base.glow1, base.glow2,
                base.surface, base.surface2, base.card, base.cardSoft,
                base.stroke, base.strokeSoft,
                base.text, base.textDim, base.textFaint,
                shiftColor(base.accent, seed, 7, shift),
                shiftColor(base.accent2, seed, 8, shift),
                base.success, base.warn, base.danger, base.onAccent);
    }

    /** 确定性微调：alpha 位不动。 */
    private static int shiftColor(int color, int seed, int salt, int amount) {
        if (amount <= 0) return color;
        int a = (color >>> 24) & 0xFF;
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        int h = mix(seed + salt * 131);
        int dr = ((h & 0xFF) % (amount * 2 + 1)) - amount;
        int dg = (((h >> 8) & 0xFF) % (amount * 2 + 1)) - amount;
        int db = (((h >> 16) & 0xFF) % (amount * 2 + 1)) - amount;
        return (a << 24) | (clamp(r + dr) << 16) | (clamp(g + dg) << 8) | clamp(b + db);
    }

    private static int mix(int x) {
        x ^= (x >>> 16);
        x *= 0x7feb352d;
        x ^= (x >>> 15);
        x *= 0x846ca68b;
        x ^= (x >>> 16);
        return x;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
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
        if (id.equals("bs")) return bashu();
        if (id.equals("xc")) return xiangchu();
        if (id.equals("gd")) return guandong();
        if (id.equals("ql")) return qilu();
        if (id.equals("gl")) return grassland();
        if (id.equals("hz")) return huizhou();
        if (id.equals("zy")) return zhongyuan();
        return generic();
    }

    /** 族名（中文），给定位页展示用。 */
    public static String familyName(String family) {
        if (family == null) return "通用";
        if (family.equals("mountain")) return "山城";
        if (family.equals("water")) return "水乡";
        if (family.equals("palace")) return "皇城";
        if (family.equals("skyline")) return "天际";
        if (family.equals("arcade")) return "骑楼";
        if (family.equals("snow")) return "雪山";
        if (family.equals("palm")) return "椰风";
        if (family.equals("dune")) return "大漠";
        if (family.equals("lantern")) return "烟火";
        if (family.equals("river")) return "江湖";
        if (family.equals("frost")) return "雪原";
        if (family.equals("terrace")) return "海岱";
        if (family.equals("steppe")) return "草原";
        if (family.equals("tile")) return "黛瓦";
        if (family.equals("loess")) return "厚土";
        return "通用";
    }

    public static int familyCount() {
        return 15;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String s, String... keys) {
        if (s.length() == 0) return false;
        for (int i = 0; i < keys.length; i++) {
            if (s.contains(keys[i].toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
