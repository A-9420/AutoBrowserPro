package com.vmb.auto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * 原版 3.4.1 的 RunScriptService 对应实现：
 * 脚本运行期间把进程提升为前台服务，锁屏/切后台时不被系统随手回收。
 * 只做保活与进度提示，脚本本身仍在 MainActivity 的每窗 RunCtx 里执行。
 */
public class KeepAliveService extends Service {

    private static final String CH = "ab_run";
    private static final int NID = 1002;

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationChannel c = new NotificationChannel(CH, "脚本运行", NotificationManager.IMPORTANCE_LOW);
                c.setDescription("脚本执行期间保持运行，结束后自动消失");
                nm.createNotificationChannel(c);
            }
        } catch (Throwable ignored) { }
    }

    @Override
    public int onStartCommand(Intent it, int flags, int startId) {
        String text = it == null ? "" : it.getStringExtra("text");
        if (text == null || text.length() == 0) text = "脚本正在运行";
        try {
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CH) : new Notification.Builder(this);
            b.setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("自动浏览器 Pro")
                    .setContentText(text)
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true);
            startForeground(NID, b.build());
        } catch (Throwable ignored) { }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        try { stopForeground(true); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
