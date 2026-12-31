package com.watchlist.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import android.database.Cursor;
import android.provider.CalendarContract;
import com.getcapacitor.PermissionState;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "InstallPermission", permissions = {
        @Permission(alias = "calendar", strings = { Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR }) })
public class InstallPermissionPlugin extends Plugin {

    @PluginMethod
    public void check(PluginCall call) {
        JSObject o = new JSObject();
        o.put("granted", Build.VERSION.SDK_INT < 26 || getContext().getPackageManager().canRequestPackageInstalls());
        call.resolve(o);
    }

    @PluginMethod
    public void open(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 26) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getContext().getPackageName()));
            getActivity().startActivity(i);
        }
        call.resolve();
    }

    @PluginMethod
    public void addEvent(PluginCall call) {
        if (getPermissionState("calendar") != PermissionState.GRANTED) {
            requestPermissionForAlias("calendar", call, "calendarDone");
            return;
        }
        insert(call);
    }

    @PermissionCallback
    private void calendarDone(PluginCall call) {
        if (getPermissionState("calendar") == PermissionState.GRANTED) insert(call);
        else call.reject("Calendar permission denied");
    }

    private void insert(PluginCall call) {
        try {
            long cal = -1;
            int best = -1;
            String[] cols = { "_id", "account_type", "isPrimary", "calendar_access_level" };
            try (Cursor c = getContext().getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, cols, null, null, null)) {
                while (c != null && c.moveToNext()) {
                    if (c.getInt(3) < 500) continue;
                    int score = ("com.google".equals(c.getString(1)) ? 2 : 0) + (c.getInt(2) == 1 ? 1 : 0);
                    if (score > best) { best = score; cal = c.getLong(0); }
                }
            }
            if (cal < 0) { call.reject("No calendar found"); return; }
            ContentValues v = new ContentValues();
            v.put("calendar_id", cal);
            v.put("title", call.getString("title"));
            v.put("dtstart", call.getData().getLong("start"));
            v.put("dtend", call.getData().getLong("end"));
            v.put("eventTimezone", java.util.TimeZone.getDefault().getID());
            Uri u = getContext().getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
            JSObject o = new JSObject();
            o.put("id", ContentUris.parseId(u));
            call.resolve(o);
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void removeEvent(PluginCall call) {
        try {
            long id = call.getData().getLong("id");
            getContext().getContentResolver().delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null);
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    private static NotificationCompat.Builder note(Context c, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("scan", "Photo scan progress", NotificationManager.IMPORTANCE_LOW));
            nm.createNotificationChannel(new NotificationChannel("scan_done", "Photo scan finished", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        return new NotificationCompat.Builder(c, "scan")
                .setSmallIcon(c.getApplicationInfo().icon)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE));
    }

    @PluginMethod
    public void scanProgress(PluginCall call) {
        try {
            Intent i = new Intent(getContext(), ScanService.class);
            i.putExtra("pct", call.getInt("pct", 0));
            i.putExtra("text", call.getString("text", ""));
            ContextCompat.startForegroundService(getContext(), i);
        } catch (Exception ignored) {
            // Android refuses a new service from the background; the running one stays
        }
        call.resolve();
    }

    @PluginMethod
    public void scanStop(PluginCall call) {
        getContext().stopService(new Intent(getContext(), ScanService.class));
        call.resolve();
    }

    @PluginMethod
    public void scanDone(PluginCall call) {
        getContext().stopService(new Intent(getContext(), ScanService.class));
        NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(42, note(getContext(), call.getString("title"), call.getString("text"))
                .setChannelId("scan_done").setAutoCancel(true).build());
        call.resolve();
    }

    public static class ScanService extends Service {
        private PowerManager.WakeLock lock;

        @Override
        public int onStartCommand(Intent i, int flags, int startId) {
            if (lock == null) {
                lock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "watchlist:scan");
                lock.acquire(30 * 60 * 1000L);
            }
            int pct = i == null ? 0 : i.getIntExtra("pct", 0);
            String text = i == null ? "" : i.getStringExtra("text");
            android.app.Notification n = note(this, "Finding your movies: " + pct + "%", text)
                    .setProgress(100, pct, false).setOngoing(true).setOnlyAlertOnce(true).build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(41, n);
            return START_NOT_STICKY;
        }

        @Override
        public void onDestroy() {
            if (lock != null && lock.isHeld()) lock.release();
            super.onDestroy();
        }

        @Override
        public IBinder onBind(Intent i) {
            return null;
        }
    }
}
