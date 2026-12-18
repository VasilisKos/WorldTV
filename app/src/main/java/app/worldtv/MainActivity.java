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
import android.database.DataSetObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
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
import android.view.ViewPropertyAnimator;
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
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.TransferListener;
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
    private Runnable globeNext; // the globe to open once the map has loaded
    private volatile int loadToken;

    // Sleep timer
    private long sleepEndAt;
    private boolean sleepWarned;

    // Radio full-screen Now Playing stage
    private FrameLayout radioStage;
    private LinearLayout radioStageCard;
    private ImageView radioStageLogo;
    private TextView radioStageName, radioStageMeta, radioStageTrack, radioStageClock;
    private int radioDriftStep;
    /** Where the radio page drifts to, one step a minute, in dp: at most 8 either way. */
    static final int[][] STAGE_DRIFT_DP = {{0, 0}, {6, -3}, {8, 4}, {-5, 4}, {-8, -2}, {3, -4}};
    static final long STAGE_DRIFT_MS = 4000;

    // Full-screen quick menu (→ in full screen)
    private FrameLayout quickMenuOverlay;
    private LinearLayout quickMenuRows;
    private TextView quickMenuTitle;
    private int choiceReturnRow = -1, subMenuReturnRow = -1;
    /** The options submenu open (Closed captions, Stream health), to go back to from one of its choices. */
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
    private SplitOutline splitOutline;

    // Multi-view channel picker (OK on any pane to quickly swap its stream)
    private FrameLayout splitPickerOverlay;
    private TextView splitPickerTitle;
    private LinearLayout splitPickerTabs;
    private TextView splitPickerCount;
    private final PressOrHold pickerOk = new PressOrHold();
    private EditText splitPickerSearch;
    private TextView splitPickerSearchChip;
    private LinearLayout splitPickerSearchRow;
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
    // Companion website overlay
    private FrameLayout backupOverlay;
    private TextView backupUrlText, backupCloseButton;
    /** The address as a QR code, beside it, while there is one to show. */
    private LinearLayout backupQrBox;
    private ImageView backupQr;
    private volatile BackupServer backupServer;

    private FrameLayout root;
    private BusyNote busy;
    private View playerFocus; // holds the highlight in full screen
    private FrameLayout browse;
    /** The left menu's own layer, over the browse screen and over Stats. */
    private FrameLayout menuLayer;
    private LinearLayout infoBar, infoBadges;
    private ListView leftList, channelList;
    private TextView middleCount;
    private LinearLayout leftPane, midPane, rightPane;
    private boolean leftCollapsed;
    private LinearLayout menuHeader;
    private TextView menuTitle, modeTv, modeRadio, globeName, globeMeta, middleTitle, emptyText, nowName, nowMeta, nowTrack, infoName, infoMeta, infoProgram, infoDescription, infoHint;
    private EditText searchBox;
    private TextView searchChip;
    // Search & browse: single row of 🔍 (expands to searchBox on highlight) + filter chips + Random.
    private LinearLayout browseBar, recentSearchRow, browseCountryRow;
    /** Whether the search field is expanded on the filter row (main / pop-up). */
    private boolean browseSearchExpanded, pickerSearchExpanded;
    private String browseCountry, browseCategory;
    private static final int MAX_RECENT_SEARCHES = 8;
    /** The left column's width: the menu on the browse screen and the section list in Settings line up. */
    private static final int LEFT_COLUMN_DP = 262;
    /**
     * The preview picture, 16:9, and the margins of the corner it sits in: one size and place on the browse screen
     * and in the Guide (owner, 2026-12-17).
     */
    static final int PREVIEW_W = 320, PREVIEW_H = 180, PREVIEW_TOP = 24, PREVIEW_RIGHT = 40;
    /** The left menu's width folded (a rail of icons, as in Rewind) and open (its column and padding). */
    static final int RAIL_DP = 76, MENU_SIDE = 14, MENU_TOP = 24, LEFT_OPEN_DP = LEFT_COLUMN_DP + 2 * MENU_SIDE;
    /** How far in the globe over the open menu starts, to be centred over the entries' icons. */
    private static final int MENU_LOGO_IN = 6;
    /** The left menu's row height in px, shared out by {@link #fitMenu()}; 0 before the menu is laid out. */
    private int menuRowPx;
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
        prefs = getSharedPreferences("worldtv", MODE_PRIVATE);
        statePrefs = getSharedPreferences("worldtv_state", MODE_PRIVATE);
        I18n.set(setting("lang", "auto"));
        loadBrowse();
        radioBrowse = new RadioBrowse(statePrefs);
        tv = new TvRepository();
        radio = new RadioRepository(new File(getCacheDir(), "radio")); // its own folder: clear() empties it
        applyRefreshInterval();
        channelGroups = new ChannelGroups(prefs, I18n.t("Favorites"));
        Map<String, String> choices = streamChoices();
        channelGroups.setStreams(key -> choices.getOrDefault(key, ""));
        recents = new Recents(prefs);
        customs = new Customs(prefs);
        stats = new Stats(prefs);
        applySkipFailed();
        syncHiddenStreams();
        backupRestore = new BackupRestore(prefs, stats);
        prefs.registerOnSharedPreferenceChangeListener(prefsWatch);
        images = new ImageLoader(new File(getCacheDir(), "logos"));
        images.onShown = (iv, tile) -> {
            shadeLogoTile(iv, tile);
            if (iv == radioStageLogo) fitStageArt();
        };
        File guideDir = new File(getFilesDir(), "guide");
        //noinspection ResultOfMethodCallIgnored
        guideDir.mkdirs();
        guide = new Guide(guideDir);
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
        // The root paints every pixel (pageBackground), so the window's own background would only be drawn over.
        getWindow().setBackgroundDrawable(null);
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
        updateRadioStageClock(); // a paused station gets no player-ready callback
        startBackupServer();
        syncHealth();
        ui.removeCallbacks(statsTick);
        ui.postDelayed(statsTick, 30_000);
        if (guideShowing()) {
            fillGuide(); // resume background checks; programs have moved on while WorldTV was away
            scheduleGuideTick();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        Diagnostics.offScreen();
        saveLeftOff();
        stopped = true;
        stopRadioStageTick();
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

    /** Network bytes streamed since the last stats drain: [0] TV, [1] Radio. */
    private final java.util.concurrent.atomic.AtomicLong[] pendingBytes = {
            new java.util.concurrent.atomic.AtomicLong(), new java.util.concurrent.atomic.AtomicLong()
    };
    private final TransferListener tvBytes = byteCounter(0), radioBytes = byteCounter(1);

    private TransferListener byteCounter(int idx) {
        return new TransferListener() {
            @Override public void onTransferInitializing(DataSource source, DataSpec dataSpec, boolean isNetwork) { }
            @Override public void onTransferStart(DataSource source, DataSpec dataSpec, boolean isNetwork) { }
            @Override public void onBytesTransferred(DataSource source, DataSpec dataSpec, boolean isNetwork, int bytesTransferred) {
                if (isNetwork && bytesTransferred > 0) pendingBytes[idx].addAndGet(bytesTransferred);
            }
            @Override public void onTransferEnd(DataSource source, DataSpec dataSpec, boolean isNetwork) { }
        };
    }

    private void drainPendingBytes() {
        long tvB = pendingBytes[0].getAndSet(0);
        if (tvB > 0) stats.addBytes(false, tvB);
        long radioB = pendingBytes[1].getAndSet(0);
        if (radioB > 0) stats.addBytes(true, radioB);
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
        drainPendingBytes();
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
        rootBackground = pageBackground();
        root.setBackground(rootBackground);

        // The list and the preview keep their place; the left menu lies over them, a rail of icons while folded
        // (like Rewind's), so folding and unfolding it never lays them out again and the preview keeps its size.
        browse = new FrameLayout(this);
        root.addView(browse, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setPadding(dp(RAIL_DP + 22), dp(PREVIEW_TOP), dp(PREVIEW_RIGHT), dp(24));
        browse.addView(columns, new FrameLayout.LayoutParams(MATCH, MATCH));
        busy = new BusyNote(this, PILL_ON);
        FrameLayout.LayoutParams note = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        note.bottomMargin = dp(14); // below the key hints
        root.addView(busy, note);

        // Left column: title, the TV / Radio switch, then the menu
        LinearLayout left = vbox();
        left.setBackgroundColor(MENU);
        left.setElevation(dp(12)); // it starts open, over the list
        left.setPadding(dp(MENU_SIDE), dp(MENU_TOP), dp(MENU_SIDE), dp(MENU_TOP));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        // The globe of the app's icon, white on the menu's blue like the icons under it (owner), then the name: each
        // in line with the entries' icons and names.
        View logo = new View(this);
        logo.setBackground(new GlyphDrawable("🌐", 1));
        header.setPadding(dp(MENU_LOGO_IN), 0, 0, 0);
        header.addView(logo, new LinearLayout.LayoutParams(dp(36), dp(36)));
        menuHeader = header;
        menuTitle = text(TITLE_SP, TEXT, true);
        menuTitle.setText("WorldTV");
        menuTitle.setSingleLine(true);
        menuTitle.setPadding(dp(3), 0, 0, 0);
        header.addView(menuTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        left.addView(header);

        // TV / Radio sit on their own row, in one tray, so they read as a switch rather than more buttons.
        LinearLayout modes = new LinearLayout(this);
        modes.setPadding(dp(4), dp(4), dp(4), dp(4));
        modes.setClipToPadding(false); // room for the highlighted one to lift
        modes.setBackground(round(BG, 0, 0, PILL)); // a well in the menu's panel
        modeTv = modeButton(kindIcon(false) + " " + I18n.t("TV"));
        modeRadio = modeButton(kindIcon(true) + " " + I18n.t("Radio"));
        // 4 dp between the two, and none beside the one left alone in the folded menu.
        android.graphics.drawable.GradientDrawable gap = new android.graphics.drawable.GradientDrawable();
        gap.setSize(dp(4), 0);
        modes.setDividerDrawable(gap);
        modes.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        modes.addView(modeTv, new LinearLayout.LayoutParams(0, WRAP, 1));
        modes.addView(modeRadio, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams mlpModes = new LinearLayout.LayoutParams(MATCH, WRAP);
        mlpModes.topMargin = dp(12);
        left.addView(modes, mlpModes);

        leftList = list();
        leftList.setDividerHeight(dp(MENU_GAP_DP));
        groupAdapter = new GroupAdapter();
        leftList.setAdapter(groupAdapter);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, 0, 1);
        llp.topMargin = dp(12);
        left.addView(leftList, llp);
        leftList.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) v.post(this::fitMenu);
        });
        menuLayer = new FrameLayout(this);
        menuLayer.addView(left, new FrameLayout.LayoutParams(dp(LEFT_OPEN_DP), MATCH));
        leftPane = left;

        // Middle column: channel list
        LinearLayout mid = vbox();
        middleTitle = marquee(text(HEADING_SP, TEXT, true), true);
        middleTitle.setPadding(dp(6), dp(4), 0, dp(10));
        // The count sits apart from the title so a long country name can't push it off screen.
        middleCount = text(ROW_SP, MUTED, false);
        middleCount.setSingleLine(true);
        middleCount.setPadding(dp(12), dp(6), dp(4), dp(10));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.BOTTOM);
        titleRow.addView(middleTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        titleRow.addView(middleCount, new LinearLayout.LayoutParams(WRAP, WRAP));
        mid.addView(titleRow);
        LinearLayout browseChipsWrap = searchRow(false, 230);
        browseBar.setVisibility(View.GONE);
        recentSearchRow = browseChipRow(browseChipsWrap);
        browseCountryRow = browseChipRow(browseChipsWrap);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(MATCH, WRAP);
        bblp.bottomMargin = dp(6);
        mid.addView(browseBar, bblp);

        FrameLayout listFrame = new FrameLayout(this);
        channelList = list();
        fadeEdges(channelList, 40);
        channelAdapter = new ChannelAdapter(false);
        channelList.setAdapter(channelAdapter);
        channelAdapter.registerDataSetObserver(new DataSetObserver() {
            private boolean empty = true;

            @Override public void onChanged() {
                if (channelAdapter.getCount() == 0 == empty) return;
                empty = !empty;
                updateHints(getCurrentFocus()); // whether ▼ and ▶ have a list to go to
            }
        });
        emptyText = text(ROW_SP, MUTED, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), dp(24), dp(24), dp(24));
        emptyText.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) emptyText.setDefaultFocusHighlightEnabled(false);
        listFrame.addView(channelList, new FrameLayout.LayoutParams(MATCH, MATCH));
        listFrame.addView(emptyText, new FrameLayout.LayoutParams(MATCH, MATCH));
        channelList.setEmptyView(emptyText);
        mid.addView(listFrame, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1);
        mlp.rightMargin = dp(18);
        columns.addView(mid, mlp);
        midPane = mid;

        // Right column: preview + now playing + remote hints
        LinearLayout right = vbox();
        previewSlot = new View(this);
        right.addView(previewSlot, new LinearLayout.LayoutParams(dp(PREVIEW_W), dp(PREVIEW_H)));
        nowName = marquee(text(HEADING_SP, TEXT, true), true);
        nowName.setPadding(0, dp(14), 0, dp(4));
        nowName.setText(I18n.t("Nothing playing"));
        right.addView(nowName);
        nowMeta = text(14, MUTED, false);
        nowMeta.setMaxLines(3);
        right.addView(nowMeta);
        nowTrack = songLine(14, 0);
        right.addView(nowTrack);
        hintsView = text(HINT_SP, MUTED, false);
        hintsView.setLineSpacing(dp(3), 1f);
        hintsView.setPadding(0, dp(18), 0, 0);
        right.addView(hintsView);
        // The data sources and disclaimer are on the Settings page; here they would run off the bottom.
        columns.addView(right, new LinearLayout.LayoutParams(dp(PREVIEW_W), MATCH));
        rightPane = right;
        // The menu folds to its rail of icons while browsing a list.
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((before, now) -> {
            // When the highlight goes from a row to the page around it (Stats, scrolled on), Android names the page as
            // the view before too.
            View was = before != now ? before : lastFocus != now ? lastFocus : null;
            lastFocus = now;
            coverBrowse(); // a page that just opened has taken the focus from the browse screen under it
            if (was != null && marqueeRows.containsKey(was)) was.setSelected(false);
            if (now != null && marqueeRows.containsKey(now)) now.setSelected(true);
            if (was != null && liftable.contains(was) && was.isAttachedToWindow()) lift(was, false); // not a chip just replaced
            if (now != null && liftable.contains(now)) lift(now, true);
            if (was != null && iconChips.contains(was)) showName(was, false);
            if (now != null && iconChips.contains(now)) showName(now, true);
            // Each screen's keys follow the highlight inside it, not into a pop-up over it.
            if (now == splitPickerSearchChip) {
                focusInlineSearch(true);
                return;
            }
            // The box stays open along its row, so nothing shifts under the highlight; it folds when the highlight leaves.
            if (now != null && isInside(was, splitPickerSearchRow) && !isInside(now, splitPickerSearchRow)) setSearchExpanded(true, false);
            if (isInside(now, splitPickerOverlay)) showSplitPickerKeys(now);
            if (globeFromStats) showExploredKeys(now);
            if (isInside(now, guidePage)) showGuideKeys(now);
            if (isInside(now, settingsOverlay)) showSettingsKeys(now);
            if (fullscreen) return;
            if (now == searchChip) {
                focusInlineSearch(false);
                return;
            }
            if (now != null && isInside(was, browseBar) && !isInside(now, browseBar)) setSearchExpanded(false, false);
            if (isInside(now, midPane)) {
                setLeftCollapsed(true);
            } else if (isInside(now, leftPane)) {
                refreshRecent();
                setLeftCollapsed(false);
            } else if (isInside(now, statsOverlay)) {
                setLeftCollapsed(true);
                if (!isInside(was, statsOverlay)) showStatsKeys(now);
                return;
            } else {
                return;
            }
            if (statsShowing()) showStatsKeys(now);
            else updateHints(now);
        });

        for (int i = 0; i < panes.length; i++) panes[i] = new Pane();
        panes[0].status(I18n.t("Pick a channel"));
        buildStats();
        root.addView(menuLayer, new FrameLayout.LayoutParams(MATCH, MATCH)); // over the lists and over Stats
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
        infoBar.setBackground(bottomShade());
        infoName = marquee(text(26, Color.WHITE, true), true);
        infoMeta = marquee(text(16, TEXT, false), true);
        infoMeta.setPadding(0, dp(4), 0, dp(8));
        infoHint = text(HINT_SP, TEXT, false); // over the picture: as bright as the text above it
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
            listFromMenu = true;
            if (g.type == Group.STATS) {
                if (statsShowing() && !statsRecap) focusStats(); // where it was left, as a list is
                else showStats();
                return;
            }
            menuCursor = currentGroup;
            if (statsShowing()) closeStats();
            else markMenu(); // not the entry chosen: a page that covers the menu is gone when the menu is back (openGroup marks a list)
            if (g.type == Group.REFRESH) { refresh(); return; }
            if (g.type == Group.GUIDE) { showGuide(); return; }
            if (g.type == Group.GLOBE) { showGlobe(); return; }
            if (g.type == Group.SETTINGS) { showSettings(); return; }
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
                if (g.type != Group.ADD_CUSTOM && onSearchPage()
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
        channelList.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (channelList.hasFocus() && onFolder() != hintsForFolder) updateHints(channelList);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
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
                syncSearchChip(false);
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
        buildAddCustom();
        buildUpdatePopup();

        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l != or - ol || b - t != ob - ot) && multiView()) v.post(this::layoutPlayer);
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
        if (menuKeys(f, h)) {
            // all there is to say
        } else if (f == searchBox || f == searchChip) {
            h.add(I18n.t("OK  ·  search"));
            h.add(I18n.t("Type a name, then ✓ on the keyboard"));
            h.add(I18n.t("▶  ·  filters"));
            if (channelAdapter.getCount() > 0) h.add(I18n.t("▼  ·  results"));
            menuHints(h);
        } else if (f != null && (f.getParent() == recentSearchRow || f.getParent() == browseCountryRow)) {
            h.add(I18n.t("random".equals(f.getTag()) ? "OK  ·  play something from this list" : "OK  ·  choose"));
            if (!onGroupPage()) h.add(I18n.t("◀ ▶  ·  other filters")); // there it is the group and what can be done with it
            if (channelAdapter.getCount() > 0) h.add(I18n.t("▼  ·  results"));
            h.add(I18n.t(listFromMenu ? "BACK  ·  show the menu" : "BACK  ·  exit")); // ◀ goes there only from the first one
        } else if (f == emptyText) {
            menuHints(h);
        } else if (hintsForFolder = f == channelList && onFolder()) {
            // A country or category found by searching, or My channels' "Add a channel": nothing to play or to hold.
            h.add(I18n.t("OK  ·  open"));
            listHints(h);
        } else {
            // The channel / station list (also the default before anything has focus).
            boolean custom = currentGroup != null && currentGroup.type == Group.CUSTOM;
            h.add(I18n.t("OK  ·  play in the preview"));
            if (current() != null) h.add(I18n.t("▶ / OK again  ·  watch full screen"));
            h.add(I18n.t(custom ? "Hold OK  ·  remove from this list" : "Hold OK  ·  add to or remove from a group"));
            listHints(h);
            // ↑ ↓ to change channel is shown on the full-screen info bar itself.
        }
        UiWrites.setIfChanged(hintsView, KeyHints.lines(h.toArray(new String[0]))); // the same words aren't drawn anew
    }

    /** The open menu's keys, or those of the TV / Radio switch over it; false where the highlight is in neither. */
    private boolean menuKeys(View f, List<String> h) {
        if (f == leftList) {
            h.add(I18n.t("OK  ·  open"));
            if (!statsShowing() && listOpens()) h.add(I18n.t("▶  ·  go into the list"));
            h.add(I18n.t("Hold ▲  ·  jump to the TV / Radio switch"));
            if (statsShowing()) {
                h.add(I18n.t("▶ or BACK  ·  close the menu"));
                return true;
            }
        } else if (f == modeTv || f == modeRadio) {
            h.add(I18n.t("◀ ▶  ·  TV or Radio"));
            h.add(I18n.t("OK  ·  choose"));
            h.add(I18n.t("▼  ·  back to the menu"));
        } else {
            return false;
        }
        h.add(I18n.t("BACK  ·  close the menu"));
        return true;
    }

    /** The keys of every row in the list. */
    private void listHints(List<String> h) {
        if (onSearchPage() || onGroupPage()) {
            h.add(I18n.t(onGroupPage() ? "▲ at the top  ·  choose a group" : "▲ at the top  ·  go to the filters"));
        }
        if (jumpsByLetter(channelList)) h.add(I18n.t("Hold ▲ ▼  ·  jump by letter"));
        menuHints(h);
    }

    /** Where ◀ and BACK go from the list and what is over it. */
    private void menuHints(List<String> h) {
        h.add(I18n.t(listFromMenu ? "◀ or BACK  ·  show the menu" : "◀  ·  show the menu"));
        if (!listFromMenu) h.add(I18n.t("BACK  ·  exit"));
    }

    /** Whether the hints are those of a row that opens something, so that they change only between such rows and channels. */
    private boolean hintsForFolder;

    /** Whether the highlighted row of the list opens something, rather than being a channel. */
    private boolean onFolder() {
        int at = channelList.getSelectedItemPosition();
        return at >= 0 && at < shownCountries.size();
    }

    private boolean onGroupPage() {
        return currentGroup != null && currentGroup.type == Group.GROUPS;
    }

    /** Whether ▶ in the menu has somewhere to go (enterList). */
    private boolean listOpens() {
        return channelAdapter.getCount() > 0 || onGroupPage() || onSearchPage();
    }

    private static boolean isInside(View v, View parent) {
        for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) {
            if (p == parent) return true;
        }
        return false;
    }

    /**
     * Folds the left menu to a rail of its icons, or opens it out over the list with its names. Only the menu
     * changes: the list and the preview stay where they are, at their size.
     */
    private void setLeftCollapsed(boolean collapsed) {
        if (collapsed == leftCollapsed) return;
        leftCollapsed = collapsed;
        leftPane.getLayoutParams().width = dp(collapsed ? RAIL_DP : LEFT_OPEN_DP);
        leftPane.setLayoutParams(leftPane.getLayoutParams());
        leftPane.setElevation(collapsed ? 0 : dp(12)); // open, it casts a shadow on the list it covers
        menuTitle.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        menuHeader.setGravity(collapsed ? Gravity.CENTER : Gravity.CENTER_VERTICAL); // the logo over the icons
        menuHeader.setPadding(collapsed ? 0 : dp(MENU_LOGO_IN), 0, 0, 0);
        showModeButtons();
        groupAdapter.notifyDataSetChanged(); // the rows' names, or only their icons
    }

    /** TV and Radio, by name; folded, only the one in use, by its icon. */
    private void showModeButtons() {
        for (TextView b : new TextView[]{modeTv, modeRadio}) {
            b.setVisibility(!leftCollapsed || b.isSelected() ? View.VISIBLE : View.GONE);
            showName(b, !leftCollapsed);
        }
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
            if (returnControl == searchBox) {
                focusInlineSearch(false);
                return searchBox.hasFocus();
            }
            return isInside(returnControl, midPane) && returnControl.isShown() && returnControl.requestFocus();
        }
        if (channelAdapter.getCount() == 0) return false;
        int row = returnCursor.resolve(shownCountries, shown);
        channelList.requestFocus();
        channelList.setSelection(row);
        return true;
    }

    /**
     * From the menu into the list (or Stats) that is showing, where the highlight was before, which folds the menu. An
     * empty list (nothing in Recent yet, say) keeps it in the menu.
     * @param toStay not just closing the menu: BACK comes back to it
     */
    private void enterList(boolean toStay) {
        listFromMenu = toStay;
        if (statsShowing()) {
            focusStats();
            return;
        }
        int pos = leftList.getSelectedItemPosition();
        if (pos >= 0 && pos < groups.size()) menuCursor = groups.get(pos);
        if (restoreGuideFocus()) return;
        if (onSearchPage()) {
            enterBrowse();
        } else if (channelAdapter.getCount() > 0) {
            channelList.requestFocus();
        } else if (onGroupPage()) {
            browseFilterTarget().requestFocus();
        }
    }

    /**
     * BACK goes back the way the list was come to: to the menu when it was opened from there (owner, 2026-12-17). BACK
     * there closes the menu again, and then leaves WorldTV, as it does where the list was there from the start.
     */
    private boolean listFromMenu;

    private void backToMenu() {
        if (statsShowing()) {
            statsFocus = getCurrentFocus();
            openMenu();
            leftList.setSelection(menuRowShown());
            return;
        }
        rememberGuideFocus();
        int pos = groups.indexOf(menuCursor);
        if (pos < 0) pos = groups.indexOf(currentGroup);
        focusLeft();
        if (pos >= 0) leftList.setSelection(pos);
    }

    private boolean anyOverlayShowing() {
        return statsShowing() || overlayOverStats();
    }

    /** Any overlay but Stats, which is a page beside the menu, like a list. */
    private boolean overlayOverStats() {
        return settingsShowing() || globeShowing() || guideShowing() || updatePopupShowing()
                || addCustomShowing() || backupShowing() || listPickerShowing()
                || quickMenuShowing() || splitPickerShowing() || syncQuestionShowing();
    }

    /** Moves focus to the left menu, opening it out first if it is folded to its rail. */
    private void focusLeft() {
        // Don't pull focus out from under an overlay. The menu opens over Stats, though, and moves on there.
        if (anyOverlayShowing() && !(statsShowing() && menuHasFocus())) return;
        openMenu();
    }

    private void openMenu() {
        setLeftCollapsed(false);
        if (!leftList.requestFocus()) focusSwitch(); // empty while the lists are downloaded again
    }

    /** To the TV / Radio switch, on the mode in use. */
    private void focusSwitch() {
        (radioMode ? modeRadio : modeTv).requestFocus();
    }

    /** The menu's entry for what is on screen: Stats, or the list. */
    private int menuRowShown() {
        if (!statsShowing()) return groups.indexOf(currentGroup);
        for (int i = 0; i < groups.size(); i++) if (groups.get(i).type == Group.STATS) return i;
        return -1;
    }

    private void markMenu() {
        int pos = menuRowShown();
        if (pos >= 0) leftList.setItemChecked(pos, true);
        else if (leftList.getCheckedItemPosition() >= 0) leftList.setItemChecked(leftList.getCheckedItemPosition(), false);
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

    /** Settings, Skip failed streams for: days, or 0 for until they are restored. */
    static final String[] SKIP_FAILED_DAYS = {"7", "30", "90", "0"};

    /** @return whether what is skipped changed */
    private boolean applySkipFailed() {
        return stats.skipFailedFor(settingInt("skipFailedDays", Stats.DEFAULT_SKIP_DAYS));
    }

    /** What failed is skipped, hidden or shown otherwise now: the lists, counts and Guide show it so. */
    /** What the lists show changed (streams that failed, lists downloaded again): the lists on screen show it. */
    private void showListsAnew() {
        radioCounts.clear(); // counted again
        reopenCurrentGroup();
        updateNowPlaying(); // counts the streams
        if (guideShowing()) fillGuide();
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

    /**
     * Captions at the bottom move up while the info (one pane) or the multi-view hints cover them; at the top, down
     * while a stream's name shows there in multi-view.
     */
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
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pane.captions.getLayoutParams();
            int vertical = lp.gravity & Gravity.VERTICAL_GRAVITY_MASK;
            int lift = 0;
            if (up && vertical == Gravity.BOTTOM && pane.box.isShown() && (multiView() || pane == active())) {
                pane.box.getLocationInWindow(at);
                int captionBottom = at[1] + pane.box.getHeight() - lp.bottomMargin;
                lift = Math.max(0, captionBottom + dp(10) - barTop); // dp(10) clear of the bar
            } else if (vertical == Gravity.TOP && pane.badge.getVisibility() == View.VISIBLE) {
                lift = -Math.max(0, pane.badge.getBottom() + dp(6) - lp.topMargin); // below the stream's name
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
        placeHealth();
    }

    private void buildSettings() {
        settingsOverlay = new Page();
        settingsOverlay.setBackground(pageBackground());
        settingsOverlay.setVisibility(View.GONE);
        settingsScroll = new ScrollView(this);
        settingsScroll.setFocusable(false);
        settingsScroll.setVerticalScrollBarEnabled(false);
        // Keeps the focused row clear of the screen edges (and fades rows scrolling out of view).
        fadeEdges(settingsScroll, 56);
        settingsScroll.setClipToPadding(true); // drawing into the padding misplaced the edge fade
        settingsScroll.setPadding(0, dp(12), 0, dp(28));
        LinearLayout col = vbox();
        settingsRows = vbox();
        col.addView(settingsRows);

        LinearLayout nav = vbox();
        // As big as WorldTV's name over the menu, and in line with the sections' names.
        TextView[] heading = titleBlock(nav, Group.settingsLabel(), "", false);
        settingsKeys = heading[1];
        for (TextView t : heading) t.setPadding(dp(10), t.getPaddingTop(), 0, t.getPaddingBottom());
        heading[1].setTextColor(MENU_MUTED);
        settingsNav = vbox();
        nav.addView(settingsNav);
        showSettingsKeys(null);

        header("Language");
        choice("lang", "Menu language", "Language for menus and messages", I18n.CODES, I18n.NAMES, "auto",
                this::changeLanguage);

        header("Start-up");
        choice("startMode", "Start in", "Which mode WorldTV opens in",
                new String[]{"left", "tv", "radio"}, new String[]{"Where you left off", "TV", "Radio"}, "left", null);

        header("Browsing");
        subheader("Lists");
        choice("recentCount", "Recently played", "How many to remember, for TV and for radio",
                new String[]{"0", "5", "10", "20", "50"}, new String[]{"Off", "5", "10", "20", "50"}, String.valueOf(DEFAULT_RECENT), () -> {
                    if (recentList()) reopenCurrentGroup();
                });

        subheader("What's shown");
        choice("hideGeo", "Hide region-locked TV channels", "Channels marked as working only in some countries",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    if (!radioMode) reopenCurrentGroup();
                    if (guideShowing()) fillGuide();
                });

        choice("hideFailed", "Hide streams that failed", "Channels and stations that didn't play the last time",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    syncHiddenStreams();
                    showListsAnew();
                });
        choice("skipFailedDays", "Skip failed streams for", "How long a channel or station that didn't play is passed over before it's tried again",
                SKIP_FAILED_DAYS, new String[]{I18n.f("%d days", 7), I18n.f("%d days", 30), I18n.f("%d days", 90), "Forever"},
                String.valueOf(Stats.DEFAULT_SKIP_DAYS), () -> {
                    if (applySkipFailed()) showListsAnew(); // the same choice again changes nothing
                });
        clearAction("Restore failed streams", "Restore", () -> I18n.t(stats.hasFailing() ? "Brings back channels and stations that were skipped or hidden because they failed"
                : "No failed streams"), stats::hasFailing, () -> {
                    stats.forgetFailing();
                    toast(I18n.t("Failed streams restored"));
                    showListsAnew(); // also when restored from the website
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
        sleepRowRefresh = actionRefresh;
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

        subheader("Closed captions");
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
            pendingBytes[0].set(0);
            pendingBytes[1].set(0);
            stats.clear();
            for (Pane p : panes) p.playTime.stop();
            recordPlayTime(); // start counting what plays again from zero
            toast(I18n.t("Stats cleared"));
        });
        clearAction("Clear recently played", () -> recentShown() == 0 ? I18n.t("Nothing played yet")
                : I18n.f("Removes %d recently played channels and stations", recentShown()), () -> recentShown() > 0, () -> {
                    recents.clear();
                    toast(I18n.t("Recently played cleared"));
                    if (recentList()) reopenCurrentGroup();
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

        notes("TV channels: iptv-org, Free-TV and Famelack  ·  Radio: radio-browser.info", "WorldTV hosts no video or audio; it only plays publicly listed streams.");
        subheader("Privacy");
        notes("No accounts, ads or tracking", "WorldTV collects no data about you.",
                "Kept on this TV", "Your settings, groups, own channels, Recent, stats and diagnostics stay here unless you back up, sync or download them.",
                "Over the internet", "Channel lists come from iptv-org, Free-TV and Famelack (on GitHub) and radio-browser.info, which also receives your radio searches. Streams, logos and song artwork come from their own servers, program guides from GitHub and epg.kanya.io, updates from GitHub. Like any website, they can see your internet address.",
                "Program guide", "WorldTV downloads listings from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io for the Guide and full-screen channel info.",
                "On your home network", "While WorldTV is open, any device at home can use the companion website: see this TV's name, model, Android version and home network address, see stats and Recent, change settings, add channels and download backups.",
                "Other TVs", "Other TVs with WorldTV at home can see this TV's name, model and number of groups. They get or replace its setup only after you choose Allow on this TV.");
        // Ends with this TV, as Rewind's website does (owner, 2026-12-16): here and on the website alike.
        subheader("This TV");
        showThisTv = notes(() -> thisTvNotes);

        settingsScroll.addView(col);
        LinearLayout split = new LinearLayout(this);
        split.setPadding(0, 0, dp(40), 0);
        // The same blue column as the browse screen's open menu, as wide, with its entries in the same place.
        nav.setBackgroundColor(MENU);
        nav.setPadding(dp(MENU_SIDE), dp(MENU_TOP), dp(MENU_SIDE), 0);
        split.addView(nav, new LinearLayout.LayoutParams(dp(LEFT_OPEN_DP), MATCH));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, MATCH, 1);
        plp.leftMargin = dp(18);
        plp.topMargin = dp(MENU_TOP);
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
        site.revisions.settingsChanged();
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

    /** A text field, alike everywhere: the forms and both search boxes. */
    private EditText formField(String hint, boolean url) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_SP);
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (url) e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, ACCENT, dp(2)));
        bg.addState(new int[]{}, round(PANEL2, 0, 0));
        e.setBackground(bg);
        return e;
    }

    private void buildAddCustom() {
        addCustomOverlay = new FrameLayout(this);
        addCustomOverlay.setBackgroundColor(SCRIM);
        addCustomOverlay.setVisibility(View.GONE);
        LinearLayout card = dialogCard();
        TextView[] heading = titleBlock(card, "", "", true);
        addTitle = heading[0];
        addHint = heading[1];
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
        addCustomOverlay.addView(card, new FrameLayout.LayoutParams(dp(DIALOG_DP), WRAP, Gravity.CENTER));
        root.addView(addCustomOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    /** A pop-up's card, in the middle of the screen over a dimmed one: add a channel, an update, a sync question. */
    private LinearLayout dialogCard() {
        return panel(vbox(), PANEL_OPAQUE);
    }

    /** The two buttons at the bottom of a pop-up's card, side by side. @param firstIsMain shows the first one as the main choice */
    private TextView[] dialogButtons(LinearLayout card, String first, String second, boolean firstIsMain) {
        LinearLayout row = new LinearLayout(this);
        TextView a = modeButton(first), b = modeButton(second);
        a.setSelected(firstIsMain);
        for (TextView t : new TextView[]{a, b}) {
            t.setPadding(dp(22), dp(10), dp(22), dp(10));
            row.addView(t, liftRoom(new LinearLayout.LayoutParams(WRAP, WRAP)));
        }
        // The buttons' room to lift reaches into the card's own, so they still line up with its text.
        card.setClipToPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = -dp(LIFT_ROOM_DP);
        card.addView(row, lp);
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
        openForm("＋  " + I18n.t(radioMode ? "Add a station" : "Add a channel"), addCustomHint(), I18n.t("Name (optional)"), "", channelList);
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
        closeBackTo(addCustomOverlay, formReturn);
        form.close();
        formDone = null;
        if (formReturn != null && formReturn.isAttachedToWindow()) return;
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
                    // Land on the one just added (the first of several), wherever its name puts it.
                    channelList.setSelection(new ListCursor(new ArrayList<>(), result, 0).resolve(shownCountries, shown));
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
        updatePopup.setBackgroundColor(SCRIM);
        updatePopup.setVisibility(View.GONE);
        LinearLayout card = dialogCard();
        updatePopupText = titleBlock(card, I18n.t("Update available"), "", true)[1];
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
        card.getLayoutParams().width = Math.min(dp(DIALOG_DP), root.getWidth() - dp(48));
        updateNotesTitle.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        updateNotesScroll.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        updateNotes.setText(updateRelease.notes);
        updateNotesScroll.scrollTo(0, 0);
        focusBeforePopup = getCurrentFocus();
        updatePopup.setVisibility(View.VISIBLE);
        updateInstallButton.requestFocus();
    }

    private void hideUpdatePopup() {
        boolean back = focusBeforePopup != null && focusBeforePopup.isShown();
        closeBackTo(updatePopup, back ? focusBeforePopup : null);
        if (!back) focusLeft();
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
                    Diagnostics.log("Update not installed: " + msg); // Android's own words, always in English
                    toast(I18n.t("Couldn't install the update"));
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

    static final String[][] SETTINGS_ICONS = {
            {"Language", "🌐"}, {"Start-up", "🚀"}, {"Browsing", "🔎"}, {"Playback", "🎬"},
            {"Sync & data", "💾"}, {"About & updates", "ℹ️"}};

    /**
     * The options pop-up's rows, and the pop-ups they open, and their icons. Each is an emoji that Icons has a
     * picture for (like Settings'), never a text symbol such as ▤ or ★, which some TVs draw narrow, pulling its name
     * out of line.
     */
    static final String[][] OPTION_ICONS = {
            {"Add stream", "➕️"}, {"Change channel", kindIcon(false)}, {"Change station", kindIcon(true)}, {"Quality", "📶"},
            {"Closed captions", "💬"}, {"Switch stream", "📡"}, {"Groups", "📁"}, {"Watch this one full screen", "🎦"},
            {"Remove this stream", "➖"}, {"Layout", "🔲"}, {"Put in main view", "⭐"}, {"Previous channel", "🔙"},
            {"Previous station", "🔙"}, {"Audio track", "🔊"}, {"Sleep timer", "🌙"}, {"Stream health", "📊"},
            {"Stream health position", "📍"}};

    /** What icon() gives for a label that isn't in its table. */
    private static final String NO_ICON = "•";

    /** The icon for label in one of the tables above, or a dot. */
    static String icon(String[][] table, String label) {
        for (String[] i : table) if (i[0].equals(label)) return i[1];
        return NO_ICON;
    }

    /** An options row's title, and the title of the pop-up it opens: its icon, then its translated name. */
    private static String option(String label) {
        return popupTitle(label, NO_ICON);
    }

    /**
     * A pop-up's title: its icon, then its translated name. The icon is label's own in OPTION_ICONS, so a pop-up has
     * the same one wherever it opens from; one that has none (Placement, Menu language) takes inside's, the icon of what
     * it belongs to (Closed captions, a Settings section).
     */
    static String popupTitle(String label, String inside) {
        String icon = icon(OPTION_ICONS, label);
        return (icon.equals(NO_ICON) ? inside : icon) + "  " + I18n.t(label);
    }

    /** While Settings is built: the icon of the section, and of the part of it, the rows go in (for their pop-ups' titles). */
    private String settingsSectionIcon = NO_ICON, settingsPartIcon = NO_ICON;

    /** Starts a Settings section: an entry in the list on the left and a page of rows on the right. */
    private void header(String label) {
        String icon = icon(SETTINGS_ICONS, label);
        settingsSectionIcon = settingsPartIcon = icon;
        settingsModel.section(icon, I18n.t(label));
        final int index = settingsSections.size();
        // An entry like the left menu's: the same text, row, highlight and gap.
        TextView item = text(MENU_SP, TEXT, true);
        item.setText(icon + "  " + I18n.t(label));
        marquee(item, false);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setBackground(menuItemBackground());
        menuRow(item);
        item.setFocusable(true);
        item.setClickable(true);
        item.setOnFocusChangeListener((v, has) -> {
            if (has) selectSettingsSection(index);
            styleSettingsNav();
        });
        item.setOnClickListener(v -> focusSettingsRow(settingsFocusIndex));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(MENU_GAP_DP);
        settingsNav.addView(item, lp);
        settingsNavItems.add(item);

        settingsSection = vbox();
        TextView t = text(HEADING_SP, TEXT, true); // as the list's title on the browse screen
        t.setText(I18n.t(label));
        t.setPadding(dp(6), dp(4), 0, dp(10));
        settingsSection.addView(t);
        settingsSection.setVisibility(View.GONE);
        settingsRows.addView(settingsSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        settingsSections.add(settingsSection);
    }

    /** A small heading inside a long Settings section. */
    private void subheader(String label) {
        String icon = icon(OPTION_ICONS, label); // Stream health, Closed captions: as in the options pop-up
        settingsPartIcon = icon.equals(NO_ICON) ? settingsSectionIcon : icon;
        settingsModel.heading(I18n.t(label));
        TextView t = overline(label);
        t.setPadding(dp(6), settingsSection.getChildCount() > 1 ? dp(14) : dp(2), 0, dp(6));
        settingsSection.addView(t);
    }

    /** A card to read: titles, each with its text. It takes the highlight, so that a long one can be scrolled to. */
    private void notes(String... titlesAndTexts) {
        String[] shown = new String[titlesAndTexts.length];
        for (int i = 0; i < shown.length; i++) shown[i] = I18n.t(titlesAndTexts[i]);
        notes(() -> shown);
    }

    /**
     * The same, for texts that can change (title, text, title, text…, always as many); the website reads them as
     * they are whenever it asks. @return what shows them again as they are now, writing only what changed
     */
    private Runnable notes(java.util.function.Supplier<String[]> titlesAndTexts) {
        LinearLayout card = cardRow();
        card.setOrientation(LinearLayout.VERTICAL);
        cardHighlight(card);
        card.setFocusable(true);
        TextView[] views = new TextView[titlesAndTexts.get().length];
        for (int i = 0; i + 1 < views.length; i += 2) {
            TextView title = rowTitle(), about = text(SUB_SP, MUTED, false);
            title.setPadding(0, i == 0 ? 0 : dp(9), 0, dp(1));
            about.setLineSpacing(dp(1), 1);
            card.addView(views[i] = title);
            card.addView(views[i + 1] = about);
        }
        Runnable show = () -> {
            String[] now = titlesAndTexts.get();
            for (int i = 0; i < views.length; i++) if (views[i] != null) UiWrites.setIfChanged(views[i], now[i]);
        };
        show.run();
        card.setOnKeyListener((v, code, ev) -> code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT);
        settingsSection.addView(card, cardGap());
        settingsFocusRows.add(card);
        settingsModel.notes(titlesAndTexts);
        return show;
    }

    /** How the row with the highlight looks, in every list: a lighter surface (over what is under it) in a thin ACCENT ring. */
    private GradientDrawable highlight() {
        return highlight(Color.TRANSPARENT);
    }

    /** @param under the row's own fill, which the highlight is laid over (a list draws its highlight behind its rows: litCard) */
    private GradientDrawable highlight(int under) {
        return round(Palette.over(FOCUS_FILL, under), ACCENT, dp(2));
    }

    /** Gives a card row that takes the highlight its look (settingBackground) and lets it lift. */
    private void cardHighlight(View row) {
        row.setBackground(settingBackground());
        liftable.add(row);
    }

    /**
     * The background of a row that can be chosen, in Settings, Stats and the options: lit up while highlighted, as
     * a list's card row is under the list's highlight, and lifted ({@link #lift}).
     */
    private StateListDrawable settingBackground() {
        return litCard(android.R.attr.state_focused);
    }

    /**
     * A card row's PANEL surface, lit up as highlight(PANEL) in the given state: focused for a row that takes the
     * focus itself, selected for a card row in a list. A list draws its highlight behind its rows (list()), where
     * a card's own surface would hide it, so a card in a list shows the highlight itself.
     */
    private StateListDrawable litCard(int state) {
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{state}, highlight(PANEL));
        bg.addState(new int[]{}, round(PANEL, 0, 0));
        return bg;
    }

    /** A card row's background in a list (list()): its surface, lit while it is the list's highlighted row. */
    private StateListDrawable listCard() {
        return litCard(android.R.attr.state_selected);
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
            // Like the left menu: the open section shaded, the highlighted one ringed (menuItemBackground).
            settingsNavItems.get(i).setActivated(i == settingsSectionIndex);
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

    private TextView settingsKeys;

    /** Settings' keys: in a section, or (also before anything has the highlight) in the list of sections. */
    private void showSettingsKeys(View f) {
        boolean inSection = f != null && f.getParent() != settingsNav && isInside(f, settingsOverlay);
        UiWrites.setIfChanged(settingsKeys, KeyHints.row(I18n.t(inSection ? "OK  choose  ·  ◀ or BACK  go back" : "OK  open   ·   BACK  close")));
    }

    private void focusSettingsNav() {
        if (settingsNavItems.isEmpty()) return;
        settingsNavItems.get(settingsSectionIndex).requestFocus();
    }

    private LinearLayout settingRow(TextView[] out) {
        LinearLayout row = cardRow();
        cardHighlight(row);
        row.setFocusable(true);
        TextView[] texts = rowTexts(row, MUTED);
        marquee(texts[0], false);
        marqueeRows.put(row, true);
        settingsSection.addView(row, cardGap());
        settingsFocusRows.add(row);
        out[0] = texts[0];
        out[1] = texts[1];
        out[2] = rowValue(row, ACCENT);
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
        String popup = popupTitle(title, settingsPartIcon); // its list's title, with the icon of where it is
        Runnable refresh = () -> {
            UiWrites.setIfChanged(t[1], about.get());
            int i = Arrays.asList(values).indexOf(setting(key, def));
            String label = I18n.t(labels[Math.max(i, 0)]);
            UiWrites.setIfChanged(t[2], list ? label + "  ›" : label);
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
                showListPicker(popup, items.get(), 0, now.get(), val -> {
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
            UiWrites.setIfChanged(t[1], desc.get());
            UiWrites.setIfChanged(t[2], value.get());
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
        actionRefresh = refresh;
        return settingsModel.action(title, I18n.t(title), desc, value, run);
    }

    /** The row the last call to action() made, and what brings its texts up to date. */
    private View actionRow;
    private Runnable actionRefresh;

    /** A row that clears something after a second press. */
    private void clearAction(String title, java.util.function.Supplier<String> desc, java.util.function.Supplier<Boolean> available, Runnable clear) {
        clearAction(title, "Clear", desc, available, clear);
    }

    /** @param verb what pressing it does, shown at the row's end ("Clear", "Restore") */
    private void clearAction(String title, String verb, java.util.function.Supplier<String> desc, java.util.function.Supplier<Boolean> available, Runnable clear) {
        final int[] presses = {0};
        action(title, desc, () -> presses[0] == 1 ? I18n.t("Press OK again") : available.get() ? I18n.t(verb) : "", () -> {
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
    /** The list's looks as a pop-up and as a page, made once. */
    private Drawable listPickerCard, listPickerScrim, listPickerPage;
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
        listPickerOverlay = new Page();
        listPickerOverlay.setVisibility(View.GONE);
        listPickerPage = pageBackground();
        listPickerScrim = new ColorDrawable(SCRIM);
        LinearLayout col = vbox();
        listPickerPanel = col;
        listPickerCard = panel(col, PANEL_OPAQUE).getBackground();
        TextView[] heading = titleBlock(col, "", "", false); // a pop-up's title while it shows as one
        listPickerTitle = marquee(heading[0], false);
        listPickerHint = heading[1];

        listPickerList = list();
        listPickerList.setChoiceMode(ListView.CHOICE_MODE_NONE);
        listPickerList.setDividerHeight(dp(4)); // the gap between card rows
        // Its rows are opaque cards that light up themselves (listCard): a highlight drawn behind them is never seen.
        listPickerList.setSelector(new ColorDrawable(Color.TRANSPARENT));
        fadeEdges(listPickerList, 40);
        listPickerList.setClipToPadding(true);
        listPickerAdapter = new BaseAdapter() {
            @Override public int getCount() { return listPickerItems.size(); }
            @Override public Object getItem(int i) { return listPickerItems.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                LinearLayout row;
                TextView label, check;
                if (convert == null) {
                    row = cardRow();
                    row.setBackground(listCard());
                    label = marquee(rowTitle(), false);
                    check = checkMark();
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

    /** The list's keys under its title, or the note in their place; written only when they change. */
    private void showListPickerKeys(boolean letters, String note) {
        UiWrites.setIfChanged(listPickerHint, note != null ? note : KeyHints.row(
                letters ? I18n.t("◀ ▶ / hold ▲ ▼  jump by letter") : null, I18n.t("OK  select  ·  BACK  cancel"),
                listPickerLongPick != null ? I18n.t("Hold OK  ·  remove") : null));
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
        listPickerFixed = lettersFrom(items, fixed);
        showListPickerKeys(listPickerFixed >= 0, listPickerNote);
        listPickerNote = null;
        guidePicker = null;
        listPickerSerial++;
        listPickerItems.clear();
        listPickerItems.addAll(items);
        listPickerCurrent = listPickerUnmarked ? null : current;
        listPickerUnmarked = false;
        listPickerPick = pick;
        listPickerReturn = returnTo;
        // A few choices show as a pop-up over the screen; a long list gets the whole page.
        boolean popup = items.size() <= 8 && !(guideShowing() && checkingGuides);
        listPickerOverlay.setBackground(popup ? listPickerScrim : listPickerPage);
        listPickerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, popup ? POPUP_TITLE_SP : TITLE_SP);
        if (popup) {
            listPickerPanel.setBackground(listPickerCard);
            panelRoom(listPickerPanel); // the same room under its last row as any panel's
            listPickerList.setPadding(0, dp(4), 0, 0);
        } else {
            listPickerPanel.setBackground(null);
            listPickerPanel.setPadding(0, dp(24), 0, 0); // where every page's title starts
            listPickerList.setPadding(0, dp(4), 0, dp(28)); // room below the last row, clear of the edge's fade
        }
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

    /**
     * Closes what is in front and puts the highlight back on the view it came from, before anything is hidden: Android
     * would put it on the first view of the screen meanwhile, which in Settings opens the first section, and in the
     * browse screen the menu.
     */
    private void closeBackTo(View overlay, View from) {
        if (from == searchBox) setSearchExpanded(false, true);
        else if (from == splitPickerSearch) setSearchExpanded(true, true);
        if (from != null) from.requestFocus();
        overlay.setVisibility(View.GONE);
        if (from != null && !from.hasFocus()) from.requestFocus();
    }

    private void hideListPicker() {
        closeBackTo(listPickerOverlay, listPickerReturn);
        guidePicker = null;
        listPickerPick = null;
        listPickerLongPick = null;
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
            DataSetObserver changed = new DataSetObserver() {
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
        return holdLetterKey(e, list, !jumpsByLetter(list) ? null : () -> letterIndex(list, n, floor,
                i -> i >= floor && i - floor < channels.size() ? channels.get(i - floor).name : null), n);
    }

    /**
     * Only a list from A to Z jumps by letter (owner, 2026-12-17). In the others a held key moves row by row: Popular
     * worldwide goes by listeners, Recent from the newest to the oldest, and a group keeps its own order.
     */
    private boolean jumpsByLetter(ListView list) {
        if (list == splitPickerList) return splitPickerTab == TAB_BROWSE;
        return list != channelList || !popularList() && !recentList() && !onGroupPage();
    }

    /** Where the names to jump through start in a list of choices, or -1: a short list, or one that isn't from A to Z. */
    private static int lettersFrom(List<String[]> items, int fixed) {
        if (items.size() - fixed <= 12) return -1;
        for (int i = fixed + 1; i < items.size(); i++) if (I18n.compare(items.get(i - 1)[2], items.get(i)[2]) > 0) return -1;
        return fixed;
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
        UiWrites.setIfChanged(letterBadge, String.valueOf(c));
        int[] at = new int[2], origin = new int[2];
        list.getLocationInWindow(at);
        root.getLocationInWindow(origin);
        letterBadge.setTranslationX(at[0] - origin[0] + (list.getWidth() - dp(76)) / 2f);
        letterBadge.setTranslationY(at[1] - origin[1] + (list.getHeight() - dp(64)) / 2f);
        letterBadge.setVisibility(View.VISIBLE);
        if (root.getChildAt(root.getChildCount() - 1) != letterBadge) letterBadge.bringToFront(); // which lays out anew
        root.removeCallbacks(hideLetterBadge);
        root.postDelayed(hideLetterBadge, 800);
    }

    // ------------------------------------------------------------------ companion website

    private void buildBackupOverlay() {
        backupOverlay = new Page();
        backupOverlay.setBackground(pageBackground());
        backupOverlay.setVisibility(View.GONE);

        LinearLayout col = vbox();
        col.setPadding(0, dp(24), 0, dp(28));
        titleBlock(col, "🌐  " + I18n.t("Companion website"),
                I18n.t("Change settings, add channels, back up and more with a phone or computer"), false);

        LinearLayout card1 = new LinearLayout(this);
        card1.setOrientation(LinearLayout.HORIZONTAL);
        card1.setGravity(Gravity.CENTER_VERTICAL);
        card1.setBackground(round(PANEL, 0, 0));
        card1.setPadding(dp(18), dp(14), dp(18), dp(16));
        LinearLayout words = vbox();
        card1.addView(words, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView h1 = rowTitle();
        h1.setText(I18n.t("From a phone or computer on your home network"));
        words.addView(h1);
        TextView d1 = text(HINT_SP, MUTED, false);
        d1.setText(I18n.t("Open this address in a web browser. It works whenever WorldTV is open on this TV:"));
        d1.setPadding(0, dp(4), 0, dp(10));
        words.addView(d1);
        backupUrlText = text(20, ACCENT, true);
        words.addView(backupUrlText);
        backupQrBox = vbox();
        backupQrBox.setGravity(Gravity.CENTER_HORIZONTAL);
        backupQr = new ImageView(this);
        backupQr.setScaleType(ImageView.ScaleType.CENTER); // drawn to whole pixels a square: rescaling would blur it
        backupQrBox.addView(backupQr, new LinearLayout.LayoutParams(dp(QR_DP), dp(QR_DP)));
        TextView scan = text(SUB_SP, MUTED, false);
        scan.setText(I18n.t("Or scan with a phone"));
        scan.setGravity(Gravity.CENTER_HORIZONTAL);
        scan.setPadding(0, dp(6), 0, 0);
        backupQrBox.addView(scan, new LinearLayout.LayoutParams(dp(QR_DP), WRAP));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        qlp.leftMargin = dp(18);
        card1.addView(backupQrBox, qlp);
        LinearLayout.LayoutParams c1lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        c1lp.bottomMargin = dp(16);
        col.addView(card1, c1lp);

        backupCloseButton = modeButton(I18n.t("Close"));
        backupCloseButton.setPadding(dp(28), dp(10), dp(28), dp(10));
        backupCloseButton.setOnClickListener(v -> hideBackup());
        col.addView(backupCloseButton, liftRoom(new LinearLayout.LayoutParams(WRAP, WRAP)));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL);
        backupOverlay.addView(col, lp);
        root.addView(backupOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    /** The QR code's width: big enough for a phone across the room to read, beside the address. */
    private static final int QR_DP = 150;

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
        // This TV may have been looked up before the server started (Settings reopened by recreate() does it in
        // onCreate): again, now it has started or failed, only if that changes what About & updates says.
        Boolean noted = thisTvNotedRunning;
        if (noted != null && noted != backupServer.running()) runBg(this::lookUpThisTvAgain);
    }

    private void showBackup() {
        recordPlayTime();
        stats.save();
        startBackupServer();
        String ip = BackupServer.localIp();
        String address = backupServer.address(ip);
        backupUrlText.setText(addressText(ip, address));
        backupQr.setImageBitmap(address == null ? null : Qr.bitmap(address, dp(QR_DP)));
        backupQrBox.setVisibility(address == null ? View.GONE : View.VISIBLE);
        backupOverlay.setVisibility(View.VISIBLE);
        backupCloseButton.requestFocus();
    }

    private void hideBackup() {
        if (!backupShowing()) return;
        if (settingsShowing()) focusSettingsRow(settingsFocusIndex); // first, as closeBackTo does
        backupOverlay.setVisibility(View.GONE);
        backupQr.setImageBitmap(null); // made again, for the address then, next time
    }

    // ------------------------------------------------------------------ sync with another TV

    /** The call that is waiting for the other TV's answer. */
    private TvSync.Call syncCall;

    /** The companion website's address, or why there is none. @param ip this TV's (BackupServer.localIp()) */
    private static String addressText(String ip, String address) {
        return address != null ? address : I18n.t(ip == null ? "Not connected to a network" : "Couldn't start local backup server");
    }

    /**
     * This TV at the end of About & updates, here and on the website: its name, its model and Android version, and
     * the companion website's address (title, text, title, text). Empty until first looked up (lookUpThisTv).
     */
    private volatile String[] thisTvNotes = {"", "", "", ""};
    /** Whether the server was running when thisTvNotes was last looked up; null before the first look-up. */
    private volatile Boolean thisTvNotedRunning;
    /** Shows thisTvNotes again in About & updates. */
    private Runnable showThisTv;

    /**
     * Looks this TV up again, off the UI thread (it lists the network and reads the TV's name), for Settings and the
     * website; About & updates shows it again only when something changed. @return it, for the website's header
     */
    private JSONObject lookUpThisTv() throws JSONException {
        String ip = BackupServer.localIp(), name = deviceName(), model = Diagnostics.model();
        BackupServer server = backupServer;
        boolean running = server != null && server.running();
        String[] notes = {name, model + Channel.KINDS + Diagnostics.android(),
                I18n.t("Companion website"), addressText(ip, server != null ? server.address(ip) : null)};
        thisTvNotedRunning = running;
        if (!Arrays.equals(notes, thisTvNotes)) {
            thisTvNotes = notes;
            site.revisions.settingsChanged();
            postUi(() -> {
                if (showThisTv != null) showThisTv.run();
            });
        }
        // Started or stopped while this was looked up (startBackupServer may have read thisTvNotedRunning just
        // before it was set): once more, so the address isn't left out of date.
        BackupServer now = backupServer;
        if ((now != null && now.running()) != running) return lookUpThisTv();
        return new JSONObject().put("name", name).put("model", model).put("android", Diagnostics.android())
                .put("ip", ip != null ? ip : "");
    }

    /** lookUpThisTv(), for runBg. */
    private void lookUpThisTvAgain() {
        try {
            lookUpThisTv();
        } catch (JSONException ignored) {
            // only the JSON for the website, which isn't asking
        }
    }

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

    /** Keeps {@link Channel#hidden} pointed at {@link Stats} only while hiding failed streams is on. */
    private void syncHiddenStreams() {
        Stats failures = stats; // static from here on: without holding on to this screen
        Channel.hidden = on("hideFailed", false) ? failures::streamFailing : Channel.NONE;
    }

    /** Called on the UI thread, whichever thread wrote. */
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener prefsWatch = (p, key) -> {
        if ("set_hideFailed".equals(key) || key == null) syncHiddenStreams();
        boolean counted = "recents".equals(key) || "groups".equals(key); // only worked out when they can have changed
        site.revisions.stored(key, counted ? recentShown() : -1, counted ? channelGroups.size() : -1);
    };

    private final class WebSite implements BackupServer.Site {
        final BackupServer.Revisions revisions = new BackupServer.Revisions(System.currentTimeMillis());

        @Override
        public BackupServer.Revisions revisions() {
            return revisions;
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

        /** With the revision it is at, read first: a change while it is put together makes the page ask again. */
        @Override
        public String settings() throws IOException {
            JSONObject tv;
            try {
                tv = lookUpThisTv(); // first, so that About & updates ends with this TV as it is now
            } catch (JSONException e) {
                throw new IOException(e);
            }
            long rev = revisions.settings();
            JSONArray sections = onUi(() -> {
                // The counts of Recent and groups shown now: a later write that leaves them as they are changes
                // nothing the page shows (before this, the first write after starting always looked like a change).
                revisions.counts(recentShown(), channelGroups.size());
                return settingsModel.json();
            });
            try {
                return new JSONObject().put("sections", sections).put("tv", tv).put("rev", rev)
                        .put("lang", I18n.locale().toLanguageTag()).toString();
            } catch (JSONException e) {
                throw new IOException(e);
            }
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
            long rev = revisions.channels();
            return onUi(() -> new JSONObject().put("tv", list(false)).put("radio", list(true)).put("rev", rev).toString());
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
        ListCursor at = new ListCursor(shownCountries, shown, channelList.getSelectedItemPosition());
        reopenCurrentGroup();
        if (inList) channelList.setSelection(at.resolve(shownCountries, shown)); // the same channel, also when one came before it
    }

    /** Closes what is in front and shows a Settings row, for something the website starts on the TV. */
    private void freeScreenFor(View row) {
        if (settingsShowing() && row.isShown()) return;
        hideSplitPicker();
        if (listPickerShowing()) hideListPicker();
        if (addCustomShowing()) hideAddCustom();
        if (backupShowing()) hideBackup();
        if (globeShowing()) hideGlobe(); // back to Stats, when it was opened from there
        if (statsShowing()) hideStats();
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
        syncOverlay.setBackgroundColor(SCRIM);
        syncOverlay.setClickable(true);
        LinearLayout card = dialogCard();
        titleBlock(card, I18n.f(q.offer ? "Replace this TV's setup with the one from %s?" : "Copy this TV's setup to %s?", q.from),
                I18n.t(q.offer ? "This TV's settings, groups, own channels, Recent and stats are replaced."
                        : "Its settings, groups, own channels, Recent and stats are sent. Nothing changes on this TV."), true);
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
        syncOverlay.addView(card, new FrameLayout.LayoutParams(dp(DIALOG_DP), WRAP, Gravity.CENTER));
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
        closeBackTo(syncOverlay, focusBeforeSync != null && focusBeforeSync.isShown() ? focusBeforeSync : null);
        root.removeView(syncOverlay);
        syncOverlay = null;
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
    /** When a held arrow last hopped to another country on the globe, and how far apart its hops are. */
    private long globeHoppedAt;
    private static final int GLOBE_HOP_MS = 250;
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

    /** Rows scrolling out of a list fade at its top and bottom edges, over lengthDp, rather than being cut off. */
    private void fadeEdges(View list, int lengthDp) {
        list.setVerticalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(dp(lengthDp));
    }

    private void buildStats() {
        statsOverlay = new Page();
        statsOverlay.setBackground(pageBackground());
        statsOverlay.setVisibility(View.GONE);
        statsScroll = new ScrollView(this);
        statsScroll.setVerticalScrollBarEnabled(false);
        fadeEdges(statsScroll, 56);
        // The page itself holds focus while you scroll; only rows that do something take it.
        statsScroll.setFocusable(true);
        statsScroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        statsCol = vbox();
        statsScroll.addView(statsCol);
        // Margins, not padding: a page scrolls its highlighted row clear of the edge's fade, but doesn't count its padding.
        FrameLayout.LayoutParams in = new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL);
        in.topMargin = dp(24);
        in.bottomMargin = dp(28);
        statsOverlay.addView(statsScroll, in);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(MATCH, MATCH);
        lp.leftMargin = dp(RAIL_DP); // beside the folded menu, as the lists are (owner)
        root.addView(statsOverlay, lp);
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
        TextView t = overline(label);
        t.setPadding(dp(4), dp(16), 0, dp(4));
        statsCol.addView(t);
    }

    /** One line of the stats page. With an action, the row can be selected and OK runs it. */
    private View statsRow(CharSequence title, String desc, String value, float share, Runnable action) {
        LinearLayout row = cardRow();
        if (action != null) {
            cardHighlight(row);
            row.setFocusable(true);
            row.setTag(action);
            statsActions.add(row);
        } else {
            row.setBackground(round(PANEL, 0, 0));
        }
        TextView[] words = rowTexts(row, MUTED);
        LinearLayout texts = (LinearLayout) words[0].getParent();
        marquee(words[0], action == null).setText(title);
        if (action != null) marqueeRows.put(row, true);
        if (desc != null && !desc.isEmpty()) marquee(words[1], action == null).setText(desc);
        else words[1].setVisibility(View.GONE);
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
        rowValue(row, ACCENT).setText(value);
        statsCol.addView(row, cardGap());
        return row;
    }

    /**
     * A stacked bar chart (TV below, radio on top) with a label under each bar, and a time scale beside the bars
     * (owner, 2026-12-17: without one, a bar's height said nothing). The scale is worked out once, not at each draw.
     */
    static final class BarChart extends View {
        private final List<long[]> data;
        private final String[] labels;
        private final int highlight;
        /** The time at the top of the scale, and its marks' labels from 0 up. */
        private final long top;
        private final String[] marks;
        /** How wide the widest mark's label is. */
        private final float scaleW;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        BarChart(Context ctx, List<long[]> data, String[] labels, int highlight) {
            super(ctx);
            this.data = data;
            this.labels = labels;
            this.highlight = highlight;
            long step = Stats.chartStep(data), tallest = 0;
            for (long[] v : data) tallest = Math.max(tallest, v[0] + v[1]);
            int n = (int) Math.max(1, (tallest + step - 1) / step);
            top = n * step;
            marks = new String[n + 1];
            for (int i = 0; i <= n; i++) marks[i] = scaleLabel(i * step);
            paint.setTextSize(11 * ctx.getResources().getDisplayMetrics().density);
            float widest = 0;
            for (String m : marks) widest = Math.max(widest, paint.measureText(m));
            scaleW = widest;
        }

        /** "0", "30 min", "2 h": a mark is always a round amount of time. */
        static String scaleLabel(long ms) {
            long min = ms / 60_000;
            if (min == 0) return "0";
            return min % 60 == 0 ? I18n.f("%d h", min / 60) : duration(ms);
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth() - getPaddingRight(), h = getHeight();
            float labelH = 22 * d, top = 14 * d, base = h - labelH;
            float scaleX = getPaddingLeft() + scaleW, left = scaleX + 10 * d;
            paint.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i < marks.length; i++) {
                float y = base - (base - top) * i / (marks.length - 1);
                paint.setColor(i == 0 ? 0x22FFFFFF : 0x14FFFFFF);
                c.drawRect(left, y, w, y + Math.max(1, d), paint);
                paint.setColor(MUTED);
                c.drawText(marks[i], scaleX, y + 4 * d, paint);
            }
            int n = data.size();
            float slot = (w - left) / n, bw = Math.min(slot * 0.62f, 26 * d), rad = 3 * d;
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < n; i++) {
                float cx = left + slot * i + slot / 2, x0 = cx - bw / 2, x1 = cx + bw / 2;
                long tv = data.get(i)[0], radio = data.get(i)[1];
                float hTv = (base - top) * tv / this.top, hRadio = (base - top) * radio / this.top;
                if (tv + radio > 0 && hTv + hRadio < 2 * d) hTv = 2 * d; // a sliver still shows
                if (hTv > 0) {
                    paint.setColor(ACCENT);
                    r.set(x0, base - hTv, x1, base);
                    c.drawRoundRect(r, rad, rad, paint);
                }
                if (hRadio > 0) {
                    paint.setColor(RADIO);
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
        TextView legend = text(SUB_SP, MUTED, false);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        appendSwatch(sb, ACCENT);
        sb.append(I18n.t("Live TV")).append("      ");
        appendSwatch(sb, RADIO);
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
        LinearLayout row = cardRow();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(round(PANEL, 0, 0));
        LinearLayout line = new LinearLayout(this);
        TextView name = rowTitle();
        name.setText(I18n.t("TV and radio"));
        line.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView v = text(VALUE_SP, TEXT, true);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        int s = sb.length();
        sb.append(I18n.t("TV")).append(" ").append(String.valueOf(pTv)).append("%");
        sb.setSpan(new android.text.style.ForegroundColorSpan(ACCENT), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("   ·   ");
        s = sb.length();
        sb.append(I18n.t("Radio")).append(" ").append(String.valueOf(pRadio)).append("%");
        sb.setSpan(new android.text.style.ForegroundColorSpan(RADIO), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(sb);
        line.addView(v);
        row.addView(line);
        LinearLayout bar = new LinearLayout(this);
        bar.setClipToOutline(true);
        bar.setBackground(round(0x22FFFFFF, 0, 0));
        View a = new View(this);
        a.setBackgroundColor(ACCENT);
        View b = new View(this);
        b.setBackgroundColor(RADIO);
        bar.addView(a, new LinearLayout.LayoutParams(0, MATCH, Math.max(pTv, 0)));
        bar.addView(b, new LinearLayout.LayoutParams(0, MATCH, Math.max(pRadio, 0)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MATCH, dp(8));
        blp.topMargin = dp(8);
        row.addView(bar, blp);
        statsCol.addView(row, cardGap());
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

    /** Ranked channel or station rows: only to read, so ▲ ▼ scroll past them (owner, 2026-12-17). */
    private void statsTopList(List<Stats.Play> top) {
        if (top.isEmpty()) {
            statsRow(I18n.t("Nothing yet"), null, "", 0, null);
            return;
        }
        for (int i = 0; i < top.size(); i++) {
            Stats.Play p = top.get(i);
            statsRow((i + 1) + ".  " + p.entry.name, statsPlace(p.entry, p.stream, statsChannel(p.entry, p.url)), duration(p.ms),
                    (float) p.ms / Math.max(1, top.get(0).ms), null);
        }
    }

    /** The channel behind a row, tied to the stream the row is about (if any). */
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

    /** @param close hides the screen the channel was chosen on, once a stream is picked */
    private void playFromStats(List<Channel> list, int index, View returnTo, Runnable close) {
        TvRepository.Data d = list.get(index).radio ? null : tv.data(); // stations have no list of them all
        if (d != null) list.set(index, latest(list.get(index), d.all));
        chooseStream(list.get(index), returnTo, () -> {
            close.run();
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

    /** Starts a Stats page: its title, what it shows and its keys. */
    private void startStats(boolean recap, String title, String about) {
        if (statsShowing()) statsScroll.requestFocus(); // taking away the highlighted row would put the highlight in the menu
        statsRecap = recap;
        statsCol.removeAllViews();
        statsActions.clear();
        lastStatsRow = null;
        statsFocus = null;
        statsAbout = about;
        statsKeys = titleBlock(statsCol, title, "", false)[1]; // the keys come with the rows: statsShown()
    }

    private TextView statsKeys;
    private String statsAbout;
    /** Where the highlight was in Stats when the menu opened over it. */
    private View statsFocus;

    /** The keys for where the highlight is: in Stats, or in the menu open over it. */
    private void showStatsKeys(View f) {
        List<String> h = new ArrayList<>();
        boolean menu = menuKeys(f, h);
        if (!menu) {
            h.add(I18n.t("▲ ▼  scroll"));
            if (!statsActions.isEmpty()) h.add(I18n.t("OK  ·  open"));
            if (statsRecap) {
                h.add(I18n.t("◀  ·  show the menu"));
                h.add(I18n.t("BACK  ·  back to Stats"));
            } else {
                menuHints(h);
            }
        }
        CharSequence keys = KeyHints.row(h.toArray(new String[0]));
        int covered = 0;
        if (menu) { // the open menu lies over the start of the line: its keys go beside it
            int[] at = new int[2], from = new int[2];
            statsKeys.getLocationInWindow(at);
            root.getLocationInWindow(from);
            covered = Math.max(0, dp(LEFT_OPEN_DP + 16) - (at[0] - from[0]));
        }
        statsKeys.setPadding(covered, statsKeys.getPaddingTop(), 0, statsKeys.getPaddingBottom());
        showKeys(statsKeys, menu || statsAbout == null ? keys : TextUtils.concat(statsAbout + "\n", keys));
    }

    /** Back into Stats from the menu or the globe, where the highlight was. */
    private void focusStats() {
        View to = isInside(statsFocus, statsCol) || statsFocus == statsScroll ? statsFocus
                : lastStatsRow != null && statsActions.contains(lastStatsRow) ? lastStatsRow : statsScroll;
        statsFocus = null;
        to.requestFocus();
    }

    private static int year() {
        return java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
    }

    private void showStats() {
        if (fullscreen) return;
        recordPlayTime(); // include what's playing right now
        startStats(false, "📊  " + I18n.t("Stats"), I18n.t("Time spent watching and listening on this TV"));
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

        statsHeader("Data used");
        statsRow(I18n.t("Today"), null, Stats.formatBytes(stats.lastDaysBytes(1)), 0, null);
        statsRow(I18n.t("Last 7 days"), null, Stats.formatBytes(stats.lastDaysBytes(7)), 0, null);
        statsRow(I18n.t("This month"), null, Stats.formatBytes(stats.thisMonthBytes()), 0, null);
        statsRow(I18n.t("Total"), dataSplitSub(stats.totalBytes(false), stats.totalBytes(true)),
                Stats.formatBytes(stats.totalBytes()), 0, null);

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
            for (int i = 0; i < failing.size(); i++) {
                Stats.Failing f = failing.get(i);
                Stats.Entry en = f.entry;
                Channel c = statsChannel(en, f.url);
                // One stream of a channel that does play is listed by itself; read-only like the ranked lists (owner).
                String where = statsPlace(en, f.stream, c);
                String tries = I18n.f("Failed %d of %d tries", f.fails, f.tries);
                statsRow(kindIcon(en.radio) + "  " + en.name, where.isEmpty() ? tries : where + Channel.KINDS + tries,
                        "", 0, null);
            }
        }

        statsOverlay.setVisibility(View.VISIBLE);
        markMenu();
        statsShown();
    }

    private static String dataSplitSub(long tvB, long radioB) {
        if (tvB <= 0 || radioB <= 0) return null;
        return I18n.t("Live TV") + " " + Stats.formatBytes(tvB) + Channel.KINDS + I18n.t("Radio") + " " + Stats.formatBytes(radioB);
    }

    /** The yearly recap: time, days, streak, month by month, busiest month and day, favourites. */
    private void showRecap() {
        int y = year();
        startStats(true, "✨  " + I18n.f("Your %d in WorldTV", y), null);
        long tv = stats.yearTotal(y, false), radio = stats.yearTotal(y, true);
        statsRow(I18n.t("Time tuned in"), null, duration(tv + radio), 0, null);
        statsSplit(tv, radio);
        statsRow(I18n.t("Data used"), dataSplitSub(stats.yearBytes(y, false), stats.yearBytes(y, true)),
                Stats.formatBytes(stats.yearBytes(y)), 0, null);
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

    /** Ends a Stats page: its keys and the note under it, then back to its top. */
    private void statsShown() {
        showStatsKeys(null);
        TextView note = text(SUB_SP, MUTED, false);
        note.setPadding(dp(4), dp(20), 0, 0);
        note.setText(I18n.t("Stats are kept only on this TV."));
        statsCol.addView(note);
        statsScroll.scrollTo(0, 0);
        focusFirstStatsRow();
    }

    /**
     * Selects the first row that does something when it's on screen, so the first OK isn't lost (the recap
     * row on Stats). Otherwise the page itself has focus and ▼ scrolls to the rows.
     */
    private void focusFirstStatsRow() {
        statsScroll.requestFocus();
        lastStatsRow = null;
        statsScroll.post(() -> {
            if (statsOverlay.getVisibility() != View.VISIBLE || statsActions.isEmpty() || !statsScroll.isFocused()) return;
            View first = statsActions.get(0);
            if (first.getBottom() > statsScroll.getScrollY() + statsScroll.getHeight()) return;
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
        int bottom = top + statsScroll.getHeight();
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
        closeStats();
        focusLeft();
    }

    /** Closes Stats for another place: the list under it is what the menu and its keys are about again. */
    private void closeStats() {
        statsOverlay.setVisibility(View.GONE);
        statsRecap = false;
        markMenu();
        updateHints(getCurrentFocus());
    }

    /** Opens the globe from Stats, with every country you've tuned in to highlighted. */
    private void showExploredGlobe() {
        whenGlobeLoaded(() -> {
            if (statsShowing() && !overlayOverStats()) showExploredGlobeLoaded();
        });
    }

    private void showExploredGlobeLoaded() {
        exploredYear = statsRecap ? year() : 0;
        int kind = exploredKind();
        List<Map.Entry<String, Long>> list = stats.countriesBy(exploredYear, 0, exploredRadio(kind));
        if (list.isEmpty()) { // nothing of that kind (yet): show both, and say so with the tab that's open
            list = stats.countriesBy(exploredYear, 0);
            kind = 0;
        }
        if (list.isEmpty()) return;
        exploredShownKind = kind;
        globeFromStats = true;
        explored = list;
        exploredIndex = 0;
        globe.setRanking(list);
        exploredTitle.setText(I18n.upper("Countries you've tuned in to") + Channel.KINDS + list.size());
        fillExploredRows();
        fillExploredFilters();
        globeCard.setVisibility(View.GONE);
        exploredPanel.setVisibility(View.VISIBLE);
        showGlobeLoaded(list.get(0).getKey());
    }

    private void buildExploredPanel() {
        exploredPanel = panel(vbox(), PANEL_SEE_THROUGH);
        exploredPanel.setVisibility(View.GONE);
        // TV and radio, TV, Radio: tabs, so the three fit in the panel's width in every language.
        exploredFilterRow = tabRow(exploredPanel, new String[]{kindIcon(false) + kindIcon(true) + " " + I18n.t("TV and radio"),
                kindIcon(false) + " " + I18n.t("TV"), kindIcon(true) + " " + I18n.t("Radio")}, this::setExploredKind);
        exploredTitle = overline(null);
        exploredTitle.setPadding(dp(4), 0, 0, dp(8));
        exploredPanel.addView(exploredTitle);
        exploredScroll = new ScrollView(this);
        exploredScroll.setVerticalScrollBarEnabled(false);
        exploredScroll.setFocusable(false);
        fadeEdges(exploredScroll, 40); // the row cut by the bottom fades out, as in the other lists
        exploredRows = vbox();
        exploredScroll.addView(exploredRows);
        exploredPanel.addView(exploredScroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        exploredKeysText = text(HINT_SP, MUTED, false);
        exploredKeysText.setPadding(dp(4), dp(10), 0, 0);
        exploredKeysText.setLineSpacing(dp(2), 1f);
        showExploredKeys(null);
        exploredPanel.addView(exploredKeysText);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(330), MATCH, Gravity.START);
        lp.setMargins(dp(20), dp(18), dp(20), dp(18));
        globeOverlay.addView(exploredPanel, lp);
    }

    private TextView exploredKeysText;

    /**
     * The keys under the countries you explored, or of the tabs over them while one has the highlight: its name first
     * (only its icon shows, as in the channel pop-up), and as many lines, so nothing moves.
     */
    private void showExploredKeys(View f) {
        String tab = tabName(f, exploredFilterRow);
        UiWrites.setIfChanged(exploredKeysText, KeyHints.stacked(tab == null ? exploredKeys() : new String[]{tab,
                I18n.t("OK  ·  choose"), I18n.t("◀ ▶  ·  other filters"), I18n.t("▼  back to the globe")}));
    }

    /** Which countries the list counts: 0 TV and radio, 1 TV, 2 radio. Kept between sessions, like other filters. */
    private int exploredKind() {
        return statePrefs.getInt("exploredKind", 0);
    }

    /** What countriesBy() and playsIn() are asked for, for a kind: null both, else whether radio. */
    private static Boolean exploredRadio(int kind) {
        return kind == 0 ? null : kind == 2;
    }

    private void fillExploredFilters() {
        openTab(exploredFilterRow, exploredShownKind);
    }

    /** The kind the list shows now (exploredKind(), unless there was nothing of that kind to show). */
    private int exploredShownKind;

    /** TV, radio or both: the list, the ranks and the lit countries follow; the highlighted country stays if it can. */
    private void setExploredKind(int kind) {
        if (kind == exploredShownKind) return; // already showing
        exploredShownKind = kind;
        if (kind != exploredKind()) statePrefs.edit().putInt("exploredKind", kind).apply();
        String keep = exploredIndex < explored.size() ? explored.get(exploredIndex).getKey() : null;
        explored = stats.countriesBy(exploredYear, 0, exploredRadio(kind));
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
            TextView none = text(ROW_SP, MUTED, false);
            none.setText(I18n.t("Nothing yet"));
            none.setPadding(dp(14), dp(10), dp(14), dp(10));
            exploredRows.addView(none);
            return;
        }
        for (int i = 0; i < explored.size(); i++) {
            Map.Entry<String, Long> e = explored.get(i);
            LinearLayout row = cardRow();
            row.setPadding(row.getPaddingLeft(), dp(4), row.getPaddingRight(), dp(4)); // a long list in a short panel: rows closer
            TextView name = marquee(rowTitle(), false);
            name.setText((i + 1) + ".  " + place(e.getKey()));
            row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
            TextView time = text(SUB_SP, MUTED, false);
            time.setText(duration(e.getValue()));
            time.setPadding(dp(10), 0, 0, 0);
            row.addView(time);
            exploredRows.addView(row);
        }
        markExploredRow();
    }

    /** Highlights the country chosen in the list and keeps it in view: only the rows that change are touched. */
    private void markExploredRow() {
        View on = exploredRows.getChildAt(exploredIndex);
        if (on != exploredMarked) {
            if (exploredMarked != null) markExplored(exploredMarked, false);
            if (on != null) markExplored(on, true);
            exploredMarked = on;
        }
        exploredRows.post(() -> {
            View row = exploredRows.getChildAt(exploredIndex);
            if (row == null) return;
            int h = exploredScroll.getHeight(), y = exploredScroll.getScrollY();
            if (row.getTop() < y) exploredScroll.scrollTo(0, row.getTop());
            else if (row.getBottom() > y + h) exploredScroll.scrollTo(0, row.getBottom() - h);
        });
    }

    /** The explored list's highlighted row, and its highlight, made once and handed from row to row. */
    private View exploredMarked;
    private Drawable exploredHighlight;

    private void markExplored(View row, boolean on) {
        if (exploredHighlight == null) exploredHighlight = highlight();
        row.setBackground(on ? exploredHighlight : null); // as the highlighted row of every list
        ((TextView) ((LinearLayout) row).getChildAt(0)).setSelected(on); // a long name scrolls
        ((TextView) ((LinearLayout) row).getChildAt(1)).setTextColor(on ? TEXT : MUTED);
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
        List<Stats.Play> plays = stats.playsIn(code, exploredYear, exploredRadio(exploredShownKind)); // as the list counts them
        List<Channel> playable = new ArrayList<>();
        List<String[]> items = new ArrayList<>();
        for (Stats.Play p : plays) {
            Channel c = statsChannel(p.entry, p.url);
            String value = c == null ? "" : String.valueOf(playable.size());
            if (c != null) playable.add(c);
            int at = c == null ? -1 : c.groupStream();
            String stream = p.stream == null ? "" : at < 0 ? p.stream.name : c.streamText(at);
            String label = kindIcon(p.entry.radio) + "  " + p.entry.name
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
            markMenu(); // a list may have been opened again under the globe
            focusStats();
        } else {
            closeStats();
        }
    }

    private boolean settingsShowing() {
        return settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE;
    }

    private void showSettings() {
        if (fullscreen) return;
        for (Runnable r : settingsRefreshers) r.run();
        runBg(this::lookUpThisTvAgain); // its address may have changed since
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
        globeOverlay = new Page();
        globeOverlay.setVisibility(View.GONE);
        globe = new GlobeView(this);
        globeOverlay.addView(globe, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout info = panel(vbox(), PANEL_SEE_THROUGH);
        TextView heading = overline("Pick a country");
        globeName = marquee(text(19, TEXT, true), true);
        globeName.setPadding(0, dp(3), 0, dp(1));
        globeName.setMaxWidth(dp(240));
        globeMeta = text(SUB_SP, MUTED, false);
        globeKeys = text(HINT_SP, MUTED, false);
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
        globe.setCovers(globeCard, exploredPanel); // the chosen country is centred beside whichever shows
        globe.setListener(c -> {
            Group g = c.group;
            UiWrites.setIfChanged(globeName, g != null ? g.label : c.name);
            int n = g == null ? 0 : globeCount(g);
            String count = n > 0 ? I18n.count(n, radioMode) : g != null && !radioMode && !globeFromStats
                    && globeFiltered() ? I18n.t("No channels match these filters") : "";
            int rank = globe.rank(c.code);
            String time = rank > 0 ? "#" + rank + Channel.KINDS + duration(globe.timeAt(rank)) : "";
            UiWrites.setIfChanged(globeMeta, time.isEmpty() ? count : count.isEmpty() ? time : time + Channel.KINDS + count);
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
        whenGlobeLoaded(() -> {
            if (!fullscreen && !anyOverlayShowing()) showGlobeLoaded(startCode);
        });
    }

    /**
     * Opens a globe once the map is there (it loads the first time). Until then nothing on screen changes, and the last
     * one asked for counts; open itself checks that nothing it would cover has been opened meanwhile.
     */
    private void whenGlobeLoaded(Runnable open) {
        if (globe.isLoaded()) {
            open.run();
            return;
        }
        globeNext = open;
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
                Runnable next = globeNext;
                globeNext = null;
                if (loadedOk) next.run();
                else toast(I18n.t("Couldn't load the map"));
            });
        });
    }

    private void showGlobeLoaded(String startCode) {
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
        if (globeFromStats) statsOverlay.setVisibility(View.GONE); // only now, so the list under it never shows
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
            forEachTvFiltered(d, null, cat, "", broadcastLang(), null, c -> {
                if (c.country != null) globeCounts.merge(c.country, 1, Integer::sum);
            });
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
        UiWrites.setIfChanged(globeKeys, filters
                ? KeyHints.stacked(I18n.t("OK  ·  choose"), I18n.t("◀ ▶  ·  other filters"), I18n.t("▼  back to the globe"))
                : KeyHints.stacked(I18n.t("◀ ▲ ▼ ▶  next country"), globeFromStats ? null : I18n.t("Hold ▲  filters"),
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
                category != null || !lang.equals("any") ? this::clearGlobeFilters : null, null, null);
    }

    /**
     * The filters over a list (Search & browse, the pop-up, the globe, the Guide), alike everywhere: country,
     * category and broadcast language, then Clear when {@code clear} is given, then recent searches, then Random
     * when {@code random} is given. Each shows only its icon (the country's flag once chosen) until highlighted;
     * the ones in use are lit.
     *
     * @param country  the country chip's text, or null for All countries
     * @param category the category chosen, or null for All categories
     * @param recentOf whose recent searches to offer (the pop-up's or Search & browse's), or null for none
     * @param random   action for the 🎲 Random chip after Recent searches, or null for none (globe, Guide)
     */
    private void filterChips(LinearLayout row, String country, boolean countrySet, java.util.function.Consumer<View> countries,
            String category, java.util.function.Consumer<View> categories, String lang, java.util.function.Consumer<View> languages,
            Runnable clear, Boolean recentOf, Runnable random) {
        String countryLabel = (country != null ? country : "🌍  " + I18n.t("All countries")) + "  ▾";
        String categoryLabel = "🏷  " + (category != null ? category : I18n.t("All categories")) + "  ▾";
        String langLabel = "🗣  " + (lang.equals("any") ? I18n.t("All languages") : broadcastLangName(lang)) + "  ▾";
        boolean recent = recentOf != null && !recentSearches(recentOf).isEmpty();
        FilterChips now = new FilterChips(filterChipsShow(countryLabel, countrySet, categoryLabel, category != null,
                langLabel, !lang.equals("any"), clear != null, recent, random != null), countries, categories, languages, clear, random);
        FilterChips before = row.getTag() instanceof FilterChips ? (FilterChips) row.getTag() : null;
        if (before != null && before.shows.equals(now.shows) && row.getChildCount() > 0) {
            row.setTag(now); // the same chips: only what they open may have changed (the results a category counts)
            return;
        }
        if (before != null && row.getChildCount() > 0 && pastCountry(before.shows).equals(pastCountry(now.shows))) {
            row.setTag(now); // only the country's name, as at each hop on the globe: the other chips stay
            View chip = row.getChildAt(0);
            chip.setContentDescription(countryLabel);
            showName(chip, chip.isFocused());
            return;
        }
        rebuildChips(row, () -> {
            row.setTag(now); // before the chips can take the focus
            View[] chips = new View[3];
            chips[0] = iconChip(row, "country", countryLabel, countrySet, () -> chipsOf(row).countries.accept(chips[0]));
            chips[1] = iconChip(row, "category", categoryLabel, category != null, () -> chipsOf(row).categories.accept(chips[1]));
            chips[2] = iconChip(row, "lang", langLabel, !lang.equals("any"), () -> chipsOf(row).languages.accept(chips[2]));
            if (clear != null) iconChip(row, "clear", "✕  " + I18n.t("Clear"), false, () -> chipsOf(row).clear.run());
            if (recent) addRecentSearchesChip(row, recentOf);
            if (random != null) iconChip(row, "random", "🎲  " + I18n.t("Random"), false, () -> chipsOf(row).random.run());
        });
    }

    /**
     * What a row of filter chips shows, and what its chips do: filterChips() builds the chips again only when what
     * they show changes. The latest call's actions are used, so chips kept from an earlier call act on what is
     * listed now. A row's tag; any other rebuild of the row (rebuildChips) drops it.
     */
    private static final class FilterChips {
        final String shows;
        final java.util.function.Consumer<View> countries, categories, languages;
        final Runnable clear, random;

        FilterChips(String shows, java.util.function.Consumer<View> countries, java.util.function.Consumer<View> categories,
                    java.util.function.Consumer<View> languages, Runnable clear, Runnable random) {
            this.shows = shows;
            this.countries = countries;
            this.categories = categories;
            this.languages = languages;
            this.clear = clear;
            this.random = random;
        }
    }

    private static FilterChips chipsOf(LinearLayout row) {
        return (FilterChips) row.getTag();
    }

    /** Everything filter chips show: their labels, which are lit, and whether Clear, Recent searches and Random are there. */
    static String filterChipsShow(String country, boolean countrySet, String category, boolean categorySet,
                                  String lang, boolean langSet, boolean clear, boolean recent, boolean random) {
        char gap = '\0'; // in no label
        return country + gap + countrySet + gap + category + gap + categorySet + gap + lang + gap + langSet
                + gap + clear + gap + recent + gap + random;
    }

    /** filterChipsShow() without the country's label. */
    private static String pastCountry(String shows) {
        return shows.substring(shows.indexOf('\0'));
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
        showFilterPicker("🌍  " + I18n.t("Country"), items, 0, now != null ? now.code : "", this::chooseGlobeCountry, chip);
    }

    /** The country drop-down on the globe: turns to it, and it becomes Search & browse's country, like its other filters. */
    private void chooseGlobeCountry(String code) {
        globe.selectCode(code, true);
        browseGlobeCountry();
        if (onSearchPage()) reopenCurrentGroup();
    }

    /** The category drop-down on the globe: the highlighted country's, which Search & browse then shows with it. */
    private void chooseGlobeCategory(String value) {
        Group country = globeCountry();
        if (country == null) return;
        String v = value.equals("*") ? null : value;
        browseGlobeCountry(); // the country first, so it can't drop the new category as one it lacks
        if (radioMode) {
            radioBrowse.genre(country.id, v);
        } else {
            browseCategory = v;
            saveBrowse();
        }
        if (onSearchPage()) reopenCurrentGroup();
        refreshGlobe();
    }

    /** A filter chosen on the globe is the highlighted country's: Search & browse gets that country too, TV and radio alike. */
    private void browseGlobeCountry() {
        Group g = globeCountry();
        if (g == null) return;
        if (radioMode) radioBrowse.country(g.id);
        else setBrowseCountry(g.id);
    }

    /** The category drop-down: what the highlighted country has (TV), or the genres kept for it (radio). */
    private void showGlobeCategories(View chip) {
        Group country = globeCountry();
        if (radioMode) {
            if (country == null) return;
            String now = radioBrowse.genreOf(country.id);
            showFilterPicker("🏷  " + I18n.t("Category"), radioGenreItems(null, null), 1, now == null ? "*" : now,
                    this::chooseGlobeCategory, chip);
            return;
        }
        TvRepository.Data d = tv.data();
        if (d == null || country == null) return;
        BrowseResult found = new BrowseResult();
        forEachTvFiltered(d, country.id, null, "", broadcastLang(), null, c -> countCategories(found, c));
        showFilterPicker("🏷  " + I18n.t("Category"), categoryItems(found, browseCategory), 1,
                browseCategory == null ? "*" : browseCategory, this::chooseGlobeCategory, chip);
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

    /**
     * A page that covers the whole screen (Settings, Stats, the companion website's, a long list to choose from,
     * the globe). While one is up the browse screen under it isn't drawn: coverBrowse().
     */
    private final class Page extends FrameLayout {
        Page() {
            super(MainActivity.this);
        }

        @Override
        public void setVisibility(int visibility) {
            if (visibility != VISIBLE && getVisibility() == VISIBLE && browse != null) {
                // The browse screen is back before the focus leaves this page, so it can go there as it always has.
                closingPage = this;
                coverBrowse();
                closingPage = null;
            }
            super.setVisibility(visibility);
            if (browse != null) coverBrowse(); // also when only its look changed (the list picker's)
        }
    }

    /** The Page on its way out, counted as gone already (Page.setVisibility). */
    private Page closingPage;

    /** Whether something covers the whole browse screen: full screen, the Guide, or a page that hides it all. */
    private boolean browseCovered() {
        return menuCovered() || up(statsOverlay);
    }

    /** The same for the left menu, which stays beside Stats. */
    private boolean menuCovered() {
        return fullscreen || guideShowing() || up(settingsOverlay) || up(backupOverlay) || up(globeOverlay)
                || up(listPickerOverlay) && listPickerOverlay.getBackground() == listPickerPage;
    }

    private boolean up(View page) {
        return page != null && page != closingPage && page.getVisibility() == View.VISIBLE;
    }

    /**
     * Draws the browse screen only while nothing covers it. INVISIBLE, not GONE: it keeps its layout, so the
     * preview's place, the lists' positions and the rows to focus again stay as they are. A page hides it once
     * the page has the focus (the focus listener calls this again), so focus is never pulled from under a page
     * that is still opening; full screen and the Guide hide it at once, as they always have.
     */
    private void coverBrowse() {
        boolean cover = browseCovered(), noMenu = menuCovered(), page = cover && !fullscreen && !guideShowing();
        if (page && (browse.hasFocus() || noMenu && menuLayer.hasFocus())) return;
        // The one with the focus goes last, so the focus moves on to the page and not to the other one.
        boolean menuLast = menuLayer.hasFocus();
        if (!menuLast) menuLayer.setVisibility(noMenu ? View.INVISIBLE : View.VISIBLE);
        browse.setVisibility(cover ? View.INVISIBLE : View.VISIBLE);
        if (menuLast) menuLayer.setVisibility(noMenu ? View.INVISIBLE : View.VISIBLE);
        // A page has its own background, and one stream in full screen covers the screen with its box: the screen's
        // would be painted for nothing. Multi-view keeps it, for the gaps its grid leaves.
        root.setBackground(page || fullscreen && !multiView() ? null : rootBackground);
    }

    /** The screen's background, under the browse screen and the Guide. */
    private Drawable rootBackground;

    private void hideGlobe() {
        globeOverlay.setVisibility(View.GONE);
        if (globeFromStats) leaveExploredGlobe(true);
        else focusLeft();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    /** What had the highlight last, as the focus listener in buildUi saw it. */
    private View lastFocus;

    /** Focusable rows whose long titles scroll while the row has focus (focus selects them). */
    private final Map<View, Boolean> marqueeRows = new java.util.WeakHashMap<>();

    /**
     * The cards, chips and buttons that grow a little while highlighted (rows inside a list don't: the list's
     * highlight marks them). Forgotten with their screens.
     */
    private final java.util.Set<View> liftable = Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** How much a highlighted card, chip or button grows, and how fast. */
    private static final float LIFT = 1.03f;
    private static final int LIFT_MS = 120;
    /** The room card rows and chips leave at their sides for that growth (cardGap, browseChip). */
    private static final int LIFT_ROOM_DP = 4;

    /**
     * Grows a highlighted card, chip or button, or settles it back, by animating its scale alone: drawn larger, no
     * new layout. It grows no further than the room around it in its parent, so its ring is never cut off. Starts
     * nothing when the view is already where it should be, and replaces a running animation instead of adding one.
     */
    private void lift(View v, boolean up) {
        if (up && v.getWidth() == 0) {
            liftOnceLaidOut(v); // highlighted before its first layout (a pop-up's button): its room isn't known yet
            return;
        }
        float to = up ? liftScale(v) : 1f;
        ViewPropertyAnimator anim = v.animate();
        anim.cancel(); // stops at the scale reached, to go on from there
        if (v.getScaleX() == to && v.getScaleY() == to) return;
        if (Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
            v.setScaleX(to); // animations are off on this TV: straight there
            v.setScaleY(to);
            return;
        }
        anim.scaleX(to).scaleY(to).setDuration(LIFT_MS).start();
    }

    /** The views waiting for their first layout to lift (liftOnceLaidOut), each only once. */
    private final java.util.Set<View> liftWhenLaidOut = Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Lifts {@code v} after its next layout if it still has the highlight then; tried once, never again by itself. */
    private void liftOnceLaidOut(View v) {
        if (!liftWhenLaidOut.add(v)) return;
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                view.removeOnLayoutChangeListener(this);
                liftWhenLaidOut.remove(view);
                if (view.isFocused() && view.getWidth() > 0) lift(view, true);
            }
        });
    }

    /** LIFT, or less where the view's parent (inside its padding, when it clips there) leaves less room around it. */
    private static float liftScale(View v) {
        if (!(v.getParent() instanceof ViewGroup) || v.getWidth() == 0 || v.getHeight() == 0) return 1f;
        ViewGroup p = (ViewGroup) v.getParent();
        boolean pad = p.getClipToPadding();
        int x = Math.min(v.getLeft() - (pad ? p.getPaddingLeft() : 0), p.getWidth() - (pad ? p.getPaddingRight() : 0) - v.getRight());
        int y = Math.min(v.getTop() - (pad ? p.getPaddingTop() : 0), p.getHeight() - (pad ? p.getPaddingBottom() : 0) - v.getBottom());
        float most = Math.min(1f + 2f * x / v.getWidth(), 1f + 2f * y / v.getHeight());
        return Math.max(1f, Math.min(LIFT, most));
    }

    /** A title too long for its space scrolls instead of ending in "…" (ArrowText.scroll). @param t made by text() */
    private static TextView marquee(TextView t, boolean always) {
        ((ArrowText) t).scroll(always);
        return t;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** @param strong a title's, heading's, row title's or menu entry's weight (medium); else body text (regular) */
    private TextView text(float sp, int color, boolean strong) {
        TextView t = new ArrowText(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (strong) t.setTypeface(Palette.Type.MEDIUM);
        return t;
    }

    /** A card's, row's, tile's or field's shape (Palette.RADIUS). */
    private GradientDrawable round(int fill, int stroke, int strokeWidth) {
        return round(fill, stroke, strokeWidth, RADIUS);
    }

    /** @param radiusDp RADIUS, RADIUS_LG for a panel, or PILL for a fully round chip or button */
    private GradientDrawable round(int fill, int stroke, int strokeWidth, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp)); // a pill's is cut to half its height
        if (strokeWidth > 0) g.setStroke(strokeWidth, stroke);
        return g;
    }

    /** A full page's background (the browse screen, Settings, Stats…): plain, the cheapest there is to draw. */
    private static Drawable pageBackground() {
        return new ColorDrawable(BG);
    }

    /** The full opacity of a panel; the globe's cards let more of the globe through. */
    private static final int PANEL_OPAQUE = POPUP >>> 24, PANEL_SEE_THROUGH = 0xD9;
    /** The width of a pop-up's card in the middle of the screen. */
    private static final int DIALOG_DP = 560;

    /** The shade under the hints at the bottom of full screen, so they read over any picture. */
    private static GradientDrawable bottomShade() {
        return new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE6000000, 0x00000000});
    }

    /** Every panel's look, its surface and the room inside it: pop-ups, side panels, the globe's cards. */
    private <T extends View> T panel(T v, int alpha) {
        v.setBackground(round(Palette.alpha(POPUP, alpha), 0, 0, RADIUS_LG));
        panelRoom(v);
        return v;
    }

    /** The room inside every panel. */
    private void panelRoom(View v) {
        v.setPadding(dp(22), dp(20), dp(22), dp(20));
    }

    /** A title, as on every page (or, with popup, every pop-up and side panel). */
    private TextView titleText(boolean popup) {
        return text(popup ? POPUP_TITLE_SP : TITLE_SP, TEXT, true);
    }

    /** The hint under a title, with the gap to what follows. */
    private TextView hintText() {
        TextView h = text(HINT_SP, MUTED, false);
        h.setLineSpacing(dp(2), 1f);
        h.setPadding(0, dp(4), 0, dp(14));
        return h;
    }

    /** A screen's title with its hint under it, alike on every page and pop-up. @return {title, hint} */
    private TextView[] titleBlock(LinearLayout parent, CharSequence title, CharSequence hint, boolean popup) {
        TextView t = titleText(popup), h = hintText();
        t.setText(title);
        h.setText(hint);
        parent.addView(t);
        parent.addView(h);
        return new TextView[]{t, h};
    }

    /** A small upper-case heading over rows: Settings' groups, Stats' sections, the globe's cards. */
    private TextView overline(String label) {
        TextView t = text(SUB_SP, MUTED, true);
        t.setLetterSpacing(0.1f);
        if (label != null) t.setText(I18n.upper(label));
        return t;
    }

    /** A card row (Settings, the options, Stats, a list to choose from, a country found): one padding everywhere. */
    private LinearLayout cardRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        return row;
    }

    /**
     * How a card row sits in its column: 4 dp between rows, and room at its sides and ends for the highlighted
     * row to grow into ({@link #lift}).
     */
    private LinearLayout.LayoutParams cardGap() {
        return liftRoom(new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    /** Margins that leave a card, chip or button room to lift into: LIFT_ROOM_DP at its sides, 2 dp above and below. */
    private LinearLayout.LayoutParams liftRoom(LinearLayout.LayoutParams lp) {
        lp.setMargins(dp(LIFT_ROOM_DP), dp(2), dp(LIFT_ROOM_DP), dp(2));
        return lp;
    }

    /** A card row's title. */
    private TextView rowTitle() {
        return text(ROW_SP, TEXT, true);
    }

    /** A card row's title and the line under it, filling the row up to its value. @return {title, line} */
    private TextView[] rowTexts(LinearLayout row, int subColor) {
        LinearLayout texts = vbox();
        TextView title = rowTitle(), sub = text(SUB_SP, subColor, false);
        texts.addView(title);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1));
        return new TextView[]{title, sub};
    }

    /** The value at a card row's right. */
    private TextView rowValue(LinearLayout row, int color) {
        TextView v = text(VALUE_SP, color, true);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        return v;
    }

    /**
     * A label over the picture: the full-screen info's stream and quality, a multi-view pane's channel. While
     * activated (the pane you hear) it is ringed in ACCENT with white text; else it has a faint edge.
     */
    private TextView badge(int maxWidthDp) {
        TextView b = text(14, Color.WHITE, true);
        b.setSingleLine(true);
        b.setMaxWidth(dp(maxWidthDp));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setBackground(badgeBackground());
        b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_activated}, {}}, new int[]{Color.WHITE, TEXT}));
        return b;
    }

    /** A badge's background, its own (badges differ in size): the surface over the picture, ringed while activated. */
    private Drawable badgeBackground() {
        int fill = Palette.alpha(POPUP, 0xE0);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_activated}, round(fill, ACCENT, dp(1)));
        s.addState(new int[]{}, round(fill, EDGE, dp(1)));
        return s;
    }

    private TextView modeButton(String label) {
        TextView b = text(16, TEXT, true);
        b.setText(label);
        b.setContentDescription(label); // its whole name, also while the folded menu shows only its icon
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(10), dp(4), dp(10));
        b.setSingleLine(true);
        b.setFocusable(true);
        b.setClickable(true);
        stylePill(b);
        return b;
    }

    /**
     * The look shared by the mode buttons, dialog buttons, tabs and chips, fully round: the active one is solid
     * blue, focus is a white ring (on top of either) and lifts it, the rest are dim.
     */
    private void stylePill(TextView b) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused}, round(PILL_ON, Color.WHITE, dp(2), PILL));
        s.addState(new int[]{android.R.attr.state_selected}, round(PILL_ON, 0, 0, PILL));
        s.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, Color.WHITE, dp(2), PILL));
        s.addState(new int[]{}, round(PANEL, 0, 0, PILL));
        b.setBackground(s);
        liftable.add(b);
        b.setTextColor(TEXT); // its icon too: white, easy to see on any of these (owner)
    }

    private ListView list() {
        // An edge the highlighted row is at doesn't fade (fadeEdges): a list that opens further down has it at the very top.
        ListView lv = new ListView(this) {
            @Override protected float getTopFadingEdgeStrength() {
                View row = getSelectedView();
                return row != null && row.getTop() < getPaddingTop() + getVerticalFadingEdgeLength() ? 0 : super.getTopFadingEdgeStrength();
            }

            @Override protected float getBottomFadingEdgeStrength() {
                View row = getSelectedView();
                return row != null && row.getBottom() > getHeight() - getPaddingBottom() - getVerticalFadingEdgeLength() ? 0
                        : super.getBottomFadingEdgeStrength();
            }
        };
        lv.setDivider(new ColorDrawable(Color.TRANSPARENT));
        lv.setDividerHeight(dp(3));
        lv.setSelector(focusRing());
        // Behind the rows: drawn over them, its see-through fill would tint the logos and text blue. A row with a
        // surface of its own (a card, the row playing) shows the highlight itself: listCard(), itemBackground().
        lv.setDrawSelectorOnTop(false);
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

    /**
     * A Settings section entry's background, the left menu's look without its list: shaded while open and ringed
     * while highlighted, both at once as the menu's open entry is (itemBackground), the ring alone otherwise (the
     * menu's focusRing).
     */
    private Drawable menuItemBackground() {
        return shadedRow(android.R.attr.state_focused, highlight(), MENU_ON);
    }

    /**
     * A row of the menu or a channel list: shaded while it is the open entry or playing (activated). The list's
     * highlight is drawn behind the rows (list()), so the shaded row, while highlighted, shows it itself: the
     * highlight laid over its shade, as it was drawn over it.
     *
     * @param shade MENU_ON in the menu, PANEL2 in a list of channels
     */
    private Drawable itemBackground(int shade) {
        return shadedRow(android.R.attr.state_selected, null, shade);
    }

    /**
     * @param highlighted the state a highlighted row is in (a list's row is selected, a row by itself focused)
     * @param ring what a highlighted row that isn't shaded shows, or null when its list draws that (focusRing)
     */
    private Drawable shadedRow(int highlighted, Drawable ring, int shade) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{highlighted, android.R.attr.state_activated}, highlight(shade));
        if (ring != null) s.addState(new int[]{highlighted}, ring);
        s.addState(new int[]{android.R.attr.state_activated}, round(shade, 0, 0));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    // ------------------------------------------------------------------ modes & groups

    private void switchMode(boolean toRadio) {
        if (toRadio == radioMode) {
            focusLeft();
            return;
        }
        if (statsShowing()) closeStats();
        active().random.cancel();
        radioMode = toRadio;
        prefs.edit().putBoolean("radioMode", radioMode).apply();
        showMode();
        focusLeft();
    }

    private void showMode() {
        modeTv.setSelected(!radioMode);
        modeRadio.setSelected(radioMode);
        showModeButtons();
        currentGroup = null;
        browseSearchExpanded = false;
        searchBox.setText("");
        applySearchRowVisibility(false);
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
        // Downloaded again while a list is there (Refresh channel list): the menu and the list stay as they are,
        // the highlight too, until the new list takes the old one's place (owner, 2026-12-17).
        final boolean inPlace = force && tv.data() != null && !groups.isEmpty();
        if (!inPlace) {
            setGroups(new ArrayList<>(), null, false);
            loadToken++;
            setChannels(I18n.t("TV channels"), new ArrayList<>(),
                    I18n.t("Loading the channel list…\nThe first launch takes a little longer."));
        }
        runBg(() -> {
            String err = null;
            long started = SystemClock.elapsedRealtime();
            try {
                tv.load(getFilesDir(), force, msg -> postUi(() -> {
                    if (!radioMode && tvLoading) UiWrites.setIfChanged(emptyText, msg);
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
                // Radio's countries take the names the TV list gives them, also when radio's came first.
                List<Group> named = radioCountries.isEmpty() ? null : radio.cachedCountries();
                if (named != null) radioCountries = named;
                if (radioMode) return;
                if (inPlace) {
                    if (error == null) showListsAnew();
                    return;
                }
                buildTvGroups();
                if (error != null && tv.data() == null) {
                    loadToken++;
                    setChannels(I18n.t("TV channels"), new ArrayList<>(), I18n.t("Couldn't load the channel list.")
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
                    if (onSearchPage()) {
                        fillRecentSearches("");
                        // Search & browse opened before the countries came: its title names the chosen one now.
                        resultsTitle = radioResultsTitle(filterQuery(false));
                        updateTitle();
                    }
                }
            });
        });
    }

    private void setRadioGroups(List<Group> countries) {
        takeRadioCountries(countries);
        setGroups(Group.menu(true), "search", true);
    }

    private void takeRadioCountries(List<Group> countries) {
        radioCountries = countries;
        if (!statePrefs.contains("radioCountry") && leftOff != null && leftOff.optBoolean("radio")) {
            for (Group g : countries) if (g.id.equals(leftOff.optString("list"))) radioBrowse.country(g.id);
        }
        if (!countries.isEmpty() && radioBrowse.country() != null && radioCountry() == null) radioBrowse.country(null);
    }

    /** Refresh stations with the stations there: their countries come again, then the list on screen. */
    private void refreshRadioInPlace() {
        runBg(() -> {
            List<Group> found;
            try {
                found = radio.countries();
            } catch (Exception e) {
                Diagnostics.log("Radio countries failed: " + e);
                found = null;
            }
            final List<Group> fr = found;
            postUi(() -> {
                busy.done("radio");
                if (fr == null || fr.isEmpty()) toast(I18n.t("Couldn't update the stations"));
                else takeRadioCountries(fr);
                if (radioMode) showListsAnew();
            });
        });
    }

    private String deviceCountry() {
        String c = getResources().getConfiguration().getLocales().get(0).getCountry();
        return c == null ? "" : c.toUpperCase(Locale.US);
    }

    /**
     * The menu's entries have come: the highlight goes to them, unless it is on the TV / Radio switch, about to be
     * pressed. (While WorldTV starts, Android puts it on the switch by itself: there it does go to the menu.)
     */
    private void menuFilled() {
        boolean onSwitch = resumedLast && (modeTv.hasFocus() || modeRadio.hasFocus());
        if (!fullscreen && !onSwitch) focusLeft();
    }

    /** Replaces the left menu and opens the preferred entry. */
    private void setGroups(List<Group> list, String preferredId, boolean open) {
        if (list.isEmpty() && statsShowing() && leftList.hasFocus()) focusSwitch(); // the menu stays open over Stats
        groups = list;
        refitMenu();
        groupAdapter.notifyDataSetChanged();
        leftList.clearChoices();
        if (list.isEmpty()) return;
        if (!open) {
            menuFilled();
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
        menuFilled();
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

    /** Expands or collapses the search box on the Search & browse or pop-up icon row without redundant layouts. */
    private void setSearchExpanded(boolean pop, boolean expanded) {
        if (pop) {
            if (pickerSearchExpanded == expanded) return;
            pickerSearchExpanded = expanded;
        } else {
            if (browseSearchExpanded == expanded) return;
            browseSearchExpanded = expanded;
        }
        applySearchRowVisibility(pop);
    }

    /** Expands the inline search field on the icon row and puts focus in it. */
    private void focusInlineSearch(boolean pop) {
        setSearchExpanded(pop, true);
        filterBox(pop).requestFocus();
    }

    /** Shows the single compact icon row on Search & browse / Groups without redundant visibility writes. */
    private void applySearchRowVisibility(boolean pop) {
        LinearLayout row = pop ? splitPickerSearchRow : browseBar;
        EditText box = pop ? splitPickerSearch : searchBox;
        TextView chip = pop ? splitPickerSearchChip : searchChip;
        if (row == null || box == null || chip == null) return;
        boolean searching = onSearchTab(pop);
        boolean groups = pop ? splitPickerTab == TAB_GROUPS : onGroupPage();
        boolean expanded = pop ? pickerSearchExpanded : browseSearchExpanded;
        int rowVis = (searching || groups) ? View.VISIBLE : View.GONE;
        int boxVis = (searching && expanded) ? View.VISIBLE : View.GONE;
        int chipVis = (searching && !expanded) ? View.VISIBLE : View.GONE;
        if (row.getVisibility() != rowVis) row.setVisibility(rowVis);
        if (box.getVisibility() != boxVis) box.setVisibility(boxVis);
        if (chip.getVisibility() != chipVis) chip.setVisibility(chipVis);
        if (pop && splitPickerFilterRow != null) {
            setChipRowVisible(splitPickerFilterRow, groups || (searching && (splitPickerRadio || tv.data() != null)));
        }
        syncSearchChip(pop);
    }

    private void syncSearchChip(boolean pop) {
        TextView chip = pop ? splitPickerSearchChip : searchChip;
        EditText box = pop ? splitPickerSearch : searchBox;
        if (chip == null || box == null) return;
        boolean lit = !box.getText().toString().trim().isEmpty();
        if (chip.isSelected() != lit) chip.setSelected(lit);
    }

    private void openGroup(Group g) {
        if (g != currentGroup) {
            returnGroup = null;
            returnControl = null;
            browseSearchExpanded = false;
        }
        menuCursor = g;
        currentGroup = g;
        markMenu();
        // Hiding a focused view lets Android pick any focusable (often the 🔍 button), so hand focus over first.
        boolean filters = g.type == Group.SEARCH || g.type == Group.GROUPS;
        if (g.type != Group.SEARCH && (searchBox.hasFocus() || searchChip.hasFocus())
                || !filters && isInside(getCurrentFocus(), browseBar)) focusLeft();
        applySearchRowVisibility(false);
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
                showRecent();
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
     * Lists are always A to Z (owner, 2026-12-17), which holding ▲ or ▼ to jump by letter needs. Only groups and Recent
     * keep their own order, and Popular worldwide the directory's (most listened to first); My channels comes sorted (Customs).
     */
    private boolean sortableGroup() {
        return !userList() && !popularList();
    }

    private boolean recentList() {
        return currentGroup != null && currentGroup.type == Group.RECENT;
    }

    private void showRecent() {
        setChannels("🕘  " + I18n.t("Recent"), recents.list(radioMode, recentLimit()), nothingRecent(radioMode));
    }

    /**
     * What was played since Recent was opened goes to its top. Not while the highlight is in the list, so nothing moves
     * under it: on the way back from full screen, and when the menu opens.
     */
    private void refreshRecent() {
        if (!recentList()) return;
        List<Channel> now = recents.list(radioMode, recentLimit());
        boolean same = now.size() == shown.size();
        for (int i = 0; same && i < now.size(); i++) same = now.get(i).key().equals(shown.get(i).key());
        if (same) return;
        ListCursor at = new ListCursor(shownCountries, shown, channelList.getSelectedItemPosition());
        showRecent();
        channelList.setSelection(at.resolve(shownCountries, shown));
    }

    /** Radio's Popular worldwide: the directory's ranking, whatever the filters. */
    private boolean popularList() {
        return currentGroup != null && currentGroup.type == Group.POPULAR;
    }

    /** The list with another page of it, in the order shown; a new list, as a pane may be playing from the old one. */
    private List<Channel> withPage(List<Channel> list, List<Channel> page) {
        if (!sortableGroup()) {
            List<Channel> out = new ArrayList<>(list.size() + page.size());
            out.addAll(list);
            out.addAll(page);
            return out;
        }
        return withPageAToZ(list, page);
    }

    /** A to Z list with another page, in any order, merged in; a new list. */
    private static List<Channel> withPageAToZ(List<Channel> list, List<Channel> page) {
        List<Channel> add = new ArrayList<>(page);
        I18n.sortByName(add);
        return mergeSorted(list, add, I18n::compareNames);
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
        int row = playingIndex(shown);
        int next = row >= 0 ? row + shownCountries.size() : ListView.INVALID_POSITION;
        int prev = channelList.getCheckedItemPosition();
        if (prev != next) {
            if (next >= 0) channelList.setItemChecked(next, true);
            else if (prev >= 0) channelList.setItemChecked(prev, false);
        }
        return row;
    }

    private static final int ROW_PLAYING = 1, ROW_GROUP = 2, ROW_META = 4;

    /** Updates only the visible rows affected by a playback, group or stream-status change, without rebuilding the list. */
    private void refreshVisibleChannelRows(ListView list, List<Group> countries, List<Channel> channels,
                                           int fields, String onlyKey) {
        if (list == null) return;
        int first = list.getFirstVisiblePosition(), nc = countries.size();
        for (int i = 0, n = list.getChildCount(); i < n; i++) {
            int idx = first + i - nc;
            if (idx < 0 || idx >= channels.size()) continue;
            Object tag = list.getChildAt(i).getTag();
            if (!(tag instanceof ChannelHolder)) continue;
            Channel c = channels.get(idx);
            if (onlyKey != null && !onlyKey.equals(c.key())) continue;
            ChannelHolder h = (ChannelHolder) tag;
            if ((fields & ROW_PLAYING) != 0) UiWrites.setIfChanged(h.name, playingRow(c) ? "▶  " + c.name : c.name);
            if ((fields & ROW_GROUP) != 0) UiWrites.setIfChanged(h.star, channelGroups.contains(c.key()) ? "📁" : "");
            if ((fields & ROW_META) != 0) UiWrites.setIfChanged(h.meta, c.meta());
        }
    }

    /** Moves the ▶ prefix on visible Guide rows without notifying the adapter. */
    private void refreshVisibleGuidePlaying() {
        if (guideList == null) return;
        Channel now = current();
        int first = guideList.getFirstVisiblePosition();
        for (int i = 0, n = guideList.getChildCount(); i < n; i++) {
            int idx = first + i;
            if (idx < 0 || idx >= guideChannels.size()) continue;
            Object tag = guideList.getChildAt(i).getTag();
            if (!(tag instanceof GuideHolder)) continue;
            Channel c = guideChannels.get(idx);
            GuideHolder h = (GuideHolder) tag;
            UiWrites.setIfChanged(h.name, now != null && c.key().equals(now.key()) ? "▶  " + c.name : c.name);
        }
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

    /** The row of what plays in the active pane: the one with its stream, else exact/first match; or -1. */
    private int playingIndex(List<Channel> list) {
        Channel now = current();
        if (now == null || list == null) return -1;
        String key = now.key();
        int first = -1, exact = -1;
        for (int i = 0; i < list.size(); i++) {
            Channel c = list.get(i);
            if (!c.key().equals(key)) continue;
            if (first < 0) first = i;
            if (c.groupStream() >= 0 && playingRow(c)) return i;
            if (exact < 0 && (c == now || c.groupStream() < 0 && now.groupStream() < 0)) exact = i;
        }
        return exact >= 0 ? exact : first;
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
        loadPaged(token, radioResultsTitle(q), matchCountries(q), stations, q.isEmpty() ? I18n.t("No stations found.")
                : I18n.f("No stations match “%s”.", q));
    }

    /** Radio's Search & browse title, named like TV's: the search, the country, then the genre and broadcast language in use. */
    private String radioResultsTitle(String q) {
        Group country = radioCountry();
        String genre = radioBrowse.genre(), lang = broadcastLang();
        String filters = (genre != null ? Channel.KINDS + categoryLabel(genre) : "")
                + (lang.equals("any") ? "" : Channel.KINDS + broadcastLangName(lang));
        return !q.isEmpty() ? "🔍  “" + q + "”" + (country != null ? Channel.KINDS + country.label : "") + filters
                : (country != null ? country.label : "🌍  " + I18n.t("All countries")) + filters; // as TV's
    }

    // ------------------------------------------------------------------ search & browse (TV)

    /** The query, the chosen country and the chosen category all narrow the same list. */
    private void browseTv(String q) {
        TvRepository.Data d = tv.data();
        setChipRowVisible(browseCountryRow, d != null);
        if (d == null) {
            setChannels("🔎  " + I18n.t("Search & browse"), new ArrayList<>(), I18n.t("Loading…"));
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
        String lang = filterLang(pop);
        java.util.Set<String> playing = playingToExclude(pop);
        final String chosenCategory = category;
        // Every category is counted, so the category list can tell how many choosing each would show.
        forEachTvFiltered(d, country, null, q, lang, playing, c -> {
            countCategories(out, c);
            if (inCategory(c, chosenCategory)) out.channels.add(c);
        });
        String nq = norm(q);
        if (nq.isEmpty()) return out;
        // A search keeps to the filters in use: no other countries or categories offered once one is chosen (owner).
        for (Group g : country != null ? Collections.<Group>emptyList() : d.countries) {
            if (I18n.countryMatches(g.id, g.name(), nq)) {
                addCounted(out.rows, g, countTvFiltered(d, g.id, categoryFor(g.id, chosenCategory), "", lang, playing));
            }
        }
        for (Group g : chosenCategory != null ? Collections.<Group>emptyList() : d.categories) {
            if (norm(g.label).contains(nq) || g.id.contains(nq)) {
                addCounted(out.rows, g, countTvFiltered(d, country, g.id, "", lang, playing));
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

    private java.util.Set<String> playingToExclude(boolean pop) {
        return pop && splitPickerAdding ? channelsOnScreen() : null;
    }

    /** Counts matching TV channels without allocating temporary channel lists. */
    private int countTvFiltered(TvRepository.Data d, String country, String category,
                                String q, String lang, java.util.Set<String> playing) {
        int[] count = {0};
        forEachTvFiltered(d, country, category, q, lang, playing, c -> count[0]++);
        return count[0];
    }

    /**
     * The TV channels that filters let through, for every list, count and filter choice alike, given to
     * {@code action} without a list in between: hidden ones left out, then the country (null: any), category
     * (null: any; "": none), search and broadcast language ("any"). The add-a-stream pop-up leaves out what can't
     * be added ({@code playing}). The channel playing always stays.
     */
    private void forEachTvFiltered(TvRepository.Data d, String country, String category,
                                   String q, String lang, java.util.Set<String> playing,
                                   java.util.function.Consumer<Channel> action) {
        String nq = norm(q);
        boolean hideGeo = on("hideGeo", false);
        boolean hideFailed = on("hideFailed", false);
        boolean language = !"any".equals(lang);
        Channel keep = current();
        List<Channel> source = d.pickerSource(country, category == null || category.isEmpty() ? null : category);
        for (Channel c : source) {
            if (!passesFilters(c, hideGeo, hideFailed, language, lang, keep)) continue;
            if (country != null && !country.equals(c.country)) continue;
            if (!inCategory(c, category)) continue;
            if (!nq.isEmpty() && !c.searchName().contains(nq)) continue;
            if (playing == null || canAddStream(c, playing)) action.accept(c);
        }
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
     * The search box of Search & browse, or of the Change channel pop-up: they look and work alike. Moving onto it
     * doesn't open the keyboard; OK does.
     */
    /**
     * The one row of 🔍, its search box (folded) and the filter chips beside them, on Search & browse and in the
     * pop-up alike. @return the column the chip rows go in
     */
    private LinearLayout searchRow(boolean pop, int boxWidthDp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(42));
        TextView chip = searchIconChip(row, pop);
        EditText box = searchField(pop);
        box.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(boxWidthDp), WRAP);
        blp.rightMargin = dp(8);
        row.addView(box, blp);
        LinearLayout chips = vbox();
        row.addView(chips, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (pop) {
            splitPickerSearchRow = row;
            splitPickerSearchChip = chip;
            splitPickerSearch = box;
        } else {
            browseBar = row;
            searchChip = chip;
            searchBox = box;
        }
        return chips;
    }

    private EditText searchField(boolean pop) {
        EditText box = formField(I18n.t("Type a name…"), false);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        box.setPadding(dp(12), dp(6), dp(12), dp(6));
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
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
        hs.setPadding(0, dp(1), 0, dp(1)); // the chips' own margins hold the rest of the room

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

    /** Compact 🔍 pill on the filter row: highlighting it expands the search field beside the filter icons. */
    private TextView searchIconChip(LinearLayout parent, boolean pop) {
        TextView b = browseChip(parent, "search", "🔍", false, () -> {
            if (pop) focusPickerSearch();
            else focusSearchBox();
        });
        liftable.remove(b); // highlighting expands the search field immediately instead of lifting the icon
        b.setContentDescription("🔍  " + I18n.t("Search & browse"));
        b.setVisibility(View.GONE);
        return b;
    }

    /** Whether Search & browse is the page open. */
    private boolean onSearchPage() {
        return currentGroup != null && currentGroup.type == Group.SEARCH;
    }

    /** Whether the search and its filters show: Search & browse, or the pop-up's Search tab. */
    private boolean onSearchTab(boolean pop) {
        return pop ? splitPickerTab == TAB_BROWSE : onSearchPage();
    }

    /** The first filter chip beside the search box, where ▶ from the box's end goes; null when none shows. */
    private View firstFilterChip(boolean pop) {
        LinearLayout row = pop ? splitPickerFilterRow : activeBrowseFilterRow();
        return row != null && ((View) row.getParent()).getVisibility() == View.VISIBLE && row.getChildCount() > 0 ? row.getChildAt(0) : null;
    }

    private LinearLayout activeBrowseFilterRow() {
        for (LinearLayout row : new LinearLayout[]{browseCountryRow, recentSearchRow}) {
            if (((View) row.getParent()).getVisibility() == View.VISIBLE && row.getChildCount() > 0) return row;
        }
        return null;
    }

    /** Where ↑ from the results lands: the lit filter chip, else the search box (expanded on Search & browse) or first group chip. */
    private View filterBarTarget(boolean pop, View otherwise) {
        LinearLayout row = pop ? splitPickerFilterRow : activeBrowseFilterRow();
        View chip = row != null ? selectedChip(row) : null;
        if (chip != null) return chip;
        boolean searching = onSearchTab(pop);
        if (searching) {
            setSearchExpanded(pop, true);
            return filterBox(pop);
        }
        if (row != null && ((View) row.getParent()).getVisibility() == View.VISIBLE && row.getChildCount() > 0) {
            return row.getChildAt(0);
        }
        return otherwise;
    }

    private View browseFilterTarget() {
        return filterBarTarget(false, searchBox);
    }

    /** The chips that show their name only while they have the highlight (iconChip). */
    private final java.util.Set<View> iconChips = Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** A chip showing only its icon (the label's part before its first space); with the highlight, its whole label. */
    private TextView iconChip(LinearLayout row, String tag, String label, boolean selected, Runnable onClick) {
        TextView b = browseChip(row, tag, iconOf(label), selected, onClick);
        b.setContentDescription(label);
        iconChips.add(b);
        return b;
    }

    private static String iconOf(String label) {
        return label.substring(0, label.indexOf(' '));
    }

    /** Shows a chip's or tab's whole name (its description), or only the icon in front of it. */
    private static void showName(View chip, boolean whole) {
        String name = chip.getContentDescription().toString();
        UiWrites.setIfChanged((TextView) chip, whole ? name : iconOf(name));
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
        row.addView(b, liftRoom(new LinearLayout.LayoutParams(WRAP, WRAP))); // 8 dp apart
        return b;
    }

    /** Rebuilds a chip row, keeping focus on the chip with the same tag. */
    private void rebuildChips(LinearLayout row, Runnable fill) {
        View f = getCurrentFocus();
        Object focusedTag = f != null && f.getParent() == row ? f.getTag() : null;
        boolean hadFocus = f != null && f.getParent() == row;
        row.setTag(null); // whatever filterChips() knew of the chips goes with them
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
        focusInlineSearch(row == splitPickerFilterRow);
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
                lang, chip -> showBroadcastLanguages(chip, true, pop), set ? () -> clearSearch(pop, row) : null, pop,
                pop ? this::playRandomFromPicker : this::playRandomHere);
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
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
        else focusInlineSearch(pop);
        row.post(() -> ((View) row.getParent()).scrollTo(0, 0));
    }

    private void addRecentSearchesChip(LinearLayout row, boolean pop) {
        if (recentSearches(pop).isEmpty()) return;
        final TextView[] chip = {null};
        chip[0] = iconChip(row, "recent", "🕘  " + I18n.t("Recent searches") + "  ▾", false,
                () -> showRecentSearches(chip[0], pop));
    }

    /** The country drop-down: All countries, then every country with its channel count. */
    private void showBrowseCountries(View chip, boolean pop) {
        TvRepository.Data d = tv.data();
        if (d == null) return;
        String now = filterCountry(pop);
        List<String[]> items = countedCountries(each -> forEachTvFiltered(d, null, filterCategory(pop), filterQuery(pop),
                filterLang(pop), playingToExclude(pop), each), now);
        showFilterPicker("🌍  " + I18n.t("Country"), items, 1, now == null ? "*" : now, val -> {
            String code = val.equals("*") ? null : val;
            if (pop) choosePickerCountry(code, false);
            else chooseBrowseCountry(code, false);
        }, chip);
    }

    /** Hands each channel a list's filters let through to {@code each}: Search & browse's, the pop-up's or the Guide's. */
    private interface Channels {
        void forEach(java.util.function.Consumer<Channel> each);
    }

    /** The country choices with how many of {@code channels} each has (Search & browse, the pop-up and the Guide). */
    private List<String[]> countedCountries(Channels channels, String now) {
        Map<String, Integer> counts = new HashMap<>();
        int[] total = {0};
        channels.forEach(c -> {
            counts.merge(c.country, 1, Integer::sum);
            total[0]++;
        });
        return countryItems(tv.data(), counts, total[0], now);
    }

    /** Channels per lowercase language code among {@code channels}; {@code total} gets how many there are. */
    private static Map<String, Integer> languageCounts(Channels channels, int[] total) {
        Map<String, Integer> counts = new HashMap<>();
        channels.forEach(c -> {
            total[0]++;
            for (String l : c.languages) if (l != null && !l.isEmpty()) counts.merge(l.toLowerCase(Locale.ROOT), 1, Integer::sum);
        });
        return counts;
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
        Collections.sort(ids, (a, b) -> I18n.compare(categoryLabel(a, false), categoryLabel(b, false))); // "Other" under O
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
        setBrowseCountry(code);
        openBrowse(fromList);
    }

    /** Search & browse's country, keeping its category if the country has any of it. */
    private void setBrowseCountry(String code) {
        browseCountry = code;
        browseCategory = categoryFor(code, browseCategory);
        saveBrowse();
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
        if (!show && recentSearchRow.findFocus() != null) focusInlineSearch(false);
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
                lang, chip -> showBroadcastLanguages(chip, false, pop), set ? () -> clearSearch(pop, row) : null, pop,
                pop ? this::playRandomFromPicker : this::playRandomHere);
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
        int[] counts = counted ? new int[RADIO_GENRES.length] : null;
        int total = 0;
        if (counted) {
            RadioBrowse.Query withoutGenre = query.withGenre(null);
            boolean hideFailed = on("hideFailed", false);
            boolean language = !"any".equals(query.language);
            Channel keep = current();
            for (Channel c : base.stations.values()) {
                if (!withoutGenre.matches(c)) continue;
                if (!passesFilters(c, false, hideFailed, language, query.language, keep)) continue;
                RadioGenres.countInto(counts, c);
                total++;
            }
        }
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
                + (counted ? Channel.KINDS + total : ""), ""});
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
        else if (onSearchPage()) browseTv(q);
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
        return onGroupPage() || recentList() || currentGroup != null && currentGroup.type == Group.CUSTOM;
    }

    private List<Channel> filterDisplayChannels(List<Channel> list) {
        if (list == null) return null;
        if (userList()) return list;
        return filterChannels(list, radioMode, popularList() ? "any" : broadcastLang(), current()); // worldwide: every language
    }

    /** Single predicate for visibility filters, shared by list filtering and zero-allocation counting. */
    private boolean passesFilters(Channel c, boolean hideGeo, boolean hideFailed, boolean language, String bLang, Channel keep) {
        if (hideGeo && c.allGeoBlocked()) return false;
        return c == keep || (!language || c.hasLanguage(bLang)) && (!hideFailed || !stats.recentlyFailed(c));
    }

    /** Leaves out what Settings hides and other languages; keep is shown whatever the settings say. */
    private List<Channel> filterChannels(List<Channel> list, boolean radioList, String bLang, Channel keep) {
        boolean hideGeo = !radioList && on("hideGeo", false);
        boolean hideFailed = on("hideFailed", false);
        boolean language = !"any".equals(bLang);
        if (!hideGeo && !hideFailed && !language) return list;
        List<Channel> matching = new ArrayList<>();
        for (Channel c : list) {
            if (passesFilters(c, hideGeo, hideFailed, language, bLang, keep)) matching.add(c);
        }
        return matching;
    }

    private void setResults(String title, List<Group> countries, List<Channel> list, String emptyMessage) {
        list = filterDisplayChannels(list);
        if (list != null && sortableGroup()) {
            list = new ArrayList<>(list); // never reorder the repository's own list
            I18n.sortByName(list);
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
        UiWrites.setIfChanged(emptyText, emptyMessage);
        boolean emptyHadFocus = emptyText.hasFocus(); // read first: the list hides it as soon as it hears of the rows
        channelAdapter.notifyDataSetChanged();
        applySearchRowVisibility(false);
        int idx = checkPlayingRow();
        if (idx >= 0) {
            channelList.setSelection(idx + nc);
        } else {
            channelList.setSelection(0);
        }
        updateHints(getCurrentFocus());
        if ((focusChannelsWhenLoaded || emptyHadFocus) && channelAdapter.getCount() > 0 && !fullscreen && !anyOverlayShowing()) {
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
        UiWrites.setIfChanged(middleTitle, resultsTitle);
        UiWrites.setIfChanged(middleCount, count);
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
                            // The title as it is now: the countries may have come since, naming the chosen one.
                            setResults(resultsTitle, countries, page, emptyMessage);
                            loadingMore = true;
                            updateTitle();
                            randomOnceLoaded(token);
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
                    randomOnceLoaded(token); // says nothing was found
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
        if (!browse) return languageItems(null, 0, false, value);
        TvRepository.Data d = tv.data();
        if (d == null) return languageItems(Collections.emptyMap(), 0, true, value);
        // Every language is counted: the one chosen is what this list changes.
        int[] total = {0};
        Map<String, Integer> counts = languageCounts(each -> forEachTvFiltered(d, filterCountry(pop), filterCategory(pop),
                filterBox(pop).getText().toString().trim(), "any", playingToExclude(pop), each), total);
        return languageItems(counts, total[0], true, value);
    }

    /** @param counts channels per lowercase ISO code when {@code browse} is true; null for all languages without counts */
    private List<String[]> languageItems(Map<String, Integer> counts, int total, boolean browse, String value) {
        java.util.Set<String> codes = new java.util.HashSet<>(browse && counts != null ? counts.keySet() : Collections.emptySet());
        if (!browse) codes.addAll(Arrays.asList(BROADCAST_LANG_CODES));
        String resolved = resolveBroadcastLang(value);
        if (!resolved.equals("any")) codes.add(resolved);
        List<String[]> langs = new ArrayList<>();
        for (String code : codes) {
            String name = broadcastLangName(code);
            Integer n = counts != null ? counts.get(code) : null;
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
        else if (onSearchPage()) focusInlineSearch(false); else focusLeft();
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
        setSearchExpanded(false, true);
        // A new search starts empty (TV keyboards ignore a selection, so typing appended to the old one);
        // the previous one stays a press away in Recent searches.
        String old = searchBox.getText().toString().trim();
        if (!old.isEmpty() && onSearchPage()) {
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
        if (radioMode) tvRefreshPending = true;
        else clearRadio(null); // in Radio, refresh() does
        refresh();
    }

    /**
     * Forgets the radio lists, in memory and on disk, away from the UI thread (it lists and deletes files); then runs
     * {@code then} on the UI thread, when not null.
     */
    private void clearRadio(Runnable then) {
        runBg(() -> {
            radio.clear();
            if (then != null) postUi(then);
        });
    }

    private void refresh() {
        if (radioMode) {
            busy.start("radio", I18n.t("Updating the stations…"));
            // As in TV: with the stations there, the menu and the list stay as they are until the new ones come.
            boolean inPlace = !radioCountries.isEmpty() && !groups.isEmpty();
            clearRadio(() -> {
                if (!radioMode) busy.done("radio"); // TV again meanwhile: the stations load when Radio opens
                else if (inPlace) refreshRadioInPlace();
                else buildRadioGroups();
            });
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
            if (leftOff != null) reopenPanes(leftOff); // multi-view, in full screen or the preview
        } catch (Exception ignored) {
        }
    }

    private boolean startsWhereLeft() {
        String mode = setting("startMode", "left");
        return !mode.equals("tv") && !mode.equals("radio"); // "last" of older versions too
    }

    /** What was on screen when WorldTV was left, while it starts again; null otherwise. */
    private JSONObject leftOff;
    private LeftOff lastSaved;

    /** Notes the open list, full screen and the panes, for Start in → Where you left off. The channel and mode are kept anyway. */
    private void saveLeftOff() {
        if (currentGroup == null || !resumedLast) return; // still starting: there is nothing new to note
        String search = currentGroup.type == Group.SEARCH ? searchBox.getText().toString().trim() : null;
        String selected = null;
        if (channelList.hasFocus()) {
            int row = channelList.getSelectedItemPosition() - shownCountries.size();
            selected = row >= 0 && row < shown.size() ? ChannelGroups.entryKey(shown.get(row)) : "";
        }
        List<Channel> others = multiView() ? new ArrayList<>(splitCount - 1) : Collections.emptyList();
        for (int i = 1; i < splitCount; i++) others.add(panes[i].channel);
        LeftOff snapshot = new LeftOff(currentGroup.id, radioMode, fullscreen, guideShowing() || guideReturn,
                current() != null, search, selected, others, multiView() ? splitActive : 0,
                multiView() ? multiLayout.largeSlot() : -1);
        try {
            snapshot.save(statePrefs, lastSaved);
            lastSaved = snapshot;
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
    /** Every channel with a guide, before the filters (keyed by {@link Channel#key()} for O(1) incremental updates). */
    private final java.util.LinkedHashMap<String, Channel> guideAll = new java.util.LinkedHashMap<>();
    /** Snapshot of what {@link #guideAll} was built from, so program arrivals can update it incrementally. */
    private List<Channel> guideBuiltFrom;
    private Object guideBuiltIndex;
    private int guideBuiltScheduleReset = -1;
    private boolean guideBuiltHideFailed;
    private final int[] guideNextFileCursor = {0};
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
        if (guideShowing() && !stopped) onGuideDataArrived();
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
            java.util.Set<String> checkedFiles = new java.util.HashSet<>();
            for (Guide.Ref ref : guideRefs.values()) {
                if (!guide.confirmed(ref, now)
                        || checkedFiles.add(ref.file) && guide.fileNeedsCheck(ref.file, now)) {
                    expired = true;
                    break;
                }
            }
            if (expired) fillGuide();
            else refreshGuide();
            ui.postDelayed(this, GUIDE_TICK_MS);
        }
    };
    private static final long GUIDE_TICK_MS = 30_000;

    /** The Guide was just filled: its time moves on from the next tick. */
    private void scheduleGuideTick() {
        ui.removeCallbacks(guideTick);
        ui.postDelayed(guideTick, GUIDE_TICK_MS);
    }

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
            UiWrites.setIfChanged(h.name, now != null && c.key().equals(now.key()) ? "▶  " + c.name : c.name);
            UiWrites.setIfChanged(h.meta, c.meta());
            images.load(c.logo, h.logo, ImageLoader.TILE_PX, kindIcon(c.radio));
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

    /** A Guide row: five whole rows fit under the preview. */
    static final int GUIDE_ROW = 42;

    /** Dates and times written as in the menu language. @param parts which ones, such as "EEEdMMM" */
    private static java.text.DateFormat menuFormat(String parts) {
        return new java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(I18n.locale(), parts), I18n.locale());
    }

    private void buildGuide() {
        // 12 or 24 hours as the TV is set, but AM / PM in the menu language.
        guideClock = menuFormat(android.text.format.DateFormat.is24HourFormat(this) ? "Hm" : "hm");
        guideDate = menuFormat("EEEdMMM");
        guidePage = vbox();
        guidePage.setPadding(dp(40), dp(PREVIEW_TOP), dp(PREVIEW_RIGHT), dp(14));
        guidePage.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        LinearLayout info = vbox();
        TextView title = text(TITLE_SP, TEXT, true);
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
        guideProgram = marquee(text(HEADING_SP, TEXT, true), true);
        guideProgram.setPadding(0, dp(5), 0, dp(2));
        info.addView(guideProgram);
        guideWhen = marquee(text(HINT_SP, MUTED, false), true);
        info.addView(guideWhen);
        // The description has the rest of the preview's height: whole, over as many lines as fit, not scrolling (owner).
        guideDescription = text(HINT_SP, TEXT, false);
        guideDescription.setPadding(0, dp(3), 0, 0);
        guideDescription.setEllipsize(TextUtils.TruncateAt.END);
        guideDescription.setIncludeFontPadding(false);
        guideDescription.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) v.post(this::fitGuideDescription);
        });
        info.addView(guideDescription, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, MATCH, 1);
        ilp.rightMargin = dp(24);
        top.addView(info, ilp);
        guideSlot = new View(this);
        top.addView(guideSlot, new LinearLayout.LayoutParams(dp(PREVIEW_W), dp(PREVIEW_H))); // the browse screen's size
        guideSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (guideShowing() && !fullscreen) v.post(this::layoutPlayer);
        });
        guidePage.addView(top, new LinearLayout.LayoutParams(MATCH, dp(PREVIEW_H)));

        LinearLayout times = new LinearLayout(this);
        times.setGravity(Gravity.CENTER_VERTICAL);
        guideDay = text(HINT_SP, MUTED, true);
        times.addView(guideDay, new LinearLayout.LayoutParams(dp(GUIDE_NAMES + 6), WRAP));
        guideTimes = new GuideTimeline(this, true, guideClock);
        times.addView(guideTimes, new LinearLayout.LayoutParams(0, dp(22), 1));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tlp.topMargin = dp(6);
        tlp.bottomMargin = dp(2);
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
        guideEmpty = text(ROW_SP, MUTED, false);
        guideEmpty.setGravity(Gravity.CENTER);
        rows.addView(guideEmpty, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        guideList.setEmptyView(guideEmpty);
        guidePage.addView(rows, new LinearLayout.LayoutParams(MATCH, 0, 1));

        guideKeys = text(HINT_SP, MUTED, false);
        guideKeys.setLineSpacing(dp(4), 1f);
        showGuideKeys(null);
        guideKeys.setPadding(0, dp(4), 0, 0);
        guidePage.addView(guideKeys);
        // In the Guide the hints fill the bottom: the pop-up goes right above them.
        guideKeys.addOnLayoutChangeListener((v, l, t, rt, b, ol, ot, or, ob) -> {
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
        h.meta = marquee(text(SUB_SP, MUTED, false), false);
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

    /** Above the Guide's keys while it is open. Guides being downloaded aren't announced: the Guide's own rows say so. */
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
        placeBusyNote();
        coverBrowse(); // this page is see-through, for the picture in its corner: not over the browse screen
        if (guide.hasIndex()) guide.loadIndex(() -> postUi(() -> {
            if (guideShowing() && !stopped) fillGuide();
        }), e -> { });
        if (!same) guideChannels = new ArrayList<>(); // the highlight starts on what's playing
        fillGuide();
        layoutPlayer();
        scheduleGuideTick();
    }

    private void hideGuide() {
        ui.removeCallbacks(guideTick);
        ui.removeCallbacks(guideFill);
        guideFills.cancel();
        guidePage.setVisibility(View.GONE);
        // Showing it again builds these anew: thousands of channels need not stay meanwhile.
        guideRefs.clear();
        guide.forgetChannels();
        guideAll.clear();
        guideBuiltFrom = null;
        guideBuiltIndex = null;
        guideBuiltScheduleReset = -1;
        guideNextFileCursor[0] = 0;
        guideChannels = new ArrayList<>(); // not emptied: a pane may be playing from it
        guideAdapter.notifyDataSetChanged();
        placeBusyNote();
        coverBrowse();
        layoutPlayer();
        checkPlayingRow();
        refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_PLAYING | ROW_GROUP | ROW_META, null);
        focusLeft();
    }

    /** Chosen stream/ref for one Guide channel and the first unchecked ref encountered while evaluating it. */
    private static final class GuidePick {
        final int stream;
        final Guide.Ref ref, nextCheck;

        GuidePick(int stream, Guide.Ref ref, Guide.Ref nextCheck) {
            this.stream = stream;
            this.ref = ref;
            this.nextCheck = nextCheck;
        }
    }

    /**
     * Picks one stream/guide ref for a channel: its first stream with a confirmed guide that didn't fail last time.
     * Shared by full {@link #fillGuide()} and incremental {@link #onGuideDataArrived()}.
     */
    private GuidePick pickGuideRow(Channel c, long now, boolean hideFailed, Channel playing) {
        List<Guide.Ref> refs = guide.refs(c.id);
        int stream = -1;
        Guide.Ref streamRef = null, next = null;
        for (int i = 0; i < c.sources.size(); i++) {
            boolean failing = stats.oneOfSeveralFailing(c, i);
            if (failing && (streamRef != null || hideFailed && !(playing != null && c.key().equals(playing.key())))) continue;
            String feed = c.sources.get(i).feed;
            String want = feed != null ? feed : "";
            Guide.Ref ref = null;
            for (Guide.Ref r : refs) {
                if (!r.feed.equals(want)) continue;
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
        return new GuidePick(stream, streamRef, next);
    }

    private static boolean sameGuideStream(Channel row, Channel base, int stream) {
        if (base.sources.size() <= 1) return row == base;
        return row.groupStreamUrl() != null && row.groupStreamUrl().equals(base.sources.get(stream).url);
    }

    /**
     * Scans forward from {@code cursor[0]} for the next unchecked guide file needed by any channel.
     * Returns a higher-priority needed file without advancing past {@code file}, so fallback files are never skipped.
     */
    static String nextGuideFile(Guide guide, List<Channel> all, int[] cursor,
                                java.util.function.Function<Channel, Guide.Ref> nextCheckOf, long now) {
        List<String> files = guide.filesFor(all);
        while (cursor[0] < files.size()) {
            String file = files.get(cursor[0]);
            if (guide.fileNeedsCheck(file, now)) {
                for (Channel c : guide.channelsInFile(all, file)) {
                    Guide.Ref needed = nextCheckOf.apply(c);
                    if (needed != null) return needed.file;
                }
            }
            cursor[0]++;
        }
        return null;
    }

    private String guideEmptyMessage() {
        return I18n.t(checkingGuides ? "Loading the guide…" : guideFiltered() ? "No channels match these filters" : "No channels with a guide right now.");
    }

    private boolean matchesGuide(Channel c, boolean hideGeo, boolean hideFailed, boolean language, String lang,
                                 String country, String category) {
        if (!passesFilters(c, hideGeo, hideFailed, language, lang, null)) return false;
        return (country == null || country.equals(c.country)) && inCategory(c, category);
    }

    /** Verify one file at a time. Rows and all three filters share the confirmed set. */
    private void fillGuide() {
        TvRepository.Data d = tv.data();
        if (d == null || !guide.hasIndex()) UiWrites.setIfChanged(guideEmpty, I18n.t("Loading the guide…")); // else listGuide() says
        if (d == null) return; // filled when the channel list is ready
        if (!guide.hasIndex()) {
            guide.loadIndex(() -> postUi(() -> {
                if (guideShowing()) fillGuide();
            }), e -> postUi(() -> {
                Diagnostics.log("The guide index couldn't be loaded: " + e);
                UiWrites.setIfChanged(guideEmpty, I18n.t("Couldn't load this list.\nCheck the internet connection and try again."));
            }));
            return;
        }
        long now = System.currentTimeMillis();
        Guide.Ref next = null;
        guideRefs.clear();
        guideAll.clear();
        guide.clearArrivedFiles();
        boolean hideFailed = on("hideFailed", false);
        Channel playing = current();
        guideFillCount++;
        guideFilledChanges = stats.hiddenChanges();
        guideFilledPlaying = playing;
        guideBuiltFrom = d.all;
        guideBuiltIndex = guide.indexToken();
        guideBuiltScheduleReset = guide.scheduleReset();
        guideBuiltHideFailed = hideFailed;
        guideNextFileCursor[0] = 0;
        for (Channel c : guide.withGuides(d.all)) {
            GuidePick pick = pickGuideRow(c, now, hideFailed, playing);
            if (next == null && pick.nextCheck != null) next = pick.nextCheck;
            if (pick.ref == null) continue;
            Channel row = c.sources.size() > 1 ? c.withStream(c.sources.get(pick.stream).url) : c;
            guideRefs.put(row, pick.ref);
            guideAll.put(c.key(), row);
        }
        checkingGuides = next != null;
        if (checkingGuides && guideShowing() && !stopped) guide.programs(next, guideLoaded);
        listGuide();
        if (guidePicker != null) updateGuidePicker();
    }

    /**
     * Processes arriving guide files incrementally instead of rebuilding {@link #guideAll} from scratch.
     * Falls back to {@link #fillGuide()} if the catalog, index, reset generation or hide-failed inputs changed.
     */
    private void onGuideDataArrived() {
        TvRepository.Data d = tv.data();
        boolean hideFailed = on("hideFailed", false);
        if (d == null || !guide.hasIndex()
                || guideBuiltFrom != d.all
                || guideBuiltIndex != guide.indexToken()
                || guideBuiltScheduleReset != guide.scheduleReset()
                || guideBuiltHideFailed != hideFailed
                || guideNeedsFill()) {
            fillGuide();
            return;
        }
        java.util.Set<String> arrived = guide.drainArrivedFiles();
        if (arrived.isEmpty()) return;
        long now = System.currentTimeMillis();
        Channel playing = current();
        boolean hideGeo = on("hideGeo", false);
        String lang = broadcastLang();
        boolean language = !"any".equals(lang);
        java.util.LinkedHashSet<Channel> affected = new java.util.LinkedHashSet<>();
        for (String file : arrived) affected.addAll(guide.channelsInFile(d.all, file));
        boolean rowsChanged = false, visibleFilterAffected = false;
        for (Channel c : affected) {
            GuidePick pick = pickGuideRow(c, now, hideFailed, playing);
            Channel existing = guideAll.get(c.key());
            if (pick.ref == null) {
                if (existing != null) {
                    guideAll.remove(c.key());
                    guideRefs.remove(existing);
                    rowsChanged = true;
                    if (matchesGuide(existing, hideGeo, hideFailed, language, lang, guideCountry, guideCategory)) {
                        visibleFilterAffected = true;
                    }
                }
                continue;
            }
            if (existing != null && sameGuideStream(existing, c, pick.stream)) {
                if (guideRefs.get(existing) != pick.ref) {
                    guideRefs.put(existing, pick.ref);
                    rowsChanged = true;
                    if (matchesGuide(existing, hideGeo, hideFailed, language, lang, guideCountry, guideCategory)) {
                        visibleFilterAffected = true;
                    }
                }
                continue;
            }
            Channel row = c.sources.size() > 1 ? c.withStream(c.sources.get(pick.stream).url) : c;
            if (existing != null) guideRefs.remove(existing);
            guideAll.put(c.key(), row);
            guideRefs.put(row, pick.ref);
            rowsChanged = true;
            if (matchesGuide(row, hideGeo, hideFailed, language, lang, guideCountry, guideCategory)
                    || existing != null && matchesGuide(existing, hideGeo, hideFailed, language, lang, guideCountry, guideCategory)) {
                visibleFilterAffected = true;
            }
        }
        boolean wasChecking = checkingGuides;
        String nextFile = nextGuideFile(guide, d.all, guideNextFileCursor,
                ch -> pickGuideRow(ch, now, hideFailed, playing).nextCheck, now);
        checkingGuides = nextFile != null;
        if (checkingGuides && guideShowing() && !stopped) guide.requestFile(nextFile, guideLoaded);
        if (visibleFilterAffected) {
            listGuide();
        } else {
            if (wasChecking != checkingGuides) UiWrites.setIfChanged(guideEmpty, guideEmptyMessage());
            boolean visibleTimelineArrived = false;
            for (int i = 0, n = guideList.getChildCount(); i < n; i++) {
                Object tag = guideList.getChildAt(i).getTag();
                if (tag instanceof GuideHolder) {
                    Guide.Ref ref = ((GuideHolder) tag).ref;
                    if (ref != null && arrived.contains(ref.file)) {
                        visibleTimelineArrived = true;
                        break;
                    }
                }
            }
            if (visibleTimelineArrived) refreshGuide();
        }
        if (rowsChanged && guidePicker != null) updateGuidePicker();
    }

    private boolean guideFiltered() {
        return guideCountry != null || guideCategory != null || !broadcastLang().equals("any");
    }

    /** Streams Guide channels matching country/category/language without allocating temporary filtered lists. */
    private void forEachGuideMatching(String country, String category, String lang, java.util.function.Consumer<Channel> action) {
        boolean hideGeo = on("hideGeo", false);
        boolean hideFailed = on("hideFailed", false);
        boolean language = !"any".equals(lang);
        for (Channel c : guideAll.values()) {
            if (matchesGuide(c, hideGeo, hideFailed, language, lang, country, category)) action.accept(c);
        }
    }

    /** The Guide's channels in a country and category (null = all), with the other filters as given. */
    private List<Channel> guideMatching(String country, String category, String lang) {
        List<Channel> out = new ArrayList<>();
        forEachGuideMatching(country, category, lang, out::add);
        return out;
    }

    /**
     * Finds where the Guide's highlight should land in {@code list}: the same channel, or the next channel from
     * {@code before} that is still listed (or what's playing when {@code before} was empty). Avoids O(N^2) scans.
     */
    static int preserveGuideSelection(List<Channel> before, int row, List<Channel> list, Channel playing) {
        if (list == null || list.isEmpty()) return -1;
        if (before == null || before.isEmpty()) return indexOf(list, playing);
        int start = Math.max(0, row);
        if (start >= before.size()) return -1;
        String wanted = before.get(start).key();
        if (start < list.size() && list.get(start).key().equals(wanted)) return start;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).key().equals(wanted)) return i;
        }
        if (start + 1 >= before.size()) return -1;
        Map<String, Integer> positions = new HashMap<>(list.size() * 2);
        for (int i = 0; i < list.size(); i++) positions.putIfAbsent(list.get(i).key(), i);
        for (int i = start + 1; i < before.size(); i++) {
            Integer found = positions.get(before.get(i).key());
            if (found != null) return found;
        }
        return -1;
    }

    /** Lists what the filters leave. The highlight stays on its channel, or the next one that is still listed. */
    private void listGuide() {
        List<Channel> list = guideMatching(guideCountry, guideCategory, broadcastLang()), before = guideChannels;
        I18n.sortByName(list);
        int row = guideList.getSelectedItemPosition();
        View line = guideList.getSelectedView();
        int top = line != null ? line.getTop() : 0;
        int at = preserveGuideSelection(before, row, list, current());
        if (at <= 0) top = 0;
        else if (before.isEmpty() || top < guideRowStep()) top = guideRowStep(); // with the one before in view
        guideChannels = list;
        UiWrites.setIfChanged(guideEmpty, guideEmptyMessage());
        guideAdapter.notifyDataSetChanged();
        guideList.setSelectionFromTop(Math.max(0, at), top);
        fillGuideFilters();
        if (!anyOverlayOverGuide() && (guideToList || !isInside(getCurrentFocus(), guideFilters))) {
            if (list.isEmpty()) focusGuideFilters(); // an empty list can't have the highlight
            else guideList.requestFocus();
        }
        if (!list.isEmpty()) guideToList = false;
        View f = getCurrentFocus();
        if (isInside(f, guidePage)) showGuideKeys(f); // with rows to go to, or none
        refreshGuide();
    }

    private void applyGuideAhead() {
        try {
            guide.ahead(Integer.parseInt(setting("guideHours", String.valueOf(Guide.DEFAULT_AHEAD_HOURS))));
        } catch (NumberFormatException ignored) { // a damaged backup
        }
        if (guideShowing()) fillGuide();
    }

    private void fillGuideFilters() {
        TvRepository.Data d = tv.data();
        String lang = broadcastLang();
        String country = guideCountry == null || d == null ? null : browseCountryLabel(d, guideCountry);
        String category = guideCategory == null ? null : categoryLabel(guideCategory);
        // Built again only when what they show changes (filterChips), not each time a file arrives.
        filterChips(guideFilters, country, guideCountry != null,
                this::showGuideCountries, category, this::showGuideCategories,
                lang, this::showGuideLanguages, !guideFiltered() ? null : () -> {
                    setGuideFilters(null, null);
                    setBroadcastLanguage("any"); // lists the Guide again
                }, null, null);
    }

    private void setGuideFilters(String country, String category) {
        guideCountry = country;
        guideCategory = category;
        statePrefs.edit().putString("guideCountry", country).putString("guideCategory", category).apply();
    }

    /** Keep focus on the same choice as new schedules add countries, categories or languages; skip if unchanged. */
    private void updateGuidePicker() {
        List<String[]> items = guidePicker.get();
        if (samePickerItems(listPickerItems, items)) return;
        int pos = listPickerList.getSelectedItemPosition();
        String key = pos >= 0 && pos < listPickerItems.size() ? listPickerItems.get(pos)[0] : null;
        View row = listPickerList.getSelectedView();
        int top = row == null ? 0 : row.getTop();
        listPickerItems.clear();
        listPickerItems.addAll(items);
        listPickerFixed = lettersFrom(items, guidePickerFixed);
        showListPickerKeys(listPickerFixed >= 0, null);
        listPickerAdapter.notifyDataSetChanged();
        for (int i = 0; i < items.size(); i++) if (items.get(i)[0].equals(key)) {
            listPickerList.setSelectionFromTop(i, top);
            break;
        }
    }

    private static boolean samePickerItems(List<String[]> a, List<String[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            String[] x = a.get(i), y = b.get(i);
            if (x.length != y.length) return false;
            for (int j = 0; j < x.length; j++) if (!java.util.Objects.equals(x[j], y[j])) return false;
        }
        return true;
    }

    private int guidePickerFixed;

    private List<String[]> guideCountries() {
        return countedCountries(each -> forEachGuideMatching(null, guideCategory, broadcastLang(), each), guideCountry);
    }

    /**
     * {value, label, name}: All countries, then each country with how many of {@code matching} it has. Countries
     * without any are left out, as in the category and language lists; the one chosen stays, with 0.
     */
    static List<String[]> countryItems(TvRepository.Data d, List<Channel> matching, String now) {
        Map<String, Integer> counts = new HashMap<>();
        for (Channel c : matching) counts.merge(c.country, 1, Integer::sum);
        return countryItems(d, counts, matching.size(), now);
    }

    private static List<String[]> countryItems(TvRepository.Data d, Map<String, Integer> counts, int total, String now) {
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"*", "🌍  " + I18n.t("All countries") + Channel.KINDS + total, ""});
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
        forEachGuideMatching(guideCountry, null, broadcastLang(), c -> countCategories(found, c));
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
        int[] total = {0};
        Map<String, Integer> counts = languageCounts(each -> forEachGuideMatching(guideCountry, guideCategory, "any", each), total);
        List<String[]> items = languageItems(counts, total[0], true, "any");
        guidePickerFixed = 3;
        for (int i = 2; i >= 1; i--) {
            String lang = resolveBroadcastLang(items.get(i)[0]);
            boolean found = lang.isEmpty() || "any".equals(lang)
                    ? total[0] > 0
                    : counts.containsKey(lang.toLowerCase(Locale.ROOT));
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
    private TextView guideKeys;

    /** The Guide's keys: of its list, or of the filters over it while one has the highlight. */
    private void showGuideKeys(View f) {
        boolean filter = f != null && isInside(f, guideFilters);
        if (filter) {
            showKeys(guideKeys, TextUtils.concat(KeyHints.row(I18n.t("OK  ·  choose"), I18n.t("◀ ▶  ·  other filters"),
                    guideChannels.isEmpty() ? null : I18n.t("▼  ·  results")), "\n", guideNote()));
            return;
        }
        // One row, wrapped where it has to: three lines at most in every language, which leaves room for five channels.
        showKeys(guideKeys, KeyHints.row(I18n.t("Hold ▲ ▼  ·  jump by letter"), I18n.t("◀ ▶  ·  earlier or later programs"),
                I18n.t("OK  ·  play in the preview"), I18n.t("OK again  ·  watch full screen"),
                I18n.t("Hold OK  ·  add to or remove from a group"), I18n.t("▲ at the top  ·  go to the filters"),
                I18n.t("BACK  ·  close the Guide"), guideNote()));
    }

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
        UiWrites.setIfChanged(guideDay, guideDate.format(new java.util.Date(guideFrom)));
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
        UiWrites.setIfChanged(guideProgram, c == null ? "" : p != null ? p.title : all == null ? I18n.t("Loading the guide…") : guideGap(all, guideCursor));
        StringBuilder when = new StringBuilder();
        if (p != null) when.append(clock(p.start)).append("–").append(clock(p.stop)).append(Channel.KINDS);
        if (on) when.append(I18n.f("%d min left", (int) ((p.stop - now + 59_999) / 60_000))).append(Channel.KINDS);
        if (c != null) when.append(c.name);
        UiWrites.setIfChanged(guideWhen, when.toString());
        if (UiWrites.setIfChanged(guideDescription, p == null ? "" : p.description)) fitGuideDescription();
    }

    /** As many lines of the description as fit whole: by its tallest line, as some scripts' are taller than others'. */
    private void fitGuideDescription() {
        android.text.Layout text = guideDescription.getLayout();
        int room = guideDescription.getHeight() - guideDescription.getPaddingTop(), tallest = 0;
        if (text == null || room <= 0) return;
        for (int i = 0; i < text.getLineCount(); i++) tallest = Math.max(tallest, text.getLineBottom(i) - text.getLineTop(i));
        int lines = Math.max(1, room / Math.max(1, tallest));
        if (guideDescription.getMaxLines() != lines) guideDescription.setMaxLines(lines);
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
        if (endPause(guideChannels.get(at))) return;
        if (!resumePreview(guideChannels, at)) {
            play(guideChannels, at, false);
            return;
        }
        guideReturn = true;
        ui.removeCallbacks(guideTick);
        guidePage.setVisibility(View.GONE);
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
            List<Channel> channels = channelGroups.list(name, radioList);
            if (!radioList && channelCount(channels) > 1) { // several streams of one channel share a pane
                iconChip(row, "multi", icon(OPTION_ICONS, "Layout") + "  " + I18n.t("Open in multi-view"), false, () -> openInMultiView(channels));
            }
            // Like the filters: only their icons, the highlighted one with its name (owner, 2026-12-17).
            chips[1] = iconChip(row, "edit", "✏️  " + I18n.t("Edit") + "  ▾", false, () -> editGroup(chips[1], name, pop));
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
                confirmDeleteGroup(chip, name, isRadioList(pop));
                return;
            }
            askGroupName(I18n.t("Rename"), name, chip, n -> {
                if (!channelGroups.rename(name, n, isRadioList(pop))) {
                    toast(I18n.t("A group with this name already exists"));
                    return;
                }
                chooseGroup(n.trim(), pop);
            });
        }, chip);
    }

    private void confirmDeleteGroup(View chip, String name, boolean radio) {
        confirm(I18n.f("Delete the group “%s”?", name), I18n.t("Delete"), chip, () -> {
            channelGroups.delete(name, radio);
            groupsChanged();
        });
    }

    /** A new group, TV's or Radio's: the mode it is made in. */
    private boolean createGroup(String name, boolean radio) {
        if (channelGroups.add(name, radio)) return true;
        toast(I18n.t("A group with this name already exists"));
        return false;
    }

    private void newGroup(String name, boolean pop) {
        if (createGroup(name, isRadioList(pop))) chooseGroup(name.trim(), pop);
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
        List<String> names = channelGroups.names(c.radio), in = channelGroups.namesWith(c, s); // its own mode's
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
                toast(I18n.f("Removed from %s", name));
                groupsChanged(c.key());
                done.run();
                return;
            }
            if (name == null) {
                askGroupName(I18n.t("New group"), "", returnTo, n -> {
                    if (createGroup(n, c.radio)) addToGroup(n.trim(), c, s);
                    done.run();
                });
                return;
            }
            if (val.equals("first") && !createGroup(name, c.radio)) return;
            addToGroup(name, c, s);
            done.run();
        }, returnTo);
    }

    private void addToGroup(String name, Channel c, int stream) {
        channelGroups.toggle(name, c, stream);
        toast(I18n.f("Added to %s", name));
        groupsChanged(c.key());
    }

    private void groupsChanged() {
        groupsChanged(null);
    }

    /** Shows the change wherever a group or the 📁 mark is on screen, refreshing only affected rows when list order is unchanged. */
    private void groupsChanged(String onlyKey) {
        if (splitPickerShowing()) {
            if (splitPickerTab == TAB_GROUPS) {
                boolean inList = splitPickerList.hasFocus();
                int at = splitPickerList.getSelectedItemPosition();
                refreshSplitPickerList();
                if (inList && splitPickerAdapter.getCount() == 0) pickerFilterTarget(splitPickerTabs.getChildAt(TAB_GROUPS)).requestFocus();
                else if (inList) splitPickerList.setSelection(Math.min(Math.max(at, 0), splitPickerAdapter.getCount() - 1));
            } else {
                refreshVisibleChannelRows(splitPickerList, splitPickerCountries, splitPickerChannels, ROW_GROUP, onlyKey);
            }
        }
        if (currentGroup != null && currentGroup.type == Group.GROUPS) {
            boolean inList = channelList.hasFocus();
            int at = channelList.getSelectedItemPosition();
            showGroupPage();
            // An empty list can't hold the highlight.
            if (inList && shown.isEmpty()) browseFilterTarget().requestFocus();
            else if (inList) channelList.setSelection(Math.min(Math.max(at, 0), shown.size() - 1));
        } else if (!fullscreen) {
            refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_GROUP, onlyKey);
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

    private static MediaSource buildMediaSource(Channel.Source s, TransferListener listener) {
        String ua = sanitizeHeaderValue(s.userAgent);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(ua != null && !ua.isEmpty() ? ua : PLAYER_UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12000)
                .setReadTimeoutMs(20000);
        if (listener != null) http.setTransferListener(listener);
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
        Channel c = list.get(position);
        for (int i = 0; i < splitCount; i++) { // one of the other streams in the preview: it gets the sound
            Channel there = panes[i].channel;
            if (i != splitActive && there != null && !panes[i].failed && c.key().equals(there.key())) {
                splitActive = i;
                applyVolume();
                break;
            }
        }
        Pane pane = active();
        if (pane.channel == null || pane.failed || paused || !c.key().equals(pane.channel.key())) return false;
        int tied = c.groupStream();
        if (tied >= 0 && tied != pane.sourceIndex && !stats.streamFailing(c, tied)) return false;
        pane.playlist = list;
        pane.playIndex = position;
        return true;
    }

    private void onChannelClicked(int position) {
        if (position < 0 || position >= shown.size()) return;
        if (onSearchPage()) rememberSearch(searchBox.getText().toString());
        List<Channel> list = shown;
        if (endPause(list.get(position))) return;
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

    /**
     * Plays a channel in the active pane. A radio station plays alone: multi-view is for TV. So does a channel
     * chosen in a list or the Guide while multi-view is in the preview (owner, 2026-12-17): the preview shows it alone.
     */
    private void play(List<Channel> list, int index, boolean goFullscreen) {
        if (multiView() && (list.get(index).radio || (!fullscreen && !goFullscreen))) exitSplitScreen(true);
        active().play(list, index);
        if (goFullscreen && !fullscreen) enterFullscreen();
    }

    /** A pane went on to another channel, because somebody chose it or because the last one didn't work. */
    private void paneChanged(Pane p) {
        boolean dropped = dropFailedRows();
        if (p == panes[0]) saveLast();
        if (multiView() && (p == active() || splitBar.getVisibility() == View.VISIBLE)) showSplitBar();
        if (p != active()) return;
        boolean info = fullscreen && !multiView(); // showInfo() at the end brings the info bar up to date, once
        if (info) showNowPlaying();
        else updateNowPlaying();
        updateRadioStage();
        if (!fullscreen) { // hidden in full screen: exitFullscreen() brings them up to date
            updateHints(getCurrentFocus());
            if (!dropped) {
                checkPlayingRow();
                refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_PLAYING, null);
            }
        }
        if (guideShowing()) { // the ▶ moves, and what failed leaves the list
            if (guideNeedsFill()) fillGuide();
            else refreshVisibleGuidePlaying();
        }
        if (info) showInfo();
    }

    /** What the Guide's rows were last worked out from: {@link Stats#hiddenChanges} and what was playing. */
    private int guideFilledChanges = -1;
    private Channel guideFilledPlaying;
    /** How many times the Guide's rows were worked out, for tests. */
    int guideFillCount;

    /**
     * Whether another channel playing changes the Guide's rows: only when something was noted as failing or
     * working since, or, with Hide streams that failed on, when what played or plays now has a stream that
     * failed (it stays listed only while it plays).
     */
    private boolean guideNeedsFill() {
        if (stats.hiddenChanges() != guideFilledChanges) return true;
        Channel now = current();
        if (!on("hideFailed", false) || now == guideFilledPlaying
                || now != null && guideFilledPlaying != null && now.key().equals(guideFilledPlaying.key())) return false;
        return anyStreamFailing(now) || anyStreamFailing(guideFilledPlaying);
    }

    /** Whether a stream of the channel counts as failing as fillGuide() counts it. */
    private boolean anyStreamFailing(Channel c) {
        if (c == null) return false;
        for (int i = 0; i < c.sources.size(); i++) if (stats.oneOfSeveralFailing(c, i)) return true;
        return false;
    }

    /** What dropFailedRows() last looked at; nothing more can leave the list while it stays the same. */
    private List<Channel> failedScanList;
    private int failedScanSize, failedScanChanges;
    /** Whether a row that failed stayed only because it was in focus or on screen. */
    private boolean failedScanKept;

    /**
     * With Hide streams that failed on, what failed leaves the open list as soon as something else plays. The
     * row in focus stays, and so does everything on screen.
     */
    private boolean dropFailedRows() {
        if (!on("hideFailed", false) || shown.isEmpty() || userList()) return false;
        int changes = stats.hiddenChanges();
        if (shown == failedScanList && shown.size() == failedScanSize && changes == failedScanChanges && !failedScanKept) return false;
        int countries = shownCountries.size(), selected = channelList.getSelectedItemPosition() - countries;
        Channel focused = selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
        java.util.Set<String> onScreen = channelsOnScreen();
        List<Channel> left = new ArrayList<>(shown.size());
        boolean kept = false;
        int focusedAt = -1;
        for (Channel c : shown) {
            if (!stats.recentlyFailed(c)) {
                if (focusedAt < 0 && c == focused) focusedAt = left.size();
                left.add(c);
            } else if (c == focused || onScreen.contains(c.key())) {
                if (focusedAt < 0 && c == focused) focusedAt = left.size();
                left.add(c);
                kept = true;
            } else if (c.radio) {
                radioCounts.computeIfPresent(radioCountKey(c.country), (k, n) -> n - 1);
            }
        }
        failedScanChanges = changes;
        failedScanKept = kept;
        if (left.size() == shown.size()) {
            failedScanList = shown;
            failedScanSize = shown.size();
            return false;
        }
        failedScanList = left;
        failedScanSize = left.size();
        View row = channelList.getSelectedView();
        int top = row != null ? row.getTop() - channelList.getPaddingTop() : 0;
        replaceShown(left);
        updateTitle();
        channelAdapter.notifyDataSetChanged();
        if (focusedAt >= 0) channelList.setSelectionFromTop(focusedAt + countries, top);
        checkPlayingRow();
        return true;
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
    private void showFailedMarks(Channel c) {
        if (!fullscreen && on("hideFailed", false)) {
            refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_META, c != null ? c.key() : null);
        }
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
            for (int i = 0; i < splitCount; i++) panes[i].halt(I18n.t(multiView() ? "Paused  ·  press Play to resume" : "Paused  ·  press OK or Play to resume"));
        } else if (!playing) {
            paused = false;
            for (Pane p : panes) p.unpause();
        }
        if (fullscreen && infoBar.isShown()) updateInfo(); // what OK does
    }

    /** OK on the channel that is paused plays on, as the message over the picture says. */
    private boolean endPause(Channel row) {
        if (!paused || !playingRow(row)) return false;
        togglePause(KeyEvent.KEYCODE_MEDIA_PLAY);
        return true;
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
        if (!showNowPlaying()) return;
        if (fullscreen && infoBar.isShown()) updateInfo();
    }

    /** What plays, under the preview. @return false when nothing does */
    private boolean showNowPlaying() {
        Pane p = active();
        if (p.channel == null) return false;
        UiWrites.setIfChanged(nowName, p.channel.name);
        UiWrites.setIfChanged(nowMeta, p.channel.meta(p.sourceIndex));
        showSong(nowTrack, p);
        return true;
    }

    /**
     * A line for the song a station plays: one line, scrolling when long (showSong). As high for every song: a line
     * of Japanese or Arabic, say, would be taller than one of Latin letters.
     */
    private TextView songLine(float sp, int padDp) {
        TextView t = marquee(text(sp, Color.WHITE, false), true);
        t.setPadding(dp(2 * padDp), dp(padDp), dp(2 * padDp), dp(padDp));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setHeight(Math.round(t.getTextSize() * 1.5f) + 2 * dp(padDp));
        t.setVisibility(View.GONE);
        return t;
    }

    /**
     * The song a pane plays, or none. A station keeps the line's place while it names no song, so nothing around it
     * moves when songs change, start or end (owner, 2026-12-17). A TV channel has no such line.
     */
    private static void showSong(TextView line, Pane p) {
        boolean song = p.channel.radio && !TextUtils.isEmpty(p.track);
        if (song) UiWrites.setIfChanged(line, "♪  " + p.track);
        line.setVisibility(song ? View.VISIBLE : p.channel.radio ? View.INVISIBLE : View.GONE);
    }

    // ------------------------------------------------------------------ radio stage & sleep timer

    /** Loads album artwork when a song provides one, falling back to the station logo and then the mode icon. */
    private void loadRadioArt(ImageView iv, Channel c, String artwork) {
        if (iv == radioStageLogo) stageArtwork = artwork;
        if (artwork != null) images.loadArt(artwork, iv, RADIO_ART_PX, kindIcon(c.radio), c.logo);
        else images.load(c.logo, iv, RADIO_ART_PX, kindIcon(c.radio));
    }

    private static final int RADIO_ART_PX = 400;
    /** The song's album art the radio page asked for, or null for the station's logo. */
    private String stageArtwork;

    /**
     * The radio page's picture: album art fills its whole box, to the rounded corners, and so does a station's
     * picture that is a square solid to its edges, a cover of its own; any other logo (or the icon in place of one)
     * sits on the box's tile with a margin.
     */
    private void fitStageArt() {
        Drawable now = radioStageLogo.getDrawable();
        boolean art = now == stageShown ? stageShownArt // the same picture again: looked at already
                : stageArtwork != null && ImageLoader.key(stageArtwork, RADIO_ART_PX).equals(radioStageLogo.getTag())
                || fillsSquare(now);
        if (now != stageShown && stageShown != null && now != null && radioStage.isShown()) {
            // The picture before stays on top, as it looked, and fades away over the new one.
            styleStageArt(radioStageLogoBefore, stageShownArt);
            radioStageLogoBefore.setImageDrawable(stageShown);
            radioStageLogoBefore.animate().cancel();
            radioStageLogoBefore.setAlpha(1f);
            radioStageLogoBefore.setVisibility(View.VISIBLE);
            radioStageLogoBefore.animate().alpha(0f).setDuration(STAGE_ART_FADE_MS).withEndAction(this::endStageArtFade);
        }
        stageShown = now;
        stageShownArt = art;
        styleStageArt(radioStageLogo, art);
    }

    /** Whether a picture is a square solid to its edges ({@link LogoShade#fillsSquare}); an icon never is. */
    private static boolean fillsSquare(Drawable d) {
        if (!(d instanceof BitmapDrawable)) return false;
        Bitmap b = ((BitmapDrawable) d).getBitmap();
        if (b == null || b.isRecycled()) return false;
        return !b.hasAlpha() ? LogoShade.fillsSquare(b.getWidth(), b.getHeight(), (x, y) -> 0xFF000000)
                : LogoShade.fillsSquare(b.getWidth(), b.getHeight(), b::getPixel);
    }

    static final long STAGE_ART_FADE_MS = 450;
    /** What the radio page's picture showed last, and whether it was album art: what fades away when it changes. */
    private Drawable stageShown;
    private boolean stageShownArt;
    private ImageView radioStageLogoBefore;

    private void endStageArtFade() {
        radioStageLogoBefore.setVisibility(View.GONE);
        radioStageLogoBefore.setImageDrawable(null); // the bitmap isn't held for nothing
    }

    private void styleStageArt(ImageView iv, boolean art) {
        int pad = art ? 0 : dp(16);
        iv.setPadding(pad, pad, pad, pad); // nothing happens when they are the same
        iv.setScaleType(art ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
    }

    private void buildRadioStage() {
        radioStage = new FrameLayout(this);
        radioStage.setBackground(pageBackground());
        radioStage.setVisibility(View.GONE);

        radioStageCard = vbox();
        radioStageCard.setGravity(Gravity.CENTER_HORIZONTAL);
        radioStageCard.setPadding(dp(48), dp(24), dp(48), dp(24));

        FrameLayout artBox = new FrameLayout(this);
        artBox.setBackground(round(PANEL, 0, 0));
        artBox.setClipToOutline(true); // album art is cut to the box's rounded corners
        radioStageLogo = new ImageView(this);
        styleStageArt(radioStageLogo, false);
        artBox.addView(radioStageLogo, new FrameLayout.LayoutParams(MATCH, MATCH));
        radioStageLogoBefore = new ImageView(this); // the picture before, fading out over the new one
        radioStageLogoBefore.setVisibility(View.GONE);
        artBox.addView(radioStageLogoBefore, new FrameLayout.LayoutParams(MATCH, MATCH));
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

        radioStageTrack = songLine(18, 10);
        radioStageTrack.setTypeface(Palette.Type.MEDIUM);
        radioStageTrack.setGravity(Gravity.CENTER);
        radioStageTrack.setBackground(round(Palette.alpha(ACCENT, 0x28), EDGE, dp(1)));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, WRAP); // as wide for every song
        tlp.bottomMargin = dp(16);
        radioStageCard.addView(radioStageTrack, tlp);

        radioStageClock = text(14, 0xFF7B8794, false);
        radioStageClock.setGravity(Gravity.CENTER);
        radioStageCard.addView(radioStageClock);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(720), WRAP, Gravity.CENTER);
        clp.bottomMargin = dp(32); // a little above the middle: clear of the info bar, also when shifted against burn-in
        radioStage.addView(radioStageCard, clp);
    }

    /** Whether radioStageTick is waiting to run: a stage updated more often than each minute must not put it off. */
    private boolean radioStageTickPending;

    private void stopRadioStageTick() {
        if (!radioStageTickPending) return;
        ui.removeCallbacks(radioStageTick);
        if (radioStageCard != null) radioStageCard.animate().cancel();
        radioStageTickPending = false;
    }

    private final Runnable radioStageTick = new Runnable() {
        @Override
        public void run() {
            radioStageTickPending = false;
            if (stopped || radioStage == null || radioStage.getVisibility() != View.VISIBLE) return;
            updateRadioStageClock();
            // A shift every minute against OLED burn-in on long listening, too small and slow to notice (owner, 2026-12-17).
            int[] o = STAGE_DRIFT_DP[(++radioDriftStep) % STAGE_DRIFT_DP.length];
            radioStageCard.animate().translationX(dp(o[0])).translationY(dp(o[1])).setDuration(STAGE_DRIFT_MS).start();
        }
    };

    private void updateRadioStageClock() {
        if (stopped || radioStageClock == null || radioStage.getVisibility() != View.VISIBLE) return; // updateRadioStage() catches up
        String clock = clock(System.currentTimeMillis()); // as the Guide shows it: 12 or 24 hours, as the TV is set
        String sleep = sleepBadge();
        UiWrites.setIfChanged(radioStageClock, sleep != null ? clock + "   ·   " + sleep : clock);
        if (!radioStageTickPending) { // already on its way: a new track doesn't put off the minute's shift
            ui.postDelayed(radioStageTick, untilNextMinute(System.currentTimeMillis())); // the clock turns with the minute
            radioStageTickPending = true;
        }
    }

    private void updateRadioStage() {
        if (radioStage == null) return;
        Pane p = active();
        Channel current = p.channel;
        boolean show = fullscreen && !multiView() && current != null && current.radio && !p.failed;
        radioStage.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show && radioStageLogoBefore.getVisibility() == View.VISIBLE) { // no fading on a hidden page
            radioStageLogoBefore.animate().cancel();
            endStageArtFade();
        }
        for (Pane each : panes) {
            boolean staged = show && each == p;
            each.status.setTranslationY(staged ? root.getHeight() * 0.4f : 0); // below the details
            // The stage is opaque: nothing of the pane under it is drawn (its black, its cover, its logo). Fully see-through
            // views are skipped when drawing; their own showing and hiding stays as it is.
            each.box.setBackground(staged ? null : each.black);
            each.cover.setAlpha(staged ? 0f : 1f);
            each.logo.setAlpha(staged ? 0f : 1f);
        }
        if (!show) {
            stopRadioStageTick();
            radioStageCard.setTranslationX(0);
            radioStageCard.setTranslationY(0);
            return;
        }
        if (radioStage.getParent() != p.box) { // above the pane's picture and logo, below its messages
            if (radioStage.getParent() != null) ((ViewGroup) radioStage.getParent()).removeView(radioStage);
            p.box.addView(radioStage, p.box.indexOfChild(p.spinner), new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        UiWrites.setIfChanged(radioStageName, current.name + (channelGroups.contains(current.key()) ? "  📁" : ""));
        UiWrites.setIfChanged(radioStageMeta, current.meta(p.sourceIndex));
        loadRadioArt(radioStageLogo, current, p.trackArtwork);
        showSong(radioStageTrack, p);
        updateRadioStageClock();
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
        sleepShown = SLEEP_NOT_SHOWN;
        showSleepLeft();
    }

    /** The minutes left that the screens and the website last showed (SLEEP_NOT_SHOWN: none yet). */
    private int sleepShown = SLEEP_NOT_SHOWN;
    private static final int SLEEP_NOT_SHOWN = -1;
    /** Brings the Sleep timer row in Settings up to date. */
    private Runnable sleepRowRefresh;

    /**
     * Shows the minutes the sleep timer has left, in its Settings row, on the website and under the radio clock.
     * Does nothing while they still show it: the timer ticks more often than the minute turns.
     */
    private void showSleepLeft() {
        int left = sleepMinutesLeft();
        if (left == sleepShown) return;
        sleepShown = left;
        if (sleepRowRefresh != null) sleepRowRefresh.run();
        site.revisions.settingsChanged();
        updateRadioStageClock();
    }

    /** Settings → Sleep timer: the presets as a list, the one running ticked. */
    private void showSleepTimerList(View row) {
        showListPicker(option("Sleep timer"), sleepChoices(), 0, sleepChoice(), val -> setSleepTimer(Integer.parseInt(val)), row);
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
                active().halt(I18n.t("Sleep timer ended  ·  press OK or Play to resume"));
                updateKeepScreenOn();
                refreshSettingsRows();
                updateRadioStage();
                return;
            }
            if (rem <= 60_000 && !sleepWarned) {
                sleepWarned = true;
                toast(I18n.t("Sleep timer: stopping in 1 minute"));
            }
            showSleepLeft();
            ui.postDelayed(this, Math.min(15_000, Math.max(1000, rem)));
        }
    };

    // ------------------------------------------------------------------ layout of the player

    /**
     * Caption text size (sp) for a pane this wide: 26 across the whole screen. Smaller panes get smaller text, but
     * by the square root of their share, not in step with it, so captions stay readable from the sofa in
     * multi-view (half the screen: 18, a side stream: 15, never less).
     */
    static int captionSize(int width, int screenWidth) {
        return captionSize(width, screenWidth, 26, 15);
    }

    /** The same for a pane {@code width} wide out of {@code whole}, whose captions take {@code fullSp} at full width. */
    static int captionSize(int width, int whole, int fullSp, int minSp) {
        return Math.max(minSp, Math.round(fullSp * (float) Math.sqrt((float) width / Math.max(1, whole))));
    }

    /**
     * How far captions at the top or bottom sit from that edge of their pane. {@code band} is the black band the
     * picture leaves on that side. When it holds a two-line caption ({@code block}) with a {@code gap} either side,
     * the captions go there, just past the picture, covering none of it; otherwise they sit {@code inset} inside
     * the picture's edge, not over the band.
     */
    static int captionMargin(int band, int block, int gap, int inset) {
        return band >= block + 2 * gap ? band - gap - block : band + inset;
    }

    /** Captions' size in the preview: one stream there, or each of several. */
    private static final int PREVIEW_CAPTION_SP = 15;

    /** Multi-view's layout, made small: where each stream goes inside the preview (or the Guide's corner). */
    private View previewSlot() {
        return guideShowing() ? guideSlot : previewSlot;
    }

    private int previewWidth() {
        return Math.max(2, previewSlot().getWidth());
    }

    private int[][] previewRects() {
        int[] a = new int[2], b = new int[2];
        View slot = previewSlot();
        slot.getLocationInWindow(a);
        root.getLocationInWindow(b);
        int[][] r = multiLayout.rects(Math.max(2, slot.getWidth()), Math.max(2, slot.getHeight()), splitCount);
        for (int[] one : r) {
            one[0] += a[0] - b[0];
            one[1] += a[1] - b[1];
        }
        return r;
    }

    private void layoutPlayer() {
        int rw = Math.max(2, root.getWidth()), rh = Math.max(2, root.getHeight());
        int[][] rects = fullscreen && multiView() ? multiLayout.rects(rw, rh, splitCount) : null;
        int[][] small = !fullscreen && multiView() ? previewRects() : null;
        for (int i = 0; i < panes.length; i++) {
            Pane p = panes[i];
            if (i >= splitCount) {
                p.box.setVisibility(View.GONE);
                continue;
            }
            int[] tile = rects != null ? rects[i] : small != null ? small[i] : null;
            p.limitTo(tile == null ? 0 : MultiLayout.videoHeight(tile, rw, splitCount));
            if (rects != null) {
                int[] r = rects[i];
                p.place(r[0], r[1], r[2], r[3], captionSize(r[2], rw));
            } else if (small != null) {
                int[] r = small[i];
                p.place(r[0], r[1], r[2], r[3], captionSize(r[2], previewWidth(), PREVIEW_CAPTION_SP, 10));
            } else if (fullscreen) {
                p.place(0, 0, MATCH, MATCH, 26);
            } else {
                int[] a = new int[2], b = new int[2];
                View slot = previewSlot();
                slot.getLocationInWindow(a);
                root.getLocationInWindow(b);
                p.place(a[0] - b[0], a[1] - b[1], Math.max(1, slot.getWidth()), Math.max(1, slot.getHeight()), PREVIEW_CAPTION_SP);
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
    /** Minimum lines held steady in multi-view so switching panes never changes the tile's height. */
    private int healthMinLines;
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
        healthTile.setBackground(round(Palette.alpha(BG, 0xB3), 0x33FFFFFF, dp(1)));
        healthTile.setPadding(dp(10), dp(6), dp(10), dp(6));
        healthTile.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        lp.setMargins(dp(14), dp(14), dp(14), dp(14));
        root.addView(healthTile, lp);
        // Its size follows the readings: it moves out of the way of what is near it again.
        healthTile.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (multiView() && healthTile.getLineCount() > healthMinLines) {
                healthMinLines = healthTile.getLineCount();
                healthTile.setMinLines(healthMinLines);
            }
            liftHealth();
        });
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
        placeHealth();
        healthTile.setVisibility(View.VISIBLE);
        healthTick.run();
        liftHealth();
    }

    /** The readings' corner, or the one across from it while the options or the channel pop-up cover the right side. */
    private void placeHealth() {
        if (healthPane == null) return; // not showing
        boolean covered = quickMenuShowing() || splitPickerShowing();
        int gravity = StreamHealth.gravity(covered ? healthCorner().replace("right", "left") : healthCorner());
        boolean multi = multiView();
        int width = multi ? Math.min(dp(StreamHealth.MULTI_VIEW_WIDTH_DP),
                root.getWidth() > 0 ? Math.max(dp(200), root.getWidth() * 2 / 5) : dp(StreamHealth.MULTI_VIEW_WIDTH_DP)) : WRAP;
        int lines = multi ? Math.max(healthMinLines, StreamHealth.multiViewLines(VolumeLeveler.enabled) + maxExtraPaneNameLines(width)) : 0;
        healthMinLines = lines;
        if (healthTile.getMinLines() != lines) healthTile.setMinLines(lines);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) healthTile.getLayoutParams();
        if (lp.gravity == gravity && lp.width == width) return;
        lp.gravity = gravity;
        lp.width = width;
        healthTile.setLayoutParams(lp);
    }

    /** Extra wrapped lines beyond 1 needed by the longest channel name currently in multi-view. */
    private int maxExtraPaneNameLines(int tileWidth) {
        int inner = Math.max(1, tileWidth - healthTile.getPaddingLeft() - healthTile.getPaddingRight());
        android.text.TextPaint paint = healthTile.getPaint();
        int extra = 0;
        for (int i = 0; i < splitCount; i++) {
            Channel c = panes[i].channel;
            if (c == null || c.name == null || c.name.isEmpty()) continue;
            float w = paint.measureText(c.name) * 1.15f;
            extra = Math.max(extra, Math.max(1, (int) Math.ceil(w / inner)) - 1);
        }
        return extra;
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
        quickRow(option("Stream health"), I18n.t(healthShown() ? "Shown" : "Hidden"), () -> showHealthMenu(0));
    }

    /** Stream health's own submenu, like Closed captions: the same rows as in Settings. */
    private void showHealthMenu(int focus) {
        openSubMenu(option("Stream health"), this::showHealthMenu);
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
        UiWrites.setIfChanged(quickMenuTitle, title);
        quickMenuRows.removeAllViews();
    }

    private void previewFullscreen() {
        rememberGuideFocus();
        enterFullscreen();
        previewKey = current().key();
    }

    private void enterFullscreen() {
        if (current() == null) return;
        setSearchExpanded(false, false); // ▶ at the box's end opens full screen: BACK finds the box folded
        previewKey = null;
        fullscreen = true;
        busy.allow(false);
        applyVolume();
        coverBrowse();
        layoutPlayer();
        updateRadioStage();
        playerFocus.setVisibility(View.VISIBLE);
        playerFocus.requestFocus();
        for (int i = 0; i < splitCount; i++) panes[i].screenChanged();
        if (multiView()) showSplitBar(); // back from the preview: which one has the sound
        else showInfo();
    }

    private void exitFullscreen() {
        if (multiView()) { // the streams stay, in the preview; their names, outline and keys are full screen's
            hideSplitPicker();
            ui.removeCallbacks(hideSplitBar);
            splitOutline.clear();
            hideSplitHud();
        }
        hideQuickMenu();
        fullscreen = false;
        busy.allow(true);
        applyVolume();
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        updateRadioStage();
        for (int i = 0; i < splitCount; i++) panes[i].screenChanged();
        coverBrowse();
        if (pickerFiltersChanged) {
            pickerFiltersChanged = false;
            if (onSearchPage()) reopenCurrentGroup();
        }
        layoutPlayer();
        refreshRecent();
        refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_PLAYING | ROW_GROUP | ROW_META, null); // the ▶ and marks left alone in full screen
        int playingRow = checkPlayingRow();
        if (playingRow >= 0) channelList.setSelection(playingRow + shownCountries.size());
        boolean restored = previewKey != null && current() != null && previewKey.equals(current().key()) && restoreGuideFocus();
        previewKey = null;
        if (!restored) {
            if (channelAdapter.getCount() > 0) {
                channelList.requestFocus();
            } else if (loadingMore) { // a filter changed in full screen: the stations arrive a moment later
                if (onSearchPage()) {
                    browseFilterTarget().requestFocus();
                } else {
                    emptyText.requestFocus();
                }
                focusChannelsWhenLoaded = true;
            } else {
                focusLeft();
            }
        }
        playerFocus.setVisibility(View.GONE);
        updateHints(getCurrentFocus()); // also when the focus came back to where it was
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

    /** How many of infoBadges' badges updateInfo() has used so far; the rest are hidden, kept for the next time. */
    private int infoBadgesUsed;

    private void infoBadge(String label) {
        if (TextUtils.isEmpty(label)) return;
        TextView badge;
        if (infoBadgesUsed < infoBadges.getChildCount()) {
            badge = (TextView) infoBadges.getChildAt(infoBadgesUsed);
        } else {
            badge = badge(220);
            badge.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMarginEnd(dp(8));
            infoBadges.addView(badge, lp);
        }
        infoBadgesUsed++;
        UiWrites.setIfChanged(badge, label);
        badge.setVisibility(View.VISIBLE);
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
        UiWrites.setIfChanged(infoName, number + current.name + (channelGroups.contains(current.key()) ? "   📁" : ""));
        infoBadgesUsed = 0;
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
        for (int i = infoBadgesUsed; i < infoBadges.getChildCount(); i++) infoBadges.getChildAt(i).setVisibility(View.GONE);
        String meta = current.playbackDescription(p.sourceIndex);
        // A station's song is on the radio page the bar lies over; a TV stream's goes last, so nothing before it moves.
        if (!current.radio && !TextUtils.isEmpty(p.track)) meta += (meta.isEmpty() ? "" : "   ·   ") + "♪  " + p.track;
        UiWrites.setIfChanged(infoMeta, meta);
        infoMeta.setVisibility(meta.isEmpty() ? View.GONE : View.VISIBLE);
        updateInfoProgram();
        UiWrites.setIfChanged(infoHint, KeyHints.row(I18n.t(current.radio ? "▲ ▼  change station" : "▲ ▼  change channel"),
                I18n.t(paused ? "BACK  ·  close" : "OK or BACK  close"), I18n.t("Hold OK  options"), I18n.t("◀  list")));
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
        UiWrites.setIfChanged(infoProgram, lines[0]);
        UiWrites.setIfChanged(infoDescription, lines[1]);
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

        quickMenuTitle = marquee(titleBlock(panel, "", KeyHints.row(I18n.t("OK  choose  ·  ◀ or BACK  go back")), true)[0], true);

        quickMenuRows = vbox();
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        fadeEdges(sv, 40);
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
        logoTiles.put(logo, LogoShade.LIGHT_TILE);
        return logo;
    }

    /** The logo tiles in rows, and the tile each shows now (LogoShade's); forgotten with their rows. */
    private final Map<ImageView, Integer> logoTiles = new java.util.WeakHashMap<>();

    /** The colour of each of LogoShade's tiles: light, dark and deep. */
    private static final int[] LOGO_TILES = {LOGO_BG, Palette.LOGO_DARK_BG, Palette.LOGO_DEEP_BG};

    /**
     * A logo too pale for the light tile, and the light icon in place of a missing logo, get the dark tile, a logo
     * in pale and middling colours alike the deep one; any other logo the light one (ImageLoader.onShown).
     */
    private void shadeLogoTile(ImageView logo, int tile) {
        Integer now = logoTiles.get(logo);
        if (now == null || now == tile) return;
        logoTiles.put(logo, tile);
        ((GradientDrawable) logo.getBackground()).setColor(LOGO_TILES[tile]);
    }

    /** A panel on the right over full screen (the options, Change channel), with the picture still in view beside it. */
    private LinearLayout sidePanel(FrameLayout overlay, int widthDp) {
        overlay.setBackgroundColor(0x55000000);
        overlay.setVisibility(View.GONE);
        LinearLayout panel = panel(vbox(), PANEL_OPAQUE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(widthDp), MATCH, Gravity.END);
        lp.setMargins(dp(24), dp(22), dp(24), dp(22));
        overlay.addView(panel, lp);
        root.addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        return panel;
    }

    private boolean quickMenuShowing() {
        return quickMenuOverlay != null && quickMenuOverlay.getVisibility() == View.VISIBLE;
    }

    /** The ✓ at the right of a list's chosen row: the same in Settings' choices and the options pop-up's. */
    private TextView checkMark() {
        TextView check = text(ROW_SP, ACCENT, true);
        check.setPadding(dp(12), 0, 0, 0);
        return check;
    }

    private View quickRow(String title, String value, Runnable onClick) {
        return quickRow(title, value, false, onClick);
    }

    /** @param checked a ✓ at the right, for the chosen row of a list of choices */
    private View quickRow(String title, String value, boolean checked, Runnable onClick) {
        LinearLayout row = cardRow();
        cardHighlight(row);
        row.setFocusable(true);
        // The highlighted row's long title and value scroll.
        row.setOnFocusChangeListener((view, has) -> view.setSelected(has));
        TextView[] texts = rowTexts(row, ACCENT); // the value under the title, where a long one has room
        marquee(texts[0], false).setText(title);
        if (value != null && !value.isEmpty()) {
            marquee(texts[1], false).setText(value);
            texts[1].setTypeface(Palette.Type.MEDIUM);
        } else {
            texts[1].setVisibility(View.GONE);
        }
        if (checked) {
            TextView check = checkMark();
            check.setText("✓");
            row.addView(check);
        }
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
        quickMenuRows.addView(row, cardGap());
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
        showQuickChoices(title, labels, selected, true, false, pick);
    }

    /**
     * @param mark ✓ on the selected row; without it the list only starts there (Switch stream)
     * @param again the ticked row is acted on too, as it starts something over (Sleep timer: the time left again)
     */
    private void showQuickChoices(String title, List<String> labels, int selected, boolean mark, boolean again,
                                  java.util.function.IntConsumer pick) {
        choiceReturnRow = Math.max(0, quickMenuRows.indexOfChild(getCurrentFocus()));
        UiWrites.setIfChanged(quickMenuTitle, title);
        quickMenuRows.removeAllViews();
        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            quickRow(labels.get(i), null, mark && i == selected, () -> {
                if (again || !(mark && index == selected)) pick.accept(index); // else the ticked one again: nothing changes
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
        showQuickChoices(option("Quality"), labels, values.indexOf(levels.selected(pane.options)), i -> {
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
        showQuickChoices(option("Audio track"), labels, cur, i -> selectAudioTrack(opts.get(i)));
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
        showQuickChoices(option("Switch stream"), labels, Math.max(0, streams.indexOf(active().sourceIndex)), false, false,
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
        showQuickChoices(option("Sleep timer"), labels, cur, true, true, i -> setSleepTimer(SLEEP_PRESETS[i]));
    }

    private void chooseHealthCorner() {
        List<String> labels = new ArrayList<>();
        for (String name : StreamHealth.CORNER_NAMES) labels.add(I18n.t(name));
        showQuickChoices(option("Stream health position"), labels,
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
        rememberStream(ch, index, true);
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
            rememberStream(ch, stream, true);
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
        String url = streamChoices().getOrDefault(ch.key(), "");
        List<Integer> streams = ch.streams(-1);
        for (int i : streams) if (url.equals(ch.sources.get(i).url)) return i;
        // Nobody chose one (or it's hidden, as it failed): start with one that didn't fail the last time.
        for (int i = 0; i < ch.sources.size(); i++) if (!stats.streamFailing(ch, i)) return i;
        return 0;
    }

    /** Read once; {@link #rememberStream} keeps it and what is stored the same. */
    private java.util.LinkedHashMap<String, String> streamChoiceCache;

    /** Channel key → address of the stream chosen last, oldest first. */
    private java.util.LinkedHashMap<String, String> streamChoices() {
        if (streamChoiceCache == null) {
            streamChoiceCache = new java.util.LinkedHashMap<>();
            try {
                JSONObject stored = new JSONObject(statePrefs.getString("streamChoices", "{}"));
                for (java.util.Iterator<String> keys = stored.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    streamChoiceCache.put(key, stored.optString(key));
                }
            } catch (JSONException ignored) {
            }
        }
        return streamChoiceCache;
    }

    /** A channel that was in the open group without a stream gets the one just chosen; its row then shows that. */
    private void tieToGroup(List<Channel> list, int at, boolean pop) {
        boolean inGroup = pop ? splitPickerTab == TAB_GROUPS : currentGroup != null && currentGroup.type == Group.GROUPS;
        Channel c = list.get(at);
        if (!inGroup || c.sources.size() < 2 || c.groupStream() >= 0) return;
        String groupName = openGroupName(pop);
        Channel tied = channelGroups.setStream(groupName, c.radio, c.key(), c.sources.get(chosenStream(c)).url);
        if (tied == null) return;
        list.set(at, tied);
        if (pop) {
            if (at >= 0 && at < splitPickerChannels.size() && splitPickerChannels.get(at) == c) {
                splitPickerChannels.set(at, tied);
            }
            refreshVisibleChannelRows(splitPickerList, splitPickerCountries, splitPickerChannels, ROW_META | ROW_PLAYING, tied.key());
            if (currentGroup != null && currentGroup.type == Group.GROUPS && java.util.Objects.equals(groupName, openGroupName(false))) {
                for (int i = 0; i < shown.size(); i++) {
                    Channel s = shown.get(i);
                    if (s.key().equals(c.key()) && s.groupStream() < 0) shown.set(i, tied);
                }
                if (!fullscreen) refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_META | ROW_PLAYING, tied.key());
            }
        } else {
            refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_META | ROW_PLAYING, tied.key());
        }
    }

    /** @param touch also when it is the same stream as before: chosen again, it is kept the longest */
    private void rememberStream(Channel ch, int index, boolean touch) {
        java.util.LinkedHashMap<String, String> all = streamChoices();
        if (noteStreamChoice(all, ch.key(), ch.sources.get(index).url, touch)) {
            statePrefs.edit().putString("streamChoices", new JSONObject(all).toString()).apply(); // in this order
        }
    }

    /**
     * Notes the stream for a channel in the choices (key → address, oldest first, at most
     * {@link #MAX_STREAM_CHOICES}). Returns whether they changed: not when the address is the one noted already
     * and, with touch, it is the newest already.
     */
    static boolean noteStreamChoice(java.util.LinkedHashMap<String, String> all, String key, String url, boolean touch) {
        if (url.equals(all.get(key))) {
            if (!touch) return false;
            String newest = null;
            for (String k : all.keySet()) newest = k;
            if (key.equals(newest)) return false;
        }
        all.remove(key);
        while (all.size() >= MAX_STREAM_CHOICES) all.remove(all.keySet().iterator().next()); // the oldest
        all.put(key, url);
        return true;
    }

    private void showCaptionMenu(int focus) {
        openSubMenu(option("Closed captions"), this::showCaptionMenu);
        quickRow(I18n.t("Show captions"), I18n.t(active().options.captions(captionsOn()) ? "On" : "Off"), this::toggleCaptionsQuick);
        for (CaptionChoice c : CaptionChoice.values()) {
            quickRow(I18n.t(c.title), I18n.t(c.labels[captionChoice(c)]), () -> {
                List<String> labels = new ArrayList<>();
                for (String label : c.labels) labels.add(I18n.t(label));
                showQuickChoices(popupTitle(c.title, icon(OPTION_ICONS, "Closed captions")), labels, captionChoice(c), i -> {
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
        placeHealth();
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
        UiWrites.setIfChanged(quickMenuTitle, ch.name);
        if (!ch.radio) {
            if (splitCount < MAX_SPLIT) {
                quickRow(option("Add stream"), multiView()
                        ? I18n.f("%d of %d streams", splitCount, MAX_SPLIT)
                        : I18n.t("Watch up to 4 channels at once"), () -> openPickerFromMenu(true));
            }
            quickRow(option("Change channel"),
                    I18n.t("Search, groups, recent, or by country"), () -> openPickerFromMenu(false));
            VideoLevels levels = videoTracks(active().player);
            if (levels.choices().size() > 1) {
                quickRow(option("Quality"), levels.label(levels.selected(active().options)), this::showQualityMenu);
            }
            // Only for streams that have captions (declared, or seen arriving).
            if (active().captionsAvailable()) {
                quickRow(option("Closed captions"),
                        I18n.t(active().options.captions(captionsOn()) ? "On" : "Off"), () -> showCaptionMenu(0));
            }
        } else {
            // Radio gets the same picker, for stations, without multi-view.
            quickRow(option("Change station"),
                    I18n.t("Search, groups, recent, or by country"), () -> openPickerFromMenu(false));
        }
        // The channel's other streams (many channels have several): near the top, so it's easy to find.
        if (ch.streams(active().sourceIndex).size() > 1) {
            quickRow(option("Switch stream"), streamSourceLabel(), this::chooseStreamSource);
        }
        final View[] groupsRow = {null};
        List<String> in = channelGroups.namesWith(ch, active().sourceIndex);
        groupsRow[0] = quickRow(option("Groups"), in.isEmpty() ? I18n.t("Not in a group") : String.join(Channel.BETWEEN, in),
                () -> {
                    int at = quickMenuRows.indexOfChild(groupsRow[0]);
                    showGroupsOf(ch, active().sourceIndex, groupsRow[0], () -> populateQuickMenu(at));
                });
        if (multiView()) {
            quickRow(option("Watch this one full screen"), ch.name, () -> {
                hideQuickMenu();
                exitSplitScreen(true);
            });
            quickRow(option("Remove this stream"), null, () -> {
                hideQuickMenu();
                removeActiveMultiViewStream();
            });
            String grid = I18n.t("Grid"), focus = I18n.t("Focus");
            String layouts = multiLayout.focus() ? grid + "    ✓ " + focus : "✓ " + grid + "    " + focus;
            quickRow(option("Layout"), layouts, () -> {
                hideQuickMenu();
                multiLayout.select(multiLayout.focus() ? -1 : splitActive);
                prefs.edit().putString("set_multiFocus", multiLayout.focus() ? "on" : "off").apply();
                layoutPlayer();
                showSplitBar();
            });
            if (multiLayout.isSide(splitActive)) {
                quickRow(option("Put in main view"), null, () -> {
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
            quickRow(option(prev.radio ? "Previous station" : "Previous channel"), flag + prev.name, () -> {
                hideQuickMenu();
                active().previous();
            });
        }
        List<AudioOption> audios = audioOptions();
        if (audios.size() > 1) {
            String activeAudio = audios.get(0).label;
            for (AudioOption a : audios) if (a.selected) { activeAudio = a.label; break; }
            quickRow(option("Audio track"), activeAudio, this::chooseAudioTrack);
        }
        int left = sleepMinutesLeft();
        quickRow(option("Sleep timer"),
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
        placeHealth();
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
        /** The box's own black, under the picture: left out while the radio stage covers the box (updateRadioStage). */
        final Drawable black = new ColorDrawable(Color.BLACK);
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
        String trackArtwork; // optional album artwork URL sent by the stream for the current song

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
            box.setBackground(black);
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
            cap.leftMargin = cap.rightMargin = dp(12); // long lines wrap short of the pane's sides
            box.addView(captions, cap);
            badge = marquee(badge(340), true); // its look follows the pane: stylePaneBadge()
            badge.setVisibility(View.GONE);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.START);
            blp.setMargins(dp(10), dp(10), dp(10), dp(10));
            box.addView(badge, blp);
            badge.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> liftOverlays()); // its name changed: readings and captions at the top step below it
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
            clearTrack();
            recorded = false;
            stats.tried(channel);
            int stream = chosenStream(channel);
            // Also for playing it later from a list without a stream: noted only if it is another than before.
            if (channel.groupStream() >= 0) rememberStream(channel, stream, false);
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
                clearTrack();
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
            MediaSource source = buildMediaSource(channel.sources.get(Math.min(sourceIndex, channel.sources.size() - 1)),
                    channel.radio ? radioBytes : tvBytes);
            logLoading();
            resetTracks();
            videoW = videoH = 0;
            fit();
            cover.setVisibility(View.VISIBLE);
            // Without a logo (or one that can't be loaded), 📺 or 📻 as in the lists: a station has no picture to come.
            logo.setVisibility(View.VISIBLE);
            loadRadioArt(logo, channel, channel.radio ? trackArtwork : null);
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
            clearTrack();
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
                clearTrack();
                List<Integer> streams = channel.streams(sourceIndex);
                status(I18n.f("Trying backup stream %d of %d…", streams.indexOf(sourceIndex) + 1, streams.size()));
                load();
                showFailedMarks(channel);
                if (this == active()) {
                    updateNowPlaying();
                    if (quickMenuShowing() && choiceReturnRow < 0 && subMenuReturnRow < 0) populateQuickMenu(-1); // "Switch stream" shows the new one
                }
                return;
            }
            failed = true;
            log("None of its streams worked");
            if (online() && blame) stats.failed(channel);
            showFailedMarks(channel);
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
                        if (marked) showFailedMarks(channel);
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

        /** Another stream or channel: no song yet. */
        private void clearTrack() {
            track = null;
            trackArtwork = null;
        }

        @Override public void onMediaMetadataChanged(MediaMetadata metadata) {
            RadioTrack info = RadioTrack.from(metadata);
            if (java.util.Objects.equals(info.title, track) && java.util.Objects.equals(info.artwork, trackArtwork)) return;
            boolean artChanged = !java.util.Objects.equals(info.artwork, trackArtwork);
            track = info.title;
            trackArtwork = info.artwork;
            if (artChanged && channel != null && channel.radio) loadRadioArt(logo, channel, trackArtwork);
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
            // Room for two lines and the padding: in the black band beside the picture if that holds them.
            int block = 2 * captions.getLineHeight() + captions.getPaddingTop() + captions.getPaddingBottom();
            int edge = vertical == Gravity.CENTER_VERTICAL ? 0 : captionMargin(pictureBand, block, dp(6), dp(10));
            int top = vertical == Gravity.TOP ? edge : 0, bottom = vertical == Gravity.BOTTOM ? edge : 0;
            if (lp.gravity != gravity || lp.topMargin != top || lp.bottomMargin != bottom) {
                lp.gravity = gravity;
                lp.topMargin = top;
                lp.bottomMargin = bottom;
                captions.setLayoutParams(lp);
            }
        }

        /** The black band above and below the picture (it keeps its shape inside the pane), in pixels. */
        private int pictureBand;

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
            int band = h == MATCH ? 0 : Math.max(0, (ch - h) / 2);
            if (band != pictureBand) { // captions follow the picture's edge
                pictureBand = band;
                styleCaptions();
                liftCaptions();
            }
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
            UiWrites.setIfChanged(healthTile, b);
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
            UiWrites.setIfChanged(captions, joinCues(cues.cues));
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

    private void buildSplitScreen() {
        splitOutline = new SplitOutline(ui, dp(3), ACCENT);

        splitBar = vbox();
        splitBar.setPadding(dp(24), dp(16), dp(24), dp(16));
        splitBar.setBackground(bottomShade());
        splitHint = text(HINT_SP, TEXT, false); // over the picture
        splitHint.setGravity(Gravity.CENTER);
        splitHint.setText(KeyHints.row(I18n.t("◀ ▲ ▼ ▶  pick stream"), I18n.t("OK  change stream"),
                I18n.t("Hold OK  options"), I18n.t("BACK  back, streams kept")));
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
        if (current() == null || current().radio || splitCount >= MAX_SPLIT) return; // also into the preview, at start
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
        coverBrowse(); // the screen's background shows between panes (into multi-view or out of it)
        layoutPlayer();
        applyVolume();
        updateRadioStage();
        for (int i = 0; i < splitCount; i++) panes[i].screenChanged();
        placeHealth();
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
        coverBrowse(); // one stream in full screen covers the screen's background again
        layoutPlayer();
        applyVolume();
        recordPlayTime();
        updateNowPlaying();
        panes[0].screenChanged();
        syncHealth();
        if (!fullscreen) {
            checkPlayingRow();
            refreshVisibleChannelRows(channelList, shownCountries, shown, ROW_PLAYING, null);
        }
        if (fullscreen && keepActive) showInfo();
    }

    private void stylePaneBadge(TextView badge, Channel c, boolean active) {
        if (!multiView() || c == null) {
            badge.setVisibility(View.GONE);
            return;
        }
        UiWrites.setIfChanged(badge, (active ? "🔊  " : "🔇  ") + c.name);
        badge.setActivated(active); // its ring and text: badge()
        badge.setVisibility(View.VISIBLE);
    }

    private void showSplitBar() {
        if (!multiView() || !fullscreen || splitBar == null || stopped) return;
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

    /** Random on the pop-up's Search tab: one of the channels its search and filters leave, for the active pane. */
    private void playRandomFromPicker() {
        List<Channel> pool = new ArrayList<>(splitPickerChannels);
        if (randomFromPopular(splitPickerRadio, !filterQuery(true).isEmpty())) {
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

    // The channel pop-up's tabs (Random sits after Recent searches in the filter chip row, matching Search & browse).
    private static final int TAB_BROWSE = 0, TAB_GROUPS = 1, TAB_RECENT = 2, TAB_COUNT = 3;

    /** The channel pop-up's tabs, by TAB_ number. */
    private static String[] tabLabels() {
        return new String[]{
                "🔎 " + I18n.t("Search & browse"),
                "📁 " + I18n.t("Groups"),
                "🕘 " + I18n.t("Recent"),
        };
    }

    /** The channel pop-up's tabs. */
    private LinearLayout tabRow(LinearLayout parent, java.util.function.IntConsumer onTab) {
        return tabRow(parent, tabLabels(), onTab);
    }

    /**
     * Tabs, in a row of chips like the filters under them. Only the open tab shows its name beside its icon (the
     * label's part before its first space), so all fit beside each other in any language; every tab's name is its
     * description (read out, and shown in the hints while it has the highlight).
     */
    private LinearLayout tabRow(LinearLayout parent, String[] labels, java.util.function.IntConsumer onTab) {
        LinearLayout row = browseChipRow(parent);
        setChipRowVisible(row, true);
        ((LinearLayout.LayoutParams) ((View) row.getParent()).getLayoutParams()).bottomMargin = dp(4);
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            TextView t = browseChip(row, "tab" + i, labels[i], false, () -> onTab.accept(tab)); // tabs look like the filters under them
            t.setContentDescription(labels[i]);
            selectTab(t, false);
        }
        return row;
    }

    /** Opens one tab of a row made by tabRow and closes the others; only the two that change are touched. */
    private static void openTab(ViewGroup tabs, int open) {
        for (int i = 0; i < tabs.getChildCount(); i++) selectTab(tabs.getChildAt(i), i == open);
    }

    /**
     * The name of the tab of {@code tabs} that has the highlight, for the hints (only the open tab shows its name
     * itself), or null when the highlight is elsewhere. The pop-up and the globe's explored list show it.
     */
    private static String tabName(View f, ViewGroup tabs) {
        return f != null && f.getParent() == tabs ? f.getContentDescription().toString() : null;
    }

    /** Opens or closes a tab's look: chosen, it shows its name beside its icon; else the icon alone. */
    private static void selectTab(View tab, boolean selected) {
        tab.setSelected(selected);
        showName(tab, selected);
    }

    /** Random on Search & browse (its only place, owner 2026-12-17): one of what its search and filters leave. */
    private void playRandomHere() {
        boolean searched = !filterQuery(false).isEmpty();
        if (randomFromPopular(radioMode, searched)) playRandomStation(shown);
        else if (loadingMore && shown.isEmpty()) randomWhenLoaded = loadToken; // the stations arrive a moment later
        else playRandom(shown);
    }

    /** The list load Random waits for (its loadToken), or -1. */
    private int randomWhenLoaded = -1;

    /** Plays something from the list just loaded, when Random was chosen while it loaded. */
    private void randomOnceLoaded(int token) {
        if (randomWhenLoaded != token) return;
        randomWhenLoaded = -1;
        playRandom(shown);
    }

    /** The next shown chip or tab to the right (or left) of {@code f} in its row, or null at the end. */
    private static View besideAlongRow(View f, boolean right) {
        if (f == null || !(f.getParent() instanceof ViewGroup)) return null;
        ViewGroup row = (ViewGroup) f.getParent();
        for (int i = row.indexOfChild(f) + (right ? 1 : -1); i >= 0 && i < row.getChildCount(); i += right ? 1 : -1) {
            if (row.getChildAt(i).getVisibility() == View.VISIBLE) return row.getChildAt(i);
        }
        return null;
    }

    /**
     * ← → ↑ ↓ on the single icon/search row above the list; → at the end goes to full screen.
     */
    private boolean browseBarKey(int k, boolean down, int repeat) {
        View f = getCurrentFocus();
        if (fullscreen || f == null || f == channelList || !isInside(f, midPane)) return false;
        if (f == emptyText) { // "nothing found": ▲ goes up to the search and filters, ▼ and ▶ have nowhere to go
            if (k == KeyEvent.KEYCODE_DPAD_UP && down && browseBar.getVisibility() == View.VISIBLE) browseFilterTarget().requestFocus();
            return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_RIGHT;
        }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return true; // single row above the list: nothing further up
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (f == searchBox || f == searchChip || isInside(f, browseBar)) {
                    if (down && channelAdapter.getCount() > 0) channelList.requestFocus();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                boolean right = k == KeyEvent.KEYCODE_DPAD_RIGHT;
                View next = null;
                if (f == searchBox) {
                    if (!right || searchBox.getSelectionEnd() < searchBox.length()) return false;
                    next = firstFilterChip(false);
                } else {
                    next = besideAlongRow(f, right);
                    if (!right && next == null && onSearchPage()
                            && (f.getParent() == browseCountryRow || f.getParent() == recentSearchRow)) {
                        if (down) focusInlineSearch(false);
                        return true;
                    }
                }
                if (next != null) {
                    if (down) next.requestFocus();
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

        splitPickerTitle = marquee(titleText(true), true);
        splitPickerCount = text(ROW_SP, MUTED, false); // as the list's count on the browse screen
        splitPickerCount.setSingleLine(true);
        splitPickerCount.setPadding(dp(12), 0, 0, 0);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(splitPickerTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        titleRow.addView(splitPickerCount, new LinearLayout.LayoutParams(WRAP, WRAP));
        panel.addView(titleRow);

        splitPickerKeys = hintText();
        showSplitPickerKeys(null);
        panel.addView(splitPickerKeys);

        splitPickerTabs = tabRow(panel, this::selectSplitPickerTab);

        LinearLayout pickerChipsWrap = searchRow(true, 190);
        splitPickerSearch.setOnFocusChangeListener((v, has) -> {
            if (has || !splitPickerShowing() || splitPickerChannels.isEmpty()) return;
            rememberSearch(splitPickerSearch.getText().toString(), true);
        });
        splitPickerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                syncSearchChip(true);
                if (!splitPickerShowing()) return;
                if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
                pendingSplitSearch = () -> {
                    pendingSplitSearch = null;
                    if (splitPickerShowing()) refreshSplitPickerList();
                };
                ui.postDelayed(pendingSplitSearch, splitPickerRadio ? 900 : 300);
            }
        });
        splitPickerFilterRow = browseChipRow(pickerChipsWrap);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        rlp.bottomMargin = dp(8);
        panel.addView(splitPickerSearchRow, rlp);

        FrameLayout listWrap = new FrameLayout(this);
        splitPickerList = list(); // as in Search & browse
        fadeEdges(splitPickerList, 40);
        splitPickerList.setChoiceMode(ListView.CHOICE_MODE_NONE);
        splitPickerEmpty = text(ROW_SP, MUTED, false); // as Search & browse's
        splitPickerEmpty.setGravity(Gravity.CENTER);
        splitPickerEmpty.setText(I18n.t("No channels here."));
        splitPickerList.setEmptyView(splitPickerEmpty);
        splitPickerAdapter = new ChannelAdapter(true);
        splitPickerList.setAdapter(splitPickerAdapter);
        splitPickerAdapter.registerDataSetObserver(new DataSetObserver() {
            @Override public void onChanged() { // another tab, or a list to go to
                if (isInside(getCurrentFocus(), splitPickerOverlay)) showSplitPickerKeys(getCurrentFocus());
            }
        });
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

    /** The pop-up's keys, and the name of the tab with the highlight (tabName). */
    private TextView splitPickerKeys;

    private void showSplitPickerKeys(View f) {
        boolean search = f != null && (f == splitPickerSearch || f == splitPickerSearchChip), filter = f != null && isInside(f, splitPickerFilterRow);
        if (search) {
            showKeys(splitPickerKeys, KeyHints.row(I18n.t("OK  ·  search"), I18n.t("▶  ·  filters"),
                    splitPickerAdapter.getCount() == 0 ? null : I18n.t("▼  ·  results"), I18n.t("BACK  ·  close")));
            return;
        }
        if (filter) {
            showKeys(splitPickerKeys, KeyHints.row(
                    I18n.t("random".equals(f.getTag()) ? "OK  ·  play something from this list" : "OK  ·  choose"),
                    splitPickerTab == TAB_GROUPS ? null : I18n.t("◀ ▶  ·  other filters"),
                    splitPickerAdapter.getCount() == 0 ? null : I18n.t("▼  ·  results"), I18n.t("BACK  ·  close")));
            return;
        }
        String tab = tabName(f, splitPickerTabs);
        // On a tab, its name takes the place of the list's letter jumps: the keys keep their lines, nothing moves.
        showKeys(splitPickerKeys, KeyHints.row(tab, I18n.t("◀ ▶  switch tab  ·  OK  select  ·  BACK  go back"),
                tab != null || !jumpsByLetter(splitPickerList) ? null : I18n.t("Hold ▲ ▼  ·  jump by letter")));
    }

    /** Shows the keys for where the highlight is now. Fewer keep the height there was, so that nothing near them moves. */
    private static void showKeys(TextView view, CharSequence keys) {
        if (view.getHeight() > view.getMinHeight()) view.setMinHeight(view.getHeight());
        UiWrites.setIfChanged(view, keys);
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
        pickerSearchExpanded = false;
        setPickerQuery("");
        selectSplitPickerTab(0);
        // Start on the channel that's playing, when it's in the list.
        if (!adding && shownCh != null) {
            int at = indexOfKey(splitPickerChannels, shownCh.key());
            if (at >= 0) splitPickerList.setSelection(at);
        }
        splitPickerOverlay.setVisibility(View.VISIBLE);
        placeHealth();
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
        placeHealth();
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
        if (tab == TAB_BROWSE) pickerSearchExpanded = false;
        openTab(splitPickerTabs, tab);
        refreshSplitPickerList();
        restorePickerPosition();
    }

    private void restorePickerPosition() {
        if (splitPickerAdapter.getCount() == 0) return;
        ListCursor previous = pickerPositions.get(splitPickerTab);
        splitPickerList.setSelection(previous == null ? 0 : previous.resolve(splitPickerCountries, splitPickerChannels));
    }

    private int nextSplitPickerTab(int from, boolean right) {
        return (from + (right ? 1 : TAB_COUNT - 1)) % TAB_COUNT;
    }

    /** Typing in the pop-up starts empty, as in Search & browse; the last one stays in Recent searches. */
    private void focusPickerSearch() {
        setSearchExpanded(true, true);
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

    private View pickerFilterTarget(View otherwise) {
        return filterBarTarget(true, otherwise);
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

    /** What the pop-up is for; the channel playing is named on the options pop-up it opens from (owner, 2026-12-16). */
    private void updatePickerTitle() {
        // Named and marked as the options row that opens it.
        UiWrites.setIfChanged(splitPickerTitle, option(splitPickerRadio ? "Change station"
                : splitPickerAdding ? "Add stream" : "Change channel"));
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
        String q = searching ? splitPickerSearch.getText().toString().trim() : "";
        final int load = ++splitPickerLoad;
        if (splitPickerTab == TAB_GROUPS) {
            updatePickerTitle();
            String name = openGroupName(true);
            fillGroupRow(name, true);
            splitPickerChannels.addAll(groupChannels(name, true));
            UiWrites.setIfChanged(splitPickerEmpty, nothingInGroup(name, splitPickerRadio));
            splitPickerAdapter.notifyDataSetChanged();
            applySearchRowVisibility(true);
            return;
        }
        if (splitPickerRadio) {
            if (searching) radioFilterChips(splitPickerFilterRow, true);
            applySearchRowVisibility(true);
            refreshRadioPicker(q, load);
            return;
        }
        updatePickerTitle();
        UiWrites.setIfChanged(splitPickerEmpty, I18n.t("No channels here."));
        TvRepository.Data d = tv.data();
        if (!searching) {
            UiWrites.setIfChanged(splitPickerEmpty, nothingRecent(false));
            splitPickerChannels.addAll(recents.list(false, recentLimit()));
            leaveOutPlaying(splitPickerChannels);
        } else if (d == null) {
            UiWrites.setIfChanged(splitPickerEmpty, I18n.t("Loading…"));
        } else {
            BrowseResult found = browseResult(d, q, true);
            splitPickerCountries.addAll(found.rows);
            splitPickerChannels.addAll(found.channels);
            I18n.sortByName(splitPickerChannels);
            fillBrowseChips(d, found, true);
            if (!q.isEmpty()) UiWrites.setIfChanged(splitPickerEmpty, I18n.f("No channels or countries match “%s”.", q));
        }
        splitPickerAdapter.notifyDataSetChanged();
        applySearchRowVisibility(true);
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
            UiWrites.setIfChanged(splitPickerEmpty, I18n.t("Loading…"));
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
                        List<Channel> merged = withPageAToZ(splitPickerChannels, matches);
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
                    if (splitPickerShowing()) UiWrites.setIfChanged(splitPickerEmpty, I18n.t("No stations here."));
                });
            });
            return;
        }
        splitPickerChannels.addAll(recents.list(true, recentLimit()));
        UiWrites.setIfChanged(splitPickerEmpty, nothingRecent(true));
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

    /**
     * BACK in full screen: closes the info first, then goes back to the page it came from. Multi-view goes back
     * too, its streams all kept, side by side in the preview.
     */
    private void backFromFullscreen() {
        if (backClosesInfo(multiView(), infoBar.getVisibility() == View.VISIBLE)) dismissInfo();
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
            // Holding ▲ ▼ jumps by letter: the Guide's channels are from A to Z.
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
                    // Held, it hops on at a pace the eye can follow.
                    if (down && (e.getRepeatCount() == 0 || e.getEventTime() - globeHoppedAt >= GLOBE_HOP_MS)) {
                        globeHoppedAt = e.getEventTime();
                        globe.move(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_DOWN ? 2 : 3);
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
        if (statsShowing() && !menuHasFocus() && k != KeyEvent.KEYCODE_SEARCH) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (!statsRecap && !listFromMenu) return super.dispatchKeyEvent(e); // leaves WorldTV, as from a list
                if (up) {
                    if (statsRecap) showStats(); // from the recap, back to the main page
                    else backToMenu();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (down && e.getRepeatCount() == 0) backToMenu();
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
        // The open menu lies over that column, so ◀ ▶ and ▲ from its top are fixed too: the nearest view is often under it.
        if (!fullscreen && !splitPickerShowing() && isArrow(k) && menuHasFocus()) {
            boolean first = down && e.getRepeatCount() == 0;
            if (!leftList.hasFocus()) {
                // The switch is the top of the screen; ↓ goes back to the menu, ← → move between TV and Radio.
                if (first && k == KeyEvent.KEYCODE_DPAD_DOWN) focusLeft();
                else if (first && k == KeyEvent.KEYCODE_DPAD_LEFT) modeTv.requestFocus();
                else if (first && k == KeyEvent.KEYCODE_DPAD_RIGHT && modeTv.hasFocus()) modeRadio.requestFocus();
                else if (first && k == KeyEvent.KEYCODE_DPAD_RIGHT) enterList(true);
                return true; // the rest of a held ↑ stays on the switch
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP && leftList.getSelectedItemPosition() <= 0 && e.getRepeatCount() == 0) {
                if (down) focusSwitch();
                return true;
            }
            // Nor is there anything below it: the nearest view would be a row of Stats, further down its page.
            if (k == KeyEvent.KEYCODE_DPAD_DOWN && leftList.getSelectedItemPosition() >= groups.size() - 1) return true;
        }

        // Holding ↑ in the menu jumps straight to the TV / Radio switch; holding ↑ ↓ in a list, by letter.
        if (k == KeyEvent.KEYCODE_DPAD_UP && down && !fullscreen && e.getRepeatCount() > 0 && leftList.hasFocus()) {
            if (e.getRepeatCount() == 1) {
                // Park the menu highlight at its top (Search, Groups, Recent, …).
                leftList.setSelection(0);
                focusSwitch();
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
                    boolean right = k == KeyEvent.KEYCODE_DPAD_RIGHT;
                    View next = besideAlongRow(f, right);
                    if (next != null) {
                        next.requestFocus();
                    } else if (!right && splitPickerTab == TAB_BROWSE) {
                        focusInlineSearch(true);
                    }
                }
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) splitPickerTabs.getChildAt(splitPickerTab).requestFocus();
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down && splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_LEFT
                    && splitPickerSearch.getSelectionStart() == 0 && splitPickerSearch.getSelectionEnd() == 0) {
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_RIGHT
                    && splitPickerSearch.getSelectionEnd() >= splitPickerSearch.length()) {
                View first = firstFilterChip(true);
                if (down && first != null) first.requestFocus();
                return true;
            }
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) backFromSplitPicker();
                return true;
            }
            if (f != splitPickerSearch && (f == null || !isInside(f, splitPickerTabs))
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int next = nextSplitPickerTab(splitPickerTab, k == KeyEvent.KEYCODE_DPAD_RIGHT);
                    selectSplitPickerTab(next);
                }
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs)
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int next = nextSplitPickerTab(splitPickerTabs.indexOfChild(f), k == KeyEvent.KEYCODE_DPAD_RIGHT);
                    splitPickerTabs.getChildAt(next).requestFocus();
                    showSplitPickerTab(next);
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_SEARCH) {
                if (down && e.getRepeatCount() == 0) {
                    if (splitPickerTab != TAB_BROWSE) showSplitPickerTab(TAB_BROWSE);
                    focusPickerSearch();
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
            // Holding ↑ ↓ jumps by letter where the tab's list is from A to Z, as in the channel list.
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
                if (splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs) && k == KeyEvent.KEYCODE_DPAD_DOWN && down) {
                if (splitPickerTab == TAB_BROWSE) {
                    pickerFilterTarget(splitPickerSearch).requestFocus();
                } else {
                    pickerFilterTarget(splitPickerAdapter.getCount() > 0 ? splitPickerList : f).requestFocus();
                }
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
                        else if (paused) togglePause(KeyEvent.KEYCODE_MEDIA_PLAY); // many remotes have no Play key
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
        // ↑ from the top of Search & browse or Groups focuses the single icon/search row above the list.
        if (k == KeyEvent.KEYCODE_DPAD_UP && channelList.hasFocus() && channelList.getSelectedItemPosition() <= 0) {
            if (down && browseBar.getVisibility() == View.VISIBLE) {
                browseFilterTarget().requestFocus();
            }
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
            if (down && e.getRepeatCount() == 0) enterList(true);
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
            if (down && e.getRepeatCount() == 0) {
                if (statsShowing()) closeStats();
                openSearch(true);
            }
            return true;
        }
        // Nothing is left of the menu, so ← stays put there.
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && leftList.hasFocus()) return true;
        // BACK closes the open menu, and opens it from a list it led to; otherwise BACK leaves WorldTV (onBackPressed).
        if (k == KeyEvent.KEYCODE_BACK && menuHasFocus()) {
            if (up) {
                enterList(false);
                if (menuHasFocus()) {
                    if (browseBar.getVisibility() == View.VISIBLE) browseFilterTarget().requestFocus();
                    else emptyText.requestFocus(); // the list is empty: fold the menu without losing midPane focus
                }
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK && listFromMenu) {
            if (up) backToMenu();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // The BACK key is handled screen by screen in dispatchKeyEvent and only gets here with nothing to go back to, to leave
        // WorldTV. Going back any other way (a voice command, accessibility) takes that same path, one screen at a time.
        if (replayingBack) return; // nothing took it: stay
        if (!overlayOverStats() && !(statsShowing() && statsRecap) && !fullscreen && !menuHasFocus() && !listFromMenu) {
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

    /** Spreads the left menu's rows evenly over the list's height, so the menu fills its pane. */
    private void fitMenu() {
        if (refitMenu()) groupAdapter.notifyDataSetChanged();
    }

    /** Works out the row height again and gives it to Settings' section list too; true when it changed. */
    private boolean refitMenu() {
        int row = menuRowPx();
        if (row == menuRowPx) return false;
        menuRowPx = row;
        for (TextView t : settingsNavItems) menuRow(t);
        return true;
    }

    /** The gap between entries in the left menu and Settings' section list. */
    private static final int MENU_GAP_DP = 3;
    /** How far in an entry's icon starts. */
    private static final int MENU_ROW_SIDE = 10;

    /** An entry of the left menu or of Settings' section list: one height and padding for both. */
    private void menuRow(View row) {
        menuRow(row, dp(MENU_ROW_SIDE));
    }

    private void menuRow(View row, int side) {
        int pad = menuRowPx > 0 ? 0 : dp(7);
        row.setPadding(side, pad, side, pad); // asks for a new layout only when it changes
        if (row.getMinimumHeight() != menuRowPx) row.setMinimumHeight(menuRowPx); // which always would
    }

    /** The left menu's row height: its share of the list, or 0 (rows keep their own height) when too short for a line. */
    private int menuRowPx() {
        int rows = groups.size();
        int row = MenuFit.rowPx(leftList.getHeight() - leftList.getPaddingTop() - leftList.getPaddingBottom()
                - leftList.getDividerHeight() * Math.max(0, rows - 1), rows);
        menuPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MENU_SP, getResources().getDisplayMetrics()));
        return MenuFit.orNatural(row, menuPaint.getFontMetricsInt(null));
    }

    /** Measures the menu's text for menuRowPx(), each time the list's height changes. */
    private final Paint menuPaint = new Paint();

    /** The keys on the globe's list of countries you explored, each a line of its own. */
    static String[] exploredKeys() {
        return new String[]{I18n.t("▲ ▼  next country"), I18n.t("▲ at the top  ·  TV or radio"),
                I18n.t("OK  what you played there   ·   BACK  close")};
    }

    /** The Guide's note under its keys. */
    static String guideNote() {
        return I18n.t("Only streams with a published program guide are listed.");
    }

    /** A channel's or station's mark: beside its name, and in its logo's place when it has none. */
    static String kindIcon(boolean radio) {
        return radio ? "📻" : "📺";
    }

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
                l.setBackground(itemBackground(MENU_ON));
                TextView label = text(MENU_SP, TEXT, true);
                marquee(label, false);
                TextView count = text(14, MENU_MUTED, false);
                count.setPadding(dp(10), 0, 0, 0); // a gap where a long, scrolling name meets the count
                l.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
                l.addView(count);
                h = new TextView[]{label, count};
                l.setTag(h);
                row = l;
            } else {
                h = (TextView[]) row.getTag();
            }
            // Once fitted, a row is its share of the list's height with the text centred in it.
            menuRow(row, leftCollapsed ? 0 : dp(MENU_ROW_SIDE)); // folded, the icon gets the rail's whole width
            UiWrites.setIfChanged(h[0], leftCollapsed ? g.icon() : g.label); // folded: a rail of icons
            int n = leftCollapsed ? 0 : countOf(g, radioMode);
            UiWrites.setIfChanged(h[1], n > 0 ? String.valueOf(n) : "");
            h[1].setVisibility(n > 0 ? View.VISIBLE : View.GONE); // its gap would squeeze the rail's icon
            h[0].setGravity(leftCollapsed ? Gravity.CENTER : Gravity.START | Gravity.CENTER_VERTICAL);
            return row;
        }
    }

    private static final class ChannelHolder {
        TextView number, name, meta, star;
        ImageView logo;
    }

    /** The channel rows, with any countries and categories found above them: on the main page and in the pop-up. */
    private final class ChannelAdapter extends BaseAdapter {
        private final boolean pop;

        ChannelAdapter(boolean pop) {
            this.pop = pop;
        }

        @Override
        public void notifyDataSetChanged() {
            super.notifyDataSetChanged();
            if (pop) UiWrites.setIfChanged(splitPickerCount, listCount(splitPickerCountries, splitPickerChannels));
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
                l.setBackground(itemBackground(PANEL2));
                h = new ChannelHolder();
                h.number = text(13, MUTED, false);
                h.number.setMinWidth(dp(36));
                l.addView(h.number);
                h.logo = rowLogo();
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60), dp(36));
                lp.rightMargin = dp(12);
                l.addView(h.logo, lp);
                TextView[] texts = rowTexts(l, MUTED);
                h.name = marquee(texts[0], false);
                h.meta = marquee(texts[1], false);
                h.star = text(14, TEXT, false);
                h.star.setPadding(dp(8), 0, 0, 0);
                l.addView(h.star);
                l.setTag(h);
                row = l;
            } else {
                h = (ChannelHolder) row.getTag();
            }
            Channel c = channels().get(position);
            UiWrites.setIfChanged(h.number, String.valueOf(position + 1));
            boolean playing = playingRow(c);
            UiWrites.setIfChanged(h.name, playing ? "▶  " + c.name : c.name);
            UiWrites.setIfChanged(h.meta, c.meta());
            UiWrites.setIfChanged(h.star, channelGroups.contains(c.key()) ? "📁" : "");
            images.load(c.logo, h.logo, ImageLoader.TILE_PX, kindIcon(c.radio));
            return row;
        }

        private View countryRow(Group g, View convertView) {
            TextView[] h;
            View row = convertView;
            if (row == null) {
                LinearLayout l = cardRow();
                l.setBackground(listCard());
                h = rowTexts(l, MUTED);
                marquee(h[0], false);
                marquee(h[1], false);
                rowValue(l, ACCENT).setText("›");
                l.setTag(h);
                row = l;
            } else {
                h = (TextView[]) row.getTag();
            }
            UiWrites.setIfChanged(h[0], g.label);
            if (g.type == Group.ADD_CUSTOM) {
                UiWrites.setIfChanged(h[1], addCustomHint());
            } else {
                boolean radioList = isRadioList(pop);
                int n = countOf(g, radioList);
                UiWrites.setIfChanged(h[1], I18n.t(g.type == Group.CATEGORY ? "Category" : "Country") + Channel.KINDS
                        + (n > 0 ? I18n.count(n, radioList) + Channel.KINDS : "") + I18n.t("OK to open"));
            }
            return row;
        }
    }
}
