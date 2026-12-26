package de.pythonfitness.coaching;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

final class PlanDraftStore {
    private final SharedPreferences drafts;

    PlanDraftStore(Context context) {
        drafts = context.getSharedPreferences("training_plan_drafts", Context.MODE_PRIVATE);
    }

    private String key(String email) {
        return BuildConfig.COACH_API_URL + "|" + email.trim().toLowerCase(Locale.ROOT);
    }

    CoachingApi.Plan load(String email) throws JSONException {
        String saved = drafts.getString(key(email), null);
        return saved == null ? null : CoachingApi.parsePlan(new JSONObject(saved));
    }

    boolean save(String email, CoachingApi.Plan plan) throws JSONException {
        JSONArray days = new JSONArray();
        for (CoachingApi.Day day : plan.days()) {
            JSONArray exercises = new JSONArray();
            for (CoachingApi.Exercise exercise : day.exercises()) {
                exercises.put(new JSONObject()
                        .put("name", exercise.name())
                        .put("sets", exercise.sets())
                        .put("reps", exercise.reps())
                        .put("instructions", exercise.instructions())
                        .put("video_path", exercise.videoPath()));
            }
            days.put(new JSONObject().put("name", day.name()).put("exercises", exercises));
        }
        JSONObject draft = new JSONObject().put("name", plan.name()).put("days", days);
        return drafts.edit().putString(key(email), draft.toString()).commit();
    }
}
