package com.musafirex.gs37.herolauncher;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Collator;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class HeroLauncherActivity extends Activity {
    private static final int BG = 0xFF0B1827;
    private static final int PANEL = 0xFF173448;
    private static final int INK = 0xFFE8F5F4;
    private static final int MUTED = 0xFF9FBBC5;
    private static final int ACCENT = 0xFF55C9CF;
    private enum Page { HOME, APPS, SETTINGS, HARDWARE, INPUT, ACTIVITY }
    private Page page = Page.HOME;
    private HeroView heroView;
    private TextView batteryLabel, defaultLabel, inputText;
    private static final int STEP_PERMISSION_REQUEST = 371;
    private GS37StepCounter stepCounter;
    private boolean notificationPermissionAsked, activityPermissionAsked, permissionPending;
    private static final int EXPORT_CSV_REQUEST = 372;
    private GS37ActivityEngine.Mode selectedMode = GS37ActivityEngine.Mode.WALKING;
    private boolean recordRequested;
    private TextView heroName, activitySteps, activityDetails, dailyStepsLabel, workoutHint;
    private Button stepButton, exportButton, lessButton, moreButton;
    private Spinner modeSpinner;
    private CheckBox recordCheck;
    private ListView appList;
    private ScrollView activeScroll;
    private final ArrayDeque<String> inputEvents = new ArrayDeque<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean resumed;
    private final Runnable batteryRefresh = new Runnable() {
        @Override public void run() {
            if (!resumed || page != Page.HOME) return;
            updateBattery();
            handler.postDelayed(this, 30000);
        }
    };
    private final Runnable stepRefresh = new Runnable() {
        @Override public void run() {
            if (!resumed || (page != Page.HOME && page != Page.ACTIVITY)) return;
            updateStepViews();
            handler.postDelayed(this, 500);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        heroView = new HeroView(this);
        stepCounter = GS37StepCounter.shared(this);
        showHome();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showHome();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (page == Page.HOME) {
            heroView.setRunning(true);
            restartBatteryRefresh();
        } else if (page == Page.SETTINGS && defaultLabel != null) {
            defaultLabel.setText(homeStatus());
        }
        ensureDailyTracking(false);
        restartStepRefresh();
    }

    @Override protected void onPause() {
        resumed = false;
        heroView.setRunning(false);
        handler.removeCallbacks(batteryRefresh);
        handler.removeCallbacks(stepRefresh);
        // Only UI polling stops when the display goes dark or another app opens.
        // The automatic daily foreground service owns the sensor subscription.
        super.onPause();
    }

    @Override protected void onDestroy() {
        heroView.setRunning(false);
        // Activity teardown must not terminate an ongoing service session.
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout root(Page next) {
        page = next;
        heroView.setRunning(false);
        handler.removeCallbacks(batteryRefresh);
        handler.removeCallbacks(stepRefresh);
        batteryLabel = defaultLabel = inputText = null;
        heroName = activitySteps = activityDetails = dailyStepsLabel = workoutHint = null;
        stepButton = exportButton = lessButton = moreButton = null;
        modeSpinner = null;
        recordCheck = null;
        appList = null;
        activeScroll = null;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(7), dp(5), dp(7), dp(5));
        setContentView(root);
        return root;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(9));
        return background;
    }

    private Button button(String caption, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(caption);
        b.setTextColor(INK);
        b.setTextSize(14);
        b.setMinHeight(dp(42));
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setPadding(dp(4), dp(4), dp(4), dp(4));
        b.setBackground(rounded(PANEL));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void fullButton(LinearLayout parent, String caption, Runnable action) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(44));
        params.topMargin = dp(5);
        parent.addView(button(caption, action), params);
    }

    private void rowButton(LinearLayout parent, String caption, Runnable action) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(43), 1);
        params.setMargins(dp(2), 0, dp(2), 0);
        parent.addView(button(caption, action), params);
    }

    private void titleRow(LinearLayout root, String title) {
        titleRow(root, title, this::showHome);
    }

    private void titleRow(LinearLayout root, String title, Runnable backAction) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(button("Back", backAction), new LinearLayout.LayoutParams(dp(64), dp(42)));
        TextView label = text(title, 20, INK, true);
        label.setPadding(dp(8), 0, 0, 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row, new LinearLayout.LayoutParams(-1, dp(45)));
    }

    private LinearLayout scrollContent(LinearLayout root) {
        ScrollView scroll = new ScrollView(this);
        activeScroll = scroll;
        scroll.setFillViewport(false);
        LinearLayout contents = new LinearLayout(this);
        contents.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(contents);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return contents;
    }

    private void showHome() {
        LinearLayout root = root(Page.HOME);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("hh:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(33);
        clock.setTextColor(INK);
        clock.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        top.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        batteryLabel = text("", 15, ACCENT, true);
        top.addView(batteryLabel, new LinearLayout.LayoutParams(-2, -2));
        root.addView(top);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, d MMM");
        date.setFormat24Hour("EEE, d MMM");
        date.setTextColor(MUTED);
        date.setTextSize(14);
        root.addView(date);

        if (heroView.getParent() instanceof ViewGroup)
            ((ViewGroup)heroView.getParent()).removeView(heroView);
        root.addView(heroView, new LinearLayout.LayoutParams(-1, 0, 1));
        heroView.setOnClickListener(v -> heroView.greet());

        heroName = text("", 17, INK, true);
        heroName.setGravity(Gravity.CENTER);
        root.addView(heroName);

        LinearLayout nav = new LinearLayout(this);
        rowButton(nav, "Apps", this::showApps);
        rowButton(nav, "Settings", this::showSettings);
        LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(-1, -2);
        navParams.topMargin = dp(5);
        root.addView(nav, navParams);
        heroView.setRunning(resumed);
        restartBatteryRefresh();
        restartStepRefresh();
    }

    private void restartBatteryRefresh() {
        handler.removeCallbacks(batteryRefresh);
        updateBattery();
        if (resumed && page == Page.HOME) handler.postDelayed(batteryRefresh, 30000);
    }

    private void updateBattery() {
        if (batteryLabel == null) return;
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        batteryLabel.setText(level < 0 || scale <= 0 ? "--%" : Math.round(level * 100f / scale) + "%");
    }

    private static final class AppEntry {
        final ResolveInfo info;
        final String label;
        final ComponentName component;
        AppEntry(ResolveInfo info, PackageManager manager) {
            this.info = info;
            CharSequence name = info.loadLabel(manager);
            label = name == null ? info.activityInfo.packageName : name.toString();
            component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
        }
    }

    private List<AppEntry> listApps() {
        PackageManager manager = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ArrayList<AppEntry> apps = new ArrayList<>();
        Set<ComponentName> seen = new HashSet<>();
        for (ResolveInfo info : manager.queryIntentActivities(intent, 0)) {
            if (info.activityInfo == null || getPackageName().equals(info.activityInfo.packageName)) continue;
            AppEntry app = new AppEntry(info, manager);
            if (seen.add(app.component)) apps.add(app);
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(a.label, b.label));
        return apps;
    }

    private void showApps() {
        LinearLayout root = root(Page.APPS);
        titleRow(root, "Apps");
        List<AppEntry> apps = listApps();
        if (apps.isEmpty()) root.addView(text("No launchable apps found.", 16, MUTED, false));
        ListView list = new ListView(this);
        appList = list;
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return apps.size(); }
            @Override public Object getItem(int position) { return apps.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row;
                if (convertView == null) {
                    row = new LinearLayout(HeroLauncherActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(6), dp(5), dp(6), dp(5));
                    row.setMinimumHeight(dp(48));
                    ImageView icon = new ImageView(HeroLauncherActivity.this);
                    row.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
                    TextView title = text("", 17, INK, false);
                    title.setMaxLines(2);
                    title.setPadding(dp(9), 0, 0, 0);
                    row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
                } else row = (LinearLayout)convertView;
                AppEntry app = apps.get(position);
                ((ImageView)row.getChildAt(0)).setImageDrawable(app.info.loadIcon(getPackageManager()));
                ((TextView)row.getChildAt(1)).setText(app.label);
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry app = apps.get(position);
            Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            open(intent, "Unable to launch " + app.label);
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private boolean isDefaultHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo selected = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return selected != null && selected.activityInfo != null &&
            getPackageName().equals(selected.activityInfo.packageName);
    }

    private String homeStatus() {
        return isDefaultHome() ? "Default Home: Hero Launcher" : "Default Home: other or not selected";
    }

    private void chooseHome() {
        if (!open(new Intent(Settings.ACTION_HOME_SETTINGS), null))
            open(new Intent(Settings.ACTION_SETTINGS), "Home settings unavailable on this firmware");
    }

    private boolean open(Intent intent, String error) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException ex) {
            if (error != null) Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void showSettings() {
        LinearLayout root = root(Page.SETTINGS);
        titleRow(root, "Settings");
        LinearLayout body = scrollContent(root);
        defaultLabel = text(homeStatus(), 15, ACCENT, false);
        body.addView(defaultLabel);
        fullButton(body, "Choose default Home", this::chooseHome);
        fullButton(body, "Android Settings", () -> open(new Intent(Settings.ACTION_SETTINGS), "Settings unavailable"));
        fullButton(body, "Activity", this::showActivity);
        fullButton(body, "Hardware", this::showHardware);
        fullButton(body, "Input test", this::showInput);
        body.addView(text("Hero Launcher 0.1.7 • " + BuildConfig.DIM_ID, 13, MUTED, false));
    }

    private void copy(String value) {
        ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("GS37 diagnostics", value));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void showActivity() {
        LinearLayout root = root(Page.ACTIVITY);
        titleRow(root, "Activity", this::showSettings);
        LinearLayout body = scrollContent(root);
        dailyStepsLabel = text("", 21, ACCENT, true);
        body.addView(dailyStepsLabel);
        body.addView(text("Workout", 16, INK, true));
        GS37ActivityEngine engine = stepCounter.getEngine();
        if (engine.isTraining()) selectedMode = engine.mode();
        modeSpinner = new Spinner(this);
        ArrayAdapter<GS37ActivityEngine.Mode> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, GS37ActivityEngine.Mode.values());
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modeSpinner.setAdapter(adapter);
        modeSpinner.setBackground(rounded(PANEL));
        modeSpinner.setSelection(selectedMode.ordinal());
        body.addView(modeSpinner, new LinearLayout.LayoutParams(-1, dp(46)));
        workoutHint = text("", 13, MUTED, false);
        body.addView(workoutHint);
        activitySteps = text("", 29, ACCENT, true);
        activitySteps.setGravity(Gravity.CENTER);
        body.addView(activitySteps);
        recordCheck = new CheckBox(this);
        recordCheck.setText("Record sensor CSV");
        recordCheck.setTextColor(INK);
        recordCheck.setChecked(recordRequested);
        recordCheck.setOnCheckedChangeListener((v, checked) -> recordRequested = checked);
        body.addView(recordCheck);
        stepButton = button("Start", () -> {
            if (engine.isTraining()) {
                stepCounter.stopWorkout();
                GS37StepService.refreshNotification();
            } else if (!stepCounter.isCounting()) {
                ensureDailyTracking(true);
            } else if (resumed) {
                if (stepCounter.startWorkout(selectedMode, recordRequested)) GS37StepService.refreshNotification();
            }
            restartStepRefresh();
        });
        body.addView(stepButton, new LinearLayout.LayoutParams(-1, dp(44)));
        modeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!engine.isTraining()) selectedMode = GS37ActivityEngine.Mode.values()[position];
                if (view instanceof TextView) ((TextView)view).setTextColor(INK);
                updateStepViews();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        LinearLayout sensitivity = new LinearLayout(this);
        lessButton = button("Less sensitive", () -> changeThreshold(0.1));
        moreButton = button("More sensitive", () -> changeThreshold(-0.1));
        sensitivity.addView(lessButton, new LinearLayout.LayoutParams(0, dp(43), 1));
        sensitivity.addView(moreButton, new LinearLayout.LayoutParams(0, dp(43), 1));
        body.addView(sensitivity);
        fullButton(body, "Copy diagnostics", () -> copy(stepSummary()));
        exportButton = button("Export latest CSV", this::exportCsv);
        body.addView(exportButton, new LinearLayout.LayoutParams(-1, dp(44)));
        activityDetails = text("", 14, INK, false);
        body.addView(activityDetails);
        body.addView(text("Daily steps run automatically. Start/Stop affects only your workout. " +
                "Rep estimates are experimental. Keep still for one second before the first rep. " +
                "CSV recording is optional, limited to 15,000 samples, and stays on device until exported.",
                13, MUTED, false));
        restartStepRefresh();
    }

    private void ensureDailyTracking(boolean retryPermission) {
        if (!resumed || permissionPending || stepCounter.isCounting() || stepCounter.isTransitioning()) return;
        ArrayList<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 34 &&
                checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            if (activityPermissionAsked && !retryPermission) return;
            activityPermissionAsked = true;
            needed.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionAsked &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionAsked = true;
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            permissionPending = true;
            requestPermissions(needed.toArray(new String[0]), STEP_PERMISSION_REQUEST);
            return;
        }
        stepCounter.enableAutoStart();
        GS37StepService.requestStart(this);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != STEP_PERMISSION_REQUEST) return;
        permissionPending = false;
        if (Build.VERSION.SDK_INT >= 34 &&
                checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            if (!stepCounter.isCounting()) stepCounter.stop("Activity recognition permission required");
        } else ensureDailyTracking(false);
        restartStepRefresh();
    }

    private void changeThreshold(double delta) {
        double next = Math.round((stepCounter.getEngine().sensitivity() + delta) * 100.0) / 100.0;
        stepCounter.setSensitivity(next);
        restartStepRefresh();
    }

    private void exportCsv() {
        if (stepCounter.getEngine().isTraining() || !stepCounter.getRecordFile().isFile()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv")
                .putExtra(Intent.EXTRA_TITLE, "GS37-activity.csv");
        try { startActivityForResult(intent, EXPORT_CSV_REQUEST); }
        catch (ActivityNotFoundException ex) {
            Toast.makeText(this, "No document picker. CSV remains in app storage.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != EXPORT_CSV_REQUEST || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try (FileInputStream input = new FileInputStream(stepCounter.getRecordFile());
                OutputStream output = getContentResolver().openOutputStream(data.getData())) {
            if (output == null) throw new java.io.IOException("Output unavailable");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
            Toast.makeText(this, "CSV exported", Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            Toast.makeText(this, "CSV export failed", Toast.LENGTH_SHORT).show();
        }
    }

    private String stepSummary() {
        GS37ActivityEngine e = stepCounter.getEngine();
        return String.format(Locale.ROOT,
                "Status: %s\nCPU wake lock: %s\nSensor: %s (type 1)\nDate: %s\nDaily steps: %d\nWorkout: %s\nWorkout status: %s\nWorkout count: %d\nWorkout seconds: %d\nWorkout samples: %d\nSensor samples: %d\nRequested rate: 25 Hz\nEst. rate: %.1f Hz\nStep threshold: %.2f m/s²\nMagnitude: %.2f m/s²\n%s",
                stepCounter.getStatus(), stepCounter.isWakeLockHeld() ? "Held" : "Released",
                stepCounter.getSensorName(), e.day(), stepCounter.getDailySteps(),
                e.mode() == null ? "None" : e.mode().label,
                e.isTraining() ? "Running" : "Stopped", e.count(), stepCounter.getWorkoutSeconds(),
                e.samples(), stepCounter.getSamples(), stepCounter.getRate(), e.sensitivity(),
                stepCounter.getMagnitude(), stepCounter.getRecordStatus());
    }

    private void updateStepViews() {
        if (stepCounter == null) return;
        GS37ActivityEngine e = stepCounter.getEngine();
        int daily = stepCounter.getDailySteps();
        boolean workout = e.isTraining();
        GS37HeroProgress hero = stepCounter.getHero();
        if (heroName != null) {
            if (hero == null) heroName.setText(BuildConfig.DIM_ID + " | Save unavailable\n" + daily + " steps");
            else {
                long next = hero.nextMilestone();
                heroName.setText(hero.name() + " | " + BuildConfig.DIM_ID + " • P" + hero.phase()
                        + "\n" + hero.energy() + (next < 0 ? " energy" : "/" + next + " energy")
                        + " | " + daily + " steps");
                heroView.setPhase(hero.phase());
            }
        }
        if (dailyStepsLabel != null) dailyStepsLabel.setText("Today: " + daily + " steps");
        GS37ActivityEngine.Mode displayed = workout ? e.mode() : selectedMode;
        if (workoutHint != null) workoutHint.setText(displayed.hint + (displayed.isSteps() ? "" : " (Experimental)"));
        if (activitySteps != null) {
            boolean same = e.mode() == displayed;
            activitySteps.setText((same ? e.count() : 0) + " " + displayed.unit +
                    (workout ? "  |  " + stepCounter.getWorkoutSeconds() + "s" : same ? " (last)" : ""));
        }
        if (modeSpinner != null) {
            modeSpinner.setEnabled(!workout);
            if (workout && modeSpinner.getSelectedItemPosition() != e.mode().ordinal())
                modeSpinner.setSelection(e.mode().ordinal());
        }
        if (recordCheck != null) recordCheck.setEnabled(!workout);
        if (stepButton != null) {
            stepButton.setEnabled(!stepCounter.isTransitioning() && !permissionPending);
            stepButton.setText(stepCounter.isTransitioning() ? "Please wait" : workout ? "Stop workout" :
                    stepCounter.isCounting() ? "Start workout" : "Enable / retry tracking");
        }
        if (exportButton != null) exportButton.setEnabled(!workout && stepCounter.getRecordFile().isFile());
        if (lessButton != null) lessButton.setEnabled(!workout && selectedMode.isSteps());
        if (moreButton != null) moreButton.setEnabled(!workout && selectedMode.isSteps());
        if (activityDetails != null) activityDetails.setText(stepSummary() + "\nDIM: " + BuildConfig.DIM_ID + "\nHero save: " + stepCounter.getHeroSaveStatus());
    }

    private void restartStepRefresh() {
        handler.removeCallbacks(stepRefresh);
        updateStepViews();
        if (resumed && (page == Page.HOME || page == Page.ACTIVITY)) handler.postDelayed(stepRefresh, 500);
    }

    private void showHardware() {
        LinearLayout root = root(Page.HARDWARE);
        titleRow(root, "Hardware");
        LinearLayout body = scrollContent(root);
        String description = GS37SensorCatalog.describe(this);
        fullButton(body, "Copy sensor list", () -> copy(description));
        body.addView(text(description, 16, INK, false));
    }

    private void showInput() {
        LinearLayout root = root(Page.INPUT);
        titleRow(root, "Input test");
        LinearLayout actions = new LinearLayout(this);
        rowButton(actions, "Copy", () -> copy(inputLog()));
        rowButton(actions, "Clear", () -> { inputEvents.clear(); refreshInput(); });
        root.addView(actions);
        LinearLayout body = scrollContent(root);
        body.addView(text("Rotate the dial or press Back. Long Back is reserved for Android screenshots. Reopen Input test if Back navigates away. Power and Home remain system controlled.",
            14, MUTED, false));
        inputText = text("", 15, INK, false);
        body.addView(inputText);
        refreshInput();
    }

    private String inputLog() {
        return inputEvents.isEmpty() ? "No app-visible input yet." : String.join("\n", inputEvents);
    }

    private void refreshInput() {
        if (inputText != null) inputText.setText(inputLog());
    }

    private void record(String event) {
        if (inputEvents.size() >= 20) inputEvents.removeLast();
        inputEvents.addFirst(event);
        refreshInput();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (page == Page.INPUT && event.getAction() == KeyEvent.ACTION_DOWN) {
            record(KeyEvent.keyCodeToString(event.getKeyCode()) +
                " scan=" + event.getScanCode() + " repeat=" + event.getRepeatCount() +
                " source=0x" + Integer.toHexString(event.getSource()));
        }
        // Do not bind long Back/F9 to an app action or consume it here.
        // Leave the firmware's normal screenshot shortcut available.
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL) {
            if (page == Page.INPUT) {
                record(String.format(Locale.ROOT, "SCROLL axis=%.2f v=%.2f h=%.2f source=0x%x",
                    event.getAxisValue(MotionEvent.AXIS_SCROLL),
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL),
                    event.getAxisValue(MotionEvent.AXIS_HSCROLL), event.getSource()));
                // Leave the diagnostic log readable; do not map unknown vendor events.
            } else if (event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
                // Android's standard rotary event, not a guessed GS37-specific scan code.
                float axis = event.getAxisValue(MotionEvent.AXIS_SCROLL);
                if (Float.isFinite(axis) && axis != 0f && (appList != null || activeScroll != null)) {
                    float factor = ViewConfiguration.get(this).getScaledVerticalScrollFactor();
                    if (factor <= 0f) factor = dp(48);
                    int limit = Math.max(dp(48), getResources().getDisplayMetrics().heightPixels);
                    int delta = Math.max(-limit, Math.min(limit, Math.round(-axis * factor)));
                    if (appList != null) appList.scrollListBy(delta);
                    else activeScroll.scrollBy(0, delta);
                    return true;
                }
            }
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public void onBackPressed() {
        if (page == Page.INPUT) record("Android Back navigation callback");
        if (page == Page.INPUT || page == Page.HARDWARE || page == Page.ACTIVITY) {
            showSettings();
        } else if (page != Page.HOME) {
            showHome();
        } else if (isDefaultHome()) {
            // The GS37's shared Back/drawer button should open the drawer on Home
            // when firmware delivers a standard Android Back event.
            showApps();
        } else {
            // Ordinary app mode remains escapable; never override the system Home or Power key.
            super.onBackPressed();
        }
    }
}
