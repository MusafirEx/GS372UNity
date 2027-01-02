package com.musafirex.gs37.herolauncher;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.os.PowerManager;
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
import android.util.TypedValue;
import android.graphics.drawable.Drawable;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Collator;
import java.text.DateFormat;
import java.util.Date;
import org.json.JSONArray;
import org.json.JSONObject;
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
    private enum Page { HOME, APPS, SETTINGS, HARDWARE, INPUT, ACTIVITY, WORKOUTS, HERO, DISPLAY, ABOUT, BACKGROUNDS, GPS, HISTORY, EVOLUTION }
    private Page page = Page.HOME;
    private HeroView heroView;
    private GS37EvolutionPortrait portraitView;
    private int portraitPhase;
    private WatchHomeLayout homeLayout;
    private static final String UI_PREFS = "gs37_ui";
    private static final String HOME_BACKGROUND = "home_background";
    private int backgroundIndex;
    private GS37UiTheme uiTheme;
    private TextView batteryLabel, inputText;
    private static final int STEP_PERMISSION_REQUEST = 371;
    private GS37StepCounter stepCounter;
    private GS37GpsReader diagnosticGps;
    private static final int GPS_PERMISSION_REQUEST = 373;
    private boolean locationPermissionAsked;
    private TextView runningMetrics, gpsDetails;
    private Button gpsTestButton;
    private boolean notificationPermissionAsked, activityPermissionAsked, permissionPending;
    private static final int EXPORT_CSV_REQUEST = 372;
    private GS37ActivityEngine.Mode selectedMode = GS37ActivityEngine.Mode.WALKING;
    private boolean recordRequested;
    private TextView heroName, heroStatus, homeSteps, activitySteps, activityDetails, dailyStepsLabel, workoutHint;
    private HomeEnergyBar homeEnergyBar;
    private Button stepButton, exportButton, lessButton, moreButton;
    private Button modeButton;
    private RotaryMenuView rotaryMenu;
    private int appSelection, settingsSelection;
    private float gestureX, gestureY;
    private Page gesturePage;
    private float rotaryRemainder;
    private CheckBox recordCheck;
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
            if (!resumed || (page != Page.HOME && page != Page.ACTIVITY && page != Page.GPS)) return;
            updateStepViews();
            handler.postDelayed(this, 500);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        backgroundIndex = GS37HomeRingMotion.backgroundIndex(
                getSharedPreferences(UI_PREFS, MODE_PRIVATE).getInt(HOME_BACKGROUND, 0));
        uiTheme = new GS37UiTheme(this);
        heroView = new HeroView(this);
        stepCounter = GS37StepCounter.shared(this);
        diagnosticGps = new GS37GpsReader(this);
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
            if (homeLayout != null) homeLayout.setRingRunning(true);
            restartBatteryRefresh();
        }
        if(portraitView!=null)portraitView.setRunning(true);
        ensureDailyTracking(false);
        restartStepRefresh();
    }

    @Override protected void onPause() {
        resumed = false;
        if(portraitView!=null)portraitView.setRunning(false);
        diagnosticGps.stop(); // standalone test only; Running remains service-owned
        heroView.setRunning(false);
        if (homeLayout != null) homeLayout.setRingRunning(false);
        handler.removeCallbacks(batteryRefresh);
        handler.removeCallbacks(stepRefresh);
        // Only UI polling stops when the display goes dark or another app opens.
        // The automatic daily foreground service owns the sensor subscription.
        super.onPause();
    }

    @Override protected void onDestroy() {
        if(portraitView!=null)portraitView.setRunning(false);
        diagnosticGps.stop();
        heroView.setRunning(false);
        if (homeLayout != null) homeLayout.setRingRunning(false);
        // Activity teardown must not terminate an ongoing service session.
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout root(Page next) {
        Page pageBeforeRoot = page;
        if(portraitView!=null){portraitView.setRunning(false);portraitView=null;portraitPhase=0;}
        if (pageBeforeRoot == Page.GPS && next != Page.GPS) diagnosticGps.stop();
        page = next;
        heroView.setRunning(false);
        if (homeLayout != null) homeLayout.setRingRunning(false);
        homeLayout = null;
        handler.removeCallbacks(batteryRefresh);
        handler.removeCallbacks(stepRefresh);
        batteryLabel = inputText = null;
        if (rotaryMenu != null) {
            if (pageBeforeRoot == Page.APPS) appSelection = rotaryMenu.selected();
            if (pageBeforeRoot == Page.SETTINGS) settingsSelection = rotaryMenu.selected();
        }
        rotaryMenu = null;
        rotaryRemainder = 0;
        heroName = heroStatus = homeSteps = activitySteps = activityDetails = dailyStepsLabel = workoutHint = null;
        homeEnergyBar = null;
        runningMetrics = gpsDetails = null;
        gpsTestButton = null;
        stepButton = exportButton = lessButton = moreButton = null;
        modeButton = null;
        recordCheck = null;
        activeScroll = null;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        if (next == Page.APPS || next == Page.SETTINGS || next == Page.WORKOUTS || next == Page.BACKGROUNDS)
            root.setBackground(uiTheme.drawerBackground(this));
        else if (next == Page.ACTIVITY) root.setBackground(uiTheme.activityBackground(selectedMode));
        else if (next == Page.HISTORY || next == Page.GPS)
            root.setBackground(uiTheme.activityBackground(GS37ActivityEngine.Mode.WALKING));
        else if (next == Page.HOME || next == Page.EVOLUTION) root.setBackgroundColor(0xFF000000);
        else root.setBackgroundColor(BG);
        if (next == Page.HOME || next == Page.EVOLUTION || next == Page.APPS || next == Page.SETTINGS || next == Page.WORKOUTS || next == Page.BACKGROUNDS) {
            root.setPadding(0, 0, 0, 0);
        } else if (getResources().getConfiguration().isScreenRound()) {
            int inset = Math.round(Math.min(getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels) * .13f);
            root.setPadding(inset, inset, inset, inset);
        } else root.setPadding(dp(7), dp(5), dp(7), dp(5));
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
        b.setTypeface(uiTheme.displayFont);
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, TypedValue.COMPLEX_UNIT_SP);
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
        titleRow(root, title, this::showSettings);
    }

    private void titleRow(LinearLayout root, String title, Runnable backAction) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(button("Back", backAction), new LinearLayout.LayoutParams(dp(64), dp(42)));
        TextView label = text(title, 20, INK, true);
        label.setTypeface(uiTheme.displayFont);
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(10, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        label.setPadding(dp(8), 0, 0, 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row, new LinearLayout.LayoutParams(-1, dp(45)));
    }

    /** These activity-related screens use the physical Back key only. */
    private void titleOnly(LinearLayout root, String title) {
        TextView label=text(title,20,INK,true);
        label.setTypeface(uiTheme.displayFont);
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(10,20,1,TypedValue.COMPLEX_UNIT_SP);
        root.addView(label,new LinearLayout.LayoutParams(-1,dp(30)));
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

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused && resumed && page==Page.HOME)maybeShowEvolution();
    }

    private void maybeShowEvolution(){
        if(!resumed||page!=Page.HOME||!hasWindowFocus())return;
        PowerManager power=(PowerManager)getSystemService(Context.POWER_SERVICE);
        KeyguardManager lock=(KeyguardManager)getSystemService(Context.KEYGUARD_SERVICE);
        if((power!=null&&!power.isInteractive())||(lock!=null&&lock.isKeyguardLocked()))return;
        GS37HeroProgress hero=stepCounter.getHero();
        int pending=hero==null?0:hero.pendingPortrait();
        if(pending==0)return;
        LinearLayout root=root(Page.EVOLUTION);
        portraitPhase=pending;
        portraitView=new GS37EvolutionPortrait(this,pending,()->{
            if(page==Page.EVOLUTION&&portraitPhase==pending&&resumed&&hasWindowFocus()){
                stepCounter.finishPortrait(pending);
                // Post the next Home and allow another pending portrait to begin only when visible.
                handler.post(()->{if(page==Page.EVOLUTION&&portraitPhase==pending)showHome();});
            }
        });
        root.addView(portraitView,new LinearLayout.LayoutParams(-1,0,1));
        portraitView.setRunning(resumed);
    }

    private void fitHomeText(TextView label, int min, int max, int lines) {
        label.setGravity(Gravity.CENTER);
        label.setIncludeFontPadding(false);
        label.setShadowLayer(dp(2), 0, dp(1), GS37UiTheme.SHADOW_COLOR);
        label.setMaxLines(lines);
        label.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, TypedValue.COMPLEX_UNIT_SP);
    }

    private void showHome() {
        LinearLayout root = root(Page.HOME);
        WatchHomeLayout home = new WatchHomeLayout(this,
                getResources().getConfiguration().isScreenRound(), uiTheme.homeBackground(backgroundIndex), uiTheme.homeRings);
        homeLayout = home;
        root.addView(home, new LinearLayout.LayoutParams(-1, 0, 1));
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("hh:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(INK);
        clock.setTypeface(uiTheme.displayFont);
        fitHomeText(clock, 10, 38, 1);
        clock.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        home.addView(clock);
        batteryLabel = text("", 15, ACCENT, true);
        fitHomeText(batteryLabel, 8, 16, 1);
        batteryLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        home.addView(batteryLabel);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, d MMM");
        date.setFormat24Hour("EEE, d MMM");
        date.setTextColor(MUTED);
        fitHomeText(date, 8, 14, 1);
        date.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        home.addView(date);
        if (heroView.getParent() instanceof ViewGroup)
            ((ViewGroup)heroView.getParent()).removeView(heroView);
        home.addView(heroView);
        heroView.setOnClickListener(v -> heroView.greet());
        heroName = text("", 22, INK, true);
        heroName.setTypeface(uiTheme.displayFont);
        fitHomeText(heroName, 8, 22, 1);
        heroName.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        home.addView(heroName);
        heroStatus = text("", 14, MUTED, false);
        fitHomeText(heroStatus, 8, 14, 1);
        home.addView(heroStatus);
        homeSteps = text("", 14, INK, true);
        fitHomeText(homeSteps, 8, 15, 1);
        homeSteps.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        home.addView(homeSteps);
        homeEnergyBar = new HomeEnergyBar(this);
        home.addView(homeEnergyBar);
        // Physical Back opens Apps; no redundant on-screen Apps button.
        heroView.setRunning(resumed);
        home.setRingRunning(resumed);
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

    private void showRotary(LinearLayout root, String title, List<RotaryMenuView.Entry> entries, int initial) {
        rotaryMenu = new RotaryMenuView(this, uiTheme, title, entries, Math.max(0, initial));
        root.addView(rotaryMenu, new LinearLayout.LayoutParams(-1, 0, 1));
        rotaryMenu.requestFocus();
    }

    private RotaryMenuView.Entry menuEntry(String name, int icon, Runnable action) {
        Drawable drawable = getDrawable(icon);
        return new RotaryMenuView.Entry(name, drawable, action);
    }

    private void showApps() {
        LinearLayout root = root(Page.APPS);
        List<RotaryMenuView.Entry> entries = new ArrayList<>();
        for (AppEntry app : listApps()) {
            Drawable icon;
            try { icon = app.info.loadIcon(getPackageManager()); }
            catch (RuntimeException ex) { icon = null; }
            entries.add(new RotaryMenuView.Entry(app.label, icon, () -> {
                Intent intent = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(app.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                open(intent, "Unable to launch " + app.label);
            }));
        }
        showRotary(root, "Apps", entries, appSelection);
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
        List<RotaryMenuView.Entry> entries = new ArrayList<>();
        entries.add(menuEntry("Activity", android.R.drawable.ic_menu_directions, this::showActivity));
        entries.add(menuEntry("Hero", android.R.drawable.ic_menu_myplaces, this::showHeroDetails));
        entries.add(menuEntry("Battle", android.R.drawable.ic_menu_share, () -> startActivity(new Intent(this,GS37BattleActivity.class))));
        entries.add(menuEntry("Display", android.R.drawable.ic_menu_view, this::showDisplay));
        entries.add(menuEntry("Background", android.R.drawable.ic_menu_gallery, this::showBackgroundPicker));
        entries.add(menuEntry("Hardware", android.R.drawable.ic_menu_manage, this::showHardware));
        entries.add(menuEntry("Input test", android.R.drawable.ic_menu_edit, this::showInput));
        entries.add(menuEntry("Android Settings", android.R.drawable.ic_menu_preferences,
                () -> open(new Intent(Settings.ACTION_SETTINGS), "Settings unavailable")));
        entries.add(menuEntry("Default Launcher", android.R.drawable.ic_menu_compass, this::chooseHome));
        entries.add(menuEntry("About", android.R.drawable.ic_menu_info_details, this::showAbout));
        showRotary(root, "Settings", entries, settingsSelection);
    }

    private void showBackgroundPicker() {
        LinearLayout root = root(Page.BACKGROUNDS);
        List<RotaryMenuView.Entry> entries = new ArrayList<>();
        String[] names = {"Red", "Gold", "Blue"};
        for (int i=0; i<GS37HomeRingMotion.BACKGROUND_COUNT; i++) {
            final int choice=i;
            entries.add(new RotaryMenuView.Entry(names[i], uiTheme.homeBackgroundIcon(this, i), () -> {
                backgroundIndex=choice;
                getSharedPreferences(UI_PREFS, MODE_PRIVATE).edit().putInt(HOME_BACKGROUND, choice).apply();
                showHome(); // immediate full-size preview of the chosen, saved background
            }));
        }
        showRotary(root, "Background", entries, backgroundIndex);
    }

    private void showHeroDetails() {
        LinearLayout root = root(Page.HERO);
        titleRow(root, "Hero");
        LinearLayout body = scrollContent(root);
        GS37HeroProgress hero = stepCounter.getHero();
        body.addView(text("Pack: " + BuildConfig.PACK_ID, 16, ACCENT, true));
        if (hero != null) {
            body.addView(text(hero.name() + " • Phase " + hero.phase() + " / 6", 18, INK, true));
            body.addView(text("Energy: " + hero.energy() + (hero.nextMilestone() < 0 ? "" :
                    " / " + hero.nextMilestone()), 16, INK, false));
        }
        body.addView(text("Save: " + stepCounter.getHeroSaveStatus(), 14, MUTED, false));
        body.addView(text("Earn energy from daily steps and manually started workouts.", 14, MUTED, false));
    }

    private void showDisplay() {
        LinearLayout root = root(Page.DISPLAY);
        titleRow(root, "Display");
        LinearLayout body = scrollContent(root);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        body.addView(text("Shape: " + (getResources().getConfiguration().isScreenRound() ?
                "Round" : "Rectangular / rounded square") + "\n" + dm.widthPixels + " × " + dm.heightPixels +
                " px", 16, INK, true));
        body.addView(text("Home uses centered content and safe zones. The rotary menu fits the shorter screen edge.", 14, MUTED, false));
    }

    private void showAbout() {
        LinearLayout root = root(Page.ABOUT);
        titleRow(root, "About");
        LinearLayout body = scrollContent(root);
        body.addView(text("GS37 Hero Launcher " + BuildConfig.VERSION_NAME + "\nPack: " + BuildConfig.PACK_ID,
                16, INK, true));
        body.addView(text(homeStatus(), 14, ACCENT, false));
        body.addView(text("Airstrike font © Iconian Fonts 2025, Daniel Zadorozny. Noncommercial use; see ui/FONT-CREDITS.txt.", 13, MUTED, false));
        body.addView(text("Short Back on Home opens Apps. Swipe left on Home for Settings; swipe right on Settings to return. Crown rotation changes the selected item. Long Back remains a system screenshot shortcut.", 14, MUTED, false));
    }

    private void showWorkoutModes() {
        if (stepCounter.getEngine().isTraining()) return;
        LinearLayout root = root(Page.WORKOUTS);
        List<RotaryMenuView.Entry> entries = new ArrayList<>();
        int[] icons = {android.R.drawable.ic_menu_directions, android.R.drawable.ic_menu_mapmode,
                android.R.drawable.ic_menu_mylocation, android.R.drawable.ic_menu_rotate,
                android.R.drawable.ic_menu_crop, android.R.drawable.ic_menu_upload};
        for (GS37ActivityEngine.Mode mode : GS37ActivityEngine.Mode.values()) {
            entries.add(menuEntry(mode.label, icons[mode.ordinal()], () -> {
                selectedMode = mode;
                showActivity();
            }));
        }
        showRotary(root, "Workout", entries, selectedMode.ordinal());
    }

    private void copy(String value) {
        ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("GS37 diagnostics", value));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void showActivity() {
        GS37ActivityEngine engine = stepCounter.getEngine();
        if (engine.isTraining()) selectedMode = engine.mode();
        LinearLayout root = root(Page.ACTIVITY);
        titleOnly(root, "Activity");
        LinearLayout body = scrollContent(root);
        dailyStepsLabel = text("", 21, ACCENT, true);
        body.addView(dailyStepsLabel);
        body.addView(text("Workout", 16, INK, true));
        modeButton = button("Workout: " + selectedMode.label, this::showWorkoutModes);
        body.addView(modeButton, new LinearLayout.LayoutParams(-1, dp(46)));
        workoutHint = text("", 13, MUTED, false);
        body.addView(workoutHint);
        activitySteps = text("", 29, ACCENT, true);
        activitySteps.setGravity(Gravity.CENTER);
        body.addView(activitySteps);
        stepButton = button("Start", () -> {
            if (engine.isTraining()) {
                stepCounter.stopWorkout();
                GS37StepService.refreshNotification();
            } else if (!stepCounter.isCounting()) {
                ensureDailyTracking(true);
            } else if (resumed) {
                if (selectedMode == GS37ActivityEngine.Mode.RUNNING && !hasPreciseLocation() && !locationPermissionAsked) {
                    requestGpsPermission();
                } else {
                    if (stepCounter.startWorkout(selectedMode, recordRequested)) GS37StepService.refreshNotification();
                }
            }
            restartStepRefresh();
        });
        body.addView(stepButton, new LinearLayout.LayoutParams(-1, dp(44)));
        if (selectedMode == GS37ActivityEngine.Mode.RUNNING) {
            runningMetrics=text("",15,INK,true);
            body.addView(runningMetrics);
        }
        fullButton(body, "Workout history", this::showWorkoutHistory);
        recordCheck = new CheckBox(this);
        recordCheck.setText("Record sensor CSV");
        recordCheck.setTextColor(INK);
        recordCheck.setChecked(recordRequested);
        recordCheck.setOnCheckedChangeListener((v, checked) -> recordRequested = checked);
        body.addView(recordCheck);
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

    private boolean hasPreciseLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    private void requestGpsPermission() {
        locationPermissionAsked=true;
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION},GPS_PERMISSION_REQUEST);
    }

    private static String distanceText(double meters) {
        return Double.isFinite(meters)?String.format(Locale.ROOT,"%.2f km",meters/1000):"N/A";
    }
    private static String speedText(double mps) {
        return Double.isFinite(mps)?String.format(Locale.ROOT,"%.1f km/h",mps*3.6):"N/A";
    }
    private static String paceText(double seconds) {
        if(!Double.isFinite(seconds) || seconds<=0 || seconds>3600000)return "N/A";
        long n=Math.round(seconds);
        return String.format(Locale.ROOT,"%d:%02d /km",n/60,n%60);
    }
    private static String durationText(long seconds) {
        return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }

    private String runningSummary(boolean same) {
        if(!same)return "GPS: Ready when started\nDistance: N/A\nCurrent pace: N/A\nAverage pace: N/A\nCurrent speed: N/A\nCadence: N/A";
        GS37GpsReader gps=stepCounter.getGps();
        double distance=gps.metrics.distanceMeters(), speed=gps.speed();
        long seconds=stepCounter.getWorkoutSeconds();
        return "GPS: "+gps.status()+"\nDistance: "+distanceText(distance)
                +"\nCurrent pace: "+paceText(GS37GpsMetrics.paceFromSpeed(speed))
                +"\nAverage pace: "+paceText(GS37GpsMetrics.paceSecondsPerKm(distance,seconds))
                +"\nCurrent speed: "+speedText(speed)
                +"\nCadence: "+(seconds>0?Math.round(stepCounter.getEngine().count()*60.0/seconds)+" SPM (avg)":"N/A");
    }

    private void showWorkoutHistory() {
        LinearLayout root=root(Page.HISTORY);
        titleOnly(root,"Workout history");
        LinearLayout body=scrollContent(root);
        GS37WorkoutHistory history=stepCounter.getHistory();
        JSONArray records=history.read();
        body.addView(text(history.status()+" • "+records.length()+" sessions",13,MUTED,false));
        if(records.length()==0)body.addView(text("No saved workouts yet.",15,INK,false));
        for(int i=0;i<records.length();i++){
            JSONObject record=records.optJSONObject(i);
            if(record==null)continue;
            GS37ActivityEngine.Mode mode;
            try{mode=GS37ActivityEngine.Mode.valueOf(record.optString("mode"));}catch(IllegalArgumentException ex){continue;}
            long seconds=record.optLong("seconds",0);
            String date=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(record.optLong("started",0)));
            body.addView(text(mode.label+(record.optBoolean("interrupted")?" (interrupted)":"")+" • "+date,14,ACCENT,true));
            String summary=durationText(seconds)+"  |  "+record.optInt("count",0)+" "+mode.unit;
            if(mode==GS37ActivityEngine.Mode.RUNNING){
                double meters=record.optDouble("distance_m",Double.NaN);
                summary+="\nDistance: "+distanceText(meters)+"  |  "+paceText(GS37GpsMetrics.paceSecondsPerKm(meters,seconds))
                        +"\nAvg speed: "+speedText(seconds>0?meters/seconds:Double.NaN);
            }
            TextView item=text(summary,13,INK,false);
            item.setPadding(0,0,0,dp(10));
            body.addView(item);
        }
    }

    private boolean runningWorkout() {
        GS37ActivityEngine e=stepCounter.getEngine();
        return e.isTraining() && e.mode()==GS37ActivityEngine.Mode.RUNNING;
    }

    private void showGpsDiagnostic() {
        LinearLayout root=root(Page.GPS);
        titleOnly(root,"GPS diagnostic");
        LinearLayout body=scrollContent(root);
        gpsTestButton=button("Start GPS test",()->{
            if(runningWorkout())return;
            if(diagnosticGps.running())diagnosticGps.stop();
            else if(!hasPreciseLocation())requestGpsPermission();
            else if(resumed)diagnosticGps.start();
            restartStepRefresh();
        });
        body.addView(gpsTestButton,new LinearLayout.LayoutParams(-1,dp(44)));
        fullButton(body,"Location settings",()->{
            try{startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}
            catch(ActivityNotFoundException e){Toast.makeText(this,"Location settings unavailable",Toast.LENGTH_SHORT).show();}
        });
        gpsDetails=text("",14,INK,false);
        body.addView(gpsDetails);
        fullButton(body,"Copy GPS report",()->copy((runningWorkout()?stepCounter.getGps():diagnosticGps).diagnostic()));
        body.addView(text("Test outside. Leaving this page or switching off the display stops the diagnostic only. A manually started Running workout keeps GPS active until Stop.",12,MUTED,false));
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
        if (requestCode == GPS_PERMISSION_REQUEST) {
            Toast.makeText(this, hasPreciseLocation() ? "GPS permission granted. Tap Start again."
                    : "Precise GPS not granted. Running can count steps without pace.", Toast.LENGTH_LONG).show();
            restartStepRefresh();
            return;
        }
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
        if (homeSteps != null) homeSteps.setText(daily + " steps");
        if (heroName != null) {
            if (hero == null) {
                heroName.setText("Save unavailable");
                if (heroStatus != null) heroStatus.setText(BuildConfig.PACK_ID);
                if (homeEnergyBar != null) homeEnergyBar.setEnergy(0, 0);
            } else {
                heroName.setText(hero.name());
                if (heroStatus != null) heroStatus.setText(BuildConfig.PACK_ID + " • P" + hero.phase());
                if (homeEnergyBar != null) homeEnergyBar.setEnergy(hero.energy(), hero.nextMilestone());
                heroView.setPhase(hero.phase());
                GS37SpriteLayout.State anim=GS37SpriteLayout.State.IDLE;
                if(workout){
                    anim=e.mode()==GS37ActivityEngine.Mode.WALKING?GS37SpriteLayout.State.WALK:
                            e.mode()==GS37ActivityEngine.Mode.RUNNING?GS37SpriteLayout.State.RUN:GS37SpriteLayout.State.TRAINING;
                }else if(stepCounter.recentlyWalking())anim=GS37SpriteLayout.State.WALK;
                heroView.setState(anim);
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
        if (runningMetrics != null) runningMetrics.setText(runningSummary(e.mode()==GS37ActivityEngine.Mode.RUNNING));
        if (gpsDetails != null) {
            boolean workoutGps=runningWorkout();
            gpsDetails.setText((workoutGps?stepCounter.getGps():diagnosticGps).diagnostic());
            gpsTestButton.setEnabled(!workoutGps);
            gpsTestButton.setText(workoutGps?"Running GPS active":diagnosticGps.running()?"Stop GPS test":"Start GPS test");
        }
        if (modeButton != null) {
            modeButton.setEnabled(!workout);
            modeButton.setText("Workout: " + displayed.label);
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
        if (activityDetails != null) activityDetails.setText(stepSummary() + "\nPack: " + BuildConfig.PACK_ID + "\nHero save: " + stepCounter.getHeroSaveStatus());
        if(page==Page.HOME)maybeShowEvolution();
    }

    private void restartStepRefresh() {
        handler.removeCallbacks(stepRefresh);
        updateStepViews();
        if (resumed && (page == Page.HOME || page == Page.ACTIVITY || page == Page.GPS)) handler.postDelayed(stepRefresh, 500);
    }

    private void showHardware() {
        LinearLayout root = root(Page.HARDWARE);
        titleRow(root, "Hardware");
        LinearLayout body = scrollContent(root);
        String description = GS37SensorCatalog.describe(this);
        fullButton(body, "GPS diagnostic", this::showGpsDiagnostic);
        fullButton(body, "Bluetooth diagnostic", () -> startActivity(new Intent(this,GS37BattleActivity.class).putExtra("diagnostic",true)));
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

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            gestureX = event.getX(); gestureY = event.getY(); gesturePage = page;
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP && page == gesturePage) {
            float dx = event.getX()-gestureX, dy = event.getY()-gestureY;
            float threshold = Math.max(dp(24), getResources().getDisplayMetrics().widthPixels*.16f);
            boolean settings = page == Page.HOME && dx < -threshold;
            boolean home = page == Page.SETTINGS && dx > threshold;
            if ((settings || home) && Math.abs(dx) > Math.abs(dy)*1.4f) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                if (settings) showSettings(); else showHome();
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (page == Page.INPUT && event.getAction() == KeyEvent.ACTION_DOWN) {
            record(KeyEvent.keyCodeToString(event.getKeyCode()) +
                " scan=" + event.getScanCode() + " repeat=" + event.getRepeatCount() +
                " source=0x" + Integer.toHexString(event.getSource()));
        }
        if (rotaryMenu != null) {
            int key = event.getKeyCode();
            if (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (event.getAction() == KeyEvent.ACTION_DOWN)
                    rotaryMenu.rotate(key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) rotaryMenu.performClick();
                return true;
            }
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
                if (Float.isFinite(axis) && axis != 0f && rotaryMenu != null) {
                    rotaryRemainder += -axis;
                    int steps = (int)rotaryRemainder;
                    if (steps != 0) {
                        rotaryRemainder -= steps;
                        rotaryMenu.rotate(steps);
                    }
                    return true;
                }
                if (Float.isFinite(axis) && axis != 0f && activeScroll != null) {
                    float factor = ViewConfiguration.get(this).getScaledVerticalScrollFactor();
                    if (factor <= 0f) factor = dp(48);
                    int limit = Math.max(dp(48), getResources().getDisplayMetrics().heightPixels);
                    int delta = Math.max(-limit, Math.min(limit, Math.round(-axis * factor)));
                    activeScroll.scrollBy(0, delta);
                    return true;
                }
            }
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public void onBackPressed() {
        if (page == Page.INPUT) record("Android Back navigation callback");
        if(page==Page.EVOLUTION){
            stepCounter.finishPortrait(portraitPhase);
            showHome();
        } else if (page == Page.GPS) {
            showHardware();
        } else if (page == Page.WORKOUTS || page == Page.HISTORY) {
            showActivity();
        } else if (page == Page.INPUT || page == Page.HARDWARE || page == Page.ACTIVITY ||
                page == Page.HERO || page == Page.DISPLAY || page == Page.ABOUT || page == Page.BACKGROUNDS) {
            showSettings();
        } else if (page != Page.HOME) {
            showHome();
        } else {
            // The physical short Back replaces the on-screen Apps button, both in
            // default launcher and ordinary app mode. System Home/Power still exit.
            showApps();
        }
    }
}
