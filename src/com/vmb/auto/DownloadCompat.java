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
                return dm.enqueue(r);
            } catch (RuntimeException e) {
                last = e;
            }
        }
        if (last != null) throw last;
        throw new IllegalStateException("下载任务创建失败");
    }
}
