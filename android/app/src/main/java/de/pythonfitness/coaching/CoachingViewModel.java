package de.pythonfitness.coaching;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.json.JSONException;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CoachingViewModel extends ViewModel {
    sealed interface ScreenState permits Login, Loading, PlanReady {}

    record Login(@StringRes int message) implements ScreenState {}
    record Loading() implements ScreenState {}
    record PlanReady(CoachingApi.Plan plan) implements ScreenState {}
    record VideoSource(String url, Map<String, String> headers) {}

    private final CoachingApi api = new CoachingApi();
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<ScreenState> screenState = new MutableLiveData<>(new Login(0));

    private String sessionToken;
    private boolean cleared;

    LiveData<ScreenState> screenState() {
        return screenState;
    }

    void signIn(String email, String password) {
        if (!(screenState.getValue() instanceof Login)) {
            return;
        }
        if (email.isEmpty() || password.isEmpty()) {
            screenState.setValue(new Login(R.string.login_missing_credentials));
            return;
        }

        screenState.setValue(new Loading());
        network.execute(() -> {
            try {
                String token = api.login(email, password);
                CoachingApi.Plan plan = api.loadPlan(token);
                mainThread.post(() -> {
                    if (!cleared) {
                        sessionToken = token;
                        screenState.setValue(new PlanReady(plan));
                    }
                });
            } catch (CoachingApi.HttpError error) {
                showLoginError(switch (error.status) {
                    case 401, 403 -> R.string.login_bad_credentials;
                    case 404 -> R.string.login_plan_missing;
                    case 429 -> R.string.login_too_many_attempts;
                    default -> R.string.login_plan_unavailable;
                });
            } catch (IOException error) {
                showLoginError(R.string.login_connection_error);
            } catch (JSONException error) {
                showLoginError(R.string.login_invalid_response);
            }
        });
    }

    private void showLoginError(@StringRes int message) {
        mainThread.post(() -> {
            if (!cleared) {
                screenState.setValue(new Login(message));
            }
        });
    }

    VideoSource videoSource(CoachingApi.Exercise exercise) {
        if (sessionToken == null || exercise.videoPath() == null) {
            return null;
        }
        try {
            return new VideoSource(api.videoUrl(exercise.videoPath()),
                    Collections.singletonMap("Authorization", "Bearer " + sessionToken));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    void signOut() {
        sessionToken = null;
        screenState.setValue(new Login(0));
    }

    @Override
    protected void onCleared() {
        cleared = true;
        sessionToken = null;
        network.shutdownNow();
        mainThread.removeCallbacksAndMessages(null);
        super.onCleared();
    }
}
