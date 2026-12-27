package de.pythonfitness.coaching;

import android.content.Context;
import android.content.SharedPreferences;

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
        JSONObject draft = CoachingApi.serializePlan(plan);
        return drafts.edit().putString(key(email), draft.toString()).commit();
    }
}
