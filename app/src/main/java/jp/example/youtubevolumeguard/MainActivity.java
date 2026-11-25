package jp.example.youtubevolumeguard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView statusText;
    private TextView percentText;
    private TextView restrictedHint;
    private Button openAccessibilityButton;
    private Button openAppInfoButton;
    private SeekBar seekBar;
    private Switch enableSwitch;
    private TextView mannerStatus;
    private Button mannerButton;
    private TextView mannerHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.status_text);
        percentText = findViewById(R.id.percent_text);
        restrictedHint = findViewById(R.id.restricted_hint);
        openAccessibilityButton = findViewById(R.id.open_accessibility_button);
        openAppInfoButton = findViewById(R.id.open_app_info_button);
        seekBar = findViewById(R.id.volume_seekbar);
        enableSwitch = findViewById(R.id.enable_switch);
        Button testButton = findViewById(R.id.test_button);
        Button resetButton = findViewById(R.id.reset_button);

        seekBar.setMax(100);
        seekBar.setProgress(Prefs.getPercent(this));
        updatePercentLabel(seekBar.getProgress());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                updatePercentLabel(progress);
                if (fromUser) Prefs.setPercent(MainActivity.this, progress);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                Prefs.setPercent(MainActivity.this, sb.getProgress());
            }
        });

        enableSwitch.setChecked(Prefs.isEnabled(this));
        enableSwitch.setOnCheckedChangeListener((b, checked) -> Prefs.setEnabled(this, checked));

        openAccessibilityButton.setOnClickListener(v -> openAccessibilitySettings());
        openAppInfoButton.setOnClickListener(v -> openAppInfo());

        testButton.setOnClickListener(v -> {
            int percent = seekBar.getProgress();
            int index = VolumeSetter.apply(this, percent, true);
            if (index < 0) {
                Toast.makeText(this, R.string.toast_failed, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, getString(R.string.toast_applied, percent), Toast.LENGTH_SHORT).show();
            }
        });

        resetButton.setOnClickListener(v -> {
            seekBar.setProgress(Prefs.DEFAULT_PERCENT);
            Prefs.setPercent(this, Prefs.DEFAULT_PERCENT);
        });

        // マナーモード
        mannerStatus = findViewById(R.id.manner_status);
        mannerButton = findViewById(R.id.manner_button);
        mannerHint = findViewById(R.id.manner_hint);
        mannerButton.setOnClickListener(v -> onMannerButton());

        // Android 13 以降、ストア外から入れたアプリは「制限付き設定」の許可が必要な場合がある
        int hintVisibility = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? View.VISIBLE : View.GONE;
        restrictedHint.setVisibility(hintVisibility);
        openAppInfoButton.setVisibility(hintVisibility);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
        updateManner();
    }

    private void onMannerButton() {
        if (!MannerMode.hasAccess(this)) {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                Toast.makeText(this, R.string.manner_toast_grant, Toast.LENGTH_LONG).show();
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
            return;
        }
        // 「マナーモード中」の表示を出すため、Android 13 以降は通知の許可を求める（初回のみ）
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 10);
        }
        if (!MannerMode.toggle(this)) {
            Toast.makeText(this, R.string.manner_toast_failed, Toast.LENGTH_LONG).show();
        }
        updateManner();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // 許可された直後に「マナーモード中」通知を出し直す
        if (MannerMode.isOn(this)) MannerMode.refreshUi(this, true);
    }

    private void updateManner() {
        if (!MannerMode.hasAccess(this)) {
            mannerStatus.setText(R.string.manner_status_off);
            mannerStatus.setBackgroundColor(0xFF607D8B);
            mannerButton.setText(R.string.manner_btn_grant);
            mannerHint.setText(R.string.manner_hint_grant);
            return;
        }
        boolean on = MannerMode.isOn(this);
        mannerStatus.setText(on ? R.string.manner_status_on : R.string.manner_status_off);
        mannerStatus.setBackgroundColor(on ? 0xFF6A1B9A : 0xFF2E7D32);
        mannerButton.setText(on ? R.string.manner_btn_off : R.string.manner_btn_on);
        mannerHint.setText(on ? R.string.manner_hint_on : R.string.manner_hint_off);
    }

    private void updatePercentLabel(int percent) {
        int max = VolumeSetter.getMaxIndex(this);
        int min = VolumeSetter.getMinIndex(this);
        int index = VolumeCalculator.toIndex(percent, min, max);
        percentText.setText(getString(R.string.percent_label, percent, index, max));
    }

    private void updateStatus() {
        boolean on = isServiceEnabled();
        statusText.setText(on ? R.string.status_on : R.string.status_off);
        statusText.setTextColor(on ? 0xFF1B7F3B : 0xFFC62828);
        openAccessibilityButton.setText(on ? R.string.btn_accessibility_on : R.string.btn_accessibility_off);
    }

    private boolean isServiceEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName mine = new ComponentName(this, YouTubeWatchService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        for (String s : splitter) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (mine.equals(cn)) return true;
        }
        return false;
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, R.string.toast_find_service, Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void openAppInfo() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
