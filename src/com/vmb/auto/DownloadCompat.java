package com.vmb.auto;

import android.app.DownloadManager;
import android.content.Context;

/**
 * 4.14.94：系统下载通知兼容层。
 * 部分 ROM 对 VISIBILITY_HIDDEN / VISIBILITY_VISIBLE_NOTIFY_COMPLETED 会直接抛
 * "Invalid value for visibility: 2" 或类似 IllegalArgumentException。
 * 这里每次都重建 Request，先按“完成时通知”，失败再退回最保守的 VISIBILITY_VISIBLE，
 * 不允许因为通知可见性把整个下载任务判死。
 */
public final class DownloadCompat {

    public interface RequestFactory {
        DownloadManager.Request build();
    }

    private DownloadCompat() { }

    public static long enqueue(Context ctx, RequestFactory factory) throws Exception {
        if (ctx == null || factory == null) throw new IllegalArgumentException("ctx / factory null");
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) throw new IllegalStateException("系统下载服务不可用");
        RuntimeException last = null;
        int[] levels = new int[] {
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                DownloadManager.Request.VISIBILITY_VISIBLE
        };
        for (int i = 0; i < levels.length; i++) {
            try {
                DownloadManager.Request r = factory.build();
                r.setNotificationVisibility(levels[i]);
                /* 部分 ROM 在 API 29+ 仍会校验这个旧开关；失败不影响任务，忽略即可 */
                try { r.setVisibleInDownloadsUi(true); } catch (Throwable ignored) { }
                return dm.enqueue(r);
            } catch (RuntimeException e) {
                /* 只对“通知可见性”类的异常回退。URL/目录/权限错误回退也没用，
                   直接抛出，避免同一个坏请求被重复提交两次。 */
                if (!isVisibilityIssue(e)) throw e;
                last = e;
            }
        }
        if (last != null) throw last;
        throw new IllegalStateException("下载任务创建失败");
    }

    private static boolean isVisibilityIssue(RuntimeException e) {
        Throwable t = e;
        for (int i = 0; t != null && i < 5; i++) {
            String m = t.getMessage();
            if (m != null) {
                String low = m.toLowerCase();
                if (low.contains("visibility") || low.contains("invalid value for visibility")) return true;
            }
            t = t.getCause();
        }
        return false;
    }
}
