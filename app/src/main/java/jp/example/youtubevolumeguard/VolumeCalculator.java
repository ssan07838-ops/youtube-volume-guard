package jp.example.youtubevolumeguard;

/** 音量％ → 端末の音量段階への変換（Android に依存しない純粋なロジック）。 */
public final class VolumeCalculator {

    private VolumeCalculator() {}

    /**
     * @param percent 0〜100 の設定値
     * @param minIndex 端末の最小段階（通常 0）
     * @param maxIndex 端末の最大段階（例: 15, 25, 150 など）
     * @return 設定すべき段階
     */
    public static int toIndex(int percent, int minIndex, int maxIndex) {
        int p = clampPercent(percent);
        if (maxIndex <= minIndex) return minIndex;
        if (p == 0) return minIndex;
        int index = Math.round(maxIndex * (p / 100f));
        // 1% 以上を指定したのに 0（無音）になってしまうのを防ぐ
        if (index < 1) index = 1;
        if (index < minIndex) index = minIndex;
        if (index > maxIndex) index = maxIndex;
        return index;
    }

    public static int clampPercent(int percent) {
        if (percent < 0) return 0;
        if (percent > 100) return 100;
        return percent;
    }
}
