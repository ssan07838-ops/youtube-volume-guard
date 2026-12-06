#!/usr/bin/env bash
# 仮想スマホ上でアプリを入れ、実機と同じ許可状態にしてからテストを実行する
set -x
PKG=jp.example.youtubevolumeguard
OUT=device-test-output.txt

adb wait-for-device
adb install -r -g apks/app-debug.apk
adb install -r -g apks/app-debug-androidTest.apk

# 実機でユーザーが行う許可と同じもの
adb shell cmd notification allow_dnd $PKG
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.YouTubeWatchService
adb shell settings put secure accessibility_enabled 1
sleep 8

{
  echo "== Android $(adb shell getprop ro.build.version.release) / API $(adb shell getprop ro.build.version.sdk) =="
  echo "== accessibility =="; adb shell settings get secure enabled_accessibility_services
  echo "== test =="
  adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner
  echo "== app log =="
  adb logcat -d -s YTVolumeGuard:* | tail -n 200
} > $OUT 2>&1

cat $OUT
grep -q "^OK (" $OUT
