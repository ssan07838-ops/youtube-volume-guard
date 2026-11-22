package jp.example.youtubevolumeguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import org.junit.Test;

public class LogicTest {

    private static final String YT = "com.google.android.youtube";

    @Test
    public void tenPercentOnCommonDevices() {
        assertEquals(2, VolumeCalculator.toIndex(10, 0, 15));   // 一般的な15段階
        assertEquals(3, VolumeCalculator.toIndex(10, 0, 25));   // Galaxy等
        assertEquals(15, VolumeCalculator.toIndex(10, 0, 150)); // 細かい段階の端末
        assertEquals(1, VolumeCalculator.toIndex(10, 0, 5));    // 段階が少なくても無音にしない
    }

    @Test
    public void boundaries() {
        assertEquals(0, VolumeCalculator.toIndex(0, 0, 15));
        assertEquals(15, VolumeCalculator.toIndex(100, 0, 15));
        assertEquals(15, VolumeCalculator.toIndex(500, 0, 15));
        assertEquals(0, VolumeCalculator.toIndex(-5, 0, 15));
        assertEquals(1, VolumeCalculator.toIndex(1, 0, 15));
        assertEquals(2, VolumeCalculator.toIndex(0, 2, 15)); // 最小段階が0でない端末
    }

    @Test
    public void triggersOnlyWhenSwitchingIntoYouTube() {
        ForegroundTracker t = new ForegroundTracker();
        t.setIgnoredPackages(Collections.singleton("com.google.android.inputmethod.latin"));

        assertFalse(t.onWindowChanged("com.android.launcher3"));
        assertTrue(t.onWindowChanged(YT));                    // ホーム → YouTube：発動
        assertFalse(t.onWindowChanged(YT));                   // YouTube内の画面遷移：発動しない
        assertFalse(t.onWindowChanged("com.android.systemui")); // 通知パネル：無視
        assertFalse(t.onWindowChanged(YT));                   // 通知パネルから戻る：発動しない
        assertFalse(t.onWindowChanged("com.google.android.inputmethod.latin")); // キーボード：無視
        assertFalse(t.onWindowChanged(YT));
        assertFalse(t.onWindowChanged("jp.naver.line.android")); // 別アプリへ
        assertTrue(t.onWindowChanged(YT));                    // 別アプリ → YouTube：発動
    }

    @Test
    public void firstEventAfterServiceStartIsYouTube() {
        ForegroundTracker t = new ForegroundTracker();
        assertTrue(t.onWindowChanged(YT));
        assertFalse(t.onWindowChanged(null));
        assertFalse(t.onWindowChanged(""));
    }
}
