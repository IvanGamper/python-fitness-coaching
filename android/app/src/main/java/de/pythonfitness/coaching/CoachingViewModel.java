package de.pythonfitness.coaching;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.AndroidViewModel;

import org.json.JSONException;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CoachingViewModel extends AndroidViewModel {
    sealed interface ScreenState permits Login, Loading, PlanReady {}

    record Login(@StringRes int message) implements ScreenState {}
    record Loading() implements ScreenState {}
    record PlanReady(CoachingApi.Plan assigned, CoachingApi.Plan draft, boolean showingCopy,
                     boolean saving, int revision, @StringRes int message) implements ScreenState {
        CoachingApi.Plan plan() {
            return showingCopy ? draft : assigned;
        }
    }
    record VideoSource(String url, Map<String, String> headers) {}

    private final CoachingApi api = new CoachingApi();
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<ScreenState> screenState = new MutableLiveData<>(new Login(0));

    private final PlanDraftStore drafts;
    private String accountEmail;
    private String sessionToken;
    private boolean cleared;

    public CoachingViewModel(Application application) {
        super(application);
        drafts = new PlanDraftStore(application);
    }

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
                CoachingApi.Plan draft = null;
                int draftMessage = 0;
                try {
                    draft = drafts.load(email);
                } catch (JSONException error) {
                    draftMessage = R.string.copy_load_failed;
                }
                int revision = 0;
                try {
                    CoachingApi.SavedCopy remote = api.loadCopy(token);
                    if (remote != null) {
                        draft = remote.plan();
                        revision = remote.revision();
                        draftMessage = 0;
                    }
                } catch (IOException | JSONException error) {
                    revision = -1;
                    draftMessage = R.string.copy_load_failed;
                }
                PlanReady ready = new PlanReady(plan, draft, draft != null, false, revision, draftMessage);
                mainThread.post(() -> {
                    if (!cleared) {
                        accountEmail = email;
                        sessionToken = token;
                        screenState.setValue(ready);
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

    void showCopy(boolean show) {
        if (screenState.getValue() instanceof PlanReady ready && !ready.saving() && ready.draft() != null) {
            screenState.setValue(new PlanReady(ready.assigned(), ready.draft(), show, false, ready.revision(), 0));
        }
    }

    void saveCopy(CoachingApi.Plan copy) {
        if (!(screenState.getValue() instanceof PlanReady ready) || ready.saving()) {
            return;
        }

        String account = accountEmail;
        String token = sessionToken;
        if (ready.revision() < 0) {
            screenState.setValue(failedSave(ready, R.string.copy_save_failed));
            return;
        }
        screenState.setValue(new PlanReady(ready.assigned(), ready.draft(), ready.showingCopy(),
                true, ready.revision(), 0));
        network.execute(() -> {
            PlanReady result;
            try {
                CoachingApi.SavedCopy remote = api.saveCopy(token, copy, ready.revision());
                boolean cached;
                try {
                    cached = drafts.save(account, remote.plan());
                } catch (JSONException error) {
                    cached = false;
                }
                result = new PlanReady(ready.assigned(), remote.plan(), true, false, remote.revision(),
                        cached ? R.string.copy_saved : R.string.copy_saved_online_only);
            } catch (CoachingApi.HttpError error) {
                int message = switch (error.status) {
                    case 409 -> R.string.copy_conflict;
                    case 422 -> R.string.copy_invalid_plan;
                    default -> R.string.copy_save_failed;
                };
                result = failedSave(ready, message);
            } catch (IOException | JSONException error) {
                result = failedSave(ready, R.string.copy_save_failed);
            }
            PlanReady savedState = result;
            mainThread.post(() -> {
                if (!cleared && token.equals(sessionToken)) {
                    screenState.setValue(savedState);
                }
            });
        });
    }

    private PlanReady failedSave(PlanReady ready, @StringRes int message) {
        return new PlanReady(ready.assigned(), ready.draft(), ready.showingCopy(), false,
                ready.revision(), message);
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
        accountEmail = null;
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
