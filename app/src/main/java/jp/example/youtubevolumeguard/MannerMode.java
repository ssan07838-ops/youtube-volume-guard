package jp.example.youtubevolumeguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.service.quicksettings.TileService;
import android.util.Log;

/**
 * ボタン1つで「完全サイレント」にするマナーモード。
 * Android の「サイレントモード（おやすみモード）」の“完全サイレント”を使うため、
 * 着信・アラーム・LINE通話・通知・メディアなど全ての音とバイブが止まる。
 * あわせて、通知で画面が点く・光る・ポップアップする、を止める。
 */
public final class MannerMode {

    private static final String TAG = "YTVolumeGuard";
    private static final String CHANNEL_ID = "manner_mode";
    private static final int NOTIFICATION_ID = 1001;
    private static final String PREFS = "manner_backup";

    private MannerMode() {}

    private static NotificationManager nm(Context c) {
        return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    /** 「サイレントモードへのアクセス」が許可されているか */
    public static boolean hasAccess(Context c) {
        NotificationManager nm = nm(c);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    public static boolean isOn(Context c) {
        NotificationManager nm = nm(c);
        return nm != null && nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_NONE;
    }

    /** @return 切り替えに成功したら true */
    public static boolean toggle(Context c) {
        return isOn(c) ? turnOff(c) : turnOn(c);
    }

    public static boolean turnOn(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null || !hasAccess(c)) return false;
        try {
            // 元の設定を保存（解除時に戻すため）
            NotificationManager.Policy old = nm.getNotificationPolicy();
            if (old != null) {
                c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean("saved", true)
                        .putInt("cat", old.priorityCategories)
                        .putInt("call", old.priorityCallSenders)
                        .putInt("msg", old.priorityMessageSenders)
                        .putInt("vis", old.suppressedVisualEffects)
                        .apply();
            }
            nm.setNotificationPolicy(new NotificationManager.Policy(0, 0, 0, visualEffectsToSuppress()));
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
        } catch (SecurityException e) {
            Log.w(TAG, "マナーモードにできませんでした", e);
            return false;
        }
        refreshUi(c, true);
        return true;
    }

    public static boolean turnOff(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null || !hasAccess(c)) return false;
        try {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (sp.getBoolean("saved", false)) {
                nm.setNotificationPolicy(new NotificationManager.Policy(
                        sp.getInt("cat", 0), sp.getInt("call", 0),
                        sp.getInt("msg", 0), sp.getInt("vis", 0)));
                sp.edit().putBoolean("saved", false).apply();
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "マナーモードを解除できませんでした", e);
            return false;
        }
        refreshUi(c, false);
        return true;
    }

    /** 画面点灯・ランプ・ポップアップ・常時表示・全画面通知を止める（ステータスバーのアイコンは残す） */
    @SuppressWarnings("deprecation")
    private static int visualEffectsToSuppress() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT
                    | NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS
                    | NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK
                    | NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT;
        }
        return NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_OFF
                | NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON;
    }

    /** 通知パネルのタイルと「マナーモード中」表示を最新の状態にする */
    public static void refreshUi(Context c, boolean on) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, MannerTileService.class));
        } catch (RuntimeException ignored) {
        }
        NotificationManager nm = nm(c);
        if (nm == null) return;
        if (!on) {
            nm.cancel(NOTIFICATION_ID);
            return;
        }
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                c.getString(R.string.manner_channel), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), flags);
        Intent off = new Intent(c, MannerOffReceiver.class);
        PendingIntent offPi = PendingIntent.getBroadcast(c, 1, off, flags);

        Notification n = new Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_manner)
                .setContentTitle(c.getString(R.string.manner_notif_title))
                .setContentText(c.getString(R.string.manner_notif_text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null,
                        c.getString(R.string.manner_btn_off), offPi).build())
                .build();
        try {
            nm.notify(NOTIFICATION_ID, n);
        } catch (SecurityException e) {
            // Android 13以降で通知が許可されていない場合（マナーモード自体は有効）
            Log.w(TAG, "通知を表示できませんでした", e);
        }
    }
}
