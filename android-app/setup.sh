#!/bin/bash
# Builds the Android project that wraps the live My Apps Hub. Needs Node 18+.
set -e
cd "$(dirname "$0")"
# old widget files from earlier versions would break the build, so remove them if they are still in the repo
rm -f native/WidgetProvider.java native/widget.xml native/widget_bg.xml native/widget_info.xml
npm init -y >/dev/null
npm i @capacitor/core @capacitor/cli @capacitor/android @capacitor-firebase/authentication
npx cap add android
# Turn on the Google sign-in libraries of the Firebase Authentication plugin
python3 - <<'PY2'
import re
p='android/variables.gradle'; s=open(p).read()
n=re.sub(r'ext\s*\{','ext {\n    rgcfaIncludeGoogle = true',s,count=1)
assert n!=s; open(p,'w').write(n)
PY2
A=android/app/src/main; cp google-services.json android/app/
J=$A/java/com/pms/myappshub
rm -f $J/MainActivity.java
cp native/*.java $J/
mkdir -p $A/res/xml $A/res/layout $A/res/drawable
cp -r res/. $A/res/; mkdir -p $A/assets && cp -r assets/. $A/assets/
python3 - <<'PY'
p='android/app/src/main/AndroidManifest.xml'; s=open(p).read()
perms=''.join('<uses-permission android:name="android.permission.%s"/>'%x for x in ['ACTIVITY_RECOGNITION','FOREGROUND_SERVICE','FOREGROUND_SERVICE_HEALTH','FOREGROUND_SERVICE_MEDIA_PLAYBACK','POST_NOTIFICATIONS','RECEIVE_BOOT_COMPLETED','ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION','USE_FULL_SCREEN_INTENT','VIBRATE','WAKE_LOCK','USE_EXACT_ALARM','REQUEST_IGNORE_BATTERY_OPTIMIZATIONS','PACKAGE_USAGE_STATS','SYSTEM_ALERT_WINDOW','QUERY_ALL_PACKAGES'])+'<uses-permission android:name="com.android.alarm.permission.SET_ALARM"/>'
comp=('<service android:name=".StepService" android:foregroundServiceType="health" android:exported="false"/>'
 '<service android:name=".AlarmService" android:foregroundServiceType="mediaPlayback" android:exported="false"/>'
 '<activity android:name=".AlarmActivity" android:exported="false" android:showWhenLocked="true" android:turnScreenOn="true" android:excludeFromRecents="true" android:launchMode="singleInstance"/>'
 '<receiver android:name=".StepsWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_steps"/></receiver>'
 '<receiver android:name=".StepsWideWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_stepswide"/></receiver>'
 '<receiver android:name=".AlarmWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_alarm"/></receiver>'
 '<receiver android:name=".MoodWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_mood"/></receiver>'
 '<receiver android:name=".TasksWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_tasks"/></receiver>'
 '<receiver android:name=".FinanceWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_finance"/></receiver>'
 '<receiver android:name=".HubWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_hub"/></receiver>'
 '<receiver android:name=".MindWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_mind"/></receiver>'
 '<receiver android:name=".Reminder" android:exported="true"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED"/><action android:name="android.intent.action.MY_PACKAGE_REPLACED"/></intent-filter></receiver>')
open(p,'w').write(s.replace('</application>',comp+'</application>').replace('</manifest>',perms+'</manifest>'))
PY
npx cap sync android
echo "Android project ready in android-app/android"
