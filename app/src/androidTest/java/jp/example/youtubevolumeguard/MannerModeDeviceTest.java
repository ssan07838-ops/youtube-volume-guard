package jp.example.youtubevolumeguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 仮想スマホ（エミュレーター）上で実際にマナーモードを切り替えて確かめるテスト。
 * 監視サービス（ユーザー補助）も有効にした状態で実行し、実機と同じ条件にする。
 */
@RunWith(AndroidJUnit4.class)
public class MannerModeDeviceTest {

    private Context ctx;
    private NotificationManager nm;
    private AudioManager am;

    @Before
    public void setUp() {
        ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        assertTrue("サイレントモードへのアクセスが許可されていない", MannerMode.hasAccess(ctx));
        // 開始状態：通常モード、着信音あり
        MannerMode.turnOff(ctx);
        SystemClock.sleep(2000);
        am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        am.setStreamVolume(AudioManager.STREAM_RING, 5, 0);
        SystemClock.sleep(500);
    }

    private String state() {
        return "filter=" + nm.getCurrentInterruptionFilter()
                + " ringer=" + am.getRingerMode()
                + " ringVol=" + am.getStreamVolume(AudioManager.STREAM_RING)
                + " isOn=" + MannerMode.isOn(ctx);
    }

    @Test
    public void onStaysOn_thenOffRestoresRingtone() {
        assertTrue(MannerMode.turnOn(ctx));
        // 監視サービスが状態変化を受け取って誤って戻さないか、しばらく待って確認
        SystemClock.sleep(7000);
        assertTrue("オンにしたのに戻ってしまった: " + state(), MannerMode.isOn(ctx));
        assertEquals("完全サイレントになっていない: " + state(),
                NotificationManager.INTERRUPTION_FILTER_NONE, nm.getCurrentInterruptionFilter());

        assertTrue(MannerMode.turnOff(ctx));
        SystemClock.sleep(3000);
        assertFalse("オフにならない: " + state(), MannerMode.isOn(ctx));
        assertEquals("全て許可に戻っていない: " + state(),
                NotificationManager.INTERRUPTION_FILTER_ALL, nm.getCurrentInterruptionFilter());
        assertEquals("着信音が通常に戻っていない: " + state(),
                AudioManager.RINGER_MODE_NORMAL, am.getRingerMode());
        assertTrue("着信音量が0のまま: " + state(), am.getStreamVolume(AudioManager.STREAM_RING) > 0);
    }

    @Test
    public void toggleTwiceRepeatedly() {
        for (int i = 0; i < 3; i++) {
            assertTrue(MannerMode.toggle(ctx));
            SystemClock.sleep(6000);
            assertTrue("回" + i + " オンにならない: " + state(), MannerMode.isOn(ctx));
            assertTrue(MannerMode.toggle(ctx));
            SystemClock.sleep(3000);
            assertFalse("回" + i + " オフにならない: " + state(), MannerMode.isOn(ctx));
            assertEquals("回" + i + " 着信音: " + state(),
                    AudioManager.RINGER_MODE_NORMAL, am.getRingerMode());
            assertTrue("回" + i + " 着信音量: " + state(),
                    am.getStreamVolume(AudioManager.STREAM_RING) > 0);
        }
    }

    @Test
    public void externalOff_restoresRingtone() {
        assertTrue(MannerMode.turnOn(ctx));
        SystemClock.sleep(7000);
        assertTrue(MannerMode.isOn(ctx));
        // 通知パネルで解除したのと同じ状況（アプリを通さず解除）
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
        SystemClock.sleep(4000);
        assertFalse("外から解除しても表示がオンのまま: " + state(), MannerMode.isOn(ctx));
        assertEquals("外から解除後の着信音: " + state(),
                AudioManager.RINGER_MODE_NORMAL, am.getRingerMode());
        assertTrue("外から解除後の着信音量: " + state(),
                am.getStreamVolume(AudioManager.STREAM_RING) > 0);
    }

    /** 解除後に機種側が着信音を「消音」に戻してしまうケースでも、着信音ありに直るか */
    @Test
    public void ringerSilencedAfterOff_isRecovered() {
        assertTrue(MannerMode.turnOn(ctx));
        SystemClock.sleep(6000);
        assertTrue(MannerMode.turnOff(ctx));
        SystemClock.sleep(1000);
        // 機種独自の動きを再現：解除直後にシステムが消音にする
        am.setRingerMode(AudioManager.RINGER_MODE_SILENT);
        SystemClock.sleep(6500);
        assertEquals("消音のまま: " + state(),
                AudioManager.RINGER_MODE_NORMAL, am.getRingerMode());
        assertTrue("着信音量0: " + state(), am.getStreamVolume(AudioManager.STREAM_RING) > 0);
    }
}
