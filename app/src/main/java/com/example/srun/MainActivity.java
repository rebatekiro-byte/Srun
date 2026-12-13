package com.example.srun;

import org.json.JSONArray;
import org.json.JSONObject;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    private static final int GOAL = 5000;
    private static final int PERMISSION_REQUEST = 41;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 42;
    private static final int NAVY = Color.rgb(13, 19, 51);
    private static final int BLUE = Color.rgb(39, 53, 238);
    private static final int YELLOW = Color.rgb(255, 207, 54);
    private static final int ORANGE = Color.rgb(255, 100, 40);
    private static final int INK = Color.rgb(18, 30, 66);
    private static final int MUTED = Color.rgb(92, 102, 127);
    private static final int SURFACE = Color.WHITE;
    private static final int GREEN = Color.rgb(38, 190, 142);
    private static final int LAVENDER = Color.rgb(130, 101, 235);
    private static final int CORAL = Color.rgb(255, 128, 103);

    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private SharedPreferences preferences;
    private SensorManager sensorManager;
    private Sensor stepSensor;
    private String currentPage = "Today";
    private boolean signUpMode = true;
    private String userName = "";
    private String emailAddress = "";
    private String userId = "";
    private String accessToken = "";
    private String accountCreatedDate = "";
    private int steps;
    private int lastSyncedSteps = -1;
    private int height = 165;
    private int weight = 60;
    private EditText nameInput;
    private EditText emailInput;
    private EditText passwordInput;
    private EditText heightInput;
    private EditText weightInput;
    private EditText profileHeightInput;
    private EditText profileWeightInput;
    private EditText restoreDateInput;
    private String selectedRestoreDate = "";
    private FrameLayout root;
    private LinearLayout pageContent;
    private TextView stepCountText;
    private int sensorResetOffset = 0;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        root = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        preferences = getSharedPreferences("srun", MODE_PRIVATE);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        userName = preferences.getString("name", "");
        emailAddress = preferences.getString("email", "");
        userId = preferences.getString("user_id", "");
        accessToken = preferences.getString("access_token", "");
        accountCreatedDate = preferences.getString("account_created_date", today());
        height = preferences.getInt("height", 165);
        weight = preferences.getInt("weight", 60);
        steps = preferences.getInt(dayKey(today()), 0);
        showSplash();
        registerConnectivityCallback();
        startStepTrackingService();
        requestNotificationPermissionIfNeeded();
    }

    private void showSplash() {
        root.removeAllViews();
        root.setBackgroundColor(Color.rgb(26, 42, 91));
        FrameLayout splash = new FrameLayout(this);
        splash.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.srun_logo);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams logoParams =
                new FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER);
        splash.addView(logo, logoParams);

        logo.setScaleX(0.72f);
        logo.setScaleY(0.72f);
        logo.setAlpha(0f);
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(700).setInterpolator(
                        new android.view.animation.OvershootInterpolator(1.1f)).start();
        root.addView(splash);

        splash.postDelayed(() -> {
            logo.animate().alpha(0f).scaleX(1.08f).scaleY(1.08f)
                    .setDuration(280).withEndAction(() -> {
                        if (!userId.isEmpty()) {
                            currentPage = "Today";
                            showMain();
                        } else {
                            showAuth();
                        }
                    }).start();
        }, 1100);
    }

    private void applyCloudData(JSONArray history, int usedRestores) {
        SharedPreferences.Editor editor = preferences.edit();
        for (int i = 0; i < history.length(); i++) {
            JSONObject row = history.optJSONObject(i);
            if (row == null) continue;
            String date = row.optString("activity_date", "");
            if (date.isEmpty()) continue;
            editor.putInt(dayKey(date), row.optInt("steps", 0));
            if (row.optBoolean("restored", false)) editor.putBoolean("restored_" + date, true);
        }
        editor.putInt("restores_used_" + utcMonthKey(), usedRestores);
        editor.apply();
        steps = preferences.getInt(dayKey(today()), 0);
    }

    private void clearActivityForDifferentUser(String newUserId) {
        String previousUserId = preferences.getString("activity_user_id", "");
        if (!previousUserId.isEmpty() && !previousUserId.equals(newUserId)) {
            SharedPreferences.Editor editor = preferences.edit();
            for (String key : preferences.getAll().keySet()) {
                if (key.startsWith("steps_") || key.startsWith("baseline_")
                        || key.startsWith("reset_offset_") || key.startsWith("last_sensor_raw_")
                        || key.startsWith("restored_") || key.startsWith("restores_used_")
                        || key.equals("account_created_date")) {
                    editor.remove(key);
                }
            }
            editor.apply();
            steps = 0;
        }
        preferences.edit().putString("activity_user_id", newUserId).apply();
    }

    private String utcMonthKey() {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM", Locale.US);
        formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formatter.format(new Date());
    }

    private String[] utcMonthBounds() {
        Calendar month = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.set(Calendar.HOUR_OF_DAY, 0);
        month.set(Calendar.MINUTE, 0);
        month.set(Calendar.SECOND, 0);
        month.set(Calendar.MILLISECOND, 0);
        Calendar next = (Calendar) month.clone();
        next.add(Calendar.MONTH, 1);
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
        return new String[]{formatter.format(month.getTime()), formatter.format(next.getTime())};
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (stepSensor != null && hasActivityPermission()) {
            sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL);
            startStepTrackingService();
        }
        if (!userId.isEmpty() && preferences.getBoolean("pending_sync", false)) {
            syncToday(true);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (!userId.isEmpty()) syncToday(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (connectivityManager != null && networkCallback != null) {
            connectivityManager.unregisterNetworkCallback(networkCallback);
        }
        network.shutdown();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        String date = today();
        String baselineKey = "baseline_" + date;
        String resetOffsetKey = "reset_offset_" + date;
        String lastRawKey = "last_sensor_raw_" + date;
        float baseline = preferences.getFloat(baselineKey, -1f);
        sensorResetOffset = preferences.getInt(resetOffsetKey, 0);
        float lastRaw = preferences.getFloat(lastRawKey, -1f);
        if (!date.equals(preferences.getString("sensor_active_date", ""))) {
            sensorResetOffset = 0;
            baseline = event.values[0];
            preferences.edit()
                    .putString("sensor_active_date", date)
                    .putFloat(baselineKey, baseline)
                    .putFloat(lastRawKey, event.values[0])
                    .putInt(resetOffsetKey, 0)
                    .apply();
        }
        if (lastRaw >= 0 && event.values[0] < lastRaw) {
            int savedSteps = preferences.getInt(dayKey(date), 0);
            sensorResetOffset = savedSteps;
            baseline = 0f;
            preferences.edit()
                    .putFloat(baselineKey, baseline)
                    .putFloat(lastRawKey, event.values[0])
                    .putInt(resetOffsetKey, sensorResetOffset)
                    .apply();
        } else if (baseline < 0 || event.values[0] < baseline) {
            int savedSteps = preferences.getInt(dayKey(date), 0);
            if (event.values[0] < baseline && baseline >= 0) {
                sensorResetOffset = savedSteps;
                baseline = 0f;
            } else {
                sensorResetOffset = 0;
                baseline = Math.max(0, event.values[0] - savedSteps);
            }
            preferences.edit()
                    .putFloat(baselineKey, baseline)
                    .putInt(resetOffsetKey, sensorResetOffset)
                    .apply();
        }
        preferences.edit().putFloat(lastRawKey, event.values[0]).apply();
        int measured = Math.max(0,
                Math.round(event.values[0] - baseline) + sensorResetOffset);
        if (measured != steps) {
            steps = measured;
            preferences.edit().putInt(dayKey(date), steps).putBoolean("pending_sync", true).apply();
            if (stepCountText != null) stepCountText.setText(String.format(Locale.getDefault(), "%,d", steps));
            if (!userId.isEmpty()) syncToday(false);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private boolean hasActivityPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    private void startStepTrackingService() {
        if (stepSensor == null || !hasActivityPermission()) return;
        Intent intent = new Intent(this, StepTrackingService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void requestActivityPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERMISSION_REQUEST);
        } else if (stepSensor == null) {
            toast("This device does not have a step counter sensor.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            return;
        }
        if (requestCode == PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (stepSensor != null) sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL);
                showMain();
            } else {
                toast("Step tracking permission is needed to read the phone's step sensor.");
                showMain();
            }
        }
    }

    private void showAuth() {
        root.removeAllViews();
        root.setBackgroundColor(Color.rgb(244, 245, 250));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = column(0);
        page.setPadding(dp(16), dp(18), dp(16), dp(24));

        LinearLayout hero = column(8);
        hero.setMinimumHeight(dp(220));
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(24), dp(28), dp(24), dp(48));
        hero.setBackground(authGradient());

        TextView brand = text("SRUN", 15, Color.WHITE, true);
        brand.setPadding(dp(12), dp(5), dp(12), dp(5));
        brand.setBackground(roundBackground(Color.rgb(93, 95, 229), Color.rgb(93, 95, 229), 30));
        hero.addView(brand);
        hero.addView(space(10));
        hero.addView(text(signUpMode ? "Get started free." : "Welcome back.", 30, Color.WHITE, true));
        hero.addView(text(signUpMode
                ? "Build a walking habit. Keep tomorrow in reach."
                : "Sign in and keep your streak moving.", 14, 0xFFF1F3FF, false));

        LinearLayout form = card(SURFACE, 22);
        LinearLayout.LayoutParams formParams = new LinearLayout.LayoutParams(-1, -2);
        formParams.topMargin = -dp(36);
        formParams.leftMargin = dp(8);
        formParams.rightMargin = dp(8);
        form.setElevation(dp(8));

        LinearLayout tabs = row(0);
        tabs.setBackground(roundBackground(Color.rgb(244, 246, 251), Color.rgb(244, 246, 251), 12));
        TextView signInTab = text("Sign in", 14,
                signUpMode ? MUTED : Color.WHITE, true);
        signInTab.setGravity(Gravity.CENTER);
        signInTab.setPadding(dp(8), dp(12), dp(8), dp(12));
        signInTab.setBackground(signUpMode
                ? null : roundBackground(Color.rgb(96, 82, 220), Color.rgb(96, 82, 220), 10));
        signInTab.setOnClickListener(v -> {
            signUpMode = false;
            showAuth();
        });
        TextView signUpTab = text("Create account", 14,
                signUpMode ? Color.WHITE : MUTED, true);
        signUpTab.setGravity(Gravity.CENTER);
        signUpTab.setPadding(dp(8), dp(12), dp(8), dp(12));
        signUpTab.setBackground(signUpMode
                ? roundBackground(Color.rgb(96, 82, 220), Color.rgb(96, 82, 220), 10) : null);
        signUpTab.setOnClickListener(v -> {
            signUpMode = true;
            showAuth();
        });
        tabs.addView(signInTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(signUpTab, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(tabs);
        form.addView(space(12));

        if (!SupabaseClient.isConfigured()) {
            LinearLayout offline = card(Color.rgb(255, 248, 220), 12);
            offline.addView(text("Offline preview mode", 13, NAVY, true));
            offline.addView(text("Add Supabase credentials to enable cloud accounts.", 12, MUTED, false));
            form.addView(offline);
        }

        if (signUpMode) {
            nameInput = field("Enter your name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            form.addView(labeledField("Name", nameInput));
        }
        emailInput = field("you@example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        form.addView(labeledField("Email", emailInput));
        passwordInput = field(signUpMode ? "Create a password" : "Enter your password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(labeledPasswordField(passwordInput));
        if (signUpMode) {
            heightInput = field("165", InputType.TYPE_CLASS_NUMBER);
            weightInput = field("60", InputType.TYPE_CLASS_NUMBER);
            LinearLayout sizes = row(10);
            sizes.addView(labeledField("Height (cm)", heightInput), new LinearLayout.LayoutParams(0, -2, 1));
            sizes.addView(labeledField("Weight (kg)", weightInput), new LinearLayout.LayoutParams(0, -2, 1));
            form.addView(sizes);
        }

        Button submit = button(signUpMode ? "Create account" : "Sign in", 0, Color.WHITE);
        submit.setBackground(authGradient());
        LinearLayout.LayoutParams submitParams = new LinearLayout.LayoutParams(-1, dp(54));
        submitParams.topMargin = dp(6);
        form.addView(submit, submitParams);
        submit.setOnClickListener(v -> submitAuth());

        TextView footer = text(signUpMode
                ? "Already have an account? Sign in"
                : "New to SRUN? Create an account", 13, MUTED, true);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(8), 0, dp(4));
        footer.setOnClickListener(v -> {
            signUpMode = !signUpMode;
            showAuth();
        });
        form.addView(footer);

        page.addView(hero);
        page.addView(form, formParams);
        scroll.addView(page);
        root.addView(scroll);
    }

    private void submitAuth() {
        String email = value(emailInput).trim();
        String password = value(passwordInput);
        String name = signUpMode ? value(nameInput).trim() : "";
        if (email.isEmpty() || password.isEmpty() || (signUpMode && name.isEmpty())) {
            toast("Please fill in the required fields.");
            return;
        }
        int enteredHeight = numberOr(heightInput, height);
        int enteredWeight = numberOr(weightInput, weight);
        final String submittedName = name;
        emailAddress = email;
        if (signUpMode && SupabaseClient.isConfigured()) {
            setAuthButtonsEnabled(false);
            network.execute(() -> {
                try {
                    SupabaseClient.AuthResult result = SupabaseClient.signUp(email, password, submittedName,
                            enteredHeight, enteredWeight);
                    runOnUiThread(() -> {
                        finishAuth(result, submittedName, enteredHeight, enteredWeight,
                                true, new JSONArray(), 0);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        setAuthButtonsEnabled(true);
                        toast(authErrorMessage(e));
                    });
                }
            });
        } else if (!signUpMode && SupabaseClient.isConfigured()) {
            setAuthButtonsEnabled(false);
            network.execute(() -> {
                try {
                    SupabaseClient.AuthResult result = SupabaseClient.signIn(email, password);
                    runOnUiThread(() -> finishAuth(result,
                            result.name.isEmpty()
                                    ? (submittedName.isEmpty() ? email.split("@")[0] : submittedName)
                                    : result.name,
                            result.height,
                            result.weight,
                            false, new JSONArray(), 0));
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        setAuthButtonsEnabled(true);
                        toast(authErrorMessage(e));
                    });
                }
            });
        } else {
            if (!signUpMode && name.isEmpty()) name = email.split("@")[0];
            userName = name;
            height = enteredHeight;
            weight = enteredWeight;
            userId = "local-preview";
            accountCreatedDate = today();
            persistUser();
            currentPage = "Today";
            showMain();
            toast("Offline preview account created. Connect Supabase for cloud accounts.");
        }
    }

    private void setAuthButtonsEnabled(boolean enabled) {
        if (root == null) return;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof ScrollView) {
                LinearLayout form = (LinearLayout) ((ScrollView) child).getChildAt(0);
                for (int j = 0; j < form.getChildCount(); j++) {
                    if (form.getChildAt(j) instanceof Button) form.getChildAt(j).setEnabled(enabled);
                }
            }
        }
    }

    private void showEmailConfirmationCard(String email) {
                root.removeAllViews();
                root.setBackgroundColor(Color.rgb(244, 245, 250));
                ScrollView scroll = new ScrollView(this);
                scroll.setFillViewport(true);

                LinearLayout page = column(16);
                page.setPadding(dp(16), dp(18), dp(16), dp(24));

                LinearLayout hero = column(10);
                hero.setMinimumHeight(dp(210));
                hero.setGravity(Gravity.CENTER);
                hero.setPadding(dp(24), dp(28), dp(24), dp(48));
                hero.setBackground(authGradient());
                hero.addView(text("SRUN", 15, Color.WHITE, true));
                hero.addView(space(10));
                hero.addView(text("Account created!", 30, Color.WHITE, true));
                hero.addView(text("One quick step before you start.", 14, 0xFFF1F3FF, false));

                LinearLayout card = card(SURFACE, 24);
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
                cardParams.topMargin = -dp(36);
                cardParams.leftMargin = dp(8);
                cardParams.rightMargin = dp(8);
                card.setElevation(dp(8));

                TextView mailIcon = text("✉", 28, Color.WHITE, true);
                mailIcon.setGravity(Gravity.CENTER);
                mailIcon.setBackground(roundBackground(Color.rgb(96, 82, 220),
                        Color.rgb(96, 82, 220), 32));
                FrameLayout iconWrap = new FrameLayout(this);
                iconWrap.setForegroundGravity(Gravity.CENTER);
                iconWrap.addView(mailIcon, new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER));
                card.addView(iconWrap);
                card.addView(text("Check your email", 24, INK, true));
                TextView details = text("We sent a confirmation link to:\n" + email
                        + "\n\nConfirm your email, then return here to sign in.", 14, MUTED, false);
                details.setGravity(Gravity.CENTER);
                card.addView(details);

                Button signIn = button("Back to sign in", 0, Color.WHITE);
                signIn.setBackground(authGradient());
                card.addView(signIn);
                signIn.setOnClickListener(v -> {
                    signUpMode = false;
                    showAuth();
                });

                page.addView(hero);
                page.addView(card, cardParams);
                scroll.addView(page);
                root.addView(scroll);
    }

    private void finishAuth(SupabaseClient.AuthResult result, String name, int enteredHeight,
                            int enteredWeight, boolean newAccount, JSONArray history, int usedRestores) {
        clearActivityForDifferentUser(result.userId);
        userId = result.userId;
        accessToken = result.accessToken;
        userName = name;
        height = enteredHeight;
        weight = enteredWeight;
        if (result.createdDate != null && !result.createdDate.isEmpty()) {
            accountCreatedDate = result.createdDate;
        } else if (newAccount || accountCreatedDate.isEmpty()) {
            accountCreatedDate = today();
        }
        currentPage = "Today";
        if (!newAccount) applyCloudData(history, usedRestores);
        persistUser();
        if ("app-account".equals(accessToken)) {
            showMain();
            return;
        }
        network.execute(() -> {
            try {
                if (newAccount) {
                    SupabaseClient.saveProfile(accessToken, userId, userName, height, weight);
                }
                syncToday(true);
            } catch (Exception e) {
                runOnUiThread(() -> toast("Signed in, but profile sync failed: " + e.getMessage()));
            }
        });
        showMain();
    }

    private void persistUser() {
        preferences.edit().putString("name", userName).putString("user_id", userId)
                .putString("access_token", accessToken).putInt("height", height)
                .putInt("weight", weight).putString("email", emailAddress)
                .putString("account_created_date", accountCreatedDate).apply();
    }

    private void showMain() {
        root.removeAllViews();
        root.setBackgroundColor(Color.rgb(244, 245, 250));
        LinearLayout shell = column(0);
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        pageContent = column(16);
        pageContent.setPadding(dp(20), dp(20), dp(20), dp(26));
        scroll.addView(pageContent);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        renderPage();
        shell.addView(navBar());
    }

    private void renderPage() {
        pageContent.removeAllViews();
        switch (currentPage) {
            case "History": renderHistory(); break;
            case "Restore": renderRestore(); break;
            case "Profile": renderProfile(); break;
            default: renderToday();
        }
    }

    private void renderToday() {
        pageContent.addView(pageHeader("Today", "One day at a time. Keep your progress moving."));
        LinearLayout hero = card(Color.TRANSPARENT, 24);
        hero.setBackground(authGradient());
        hero.setElevation(dp(6));
        LinearLayout stepBadge = row(8);
        stepBadge.setGravity(Gravity.CENTER_VERTICAL);
        TextView shoeIcon = text("◆", 16, NAVY, true);
        shoeIcon.setGravity(Gravity.CENTER);
        shoeIcon.setBackground(roundBackground(YELLOW, YELLOW, 18));
        shoeIcon.setMinWidth(dp(36));
        shoeIcon.setMinimumHeight(dp(36));
        stepBadge.addView(shoeIcon);
        stepBadge.addView(text("DAILY STEPS", 11, 0xFFE9ECFF, true));
        hero.addView(stepBadge);
        hero.addView(text(Math.max(0, GOAL - steps) + " steps to go", 20, Color.WHITE, true));
        hero.addView(space(8));
        hero.addView(text("Your daily goal is %,d steps".replace("%,d", String.format(Locale.getDefault(), "%,d", GOAL)), 13, Color.WHITE, false));
        hero.addView(space(18));
        stepCountText = text(String.format(Locale.getDefault(), "%,d", steps), 46, Color.WHITE, true);
        stepCountText.setGravity(Gravity.CENTER);
        hero.addView(stepCountText);
        TextView sub = text("of " + String.format(Locale.getDefault(), "%,d", GOAL) + " steps", 13, Color.WHITE, false);
        sub.setGravity(Gravity.CENTER);
        hero.addView(sub);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(GOAL);
        progress.setProgress(Math.min(GOAL, steps));
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(YELLOW));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(-1, dp(10));
        progressParams.topMargin = dp(18);
        hero.addView(progress, progressParams);
        pageContent.addView(hero);

        LinearLayout stats = row(12);
        stats.addView(statCard("🔥", "Daily streak", streakDays() + " days", CORAL), new LinearLayout.LayoutParams(0, -2, 1));
        stats.addView(statCard("↻", "Restores left", restoresLeft() + " of 3", LAVENDER), new LinearLayout.LayoutParams(0, -2, 1));
        pageContent.addView(stats);

        if (stepSensor == null || !hasActivityPermission()) {
            LinearLayout sensorCard = card(SURFACE, 16);
            sensorCard.addView(text(stepSensor == null ? "Step sensor unavailable" : "Turn on step tracking",
                    17, INK, true));
            sensorCard.addView(text(stepSensor == null
                    ? "This phone does not report a step-counter sensor."
                    : "Allow physical activity access so SRUN can count your steps.", 13, MUTED, false));
            if (stepSensor != null) {
                Button allow = button("Enable step tracking", 0, Color.WHITE);
                allow.setBackground(authGradient());
                sensorCard.addView(allow);
                allow.setOnClickListener(v -> requestActivityPermission());
            }
            pageContent.addView(sensorCard);
        }
        pageContent.addView(sectionTitle("This week"));
        pageContent.addView(weekCard());
    }

    private void renderHistory() {
        pageContent.addView(pageHeader("History", "Daily steps and goal progress"));
        pageContent.addView(sectionTitle("This week"));
        pageContent.addView(weekCard());
        pageContent.addView(sectionTitle("Recent days"));
        for (int i = 0; i < 7; i++) {
            String date = dateOffset(-i);
            if (dateBeforeCreation(date)) continue;
            int count = preferences.getInt(dayKey(date), 0);
            LinearLayout item = card(SURFACE, 14);
            item.setElevation(dp(3));
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout labels = column(3);
            labels.addView(text(i == 0 ? "Today" : dayLabel(date), 15, INK, true));
            labels.addView(text(date, 12, MUTED, false));
            item.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(text(String.format(Locale.getDefault(), "%,d steps", count), 14, BLUE, true));
            pageContent.addView(item);
        }
    }

    private void renderRestore() {
        pageContent.addView(pageHeader("Restore", "Protect an eligible missed day."));
        LinearLayout card = card(Color.TRANSPARENT, 20);
        card.setBackground(authGradient());
        card.setElevation(dp(6));
        card.addView(text("Save your streak?", 24, Color.WHITE, true));
        card.addView(space(8));
        card.addView(text("Restores protect the streak for an eligible missed day. They do not add steps.", 14, Color.WHITE, false));
        card.addView(space(16));
        card.addView(text(restoresLeft() + " of 3 Restores available this month", 15, Color.WHITE, true));
        pageContent.addView(card);

        pageContent.addView(sectionTitle("The day the streak ended"));
        String streakEndDate = findStreakEndDate();
        selectedRestoreDate = streakEndDate;
        restoreDateInput = field("No eligible missed day", InputType.TYPE_NULL);
        restoreDateInput.setEnabled(false);
        if (streakEndDate.isEmpty()) {
            restoreDateInput.setText("No streak-ending missed day");
            pageContent.addView(restoreDateInput);
        } else {
            restoreDateInput.setText(streakEndDate + "  •  " + dayLabel(streakEndDate));
            pageContent.addView(restoreDateInput);
        }
        TextView hint = text("Only the missed day that ended the streak can receive this Restore.", 12, MUTED, false);
        pageContent.addView(hint);
        Button useRestore = button("Use 1 Restore", 0, Color.WHITE);
        useRestore.setBackground(authGradient());
        useRestore.setEnabled(!selectedRestoreDate.isEmpty() && restoresLeft() > 0);
        pageContent.addView(useRestore);
        useRestore.setOnClickListener(v -> applyRestore());
        TextView notNow = text("A Restore is optional. Your actual step count stays unchanged.", 13, BLUE, true);
        notNow.setGravity(Gravity.CENTER);
        pageContent.addView(notNow);
    }

    private void renderProfile() {
        pageContent.addView(pageHeader("Profile", "Keep your details up to date."));
        LinearLayout card = card(SURFACE, 18);
        card.setElevation(dp(5));
        TextView avatar = text(userName.isEmpty() ? "S" : userName.substring(0, 1).toUpperCase(Locale.US),
                22, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(roundBackground(Color.rgb(96, 82, 220), Color.rgb(96, 82, 220), 40));
        avatar.setWidth(dp(64));
        avatar.setHeight(dp(64));
        card.addView(avatar);
        card.addView(text(userName.isEmpty() ? "SRUN walker" : userName, 22, INK, true));
        card.addView(text(emailAddress.isEmpty() ? "Email saved with your account" : emailAddress, 14, MUTED, false));
        card.addView(space(12));
        LinearLayout profileFields = row(10);
        profileHeightInput = field(String.valueOf(height), InputType.TYPE_CLASS_NUMBER);
        profileWeightInput = field(String.valueOf(weight), InputType.TYPE_CLASS_NUMBER);
        profileHeightInput.setEnabled(false);
        profileWeightInput.setEnabled(false);
        profileFields.addView(labeledField("Height (cm)", profileHeightInput),
                new LinearLayout.LayoutParams(0, -2, 1));
        profileFields.addView(labeledField("Weight (kg)", profileWeightInput),
                new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(profileFields);

        Button editProfile = button("Edit", 0, Color.WHITE);
        editProfile.setBackground(authGradient());
        card.addView(editProfile);
        final boolean[] editingProfile = {false};
        editProfile.setOnClickListener(v -> {
            if (!editingProfile[0]) {
                editingProfile[0] = true;
                profileHeightInput.setEnabled(true);
                profileWeightInput.setEnabled(true);
                profileHeightInput.requestFocus();
                editProfile.setText("Save");
                return;
            }
            int newHeight = numberOr(profileHeightInput, height);
            int newWeight = numberOr(profileWeightInput, weight);
            if (newHeight < 50 || newHeight > 260 || newWeight < 10 || newWeight > 500) {
                toast("Enter a valid height and weight.");
                return;
            }
            height = newHeight;
            weight = newWeight;
            profileHeightInput.setText(String.valueOf(height));
            profileWeightInput.setText(String.valueOf(weight));
            profileHeightInput.setEnabled(false);
            profileWeightInput.setEnabled(false);
            editingProfile[0] = false;
            persistUser();
            if ("app-account".equals(accessToken)) {
                network.execute(() -> {
                    try {
                        SupabaseClient.updateAppProfile(userId, height, weight);
                    } catch (Exception error) {
                        runOnUiThread(() -> toast("Saved on this device, but cloud update failed: "
                                + error.getMessage()));
                    }
                });
            }
            renderPage();
            toast("Height and weight saved.");
        });
        card.addView(text("Daily step goal   " + String.format(Locale.getDefault(), "%,d", GOAL), 15, INK, false));
        card.addView(space(10));
        card.addView(text(SupabaseClient.isConfigured()
                ? ("app-account".equals(accessToken)
                        ? "App account — Supabase data sync not used"
                        : (accessToken.isEmpty() ? "Supabase configured" : "Cloud sync enabled"))
                : "Offline preview — add Supabase credentials to sync", 12, MUTED, false));
        pageContent.addView(card);

        LinearLayout sensorCard = card(SURFACE, 18);
        sensorCard.setElevation(dp(5));
        sensorCard.addView(text("Device permissions", 20, INK, true));
        sensorCard.addView(text("Step counter sensor", 13, MUTED, true));

        boolean sensorAvailable = stepSensor != null;
        boolean sensorGranted = hasActivityPermission();
        int sensorStatusColor = sensorAvailable && sensorGranted ? GREEN : CORAL;
        TextView sensorStatus = text(sensorAvailable
                ? (sensorGranted ? "Allowed — step tracking is active" : "Not allowed — tap below to enable")
                : "Unavailable — this device has no step-counter sensor", 14, sensorStatusColor, true);
        sensorCard.addView(sensorStatus);

        if (sensorAvailable) {
            Button sensorPermission = button(sensorGranted ? "Sensor permission enabled" : "Allow sensor access",
                    0, sensorGranted ? INK : Color.WHITE);
            if (!sensorGranted) {
                sensorPermission.setBackground(authGradient());
            } else {
                sensorPermission.setEnabled(false);
            }
            sensorCard.addView(sensorPermission);
            sensorPermission.setOnClickListener(v -> requestActivityPermission());
        }
        pageContent.addView(sensorCard);

        LinearLayout bmiCard = card(SURFACE, 18);
        bmiCard.setElevation(dp(5));
        bmiCard.addView(text("BMI check", 20, INK, true));
        bmiCard.addView(text("Update your height and weight to calculate your BMI.", 13, MUTED, false));

        LinearLayout bmiFields = row(10);
        EditText bmiHeight = field(String.valueOf(height), InputType.TYPE_CLASS_NUMBER);
        EditText bmiWeight = field(String.valueOf(weight), InputType.TYPE_CLASS_NUMBER);
        bmiFields.addView(labeledField("Height (cm)", bmiHeight),
                new LinearLayout.LayoutParams(0, -2, 1));
        bmiFields.addView(labeledField("Weight (kg)", bmiWeight),
                new LinearLayout.LayoutParams(0, -2, 1));
        bmiCard.addView(bmiFields);

        TextView bmiResult = text("", 15, INK, true);
        updateBmiCard(bmiResult);
        bmiCard.addView(bmiResult);

        Button calculateBmi = button("Calculate BMI", 0, Color.WHITE);
        calculateBmi.setBackground(authGradient());
        bmiCard.addView(calculateBmi);
        calculateBmi.setOnClickListener(v -> {
            int enteredHeight = numberOr(bmiHeight, 0);
            int enteredWeight = numberOr(bmiWeight, 0);
            if (enteredHeight < 50 || enteredHeight > 260 || enteredWeight < 10 || enteredWeight > 500) {
                toast("Enter a valid height and weight.");
                return;
            }
            updateBmiCard(bmiResult, enteredHeight, enteredWeight);
        });
        pageContent.addView(bmiCard);

        Button logout = button("Sign out", 0, Color.WHITE);
        logout.setBackground(authGradient());
        pageContent.addView(logout);
        logout.setOnClickListener(v -> {
            preferences.edit().remove("user_id").remove("access_token").apply();
            userId = "";
            accessToken = "";
            signUpMode = false;
            showAuth();
        });
    }

    private void applyRestore() {
        String missedDate = selectedRestoreDate;
        if (missedDate.isEmpty() || missedDate.equals(today())) {
            toast("There is no eligible streak-ending missed day.");
            return;
        }
        try {
            SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed = parser.parse(missedDate);
            Date parsedToday = parser.parse(today());
            long daysOld = (parsedToday.getTime() - parsed.getTime()) / (24L * 60 * 60 * 1000);
            if (daysOld < 1 || daysOld > 7 || preferences.getInt(dayKey(missedDate), 0) >= GOAL) {
                toast("That date is not eligible. Choose a missed day from the past 7 days.");
                return;
            }
            if (preferences.getBoolean("restored_" + missedDate, false)) {
                toast("This date already has a Restore.");
                return;
            }
            if (restoresLeft() <= 0) {
                toast("You have used all 3 Restores for this month.");
                return;
            }
            if (!accessToken.isEmpty() && !"app-account".equals(accessToken)) {
                network.execute(() -> {
                    try {
                        SupabaseClient.useRestore(accessToken, missedDate);
                        runOnUiThread(() -> recordRestore(missedDate));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast(e.getMessage()));
                    }
                });
            } else {
                recordRestore(missedDate);
            }
        } catch (Exception e) {
            toast("Use a date in YYYY-MM-DD format.");
        }
    }

    private void recordRestore(String missedDate) {
        preferences.edit().putBoolean("restored_" + missedDate, true).apply();
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(System.currentTimeMillis());
        String month = utcMonthKey();
        int used = preferences.getInt("restores_used_" + month, 0) + 1;
        preferences.edit().putInt("restores_used_" + month, used).apply();
        toast("Restore used. Your step count has not changed.");
        renderPage();
    }

    private String findStreakEndDate() {
        for (int offset = -1; offset >= -365; offset--) {
            String date = dateOffset(offset);
            if (dateBeforeCreation(date)) break;
            boolean success = preferences.getInt(dayKey(date), 0) >= GOAL
                    || preferences.getBoolean("restored_" + date, false);
            if (!success
                    && !preferences.getBoolean("restored_" + date, false)
                    && offset >= -7) {
                return date;
            }
            if (!success) break;
        }
        return "";
    }

    private long parseDateMillis(String date) {
        try {
            SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed = formatter.parse(date);
            return parsed == null ? 0 : parsed.getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private boolean isConnected() {
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            Network network = connectivityManager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities capabilities =
                    connectivityManager.getNetworkCapabilities(network);
            return capabilities != null && capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }
        android.net.NetworkInfo info = connectivityManager.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    private void registerConnectivityCallback() {
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null
                || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    if (!userId.isEmpty()) syncToday(true);
                });
            }

            @Override
            public void onLost(Network network) {
                preferences.edit().putBoolean("pending_sync", true).apply();
            }
        };
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
    }

    private void syncToday(boolean force) {
        if (accessToken.isEmpty() || userId.isEmpty()
                || userId.equals("local-preview") || !isConnected()) {
            preferences.edit().putBoolean("pending_sync", true).apply();
            return;
        }
        String token = accessToken;
        String id = userId;
        String date = today();
        int count = steps;
        if (!preferences.getBoolean("pending_sync", false) && !force) return;
        if (!force && Math.abs(count - lastSyncedSteps) < 100
                && !(count >= GOAL && lastSyncedSteps < GOAL)) return;
        lastSyncedSteps = count;
        network.execute(() -> {
            try {
                if ("app-account".equals(token)) {
                    SupabaseClient.saveAppDailySteps(id, date, count, GOAL);
                } else {
                    SupabaseClient.saveDailySteps(token, id, date, count, GOAL);
                }
                preferences.edit().putBoolean("pending_sync", false).apply();
            } catch (Exception e) {
                runOnUiThread(() -> {
                    lastSyncedSteps = -1;
                    toast("Step sync failed: " + e.getMessage());
                });
            }
        });
    }

    private int restoresLeft() {
        return Math.max(0, 3 - preferences.getInt("restores_used_" + utcMonthKey(), 0));
    }

    private int streakDays() {
        int streak = 0;
        int firstOffset = (preferences.getInt(dayKey(today()), 0) >= GOAL
                || preferences.getBoolean("restored_" + today(), false)) ? 0 : -1;
        for (int offset = firstOffset; offset > -365; offset--) {
            String date = dateOffset(offset);
            if (dateBeforeCreation(date)) break;
            if (preferences.getInt(dayKey(date), 0) >= GOAL || preferences.getBoolean("restored_" + date, false)) {
                streak++;
            } else {
                break;
            }
        }
        return streak;
    }

    private LinearLayout weekCard() {
        LinearLayout card = card(SURFACE, 16);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.BOTTOM);
        String[] dayNames = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        Calendar calendar = Calendar.getInstance();
        int todayIndex = calendar.get(Calendar.DAY_OF_WEEK) - 1;
        for (int i = 0; i < 7; i++) {
            int offset = i - todayIndex;
            String date = dateOffset(offset);
            if (dateBeforeCreation(date)) {
                LinearLayout placeholder = column(8);
                placeholder.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                placeholder.addView(new View(this), new LinearLayout.LayoutParams(dp(26), dp(8)));
                TextView day = text(dayNames[i], 10, MUTED, i == todayIndex);
                day.setGravity(Gravity.CENTER);
                placeholder.addView(day);
                card.addView(placeholder, new LinearLayout.LayoutParams(0, dp(120), 1));
                continue;
            }
            int count = preferences.getInt(dayKey(date), 0);
            LinearLayout barColumn = column(8);
            barColumn.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            TextView value = text(count == 0 ? "" : formatSteps(count), 9, MUTED, false);
            value.setGravity(Gravity.CENTER);
            barColumn.addView(value);
            View bar = new View(this);
            int barHeight = count == 0 ? 8 : dp(Math.max(14, (int) (75f * Math.min(count, GOAL) / GOAL)));
            bar.setBackgroundColor(count >= GOAL ? GREEN : (count > 0 ? YELLOW : 0xFFE4E7F1));
            barColumn.addView(bar, new LinearLayout.LayoutParams(dp(26), barHeight));
            TextView day = text(dayNames[i], 10, i == todayIndex ? BLUE : MUTED, i == todayIndex);
            day.setGravity(Gravity.CENTER);
            barColumn.addView(day);
            card.addView(barColumn, new LinearLayout.LayoutParams(0, dp(120), 1));
        }
        return card;
    }

    private View navBar() {
        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setBackgroundColor(Color.rgb(244, 245, 250));
        wrapper.setPadding(dp(14), dp(6), dp(14), dp(8));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(roundBackground(Color.WHITE, Color.rgb(232, 234, 244), 24));
        bar.setElevation(dp(10));
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        String[] items = {"Today", "History", "Restore", "Profile"};
        int[] iconResources = {
                R.drawable.ic_nav_today,
                R.drawable.ic_nav_history,
                R.drawable.ic_nav_restore,
                R.drawable.ic_nav_profile
        };
        for (int i = 0; i < items.length; i++) {
            String item = items[i];
            boolean active = item.equals(currentPage);
            LinearLayout nav = column(2);
            nav.setGravity(Gravity.CENTER);
            nav.setPadding(dp(4), dp(7), dp(4), dp(7));
            if (active) {
                nav.setBackground(roundBackground(Color.rgb(96, 82, 220),
                        Color.rgb(96, 82, 220), 16));
                nav.animate().cancel();
                nav.setScaleX(0.96f);
                nav.setScaleY(0.96f);
            }

            ImageView icon = new ImageView(this);
            icon.setImageResource(iconResources[i]);
            icon.setColorFilter(active ? Color.WHITE : MUTED);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            icon.setGravity(Gravity.CENTER);
            nav.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView label = text(item, 10, active ? Color.WHITE : MUTED, true);
            label.setGravity(Gravity.CENTER);
            nav.addView(label);

            bar.addView(nav, new LinearLayout.LayoutParams(0, dp(48), 1));
            nav.setOnClickListener(v -> {
                currentPage = item;
                renderPage();
                View parent = (View) wrapper.getParent();
                if (parent instanceof LinearLayout) {
                    LinearLayout shell = (LinearLayout) parent;
                    shell.removeView(wrapper);
                    shell.addView(navBar());
                }
            });
        }
        wrapper.addView(bar, new FrameLayout.LayoutParams(-1, dp(58), Gravity.CENTER));
        return wrapper;
    }

    private LinearLayout statCard(String icon, String title, String value, int accent) {
        LinearLayout card = card(SURFACE, 14);
        card.setElevation(dp(4));

        LinearLayout heading = row(8);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView iconBadge = text(icon, 15, Color.WHITE, true);
        iconBadge.setGravity(Gravity.CENTER);
        iconBadge.setBackground(roundBackground(accent, accent, 18));
        iconBadge.setMinWidth(dp(34));
        iconBadge.setMinimumHeight(dp(34));
        heading.addView(iconBadge);
        heading.addView(text(title, 12, MUTED, true));
        card.addView(heading);
        card.addView(text(value, 19, INK, true));
        return card;
    }

    private LinearLayout pageHeader(String title, String subtitle) {
        LinearLayout header = column(4);
        TextView brand = text("SRUN", 12, Color.rgb(96, 82, 220), true);
        brand.setPadding(0, 0, 0, dp(4));
        header.addView(brand);
        header.addView(text(title, 29, INK, true));
        header.addView(text(subtitle, 14, MUTED, false));
        header.setPadding(0, 0, 0, dp(4));
        return header;
    }

    private LinearLayout labeledField(String label, EditText editText) {
        LinearLayout block = column(6);
        block.addView(text(label, 12, INK, true));
        block.addView(editText);
        return block;
    }

    private LinearLayout labeledPasswordField(EditText passwordField) {
        LinearLayout block = column(6);
        block.addView(text("Password", 12, INK, true));
        passwordField.setPadding(dp(13), dp(10), dp(68), dp(10));

        FrameLayout passwordRow = new FrameLayout(this);
        passwordRow.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        passwordRow.addView(passwordField,
                new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));

        TextView toggle = text("SHOW", 12, Color.rgb(96, 82, 220), true);
        toggle.setPadding(dp(12), dp(10), dp(12), dp(10));
        FrameLayout.LayoutParams toggleParams =
                new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL);
        toggleParams.rightMargin = dp(2);
        passwordRow.addView(toggle, toggleParams);
        final boolean[] visible = {false};
        toggle.setOnClickListener(v -> {
            visible[0] = !visible[0];
            passwordField.setInputType(visible[0]
                    ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            passwordField.setSelection(passwordField.getText().length());
            toggle.setText(visible[0] ? "HIDE" : "SHOW");
        });

        block.addView(passwordRow);
        return block;
    }

    private EditText field(String hint, int inputType) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setTextColor(INK);
        edit.setHintTextColor(0xFF8992A8);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setPadding(dp(13), dp(10), dp(13), dp(10));
        edit.setBackground(roundBackground(SURFACE, 0xFFD8DCE7, 12));
        return edit;
    }

    private TextView sectionTitle(String value) {
        TextView title = text(value, 19, INK, true);
        title.setPadding(0, dp(6), 0, 0);
        return title;
    }

    private LinearLayout card(int color, int padding) {
        LinearLayout card = column(10);
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        card.setBackground(roundBackground(color, color, 18));
        return card;
    }

    private LinearLayout column(int gapDp) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setClipToPadding(false);
        if (gapDp > 0) {
            layout.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
            layout.setDividerDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT) {
                @Override public int getIntrinsicHeight() { return dp(gapDp); }
            });
        }
        return layout;
    }

    private LinearLayout row(int gapDp) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        if (gapDp > 0) {
            layout.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
            layout.setDividerDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT) {
                @Override public int getIntrinsicWidth() { return dp(gapDp); }
            });
        }
        return layout;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private Button button(String label, int background, int foreground) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(foreground);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(roundBackground(background, background, 14));
        return button;
    }

    private android.graphics.drawable.GradientDrawable roundBackground(int fill, int stroke, int radius) {
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (fill != stroke) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private android.graphics.drawable.GradientDrawable authGradient() {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[]{Color.rgb(76, 95, 226), Color.rgb(126, 74, 229)});
        drawable.setCornerRadius(dp(24));
        return drawable;
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int numberOr(EditText input, int fallback) {
        if (input == null || value(input).trim().isEmpty()) return fallback;
        try {
            return Integer.parseInt(value(input).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void updateBmiCard(TextView bmiResult) {
        if (height < 50 || height > 260 || weight < 10 || weight > 500) {
            bmiResult.setText("Enter valid height and weight.");
            bmiResult.setTextColor(CORAL);
            return;
        }
        double meters = height / 100.0;
        double bmi = weight / (meters * meters);
        String category;
        int categoryColor;
        if (bmi < 18.5) {
            category = "Underweight";
            categoryColor = Color.rgb(75, 145, 230);
        } else if (bmi < 25.0) {
            category = "Healthy range";
            categoryColor = GREEN;
        } else if (bmi < 30.0) {
            category = "Overweight";
            categoryColor = YELLOW;
        } else {
            category = "Obesity range";
            categoryColor = CORAL;
        }
        bmiResult.setText(String.format(Locale.US, "BMI %.1f  •  %s", bmi, category));
        bmiResult.setTextColor(categoryColor);
    }

    private void updateBmiCard(TextView bmiResult, int inputHeight, int inputWeight) {
        if (inputHeight < 50 || inputHeight > 260 || inputWeight < 10 || inputWeight > 500) {
            bmiResult.setText("Enter valid height and weight.");
            bmiResult.setTextColor(CORAL);
            return;
        }
        double meters = inputHeight / 100.0;
        double bmi = inputWeight / (meters * meters);
        String category;
        int categoryColor;
        if (bmi < 18.5) {
            category = "Underweight";
            categoryColor = Color.rgb(75, 145, 230);
        } else if (bmi < 25.0) {
            category = "Healthy range";
            categoryColor = GREEN;
        } else if (bmi < 30.0) {
            category = "Overweight";
            categoryColor = YELLOW;
        } else {
            category = "Obesity range";
            categoryColor = CORAL;
        }
        bmiResult.setText(String.format(Locale.US, "BMI %.1f  •  %s", bmi, category));
        bmiResult.setTextColor(categoryColor);
    }

    private String value(EditText input) {
        return input == null ? "" : input.getText().toString();
    }

    private String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private String dateOffset(int offset) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, offset);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.getTime());
    }

    private boolean dateBeforeCreation(String date) {
        if (accountCreatedDate == null || accountCreatedDate.isEmpty()) return false;
        return date.compareTo(accountCreatedDate) < 0;
    }

    private String dayKey(String date) {
        return "steps_" + date;
    }

    private String dayLabel(String date) {
        try {
            Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date);
            return new SimpleDateFormat("EEEE", Locale.getDefault()).format(parsed);
        } catch (Exception e) {
            return date;
        }
    }

    private String formatSteps(int count) {
        if (count >= 1000) return String.format(Locale.getDefault(), "%.1fk", count / 1000f);
        return String.valueOf(count);
    }

    private void toast(String message) {
        Toast.makeText(this, message == null ? "Something went wrong." : message, Toast.LENGTH_LONG).show();
    }

    private String authErrorMessage(Exception error) {
        String message = error == null || error.getMessage() == null
                ? "" : error.getMessage().toLowerCase(Locale.US);
        if (message.contains("email not confirmed") || message.contains("confirm your email")
                || message.contains("confirmation")) {
            return "Email not confirmed. Open the confirmation link in your inbox, then sign in again.";
        }
        if (message.contains("invalid login credentials")) {
            return "Email or password is incorrect.";
        }
        if (message.contains("unable to resolve host") || message.contains("failed to connect")) {
            return "Unable to reach Supabase. Check your internet connection.";
        }
        return error == null || error.getMessage() == null
                ? "Authentication failed." : error.getMessage();
    }
}
