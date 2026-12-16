package com.example.srun;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class StepTrackingService extends Service implements SensorEventListener {
    private static final String CHANNEL_ID = "step_tracking";
    private static final int NOTIFICATION_ID = 1001;

    private SensorManager sensorManager;
    private Sensor stepSensor;
    private Sensor stepDetector;
    private SharedPreferences preferences;

    @Override
    public void onCreate() {
        super.onCreate();
        preferences = getSharedPreferences("srun", MODE_PRIVATE);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        stepSensor = sensorManager == null
                ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        stepDetector = sensorManager == null
                ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        createNotificationChannel();
        preferences.edit()
                .putString("step_sensor_status",
                        stepSensor != null
                                ? "Step counter available"
                                : (stepDetector != null
                                ? "Step detector available"
                                : "No step sensor available"))
                .apply();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && getApplicationContext().checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) {
            preferences.edit().putString("step_sensor_status",
                    "Motion permission not granted").apply();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        int steps = preferences.getInt(dayKey(today()), 0);
        startForeground(NOTIFICATION_ID, buildNotification(steps));

        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }

        if (stepDetector != null && sensorManager != null) {
            sensorManager.registerListener(
                    this, stepDetector, SensorManager.SENSOR_DELAY_FASTEST);
            preferences.edit()
                    .putString("step_sensor_status", "Listening to step detector")
                    .apply();
        } else if (stepSensor != null && sensorManager != null) {
            sensorManager.registerListener(
                    this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL);
            preferences.edit()
                    .putString("step_sensor_status", "Listening to step counter")
                    .apply();
        } else {
            preferences.edit()
                    .putString("step_sensor_status", "No step sensor available")
                    .apply();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (sensorManager != null) sensorManager.unregisterListener(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length == 0
                || Float.isNaN(event.values[0]) || Float.isInfinite(event.values[0])) {
            return;
        }
        if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR) {
            String date = today();
            int measured = preferences.getInt(dayKey(date), 0) + 1;
            preferences.edit()
                    .putInt(dayKey(date), measured)
                    .putBoolean("pending_sync", true)
                    .putLong("step_sensor_last_event", System.currentTimeMillis())
                    .apply();
            updateNotification(measured);
            return;
        }

        String date = today();
        String baselineKey = "baseline_" + date;
        String resetOffsetKey = "reset_offset_" + date;
        String lastRawKey = "last_sensor_raw_" + date;

        float baseline = preferences.getFloat(baselineKey, -1f);
        int sensorResetOffset = preferences.getInt(resetOffsetKey, 0);
        float lastRaw = preferences.getFloat(lastRawKey, -1f);

        if (!date.equals(preferences.getString("sensor_active_date", ""))) {
            sensorResetOffset = 0;
            baseline = event.values[0];
            preferences.edit()
                    .putInt(dayKey(date), 0)
                    .apply();
            preferences.edit()
                    .putString("sensor_active_date", date)
                    .putFloat(baselineKey, baseline)
                    .putFloat(lastRawKey, event.values[0])
                    .putInt(resetOffsetKey, 0)
                    .apply();
        } else if (lastRaw >= 0 && event.values[0] < lastRaw) {
            int savedSteps = preferences.getInt(dayKey(date), 0);
            sensorResetOffset = savedSteps;
            baseline = event.values[0];
            preferences.edit()
                    .putFloat(baselineKey, baseline)
                    .putFloat(lastRawKey, event.values[0])
                    .putInt(resetOffsetKey, sensorResetOffset)
                    .apply();
        } else if (baseline < 0) {
            int savedSteps = preferences.getInt(dayKey(date), 0);
            sensorResetOffset = 0;
            baseline = Math.max(0, event.values[0] - savedSteps);
            preferences.edit()
                    .putFloat(baselineKey, baseline)
                    .putFloat(lastRawKey, event.values[0])
                    .putInt(resetOffsetKey, sensorResetOffset)
                    .apply();
        }

        preferences.edit().putFloat(lastRawKey, event.values[0]).apply();
        int measured = Math.max(0,
                Math.round(event.values[0] - baseline) + sensorResetOffset);
        int savedSteps = preferences.getInt(dayKey(date), 0);

        if (measured != savedSteps) {
            preferences.edit()
                    .putInt(dayKey(date), measured)
                    .putBoolean("pending_sync", true)
                    .putLong("step_sensor_last_event", System.currentTimeMillis())
                    .putFloat("step_sensor_last_raw", event.values[0])
                    .apply();
        } else {
            preferences.edit()
                    .putLong("step_sensor_last_event", System.currentTimeMillis())
                    .putFloat("step_sensor_last_raw", event.values[0])
                    .apply();
        }
        updateNotification(measured);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Step tracking",
                        NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Shows while Srun is counting steps");
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification(int steps) {
        Intent openApp = new Intent(this, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openApp,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        ? PendingIntent.FLAG_IMMUTABLE : 0));

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_myplaces)
                .setContentTitle("Srun is counting steps")
                .setContentText(String.format(Locale.getDefault(), "%,d steps today", steps))
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void updateNotification(int steps) {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(steps));
        }
    }

    private String today() {
        SimpleDateFormat formatter =
                new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formatter.format(new Date());
    }

    private String dayKey(String date) {
        return "steps_" + date;
    }
}
