package de.pythonfitness.coaching;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONException;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String DEMO_EMAIL = "demo@pythonfitness.test";
    private static final String DEMO_PASSWORD = "TrainingDemo2026!";

    private final CoachingApi api = new CoachingApi();
    private final ExecutorService network = Executors.newSingleThreadExecutor();

    private ScrollView scroll;
    private View loginPanel;
    private EditText email;
    private EditText password;
    private Button loginButton;
    private Button demoButton;
    private ProgressBar loginProgress;
    private TextView loginStatus;

    private View planPanel;
    private TextView planTitle;
    private TextView planStatus;
    private LinearLayout planDays;

    private View videoPanel;
    private TextView videoTitle;
    private TextView videoStatus;
    private VideoView video;
    private Button videoAction;

    private Session session;
    private boolean resumed;
    private boolean videoCompleted;

    private record Session(String token, CoachingApi.Plan plan) {}

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        scroll = findViewById(R.id.coach_scroll);
        loginPanel = findViewById(R.id.login_panel);
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        password.setSaveEnabled(false);
        loginButton = findViewById(R.id.login_button);
        demoButton = findViewById(R.id.demo_button);
        loginProgress = findViewById(R.id.login_progress);
        loginStatus = findViewById(R.id.login_status);

        planPanel = findViewById(R.id.plan_panel);
        planTitle = findViewById(R.id.plan_title);
        planStatus = findViewById(R.id.plan_status);
        planDays = findViewById(R.id.plan_days);

        videoPanel = findViewById(R.id.video_panel);
        videoTitle = findViewById(R.id.video_title);
        videoStatus = findViewById(R.id.video_status);
        video = findViewById(R.id.exercise_video);
        videoAction = findViewById(R.id.video_action);

        applyWindowInsets();
        loginButton.setOnClickListener(view -> signIn());
        demoButton.setOnClickListener(view -> {
            email.setText(DEMO_EMAIL);
            password.setText(DEMO_PASSWORD);
            signIn();
        });
        findViewById(R.id.sign_out).setOnClickListener(view -> signOut());
        findViewById(R.id.open_technik_check).setOnClickListener(view ->
                startActivity(new Intent(this, TechnikCheckActivity.class)));
        videoAction.setOnClickListener(view -> togglePlayback());
        video.setOnPreparedListener(player -> {
            videoCompleted = false;
            videoAction.setVisibility(View.VISIBLE);
            updatePlayback(resumed);
        });
        video.setOnCompletionListener(player -> {
            videoCompleted = true;
            videoAction.setText("Erneut abspielen");
            videoStatus.setText("Video beendet.");
        });
        video.setOnErrorListener((player, type, detail) -> {
            videoAction.setVisibility(View.GONE);
            videoStatus.setText("Das Video konnte nicht geöffnet werden. Wähle es erneut aus.");
            return true;
        });

        if (getLastNonConfigurationInstance() instanceof Session restoredSession) {
            session = restoredSession;
            showPlan(session.plan());
        }
    }

    private void applyWindowInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((view, windowInsets) -> {
                Insets insets = windowInsets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                return WindowInsets.CONSUMED;
            });
            scroll.requestApplyInsets();
        }
    }

    private void signIn() {
        String enteredEmail = email.getText().toString().trim();
        String enteredPassword = password.getText().toString();
        if (enteredEmail.isEmpty() || enteredPassword.isEmpty()) {
            loginStatus.setText("Gib deine E-Mail-Adresse und dein Passwort ein.");
            return;
        }

        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        keyboard.hideSoftInputFromWindow(password.getWindowToken(), 0);
        setLoading(true);
        loginStatus.setText("Trainingsplan wird geladen …");

        network.execute(() -> {
            try {
                String token = api.login(enteredEmail, enteredPassword);
                CoachingApi.Plan plan = api.loadPlan(token);
                runOnUiThread(() -> {
                    if (isDestroyed()) {
                        return;
                    }
                    session = new Session(token, plan);
                    setLoading(false);
                    loginStatus.setText("");
                    password.setText("");
                    showPlan(plan);
                });
            } catch (CoachingApi.HttpError error) {
                showLoginError(switch (error.status) {
                    case 401, 403 -> "Anmeldung fehlgeschlagen. Prüfe E-Mail und Passwort.";
                    case 404 -> "Für dieses Konto ist noch kein Trainingsplan hinterlegt.";
                    case 429 -> "Zu viele Versuche. Warte kurz und probiere es erneut.";
                    default -> "Der Trainingsplan konnte nicht geladen werden.";
                });
            } catch (IOException error) {
                showLoginError("Das Backend isst nicht erreichbar. Prüfe die lokale Verbindung.");
            } catch (JSONException error) {
                showLoginError("Die Antwort vom Backend war unvollständig.");
            }
        });
    }

    private void showLoginError(String message) {
        runOnUiThread(() -> {
            if (!isDestroyed()) {
                setLoading(false);
                loginStatus.setText(message);
            }
        });
    }

    private void setLoading(boolean loading) {
        loginProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        email.setEnabled(!loading);
        password.setEnabled(!loading);
        loginButton.setEnabled(!loading);
        demoButton.setEnabled(!loading);
    }

    private void showPlan(CoachingApi.Plan plan) {
        loginPanel.setVisibility(View.GONE);
        planPanel.setVisibility(View.VISIBLE);
        planTitle.setText(plan.name());
        planStatus.setText(plan.days().isEmpty() ? "Dieser Plan enthält noch keine Trainingstage." : "");

        planDays.removeAllViews();
        for (CoachingApi.Day day : plan.days()) {
            TextView dayTitle = text(day.name(), 19, R.color.ink, true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dayTitle.setAccessibilityHeading(true);
            }
            addRow(planDays, dayTitle, 8, 8);
            for (CoachingApi.Exercise exercise : day.exercises()) {
                addExercise(exercise);
            }
        }

        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    private void addExercise(CoachingApi.Exercise exercise) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.coach_card);
        int padding = dp(15);
        card.setPadding(padding, padding, padding, padding);

        addRow(card, text(exercise.name(), 18, R.color.ink, true), 0, 0);
        addRow(card, text(exercise.sets() + " Sätze · " + exercise.reps(),
                14, R.color.accent, true), 4, 0);
        if (!exercise.instructions().isEmpty()) {
            addRow(card, text(exercise.instructions(), 14, R.color.muted, false), 7, 0);
        }
        if (exercise.videoPath() != null) {
            Button openVideo = new Button(this, null, 0, R.style.CoachPrimaryButton);
            openVideo.setText("Übungsvideo abspielen");
            openVideo.setContentDescription("Übungsvideo abspielen: " + exercise.name());
            openVideo.setOnClickListener(view -> playExerciseVideo(exercise));
            addRow(card, openVideo, 9, 0);
        }
        addRow(planDays, card, 0, 10);
    }

    private TextView text(String value, int sizeSp, int color, boolean emphasis) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(getColor(color));
        if (emphasis) {
            view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return view;
    }

    private void addRow(LinearLayout parent, View view, int marginTop, int marginBottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(marginTop), 0, dp(marginBottom));
        parent.addView(view, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void playExerciseVideo(CoachingApi.Exercise exercise) {
        if (session == null) {
            return;
        }

        String url;
        try {
            url = api.videoUrl(exercise.videoPath());
        } catch (IllegalArgumentException error) {
            planStatus.setText("Für diese Übung steht gerade kein Video zur Verfügung.");
            return;
        }

        planStatus.setText("");
        video.stopPlayback();
        videoCompleted = false;
        videoPanel.setVisibility(View.VISIBLE);
        videoTitle.setText(exercise.name());
        videoStatus.setText("Video wird geladen …");
        videoAction.setVisibility(View.GONE);
        video.setVideoURI(Uri.parse(url), Collections.singletonMap(
                "Authorization", "Bearer " + session.token()));
        videoPanel.post(() -> {
            Rect bounds = new Rect();
            videoPanel.getDrawingRect(bounds);
            videoPanel.requestRectangleOnScreen(bounds, false);
        });
    }

    private void togglePlayback() {
        if (video.isPlaying()) {
            updatePlayback(false);
        } else {
            if (videoCompleted) {
                video.seekTo(0);
                videoCompleted = false;
            }
            updatePlayback(true);
        }
    }

    private void updatePlayback(boolean play) {
        if (play) {
            video.start();
            videoAction.setText("Pause");
            videoStatus.setText("Video läuft.");
        } else {
            video.pause();
            videoAction.setText("Abspielen");
            videoStatus.setText("Video pausiert.");
        }
    }

    private void signOut() {
        session = null;
        video.stopPlayback();
        videoPanel.setVisibility(View.GONE);
        planPanel.setVisibility(View.GONE);
        planDays.removeAllViews();
        loginPanel.setVisibility(View.VISIBLE);
        loginStatus.setText("");
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return session;
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (videoAction.getVisibility() == View.VISIBLE && !videoCompleted) {
            updatePlayback(false);
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        video.stopPlayback();
        network.shutdownNow();
        super.onDestroy();
    }
}
