package jp.example.youtubevolumeguard;

import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;

/** メディア音量（STREAM_MUSIC）を設定する。 */
public final class VolumeSetter {

    private static final String TAG = "YTVolumeGuard";

    private VolumeSetter() {}

    /** @return 設定した段階。失敗時は -1 */
    public static int apply(Context context, int percent, boolean showUi) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return -1;
        try {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int min = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? am.getStreamMinVolume(AudioManager.STREAM_MUSIC) : 0;
            int index = VolumeCalculator.toIndex(percent, min, max);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, index, showUi ? AudioManager.FLAG_SHOW_UI : 0);
            return index;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "音量を変更できませんでした", e);
            return -1;
        }
    }

    public static int getMaxIndex(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        return am == null ? 15 : am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    }

    public static int getMinIndex(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return 0;
        return am.getStreamMinVolume(AudioManager.STREAM_MUSIC);
    }
}
