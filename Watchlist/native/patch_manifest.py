import re,sys
p='android/app/src/main/AndroidManifest.xml'
s=open(p).read()
filters='''
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="image/*" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.SEND_MULTIPLE" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="image/*" />
            </intent-filter>
'''
if 'android.intent.action.SEND"' not in s:
    i=s.index('</activity>')
    s=s[:i]+filters+'        '+s[i:]
for perm in ['android.permission.REQUEST_INSTALL_PACKAGES','android.permission.POST_NOTIFICATIONS','android.permission.READ_CALENDAR','android.permission.WRITE_CALENDAR','android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_DATA_SYNC','android.permission.WAKE_LOCK']:
    if perm not in s:
        s=s.replace('</manifest>','    <uses-permission android:name="%s" />\n</manifest>'%perm)
if 'ScanService' not in s:
    s=s.replace('</application>','    <service android:name=".InstallPermissionPlugin$ScanService" android:exported="false" android:foregroundServiceType="dataSync" />\n    </application>')
open(p,'w').write(s)
print('manifest patched')
