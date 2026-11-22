package jp.example.youtubevolumeguard;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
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

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        tracker.reset();
        refreshIgnoredPackages();
        Log.i(TAG, "サービス開始");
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
