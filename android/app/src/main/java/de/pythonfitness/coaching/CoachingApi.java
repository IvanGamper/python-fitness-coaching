package de.pythonfitness.coaching;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class CoachingApi {
    private static final String BASE_URL = BuildConfig.COACH_API_URL;
    private static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final String PLAN_PATH = "/api/v1/training-plan";

    record Exercise(String name, int sets, String reps, String instructions, String videoPath) {}
    record Day(String name, List<Exercise> exercises) {}
    record Plan(String name, List<Day> days) {}

    String login(String email, String password) throws IOException, JSONException {
        JSONObject credentials = new JSONObject()
                .put("email", email)
                .put("password", password);
        String token = request(LOGIN_PATH, null, credentials).getString("access_token");
        if (token.trim().isEmpty()) {
            throw new JSONException("Missing access token");
        }
        return token;
    }

    Plan loadPlan(String token) throws IOException, JSONException {
        return parsePlan(request(PLAN_PATH, token, null));
    }

    static Plan parsePlan(JSONObject result) throws JSONException {
        JSONArray planDays = result.getJSONArray("days");
        List<Day> days = new ArrayList<>();

        for (int dayIndex = 0; dayIndex < planDays.length(); dayIndex++) {
            JSONObject planDay = planDays.getJSONObject(dayIndex);
            JSONArray dayExercises = planDay.getJSONArray("exercises");
            List<Exercise> exercises = new ArrayList<>();
            for (int exerciseIndex = 0; exerciseIndex < dayExercises.length(); exerciseIndex++) {
                JSONObject exercise = dayExercises.getJSONObject(exerciseIndex);
                exercises.add(new Exercise(
                        exercise.getString("name"),
                        exercise.getInt("sets"),
                        exercise.getString("reps"),
                        exercise.optString("instructions"),
                        exercise.isNull("video_path") ? null : exercise.getString("video_path")
                ));
            }
            days.add(new Day(planDay.getString("name"), exercises));
        }
        return new Plan(result.getString("name"), days);
    }

    String videoUrl(String path) {
        if (!path.matches("/api/v1/exercises/[A-Za-z0-9_-]+/video")) {
            throw new IllegalArgumentException("Invalid exercise video path");
        }
        return BASE_URL + path;
    }

    private JSONObject request(String path, String token, JSONObject body)
            throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(BASE_URL + path).openConnection();
        try {
            connection.setConnectTimeout(5000);
            boolean onlineLogin = LOGIN_PATH.equals(path) && BASE_URL.startsWith("https://");
            connection.setReadTimeout(onlineLogin ? 75_000 : 7_000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }

            if (body != null) {
                byte[] json = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(json.length);
                connection.setDoOutput(true);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(json);
                }
            }

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new HttpError(status);
            }

            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    bytes.write(buffer, 0, count);
                }
                return new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            connection.disconnect();
        }
    }

    static final class HttpError extends IOException {
        final int status;

        HttpError(int status) {
            super("HTTP " + status);
            this.status = status;
        }
    }
}
