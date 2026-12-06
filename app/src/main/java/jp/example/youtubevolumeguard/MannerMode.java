package jp.example.youtubevolumeguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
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

    /**
     * マナーモード中か。
     * このアプリでオンにした印（active）があり、かつ Android 側がまだ「全て許可」に戻っていなければオン。
     * 他のアプリや設定で完全サイレントにされている場合もオンとみなす。
     */
    public static boolean isOn(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null) return false;
        int f = nm.getCurrentInterruptionFilter();
        if (f == NotificationManager.INTERRUPTION_FILTER_NONE) return true;
        boolean active = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("active", false);
        return active && f != NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    private static void markChanged(Context c, boolean active) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("active", active)
                .putLong("changedAt", System.currentTimeMillis())
                .commit();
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
            SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            NotificationManager.Policy old = nm.getNotificationPolicy();
            // すでに保存済み（前回の解除が途中だった等）なら、マナーモード中の設定で上書きしない
            if (old != null && !sp.getBoolean("saved", false)) {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                SharedPreferences.Editor e = sp.edit()
                        .putBoolean("saved", true)
                        .putInt("cat", old.priorityCategories)
                        .putInt("call", old.priorityCallSenders)
                        .putInt("msg", old.priorityMessageSenders)
                        .putInt("vis", old.suppressedVisualEffects);
                if (am != null) {
                    // 着信音の状態（通常／バイブ／消音）と着信音量も覚えておく
                    e.putInt("ringer", am.getRingerMode())
                     .putInt("ringVol", am.getStreamVolume(AudioManager.STREAM_RING));
                }
                e.apply();
            }
            markChanged(c, true);
            nm.setNotificationPolicy(new NotificationManager.Policy(0, 0, 0, visualEffectsToSuppress()));
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
        } catch (SecurityException e) {
            Log.w(TAG, "マナーモードにできませんでした", e);
            markChanged(c, false);
            return false;
        }
        refreshUi(c, true);
        return true;
    }

    public static boolean turnOff(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null || !hasAccess(c)) return false;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final int ringVol = sp.getInt("ringVol", -1);
        markChanged(c, false);
        try {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            if (sp.getBoolean("saved", false)) {
                nm.setNotificationPolicy(new NotificationManager.Policy(
                        sp.getInt("cat", 0), sp.getInt("call", 0),
                        sp.getInt("msg", 0), sp.getInt("vis", 0)));
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "マナーモードを解除できませんでした", e);
            return false;
        }
        // 完全サイレントを抜けたあと、着信音が「消音」のまま残る機種があるため、
        // 解除したら必ず「着信音あり」にする。機種によってはシステムが少し後から
        // 消音に戻すので、数秒間くり返し確認して直す。
        final Context app = c.getApplicationContext();
        final int vol = ringVol;
        Handler h = new Handler(Looper.getMainLooper());
        forceRingerOn(app, vol);
        for (long d : new long[]{300, 800, 1500, 2500, 4000, 6000, 8000, 10000}) {
            h.postDelayed(() -> forceRingerOn(app, vol), d);
        }
        sp.edit().putBoolean("saved", false).remove("ringer").remove("ringVol").commit();
        refreshUi(c, false);
        return true;
    }

    /**
     * 通知パネルや設定画面など、このアプリ以外でサイレントモードが解除されたときに呼ぶ。
     * マナーモード前の設定が残っていれば、着信音・通知設定を元に戻す。
     */
    public static void syncAfterExternalChange(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null) return;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long sinceOwnChange = System.currentTimeMillis() - sp.getLong("changedAt", 0);
        // 自分で切り替えた直後（5秒以内）は、途中経過の通知なので何もしない（誤って戻さないため）
        boolean definitelyOff = nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        if (sinceOwnChange > 5000 && definitelyOff
                && sp.getBoolean("active", false) && hasAccess(c)) {
            // 外（通知パネル等）で解除された → 着信音などを元に戻す
            turnOff(c);
            return;
        }
        refreshUi(c, isOn(c));
    }

    /** 着信音を「鳴る」状態（通常モード・音量1以上）にする */
    static void forceRingerOn(Context c, int savedVol) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        NotificationManager nm = nm(c);
        try {
            // 解除直後に機種側が消音にすると、Android が「サイレントモード（優先のみ）」に
            // 切り替えてしまうことがある。このアプリで解除した直後（この関数が呼ばれる
            // 10秒間）に限り、それも解除して「全て許可」に戻す。
            // ただし、その間にこのアプリでマナーモードをオンにし直した場合は触らない。
            if (c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("active", false)) return;
            if (nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL
                    && nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            }
            if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            }
            int max = am.getStreamMaxVolume(AudioManager.STREAM_RING);
            int target = savedVol > 0 ? savedVol : Math.max(1, max / 2);
            if (am.isStreamMute(AudioManager.STREAM_RING)) {
                am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_UNMUTE, 0);
            }
            if (am.getStreamVolume(AudioManager.STREAM_RING) == 0) {
                // 着信音量を上げると、多くの機種で消音も同時に解除される
                am.setStreamVolume(AudioManager.STREAM_RING, target, 0);
            }
            if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            }
            Log.i(TAG, "着信音を確認: ringer=" + am.getRingerMode()
                    + " vol=" + am.getStreamVolume(AudioManager.STREAM_RING));
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "着信音を戻せませんでした", e);
        }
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
