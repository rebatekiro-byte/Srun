package com.example.srun;

import org.json.JSONArray;
import org.json.JSONObject;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.Dialog;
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
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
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
import java.util.Map;
import java.util.HashMap;

import com.caverock.androidsvg.SVG;
import com.caverock.androidsvg.SVGParseException;
import android.graphics.drawable.PictureDrawable;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    private static final int DEFAULT_GOAL = 5000;
    private static final int MIN_GOAL = 100;
    private static final int MAX_GOAL = 100000;
    private static final int PERMISSION_REQUEST = 41;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 42;
    private static final String ONBOARDING_COMPLETED_KEY = "onboarding_completed";
    private static final String ONBOARDING_GOAL_KEY = "onboarding_daily_goal";
    private static final String DARK_MODE_KEY = "dark_mode";
    private int NAVY;
    private int BLUE;
    private int YELLOW;
    private int ORANGE;
    private int INK;
    private int MUTED;
    private int SURFACE;
    private int GREEN;
    private int LAVENDER;
    private int CORAL;
    private int BACKGROUND;
    private int SUBTLE_SURFACE;
    private int OUTLINE;
    private int ACCENT_SOFT;

    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Map<String, android.graphics.drawable.Drawable> onboardingIconCache =
            new HashMap<>();
    private SharedPreferences preferences;
    private SensorManager sensorManager;
    private Sensor stepSensor;
    private Sensor stepDetector;
    private String currentPage = "Today";
    private boolean signUpMode = true;
    private boolean darkMode;
    private String userName = "";
    private String emailAddress = "";
    private String userId = "";
    private String accessToken = "";
    private String accountCreatedDate = "";
    private int steps;
    private int lastSyncedSteps = -1;
    private int height = 165;
    private int weight = 60;
    private int age = 25;
    private int dailyGoal = DEFAULT_GOAL;
    private EditText nameInput;
    private EditText emailInput;
    private EditText passwordInput;
    private EditText heightInput;
    private EditText weightInput;
    private EditText ageInput;
    private EditText profileHeightInput;
    private EditText profileWeightInput;
    private EditText profileAgeInput;
    private EditText profileGoalInput;
    private EditText restoreDateInput;
    private String selectedRestoreDate = "";
    private FrameLayout root;
    private LinearLayout pageContent;
    private TextView stepCountText;
    private int sensorResetOffset = 0;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private SharedPreferences.OnSharedPreferenceChangeListener stepPreferenceListener;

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
        darkMode = preferences.getBoolean(DARK_MODE_KEY, false);
        applyThemePalette();
        updateSystemBarAppearance();
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        userName = preferences.getString("name", "");
        emailAddress = preferences.getString("email", "");
        userId = preferences.getString("user_id", "");
        accessToken = preferences.getString("access_token", "");
        accountCreatedDate = preferences.getString("account_created_date", today());
        height = preferences.getInt("height", 165);
        weight = preferences.getInt("weight", 60);
        age = preferences.getInt("age", 25);
        boolean hasSavedGoal = preferences.contains("daily_goal");
        dailyGoal = preferences.getInt("daily_goal",
                calculateSuggestedStepGoal());
        if (!hasSavedGoal || dailyGoal < MIN_GOAL || dailyGoal > MAX_GOAL) {
            dailyGoal = calculateSuggestedStepGoal();
            preferences.edit().putInt("daily_goal", dailyGoal).apply();
        }
        steps = preferences.getInt(dayKey(today()), 0);
        stepPreferenceListener = (prefs, key) -> {
            if (dayKey(today()).equals(key)) {
                steps = prefs.getInt(key, 0);
                runOnUiThread(() -> {
                    if ("Today".equals(currentPage) && pageContent != null) {
                        renderPage();
                    } else if (stepCountText != null) {
                        stepCountText.setText(
                                String.format(Locale.getDefault(), "%,d", steps));
                    }
                });
            }
        };
        preferences.registerOnSharedPreferenceChangeListener(stepPreferenceListener);
        showSplash();
        registerConnectivityCallback();
        startStepTrackingService();
    }

    private void applyThemePalette() {
        if (darkMode) {
            NAVY = Color.rgb(38, 53, 143);
            BLUE = Color.rgb(0, 169, 223);
            YELLOW = BLUE;
            ORANGE = Color.rgb(231, 68, 62);
            INK = Color.rgb(239, 243, 250);
            MUTED = Color.rgb(166, 179, 198);
            SURFACE = Color.rgb(29, 39, 56);
            GREEN = BLUE;
            LAVENDER = ORANGE;
            CORAL = ORANGE;
            BACKGROUND = Color.rgb(15, 23, 38);
            SUBTLE_SURFACE = Color.rgb(37, 49, 68);
            OUTLINE = Color.rgb(55, 69, 90);
            ACCENT_SOFT = Color.rgb(27, 55, 72);
        } else {
            NAVY = Color.rgb(38, 53, 143);
            BLUE = Color.rgb(0, 169, 223);
            YELLOW = BLUE;
            ORANGE = Color.rgb(231, 68, 62);
            INK = Color.rgb(24, 35, 63);
            MUTED = Color.rgb(111, 124, 145);
            SURFACE = Color.WHITE;
            GREEN = BLUE;
            LAVENDER = ORANGE;
            CORAL = ORANGE;
            BACKGROUND = Color.rgb(246, 249, 251);
            SUBTLE_SURFACE = Color.rgb(233, 245, 250);
            OUTLINE = Color.rgb(218, 228, 236);
            ACCENT_SOFT = Color.rgb(225, 245, 251);
        }
    }

    private void updateSystemBarAppearance() {
        androidx.core.view.WindowInsetsControllerCompat controller =
                new androidx.core.view.WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(!darkMode);
        controller.setAppearanceLightNavigationBars(!darkMode);
    }

    private void showSplash() {
        root.removeAllViews();
        root.setBackgroundColor(BACKGROUND);
        FrameLayout splash = new FrameLayout(this);
        splash.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.srun_runner_logo);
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
                        if (!preferences.getBoolean(ONBOARDING_COMPLETED_KEY, false)) {
                            if (!userId.isEmpty()) {
                                showOnboarding(0);
                            } else {
                                showAuth();
                            }
                        } else if (!userId.isEmpty()) {
                            currentPage = "Today";
                            showMain();
                            requestLaunchPermissionsIfNeeded();
                        } else {
                            showAuth();
                            requestLaunchPermissionsIfNeeded();
                        }
                    }).start();
        }, 1100);
    }

    private void showOnboarding(int page) {
        root.removeAllViews();
        root.setBackgroundColor(page == 0 ? BACKGROUND : NAVY);

        if (page == 0) {
            showWelcomeOnboarding();
        } else if (page == 1) {
            showMotionOnboarding();
        } else if (page == 2) {
            showGoalOnboarding();
        } else {
            showStepsOnboarding();
        }
    }

    private void addOnboardingProgress(LinearLayout page, int activeSegments, int totalSegments) {
        LinearLayout progress = row(8);
        progress.setGravity(Gravity.CENTER);
        progress.setPadding(dp(28), dp(28), dp(28), dp(8));
        for (int i = 0; i < totalSegments; i++) {
            View segment = new View(this);
            segment.setBackground(roundBackground(
                    i < activeSegments
                            ? BLUE
                            : (page.getBackground() == null
                            ? OUTLINE
                            : SUBTLE_SURFACE),
                    Color.TRANSPARENT, 3));
            progress.addView(segment, new LinearLayout.LayoutParams(0, dp(5), 1));
        }
        page.addView(progress);
    }

    private void showWelcomeOnboarding() {
        root.setBackgroundColor(BACKGROUND);
        LinearLayout page = column(16);
        page.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        page.setPadding(dp(24), dp(20), dp(24), dp(28));
        addOnboardingProgress(page, 1, 4);

        TextView eyebrow = text("YOUR WALKING JOURNEY", 12, BLUE, true);
        eyebrow.setLetterSpacing(0.12f);
        page.addView(eyebrow);
        page.addView(text("Small steps.\nReal progress.", 36, INK, true));

        LinearLayout visual = card(ACCENT_SOFT, 20);
        visual.setMinimumHeight(dp(260));
        visual.setGravity(Gravity.CENTER);
        visual.setElevation(dp(2));
        FrameLayout ring = new FrameLayout(this);
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(190), dp(190)));
        ring.setBackground(roundBackground(SUBTLE_SURFACE,
                SUBTLE_SURFACE, 95));
        View runner = onboardingIcon("mdi:run", "26358f", 112);
        ring.addView(runner, new FrameLayout.LayoutParams(dp(112), dp(112), Gravity.CENTER));
        visual.addView(ring);
        page.addView(visual);

        View spacer = new View(this);
        page.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(text("SRUN turns everyday walking into a clear, encouraging habit.",
                16, MUTED, false));
        Button button = onboardingButton("Build my plan", NAVY, Color.WHITE);
        button.setOnClickListener(v -> showOnboarding(1));
        page.addView(button);
        root.addView(page);
    }

    private void showMotionOnboarding() {
        root.setBackgroundColor(BACKGROUND);
        LinearLayout page = column(16);
        page.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        page.setPadding(dp(24), dp(20), dp(24), dp(28));
        addOnboardingProgress(page, 2, 4);
        page.addView(text("One permission", 36, INK, true));
        page.addView(text("Let SRUN read motion data so every walk can be measured automatically.",
                16, MUTED, false));

        LinearLayout panel = card(Color.WHITE, 18);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(24), dp(34), dp(24), dp(34));
        panel.setElevation(dp(5));
        View sensor = onboardingIcon("mdi:motion-sensor", "00a9df", 116);
        panel.addView(sensor, new LinearLayout.LayoutParams(dp(116), dp(116)));
        panel.addView(space(12));
        panel.addView(text("Motion and fitness", 20, INK, true));
        panel.addView(text("Used only to track steps", 14, MUTED, false));
        page.addView(panel);

        View spacer = new View(this);
        page.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        Button button = onboardingButton("Allow motion access", NAVY, Color.WHITE);
        button.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERMISSION_REQUEST);
            }
            showOnboarding(2);
        });
        page.addView(button);
        root.addView(page);
    }

    private void showGoalOnboarding() {
        root.setBackgroundColor(BACKGROUND);
        LinearLayout page = column(12);
        page.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        page.setPadding(dp(24), dp(20), dp(24), dp(28));
        addOnboardingProgress(page, 3, 4);
        page.addView(text("What would you like\nto focus on?", 32, INK, true));
        page.addView(text("Choose the reason that feels closest.", 15, MUTED, false));

        String[] labels = {"Daily consistency", "More active minutes", "Training for a run", "Better overall health", "Reach a weight goal"};
        String[] iconNames = {"mdi:calendar-check", "mdi:shoe-print", "mdi:run-fast", "mdi:heart-pulse", "mdi:scale-bathroom"};
        int[] goals = {5000, 7000, 10000, 7000, 8000};
        java.util.ArrayList<LinearLayout> options = new java.util.ArrayList<>();
        java.util.ArrayList<String> selectedGoals = new java.util.ArrayList<>();
        String savedGoals = preferences.getString("selected_goals", "");
        if (!savedGoals.isEmpty()) {
            for (String savedGoal : savedGoals.split(",")) {
                if (!savedGoal.trim().isEmpty()) selectedGoals.add(savedGoal.trim());
            }
        }
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout option = row(14);
            option.setMinimumHeight(dp(68));
            option.setGravity(Gravity.CENTER_VERTICAL);
            option.setBackground(roundBackground(SURFACE, OUTLINE, 16));
            option.setPadding(dp(14), dp(10), dp(16), dp(10));
            option.setElevation(dp(2));
            FrameLayout iconBox = new FrameLayout(this);
            iconBox.setBackground(roundBackground(ACCENT_SOFT,
                    ACCENT_SOFT, 12));
            View icon = onboardingIcon(iconNames[i], "00a9df", 32);
            iconBox.addView(icon, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
            option.addView(iconBox, new LinearLayout.LayoutParams(dp(46), dp(46)));
            option.addView(text(labels[i], 17, INK, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            options.add(option);
            if (selectedGoals.contains(labels[i])) {
                option.setBackground(roundBackground(ACCENT_SOFT,
                        BLUE, 16));
            }
            page.addView(option);
            option.setOnClickListener(v -> {
                if (selectedGoals.contains(labels[index])) {
                    selectedGoals.remove(labels[index]);
                    option.setBackground(roundBackground(SURFACE,
                            OUTLINE, 16));
                } else {
                    selectedGoals.add(labels[index]);
                    option.setBackground(roundBackground(ACCENT_SOFT,
                            BLUE, 16));
                }
                if (!selectedGoals.isEmpty()) {
                    int highestGoal = goals[0];
                    for (int j = 0; j < labels.length; j++) {
                        if (selectedGoals.contains(labels[j])) highestGoal = goals[j];
                    }
                    preferences.edit().putInt(ONBOARDING_GOAL_KEY, highestGoal).apply();
                }
            });
        }

        View spacer = new View(this);
        page.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        Button button = onboardingButton("Continue", NAVY, Color.WHITE);
        button.setOnClickListener(v -> {
            if (selectedGoals.isEmpty()) {
                toast("Choose at least one goal.");
                return;
            }
            String joinedGoals = String.join(",", selectedGoals);
            preferences.edit().putString("selected_goals", joinedGoals).apply();
            showOnboarding(3);
        });
        page.addView(button);
        root.addView(page);
    }

    private void showStepsOnboarding() {
        root.setBackgroundColor(BACKGROUND);
        LinearLayout page = column(16);
        page.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        page.setPadding(dp(24), dp(20), dp(24), dp(28));
        addOnboardingProgress(page, 4, 4);
        page.addView(text("Set a daily target", 32, INK, true));
        page.addView(text("Choose a pace that is challenging, but realistic.", 15, MUTED, false));

        int suggested = preferences.getInt(ONBOARDING_GOAL_KEY, calculateSuggestedStepGoal());
        if (suggested < MIN_GOAL) suggested = calculateSuggestedStepGoal();
        final int suggestedGoal = suggested;
        LinearLayout goalCard = card(Color.WHITE, 22);
        goalCard.setElevation(dp(5));
        goalCard.setGravity(Gravity.CENTER);
        goalCard.setPadding(dp(20), dp(26), dp(20), dp(26));
        View target = onboardingIcon("mdi:bullseye-arrow", "557b91", 76);
        goalCard.addView(target, new LinearLayout.LayoutParams(dp(76), dp(76)));
        TextView goalValue = text(String.format(Locale.getDefault(), "%,d", suggestedGoal), 48, INK, true);
        goalValue.setGravity(Gravity.CENTER);
        goalCard.addView(goalValue);
        goalCard.addView(text("steps per day", 15, MUTED, true));
        goalCard.addView(text(suggestedGoalReason(suggestedGoal),
                12, MUTED, false));
        page.addView(goalCard);

        View spacer = new View(this);
        page.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        Button button = onboardingButton("Save and finish", NAVY, Color.WHITE);
        button.setOnClickListener(v -> {
            int savedGoal = preferences.getInt(ONBOARDING_GOAL_KEY, suggestedGoal);
            int finalGoal = savedGoal < MIN_GOAL || savedGoal > MAX_GOAL ? suggestedGoal : savedGoal;
            dailyGoal = finalGoal;
            preferences.edit()
                    .putInt("daily_goal", finalGoal)
                    .putBoolean(ONBOARDING_COMPLETED_KEY, true)
                    .apply();
            java.util.ArrayList<String> chosenGoals = new java.util.ArrayList<>();
            String selectedGoalsText = preferences.getString("selected_goals", "");
            if (!selectedGoalsText.isEmpty()) {
                for (String goalName : selectedGoalsText.split(",")) {
                    if (!goalName.trim().isEmpty()) chosenGoals.add(goalName.trim());
                }
            }
            if ("app-account".equals(accessToken)) {
                network.execute(() -> {
                    try {
                        SupabaseClient.saveAppOnboarding(userId, finalGoal,
                                chosenGoals, true);
                    } catch (Exception error) {
                        runOnUiThread(() -> toast("Onboarding saved on this device."));
                    }
                });
            } else if (!accessToken.isEmpty()) {
                network.execute(() -> {
                    try {
                        SupabaseClient.saveOnboarding(accessToken, userId, finalGoal,
                                chosenGoals, true);
                    } catch (Exception error) {
                        runOnUiThread(() -> toast("Onboarding saved on this device."));
                    }
                });
            }
            if (!userId.isEmpty()) {
                currentPage = "Today";
                showMain();
            } else {
                showAuth();
            }
            requestLaunchPermissionsIfNeeded();
        });
        page.addView(button);
        root.addView(page);
    }

    private void showCustomGoalDialog(int suggested) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(String.valueOf(suggested));
        input.setGravity(Gravity.CENTER);
        input.setTextSize(20);
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Custom daily goal")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Set goal", (dialog, which) -> {
                    int customGoal;
                    try {
                        customGoal = Integer.parseInt(value(input).trim());
                    } catch (Exception e) {
                        customGoal = -1;
                    }
                    if (customGoal < MIN_GOAL || customGoal > MAX_GOAL) {
                        toast("Enter a goal between " + MIN_GOAL + " and " + MAX_GOAL + ".");
                        return;
                    }
                    preferences.edit().putInt(ONBOARDING_GOAL_KEY, customGoal).apply();
                    showOnboarding(3);
                })
                .show();
    }

    private Button onboardingButton(String label, int background, int foreground) {
        Button button = button(label, background, foreground);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(roundBackground(background, background, 16));
        button.setElevation(dp(4));
        button.setMinimumHeight(dp(58));
        button.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(58)));
        return button;
    }

    private View onboardingIcon(String iconName, String colorHex, int sizeDp) {
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setAdjustViewBounds(true);
        icon.setBackgroundColor(Color.TRANSPARENT);
        icon.setLayoutParams(new FrameLayout.LayoutParams(
                dp(sizeDp), dp(sizeDp), Gravity.CENTER));

        String cacheKey = iconName + ":" + colorHex + ":" + sizeDp;
        android.graphics.drawable.Drawable cached = onboardingIconCache.get(cacheKey);
        if (cached != null) {
            icon.setImageDrawable(cached);
            return icon;
        }

        network.execute(() -> {
            java.net.HttpURLConnection connection = null;
            try {
                String apiName = iconName.replace(':', '/');
                java.net.URL url = new java.net.URL(
                        "https://api.iconify.design/" + apiName + ".svg"
                                + "?width=" + dp(sizeDp) + "&height=" + dp(sizeDp)
                                + "&color=%23" + colorHex);
                connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("Accept", "image/svg+xml");
                if (connection.getResponseCode() != java.net.HttpURLConnection.HTTP_OK) return;

                SVG svg = SVG.getFromInputStream(connection.getInputStream());
                PictureDrawable drawable = new PictureDrawable(
                        svg.renderToPicture(dp(sizeDp), dp(sizeDp)));
                drawable.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
                onboardingIconCache.put(cacheKey, drawable);
                runOnUiThread(() -> {
                    if (icon.getParent() != null) icon.setImageDrawable(drawable);
                });
            } catch (Exception ignored) {
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
        return icon;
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
        steps = preferences.getInt(dayKey(today()), 0);
        if ("Today".equals(currentPage) && pageContent != null) {
            runOnUiThread(this::renderPage);
        }
        if (hasStepSensorAvailable() && hasActivityPermission()) {
            startStepTrackingService();
        }
        if (!userId.isEmpty() && preferences.getBoolean("pending_sync", false)) {
            syncToday(true);
        }
        syncPendingProfile();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!userId.isEmpty()) syncToday(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (preferences != null && stepPreferenceListener != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(stepPreferenceListener);
        }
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

    private boolean hasStepSensorAvailable() {
        return stepSensor != null || stepDetector != null;
    }

    private void requestLaunchPermissionsIfNeeded() {
        if (stepSensor == null) return;

        boolean activityNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED;
        boolean notificationNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;

        if (!activityNeeded && !notificationNeeded) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            java.util.ArrayList<String> permissions = new java.util.ArrayList<>();
            if (activityNeeded) permissions.add(Manifest.permission.ACTIVITY_RECOGNITION);
            if (notificationNeeded) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(permissions.toArray(new String[0]), PERMISSION_REQUEST);
        } else if (activityNeeded) {
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},
                    PERMISSION_REQUEST);
        }
    }

    private void startStepTrackingService() {
        if (!hasStepSensorAvailable() || !hasActivityPermission()) return;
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
        if (requestCode == PERMISSION_REQUEST) {
            boolean activityGranted = hasActivityPermission();
            if (activityGranted) {
                startStepTrackingService();
            } else if (permissions.length > 0) {
                for (int i = 0; i < permissions.length; i++) {
                    if (Manifest.permission.ACTIVITY_RECOGNITION.equals(permissions[i])
                            && i < grantResults.length
                            && grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                        toast("Step tracking permission is needed to count your steps.");
                        break;
                    }
                }
            }
        }
    }

    private void showAuth() {
        root.removeAllViews();
        root.setBackgroundColor(BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = column(0);
        page.setPadding(dp(16), dp(18), dp(16), dp(24));

        LinearLayout hero = column(8);
        hero.setMinimumHeight(dp(220));
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(24), dp(28), dp(24), dp(48));
        hero.setBackground(authGradient());

        hero.addView(brandLogo(), new LinearLayout.LayoutParams(dp(56), dp(56)));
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
        tabs.setBackground(roundBackground(SUBTLE_SURFACE, SUBTLE_SURFACE, 12));
        TextView signInTab = text("Sign in", 14,
                signUpMode ? MUTED : Color.WHITE, true);
        signInTab.setGravity(Gravity.CENTER);
        signInTab.setPadding(dp(8), dp(12), dp(8), dp(12));
        signInTab.setBackground(signUpMode
                ? null : roundBackground(NAVY, NAVY, 10));
        signInTab.setOnClickListener(v -> {
            signUpMode = false;
            showAuth();
        });
        TextView signUpTab = text("Create account", 14,
                signUpMode ? Color.WHITE : MUTED, true);
        signUpTab.setGravity(Gravity.CENTER);
        signUpTab.setPadding(dp(8), dp(12), dp(8), dp(12));
        signUpTab.setBackground(signUpMode
                ? roundBackground(NAVY, NAVY, 10) : null);
        signUpTab.setOnClickListener(v -> {
            signUpMode = true;
            showAuth();
        });
        tabs.addView(signInTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(signUpTab, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(tabs);
        form.addView(space(12));

        if (!SupabaseClient.isConfigured()) {
            LinearLayout offline = card(ACCENT_SOFT, 12);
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
            ageInput = field("25", InputType.TYPE_CLASS_NUMBER);
            LinearLayout sizes = row(10);
            sizes.addView(labeledField("Height (cm)", heightInput), new LinearLayout.LayoutParams(0, -2, 1));
            sizes.addView(labeledField("Weight (kg)", weightInput), new LinearLayout.LayoutParams(0, -2, 1));
            form.addView(sizes);
            form.addView(labeledField("Age", ageInput));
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
        if (email.isEmpty()) {
            showAuthMessage("Email is required", "Please enter your email address or username.");
            return;
        }
        if (signUpMode && !isGmailAddress(email)) {
            showAuthMessage("Use a Gmail address",
                    "Create your account with a Gmail address ending in @gmail.com.");
            return;
        }
        if (password.isEmpty()) {
            showAuthMessage("Password is required", "Please enter your password.");
            return;
        }
        if (signUpMode && name.isEmpty()) {
            showAuthMessage("Name is required", "Please enter your name to create an account.");
            return;
        }
        int enteredHeight = numberOr(heightInput, height);
        int enteredWeight = numberOr(weightInput, weight);
        int enteredAge = numberOr(ageInput, age);
        if (signUpMode && (enteredAge < 5 || enteredAge > 120)) {
            showAuthMessage("Age is required", "Enter a valid age between 5 and 120.");
            return;
        }
        final String submittedName = name;
        emailAddress = email;
        if (signUpMode && SupabaseClient.isConfigured()) {
            setAuthButtonsEnabled(false);
            network.execute(() -> {
                try {
                    SupabaseClient.AuthResult result = SupabaseClient.signUp(email, password, submittedName,
                            enteredHeight, enteredWeight, enteredAge);
                    runOnUiThread(() -> {
                        finishAuth(result, submittedName, enteredHeight, enteredWeight,
                                enteredAge, true, new JSONArray(), 0);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        setAuthButtonsEnabled(true);
                        showAuthMessage(signUpMode ? "Account creation failed" : "Sign in failed",
                                authErrorMessage(e));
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
                            result.age, false, new JSONArray(), 0));
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        setAuthButtonsEnabled(true);
                        showAuthMessage("Sign in failed", authErrorMessage(e));
                    });
                }
            });
        } else {
            if (!signUpMode && name.isEmpty()) name = email.split("@")[0];
            userName = name;
            height = enteredHeight;
            weight = enteredWeight;
            age = enteredAge;
            if (signUpMode) {
                int suggestedGoal = calculateSuggestedStepGoal();
                int selectedGoal = preferences.getInt(ONBOARDING_GOAL_KEY, suggestedGoal);
                dailyGoal = selectedGoal < MIN_GOAL || selectedGoal > MAX_GOAL
                        ? suggestedGoal
                        : selectedGoal;
                preferences.edit()
                        .putInt(ONBOARDING_GOAL_KEY, dailyGoal)
                        .apply();
            }
            userId = "local-preview";
            accountCreatedDate = today();
            persistUser();
            if (!preferences.getBoolean(ONBOARDING_COMPLETED_KEY, false)) {
                showOnboarding(0);
            } else {
                currentPage = "Today";
                showMain();
            }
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
                root.setBackgroundColor(BACKGROUND);
                ScrollView scroll = new ScrollView(this);
                scroll.setFillViewport(true);

                LinearLayout page = column(16);
                page.setPadding(dp(16), dp(18), dp(16), dp(24));

                LinearLayout hero = column(10);
                hero.setMinimumHeight(dp(210));
                hero.setGravity(Gravity.CENTER);
                hero.setPadding(dp(24), dp(28), dp(24), dp(48));
                hero.setBackground(authGradient());
                hero.addView(brandLogo(), new LinearLayout.LayoutParams(dp(56), dp(56)));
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
                mailIcon.setBackground(roundBackground(BLUE, BLUE, 32));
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
                            int enteredWeight, int enteredAge, boolean newAccount,
                            JSONArray history, int usedRestores) {
        clearActivityForDifferentUser(result.userId);
        userId = result.userId;
        accessToken = result.accessToken;
        userName = name;
        height = enteredHeight;
        weight = enteredWeight;
        age = enteredAge;
        if (newAccount) {
            int suggestedGoal = calculateSuggestedStepGoal();
            int selectedGoal = preferences.getInt(ONBOARDING_GOAL_KEY, suggestedGoal);
            dailyGoal = selectedGoal < MIN_GOAL || selectedGoal > MAX_GOAL
                    ? suggestedGoal
                    : selectedGoal;
        }
        if (result.createdDate != null && !result.createdDate.isEmpty()) {
            accountCreatedDate = result.createdDate;
        } else if (newAccount || accountCreatedDate.isEmpty()) {
            accountCreatedDate = today();
        }
        currentPage = "Today";
        if (!newAccount) applyCloudData(history, usedRestores);
        persistUser();
        if ("app-account".equals(accessToken)) {
            if (preferences.getBoolean(ONBOARDING_COMPLETED_KEY, false)) {
                showMain();
            } else {
                showOnboarding(0);
            }
            return;
        }
        network.execute(() -> {
            try {
                if (newAccount) {
                    SupabaseClient.saveProfile(accessToken, userId, userName, height, weight, age);
                }
                syncToday(true);
            } catch (Exception e) {
                runOnUiThread(() -> toast("Signed in, but profile sync failed: " + e.getMessage()));
            }
        });
        if (preferences.getBoolean(ONBOARDING_COMPLETED_KEY, false)) {
            showMain();
        } else {
            showOnboarding(0);
        }
    }

    private void persistUser() {
        preferences.edit().putString("name", userName).putString("user_id", userId)
                .putString("access_token", accessToken).putInt("height", height)
                .putInt("weight", weight).putInt("age", age).putInt("daily_goal", dailyGoal).putString("email", emailAddress)
                .putString("account_created_date", accountCreatedDate)
                .putBoolean("pending_profile_sync",
                        !userId.isEmpty() && !userId.equals("local-preview"))
                .apply();
    }

    private void showMain() {
        showMain(0);
    }

    private void showMain(int scrollY) {
        root.removeAllViews();
        root.setBackgroundColor(BACKGROUND);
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
        scroll.post(() -> scroll.scrollTo(0, scrollY));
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
        hero.addView(text(Math.max(0, dailyGoal - steps) + " steps to go", 20, Color.WHITE, true));
        hero.addView(space(8));
        hero.addView(text("Your daily goal is " + String.format(Locale.getDefault(), "%,d", dailyGoal) + " steps", 13, Color.WHITE, false));
        hero.addView(space(18));
        stepCountText = text(String.format(Locale.getDefault(), "%,d", steps), 46, Color.WHITE, true);
        stepCountText.setGravity(Gravity.CENTER);
        hero.addView(stepCountText);
        TextView sub = text("of " + String.format(Locale.getDefault(), "%,d", dailyGoal) + " steps", 13, Color.WHITE, false);
        sub.setGravity(Gravity.CENTER);
        hero.addView(sub);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(dailyGoal);
        progress.setProgress(Math.min(dailyGoal, steps));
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

        if (!hasStepSensorAvailable() || !hasActivityPermission()) {
            LinearLayout sensorCard = card(SURFACE, 16);
            sensorCard.addView(text(!hasStepSensorAvailable() ? "Step sensor unavailable" : "Turn on step tracking",
                    17, INK, true));
            sensorCard.addView(text(!hasStepSensorAvailable()
                    ? "This phone does not report a step-counter sensor."
                    : "Allow physical activity access so SRUN can count your steps.", 13, MUTED, false));
            if (hasStepSensorAvailable()) {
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
        avatar.setBackground(roundBackground(BLUE, BLUE, 40));
        avatar.setWidth(dp(64));
        avatar.setHeight(dp(64));
        card.addView(avatar);
        card.addView(text(userName.isEmpty() ? "SRUN walker" : userName, 22, INK, true));
        card.addView(text(emailAddress.isEmpty() ? "Email saved with your account" : emailAddress, 14, MUTED, false));
        card.addView(space(12));
        LinearLayout profileFields = row(10);
        profileHeightInput = field(String.valueOf(height), InputType.TYPE_CLASS_NUMBER);
        profileWeightInput = field(String.valueOf(weight), InputType.TYPE_CLASS_NUMBER);
        profileAgeInput = field(String.valueOf(age), InputType.TYPE_CLASS_NUMBER);
        profileHeightInput.setEnabled(false);
        profileWeightInput.setEnabled(false);
        profileAgeInput.setEnabled(false);
        profileFields.addView(labeledField("Height (cm)", profileHeightInput),
                new LinearLayout.LayoutParams(0, -2, 1));
        profileFields.addView(labeledField("Weight (kg)", profileWeightInput),
                new LinearLayout.LayoutParams(0, -2, 1));
        profileFields.addView(labeledField("Age", profileAgeInput),
                new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(profileFields);

        profileGoalInput = field(String.valueOf(dailyGoal), InputType.TYPE_CLASS_NUMBER);
        profileGoalInput.setEnabled(false);
        card.addView(labeledField("Daily step goal", profileGoalInput));
        String selectedGoalsText = preferences.getString("selected_goals", "");
        if (!selectedGoalsText.isEmpty()) {
            card.addView(text("Goals: " + selectedGoalsText.replace(",", " • "),
                    12, MUTED, false));
        }

        LinearLayout suggestion = card(ACCENT_SOFT, 14);
        suggestion.setElevation(0);
        int suggestedGoal = calculateSuggestedStepGoal();
        suggestion.addView(text("Personalized suggestion", 12, GREEN, true));
        suggestion.addView(text(String.format(Locale.getDefault(), "%,d steps/day", suggestedGoal),
                22, INK, true));
        suggestion.addView(text("Based on age " + age + " • " + bmiCategory(),
                12, MUTED, false));
        Button useSuggestion = button("Use suggested goal", 0, Color.WHITE);
        useSuggestion.setBackground(roundBackground(GREEN, GREEN, 12));
        suggestion.addView(useSuggestion);
        card.addView(suggestion);
        useSuggestion.setOnClickListener(v -> {
            int newSuggestedGoal = calculateSuggestedStepGoal();
            dailyGoal = newSuggestedGoal;
            profileGoalInput.setText(String.valueOf(newSuggestedGoal));
            persistUser();
            renderPage();
            showSuccessDialog("Goal updated",
                    "Your suggested goal is now "
                            + String.format(Locale.getDefault(), "%,d steps per day.", newSuggestedGoal));
        });
        card.addView(space(8));

        Button editProfile = button("Edit", 0, Color.WHITE);
        editProfile.setBackground(authGradient());
        card.addView(editProfile);
        final boolean[] editingProfile = {false};
        editProfile.setOnClickListener(v -> {
            if (!editingProfile[0]) {
                editingProfile[0] = true;
                profileHeightInput.setEnabled(true);
                profileWeightInput.setEnabled(true);
                profileAgeInput.setEnabled(true);
                profileGoalInput.setEnabled(true);
                profileHeightInput.requestFocus();
                editProfile.setText("Save");
                return;
            }
            int newHeight = numberOr(profileHeightInput, height);
            int newWeight = numberOr(profileWeightInput, weight);
            int newAge = numberOr(profileAgeInput, age);
            int newGoal = numberOr(profileGoalInput, dailyGoal);
            if (newHeight < 50 || newHeight > 260 || newWeight < 10 || newWeight > 500) {
                toast("Enter a valid height and weight.");
                return;
            }
            if (newAge < 5 || newAge > 120) {
                toast("Enter a valid age between 5 and 120.");
                return;
            }
            if (newGoal < MIN_GOAL || newGoal > MAX_GOAL) {
                toast("Enter a daily goal between " + MIN_GOAL + " and " + String.format(Locale.getDefault(), "%,d", MAX_GOAL) + ".");
                return;
            }
            height = newHeight;
            weight = newWeight;
            age = newAge;
            dailyGoal = newGoal;
            profileHeightInput.setText(String.valueOf(height));
            profileWeightInput.setText(String.valueOf(weight));
            profileAgeInput.setText(String.valueOf(age));
            profileGoalInput.setText(String.valueOf(dailyGoal));
            profileHeightInput.setEnabled(false);
            profileWeightInput.setEnabled(false);
            profileAgeInput.setEnabled(false);
            profileGoalInput.setEnabled(false);
            editingProfile[0] = false;
            persistUser();
            if ("app-account".equals(accessToken)) {
                network.execute(() -> {
                    try {
                        SupabaseClient.updateAppProfile(userId, height, weight, age);
                    } catch (Exception error) {
                        runOnUiThread(() -> toast("Saved on this device, but cloud update failed: "
                                + error.getMessage()));
                    }
                });
            }
            renderPage();
            showSuccessDialog("Profile saved",
                    "Your height, weight, age, and daily step goal have been updated.");
        });
        card.addView(space(10));
        card.addView(text(SupabaseClient.isConfigured()
                ? ("app-account".equals(accessToken)
                        ? "App account — Supabase data sync not used"
                        : (accessToken.isEmpty() ? "Supabase configured" : "Cloud sync enabled"))
                : "Offline preview — add Supabase credentials to sync", 12, MUTED, false));
        pageContent.addView(card);

        LinearLayout appearance = card(SURFACE, 18);
        appearance.setElevation(dp(4));
        LinearLayout setting = row(12);
        setting.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout description = column(4);
        description.addView(text("Dark mode", 17, INK, true));
        description.addView(text("Use a darker color scheme throughout the app.",
                13, MUTED, false));
        setting.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
        Switch darkModeSwitch = new Switch(this);
        darkModeSwitch.setChecked(darkMode);
        darkModeSwitch.setContentDescription("Dark mode");
        darkModeSwitch.setThumbTintList(
                android.content.res.ColorStateList.valueOf(BLUE));
        darkModeSwitch.setTrackTintList(
                android.content.res.ColorStateList.valueOf(SUBTLE_SURFACE));
        setting.addView(darkModeSwitch);
        appearance.addView(setting);
        pageContent.addView(appearance);

        darkModeSwitch.setOnCheckedChangeListener((buttonView, enabled) -> {
            if (darkMode == enabled) return;
            int scrollY = ((ScrollView) pageContent.getParent()).getScrollY();
            darkMode = enabled;
            preferences.edit().putBoolean(DARK_MODE_KEY, enabled).apply();
            applyThemePalette();
            updateSystemBarAppearance();
            showMain(scrollY);
        });

        LinearLayout bmiCard = card(SURFACE, 18);
        bmiCard.setElevation(dp(5));
        bmiCard.addView(text("BMI check", 20, INK, true));
        bmiCard.addView(text("Update your height and weight to calculate your BMI.", 13, MUTED, false));

        LinearLayout bmiFields = row(10);
        EditText bmiHeight = field(String.valueOf(height), InputType.TYPE_CLASS_NUMBER);
        EditText bmiWeight = field(String.valueOf(weight), InputType.TYPE_CLASS_NUMBER);
        for (EditText bmiField : new EditText[]{bmiHeight, bmiWeight}) {
            bmiField.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            bmiField.setImeActionLabel("Next", EditorInfo.IME_ACTION_NEXT);
            bmiField.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) scrollFieldIntoView(v);
            });
        }
        bmiFields.addView(labeledField("Height (cm)", bmiHeight),
                new LinearLayout.LayoutParams(0, -2, 1));
        bmiFields.addView(labeledField("Weight (kg)", bmiWeight),
                new LinearLayout.LayoutParams(0, -2, 1));
        EditText bmiAge = field(String.valueOf(age), InputType.TYPE_CLASS_NUMBER);
        bmiAge.setImeOptions(EditorInfo.IME_ACTION_DONE);
        bmiHeight.setOnEditorActionListener((v, actionId, event) -> {
            bmiWeight.requestFocus();
            bmiWeight.setSelection(bmiWeight.getText().length());
            return true;
        });
        bmiWeight.setOnEditorActionListener((v, actionId, event) -> {
            bmiAge.requestFocus();
            bmiAge.setSelection(bmiAge.getText().length());
            return true;
        });
        bmiAge.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard(v);
            return true;
        });
        bmiAge.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) scrollFieldIntoView(v);
        });
        bmiFields.addView(labeledField("Age", bmiAge),
                new LinearLayout.LayoutParams(0, -2, 1));
        bmiCard.addView(bmiFields);

        TextView bmiResult = text("", 15, INK, true);
        updateBmiCard(bmiResult);
        bmiCard.addView(bmiResult);

        Button calculateBmi = button("Calculate BMI", 0, Color.WHITE);
        calculateBmi.setBackground(authGradient());
        bmiCard.addView(calculateBmi);
        calculateBmi.setOnClickListener(v -> {
            hideKeyboard(v);
            int enteredHeight = numberOr(bmiHeight, 0);
            int enteredWeight = numberOr(bmiWeight, 0);
            int enteredAge = numberOr(bmiAge, age);
            if (enteredHeight < 50 || enteredHeight > 260 || enteredWeight < 10 || enteredWeight > 500) {
                toast("Enter a valid height and weight.");
                return;
            }
            if (enteredAge < 5 || enteredAge > 120) {
                toast("Enter a valid age.");
                return;
            }
            height = enteredHeight;
            weight = enteredWeight;
            age = enteredAge;
            persistUser();
            updateBmiCard(bmiResult, enteredHeight, enteredWeight);
        });
        pageContent.addView(bmiCard);

        LinearLayout sensorCard = card(SURFACE, 18);
        sensorCard.setElevation(dp(5));
        sensorCard.addView(text("Device permissions", 20, INK, true));
        sensorCard.addView(text("Step counter sensor", 13, MUTED, true));

        boolean sensorAvailable = hasStepSensorAvailable();
        boolean sensorGranted = hasActivityPermission();
        int sensorStatusColor = sensorAvailable && sensorGranted ? GREEN : CORAL;
        TextView sensorStatus = text(sensorAvailable
                ? (sensorGranted ? "Allowed — step tracking is active" : "Not allowed — tap below to enable")
                : "Unavailable — this device has no step-counter sensor", 14, sensorStatusColor, true);
        sensorCard.addView(sensorStatus);
        String trackingStatus = preferences.getString("step_sensor_status", "");
        if (!trackingStatus.isEmpty()) {
            sensorCard.addView(text(trackingStatus, 12, MUTED, false));
        }
        long lastEvent = preferences.getLong("step_sensor_last_event", 0L);
        if (lastEvent > 0) {
            long secondsAgo = Math.max(0L, (System.currentTimeMillis() - lastEvent) / 1000L);
            sensorCard.addView(text("Last sensor update: " + secondsAgo + " seconds ago",
                    12, MUTED, false));
        }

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

        Button logout = button("Sign out", 0, Color.WHITE);
        logout.setBackground(authGradient());
        pageContent.addView(logout);
        logout.setOnClickListener(v -> showSignOutConfirmation());
    }

    private void showSignOutConfirmation() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);

        LinearLayout card = card(SURFACE, 22);
        card.setPadding(dp(22), dp(24), dp(22), dp(18));
        card.setElevation(dp(12));
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView icon = text("!", 24, Color.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(roundBackground(CORAL, CORAL, 28));
        card.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        card.addView(space(14));
        card.addView(text("Sign out of SRUN?", 21, INK, true));
        card.addView(text("You will need to sign in again to sync your account.",
                14, MUTED, false));
        card.addView(space(18));

        LinearLayout actions = row(10);
        Button cancel = button("Cancel", 0, INK);
        cancel.setBackground(roundBackground(SUBTLE_SURFACE, SUBTLE_SURFACE, 12));
        Button confirm = button("Sign out", 0, Color.WHITE);
        confirm.setBackground(authGradient());
        actions.addView(cancel, new LinearLayout.LayoutParams(0, dp(50), 1));
        actions.addView(confirm, new LinearLayout.LayoutParams(0, dp(50), 1));
        card.addView(actions);

        cancel.setOnClickListener(v -> dialog.dismiss());
        confirm.setOnClickListener(v -> {
            dialog.dismiss();
            preferences.edit().remove("user_id").remove("access_token").apply();
            userId = "";
            accessToken = "";
            signUpMode = false;
            showAuth();
        });

        FrameLayout container = new FrameLayout(this);
        container.setPadding(dp(28), dp(28), dp(28), dp(28));
        container.setBackgroundColor(Color.TRANSPARENT);
        container.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        dialog.setContentView(container);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(-1, -1);
        }
        dialog.show();
    }

    private void showSuccessDialog(String title, String message) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);

        LinearLayout card = card(SURFACE, 22);
        card.setElevation(dp(14));
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setMinimumWidth(dp(300));

        TextView check = text("✓", 26, Color.WHITE, true);
        check.setGravity(Gravity.CENTER);
        check.setBackground(roundBackground(GREEN, GREEN, 30));
        card.addView(check, new LinearLayout.LayoutParams(dp(60), dp(60)));
        card.addView(space(14));
        card.addView(text(title, 21, INK, true));
        card.addView(text(message, 14, MUTED, false));
        card.addView(space(18));

        Button done = button("Done", 0, Color.WHITE);
        done.setBackground(roundBackground(GREEN, GREEN, 14));
        done.setOnClickListener(v -> dialog.dismiss());
        card.addView(done, new LinearLayout.LayoutParams(-1, dp(52)));

        FrameLayout container = new FrameLayout(this);
        container.setPadding(dp(28), dp(28), dp(28), dp(28));
        container.setBackgroundColor(Color.TRANSPARENT);
        container.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        dialog.setContentView(container);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(-1, -1);
        }
        dialog.show();
    }

    private void showAuthMessage(String title, String message) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);

        LinearLayout card = card(SURFACE, 22);
        card.setPadding(dp(22), dp(24), dp(22), dp(18));
        card.setElevation(dp(12));
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView icon = text("!", 24, Color.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(roundBackground(CORAL, CORAL, 28));
        card.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        card.addView(space(14));
        card.addView(text(title, 21, INK, true));
        card.addView(text(message == null ? "Please try again." : message, 14, MUTED, false));
        card.addView(space(18));

        Button ok = button("Try again", 0, Color.WHITE);
        ok.setBackground(authGradient());
        card.addView(ok);
        ok.setOnClickListener(v -> dialog.dismiss());

        FrameLayout container = new FrameLayout(this);
        container.setPadding(dp(28), dp(28), dp(28), dp(28));
        container.setBackgroundColor(Color.TRANSPARENT);
        container.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        dialog.setContentView(container);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(-1, -1);
        }
        dialog.show();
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
            if (daysOld < 1 || daysOld > 7 || preferences.getInt(dayKey(missedDate), 0) >= dailyGoal) {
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
            boolean success = preferences.getInt(dayKey(date), 0) >= dailyGoal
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
                    if (!userId.isEmpty()) {
                        syncToday(true);
                        syncPendingProfile();
                    }
                });
            }

            @Override
            public void onLost(Network network) {
                preferences.edit().putBoolean("pending_sync", true).apply();
                if (!userId.isEmpty() && !userId.equals("local-preview")) {
                    preferences.edit().putBoolean("pending_profile_sync", true).apply();
                }
            }
        };
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
    }

    private void syncPendingProfile() {
        if (!preferences.getBoolean("pending_profile_sync", false)
                || userId.isEmpty()
                || userId.equals("local-preview")
                || !isConnected()) return;

        network.execute(() -> {
            try {
                if ("app-account".equals(accessToken)) {
                    SupabaseClient.updateAppProfile(userId, height, weight, age);
                } else {
                    SupabaseClient.saveProfile(accessToken, userId, userName, height, weight, age);
                }
                preferences.edit().putBoolean("pending_profile_sync", false).apply();
            } catch (Exception error) {
                preferences.edit().putBoolean("pending_profile_sync", true).apply();
            }
        });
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
                && !(count >= dailyGoal && lastSyncedSteps < dailyGoal)) return;
        lastSyncedSteps = count;
        network.execute(() -> {
            try {
                if ("app-account".equals(token)) {
                    SupabaseClient.saveAppDailySteps(id, date, count, dailyGoal);
                } else {
                    SupabaseClient.saveDailySteps(token, id, date, count, dailyGoal);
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
        int firstOffset = (preferences.getInt(dayKey(today()), 0) >= dailyGoal
                || preferences.getBoolean("restored_" + today(), false)) ? 0 : -1;
        for (int offset = firstOffset; offset > -365; offset--) {
            String date = dateOffset(offset);
            if (dateBeforeCreation(date)) break;
            if (preferences.getInt(dayKey(date), 0) >= dailyGoal || preferences.getBoolean("restored_" + date, false)) {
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
        String[] dates = new String[7];
        int[] counts = new int[7];
        Calendar calendar = Calendar.getInstance();
        int todayIndex = calendar.get(Calendar.DAY_OF_WEEK) - 1;
        int maxCount = 0;
        for (int i = 0; i < 7; i++) {
            dates[i] = dateOffset(i - todayIndex);
            if (!dateBeforeCreation(dates[i])) {
                counts[i] = preferences.getInt(dayKey(dates[i]), 0);
                maxCount = Math.max(maxCount, counts[i]);
            }
        }
        for (int i = 0; i < 7; i++) {
            String date = dates[i];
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
            int count = counts[i];
            LinearLayout barColumn = column(8);
            barColumn.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            TextView value = text(count == 0 ? "" : formatSteps(count), 9, MUTED, false);
            value.setGravity(Gravity.CENTER);
            barColumn.addView(value);
            View bar = new View(this);
            int barHeight = count == 0 ? dp(8)
                    : dp(12 + Math.round(64f * count / maxCount));
            int barColor = count == 0 ? OUTLINE
                    : count >= dailyGoal ? Color.rgb(46, 176, 120)
                    : count >= dailyGoal / 2f ? Color.rgb(243, 166, 54)
                    : Color.rgb(239, 99, 86);
            bar.setBackgroundColor(barColor);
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
        wrapper.setBackgroundColor(BACKGROUND);
        wrapper.setPadding(dp(14), dp(6), dp(14), dp(8));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(roundBackground(SURFACE, OUTLINE, 24));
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
                nav.setBackground(roundBackground(NAVY, NAVY, 16));
                nav.animate().cancel();
                nav.setScaleX(0.96f);
                nav.setScaleY(0.96f);
            }

            ImageView icon = new ImageView(this);
            icon.setImageResource(iconResources[i]);
            icon.setColorFilter(active ? Color.WHITE : MUTED);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            nav.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView label = text(item, 10, active ? Color.WHITE : MUTED, true);
            label.setGravity(Gravity.CENTER);
            nav.addView(label);

            nav.setOnHoverListener((v, event) -> {
                if (event.getAction() == android.view.MotionEvent.ACTION_HOVER_ENTER) {
                    v.animate().translationY(-dp(2)).scaleX(1.04f).scaleY(1.04f)
                            .setDuration(150).start();
                    v.setElevation(dp(6));
                } else if (event.getAction() == android.view.MotionEvent.ACTION_HOVER_EXIT) {
                    v.animate().translationY(0).scaleX(active ? 0.96f : 1f)
                            .scaleY(active ? 0.96f : 1f).setDuration(150).start();
                    v.setElevation(active ? dp(4) : 0);
                }
                return false;
            });
            nav.setOnTouchListener((v, event) -> {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                        || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(active ? 0.96f : 1f)
                            .scaleY(active ? 0.96f : 1f).setDuration(120).start();
                }
                return false;
            });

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
        TextView wordmark = text("Srun", 24, INK, true);
        wordmark.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(wordmark, new LinearLayout.LayoutParams(-2, dp(34)));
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

        TextView toggle = text("SHOW", 12, BLUE, true);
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
        edit.setHintTextColor(MUTED);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setPadding(dp(13), dp(10), dp(13), dp(10));
        edit.setBackground(roundBackground(SURFACE, OUTLINE, 12));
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
        int fill = color == Color.WHITE || color == SURFACE ? SURFACE : color;
        int stroke = color == Color.TRANSPARENT
                ? 0x00000000
                : (fill == SURFACE ? OUTLINE : 0x33FFFFFF);
        card.setBackground(roundBackground(fill, stroke, 18));
        card.setElevation(dp(5));
        card.setClipToOutline(true);
        card.setOnHoverListener((view, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_HOVER_ENTER) {
                view.animate().translationY(-dp(3)).scaleX(1.008f).scaleY(1.008f)
                        .setDuration(150).start();
                view.setElevation(dp(10));
            } else if (event.getAction() == android.view.MotionEvent.ACTION_HOVER_EXIT) {
                view.animate().translationY(0).scaleX(1f).scaleY(1f)
                        .setDuration(150).start();
                view.setElevation(dp(5));
            }
            return false;
        });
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

    private ImageView brandLogo() {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.srun_runner_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setBackground(roundBackground(Color.WHITE, Color.WHITE, 8));
        return logo;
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
                        new int[]{NAVY, ORANGE});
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

    private int calculateSuggestedStepGoal() {
        int ageForSuggestion = age < 5 ? 25 : Math.min(age, 120);
        int base;
        if (ageForSuggestion < 18) {
            base = 7000;
        } else if (ageForSuggestion < 30) {
            base = 8000;
        } else if (ageForSuggestion < 50) {
            base = 7500;
        } else if (ageForSuggestion < 65) {
            base = 6500;
        } else if (ageForSuggestion < 80) {
            base = 5500;
        } else {
            base = 4500;
        }

        double bmi = bmiFor(height, weight);
        int bmiAdjustment = 0;
        if (bmi > 0 && bmi < 18.5) {
            bmiAdjustment = -500;
        } else if (bmi >= 30) {
            bmiAdjustment = -1000;
        } else if (bmi >= 25) {
            bmiAdjustment = -500;
        }

        int suggested = base + bmiAdjustment;
        suggested = ((suggested + 250) / 500) * 500;
        return Math.max(MIN_GOAL, Math.min(MAX_GOAL, suggested));
    }

    private double bmiFor(int bmiHeight, int bmiWeight) {
        if (bmiHeight < 50 || bmiHeight > 260 || bmiWeight < 10 || bmiWeight > 500) {
            return -1;
        }
        double meters = bmiHeight / 100.0;
        return bmiWeight / (meters * meters);
    }

    private String bmiCategory() {
        double bmi = bmiFor(height, weight);
        if (bmi < 0) return "profile values unavailable";
        if (bmi < 18.5) return "underweight BMI";
        if (bmi < 25) return "healthy-range BMI";
        if (bmi < 30) return "overweight-range BMI";
        return "obesity-range BMI";
    }

    private String suggestedGoalReason(int suggestedGoal) {
        return "Suggested for age " + age + " • " + bmiCategory()
                + " • " + String.format(Locale.getDefault(), "%,d steps", suggestedGoal);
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
            categoryColor = BLUE;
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
        bmiResult.setText(String.format(Locale.US, "Age %d  •  BMI %.1f  •  %s", age, bmi, category));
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
            categoryColor = BLUE;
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
        bmiResult.setText(String.format(Locale.US, "Age %d  •  BMI %.1f  •  %s", age, bmi, category));
        bmiResult.setTextColor(categoryColor);
    }

    private String goalStatusMessage() {
        if (steps >= dailyGoal) return "Daily goal achieved!";
        Calendar now = Calendar.getInstance();
        int elapsedMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int remainingMinutes = Math.max(1, 24 * 60 - elapsedMinutes);
        int remainingSteps = dailyGoal - steps;
        int requiredStepsPerHour = (int) Math.ceil(remainingSteps * 60.0 / remainingMinutes);
        return "Goal in progress • " + remainingSteps
                + " steps left • " + requiredStepsPerHour + " steps/hour needed";
    }

    private void setGoalIndicator(TextView indicator) {
        if (steps >= dailyGoal) {
            String ageNote = age >= 80
                    ? " • Age-adjusted: follow your healthcare professional's advice"
                    : "";
            indicator.setText("INDICATOR: GOAL ACHIEVED" + ageNote);
            indicator.setTextColor(GREEN);
            return;
        }

        Calendar now = Calendar.getInstance();
        int elapsedMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int remainingMinutes = Math.max(1, 24 * 60 - elapsedMinutes);
        int remainingSteps = dailyGoal - steps;
        int requiredStepsPerHour = (int) Math.ceil(remainingSteps * 60.0 / remainingMinutes);

        String label;
        int color;
        if (age >= 80) {
            if (requiredStepsPerHour <= 50) {
                label = "POSSIBLE WITH EASY, SUPPORTED WALKING";
                color = GREEN;
            } else if (requiredStepsPerHour <= 90) {
                label = "CHALLENGING FOR THIS AGE";
                color = YELLOW;
            } else {
                label = "NOT ADVISABLE TO FORCE • LOWER GOAL OR MEDICAL GUIDANCE";
                color = CORAL;
            }
        } else if (age >= 65) {
            if (requiredStepsPerHour <= 80) {
                label = "ACHIEVABLE";
                color = GREEN;
            } else if (requiredStepsPerHour <= 150) {
                label = "CHALLENGING";
                color = YELLOW;
            } else {
                label = "DIFFICULT TODAY";
                color = CORAL;
            }
        } else {
            if (requiredStepsPerHour <= 120) {
                label = "ACHIEVABLE";
                color = GREEN;
            } else if (requiredStepsPerHour <= 200) {
                label = "CHALLENGING";
                color = YELLOW;
            } else {
                label = "DIFFICULT TODAY";
                color = CORAL;
            }
        }
        indicator.setText("INDICATOR: " + label
                + " • " + remainingSteps + " steps left"
                + " • " + requiredStepsPerHour + " steps/hour");
        indicator.setTextColor(color);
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

    private void hideKeyboard(View view) {
        InputMethodManager manager =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
        view.clearFocus();
    }

    private void scrollFieldIntoView(View field) {
        field.postDelayed(() -> {
            if (field == null || field.getParent() == null) return;
            View parent = (View) field.getParent();
            while (parent != null) {
                if (parent instanceof ScrollView) {
                    ScrollView scroll = (ScrollView) parent;
                    int[] fieldLocation = new int[2];
                    int[] scrollLocation = new int[2];
                    field.getLocationOnScreen(fieldLocation);
                    scroll.getLocationOnScreen(scrollLocation);
                    int fieldTop = fieldLocation[1] - scrollLocation[1] + scroll.getScrollY();
                    int fieldBottom = fieldTop + field.getHeight();
                    int visibleTop = scroll.getScrollY();
                    int visibleBottom = visibleTop + scroll.getHeight();
                    int targetY = visibleTop;
                    if (fieldBottom > visibleBottom - dp(80)) {
                        targetY = fieldBottom - scroll.getHeight() + dp(80);
                    } else if (fieldTop < visibleTop + dp(80)) {
                        targetY = fieldTop - dp(80);
                    }
                    targetY = Math.max(0, targetY);
                    scroll.smoothScrollTo(0, targetY);
                    break;
                }
                parent = parent.getParent() instanceof View
                        ? (View) parent.getParent()
                        : null;
            }
        }, 180);
    }

    private boolean isGmailAddress(String email) {
        if (email == null) return false;
        String normalized = email.trim().toLowerCase(Locale.US);
        return normalized.matches("^[A-Za-z0-9._%+-]+@gmail\\.com$")
                && normalized.length() <= 254;
    }

    private String authErrorMessage(Exception error) {
        String message = error == null || error.getMessage() == null
                ? "" : error.getMessage().toLowerCase(Locale.US);
        if (message.contains("email not confirmed") || message.contains("confirm your email")
                || message.contains("confirmation")) {
            return "Email not confirmed. Open the confirmation link in your inbox, then sign in again.";
        }
        if (message.contains("invalid login credentials")
                || message.contains("email or password")
                || message.contains("password is incorrect")
                || message.contains("username")
                || message.contains("invalid credentials")
                || message.contains("user not found")) {
            return "Email/username or password is incorrect.";
        }
        if (message.contains("unable to resolve host") || message.contains("failed to connect")) {
            return "Unable to reach Supabase. Check your internet connection.";
        }
        return error == null || error.getMessage() == null
                ? "Authentication failed." : error.getMessage();
    }
}
