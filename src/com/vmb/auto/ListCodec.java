package com.vmb.auto;

import java.util.ArrayList;
import java.util.List;

/**
 * 书签/历史/自定义列表的落盘编码。
 *
 * 旧实现直接拼接“标题|网址|时间”，网页标题一旦带竖线或换行，就会把一条记录
 * 拆成两条，甚至把网址顶到标题位。这里统一做字段净化，并用 split(..., 3)
 * 保留旧文件的兼容读取。
 */
public final class ListCodec {

    private ListCodec() { }

    /** 去掉换行，竖线换成全角，避免破坏一行三列的结构 */
    public static String clean(String s) {
        if (s == null) return "";
        return s.replace('\r', ' ').replace('\n', ' ').replace('|', '｜').trim();
    }

    public static ArrayList<String[]> parse(String raw) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        if (raw == null || raw.length() == 0) return out;
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) continue;
            String[] p = line.split("\\|", 3);
            if (p.length >= 2) {
                out.add(new String[] { clean(p[0]), clean(p[1]), p.length > 2 ? clean(p[2]) : "" });
            } else {
                String one = clean(line);
                out.add(new String[] { one, one, "" });
            }
        }
        return out;
    }

    public static String join(List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        if (list == null) return "";
        for (String[] a : list) {
            if (a == null) continue;
            sb.append(clean(a.length > 0 ? a[0] : ""))
                    .append('|')
                    .append(clean(a.length > 1 ? a[1] : ""))
                    .append('|')
                    .append(clean(a.length > 2 ? a[2] : ""))
                    .append('\n');
        }
        return sb.toString();
    }
}
