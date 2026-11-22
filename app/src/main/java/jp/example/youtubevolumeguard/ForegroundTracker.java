package jp.example.youtubevolumeguard;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 前面アプリの切り替わりを追跡し、「別のアプリから YouTube に切り替わった瞬間」だけを判定する。
 * YouTube 内の画面遷移や、通知パネル・キーボードの表示では反応しない
 * （視聴中にユーザーが上げた音量を勝手に下げないため）。
 * Android に依存しない純粋なロジック。
 */
public final class ForegroundTracker {

    public static final Set<String> TARGET_PACKAGES;
    static {
        Set<String> s = new HashSet<>();
        s.add("com.google.android.youtube");
        TARGET_PACKAGES = Collections.unmodifiableSet(s);
    }

    /** 前面アプリの判定に使わない（一時的に重なるだけの）パッケージ */
    private final Set<String> ignored = new HashSet<>();
    private String lastPackage;

    public ForegroundTracker() {
        ignored.add("com.android.systemui");
        ignored.add("android");
    }

    public void addIgnoredPackage(String pkg) {
        if (pkg != null) ignored.add(pkg);
    }

    public void setIgnoredPackages(Set<String> extra) {
        ignored.clear();
        ignored.add("com.android.systemui");
        ignored.add("android");
        if (extra != null) ignored.addAll(extra);
    }

    /**
     * ウィンドウ切り替えイベントごとに呼ぶ。
     * @return YouTube 以外 → YouTube に切り替わったとき true
     */
    public boolean onWindowChanged(String pkg) {
        if (pkg == null || pkg.isEmpty() || ignored.contains(pkg)) return false;
        boolean nowTarget = TARGET_PACKAGES.contains(pkg);
        boolean wasTarget = lastPackage != null && TARGET_PACKAGES.contains(lastPackage);
        lastPackage = pkg;
        return nowTarget && !wasTarget;
    }

    /** サービス再接続時などに状態をリセットする */
    public void reset() {
        lastPackage = null;
    }

    public String getLastPackage() {
        return lastPackage;
    }
}
