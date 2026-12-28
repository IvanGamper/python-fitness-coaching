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
    // Die Oberfläche hat drei Zustände: Anmeldung, Laden und geladener Trainingsplan.
    sealed interface ScreenState permits Login, Loading, PlanReady {}

    record Login(@StringRes int message) implements ScreenState {}
    record Loading() implements ScreenState {}
    // Enthält den zugewiesenen Plan, die persönliche Kopie und den aktuellen Speicherstatus.
    record PlanReady(CoachingApi.Plan assigned, CoachingApi.Plan draft, boolean showingCopy,
                     boolean saving, int revision, @StringRes int message) implements ScreenState {
        // Liefert den Plan, den die Oberfläche gerade anzeigen soll.
        CoachingApi.Plan plan() {
            return showingCopy ? draft : assigned;
        }
    }
    // Bündelt die Video-URL mit den HTTP-Headern für die Wiedergabe.
    record VideoSource(String url, Map<String, String> headers) {}

    private final CoachingApi api = new CoachingApi();
    // Ein Hintergrundthread führt Netzwerkaufgaben nacheinander aus.
    // Der Handler bringt Ergebnisse zurück auf den UI-Thread.
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<ScreenState> screenState = new MutableLiveData<>(new Login(0));

    private final PlanDraftStore drafts;
    private String accountEmail;
    private String sessionToken;
    private boolean cleared;

    public CoachingViewModel(Application application) {
        super(application);
        // Der lokale Plankopienspeicher nutzt den Anwendungskontext.
        drafts = new PlanDraftStore(application);
    }

    // Die Activity kann den Zustand beobachten. Das ViewModel verwaltet die Änderungen.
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

        // Wechsle vor dem Netzwerkaufruf in den Ladezustand, damit die Oberfläche
        // den Fortschritt anzeigen kann.
        screenState.setValue(new Loading());
        network.execute(() -> {
            try {
                String token = api.login(email, password);
                CoachingApi.Plan plan = api.loadPlan(token);
                CoachingApi.Plan draft = null;
                int draftMessage = 0;
                // Lade zuerst die lokale Kopie. Ist eine Online-Kopie verfügbar, hat sie Vorrang.
                try {
                    draft = drafts.load(email);
                } catch (JSONException error) {
                    draftMessage = R.string.copy_load_failed;
                }
                // 0 steht für eine noch nicht vorhandene Online-Kopie. -1 bedeutet, dass
                // ihre Revision wegen eines Ladefehlers unbekannt ist.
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
                // Übernimm das Konto und veröffentliche den geladenen Plan auf dem UI-Thread,
                // solange das ViewModel aktiv ist.
                mainThread.post(() -> {
                    if (!cleared) {
                        accountEmail = email;
                        sessionToken = token;
                        screenState.setValue(ready);
                    }
                });
            } catch (CoachingApi.HttpError error) {
                // Übersetze HTTP-, Verbindungs- und JSON-Fehler in Meldungen für den Anmeldebildschirm.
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

    // Wechsle zwischen zugewiesenem Plan und Kopie, sobald eine Kopie vorliegt
    // und kein Speichervorgang läuft.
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
        // Ohne bekannte Serverrevision können wir die Kopie nicht sicher speichern.
        if (ready.revision() < 0) {
            screenState.setValue(failedSave(ready, R.string.copy_save_failed));
            return;
        }
        screenState.setValue(new PlanReady(ready.assigned(), ready.draft(), ready.showingCopy(),
                true, ready.revision(), 0));
        network.execute(() -> {
            PlanReady result;
            try {
                // Der Server prüft die erwartete Revision, damit wir keine neuere Kopie
                // von einem anderen Gerät überschreiben.
                CoachingApi.SavedCopy remote = api.saveCopy(token, copy, ready.revision());
                // Lege den vom Server bestätigten Plan lokal ab.
                // Schlägt das fehl, ist die Kopie weiterhin online gespeichert.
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
                // Aktualisiere die Oberfläche nur für die Sitzung, die den Speichervorgang gestartet hat.
                if (!cleared && token.equals(sessionToken)) {
                    screenState.setValue(savedState);
                }
            });
        });
    }

    // Behalte die bisher angezeigten Plandaten und beende den Speicherstatus
    // mit einer Fehlermeldung.
    private PlanReady failedSave(PlanReady ready, @StringRes int message) {
        return new PlanReady(ready.assigned(), ready.draft(), ready.showingCopy(), false,
                ready.revision(), message);
    }

    // Erzeuge eine Videoquelle mit geprüfter URL und dem Sitzungstoken für den HTTP-Aufruf.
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

    // Verwirf die lokale Sitzung und zeige wieder die Anmeldung.
    void signOut() {
        accountEmail = null;
        sessionToken = null;
        screenState.setValue(new Login(0));
    }

    // Markiere das ViewModel als beendet, stoppe den Hintergrundexecutor
    // und entferne ausstehende UI-Aufgaben.
    @Override
    protected void onCleared() {
        cleared = true;
        sessionToken = null;
        network.shutdownNow();
        mainThread.removeCallbacksAndMessages(null);
        super.onCleared();
    }
}
