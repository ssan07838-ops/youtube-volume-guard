package jp.example.youtubevolumeguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 「マナーモード中」通知の「解除」ボタン */
public class MannerOffReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        MannerMode.turnOff(context);
    }
}
