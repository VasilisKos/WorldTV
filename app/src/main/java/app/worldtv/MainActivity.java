package app.worldtv;

import static app.worldtv.Palette.*;
import static app.worldtv.Channel.norm;
import static app.worldtv.RadioGenres.RADIO_GENRES;

import android.media.MediaCodec;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.C;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntFunction;

/**
 * WorldTV: a remote-friendly live TV + radio guide for Google TV / Android TV and Fire TV.
 * Left: TV/Radio switch and countries/categories. Middle: channels. Right: live preview.
 */
@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final String PLAYER_UA = "WorldTV/1.0 (Linux; Android TV) Media3";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newFixedThreadPool(3);
    private final Random random = new Random();

    private SharedPreferences prefs, statePrefs;
    private TvRepository tv;
    private RadioRepository radio;
    private ChannelGroups channelGroups;
    private Recents recents;
    private Customs customs;
    private Stats stats;
    private ImageLoader images;
    private Guide guide;
    private boolean radioMode, fullscreen, tvLoading, stopped, paused, resumedLast;
    private BackupRestore backupRestore;
    private BroadcastReceiver installReceiver;
    private int activeInstallSessionId = -1;
    private Runnable pendingSplitSearch;
    private List<Group> groups = new ArrayList<>();
    private List<Channel> shown = new ArrayList<>();
    // Countries listed above the channels in search results. Channel rows in channelList
    // start after these, so list positions are offset by shownCountries.size().
    private List<Group> shownCountries = new ArrayList<>();
    private boolean focusChannelsWhenLoaded;
    private Group currentGroup;
    private String resultsTitle = "";
    private RadioBrowse radioBrowse;
    private List<Group> radioCountries = Collections.emptyList();
    private boolean loadingMore, globeLoading;
    private volatile int loadToken;

    // Sleep timer
    private long sleepEndAt;
    private boolean sleepWarned;

    // Radio full-screen Now Playing stage
    private FrameLayout radioStage;
    private LinearLayout radioStageCard;
    private ImageView radioStageLogo;
    private TextView radioStageIcon, radioStageName, radioStageMeta, radioStageTrack, radioStageClock;
    private int radioDriftStep;

    // Full-screen quick menu (→ in full screen)
    private FrameLayout quickMenuOverlay;
    private LinearLayout quickMenuRows;
    private TextView quickMenuTitle;
    private int choiceReturnRow = -1, subMenuReturnRow = -1;
    /** The options submenu open (Closed Captions, Stream health), to go back to from one of its choices. */
    private java.util.function.IntConsumer subMenu;

    // Multi-view (2 to 4 channels playing simultaneously)
    private static final int MAX_SPLIT = 4;
    /** What is on screen. The first is also the guide's preview; the rest are used in multi-view only. */
    private final Pane[] panes = new Pane[MAX_SPLIT];
    private static final AudioAttributes AUDIO = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build();

    private boolean multiView() { return splitCount > 1; }
    private int splitCount = 1; // 1 = normal, 2 = side-by-side, 3 = 3-pane, 4 = 2x2 quad
    private int splitActive;    // which of the panes the remote and the sound belong to
    private final MultiLayout multiLayout = new MultiLayout();
    private LinearLayout splitBar;
    private TextView splitHint;
    private final PressOrHold fullscreenOk = new PressOrHold();
    private Drawable badgeBgActive, badgeBgIdle;
    private SplitOutline splitOutline;

    // Multi-view channel picker (OK on any pane to quickly swap its stream)
    private FrameLayout splitPickerOverlay;
    private TextView splitPickerTitle;
    private LinearLayout splitPickerTabs;
    private TextView splitPickerCount;
    private final PressOrHold pickerOk = new PressOrHold();
    private EditText splitPickerSearch;
    private ListView splitPickerList;
    private TextView splitPickerEmpty;
    private boolean splitPickerAdding;
    private int splitPickerMenuRow = -1; // the options row the picker was opened from, or -1
    /** 0 = Search & browse (radio: the current list and search), 1 = Groups, 2 = Recent, 3 = By country (radio). */
    private int splitPickerTab;
    private final List<Channel> splitPickerChannels = new ArrayList<>();
    private final List<Group> splitPickerCountries = new ArrayList<>();
    private BaseAdapter splitPickerAdapter;
    private LinearLayout splitPickerFilterRow;
    /** The picker's own copy of Search & browse's filters, which it starts with (null = all). */
    private String pickCountry, pickCategory;
    /** Broadcast language: a code, "any", "device" or "menu". */
    private String pickLang = "any";
    /** The picker lists radio stations (Change station): no country, category or language filter. */
    private boolean splitPickerRadio;
    /** Counts radio lookups, so only the newest one fills the picker. */
    private volatile int splitPickerLoad;
    private final Map<Integer, ListCursor> pickerPositions = new HashMap<>();
    private final Map<Group, ListCursor> browsePositions = new HashMap<>();
    // Companion website overlay
    private FrameLayout backupOverlay;
    private TextView backupUrlText, backupCloseButton;
    private BackupServer backupServer;

    private FrameLayout root;
    private BusyNote busy;
    private View playerFocus; // holds the highlight in full screen
    private LinearLayout browse, infoBar, infoBadges;
    private ListView leftList, channelList;
    private TextView middleCount;
    private LinearLayout leftPane, midPane, rightPane;
    private boolean leftCollapsed;
    private TextView modeTv, modeRadio, globeName, globeMeta, middleTitle, emptyText, nowName, nowMeta, infoName, infoMeta, infoProgram, infoDescription, infoHint;
    private EditText searchBox;
    // Search & browse (TV): chip rows under the search box; the country and category narrow the results.
    private LinearLayout browseTabs, browseBar, recentSearchRow, browseCountryRow;
    private String browseCountry, browseCategory;
    private static final int MAX_RECENT_SEARCHES = 8;
    /** Text size (sp) of the entries in the left menu and in Settings' section list: one size for both. */
    private static final int MENU_TEXT_SP = 17;
    private FrameLayout globeOverlay;
    private GlobeView globe;
    private View previewSlot;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;

    private final Runnable hideInfo = () -> setInfoVisible(false);
    private Runnable pendingSearch;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle state) {
        Diagnostics.install(this);
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        prefs = getSharedPreferences("worldtv", MODE_PRIVATE);
        statePrefs = getSharedPreferences("worldtv_state", MODE_PRIVATE);
        I18n.set(setting("lang", "auto"));
        loadBrowse();
        radioBrowse = new RadioBrowse(statePrefs);
        tv = new TvRepository();
        radio = new RadioRepository();
        applyRefreshInterval();
        channelGroups = new ChannelGroups(prefs, I18n.t("Favorites"));
        JSONObject choices = streamChoices();
        channelGroups.setStreams(choices::optString);
        recents = new Recents(prefs);
        customs = new Customs(prefs);
        stats = new Stats(prefs);
        SharedPreferences settings = prefs; // static from here on: without holding on to this screen
        Stats failures = stats;
        Channel.hidden = (c, stream) -> "on".equals(settings.getString("set_hideFailed", "off")) && failures.streamFailing(c, stream);
        backupRestore = new BackupRestore(prefs, stats);
        prefs.registerOnSharedPreferenceChangeListener(prefsWatch);
        images = new ImageLoader(new File(getCacheDir(), "logos"));
        File guideDir = new File(getFilesDir(), "guide");
        //noinspection ResultOfMethodCallIgnored
        guideDir.mkdirs();
        guide = new Guide(guideDir, on -> postUi(() -> guideUpdating(on)));
        applyGuideAhead();
        // Downloads that a closed WorldTV left half-written would otherwise stay in storage for good.
        File filesDir = getFilesDir();
        bg.execute(() -> {
            long now = System.currentTimeMillis();
            Util.deleteUnfinished(filesDir, now);
            Util.deleteUnfinished(guideDir, now);
        });
        buildUi();
        setContentView(root);
        leftOff = takeLeftOff();
        radioMode = startsWhereLeft() ? prefs.getBoolean("radioMode", false) : setting("startMode", "left").equals("radio");
        if (prefs.getBoolean("reopenSettings", false)) {
            prefs.edit().remove("reopenSettings").apply();
            reopeningSettings = true;
        }
        showMode();
        registerInstallReceiver();
        if (state != null) {
            long savedSleep = state.getLong("sleepEndAt", 0);
            if (savedSleep > SystemClock.elapsedRealtime()) {
                sleepEndAt = savedSleep;
                sleepWarned = state.getBoolean("sleepWarned", false);
                ui.postDelayed(sleepTick, 15_000);
            }
        }
        if (reopeningSettings) showSettings();
        else ui.postDelayed(this::checkForUpdateAtStart, 4000);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (sleepEndAt > SystemClock.elapsedRealtime()) {
            outState.putLong("sleepEndAt", sleepEndAt);
            outState.putBoolean("sleepWarned", sleepWarned);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        Diagnostics.onScreen();
        if (stopped && !paused) {
            for (Pane p : panes) p.resume();
        }
        stopped = false;
        startBackupServer();
        syncHealth();
        ui.removeCallbacks(statsTick);
        ui.postDelayed(statsTick, 30_000);
        if (guideShowing()) {
            ui.removeCallbacks(guideTick);
            fillGuide(); // resume background checks
            guideTick.run(); // programs have moved on while WorldTV was away
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        Diagnostics.offScreen();
        saveLeftOff();
        stopped = true;
        ui.removeCallbacks(radioStageTick);
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        ui.removeCallbacks(hideSplitBar);
        splitOutline.clear();
        hideSplitHud();
        syncHealth();
        recordPlayTime();
        stats.save();
        for (Pane p : panes) p.halt(null);
        for (Pane p : panes) p.playTime.stop(); // nothing to count until it plays again
        ui.removeCallbacks(statsTick);
        ui.removeCallbacks(guideTick);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (backupShowing()) hideBackup();
        hideSyncQuestion(null);
        if (syncCall != null) {
            cancelSyncCall();
            hideListPicker(); // "Waiting for…"
        }
        if (backupServer != null) backupServer.stop();
    }

    /**
     * Adds the time since the last call to whatever was playing, in every pane, then starts counting again what
     * still plays. The time tuned in counts once, from the pane heard.
     */
    private void recordPlayTime() {
        long now = SystemClock.elapsedRealtime();
        boolean[] playing = new boolean[panes.length];
        for (int i = 0; i < panes.length; i++) {
            Pane p = panes[i];
            playing[i] = p.channel != null && p.player != null && p.player.isPlaying();
        }
        int total = PlayCounter.totalFrom(playing, Arrays.asList(panes).indexOf(active()));
        for (int i = 0; i < panes.length; i++) {
            Pane p = panes[i];
            // Only worth noting the stream when there is a choice.
            boolean several = playing[i] && p.channel.sources.size() > 1 && p.sourceIndex >= 0 && p.sourceIndex < p.channel.sources.size();
            p.playTime.record(stats, now, playing[i] ? p.channel : null, several ? p.channel.sources.get(p.sourceIndex).url : null,
                    several ? p.channel.streamDescription(p.sourceIndex) : null, i == total);
        }
    }

    private void postUi(Runnable r) {
        ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            r.run();
        });
    }

    private void updateKeepScreenOn() {
        boolean anyPlaying = false;
        for (Pane p : panes) anyPlaying |= p.player != null && p.player.isPlaying();
        if (anyPlaying) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private int statsTicks;
    private final Runnable statsTick = new Runnable() {
        @Override
        public void run() {
            recordPlayTime();
            // Leaving the screen saves too.
            if (++statsTicks % 4 == 0) stats.saveSoon();
            saveLeftOff(); // in case the power goes
            ui.postDelayed(this, 30_000);
        }
    };

    /**
     * Runs work off the UI thread. Once the screen is being torn down (for example when the menu language
     * changes and the screen is rebuilt), late callbacks from earlier work may still ask for more; that
     * request is dropped instead of crashing on the closed worker pool.
     */
    private void runBg(Runnable r) {
        if (bg.isShutdown()) return;
        try {
            bg.execute(r);
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW && images != null) images.clearCache();
        // The visible Guide needs every schedule to decide which channels have listings.
        if (stopped && level >= TRIM_MEMORY_UI_HIDDEN && guide != null) guide.clearSchedules();
        if (level >= TRIM_MEMORY_RUNNING_LOW && level < TRIM_MEMORY_UI_HIDDEN) {
            Diagnostics.log("The TV is low on memory (level " + level + ")");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (installReceiver != null) {
            try {
                unregisterReceiver(installReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            installReceiver = null;
        }
        prefs.unregisterOnSharedPreferenceChangeListener(prefsWatch);
        ui.removeCallbacksAndMessages(null);
        bg.shutdownNow();
        guide.shutdown();
        images.shutdown();
        for (Pane p : panes) p.release();
        if (backupServer != null) backupServer.stop();
    }

    // ------------------------------------------------------------------ UI construction

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        browse = new LinearLayout(this);
        browse.setOrientation(LinearLayout.HORIZONTAL);
        browse.setPadding(dp(40), dp(24), dp(40), dp(24));
        root.addView(browse, new FrameLayout.LayoutParams(MATCH, MATCH));
        busy = new BusyNote(this, ACCENT);
        FrameLayout.LayoutParams note = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        note.bottomMargin = dp(14); // below the key hints
        root.addView(busy, note);

        // Left column: title, the TV / Radio switch, then the menu
        LinearLayout left = vbox();
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        // The app's own icon, with slightly rounded corners, then the name.
        android.widget.ImageView logo = new android.widget.ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(7));
            }
        });
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
        lp.leftMargin = dp(4);
        header.addView(logo, lp);
        TextView title = text(22, TEXT, true);
        title.setText("WorldTV");
        title.setSingleLine(true);
        title.setPadding(dp(10), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        left.addView(header);

        // TV / Radio sit on their own row, in one tray, so they read as a switch rather than more buttons.
        LinearLayout modes = new LinearLayout(this);
        modes.setPadding(dp(4), dp(4), dp(4), dp(4));
        modes.setBackground(round(PANEL, 0xFF2A3341, dp(1)));
        modeTv = modeButton("📺 TV");
        modeRadio = modeButton("📻 " + I18n.t("Radio"));
        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(0, WRAP, 1);
        m1.rightMargin = dp(4);
        modes.addView(modeTv, m1);
        modes.addView(modeRadio, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams mlpModes = new LinearLayout.LayoutParams(MATCH, WRAP);
        mlpModes.topMargin = dp(12);
        left.addView(modes, mlpModes);

        leftList = list();
        groupAdapter = new GroupAdapter();
        leftList.setAdapter(groupAdapter);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, 0, 1);
        llp.topMargin = dp(12);
        left.addView(leftList, llp);
        browse.addView(left, new LinearLayout.LayoutParams(dp(262), MATCH));
        leftPane = left;

        // Middle column: channel list
        LinearLayout mid = vbox();
        middleTitle = marquee(text(18, TEXT, true), true);
        middleTitle.setPadding(dp(6), dp(4), 0, dp(10));
        // The count sits apart from the title so a long country name can't push it off screen.
        middleCount = text(16, MUTED, false);
        middleCount.setSingleLine(true);
        middleCount.setPadding(dp(12), dp(6), dp(4), dp(10));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.BOTTOM);
        titleRow.addView(middleTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        titleRow.addView(middleCount, new LinearLayout.LayoutParams(WRAP, WRAP));
        mid.addView(titleRow);
        browseTabs = tabRow(mid, this::openBrowseTab);
        searchBox = searchField(false);
        searchBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.bottomMargin = dp(10);
        mid.addView(searchBox, slp);

        browseBar = vbox();
        recentSearchRow = browseChipRow(browseBar);
        browseCountryRow = browseChipRow(browseBar);
        browseBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(MATCH, WRAP);
        bblp.bottomMargin = dp(6);
        mid.addView(browseBar, bblp);

        FrameLayout listFrame = new FrameLayout(this);
        channelList = list();
        channelAdapter = new ChannelAdapter(false);
        channelList.setAdapter(channelAdapter);
        emptyText = text(16, MUTED, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), dp(24), dp(24), dp(24));
        listFrame.addView(channelList, new FrameLayout.LayoutParams(MATCH, MATCH));
        listFrame.addView(emptyText, new FrameLayout.LayoutParams(MATCH, MATCH));
        channelList.setEmptyView(emptyText);
        mid.addView(listFrame, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1);
        mlp.leftMargin = dp(18);
        mlp.rightMargin = dp(18);
        browse.addView(mid, mlp);
        midPane = mid;

        // Right column: preview + now playing + remote hints
        LinearLayout right = vbox();
        previewSlot = new View(this);
        right.addView(previewSlot, new LinearLayout.LayoutParams(dp(320), dp(180)));
        nowName = marquee(text(18, TEXT, true), true);
        nowName.setPadding(0, dp(14), 0, dp(4));
        nowName.setText(I18n.t("Nothing playing"));
        right.addView(nowName);
        nowMeta = text(14, MUTED, false);
        nowMeta.setMaxLines(3);
        right.addView(nowMeta);
        hintsView = text(14, MUTED, false);
        hintsView.setLineSpacing(dp(3), 1f);
        hintsView.setPadding(0, dp(18), 0, 0);
        right.addView(hintsView);
        // The data sources and disclaimer are on the Settings page; here they would run off the bottom.
        browse.addView(right, new LinearLayout.LayoutParams(dp(320), MATCH));
        rightPane = right;
        // The menu folds away while browsing a list, so the list and preview get the whole screen.
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (was != null && marqueeRows.containsKey(was)) was.setSelected(false);
            if (now != null && marqueeRows.containsKey(now)) now.setSelected(true);
            if (now == null || fullscreen) return;
            if (isInside(now, midPane)) setLeftCollapsed(true);
            else if (isInside(now, leftPane)) setLeftCollapsed(false);
            updateHints(now);
        });

        for (int i = 0; i < panes.length; i++) panes[i] = new Pane();
        panes[0].status(I18n.t("Pick a channel"));
        buildHealthTile();
        playerFocus = new View(this);
        playerFocus.setVisibility(View.GONE);
        playerFocus.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) playerFocus.setDefaultFocusHighlightEnabled(false);
        root.addView(playerFocus, new FrameLayout.LayoutParams(MATCH, MATCH));
        buildRadioStage();
        buildSplitScreen();

        // Full-screen info bar
        infoBadges = new LinearLayout(this);
        infoBadges.setPadding(dp(32), dp(28), dp(32), 0);
        root.addView(infoBadges, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));
        infoBar = vbox();
        infoBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> liftOverlays());
        infoBar.setPadding(dp(56), dp(48), dp(56), dp(32));
        infoBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000}));
        infoName = marquee(text(26, Color.WHITE, true), true);
        infoMeta = marquee(text(16, 0xFFD0D7DE, false), true);
        infoMeta.setPadding(0, dp(4), 0, dp(8));
        infoHint = text(13, 0xFFA0A8B0, false);
        infoBar.addView(infoName);
        infoBar.addView(infoMeta);
        infoProgram = marquee(text(18, Color.WHITE, true), true);
        infoProgram.setVisibility(View.GONE);
        infoBar.addView(infoProgram);
        infoDescription = text(15, Color.WHITE, false);
        infoDescription.setMaxLines(3);
        infoDescription.setEllipsize(TextUtils.TruncateAt.END);
        infoDescription.setPadding(0, dp(2), 0, dp(8));
        infoDescription.setVisibility(View.GONE);
        infoBar.addView(infoDescription);
        infoBar.addView(infoHint);
        setInfoVisible(false);
        root.addView(infoBar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        buildQuickMenu();

        // Behaviour
        modeTv.setOnClickListener(v -> switchMode(false));
        modeRadio.setOnClickListener(v -> switchMode(true));

        // Moving through the menu only highlights entries; OK opens one.
        leftList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= groups.size()) return;
            Group g = groups.get(position);
            if (g.type == Group.REFRESH) { refresh(); return; }
            if (g.type == Group.GUIDE) { showGuide(); return; }
            if (g.type == Group.GLOBE) { showGlobe(); return; }
            if (g.type == Group.SETTINGS) { showSettings(); return; }
            if (g.type == Group.STATS) { showStats(); return; }
            if (g != currentGroup) openGroup(g);
            else if (restoreGuideFocus()) return;
            if (g.type == Group.SEARCH) {
                enterBrowse();
            } else if (channelAdapter.getCount() > 0) {
                channelList.requestFocus();
            } else if (g.type == Group.POPULAR) {
                focusChannelsWhenLoaded = true; // the stations arrive a moment later
            } else if (g.type == Group.GROUPS) {
                browseFilterTarget().requestFocus(); // New group
            }
        });

        channelList.setOnItemClickListener((parent, view, position, id) -> {
            int nc = shownCountries.size();
            if (position < nc) {
                Group g = shownCountries.get(position);
                // A country or category found by searching is a search too: keep its name in Recent searches.
                if (g.type != Group.ADD_CUSTOM && currentGroup != null && currentGroup.type == Group.SEARCH
                        && !searchBox.getText().toString().trim().isEmpty()) {
                    rememberSearch(g.type == Group.CATEGORY ? categoryLabel(g.id) : g.name());
                }
                if (g.type == Group.ADD_CUSTOM) showAddCustom();
                else if (g.type == Group.CATEGORY) chooseBrowseCategory(g.id, true);
                else openCountry(g);
            } else {
                onChannelClicked(position - nc);
            }
        });
        channelList.setOnItemLongClickListener((parent, view, position, id) -> {
            longPressRow(position);
            return true;
        });

        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (currentGroup == null || currentGroup.type != Group.SEARCH) return;
                if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
                final String q = s.toString();
                pendingSearch = () -> runSearch(q);
                ui.postDelayed(pendingSearch, radioMode ? 900 : 300);
            }
        });
        // A search counts once you move on to its results, not only when ✓ is pressed on the keyboard.
        searchBox.setOnFocusChangeListener((v, has) -> {
            if (has || currentGroup == null || currentGroup.type != Group.SEARCH) return;
            String q = searchBox.getText().toString().trim();
            if (!q.isEmpty() && !shown.isEmpty()) rememberSearch(q);
        });

        buildGuide();
        buildGlobe();
        buildSettings();
        buildStats();
        buildAddCustom();
        buildUpdatePopup();

        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l != or - ol || b - t != ob - ot) && fullscreen && multiView()) v.post(this::layoutPlayer);
        });
        previewSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!fullscreen) v.post(this::layoutPlayer);
        });
    }

    private final PressOrHold listOk = new PressOrHold();

    /** Holding OK on a row: in My channels / My stations it removes the entry; elsewhere it shows the groups it can be in. */
    private void longPressRow(int position) {
        int i = position - shownCountries.size();
        if (i < 0 || i >= shown.size()) return;
        if (currentGroup != null && currentGroup.type == Group.CUSTOM) removeCustom(shown.get(i));
        else showGroupsOf(shown.get(i), shown.get(i).groupStream(), channelList, null);
    }

    private static boolean isArrow(int k) {
        return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    private TextView hintsView;

    /** The remote keys under the preview, for wherever focus is right now. */
    private void updateHints(View f) {
        if (hintsView == null) return;
        List<String> h = new ArrayList<>();
        if (f == leftList) {
            h.add("OK  ·  open");
            h.add("▶  ·  go into the list");
            h.add("Hold ▲  ·  jump to the TV / Radio switch");
            h.add("BACK  ·  exit");
        } else if (f == modeTv || f == modeRadio) {
            h.add("OK  ·  switch between TV and Radio");
            h.add("▼  ·  back to the menu");
        } else if (f == searchBox) {
            h.add("OK  ·  search");
            h.add("Type a name, then ✓ on the keyboard");
            h.add("▼  ·  results");
            h.add("◀  ·  show the menu");
        } else if (f != null && f.getParent() == browseTabs) {
            h.add(browseTabs.indexOfChild(f) == TAB_RANDOM ? "OK  ·  play something from this list" : "OK  ·  open");
            h.add("◀ ▶  ·  other lists");
            h.add("▼  ·  results");
        } else if (f != null && (f.getParent() == recentSearchRow || f.getParent() == browseCountryRow)) {
            h.add("OK  ·  choose");
            h.add("◀ ▶  ·  other filters");
            h.add("▼  ·  results");
        } else {
            // The channel / station list (also the default before anything has focus).
            boolean custom = currentGroup != null && currentGroup.type == Group.CUSTOM;
            h.add("OK  ·  play in the preview");
            if (current() != null) h.add("▶ / OK again  ·  watch full screen");
            h.add(custom ? "Hold OK  ·  remove from this list" : "Hold OK  ·  add to or remove from a group");
            if (browseBar.getVisibility() == View.VISIBLE) {
                h.add(currentGroup != null && currentGroup.type == Group.GROUPS ? "▲ at the top  ·  choose a group" : "▲ at the top  ·  go to the filters");
            }
            if (channelListJumpsByLetter()) h.add("Hold ▲ ▼  ·  jump by letter");
            h.add("◀  ·  show the menu");
            // ↑ ↓ to change channel is shown on the full-screen info bar itself.
        }
        String[] lines = new String[h.size()];
        for (int i = 0; i < lines.length; i++) lines[i] = I18n.t(h.get(i));
        hintsView.setText(KeyHints.lines(lines));
    }

    private static boolean isInside(View v, View parent) {
        for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) {
            if (p == parent) return true;
        }
        return false;
    }

    /** Hides the left menu and widens the list and preview, or brings the menu back. */
    private void setLeftCollapsed(boolean collapsed) {
        if (collapsed == leftCollapsed) return;
        leftCollapsed = collapsed;
        leftPane.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        LinearLayout.LayoutParams m = (LinearLayout.LayoutParams) midPane.getLayoutParams();
        m.leftMargin = collapsed ? 0 : dp(18);
        midPane.setLayoutParams(m);
        int w = collapsed ? dp(440) : dp(320);
        rightPane.getLayoutParams().width = w;
        rightPane.setLayoutParams(rightPane.getLayoutParams());
        previewSlot.setLayoutParams(new LinearLayout.LayoutParams(w, w * 9 / 16));
    }

    // A horizontal round trip should preserve the cursor, even if a different channel is playing.
    private Group menuCursor, returnGroup;
    private View returnControl;
    private String previewKey;
    private ListCursor returnCursor;

    private void rememberGuideFocus() {
        returnGroup = currentGroup;
        returnControl = getCurrentFocus();
        returnCursor = new ListCursor(shownCountries, shown, channelList.getSelectedItemPosition());
    }

    private boolean restoreGuideFocus() {
        if (returnGroup != currentGroup || returnControl == null) return false;
        if (returnControl != channelList) {
            return isInside(returnControl, midPane) && returnControl.isShown() && returnControl.requestFocus();
        }
        if (channelAdapter.getCount() == 0) return false;
        int row = returnCursor.resolve(shownCountries, shown);
        channelList.requestFocus();
        channelList.setSelection(row);
        return true;
    }

    private void backToMenu() {
        rememberGuideFocus();
        int pos = groups.indexOf(menuCursor);
        if (pos < 0) pos = groups.indexOf(currentGroup);
        focusLeft();
        if (pos >= 0) leftList.setSelection(pos);
    }

    private boolean anyOverlayShowing() {
        return settingsShowing() || statsShowing() || globeShowing() || guideShowing() || updatePopupShowing()
                || addCustomShowing() || backupShowing() || listPickerShowing()
                || quickMenuShowing() || splitPickerShowing() || syncQuestionShowing();
    }

    /** Moves focus to the left menu, unfolding it first if it is hidden. */
    private void focusLeft() {
        if (anyOverlayShowing()) return; // don't pull focus out from under an overlay
        setLeftCollapsed(false);
        leftList.requestFocus();
    }

    // ------------------------------------------------------------------ settings

    private FrameLayout settingsOverlay;
    private ScrollView settingsScroll;
    private LinearLayout settingsRows, settingsNav, settingsSection;
    /** One section of Settings shows at a time, like Rewind: its name on the left, its settings on the right. */
    private final List<LinearLayout> settingsSections = new ArrayList<>();
    private final List<TextView> settingsNavItems = new ArrayList<>();
    /** Rows where ← and → change the value; elsewhere ← goes back to the section list. */
    private int settingsSectionIndex;
    private final List<View> settingsFocusRows = new ArrayList<>();
    private int settingsFocusIndex;
    private final Map<Integer, Integer> settingsPositions = new HashMap<>();
    private final List<Runnable> settingsRefreshers = new ArrayList<>();
    /** The same rows for the companion website. */
    private final SettingsModel settingsModel = new SettingsModel();

    private String setting(String key, String def) {
        return prefs.getString("set_" + key, def);
    }

    private boolean on(String key, boolean def) {
        return setting(key, def ? "on" : "off").equals("on");
    }

    private int settingInt(String key, int def) {
        try {
            return Integer.parseInt(setting(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Settings, Refresh lists: hours between downloads of the TV and radio lists (default weekly). */
    private void applyRefreshInterval() {
        long ms = settingInt("refreshHours", 168) * 60L * 60 * 1000;
        TvRepository.maxAgeMs = ms;
        radio.setMaxAge(ms);
    }

    private static final int DEFAULT_RECENT = 5;
    /** "Give up on a stream after": slow streams often need more than 10 s to start. */
    static final int DEFAULT_STALL_SECS = 15;

    private int recentLimit() {
        return settingInt("recentCount", DEFAULT_RECENT);
    }

    private int recentShown() {
        return recents.count(recentLimit());
    }

    private static String secs(int n) {
        return I18n.f("%d seconds", n);
    }

    private boolean reopeningSettings;

    /** Rebuilds the whole screen in the new language, then comes back to Settings if it was still open. */
    private final Runnable applyLanguage = () -> {
        if (settingsShowing()) prefs.edit().putBoolean("reopenSettings", true).apply();
        recreate();
    };

    /** Waits for the remote to settle, so stepping through several languages doesn't rebuild each one. */
    private void changeLanguage() {
        ui.removeCallbacks(applyLanguage);
        ui.postDelayed(applyLanguage, 1200);
    }

    /** Settings → Closed captions: "same as the TV" follows the TV's own caption switch. */
    private boolean captionsOn() {
        String v = setting("captions", "system");
        if (v.equals("system")) {
            android.view.accessibility.CaptioningManager cm =
                    (android.view.accessibility.CaptioningManager) getSystemService(Context.CAPTIONING_SERVICE);
            return cm != null && cm.isEnabled();
        }
        return v.equals("on");
    }

    private Pane active() {
        return panes[splitActive];
    }

    /** The channel in the active pane, or null. */
    private Channel current() {
        Pane p = active();
        return p == null ? null : p.channel; // null while the screen is being built
    }

    enum CaptionChoice {
        SIZE("captionSize", "Size", "Caption text size", "100",
                new String[]{"50", "75", "100", "125", "150"}, new String[]{"50%", "75%", "100%", "125%", "150%"}),
        POSITION("captionPosition", "Placement", "Where captions appear", "bottom",
                new String[]{"top", "center", "bottom"}, new String[]{"Top", "Middle", "Bottom"});

        final String key, title, description, def;
        final String[] values, labels;

        CaptionChoice(String key, String title, String description, String def, String[] values, String[] labels) {
            this.key = key;
            this.title = title;
            this.description = description;
            this.def = def;
            this.values = values;
            this.labels = labels;
        }

        int index(String value) {
            int i = Arrays.asList(values).indexOf(value);
            return i < 0 ? Arrays.asList(values).indexOf(def) : i;
        }
    }

    private int captionChoice(CaptionChoice c) {
        return c.index(setting(c.key, c.def));
    }

    private void applyCaptionStyle() {
        for (Pane pane : panes) pane.styleCaptions();
        liftCaptions();
    }

    /** Captions at the bottom move up while the info (one pane) or the multi-view hints cover them. */
    private void liftCaptions() {
        View bar = multiView() ? splitBar : infoBar;
        boolean up = bar != null && bar.isShown() && bar.getHeight() > 0;
        int[] at = new int[2];
        int barTop = 0;
        if (up) {
            bar.getLocationInWindow(at);
            barTop = at[1];
        }
        for (Pane pane : panes) {
            boolean bottom = ((FrameLayout.LayoutParams) pane.captions.getLayoutParams()).gravity == (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            int lift = 0;
            if (up && bottom && pane.box.isShown() && (multiView() || pane == active())) {
                pane.box.getLocationInWindow(at);
                lift = Math.max(0, at[1] + pane.box.getHeight() - barTop);
            }
            pane.captions.setTranslationY(-lift);
        }
    }

    private void applyCaptions() {
        boolean on = captionsOn();
        for (Pane p : panes) p.setCaptions(p.options.captions(on));
    }

    private void applyVolume() {
        Pane heard = active();
        for (Pane p : panes) if (p != heard) p.setAudible(false); // first, so two never ask for the sound at once
        heard.setAudible(true);
    }

    private static final String[] ON_OFF = {"on", "off"};

    /** Even volume: every player's leveler follows the setting at once, easing to or from as sent. */
    private void applyEvenVolume() {
        VolumeLeveler.enabled = on("evenVolume", false);
    }

    private void buildSettings() {
        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setBackgroundColor(BG);
        settingsOverlay.setVisibility(View.GONE);
        settingsScroll = new ScrollView(this);
        settingsScroll.setFocusable(false);
        settingsScroll.setVerticalScrollBarEnabled(false);
        // Keeps the focused row clear of the screen edges (and fades rows scrolling out of view).
        settingsScroll.setVerticalFadingEdgeEnabled(true);
        settingsScroll.setFadingEdgeLength(dp(56));
        settingsScroll.setClipToPadding(true); // drawing into the padding misplaced the edge fade
        settingsScroll.setPadding(0, dp(12), 0, dp(28));
        LinearLayout col = vbox();
        settingsRows = vbox();
        col.addView(settingsRows);

        LinearLayout nav = vbox();
        TextView title = text(24, TEXT, true);
        title.setText(Group.settingsLabel());
        title.setPadding(dp(10), 0, 0, dp(4));
        nav.addView(title);
        TextView sub = text(13, MUTED, false);
        sub.setText(KeyHints.row(I18n.t("OK  choose  ·  ◀ or BACK  go back")));
        sub.setPadding(dp(10), 0, 0, dp(14));
        nav.addView(sub);
        settingsNav = vbox();
        nav.addView(settingsNav);

        header("Language");
        choice("lang", "Menu language", "Language for menus and messages", I18n.CODES, I18n.NAMES, "auto",
                this::changeLanguage);

        header("Start-up");
        choice("startMode", "Start in", "Which mode WorldTV opens in",
                new String[]{"left", "tv", "radio"}, new String[]{"Where you left off", "TV", "Radio"}, "left", null);

        header("Browsing");
        subheader("Lists");
        choice("sortOrder", "Sort lists", "Channels and stations by name, or what you play most first",
                new String[]{"az", "mine"}, new String[]{"A–Z", "Most played by you"},
                "az", () -> {
                    reopenCurrentGroup();
                });
        choice("recentCount", "Recently played", "How many to remember, for TV and for radio",
                new String[]{"0", "5", "10", "20", "50"}, new String[]{"Off", "5", "10", "20", "50"}, String.valueOf(DEFAULT_RECENT), () -> {
                    if (currentGroup != null && currentGroup.type == Group.RECENT) reopenCurrentGroup();
                });

        subheader("What's shown");
        choice("hideGeo", "Hide region-locked TV channels", "Channels marked as working only in some countries",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    if (!radioMode) reopenCurrentGroup();
                    if (guideShowing()) fillGuide();
                });

        choice("hideFailed", "Hide streams that failed", "Channels and stations that didn't play the last time; they're tried again after a week",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    reopenCurrentGroup();
                    updateNowPlaying(); // counts the streams
                    if (guideShowing()) fillGuide();
                });
        clearAction("Clear failed streams", () -> I18n.t(stats.hasFailing() ? "Brings back channels and stations that were hidden because they failed"
                : "No failed streams"), stats::hasFailing, () -> {
                    stats.forgetFailing();
                    radioCounts.clear(); // counted without the ones that failed
                    toast(I18n.t("Failed streams cleared"));
                    reopenCurrentGroup();
                    updateNowPlaying();
                    if (guideShowing()) fillGuide(); // cleared from the website
                });

        header("Playback");
        subheader("Watching");
        choice("previewSound", "Sound in the preview", "Turn off to hear sound only in full screen",
                ON_OFF, new String[]{"On", "Off"}, "on", this::applyVolume);
        choice("evenVolume", "Even volume", "Evens out loud and quiet channels and stations",
                ON_OFF, new String[]{"On", "Off"}, "off", this::applyEvenVolume);
        final View[] sleepRow = {null};
        action("Sleep timer", () -> I18n.t("Automatically stop playback after a set time"),
                this::sleepTimerValueLabel, () -> showSleepTimerList(sleepRow[0]), () -> { })
                .choices(this::sleepChoices, this::sleepChoice, val -> setSleepTimer(Integer.parseInt(val)));
        sleepRow[0] = actionRow;
        subheader("Changing channels");
        choice("infoSecs", "Channel info in full screen", "How long the name stays up after changing channel",
                new String[]{"3", "5", "10"}, new String[]{secs(3), secs(5), secs(10)}, "5", null);
        choice("skipBrokenZap", "Skip broken channels while surfing", "When changing channels with ▲ / ▼, automatically try the next one if a stream fails",
                ON_OFF, new String[]{"On", "Off"}, "on", null);
        choice("stallSecs", "Give up on a stream after", "How long to wait before trying the backup stream",
                new String[]{"10", "15", "25", "40"},
                new String[]{secs(10), secs(15), secs(25), secs(40)}, String.valueOf(DEFAULT_STALL_SECS), null);
        subheader("Stream health");
        choice("health", "Stream health", "Playback details in a corner of the screen",
                new String[]{"off", "on"}, new String[]{"Hidden", "Shown"}, "off", this::syncHealth);
        choice("healthCorner", "Stream health position", "The corner where they appear",
                StreamHealth.CORNERS, StreamHealth.CORNER_NAMES, StreamHealth.DEFAULT_CORNER, this::syncHealth);

        subheader("Closed Captions");
        choice("captions", "Show captions", "Shown when a channel includes them",
                new String[]{"system", "on", "off"}, new String[]{"Same as the TV", "On", "Off"}, "system",
                () -> {
                    for (Pane p : panes) p.options.useDefaultCaptions();
                    applyCaptions();
                });
        for (CaptionChoice c : CaptionChoice.values()) {
            choice(c.key, c.title, c.description, c.values, c.labels, c.def, this::applyCaptionStyle);
        }

        header("Sync & data");
        subheader("Other TVs");
        final View[] syncRow = {null};
        action("Sync with another TV", () -> I18n.t("Copy your setup to or from another TV on your home network"),
                () -> "›", () -> {
                    freeScreenFor(syncRow[0]);
                    showSync(syncRow[0]);
                }, () -> { }).onTv(() -> true);
        syncRow[0] = actionRow;
        subheader("Channel lists");
        choice("refreshHours", "Refresh lists", "How often the TV and radio lists are downloaded again",
                new String[]{"6", "12", "24", "72", "168"},
                new String[]{I18n.f("Every %d hours", 6), I18n.f("Every %d hours", 12), I18n.t("Daily"),
                        I18n.f("Every %d days", 3), I18n.t("Weekly")}, "168", this::applyRefreshInterval);
        choice("guideHours", "Download the guide ahead", "How far ahead the Guide lists programs; some channels publish less",
                new String[]{"6", "12", "24", "48", "72"},
                new String[]{I18n.f("%d hours", 6), I18n.f("%d hours", 12), I18n.t("1 day"), I18n.f("%d days", 2), I18n.f("%d days", 3)},
                String.valueOf(Guide.DEFAULT_AHEAD_HOURS), this::applyGuideAhead);
        action("Refresh lists now", () -> I18n.t("Download the latest TV channels and radio stations"),
                () -> I18n.t("Refresh"), () -> {
                    if (settingsShowing()) hideSettings();
                    refreshAllNow(); // the pop-up at the bottom says so
                }, () -> { });
        subheader("Clear data");
        clearAction("Delete all groups", () -> channelGroups.size() == 0 ? I18n.t("No groups")
                : I18n.t("Groups") + ": " + channelGroups.size(), () -> channelGroups.size() > 0, () -> {
                    channelGroups.clear();
                    toast(I18n.t("All groups deleted"));
                    groupsChanged();
                });
        clearAction("Clear stats", () -> I18n.t("Clears all watching and listening times"), () -> true, () -> {
            stats.clear();
            for (Pane p : panes) p.playTime.stop();
            recordPlayTime(); // start counting what plays again from zero
            toast(I18n.t("Stats cleared"));
        });
        clearAction("Clear recently played", () -> recentShown() == 0 ? I18n.t("Nothing played yet")
                : I18n.f("Removes %d recently played channels and stations", recentShown()), () -> recentShown() > 0, () -> {
                    recents.clear();
                    toast(I18n.t("Recently played cleared"));
                    if (currentGroup != null && currentGroup.type == Group.RECENT) reopenCurrentGroup();
                });
        clearAction("Clear recent searches", () -> recentSearchCount() == 0 ? I18n.t("No recent searches")
                : I18n.f("Removes %d recent TV and radio searches", recentSearchCount()), () -> recentSearchCount() > 0, () -> {
                    statePrefs.edit().remove("recentSearchesTv").remove("recentSearchesRadio").apply();
                    toast(I18n.t("Recent searches cleared"));
                    if (recentSearchRow != null && searchBox != null) refreshRecentSearches(false);
                });

        header("About & updates");
        action("Check for updates", () -> I18n.f("Installed version: %s", installedVersion())
                        + (updateState == UPDATE_AVAILABLE ? Channel.KINDS + I18n.f("Version %s is available", updateRelease.version) : ""),
                this::updateLabel, this::checkOrInstallUpdate, () -> { })
                .onTv(() -> updateState == UPDATE_AVAILABLE || updateState == UPDATE_INSTALL_FAILED);
        action("Companion website", () -> I18n.t("Change settings, add channels, back up and more with a phone or computer"),
                () -> "›", this::showBackup, () -> { }).appOnly();

        notes("TV channels: iptv-org  ·  Radio: radio-browser.info", "WorldTV hosts no video or audio; it only plays publicly listed streams.");
        subheader("Privacy");
        notes("No accounts, ads or tracking", "WorldTV collects no data about you.",
                "Kept on this TV", "Your settings, groups, own channels, Recent, stats and diagnostics stay here unless you back up, sync or download them.",
                "Over the internet", "Channel lists come from iptv-org and radio-browser.info, which also receives your radio searches. Streams and logos come from their own servers, program guides from GitHub and epg.kanya.io, updates from GitHub. Like any website, they can see your internet address.",
                "Program guide", "WorldTV downloads listings from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io for the Guide and full-screen channel info.",
                "On your home network", "While WorldTV is open, any device at home can use the companion website: see stats and Recent, change settings, add channels and download backups.",
                "Other TVs", "Other TVs with WorldTV at home can see this TV's name, model and number of groups. They get or replace its setup only after you choose Allow on this TV.");

        settingsScroll.addView(col);
        LinearLayout split = new LinearLayout(this);
        split.setPadding(dp(40), dp(28), dp(40), 0);
        split.addView(nav, new LinearLayout.LayoutParams(dp(270), MATCH));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, MATCH, 1);
        plp.leftMargin = dp(28);
        split.addView(settingsScroll, plp);
        settingsOverlay.addView(split, new FrameLayout.LayoutParams(MATCH, MATCH));
        selectSettingsSection(0);
        root.addView(settingsOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        buildListPicker();
        buildBackupOverlay();
    }

    // ------------------------------------------------------------------ updates

    /** The newest release of this app on GitHub (the same place the download link points to). */
    private static final String UPDATE_API = "https://api.github.com/repos/hcallen/WorldTV/releases/latest";
    private static final String UPDATE_PAGE = "https://github.com/hcallen/WorldTV/releases/latest";
    private static final String ACTION_INSTALL_STATUS = "app.worldtv.INSTALL_STATUS";
    private static final int UPDATE_IDLE = 0, UPDATE_CHECKING = 1, UPDATE_CURRENT = 2, UPDATE_AVAILABLE = 3,
            UPDATE_DOWNLOADING = 4, UPDATE_CHECK_FAILED = 5, UPDATE_INSTALL_FAILED = 6;
    private int updateState = UPDATE_IDLE;
    private UpdateRelease updateRelease;
    private boolean manualUpdateCheck, updateOffered;

    private String installedVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Compares dotted versions numerically: 1.1.10 is newer than 1.1.9. */
    static int compareVersions(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        String[] x = a.split("\\D+"), y = b.split("\\D+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = parseVersionPart(i < x.length ? x[i] : "");
            long q = parseVersionPart(i < y.length ? y[i] : "");
            if (p != q) return Long.compare(p, q);
        }
        return 0;
    }

    private static long parseVersionPart(String s) {
        if (s == null || s.isEmpty()) return 0;
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    private String updateLabel() {
        switch (updateState) {
            case UPDATE_CHECKING: return I18n.t("Checking…");
            case UPDATE_CURRENT: return I18n.t("Up to date");
            case UPDATE_AVAILABLE: return I18n.t(updateRelease.notes.isEmpty() ? "Install now" : "Release notes");
            case UPDATE_DOWNLOADING: return I18n.t("Downloading…");
            case UPDATE_CHECK_FAILED: return I18n.t("Couldn't check");
            case UPDATE_INSTALL_FAILED: return I18n.t("Try again");
            default: return I18n.t("Check");
        }
    }

    private void refreshSettingsRows() {
        site.changed();
        for (Runnable r : settingsRefreshers) r.run();
    }

    private void checkForUpdateAtStart() {
        if (updateState == UPDATE_IDLE) checkUpdate(false);
    }

    private void checkOrInstallUpdate() {
        if (updateState == UPDATE_DOWNLOADING) return;
        if (updateState == UPDATE_AVAILABLE || updateState == UPDATE_INSTALL_FAILED) {
            showUpdatePopup();
            return;
        }
        checkUpdate(true);
    }

    /** Starting WorldTV asks GitHub at most this often; in between it uses the last answer. */
    private static final long UPDATE_EVERY = 6L * 3600 * 1000;

    private UpdateRelease latestRelease(boolean now) throws Exception {
        long age = System.currentTimeMillis() - statePrefs.getLong("updateChecked", 0);
        String last = statePrefs.getString("updateRelease", null);
        if (!now && last != null && age >= 0 && age < UPDATE_EVERY) return UpdateRelease.parse(new JSONObject(last));
        JSONObject found;
        try {
            found = new JSONObject(Http.getStringHttps(UPDATE_API));
        } catch (IOException e) {
            // GitHub answers only 60 of these an hour for a whole home. Its release page has no such limit.
            java.net.HttpURLConnection c = Http.openHttps(UPDATE_PAGE);
            String page = c.getURL().toString();
            c.disconnect();
            found = UpdateRelease.fromPage(page);
        }
        UpdateRelease release = UpdateRelease.parse(found);
        if (release != null) statePrefs.edit().putLong("updateChecked", System.currentTimeMillis()).putString("updateRelease", found.toString()).apply();
        return release;
    }

    private void checkUpdate(boolean manual) {
        manualUpdateCheck = manual;
        if (updateState == UPDATE_CHECKING) return;
        updateState = UPDATE_CHECKING;
        if (manual) busy.start("update", I18n.t("Checking for updates…")); // at the start it stays quiet
        refreshSettingsRows();
        runBg(() -> {
            try {
                UpdateRelease release = latestRelease(manual);
                postUi(() -> finishUpdateCheck(release));
            } catch (Exception e) {
                postUi(() -> finishUpdateCheck(null));
            }
        });
    }

    private void finishUpdateCheck(UpdateRelease release) {
        busy.done("update");
        if (release == null) {
            updateState = UPDATE_CHECK_FAILED;
        } else if (compareVersions(release.version, installedVersion()) <= 0) {
            updateState = UPDATE_CURRENT;
        } else if (release.apk == null) {
            updateState = UPDATE_CHECK_FAILED;
        } else {
            updateRelease = release;
            updateState = UPDATE_AVAILABLE;
        }
        refreshSettingsRows();
        if (updateState != UPDATE_AVAILABLE || stopped || fullscreen) return; // exitFullscreen() offers it then
        if (manualUpdateCheck) {
            if (settingsShowing() && !backupShowing() && !listPickerShowing()) showUpdatePopup();
        } else if (!anyOverlayShowing()) {
            showUpdatePopup();
        }
    }

    // ------------------------------------------------------------------ my channels / my stations

    private FrameLayout addCustomOverlay;
    private TextView addTitle, addHint, addSaveButton, addCancelButton;
    private EditText addName, addLink;
    private final FormState form = new FormState();

    private EditText formField(String hint, boolean url) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (url) e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        StateListDrawable sb = new StateListDrawable();
        sb.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, ACCENT, dp(2)));
        sb.addState(new int[]{}, round(PANEL2, 0, 0));
        e.setBackground(sb);
        return e;
    }

    private void buildAddCustom() {
        addCustomOverlay = new FrameLayout(this);
        addCustomOverlay.setBackgroundColor(0x99000000);
        addCustomOverlay.setVisibility(View.GONE);
        LinearLayout card = dialogCard();
        addTitle = text(20, TEXT, true);
        card.addView(addTitle);
        addHint = text(13, MUTED, false);
        addHint.setPadding(0, dp(6), 0, dp(14));
        card.addView(addHint);
        addName = formField(I18n.t("Name (optional)"), false);
        addName.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(MATCH, WRAP);
        f1.bottomMargin = dp(10);
        card.addView(addName, f1);
        addLink = formField(I18n.t("Link (http:// or https://)"), true);
        addLink.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams f2 = new LinearLayout.LayoutParams(MATCH, WRAP);
        f2.bottomMargin = dp(18);
        card.addView(addLink, f2);
        addName.setOnEditorActionListener((v, id, ev) -> {
            if (formDone != null) saveCustom();
            else focusField(addLink);
            return true;
        });
        addLink.setOnEditorActionListener((v, id, ev) -> {
            hideKeyboard();
            addSaveButton.requestFocus();
            return true;
        });
        TextView[] buttons = dialogButtons(card, I18n.t("Save"), I18n.t("Cancel"), true);
        addSaveButton = buttons[0];
        addCancelButton = buttons[1];
        addSaveButton.setOnClickListener(v -> saveCustom());
        addCancelButton.setOnClickListener(v -> hideAddCustom());
        addCustomOverlay.addView(card, new FrameLayout.LayoutParams(dp(520), WRAP, Gravity.CENTER));
        root.addView(addCustomOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    /** A pop-up's card, in the middle of the screen over a dimmed one: add a channel, an update, a sync question. */
    private LinearLayout dialogCard() {
        LinearLayout card = vbox();
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        card.setBackground(round(PANEL, ACCENT, dp(2)));
        return card;
    }

    /** The two buttons at the bottom of a pop-up's card, side by side. @param firstIsMain shows the first one as the main choice */
    private TextView[] dialogButtons(LinearLayout card, String first, String second, boolean firstIsMain) {
        LinearLayout row = new LinearLayout(this);
        TextView a = modeButton(first), b = modeButton(second);
        a.setSelected(firstIsMain);
        for (TextView t : new TextView[]{a, b}) t.setPadding(dp(22), dp(10), dp(22), dp(10));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(WRAP, WRAP);
        gap.rightMargin = dp(10);
        row.addView(a, gap);
        row.addView(b, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.addView(row);
        return new TextView[]{a, b};
    }

    private boolean addCustomShowing() {
        return addCustomOverlay != null && addCustomOverlay.getVisibility() == View.VISIBLE;
    }

    /**
     * Focuses a text field and brings up the on-screen keyboard. Fire TV ignores an implicit request made while
     * focus is still moving, so it is asked again once the field has focus; Google TV's is already up by then.
     */
    private void focusField(EditText e) {
        e.requestFocus();
        e.setSelection(e.getText().length());
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
            ui.postDelayed(() -> { if (e.hasFocus()) imm.showSoftInput(e, 0); }, 150);
        }
    }

    /** Search pressed on the keyboard: the search counts, and the highlight goes to its results, also when they arrive later. */
    private void searchDone(boolean pop) {
        hideKeyboard();
        String q = filterBox(pop).getText().toString();
        rememberSearch(q, pop);
        if (pop) {
            refreshSplitPickerList();
        } else {
            if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
            runSearch(q);
        }
        if ((pop ? splitPickerAdapter : channelAdapter).getCount() > 0) (pop ? splitPickerList : channelList).requestFocus();
        else if (pop) pickerFocusWhenLoaded = true; // radio results arrive a moment later
        else focusChannelsWhenLoaded = true;
    }

    private boolean pickerFocusWhenLoaded;

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    private void showAddCustom() {
        openForm("＋  " + I18n.t(radioMode ? "Add a station" : "Add a channel"), addCustomHint(), I18n.t("Name (optional)"), "", null);
    }

    /** What an own channel or station can be added from. */
    private String addCustomHint() {
        return I18n.t(radioMode ? "A stream link (.mp3, .aac, .m3u8, .pls, .m3u)"
                : "A stream link, or an .m3u playlist to add many at once");
    }

    /** Gets the name when the form asks for a group's, instead of a channel's name and link. */
    private java.util.function.Consumer<String> formDone;
    private View formReturn;

    /** @param hint shown with a field for a link; null for a name only */
    private void openForm(String title, String hint, String nameHint, String name, View returnTo) {
        formDone = null;
        formReturn = returnTo;
        addTitle.setText(title);
        addHint.setText(hint);
        addHint.setVisibility(hint == null ? View.GONE : View.VISIBLE);
        addTitle.setPadding(0, 0, 0, hint == null ? dp(14) : 0);
        addLink.setVisibility(hint == null ? View.GONE : View.VISIBLE);
        addName.setHint(nameHint);
        addName.setText(name);
        addName.setImeOptions(hint == null ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
        addLink.setText("");
        form.open();
        addSaveButton.setText(I18n.t("Save"));
        addCustomOverlay.setVisibility(View.VISIBLE);
        addCustomOverlay.bringToFront(); // also opens from the options and the channel pop-up
        if (syncOverlay != null) syncOverlay.bringToFront();
        focusField(addName);
    }

    private void hideAddCustom() {
        hideKeyboard();
        addCustomOverlay.setVisibility(View.GONE);
        form.close();
        formDone = null;
        if (formReturn != null && formReturn.isAttachedToWindow()) {
            formReturn.requestFocus();
            return;
        }
        if (channelAdapter.getCount() > 0) channelList.requestFocus();
        else focusLeft();
    }

    private void saveCustom() {
        if (form.busy()) return;
        final String name = addName.getText().toString().trim();
        if (formDone != null) {
            java.util.function.Consumer<String> done = formDone;
            if (name.isEmpty()) {
                focusField(addName);
                return;
            }
            hideAddCustom();
            done.accept(name);
            return;
        }
        final String link = addLink.getText().toString().trim();
        if (!Customs.isLink(link)) {
            toast(I18n.t("Enter a link that starts with http:// or https://"));
            focusField(addLink);
            return;
        }
        final int ticket = form.begin();
        addSaveButton.setText(I18n.t("Adding…"));
        final boolean radio = radioMode;
        runBg(() -> {
            List<Channel> found;
            try {
                found = Customs.resolve(radio, name, link);
            } catch (Exception e) {
                found = null;
            }
            final List<Channel> result = found;
            postUi(() -> {
                if (!form.finish(ticket)) return; // cancelled meanwhile
                addSaveButton.setText(I18n.t("Save"));
                if (result == null || result.isEmpty()) {
                    toast(I18n.t("Couldn't read that link"));
                    return;
                }
                customs.addAll(result);
                toast(addedText(radio, result));
                hideAddCustom();
                if (radio == radioMode && currentGroup != null && currentGroup.type == Group.CUSTOM) {
                    reopenCurrentGroup();
                    // Land on the newest entry (they're listed in the order added).
                    channelList.setSelection(channelAdapter.getCount() - 1);
                    channelList.requestFocus();
                }
            });
        });
    }

    private static String addedText(boolean radio, List<Channel> added) {
        return added.size() == 1 ? I18n.f("Added %s", added.get(0).name)
                : I18n.f(radio ? "Added %d stations" : "Added %d channels", added.size());
    }

    private void removeCustom(Channel c) {
        customs.remove(c);
        toast(I18n.f("Removed %s", c.name));
        int sel = channelList.getSelectedItemPosition();
        reopenCurrentGroup();
        if (sel >= 0) channelList.setSelection(Math.min(sel, channelAdapter.getCount() - 1));
        channelList.requestFocus();
    }

    // Both startup and Settings use the same update confirmation.
    private FrameLayout updatePopup;
    private ScrollView updateNotesScroll;
    private TextView updateNotesTitle, updateNotes;
    private TextView updatePopupText, updateInstallButton, updateLaterButton;

    private void buildUpdatePopup() {
        updatePopup = new FrameLayout(this);
        updatePopup.setBackgroundColor(0x99000000);
        updatePopup.setVisibility(View.GONE);
        LinearLayout card = dialogCard();
        TextView title = text(20, TEXT, true);
        title.setText(I18n.t("Update available"));
        card.addView(title);
        updatePopupText = text(14, MUTED, false);
        updatePopupText.setPadding(0, dp(8), 0, dp(18));
        card.addView(updatePopupText);
        updateNotesTitle = text(15, ACCENT, true);
        updateNotesTitle.setText(I18n.t("Release notes"));
        card.addView(updateNotesTitle);
        updateNotesScroll = new ScrollView(this);
        updateNotesScroll.setFocusable(false);
        updateNotesScroll.setScrollbarFadingEnabled(false);
        updateNotes = text(15, TEXT, false);
        updateNotes.setLineSpacing(dp(3), 1f);
        updateNotes.setPadding(0, dp(6), dp(14), dp(6));
        updateNotesScroll.addView(updateNotes, new ScrollView.LayoutParams(MATCH, WRAP));
        // Only the notes shrink when the card reaches the available screen height.
        LinearLayout.LayoutParams notesParams = new LinearLayout.LayoutParams(MATCH, WRAP, 1f);
        notesParams.bottomMargin = dp(16);
        card.addView(updateNotesScroll, notesParams);
        updateNotesScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            boolean scrollable = updateNotes.getHeight() > b - t;
            updateNotesTitle.setText(I18n.t("Release notes"));
            if (scrollable) updateNotesTitle.append("   ▲ ▼");
        });
        TextView[] buttons = dialogButtons(card, I18n.t("Install now"), I18n.t("Later"), true);
        updateInstallButton = buttons[0];
        updateLaterButton = buttons[1];
        updateInstallButton.setOnClickListener(v -> {
            hideUpdatePopup();
            downloadAndInstall();
        });
        updateLaterButton.setOnClickListener(v -> hideUpdatePopup());
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER);
        bounds.setMargins(dp(24), dp(24), dp(24), dp(24));
        updatePopup.addView(card, bounds);
        root.addView(updatePopup, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean updatePopupShowing() {
        return updatePopup != null && updatePopup.getVisibility() == View.VISIBLE;
    }

    private View focusBeforePopup;

    private void showUpdatePopup() {
        if (updateRelease == null || updatePopupShowing()) return;
        updateOffered = true;
        boolean hasNotes = !updateRelease.notes.isEmpty();
        updatePopupText.setText(I18n.f("WorldTV %s is ready to install. You have %s.",
                updateRelease.version, installedVersion()));
        View card = updatePopup.getChildAt(0);
        card.getLayoutParams().width = Math.min(dp(hasNotes ? 600 : 460), root.getWidth() - dp(48));
        updateNotesTitle.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        updateNotesScroll.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        updateNotes.setText(updateRelease.notes);
        updateNotesScroll.scrollTo(0, 0);
        focusBeforePopup = getCurrentFocus();
        updatePopup.setVisibility(View.VISIBLE);
        updateInstallButton.requestFocus();
    }

    private void hideUpdatePopup() {
        updatePopup.setVisibility(View.GONE);
        if (focusBeforePopup != null && focusBeforePopup.isShown()) focusBeforePopup.requestFocus();
        else focusLeft();
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerInstallReceiver() {
        installReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !ACTION_INSTALL_STATUS.equals(intent.getAction())) return;
                int sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
                if (activeInstallSessionId != -1 && sessionId != activeInstallSessionId) return;
                int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (confirm != null) {
                        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(confirm);
                    }
                } else if (status != PackageInstaller.STATUS_SUCCESS) {
                    activeInstallSessionId = -1;
                    updateState = UPDATE_INSTALL_FAILED;
                    refreshSettingsRows();
                    String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                    toast(I18n.t("Couldn't install the update") + (msg != null && !msg.isEmpty() ? ": " + msg : ""));
                } else {
                    activeInstallSessionId = -1;
                }
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_INSTALL_STATUS);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(installReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(installReceiver, filter);
        }
    }

    private void downloadAndInstall() {
        if (updateRelease == null || !UpdateRelease.isAllowedUpdateUrl(updateRelease.apk)) {
            updateState = UPDATE_INSTALL_FAILED;
            toast(I18n.t("Couldn't install the update"));
            refreshSettingsRows();
            return;
        }
        final String url = updateRelease.apk;
        updateState = UPDATE_DOWNLOADING;
        busy.start("update", I18n.t("Downloading the update…"));
        refreshSettingsRows();
        runBg(() -> {
            File apk = new File(getCacheDir(), "update.apk");
            boolean ok = Util.succeeds(() -> {
                Http.downloadHttps(url, apk, 80L * 1024 * 1024);
                verifyUpdateApk(apk);
                installApk(apk);
            });
            //noinspection ResultOfMethodCallIgnored
            apk.delete();
            postUi(() -> {
                busy.done("update");
                if (ok) {
                    updateState = UPDATE_AVAILABLE; // still offered if the install is cancelled
                } else {
                    updateState = UPDATE_INSTALL_FAILED;
                    toast(I18n.t("Couldn't install the update"));
                }
                refreshSettingsRows();
            });
        });
    }

    /** Verifies the downloaded APK has the same applicationId and signing certificate as the running app. */
    @SuppressWarnings("deprecation")
    private void verifyUpdateApk(File apk) throws IOException {
        PackageManager pm = getPackageManager();
        int sigFlag = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), sigFlag);
        if (archive == null || !getPackageName().equals(archive.packageName)) {
            throw new IOException("APK package mismatch");
        }
        PackageInfo installed;
        try {
            installed = pm.getPackageInfo(getPackageName(), sigFlag);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Current package info unavailable", e);
        }
        android.content.pm.Signature[] archSigs = extractSignatures(archive);
        android.content.pm.Signature[] instSigs = extractSignatures(installed);
        if (archSigs == null || instSigs == null || archSigs.length == 0 || instSigs.length == 0) {
            throw new IOException("APK signature missing");
        }
        boolean matched = false;
        for (android.content.pm.Signature a : archSigs) {
            for (android.content.pm.Signature b : instSigs) {
                if (a != null && a.equals(b)) {
                    matched = true;
                    break;
                }
            }
            if (matched) break;
        }
        if (!matched) throw new IOException("APK signature mismatch");
    }

    @SuppressWarnings("deprecation")
    private static android.content.pm.Signature[] extractSignatures(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            return info.signingInfo.hasMultipleSigners()
                    ? info.signingInfo.getApkContentsSigners()
                    : info.signingInfo.getSigningCertificateHistory();
        }
        return info.signatures;
    }

    /** Hands the APK to Android's installer off the UI thread; Android asks the viewer to confirm. */
    private void installApk(File apk) throws IOException {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(getPackageName());
        int id = pi.createSession(params);
        activeInstallSessionId = id;
        PackageInstaller.Session session;
        try {
            session = pi.openSession(id);
        } catch (IOException | RuntimeException e) {
            activeInstallSessionId = -1;
            pi.abandonSession(id);
            throw e;
        }
        try {
            try (OutputStream out = session.openWrite("WorldTV.apk", 0, apk.length());
                 InputStream in = new FileInputStream(apk)) {
                Util.copy(in, out, apk.length());
                session.fsync(out);
            }
            Intent status = new Intent(ACTION_INSTALL_STATUS).setPackage(getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(this, id, status, flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            activeInstallSessionId = -1;
            session.abandon();
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        } finally {
            session.close();
        }
    }

    private static final String[][] SETTINGS_ICONS = {
            {"Language", "🌐"}, {"Start-up", "🚀"}, {"Browsing", "🔎"}, {"Playback", "▶️"},
            {"Sync & data", "💾"}, {"About & updates", "ℹ️"}};

    /** Starts a Settings section: an entry in the list on the left and a page of rows on the right. */
    private void header(String label) {
        String icon = "•";
        for (String[] i : SETTINGS_ICONS) if (i[0].equals(label)) icon = i[1];
        settingsModel.section(icon, I18n.t(label));
        final int index = settingsSections.size();
        TextView item = text(MENU_TEXT_SP, TEXT, true);
        item.setText(icon + "  " + I18n.t(label));
        marquee(item, false);
        item.setPadding(dp(16), dp(11), dp(16), dp(11));
        item.setFocusable(true);
        item.setClickable(true);
        item.setOnFocusChangeListener((v, has) -> {
            if (has) selectSettingsSection(index);
            styleSettingsNav();
        });
        item.setOnClickListener(v -> focusSettingsRow(settingsFocusIndex));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        settingsNav.addView(item, lp);
        settingsNavItems.add(item);

        settingsSection = vbox();
        TextView t = text(24, ACCENT, true);
        t.setText(I18n.t(label));
        t.setPadding(dp(4), 0, 0, dp(12));
        settingsSection.addView(t);
        settingsSection.setVisibility(View.GONE);
        settingsRows.addView(settingsSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        settingsSections.add(settingsSection);
    }

    /** A small heading inside a long Settings section. */
    private void subheader(String label) {
        settingsModel.heading(I18n.t(label));
        TextView t = text(12, MUTED, true);
        t.setText(I18n.upper(label));
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(6), settingsSection.getChildCount() > 1 ? dp(14) : dp(2), 0, dp(6));
        settingsSection.addView(t);
    }

    /** A card to read: titles, each with its text. It takes the highlight, so that a long one can be scrolled to. */
    private void notes(String... titlesAndTexts) {
        LinearLayout card = vbox();
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        card.setBackground(settingBackground());
        card.setFocusable(true);
        List<String[]> notes = new ArrayList<>();
        for (int i = 0; i < titlesAndTexts.length; i += 2) {
            String[] note = {I18n.t(titlesAndTexts[i]), I18n.t(titlesAndTexts[i + 1])};
            notes.add(note);
            TextView title = text(14, TEXT, true), about = text(12, MUTED, false);
            title.setText(note[0]);
            title.setPadding(0, i == 0 ? 0 : dp(9), 0, dp(1));
            about.setText(note[1]);
            about.setLineSpacing(dp(1), 1);
            card.addView(title);
            card.addView(about);
        }
        card.setOnKeyListener((v, code, ev) -> code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        settingsSection.addView(card, lp);
        settingsFocusRows.add(card);
        settingsModel.notes(notes);
    }

    /** How the row with the highlight looks, in every list. */
    private GradientDrawable highlight() {
        return round(0x403B82F6, ACCENT, dp(3));
    }

    /** The background of a row that can be chosen, in Settings, Stats and the options: lit up while highlighted. */
    private StateListDrawable settingBackground() {
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, highlight());
        bg.addState(new int[]{}, round(PANEL, 0, 0));
        return bg;
    }

    private void selectSettingsSection(int index) {
        if (index < 0 || index >= settingsSections.size()) return;
        if (index != settingsSectionIndex || settingsSections.get(index).getVisibility() != View.VISIBLE) {
            settingsPositions.put(settingsSectionIndex, settingsFocusIndex);
            settingsFocusIndex = settingsPositions.getOrDefault(index, 0);
            settingsScroll.scrollTo(0, 0);
        }
        settingsSectionIndex = index;
        for (int i = 0; i < settingsSections.size(); i++) {
            settingsSections.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        styleSettingsNav();
    }

    /** The chosen section: filled while the list has focus, outlined while you're in its settings. */
    private void styleSettingsNav() {
        for (int i = 0; i < settingsNavItems.size(); i++) {
            TextView t = settingsNavItems.get(i);
            boolean sel = i == settingsSectionIndex, focused = t.isFocused();
            t.setBackground(round(focused ? ACCENT : sel ? 0x403B82F6 : 0x00000000, sel && !focused ? ACCENT : 0, dp(2)));
            t.setTextColor(focused ? Color.WHITE : sel ? ACCENT : TEXT);
        }
    }

    /** The rows of the section that is showing. */
    private List<View> sectionRows() {
        List<View> out = new ArrayList<>();
        if (settingsSections.isEmpty()) return out;
        LinearLayout section = settingsSections.get(settingsSectionIndex);
        for (View row : settingsFocusRows) if (row.getParent() == section) out.add(row);
        return out;
    }

    private void focusSettingsRow(int index) {
        List<View> rows = sectionRows();
        if (rows.isEmpty()) return;
        settingsFocusIndex = Math.max(0, Math.min(index, rows.size() - 1));
        rows.get(settingsFocusIndex).requestFocus();
        styleSettingsNav();
    }

    private void focusSettingsNav() {
        if (settingsNavItems.isEmpty()) return;
        settingsNavItems.get(settingsSectionIndex).requestFocus();
    }

    private LinearLayout settingRow(TextView[] out) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        row.setBackground(settingBackground());
        row.setFocusable(true);
        LinearLayout texts = vbox();
        TextView name = marquee(text(16, TEXT, true), false);
        TextView desc = text(12, MUTED, false);
        marqueeRows.put(row, true);
        texts.addView(name);
        texts.addView(desc);
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView value = text(15, ACCENT, true);
        value.setPadding(dp(12), 0, 0, 0);
        row.addView(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        settingsSection.addView(row, lp);
        settingsFocusRows.add(row);
        out[0] = name;
        out[1] = desc;
        out[2] = value;
        return row;
    }

    /** Moves Settings focus explicitly by ±1 row and keeps it centered inside the ScrollView. */
    private void moveSettingsFocus(int delta) {
        List<View> rows = sectionRows();
        if (rows.isEmpty()) return;
        View cur = getCurrentFocus();
        int idx = rows.indexOf(cur);
        if (idx < 0) idx = Math.max(0, Math.min(settingsFocusIndex, rows.size() - 1));
        int next = Math.max(0, Math.min(rows.size() - 1, idx + delta));
        settingsFocusIndex = next;
        View target = rows.get(next);
        target.requestFocus();
        if (next == 0) {
            settingsScroll.smoothScrollTo(0, 0);
        } else if (next == rows.size() - 1) {
            settingsScroll.smoothScrollTo(0, settingsScroll.getChildAt(0).getHeight());
        } else {
            int y = target.getTop();
            for (android.view.ViewParent p = target.getParent(); p instanceof View && p != settingsScroll; p = p.getParent()) {
                y += ((View) p).getTop();
            }
            int vh = settingsScroll.getHeight() - settingsScroll.getPaddingTop() - settingsScroll.getPaddingBottom();
            int desired = Math.max(0, y - (vh - target.getHeight()) / 2);
            settingsScroll.smoothScrollTo(0, desired);
        }
    }

    private static boolean isOk(int code) {
        return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    /**
     * A setting with a fixed set of values. With two (On / Off), OK flips it; with more, OK opens a list of
     * them all, as in Rewind. ← and → never change anything.
     */
    private void choice(String key, String title, String desc, String[] values, String[] labels, String def,
                        Runnable onChange) {
        TextView[] t = new TextView[3];
        LinearLayout row = settingRow(t);
        t[0].setText(I18n.t(title));
        java.util.function.Supplier<String> about = () -> I18n.t(key.equals("startMode") && startsWhereLeft()
                ? "The same list, channel, full screen and multi-view as when you left" : desc);
        boolean list = values.length > 2;
        Runnable refresh = () -> {
            t[1].setText(about.get());
            int i = Arrays.asList(values).indexOf(setting(key, def));
            String label = I18n.t(labels[Math.max(i, 0)]);
            t[2].setText(list ? label + "  ›" : label);
        };
        refresh.run();
        settingsRefreshers.add(refresh);
        java.util.function.Consumer<String> set = val -> {
            prefs.edit().putString("set_" + key, val).apply();
            refresh.run();
            if (onChange != null) onChange.run();
        };
        java.util.function.Supplier<String> now = () -> Arrays.asList(values).contains(setting(key, def)) ? setting(key, def) : def;
        java.util.function.Supplier<List<String[]>> items = () -> {
            List<String[]> out = new ArrayList<>();
            for (int i = 0; i < values.length; i++) {
                String l = I18n.t(labels[i]);
                out.add(new String[]{values[i], l, l});
            }
            return out;
        };
        settingsModel.row(key, I18n.t(title), about).choices(items, now, set);
        row.setOnKeyListener((v, code, ev) -> {
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) return true; // ← goes back to the sections
            if (!isOk(code)) return false;
            if (ev.getAction() != KeyEvent.ACTION_DOWN || ev.getRepeatCount() > 0) return true;
            if (list) {
                showListPicker(I18n.t(title), items.get(), 0, now.get(), val -> {
                    if (!val.equals(now.get())) set.accept(val);
                }, row);
            } else {
                set.accept(values[values.length - 1 - Math.max(Arrays.asList(values).indexOf(setting(key, def)), 0)]);
            }
            return true;
        });
    }

    /** A button-like row: OK runs the action. */
    private SettingsModel.Row action(String title, java.util.function.Supplier<String> desc, java.util.function.Supplier<String> value,
                        Runnable run, Runnable onLeave) {
        TextView[] t = new TextView[3];
        LinearLayout row = settingRow(t);
        t[0].setText(I18n.t(title));
        Runnable refresh = () -> {
            t[1].setText(desc.get());
            t[2].setText(value.get());
        };
        refresh.run();
        settingsRefreshers.add(refresh);
        row.setOnFocusChangeListener((v, has) -> {
            if (!has) {
                onLeave.run();
                refresh.run();
            }
        });
        row.setOnKeyListener((v, code, ev) -> {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            if (!isOk(code)) return false;
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                run.run();
                refresh.run();
            }
            return true;
        });
        actionRow = row;
        return settingsModel.action(title, I18n.t(title), desc, value, run);
    }

    /** The row the last call to action() made. */
    private View actionRow;

    /** A row that clears something after a second press. */
    private void clearAction(String title, java.util.function.Supplier<String> desc, java.util.function.Supplier<Boolean> available, Runnable clear) {
        final int[] presses = {0};
        action(title, desc, () -> presses[0] == 1 ? I18n.t("Press OK again") : available.get() ? I18n.t("Clear") : "", () -> {
            if (!available.get() || ++presses[0] < 2) return;
            presses[0] = 0;
            clear.run();
        }, () -> presses[0] = 0).clears(available, () -> {
            clear.run();
            refreshSettingsRows();
        });
    }

    /** A full-page list to choose one value from: Settings rows with several choices, the browse language. */
    private FrameLayout listPickerOverlay;
    private TextView listPickerTitle, listPickerHint;
    private LinearLayout listPickerPanel;
    /** Leading rows that aren't in alphabetical order (Any, All countries…): ← → letter jumps skip them. */
    private int listPickerFixed;
    private String listPickerCurrent;
    private java.util.function.Consumer<String> listPickerPick;
    /** Hold OK on a row, when the list offers it (set just before showing the list). */
    private java.util.function.Consumer<String> listPickerLongPick;
    /** A line above the rows, instead of the key hints (set just before showing the list). */
    private String listPickerNote;
    /** Start on the current row without marking it ✓ (set just before showing the list): the stream question. */
    private boolean listPickerUnmarked;
    /** Runs when the list closes, by choice or BACK (set just after showing it). */
    private Runnable listPickerOnHide;
    /** Goes up each time a list opens, so slow work can tell whether its list is still the one showing. */
    private int listPickerSerial;
    private View listPickerReturn;
    private ListView listPickerList;
    private final List<String[]> listPickerItems = new ArrayList<>();
    private BaseAdapter listPickerAdapter;

    private void buildListPicker() {
        listPickerOverlay = new FrameLayout(this);
        listPickerOverlay.setBackgroundColor(BG);
        listPickerOverlay.setVisibility(View.GONE);
        LinearLayout col = vbox();
        listPickerPanel = col;
        listPickerTitle = marquee(text(24, TEXT, true), false);
        col.addView(listPickerTitle);
        listPickerHint = text(14, MUTED, false);
        listPickerHint.setPadding(0, dp(4), 0, dp(14));
        col.addView(listPickerHint);

        listPickerList = new ListView(this);
        listPickerList.setDivider(new ColorDrawable(Color.TRANSPARENT));
        listPickerList.setDividerHeight(dp(4));
        listPickerList.setSelector(highlight());
        listPickerList.setDrawSelectorOnTop(true);
        listPickerList.setVerticalScrollBarEnabled(false);
        listPickerList.setVerticalFadingEdgeEnabled(true);
        listPickerList.setFadingEdgeLength(dp(40));
        listPickerList.setClipToPadding(true);
        listPickerList.setPadding(0, dp(4), 0, dp(28));
        listPickerAdapter = new BaseAdapter() {
            @Override public int getCount() { return listPickerItems.size(); }
            @Override public Object getItem(int i) { return listPickerItems.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                LinearLayout row;
                TextView label, check;
                if (convert == null) {
                    row = new LinearLayout(MainActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(14), dp(10), dp(14), dp(10));
                    row.setBackground(round(PANEL, 0, 0));
                    label = text(16, TEXT, true);
                    marquee(label, false);
                    check = text(16, ACCENT, true);
                    check.setPadding(dp(12), 0, 0, 0);
                    row.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
                    row.addView(check);
                    row.setTag(new TextView[]{label, check});
                } else {
                    row = (LinearLayout) convert;
                    TextView[] views = (TextView[]) row.getTag();
                    label = views[0];
                    check = views[1];
                }
                String[] item = listPickerItems.get(pos);
                label.setText(item[1]);
                boolean active = item[0].equals(listPickerCurrent);
                check.setText(active ? "✓" : "");
                return row;
            }
        };
        listPickerList.setAdapter(listPickerAdapter);
        listPickerList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= listPickerItems.size()) return;
            java.util.function.Consumer<String> pick = listPickerPick;
            String val = listPickerItems.get(position)[0];
            // Settings rows show the new value at once; elsewhere they are read again when Settings opens, and
            // the companion website hears of every setting from the preferences themselves.
            boolean fromSettings = settingsShowing();
            hideListPicker();
            if (pick != null) pick.accept(val);
            if (fromSettings) refreshSettingsRows();
        });
        listPickerList.setOnItemLongClickListener((parent, view, position, id) -> {
            java.util.function.Consumer<String> hold = listPickerLongPick;
            if (hold == null || position < 0 || position >= listPickerItems.size()) return false;
            String val = listPickerItems.get(position)[0];
            hideListPicker();
            hold.accept(val);
            return true;
        });
        col.addView(listPickerList, new LinearLayout.LayoutParams(MATCH, 0, 1));
        listPickerOverlay.addView(col);
        root.addView(listPickerOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    /** Focus the active filter without adding a check mark beside it. */
    private void showFilterPicker(String title, List<String[]> items, int fixed, String current,
                                  java.util.function.Consumer<String> pick, View returnTo) {
        listPickerUnmarked = true;
        showListPicker(title, items, fixed, current, pick, returnTo);
    }

    private boolean listPickerShowing() {
        return listPickerOverlay != null && listPickerOverlay.getVisibility() == View.VISIBLE;
    }

    /**
     * Opens the list selector.
     *
     * @param items {value, label, name used for ← → letter jumps}
     * @param fixed leading items outside the alphabetical order
     * @param returnTo focused again when the list closes
     */
    private void showListPicker(String title, List<String[]> items, int fixed, String current,
                                java.util.function.Consumer<String> pick, View returnTo) {
        listPickerTitle.setText(title);
        boolean letters = items.size() - fixed > 12;
        listPickerHint.setText(KeyHints.row(letters ? I18n.t("◀ ▶ / hold ▲ ▼  jump by letter") : null,
                I18n.t("OK  select  ·  BACK  cancel"),
                listPickerLongPick != null ? I18n.t("Hold OK  ·  remove") : null));
        if (listPickerNote != null) listPickerHint.setText(listPickerNote);
        listPickerNote = null;
        guidePicker = null;
        listPickerSerial++;
        listPickerItems.clear();
        listPickerItems.addAll(items);
        listPickerFixed = letters ? fixed : -1;
        listPickerCurrent = listPickerUnmarked ? null : current;
        listPickerUnmarked = false;
        listPickerPick = pick;
        listPickerReturn = returnTo;
        // A few choices show as a pop-up over the screen; a long list gets the whole page.
        boolean popup = items.size() <= 8 && !(guideShowing() && checkingGuides);
        listPickerOverlay.setBackgroundColor(popup ? 0xB3000000 : BG);
        listPickerPanel.setBackground(popup ? round(BG, 0x553B82F6, dp(1)) : null);
        listPickerPanel.setPadding(popup ? dp(24) : 0, popup ? dp(22) : dp(28), popup ? dp(24) : 0, popup ? dp(6) : 0);
        listPickerPanel.setLayoutParams(new FrameLayout.LayoutParams(dp(620), popup ? WRAP : MATCH,
                popup ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL));
        listPickerList.setLayoutParams(new LinearLayout.LayoutParams(MATCH, popup ? WRAP : 0, popup ? 0 : 1));
        listPickerAdapter.notifyDataSetChanged();
        int sel = 0;
        for (int i = 0; i < items.size(); i++) if (items.get(i)[0].equals(current)) sel = i;
        listPickerOverlay.setVisibility(View.VISIBLE);
        listPickerOverlay.bringToFront(); // also opens from the channel pop-up, over full screen
        if (syncOverlay != null) syncOverlay.bringToFront();
        listPickerList.setSelectionFromTop(sel, dp(120));
        listPickerList.requestFocus();
    }

    private void hideListPicker() {
        listPickerOverlay.setVisibility(View.GONE);
        guidePicker = null;
        listPickerPick = null;
        listPickerLongPick = null;
        if (listPickerReturn != null) listPickerReturn.requestFocus();
        listPickerReturn = null;
        Runnable onHide = listPickerOnHide;
        listPickerOnHide = null;
        if (onHide != null) onHide.run();
    }

    /** ← / → inside a list of choices: the start of the previous or next letter. */
    private void listPickerJumpLetter(int dir) {
        if (listPickerFixed < 0) return;
        LetterJump.Index l = listPickerLetters();
        jumpToLetter(listPickerList, l, l.step(Math.max(0, listPickerList.getSelectedItemPosition()), dir));
    }

    private LetterJump.Index listPickerLetters() {
        return letterIndex(listPickerList, listPickerItems.size(), listPickerFixed, i -> listPickerItems.get(i)[2]);
    }

    // ------------------------------------------------------------------ holding ▲ ▼ jumps by letter

    private final LetterJump letterHold = new LetterJump();
    /** Each list's letters, read on its first jump and dropped when its rows change. */
    private final Map<ListView, LetterJump.Index> letterIndexes = new HashMap<>();
    private TextView letterBadge;
    private final Runnable hideLetterBadge = () -> letterBadge.setVisibility(View.GONE);

    private LetterJump.Index letterIndex(ListView list, int n, int floor, IntFunction<String> name) {
        LetterJump.Index l = letterIndexes.get(list);
        if (l != null && l.size() == n) return l;
        if (!letterIndexes.containsKey(list)) {
            android.database.DataSetObserver changed = new android.database.DataSetObserver() {
                @Override public void onChanged() { letterIndexes.put(list, null); }
                @Override public void onInvalidated() { letterIndexes.put(list, null); }
            };
            list.getAdapter().registerDataSetObserver(changed);
        }
        l = new LetterJump.Index(n, floor, name);
        letterIndexes.put(list, l);
        return l;
    }

    /** ▲ or ▼ in a list of folders above channels: see {@link #holdLetterKey(KeyEvent, ListView, java.util.function.Supplier, int)}. */
    private boolean holdLetterKey(KeyEvent e, ListView list, List<Group> folders, List<Channel> channels) {
        int floor = folders.size(), n = floor + channels.size();
        boolean letters = list != channelList || channelListJumpsByLetter();
        return holdLetterKey(e, list, !letters ? null : () -> letterIndex(list, n, floor,
                i -> i >= floor && i - floor < channels.size() ? channels.get(i - floor).name : null), n);
    }

    /** Popular worldwide is a ranking, most listened to first: there a held key moves row by row (owner). */
    private boolean channelListJumpsByLetter() {
        return !popularList();
    }

    /**
     * ▲ or ▼ in a list: once held for a moment, a letter at a time in A–Z order (see {@link LetterJump}). A held
     * key stops at the ends of the list instead of leaving it. True when handled here, false when the list moves
     * a row itself. The letters are only read when the first jump comes; without them (null) a held key only
     * moves rows.
     */
    private boolean holdLetterKey(KeyEvent e, ListView list, java.util.function.Supplier<LetterJump.Index> letters, int n) {
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN || (k != KeyEvent.KEYCODE_DPAD_UP && k != KeyEvent.KEYCODE_DPAD_DOWN)) return false;
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1, at = list.getSelectedItemPosition();
        // A held key stays in the list: it never runs on into the filters above it.
        boolean end = dir < 0 ? at <= 0 : at >= n - 1;
        int act = letters == null ? LetterJump.MOVE : letterHold.key(e.getDownTime(), e.getEventTime(), e.getRepeatCount());
        if (act == LetterJump.MOVE) return e.getRepeatCount() > 0 && end;
        if (act == LetterJump.STEP) {
            LetterJump.Index l = letters.get();
            jumpToLetter(list, l, l.step(at, dir));
        }
        return true;
    }

    /** Moves a list's highlight to a row a letter jump reached and shows its letter big over the list for a moment. */
    private void jumpToLetter(ListView list, LetterJump.Index l, int row) {
        if (row < 0) return;
        // A few rows down from the top, on a row's edge (the Guide shows only whole rows).
        View first = list.getChildAt(0);
        int step = first != null ? first.getHeight() + list.getDividerHeight() : 0, top = Math.min(dp(120), list.getHeight() / 3);
        list.setSelectionFromTop(row, step > 0 ? top / step * step : top);
        char c = l.letter(row);
        if (c == LetterJump.NONE) return; // a folder at the top
        if (letterBadge == null) {
            letterBadge = text(44, Color.WHITE, true);
            letterBadge.setGravity(Gravity.CENTER);
            letterBadge.setBackground(round(ACCENT, 0, 0));
            letterBadge.setVisibility(View.GONE);
            root.addView(letterBadge, new FrameLayout.LayoutParams(dp(76), dp(64)));
        }
        letterBadge.setText(String.valueOf(c));
        int[] at = new int[2], origin = new int[2];
        list.getLocationInWindow(at);
        root.getLocationInWindow(origin);
        letterBadge.setTranslationX(at[0] - origin[0] + (list.getWidth() - dp(76)) / 2f);
        letterBadge.setTranslationY(at[1] - origin[1] + (list.getHeight() - dp(64)) / 2f);
        letterBadge.setVisibility(View.VISIBLE);
        letterBadge.bringToFront();
        root.removeCallbacks(hideLetterBadge);
        root.postDelayed(hideLetterBadge, 800);
    }

    // ------------------------------------------------------------------ companion website

    private void buildBackupOverlay() {
        backupOverlay = new FrameLayout(this);
        backupOverlay.setBackgroundColor(BG);
        backupOverlay.setVisibility(View.GONE);

        LinearLayout col = vbox();
        col.setPadding(0, dp(36), 0, dp(28));

        TextView title = text(24, TEXT, true);
        title.setText("🌐  " + I18n.t("Companion website"));
        col.addView(title);
        TextView sub = text(14, MUTED, false);
        sub.setText(I18n.t("Change settings, add channels, back up and more with a phone or computer"));
        sub.setPadding(0, dp(4), 0, dp(20));
        col.addView(sub);

        LinearLayout card1 = vbox();
        card1.setBackground(round(PANEL, 0, 0));
        card1.setPadding(dp(18), dp(14), dp(18), dp(16));
        TextView h1 = text(15, TEXT, true);
        h1.setText(I18n.t("From a phone or computer on your home network"));
        card1.addView(h1);
        TextView d1 = text(13, MUTED, false);
        d1.setText(I18n.t("Open this address in a web browser. It works whenever WorldTV is open on this TV:"));
        d1.setPadding(0, dp(4), 0, dp(10));
        card1.addView(d1);
        backupUrlText = text(20, ACCENT, true);
        card1.addView(backupUrlText);
        LinearLayout.LayoutParams c1lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        c1lp.bottomMargin = dp(16);
        col.addView(card1, c1lp);

        backupCloseButton = modeButton(I18n.t("Close"));
        backupCloseButton.setPadding(dp(28), dp(10), dp(28), dp(10));
        backupCloseButton.setOnClickListener(v -> hideBackup());
        col.addView(backupCloseButton, new LinearLayout.LayoutParams(WRAP, WRAP));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL);
        backupOverlay.addView(col, lp);
        root.addView(backupOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean backupShowing() {
        return backupOverlay != null && backupOverlay.getVisibility() == View.VISIBLE;
    }

    /** Runs while WorldTV is on screen, so another TV on the home network can find this one. */
    @SuppressLint("ResourceType") // the launcher icon, read as a file
    private void startBackupServer() {
        if (backupServer == null) {
            backupServer = new BackupServer(prefs, backupRestore, syncHost, () -> postUi(() -> {
                toast(I18n.t("Backup restored"));
                hideBackup();
                recreate();
            }));
            backupServer.site = site;
            backupServer.icon = () -> getResources().openRawResource(R.mipmap.ic_launcher);
        }
        if (backupServer.running()) return;
        try {
            backupServer.start();
        } catch (IOException e) { // tried again when the companion website is opened
            Diagnostics.log("The companion website couldn't start: " + e);
        }
    }

    private void showBackup() {
        stats.save();
        startBackupServer();
        String ip = BackupServer.localIp();
        if (ip == null) {
            backupUrlText.setText(I18n.t("Not connected to a network"));
        } else if (!backupServer.running()) {
            backupUrlText.setText(I18n.t("Couldn't start local backup server"));
        } else {
            backupUrlText.setText("http://" + ip + ":" + backupServer.port() + BackupServer.PAGE);
        }
        backupOverlay.setVisibility(View.VISIBLE);
        backupCloseButton.requestFocus();
    }

    private void hideBackup() {
        if (!backupShowing()) return;
        backupOverlay.setVisibility(View.GONE);
        if (settingsShowing()) focusSettingsRow(settingsFocusIndex);
    }

    // ------------------------------------------------------------------ sync with another TV

    /** The call that is waiting for the other TV's answer. */
    private TvSync.Call syncCall;

    /** The name given to this TV in its own settings, or its model. */
    private String deviceName() {
        String name = Build.VERSION.SDK_INT >= 25
                ? android.provider.Settings.Global.getString(getContentResolver(), android.provider.Settings.Global.DEVICE_NAME) : null;
        return TvSync.cleanName(name, TvSync.cleanName(Build.MODEL, "WorldTV"));
    }

    /** Settings → Sync with another TV: looks for TVs, then offers to copy either way. */
    private void showSync(View row) {
        List<String[]> items = new ArrayList<>();
        items.add(cancelItem());
        listPickerNote = I18n.t("Looking for other TVs…");
        showListPicker("📺  " + I18n.t("Sync with another TV"), items, 0, "", val -> { }, row);
        final int serial = listPickerSerial;
        runBg(() -> {
            List<TvSync.Peer> found = syncHost.findTvs();
            boolean online = BackupServer.localIp() != null;
            postUi(() -> {
                if (!listPickerShowing() || serial != listPickerSerial) return; // closed in the meantime
                showSyncPeers(found, online, row);
            });
        });
    }

    private void showSyncPeers(List<TvSync.Peer> found, boolean online, View row) {
        List<String[]> items = new ArrayList<>();
        for (int i = 0; i < found.size(); i++) {
            TvSync.Peer p = found.get(i);
            items.add(new String[]{String.valueOf(i), "📺  " + p.name
                    + (p.model.isEmpty() || p.model.equals(p.name) ? "" : Channel.KINDS + p.model)
                    + Channel.KINDS + "📁 " + p.groups + Channel.KINDS + p.ip, ""});
        }
        items.add(new String[]{"again", "🔄  " + I18n.t("Scan again"), ""});
        listPickerNote = found.isEmpty()
                ? I18n.t(online ? "No other TVs found" : "Not connected to a network") + "\n"
                        + I18n.t("Open WorldTV on the other TV on your home network.")
                : null;
        showListPicker("📺  " + I18n.t("Sync with another TV"), items, 0, "", val -> {
            if (val.equals("again")) showSync(row);
            else showSyncDirections(found.get(Integer.parseInt(val)), row);
        }, row);
    }

    private void showSyncDirections(TvSync.Peer peer, View row) {
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"copy", "📥  " + I18n.f("Copy from %s to this TV", peer.name), ""});
        items.add(new String[]{"send", "📤  " + I18n.f("Send this TV's setup to %s", peer.name), ""});
        items.add(cancelItem());
        listPickerNote = I18n.t("The TV that receives it gets the other one's settings, groups, own channels, Recent and stats in place of its own.");
        showListPicker("📺  " + peer.name, items, 0, "", val -> {
            if (!val.equals("cancel")) startSync(peer, val.equals("send"), row);
        }, row);
        listPickerList.setSelection(items.size() - 1); // a second quick OK must not start anything
    }

    private void startSync(TvSync.Peer peer, boolean send, View row) {
        if (syncCall != null || (backupServer != null && backupServer.copying())) {
            toast(I18n.f("%s is busy. Try again in a minute.", deviceName()));
            return;
        }
        recordPlayTime();
        stats.save();
        TvSync.Call call = new TvSync.Call();
        syncCall = call;
        List<String[]> items = new ArrayList<>();
        items.add(cancelItem());
        listPickerNote = I18n.t("Choose Allow on that TV.");
        showListPicker(I18n.f("Waiting for %s…", peer.name), items, 0, "", val -> { }, row);
        listPickerOnHide = this::cancelSyncCall;
        String name = deviceName();
        // Its own thread: this can wait most of a minute, and the shared ones load lists and logos.
        new Thread(() -> {
            TvSync.Result result;
            try {
                result = call.send(peer, name, send ? new JSONObject(BackupServer.exportBackup(prefs)) : null);
            } catch (JSONException e) {
                result = TvSync.Result.FAILED;
            }
            final TvSync.Result r = result;
            postUi(() -> {
                if (syncCall != call) return; // cancelled
                syncCall = null;
                hideListPicker();
                if (r == TvSync.Result.DONE && !send) {
                    applySyncedBackup(call.backup, peer.name);
                    return;
                }
                toast(I18n.f(r == TvSync.Result.DONE ? "Synced with %s"
                        : r == TvSync.Result.DECLINED ? "%s declined"
                        : r == TvSync.Result.NO_ANSWER ? "No answer from %s"
                        : r == TvSync.Result.BUSY ? "%s is busy. Try again in a minute."
                        : "Couldn't sync with %s", peer.name));
            });
        }, "wtv-sync").start();
    }

    private void applySyncedBackup(String backup, String from) {
        runBg(() -> {
            boolean ok = false;
            try {
                backupRestore.apply(backup);
                ok = true;
            } catch (Exception ignored) {
            }
            final boolean done = ok;
            postUi(() -> {
                toast(I18n.f(done ? "Synced with %s" : "Couldn't sync with %s", from));
                if (done) recreate();
            });
        });
    }

    private void cancelSyncCall() {
        TvSync.Call call = syncCall;
        syncCall = null;
        if (call != null) runBg(call::cancel);
    }

    private FrameLayout syncOverlay;
    private TextView syncAllowButton, syncDeclineButton;
    private TvSync.Question syncQuestion;
    private View focusBeforeSync;

    /** Settings and My channels, for the companion website. It calls on the server's threads. */
    private final WebSite site = new WebSite();

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener prefsWatch = (p, key) -> {
        if (key == null || key.startsWith("set_") || key.equals("groups") || key.equals("custom") || key.equals("recents")) site.changed();
    };

    private final class WebSite implements BackupServer.Site {
        private final java.util.concurrent.atomic.AtomicLong revision = new java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis());

        void changed() {
            revision.incrementAndGet();
        }

        @Override
        public long revision() {
            return revision.get();
        }

        private <T> T onUi(java.util.concurrent.Callable<T> work) throws IOException {
            java.util.concurrent.FutureTask<T> task = new java.util.concurrent.FutureTask<>(work);
            postUi(task);
            try {
                return task.get(5, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                task.cancel(false);
                throw new IOException(e);
            }
        }

        @Override
        public String stats() throws IOException {
            JSONObject snapshot = onUi(() -> {
                recordPlayTime();
                return stats.summary(year());
            });
            return snapshot.toString();
        }

        @Override
        public String library() throws IOException {
            JSONArray sections = onUi(() -> {
                JSONArray result = new JSONArray();
                int limit = recentLimit();
                for (boolean radio : new boolean[]{false, true}) {
                    String mode = radio ? "Radio" : "TV";
                    if (limit > 0) result.put(collection(mode, "Recent", recents.list(radio, limit)));
                    for (String name : channelGroups.names(radio)) {
                        result.put(collection(mode, "📁 " + name, channelGroups.list(name, radio)));
                    }
                }
                return result;
            });
            return sections.toString();
        }

        private JSONObject collection(String mode, String title, List<Channel> channels) throws org.json.JSONException {
            JSONArray rows = new JSONArray();
            for (Channel c : channels) rows.put(new JSONArray().put(c.name).put(c.meta()));
            return new JSONObject().put("mode", mode).put("title", title).put("rows", rows);
        }

        @Override
        public String settings() throws IOException {
            return onUi(() -> new JSONObject().put("sections", settingsModel.json()).toString());
        }

        @Override
        public boolean set(String id, String value) throws IOException {
            return onUi(() -> settingsModel.set(id, value));
        }

        @Override
        public boolean run(String id) throws IOException {
            return onUi(() -> settingsModel.run(id));
        }

        @Override
        public String channels() throws IOException {
            return onUi(() -> new JSONObject().put("tv", list(false)).put("radio", list(true)).toString());
        }

        /** Never the links: they can be private. */
        private org.json.JSONArray list(boolean radioList) throws org.json.JSONException {
            org.json.JSONArray out = new org.json.JSONArray();
            for (Channel c : customs.list(radioList)) {
                out.put(new JSONObject().put("key", c.key()).put("name", c.name).put("about", c.tags));
            }
            return out;
        }

        @Override
        public int add(boolean radioList, List<Channel> found) throws IOException {
            return onUi(() -> {
                customs.addAll(found);
                toast(addedText(radioList, found));
                customsChanged(radioList);
                return found.size();
            });
        }

        @Override
        public boolean remove(String key) throws IOException {
            return onUi(() -> {
                for (boolean radioList : new boolean[]{false, true}) {
                    for (Channel c : customs.list(radioList)) {
                        if (!c.key().equals(key)) continue;
                        customs.remove(c);
                        customsChanged(radioList);
                        return true;
                    }
                }
                return false;
            });
        }
    }

    /** Shows My channels again after a change made on the website. */
    private void customsChanged(boolean radioList) {
        if (radioList != radioMode || currentGroup == null || currentGroup.type != Group.CUSTOM) return;
        boolean inList = channelList.hasFocus();
        int at = channelList.getSelectedItemPosition();
        reopenCurrentGroup();
        if (inList) channelList.setSelection(Math.min(Math.max(at, 0), channelAdapter.getCount() - 1));
    }

    /** Closes what is in front and shows a Settings row, for something the website starts on the TV. */
    private void freeScreenFor(View row) {
        if (settingsShowing() && row.isShown()) return;
        hideSplitPicker();
        if (listPickerShowing()) hideListPicker();
        if (addCustomShowing()) hideAddCustom();
        if (backupShowing()) hideBackup();
        if (statsShowing()) hideStats();
        if (globeShowing()) hideGlobe();
        guideReturn = false;
        if (guideShowing()) hideGuide();
        if (fullscreen) exitFullscreen();
        if (!settingsShowing()) showSettings();
        selectSettingsSection(settingsSections.indexOf((LinearLayout) row.getParent()));
        row.requestFocus();
    }

    private final BackupServer.SyncHost syncHost = new BackupServer.SyncHost() {
        @Override public String name() { return deviceName(); }

        @Override public String model() { return Build.MODEL; }

        @Override public String version() { return installedVersion(); }

        @Override public List<TvSync.Peer> findTvs() {
            List<String> recent = stringList(statePrefs.getString("syncRecent", null));
            List<TvSync.Peer> found = TvSync.scan(BackupServer.localIp(), recent, BackupServer.DEFAULT_PORT);
            if (!found.isEmpty()) {
                JSONArray addresses = new JSONArray();
                for (TvSync.Peer p : found) addresses.put(p.ip);
                statePrefs.edit().putString("syncRecent", addresses.toString()).apply();
            }
            return found;
        }

        @Override public boolean prepareCopy() throws IOException {
            return site.onUi(() -> {
                if (stopped || syncCall != null || syncQuestionShowing()) return false;
                recordPlayTime();
                stats.save();
                return true;
            });
        }

        @Override public void ask(TvSync.Question q) { postUi(() -> showSyncQuestion(q)); }

        @Override public void dismiss(TvSync.Question q) { postUi(() -> hideSyncQuestion(q)); }
    };

    private boolean syncQuestionShowing() {
        return syncOverlay != null;
    }

    /** Another TV wants this one's setup, or wants to replace it: shown over anything, even full screen. */
    private void showSyncQuestion(TvSync.Question q) {
        if (stopped || q.settled()) {
            q.close();
            return;
        }
        hideSyncQuestion(null);
        syncQuestion = q;
        hideKeyboard();
        focusBeforeSync = getCurrentFocus();
        syncOverlay = new FrameLayout(this);
        syncOverlay.setBackgroundColor(0xB3000000);
        syncOverlay.setClickable(true);
        LinearLayout card = dialogCard();
        TextView title = text(20, TEXT, true);
        title.setText(I18n.f(q.offer ? "Replace this TV's setup with the one from %s?" : "Copy this TV's setup to %s?", q.from));
        card.addView(title);
        TextView detail = text(14, MUTED, false);
        detail.setText(I18n.t(q.offer ? "This TV's settings, groups, own channels, Recent and stats are replaced."
                : "Its settings, groups, own channels, Recent and stats are sent. Nothing changes on this TV."));
        detail.setPadding(0, dp(8), 0, dp(18));
        card.addView(detail);
        // Neither is shown as the main choice: replacing a setup is the other TV's owner's call.
        TextView[] buttons = dialogButtons(card, I18n.t("Allow"), I18n.t("Decline"), false);
        syncAllowButton = buttons[0];
        syncDeclineButton = buttons[1];
        syncAllowButton.setOnClickListener(v -> {
            recordPlayTime();
            stats.save();
            q.settle(true);
            hideSyncQuestion(q);
        });
        syncDeclineButton.setOnClickListener(v -> declineSync());
        syncOverlay.addView(card, new FrameLayout.LayoutParams(dp(560), WRAP, Gravity.CENTER));
        root.addView(syncOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        // Decline has the highlight: someone pressing OK for something else must not replace a setup.
        syncDeclineButton.requestFocus();
    }

    private void declineSync() {
        TvSync.Question q = syncQuestion;
        if (q != null) q.settle(false);
        hideSyncQuestion(q);
    }

    /** Takes the question off the screen (any question when q is null) and ends it if it is still open. */
    private void hideSyncQuestion(TvSync.Question q) {
        if (syncOverlay == null || (q != null && q != syncQuestion)) return;
        syncQuestion.close();
        syncQuestion = null;
        root.removeView(syncOverlay);
        syncOverlay = null;
        if (focusBeforeSync != null && focusBeforeSync.isShown()) focusBeforeSync.requestFocus();
        focusBeforeSync = null;
    }

    // ------------------------------------------------------------------ stats

    private boolean globeFromStats; // the globe was opened from Stats to show the countries you've explored
    private LinearLayout globeFilterRow; // the filters in use, at the top of the globe's card
    private View globeCard;
    // From Stats: the countries you've tuned in to as a list on the left, ↑ ↓ turning the globe.
    private LinearLayout exploredPanel, exploredRows;
    private ScrollView exploredScroll;
    private TextView exploredTitle;
    private List<Map.Entry<String, Long>> explored = Collections.emptyList();
    private int exploredIndex, exploredYear;
    private LinearLayout exploredFilterRow; // TV and radio / TV / Radio, at the top of the list
    private TextView globeKeys;
    private final PressOrHold globeUp = new PressOrHold(); // holding ▲ on the globe goes up to the filters
    /** The countries lit on the globe, by ISO code. */
    private Map<String, Group> globeLit = new HashMap<>();
    /** TV: channels per country with the category and language in use. */
    private final Map<String, Integer> globeCounts = new HashMap<>();
    private FrameLayout statsOverlay;
    private ScrollView statsScroll;
    private LinearLayout statsCol;
    /** The rows on the Stats page that do something with OK, top to bottom. */
    private final List<View> statsActions = new ArrayList<>();
    private boolean statsRecap; // showing the yearly recap instead of the main page
    /** The row last selected, so ↑ ↓ continue from it after scrolling instead of landing on it again. */
    private View lastStatsRow;
    private int statsLeaveDir; // which way the page was going when it scrolled away from lastStatsRow
    private static final int RADIO_COLOR = 0xFFE0A33A;

    private void buildStats() {
        statsOverlay = new FrameLayout(this);
        statsOverlay.setBackgroundColor(BG);
        statsOverlay.setVisibility(View.GONE);
        statsScroll = new ScrollView(this);
        statsScroll.setVerticalScrollBarEnabled(false);
        statsScroll.setVerticalFadingEdgeEnabled(true);
        statsScroll.setFadingEdgeLength(dp(56));
        // Keep the content inside the padding: drawing into it put the edge fade across a row on Fire TV.
        statsScroll.setClipToPadding(true);
        // The page itself holds focus while you scroll; only rows that do something take it.
        statsScroll.setFocusable(true);
        statsScroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        statsScroll.setPadding(0, dp(28), 0, dp(28));
        statsCol = vbox();
        statsScroll.addView(statsCol);
        statsOverlay.addView(statsScroll, new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL));
        root.addView(statsOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean statsShowing() {
        return statsOverlay != null && statsOverlay.getVisibility() == View.VISIBLE;
    }

    /** "2 h 5 min", "12 min", "under a minute". */
    private static String duration(long ms) {
        long min = ms / 60_000;
        if (min < 1) return ms > 0 ? I18n.t("under a minute") : I18n.f("%d min", 0);
        return min >= 60 ? I18n.f("%d h %d min", min / 60, min % 60) : I18n.f("%d min", min);
    }

    private static String days(int n) {
        return n == 1 ? I18n.t("1 day") : I18n.f("%d days", n);
    }

    private void statsHeader(String label) {
        TextView t = text(12, MUTED, true);
        t.setLetterSpacing(0.12f);
        t.setText(I18n.upper(label));
        t.setPadding(dp(4), dp(16), 0, dp(4));
        statsCol.addView(t);
    }

    /** One line of the stats page. With an action, the row can be selected and OK runs it. */
    private View statsRow(CharSequence title, String desc, String value, float share, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        if (action != null) {
            row.setBackground(settingBackground());
            row.setFocusable(true);
            row.setTag(action);
            statsActions.add(row);
        } else {
            row.setBackground(round(PANEL, 0, 0));
        }
        LinearLayout texts = vbox();
        TextView name = marquee(text(15, TEXT, true), action == null);
        name.setText(title);
        texts.addView(name);
        if (action != null) marqueeRows.put(row, true);
        if (desc != null && !desc.isEmpty()) {
            TextView d = marquee(text(12, MUTED, false), action == null);
            d.setText(desc);
            texts.addView(d);
        }
        if (share > 0) {
            // A thin bar showing this entry's share of the top entry's time.
            FrameLayout track = new FrameLayout(this);
            View bar = new View(this);
            bar.setBackground(round(ACCENT, 0, 0));
            track.addView(bar, new FrameLayout.LayoutParams(Math.max(dp(4), Math.round(dp(300) * share)), dp(4)));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, dp(4));
            tlp.topMargin = dp(5);
            texts.addView(track, tlp);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView v = text(15, ACCENT, true);
        v.setPadding(dp(12), 0, 0, 0);
        v.setText(value);
        row.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        statsCol.addView(row, lp);
        return row;
    }

    /** A stacked bar chart (TV below, radio on top) with a label under each bar. */
    private static final class BarChart extends View {
        private final List<long[]> data;
        private final String[] labels;
        private final int highlight;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        BarChart(Context ctx, List<long[]> data, String[] labels, int highlight) {
            super(ctx);
            this.data = data;
            this.labels = labels;
            this.highlight = highlight;
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            float labelH = 22 * d, top = 6 * d, base = h - labelH;
            long max = 1;
            for (long[] v : data) max = Math.max(max, v[0] + v[1]);
            int n = data.size();
            float slot = w / n, bw = Math.min(slot * 0.62f, 26 * d), rad = 3 * d;
            paint.setColor(0x22FFFFFF);
            c.drawRect(0, base, w, base + Math.max(1, d), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(11 * d);
            for (int i = 0; i < n; i++) {
                float cx = slot * i + slot / 2, x0 = cx - bw / 2, x1 = cx + bw / 2;
                long tv = data.get(i)[0], radio = data.get(i)[1];
                float hTv = (base - top) * tv / max, hRadio = (base - top) * radio / max;
                if (tv + radio > 0 && hTv + hRadio < 2 * d) hTv = 2 * d; // a sliver still shows
                if (hTv > 0) {
                    paint.setColor(ACCENT);
                    r.set(x0, base - hTv, x1, base);
                    c.drawRoundRect(r, rad, rad, paint);
                }
                if (hRadio > 0) {
                    paint.setColor(RADIO_COLOR);
                    r.set(x0, base - hTv - hRadio, x1, base - hTv - (hTv > 0 ? 1.5f * d : 0));
                    c.drawRoundRect(r, rad, rad, paint);
                }
                paint.setColor(i == highlight ? TEXT : MUTED);
                c.drawText(labels[i], cx, h - 6 * d, paint);
            }
        }
    }

    private void statsChart(List<long[]> data, String[] labels, int highlight) {
        BarChart chart = new BarChart(this, data, labels, highlight);
        chart.setBackground(round(PANEL, 0, 0));
        chart.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(150));
        statsCol.addView(chart, lp);
        TextView legend = text(12, MUTED, false);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        appendSwatch(sb, ACCENT);
        sb.append(I18n.t("Live TV")).append("      ");
        appendSwatch(sb, RADIO_COLOR);
        sb.append(I18n.t("Radio"));
        legend.setText(sb);
        legend.setPadding(dp(4), dp(6), 0, dp(4));
        statsCol.addView(legend);
    }

    private static void appendSwatch(android.text.SpannableStringBuilder sb, int color) {
        int s = sb.length();
        sb.append("■  ");
        sb.setSpan(new android.text.style.ForegroundColorSpan(color), s, s + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** "70% TV · 30% radio" as a row with a two-colour bar. */
    private void statsSplit(long tv, long radio) {
        long sum = tv + radio;
        if (sum <= 0) return;
        int pTv = Math.round(100f * tv / sum), pRadio = 100 - pTv;
        LinearLayout row = vbox();
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setBackground(round(PANEL, 0, 0));
        LinearLayout line = new LinearLayout(this);
        TextView name = text(15, TEXT, true);
        name.setText(I18n.t("TV and radio"));
        line.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView v = text(15, TEXT, true);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        int s = sb.length();
        sb.append(I18n.t("TV")).append(" ").append(String.valueOf(pTv)).append("%");
        sb.setSpan(new android.text.style.ForegroundColorSpan(ACCENT), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("   ·   ");
        s = sb.length();
        sb.append(I18n.t("Radio")).append(" ").append(String.valueOf(pRadio)).append("%");
        sb.setSpan(new android.text.style.ForegroundColorSpan(RADIO_COLOR), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(sb);
        line.addView(v);
        row.addView(line);
        LinearLayout bar = new LinearLayout(this);
        bar.setClipToOutline(true);
        bar.setBackground(round(0x22FFFFFF, 0, 0));
        View a = new View(this);
        a.setBackgroundColor(ACCENT);
        View b = new View(this);
        b.setBackgroundColor(RADIO_COLOR);
        bar.addView(a, new LinearLayout.LayoutParams(0, MATCH, Math.max(pTv, 0)));
        bar.addView(b, new LinearLayout.LayoutParams(0, MATCH, Math.max(pRadio, 0)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MATCH, dp(8));
        blp.topMargin = dp(8);
        row.addView(bar, blp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        statsCol.addView(row, lp);
    }

    /** "🇺🇸  United States", or "" when the country isn't known. */
    private static String place(String code) {
        return code != null && code.length() == 2 && !code.equals(TvRepository.UNSORTED) ? Util.flag(code) + "  " + I18n.country(code, I18n.countryEnglish(code)) : "";
    }

    /** Where it's from, and which of its streams when there are several. */
    private static String statsPlace(Stats.Entry en, Stats.Stream s, Channel c) {
        String place = place(en.country);
        if (s == null) return place;
        int at = c == null ? -1 : c.groupStream();
        String stream = at < 0 ? s.name : c.streamNumber(at) + Channel.KINDS + c.nameAndQuality(at);
        return place.isEmpty() ? stream : place + Channel.KINDS + stream;
    }

    /** Ranked channel or station rows; OK plays one (and ↑ ↓ in full screen go through the list). */
    private void statsTopList(List<Stats.Play> top) {
        if (top.isEmpty()) {
            statsRow(I18n.t("Nothing yet"), null, "", 0, null);
            return;
        }
        List<Channel> playable = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            Stats.Play p = top.get(i);
            Channel c = statsChannel(p.entry, p.url);
            statsRow((i + 1) + ".  " + p.entry.name, statsPlace(p.entry, p.stream, c), duration(p.ms), (float) p.ms / Math.max(1, top.get(0).ms),
                    playsFromStats(playable, c));
        }
    }

    /**
     * What OK on a Stats row does: plays its channel, with ▲ ▼ moving through the others of its list in full
     * screen. Rows whose channel can no longer be found do nothing.
     */
    private Runnable playsFromStats(List<Channel> playable, Channel c) {
        if (c == null) return null;
        int idx = playable.size();
        playable.add(c);
        return () -> playFromStats(playable, idx);
    }

    /** The channel behind a row, tied to the stream the row is about (if any), so OK plays that one. */
    private Channel statsChannel(Stats.Entry en, String stream) {
        Channel c = statsChannel(en);
        return c == null ? null : c.withStream(stream);
    }

    /**
     * The channel for a stats entry. Entries recorded before Stats kept the channel itself are looked up
     * in the TV list, Recent, your groups and your own channels.
     */
    private Channel statsChannel(Stats.Entry en) {
        Channel c = stats.channel(en);
        if (c != null) return c;
        List<List<Channel>> sources = new ArrayList<>();
        if (!en.radio) {
            TvRepository.Data d = tv.data();
            if (d != null) sources.add(d.all);
        }
        sources.add(recents.list(en.radio, 50));
        sources.add(channelGroups.everything(en.radio));
        sources.add(customs.list(en.radio));
        for (List<Channel> l : sources) {
            int i = indexOfKey(l, en.key);
            if (i >= 0) return l.get(i);
        }
        return null;
    }

    private static int indexOfKey(List<Channel> list, String key) {
        for (int i = 0; i < list.size(); i++) if (list.get(i).key().equals(key)) return i;
        return -1;
    }

    private void playFromStats(List<Channel> list, int index) {
        playFromStats(list, index, getCurrentFocus(), () -> statsOverlay.setVisibility(View.GONE));
    }

    /** @param close hides the screen the channel was chosen on, once a stream is picked */
    private void playFromStats(List<Channel> list, int index, View returnTo, Runnable close) {
        TvRepository.Data d = list.get(index).radio ? null : tv.data(); // stations have no list of them all
        if (d != null) list.set(index, latest(list.get(index), d.all));
        chooseStream(list.get(index), returnTo, () -> {
            close.run();
            statsRecap = false;
            play(list, index, true);
        });
    }

    /**
     * A channel saved with the stats, as the list has it today: the addresses of its streams change over time,
     * and the saved ones may no longer work. It stays tied to the stream it was tied to, if that still exists.
     */
    static Channel latest(Channel saved, List<Channel> all) {
        int i = indexOfKey(all, saved.key()); // a station's key is never a TV channel's
        return i < 0 ? saved : all.get(i).withStream(saved.groupStreamUrl());
    }

    private void statsTitle(String title, String subtitle) {
        TextView t = text(24, TEXT, true);
        t.setText(title);
        statsCol.addView(t);
        TextView sub = text(14, MUTED, false);
        sub.setText(subtitle);
        sub.setPadding(0, dp(4), 0, dp(4));
        sub.setLineSpacing(dp(2), 1f);
        statsCol.addView(sub);
    }

    private static int year() {
        return java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
    }

    private void showStats() {
        if (fullscreen) return;
        recordPlayTime(); // include what's playing right now
        statsRecap = false;
        statsCol.removeAllViews();
        statsActions.clear();
        lastStatsRow = null;
        statsTitle("📊  " + I18n.t("Stats"), I18n.t("Time spent watching and listening on this TV  ·  BACK to close")
                + Channel.KINDS + I18n.t("▲ ▼  scroll") + "\n" + I18n.t("OK on a channel or station plays it"));
        int y = year();
        statsRow("✨  " + I18n.f("Your %d in WorldTV", y), I18n.t("Time, busiest month, top channels and more"), "›", 0,
                this::showRecap);

        // The last two weeks, as a chart.
        statsHeader("Last 14 days");
        List<long[]> series = stats.dailySeries(14);
        String[] labels = new String[14];
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.DAY_OF_YEAR, -13);
        java.text.SimpleDateFormat dow = new java.text.SimpleDateFormat("EEEEE", I18n.locale());
        for (int i = 0; i < 14; i++) {
            labels[i] = dow.format(cal.getTime());
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        }
        statsChart(series, labels, 13);

        statsHeader("Habits");
        statsRow(I18n.t("Current streak"), null, days(stats.currentStreak()), 0, null);
        statsRow(I18n.t("Longest streak"), null, days(stats.longestStreak(0)), 0, null);
        statsRow(I18n.t("Daily average"), I18n.t("on days you tune in"), duration(stats.averagePerActiveDay(30)), 0, null);
        statsSplit(stats.total(false), stats.total(true));

        for (boolean radio : new boolean[]{false, true}) {
            statsHeader(radio ? "Radio" : "Live TV");
            statsRow(I18n.t(radio ? "Listened in total" : "Watched in total"), null, duration(stats.total(radio)), 0, null);
            statsRow(I18n.t("Last 7 days"), null, duration(stats.lastDays(7, radio)), 0, null);
            statsRow(I18n.t(radio ? "Stations listened to" : "Channels watched"), null,
                    String.valueOf(stats.count(radio)), 0, null);
            statsHeader(radio ? "Most played stations" : "Most watched channels");
            statsTopList(stats.plays(radio, 0, 5));
        }

        List<Map.Entry<String, Long>> explored = stats.countriesBy(0, 0);
        if (!explored.isEmpty()) {
            statsHeader("Top countries");
            statsRow("🌍  " + I18n.t("Countries explored"), I18n.t("OK to see them on the globe"),
                    String.valueOf(explored.size()), 0, this::showExploredGlobe);
            List<Map.Entry<String, Long>> top = explored.size() > 5 ? explored.subList(0, 5) : explored;
            for (Map.Entry<String, Long> c : top) {
                statsRow(place(c.getKey()), null, duration(c.getValue()), (float) c.getValue() / top.get(0).getValue(), null);
            }
        }

        List<Stats.Failing> failing = stats.failing(5);
        if (!failing.isEmpty()) {
            statsHeader("Streams that failed most");
            List<Channel> playable = new ArrayList<>();
            for (int i = 0; i < failing.size(); i++) {
                Stats.Failing f = failing.get(i);
                Stats.Entry en = f.entry;
                Channel c = statsChannel(en, f.url);
                // One stream of a channel that does play is listed by itself.
                String where = statsPlace(en, f.stream, c);
                String tries = I18n.f("Failed %d of %d tries", f.fails, f.tries);
                statsRow((en.radio ? "📻  " : "📺  ") + en.name, where.isEmpty() ? tries : where + Channel.KINDS + tries,
                        "", 0, playsFromStats(playable, c));
            }
        }

        statsOverlay.setVisibility(View.VISIBLE);
        statsShown();
    }

    /** The yearly recap: time, days, streak, month by month, busiest month and day, favourites. */
    private void showRecap() {
        statsRecap = true;
        statsCol.removeAllViews();
        statsActions.clear();
        lastStatsRow = null;
        int y = year();
        statsTitle("✨  " + I18n.f("Your %d in WorldTV", y), I18n.t("BACK to return to Stats") + Channel.KINDS
                + I18n.t("▲ ▼  scroll") + "\n" + I18n.t("OK on a channel or station plays it"));
        long tv = stats.yearTotal(y, false), radio = stats.yearTotal(y, true);
        statsRow(I18n.t("Time tuned in"), null, duration(tv + radio), 0, null);
        statsSplit(tv, radio);
        statsRow(I18n.t("Days you tuned in"), null, days(stats.activeDays(y)), 0, null);
        statsRow(I18n.t("Longest streak"), null, days(stats.longestStreak(y)), 0, null);
        List<Map.Entry<String, Long>> countries = stats.countriesBy(y, 0);
        statsRow("🌍  " + I18n.t("Countries explored"), countries.isEmpty() ? null : I18n.t("OK to see them on the globe"),
                String.valueOf(countries.size()), 0, countries.isEmpty() ? null : this::showExploredGlobe);

        statsHeader("Month by month");
        List<long[]> months = stats.monthlySeries(y);
        String[] labels = new String[12];
        java.text.SimpleDateFormat mf = new java.text.SimpleDateFormat("LLLLL", I18n.locale());
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int thisMonth = cal.get(java.util.Calendar.MONTH);
        for (int m = 0; m < 12; m++) {
            cal.set(y, m, 1);
            labels[m] = mf.format(cal.getTime());
        }
        statsChart(months, labels, thisMonth);
        int best = -1;
        long bestMs = 0;
        for (int m = 0; m < 12; m++) {
            long t = months.get(m)[0] + months.get(m)[1];
            if (t > bestMs) {
                bestMs = t;
                best = m;
            }
        }
        if (best >= 0) {
            cal.set(y, best, 1);
            String name = new java.text.SimpleDateFormat("LLLL", I18n.locale()).format(cal.getTime());
            statsRow(I18n.t("Busiest month"), name.substring(0, 1).toUpperCase(I18n.locale()) + name.substring(1),
                    duration(bestMs), 0, null);
        }
        String day = stats.busiestDay(y);
        if (day != null) {
            String label = day;
            try {
                java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(day);
                label = java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG, I18n.locale()).format(d);
            } catch (java.text.ParseException ignored) {
            }
            statsRow(I18n.t("Busiest day"), label, duration(stats.dayTotal(day)), 0, null);
        }

        statsHeader("Most watched channels");
        statsTopList(stats.plays(false, y, 5));
        statsHeader("Most played stations");
        statsTopList(stats.plays(true, y, 5));

        statsShown();
    }

    /**
     * Selects the first row that does something when it's on screen, so the first OK isn't lost (the recap
     * row on Stats). Otherwise the page itself has focus and ▼ scrolls to the rows.
     */
    /** Ends a Stats page: the note under it, then back to its top. */
    private void statsShown() {
        TextView note = text(13, 0xFF5B6573, false);
        note.setPadding(dp(4), dp(20), 0, 0);
        note.setText(I18n.t("Stats are kept only on this TV."));
        statsCol.addView(note);
        statsScroll.scrollTo(0, 0);
        focusFirstStatsRow();
    }

    private void focusFirstStatsRow() {
        statsScroll.requestFocus();
        lastStatsRow = null;
        statsScroll.post(() -> {
            if (statsOverlay.getVisibility() != View.VISIBLE || statsActions.isEmpty() || !statsScroll.isFocused()) return;
            View first = statsActions.get(0);
            int shown = statsScroll.getHeight() - statsScroll.getPaddingTop() - statsScroll.getPaddingBottom();
            if (first.getBottom() > statsScroll.getScrollY() + shown) return;
            lastStatsRow = first;
            first.requestFocus();
        });
    }

    /**
     * ↑ / ↓ on the Stats page: move to the next row that does something if it's on screen (or just past
     * the edge); otherwise scroll the page. So you can read everything, and still pick a row.
     */
    private void statsMove(int dir) {
        View cur = getCurrentFocus();
        boolean onRow = cur != null && statsActions.contains(cur);
        View anchor = onRow ? cur : lastStatsRow != null && statsActions.contains(lastStatsRow) ? lastStatsRow : null;
        // Turning back after scrolling past a row picks that row again first.
        boolean anchorIsNext = !onRow && anchor != null && dir != statsLeaveDir;
        int top = statsScroll.getScrollY();
        int bottom = top + statsScroll.getHeight() - statsScroll.getPaddingTop() - statsScroll.getPaddingBottom();
        int step = dp(140);
        View target = null;
        if (dir > 0) {
            // Rows below the last one selected (or below the top of the screen, if none was).
            int from = anchor == null ? top - 1 : anchorIsNext ? anchor.getTop() : anchor.getBottom();
            for (View r : statsActions) {
                if (r.getTop() >= from) {
                    target = r;
                    break;
                }
            }
            if (target != null && target.getBottom() > bottom + step) target = null;
        } else {
            int from = anchor == null ? bottom + 1 : anchorIsNext ? anchor.getBottom() : anchor.getTop();
            for (int i = statsActions.size() - 1; i >= 0; i--) {
                View r = statsActions.get(i);
                if (r.getBottom() <= from) {
                    target = r;
                    break;
                }
            }
            if (target != null && target.getTop() < top - step) target = null;
        }
        if (target != null) {
            lastStatsRow = target;
            target.requestFocus(); // the page scrolls to show it
        } else {
            if (onRow) {
                statsScroll.requestFocus();
                statsLeaveDir = dir;
            }
            statsScroll.smoothScrollBy(0, dir * step);
        }
    }

    private void hideStats() {
        statsOverlay.setVisibility(View.GONE);
        statsRecap = false;
        focusLeft();
    }

    /** Opens the globe from Stats, with every country you've tuned in to highlighted. */
    private void showExploredGlobe() {
        exploredYear = statsRecap ? year() : 0;
        List<Map.Entry<String, Long>> list = stats.countriesBy(exploredYear, 0, exploredRadio());
        if (list.isEmpty()) list = stats.countriesBy(exploredYear, 0); // nothing of that kind (yet): show both
        if (list.isEmpty()) return;
        globeFromStats = true;
        explored = list;
        exploredIndex = 0;
        globe.setRanking(list);
        exploredTitle.setText(I18n.upper("Countries you've tuned in to") + Channel.KINDS + list.size());
        fillExploredRows();
        fillExploredFilters();
        globeCard.setVisibility(View.GONE);
        exploredPanel.setVisibility(View.VISIBLE);
        statsOverlay.setVisibility(View.GONE);
        showGlobe(list.get(0).getKey());
    }

    private void buildExploredPanel() {
        exploredPanel = vbox();
        exploredPanel.setVisibility(View.GONE);
        exploredPanel.setPadding(dp(14), dp(14), dp(14), dp(12));
        exploredPanel.setBackground(round(0xD90D1117, 0x333B82F6, dp(1)));
        exploredFilterRow = new LinearLayout(this);
        exploredFilterRow.setPadding(0, 0, 0, dp(12));
        exploredPanel.addView(exploredFilterRow);
        exploredTitle = text(10, MUTED, true);
        exploredTitle.setLetterSpacing(0.1f);
        exploredTitle.setPadding(dp(4), 0, 0, dp(8));
        exploredPanel.addView(exploredTitle);
        exploredScroll = new ScrollView(this);
        exploredScroll.setVerticalScrollBarEnabled(false);
        exploredScroll.setFocusable(false);
        exploredRows = vbox();
        exploredScroll.addView(exploredRows);
        exploredPanel.addView(exploredScroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        TextView keys = text(10, MUTED, false);
        keys.setPadding(dp(4), dp(10), 0, 0);
        keys.setLineSpacing(dp(2), 1f);
        keys.setText(KeyHints.lines(I18n.t("▲ ▼  next country"), I18n.t("▲ at the top  ·  TV or radio"),
                I18n.t("OK  what you played there   ·   BACK  close")));
        exploredPanel.addView(keys);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(330), MATCH, Gravity.START);
        lp.setMargins(dp(20), dp(18), dp(20), dp(18));
        globeOverlay.addView(exploredPanel, lp);
    }

    /** Which countries the list counts: 0 TV and radio, 1 TV, 2 radio. Kept between sessions, like other filters. */
    private int exploredKind() {
        return statePrefs.getInt("exploredKind", 0);
    }

    private Boolean exploredRadio() {
        int kind = exploredKind();
        return kind == 0 ? null : kind == 2;
    }

    private void fillExploredFilters() {
        rebuildChips(exploredFilterRow, () -> {
            String[] labels = {I18n.t("TV and radio"), "📺  " + I18n.t("TV"), "📻  " + I18n.t("Radio")};
            for (int i = 0; i < labels.length; i++) {
                int kind = i;
                browseChip(exploredFilterRow, "kind" + i, labels[i], i == exploredKind(), () -> setExploredKind(kind));
            }
        });
    }

    /** TV, radio or both: the list, the ranks and the lit countries follow; the highlighted country stays if it can. */
    private void setExploredKind(int kind) {
        statePrefs.edit().putInt("exploredKind", kind).apply();
        String keep = exploredIndex < explored.size() ? explored.get(exploredIndex).getKey() : null;
        explored = stats.countriesBy(exploredYear, 0, exploredRadio());
        exploredIndex = 0;
        for (int i = 0; i < explored.size(); i++) if (explored.get(i).getKey().equals(keep)) exploredIndex = i;
        exploredTitle.setText(I18n.upper("Countries you've tuned in to") + Channel.KINDS + explored.size());
        fillExploredRows();
        fillExploredFilters();
        globe.setRanking(explored);
        globeLit = globeGroups();
        globe.setGroups(globeLit);
        if (!explored.isEmpty()) globe.selectCode(explored.get(exploredIndex).getKey(), true);
    }

    private void focusExploredFilters() {
        View target = selectedChip(exploredFilterRow);
        (target != null ? target : exploredFilterRow.getChildAt(0)).requestFocus();
    }

    private void fillExploredRows() {
        exploredRows.removeAllViews();
        if (explored.isEmpty()) {
            TextView none = text(14, MUTED, false);
            none.setText(I18n.t("Nothing yet"));
            none.setPadding(dp(10), dp(7), dp(10), dp(7));
            exploredRows.addView(none);
            return;
        }
        for (int i = 0; i < explored.size(); i++) {
            Map.Entry<String, Long> e = explored.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(7), dp(10), dp(7));
            TextView name = marquee(text(14, TEXT, true), false);
            name.setText((i + 1) + ".  " + place(e.getKey()));
            row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
            TextView time = text(12, MUTED, false);
            time.setText(duration(e.getValue()));
            time.setPadding(dp(10), 0, 0, 0);
            row.addView(time);
            exploredRows.addView(row);
        }
        markExploredRow();
    }

    /** Highlights the country chosen in the list and keeps it in view. */
    private void markExploredRow() {
        for (int i = 0; i < exploredRows.getChildCount(); i++) {
            View row = exploredRows.getChildAt(i);
            boolean on = i == exploredIndex;
            row.setBackground(on ? round(ACCENT, 0, dp(8)) : null);
            ((TextView) ((LinearLayout) row).getChildAt(0)).setSelected(on); // a long name scrolls
            ((TextView) ((LinearLayout) row).getChildAt(1)).setTextColor(on ? TEXT : MUTED);
        }
        exploredRows.post(() -> {
            View row = exploredRows.getChildAt(exploredIndex);
            if (row == null) return;
            int h = exploredScroll.getHeight(), y = exploredScroll.getScrollY();
            if (row.getTop() < y) exploredScroll.scrollTo(0, row.getTop());
            else if (row.getBottom() > y + h) exploredScroll.scrollTo(0, row.getBottom() - h);
        });
    }

    /** ↑ ↓ in the list: the next country, and the globe turns to it. */
    private void moveExplored(int delta) {
        int i = Math.max(0, Math.min(explored.size() - 1, exploredIndex + delta));
        if (i == exploredIndex) return;
        exploredIndex = i;
        markExploredRow();
        globe.selectCode(explored.get(i).getKey(), true);
    }

    /** OK on a country you've explored: the channels and stations, stream by stream, you played there. */
    private void showExploredPlays() {
        if (exploredIndex >= explored.size()) return;
        String code = explored.get(exploredIndex).getKey();
        List<Stats.Play> plays = stats.playsIn(code, exploredYear, exploredRadio());
        List<Channel> playable = new ArrayList<>();
        List<String[]> items = new ArrayList<>();
        for (Stats.Play p : plays) {
            Channel c = statsChannel(p.entry, p.url);
            String value = c == null ? "" : String.valueOf(playable.size());
            if (c != null) playable.add(c);
            int at = c == null ? -1 : c.groupStream();
            String stream = p.stream == null ? "" : at < 0 ? p.stream.name : c.streamText(at);
            String label = (p.entry.radio ? "📻  " : "📺  ") + p.entry.name
                    + (stream == null || stream.isEmpty() || stream.equals(p.entry.name) ? "" : Channel.KINDS + stream)
                    + Channel.KINDS + duration(p.ms);
            items.add(new String[]{value, label, p.entry.name});
        }
        if (items.isEmpty()) return;
        showListPicker(place(code), items, items.size(), "\u0000", value -> { // nothing ticked
            if (value.isEmpty()) return; // no longer in any list
            playFromStats(playable, Integer.parseInt(value), globe, () -> {
                globeOverlay.setVisibility(View.GONE);
                leaveExploredGlobe(false);
            });
        }, globe);
    }

    /** Clears the Stats highlight from the globe; back to Stats unless a country was opened. */
    private void leaveExploredGlobe(boolean backToStats) {
        globeFromStats = false;
        explored = Collections.emptyList();
        exploredRows.removeAllViews();
        exploredPanel.setVisibility(View.GONE);
        globeCard.setVisibility(View.VISIBLE);
        globe.setRanking(java.util.Collections.emptyList());
        if (backToStats) {
            statsOverlay.setVisibility(View.VISIBLE);
            if (lastStatsRow != null && statsActions.contains(lastStatsRow)) lastStatsRow.requestFocus();
            else statsScroll.requestFocus();
        }
    }

    private boolean settingsShowing() {
        return settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE;
    }

    private void showSettings() {
        if (fullscreen) return;
        for (Runnable r : settingsRefreshers) r.run();
        settingsOverlay.setVisibility(View.VISIBLE);
        settingsScroll.scrollTo(0, 0);
        selectSettingsSection(settingsSectionIndex);
        focusSettingsNav();
    }

    private void hideSettings() {
        settingsOverlay.setVisibility(View.GONE);
        focusLeft();
    }

    private void buildGlobe() {
        globeOverlay = new FrameLayout(this);
        globeOverlay.setVisibility(View.GONE);
        globe = new GlobeView(this);
        globeOverlay.addView(globe, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout info = vbox();
        info.setPadding(dp(16), dp(12), dp(18), dp(13));
        info.setBackground(round(0xD90D1117, 0x333B82F6, dp(1)));
        TextView heading = text(10, MUTED, true);
        heading.setLetterSpacing(0.1f);
        heading.setText(I18n.upper("Pick a country"));
        globeName = marquee(text(19, TEXT, true), true);
        globeName.setPadding(0, dp(3), 0, dp(1));
        globeName.setMaxWidth(dp(240));
        globeMeta = text(12, MUTED, false);
        globeKeys = text(10, MUTED, false);
        globeKeys.setPadding(0, dp(9), 0, 0);
        globeKeys.setLineSpacing(dp(2), 1f);
        globeFilterRow = new LinearLayout(this);
        globeFilterRow.setPadding(0, 0, 0, dp(12));
        info.addView(globeFilterRow); // at the top, so holding ▲ reaches them
        info.addView(heading);
        info.addView(globeName);
        info.addView(globeMeta);
        info.addView(globeKeys);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.START);
        ilp.setMargins(dp(20), dp(18), dp(20), dp(18));
        globeOverlay.addView(info, ilp);
        globeCard = info;
        buildExploredPanel();
        globe.setListener(c -> {
            Group g = c.group;
            globeName.setText(g != null ? g.label : c.name);
            int n = g == null ? 0 : globeCount(g);
            String count = n > 0 ? I18n.count(n, radioMode) : g != null && !radioMode && !globeFromStats
                    && globeFiltered() ? I18n.t("No channels match these filters") : "";
            int rank = globe.rank(c.code);
            String time = rank > 0 ? "#" + rank + Channel.KINDS + duration(globe.timeAt(rank)) : "";
            globeMeta.setText(time.isEmpty() ? count : count.isEmpty() ? time : time + Channel.KINDS + count);
            fillGlobeFilters(); // the country chip follows the globe
        });
        root.addView(globeOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean globeShowing() {
        return globeOverlay != null && globeOverlay.getVisibility() == View.VISIBLE;
    }

    /** Opens the globe on the current country (or this TV's country), for whichever mode is active. */
    private void showGlobe() {
        showGlobe(null);
    }

    private void showGlobe(String startCode) {
        if (fullscreen) return;
        if (!globe.isLoaded()) {
            if (globeLoading) return;
            globeLoading = true;
            runBg(() -> {
                boolean ok = true;
                try {
                    globe.load();
                } catch (Exception e) {
                    ok = false;
                }
                final boolean loadedOk = ok;
                postUi(() -> {
                    globeLoading = false;
                    if (!loadedOk) {
                        toast(I18n.t("Couldn't load the map"));
                        if (globeFromStats) leaveExploredGlobe(true);
                        return;
                    }
                    showGlobeLoaded(startCode);
                });
            });
            return;
        }
        showGlobeLoaded(startCode);
    }

    private void showGlobeLoaded(String startCode) {
        if (fullscreen) return;
        globeLit = globeGroups();
        globe.setGroups(globeLit);
        if (!globe.hasAnyCountry()) {
            toast(I18n.t(radioMode ? "The station list is still loading" : "The channel list is still loading"));
            if (globeFromStats) leaveExploredGlobe(true);
            return;
        }
        focusChannelsWhenLoaded = false;
        hideKeyboard();
        String start = startCode != null ? startCode
                : radioMode && radioBrowse.country() != null ? radioBrowse.country()
                : !radioMode && browseCountry != null ? browseCountry : deviceCountry();
        globeUp.reset();
        showGlobeKeys(false);
        globeOverlay.setVisibility(View.VISIBLE);
        globe.requestFocus();
        globe.selectCode(globeStart(globeCode(start)), false);
    }

    private static String globeCode(String id) {
        return id.equalsIgnoreCase("UK") ? "GB" : id.toUpperCase(Locale.ROOT);
    }

    /** The countries to light up, by ISO code: on TV only those with channels for the category and language in use. */
    private Map<String, Group> globeGroups() {
        globeCounts.clear();
        Map<String, Group> byCode = new HashMap<>();
        if (globeFromStats) { // the countries you've tuned in to, TV and radio alike; no filters there
            for (Map.Entry<String, Long> e : explored) {
                byCode.put(e.getKey(), new Group(Group.COUNTRY, e.getKey(), place(e.getKey()), 0));
            }
            return byCode;
        }
        TvRepository.Data d = radioMode ? null : tv.data();
        if (d != null) {
            String cat = browseCategory;
            if (cat != null && !cat.isEmpty() && !d.byCategory.containsKey(cat)) cat = null; // gone since the last download
            for (Channel c : filterChannels(d.pickerSource(null, cat == null || cat.isEmpty() ? null : cat), false,
                    broadcastLang(), current())) {
                if (c.country != null && inCategory(c, cat)) globeCounts.merge(c.country, 1, Integer::sum);
            }
        }
        // If nothing matches the filters, the globe still lights every country (the count says so).
        boolean filtered = d != null && !globeCounts.isEmpty();
        for (Group g : radioMode ? radioCountries : d != null ? d.countries : Collections.<Group>emptyList()) {
            if (g.type != Group.COUNTRY || filtered && !globeCounts.containsKey(g.id)) continue;
            byCode.put(globeCode(g.id), g);
        }
        return byCode;
    }

    /** The country to turn to: this one if it is lit, else the one with the most channels for the filters. */
    private String globeStart(String code) {
        if (globe.selectable(code)) return code;
        String best = code;
        int most = 0;
        for (Map.Entry<String, Group> e : globeLit.entrySet()) {
            int n = globeCounts.getOrDefault(e.getValue().id, 0);
            if (n > most && globe.selectable(e.getKey())) {
                most = n;
                best = e.getKey();
            }
        }
        return best;
    }

    /** A country's number on the globe; for radio none with a genre set, which the directory's number knows nothing of. */
    private int globeCount(Group g) {
        if (!radioMode) return globeCounts.getOrDefault(g.id, 0);
        return radioCountryCount(g, "");
    }

    /**
     * How many stations choosing a radio country shows. The directory only gives a country's total, so with a
     * genre kept for it or a search typed (fewer would show) there is no number.
     */
    private int radioCountryCount(Group g, String query) {
        return radioCountShown(radioBrowse.genreOf(g.id), query, countOf(g, true));
    }

    static int radioCountShown(String genre, String query, int total) {
        return genre == null && query.trim().isEmpty() ? total : 0;
    }

    private Group globeCountry() {
        GlobeView.Country c = globe.selected();
        return c != null ? c.group : null;
    }

    /** The category on the globe: TV's from Search & browse; radio keeps one per country, so the highlighted one's. */
    private String globeCategory() {
        if (!radioMode) return browseCategory;
        Group g = globeCountry();
        return g != null ? radioBrowse.genreOf(g.id) : null;
    }

    private boolean globeFiltered() {
        return globeCategory() != null || !broadcastLang().equals("any");
    }

    private void showGlobeKeys(boolean filters) {
        globeKeys.setText(filters
                ? KeyHints.lines(I18n.t("OK  ·  choose"), I18n.t("◀ ▶  ·  other filters"), I18n.t("▼  back to the globe"))
                : KeyHints.lines(I18n.t("◀ ▲ ▼ ▶  next country"), globeFromStats ? null : I18n.t("Hold ▲  filters"),
                        I18n.t("OK  open   ·   BACK  close")));
    }

    /**
     * The filters at the top of the globe's card, as in Search & browse: the country follows the globe and
     * choosing one turns the globe to it; category and language light up only the countries that have some.
     */
    private void fillGlobeFilters() {
        globeFilterRow.setVisibility(globeFromStats ? View.GONE : View.VISIBLE);
        if (globeFromStats) return;
        Group country = globeCountry();
        String lang = broadcastLang(), category = globeCategory();
        // The country is where the globe is turned, not a filter: Clear leaves it.
        filterChips(globeFilterRow, country != null ? country.label : "🌍  " + I18n.t("Country"), country != null, this::showGlobeCountries,
                category == null ? null : categoryLabel(category), this::showGlobeCategories,
                lang, chip -> showBroadcastLanguages(chip, false, false),
                category != null || !lang.equals("any") ? this::clearGlobeFilters : null, null);
    }

    /**
     * The filters over a list (Search & browse, the pop-up, the globe, the Guide), alike everywhere: country,
     * category and broadcast language, then Clear when {@code clear} is given, then recent searches.
     *
     * @param country  the country chip's text, or null for All countries
     * @param category the category chosen, or null for All categories
     * @param recentOf whose recent searches to offer (the pop-up's or Search & browse's), or null for none
     */
    private void filterChips(LinearLayout row, String country, boolean countrySet, java.util.function.Consumer<View> countries,
            String category, java.util.function.Consumer<View> categories, String lang, java.util.function.Consumer<View> languages,
            Runnable clear, Boolean recentOf) {
        rebuildChips(row, () -> {
            View[] chips = new View[3];
            chips[0] = browseChip(row, "country", (country != null ? country : "🌍  " + I18n.t("All countries")) + "  ▾",
                    countrySet, () -> countries.accept(chips[0]));
            chips[1] = browseChip(row, "category", "🏷  " + (category != null ? category : I18n.t("All categories")) + "  ▾",
                    category != null, () -> categories.accept(chips[1]));
            chips[2] = browseChip(row, "lang", "🗣  " + (lang.equals("any") ? I18n.t("All languages") : broadcastLangName(lang)) + "  ▾",
                    !lang.equals("any"), () -> languages.accept(chips[2]));
            if (clear != null) browseChip(row, "clear", "✕  " + I18n.t("Clear"), false, clear);
            if (recentOf != null) addRecentSearchesChip(row, recentOf);
        });
    }

    /** Holding ▲ on the globe: to the filter that is set, else the country. */
    private void focusGlobeFilters() {
        if (globeFilterRow.getVisibility() != View.VISIBLE || globeFilterRow.getChildCount() == 0) return;
        View target = globeFilterRow.getChildAt(0);
        for (int i = 1; i < globeFilterRow.getChildCount(); i++) {
            if (globeFilterRow.getChildAt(i).isSelected()) {
                target = globeFilterRow.getChildAt(i);
                break;
            }
        }
        target.requestFocus();
        showGlobeKeys(true);
    }

    private void focusGlobe() {
        globe.requestFocus();
        showGlobeKeys(false);
    }

    /** The country drop-down: the lit countries; choosing one turns the globe to it. */
    private void showGlobeCountries(View chip) {
        List<String[]> items = new ArrayList<>();
        for (Map.Entry<String, Group> e : globeLit.entrySet()) {
            if (!globe.selectable(e.getKey())) continue;
            Group g = e.getValue();
            int n = globeCount(g);
            items.add(new String[]{e.getKey(), g.label + (n > 0 ? Channel.KINDS + n : ""), g.name()});
        }
        items.sort((a, b) -> I18n.compare(a[2], b[2]));
        GlobeView.Country now = globe.selected();
        showFilterPicker("🌍  " + I18n.t("Country"), items, 0, now != null ? now.code : "",
                code -> globe.selectCode(code, true), chip);
    }

    /** The category drop-down: what the highlighted country has (TV), or the genres kept for it (radio). */
    private void showGlobeCategories(View chip) {
        Group country = globeCountry();
        if (radioMode) {
            if (country == null) return;
            String now = radioBrowse.genreOf(country.id);
            showFilterPicker("🏷  " + I18n.t("Category"), radioGenreItems(null, null), 1, now == null ? "*" : now, value -> {
                radioBrowse.genre(country.id, value.equals("*") ? null : value);
                if (country.id.equals(radioBrowse.country())) reopenCurrentGroup();
                refreshGlobe();
            }, chip);
            return;
        }
        TvRepository.Data d = tv.data();
        if (d == null || country == null) return;
        BrowseResult found = new BrowseResult();
        for (Channel c : filterChannels(d.byCountry.getOrDefault(country.id, Collections.emptyList()), false,
                broadcastLang(), current())) {
            countCategories(found, c);
        }
        showFilterPicker("🏷  " + I18n.t("Category"), categoryItems(found, browseCategory), 1,
                browseCategory == null ? "*" : browseCategory, val -> {
                    browseCategory = val.equals("*") ? null : val;
                    saveBrowse();
                    if (currentGroup != null && currentGroup.type == Group.SEARCH) runSearch(searchBox.getText().toString());
                    refreshGlobe();
                }, chip);
    }

    private void clearGlobeFilters() {
        Group country = globeCountry();
        if (!radioMode) {
            browseCategory = null;
            saveBrowse();
        } else if (country != null) {
            radioBrowse.genre(country.id, null);
        }
        setBroadcastLanguage("any"); // shows the list again and refreshes the globe
    }

    /** After a filter changed on the globe: light up the countries that have something, keep the one highlighted. */
    private void refreshGlobe() {
        if (!globeShowing()) return;
        GlobeView.Country sel = globe.selected();
        globeLit = globeGroups();
        globe.setGroups(globeLit);
        globe.selectCode(globeStart(sel != null ? sel.code : globeCode(deviceCountry())), false);
    }

    private void hideGlobe() {
        globeOverlay.setVisibility(View.GONE);
        if (globeFromStats) leaveExploredGlobe(true);
        else focusLeft();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    /** Focusable rows whose long titles scroll while the row has focus (focus selects them). */
    private final Map<View, Boolean> marqueeRows = new java.util.WeakHashMap<>();

    /** A title too long for its space scrolls instead of ending in "…". In a list, only the highlighted row's does. */
    private static TextView marquee(TextView t, boolean always) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        t.setMarqueeRepeatLimit(-1);
        t.setHorizontalFadingEdgeEnabled(true);
        if (always) t.setSelected(true);
        return t;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new ArrowText(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable round(int fill, int stroke, int strokeWidth) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(10));
        if (strokeWidth > 0) g.setStroke(strokeWidth, stroke);
        return g;
    }

    private TextView modeButton(String label) {
        TextView b = text(16, TEXT, true);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(10), dp(4), dp(10));
        b.setSingleLine(true);
        b.setFocusable(true);
        b.setClickable(true);
        stylePill(b);
        return b;
    }

    /**
     * The look shared by the mode buttons and category chips: the active one is solid blue,
     * focus is a white ring (on top of either), the rest are dim.
     */
    private void stylePill(TextView b) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused}, round(ACCENT, Color.WHITE, dp(3)));
        s.addState(new int[]{android.R.attr.state_selected}, round(ACCENT, 0, 0));
        s.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, Color.WHITE, dp(3)));
        s.addState(new int[]{}, round(PANEL, 0, 0));
        b.setBackground(s);
        b.setTextColor(new ColorStateList(new int[][]{
                {android.R.attr.state_selected}, {android.R.attr.state_focused}, {}},
                new int[]{Color.WHITE, TEXT, MUTED}));
    }

    private ListView list() {
        ListView lv = new ListView(this);
        lv.setDivider(new ColorDrawable(Color.TRANSPARENT));
        lv.setDividerHeight(dp(3));
        lv.setSelector(focusRing());
        lv.setDrawSelectorOnTop(true);
        lv.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        lv.setCacheColorHint(Color.TRANSPARENT);
        lv.setItemsCanFocus(false);
        lv.setFocusable(true);
        lv.setVerticalScrollBarEnabled(false);
        lv.setPadding(dp(2), dp(2), dp(2), dp(2));
        lv.setClipToPadding(false);
        return lv;
    }

    /** Only the list that has focus shows the bright ring, so there is never more than one focus mark. */
    private Drawable focusRing() {
        StateListDrawable sel = new StateListDrawable();
        sel.addState(new int[]{android.R.attr.state_focused}, highlight());
        sel.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return sel;
    }

    private Drawable itemBackground() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_activated}, round(PANEL2, 0, 0));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    // ------------------------------------------------------------------ modes & groups

    private void switchMode(boolean toRadio) {
        if (toRadio == radioMode) {
            focusLeft();
            return;
        }
        active().random.cancel();
        radioMode = toRadio;
        prefs.edit().putBoolean("radioMode", radioMode).apply();
        showMode();
    }

    private void showMode() {
        modeTv.setSelected(!radioMode);
        modeRadio.setSelected(radioMode);
        currentGroup = null;
        searchBox.setText("");
        searchBox.setVisibility(View.GONE);
        if (radioMode) buildRadioGroups();
        else if (tv.data() != null && !tvRefreshPending) buildTvGroups();
        else {
            startTvLoad(tvRefreshPending);
            tvRefreshPending = false;
        }
    }

    private void startTvLoad(boolean force) {
        if (tvLoading) return;
        tvLoading = true;
        if (force) busy.start("tv", I18n.t("Updating the channel list…")); // the first time, the list itself says so
        setGroups(new ArrayList<>(), null, false);
        loadToken++;
        setChannels(I18n.t("TV channels"), new ArrayList<>(),
                I18n.t("Loading the channel list…\nThe first launch takes a little longer."));
        runBg(() -> {
            String err = null;
            long started = SystemClock.elapsedRealtime();
            try {
                tv.load(getFilesDir(), force, msg -> postUi(() -> {
                    if (!radioMode && tvLoading) emptyText.setText(msg);
                }));
                TvRepository.Data loaded = tv.data();
                Diagnostics.log("Channel list loaded in " + (SystemClock.elapsedRealtime() - started) + " ms"
                        + (loaded == null ? "" : ": " + loaded.all.size() + " channels"));
            } catch (Exception e) {
                Diagnostics.log("Channel list failed: " + e);
                err = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            final String error = err;
            final boolean due = error == null && TvRepository.due(getFilesDir());
            postUi(() -> {
                tvLoading = false;
                busy.done("tv");
                if (force && error != null) toast(I18n.t("Couldn't update the channel list"));
                // After start-up has settled; the new lists are there the next time WorldTV opens.
                if (due) ui.postDelayed(() -> runBg(this::refreshListsForNextStart), 20_000);
                if (radioMode) return;
                buildTvGroups();
                if (error != null && tv.data() == null) {
                    loadToken++;
                    setChannels(I18n.t("TV channels"), new ArrayList<>(), I18n.t("Couldn't load the channel list.") + "\n" + error
                            + "\n\n" + I18n.t("Check the internet connection, then choose “Refresh channel list”."));
                }
            });
        });
    }

    private void refreshListsForNextStart() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        try {
            long started = SystemClock.elapsedRealtime();
            postUi(() -> busy.start("tv", I18n.t("Updating the channel list…")));
            tv.refresh(getFilesDir());
            Diagnostics.log("Channel list refreshed for the next start in " + (SystemClock.elapsedRealtime() - started) + " ms");
        } catch (Exception e) {
            Diagnostics.log("Channel list refresh failed: " + e);
        } finally {
            postUi(() -> busy.done("tv"));
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);
        }
    }

    private void buildTvGroups() {
        TvRepository.Data d = tv.data();
        List<Group> g = Group.menu(false);
        if (d != null && browseCountry == null && !statePrefs.contains("browseCountry")) {
            String country = deviceCountry();
            if (country.equals("GB")) country = "UK";
            if (d.byCountry.containsKey(country)) browseCountry = country;
        }
        setGroups(g, d != null ? "search" : null, d != null);
    }

    private void buildRadioGroups() {
        List<Group> countries = radio.cachedCountries();
        if (countries != null) {
            setRadioGroups(countries);
            return;
        }
        setGroups(Group.menu(true), null, false);
        int request = ++loadToken;
        setChannels(I18n.t("Radio"), new ArrayList<>(), I18n.t("Loading radio stations…"));
        runBg(() -> {
            List<Group> result;
            try {
                result = radio.countries();
            } catch (Exception e) {
                Diagnostics.log("Radio countries failed: " + e);
                result = new ArrayList<>();
            }
            final List<Group> fr = result;
            postUi(() -> {
                busy.done("radio");
                if (!radioMode) return;
                if (request == loadToken) setRadioGroups(fr);
                else if (!fr.isEmpty()) {
                    radioCountries = fr;
                    if (currentGroup != null && currentGroup.type == Group.SEARCH) fillRecentSearches("");
                }
            });
        });
    }

    private void setRadioGroups(List<Group> countries) {
        radioCountries = countries;
        if (!statePrefs.contains("radioCountry") && leftOff != null && leftOff.optBoolean("radio")) {
            for (Group g : countries) if (g.id.equals(leftOff.optString("list"))) radioBrowse.country(g.id);
        }
        if (!countries.isEmpty() && radioBrowse.country() != null && radioCountry() == null) radioBrowse.country(null);
        List<Group> g = Group.menu(true);
        setGroups(g, "search", true);
    }

    private String deviceCountry() {
        String c = getResources().getConfiguration().getLocales().get(0).getCountry();
        return c == null ? "" : c.toUpperCase(Locale.US);
    }

    /** Replaces the left menu and opens the preferred entry. */
    private void setGroups(List<Group> list, String preferredId, boolean open) {
        browsePositions.clear();
        groups = list;
        groupAdapter.notifyDataSetChanged();
        leftList.clearChoices();
        if (list.isEmpty()) return;
        if (!open) {
            if (!fullscreen) focusLeft();
            return;
        }
        JSONObject left = resumedLast ? null : leftOff;
        if (left != null && left.optBoolean("radio") == radioMode) {
            for (Group g : list) if (g.id != null && g.id.equals(left.optString("list")) && g.type != Group.GUIDE) preferredId = g.id;
            if ("search".equals(preferredId)) {
                searchBox.setText(left.optString("search"));
                ui.removeCallbacks(pendingSearch); // openGroup searches at once
            }
        }
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(preferredId)) { idx = i; break; }
        if (idx < 0) idx = 0;
        leftList.setSelection(idx);
        openGroup(list.get(idx));
        if (!fullscreen) focusLeft();
        if (!resumedLast) {
            resumedLast = true;
            resumeLastChannel();
            if (left != null && left.optBoolean("guide") && !radioMode) {
                if (fullscreen) guideReturn = true;
                else if (!reopeningSettings) showGuide();
            } else if (left != null) {
                reopenRow(left);
            }
            leftOff = null;
        } else if (guideShowing()) {
            fillGuide(); // the channel list has arrived
        }
    }

    private void openGroup(Group g) {
        if (g != currentGroup) {
            returnGroup = null;
            returnControl = null;
        }
        menuCursor = g;
        currentGroup = g;
        int pos = groups.indexOf(g);
        if (pos >= 0) leftList.setItemChecked(pos, true);
        for (int i = 0; i < TAB_RANDOM; i++) browseTabs.getChildAt(i).setSelected(groupOfTab(i) == g.type);
        // Hiding a focused view lets Android pick any focusable (often the 🔍 button), so hand focus over first.
        boolean filters = g.type == Group.SEARCH || g.type == Group.GROUPS;
        if (g.type != Group.SEARCH && searchBox.hasFocus() || !filters && isInside(getCurrentFocus(), browseBar)) focusLeft();
        searchBox.setVisibility(g.type == Group.SEARCH ? View.VISIBLE : View.GONE);
        browseBar.setVisibility(filters ? View.VISIBLE : View.GONE);
        final int token = ++loadToken;
        String nothingHere = I18n.t(radioMode ? "No stations here." : "No channels here.");
        switch (g.type) {
            case Group.CUSTOM: {
                List<Group> add = new ArrayList<>();
                add.add(new Group(Group.ADD_CUSTOM, "add", "＋  " + I18n.t(radioMode ? "Add a station" : "Add a channel"), 0));
                setResults(g.label, add, customs.list(radioMode), "");
                break;
            }
            case Group.RECENT:
                setChannels("🕘  " + I18n.t("Recent"), recents.list(radioMode, recentLimit()), nothingRecent(radioMode));
                break;
            case Group.GROUPS:
                showGroupPage();
                break;
            case Group.SEARCH:
                runSearch(searchBox.getText().toString());
                break;
            case Group.POPULAR:
                // The directory's most listened-to stations, in its order, whatever the filters in Search & browse.
                loadPaged(token, g.label, new ArrayList<>(), new RadioBrowse.Query(null, null, "", "any"),
                        I18n.t("No stations found."));
                break;
            default:
                break;
        }
    }

    /**
     * Saved lists (groups, recent, your own) keep their own order, and Popular worldwide the directory's (most
     * listened to first); Sort lists applies to the rest.
     */
    private boolean sortableGroup() {
        return !userList() && !popularList();
    }

    /** Radio's Popular worldwide: the directory's ranking, whatever the filters. */
    private boolean popularList() {
        return currentGroup != null && currentGroup.type == Group.POPULAR;
    }

    /** Sort lists: A–Z, or what's been played most on this TV first (an older "most popular" reads as A–Z). */
    private boolean mostPlayedFirst() {
        return "mine".equals(setting("sortOrder", "az")) && !stats.isEmpty();
    }

    /** The order Sort lists gives: by name, or played most first and the rest by name. */
    private java.util.Comparator<Channel> displayOrder() {
        if (!mostPlayedFirst()) return I18n::compareNames;
        java.util.Comparator<Channel> played = (a, b) -> Long.compare(stats.msFor(b.key()), stats.msFor(a.key()));
        return played.thenComparing(I18n::compareNames);
    }

    /** Adds a page to an already-sorted list in one pass, ties after what's already there. */
    /** The list with another page of it, in the order shown; a new list, as a pane may be playing from the old one. */
    private List<Channel> withPage(List<Channel> list, List<Channel> page) {
        java.util.Comparator<Channel> order = sortableGroup() ? displayOrder() : null;
        if (order == null) {
            List<Channel> out = new ArrayList<>(list.size() + page.size());
            out.addAll(list);
            out.addAll(page);
            return out;
        }
        List<Channel> add = new ArrayList<>(page);
        sortForDisplay(add);
        return mergeSorted(list, add, order);
    }

    /** Both sorted lists in one new sorted list; neither is changed. */
    static <T> List<T> mergeSorted(List<T> sorted, List<T> add, java.util.Comparator<? super T> order) {
        List<T> out = new ArrayList<>(sorted.size() + add.size());
        int i = 0, j = 0;
        while (i < sorted.size() && j < add.size()) {
            out.add(order.compare(add.get(j), sorted.get(i)) < 0 ? add.get(j++) : sorted.get(i++));
        }
        while (i < sorted.size()) out.add(sorted.get(i++));
        while (j < add.size()) out.add(add.get(j++));
        return out;
    }

    /** The menu entry whose list {@link #shown} is. */
    private Group shownGroup;
    /** Search & browse's results before the ones still loading: what plays from them moves on once they come. */
    private List<Channel> followFrom;

    /**
     * Shows another list in place of {@link #shown}, which is never changed in place: panes may be playing from
     * it (and it can be the repository's own list). Panes that were go on with the new one, at their channel's
     * row there, so channel up and down and the row marks stay right.
     */
    private void replaceShown(List<Channel> next) {
        follow(shown, next);
        if (followFrom != null && !next.isEmpty()) {
            follow(followFrom, next);
            followFrom = null;
        }
        shown = next;
    }

    private boolean playingFrom(List<Channel> list) {
        for (Pane p : panes) if (p.playlist == list) return true;
        return false;
    }

    /** What plays from one list changes channel through the other from now on. */
    private void follow(List<Channel> from, List<Channel> next) {
        for (Pane p : panes) {
            if (p.playlist != from) continue;
            p.playlist = next;
            p.playIndex = indexOf(next, p.channel);
        }
    }

    /** Marks the row of what plays in the active pane, if the open list has it; returns that row, or -1. */
    private int checkPlayingRow() {
        channelList.clearChoices();
        int row = playingIndex(shown);
        if (row >= 0) channelList.setItemChecked(row + shownCountries.size(), true);
        return row;
    }

    /**
     * Whether this row is what plays in the active pane: the channel, and the stream when the row is tied to one
     * (a group can hold several streams of a channel).
     */
    private boolean playingRow(Channel row) {
        Pane p = active();
        if (p.channel == null || !row.key().equals(p.channel.key())) return false;
        // By address: the row's copy may have its streams in another order than the one playing.
        String tied = row.groupStream() < 0 ? null : row.groupStreamUrl();
        return tied == null || p.sourceIndex >= 0 && p.sourceIndex < p.channel.sources.size()
                && tied.equals(p.channel.sources.get(p.sourceIndex).url);
    }

    /** The row of what plays in the active pane: the one with its stream, else its channel's first; or -1. */
    private int playingIndex(List<Channel> list) {
        for (int i = 0; i < list.size(); i++) if (list.get(i).groupStream() >= 0 && playingRow(list.get(i))) return i;
        return indexOf(list, current());
    }

    private void sortForDisplay(List<Channel> list) {
        I18n.sortByName(list);
        // What's been played most on this TV first; the stable sort keeps the rest A–Z.
        if (mostPlayedFirst()) stats.mostPlayedFirst(list);
    }

    private String nothingRecent(boolean radioList) {
        if (recentLimit() == 0) {
            return I18n.f("Recent is off.\nTurn it on in %s.", "⚙ " + I18n.t("Settings") + " → " + I18n.t("Browsing") + " → " + I18n.t("Recently played"));
        }
        return I18n.t(radioList ? "Nothing here yet.\nStations you listen to show up here." : "Nothing here yet.\nChannels you watch show up here.");
    }

    private String nothingInGroup(String group, boolean radioList) {
        return I18n.t(group == null
                ? radioList ? "No groups yet.\nHold OK on a station to add it to one." : "No groups yet.\nHold OK on a channel to add it to one."
                : radioList ? "This group is empty.\nHold OK on a station to add it to a group." : "This group is empty.\nHold OK on a channel to add it to a group.");
    }

    private void runSearch(String query) {
        final int token = ++loadToken;
        final String q = query.trim();
        fillRecentSearches(q);
        if (!radioMode) {
            browseTv(q);
            return;
        }
        setChipRowVisible(browseCountryRow, false);
        RadioBrowse.Query stations = radioBrowse.query(q, broadcastLang());
        Group country = radioCountry();
        // Named like TV's: the country, then the genre and broadcast language in use.
        String genre = radioBrowse.genre(), lang = broadcastLang();
        String filters = (genre != null ? Channel.KINDS + categoryLabel(genre) : "")
                + (lang.equals("any") ? "" : Channel.KINDS + broadcastLangName(lang));
        String title = !q.isEmpty() ? "🔍  “" + q + "”" + (country != null ? Channel.KINDS + country.label : "") + filters
                : (country != null ? country.label : "🌍  " + I18n.t("All countries")) + filters; // as TV's
        loadPaged(token, title, matchCountries(q), stations, q.isEmpty() ? I18n.t("No stations found.")
                : I18n.f("No stations match “%s”.", q));
    }

    // ------------------------------------------------------------------ search & browse (TV)

    /** The query, the chosen country and the chosen category all narrow the same list. */
    private void browseTv(String q) {
        TvRepository.Data d = tv.data();
        setChipRowVisible(browseCountryRow, d != null);
        if (d == null) {
            setChannels("🔍  " + I18n.t("Search & browse"), new ArrayList<>(), I18n.t("Loading…"));
            return;
        }
        BrowseResult found = browseResult(d, q, false);
        fillBrowseChips(d, found, false);
        String where = browseCountry != null ? browseCountryLabel(d, browseCountry) : "🌍  " + I18n.t("All countries");
        if (browseCategory != null) where += Channel.KINDS + categoryLabel(browseCategory);
        String lang = broadcastLang();
        if (!lang.equals("any")) where += Channel.KINDS + broadcastLangName(lang);
        String title = q.isEmpty() ? where : "🔍  “" + q + "”" + (browseCountry != null || browseCategory != null || !lang.equals("any")
                ? Channel.KINDS + where.replace("🌍  ", "") : "");
        setResults(title, found.rows, found.channels, q.isEmpty() ? I18n.t("No channels here.")
                : I18n.f("No channels or countries match “%s”.", q));
    }

    /** What a query and the filters give, for Search & browse and for the channel pop-up alike. */
    private static final class BrowseResult {
        final List<Channel> channels = new ArrayList<>();
        /** Countries and categories whose name matches the query: OK makes one the filter. */
        final List<Group> rows = new ArrayList<>();
        /** Channels per category before the category filter, "" for those without one. */
        final Map<String, Integer> categoryCounts = new HashMap<>();
        int total;
    }

    // Search & browse's filters and the channel pop-up's own copy of them (pop = the pop-up's).
    private String filterCountry(boolean pop) { return pop ? pickCountry : browseCountry; }

    private String filterCategory(boolean pop) { return pop ? pickCategory : browseCategory; }

    private String filterLang(boolean pop) { return pop ? resolveBroadcastLang(pickLang) : broadcastLang(); }

    /**
     * A row's line in Search & browse or the pop-up's search: without the country or category a filter in use
     * already names (owner). Other lists, such as groups and Recent, show it all.
     */
    private String resultMeta(Channel c, boolean pop) {
        if (pop ? splitPickerTab != TAB_BROWSE : currentGroup == null || currentGroup.type != Group.SEARCH) return c.meta();
        boolean radio = isRadioList(pop);
        String country = radio ? radioBrowse.country() : filterCountry(pop);
        String category = radio ? radioBrowse.genre() : filterCategory(pop);
        return c.meta(country == null, category == null);
    }

    private EditText filterBox(boolean pop) { return pop ? splitPickerSearch : searchBox; }

    private LinearLayout filterRow(boolean pop) { return pop ? splitPickerFilterRow : browseCountryRow; }

    private BrowseResult browseResult(TvRepository.Data d, String q, boolean pop) {
        String country = filterCountry(pop), category = filterCategory(pop);
        // The lists may have been downloaded again since the filters were chosen.
        if (country != null && !d.byCountry.containsKey(country)) country = null;
        if (category != null && !category.isEmpty() && !d.byCategory.containsKey(category)) category = null;
        if (pop) {
            pickCountry = country;
            pickCategory = category;
        } else {
            browseCountry = country;
            browseCategory = category;
        }
        BrowseResult out = new BrowseResult();
        // Every category is counted, so the category list can tell how many choosing each would show.
        for (Channel c : tvFiltered(d, pop, country, null, q, filterLang(pop))) {
            countCategories(out, c);
            if (inCategory(c, category)) out.channels.add(c);
        }
        String nq = norm(q);
        if (nq.isEmpty()) return out;
        // A search keeps to the filters in use: no other countries or categories offered once one is chosen (owner).
        for (Group g : country != null ? Collections.<Group>emptyList() : d.countries) {
            if (I18n.countryMatches(g.id, g.name(), nq)) {
                addCounted(out.rows, g, countWith(d, pop, g.id, categoryFor(g.id, category)));
            }
        }
        for (Group g : category != null ? Collections.<Group>emptyList() : d.categories) {
            if (norm(g.label).contains(nq) || g.id.contains(nq)) {
                addCounted(out.rows, g, countWith(d, pop, country, g.id));
            }
        }
        return out;
    }

    /** Counts a channel in the total and under each of its categories ("" for none). */
    private static void countCategories(BrowseResult out, Channel c) {
        out.total++;
        boolean any = false;
        for (String id : c.categories) {
            if (id == null || id.isEmpty()) continue;
            out.categoryCounts.merge(id, 1, Integer::sum);
            any = true;
        }
        if (!any) out.categoryCounts.merge("", 1, Integer::sum);
    }

    /** A country or category with as many channels as choosing it would show; left out when that's none. */
    private static void addCounted(List<Group> rows, Group g, int count) {
        if (count > 0) rows.add(new Group(g.type, g.id, g.label, count));
    }

    /** How many channels the list would have with this country and category, and the other filters as they are. */
    private int countWith(TvRepository.Data d, boolean pop, String country, String category) {
        return tvFiltered(d, pop, country, category, "", filterLang(pop)).size(); // choosing it clears the search
    }

    /**
     * The TV channels that filters let through, for every list, count and filter choice alike: hidden ones left
     * out, then the country (null: any), category (null: any; "": none), search and broadcast language ("any").
     * The add-a-stream pop-up leaves out what can't be added. The channel playing always stays.
     */
    private List<Channel> tvFiltered(TvRepository.Data d, boolean pop, String country, String category, String q, String lang) {
        List<Channel> out = new ArrayList<>();
        String nq = norm(q);
        java.util.Set<String> playing = pop && splitPickerAdding ? channelsOnScreen() : null;
        List<Channel> source = d.pickerSource(country, category == null || category.isEmpty() ? null : category);
        for (Channel c : filterChannels(source, false, lang, current())) {
            if (country != null && !country.equals(c.country)) continue;
            if (!inCategory(c, category)) continue;
            if (!nq.isEmpty() && !c.searchName().contains(nq)) continue;
            if (playing == null || canAddStream(c, playing)) out.add(c);
        }
        return out;
    }

    /** Stations per country, counted when its list was open: the directory's own numbers know nothing of the filters. */
    private final Map<String, Integer> radioCounts = new HashMap<>();

    private String radioCountKey(String country) {
        return country + "|" + broadcastLang() + "|" + on("hideFailed", false);
    }

    /** A country's number in the menu, on the globe and in lists; 0 when it isn't known with the language chosen. */
    private int countOf(Group g, boolean radioList) {
        if (g.type != Group.COUNTRY || !radioList) return g.count;
        Integer n = radioCounts.get(radioCountKey(g.id));
        return n != null ? n : broadcastLang().equals("any") ? g.count : 0;
    }

    private static String browseCountryLabel(TvRepository.Data d, String code) {
        for (Group g : d.countries) if (g.id.equals(code)) return g.label;
        return code;
    }

    /**
     * The search box of Search & browse, or of the Change channel pop-up: they work alike. Moving onto it doesn't
     * open the keyboard; OK does. The pop-up's sits on a panel, so it has an outline of its own.
     */
    private EditText searchField(boolean pop) {
        EditText box = new EditText(this);
        box.setSingleLine(true);
        box.setHint(I18n.t("Type a name…"));
        box.setTextColor(TEXT);
        box.setHintTextColor(MUTED);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, pop ? 15 : 16);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setPadding(dp(pop ? 12 : 14), dp(pop ? 8 : 10), dp(pop ? 12 : 14), dp(pop ? 8 : 10));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, pop ? round(PANEL2, ACCENT, dp(3)) : round(PANEL, ACCENT, dp(2)));
        bg.addState(new int[]{}, pop ? round(BG, 0x33FFFFFF, dp(1)) : round(PANEL, 0, 0));
        box.setBackground(bg);
        box.setShowSoftInputOnFocus(false);
        box.setOnClickListener(v -> {
            // Typing again: results of the last search that arrive now mustn't take the highlight from the box.
            if (pop) {
                pickerFocusWhenLoaded = false;
                focusPickerSearch();
            } else {
                focusChannelsWhenLoaded = false;
                focusSearchBox();
            }
        });
        box.setOnEditorActionListener((v, actionId, event) -> {
            searchDone(pop);
            return true;
        });
        return box;
    }

    private LinearLayout browseChipRow(LinearLayout parent) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(dp(2), dp(3), dp(2), dp(3));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row);
        hs.setVisibility(View.GONE);
        parent.addView(hs, new LinearLayout.LayoutParams(MATCH, WRAP));
        return row;
    }

    private static void setChipRowVisible(LinearLayout row, boolean show) {
        ((View) row.getParent()).setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private static View selectedChip(LinearLayout row) {
        if (((View) row.getParent()).getVisibility() != View.VISIBLE) return null;
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i).isSelected()) return row.getChildAt(i);
        return null;
    }

    /** Where ↑ from the results lands: the filter that is set, else the first drop-down, else the search box. */
    private View browseFilterTarget() {
        View chip = null;
        for (LinearLayout row : new LinearLayout[]{browseCountryRow, recentSearchRow}) {
            if (chip == null && ((View) row.getParent()).getVisibility() == View.VISIBLE && row.getChildCount() > 0) {
                chip = selectedChip(row);
                if (chip == null) chip = row.getChildAt(0);
            }
        }
        return chip != null ? chip : searchBox;
    }

    private TextView browseChip(LinearLayout row, String tag, String label, boolean selected, Runnable onClick) {
        TextView b = text(14, TEXT, true);
        b.setText(label);
        b.setTag(tag);
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setFocusable(true);
        b.setClickable(true);
        stylePill(b);
        b.setSelected(selected);
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.rightMargin = dp(8);
        row.addView(b, lp);
        return b;
    }

    /** Rebuilds a chip row, keeping focus on the chip with the same tag. */
    private void rebuildChips(LinearLayout row, Runnable fill) {
        View f = getCurrentFocus();
        Object focusedTag = f != null && f.getParent() == row ? f.getTag() : null;
        boolean hadFocus = f != null && f.getParent() == row;
        row.removeAllViews();
        fill.run();
        if (!hadFocus) {
            // Keep the chosen chip in view (News can sit far to the right).
            row.post(() -> {
                View chosen = selectedChip(row);
                if (chosen == null || !(row.getParent() instanceof HorizontalScrollView)) return;
                HorizontalScrollView hs = (HorizontalScrollView) row.getParent();
                int w = hs.getWidth() - hs.getPaddingLeft() - hs.getPaddingRight();
                if (w <= 0 || chosen.getWidth() == 0) return; // not laid out yet
                if (chosen.getLeft() < hs.getScrollX() || chosen.getRight() > hs.getScrollX() + w) {
                    hs.scrollTo(Math.max(0, chosen.getRight() - w + dp(8)), 0);
                }
            });
            return;
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            if (java.util.Objects.equals(row.getChildAt(i).getTag(), focusedTag)) {
                row.getChildAt(i).requestFocus();
                return;
            }
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            if (row.getChildAt(i).isFocusable()) {
                row.getChildAt(i).requestFocus();
                return;
            }
        }
        filterBox(row == splitPickerFilterRow).requestFocus();
    }

    /**
     * The filters: one row of drop-downs (country, category, language, recent searches), each opening a
     * list to choose from.
     */
    private void fillBrowseChips(TvRepository.Data d, BrowseResult found, boolean pop) {
        LinearLayout row = filterRow(pop);
        String country = filterCountry(pop), category = filterCategory(pop), lang = filterLang(pop);
        boolean set = country != null || category != null || !lang.equals("any") || !filterQuery(pop).isEmpty();
        filterChips(row, country != null ? browseCountryLabel(d, country) : null, country != null, chip -> showBrowseCountries(chip, pop),
                category == null ? null : categoryLabel(category, false), chip -> showBrowseCategories(chip, found, pop),
                lang, chip -> showBroadcastLanguages(chip, true, pop), set ? () -> clearSearch(pop, row) : null, pop);
    }

    private String filterQuery(boolean pop) { return filterBox(pop).getText().toString().trim(); }

    /**
     * Clear: the search term and every filter, in Search & browse or the pop-up, TV or radio alike. Focus
     * goes back to the first filter of {@code row}.
     */
    private void clearSearch(boolean pop, LinearLayout row) {
        if (pop) setPickerQuery("");
        else {
            searchBox.setText("");
            if (pendingSearch != null) ui.removeCallbacks(pendingSearch); // the box's own delayed search
            pendingSearch = null;
        }
        if (isRadioList(pop)) {
            radioBrowse.clear();
            if (pop) pickLang = "any";
            prefs.edit().putString("set_broadcastLang", "any").apply();
            changeRadioFilter(pop);
        } else if (pop) {
            pickCountry = pickCategory = null;
            pickLang = "any";
            savePickerFilters();
            refreshSplitPickerList();
        } else {
            browseCountry = browseCategory = null;
            prefs.edit().putString("set_broadcastLang", "any").apply();
            saveBrowse();
            runSearch("");
        }
        (row.getChildCount() > 0 ? row.getChildAt(0) : filterBox(pop)).requestFocus();
        row.post(() -> ((View) row.getParent()).scrollTo(0, 0));
    }

    private void addRecentSearchesChip(LinearLayout row, boolean pop) {
        if (recentSearches(pop).isEmpty()) return;
        final TextView[] chip = {null};
        chip[0] = browseChip(row, "recent", "🕘  " + I18n.t("Recent searches") + "  ▾", false,
                () -> showRecentSearches(chip[0], pop));
    }

    /** The country drop-down: All countries, then every country with its channel count. */
    private void showBrowseCountries(View chip, boolean pop) {
        TvRepository.Data d = tv.data();
        if (d == null) return;
        String now = filterCountry(pop);
        List<String[]> items = countryItems(d, tvFiltered(d, pop, null, filterCategory(pop), filterQuery(pop), filterLang(pop)), now);
        showFilterPicker("🌍  " + I18n.t("Country"), items, 1, now == null ? "*" : now, val -> {
            String code = val.equals("*") ? null : val;
            if (pop) choosePickerCountry(code, false);
            else chooseBrowseCountry(code, false);
        }, chip);
    }

    /** The category drop-down, with how many of the current results each category has. */
    private void showBrowseCategories(View chip, BrowseResult found, boolean pop) {
        String now = filterCategory(pop);
        showFilterPicker("🏷  " + I18n.t("Category"), categoryItems(found, now), 1, now == null ? "*" : now, val -> {
            String id = val.equals("*") ? null : val;
            if (pop) choosePickerCategory(id, false);
            else chooseBrowseCategory(id, false);
        }, chip);
    }

    /** {value, label, name}: All categories, then each category with its count. */
    private List<String[]> categoryItems(BrowseResult found, String now) {
        List<String> ids = new ArrayList<>(found.categoryCounts.keySet());
        if (now != null && !ids.contains(now)) ids.add(now);
        Collections.sort(ids, (a, b) -> a.isEmpty() != b.isEmpty() ? (a.isEmpty() ? 1 : -1)
                : I18n.compare(categoryLabel(a, false), categoryLabel(b, false)));
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"*", "🏷  " + I18n.t("All categories") + Channel.KINDS + found.total, ""});
        for (String id : ids) {
            Integer n = found.categoryCounts.get(id);
            String label = categoryLabel(id, false);
            items.add(new String[]{id, label + Channel.KINDS + (n == null ? 0 : n), label});
        }
        return items;
    }

    /** The recent-searches drop-down: OK searches again, Hold OK removes one (after asking). */
    private void showRecentSearches(View chip, boolean pop) {
        List<String[]> items = new ArrayList<>();
        for (String q : recentSearches(pop)) items.add(new String[]{q, "🕘  " + q, q});
        if (items.isEmpty()) return;
        final String clearAll = "\u0000clear";
        items.add(new String[]{clearAll, "🗑  " + I18n.t("Clear all"), ""});
        listPickerLongPick = q -> {
            if (!q.equals(clearAll)) confirmRemoveRecentSearch(q, chip, pop);
        };
        showListPicker("🕘  " + I18n.t("Recent searches"), items, 0, "", q -> {
            if (q.equals(clearAll)) {
                confirmClearRecentSearches(chip, pop);
                return;
            }
            rememberSearch(q, pop);
            if (pop) {
                setPickerQuery(q);
                refreshSplitPickerList();
                if (splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
                return;
            }
            setQuery(q);
            runSearch(q);
            if (channelAdapter.getCount() > 0) channelList.requestFocus();
        }, chip);
    }

    /** Keeps the category when the country changes (Sports, then Japan), unless that country has nothing in it. */
    private String categoryFor(String country, String category) {
        TvRepository.Data d = tv.data();
        if (category == null || d == null) return category;
        for (Channel c : d.pickerSource(country, null)) if (inCategory(c, category)) return category;
        return null;
    }

    /** @param fromList chosen from the results (or the globe): the query is cleared and focus goes to the channels */
    private void chooseBrowseCountry(String code, boolean fromList) {
        browseCountry = code;
        browseCategory = categoryFor(code, browseCategory);
        saveBrowse();
        openBrowse(fromList);
    }

    private void chooseBrowseCategory(String id, boolean fromList) {
        browseCategory = id;
        saveBrowse();
        openBrowse(fromList);
    }

    private void openBrowse(boolean focusResults) {
        if (focusResults) setQuery("");
        if (currentGroup == null || currentGroup.type != Group.SEARCH) {
            for (int i = 0; i < groups.size(); i++) {
                if (groups.get(i).type != Group.SEARCH) continue;
                leftList.setSelection(i);
                openGroup(groups.get(i));
            }
        } else {
            runSearch(searchBox.getText().toString());
        }
        if (focusResults) {
            hideKeyboard();
            if (channelAdapter.getCount() > 0) {
                channelList.requestFocus();
                channelList.setSelection(Math.max(0, playingIndex(shown) + shownCountries.size()));
            } else {
                browseFilterTarget().requestFocus();
            }
        }
    }

    /** Sets the search text without starting another search. */
    private void setQuery(String q) {
        searchBox.setText(q);
        searchBox.setSelection(q.length());
        if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
        pendingSearch = null;
    }

    private boolean pickerFiltersChanged;

    private void savePickerFilters() {
        if (!splitPickerRadio) {
            browseCountry = pickCountry;
            browseCategory = pickCategory;
            saveBrowse();
        }
        prefs.edit().putString("set_broadcastLang", pickLang).apply();
        pickerFiltersChanged = true;
    }

    private void saveBrowse() {
        statePrefs.edit().putString("browseCountry", browseCountry == null ? "" : browseCountry)
                .putString("browseCategory", browseCategory == null ? "-" : browseCategory).apply();
    }

    private void loadBrowse() {
        String country = statePrefs.getString("browseCountry", null);
        browseCountry = country == null || country.isEmpty() ? null : country;
        String category = statePrefs.getString("browseCategory", "-");
        browseCategory = "-".equals(category) ? null : category;
    }

    private static List<String> stringList(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) if (!a.optString(i).isEmpty()) out.add(a.optString(i));
        } catch (JSONException ignored) {
        }
        return out;
    }

    /** Recent searches kept for TV and radio together. */
    private int recentSearchCount() {
        return stringList(statePrefs.getString("recentSearchesTv", null)).size()
                + stringList(statePrefs.getString("recentSearchesRadio", null)).size();
    }

    private String recentSearchKey(boolean pop) {
        return isRadioList(pop) ? "recentSearchesRadio" : "recentSearchesTv";
    }

    private List<String> recentSearches(boolean pop) {
        return stringList(statePrefs.getString(recentSearchKey(pop), null));
    }

    /** Recent searches, newest first, so a search can be repeated with OK instead of typing it again. */
    static List<String> addRecentSearch(List<String> list, String query, int max) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return list;
        List<String> out = new ArrayList<>();
        out.add(q);
        for (String s : list) if (!s.equalsIgnoreCase(q) && out.size() < max) out.add(s);
        return out;
    }

    private void rememberSearch(String query) {
        rememberSearch(query, false);
    }

    private void rememberSearch(String query, boolean pop) {
        List<String> list = addRecentSearch(recentSearches(pop), query, MAX_RECENT_SEARCHES);
        statePrefs.edit().putString(recentSearchKey(pop), new JSONArray(list).toString()).apply();
    }

    private void fillRecentSearches(String q) {
        // TV keeps its recent searches in the filter row (a drop-down there); radio has a row of its own.
        boolean show = radioMode;
        if (!show && recentSearchRow.findFocus() != null) searchBox.requestFocus();
        setChipRowVisible(recentSearchRow, show);
        if (!show) return;
        radioFilterChips(recentSearchRow, false);
    }

    private Group radioCountry() {
        for (Group g : radioCountries) if (g.id.equals(radioBrowse.country())) return g;
        return null;
    }

    private void changeRadioFilter(boolean pop) {
        if (pop) {
            pickerFiltersChanged = true;
            refreshSplitPickerList();
        } else runSearch(searchBox.getText().toString());
    }

    private void radioFilterChips(LinearLayout row, boolean pop) {
        String lang = filterLang(pop), genre = radioBrowse.genre();
        Group country = radioCountry();
        boolean set = country != null || genre != null || !lang.equals("any") || !filterQuery(pop).isEmpty();
        filterChips(row, country == null ? null : country.label, country != null, chip -> showRadioCountries(chip, pop),
                genre == null ? null : categoryLabel(genre, true), chip -> showRadioGenres(chip, pop),
                lang, chip -> showBroadcastLanguages(chip, false, pop), set ? () -> clearSearch(pop, row) : null, pop);
    }

    private void showRadioCountries(View chip, boolean pop) {
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"*", "🌍  " + I18n.t("All countries"), ""});
        String query = filterQuery(pop);
        for (Group g : radioCountries) {
            int count = radioCountryCount(g, query);
            items.add(new String[]{g.id, g.label + (count > 0 ? Channel.KINDS + count : ""), g.name()});
        }
        String now = radioBrowse.country();
        showFilterPicker("🌍  " + I18n.t("Country"), items, 1, now == null ? "*" : now, value -> {
            radioBrowse.country(value.equals("*") ? null : value);
            changeRadioFilter(pop);
        }, chip);
    }

    private void showRadioGenres(View chip, boolean pop) {
        String now = radioBrowse.genre();
        List<String[]> items = radioGenreItems(radioBrowse.query(filterQuery(pop), broadcastLang()),
                pop ? pickerRadioBase : browseRadioBase);
        showFilterPicker("🏷  " + I18n.t("Category"), items, 1, now == null ? "*" : now, value -> {
            radioBrowse.genre(value.equals("*") ? null : value);
            changeRadioFilter(pop);
        }, chip);
    }

    /**
     * The stations a radio list has loaded before its genre and name search are applied, so the genre
     * picker can count what each genre would show. One for Search & browse and one for the pop-up.
     */
    private static final class RadioBase {
        String source = "";
        boolean complete;
        final Map<String, Channel> stations = new java.util.LinkedHashMap<>();

        void start(String from) {
            if (from.equals(source)) return; // a reload of the same stations keeps what is known
            source = from;
            stations.clear();
            complete = false;
        }

        void add(String from, List<Channel> page) {
            if (!from.equals(source)) return;
            for (Channel c : page) stations.putIfAbsent(c.key(), c);
        }

        void done(String from) {
            if (from.equals(source)) complete = true;
        }
    }

    private final RadioBase browseRadioBase = new RadioBase(), pickerRadioBase = new RadioBase();

    private java.util.function.Consumer<List<Channel>> feed(RadioBase base, String from) {
        return added -> {
            List<Channel> copy = new ArrayList<>(added);
            postUi(() -> base.add(from, copy));
        };
    }

    /**
     * {value, label, name}: All categories, then the genres A to Z. Once the list in use has loaded completely,
     * each genre shows how many stations it would list, and genres with none are left out.
     */
    private List<String[]> radioGenreItems(RadioBrowse.Query query, RadioBase base) {
        boolean counted = query != null && base != null && base.complete && query.source().equals(base.source);
        List<Channel> all = counted ? filterChannels(query.withGenre(null).filter(
                new ArrayList<>(base.stations.values())), true, query.language, current()) : null;
        int[] counts = counted ? RadioGenres.count(all) : null;
        String now = radioBrowse.genre();
        List<String[]> items = new ArrayList<>();
        for (int i = 0; i < RADIO_GENRES.length; i++) {
            String[] genre = RADIO_GENRES[i];
            String label = I18n.t(genre[1]);
            if (!counted) {
                items.add(new String[]{genre[0], label, label});
                continue;
            }
            int n = counts[i];
            if (n == 0 && !genre[0].equals(now)) continue;
            items.add(new String[]{genre[0], label + Channel.KINDS + n, label});
        }
        items.sort((a, b) -> I18n.compare(a[2], b[2]));
        items.add(0, new String[]{"*", "🏷  " + I18n.t("All categories")
                + (counted ? Channel.KINDS + all.size() : ""), ""});
        return items;
    }

    /** Shows the recent searches again after one was added or removed. */
    private void refreshRecentSearches(boolean pop) {
        if (pop) {
            refreshSplitPickerList();
            return;
        }
        String q = searchBox.getText().toString().trim();
        if (radioMode) fillRecentSearches(q);
        else if (currentGroup != null && currentGroup.type == Group.SEARCH) browseTv(q);
    }

    /** The Cancel row at the bottom of a pop-up list. */
    private static String[] cancelItem() {
        return new String[]{"cancel", "      " + I18n.t("Cancel"), ""};
    }

    /** Asks before something that can't be undone: the action, or Cancel. */
    private void confirm(String question, String action, View from, Runnable then) {
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"yes", "🗑  " + action, ""});
        items.add(cancelItem());
        showListPicker(question, items, 0, "", val -> {
            if (val.equals("yes")) then.run();
        }, from);
    }

    /** Clear all, at the bottom of the recent searches: asks first. */
    private void confirmClearRecentSearches(View chip, boolean pop) {
        confirm(I18n.t("Clear all recent searches?"), I18n.t("Clear all"), chip, () -> {
            statePrefs.edit().remove(recentSearchKey(pop)).apply();
            refreshRecentSearches(pop);
            if (chip.getParent() == null) filterBox(pop).requestFocus();
        });
    }

    /** Hold OK on a recent search: asks first, then removes it. */
    private void confirmRemoveRecentSearch(String s, View chip, boolean pop) {
        confirm(I18n.f("Remove “%s” from recent searches?", s), I18n.t("Remove"), chip, () -> {
            List<String> left = recentSearches(pop);
            left.remove(s);
            statePrefs.edit().putString(recentSearchKey(pop), new JSONArray(left).toString()).apply();
            refreshRecentSearches(pop);
        });
    }

    /** Countries in the current menu whose name contains the query, or whose code equals it (e.g. "uk"). */
    private List<Group> matchCountries(String q) {
        String nq = norm(q);
        List<Group> out = new ArrayList<>();
        if (nq.isEmpty() || radioBrowse.country() != null) return out; // a search keeps to the country chosen
        for (Group g : radioCountries) {
            // The shown (possibly translated) name, the English name, or the code all match.
            if (I18n.countryMatches(g.id, g.name(), nq)) {
                out.add(g);
            }
        }
        return out;
    }

    /** A country row's label without its leading flag, e.g. "🇩🇪  Germany" → "Germany". */
    private void setChannels(String title, List<Channel> list, String emptyMessage) {
        setResults(title, null, list, emptyMessage);
    }

    /** Groups, Recent and your own channels: they always show everything. */
    private boolean userList() {
        return currentGroup != null && (currentGroup.type == Group.GROUPS
                || currentGroup.type == Group.RECENT || currentGroup.type == Group.CUSTOM);
    }

    private List<Channel> filterDisplayChannels(List<Channel> list) {
        if (list == null) return null;
        if (userList()) return list;
        return filterChannels(list, radioMode, popularList() ? "any" : broadcastLang(), current()); // worldwide: every language
    }

    /** Leaves out what Settings hides and other languages; keep is shown whatever the settings say. */
    private List<Channel> filterChannels(List<Channel> list, boolean radioList, String bLang, Channel keep) {
        boolean hideGeo = !radioList && on("hideGeo", false);
        boolean hideFailed = on("hideFailed", false);
        boolean language = !"any".equals(bLang);
        if (!hideGeo && !hideFailed && !language) return list;
        List<Channel> matching = new ArrayList<>();
        for (Channel c : list) {
            if (hideGeo && c.allGeoBlocked()) continue;
            if (c != keep && ((language && !c.hasLanguage(bLang)) || (hideFailed && stats.recentlyFailed(c)))) continue;
            matching.add(c);
        }
        return matching;
    }

    private void setResults(String title, List<Group> countries, List<Channel> list, String emptyMessage) {
        list = filterDisplayChannels(list);
        if (list != null && sortableGroup()) {
            list = new ArrayList<>(list); // never reorder the repository's own list
            sortForDisplay(list);
        }
        shownCountries = countries != null ? countries : new ArrayList<>();
        // Search & browse again (another search or filter): what plays from it changes channel through the new
        // results, once there are some; a list still loading, or another list, leaves it where it was.
        List<Channel> next = list != null ? list : new ArrayList<>();
        boolean again = currentGroup != null && currentGroup == shownGroup && currentGroup.type == Group.SEARCH;
        shownGroup = currentGroup;
        if (!again) {
            followFrom = null;
            shown = next;
        } else if (next.isEmpty()) {
            if (followFrom == null && playingFrom(shown)) followFrom = shown; // kept only while something plays from it
            shown = next;
        } else {
            replaceShown(next);
        }
        resultsTitle = title;
        loadingMore = false;
        int nc = shownCountries.size();
        updateTitle();
        emptyText.setText(emptyMessage);
        channelAdapter.notifyDataSetChanged();
        int idx = checkPlayingRow();
        if (idx >= 0) {
            channelList.setSelection(idx + nc);
        } else {
            channelList.setSelection(0);
        }
        updateHints(getCurrentFocus());
        if (focusChannelsWhenLoaded && channelAdapter.getCount() > 0 && !fullscreen && !anyOverlayShowing()) {
            focusChannelsWhenLoaded = false;
            channelList.requestFocus();
        }
    }

    /** Kept short so a long count never squeezes the title down to "…". */
    private static String listCount(List<Group> rows, List<Channel> channels) {
        int countries = 0;
        for (Group g : rows) if (g.type == Group.COUNTRY) countries++;
        String count = countries == 0 ? "" : countries == 1 ? I18n.t("1 country") : I18n.f("%d countries", countries);
        return channels.isEmpty() ? count : count + (count.isEmpty() ? "" : Channel.KINDS_TIGHT) + channels.size();
    }

    private void updateTitle() {
        String count = listCount(shownCountries, shown);
        if (loadingMore && !shown.isEmpty()) count += Channel.KINDS + I18n.t("loading more…");
        middleTitle.setText(resultsTitle);
        middleCount.setText(count);
    }

    /** Show radio pages as they arrive and retain the selected station across sorted merges. */
    private void loadPaged(int token, String title, List<Group> countries, RadioBrowse.Query job, String emptyMessage) {
        setResults(title, countries, new ArrayList<>(), I18n.t("Loading…"));
        loadingMore = true;
        final boolean[] first = {true}; // touched only on the UI thread
        runBg(() -> {
            String err = null;
            try {
                String from = job.source();
                postUi(() -> browseRadioBase.start(from));
                job.load(radio, added -> {
                    if (token != loadToken) return false; // user moved on; stop downloading
                    final List<Channel> page = added;
                    postUi(() -> {
                        if (token != loadToken) return;
                        if (first[0]) {
                            first[0] = false;
                            setResults(title, countries, page, emptyMessage);
                            loadingMore = true;
                            updateTitle();
                        } else if (!page.isEmpty()) {
                            List<Channel> filtered = filterDisplayChannels(page);
                            if (filtered == null || filtered.isEmpty()) return;
                            int sel = channelList.getSelectedItemPosition() - shownCountries.size();
                            Channel keep = sel >= 0 && sel < shown.size() ? shown.get(sel) : null;
                            // Merge each page into the sorted list: re-sorting thousands of stations on
                            // every page froze the screen while a video was playing.
                            replaceShown(withPage(shown, filtered));
                            if (sortableGroup()) {
                                int idx = keep != null ? shown.indexOf(keep) : -1;
                                if (idx >= 0) channelList.setSelection(idx + shownCountries.size());
                            }
                            checkPlayingRow();
                            channelAdapter.notifyDataSetChanged();
                            updateTitle();
                        }
                    });
                    return true;
                }, feed(browseRadioBase, from));
            } catch (Exception e) {
                err = I18n.t("Couldn't load this list.\nCheck the internet connection and try again.");
            }
            final String fe = err;
            postUi(() -> {
                if (token != loadToken) return;
                if (fe == null) browseRadioBase.done(job.source());
                if (first[0]) {
                    first[0] = false;
                    setResults(title, countries, new ArrayList<>(), fe != null ? fe : emptyMessage);
                } else {
                    loadingMore = false;
                    updateTitle();
                    if (fe == null && job.country != null && job.search.isEmpty() && job.genre == null) {
                        radioCounts.put(radioCountKey(job.country), shown.size());
                    }
                    if (fe != null) toast(I18n.t("Couldn't load the rest of this list"));
                }
            });
        });
    }

    // ------------------------------------------------------------------ category filter

    private static final String[] BROADCAST_LANG_CODES = {
            "ar", "bn", "zh", "cs", "da", "nl", "en", "fa", "fi", "fr", "de", "el", "he", "hi",
            "hu", "id", "it", "ja", "ko", "ms", "no", "pl", "pt", "ro", "ru", "es", "sv", "ta",
            "te", "th", "tr", "uk", "ur", "vi",
    };

    private static String broadcastLangName(String code) {
        if (code == null || code.equals("any")) return I18n.t("Any");
        String name = languageName(code);
        return name.isEmpty() ? code : name;
    }

    /** A language's name in the menu language ("en-US" and "eng" are English too), or "" when unknown. */
    static String languageName(String tag) {
        if (tag == null || tag.isEmpty() || tag.equals("und")) return "";
        String name = Locale.forLanguageTag(tag).getDisplayLanguage(I18n.locale());
        if (name == null || name.isEmpty()) return "";
        return name.substring(0, 1).toUpperCase(I18n.locale()) + name.substring(1);
    }

    /**
     * The language filter in Search & browse, as an ISO 639-1 code, or "any". "device" and "menu" follow the TV's
     * language and WorldTV's menu language.
     */
    private String broadcastLang() {
        return resolveBroadcastLang(setting("broadcastLang", "any"));
    }

    private static String resolveBroadcastLang(String value) {
        return resolveBroadcastLang(value, deviceLanguage(), I18n.locale().getLanguage());
    }

    static String resolveBroadcastLang(String value, String device, String menu) {
        String code = "device".equals(value) ? device : "menu".equals(value) ? menu : value;
        if (code == null || code.isEmpty()) return "any";
        code = code.toLowerCase(Locale.ROOT);
        // Java's old codes for Hebrew, Indonesian and Yiddish.
        return code.equals("iw") ? "he" : code.equals("in") ? "id" : code.equals("ji") ? "yi" : code;
    }

    /** The TV's own language, whatever WorldTV's menus are set to. */
    private static String deviceLanguage() {
        android.os.LocaleList l = android.content.res.Resources.getSystem().getConfiguration().getLocales();
        return l.isEmpty() ? Locale.getDefault().getLanguage() : l.get(0).getLanguage();
    }

    private String broadcastLangLabel(String value) {
        if ("device".equals(value) || "menu".equals(value)) {
            return I18n.t("device".equals(value) ? "Device language" : "Same as the menus")
                    + Channel.KINDS + broadcastLangName(resolveBroadcastLang(value));
        }
        return "any".equals(value) ? I18n.t("All languages") : broadcastLangName(value);
    }

    /**
     * Language choices for both guides and their playback pickers.
     *
     * @param browse from Search & browse: counts the channels each language has in the country and category
     *               chosen there, and leaves out languages without any
     * @param pop    from the channel pop-up, whose choice is its own
     */
    private void showBroadcastLanguages(View returnTo, boolean browse, boolean pop) {
        String value = pop ? pickLang : setting("broadcastLang", "any");
        showFilterPicker("🗣  " + I18n.t("Broadcast language"), broadcastLanguages(browse, pop), 3, value, val -> {
            if (val.equals(value)) return;
            if (pop) {
                pickLang = val;
                savePickerFilters();
                refreshSplitPickerList();
                return;
            }
            setBroadcastLanguage(val);
        }, returnTo);
    }

    private void setBroadcastLanguage(String val) {
        prefs.edit().putString("set_broadcastLang", val).apply();
        reopenCurrentGroup();
        refreshGlobe();
        if (guideShowing()) listGuide();
    }

    /** {value, label, name}: any, the TV's, the menu's, then every language. */
    private List<String[]> broadcastLanguages(boolean browse, boolean pop) {
        String value = pop ? pickLang : setting("broadcastLang", "any");
        if (!browse) return languageItems(null, value);
        TvRepository.Data d = tv.data();
        if (d == null) return languageItems(new ArrayList<>(), value);
        // Every language is counted: the one chosen is what this list changes.
        return languageItems(tvFiltered(d, pop, filterCountry(pop), filterCategory(pop), filterBox(pop).getText().toString().trim(), "any"), value);
    }

    /** @param counted the channels to count by language, leaving out languages without any; null for all languages, without counts */
    private List<String[]> languageItems(List<Channel> counted, String value) {
        boolean browse = counted != null;
        int total = browse ? counted.size() : 0;
        Map<String, Integer> counts = new HashMap<>();
        if (browse) {
            for (Channel c : counted) {
                for (String l : c.languages) if (l != null && !l.isEmpty()) counts.merge(l.toLowerCase(Locale.ROOT), 1, Integer::sum);
            }
        }
        java.util.Set<String> codes = new java.util.HashSet<>(counts.keySet());
        if (!browse) codes.addAll(Arrays.asList(BROADCAST_LANG_CODES));
        String resolved = resolveBroadcastLang(value);
        if (!resolved.equals("any")) codes.add(resolved);
        List<String[]> langs = new ArrayList<>();
        for (String code : codes) {
            String name = broadcastLangName(code);
            Integer n = counts.get(code);
            langs.add(new String[]{code, browse ? name + Channel.KINDS + (n == null ? 0 : n) : name, name});
        }
        Collections.sort(langs, (x, y) -> I18n.compare(x[2], y[2]));
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"any", "🌐  " + I18n.t("All languages") + (browse ? Channel.KINDS + total : ""), ""});
        items.add(new String[]{"device", "📺  " + broadcastLangLabel("device"), ""});
        items.add(new String[]{"menu", "💬  " + broadcastLangLabel("menu"), ""});
        items.addAll(langs);
        return items;
    }

    /** Shows the current list again after a filter setting changed. */
    private void reopenCurrentGroup() {
        if (currentGroup == null) return;
        if (currentGroup.type == Group.SEARCH) {
            runSearch(searchBox.getText().toString());
            return;
        }
        Group g = currentGroup;
        currentGroup = null;
        openGroup(g);
    }

    private boolean inCategory(Channel c, String key) {
        if (key == null) return true;
        if (c.radio) return RadioGenres.matches(c.genreMask, key);
        boolean other = true;
        for (String id : c.categories) {
            if (id == null || id.isEmpty()) continue;
            if (id.equals(key)) return true;
            other = false;
        }
        return other && key.isEmpty();
    }

    /** Whether the filters are a radio list's: the pop-up's follow what plays in it, not the mode browsed. */
    private boolean isRadioList(boolean pop) {
        return pop ? splitPickerRadio : radioMode;
    }

    private String categoryLabel(String key) {
        return categoryLabel(key, radioMode);
    }

    private String categoryLabel(String key, boolean radioList) {
        TvRepository.Data d = radioList ? null : tv.data();
        return categoryLabel(key, radioList, d == null ? Collections.emptyList() : d.categories);
    }

    /** A category's name: a radio genre's, or a TV category's from the channel list. */
    static String categoryLabel(String key, boolean radioList, List<Group> tvCategories) {
        if (key.isEmpty()) return I18n.t("Other");
        if (radioList) {
            for (String[] g : RADIO_GENRES) if (g[0].equals(key)) return I18n.t(g[1]);
        } else {
            for (Group g : tvCategories) if (g.id.equals(key)) return g.label;
        }
        return key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
    }

    /** Into Search & browse without the keyboard: the results first, else the chips, else the box. */
    private void enterBrowse() {
        if (channelAdapter.getCount() > 0) {
            channelList.requestFocus();
            return;
        }
        View chip = selectedChip(browseCountryRow);
        if (radioMode) browseFilterTarget().requestFocus();
        else if (chip != null) chip.requestFocus();
        else focusLeft();
        if (radioMode && channelAdapter.getCount() == 0 && loadingMore) {
            focusChannelsWhenLoaded = true; // radio results arrive later
        }
    }

    /** @param keyboard the remote's Search key: straight to typing. The 🔍 button just opens the page. */
    private void openSearch(boolean keyboard) {
        if (fullscreen) return;
        focusChannelsWhenLoaded = false;
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            if (g.type != Group.SEARCH) continue;
            leftList.setSelection(i);
            if (g != currentGroup) openGroup(g);
            else leftList.setItemChecked(i, true);
            if (keyboard) focusSearchBox();
            else enterBrowse();
            return;
        }
    }

    private void focusSearchBox() {
        // A new search starts empty (TV keyboards ignore a selection, so typing appended to the old one);
        // the previous one stays a press away in Recent searches.
        String old = searchBox.getText().toString().trim();
        if (!old.isEmpty() && currentGroup != null && currentGroup.type == Group.SEARCH) {
            rememberSearch(old);
            setQuery("");
            runSearch("");
        }
        focusField(searchBox);
    }

    /** Search results and the globe feed the same country drop-down. */
    private void openCountry(Group g) {
        if (!radioMode) {
            chooseBrowseCountry(g.id, true);
            return;
        }
        radioBrowse.country(g.id);
        focusChannelsWhenLoaded = true;
        openBrowse(true);
    }

    /** The channel's row: the one tied to the same stream if there is one (a group can hold several), else its first. */
    private static int indexOf(List<Channel> list, Channel c) {
        if (c == null || list == null) return -1;
        String key = c.key(), exact = ChannelGroups.entryKey(c);
        int first = -1;
        for (int i = 0; i < list.size(); i++) {
            Channel x = list.get(i);
            if (!x.key().equals(key)) continue;
            if (first < 0) first = i;
            if (x == c || ChannelGroups.entryKey(x).equals(exact)) return i;
        }
        return first;
    }

    /** Set by "Refresh lists now" in radio mode: the TV list downloads afresh on the next switch to TV. */
    private boolean tvRefreshPending;

    /** Settings, Refresh lists now: fresh TV and radio lists, ignoring the refresh interval. */
    private void refreshAllNow() {
        radio.clear();
        if (radioMode) tvRefreshPending = true;
        refresh();
    }

    private void refresh() {
        if (radioMode) {
            radio.clear();
            busy.start("radio", I18n.t("Updating the stations…"));
            buildRadioGroups();
        } else {
            startTvLoad(true);
        }
    }

    /** A random index, skipping the ones tried, recent failures, hidden region-locked ones and what is on screen already. */
    private int randomPick(List<Channel> l, java.util.Set<String> tried) {
        List<Integer> fresh = new ArrayList<>();
        List<Integer> untried = new ArrayList<>();
        boolean hideGeo = on("hideGeo", false);
        java.util.Set<String> onScreen = multiView() || splitPickerAdding && splitPickerShowing() ? channelsOnScreen() : null;
        for (int i = 0; i < l.size(); i++) {
            Channel c = l.get(i);
            if (tried.contains(c.key()) || (onScreen != null && !canAddStream(c, onScreen))) continue;
            if (hideGeo && c.allGeoBlocked()) continue;
            untried.add(i);
            if (!stats.recentlyFailed(c)) fresh.add(i);
        }
        if (!fresh.isEmpty()) return fresh.get(random.nextInt(fresh.size()));
        // With Hide streams that failed on, a recent failure is never picked.
        if (!untried.isEmpty() && !on("hideFailed", false)) return untried.get(random.nextInt(untried.size()));
        return -1;
    }

    /** Random: plays something from these, the list on screen, and keeps picking until a stream actually plays. */
    private void playRandom(List<Channel> from) {
        String problem = randomProblem(from, from.isEmpty() ? radioMode : from.get(0).radio);
        if (problem != null) {
            toast(problem);
            return;
        }
        active().playRandom(from);
        if (!fullscreen) enterFullscreen();
    }

    /**
     * Random in Search & browse or the pop-up picks from the list in use. For radio with no search, page or
     * filter, that list is only a start, so it picks from the popular stations instead.
     */
    private boolean randomFromPopular(boolean radio, boolean searched) {
        return radio && !searched && radioBrowse.country() == null && radioBrowse.genre() == null;
    }

    /** Why Random can't play anything from these, or null when it can. */
    private String randomProblem(List<Channel> from, boolean radio) {
        if (from.isEmpty()) {
            return I18n.t(radio ? "No stations found." : tv.data() == null ? "The channel list is still loading" : "No channels here.");
        }
        if (randomPick(from, Collections.emptySet()) < 0) return I18n.t(radio ? "No stations found." : "No more channels available");
        return null;
    }

    /** Random for radio: from the stations listed, or from the popular ones while nothing is. */
    private void playRandomStation(List<Channel> listed) {
        if (!listed.isEmpty()) {
            playRandom(listed);
            return;
        }
        String lang = broadcastLang();
        int token = loadToken;
        runBg(() -> {
            List<Channel> found;
            try {
                found = lang.equals("any") ? radio.popular() : radio.byLanguage(lang);
            } catch (IOException e) {
                found = null;
            }
            List<Channel> result = found;
            postUi(() -> {
                if (stopped || !radioMode || token != loadToken) return; // moved on meanwhile
                if (result == null) toast(I18n.t("Couldn't reach the radio directory"));
                else playRandom(filterChannels(result, true, lang, null));
            });
        });
    }

    private void resumeLastChannel() {
        String json = statePrefs.getString("last", null);
        if (json == null) json = prefs.getString("last", null);
        if (json == null || (leftOff != null && !leftOff.optBoolean("playing"))) return;
        boolean full = leftOff != null && leftOff.optBoolean("full") && !reopeningSettings;
        try {
            Channel c = Channel.fromJsonWithStream(new JSONObject(json));
            if (c.sources.isEmpty()) return;
            if (c.radio != radioMode && !startsWhereLeft()) return;
            int idx = c.radio == radioMode ? indexOf(shown, c) : -1;
            if (idx >= 0) play(shown, idx, full);
            else play(Collections.singletonList(c), 0, full);
            if (full) reopenPanes(leftOff);
        } catch (Exception ignored) {
        }
    }

    private boolean startsWhereLeft() {
        String mode = setting("startMode", "left");
        return !mode.equals("tv") && !mode.equals("radio"); // "last" of older versions too
    }

    /** What was on screen when WorldTV was left, while it starts again; null otherwise. */
    private JSONObject leftOff;

    /** Notes the open list, full screen and the panes, for Start in → Where you left off. The channel and mode are kept anyway. */
    private void saveLeftOff() {
        if (currentGroup == null || !resumedLast) return; // still starting: there is nothing new to note
        try {
            JSONObject o = new JSONObject().put("list", currentGroup.id).put("radio", radioMode).put("full", fullscreen)
                    .put("guide", guideShowing() || guideReturn)
                    .put("playing", current() != null);
            if (currentGroup.type == Group.SEARCH) o.put("search", searchBox.getText().toString().trim());
            int row = channelList.getSelectedItemPosition() - shownCountries.size();
            if (channelList.hasFocus()) o.put("row", row >= 0 && row < shown.size() ? ChannelGroups.entryKey(shown.get(row)) : "");
            if (multiView()) {
                org.json.JSONArray others = new org.json.JSONArray();
                for (int i = 1; i < splitCount; i++) {
                    others.put(panes[i].channel.toJsonWithStream());
                }
                o.put("panes", others).put("active", splitActive).put("large", multiLayout.largeSlot());
            }
            statePrefs.edit().putString("leftOff", o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    /** Used once: if it should ever keep WorldTV from starting, the next start is a plain one. */
    private JSONObject takeLeftOff() {
        String json = statePrefs.getString("leftOff", null);
        if (json == null) return null;
        statePrefs.edit().remove("leftOff").apply();
        if (!startsWhereLeft()) return null;
        try {
            return new JSONObject(json);
        } catch (JSONException e) {
            return null;
        }
    }

    private void reopenPanes(JSONObject left) throws JSONException {
        org.json.JSONArray others = left.optJSONArray("panes");
        for (int i = 0; others != null && i < others.length(); i++) {
            Channel c = Channel.fromJsonWithStream(others.getJSONObject(i));
            int at = indexOf(shown, c);
            if (at >= 0 && java.util.Objects.equals(shown.get(at).groupStreamUrl(), c.groupStreamUrl())) addMultiViewStream(shown, at);
            else addMultiViewStream(Collections.singletonList(c), 0);
        }
        if (!multiView()) return;
        int large = left.optInt("large", -1);
        multiLayout.select(large < splitCount ? large : -1);
        splitActive = Math.max(0, Math.min(left.optInt("active"), splitCount - 1));
        layoutPlayer();
        applyVolume();
        showSplitBar();
    }

    /** Puts the highlight back on the row it was on. */
    private void reopenRow(JSONObject left) {
        if (fullscreen || reopeningSettings || !left.has("row")) return;
        if (channelAdapter.getCount() == 0) {
            focusChannelsWhenLoaded = true; // radio lists arrive a moment later
            return;
        }
        // The channel, and in a group the stream the row was (older versions saved only the channel).
        String saved = left.optString("row");
        int row = -1;
        for (int i = 0; i < shown.size() && row < 0; i++) if (ChannelGroups.entryKey(shown.get(i)).equals(saved)) row = i;
        if (row < 0) row = indexOfKey(shown, saved.split("\n", 2)[0]);
        channelList.requestFocus();
        channelList.setSelection(row < 0 ? 0 : row + shownCountries.size());
    }

    // ------------------------------------------------------------------ groups

    /** The group open in the Groups tab, on the main page and in the pop-up. */
    private String pageGroup, pickGroup;

    /** The one open, or the first when it's gone; null when there are none. */
    private String openGroupName(boolean pop) {
        List<String> names = channelGroups.names(isRadioList(pop));
        String name = pop ? pickGroup : pageGroup != null ? pageGroup : statePrefs.getString("group", null);
        return name != null && names.contains(name) ? name : names.isEmpty() ? null : names.get(0);
    }

    /** The group's channels that the page or the pop-up shows. */
    private List<Channel> groupChannels(String name, boolean pop) {
        List<Channel> out = channelGroups.list(name, isRadioList(pop));
        if (pop) leaveOutPlaying(out);
        return out;
    }

    private void chooseGroup(String name, boolean pop) {
        if (pop) {
            pickGroup = name;
            refreshSplitPickerList();
        } else {
            pageGroup = name;
            statePrefs.edit().putString("group", name).apply();
            showGroupPage();
        }
    }

    // ------------------------------------------------------------------ the program guide

    /**
     * The Guide is a page of its own: channels down the side, their programs along a time line, what's highlighted
     * at the top and what's playing in the corner (the panes lie behind this page, which has no background there).
     */
    private LinearLayout guidePage, guideFilters;
    private View guideSlot;
    private TextView guideProgram, guideWhen, guideDescription, guideDay, guideEmpty;
    private GuideTimeline guideTimes;
    private ListView guideList;
    private List<Channel> guideChannels = new ArrayList<>();
    /** Every channel with a guide, before the filters. */
    private List<Channel> guideAll = new ArrayList<>();
    /**
     * The Guide's own country and category, kept between sessions: with Search & browse's it would be empty
     * after browsing a country without guides. The language is the one chosen everywhere.
     */
    private String guideCountry, guideCategory;
    /** The Guide's rows → the guide of the stream each one plays. */
    private final java.util.IdentityHashMap<Channel, Guide.Ref> guideRefs = new java.util.IdentityHashMap<>();
    private java.text.DateFormat guideClock, guideDate;
    /** The time at the left edge, and the one whose programs are highlighted (never in the past). */
    private long guideFrom, guideCursor;
    /** Leaving full screen goes back to the Guide, where the channel was chosen. */
    private boolean guideReturn;
    private boolean guideToList; // just opened: the highlight goes to the list, not to a filter
    /** OK went down on this page, so letting go of it counts. */
    private final PressOrHold guideOk = new PressOrHold();
    private java.util.function.Supplier<List<String[]>> guidePicker;
    private boolean checkingGuides;
    private final Runnable guideLoaded = () -> postUi(() -> {
        if (stopped) return;
        if (guideShowing()) fillGuideSoon();
        else if (infoBar.isShown()) updateInfoProgram();
    });
    /** Guides arrive in bursts (the rows on screen ask for theirs): the Guide is filled again at most this often. */
    private final Throttle guideFills = new Throttle(150);
    private final Runnable guideFill = () -> {
        guideFills.ran(SystemClock.uptimeMillis());
        if (guideShowing() && !stopped) fillGuide();
    };

    private void fillGuideSoon() {
        long wait = guideFills.request(SystemClock.uptimeMillis());
        if (wait == 0) guideFill.run();
        else if (wait > 0) ui.postDelayed(guideFill, wait);
    }
    /** Moves the time on while the Guide is open. */
    private final Runnable guideTick = new Runnable() {
        @Override
        public void run() {
            ui.removeCallbacks(this);
            if (!guideShowing() || stopped) return;
            long now = System.currentTimeMillis();
            boolean expired = false;
            for (Guide.Ref ref : guideRefs.values()) {
                if (!guide.confirmed(ref, now) || guide.needsCheck(ref, now)) {
                    expired = true;
                    break;
                }
            }
            if (expired) fillGuide();
            else refreshGuide();
            ui.postDelayed(this, 30_000);
        }
    };

    private static final class GuideHolder {
        ImageView logo;
        TextView name, meta;
        GuideTimeline programs;
        Guide.Ref ref;
    }

    private final BaseAdapter guideAdapter = new BaseAdapter() {
        @Override public int getCount() { return guideChannels.size(); }
        @Override public Object getItem(int position) { return guideChannels.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View row, ViewGroup parent) {
            if (row == null) row = guideRow();
            GuideHolder h = (GuideHolder) row.getTag();
            Channel c = guideChannels.get(position), now = current();
            h.ref = guideRefs.get(c);
            // Each guide that arrives binds the rows again: the same text set again would start it scrolling over.
            setIfChanged(h.name, now != null && c.key().equals(now.key()) ? "▶  " + c.name : c.name);
            setIfChanged(h.meta, c.meta(guideCountry == null, guideCategory == null));
            images.load(c.logo, h.logo, 160);
            bindGuide(h);
            return row;
        }
    };

    private boolean guideShowing() {
        return guidePage != null && guidePage.getVisibility() == View.VISIBLE;
    }

    private boolean anyOverlayOverGuide() {
        return listPickerShowing() || addCustomShowing() || syncQuestionShowing() || updatePopupShowing();
    }

    private static final int GUIDE_NAMES = 230; // dp, the channel column

    /** A Guide row, and from one row to the next (with the list's divider). */
    static final int GUIDE_ROW = 48, GUIDE_ROW_STEP = GUIDE_ROW + 3;
    /** The Guide's preview picture, top right, 16:9: one row taller than it was (108 dp), so the list shows one row fewer. */
    static final int GUIDE_PREVIEW_H = 108 + GUIDE_ROW_STEP, GUIDE_PREVIEW_W = Math.round(GUIDE_PREVIEW_H * 16 / 9f);

    private void buildGuide() {
        guideClock = android.text.format.DateFormat.getTimeFormat(this);
        guideDate = new java.text.SimpleDateFormat(
                android.text.format.DateFormat.getBestDateTimePattern(I18n.locale(), "EEEdMMM"), I18n.locale());
        guidePage = vbox();
        guidePage.setPadding(dp(40), dp(22), dp(40), dp(14));
        guidePage.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        LinearLayout info = vbox();
        TextView title = text(22, TEXT, true);
        title.setText("📅  " + I18n.t("Guide"));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(title);
        LinearLayout chips = vbox();
        guideFilters = browseChipRow(chips);
        setChipRowVisible(guideFilters, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, WRAP, 1);
        hlp.leftMargin = dp(20);
        head.addView(chips, hlp);
        info.addView(head);
        guideCountry = statePrefs.getString("guideCountry", null);
        guideCategory = statePrefs.getString("guideCategory", null);
        guideProgram = marquee(text(18, TEXT, true), true);
        guideProgram.setPadding(0, dp(5), 0, dp(2));
        info.addView(guideProgram);
        guideWhen = marquee(text(13, MUTED, false), true);
        info.addView(guideWhen);
        guideDescription = marquee(text(13, TEXT, false), true);
        guideDescription.setPadding(0, dp(3), 0, 0);
        info.addView(guideDescription);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, MATCH, 1);
        ilp.rightMargin = dp(24);
        top.addView(info, ilp);
        guideSlot = new View(this);
        top.addView(guideSlot, new LinearLayout.LayoutParams(dp(GUIDE_PREVIEW_W), dp(GUIDE_PREVIEW_H)));
        guideSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (guideShowing() && !fullscreen) v.post(this::layoutPlayer);
        });
        guidePage.addView(top, new LinearLayout.LayoutParams(MATCH, dp(GUIDE_PREVIEW_H)));

        LinearLayout times = new LinearLayout(this);
        times.setGravity(Gravity.CENTER_VERTICAL);
        guideDay = text(13, MUTED, true);
        times.addView(guideDay, new LinearLayout.LayoutParams(dp(GUIDE_NAMES + 6), WRAP));
        guideTimes = new GuideTimeline(this, true, guideClock);
        times.addView(guideTimes, new LinearLayout.LayoutParams(0, dp(22), 1));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tlp.topMargin = dp(10);
        tlp.bottomMargin = dp(4);
        guidePage.addView(times, tlp);

        FrameLayout rows = new FrameLayout(this);
        guideList = list();
        guideList.setPadding(0, 0, 0, 0);
        guideList.setSelector(new ColorDrawable(Color.TRANSPARENT)); // the program has the ring, not the row
        guideList.setChoiceMode(ListView.CHOICE_MODE_NONE);
        guideList.setAdapter(guideAdapter);
        guideList.setOnItemClickListener((parent, view, position, id) -> playFromGuide(position));
        guideList.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { showGuideDetails(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { showGuideDetails(); }
        });
        rows.addView(guideList, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.TOP));
        // As many whole rows as fit, so the bottom one is never cut off; what's left stays empty below them.
        rows.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int step = guideRowStep(), whole = Math.max(step, (b - t + guideList.getDividerHeight()) / step * step - guideList.getDividerHeight());
            if (guideList.getLayoutParams().height != whole) {
                guideList.getLayoutParams().height = whole;
                v.post(guideList::requestLayout);
            }
        });
        guideEmpty = text(16, MUTED, false);
        guideEmpty.setGravity(Gravity.CENTER);
        rows.addView(guideEmpty, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        guideList.setEmptyView(guideEmpty);
        guidePage.addView(rows, new LinearLayout.LayoutParams(MATCH, 0, 1));

        TextView hint = text(12, MUTED, false);
        hint.setLineSpacing(dp(4), 1f);
        hint.setText(TextUtils.concat(
                KeyHints.row(I18n.t("▲ ▼  change channel"), I18n.t("Hold ▲ ▼  ·  jump by letter"), I18n.t("◀ ▶  ·  earlier or later programs"),
                        I18n.t("OK  ·  play in the preview"), I18n.t("OK again  ·  watch full screen")), "\n",
                KeyHints.row(I18n.t("Hold OK  ·  add to or remove from a group"), I18n.t("▲ at the top  ·  go to the filters"),
                        I18n.t("BACK  ·  close the Guide"), I18n.t("Only streams with a published program guide are listed."))));
        hint.setPadding(0, dp(8), 0, 0);
        guidePage.addView(hint);
        // In the Guide the hints fill the bottom: the pop-up goes right above them.
        hint.addOnLayoutChangeListener((v, l, t, rt, b, ol, ot, or, ob) -> {
            guideHintTop = t;
            placeBusyNote();
        });
        root.addView(guidePage, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    /**
     * ▲ ▼ in the Guide: the next row, scrolling a whole row at a time, so no row is ever cut off (the list's own
     * scrolling leaves a sliver of the row beyond in view).
     */
    private void moveGuideRow(int dir) {
        int at = guideList.getSelectedItemPosition(), next = at + dir;
        if (at < 0 || next < 0 || next >= guideAdapter.getCount()) return;
        View row = guideList.getSelectedView();
        int top = (row != null ? row.getTop() : 0) + dir * guideRowStep();
        guideList.setSelectionFromTop(next, Math.max(0, Math.min(top, guideList.getHeight() - dp(GUIDE_ROW))));
    }

    /** From one Guide row to the next, in pixels. */
    private int guideRowStep() {
        return dp(GUIDE_ROW) + guideList.getDividerHeight();
    }

    private View guideRow() {
        GuideHolder h = new GuideHolder();
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new android.widget.AbsListView.LayoutParams(MATCH, dp(GUIDE_ROW)));
        LinearLayout channel = new LinearLayout(this);
        channel.setGravity(Gravity.CENTER_VERTICAL);
        channel.setPadding(dp(8), 0, dp(8), 0);
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[]{android.R.attr.state_selected}, round(PANEL2, 0, 0));
        back.addState(new int[]{}, round(PANEL, 0, 0));
        channel.setBackground(back);
        h.logo = rowLogo();
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(50), dp(32));
        llp.rightMargin = dp(10);
        channel.addView(h.logo, llp);
        LinearLayout names = vbox();
        h.name = marquee(text(14, TEXT, true), false);
        h.meta = marquee(text(11, MUTED, false), false);
        names.addView(h.name);
        names.addView(h.meta);
        channel.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(GUIDE_NAMES), MATCH);
        clp.rightMargin = dp(6);
        row.addView(channel, clp);
        h.programs = new GuideTimeline(this, false, guideClock);
        row.addView(h.programs, new LinearLayout.LayoutParams(0, MATCH, 1));
        row.setTag(h);
        return row;
    }

    private int guideHintTop;
    private boolean guideUpdating;

    private void guideUpdating(boolean on) {
        guideUpdating = on;
        noteGuideUpdating();
    }

    /** Says guides are being downloaded, except in the Guide: its own rows say so, and the pop-up would cover them. */
    private void noteGuideUpdating() {
        if (guideUpdating && !guideShowing()) busy.start("guide", I18n.t("Updating the guide…"));
        else busy.done("guide");
    }

    private void placeBusyNote() {
        float up = guideShowing() && guideHintTop > 0 ? root.getHeight() - guideHintTop - dp(8) : 0;
        busy.setTranslationY(-up);
    }

    private void showGuide() {
        guideOk.reset();
        int row = guideList.getSelectedItemPosition();
        // Back from full screen on the same channel: the same row, program and scroll position.
        boolean same = guideReturn && current() != null && row >= 0 && row < guideChannels.size()
                && guideChannels.get(row).key().equals(current().key());
        if (!same) guideCursor = guideFrom = 0; // from now
        guideReturn = false;
        guideToList = true;
        guidePage.setVisibility(View.VISIBLE);
        noteGuideUpdating();
        placeBusyNote();
        browse.setVisibility(View.INVISIBLE); // this page is see-through, for the picture in its corner
        if (guide.hasIndex()) guide.loadIndex(guideLoaded, e -> { });
        if (!same) guideChannels = new ArrayList<>(); // the highlight starts on what's playing
        fillGuide();
        layoutPlayer();
        guideTick.run();
    }

    private void hideGuide() {
        ui.removeCallbacks(guideTick);
        ui.removeCallbacks(guideFill);
        guideFills.cancel();
        guidePage.setVisibility(View.GONE);
        noteGuideUpdating();
        // Showing it again builds these anew: thousands of channels need not stay meanwhile.
        guideRefs.clear();
        guide.forgetChannels();
        guideAll = new ArrayList<>();
        guideChannels = new ArrayList<>(); // not emptied: a pane may be playing from it
        guideAdapter.notifyDataSetChanged();
        placeBusyNote();
        browse.setVisibility(View.VISIBLE);
        layoutPlayer();
        channelAdapter.notifyDataSetChanged();
        focusLeft();
    }

    /** Verify one file at a time. Rows and all three filters share the confirmed set. */
    private void fillGuide() {
        TvRepository.Data d = tv.data();
        guideEmpty.setText(I18n.t("Loading the guide…"));
        if (d == null) return; // filled when the channel list is ready
        if (!guide.hasIndex()) {
            guide.loadIndex(() -> postUi(() -> {
                if (guideShowing()) fillGuide();
            }), e -> postUi(() -> {
                Diagnostics.log("The guide index couldn't be loaded: " + e);
                guideEmpty.setText(I18n.t("Couldn't load this list.\nCheck the internet connection and try again."));
            }));
            return;
        }
        long now = System.currentTimeMillis();
        Guide.Ref next = null;
        guideRefs.clear();
        guideAll = new ArrayList<>();
        boolean hideFailed = on("hideFailed", false);
        Channel playing = current();
        for (Channel c : guide.withGuides(d.all)) {
            List<Guide.Ref> refs = guide.refs(c.id);
            // One row a channel: its first stream with a guide that didn't fail the last time. With Hide streams
            // that failed on, the channel is left out when they all did (unless it's what's on screen).
            int stream = -1;
            Guide.Ref streamRef = null;
            for (int i = 0; i < c.sources.size(); i++) {
                boolean failing = c.sources.size() > 1 && stats.streamFailing(c, i);
                if (failing && (streamRef != null || hideFailed && !(playing != null && c.key().equals(playing.key())))) continue;
                String feed = c.sources.get(i).feed;
                Guide.Ref ref = null;
                for (Guide.Ref r : refs) {
                    if (!r.feed.equals(feed != null ? feed : "")) continue;
                    if (next == null && guide.needsCheck(r, now)) next = r;
                    if (guide.confirmed(r, now)) {
                        ref = r;
                        break;
                    }
                }
                if (ref == null) continue;
                stream = i;
                streamRef = ref;
                if (!failing) break;
            }
            if (streamRef == null) continue;
            Channel row = c.sources.size() > 1 ? c.withStream(c.sources.get(stream).url) : c;
            guideRefs.put(row, streamRef);
            guideAll.add(row);
        }
        checkingGuides = next != null;
        if (checkingGuides && guideShowing() && !stopped) guide.programs(next, guideLoaded);
        listGuide();
        if (guidePicker != null) updateGuidePicker();
    }

    private boolean guideFiltered() {
        return guideCountry != null || guideCategory != null || !broadcastLang().equals("any");
    }

    /** The Guide's channels in a country and category (null = all), with the other filters as given. */
    private List<Channel> guideMatching(String country, String category, String lang) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : filterChannels(guideAll, false, lang, null)) {
            if ((country == null || country.equals(c.country)) && inCategory(c, category)) out.add(c);
        }
        return out;
    }

    /** Lists what the filters leave. The highlight stays on its channel, or the next one that is still listed. */
    private void listGuide() {
        List<Channel> list = guideMatching(guideCountry, guideCategory, broadcastLang()), before = guideChannels;
        sortForDisplay(list);
        int row = guideList.getSelectedItemPosition(), at = -1;
        View line = guideList.getSelectedView();
        int top = line != null ? line.getTop() : 0;
        for (int i = Math.max(0, row); i < before.size() && at < 0; i++) at = indexOf(list, before.get(i));
        if (before.isEmpty()) at = indexOf(list, current());
        if (at <= 0) top = 0;
        else if (before.isEmpty() || top < guideRowStep()) top = guideRowStep(); // with the one before in view
        guideChannels = list;
        guideEmpty.setText(I18n.t(checkingGuides ? "Loading the guide…" : guideFiltered() ? "No channels match these filters" : "No channels with a guide right now."));
        guideAdapter.notifyDataSetChanged();
        guideList.setSelectionFromTop(Math.max(0, at), top);
        fillGuideFilters();
        if (!anyOverlayOverGuide() && (guideToList || !isInside(getCurrentFocus(), guideFilters))) {
            if (list.isEmpty()) focusGuideFilters(); // an empty list can't have the highlight
            else guideList.requestFocus();
        }
        if (!list.isEmpty()) guideToList = false;
        refreshGuide();
    }

    private void applyGuideAhead() {
        try {
            guide.ahead(Integer.parseInt(setting("guideHours", String.valueOf(Guide.DEFAULT_AHEAD_HOURS))));
        } catch (NumberFormatException ignored) { // a damaged backup
        }
        if (guideShowing()) fillGuide();
    }

    /** What the Guide's filter chips say: they're built again only when it changes, not each time a file arrives. */
    private String guideChipsShow;

    private void fillGuideFilters() {
        TvRepository.Data d = tv.data();
        String lang = broadcastLang();
        String country = guideCountry == null || d == null ? null : browseCountryLabel(d, guideCountry);
        String category = guideCategory == null ? null : categoryLabel(guideCategory);
        String show = country + "\n" + (guideCountry != null) + "\n" + category + "\n" + lang + "\n" + I18n.locale();
        if (show.equals(guideChipsShow) && guideFilters.getChildCount() > 0) return;
        guideChipsShow = show;
        filterChips(guideFilters, country, guideCountry != null,
                this::showGuideCountries, category, this::showGuideCategories,
                lang, this::showGuideLanguages, !guideFiltered() ? null : () -> {
                    setGuideFilters(null, null);
                    setBroadcastLanguage("any"); // lists the Guide again
                }, null);
    }

    private void setGuideFilters(String country, String category) {
        guideCountry = country;
        guideCategory = category;
        statePrefs.edit().putString("guideCountry", country).putString("guideCategory", category).apply();
    }

    /** Keep focus on the same choice as new schedules add countries, categories or languages. */
    private void updateGuidePicker() {
        int pos = listPickerList.getSelectedItemPosition();
        String key = pos >= 0 && pos < listPickerItems.size() ? listPickerItems.get(pos)[0] : null;
        View row = listPickerList.getSelectedView();
        int top = row == null ? 0 : row.getTop();
        List<String[]> items = guidePicker.get();
        listPickerItems.clear();
        listPickerItems.addAll(items);
        int fixed = guidePickerFixed;
        listPickerFixed = items.size() - fixed > 12 ? fixed : -1;
        listPickerHint.setText(KeyHints.row(listPickerFixed < 0 ? null : I18n.t("◀ ▶ / hold ▲ ▼  jump by letter"),
                I18n.t("OK  select  ·  BACK  cancel"), null));
        listPickerAdapter.notifyDataSetChanged();
        for (int i = 0; i < items.size(); i++) if (items.get(i)[0].equals(key)) {
            listPickerList.setSelectionFromTop(i, top);
            break;
        }
    }

    private int guidePickerFixed;

    private List<String[]> guideCountries() {
        return countryItems(tv.data(), guideMatching(null, guideCategory, broadcastLang()), guideCountry);
    }

    /**
     * {value, label, name}: All countries, then each country with how many of {@code matching} it has. Countries
     * without any are left out, as in the category and language lists; the one chosen stays, with 0.
     */
    static List<String[]> countryItems(TvRepository.Data d, List<Channel> matching, String now) {
        Map<String, Integer> counts = new HashMap<>();
        for (Channel c : matching) counts.merge(c.country, 1, Integer::sum);
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"*", "🌍  " + I18n.t("All countries") + Channel.KINDS + matching.size(), ""});
        for (Group g : d.countries) {
            Integer n = counts.get(g.id);
            if (n != null || g.id.equals(now)) items.add(new String[]{g.id, g.label + Channel.KINDS + (n == null ? 0 : n), g.name()});
        }
        return items;
    }

    private void showGuideCountries(View chip) {
        if (tv.data() == null) return;
        showFilterPicker("🌍  " + I18n.t("Country"), guideCountries(), 1, guideCountry == null ? "*" : guideCountry, val -> {
            setGuideFilters(val.equals("*") ? null : val, guideCategory);
            listGuide();
        }, chip);
        guidePicker = this::guideCountries;
        guidePickerFixed = 1;
    }

    private List<String[]> guideCategories() {
        BrowseResult found = new BrowseResult();
        for (Channel c : guideMatching(guideCountry, null, broadcastLang())) countCategories(found, c);
        return categoryItems(found, null);
    }

    private void showGuideCategories(View chip) {
        showFilterPicker("🏷  " + I18n.t("Category"), guideCategories(), 1, guideCategory == null ? "*" : guideCategory, val -> {
            setGuideFilters(guideCountry, val.equals("*") ? null : val);
            listGuide();
        }, chip);
        guidePicker = this::guideCategories;
        guidePickerFixed = 1;
    }

    private List<String[]> guideLanguages() {
        List<Channel> rows = guideMatching(guideCountry, guideCategory, "any");
        List<String[]> items = languageItems(rows, "any");
        guidePickerFixed = 3;
        for (int i = 2; i >= 1; i--) {
            String lang = resolveBroadcastLang(items.get(i)[0]);
            boolean found = false;
            for (Channel c : rows) if (c.hasLanguage(lang)) { found = true; break; }
            if (!found) {
                items.remove(i);
                guidePickerFixed--;
            }
        }
        return items;
    }

    private void showGuideLanguages(View chip) {
        String value = setting("broadcastLang", "any");
        List<String[]> items = guideLanguages();
        showFilterPicker("🗣  " + I18n.t("Broadcast language"), items, guidePickerFixed, value, val -> {
            if (!val.equals(value)) setBroadcastLanguage(val);
        }, chip);
        guidePicker = this::guideLanguages;
    }

    /** ▲ from the first channel: to the filter that is set, else the country. */
    private void focusGuideFilters() {
        View chip = selectedChip(guideFilters);
        if (chip == null) chip = guideFilters.getChildAt(0);
        if (chip != null) chip.requestFocus();
    }

    /** The time has moved on, the highlight has, or programs have arrived: the rows on screen are drawn again. */
    private void refreshGuide() {
        if (!guideShowing()) return;
        long now = System.currentTimeMillis();
        boolean live = guideCursor <= now;
        if (live) guideCursor = now;
        guideFrom = Guide.window(guideFrom, live ? now : guideCursor, now, GuideTimeline.SPAN, java.util.TimeZone.getDefault().getOffset(now));
        guideTimes.times(guideFrom, now, guideCursor);
        setIfChanged(guideDay, guideDate.format(new java.util.Date(guideFrom)));
        for (int i = 0; i < guideList.getChildCount(); i++) bindGuide((GuideHolder) guideList.getChildAt(i).getTag());
        showGuideDetails();
    }

    private void bindGuide(GuideHolder h) {
        h.programs.times(guideFrom, System.currentTimeMillis(), guideCursor);
        Guide.Program[] p = h.ref != null ? guide.programs(h.ref, guideLoaded) : null;
        h.programs.programs(p, p == null ? I18n.t("Loading the guide…") : guideGap(p, guideFrom));
    }

    private Guide.Program[] guidePrograms(int row) {
        Guide.Ref ref = row >= 0 && row < guideChannels.size() ? guideRefs.get(guideChannels.get(row)) : null;
        return ref != null ? guide.programs(ref, guideLoaded) : null;
    }

    /** The highlighted program, at the top: its whole title, when it's on and how long is left. */
    private void showGuideDetails() {
        int row = guideList.getSelectedItemPosition();
        Channel c = row >= 0 && row < guideChannels.size() ? guideChannels.get(row) : null;
        Guide.Program[] all = guidePrograms(row);
        Guide.Program p = Guide.now(all, guideCursor);
        long now = System.currentTimeMillis();
        boolean on = p != null && p.start <= now && p.stop > now;
        setIfChanged(guideProgram, c == null ? "" : p != null ? p.title : all == null ? I18n.t("Loading the guide…") : guideGap(all, guideCursor));
        StringBuilder when = new StringBuilder();
        if (p != null) when.append(clock(p.start)).append("–").append(clock(p.stop)).append(Channel.KINDS);
        if (on) when.append(I18n.f("%d min left", (int) ((p.stop - now + 59_999) / 60_000))).append(Channel.KINDS);
        if (c != null) when.append(c.name);
        setIfChanged(guideWhen, when.toString());
        setIfChanged(guideDescription, p == null ? "" : p.description);
    }

    /** Setting the same text again would start a scrolling title over. */
    private static void setIfChanged(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    private String guideGap(Guide.Program[] programs, long time) {
        if (Guide.now(programs, time) != null) return "";
        Guide.Program next = Guide.next(programs, time);
        if (next == null) {
            if (programs.length == 0) return "";
            long end = programs[programs.length - 1].stop;
            return I18n.t("Listings end") + Channel.KINDS + guideDate.format(new java.util.Date(end)) + "  " + clock(end);
        }
        return "→ " + guideDate.format(new java.util.Date(next.start)) + "  " + clock(next.start) + Channel.KINDS + next.title;
    }

    /** Milliseconds until the clock shows the next minute; never less than a second. */
    static long untilNextMinute(long now) {
        long left = 60_000 - Math.floorMod(now, 60_000L);
        return left < 1_000 ? left + 60_000 : left;
    }

    private String clock(long t) {
        return guideClock.format(new java.util.Date(t));
    }

    private void moveGuide(int dir) {
        long now = System.currentTimeMillis();
        guideCursor = Guide.move(guidePrograms(guideList.getSelectedItemPosition()), guideCursor, dir, now, now + guide.aheadMs());
        refreshGuide();
    }

    /**
     * Plays the channel in the corner (what's on now, whichever program is highlighted). OK again, on the one
     * that's playing, opens it full screen; BACK returns to the Guide.
     */
    private void playFromGuide(int at) {
        if (at < 0 || at >= guideChannels.size()) return;
        if (!resumePreview(guideChannels, at)) {
            play(guideChannels, at, false);
            return;
        }
        guideReturn = true;
        ui.removeCallbacks(guideTick);
        guidePage.setVisibility(View.GONE);
        noteGuideUpdating(); // full screen keeps it away by itself; this is for what comes after
        enterFullscreen();
    }

    private void showGroupPage() {
        String name = openGroupName(false);
        setChipRowVisible(recentSearchRow, false);
        setChipRowVisible(browseCountryRow, true);
        fillGroupRow(name, false);
        setChannels("📁  " + (name == null ? I18n.t("Groups") : name), groupChannels(name, false), nothingInGroup(name, radioMode));
    }

    /** Under the Groups tab, where Search & browse has its filters: the group, then what can be done with it. */
    private void fillGroupRow(String name, boolean pop) {
        LinearLayout row = filterRow(pop);
        boolean radioList = isRadioList(pop);
        rebuildChips(row, () -> {
            final View[] chips = new View[2];
            if (name == null) {
                chips[0] = browseChip(row, "group", "＋  " + I18n.t("New group"), false,
                        () -> askGroupName(I18n.t("New group"), "", chips[0], n -> newGroup(n, pop)));
                return;
            }
            chips[0] = browseChip(row, "group", "📁  " + name + "  ▾", true, () -> showGroups(chips[0], name, pop));
            List<Channel> channels = channelGroups.list(name, false);
            if (!radioList && channelCount(channels) > 1) { // several streams of one channel share a pane
                browseChip(row, "multi", "▦  " + I18n.t("Open in multi-view"), false, () -> openInMultiView(channels));
            }
            chips[1] = browseChip(row, "edit", "✏️  " + I18n.t("Edit") + "  ▾", false, () -> editGroup(chips[1], name, pop));
        });
    }

    /** The group drop-down: every group with how many channels it has, then New group. */
    private void showGroups(View chip, String now, boolean pop) {
        boolean radioList = isRadioList(pop);
        List<String> names = channelGroups.names(radioList);
        List<String[]> items = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            items.add(new String[]{String.valueOf(i), "📁  " + names.get(i) + Channel.KINDS + groupChannels(names.get(i), pop).size(), names.get(i)});
        }
        items.add(new String[]{"new", "＋  " + I18n.t("New group"), ""});
        showListPicker("📁  " + I18n.t("Groups"), items, 0, String.valueOf(names.indexOf(now)), val -> {
            if (val.equals("new")) askGroupName(I18n.t("New group"), "", chip, n -> newGroup(n, pop));
            else chooseGroup(names.get(Integer.parseInt(val)), pop);
        }, chip);
    }

    private void editGroup(View chip, String name, boolean pop) {
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"rename", "✏️  " + I18n.t("Rename"), ""});
        items.add(new String[]{"delete", "🗑  " + I18n.t("Delete"), ""});
        showListPicker("📁  " + name, items, 0, "", val -> {
            if (val.equals("delete")) {
                confirmDeleteGroup(chip, name);
                return;
            }
            askGroupName(I18n.t("Rename"), name, chip, n -> {
                if (!channelGroups.rename(name, n)) {
                    toast(I18n.t("A group with this name already exists"));
                    return;
                }
                chooseGroup(n.trim(), pop);
            });
        }, chip);
    }

    private void confirmDeleteGroup(View chip, String name) {
        confirm(I18n.f("Delete the group “%s”?", name), I18n.t("Delete"), chip, () -> {
            channelGroups.delete(name);
            groupsChanged();
        });
    }

    private boolean createGroup(String name) {
        if (channelGroups.add(name)) return true;
        toast(I18n.t("A group with this name already exists"));
        return false;
    }

    private void newGroup(String name, boolean pop) {
        if (createGroup(name)) chooseGroup(name.trim(), pop);
    }

    /**
     * Hold OK on a channel: the groups it is and can be in.
     *
     * @param stream the one to add, or -1 to ask when there are several
     * @param after  runs when something changed
     */
    private void showGroupsOf(Channel c, int stream, View returnTo, Runnable after) {
        // A group holds a stream, not the channel (owner): with several, which one first, then its groups.
        if (stream < 0 && c.sources.size() > 1) {
            List<Integer> streams = c.streams(-1);
            if (streams.size() != 1) {
                pickStream(c, returnTo, chosen -> showGroupsOf(c, chosen, returnTo, after));
                return;
            }
            stream = streams.get(0);
        }
        final int s = stream;
        List<String> names = channelGroups.names(), in = channelGroups.namesWith(c, s);
        List<String[]> items = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i), label = "☐  " + name;
            if (in.contains(name)) {
                Channel added = channelGroups.get(name, c, s);
                label = "☑  " + name + (added.groupStream() < 0 ? ""
                        : Channel.KINDS + added.streamNumber(added.groupStream()));
            }
            items.add(new String[]{String.valueOf(i), label, name});
        }
        // A first group without typing.
        if (names.isEmpty()) items.add(new String[]{"first", "＋  " + I18n.t("Favorites"), ""});
        items.add(new String[]{"new", "＋  " + I18n.t("New group"), ""});
        Runnable done = after == null ? () -> { } : after;
        // Inside a group it starts on that one.
        String open = splitPickerShowing() ? splitPickerTab == TAB_GROUPS ? openGroupName(true) : null
                : currentGroup != null && currentGroup.type == Group.GROUPS && !guideShowing() && !fullscreen ? openGroupName(false) : null;
        listPickerUnmarked = true; // ☑ says which ones it is in
        showListPicker("📁  " + c.name, items, 0, String.valueOf(names.indexOf(open)), val -> {
            String name = val.equals("first") ? I18n.t("Favorites") : val.equals("new") ? null : names.get(Integer.parseInt(val));
            if (name != null && in.contains(name)) {
                channelGroups.toggle(name, c, s);
                toast("📁  " + I18n.f("Removed from %s", name));
                groupsChanged();
                done.run();
                return;
            }
            if (name == null) {
                askGroupName(I18n.t("New group"), "", returnTo, n -> {
                    if (createGroup(n)) addToGroup(n.trim(), c, s);
                    done.run();
                });
                return;
            }
            if (val.equals("first") && !createGroup(name)) return;
            addToGroup(name, c, s);
            done.run();
        }, returnTo);
    }

    private void addToGroup(String name, Channel c, int stream) {
        channelGroups.toggle(name, c, stream);
        toast("📁  " + I18n.f("Added to %s", name));
        groupsChanged();
    }

    /** Shows the change wherever a group or the 📁 mark is on screen. */
    private void groupsChanged() {
        if (splitPickerShowing()) {
            boolean inList = splitPickerList.hasFocus();
            int at = splitPickerList.getSelectedItemPosition();
            if (splitPickerTab == TAB_GROUPS) refreshSplitPickerList();
            else splitPickerAdapter.notifyDataSetChanged();
            if (inList && splitPickerAdapter.getCount() == 0) pickerFilterTarget(splitPickerTabs.getChildAt(TAB_GROUPS)).requestFocus();
            else if (inList) splitPickerList.setSelection(Math.min(Math.max(at, 0), splitPickerAdapter.getCount() - 1));
        }
        if (currentGroup != null && currentGroup.type == Group.GROUPS) {
            boolean inList = channelList.hasFocus();
            int at = channelList.getSelectedItemPosition();
            showGroupPage();
            // An empty list can't hold the highlight.
            if (inList && shown.isEmpty()) browseFilterTarget().requestFocus();
            else if (inList) channelList.setSelection(Math.min(Math.max(at, 0), shown.size() - 1));
        } else {
            channelAdapter.notifyDataSetChanged();
        }
        if (fullscreen) {
            updateRadioStage();
            if (!multiView() && !quickMenuShowing() && !splitPickerShowing()) showInfo();
        }
    }

    /** Plays a group's channels side by side: as many as fit, from the top of the list. */
    private void openInMultiView(List<Channel> channels) {
        hideSplitPicker();
        exitSplitScreen(false);
        List<Channel> list = new ArrayList<>(channels);
        play(list, 0, true);
        // Another stream of a channel already on screen (a group can hold several) leaves its place to the next.
        for (int i = 1, shownNow = 1; i < list.size() && shownNow < MAX_SPLIT; i++) {
            if (!canAddStream(list.get(i), channelsOnScreen())) continue;
            addMultiViewStream(list, i);
            shownNow++;
        }
        int distinct = channelCount(list);
        if (distinct > MAX_SPLIT) toast(I18n.f("The first %d of %d channels", MAX_SPLIT, distinct));
    }

    /** How many channels the list has, counting several streams of one as one. */
    static int channelCount(List<Channel> list) {
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (Channel c : list) keys.add(c.key());
        return keys.size();
    }

    /** Asks for a group's name with the form of My channels. */
    private void askGroupName(String title, String name, View returnTo, java.util.function.Consumer<String> done) {
        openForm("📁  " + title, null, I18n.t("Group name"), name, returnTo);
        formDone = done;
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ playback

    private static String sanitizeHeaderValue(String v) {
        if (v == null) return null;
        return v.replace("\r", "").replace("\n", "").trim();
    }

    private static MediaSource buildMediaSource(Channel.Source s) {
        String ua = sanitizeHeaderValue(s.userAgent);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(ua != null && !ua.isEmpty() ? ua : PLAYER_UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12000)
                .setReadTimeoutMs(20000);
        String ref = sanitizeHeaderValue(s.referrer);
        if (ref != null && !ref.isEmpty()) {
            Map<String, String> headers = new HashMap<>();
            headers.put("Referer", ref);
            http.setDefaultRequestProperties(headers);
        }
        MediaItem.Builder item = new MediaItem.Builder().setUri(s.url);
        String path = Uri.parse(s.url).getPath();
        String p = path != null ? path.toLowerCase(Locale.ROOT) : "";
        if (p.endsWith(".m3u8") || p.contains(".m3u8/")) {
            return repairedHls(http, item);
        }
        if (p.endsWith(".mpd") || p.contains(".mpd/")) item.setMimeType(MimeTypes.APPLICATION_MPD);
        return new DefaultMediaSourceFactory(http).createMediaSource(item.build());
    }

    /** Both the Guide and browse lists open a second OK without restarting playback.
     * Keep the selected list for channel up/down. A group may specify a different stream. */
    private boolean resumePreview(List<Channel> list, int position) {
        Pane pane = active();
        Channel c = list.get(position);
        if (pane.channel == null || pane.failed || paused || !c.key().equals(pane.channel.key())) return false;
        int tied = c.groupStream();
        if (tied >= 0 && tied != pane.sourceIndex && !stats.streamFailing(c, tied)) return false;
        pane.playlist = list;
        pane.playIndex = position;
        return true;
    }

    private void onChannelClicked(int position) {
        if (position < 0 || position >= shown.size()) return;
        if (currentGroup != null && currentGroup.type == Group.SEARCH) rememberSearch(searchBox.getText().toString());
        List<Channel> list = shown;
        if (resumePreview(list, position)) {
            previewFullscreen();
            return;
        }
        // The list marks the row it was clicked on; until something else plays (the stream question can be
        // cancelled), the mark stays on the channel that is playing.
        markPlayingRow();
        chooseStream(list.get(position), channelList, () -> {
            tieToGroup(list, position, false);
            play(list, position, false);
        });
    }

    private void markPlayingRow() {
        checkPlayingRow();
        channelList.requestLayout();
    }

    /** Plays a channel in the active pane. */
    private void play(List<Channel> list, int index, boolean goFullscreen) {
        active().play(list, index);
        if (goFullscreen && !fullscreen) enterFullscreen();
    }

    /** A pane went on to another channel, because somebody chose it or because the last one didn't work. */
    private void paneChanged(Pane p) {
        dropFailedRows();
        if (p == panes[0]) saveLast();
        if (multiView() && (p == active() || splitBar.getVisibility() == View.VISIBLE)) showSplitBar();
        if (p != active()) return;
        updateNowPlaying();
        updateRadioStage();
        updateHints(getCurrentFocus());
        checkPlayingRow();
        channelAdapter.notifyDataSetChanged();
        if (guideShowing()) fillGuide(); // the ▶ moves, and what failed leaves the list
        if (fullscreen && !multiView()) showInfo();
    }

    /**
     * With Hide streams that failed on, what failed leaves the open list as soon as something else plays. The
     * row in focus stays, and so does everything on screen.
     */
    private void dropFailedRows() {
        if (!on("hideFailed", false) || shown.isEmpty() || userList()) return;
        int countries = shownCountries.size(), selected = channelList.getSelectedItemPosition() - countries;
        Channel focused = selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
        java.util.Set<String> onScreen = channelsOnScreen();
        List<Channel> left = new ArrayList<>(shown.size());
        for (Channel c : shown) {
            if (c == focused || !stats.recentlyFailed(c) || onScreen.contains(c.key())) left.add(c);
            else if (c.radio) radioCounts.computeIfPresent(radioCountKey(c.country), (k, n) -> n - 1);
        }
        if (left.size() == shown.size()) return;
        View row = channelList.getSelectedView();
        int top = row != null ? row.getTop() - channelList.getPaddingTop() : 0;
        replaceShown(left);
        updateTitle();
        channelAdapter.notifyDataSetChanged();
        if (focused != null) channelList.setSelectionFromTop(left.indexOf(focused) + countries, top);
        checkPlayingRow();
    }

    /** The channel to start with the next time. */
    private void saveLast() {
        if (panes[0].channel == null) return;
        try {
            // With the stream it is tied to in a group (a group can hold several of the channel's).
            statePrefs.edit().putString("last", panes[0].channel.toJsonWithStream().toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    /**
     * A live playlist whose own clock is this far behind has stopped updating; reloading won't help. A day,
     * because many encoders' clocks are off by hours (time zones), and those streams still deserve reloads.
     */
    static final long FROZEN_LIVE_MS = 24 * 3_600_000L;

    /**
     * How far playback is behind the newest part of a live stream, from the stream's own segment list.
     * ExoPlayer's live offset compares the TV's clock with the broadcaster's timestamps, which are often wrong.
     */
    private static long behindLiveEdge(ExoPlayer p) {
        if (!p.isCurrentMediaItemLive()) return C.TIME_UNSET;
        androidx.media3.common.Timeline t = p.getCurrentTimeline();
        int index = p.getCurrentMediaItemIndex();
        if (t.isEmpty() || index >= t.getWindowCount()) return C.TIME_UNSET;
        long window = t.getWindow(index, new androidx.media3.common.Timeline.Window()).getDurationMs();
        return window == C.TIME_UNSET ? C.TIME_UNSET : Math.max(0, window - p.getCurrentPosition());
    }

    /**
     * True when a live HLS stream's newest segment is long past by its own clock (seen on a feed that
     * stopped a year earlier but still served its last two minutes as "live").
     */
    private static boolean frozenLive(ExoPlayer p) {
        MediaItem item = p.getCurrentMediaItem();
        Object tag = item != null && item.localConfiguration != null ? item.localConfiguration.tag : null;
        if (!(tag instanceof PlaylistRepair) || !p.isCurrentMediaItemLive()) return false;
        long end = ((PlaylistRepair) tag).newestEndMs;
        return end != C.TIME_UNSET && frozenLive(end, System.currentTimeMillis());
    }

    static boolean frozenLive(long newestSegmentEndMs, long nowMs) {
        return nowMs - newestSegmentEndMs > FROZEN_LIVE_MS;
    }

    /** Loads the same stream again; a live one starts at the live edge. */
    private static void reloadAtLiveEdge(ExoPlayer p) {
        boolean live = p.isCurrentMediaItemLive();
        p.stop();
        if (live) p.seekToDefaultPosition();
        p.prepare();
    }

    /** Without a network nothing plays, and that isn't the channel's fault. */
    private static boolean online() {
        return BackupServer.localIp() != null;
    }

    /** The rows count the streams, without the failed ones when those are hidden. */
    private void showFailedMarks() {
        if (!fullscreen && on("hideFailed", false)) channelAdapter.notifyDataSetChanged();
    }

    private void noteStreamFailed(Channel c, int stream) {
        if (c.sources.size() > 1 && online()) stats.streamFailed(c, stream, c.streamDescription(stream));
    }

    /**
     * Whether a key goes back one screen in the options pop-up: ◀ when pressed (so it feels quick), BACK when let
     * go. Holding ◀ goes back one screen only: its repeats would otherwise close everything.
     */
    static boolean backOneScreen(KeyEvent e) {
        return backOneScreen(e.getKeyCode(), e.getAction(), e.getRepeatCount());
    }

    static boolean backOneScreen(int keyCode, int action, int repeat) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) return action == KeyEvent.ACTION_DOWN && repeat == 0;
        return action == KeyEvent.ACTION_UP;
    }

    private void togglePause(int keyCode) {
        boolean playing = false;
        for (Pane p : panes) playing |= !paused && p.running();
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE || (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && playing)) {
            if (!playing) return;
            paused = true;
            for (int i = 0; i < splitCount; i++) panes[i].halt(I18n.t("Paused  ·  press ▶ to resume"));
        } else if (!playing) {
            paused = false;
            for (Pane p : panes) p.unpause();
        }
    }

    /**
     * The stream a pane plays when a pause ends: the one it was on, which is a backup when the chosen stream had
     * stopped working (going back to the chosen one would fail all over again). A pane that had given up on all of
     * its streams starts over from the chosen one.
     */
    static int streamAfterPause(boolean failed, int playing, int chosen) {
        return failed ? chosen : playing;
    }

    private void updateNowPlaying() {
        Pane p = active();
        if (p.channel == null) return;
        nowName.setText(p.channel.name);
        String meta = p.channel.meta(p.sourceIndex);
        if (p.track != null && !p.track.isEmpty()) meta = "♪  " + p.track + (meta.isEmpty() ? "" : "\n" + meta);
        nowMeta.setText(meta);
        if (fullscreen && infoBar.isShown()) updateInfo();
    }

    // ------------------------------------------------------------------ radio stage & sleep timer

    private static String formatTrackMetadata(MediaMetadata md) {
        if (md == null) return null;
        String title = md.title != null ? md.title.toString().trim() : "";
        String artist = md.artist != null ? md.artist.toString().trim() : "";
        if (title.isEmpty() && md.displayTitle != null) title = md.displayTitle.toString().trim();
        if (title.isEmpty()) return null;
        if (!artist.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(artist.toLowerCase(Locale.ROOT))) {
            return artist + " — " + title;
        }
        return title;
    }

    private void buildRadioStage() {
        radioStage = new FrameLayout(this);
        radioStage.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF101929, 0xFF0A0F18, 0xFF070A10}));
        radioStage.setVisibility(View.GONE);

        radioStageCard = vbox();
        radioStageCard.setGravity(Gravity.CENTER_HORIZONTAL);
        radioStageCard.setPadding(dp(48), dp(24), dp(48), dp(24));

        FrameLayout artBox = new FrameLayout(this);
        artBox.setBackground(round(0xFF1A2436, 0x333B82F6, dp(1)));
        radioStageLogo = new ImageView(this);
        radioStageLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        radioStageLogo.setPadding(dp(16), dp(16), dp(16), dp(16));
        artBox.addView(radioStageLogo, new FrameLayout.LayoutParams(MATCH, MATCH));
        radioStageIcon = text(54, ACCENT, false);
        radioStageIcon.setGravity(Gravity.CENTER);
        radioStageIcon.setText("📻");
        artBox.addView(radioStageIcon, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(140), dp(140));
        alp.bottomMargin = dp(22);
        radioStageCard.addView(artBox, alp);

        radioStageName = marquee(text(28, TEXT, true), true);
        radioStageName.setGravity(Gravity.CENTER);
        radioStageCard.addView(radioStageName);

        radioStageMeta = text(15, MUTED, false);
        radioStageMeta.setGravity(Gravity.CENTER);
        radioStageMeta.setPadding(0, dp(6), 0, dp(18));
        radioStageCard.addView(radioStageMeta);

        radioStageTrack = marquee(text(18, Color.WHITE, true), true);
        radioStageTrack.setGravity(Gravity.CENTER);
        radioStageTrack.setPadding(dp(20), dp(10), dp(20), dp(10));
        radioStageTrack.setBackground(round(0x283B82F6, 0x553B82F6, dp(1)));
        radioStageTrack.setVisibility(View.GONE);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        tlp.bottomMargin = dp(16);
        radioStageCard.addView(radioStageTrack, tlp);

        radioStageClock = text(14, 0xFF7B8794, false);
        radioStageClock.setGravity(Gravity.CENTER);
        radioStageCard.addView(radioStageClock);

        radioStage.addView(radioStageCard, new FrameLayout.LayoutParams(dp(720), WRAP, Gravity.CENTER));
    }

    private final Runnable radioStageTick = new Runnable() {
        @Override
        public void run() {
            if (radioStage == null || radioStage.getVisibility() != View.VISIBLE) return;
            updateRadioStageClock();
            // Gentle pixel shift every minute to prevent OLED burn-in during long listening sessions.
            int[][] offsets = {{0, 0}, {16, -8}, {22, 10}, {-14, 12}, {-22, -6}, {8, -12}};
            int[] o = offsets[(++radioDriftStep) % offsets.length];
            radioStageCard.animate().translationX(dp(o[0])).translationY(dp(o[1])).setDuration(1200).start();
            ui.postDelayed(this, untilNextMinute(System.currentTimeMillis())); // the clock turns with the minute
        }
    };

    private void updateRadioStageClock() {
        if (radioStageClock == null) return;
        String clock = clock(System.currentTimeMillis()); // as the Guide shows it: 12 or 24 hours, as the TV is set
        String sleep = sleepBadge();
        radioStageClock.setText(sleep != null ? clock + "   ·   " + sleep : clock);
    }

    private void updateRadioStage() {
        if (radioStage == null) return;
        Pane p = active();
        Channel current = p.channel;
        boolean show = fullscreen && !multiView() && current != null && current.radio && !p.failed;
        radioStage.setVisibility(show ? View.VISIBLE : View.GONE);
        for (Pane each : panes) each.status.setTranslationY(show && each == p ? root.getHeight() * 0.4f : 0); // below the details
        if (!show) {
            ui.removeCallbacks(radioStageTick);
            radioStageCard.setTranslationX(0);
            radioStageCard.setTranslationY(0);
            return;
        }
        if (radioStage.getParent() != p.box) { // above the pane's picture and logo, below its messages
            if (radioStage.getParent() != null) ((ViewGroup) radioStage.getParent()).removeView(radioStage);
            p.box.addView(radioStage, p.box.indexOfChild(p.spinner), new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        radioStageName.setText(current.name + (channelGroups.contains(current.key()) ? "  📁" : ""));
        radioStageMeta.setText(current.meta(p.sourceIndex));
        if (current.logo != null && !current.logo.isEmpty()) {
            radioStageIcon.setVisibility(View.GONE);
            radioStageLogo.setVisibility(View.VISIBLE);
            images.load(current.logo, radioStageLogo, 400);
        } else {
            radioStageLogo.setVisibility(View.GONE);
            radioStageIcon.setVisibility(View.VISIBLE);
        }
        if (p.track != null && !p.track.isEmpty()) {
            radioStageTrack.setText("♪  " + p.track);
            radioStageTrack.setVisibility(View.VISIBLE);
        } else {
            radioStageTrack.setVisibility(View.GONE);
        }
        updateRadioStageClock();
        ui.removeCallbacks(radioStageTick);
        ui.postDelayed(radioStageTick, 60_000);
    }

    private static final int[] SLEEP_PRESETS = {0, 15, 30, 45, 60, 90};

    private int sleepMinutesLeft() {
        if (sleepEndAt <= 0) return 0;
        long rem = sleepEndAt - SystemClock.elapsedRealtime();
        return rem <= 0 ? 0 : (int) Math.ceil(rem / 60_000.0);
    }

    private String sleepBadge() {
        int left = sleepMinutesLeft();
        return left > 0 ? "🌙 " + I18n.f("%d min", left) : null;
    }

    private String sleepTimerValueLabel() {
        int left = sleepMinutesLeft();
        return (left > 0 ? I18n.f("%d min left", left) : I18n.t("Off")) + "  ›";
    }

    private void setSleepTimer(int minutes) {
        ui.removeCallbacks(sleepTick);
        sleepWarned = false;
        if (minutes <= 0) {
            sleepEndAt = 0;
            toast(I18n.t("Sleep timer off"));
        } else {
            sleepEndAt = SystemClock.elapsedRealtime() + minutes * 60_000L;
            ui.postDelayed(sleepTick, 15_000);
            toast(I18n.f("Sleep timer: %d min", minutes));
        }
        refreshSettingsRows();
        updateRadioStageClock();
    }

    /** Settings → Sleep timer: the presets as a list, the one running ticked. */
    private void showSleepTimerList(View row) {
        showListPicker(I18n.t("Sleep timer"), sleepChoices(), 0, sleepChoice(), val -> setSleepTimer(Integer.parseInt(val)), row);
    }

    private List<String[]> sleepChoices() {
        List<String[]> items = new ArrayList<>();
        for (int m : SLEEP_PRESETS) {
            String l = m == 0 ? I18n.t("Off") : I18n.f("%d min", m);
            items.add(new String[]{String.valueOf(m), l, l});
        }
        return items;
    }

    /** The shortest choice that is at least as long as what is left. */
    private String sleepChoice() {
        int left = sleepMinutesLeft();
        for (int m : SLEEP_PRESETS) if (left > 0 && left <= m) return String.valueOf(m);
        return "0";
    }

    private final Runnable sleepTick = new Runnable() {
        @Override
        public void run() {
            if (sleepEndAt <= 0) return;
            long rem = sleepEndAt - SystemClock.elapsedRealtime();
            if (rem <= 0) {
                sleepEndAt = 0;
                sleepWarned = false;
                paused = true;
                if (multiView()) exitSplitScreen(true);
                active().halt(I18n.t("Sleep timer ended  ·  press ▶ to resume"));
                updateKeepScreenOn();
                refreshSettingsRows();
                updateRadioStage();
                return;
            }
            if (rem <= 60_000 && !sleepWarned) {
                sleepWarned = true;
                toast(I18n.t("Sleep timer: stopping in 1 minute"));
            }
            refreshSettingsRows();
            updateRadioStageClock();
            ui.postDelayed(this, Math.min(15_000, Math.max(1000, rem)));
        }
    };

    // ------------------------------------------------------------------ layout of the player

    static int captionSize(int width, int screenWidth) {
        return Math.max(13, Math.round(26f * width / screenWidth));
    }

    private void layoutPlayer() {
        int rw = Math.max(2, root.getWidth()), rh = Math.max(2, root.getHeight());
        int[][] rects = fullscreen && multiView() ? multiLayout.rects(rw, rh, splitCount) : null;
        for (int i = 0; i < panes.length; i++) {
            Pane p = panes[i];
            if (i >= splitCount) {
                p.box.setVisibility(View.GONE);
                continue;
            }
            p.limitTo(rects == null ? 0 : MultiLayout.videoHeight(rects[i], rw, splitCount));
            if (rects != null) {
                int[] r = rects[i];
                p.place(r[0], r[1], r[2], r[3], captionSize(r[2], rw));
            } else if (fullscreen) {
                p.place(0, 0, MATCH, MATCH, 26);
            } else {
                int[] a = new int[2], b = new int[2];
                View slot = guideShowing() ? guideSlot : previewSlot;
                slot.getLocationInWindow(a);
                root.getLocationInWindow(b);
                p.place(a[0] - b[0], a[1] - b[1], Math.max(1, slot.getWidth()), Math.max(1, slot.getHeight()), guideShowing() ? 10 : 15);
            }
        }
        syncHealth();
    }

    // ------------------------------------------------------------------ stream health

    /**
     * Stream health is one tile for the whole screen, in the chosen corner of it. In multi-view it shows the
     * readings of the highlighted stream and moves on with the highlight.
     */
    private TextView healthTile;
    /** The pane whose readings the tile shows; null while it is hidden. */
    private Pane healthPane;

    private final Runnable healthTick = new Runnable() {
        @Override
        public void run() {
            if (healthPane != null) healthPane.sampleHealth();
            ui.postDelayed(this, 1000);
        }
    };

    private boolean healthShown() {
        return on("health", false);
    }

    private String healthCorner() {
        return StreamHealth.corner(setting("healthCorner", StreamHealth.DEFAULT_CORNER));
    }

    private void buildHealthTile() {
        healthTile = text(12, TEXT, false);
        healthTile.setBackground(round(0xB30D1117, 0x33FFFFFF, dp(1)));
        healthTile.setPadding(dp(10), dp(6), dp(10), dp(6));
        healthTile.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        lp.setMargins(dp(14), dp(14), dp(14), dp(14));
        root.addView(healthTile, lp);
        // Its size follows the readings: it moves out of the way of what is near it again.
        healthTile.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> liftHealth());
    }

    /** Readings show, and are sampled, only in full screen while WorldTV is on screen: for the highlighted stream. */
    private void syncHealth() {
        ui.removeCallbacks(healthTick);
        Pane shown = healthShown() && fullscreen && !stopped && current() != null ? active() : null;
        if (healthPane != null && healthPane != shown) healthPane.health.suspend(); // its next sample starts anew
        healthPane = shown;
        if (shown == null) {
            healthTile.setVisibility(View.GONE);
            return;
        }
        int gravity = StreamHealth.gravity(healthCorner());
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) healthTile.getLayoutParams();
        if (lp.gravity != gravity) {
            lp.gravity = gravity;
            healthTile.setLayoutParams(lp);
        }
        healthTile.setVisibility(View.VISIBLE);
        healthTick.run();
        liftHealth();
    }

    /** Captions and readings move out of the way of the bars that come and go. */
    private void liftOverlays() {
        liftCaptions();
        liftHealth();
    }

    /**
     * Readings stay in their corner of the screen, moved only out of the way of what comes and goes there:
     * the info bar below, and in multi-view the streams' names at their top left.
     */
    private void liftHealth() {
        if (healthTile == null) return; // still being built
        float shift = 0;
        if (healthTile.getVisibility() == View.VISIBLE) {
            if (healthCorner().startsWith("bottom")) {
                View below = multiView() ? splitBar : infoBar;
                if (below != null && below.getVisibility() == View.VISIBLE) shift = -below.getHeight();
            } else {
                for (int i = 0; i < splitCount && multiView(); i++) {
                    View box = panes[i].box, name = panes[i].badge;
                    if (name.getVisibility() != View.VISIBLE) continue;
                    float left = box.getX() + name.getLeft(), top = box.getY() + name.getTop();
                    float right = box.getX() + name.getRight(), bottom = box.getY() + name.getBottom();
                    if (left < healthTile.getRight() && right > healthTile.getLeft()
                            && top < healthTile.getBottom() && bottom > healthTile.getTop()) {
                        shift = Math.max(shift, bottom + dp(6) - healthTile.getTop());
                    }
                }
            }
        }
        if (healthTile.getTranslationY() != shift) healthTile.setTranslationY(shift);
    }

    private void addHealthRows() {
        quickRow("📊  " + I18n.t("Stream health"), I18n.t(healthShown() ? "Shown" : "Hidden"), () -> showHealthMenu(0));
    }

    /** Stream health's own submenu, like Closed Captions: the same rows as in Settings. */
    private void showHealthMenu(int focus) {
        openSubMenu(I18n.t("Stream health"), this::showHealthMenu);
        boolean shown = healthShown();
        quickRow(I18n.t("Stream health"), I18n.t(shown ? "Shown" : "Hidden"), () -> {
            prefs.edit().putString("set_health", shown ? "off" : "on").apply();
            syncHealth();
            refreshSettingsRows();
            showHealthMenu(0);
        });
        quickRow(I18n.t("Stream health position"), I18n.t(StreamHealth.cornerName(healthCorner())), this::chooseHealthCorner);
        quickMenuRows.getChildAt(Math.min(focus, quickMenuRows.getChildCount() - 1)).requestFocus();
    }

    /** Opens a submenu of the options pop-up; BACK goes back to the row it was opened from. */
    private void openSubMenu(String title, java.util.function.IntConsumer reopen) {
        if (subMenuReturnRow < 0) subMenuReturnRow = Math.max(0, quickMenuRows.indexOfChild(getCurrentFocus()));
        choiceReturnRow = -1;
        subMenu = reopen;
        quickMenuTitle.setText(title);
        quickMenuRows.removeAllViews();
    }

    private void previewFullscreen() {
        rememberGuideFocus();
        enterFullscreen();
        previewKey = current().key();
    }

    private void enterFullscreen() {
        if (current() == null) return;
        previewKey = null;
        fullscreen = true;
        busy.allow(false);
        applyVolume();
        browse.setVisibility(View.INVISIBLE);
        layoutPlayer();
        updateRadioStage();
        playerFocus.setVisibility(View.VISIBLE);
        playerFocus.requestFocus();
        active().screenChanged();
        showInfo();
    }

    private void exitFullscreen() {
        if (multiView()) exitSplitScreen(true);
        hideQuickMenu();
        fullscreen = false;
        busy.allow(true);
        applyVolume();
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        updateRadioStage();
        Pane p = active();
        p.screenChanged();
        browse.setVisibility(View.VISIBLE);
        if (pickerFiltersChanged) {
            pickerFiltersChanged = false;
            if (currentGroup != null && currentGroup.type == Group.SEARCH) reopenCurrentGroup();
        }
        layoutPlayer();
        int playingRow = checkPlayingRow();
        if (playingRow >= 0) channelList.setSelection(playingRow + shownCountries.size());
        boolean restored = previewKey != null && current() != null && previewKey.equals(current().key()) && restoreGuideFocus();
        previewKey = null;
        if (!restored) {
            if (channelAdapter.getCount() > 0) channelList.requestFocus();
            else focusLeft();
        }
        playerFocus.setVisibility(View.GONE);
        if (guideReturn) showGuide();
        if (updateState == UPDATE_AVAILABLE && !updateOffered) {
            ui.postDelayed(() -> {
                if (!fullscreen && !stopped && !updateOffered && !anyOverlayShowing()) showUpdatePopup();
            }, 1000);
        }
    }

    /** Shows or hides the full-screen info bar, lifting the captions above it while it is up. */
    private void setInfoVisible(boolean show) {
        infoBadges.setVisibility(show ? View.VISIBLE : View.GONE);
        infoBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) ui.removeCallbacks(programBoundary);
        liftOverlays();
    }

    private void infoBadge(String label) {
        if (TextUtils.isEmpty(label)) return;
        TextView badge = text(14, Color.WHITE, true);
        badge.setText(label);
        badge.setSingleLine();
        badge.setEllipsize(TextUtils.TruncateAt.END);
        badge.setMaxWidth(dp(220));
        badge.setPadding(dp(12), dp(6), dp(12), dp(6));
        badge.setBackground(round(0xE0111824, 0x6658A6FF, dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.setMarginEnd(dp(8));
        infoBadges.addView(badge, lp);
    }

    private void showInfo() {
        if (current() == null || multiView() || !fullscreen || stopped) return;
        infoShownAt = SystemClock.elapsedRealtime();
        infoHideAt = infoShownAt + settingInt("infoSecs", 5) * 1000L;
        ui.removeCallbacks(hideInfo);
        ui.postDelayed(hideInfo, infoHideAt - infoShownAt);
        setInfoVisible(true);
        updateInfo();
    }

    private long infoShownAt, infoHideAt;

    /** Time to read a program description from across the room: about 3 words a second, at most 30 seconds. */
    static long readingMs(CharSequence text) {
        if (text == null || text.length() == 0) return 0;
        int words = text.toString().trim().split("\\s+").length;
        return Math.min(30_000L, 2_000L + words * 330L);
    }

    /** A description, also one that arrives after the info appeared, keeps the info up long enough to read it.
     * Counted from when the info appeared, so later updates never push it further. */
    private void keepInfoForReading(CharSequence description) {
        if (!infoBar.isShown()) return;
        long until = infoShownAt + readingMs(description);
        if (until <= infoHideAt) return;
        infoHideAt = until;
        ui.removeCallbacks(hideInfo);
        ui.postDelayed(hideInfo, Math.max(0, until - SystemClock.elapsedRealtime()));
    }

    /** Metadata changes should never extend the overlay timeout. */
    private void updateInfo() {
        Pane p = active();
        Channel current = p.channel;
        if (current == null) return;
        String number = p.playlist.size() > 1 && p.playIndex >= 0 ? (p.playIndex + 1) + "    " : "";
        infoName.setText(number + current.name + (channelGroups.contains(current.key()) ? "   📁" : ""));
        infoBadges.removeAllViews();
        infoBadges.setGravity(healthShown() && healthCorner().equals("top-left") ? Gravity.END : Gravity.START);
        if (p.sourceIndex >= 0 && p.sourceIndex < current.sources.size()) {
            Channel.Source source = current.sources.get(p.sourceIndex);
            if (current.sources.size() > 1) infoBadge(current.streamNumber(p.sourceIndex));
            Format format = p.player == null ? null : p.player.getVideoFormat();
            int height = format != null && format.height > 0 ? format.height : p.videoH;
            infoBadge(height > 0 ? height + "p" : source.quality);
            if (source.geoBlocked) infoBadge(Channel.lockedText());
        }
        infoBadge(sleepBadge());
        String meta = current.playbackDescription(p.sourceIndex);
        if (p.track != null && !p.track.isEmpty()) {
            meta = "♪  " + p.track + (meta.isEmpty() ? "" : "   ·   " + meta);
        }
        infoMeta.setText(meta);
        infoMeta.setVisibility(meta.isEmpty() ? View.GONE : View.VISIBLE);
        updateInfoProgram();
        infoHint.setText(KeyHints.row(I18n.t(current.radio ? "▲ ▼  change station" : "▲ ▼  change channel"),
                I18n.t("OK or BACK  close"), I18n.t("Hold OK  options"), I18n.t("◀  list")));
    }

    private boolean infoIndexLoading;
    private long retryInfoIndex;
    private final Runnable programBoundary = this::updateInfoProgram;

    /** Read the playing feed at wall-clock time, never the highlighted time in the Guide.
     * Downloads may finish after a channel change, so always look up the active pane again. */
    private void updateInfoProgram() {
        ui.removeCallbacks(programBoundary);
        Pane pane = active();
        Channel c = pane.channel;
        Guide.Program shown = null;
        if (fullscreen && !multiView() && c != null && !c.radio && !TextUtils.isEmpty(c.id)
                && pane.sourceIndex >= 0 && pane.sourceIndex < c.sources.size()) {
            if (!guide.hasIndex() && !infoIndexLoading && SystemClock.elapsedRealtime() >= retryInfoIndex) {
                infoIndexLoading = true;
                guide.loadIndex(() -> postUi(() -> {
                    infoIndexLoading = false;
                    if (fullscreen && !multiView() && !stopped) updateInfoProgram();
                }), e -> postUi(() -> {
                    infoIndexLoading = false;
                    retryInfoIndex = SystemClock.elapsedRealtime() + 60_000;
                }));
            }
            String feed = c.sources.get(pane.sourceIndex).feed;
            long now = System.currentTimeMillis();
            for (Guide.Ref ref : guide.refs(c.id)) {
                if (!ref.feed.equals(feed == null ? "" : feed)) continue;
                Guide.Program[] schedule = guide.programs(ref, guideLoaded);
                if (schedule == null) break; // try alternate files one at a time
                Guide.Program program = Guide.now(schedule, now);
                if (program == null) continue;
                shown = program;
                if (program.stop - now <= 10_000 && infoBar.isShown()) {
                    ui.postDelayed(programBoundary, program.stop - now + 1);
                }
                break;
            }
        }
        String[] lines = programLines(shown);
        setIfChanged(infoProgram, lines[0]);
        setIfChanged(infoDescription, lines[1]);
        infoProgram.setVisibility(lines[0].isEmpty() ? View.GONE : View.VISIBLE);
        infoDescription.setVisibility(lines[1].isEmpty() ? View.GONE : View.VISIBLE);
        keepInfoForReading((lines[0] + " " + lines[1]).trim());
    }

    /** The program's title and, on its own line below, its description; both empty without a description. */
    static String[] programLines(Guide.Program p) {
        if (p == null || p.description.isEmpty()) return new String[]{"", ""};
        return new String[]{p.title, p.description};
    }

    // ------------------------------------------------------------------ full-screen quick menu

    private void buildQuickMenu() {
        quickMenuOverlay = new FrameLayout(this);
        LinearLayout panel = sidePanel(quickMenuOverlay, 370);

        quickMenuTitle = text(20, TEXT, true);
        marquee(quickMenuTitle, true);
        panel.addView(quickMenuTitle);
        TextView sub = text(12, MUTED, false);
        sub.setText(KeyHints.row(I18n.t("OK  choose  ·  ◀ or BACK  go back")));
        sub.setPadding(0, dp(3), 0, dp(14));
        panel.addView(sub);

        quickMenuRows = vbox();
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(quickMenuRows);
        panel.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }

    /** A channel's logo at the start of a row, on a light tile so dark logos show. */
    private ImageView rowLogo() {
        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(dp(3), dp(3), dp(3), dp(3));
        GradientDrawable bg = round(LOGO_BG, 0, 0);
        bg.setCornerRadius(dp(6));
        logo.setBackground(bg);
        return logo;
    }

    /** A panel on the right over full screen (the options, Change channel), with the picture still in view beside it. */
    private LinearLayout sidePanel(FrameLayout overlay, int widthDp) {
        overlay.setBackgroundColor(0x55000000);
        overlay.setVisibility(View.GONE);
        LinearLayout panel = vbox();
        panel.setBackground(round(0xF2111824, 0x443B82F6, dp(1)));
        panel.setPadding(dp(20), dp(20), dp(20), dp(18));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(widthDp), MATCH, Gravity.END);
        lp.setMargins(dp(24), dp(22), dp(24), dp(22));
        overlay.addView(panel, lp);
        root.addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        return panel;
    }

    private boolean quickMenuShowing() {
        return quickMenuOverlay != null && quickMenuOverlay.getVisibility() == View.VISIBLE;
    }

    private View quickRow(String title, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setBackground(settingBackground());
        row.setFocusable(true);
        // The highlighted row's long title and value scroll.
        row.setOnFocusChangeListener((view, has) -> view.setSelected(has));
        LinearLayout texts = vbox();
        TextView t = marquee(text(15, TEXT, true), false);
        t.setText(title);
        texts.addView(t);
        if (value != null && !value.isEmpty()) {
            TextView v = marquee(text(12, ACCENT, true), false);
            v.setText(value);
            texts.addView(v);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1));
        row.setOnClickListener(v -> onClick.run());
        final boolean[] okDown = {false};
        row.setOnKeyListener((v, code, ev) -> {
            if (isOk(code)) {
                if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                    okDown[0] = true;
                } else if (ev.getAction() == KeyEvent.ACTION_UP && okDown[0]) {
                    okDown[0] = false;
                    onClick.run();
                }
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(6);
        quickMenuRows.addView(row, lp);
        return row;
    }

    private static final class AudioOption {
        final Tracks.Group group;
        final int trackIndex;
        final String label;
        final boolean selected;

        AudioOption(Tracks.Group group, int trackIndex, String label, boolean selected) {
            this.group = group;
            this.trackIndex = trackIndex;
            this.label = label;
            this.selected = selected;
        }
    }

    private List<AudioOption> audioOptions() {
        ExoPlayer player = active().player;
        List<AudioOption> out = new ArrayList<>();
        if (player == null) return out;
        int n = 0;
        for (Tracks.Group g : player.getCurrentTracks().getGroups()) {
            if (g.getType() != C.TRACK_TYPE_AUDIO) continue;
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                n++;
                Format f = g.getTrackFormat(i);
                String name = languageName(f.language);
                if (name.isEmpty()) {
                    name = f.label != null && !f.label.isEmpty() ? f.label : I18n.f("Track %d", n);
                }
                if (f.channelCount > 2) name += " (" + f.channelCount + "ch)";
                out.add(new AudioOption(g, i, name, g.isTrackSelected(i)));
            }
        }
        return out;
    }

    /** Some HLS masters publish BANDWIDTH but omit RESOLUTION. Keep bitrate choices
     * distinct from pixel heights so a bitrate can never become a pane size limit. */
    private static final class VideoLevels {
        final Map<Integer, TrackSelectionOverride> heights = new java.util.TreeMap<>(Collections.reverseOrder());
        final Map<Integer, TrackSelectionOverride> rates = new java.util.TreeMap<>(Collections.reverseOrder());
        boolean missingHeight;

        boolean byRate() {
            return rates.size() > 1 && (missingHeight || heights.size() < 2);
        }

        Map<Integer, TrackSelectionOverride> choices() {
            return byRate() ? rates : heights;
        }

        int selected(StreamOptions options) {
            return byRate() ? options.bitrate : options.height;
        }

        String label(int level) {
            if (level == 0) return I18n.t("Automatic");
            return byRate() ? StreamHealth.video(0, 0, 0, level) : level + "p";
        }
    }

    private static VideoLevels videoTracks(ExoPlayer output) {
        VideoLevels levels = new VideoLevels();
        if (output == null) return levels;
        for (Tracks.Group group : output.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Format format = group.getTrackFormat(i);
                TrackSelectionOverride track = new TrackSelectionOverride(group.getMediaTrackGroup(), i);
                if (format.height > 0) levels.heights.putIfAbsent(format.height, track);
                else levels.missingHeight = true;
                if (format.bitrate > 0) levels.rates.putIfAbsent(format.bitrate, track);
            }
        }
        return levels;
    }

    /** BACK, left or a choice returns to the same row in the options. */
    private void showQuickChoices(String title, List<String> labels, int selected, java.util.function.IntConsumer pick) {
        showQuickChoices(title, labels, selected, true, pick);
    }

    /** @param mark ✓ on the selected row; without it the list only starts there (Switch stream). */
    private void showQuickChoices(String title, List<String> labels, int selected, boolean mark,
                                  java.util.function.IntConsumer pick) {
        choiceReturnRow = Math.max(0, quickMenuRows.indexOfChild(getCurrentFocus()));
        quickMenuTitle.setText(title);
        quickMenuRows.removeAllViews();
        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            quickRow((!mark ? "" : i == selected ? "✓  " : "      ") + labels.get(i), null, () -> {
                pick.accept(index);
                backFromQuickMenu();
            });
        }
        quickMenuRows.getChildAt(Math.max(0, Math.min(selected, labels.size() - 1))).requestFocus();
    }

    private void showQualityMenu() {
        Pane pane = active();
        VideoLevels levels = videoTracks(pane.player);
        if (levels.choices().size() < 2) { populateQuickMenu(-1); return; }
        List<Integer> values = new ArrayList<>(levels.choices().keySet());
        values.add(0, 0);
        List<String> labels = new ArrayList<>();
        for (int value : values) labels.add(levels.label(value));
        showQuickChoices(I18n.t("Quality"), labels, values.indexOf(levels.selected(pane.options)), i -> {
            int value = values.get(i);
            VideoLevels current = videoTracks(pane.player);
            if (value != 0 && current.byRate() != levels.byRate()) return;
            TrackSelectionOverride selected = current.choices().get(value);
            if (value == 0 || selected != null) {
                pane.options.quality(value, levels.byRate());
                pane.applyQuality(selected);
            }
        });
    }

    private void chooseAudioTrack() {
        List<AudioOption> opts = audioOptions();
        if (opts.size() <= 2) {
            cycleAudioTrack();
            return;
        }
        List<String> labels = new ArrayList<>();
        int cur = 0;
        for (int i = 0; i < opts.size(); i++) {
            labels.add(opts.get(i).label);
            if (opts.get(i).selected) cur = i;
        }
        showQuickChoices(I18n.t("Audio track"), labels, cur, i -> selectAudioTrack(opts.get(i)));
    }

    private void selectAudioTrack(AudioOption option) {
        ExoPlayer player = active().player;
        if (player == null) return;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setOverrideForType(new TrackSelectionOverride(option.group.getMediaTrackGroup(), option.trackIndex))
                .build());
        toast(I18n.t("Audio track") + ": " + option.label);
    }

    private String streamRow(Channel ch, int i, int number) {
        return number + Channel.KINDS + ch.streamDescription(i) + (stats.streamFailing(ch, i) ? Channel.KINDS + "⚠ " + I18n.t("didn't work last time") : "");
    }

    private void chooseStreamSource() {
        Channel ch = current();
        if (ch == null || ch.sources.size() < 2) return;
        // Always a list, even for two: the description shows what a stream is before switching to it.
        List<String> labels = new ArrayList<>();
        List<Integer> streams = ch.streams(active().sourceIndex);
        for (int i : streams) labels.add(streamRow(ch, i, labels.size() + 1));
        showQuickChoices(I18n.t("Switch stream"), labels, Math.max(0, streams.indexOf(active().sourceIndex)), false,
                at -> selectStreamSource(streams.get(at)));
    }

    private void chooseSleepTimer() {
        List<String> labels = new ArrayList<>();
        int left = sleepMinutesLeft(), cur = 0;
        for (int i = 0; i < SLEEP_PRESETS.length; i++) {
            int m = SLEEP_PRESETS[i];
            labels.add(m == 0 ? I18n.t("Off") : I18n.f("%d min", m));
            if (m > 0 && left > 0 && left <= m && cur == 0) cur = i;
        }
        showQuickChoices(I18n.t("Sleep timer"), labels, cur, i -> setSleepTimer(SLEEP_PRESETS[i]));
    }

    private void chooseHealthCorner() {
        List<String> labels = new ArrayList<>();
        for (String name : StreamHealth.CORNER_NAMES) labels.add(I18n.t(name));
        showQuickChoices(I18n.t("Stream health position"), labels,
                Arrays.asList(StreamHealth.CORNERS).indexOf(healthCorner()), i -> {
                    prefs.edit().putString("set_healthCorner", StreamHealth.CORNERS[i]).apply();
                    syncHealth();
                    refreshSettingsRows();
                });
    }

    private void backFromQuickMenu() {
        if (subMenuReturnRow >= 0 && choiceReturnRow >= 0 && subMenu != null) subMenu.accept(choiceReturnRow);
        else if (subMenuReturnRow >= 0) populateQuickMenu(subMenuReturnRow);
        else if (choiceReturnRow >= 0) populateQuickMenu(choiceReturnRow);
        else hideQuickMenu();
    }

    private void cycleAudioTrack() {
        List<AudioOption> opts = audioOptions();
        if (opts.size() < 2) return;
        int cur = 0;
        for (int i = 0; i < opts.size(); i++) if (opts.get(i).selected) { cur = i; break; }
        selectAudioTrack(opts.get((cur + 1) % opts.size()));
        populateQuickMenu(-1);
    }

    private void selectStreamSource(int index) {
        Channel ch = current();
        if (ch == null || index < 0 || index >= ch.sources.size()) return;
        rememberStream(ch, index);
        active().switchTo(index);
        toast(streamSourceLabel());
    }

    private String streamSourceLabel() {
        Channel ch = current();
        if (ch == null || ch.sources.isEmpty()) return "";
        return ch.streamLabel(active().sourceIndex);
    }

    /**
     * Asks which stream to play when a channel has several, since they can carry different programs. The one
     * chosen before is highlighted; BACK plays nothing.
     */
    private void chooseStream(Channel ch, View returnTo, Runnable play) {
        if (ch.streams(-1).size() < 2 || ch.groupStream() >= 0) { // a group knows which one
            play.run();
            return;
        }
        pickStream(ch, returnTo, stream -> {
            rememberStream(ch, stream);
            play.run();
        });
    }

    private void pickStream(Channel ch, View returnTo, java.util.function.IntConsumer done) {
        List<String[]> items = new ArrayList<>();
        for (int i : ch.streams(-1)) items.add(new String[]{String.valueOf(i), streamRow(ch, i, items.size() + 1), ""});
        listPickerNote = I18n.f("%d streams. They can show different programs.", items.size());
        listPickerUnmarked = true; // starts on the one chosen before, without a ✓
        // Numbered rows, not names: no letter jumps.
        showListPicker("📡  " + ch.name, items, items.size(), String.valueOf(chosenStream(ch)),
                val -> done.accept(Integer.parseInt(val)), returnTo);
    }

    private static final int MAX_STREAM_CHOICES = 200;

    /** The stream chosen for this channel before, or the first one. */
    private int chosenStream(Channel ch) {
        if (ch.sources.size() < 2) return 0;
        if (ch.groupStream() >= 0) return ch.groupStream();
        String url = streamChoices().optString(ch.key());
        List<Integer> streams = ch.streams(-1);
        for (int i : streams) if (url.equals(ch.sources.get(i).url)) return i;
        // Nobody chose one (or it's hidden, as it failed): start with one that didn't fail the last time.
        for (int i = 0; i < ch.sources.size(); i++) if (!stats.streamFailing(ch, i)) return i;
        return 0;
    }

    /** Channel key → address of the stream chosen last. */
    private JSONObject streamChoices() {
        try {
            return new JSONObject(statePrefs.getString("streamChoices", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /** A channel that was in the open group without a stream gets the one just chosen; its row then shows that. */
    private void tieToGroup(List<Channel> list, int at, boolean pop) {
        boolean inGroup = pop ? splitPickerTab == TAB_GROUPS : currentGroup != null && currentGroup.type == Group.GROUPS;
        Channel c = list.get(at);
        if (!inGroup || c.sources.size() < 2 || c.groupStream() >= 0) return;
        Channel tied = channelGroups.setStream(openGroupName(pop), c.key(), c.sources.get(chosenStream(c)).url);
        if (tied == null) return;
        list.set(at, tied);
        channelAdapter.notifyDataSetChanged();
    }

    private void rememberStream(Channel ch, int index) {
        JSONObject all = streamChoices();
        try {
            all.remove(ch.key());
            while (all.length() >= MAX_STREAM_CHOICES) all.remove(all.keys().next()); // the oldest
            all.put(ch.key(), ch.sources.get(index).url);
        } catch (JSONException ignored) {
        }
        statePrefs.edit().putString("streamChoices", all.toString()).apply();
    }

    private void showCaptionMenu(int focus) {
        openSubMenu(I18n.t("Closed Captions"), this::showCaptionMenu);
        quickRow(I18n.t("Show captions"), I18n.t(active().options.captions(captionsOn()) ? "On" : "Off"), this::toggleCaptionsQuick);
        for (CaptionChoice c : CaptionChoice.values()) {
            quickRow(I18n.t(c.title), I18n.t(c.labels[captionChoice(c)]), () -> {
                List<String> labels = new ArrayList<>();
                for (String label : c.labels) labels.add(I18n.t(label));
                showQuickChoices(I18n.t(c.title), labels, captionChoice(c), i -> {
                    prefs.edit().putString("set_" + c.key, c.values[i]).apply();
                    applyCaptionStyle();
                    refreshSettingsRows();
                });
            });
        }
        quickMenuRows.getChildAt(focus).requestFocus();
    }

    private void toggleCaptionsQuick() {
        Pane pane = active();
        boolean defaultOn = captionsOn();
        if (multiView()) {
            pane.options.toggleCaptions(defaultOn);
        } else {
            boolean next = !pane.options.captions(defaultOn);
            pane.options.useDefaultCaptions();
            prefs.edit().putString("set_captions", next ? "on" : "off").apply();
            refreshSettingsRows();
        }
        applyCaptions();
        showCaptionMenu(0);
    }

    private void showQuickMenu() {
        if (!fullscreen || current() == null) return;
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        quickMenuOverlay.setVisibility(View.VISIBLE);
        populateQuickMenu(0);
    }

    private void populateQuickMenu(int focusIndex) {
        View prevFocus = getCurrentFocus();
        int keepIdx = focusIndex;
        if (keepIdx < 0 && prevFocus != null) {
            keepIdx = quickMenuRows.indexOfChild(prevFocus);
        }
        quickMenuRows.removeAllViews();

        choiceReturnRow = subMenuReturnRow = -1;
        subMenu = null;
        Channel ch = current();
        if (ch == null) { hideQuickMenu(); return; }
        quickMenuTitle.setText(ch.name);
        if (!ch.radio) {
            if (splitCount < MAX_SPLIT) {
                quickRow("➕️  " + I18n.t("Add stream"), multiView()
                        ? I18n.f("%d of %d streams", splitCount, MAX_SPLIT)
                        : I18n.t("Watch up to 4 channels at once"), () -> openPickerFromMenu(true));
            }
            quickRow("📺  " + I18n.t("Change channel"),
                    I18n.t("Search, groups, recent, or by country"), () -> openPickerFromMenu(false));
            VideoLevels levels = videoTracks(active().player);
            if (levels.choices().size() > 1) {
                quickRow("▤  " + I18n.t("Quality"), levels.label(levels.selected(active().options)), this::showQualityMenu);
            }
            // Only for streams that have captions (declared, or seen arriving).
            if (active().captionsAvailable()) {
                quickRow("💬  " + I18n.t("Closed Captions"),
                        I18n.t(active().options.captions(captionsOn()) ? "On" : "Off"), () -> showCaptionMenu(0));
            }
        } else {
            // Radio gets the same picker, for stations, without multi-view.
            quickRow("📻  " + I18n.t("Change station"),
                    I18n.t("Search, groups, recent, or by country"), () -> openPickerFromMenu(false));
        }
        // The channel's other streams (many channels have several): near the top, so it's easy to find.
        if (ch.streams(active().sourceIndex).size() > 1) {
            quickRow("📡  " + I18n.t("Switch stream"), streamSourceLabel(), this::chooseStreamSource);
        }
        final View[] groupsRow = {null};
        List<String> in = channelGroups.namesWith(ch, active().sourceIndex);
        groupsRow[0] = quickRow("📁  " + I18n.t("Groups"), in.isEmpty() ? I18n.t("Not in a group") : String.join(Channel.BETWEEN, in),
                () -> {
                    int at = quickMenuRows.indexOfChild(groupsRow[0]);
                    showGroupsOf(ch, active().sourceIndex, groupsRow[0], () -> populateQuickMenu(at));
                });
        if (multiView()) {
            quickRow("⛶  " + I18n.t("Watch this one full screen"), ch.name, () -> {
                hideQuickMenu();
                exitSplitScreen(true);
            });
            quickRow("➖  " + I18n.t("Remove this stream"), null, () -> {
                hideQuickMenu();
                removeActiveMultiViewStream();
            });
            String grid = I18n.t("Grid"), focus = I18n.t("Focus");
            String layouts = multiLayout.focus() ? grid + "    ✓ " + focus : "✓ " + grid + "    " + focus;
            quickRow("▦  " + I18n.t("Layout"), layouts, () -> {
                hideQuickMenu();
                multiLayout.select(multiLayout.focus() ? -1 : splitActive);
                prefs.edit().putString("set_multiFocus", multiLayout.focus() ? "on" : "off").apply();
                layoutPlayer();
                showSplitBar();
            });
            if (multiLayout.isSide(splitActive)) {
                quickRow("★  " + I18n.t("Put in main view"), null, () -> {
                    hideQuickMenu();
                    multiLayout.select(splitActive);
                    layoutPlayer();
                    showSplitBar();
                });
            }
        }
        addHealthRows();
        if (active().hasPrevious()) {
            Channel prev = active().prevChannel;
            String flag = prev.country != null && prev.country.length() == 2 ? Util.flag(prev.country) + " " : "";
            quickRow("↩  " + I18n.t(prev.radio ? "Previous station" : "Previous channel"), flag + prev.name, () -> {
                hideQuickMenu();
                active().previous();
            });
        }
        List<AudioOption> audios = audioOptions();
        if (audios.size() > 1) {
            String activeAudio = audios.get(0).label;
            for (AudioOption a : audios) if (a.selected) { activeAudio = a.label; break; }
            quickRow("🔊  " + I18n.t("Audio track"), activeAudio, this::chooseAudioTrack);
        }
        int left = sleepMinutesLeft();
        quickRow("🌙  " + I18n.t("Sleep timer"),
                left > 0 ? I18n.f("%d min left", left) : I18n.t("Off"), this::chooseSleepTimer);
        int n = quickMenuRows.getChildCount();
        if (n > 0) {
            int idx = Math.max(0, Math.min(keepIdx < 0 ? 0 : keepIdx, n - 1));
            quickMenuRows.getChildAt(idx).requestFocus();
        }
    }

    /** BACK in the picker then returns to the row it was opened from. */
    private void openPickerFromMenu(boolean adding) {
        int row = Math.max(0, quickMenuRows.indexOfChild(getCurrentFocus()));
        hideQuickMenu();
        showSplitPicker(adding);
        if (splitPickerShowing()) splitPickerMenuRow = row;
    }

    /** Back returns to the options that opened the picker, or to the video. */
    private void backFromSplitPicker() {
        int row = splitPickerMenuRow;
        hideSplitPicker();
        if (row < 0) return;
        showQuickMenu();
        if (quickMenuShowing()) populateQuickMenu(row);
    }

    private void hideQuickMenu() {
        if (!quickMenuShowing()) return;
        choiceReturnRow = subMenuReturnRow = -1;
        subMenu = null;
        quickMenuOverlay.setVisibility(View.GONE);
        if (fullscreen) playerFocus.requestFocus();
    }

    // ------------------------------------------------------------------ multi-view (2 to 4 streams)

    private final Runnable hideSplitBar = this::hideSplitHud;

    /**
     * One stream on screen. There is one kind for everything: the preview in the guide, full screen and every
     * multi-view tile are these, so whatever works for one works for all. The first pane is always there; leaving
     * multi-view keeps the chosen pane, with its player, and lets the others go.
     */
    private final class Pane implements Player.Listener {
        final FrameLayout box;
        final SurfaceView surface;
        final View cover;
        final ImageView logo;
        final ProgressBar spinner;
        final TextView status;
        final TextView badge;
        final TextView captions;

        ExoPlayer player; // null until something plays
        /**
         * Built for multi-view: quality steps up sooner (PaneSelection), which media3 lets a player set only when
         * it is built. Its buffering follows multi-view as it starts and ends (PaneLoadControl).
         */
        private boolean smallBuffer;
        private PaneLoadControl buffering;
        private boolean audible;

        Channel channel;
        List<Channel> playlist = new ArrayList<>();
        int playIndex = -1, sourceIndex;
        private final java.util.BitSet streamsFailed = new java.util.BitSet(); // this channel's, since somebody chose it
        private long playingSince; // when the stream first played, or 0
        final PlayCounter playTime = new PlayCounter();
        boolean failed;
        private boolean recorded; // whether the channel has been added to Recent yet
        String track; // the stream's own title, such as a radio station's song

        Channel prevChannel;
        private List<Channel> prevPlaylist;
        private int prevPlayIndex = -1;

        private static final int MAX_ZAP_SKIPS = 15;
        private int zapDirection, zapSkips;
        private Runnable pendingSkip;
        final RandomPlayback random = new RandomPlayback();
        private List<Channel> randomPool = Collections.emptyList();

        private final StallWatch stall = new StallWatch();
        private final Runnable stallCheck = this::checkStall;

        private int videoW, videoH;
        private float videoPar = 1f;

        StreamOptions options = new StreamOptions();
        StreamHealth health = new StreamHealth();
        private boolean captionsOn;
        /** Caption text has arrived on the current stream (captions are decoded even while hidden). */
        private boolean cuesSeen;

        Pane() {
            box = new FrameLayout(MainActivity.this);
            box.setBackgroundColor(Color.BLACK);
            surface = new SurfaceView(MainActivity.this);
            box.addView(surface, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER));
            cover = new View(MainActivity.this);
            cover.setBackgroundColor(Color.BLACK);
            box.addView(cover, new FrameLayout.LayoutParams(MATCH, MATCH));
            logo = new ImageView(MainActivity.this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setVisibility(View.GONE);
            box.addView(logo, new FrameLayout.LayoutParams(dp(80), dp(80), Gravity.CENTER));
            // updateRadioStage() puts the radio stage here.
            spinner = new ProgressBar(MainActivity.this);
            spinner.setIndeterminate(true);
            spinner.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
            spinner.setVisibility(View.GONE);
            box.addView(spinner, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
            status = text(13, TEXT, false);
            status.setGravity(Gravity.CENTER);
            status.setPadding(dp(12), dp(6), dp(12), dp(6));
            status.setBackground(round(0xCC000000, 0, 0));
            status.setVisibility(View.GONE);
            box.addView(status, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
            captions = text(15, Color.WHITE, false);
            captions.setGravity(Gravity.CENTER);
            captions.setPadding(dp(8), dp(3), dp(8), dp(4));
            captions.setBackgroundColor(0xB0000000);
            captions.setVisibility(View.GONE);
            FrameLayout.LayoutParams cap = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            cap.bottomMargin = dp(10);
            box.addView(captions, cap);
            badge = makePaneBadge();
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.START);
            blp.setMargins(dp(10), dp(10), dp(10), dp(10));
            box.addView(badge, blp);
            badge.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> liftHealth()); // its name changed
            box.setVisibility(View.GONE);
            box.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol || b - t != ob - ot) v.post(this::fit);
            });
            root.addView(box, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START));
        }

        // -------------------------------------------------------------- playing

        /** Plays a channel somebody chose. */
        void play(List<Channel> list, int index) {
            zapDirection = zapSkips = 0;
            random.cancel();
            randomPool = Collections.emptyList();
            change(list, index);
        }

        private void change(List<Channel> list, int index) {
            if (list == null || index < 0 || index >= list.size()) return;
            Channel next = list.get(index);
            if (channel != null && !channel.key().equals(next.key())) leave(this);
            playlist = list;
            playIndex = index;
            recordPlayTime(); // close out the time for the channel being left
            channel = next;
            if (options.tune(next.key())) health = new StreamHealth(); // another channel: its choices and readings start over
            track = null;
            recorded = false;
            stats.tried(channel);
            int stream = chosenStream(channel);
            if (channel.groupStream() >= 0) rememberStream(channel, stream); // also for resuming it later
            start(stream);
            paneChanged(this);
        }

        /** Previous channel then goes back to what that pane plays now, unless it doesn't work. */
        void leave(Pane from) {
            if (from.failed) return;
            prevChannel = from.channel;
            prevPlaylist = from.playlist;
            prevPlayIndex = from.playIndex;
        }

        /** Plays one of the channel's streams with a clean slate. */
        private void start(int stream) {
            cancelTimers();
            if (stream != sourceIndex) {
                track = null;
                options.newStream();
            }
            sourceIndex = stream;
            streamsFailed.clear();
            failed = false;
            options.uncapped = false;
            status(null);
            if (paused) { // playing something here ends the pause for all
                paused = false;
                for (Pane p : panes) if (p != this) p.unpause();
            }
            load();
        }

        /** Tries a channel that stopped working again, from the stream chosen for it. */
        void retry() {
            if (channel != null) switchTo(chosenStream(channel));
        }

        /** Plays on after a pause. */
        void unpause() {
            if (channel != null) switchTo(streamAfterPause(failed, sourceIndex, chosenStream(channel)));
        }

        void switchTo(int stream) {
            start(stream);
            if (this == active()) updateNowPlaying();
        }

        /** Carries on after WorldTV was off screen. */
        void resume() {
            if (failed) status(failedMessage()); // a skip to the next channel ended when WorldTV was left
            else if (channel != null) load();
        }

        private void load() {
            if (channel == null || channel.sources.isEmpty()) return;
            ensurePlayer();
            MediaSource source = buildMediaSource(channel.sources.get(Math.min(sourceIndex, channel.sources.size() - 1)));
            logLoading();
            resetTracks();
            videoW = videoH = 0;
            fit();
            cover.setVisibility(View.VISIBLE);
            if (channel.logo != null) {
                logo.setVisibility(View.VISIBLE);
                images.load(channel.logo, logo, 400);
            } else {
                logo.setImageDrawable(null);
                logo.setVisibility(View.GONE);
            }
            spinner.setVisibility(View.VISIBLE);
            player.setMediaSource(source);
            soundAskedAt = 0; // a stream starting isn't a pane being chosen
            stall.start(SystemClock.elapsedRealtime());
            playingSince = 0;
            player.prepare();
            player.setPlayWhenReady(true);
            armStall();
        }

        /** The player's Even volume, for Stream health. */
        private VolumeLeveler leveler;

        private void ensurePlayer() {
            if (player != null && smallBuffer == multiView()) return;
            dropPlayer();
            smallBuffer = multiView();
            applyEvenVolume();
            WholePictures renderers = new WholePictures(MainActivity.this);
            leveler = renderers.leveler;
            buffering = new PaneLoadControl();
            player = panePlayer(MainActivity.this, renderers, limit, buffering, smallBuffer).build();
            player.addListener(this);
            player.addAnalyticsListener(analytics);
            player.setVideoSurfaceView(surface);
            applyVolume();
        }

        private void dropPlayer() {
            if (player == null) return;
            soundAskedAt = 0;
            player.removeListener(this);
            player.release();
            player = null;
            audible = false;
            recordPlayTime();
        }

        boolean running() {
            return player != null && (player.isPlaying() || player.getPlaybackState() == Player.STATE_BUFFERING);
        }

        /** Only one pane at a time is heard, and that one asks other apps to be quiet. */
        void setAudible(boolean on) {
            if (player == null) return;
            decodeAudio(decodesAudio(on, multiView()));
            player.setVolume(on && (fullscreen || on("previewSound", true)) ? 1f : 0f);
            if (audible == on) return;
            audible = on;
            player.setAudioAttributes(AUDIO, on);
        }

        private void decodeAudio(boolean on) {
            TrackSelectionParameters now = player.getTrackSelectionParameters(), next = withAudio(now, on);
            if (next == now) return;
            long at = SystemClock.elapsedRealtime();
            soundAskedAt = on && player.isPlaying() ? at : 0; // timed only for a pane already playing
            if (on) options.tracksChanged(at); // the sound starting is no reason to lower quality
            player.setTrackSelectionParameters(next);
        }

        /** When a muted pane's sound was switched on, until it plays; 0 otherwise. */
        private long soundAskedAt;

        private final AnalyticsListener analytics = new AnalyticsListener() {
            /** For diagnostics: how long a pane chosen in multi-view took to be heard. */
            @Override public void onAudioPositionAdvancing(AnalyticsListener.EventTime time, long playoutStartSystemTimeMs) {
                if (soundAskedAt == 0) return;
                log("Sound after " + (SystemClock.elapsedRealtime() - soundAskedAt) + " ms");
                soundAskedAt = 0;
            }

            /** A level's size, once it plays: the limit for a small pane needs it when the stream lists rates only. */
            @Override public void onVideoInputFormatChanged(AnalyticsListener.EventTime time, Format format,
                                                            androidx.media3.exoplayer.DecoderReuseEvaluation reuse) {
                if (options.saw(format.bitrate, format.height, SystemClock.elapsedRealtime()) && paneHeight > 0) refreshLimits();
            }
        };

        /** Stops, keeping the channel. */
        void halt(String message) {
            random.cancel();
            cancelTimers();
            if (player != null) player.stop();
            if (message != null) status(message);
        }

        void cancelTimers() {
            ui.removeCallbacks(stallCheck);
            cancelSkip();
        }

        private void cancelSkip() {
            if (pendingSkip != null) ui.removeCallbacks(pendingSkip);
            pendingSkip = null;
        }

        private void skipLater(Runnable skip) {
            cancelSkip();
            pendingSkip = () -> {
                pendingSkip = null;
                skip.run();
            };
            ui.postDelayed(pendingSkip, 600);
        }

        /** Lets go of everything; the pane can be used again. */
        void release() {
            random.cancel();
            randomPool = Collections.emptyList();
            cancelTimers();
            dropPlayer();
            channel = prevChannel = null;
            playlist = new ArrayList<>();
            prevPlaylist = null;
            playIndex = prevPlayIndex = -1;
            zapDirection = zapSkips = 0;
            failed = false;
            track = null;
            options = new StreamOptions();
            health = new StreamHealth();
            clearCues();
            logo.setImageDrawable(null);
            logo.setVisibility(View.GONE);
            spinner.setVisibility(View.GONE);
            status(null);
            if (healthPane == this) syncHealth();
            badge.setVisibility(View.GONE);
            box.setVisibility(View.GONE);
            updateKeepScreenOn();
        }

        void status(String message) {
            status.setText(message == null ? "" : message);
            status.setVisibility(message == null ? View.GONE : View.VISIBLE);
            logo.setAlpha(message == null ? 1 : 0.25f); // behind the text
        }

        // -------------------------------------------------------------- changing channel

        /** The next channel of the list (or, with -1, the one before). */
        void zap(int delta) {
            random.cancel();
            zapSkips = 0;
            zap(delta, false);
        }

        private void zap(int delta, boolean skipping) {
            zapDirection = delta;
            java.util.Set<String> onScreen = multiView() ? channelsOnScreen() : null;
            int n = playlist.size();
            // Not in the list (a search or filter left it out): the first channel, or with -1 the last.
            int from = playIndex >= 0 ? playIndex : delta > 0 ? -1 : n;
            for (int step = 1; step <= n; step++) {
                int i = Math.floorMod(from + delta * step, n);
                Channel c = playlist.get(i);
                if (onScreen != null && !canAddStream(c, onScreen)) continue;
                if (skipping && (i == playIndex || stats.recentlyFailed(c))) continue;
                change(playlist, i);
                return;
            }
            zapDirection = zapSkips = 0;
            if (failed) status(failedMessage());
        }

        /** Whether there is a channel to go back to (one that isn't in another pane already). */
        boolean hasPrevious() {
            return prevChannel != null && !prevChannel.key().equals(channel.key()) && (!multiView() || canAddStream(prevChannel, channelsOnScreen()));
        }

        /** Jumps back and forth between this channel and the one before. */
        void previous() {
            if (!hasPrevious()) {
                toast(I18n.t(channel != null && channel.radio ? "No previous station yet" : "No previous channel yet"));
                return;
            }
            if (prevPlaylist != null && prevPlayIndex >= 0 && prevPlayIndex < prevPlaylist.size()
                    && prevPlaylist.get(prevPlayIndex).key().equals(prevChannel.key())) {
                play(prevPlaylist, prevPlayIndex);
            } else {
                play(Collections.singletonList(prevChannel), 0);
            }
        }

        /** Plays something from these, and keeps picking until a stream actually plays. */
        void playRandom(List<Channel> from) {
            zapDirection = zapSkips = 0;
            random.begin();
            randomPool = new ArrayList<>(from); // let go of in play() and release(): it can be the whole list
            if (channel != null && from.size() > 1) random.tried.add(channel.key()); // something else than now
            playRandomPick();
        }

        private void playRandomPick() {
            int pick = randomPick(randomPool, random.tried);
            if (pick < 0) {
                random.cancel();
                if (!failed) toast(I18n.t(radioMode ? "No stations found." : "No channels here."));
                else status(failedMessage());
                return;
            }
            random.tried.add(randomPool.get(pick).key());
            change(randomPool, pick);
        }

        // -------------------------------------------------------------- when a stream doesn't work

        /** Starts (or keeps) the once-a-second check, for a stream that buffers. */
        private void armStall() {
            stall.buffering(SystemClock.elapsedRealtime());
            watch();
        }

        private void watch() {
            ui.removeCallbacks(stallCheck);
            ui.postDelayed(stallCheck, 1000);
        }

        /**
         * While a stream buffers: keep waiting as long as data arrives, reload a stalled stream that had been
         * playing (at the live edge), and give up early when nothing has come in for a while.
         */
        private void checkStall() {
            if (player == null) return;
            if (player.getPlaybackState() == Player.STATE_READY) {
                checkFrozen();
                return;
            }
            StallWatch.Step step = stall.check(SystemClock.elapsedRealtime(), player.getBufferedPosition(),
                    settingInt("stallSecs", DEFAULT_STALL_SECS) * 1000L);
            if (step == StallWatch.Step.FAIL) {
                log("No data arrives: giving up on this stream");
                failover();
                return;
            }
            if (step == StallWatch.Step.RELOAD) {
                if (frozenLive(player)) {
                    log("The live feed stopped updating long ago: giving up on this stream");
                    failover();
                    return;
                }
                log("Stalled: reloading");
                reloadAtLiveEdge(player);
            }
            ui.removeCallbacks(stallCheck);
            ui.postDelayed(stallCheck, 1000);
        }

        /** While a stream plays: one whose picture (or everything) has stopped is reloaded at the live edge. */
        private void checkFrozen() {
            if (options.playing(SystemClock.elapsedRealtime(), player.isPlaying())) refreshLimits();
            if (player.isPlaying()) {
                DecoderCounters video = player.getVideoDecoderCounters();
                int pictures = -1;
                if (video != null && player.getVideoFormat() != null) pictures = pictures(video);
                StallWatch.Step step = stall.playing(SystemClock.elapsedRealtime(), pictures, player.getCurrentPosition());
                if (step == StallWatch.Step.FAIL) {
                    log("Frozen: giving up on this stream");
                    failover();
                    return;
                }
                if (step == StallWatch.Step.RELOAD) {
                    log("The picture froze: reloading");
                    reloadAtLiveEdge(player);
                }
            }
            watch();
        }

        /**
         * A stream that has played and then breaks (a live playlist that stops updating, a dropped connection,
         * falling behind the live window) is reloaded after a short pause, a few times, before it fails over.
         */
        private boolean recover(PlaybackException error) {
            ExoPlayer p = player;
            if (p == null) return false;
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                // Rejoin immediately, but let a persistently stale stream fail over.
                if (!stall.retryLiveEdge(SystemClock.elapsedRealtime())) return false;
                p.seekToDefaultPosition();
                p.prepare();
                return true;
            }
            if (frozenLive(p)) return false;
            long delay = stall.retryAfterError(SystemClock.elapsedRealtime());
            if (delay < 0) return false;
            log("Reloading in " + delay + " ms");
            ui.removeCallbacks(stallCheck);
            // After the idle state that follows the error, which hides the spinner.
            ui.post(() -> {
                if (!paused && !stopped && player == p && p.getPlayerError() != null) spinner.setVisibility(View.VISIBLE);
            });
            MediaItem item = p.getCurrentMediaItem();
            ui.postDelayed(() -> {
                // Skipped when something else happened meanwhile: another channel, a retry, or WorldTV left the screen.
                if (paused || stopped || player != p || p.getPlayerError() == null || p.getCurrentMediaItem() != item) return;
                reloadAtLiveEdge(p);
                stall.restart(SystemClock.elapsedRealtime());
                armStall();
            }, delay);
            return true;
        }

        /** The last error was the TV having no video decoder free, not the stream's fault. */
        private boolean noDecoder;

        /** Tries the channel's next stream; gives up with a message when none are left. */
        private void failover() {
            cancelTimers();
            boolean blame = !noDecoder;
            noDecoder = false;
            if (channel == null || failed) return;
            // Full quality would only ask for a bigger decoder.
            if (blame && liftCap()) {
                load();
                return;
            }
            if (blame) noteStreamFailed(channel, sourceIndex);
            // This one played for a while before it broke: the others, also those that failed back then, get their turn.
            if (playingSince > 0 && SystemClock.elapsedRealtime() - playingSince >= 60_000) streamsFailed.clear();
            streamsFailed.set(sourceIndex);
            int backup = nextStream();
            if (backup >= 0) {
                sourceIndex = backup;
                options.newStream();
                track = null;
                List<Integer> streams = channel.streams(sourceIndex);
                status(I18n.f("Trying backup stream %d of %d…", streams.indexOf(sourceIndex) + 1, streams.size()));
                load();
                showFailedMarks();
                if (this == active()) {
                    updateNowPlaying();
                    if (quickMenuShowing() && choiceReturnRow < 0 && subMenuReturnRow < 0) populateQuickMenu(-1); // "Switch stream" shows the new one
                }
                return;
            }
            failed = true;
            log("None of its streams worked");
            if (online() && blame) stats.failed(channel);
            showFailedMarks();
            if (this == active()) updateRadioStage();
            if (player != null) player.stop();
            spinner.setVisibility(View.GONE);
            if (random.retry()) {
                int request = random.token();
                status(I18n.t(channel.radio ? "That station isn't working. Trying another…" : "That channel isn't working. Trying another…"));
                skipLater(() -> {
                    if (!stopped && random.accepts(request)) playRandomPick();
                });
                return;
            }
            random.cancel();
            // Surfing carries on to the next one; a channel somebody chose stays, with the message.
            if (fullscreen && zapDirection != 0 && zapSkips < MAX_ZAP_SKIPS && on("skipBrokenZap", true) && playlist.size() > 1) {
                zapSkips++;
                int dir = zapDirection;
                status(I18n.t(channel.radio ? "That station isn't working. Skipping to next…" : "That channel isn't working. Skipping to next…"));
                skipLater(() -> {
                    if (fullscreen && zapDirection == dir) zap(dir, true);
                });
                return;
            }
            zapDirection = zapSkips = 0;
            status(failedMessage());
        }

        /** The next stream to try, those that worked the last time first, or -1 when all have failed now. */
        private int nextStream() {
            int n = channel.sources.size(), marked = -1;
            for (int k = 1; k < n; k++) {
                int i = (sourceIndex + k) % n;
                if (streamsFailed.get(i)) continue;
                if (!stats.streamFailing(channel, i)) return i;
                if (marked < 0) marked = i;
            }
            return marked;
        }

        private String failedMessage() {
            if (channel == null) return "";
            return I18n.t(channel.radio ? "This station isn't working right now.\nIt may be offline or blocked in your region."
                    : "This channel isn't working right now.\nIt may be offline or blocked in your region.")
                    + (fullscreen && !multiView() ? "\n\n" + I18n.t("Press ▲ or ▼ for another one.") : "");
        }

        /** The message says how to go on, which differs between the guide, full screen and multi-view. */
        void screenChanged() {
            // Four streams share the TV's memory: a pane that was alone buffers less once others join, and more again after.
            if (buffering != null) buffering.multiView = multiView();
            if (!fullscreen) {
                cancelSkip();
                zapDirection = zapSkips = 0;
            }
            if (failed && pendingSkip == null) status(failedMessage());
        }

        // -------------------------------------------------------------- what the player says

        @Override public void onPlaybackStateChanged(int state) {
            long now = SystemClock.elapsedRealtime();
            switch (state) {
                case Player.STATE_BUFFERING:
                    options.playing(now, false);
                    if (bufferingSince == 0) bufferingSince = now;
                    spinner.setVisibility(View.VISIBLE);
                    armStall();
                    break;
                case Player.STATE_READY:
                    if (!logPlayed) {
                        log("Plays after " + (now - loadingSince) + " ms");
                        boolean marked = stats.streamFailing(channel, sourceIndex);
                        stats.worked(channel, sourceIndex);
                        if (marked) showFailedMarks();
                    } else if (bufferingSince > 0 && now - bufferingSince >= 1000) {
                        log("Buffered for " + (now - bufferingSince) + " ms");
                        Format video = player.getVideoFormat();
                        if (video != null && options.canAdapt(bufferingSince)
                                && options.rebuffer(video.bitrate, videoTracks(player).rates.keySet())) {
                            log("Automatic quality: temporarily limiting video to " + options.autoLimit / 1000 + " kbps");
                            refreshLimits();
                        }
                    }
                    logPlayed = true;
                    bufferingSince = 0;
                    if (playingSince == 0) playingSince = now;
                    stall.ready();
                    watch();
                    spinner.setVisibility(View.GONE);
                    failed = false;
                    status(null);
                    if (!recorded && channel != null) {
                        recorded = true;
                        random.cancel();
                        zapDirection = zapSkips = 0;
                        // Only channels that actually played; an open Recent list isn't reshuffled under you.
                        if (recentLimit() > 0) recents.add(channel);
                    }
                    if (this == active()) updateRadioStage();
                    break;
                case Player.STATE_ENDED:
                    log("The stream ended");
                    failover();
                    break;
                default:
                    spinner.setVisibility(View.GONE);
            }
        }

        @Override public void onPlayerError(PlaybackException error) {
            StringBuilder b = new StringBuilder("Error ").append(error.getErrorCodeName());
            for (Throwable t = error.getCause(); t != null; t = t.getCause()) {
                if (t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                    b.append(", HTTP ").append(((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) t).responseCode);
                } else {
                    b.append(", ").append(t.getClass().getSimpleName());
                }
                if (t.getCause() == t) break;
            }
            log(b.toString());
            if (recover(error)) return;
            androidx.media3.common.Format given = error instanceof ExoPlaybackException ? ((ExoPlaybackException) error).rendererFormat : null;
            noDecoder = noVideoDecoderFree(error.errorCode, given == null ? null : given.sampleMimeType, error.getCause());
            failover();
        }

        @Override public void onVideoSizeChanged(VideoSize size) {
            if (size.width <= 0) return; // it stopped: the last picture keeps its shape
            log("Picture " + size.width + "×" + size.height + (cap > 0 ? " (limit for this pane: " + cap + "p"
                    + (rateCap != Integer.MAX_VALUE ? ", " + StreamHealth.video(0, 0, 0, rateCap) : "") + ")" : ""));
            boolean heightChanged = videoH != size.height;
            videoW = size.width;
            videoH = size.height;
            if (heightChanged && this == active() && fullscreen && infoBar.isShown()) updateInfo();
            videoPar = size.pixelWidthHeightRatio > 0 ? size.pixelWidthHeightRatio : 1f;
            fit();
            logo.setVisibility(View.GONE);
        }

        @Override public void onRenderedFirstFrame() {
            cover.setVisibility(View.GONE);
        }

        @Override public void onIsPlayingChanged(boolean isPlaying) {
            recordPlayTime();
            updateKeepScreenOn();
        }

        @Override public void onMediaMetadataChanged(MediaMetadata metadata) {
            String title = formatTrackMetadata(metadata);
            if (TextUtils.equals(title, track)) return;
            track = title;
            if (this != active()) return;
            updateNowPlaying();
            updateRadioStage();
        }

        // For the companion website's diagnostics. Never the stream's address.
        private long loadingSince, bufferingSince; // 0 when not
        private boolean logPlayed;

        private void log(String event) {
            Diagnostics.log((multiView() ? "Pane " + (Arrays.asList(panes).indexOf(this) + 1) + " of " + splitCount + ": " : "") + event,
                    channel == null ? null : channel.name);
        }

        private void logLoading() {
            loadingSince = SystemClock.elapsedRealtime();
            bufferingSince = 0;
            logPlayed = false;
            log((channel.radio ? "Radio: loading stream " : "TV: loading stream ") + (sourceIndex + 1) + " of " + channel.sources.size());
        }

        // -------------------------------------------------------------- on screen

        /** Puts the pane somewhere; MATCH for width and height is the whole screen. */
        private int baseCaptionSize = 15;

        void styleCaptions() {
            CaptionChoice size = CaptionChoice.SIZE, position = CaptionChoice.POSITION;
            int percent = Integer.parseInt(size.values[captionChoice(size)]);
            captions.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseCaptionSize * percent / 100f);
            String where = position.values[captionChoice(position)];
            int vertical = "top".equals(where) ? Gravity.TOP : "center".equals(where) ? Gravity.CENTER_VERTICAL : Gravity.BOTTOM;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) captions.getLayoutParams();
            int gravity = vertical | Gravity.CENTER_HORIZONTAL;
            if (lp.gravity != gravity) {
                lp.gravity = gravity;
                lp.topMargin = vertical == Gravity.TOP ? dp(10) : 0;
                lp.bottomMargin = vertical == Gravity.BOTTOM ? dp(10) : 0;
                captions.setLayoutParams(lp);
            }
        }

        void place(int x, int y, int w, int h, int captionSize) {
            baseCaptionSize = captionSize;
            styleCaptions();
            box.setVisibility(View.VISIBLE);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
            if (lp.width == w && lp.height == h && lp.leftMargin == x && lp.topMargin == y) return;
            lp.width = w;
            lp.height = h;
            lp.leftMargin = x;
            lp.topMargin = y;
            box.setLayoutParams(lp);
        }

        /** The picture keeps its shape inside the pane. */
        private void fit() {
            int cw = box.getWidth(), ch = box.getHeight();
            int w = MATCH, h = MATCH;
            if (videoW > 0 && videoH > 0 && cw > 0 && ch > 0) {
                float aspect = videoW * videoPar / videoH;
                if ((float) cw / ch > aspect) {
                    h = ch;
                    w = Math.round(ch * aspect);
                } else {
                    w = cw;
                    h = Math.round(cw / aspect);
                }
            }
            resize(surface, w, h);
            int side = Math.max(dp(40), Math.round(Math.min(cw, ch) * 0.45f));
            resize(logo, side, side);
        }

        private void resize(View v, int w, int h) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (lp.width == w && lp.height == h) return;
            lp.width = w;
            lp.height = h;
            v.setLayoutParams(lp);
        }

        /** Reads the player once, into the Stream health tile. Called only while it shows this pane. */
        void sampleHealth() {
            ExoPlayer p = player;
            StreamHealth.State state = p == null ? StreamHealth.State.LOADING
                    : StreamHealth.state(failed || p.getPlayerError() != null, p.getPlaybackState(),
                    p.getPlayWhenReady(), p.isPlaying(), paused);
            long buffering = health.track(state, SystemClock.uptimeMillis());
            android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
            b.append(I18n.t("Stream health"), new android.text.style.StyleSpan(Typeface.BOLD), 0);
            b.append("  ");
            b.append("● " + I18n.t(state.label), new android.text.style.ForegroundColorSpan(state.color), 0);
            // With several streams on screen, which one these are.
            if (multiView() && channel != null) b.append('\n').append(channel.name, new android.text.style.StyleSpan(Typeface.BOLD), 0);
            if (p != null) {
                Format v = p.getVideoFormat(), a = p.getAudioFormat();
                if (v != null) {
                    healthRow(b, "Video", StreamHealth.video(v.width, v.height, v.frameRate, v.bitrate));
                    healthRow(b, "Codec", StreamHealth.codec(v.codecs, v.sampleMimeType));
                }
                if (a != null) {
                    healthRow(b, "Audio", StreamHealth.audio(StreamHealth.codec(a.codecs, a.sampleMimeType),
                            a.sampleRate, a.channelCount, a.bitrate));
                    if (VolumeLeveler.enabled && leveler != null) {
                        healthRow(b, "Even volume", String.format(Locale.ROOT, "%+.1f dB", leveler.gainDb()));
                    }
                }
                if (p.getPlaybackState() != Player.STATE_IDLE) {
                    healthRow(b, "Buffer", StreamHealth.seconds(p.getTotalBufferedDuration() / 1000.0));
                }
                long delay = behindLiveEdge(p);
                if (delay != C.TIME_UNSET) {
                    healthRow(b, "Live delay", StreamHealth.delay(delay)
                            + (frozenLive(p) ? Channel.KINDS + I18n.t("feed stopped updating") : ""));
                }
                androidx.media3.exoplayer.DecoderCounters counters = p.getVideoDecoderCounters();
                if (counters != null) {
                    counters.ensureUpdated();
                    healthRow(b, "Dropped frames", String.valueOf(counters.droppedBufferCount));
                }
            }
            healthRow(b, "Time buffering", StreamHealth.seconds(buffering / 1000.0));
            healthTile.setText(b);
        }

        private void healthRow(android.text.SpannableStringBuilder b, String label, String value) {
            if (value == null || value.isEmpty()) return;
            b.append('\n');
            b.append(I18n.t(label), new android.text.style.ForegroundColorSpan(MUTED), 0);
            b.append("  ").append(value);
        }

        void resetTracks() {
            clearCues();
            cuesSeen = false;
            captionsOn = options.captions(captionsOn());
            TrackSelectionParameters.Builder b = player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO);
            b.clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            setVideoLimits(b, new VideoLevels()); // its levels are known once it loads
            configureText(b);
        }

        /** Multi-view: the tallest picture worth decoding for this pane's size, or 0 for no limit. */
        private int paneHeight;
        /** The limit in use, and whether the stream has quality levels above it. */
        private int cap, rateCap = Integer.MAX_VALUE;
        private boolean tallerThanCap;
        /** What the player's quality choice keeps to; it follows cap and rateCap. */
        private final PaneSelection.Limit limit = new PaneSelection.Limit();

        /**
         * A small pane gets a lower quality level of the stream it is playing, when it has several. Other
         * streams of the channel are never swapped in for this: they can carry different programs.
         */
        private void setVideoLimits(TrackSelectionParameters.Builder b, VideoLevels levels) {
            java.util.Set<Integer> heights = levels.heights.keySet();
            cap = options.cap(paneHeight, heights);
            // Levels without sizes pass any size limit: those are limited by rate instead.
            rateCap = levels.byRate() ? options.rateCap(paneHeight, levels.rates.keySet()) : Integer.MAX_VALUE;
            tallerThanCap = StreamOptions.tallerThan(cap, heights)
                    || (rateCap != Integer.MAX_VALUE && levels.rates.keySet().stream().anyMatch(r -> r > rateCap));
            // The pane's size goes to the quality choice itself (PaneSelection), not to the player's settings.
            limit.height = cap;
            limit.rate = rateCap;
            b.setMaxVideoBitrate(options.autoLimit).clearVideoSizeConstraints();
        }

        void limitTo(int height) {
            if (paneHeight == height) return;
            paneHeight = height;
            refreshLimits();
        }

        /** The lower quality didn't work: true when the same stream is worth another try without the limit. */
        boolean liftCap() {
            if (options.releaseRateLimit()) {
                log("Retrying the same stream without the temporary bitrate limit");
                return true;
            }
            if (!tallerThanCap || options.uncapped) return false;
            options.uncapped = true;
            log("The lower quality failed: trying the same stream at full quality");
            return true;
        }

        void applyQuality(TrackSelectionOverride choice) {
            if (player == null) return;
            TrackSelectionParameters.Builder b = player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            setVideoLimits(b, videoTracks(player));
            if (choice != null) b.setOverrideForType(choice);
            applyVideoParameters(b.build());
        }

        void refreshLimits() {
            if (player == null) return;
            TrackSelectionParameters.Builder b = player.getTrackSelectionParameters().buildUpon();
            setVideoLimits(b, videoTracks(player));
            applyVideoParameters(b.build());
        }

        private void applyVideoParameters(TrackSelectionParameters next) {
            if (next.equals(player.getTrackSelectionParameters())) return;
            options.tracksChanged(SystemClock.elapsedRealtime());
            player.setTrackSelectionParameters(next);
        }

        void setCaptions(boolean on) {
            if (player == null || captionsOn == on) return;
            captionsOn = on;
            clearCues();
            if (on) onCues(player.getCurrentCues());
        }

        /**
         * True when the stream has captions: it declares a caption or subtitle track, or caption text has
         * arrived. Streams that don't declare theirs still get an empty caption track from the player, so
         * an undeclared track alone doesn't count.
         */
        boolean captionsAvailable() {
            if (player == null) return false;
            if (cuesSeen) return true;
            for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
                if (group.getType() != C.TRACK_TYPE_TEXT) continue;
                for (int i = 0; i < group.length; i++) {
                    Format f = group.getTrackFormat(i);
                    if (f.label != null || (f.language != null && !"und".equals(f.language))) return true;
                }
            }
            return false;
        }

        /** Captions are always decoded (cheap), so their arrival can be noticed; they're shown only when on. */
        private void configureText(TrackSelectionParameters.Builder b) {
            b.clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setPreferredTextLanguage(I18n.locale().getLanguage()).setSelectUndeterminedTextLanguage(true);
            player.setTrackSelectionParameters(b.build());
        }

        private void clearCues() {
            captions.setText("");
            captions.setVisibility(View.GONE);
        }

        @Override public void onCues(CueGroup cues) {
            if (player == null) return;
            if (!cuesSeen) {
                for (Cue cue : cues.cues) if (cue.text != null && cue.text.length() > 0) cuesSeen = true;
            }
            if (!captionsOn) return;
            captions.setText(joinCues(cues.cues));
            captions.setVisibility(captions.length() == 0 ? View.GONE : View.VISIBLE);
        }

        @Override public void onTracksChanged(Tracks tracks) {
            if (player == null) return;
            if (!tracks.getGroups().isEmpty()) {
                VideoLevels available = videoTracks(player);
                if (!options.automatic() && !available.choices().isEmpty()) {
                    TrackSelectionOverride choice = available.choices().get(available.selected(options));
                    if (choice == null) options.quality(0, false);
                    if (choice == null || !player.getTrackSelectionParameters().overrides.containsValue(choice)) {
                        applyQuality(choice);
                    }
                }
                refreshLimits(); // the pane's limits for these levels; nothing changes when they are the same
            }
            // A caption track is selected even while captions are off, so their arrival is noticed.
            TrackSelectionOverride fallback = null;
            for (Tracks.Group group : tracks.getGroups()) {
                if (group.getType() != C.TRACK_TYPE_TEXT) continue;
                if (group.isSelected()) return;
                if (fallback != null) continue;
                for (int i = 0; i < group.length; i++) {
                    if (group.isTrackSupported(i)) {
                        fallback = new TrackSelectionOverride(group.getMediaTrackGroup(), i);
                        break;
                    }
                }
            }
            if (fallback != null) player.setTrackSelectionParameters(player.getTrackSelectionParameters()
                    .buildUpon().setOverrideForType(fallback).build());
        }
    }

    /**
     * Caption lines to show, one per cue. HLS subtitle segments repeat a cue that crosses into the next
     * segment (Pluto does), so the player can hold the same line twice at once: show it only once.
     */
    private static String words(CharSequence text) {
        return text.toString().replaceAll("\\s+", " ").trim();
    }

    static CharSequence joinCues(List<Cue> cues) {
        StringBuilder lines = new StringBuilder();
        java.util.Set<String> seenCues = new java.util.HashSet<>(), linesSeen = new java.util.HashSet<>();
        for (Cue cue : cues) {
            if (cue.text == null || cue.text.length() == 0) continue;
            // Copies can differ in spacing or where the line breaks: compare the words only.
            if (!seenCues.add(words(cue.text))) continue;
            for (String line : cue.text.toString().split("\n")) {
                String key = words(line);
                if (key.isEmpty() || !linesSeen.add(key)) continue; // a line already on screen shows once
                if (lines.length() > 0) lines.append('\n');
                lines.append(line.trim());
            }
        }
        return lines;
    }

    private TextView makePaneBadge() {
        TextView b = marquee(text(14, Color.WHITE, true), true);
        b.setMaxWidth(dp(340));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setBackground(round(0xCC0D1117, 0x44FFFFFF, dp(1)));
        b.setVisibility(View.GONE);
        return b;
    }

    private void buildSplitScreen() {
        splitOutline = new SplitOutline(ui, dp(3), ACCENT);
        badgeBgActive = round(0xD91E3A5F, ACCENT, dp(1));
        badgeBgIdle = round(0xCC0D1117, 0x33FFFFFF, dp(1));

        splitBar = vbox();
        splitBar.setPadding(dp(24), dp(16), dp(24), dp(16));
        splitBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000}));
        splitHint = text(13, 0xFFD0D7DE, false);
        splitHint.setGravity(Gravity.CENTER);
        splitHint.setText(KeyHints.row(I18n.t("◀ ▲ ▼ ▶  pick stream"), I18n.t("OK  change stream"),
                I18n.t("Hold OK  options"), I18n.t("BACK  exit multi-view")));
        splitBar.addView(splitHint);
        splitBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> liftOverlays());
        splitBar.setVisibility(View.GONE);
        root.addView(splitBar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        buildSplitPicker();
    }

    private java.util.Set<String> channelsOnScreen() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Pane p : panes) if (p.channel != null) out.add(p.channel.key());
        return out;
    }

    static boolean canAddStream(Channel channel, java.util.Set<String> playing) {
        return !channel.radio && !channel.sources.isEmpty() && !playing.contains(channel.key());
    }

    /** Commit the new pane only after the viewer has chosen its channel. */
    private void addMultiViewStream(List<Channel> choices, int position) {
        // A pane may have gone on to another channel while the picker was open.
        if (!canAddStream(choices.get(position), channelsOnScreen())) {
            refreshSplitPickerList();
            return;
        }
        addPane(p -> p.play(choices, position));
    }

    private void addPane(java.util.function.Consumer<Pane> play) {
        if (!fullscreen || current() == null || current().radio || splitCount >= MAX_SPLIT) return;
        hideSplitPicker();
        if (!multiView()) {
            multiLayout.select(on("multiFocus", false) ? 0 : -1);
            setInfoVisible(false);
            ui.removeCallbacks(hideInfo);
        }
        play.accept(panes[splitCount++]);
        panesChanged();
    }

    /** After a pane was added, removed or moved. */
    private void panesChanged() {
        layoutPlayer();
        applyVolume();
        updateRadioStage();
        for (int i = 0; i < splitCount; i++) panes[i].screenChanged();
        showSplitBar();
    }

    private void removeActiveMultiViewStream() {
        if (!multiView()) return;
        if (splitCount <= 2) {
            // Removing the active stream in 2-stream mode keeps the OTHER stream in full screen.
            splitActive = splitActive == 0 ? 1 : 0;
            exitSplitScreen(true);
            return;
        }
        multiLayout.remove(splitActive);
        Pane gone = active();
        int last = splitCount - 1;
        System.arraycopy(panes, splitActive + 1, panes, splitActive, last - splitActive);
        panes[last] = gone;
        splitCount--;
        splitActive = Math.min(splitActive, splitCount - 1);
        gone.release();
        saveLast();
        panesChanged();
    }

    /** Navigates between Multi-View panes spatially using ◀ ▲ ▼ ▶ (dir: 0=up, 1=right, 2=down, 3=left). */
    private void moveSplitFocus(int dir) {
        if (!multiView()) return;
        // Once the cue has faded, the first direction press reveals the audio source.
        if (splitOutline.visible()) {
            int next = multiLayout.move(splitCount, splitActive, dir);
            if (next != splitActive) {
                splitActive = next;
                recordPlayTime();
                applyVolume();
                syncHealth();
            }
        }
        showSplitBar();
    }

    /** Back to one stream: the active one, or else the first. It plays on without a break. */
    private void exitSplitScreen(boolean keepActive) {
        if (!multiView()) return;
        hideSplitPicker();
        if (keepActive) {
            Pane kept = active();
            panes[splitActive] = panes[0];
            panes[0] = kept;
            if (splitActive > 0) kept.leave(panes[splitActive]);
        }
        splitOutline.clear();
        splitCount = 1;
        splitActive = 0;
        ui.removeCallbacks(hideSplitBar);
        hideSplitHud();
        for (int i = 1; i < panes.length; i++) panes[i].release();
        saveLast();
        layoutPlayer();
        applyVolume();
        recordPlayTime();
        updateNowPlaying();
        panes[0].screenChanged();
        channelAdapter.notifyDataSetChanged();
        if (fullscreen && keepActive) showInfo();
    }

    private void stylePaneBadge(TextView badge, Channel c, boolean active) {
        if (!multiView() || c == null) {
            badge.setVisibility(View.GONE);
            return;
        }
        badge.setText((active ? "🔊  " : "🔇  ") + c.name);
        badge.setTextColor(active ? Color.WHITE : MUTED);
        badge.setBackground(active ? badgeBgActive : badgeBgIdle);
        badge.setVisibility(View.VISIBLE);
    }

    private void showSplitBar() {
        if (!multiView() || splitBar == null || stopped) return;
        splitOutline.show(active().box);
        for (Pane p : panes) stylePaneBadge(p.badge, p.channel, p == active());
        splitBar.setVisibility(View.VISIBLE);
        liftOverlays();
        ui.removeCallbacks(hideSplitBar);
        ui.postDelayed(hideSplitBar, settingInt("infoSecs", 5) * 1000L);
    }

    private void hideSplitHud() {
        if (splitBar != null) splitBar.setVisibility(View.GONE);
        for (Pane p : panes) p.badge.setVisibility(View.GONE);
        liftOverlays();
    }

    /** The picker's Random tab: one of the channels its search and filters leave, for the active pane. */
    private void playRandomFromPicker() {
        List<Channel> pool = new ArrayList<>(splitPickerChannels);
        if (randomFromPopular(splitPickerRadio, splitPickerTab != TAB_BROWSE || !filterQuery(true).isEmpty())) {
            hideSplitPicker();
            playRandomStation(pool);
            return;
        }
        String problem = randomProblem(pool, splitPickerRadio);
        if (problem != null) {
            toast(problem); // the pop-up stays, to choose something else
            return;
        }
        if (splitPickerAdding) {
            addPane(p -> p.playRandom(pool));
            return;
        }
        hideSplitPicker();
        playRandom(pool);
    }

    // The tabs above Search & browse and in the channel pop-up.
    private static final int TAB_BROWSE = 0, TAB_GROUPS = 1, TAB_RECENT = 2, TAB_RANDOM = 3;

    private LinearLayout tabRow(LinearLayout parent, java.util.function.IntConsumer onTab) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        String[] labels = {
                "🔍 " + I18n.t("Search & browse"),
                "📁 " + I18n.t("Groups"),
                "🕘 " + I18n.t("Recent"),
                "🎲 " + I18n.t("Random"),
        };
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            TextView b = text(13, TEXT, true);
            b.setText(labels[i]);
            b.setSingleLine(true);
            b.setPadding(dp(10), dp(6), dp(10), dp(6));
            b.setFocusable(true);
            b.setClickable(true);
            stylePill(b);
            b.setOnClickListener(v -> onTab.accept(tab));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.rightMargin = dp(6);
            row.addView(b, lp);
        }
        scroll.addView(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(10);
        parent.addView(scroll, lp);
        return row;
    }

    private static int groupOfTab(int tab) {
        return tab == TAB_GROUPS ? Group.GROUPS : tab == TAB_RECENT ? Group.RECENT : Group.SEARCH;
    }

    /** Opens a tab of the main page, without moving the highlight. */
    private void showBrowseTab(int tab) {
        // Random picks from the list showing; from Groups and Recent it goes back to the search and filters, as in the pop-up.
        if (tab == TAB_RANDOM && currentGroup != null && currentGroup.type != Group.GROUPS && currentGroup.type != Group.RECENT) return;
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            if (g.type != groupOfTab(tab)) continue;
            leftList.setSelection(i);
            if (g != currentGroup) {
                if (currentGroup != null && channelList.getSelectedItemPosition() >= 0) {
                    browsePositions.put(currentGroup, new ListCursor(shownCountries, shown, channelList.getSelectedItemPosition()));
                }
                openGroup(g);
                ListCursor previous = browsePositions.get(g);
                if (previous != null && channelAdapter.getCount() > 0) channelList.setSelection(previous.resolve(shownCountries, shown));
            }
            return;
        }
    }

    private void openBrowseTab(int tab) {
        showBrowseTab(tab);
        if (tab == TAB_RANDOM) {
            boolean searched = currentGroup == null || currentGroup.type != Group.SEARCH || !filterQuery(false).isEmpty();
            if (randomFromPopular(radioMode, searched)) playRandomStation(shown);
            else playRandom(shown);
        } else if (channelAdapter.getCount() > 0) {
            channelList.requestFocus();
        }
    }

    /** The tab of the list showing, else the first. */
    private View browseTabTarget() {
        for (int i = 0; i < browseTabs.getChildCount(); i++) if (browseTabs.getChildAt(i).isSelected()) return browseTabs.getChildAt(i);
        return browseTabs.getChildAt(0);
    }

    /** ← → ↑ ↓ above the list on the main page; they work as in the pop-up, and → at the end goes to full screen. */
    /** The next shown chip or tab to the right (or left) of {@code f} in its row, or null at the end. */
    private static View besideAlongRow(View f, boolean right) {
        if (f == null || !(f.getParent() instanceof ViewGroup)) return null;
        ViewGroup row = (ViewGroup) f.getParent();
        for (int i = row.indexOfChild(f) + (right ? 1 : -1); i >= 0 && i < row.getChildCount(); i += right ? 1 : -1) {
            if (row.getChildAt(i).getVisibility() == View.VISIBLE) return row.getChildAt(i);
        }
        return null;
    }

    private boolean browseBarKey(int k, boolean down, int repeat) {
        View f = getCurrentFocus();
        if (fullscreen || f == null || f == channelList || !isInside(f, midPane)) return false;
        boolean inTabs = isInside(f, browseTabs);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (inTabs) return true;
                if (f != searchBox && searchBox.getVisibility() == View.VISIBLE) return false;
                if (down) browseTabTarget().requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!inTabs && f != searchBox) return false;
                if (down) {
                    View to = inTabs && searchBox.getVisibility() == View.VISIBLE ? searchBox
                            : f == searchBox || browseBar.getVisibility() == View.VISIBLE ? browseFilterTarget()
                            : null;
                    if (to == null || to == f) to = channelAdapter.getCount() > 0 ? channelList : null;
                    if (to != null) to.requestFocus();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                boolean right = k == KeyEvent.KEYCODE_DPAD_RIGHT;
                View next = null;
                if (f == searchBox) {
                    if (!right || searchBox.getSelectionEnd() < searchBox.length()) return false;
                } else {
                    next = besideAlongRow(f, right);
                }
                if (next != null) {
                    if (down) {
                        next.requestFocus();
                        if (inTabs) showBrowseTab(browseTabs.indexOfChild(next));
                    }
                    return true;
                }
                if (!right || current() == null) return false;
                if (down && repeat == 0) previewFullscreen();
                return true;
            }
            default:
                return false;
        }
    }

    private void buildSplitPicker() {
        splitPickerOverlay = new FrameLayout(this);
        LinearLayout panel = sidePanel(splitPickerOverlay, 530);

        splitPickerTitle = marquee(text(20, TEXT, true), true);
        splitPickerCount = text(14, MUTED, false);
        splitPickerCount.setSingleLine(true);
        splitPickerCount.setPadding(dp(12), 0, 0, 0);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(splitPickerTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        titleRow.addView(splitPickerCount, new LinearLayout.LayoutParams(WRAP, WRAP));
        panel.addView(titleRow);

        TextView sub = text(12, MUTED, false);
        sub.setText(KeyHints.row(I18n.t("◀ ▶  switch tab  ·  OK  select  ·  BACK  go back"),
                I18n.t("Hold ▲ ▼  ·  jump by letter")));
        sub.setPadding(0, dp(3), 0, dp(12));
        panel.addView(sub);

        splitPickerTabs = tabRow(panel, tab -> {
            if (tab == TAB_RANDOM) playRandomFromPicker();
            else selectSplitPickerTab(tab);
        });

        splitPickerSearch = searchField(true);
        splitPickerSearch.setOnFocusChangeListener((v, has) -> {
            if (has || !splitPickerShowing() || splitPickerChannels.isEmpty()) return;
            rememberSearch(splitPickerSearch.getText().toString(), true);
        });
        splitPickerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (!splitPickerShowing()) return;
                if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
                pendingSplitSearch = () -> {
                    pendingSplitSearch = null;
                    if (splitPickerShowing()) refreshSplitPickerList();
                };
                ui.postDelayed(pendingSplitSearch, splitPickerRadio ? 900 : 300);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.bottomMargin = dp(10);
        panel.addView(splitPickerSearch, slp);

        splitPickerFilterRow = browseChipRow(panel);
        ((LinearLayout.LayoutParams) ((View) splitPickerFilterRow.getParent()).getLayoutParams()).bottomMargin = dp(8);

        FrameLayout listWrap = new FrameLayout(this);
        splitPickerList = new ListView(this);
        splitPickerList.setDivider(new ColorDrawable(Color.TRANSPARENT));
        splitPickerList.setDividerHeight(dp(4));
        splitPickerList.setSelector(focusRing()); // as in Search & browse
        splitPickerList.setDrawSelectorOnTop(true);
        splitPickerList.setVerticalScrollBarEnabled(false);
        splitPickerEmpty = text(14, MUTED, false);
        splitPickerEmpty.setGravity(Gravity.CENTER);
        splitPickerEmpty.setText(I18n.t("No channels here."));
        splitPickerList.setEmptyView(splitPickerEmpty);
        splitPickerAdapter = new ChannelAdapter(true);
        splitPickerList.setAdapter(splitPickerAdapter);
        splitPickerList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0) return;
            if (position < splitPickerCountries.size()) {
                Group g = splitPickerCountries.get(position);
                rememberSearch(g.type == Group.CATEGORY ? categoryLabel(g.id, splitPickerRadio) : g.name(), true);
                if (splitPickerRadio) {
                    radioBrowse.country(g.id);
                    setPickerQuery("");
                    changeRadioFilter(true);
                } else if (g.type == Group.CATEGORY) choosePickerCategory(g.id, true);
                else choosePickerCountry(g.id, true);
                return;
            }
            int at = position - splitPickerCountries.size();
            if (at >= splitPickerChannels.size()) return;
            List<Channel> copy = new ArrayList<>(splitPickerChannels);
            chooseStream(copy.get(at), splitPickerList, () -> {
                tieToGroup(copy, at, true);
                if (splitPickerAdding) {
                    addMultiViewStream(copy, at);
                } else {
                    hideSplitPicker();
                    play(copy, at, false);
                }
            });
        });
        listWrap.addView(splitPickerList, new FrameLayout.LayoutParams(MATCH, MATCH));
        listWrap.addView(splitPickerEmpty, new FrameLayout.LayoutParams(MATCH, MATCH));
        panel.addView(listWrap, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }

    private boolean splitPickerShowing() {
        return splitPickerOverlay != null && splitPickerOverlay.getVisibility() == View.VISIBLE;
    }

    private void showSplitPicker(boolean adding) {
        if (!fullscreen || (adding && splitCount >= MAX_SPLIT)) return;
        pickerPositions.clear();
        splitPickerAdding = adding;
        splitPickerMenuRow = -1;
        Channel shownCh = current();
        splitPickerRadio = !adding && shownCh != null && shownCh.radio;
        // Starts with the country, category and language chosen in Search & browse.
        pickCountry = browseCountry;
        pickCategory = browseCategory;
        pickLang = setting("broadcastLang", "any");
        pickGroup = pageGroup != null ? pageGroup : statePrefs.getString("group", null);
        ui.removeCallbacks(hideSplitBar);
        setPickerQuery("");
        selectSplitPickerTab(0);
        // Start on the channel that's playing, when it's in the list.
        if (!adding && shownCh != null) {
            int at = indexOfKey(splitPickerChannels, shownCh.key());
            if (at >= 0) splitPickerList.setSelection(at);
        }
        splitPickerOverlay.setVisibility(View.VISIBLE);
        if (splitPickerAdapter.getCount() > 0) {
            splitPickerList.requestFocus();
        } else {
            splitPickerTabs.getChildAt(0).requestFocus();
        }
    }

    private void hideSplitPicker() {
        if (!splitPickerShowing()) return;
        hideKeyboard();
        splitPickerOverlay.setVisibility(View.GONE);
        pickerFocusWhenLoaded = false;
        splitPickerLoad++;
        if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
        pendingSplitSearch = null;
        splitPickerAdding = false;
        if (multiView()) showSplitBar();
        if (fullscreen) playerFocus.requestFocus();
    }

    private void selectSplitPickerTab(int tab) {
        showSplitPickerTab(tab);
        if (!splitPickerShowing()) return;
        if (splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
        else splitPickerTabs.getChildAt(tab).requestFocus();
    }

    /** Fills the list for a tab without moving the highlight. */
    private void showSplitPickerTab(int tab) {
        if (splitPickerShowing()) {
            int at = splitPickerList.getSelectedItemPosition();
            if (at >= 0) pickerPositions.put(splitPickerTab, new ListCursor(splitPickerCountries, splitPickerChannels, at));
        }
        splitPickerTab = tab;
        for (int i = 0; i < splitPickerTabs.getChildCount(); i++) splitPickerTabs.getChildAt(i).setSelected(i == tab);
        refreshSplitPickerList();
        restorePickerPosition();
    }

    private void restorePickerPosition() {
        if (splitPickerAdapter.getCount() == 0) return;
        ListCursor previous = pickerPositions.get(splitPickerTab);
        splitPickerList.setSelection(previous == null ? 0 : previous.resolve(splitPickerCountries, splitPickerChannels));
    }

    /** Random has no list of its own. */
    private int nextSplitPickerTab(int from, boolean right, boolean withRandom) {
        int n = withRandom ? TAB_RANDOM + 1 : TAB_RANDOM;
        return (from + (right ? 1 : n - 1)) % n;
    }

    /** Typing in the pop-up starts empty, as in Search & browse; the last one stays in Recent searches. */
    private void focusPickerSearch() {
        String old = splitPickerSearch.getText().toString().trim();
        if (!old.isEmpty()) {
            rememberSearch(old, true);
            setPickerQuery("");
            refreshSplitPickerList();
        }
        focusField(splitPickerSearch);
    }

    /** Sets the search text without starting another search. */
    private void setPickerQuery(String q) {
        splitPickerSearch.setText(q);
        splitPickerSearch.setSelection(q.length());
        if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
        pendingSplitSearch = null;
    }

    /** Where ↑ from the list and ↓ from the search box land: the filter that is set, else the first one. */
    private View pickerFilterTarget(View otherwise) {
        if (((View) splitPickerFilterRow.getParent()).getVisibility() != View.VISIBLE) return otherwise;
        View chip = selectedChip(splitPickerFilterRow);
        if (chip == null) chip = splitPickerFilterRow.getChildAt(0);
        return chip != null ? chip : otherwise;
    }

    /** @param fromList chosen from the results: the search is cleared and focus goes to the channels */
    private void choosePickerCountry(String code, boolean fromList) {
        pickCountry = code;
        pickCategory = categoryFor(code, pickCategory);
        openPickerResults(fromList);
    }

    private void choosePickerCategory(String id, boolean fromList) {
        pickCategory = id;
        openPickerResults(fromList);
    }

    private void openPickerResults(boolean focusResults) {
        savePickerFilters();
        if (focusResults) setPickerQuery("");
        refreshSplitPickerList();
        if (!focusResults) return;
        hideKeyboard();
        if (splitPickerAdapter.getCount() > 0) {
            splitPickerList.setSelection(0);
            splitPickerList.requestFocus();
        } else {
            pickerFilterTarget(splitPickerSearch).requestFocus();
        }
    }

    private void updatePickerTitle() {
        Channel ch = current();
        String playing = ch == null ? "" : Channel.KINDS + ch.name;
        splitPickerTitle.setText(splitPickerRadio ? "📻  " + I18n.t("Change station") + playing
                : "📺  " + (splitPickerAdding ? I18n.t("Add stream") : I18n.t("Change channel") + playing));
    }

    /** Add stream doesn't offer what is on screen already. */
    private void leaveOutPlaying(List<Channel> channels) {
        if (!splitPickerAdding) return;
        java.util.Set<String> playing = channelsOnScreen();
        channels.removeIf(c -> !canAddStream(c, playing));
    }

    private void refreshSplitPickerList() {
        if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
        pendingSplitSearch = null;
        splitPickerChannels.clear();
        splitPickerCountries.clear();
        // Searching and filtering belong to the first tab; the others are plain lists.
        boolean searching = splitPickerTab == TAB_BROWSE;
        splitPickerSearch.setVisibility(searching ? View.VISIBLE : View.GONE);
        String q = searching ? splitPickerSearch.getText().toString().trim() : "";
        final int load = ++splitPickerLoad;
        if (splitPickerTab == TAB_GROUPS) {
            updatePickerTitle();
            String name = openGroupName(true);
            setChipRowVisible(splitPickerFilterRow, true);
            fillGroupRow(name, true);
            splitPickerChannels.addAll(groupChannels(name, true));
            splitPickerEmpty.setText(nothingInGroup(name, splitPickerRadio));
            splitPickerAdapter.notifyDataSetChanged();
            return;
        }
        if (splitPickerRadio) {
            setChipRowVisible(splitPickerFilterRow, searching);
            if (searching) radioFilterChips(splitPickerFilterRow, true);
            refreshRadioPicker(q, load);
            return;
        }
        updatePickerTitle();
        splitPickerEmpty.setText(I18n.t("No channels here."));
        TvRepository.Data d = tv.data();
        setChipRowVisible(splitPickerFilterRow, searching && d != null);
        if (!searching) {
            splitPickerEmpty.setText(nothingRecent(false));
            splitPickerChannels.addAll(recents.list(false, recentLimit()));
            leaveOutPlaying(splitPickerChannels);
        } else if (d == null) {
            splitPickerEmpty.setText(I18n.t("Loading…"));
        } else {
            BrowseResult found = browseResult(d, q, true);
            splitPickerCountries.addAll(found.rows);
            splitPickerChannels.addAll(found.channels);
            sortForDisplay(splitPickerChannels);
            fillBrowseChips(d, found, true);
            if (!q.isEmpty()) splitPickerEmpty.setText(I18n.f("No channels or countries match “%s”.", q));
        }
        splitPickerAdapter.notifyDataSetChanged();
        if (!splitPickerList.hasFocus()) splitPickerList.setSelection(0);
    }

    /**
     * Change station: the same picker as for TV, filled from the radio directory. Searches and countries
     * load in the background; the global Broadcast language applies, as in the radio lists.
     */
    private void refreshRadioPicker(String q, int load) {
        updatePickerTitle();
        String lang = broadcastLang();
        if (splitPickerTab == TAB_BROWSE) {
            RadioBrowse.Query query = radioBrowse.query(q, lang);
            String from = query.source();
            pickerRadioBase.start(from);
            splitPickerCountries.addAll(matchCountries(q));
            splitPickerEmpty.setText(I18n.t("Loading…"));
            splitPickerAdapter.notifyDataSetChanged();
            runBg(() -> {
                RadioRepository.PageListener page = added -> {
                    if (load != splitPickerLoad) return false;
                    postUi(() -> {
                        if (load != splitPickerLoad || !splitPickerShowing()) return;
                        List<Channel> matches = filterChannels(added, true, lang, current());
                        if (matches.isEmpty()) return;
                        boolean first = splitPickerChannels.isEmpty();
                        ListCursor cursor = new ListCursor(splitPickerCountries, splitPickerChannels,
                                splitPickerList.getSelectedItemPosition());
                        java.util.Comparator<Channel> order = displayOrder();
                        List<Channel> sorted = new ArrayList<>(matches);
                        sorted.sort(order);
                        List<Channel> merged = mergeSorted(splitPickerChannels, sorted, order);
                        splitPickerChannels.clear(); // played from a copy of it, never from this one
                        splitPickerChannels.addAll(merged);
                        splitPickerAdapter.notifyDataSetChanged();
                        if (pickerFocusWhenLoaded) {
                            pickerFocusWhenLoaded = false;
                            splitPickerList.requestFocus();
                        }
                        if (!first) splitPickerList.setSelection(cursor.resolve(splitPickerCountries, splitPickerChannels));
                        else if (!splitPickerList.hasFocus()) restorePickerPosition();
                        else {
                            int index = indexOf(splitPickerChannels, current());
                            if (index >= 0) splitPickerList.setSelection(index + splitPickerCountries.size());
                        }
                    });
                    return true;
                };
                boolean loaded = false;
                try {
                    query.load(radio, page, feed(pickerRadioBase, from));
                    loaded = true;
                } catch (IOException ignored) {
                    // Keep pages already shown if the directory becomes unavailable.
                }
                boolean complete = loaded;
                postUi(() -> {
                    if (load != splitPickerLoad) return;
                    if (complete) pickerRadioBase.done(from);
                    if (splitPickerShowing()) splitPickerEmpty.setText(I18n.t("No stations here."));
                });
            });
            return;
        }
        splitPickerChannels.addAll(recents.list(true, recentLimit()));
        splitPickerEmpty.setText(nothingRecent(true));
        splitPickerAdapter.notifyDataSetChanged();
    }

    private void toggleInfo() {
        if (!dismissInfo()) showInfo();
    }

    /** Hides the full-screen info; false if it wasn't showing. */
    private boolean dismissInfo() {
        if (infoBar.getVisibility() != View.VISIBLE) return false;
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        return true;
    }

    /** BACK in full screen: closes the info first, then goes back to the list (or leaves multi-view). */
    private void backFromFullscreen() {
        if (backClosesInfo(multiView(), infoBar.getVisibility() == View.VISIBLE)) dismissInfo();
        else if (multiView()) exitSplitScreen(true);
        else exitFullscreen();
    }

    /**
     * Smaller buffers for multi-view, where up to four streams share the TV's memory. They are kept full, as
     * one stream's are: a buffer that drains to a few seconds before loading again stalled on servers that send
     * a segment barely faster than it plays, and it can fall out of a short live window meanwhile.
     */
    /**
     * A pane's player, as every pane gets one: the device tests make theirs here too.
     *
     * @param multiView whether it starts in multi-view, which sets how soon quality steps up for good
     */
    static ExoPlayer.Builder panePlayer(Context context, WholePictures renderers, PaneSelection.Limit limit,
            PaneLoadControl buffering, boolean multiView) {
        buffering.multiView = multiView;
        return new ExoPlayer.Builder(context, renderers).setAudioAttributes(AUDIO, false).setHandleAudioBecomingNoisy(true)
                .setTrackSelector(new androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context,
                        new PaneSelection(limit, multiView ? MULTI_VIEW_BETTER_AFTER_MS
                                : androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection.DEFAULT_MIN_DURATION_FOR_QUALITY_INCREASE_MS)))
                .setLoadControl(buffering);
    }

    static DefaultLoadControl multiViewLoadControl(androidx.media3.exoplayer.upstream.DefaultAllocator allocator) {
        return new DefaultLoadControl.Builder().setAllocator(allocator)
                .setBufferDurationsMs(MULTI_VIEW_BUFFER_MS, MULTI_VIEW_BUFFER_MS, 1500, 2500).build();
    }

    static final int MULTI_VIEW_BUFFER_MS = 12_000;

    /**
     * Buffered before a multi-view pane takes a better level (PaneSelection). HLS counts the buffer without the
     * segment a switch loads again, so a full 12 s buffer of 10 s segments counts as 2 s: the default 10 s would
     * never be reached. The measured bandwidth still has to allow the level.
     */
    static final int MULTI_VIEW_BETTER_AFTER_MS = 1000;

    /** An HLS stream whose playlists are repaired as they load; the item carries the repair, which knows the feed's age. */
    static MediaSource repairedHls(androidx.media3.datasource.DataSource.Factory data, MediaItem.Builder item) {
        PlaylistRepair repair = new PlaylistRepair();
        item.setMimeType(MimeTypes.APPLICATION_M3U8).setTag(repair);
        return new HlsMediaSource.Factory(data).setPlaylistParserFactory(repair).createMediaSource(item.build());
    }

    /**
     * The TV had no video decoder free for this stream: every one it has, shared by all panes and apps, is in
     * use (the Google TV Streamer has four, and an app paused in the background can keep one). Not the
     * stream's fault, so it isn't pushed down, kept out of Random or counted as a failure in Stats. A stream
     * no decoder on the TV can play at all fails otherwise and still counts.
     *
     * @param rendererMime the type the failing renderer was given, or null when it wasn't a renderer's error
     */
    static boolean noVideoDecoderFree(int errorCode, String rendererMime, Throwable cause) {
        if (errorCode != PlaybackException.ERROR_CODE_DECODER_INIT_FAILED || !MimeTypes.isVideo(rendererMime)) return false;
        for (Throwable t = cause; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof MediaCodec.CodecException
                    && ((MediaCodec.CodecException) t).getErrorCode() == MediaCodec.CodecException.ERROR_INSUFFICIENT_RESOURCE) return true;
            if (t.getMessage() != null && t.getMessage().contains("NO_MEMORY")) return true; // MediaTek's refusal
        }
        return false;
    }

    /** Pictures out of a decoder: not only those shown, as one too late or with nowhere to go still came out. */
    static int pictures(DecoderCounters video) {
        video.ensureUpdated();
        return video.renderedOutputBufferCount + video.skippedOutputBufferCount + video.droppedBufferCount;
    }

    /**
     * Multi-view panes that aren't heard leave their sound undecoded. Muted, each still kept a software
     * audio decoder and a silent track in the TV's mixer, which with four panes slowed the whole TV.
     * A chosen pane is heard within a second (MultiViewSoundTest), its picture playing on.
     */
    static boolean decodesAudio(boolean heard, boolean multiView) {
        return heard || !multiView;
    }

    /** The same parameters with sound on or off; the very same object when nothing changes. */
    static TrackSelectionParameters withAudio(TrackSelectionParameters p, boolean on) {
        if (p.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO) != on) return p;
        return p.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !on).build();
    }

    /** Multi-view has no info to close: its key hints say that BACK leaves it. */
    static boolean backClosesInfo(boolean multiView, boolean infoShown) {
        return infoShown && !multiView;
    }

    // ------------------------------------------------------------------ remote control

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = e.getAction() == KeyEvent.ACTION_UP;

        if (syncQuestionShowing()) {
            View f = getCurrentFocus();
            boolean onBtn = f == syncAllowButton || f == syncDeclineButton;
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) declineSync();
                return true;
            }
            if (isOk(k) && onBtn) return super.dispatchKeyEvent(e);
            if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER || isOk(k)) {
                if (down) (k == KeyEvent.KEYCODE_DPAD_LEFT ? syncAllowButton : syncDeclineButton).requestFocus();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            if (down && e.getRepeatCount() == 0 && current() != null) togglePause(k);
            return true;
        }
        if ((k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN) && current() != null) {
            if (down) {
                int delta = k == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1;
                active().zap(delta);
            }
            return true;
        }

        if (guideShowing() && !listPickerShowing() && !addCustomShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up && isInside(getCurrentFocus(), guideFilters) && !guideChannels.isEmpty()) guideList.requestFocus();
                else if (up) hideGuide();
                return true;
            }
            if (isInside(getCurrentFocus(), guideFilters)) {
                if (!isArrow(k)) return super.dispatchKeyEvent(e); // OK chooses
                if (down && k == KeyEvent.KEYCODE_DPAD_DOWN && !guideChannels.isEmpty()) guideList.requestFocus();
                if (down && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                    View next = besideAlongRow(getCurrentFocus(), k == KeyEvent.KEYCODE_DPAD_RIGHT);
                    if (next != null) next.requestFocus();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP && down && e.getRepeatCount() == 0 && guideList.getSelectedItemPosition() <= 0) {
                focusGuideFilters();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) moveGuide(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                return true;
            }
            // Holding ▲ ▼ jumps by letter, as in every list.
            if (holdLetterKey(e, guideList, Collections.emptyList(), guideChannels)) return true;
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) moveGuideRow(k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                return true;
            }
            if (isOk(k)) { // OK plays (again: full screen), holding it shows the channel's groups
                int at = guideList.getSelectedItemPosition();
                int act = guideOk.key(down, e.getRepeatCount(), e.isLongPress());
                if (act == PressOrHold.HOLD) {
                    if (at >= 0 && at < guideChannels.size()) showGroupsOf(guideChannels.get(at), guideChannels.get(at).groupStream(), guideList, null);
                } else if (act == PressOrHold.PRESS) {
                    playFromGuide(at);
                }
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        // The filters above the globe, or TV / radio above the countries explored: ▼ and BACK go back to the globe.
        if (globeShowing() && !listPickerShowing() && (globeFromStats ? exploredFilterRow : globeFilterRow).hasFocus()) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) {
                        View next = besideAlongRow(getCurrentFocus(), k == KeyEvent.KEYCODE_DPAD_RIGHT);
                        if (next != null) next.requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    // One step back: to the globe, not out of it.
                    if (k == KeyEvent.KEYCODE_DPAD_DOWN ? down : up) {
                        if (globeFromStats) globe.requestFocus();
                        else focusGlobe();
                    }
                    return true;
                default:
                    return super.dispatchKeyEvent(e); // OK chooses
            }
        }
        if (globeShowing() && !listPickerShowing() && globeFromStats) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    // ↑ from the first country goes up to TV / radio; holding ↑ stops at the first country.
                    if (down && exploredIndex == 0 && e.getRepeatCount() == 0) focusExploredFilters();
                    else if (down) moveExplored(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) moveExplored(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (up) showExploredPlays();
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) hideGlobe();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }
        if (globeShowing() && !listPickerShowing()) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    // A press moves north when it is let go; holding it goes up to the filters.
                    if (down || up) {
                        int act = globeUp.key(down, e.getRepeatCount(), e.isLongPress());
                        if (act == PressOrHold.HOLD) focusGlobeFilters();
                        else if (act == PressOrHold.PRESS) globe.move(0);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (down) {
                        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? 0 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                                : k == KeyEvent.KEYCODE_DPAD_DOWN ? 2 : 3;
                        globe.move(dir);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (up) {
                        GlobeView.Country c = globe.selected();
                        if (c != null && c.group != null) {
                            hideGlobe();
                            openCountry(c.group);
                        }
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) hideGlobe();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }

        if (backupShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) hideBackup();
                return true;
            }
            if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT) {
                backupCloseButton.requestFocus(); // the only thing to choose
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (listPickerShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) hideListPicker();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) listPickerJumpLetter(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            }
            if (listPickerFixed >= 0 && holdLetterKey(e, listPickerList, this::listPickerLetters, listPickerItems.size())) return true;
            if (k == KeyEvent.KEYCODE_DPAD_UP && down
                    && listPickerList.getSelectedItemPosition() <= 0) return true;
            if (k == KeyEvent.KEYCODE_DPAD_DOWN && down
                    && listPickerList.getSelectedItemPosition() >= listPickerItems.size() - 1) return true;
            return super.dispatchKeyEvent(e);
        }

        if (updatePopupShowing()) {
            switch (k) {
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) hideUpdatePopup();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (down) updateInstallButton.requestFocus();
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) updateLaterButton.requestFocus();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down && updateNotesScroll.isShown()) {
                        int step = Math.max(dp(32), updateNotesScroll.getHeight() * 2 / 3);
                        updateNotesScroll.scrollBy(0, k == KeyEvent.KEYCODE_DPAD_DOWN ? step : -step);
                    }
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }
        if (settingsShowing()) {
            View f = getCurrentFocus();
            boolean inNav = f != null && f.getParent() == settingsNav;
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) {
                    if (inNav) hideSettings();
                    else focusSettingsNav();
                }
                return true;
            }
            if (inNav) {
                // The list on the left: ↑ ↓ show each section, → or OK go into it.
                if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (down) {
                        int next = settingsSectionIndex + (k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                        if (next >= 0 && next < settingsNavItems.size()) settingsNavItems.get(next).requestFocus();
                    }
                    return true;
                }
                if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (down && e.getRepeatCount() == 0) focusSettingsRow(settingsFocusIndex);
                    return true;
                }
                if (k == KeyEvent.KEYCODE_DPAD_LEFT) return true;
                return super.dispatchKeyEvent(e);
            }
            // Explicit row-by-row navigation avoids FocusFinder getting stuck on off-screen ScrollView rows.
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) moveSettingsFocus(k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT && f != null) {
                if (down && e.getRepeatCount() == 0) focusSettingsNav();
                return true;
            }
            if (f == null || !isInside(f, settingsOverlay)) {
                if (!sectionRows().isEmpty()) focusSettingsRow(settingsFocusIndex);
                else focusSettingsNav();
            }
            return super.dispatchKeyEvent(e);
        }
        if (addCustomShowing()) {
            View f = getCurrentFocus();
            boolean onButton = f == addSaveButton || f == addCancelButton;
            switch (k) {
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) hideAddCustom();
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) {
                        if (f == addName && formDone == null) focusField(addLink);
                        else if (f == addLink || f == addName) addSaveButton.requestFocus();
                        else if (!onButton) focusField(addName);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (down) {
                        if (onButton) focusField(formDone == null ? addLink : addName);
                        else if (f == addLink) focusField(addName);
                        else if (f != addName) focusField(addName);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (!onButton) return super.dispatchKeyEvent(e); // moves the cursor in a field
                    if (down) (k == KeyEvent.KEYCODE_DPAD_LEFT ? addSaveButton : addCancelButton).requestFocus();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }
        if (statsShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) {
                    if (statsRecap) showStats(); // from the recap, back to the main page
                    else hideStats();
                }
                return true;
            }
            // ↑ ↓ move between the rows that do something, scrolling through everything in between.
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) statsMove(k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                return true;
            }
            if (isOk(k)) {
                View f = getCurrentFocus();
                if (up && f != null && statsActions.contains(f) && f.getTag() instanceof Runnable) ((Runnable) f.getTag()).run();
                return true;
            }
            if (isArrow(k)) return true;
            return super.dispatchKeyEvent(e);
        }

        // Moves around the header are fixed, since the list column has focusable chips and a search box
        // at about the same height and Android's nearest-view search would otherwise hop sideways into them.
        if (!fullscreen && (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN)) {
            boolean upKey = k == KeyEvent.KEYCODE_DPAD_UP;
            if (modeTv.hasFocus() || modeRadio.hasFocus()) {
                // The switch is the top of the screen; ↓ goes back to the menu.
                if (down && e.getRepeatCount() == 0 && !upKey) focusLeft();
                return true; // the rest of a held ↑ stays on the switch
            }
        }

        // Holding ↑ in the menu jumps straight to the TV / Radio switch; holding ↑ ↓ in a list, by letter.
        if (k == KeyEvent.KEYCODE_DPAD_UP && down && !fullscreen && e.getRepeatCount() > 0 && leftList.hasFocus()) {
            if (e.getRepeatCount() == 1) {
                // Park the menu highlight at its top (Search, Groups, Recent, …).
                leftList.setSelection(0);
                (radioMode ? modeRadio : modeTv).requestFocus();
            }
            return true;
        }
        if (!fullscreen && !splitPickerShowing() && channelList.hasFocus()
                && holdLetterKey(e, channelList, shownCountries, shown)) return true;

        if (splitPickerShowing()) {
            View f = getCurrentFocus();
            boolean inFilters = f != null && isInside(f, splitPickerFilterRow);
            if (inFilters && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    View next = besideAlongRow(f, k == KeyEvent.KEYCODE_DPAD_RIGHT);
                    if (next != null) next.requestFocus();
                }
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) (splitPickerTab == TAB_BROWSE ? splitPickerSearch : splitPickerTabs.getChildAt(splitPickerTab)).requestFocus();
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down && splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
                return true;
            }
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) backFromSplitPicker();
                return true;
            }
            if (f != splitPickerSearch && (f == null || !isInside(f, splitPickerTabs))
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int next = nextSplitPickerTab(splitPickerTab, k == KeyEvent.KEYCODE_DPAD_RIGHT, false);
                    selectSplitPickerTab(next);
                }
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs)
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int next = nextSplitPickerTab(splitPickerTabs.indexOfChild(f), k == KeyEvent.KEYCODE_DPAD_RIGHT, true);
                    splitPickerTabs.getChildAt(next).requestFocus();
                    // Random picks from the search and filters, so it shows those.
                    showSplitPickerTab(next == TAB_RANDOM ? TAB_BROWSE : next);
                }
                return true;
            }
            // OK plays, holding it shows its groups, as in the guide.
            if (f == splitPickerList && isOk(k)) {
                int pos = splitPickerList.getSelectedItemPosition();
                int act = pickerOk.key(down, e.getRepeatCount(), e.isLongPress());
                if (act == PressOrHold.HOLD) {
                    int i = pos - splitPickerCountries.size();
                    if (i >= 0 && i < splitPickerChannels.size()) {
                        Channel c = splitPickerChannels.get(i);
                        showGroupsOf(c, c.groupStream(), splitPickerList, null);
                    }
                } else if (act == PressOrHold.PRESS) {
                    if (pos != AdapterView.INVALID_POSITION) {
                        splitPickerList.performItemClick(splitPickerList.getSelectedView(), pos, splitPickerList.getItemIdAtPosition(pos));
                    }
                }
                return true;
            }
            // Holding ↑ ↓ jumps by letter, as in the channel list.
            if (f == splitPickerList && holdLetterKey(e, splitPickerList, splitPickerCountries, splitPickerChannels)) return true;
            if (f == splitPickerList && k == KeyEvent.KEYCODE_DPAD_UP && down
                    && splitPickerList.getSelectedItemPosition() <= 0) {
                pickerFilterTarget(splitPickerTab == TAB_BROWSE ? splitPickerSearch : splitPickerTabs.getChildAt(splitPickerTab)).requestFocus();
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_UP && down) {
                splitPickerTabs.getChildAt(splitPickerTab).requestFocus();
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_DOWN && down) {
                pickerFilterTarget(splitPickerAdapter.getCount() > 0 ? splitPickerList : splitPickerSearch).requestFocus();
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs) && k == KeyEvent.KEYCODE_DPAD_DOWN && down) {
                if (splitPickerTab == TAB_BROWSE) splitPickerSearch.requestFocus();
                else pickerFilterTarget(splitPickerAdapter.getCount() > 0 ? splitPickerList : f).requestFocus();
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs) && k == KeyEvent.KEYCODE_DPAD_UP) return true;
            return super.dispatchKeyEvent(e);
        }

        if (quickMenuShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (backOneScreen(e)) backFromQuickMenu();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) {
                    int n = quickMenuRows.getChildCount();
                    if (n > 0) {
                        int idx = quickMenuRows.indexOfChild(getCurrentFocus());
                        if (idx < 0) idx = 0;
                        int next = Math.max(0, Math.min(n - 1, idx + (k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1)));
                        quickMenuRows.getChildAt(next).requestFocus();
                    }
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            return super.dispatchKeyEvent(e);
        }

        if (fullscreen) {
            if (multiView()) {
                int direction = k == KeyEvent.KEYCODE_DPAD_UP ? 0 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : k == KeyEvent.KEYCODE_DPAD_DOWN ? 2 : k == KeyEvent.KEYCODE_DPAD_LEFT ? 3 : -1;
                if (direction >= 0) {
                    if (down) moveSplitFocus(direction);
                    return true;
                }
            }
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (down) active().zap(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) active().zap(1);
                    return true;
                case KeyEvent.KEYCODE_LAST_CHANNEL:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    if (down && e.getRepeatCount() == 0) active().previous();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (down && e.getRepeatCount() == 0) exitFullscreen(); // straight to the list of channels
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) showInfo();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    int act = down || up ? fullscreenOk.key(down, e.getRepeatCount(), e.isLongPress()) : PressOrHold.NOTHING;
                    if (act == PressOrHold.HOLD) {
                        showQuickMenu();
                    } else if (act == PressOrHold.PRESS) {
                        if (multiView()) showSplitPicker(false);
                        else if (active().failed) active().retry();
                        else toggleInfo();
                    }
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    if (down && e.getRepeatCount() == 0 && current() != null) showQuickMenu();
                    return true;
                case KeyEvent.KEYCODE_BOOKMARK:
                    if (down && e.getRepeatCount() == 0 && current() != null) showGroupsOf(current(), active().sourceIndex, playerFocus, null);
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) backFromFullscreen();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }

        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_BOOKMARK) {
            if (down && e.getRepeatCount() == 0 && channelList.hasFocus()) {
                int p = channelList.getSelectedItemPosition() - shownCountries.size();
                if (p >= 0 && p < shown.size()) showGroupsOf(shown.get(p), shown.get(p).groupStream(), channelList, null);
            }
            return true;
        }
        if (browseBarKey(k, down, e.getRepeatCount())) return true;
        // ↑ from the top of the results goes to the filter that is set (or the first one), not the nearest chip.
        if (k == KeyEvent.KEYCODE_DPAD_UP && channelList.hasFocus() && browseBar.getVisibility() == View.VISIBLE
                && channelList.getSelectedItemPosition() <= 0) {
            if (down) {
                browseFilterTarget().requestFocus();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP && channelList.hasFocus() && channelList.getSelectedItemPosition() <= 0) {
            if (down) browseTabTarget().requestFocus();
            return true;
        }
        // OK in a list: a short press plays (or opens), holding it is the long action. Handled here rather
        // than by the list itself, which misses the hold on some remotes (seen on Fire TV).
        if (!fullscreen && channelList.hasFocus() && isOk(k)) {
            int pos = channelList.getSelectedItemPosition();
            int act = down || up ? listOk.key(down, e.getRepeatCount(), e.isLongPress()) : PressOrHold.NOTHING;
            if (act == PressOrHold.HOLD) {
                longPressRow(pos);
            } else if (act == PressOrHold.PRESS && pos != AdapterView.INVALID_POSITION) {
                channelList.performItemClick(channelList.getSelectedView(), pos, channelList.getItemIdAtPosition(pos));
            }
            return true;
        }
        // → in a list, with something playing, goes to full screen (nothing in the guide is further right).
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT && channelList.hasFocus() && !fullscreen && current() != null) {
            if (down && e.getRepeatCount() == 0) previewFullscreen();
            return true;
        }
        // → in the menu goes into the list that is showing. It never opens the highlighted entry: only OK does.
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT && leftList.hasFocus() && !fullscreen) {
            if (down && e.getRepeatCount() == 0) {
                int pos = leftList.getSelectedItemPosition();
                if (pos >= 0 && pos < groups.size()) menuCursor = groups.get(pos);
                if (restoreGuideFocus()) return true;
                if (currentGroup != null && currentGroup.type == Group.SEARCH) {
                    enterBrowse();
                } else if (channelAdapter.getCount() > 0) {
                    channelList.requestFocus();
                } else if (currentGroup != null && currentGroup.type == Group.GROUPS) {
                    browseFilterTarget().requestFocus();
                }
                // An empty list (nothing in Recent yet, say) keeps focus in the menu.
            }
            return true;
        }
        // ← with nothing further left in the list column brings back the folded menu.
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && leftCollapsed && !fullscreen && getCurrentFocus() != null
                && isInside(getCurrentFocus(), midPane)) {
            View f = getCurrentFocus();
            boolean atStart = f != searchBox || (searchBox.getSelectionStart() == 0 && searchBox.getSelectionEnd() == 0);
            View next = atStart && f != channelList ? android.view.FocusFinder.getInstance().findNextFocus(root, f, View.FOCUS_LEFT) : null;
            if (atStart && (next == null || !isInside(next, midPane))) {
                if (down) backToMenu();
                return true;
            }
        }
        // A remote's Search key opens Search from anywhere in the guide.
        if (k == KeyEvent.KEYCODE_SEARCH) {
            if (down && e.getRepeatCount() == 0) openSearch(true);
            return true;
        }
        // Nothing is left of the menu, so ← stays put there. (BACK in the menu exits, as usual on a TV.)
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && leftList.hasFocus()) return true;
        if (k == KeyEvent.KEYCODE_BACK && !menuHasFocus()) {
            if (up) backToMenu();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // The BACK key is handled screen by screen in dispatchKeyEvent and only gets here from the menu, to leave
        // WorldTV. Going back any other way (a voice command, accessibility) takes that same path, one screen at a time.
        if (replayingBack) return; // nothing took it: stay
        if (!anyOverlayShowing() && !fullscreen && menuHasFocus()) {
            super.onBackPressed();
            return;
        }
        replayingBack = true;
        try {
            long now = SystemClock.uptimeMillis();
            dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0));
            dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0));
        } finally {
            replayingBack = false;
        }
    }

    private boolean replayingBack;

    /** Whether the highlight is in the menu on the left, or on the TV / Radio switch above it. */
    private boolean menuHasFocus() {
        return leftList.hasFocus() || modeTv.hasFocus() || modeRadio.hasFocus();
    }

    // ------------------------------------------------------------------ adapters

    private final class GroupAdapter extends BaseAdapter {
        @Override public int getCount() { return groups.size(); }
        @Override public Object getItem(int position) { return groups.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Group g = groups.get(position);
            View row = convertView;
            TextView[] h;
            if (row == null || !(row.getTag() instanceof TextView[])) {
                LinearLayout l = new LinearLayout(MainActivity.this);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(10), dp(7), dp(10), dp(7));
                l.setBackground(itemBackground());
                TextView label = text(MENU_TEXT_SP, TEXT, false);
                marquee(label, false);
                TextView count = text(14, MUTED, false);
                count.setPadding(dp(10), 0, 0, 0); // a gap where a long, scrolling name meets the count
                l.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
                l.addView(count);
                h = new TextView[]{label, count};
                l.setTag(h);
                row = l;
            } else {
                h = (TextView[]) row.getTag();
            }
            h[0].setText(g.label);
            int n = countOf(g, radioMode);
            h[1].setText(n > 0 ? String.valueOf(n) : "");
            return row;
        }
    }

    private static final class ChannelHolder {
        TextView number, name, meta, star;
        ImageView logo;
    }

    /** Channel rows, preceded by country rows when showing search results. */
    /** The channel rows, with any countries and categories found above them: on the main page and in the pop-up. */
    private final class ChannelAdapter extends BaseAdapter {
        private final boolean pop;

        ChannelAdapter(boolean pop) {
            this.pop = pop;
        }

        @Override
        public void notifyDataSetChanged() {
            super.notifyDataSetChanged();
            if (pop) splitPickerCount.setText(listCount(splitPickerCountries, splitPickerChannels));
        }

        private List<Group> countries() { return pop ? splitPickerCountries : shownCountries; }
        private List<Channel> channels() { return pop ? splitPickerChannels : shown; }

        @Override public int getCount() { return countries().size() + channels().size(); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return position < countries().size() ? 0 : 1; }

        @Override
        public Object getItem(int position) {
            int nc = countries().size();
            return position < nc ? countries().get(position) : channels().get(position - nc);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            int nc = countries().size();
            if (position < nc) return countryRow(countries().get(position), convertView);
            position -= nc;
            ChannelHolder h;
            View row = convertView;
            if (row == null) {
                LinearLayout l = new LinearLayout(MainActivity.this);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(10), dp(8), dp(12), dp(8));
                l.setBackground(itemBackground());
                h = new ChannelHolder();
                h.number = text(13, MUTED, false);
                h.number.setMinWidth(dp(36));
                l.addView(h.number);
                h.logo = rowLogo();
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60), dp(36));
                lp.rightMargin = dp(12);
                l.addView(h.logo, lp);
                LinearLayout col = vbox();
                h.name = marquee(text(16, TEXT, true), false);
                h.meta = marquee(text(12, MUTED, false), false);
                col.addView(h.name);
                col.addView(h.meta);
                l.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1));
                h.star = text(14, GOLD, false);
                h.star.setPadding(dp(8), 0, 0, 0);
                l.addView(h.star);
                l.setTag(h);
                row = l;
            } else {
                h = (ChannelHolder) row.getTag();
            }
            Channel c = channels().get(position);
            h.number.setText(String.valueOf(position + 1));
            boolean playing = playingRow(c);
            h.name.setText(playing ? "▶  " + c.name : c.name);
            h.meta.setText(resultMeta(c, pop));
            h.star.setText(channelGroups.contains(c.key()) ? "📁" : "");
            images.load(c.logo, h.logo, 160);
            return row;
        }

        private View countryRow(Group g, View convertView) {
            TextView[] h;
            View row = convertView;
            if (row == null) {
                LinearLayout l = new LinearLayout(MainActivity.this);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(14), dp(12), dp(16), dp(12));
                l.setBackground(round(PANEL, 0, 0));
                LinearLayout col = vbox();
                TextView name = marquee(text(17, TEXT, true), false);
                TextView meta = marquee(text(12, MUTED, false), false);
                col.addView(name);
                col.addView(meta);
                l.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1));
                TextView arrow = text(22, ACCENT, true);
                arrow.setText("›");
                l.addView(arrow);
                h = new TextView[]{name, meta};
                l.setTag(h);
                row = l;
            } else {
                h = (TextView[]) row.getTag();
            }
            h[0].setText(g.label);
            if (g.type == Group.ADD_CUSTOM) {
                h[1].setText(addCustomHint());
            } else {
                boolean radioList = isRadioList(pop);
                int n = countOf(g, radioList);
                h[1].setText(I18n.t(g.type == Group.CATEGORY ? "Category" : "Country") + Channel.KINDS
                        + (n > 0 ? I18n.count(n, radioList) + Channel.KINDS : "") + I18n.t("OK to open"));
            }
            return row;
        }
    }
}
