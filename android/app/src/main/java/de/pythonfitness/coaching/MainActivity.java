package de.pythonfitness.coaching;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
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

import androidx.activity.ComponentActivity;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public final class MainActivity extends ComponentActivity {
    private static final String EXPANDED_DAYS = "expandedDays";
    private static final String PLAN_VISIBLE = "planVisible";
    private static final String DEMO_EMAIL = "demo@pythonfitness.test";
    private static final String DEMO_PASSWORD = "TrainingDemo2026!";

    private final Set<Integer> expandedDays = new HashSet<>();

    private CoachingViewModel viewModel;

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
    private TextView planSummary;
    private Button editPlanCopy;
    private Button togglePlanCopy;
    private AlertDialog copyEditor;
    private CoachingApi.Plan displayedPlan;
    private TextView planStatus;
    private LinearLayout planDays;

    private View videoPanel;
    private TextView videoTitle;
    private TextView videoStatus;
    private VideoView video;
    private Button videoAction;

    private boolean restorePlanScroll;
    private boolean resumed;
    private boolean videoCompleted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        viewModel = new ViewModelProvider(this).get(CoachingViewModel.class);
        expandedDays.add(0);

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
        planSummary = findViewById(R.id.plan_summary);
        editPlanCopy = findViewById(R.id.edit_plan_copy);
        togglePlanCopy = findViewById(R.id.toggle_plan_copy);
        editPlanCopy.setOnClickListener(view -> editCopy());
        togglePlanCopy.setOnClickListener(view -> {
            if (viewModel.screenState().getValue() instanceof CoachingViewModel.PlanReady ready) {
                viewModel.showCopy(!ready.showingCopy());
            }
        });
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
        findViewById(R.id.sign_out).setOnClickListener(view -> viewModel.signOut());
        findViewById(R.id.open_technik_check).setOnClickListener(view ->
                startActivity(new Intent(this, TechnikCheckActivity.class)));
        findViewById(R.id.open_pump_pause).setOnClickListener(view ->
                startActivity(new Intent(this, PumpPauseActivity.class)));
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

        if (savedInstanceState != null) {
            ArrayList<Integer> savedDays = savedInstanceState.getIntegerArrayList(EXPANDED_DAYS);
            if (savedDays != null) {
                expandedDays.clear();
                expandedDays.addAll(savedDays);
            }
            restorePlanScroll = savedInstanceState.getBoolean(PLAN_VISIBLE);
        }

        viewModel.screenState().observe(this, this::renderScreen);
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
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        keyboard.hideSoftInputFromWindow(password.getWindowToken(), 0);
        viewModel.signIn(email.getText().toString().trim(), password.getText().toString());
    }

    private void renderScreen(CoachingViewModel.ScreenState state) {
        if (state instanceof CoachingViewModel.PlanReady ready) {
            setLoading(false);
            setLoginStatus(0);
            password.setText("");
            if (displayedPlan != ready.plan()) {
                displayedPlan = ready.plan();
                showPlan(displayedPlan);
                if (ready.showingCopy()) {
                    planSummary.append(" · " + getString(R.string.copy_label));
                }
            }
            editPlanCopy.setEnabled(!ready.saving());
            togglePlanCopy.setEnabled(!ready.saving());
            togglePlanCopy.setVisibility(ready.draft() == null ? View.GONE : View.VISIBLE);
            togglePlanCopy.setText(ready.showingCopy() ? R.string.copy_show_assigned : R.string.copy_show);
            if (ready.message() != 0) {
                setPlanStatus(ready.message());
            }
            if (copyEditor != null) {
                if (ready.message() == R.string.copy_saved || ready.message() == R.string.copy_saved_online_only) {
                    copyEditor.dismiss();
                } else {
                    Button save = copyEditor.getButton(AlertDialog.BUTTON_POSITIVE);
                    save.setEnabled(!ready.saving());
                    if (ready.message() == R.string.copy_save_failed || ready.message() == R.string.copy_conflict
                            || ready.message() == R.string.copy_invalid_plan) {
                        save.setError(getString(ready.message()));
                    }
                }
            }
        } else if (state instanceof CoachingViewModel.Loading) {
            setLoading(true);
            setLoginStatus(R.string.login_loading);
        } else if (state instanceof CoachingViewModel.Login login) {
            if (planPanel.getVisibility() == View.VISIBLE || restorePlanScroll) {
                returnToLogin();
            }
            setLoading(false);
            setLoginStatus(login.message());
        }
    }

    private void editCopy() {
        if (!(viewModel.screenState().getValue() instanceof CoachingViewModel.PlanReady ready)
                || ready.saving()) {
            return;
        }

        CoachingApi.Plan source = ready.draft() == null ? ready.assigned() : ready.draft();
        ScrollView editorScroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(12));
        editorScroll.addView(form);
        EditText name = editorField(form, getString(R.string.copy_plan_name), source.name(),
                InputType.TYPE_CLASS_TEXT, 120);

        ArrayList<ExerciseFields> fields = new ArrayList<>();
        for (CoachingApi.Day day : source.days()) {
            addRow(form, text(day.name(), 18, R.color.accent, true), 16, 4);
            for (CoachingApi.Exercise exercise : day.exercises()) {
                addRow(form, text(exercise.name(), 16, R.color.ink, true), 8, 0);
                EditText sets = editorField(form, getString(R.string.copy_sets),
                        String.valueOf(exercise.sets()), InputType.TYPE_CLASS_NUMBER, 3);
                EditText reps = editorField(form, getString(R.string.copy_reps), exercise.reps(),
                        InputType.TYPE_CLASS_TEXT, 80);
                fields.add(new ExerciseFields(sets, reps));
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.copy_edit)
                .setView(editorScroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.copy_save, null)
                .create();
        dialog.show();
        copyEditor = dialog;
        dialog.setOnDismissListener(ignored -> copyEditor = null);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            CoachingApi.Plan copy = readEditor(source, name, fields);
            if (copy != null) {
                viewModel.saveCopy(copy);
            }
        });
    }

    private EditText editorField(LinearLayout form, String label, String value, int type, int maxLength) {
        TextView caption = text(label, 14, R.color.muted, false);
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        caption.setLabelFor(field.getId());
        field.setSingleLine(true);
        field.setInputType(type);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        field.setText(value);
        addRow(form, caption, 6, 0);
        addRow(form, field, 0, 0);
        return field;
    }

    private CoachingApi.Plan readEditor(CoachingApi.Plan source, EditText name,
                                       ArrayList<ExerciseFields> fields) {
        String title = name.getText().toString().trim();
        if (title.isEmpty()) {
            name.setError(getString(R.string.copy_required));
            name.requestFocus();
            return null;
        }
        ArrayList<CoachingApi.Day> days = new ArrayList<>();
        int index = 0;
        for (CoachingApi.Day day : source.days()) {
            ArrayList<CoachingApi.Exercise> exercises = new ArrayList<>();
            for (CoachingApi.Exercise exercise : day.exercises()) {
                ExerciseFields input = fields.get(index++);
                int sets;
                try {
                    sets = Integer.parseInt(input.sets().getText().toString().trim());
                } catch (NumberFormatException error) {
                    sets = 0;
                }
                if (sets < 1) {
                    input.sets().setError(getString(R.string.copy_positive_sets));
                    input.sets().requestFocus();
                    return null;
                }
                String reps = input.reps().getText().toString().trim();
                if (reps.isEmpty()) {
                    input.reps().setError(getString(R.string.copy_required));
                    input.reps().requestFocus();
                    return null;
                }
                exercises.add(new CoachingApi.Exercise(exercise.name(), sets, reps,
                        exercise.instructions(), exercise.videoPath()));
            }
            days.add(new CoachingApi.Day(day.name(), exercises));
        }
        return new CoachingApi.Plan(title, days);
    }

    private record ExerciseFields(EditText sets, EditText reps) {}

    private void setLoginStatus(int message) {
        loginStatus.setText(message == 0 ? "" : getString(message));
        loginStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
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
        setPlanStatus(plan.days().isEmpty() ? R.string.plan_no_training_days : 0);

        planDays.removeAllViews();
        int totalExercises = 0;
        for (int dayIndex = 0; dayIndex < plan.days().size(); dayIndex++) {
            CoachingApi.Day day = plan.days().get(dayIndex);
            addTrainingDay(day, dayIndex);
            totalExercises += day.exercises().size();
        }

        int dayCount = plan.days().size();
        String dayLabel = getResources().getQuantityString(R.plurals.training_day_count, dayCount, dayCount);
        planSummary.setText(getString(R.string.training_plan_summary, dayLabel, exerciseCount(totalExercises)));

        if (!restorePlanScroll) {
            scroll.post(() -> scroll.scrollTo(0, 0));
        }
        restorePlanScroll = false;
    }

    private void setPlanStatus(int message) {
        planStatus.setText(message == 0 ? "" : getString(message));
        planStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
    }

    private String exerciseCount(int count) {
        return getResources().getQuantityString(R.plurals.training_exercise_count, count, count);
    }

    private void addTrainingDay(CoachingApi.Day day, int dayIndex) {
        View card = getLayoutInflater().inflate(R.layout.item_training_day, planDays, false);
        card.setSaveFromParentEnabled(false);
        Button toggle = card.findViewById(R.id.training_day_toggle);
        TextView indicator = card.findViewById(R.id.training_day_indicator);
        TextView summary = card.findViewById(R.id.training_day_summary);
        LinearLayout exercises = card.findViewById(R.id.training_day_exercises);

        toggle.setText(day.name());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            toggle.setAccessibilityHeading(true);
        }
        String count = exerciseCount(day.exercises().size());
        summary.setText(count);

        for (CoachingApi.Exercise exercise : day.exercises()) {
            addExercise(exercises, exercise);
        }

        updateTrainingDay(toggle, indicator, exercises, count, expandedDays.contains(dayIndex));
        toggle.setOnClickListener(view -> {
            boolean expanded = expandedDays.add(dayIndex);
            if (!expanded) {
                expandedDays.remove(dayIndex);
            }
            updateTrainingDay(toggle, indicator, exercises, count, expanded);
        });

        addRow(planDays, card, 0, 10);
    }

    private void updateTrainingDay(Button toggle, TextView indicator, View exercises,
                                   String exerciseCount, boolean expanded) {
        exercises.setVisibility(expanded ? View.VISIBLE : View.GONE);
        indicator.setText(expanded ? R.string.training_day_minus : R.string.training_day_plus);
        toggle.setContentDescription(getString(R.string.training_day_accessibility, toggle.getText(),
                exerciseCount, getString(expanded ? R.string.training_day_expanded : R.string.training_day_collapsed)));
    }

    private void addExercise(LinearLayout parent, CoachingApi.Exercise exercise) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.coach_field);
        int padding = dp(12);
        row.setPadding(padding, padding, padding, padding);

        addRow(row, text(exercise.name(), 17, R.color.ink, true), 0, 0);
        addRow(row, text(getString(R.string.training_exercise_dose, exercise.sets(), exercise.reps()),
                14, R.color.accent, true), 4, 0);
        if (!exercise.instructions().isEmpty()) {
            addRow(row, text(exercise.instructions(), 14, R.color.muted, false), 6, 0);
        }
        if (exercise.videoPath() != null) {
            Button openVideo = new Button(this, null, 0, R.style.CoachPrimaryButton);
            openVideo.setText(R.string.training_exercise_video);
            openVideo.setContentDescription(getString(R.string.training_exercise_video_accessibility, exercise.name()));
            openVideo.setOnClickListener(view -> playExerciseVideo(exercise));
            addRow(row, openVideo, 9, 0);
        }
        addRow(parent, row, parent.getChildCount() == 0 ? 0 : 8, 0);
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
        CoachingViewModel.VideoSource source = viewModel.videoSource(exercise);
        if (source == null) {
            setPlanStatus(R.string.training_video_unavailable);
            return;
        }

        setPlanStatus(0);
        video.stopPlayback();
        videoCompleted = false;
        videoPanel.setVisibility(View.VISIBLE);
        videoTitle.setText(exercise.name());
        videoStatus.setText("Video wird geladen …");
        videoAction.setVisibility(View.GONE);
        video.setVideoURI(Uri.parse(source.url()), source.headers());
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

    private void returnToLogin() {
        displayedPlan = null;
        if (copyEditor != null) {
            copyEditor.dismiss();
        }
        video.stopPlayback();
        videoAction.setVisibility(View.GONE);
        videoPanel.setVisibility(View.GONE);
        planPanel.setVisibility(View.GONE);
        planDays.removeAllViews();
        expandedDays.clear();
        expandedDays.add(0);
        restorePlanScroll = false;
        loginPanel.setVisibility(View.VISIBLE);
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putIntegerArrayList(EXPANDED_DAYS, new ArrayList<>(expandedDays));
        outState.putBoolean(PLAN_VISIBLE, planPanel.getVisibility() == View.VISIBLE);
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
        super.onDestroy();
    }
}
