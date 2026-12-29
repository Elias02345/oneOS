#!/bin/sh
# Der Launcher des Emulators friert nach dem Start gelegentlich ein. Sein Hinweis verdeckt dann
# die Dialoge, die die Tests bedienen.
set -e

adb shell settings put global hide_error_dialogs 1
# Android liest die Einstellung erst bei der nächsten Änderung der Konfiguration.
adb shell cmd uimode night yes
adb shell cmd uimode night no

# Ein Hinweis, der schon offen ist, verschwindet mit dem Prozess.
launcher=$(adb shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN | tail -n 1 | cut -d/ -f1 | tr -d '\r')
echo "Launcher: $launcher"
adb shell am force-stop "$launcher"
sleep 15
adb shell input keyevent KEYCODE_HOME
adb shell dumpsys window | grep mCurrentFocus || true
