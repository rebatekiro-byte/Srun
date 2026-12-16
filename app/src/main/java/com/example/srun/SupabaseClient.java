package com.example.srun;

import org.json.JSONException;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class SupabaseClient {
    static final class AuthResult {
        final String accessToken;
        final String userId;
        final String name;
        final int height;
        final int weight;
        final int age;
        final String createdDate;

        AuthResult(String accessToken, String userId) {
            this.accessToken = accessToken;
            this.userId = userId;
            this.name = "";
            this.height = 165;
            this.weight = 60;
            this.age = 25;
            this.createdDate = "";
        }

        AuthResult(String accessToken, String userId, String name, int height, int weight) {
            this.accessToken = accessToken;
            this.userId = userId;
            this.name = name;
            this.height = height;
            this.weight = weight;
            this.age = 25;
            this.createdDate = "";
        }

        AuthResult(String accessToken, String userId, String name, int height, int weight,
                   String createdDate) {
            this.accessToken = accessToken;
            this.userId = userId;
            this.name = name;
            this.height = height;
            this.weight = weight;
            this.createdDate = createdDate;
            this.age = 25;
        }

        AuthResult(String accessToken, String userId, String name, int height, int weight, int age,
                   String createdDate) {
            this.accessToken = accessToken;
            this.userId = userId;
            this.name = name;
            this.height = height;
            this.weight = weight;
            this.age = age;
            this.createdDate = createdDate;
        }
    }

    private SupabaseClient() {}

    private static String normalizeCreatedDate(String createdAt) {
        if (createdAt == null) return "";
        return createdAt.length() >= 10 ? createdAt.substring(0, 10) : "";
    }

    static boolean isConfigured() {
        return !BuildConfig.SUPABASE_URL.trim().isEmpty()
                && !BuildConfig.SUPABASE_ANON_KEY.trim().isEmpty();
    }

    static AuthResult signUp(String email, String password, String name, int height, int weight, int age)
            throws Exception {
        JSONObject body = new JSONObject();
        body.put("account_email", email);
        body.put("account_password", password);
        body.put("account_name", name);
        body.put("account_height_cm", height);
        body.put("account_weight_kg", weight);
        body.put("account_age", age);
        JSONObject response = request("POST", "/rest/v1/rpc/register_app_user", body, null, null);
        String userId = response.optString("id", "");
        if (userId.isEmpty()) throw new Exception("Account could not be created.");
        return new AuthResult("app-account", userId,
                response.optString("full_name", name),
                response.optInt("height_cm", height),
                response.optInt("weight_kg", weight),
                response.optInt("age", age),
                normalizeCreatedDate(response.optString("created_at", "")));
    }

    static AuthResult signIn(String email, String password) throws Exception {
        JSONObject body = new JSONObject();
        body.put("account_email", email);
        body.put("account_password", password);
        JSONObject response = request("POST", "/rest/v1/rpc/login_app_user", body, null, null);
        String userId = response.optString("id", "");
        if (userId.isEmpty()) throw new Exception("Email or password is incorrect.");
        return new AuthResult("app-account", userId,
                response.optString("full_name", ""),
                response.optInt("height_cm", 165),
                response.optInt("weight_kg", 60),
                response.optInt("age", 25),
                normalizeCreatedDate(response.optString("created_at", "")));
    }

    static void updateAppProfile(String userId, int height, int weight, int age) throws Exception {
        JSONObject body = new JSONObject();
        body.put("account_id", userId);
        body.put("account_height_cm", height);
        body.put("account_weight_kg", weight);
        body.put("account_age", age);
        request("POST", "/rest/v1/rpc/update_app_profile", body, null, null);
    }

    static void saveAppOnboarding(String userId, int dailyGoal,
                                  java.util.ArrayList<String> selectedGoals,
                                  boolean completed) throws Exception {
        JSONObject body = new JSONObject();
        body.put("account_id", userId);
        body.put("account_daily_goal", dailyGoal);
        body.put("account_selected_goals", new JSONArray(selectedGoals));
        body.put("account_onboarding_completed", completed);
        request("POST", "/rest/v1/rpc/save_app_onboarding", body, null, null);
    }

    private static AuthResult authenticate(String path, JSONObject body) throws Exception {
        JSONObject response = request("POST", path, body, null, null);
        String token = response.optString("access_token", "");
        JSONObject user = response.optJSONObject("user");
        String userId = user == null ? "" : user.optString("id", "");
        if (token.isEmpty() || userId.isEmpty()) {
            throw new Exception("Account created successfully. Check your email and confirm it before signing in.");
        }
        return new AuthResult(token, userId);
    }

    static void saveProfile(String token, String userId, String name, int height, int weight, int age)
            throws Exception {
        JSONObject profile = new JSONObject();
        profile.put("id", userId);
        profile.put("full_name", name);
        profile.put("height_cm", height);
        profile.put("weight_kg", weight);
        profile.put("age", age);
        request("POST", "/rest/v1/profiles?on_conflict=id", profile, token,
                "resolution=merge-duplicates,return=minimal");
    }

    static void saveOnboarding(String token, String userId, int dailyGoal,
                               java.util.ArrayList<String> selectedGoals,
                               boolean completed) throws Exception {
        JSONObject profile = new JSONObject();
        profile.put("id", userId);
        profile.put("daily_goal", dailyGoal);
        profile.put("selected_goals", new JSONArray(selectedGoals));
        profile.put("onboarding_completed", completed);
        request("POST", "/rest/v1/profiles?on_conflict=id", profile, token,
                "resolution=merge-duplicates,return=minimal");
    }

    static void saveDailySteps(String token, String userId, String date, int steps, int goal)
            throws Exception {
        JSONObject record = new JSONObject();
        record.put("user_id", userId);
        record.put("activity_date", date);
        record.put("steps", steps);
        record.put("goal", goal);
        request("POST", "/rest/v1/daily_steps?on_conflict=user_id,activity_date", record,
                token, "resolution=merge-duplicates,return=minimal");
    }

    static void saveAppDailySteps(String userId, String date, int steps, int goal)
            throws Exception {
        JSONObject body = new JSONObject();
        body.put("account_user_id", userId);
        body.put("app_activity_date", date);
        body.put("app_step_count", steps);
        body.put("app_step_goal", goal);
        request("POST", "/rest/v1/rpc/save_app_daily_steps", body, null, null);
    }

    static JSONObject loadProfile(String token, String userId) throws Exception {
        JSONArray profiles = new JSONArray(requestText("GET",
                "/rest/v1/profiles?id=eq." + userId + "&select=full_name,height_cm,weight_kg,age",
                null, token, null));
        return profiles.length() == 0 ? new JSONObject() : profiles.getJSONObject(0);
    }

    static JSONArray loadDailySteps(String token) throws Exception {
        return new JSONArray(requestText("GET",
                "/rest/v1/daily_steps?select=activity_date,steps,goal,restored&order=activity_date.desc&limit=30",
                null, token, null));
    }

    static int loadRestoresUsed(String token, String monthStart, String nextMonthStart)
            throws Exception {
        JSONArray restores = new JSONArray(requestText("GET",
                "/rest/v1/streak_restores?select=id&consumed_at=gte." + monthStart
                        + "&consumed_at=lt." + nextMonthStart,
                null, token, null));
        return restores.length();
    }

    static void useRestore(String token, String date) throws Exception {
        JSONObject body = new JSONObject();
        body.put("missed_date", date);
        requestText("POST", "/rest/v1/rpc/use_restore", body, token, null);
    }

    private static JSONObject request(String method, String path, JSONObject body, String token,
                                      String prefer) throws Exception {
        String responseText = requestText(method, path, body, token, prefer);
        return responseText.isEmpty() ? new JSONObject() : new JSONObject(responseText);
    }

    private static String requestText(String method, String path, JSONObject body, String token,
                                      String prefer) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(BuildConfig.SUPABASE_URL.replaceAll("/+$", "") + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty() && !"app-account".equals(token)) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }
            if (prefer != null) {
                connection.setRequestProperty("Prefer", prefer);
            }
            if (body != null) {
                connection.setDoOutput(true);
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload);
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String responseText = readResponse(stream);
            if (status < 200 || status >= 300) {
                String message = responseText;
                try {
                    JSONObject error = new JSONObject(responseText);
                    message = error.optString("message",
                            error.optString("msg", error.optString("error_description", responseText)));
                } catch (JSONException ignored) {
                    // Keep the server response text for non-JSON errors.
                }
                throw new Exception("Supabase error (" + status + "): " + message);
            }
            return responseText;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readResponse(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line);
        }
        return result.toString();
    }
}
