package jp.example.youtubevolumeguard;

import android.accessibilityservice.AccessibilityService;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 前面アプリの切り替えを監視し、YouTube が前面に来た瞬間にメディア音量を設定値にする。
 * 読み取るのはアプリのパッケージ名のみ。
 */
public class YouTubeWatchService extends AccessibilityService {

    private static final String TAG = "YTVolumeGuard";
    private final ForegroundTracker tracker = new ForegroundTracker();

    /** 設定画面などで外からサイレントモードが切り替わったときも「マナーモード中」表示を合わせる */
    private final BroadcastReceiver filterReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            MannerMode.refreshUi(context, MannerMode.isOn(context));
        }
    };
    private boolean receiverRegistered;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        tracker.reset();
        refreshIgnoredPackages();
        try {
            IntentFilter f = new IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(filterReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(filterReceiver, f);
            }
            receiverRegistered = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "受信登録に失敗", e);
        }
        MannerMode.refreshUi(this, MannerMode.isOn(this));
        Log.i(TAG, "サービス開始");
    }

    @Override
    public void onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(filterReceiver);
            } catch (RuntimeException ignored) {
            }
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    /** キーボード（IME）は前面アプリとして扱わない */
    private void refreshIgnoredPackages() {
        Set<String> extra = new HashSet<>();
        extra.add(getPackageName());
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                List<InputMethodInfo> list = imm.getEnabledInputMethodList();
                if (list != null) {
                    for (InputMethodInfo info : list) extra.add(info.getPackageName());
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "IME一覧の取得に失敗", e);
        }
        tracker.setIgnoredPackages(extra);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        if (tracker.onWindowChanged(pkg) && Prefs.isEnabled(this)) {
            int percent = Prefs.getPercent(this);
            int index = VolumeSetter.apply(this, percent, false);
            Log.i(TAG, "YouTube起動を検知 → 音量 " + percent + "% (段階 " + index + ")");
        }
    }

    @Override
    public void onInterrupt() {
        // 何もしない
    }
}
