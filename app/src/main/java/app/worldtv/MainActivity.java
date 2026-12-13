package app.worldtv;

import static app.worldtv.Channel.norm;
import static app.worldtv.RadioGenres.RADIO_GENRES;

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
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.ExoPlayer;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * WorldTV: a remote-friendly live TV + radio guide for Google TV / Android TV and Fire TV.
 * Left: TV/Radio switch and countries/categories. Middle: channels. Right: live preview.
 */
@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {

    static final int BG = 0xFF0D1117, PANEL = 0xFF161B22, PANEL2 = 0xFF243042, ACCENT = 0xFF3B82F6,
            TEXT = 0xFFE6EDF3, MUTED = 0xFF8B949E, GOLD = 0xFFF5C451, LOGO_BG = 0xFFDCE1E8;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final String PLAYER_UA = "WorldTV/1.0 (Linux; Android TV) Media3";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newFixedThreadPool(3);
    private final Random random = new Random();

    private SharedPreferences prefs, statePrefs;
    private TvRepository tv;
    private RadioRepository radio;
    private Favorites favorites;
    private Recents recents;
    private Customs customs;
    private Stats stats;
    private Channel countedChannel; // what play time is currently being counted for
    private long countingSince;
    private boolean recorded; // whether the current channel has been added to Recent yet
    private ImageLoader images;
    private ExoPlayer player;

    private boolean radioMode, fullscreen, tvLoading, stopped, paused, failed, resumedLast, centerLongHandled;
    private BackupRestore backupRestore;
    private boolean backupRestoringRemote;
    private BroadcastReceiver installReceiver;
    private int activeInstallSessionId = -1;
    private Runnable pendingAutoSkip, pendingSplitSearch;
    private List<Group> groups = new ArrayList<>();
    private List<Channel> shown = new ArrayList<>();
    // Countries listed above the channels in search results. Channel rows in channelList
    // start after these, so list positions are offset by shownCountries.size().
    private List<Group> shownCountries = new ArrayList<>();
    private boolean focusChannelsWhenLoaded;
    private Group currentGroup;
    private String resultsTitle = "";
    // Category filter for a country's list: countryAll is the whole list, shown the filtered view.
    private List<Channel> countryAll;
    private String filterKey; // null = all categories
    private HorizontalScrollView chipScroll;
    private LinearLayout chipRow;
    private boolean loadingMore, globeLoading;
    private volatile int loadToken;

    private List<Channel> playlist = new ArrayList<>();
    private int playIndex = -1, sourceIndex;
    private Channel current;
    private List<Channel> prevPlaylist;
    private int prevPlayIndex = -1;
    private Channel prevChannel;
    private String nowPlayingTrack; // live ICY / stream track title for radio
    private int zapDirection, zapSkips;
    private static final int MAX_ZAP_SKIPS = 15;
    private int videoW, videoH;
    private float videoPar = 1f;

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
    private int choiceReturnRow = -1;

    // Multi-view (2 to 4 channels playing simultaneously)
    private static final int MAX_SPLIT = 4;
    private PaneView mainPane;
    private Player.Listener mainListener;

    private boolean multiView() { return splitCount > 1; }
    private int splitCount = 1; // 1 = normal, 2 = side-by-side, 3 = 3-pane, 4 = 2x2 quad
    private int splitActive;    // 0 = main playerBox, 1..3 = extraPanes[0..2]
    private final MultiLayout multiLayout = new MultiLayout();
    private final ExtraPane[] extraPanes = new ExtraPane[MAX_SPLIT - 1];
    private TextView splitMainBadge;
    private LinearLayout splitBar;
    private TextView splitHint;
    private boolean centerDownSeen;
    private Drawable badgeBgActive, badgeBgIdle;
    private SplitOutline splitOutline;

    // Multi-view channel picker (OK on any pane to quickly swap its stream)
    private FrameLayout splitPickerOverlay;
    private TextView splitPickerTitle;
    private LinearLayout splitPickerTabs;
    private EditText splitPickerSearch;
    private ListView splitPickerList;
    private TextView splitPickerEmpty;
    private boolean splitPickerAdding;
    private int splitPickerTab; // 0 = Current list, 1 = Favorites, 2 = Recent, 3 = Countries
    private Group splitPickerCountry; // non-null when drilling into a country in tab 3
    private final List<Channel> splitPickerChannels = new ArrayList<>();
    private final List<Group> splitPickerCountries = new ArrayList<>();
    private BaseAdapter splitPickerAdapter;
    // Filters for the picker: a category and/or a country, across every TV channel (kept between openings).
    private LinearLayout splitPickerFilterRow;
    private TextView splitPickerCatBtn, splitPickerCountryBtn, splitPickerClearBtn;
    private String splitPickerCat;               // category id, or null for all
    private Group splitPickerCountryFilter;      // country, or null for all
    private int splitPickerChoosing;             // 0 = channels, 1 = choosing a category, 2 = choosing a country
    private final List<Group> splitPickerOptions = new ArrayList<>();

    // Backup & restore overlay
    private FrameLayout backupOverlay;
    private TextView backupUrlText, backupStatusText;
    private EditText backupRemoteInput;
    private TextView backupRestoreButton, backupCloseButton;
    private BackupServer backupServer;

    private FrameLayout root, playerBox;
    private LinearLayout browse, infoBar;
    private ListView leftList, channelList;
    private TextView middleCount;
    private LinearLayout leftPane, midPane, rightPane;
    private boolean leftCollapsed;
    private TextView modeTv, modeRadio, searchButton, globeButton, globeName, globeMeta, middleTitle, emptyText, nowName, nowMeta, statusText, infoName, infoMeta, infoHint;
    private EditText searchBox;
    // Search & browse (TV): chip rows under the search box; the country and category narrow the results.
    private LinearLayout browseBar, recentSearchRow, browseCountryRow, browseCategoryRow;
    private String browseCountry, browseCategory;
    private boolean browseCountryList;
    private static final int MAX_RECENT_SEARCHES = 8;
    private FrameLayout globeOverlay;
    private GlobeView globe;
    private View previewSlot;
    private SurfaceView surface;
    private ImageView audioLogo;
    private TextView captionView;
    private View videoCover;
    private ProgressBar spinner;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;

    private final Runnable hideInfo = () -> setInfoVisible(false);
    private final StallWatch mainStall = new StallWatch();
    private final Runnable stallCheck = new Runnable() {
        @Override
        public void run() {
            stallTick(mainStall, player, this, MainActivity.this::failover);
        }
    };
    private Runnable pendingSearch;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        prefs = getSharedPreferences("worldtv", MODE_PRIVATE);
        statePrefs = getSharedPreferences("worldtv_state", MODE_PRIVATE);
        loadBrowse();
        tv = new TvRepository();
        radio = new RadioRepository();
        applyRefreshInterval();
        favorites = new Favorites(prefs);
        recents = new Recents(prefs);
        customs = new Customs(prefs);
        stats = new Stats(prefs);
        backupRestore = new BackupRestore(prefs, stats);
        images = new ImageLoader();
        I18n.set(setting("lang", "auto"));
        buildUi();
        setContentView(root);
        initPlayer();
        String start = setting("startMode", "last");
        radioMode = start.equals("radio") || (start.equals("last") && prefs.getBoolean("radioMode", false));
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
        if (stopped && !paused) {
            if (current != null && !failed) startSource();
            if (multiView()) {
                for (int i = 0; i < splitCount - 1 && i < extraPanes.length; i++) {
                    ExtraPane p = extraPanes[i];
                    if (p != null && p.channel != null && !p.failed) {
                        p.ensurePlayer();
                        p.startSource();
                    }
                }
                applyVolume();
            }
        }
        stopped = false;
        syncHealth();
        ui.removeCallbacks(statsTick);
        ui.postDelayed(statsTick, 30_000);
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopped = true;
        randomPlayback.cancel();
        ui.removeCallbacks(stallCheck);
        ui.removeCallbacks(radioStageTick);
        ui.removeCallbacks(hideInfo);
        ui.removeCallbacks(hideSplitBar);
        splitOutline.clear();
        hideSplitHud();
        syncHealth();
        cancelAutoSkip();
        for (ExtraPane p : extraPanes) {
            if (p != null) {
                p.cancelTimers();
                if (p.player != null) p.player.stop();
            }
        }
        recordPlayTime();
        stats.save();
        countingSince = 0; // the player stops below; nothing to count until it plays again
        ui.removeCallbacks(statsTick);
        if (player != null) player.stop();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (backupShowing()) hideBackup();
        else if (backupServer != null) backupServer.stop();
    }

    /** Adds the time since the last call to whatever was playing, then starts counting again if still playing. */
    private void recordPlayTime() {
        long now = SystemClock.elapsedRealtime();
        if (countingSince > 0 && countedChannel != null) stats.add(countedChannel, now - countingSince);
        Channel activeCh = current;
        ExoPlayer activePlayer = player;
        if (multiView() && splitActive > 0 && splitActive - 1 < extraPanes.length) {
            ExtraPane p = extraPanes[splitActive - 1];
            if (p != null && p.channel != null && p.player != null) {
                activeCh = p.channel;
                activePlayer = p.player;
            }
        }
        boolean playing = activePlayer != null && activePlayer.isPlaying() && activeCh != null;
        countingSince = playing ? now : 0;
        countedChannel = playing ? activeCh : null;
    }

    private void postUi(Runnable r) {
        ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            r.run();
        });
    }

    private void cancelAutoSkip() {
        if (pendingAutoSkip != null) {
            ui.removeCallbacks(pendingAutoSkip);
            pendingAutoSkip = null;
        }
    }

    private void updateKeepScreenOn() {
        boolean anyPlaying = player != null && player.isPlaying();
        if (!anyPlaying && multiView()) {
            for (int i = 0; i < splitCount - 1 && i < extraPanes.length; i++) {
                ExtraPane p = extraPanes[i];
                if (p != null && p.player != null && p.player.isPlaying()) {
                    anyPlaying = true;
                    break;
                }
            }
        }
        if (anyPlaying) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private final Runnable statsTick = new Runnable() {
        @Override
        public void run() {
            recordPlayTime();
            stats.save();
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
    protected void onDestroy() {
        super.onDestroy();
        if (installReceiver != null) {
            try {
                unregisterReceiver(installReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            installReceiver = null;
        }
        ui.removeCallbacksAndMessages(null);
        bg.shutdownNow();
        images.shutdown();
        if (player != null) player.release();
        for (ExtraPane p : extraPanes) if (p != null) p.release();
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

        // Left column: title with the 🔍 / 🌍 shortcuts, the TV / Radio switch, then countries/categories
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
        searchButton = modeButton("🔍");
        globeButton = modeButton("🌍");
        LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(dp(46), WRAP);
        h1.rightMargin = dp(6);
        header.addView(searchButton, h1);
        header.addView(globeButton, new LinearLayout.LayoutParams(dp(46), WRAP));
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

        chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setClipToPadding(false);
        chipScroll.setPadding(dp(2), dp(2), dp(2), dp(2));
        chipRow = new LinearLayout(this);
        chipScroll.addView(chipRow);
        chipScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, WRAP);
        clp.bottomMargin = dp(8);
        mid.addView(chipScroll, clp);

        searchBox = new EditText(this);
        searchBox.setSingleLine(true);
        searchBox.setHint(I18n.t("Type a name…"));
        searchBox.setTextColor(TEXT);
        searchBox.setHintTextColor(MUTED);
        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        StateListDrawable sb = new StateListDrawable();
        sb.addState(new int[]{android.R.attr.state_focused}, round(PANEL, ACCENT, dp(2)));
        sb.addState(new int[]{}, round(PANEL, 0, 0));
        searchBox.setBackground(sb);
        searchBox.setVisibility(View.GONE);
        // Moving onto the box doesn't pop up the keyboard; OK does.
        searchBox.setShowSoftInputOnFocus(false);
        searchBox.setOnClickListener(v -> focusSearchBox());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.bottomMargin = dp(10);
        mid.addView(searchBox, slp);

        browseBar = vbox();
        recentSearchRow = browseChipRow();
        browseCountryRow = browseChipRow();
        browseCategoryRow = browseChipRow();
        browseBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(MATCH, WRAP);
        bblp.bottomMargin = dp(6);
        mid.addView(browseBar, bblp);

        FrameLayout listFrame = new FrameLayout(this);
        channelList = list();
        channelAdapter = new ChannelAdapter();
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
            if (isInside(now, midPane)) setLeftCollapsed(on("foldMenu", true));
            else if (isInside(now, leftPane)) setLeftCollapsed(false);
            updateHints(now);
        });

        // The guide preview and every full-screen tile use the same pane.
        mainPane = new PaneView();
        playerBox = mainPane.box;
        surface = mainPane.surface;
        videoCover = mainPane.cover;
        captionView = mainPane.captions;
        spinner = mainPane.spinner;
        statusText = mainPane.status;
        splitMainBadge = mainPane.badge;
        playerBox.setFocusable(false);
        audioLogo = new ImageView(this);
        audioLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        audioLogo.setVisibility(View.GONE);
        playerBox.addView(audioLogo, 2, new FrameLayout.LayoutParams(dp(80), dp(80), Gravity.CENTER));
        buildRadioStage();
        statusText.setVisibility(View.VISIBLE);
        statusText.setText(I18n.t("Pick a channel"));
        root.addView(playerBox, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START));
        buildSplitScreen();

        // Full-screen info bar
        infoBar = vbox();
        infoBar.setPadding(dp(56), dp(48), dp(56), dp(32));
        infoBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000}));
        infoName = marquee(text(26, Color.WHITE, true), true);
        infoMeta = marquee(text(16, 0xFFD0D7DE, false), true);
        infoMeta.setPadding(0, dp(4), 0, dp(8));
        infoHint = text(13, 0xFFA0A8B0, false);
        infoBar.addView(infoName);
        infoBar.addView(infoMeta);
        infoBar.addView(infoHint);
        setInfoVisible(false);
        root.addView(infoBar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        buildQuickMenu();

        // Behaviour
        modeTv.setOnClickListener(v -> switchMode(false));
        modeRadio.setOnClickListener(v -> switchMode(true));
        searchButton.setOnClickListener(v -> openSearch(false));
        globeButton.setOnClickListener(v -> showGlobe());

        // Moving through the menu only highlights entries; OK opens one.
        leftList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= groups.size()) return;
            Group g = groups.get(position);
            if (g.type == Group.RANDOM) { playRandom(); return; }
            if (g.type == Group.REFRESH) { refresh(); return; }
            if (g.type == Group.GLOBE) { showGlobe(); return; }
            if (g.type == Group.SETTINGS) { showSettings(); return; }
            if (g.type == Group.STATS) { showStats(); return; }
            if (g != currentGroup) openGroup(g);
            if (g.type == Group.SEARCH) {
                enterBrowse();
            } else if (!shown.isEmpty()) {
                channelList.requestFocus();
            } else if (radioMode && (g.type == Group.COUNTRY || g.type == Group.POPULAR)) {
                focusChannelsWhenLoaded = true; // radio lists arrive a moment later
            }
        });

        channelList.setOnItemClickListener((parent, view, position, id) -> {
            int nc = shownCountries.size();
            if (position < nc) {
                Group g = shownCountries.get(position);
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
                if (s.length() > 0) browseCountryList = false;
                if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
                final String q = s.toString();
                pendingSearch = () -> runSearch(q);
                ui.postDelayed(pendingSearch, radioMode ? 900 : 300);
            }
        });
        searchBox.setOnEditorActionListener((v, actionId, event) -> {
            if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
            rememberSearch(searchBox.getText().toString());
            runSearch(searchBox.getText().toString());
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
            if (channelAdapter.getCount() > 0) channelList.requestFocus();
            else focusChannelsWhenLoaded = true; // radio results arrive later
            return true;
        });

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
        playerBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.post(this::fitVideo));
    }

    private boolean listLongHandled;

    /** Holding OK on a row: in My channels / My stations it removes the entry; elsewhere it's a favorite. */
    private void longPressRow(int position) {
        int i = position - shownCountries.size();
        if (i < 0 || i >= shown.size()) return;
        if (currentGroup != null && currentGroup.type == Group.CUSTOM) removeCustom(shown.get(i));
        else toggleFavorite(shown.get(i));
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
            h.add("→  ·  go into the list");
            h.add("Hold ↑  ·  jump to the TV / Radio switch");
            h.add("BACK  ·  exit");
        } else if (f == modeTv || f == modeRadio) {
            h.add("OK  ·  switch between TV and Radio");
            h.add("↑  ·  🔍 search and 🌍 globe");
            h.add("↓  ·  back to the menu");
        } else if (f == searchButton || f == globeButton) {
            h.add(f == searchButton ? "OK  ·  search" : "OK  ·  open the globe");
            h.add("↓  ·  TV / Radio switch");
        } else if (f == searchBox) {
            h.add("OK  ·  search");
            h.add("Type a name, then ✓ on the keyboard");
            h.add("↓  ·  results");
            h.add(leftCollapsed ? "←  ·  show the menu" : "←  ·  back to the menu");
        } else if (f != null && f.getParent() == recentSearchRow) {
            h.add("OK  ·  search again");
            h.add("Hold OK  ·  remove");
            h.add("↓  ·  results");
        } else if (f != null && (f.getParent() == browseCountryRow || f.getParent() == browseCategoryRow)) {
            h.add(f.getParent() == browseCountryRow ? "← →  ·  pick a country" : "← →  ·  pick a category");
            h.add("OK  ·  narrow the results");
            h.add("↓  ·  results");
        } else if (f != null && f.getParent() == chipRow) {
            h.add("← →  ·  pick a category");
            h.add("OK  ·  show only this category");
            h.add("↓  ·  back to the list");
        } else {
            // The channel / station list (also the default before anything has focus).
            boolean custom = currentGroup != null && currentGroup.type == Group.CUSTOM;
            h.add("OK  ·  play, then full screen");
            if (current != null) h.add("→  ·  full screen");
            h.add(custom ? "Hold OK  ·  remove from this list" : "Hold OK  ·  add / remove favorite");
            if (chipScroll.getVisibility() == View.VISIBLE || browseBar.getVisibility() == View.VISIBLE) {
                h.add("↑ at the top  ·  category filters");
            }
            h.add("Hold ↑  ·  top of the list");
            h.add(leftCollapsed ? "←  ·  show the menu" : "←  ·  back to the menu");
            // ↑ ↓ to change channel is shown on the full-screen info bar itself.
        }
        StringBuilder sb = new StringBuilder();
        for (String line : h) sb.append(sb.length() > 0 ? "\n" : "").append(I18n.t(line));
        hintsView.setText(bigArrows(sb));
    }

    /**
     * The arrow characters in on-screen instructions are small in the system font; draw them larger. The
     * line height is left alone, so lines with arrows are spaced like the others.
     */
    private static CharSequence bigArrows(CharSequence s) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(s);
        for (int i = 0; i < b.length(); i++) {
            if ("←→↑↓".indexOf(b.charAt(i)) >= 0) {
                b.setSpan(new BigGlyphSpan(), i, i + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return b;
    }

    private static final class BigGlyphSpan extends android.text.style.ReplacementSpan {
        private static final float SCALE = 1.45f;

        @Override
        public int getSize(android.graphics.Paint paint, CharSequence text, int start, int end,
                           android.graphics.Paint.FontMetricsInt fm) {
            float size = paint.getTextSize();
            paint.setTextSize(size * SCALE);
            float w = paint.measureText(text, start, end);
            paint.setTextSize(size);
            return (int) Math.ceil(w);
        }

        @Override
        public void draw(android.graphics.Canvas canvas, CharSequence text, int start, int end, float x,
                         int top, int y, int bottom, android.graphics.Paint paint) {
            // Centre the bigger arrow on the middle of an "x" in the surrounding text, measured in this
            // font: a fixed nudge left it low on some TVs.
            float size = paint.getTextSize();
            android.graphics.Rect xb = new android.graphics.Rect(), ab = new android.graphics.Rect();
            paint.getTextBounds("x", 0, 1, xb);
            paint.setTextSize(size * SCALE);
            paint.getTextBounds(text.toString(), start, end, ab);
            float shift = xb.isEmpty() || ab.isEmpty() ? 0 : xb.exactCenterY() - ab.exactCenterY();
            canvas.drawText(text, start, end, x, y + shift, paint);
            paint.setTextSize(size);
        }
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

    /** Moves focus to the left menu, unfolding it first if it is hidden. */
    /** Back to the menu from the list or full screen, with the highlight on the entry that is open. */
    private void backToMenu() {
        int pos = currentGroup == null ? -1 : groups.indexOf(currentGroup);
        if (pos >= 0) leftList.setSelection(pos);
        focusLeft();
    }

    private boolean anyOverlayShowing() {
        return settingsShowing() || statsShowing() || globeShowing() || updatePopupShowing()
                || addCustomShowing() || backupShowing() || randomPickerShowing()
                || quickMenuShowing() || splitPickerShowing();
    }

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
    private final java.util.Set<View> settingsValueRows = new java.util.HashSet<>();
    private int settingsSectionIndex;
    private final List<View> settingsFocusRows = new ArrayList<>();
    private int settingsFocusIndex;
    private final List<Runnable> settingsRefreshers = new ArrayList<>();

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

    private int recentShown() {
        return recents.count(settingInt("recentCount", 10));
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

    private ExtraPane activeExtra() {
        return splitActive == 0 ? null : extraPanes[splitActive - 1];
    }

    private Channel activeChannel() {
        ExtraPane pane = activeExtra();
        return pane == null ? current : pane.channel;
    }

    private ExoPlayer activePlayer() {
        ExtraPane pane = activeExtra();
        return pane == null ? player : pane.player;
    }

    private PaneView activePane() {
        return splitActive == 0 ? mainPane : extraPanes[splitActive - 1];
    }

    private void applyCaptions() {
        boolean enabled = captionsOn();
        mainPane.setCaptions(mainPane.options.captions(enabled));
        for (int i = 0; i < splitCount - 1; i++) {
            extraPanes[i].setCaptions(extraPanes[i].options.captions(enabled));
        }
    }

    private void applyVolume() {
        if (multiView()) {
            if (player != null) player.setVolume(splitActive == 0 ? 1f : 0f);
            for (int i = 0; i < extraPanes.length; i++) {
                ExtraPane p = extraPanes[i];
                if (p != null && p.player != null) p.player.setVolume(splitActive == i + 1 ? 1f : 0f);
            }
            return;
        }
        if (player != null) player.setVolume(fullscreen || on("previewSound", true) ? 1f : 0f);
    }

    private static final String[] ON_OFF = {"on", "off"};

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
        title.setText("⚙  " + I18n.t("Settings"));
        title.setPadding(dp(10), 0, 0, dp(4));
        nav.addView(title);
        TextView sub = text(13, MUTED, false);
        sub.setText(bigArrows(I18n.t("OK or ← → to change  ·  BACK to go back")));
        sub.setPadding(dp(10), 0, 0, dp(14));
        nav.addView(sub);
        settingsNav = vbox();
        nav.addView(settingsNav);

        header("Language");
        choice("lang", "Menu language", "Language for menus and messages", I18n.CODES, I18n.NAMES, "auto",
                this::changeLanguage);

        header("Start-up");
        choice("startMode", "Start in", "Which mode WorldTV opens in",
                new String[]{"last", "tv", "radio"}, new String[]{"Last used", "TV", "Radio"}, "last", null);
        choice("resume", "Resume the last channel", "Keep playing what was on when you left",
                ON_OFF, new String[]{"On", "Off"}, "on", null);
        choice("startFull", "Start in full screen", "When resuming, go straight to full screen",
                ON_OFF, new String[]{"On", "Off"}, "off", null);

        header("Browsing");
        choice("foldMenu", "Fold the menu while browsing", "Hide the left menu when you move into a list",
                ON_OFF, new String[]{"On", "Off"}, "on", () -> setLeftCollapsed(false));
        choice("hideGeo", "Hide region-locked TV channels", "Channels marked as working only in some countries",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    if (currentGroup != null && !radioMode) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    }
                });

        choice("hideFailed", "Hide streams that failed", "Channels and stations that didn't play the last time; they're tried again after a week",
                ON_OFF, new String[]{"On", "Off"}, "off", () -> {
                    if (currentGroup != null) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    }
                });

        String[][] langChoices = sortedBroadcastLanguages();
        choice("broadcastLang", "Broadcast language", "Only show and pick TV channels or radio stations in this language",
                langChoices[0], langChoices[1], "any", () -> {
                    if (currentGroup != null) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    }
                });

        choice("sortOrder", "Sort lists", "Radio popularity uses listener counts; TV has none, so it uses your viewing",
                new String[]{"popular", "mine", "az"}, new String[]{"Most popular", "Most played by you", "A–Z"},
                "popular", () -> {
                    if (currentGroup != null) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    }
                });
        choice("recentCount", "Recently played", "How many to remember, for TV and for radio",
                new String[]{"0", "5", "10", "20", "50"}, new String[]{"Off", "5", "10", "20", "50"}, "10", () -> {
                    int limit = settingInt("recentCount", 10);
                    // The Recent entry is hidden when set to Off: rebuild the menu only when that flips.
                    boolean shown = false;
                    for (Group g : groups) if (g.type == Group.RECENT) shown = true;
                    if (shown != (limit > 0)) {
                        if (radioMode) buildRadioGroups();
                        else if (tv.data() != null) buildTvGroups();
                    }
                });

        header("Random");
        buildRandomFromRow();

        String[][] tvCatChoices = sortedChoices(TV_CATEGORIES);
        choice("randomTvCategory", "Random TV category", "Category for Random channel",
                tvCatChoices[0], tvCatChoices[1], "any", null);

        String[][] radioGenreChoices = sortedChoices(RADIO_GENRES);
        choice("randomRadioGenre", "Random radio genre", "Genre for Random station",
                radioGenreChoices[0], radioGenreChoices[1], "any", null);

        header("Playback");
        choice("previewSound", "Sound in the preview", "Turn off to hear sound only in full screen",
                ON_OFF, new String[]{"On", "Off"}, "on", this::applyVolume);
        choice("captions", "Closed captions", "Shown when a channel includes them",
                new String[]{"system", "on", "off"}, new String[]{"Same as the TV", "On", "Off"}, "system",
                () -> { mainPane.options.useDefaultCaptions(); applyCaptions(); });
        choice("health", "Stream health", "Playback details in a corner of each stream",
                new String[]{"off", "on"}, new String[]{"Hidden", "Shown"}, "off", this::syncHealth);
        choice("healthCorner", "Stream health position", "The corner where they appear",
                StreamHealth.CORNERS, StreamHealth.CORNER_NAMES, StreamHealth.DEFAULT_CORNER, this::syncHealth);
        choice("stallSecs", "Give up on a stream after", "How long to wait before trying the backup stream",
                new String[]{"10", "15", "25", "40"},
                new String[]{secs(10), secs(15), secs(25), secs(40)}, "10", null);
        choice("infoSecs", "Channel info in full screen", "How long the name stays up after changing channel",
                new String[]{"3", "5", "10"}, new String[]{secs(3), secs(5), secs(10)}, "5", null);
        choice("skipBrokenZap", "Skip broken channels while surfing", "When changing channels with ↑ / ↓, automatically try the next one if a stream fails",
                ON_OFF, new String[]{"On", "Off"}, "on", null);
        action("Sleep timer", () -> I18n.t("Automatically stop playback after a set time"),
                this::sleepTimerValueLabel, this::cycleSleepTimer, () -> { });

        header("Backup & data");
        action("Backup & restore", () -> I18n.t("Back up, restore or sync with another TV over Wi-Fi"),
                () -> "›", this::showBackup, () -> { });
        choice("refreshHours", "Refresh lists", "How often the TV and radio lists are downloaded again",
                new String[]{"6", "12", "24", "72", "168"},
                new String[]{I18n.f("Every %d hours", 6), I18n.f("Every %d hours", 12), I18n.t("Daily"),
                        I18n.f("Every %d days", 3), I18n.t("Weekly")}, "168", this::applyRefreshInterval);
        action("Refresh lists now", () -> I18n.t("Download the latest TV channels and radio stations"),
                () -> I18n.t("Refresh"), () -> {
                    hideSettings();
                    toast(I18n.t("Refreshing the lists…"));
                    refreshAllNow();
                }, () -> { });
        final int[] presses = {0};
        action("Clear favorites", () -> favorites.size() == 0 ? I18n.t("No favorites saved")
                        : I18n.f("Removes all %d TV and radio favorites", favorites.size()),
                () -> presses[0] == 1 ? I18n.t("Press OK again") : favorites.size() == 0 ? "" : I18n.t("Clear"),
                () -> {
                    if (favorites.size() == 0) return;
                    if (++presses[0] < 2) return;
                    presses[0] = 0;
                    favorites.clear();
                    toast(I18n.t("Favorites cleared"));
                    if (currentGroup != null && currentGroup.type == Group.FAVORITES) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    } else {
                        channelAdapter.notifyDataSetChanged();
                    }
                }, () -> presses[0] = 0);
        final int[] statsPresses = {0};
        action("Clear stats", () -> I18n.t("Clears all watching and listening times"),
                () -> statsPresses[0] == 1 ? I18n.t("Press OK again") : I18n.t("Clear"),
                () -> {
                    if (++statsPresses[0] < 2) return;
                    statsPresses[0] = 0;
                    stats.clear();
                    countingSince = 0;
                    recordPlayTime(); // start counting the current channel again from zero
                    toast(I18n.t("Stats cleared"));
                }, () -> statsPresses[0] = 0);
        final int[] recentPresses = {0};
        action("Clear recently played", () -> recentShown() == 0 ? I18n.t("Nothing played yet")
                        : I18n.f("Removes %d recently played channels and stations", recentShown()),
                () -> recentPresses[0] == 1 ? I18n.t("Press OK again") : recentShown() == 0 ? "" : I18n.t("Clear"),
                () -> {
                    if (recentShown() == 0) return;
                    if (++recentPresses[0] < 2) return;
                    recentPresses[0] = 0;
                    recents.clear();
                    toast(I18n.t("Recently played cleared"));
                    if (currentGroup != null && currentGroup.type == Group.RECENT) {
                        Group g = currentGroup;
                        currentGroup = null;
                        openGroup(g);
                    }
                }, () -> recentPresses[0] = 0);
        final int[] searchPresses = {0};
        action("Clear recent searches", () -> recentSearchCount() == 0 ? I18n.t("No recent searches")
                        : I18n.f("Removes %d recent TV and radio searches", recentSearchCount()),
                () -> searchPresses[0] == 1 ? I18n.t("Press OK again") : recentSearchCount() == 0 ? "" : I18n.t("Clear"),
                () -> {
                    if (recentSearchCount() == 0) return;
                    if (++searchPresses[0] < 2) return;
                    searchPresses[0] = 0;
                    statePrefs.edit().remove("recentSearchesTv").remove("recentSearchesRadio").apply();
                    toast(I18n.t("Recent searches cleared"));
                    if (recentSearchRow != null && searchBox != null) fillRecentSearches(searchBox.getText().toString().trim());
                }, () -> searchPresses[0] = 0);

        header("About & updates");
        action("Check for updates", () -> I18n.f("Installed version: %s", installedVersion())
                        + (updateState == UPDATE_AVAILABLE ? "  ·  " + I18n.f("Version %s is available", updateRelease.version) : ""),
                this::updateLabel, this::checkOrInstallUpdate, () -> { });

        String v = installedVersion();
        String version = "?".equals(v) ? "" : " " + v;
        TextView about = text(13, 0xFF5B6573, false);
        about.setPadding(dp(4), dp(24), 0, 0);
        about.setText("WorldTV" + version + "  ·  " + I18n.t("TV channels: iptv-org  ·  Radio: radio-browser.info") + "\n"
                + I18n.t("WorldTV hosts no video or audio; it only plays publicly listed streams."));
        settingsSection.addView(about);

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
        buildRandomCountryPicker();
        buildBackupOverlay();
    }

    // ------------------------------------------------------------------ updates

    /** The newest release of this app on GitHub (the same place the download link points to). */
    private static final String UPDATE_API = "https://api.github.com/repos/hcallen/WorldTV/releases/latest";
    private static final String ACTION_INSTALL_STATUS = "app.worldtv.INSTALL_STATUS";
    private static final int UPDATE_IDLE = 0, UPDATE_CHECKING = 1, UPDATE_CURRENT = 2, UPDATE_AVAILABLE = 3,
            UPDATE_DOWNLOADING = 4, UPDATE_CHECK_FAILED = 5, UPDATE_INSTALL_FAILED = 6;
    private int updateState = UPDATE_IDLE;
    private UpdateRelease updateRelease;
    private boolean manualUpdateCheck;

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

    private void checkUpdate(boolean manual) {
        manualUpdateCheck = manual;
        if (updateState == UPDATE_CHECKING) return;
        updateState = UPDATE_CHECKING;
        refreshSettingsRows();
        runBg(() -> {
            try {
                UpdateRelease release = UpdateRelease.parse(new JSONObject(Http.getStringHttps(UPDATE_API)));
                postUi(() -> finishUpdateCheck(release));
            } catch (Exception e) {
                postUi(() -> finishUpdateCheck(null));
            }
        });
    }

    private void finishUpdateCheck(UpdateRelease release) {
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
        if (updateState != UPDATE_AVAILABLE || stopped || fullscreen) return;
        if (manualUpdateCheck) {
            if (settingsShowing() && !backupShowing() && !randomPickerShowing()) showUpdatePopup();
        } else if (!anyOverlayShowing()) {
            showUpdatePopup();
        }
    }

    // ------------------------------------------------------------------ my channels / my stations

    private FrameLayout addCustomOverlay;
    private TextView addTitle, addHint, addSaveButton, addCancelButton;
    private EditText addName, addLink;
    private boolean addBusy;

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
        LinearLayout card = vbox();
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        card.setBackground(round(0xFF161B22, ACCENT, dp(2)));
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
            focusField(addLink);
            return true;
        });
        addLink.setOnEditorActionListener((v, id, ev) -> {
            hideKeyboard();
            addSaveButton.requestFocus();
            return true;
        });
        LinearLayout buttons = new LinearLayout(this);
        addSaveButton = modeButton(I18n.t("Save"));
        addSaveButton.setSelected(true);
        addSaveButton.setPadding(dp(22), dp(10), dp(22), dp(10));
        addCancelButton = modeButton(I18n.t("Cancel"));
        addCancelButton.setPadding(dp(22), dp(10), dp(22), dp(10));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(WRAP, WRAP);
        b1.rightMargin = dp(10);
        buttons.addView(addSaveButton, b1);
        buttons.addView(addCancelButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.addView(buttons);
        addSaveButton.setOnClickListener(v -> saveCustom());
        addCancelButton.setOnClickListener(v -> hideAddCustom());
        addCustomOverlay.addView(card, new FrameLayout.LayoutParams(dp(520), WRAP, Gravity.CENTER));
        root.addView(addCustomOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean addCustomShowing() {
        return addCustomOverlay != null && addCustomOverlay.getVisibility() == View.VISIBLE;
    }

    /** Focuses a text field and brings up the on-screen keyboard (Fire TV needs the explicit request). */
    private void focusField(EditText e) {
        e.requestFocus();
        e.setSelection(e.getText().length());
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
            ui.postDelayed(() -> { if (e.hasFocus()) imm.showSoftInput(e, 0); }, 150);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    private void showAddCustom() {
        addTitle.setText("＋  " + I18n.t(radioMode ? "Add a station" : "Add a channel"));
        addHint.setText(I18n.t(radioMode ? "A stream link (.mp3, .aac, .m3u8, .pls, .m3u)"
                : "A stream link, or an .m3u playlist to add many at once"));
        addName.setText("");
        addLink.setText("");
        addBusy = false;
        addSaveButton.setText(I18n.t("Save"));
        addCustomOverlay.setVisibility(View.VISIBLE);
        focusField(addName);
    }

    private void hideAddCustom() {
        hideKeyboard();
        addCustomOverlay.setVisibility(View.GONE);
        if (channelAdapter.getCount() > 0) channelList.requestFocus();
        else focusLeft();
    }

    private void saveCustom() {
        if (addBusy) return;
        final String name = addName.getText().toString().trim();
        final String link = addLink.getText().toString().trim();
        if (!link.matches("(?i)https?://\\S+")) {
            toast(I18n.t("Enter a link that starts with http:// or https://"));
            focusField(addLink);
            return;
        }
        addBusy = true;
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
                addBusy = false;
                addSaveButton.setText(I18n.t("Save"));
                if (result == null || result.isEmpty()) {
                    toast(I18n.t("Couldn't read that link"));
                    return;
                }
                customs.addAll(result);
                toast(result.size() == 1 ? I18n.f("Added %s", result.get(0).name)
                        : I18n.f(radio ? "Added %d stations" : "Added %d channels", result.size()));
                hideAddCustom();
                if (radio == radioMode && currentGroup != null && currentGroup.type == Group.CUSTOM) {
                    Group g = currentGroup;
                    currentGroup = null;
                    openGroup(g);
                    // Land on the newest entry (they're listed in the order added).
                    channelList.setSelection(channelAdapter.getCount() - 1);
                    channelList.requestFocus();
                }
            });
        });
    }

    private void removeCustom(Channel c) {
        customs.remove(c);
        toast(I18n.f("Removed %s", c.name));
        int sel = channelList.getSelectedItemPosition();
        Group g = currentGroup;
        currentGroup = null;
        openGroup(g);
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
        LinearLayout card = vbox();
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        card.setBackground(round(0xFF161B22, ACCENT, dp(2)));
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
        LinearLayout buttons = new LinearLayout(this);
        updateInstallButton = modeButton(I18n.t("Install now"));
        updateInstallButton.setSelected(true); // shown as the main choice
        updateInstallButton.setPadding(dp(18), dp(10), dp(18), dp(10));
        updateLaterButton = modeButton(I18n.t("Later"));
        updateLaterButton.setPadding(dp(18), dp(10), dp(18), dp(10));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(WRAP, WRAP);
        b1.rightMargin = dp(10);
        buttons.addView(updateInstallButton, b1);
        buttons.addView(updateLaterButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.addView(buttons);
        updateInstallButton.setOnClickListener(v -> {
            hideUpdatePopup();
            toast(I18n.t("Downloading…"));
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
        refreshSettingsRows();
        runBg(() -> {
            File apk = new File(getCacheDir(), "update.apk");
            String error = null;
            try {
                Http.downloadHttps(url, apk, 80L * 1024 * 1024);
                verifyUpdateApk(apk);
                installApk(apk);
            } catch (IOException e) {
                error = e.getMessage();
            } finally {
                apk.delete();
            }
            final String err = error;
            postUi(() -> {
                if (err == null) {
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
        PackageInstaller.Session session = pi.openSession(id);
        try {
            try (OutputStream out = session.openWrite("WorldTV.apk", 0, apk.length());
                 InputStream in = new FileInputStream(apk)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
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
            {"Language", "🌐"}, {"Start-up", "🚀"}, {"Browsing", "🔎"}, {"Random", "🎲"}, {"Playback", "▶️"},
            {"Backup & data", "💾"}, {"About & updates", "ℹ️"}};

    /** Starts a Settings section: an entry in the list on the left and a page of rows on the right. */
    private void header(String label) {
        String icon = "•";
        for (String[] i : SETTINGS_ICONS) if (i[0].equals(label)) icon = i[1];
        final int index = settingsSections.size();
        TextView item = text(17, TEXT, true);
        item.setText(icon + "  " + I18n.t(label));
        marquee(item, false);
        item.setPadding(dp(16), dp(11), dp(16), dp(11));
        item.setFocusable(true);
        item.setClickable(true);
        item.setOnFocusChangeListener((v, has) -> {
            if (has) selectSettingsSection(index);
            styleSettingsNav();
        });
        item.setOnClickListener(v -> focusSettingsRow(0));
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

    private void selectSettingsSection(int index) {
        if (index < 0 || index >= settingsSections.size()) return;
        if (index != settingsSectionIndex || settingsSections.get(index).getVisibility() != View.VISIBLE) {
            settingsFocusIndex = 0;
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
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, round(0x403B82F6, ACCENT, dp(3)));
        bg.addState(new int[]{}, round(PANEL, 0, 0));
        row.setBackground(bg);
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

    /** A setting with a fixed set of values; OK and → step forward, ← steps back. */
    private void choice(String key, String title, String desc, String[] values, String[] labels, String def,
                        Runnable onChange) {
        TextView[] t = new TextView[3];
        LinearLayout row = settingRow(t);
        settingsValueRows.add(row);
        t[0].setText(I18n.t(title));
        t[1].setText(I18n.t(desc));
        Runnable refresh = () -> {
            int i = Arrays.asList(values).indexOf(setting(key, def));
            t[2].setText("‹  " + I18n.t(labels[Math.max(i, 0)]) + "  ›");
        };
        refresh.run();
        settingsRefreshers.add(refresh);
        row.setOnKeyListener((v, code, ev) -> {
            boolean left = code == KeyEvent.KEYCODE_DPAD_LEFT;
            if (!left && code != KeyEvent.KEYCODE_DPAD_RIGHT && !isOk(code)) return false;
            boolean allowRepeat = values.length > 5 && !isOk(code);
            if (ev.getAction() == KeyEvent.ACTION_DOWN && (ev.getRepeatCount() == 0 || allowRepeat)) {
                int i = Math.max(Arrays.asList(values).indexOf(setting(key, def)), 0);
                i = (i + (left ? values.length - 1 : 1)) % values.length;
                prefs.edit().putString("set_" + key, values[i]).apply();
                refresh.run();
                if (onChange != null) onChange.run();
            }
            return true;
        });
    }

    /** A button-like row: OK runs the action. */
    private void action(String title, java.util.function.Supplier<String> desc, java.util.function.Supplier<String> value,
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
    }

    private View randomFromRow;
    private FrameLayout randomPickerOverlay;
    private ListView randomPickerList;
    private final List<String[]> randomPickerItems = new ArrayList<>();
    private BaseAdapter randomPickerAdapter;

    private static String normalizeCountryCode(String code) {
        if (code == null) return "";
        String c = code.trim().toUpperCase(Locale.ROOT);
        return c.equals("UK") ? "GB" : c;
    }

    private String randomFromLabel(String val) {
        if (val == null || val.equals("all")) return I18n.t("All countries");
        if (val.equals("country")) return I18n.t("The country you're on");
        String p = place(val);
        return p.isEmpty() ? val : p;
    }

    /** Settings row for "Random picks from": OK opens the country picker; ← → quick-cycle recent scopes. */
    private void buildRandomFromRow() {
        TextView[] t = new TextView[3];
        LinearLayout row = settingRow(t);
        settingsValueRows.add(row);
        randomFromRow = row;
        t[0].setText(I18n.t("Random picks from"));
        t[1].setText(I18n.t("Where Random channel and Random station choose from"));
        Runnable refresh = () -> t[2].setText(randomFromLabel(setting("randomFrom", "all")) + "  ›");
        refresh.run();
        settingsRefreshers.add(refresh);
        row.setOnKeyListener((v, code, ev) -> {
            boolean left = code == KeyEvent.KEYCODE_DPAD_LEFT;
            boolean right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
            if (!left && !right && !isOk(code)) return false;
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                if (isOk(code)) {
                    showRandomCountryPicker();
                } else {
                    List<String> opts = new ArrayList<>();
                    opts.add("all");
                    opts.add("country");
                    String saved = prefs.getString("set_randomCountry", null);
                    if (saved != null && saved.length() == 2) opts.add(saved);
                    String cur = setting("randomFrom", "all");
                    int i = opts.indexOf(cur);
                    if (i < 0) {
                        opts.add(cur);
                        i = opts.size() - 1;
                    }
                    i = (i + (left ? opts.size() - 1 : 1)) % opts.size();
                    prefs.edit().putString("set_randomFrom", opts.get(i)).apply();
                    refresh.run();
                }
            }
            return true;
        });
    }

    private void buildRandomCountryPicker() {
        randomPickerOverlay = new FrameLayout(this);
        randomPickerOverlay.setBackgroundColor(BG);
        randomPickerOverlay.setVisibility(View.GONE);
        LinearLayout col = vbox();
        col.setPadding(0, dp(28), 0, 0);
        TextView title = text(24, TEXT, true);
        title.setText("🎲  " + I18n.t("Random picks from"));
        col.addView(title);
        TextView sub = text(14, MUTED, false);
        sub.setText(bigArrows(I18n.t("← →  jump by letter") + "  ·  " + I18n.t("OK  select  ·  BACK  cancel")));
        sub.setPadding(0, dp(4), 0, dp(14));
        col.addView(sub);

        randomPickerList = new ListView(this);
        randomPickerList.setDivider(new ColorDrawable(Color.TRANSPARENT));
        randomPickerList.setDividerHeight(dp(4));
        randomPickerList.setSelector(round(0x403B82F6, ACCENT, dp(3)));
        randomPickerList.setDrawSelectorOnTop(true);
        randomPickerList.setVerticalScrollBarEnabled(false);
        randomPickerList.setVerticalFadingEdgeEnabled(true);
        randomPickerList.setFadingEdgeLength(dp(40));
        randomPickerList.setClipToPadding(true);
        randomPickerList.setPadding(0, dp(4), 0, dp(28));
        randomPickerAdapter = new BaseAdapter() {
            @Override public int getCount() { return randomPickerItems.size(); }
            @Override public Object getItem(int i) { return randomPickerItems.get(i); }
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
                String[] item = randomPickerItems.get(pos);
                label.setText(item[1]);
                boolean active = item[0].equals(setting("randomFrom", "all"));
                check.setText(active ? "✓" : "");
                return row;
            }
        };
        randomPickerList.setAdapter(randomPickerAdapter);
        randomPickerList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= randomPickerItems.size()) return;
            String val = randomPickerItems.get(position)[0];
            SharedPreferences.Editor ed = prefs.edit().putString("set_randomFrom", val);
            if (val.length() == 2) ed.putString("set_randomCountry", val);
            ed.apply();
            refreshSettingsRows();
            hideRandomCountryPicker();
        });
        col.addView(randomPickerList, new LinearLayout.LayoutParams(MATCH, 0, 1));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL);
        randomPickerOverlay.addView(col, lp);
        root.addView(randomPickerOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean randomPickerShowing() {
        return randomPickerOverlay != null && randomPickerOverlay.getVisibility() == View.VISIBLE;
    }

    private void showRandomCountryPicker() {
        randomPickerItems.clear();
        randomPickerItems.add(new String[]{"all", "🌐  " + I18n.t("All countries"), ""});
        randomPickerItems.add(new String[]{"country", "📍  " + I18n.t("The country you're on"), ""});
        java.util.Set<String> codes = new java.util.HashSet<>();
        // TV and radio cover different countries: the setting is shared, so say which one a country lacks.
        java.util.Set<String> tvCodes = new java.util.HashSet<>(), radioCodes = new java.util.HashSet<>();
        TvRepository.Data d = tv.data();
        if (d != null) {
            for (Group g : d.countries) {
                if (g.id != null && g.id.length() == 2 && !g.id.equals(TvRepository.UNSORTED)) {
                    tvCodes.add(normalizeCountryCode(g.id));
                }
            }
        }
        List<Group> rc = radio.cachedCountries();
        if (rc != null) {
            for (Group g : rc) {
                if (g.id != null && g.id.length() == 2) radioCodes.add(normalizeCountryCode(g.id));
            }
        }
        codes.addAll(tvCodes);
        codes.addAll(radioCodes);
        String dev = normalizeCountryCode(deviceCountry());
        if (dev.length() == 2) codes.add(dev);
        String cur = setting("randomFrom", "all");
        if (cur.length() == 2) codes.add(normalizeCountryCode(cur));
        String saved = prefs.getString("set_randomCountry", null);
        if (saved != null && saved.length() == 2) codes.add(normalizeCountryCode(saved));
        if (codes.size() <= 1) {
            for (String iso : Locale.getISOCountries()) codes.add(iso);
        }
        List<String[]> countryRows = new ArrayList<>();
        for (String code : codes) {
            String name = I18n.country(code, I18n.countryEnglish(code));
            if (name == null || name.isEmpty()) continue;
            String only = d != null && rc != null && !tvCodes.contains(code) && radioCodes.contains(code) ? I18n.t("Radio only")
                    : d != null && rc != null && tvCodes.contains(code) && !radioCodes.contains(code) ? I18n.t("TV only") : null;
            countryRows.add(new String[]{code, Util.flag(code) + "  " + name + (only == null ? "" : "  ·  " + only), name});
        }
        Collections.sort(countryRows, (a, b) -> I18n.compare(a[2], b[2]));
        randomPickerItems.addAll(countryRows);
        randomPickerAdapter.notifyDataSetChanged();

        String match = cur.length() == 2 ? normalizeCountryCode(cur) : cur;
        int sel = 0;
        for (int i = 0; i < randomPickerItems.size(); i++) {
            if (randomPickerItems.get(i)[0].equals(match)) {
                sel = i;
                break;
            }
        }
        randomPickerOverlay.setVisibility(View.VISIBLE);
        randomPickerList.setSelectionFromTop(sel, dp(120));
        randomPickerList.requestFocus();
    }

    private void hideRandomCountryPicker() {
        randomPickerOverlay.setVisibility(View.GONE);
        if (randomFromRow != null) randomFromRow.requestFocus();
    }

    private static char firstLetter(String s) {
        if (s == null || s.isEmpty()) return 0;
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.isEmpty() ? 0 : Character.toUpperCase(n.charAt(0));
    }

    /** ← / → inside the country picker: jump to the previous or next starting letter. */
    private void randomPickerJumpLetter(int dir) {
        int n = randomPickerItems.size();
        if (n <= 2) return;
        int pos = randomPickerList.getSelectedItemPosition();
        if (pos < 0) pos = 0;
        int target = pos;
        if (dir > 0) {
            if (pos < 2) {
                target = 2;
            } else {
                char cur = firstLetter(randomPickerItems.get(pos)[2]);
                target = n - 1;
                for (int i = pos + 1; i < n; i++) {
                    if (firstLetter(randomPickerItems.get(i)[2]) != cur) {
                        target = i;
                        break;
                    }
                }
            }
        } else {
            if (pos <= 2) {
                target = 0;
            } else {
                char cur = firstLetter(randomPickerItems.get(pos)[2]);
                int startOfCur = pos;
                while (startOfCur > 2 && firstLetter(randomPickerItems.get(startOfCur - 1)[2]) == cur) {
                    startOfCur--;
                }
                if (startOfCur <= 2) {
                    target = 0;
                } else {
                    char prev = firstLetter(randomPickerItems.get(startOfCur - 1)[2]);
                    target = startOfCur - 1;
                    while (target > 2 && firstLetter(randomPickerItems.get(target - 1)[2]) == prev) {
                        target--;
                    }
                }
            }
        }
        randomPickerList.setSelectionFromTop(target, dp(120));
    }

    // ------------------------------------------------------------------ backup & restore

    private void buildBackupOverlay() {
        backupOverlay = new FrameLayout(this);
        backupOverlay.setBackgroundColor(BG);
        backupOverlay.setVisibility(View.GONE);

        LinearLayout col = vbox();
        col.setPadding(0, dp(36), 0, dp(28));

        TextView title = text(24, TEXT, true);
        title.setText("💾  " + I18n.t("Backup & restore"));
        col.addView(title);
        TextView sub = text(14, MUTED, false);
        sub.setText(I18n.t("Back up, restore or sync with another TV over Wi-Fi"));
        sub.setPadding(0, dp(4), 0, dp(20));
        col.addView(sub);

        LinearLayout card1 = vbox();
        card1.setBackground(round(PANEL, 0, 0));
        card1.setPadding(dp(18), dp(14), dp(18), dp(16));
        TextView h1 = text(15, TEXT, true);
        h1.setText(I18n.t("From a phone or computer on the same Wi-Fi"));
        card1.addView(h1);
        TextView d1 = text(13, MUTED, false);
        d1.setText(I18n.t("Open this address in a web browser to download or upload a backup file:"));
        d1.setPadding(0, dp(4), 0, dp(10));
        card1.addView(d1);
        backupUrlText = text(20, ACCENT, true);
        card1.addView(backupUrlText);
        LinearLayout.LayoutParams c1lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        c1lp.bottomMargin = dp(16);
        col.addView(card1, c1lp);

        LinearLayout card2 = vbox();
        card2.setBackground(round(PANEL, 0, 0));
        card2.setPadding(dp(18), dp(14), dp(18), dp(16));
        TextView h2 = text(15, TEXT, true);
        h2.setText(I18n.t("Sync from another TV"));
        card2.addView(h2);
        TextView d2 = text(13, MUTED, false);
        d2.setText(I18n.t("Open Backup & restore on the other TV, then type its IP address here:"));
        d2.setPadding(0, dp(4), 0, dp(10));
        card2.addView(d2);

        backupRemoteInput = new EditText(this);
        backupRemoteInput.setHint("192.168.1.x 123456");
        backupRemoteInput.setHintTextColor(MUTED);
        backupRemoteInput.setTextColor(TEXT);
        backupRemoteInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        backupRemoteInput.setSingleLine(true);
        backupRemoteInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        backupRemoteInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        StateListDrawable fbg = new StateListDrawable();
        fbg.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, ACCENT, dp(3)));
        fbg.addState(new int[]{}, round(BG, 0x33FFFFFF, dp(1)));
        backupRemoteInput.setBackground(fbg);
        backupRemoteInput.setOnEditorActionListener((v, act, ev) -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            backupRestoreButton.requestFocus();
            return true;
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(MATCH, WRAP);
        ilp.bottomMargin = dp(12);
        card2.addView(backupRemoteInput, ilp);

        LinearLayout btns = new LinearLayout(this);
        backupRestoreButton = modeButton(I18n.t("Restore from TV"));
        backupRestoreButton.setSelected(true);
        backupRestoreButton.setPadding(dp(20), dp(10), dp(20), dp(10));
        backupRestoreButton.setOnClickListener(v -> restoreFromOtherTv());
        backupCloseButton = modeButton(I18n.t("Close"));
        backupCloseButton.setPadding(dp(20), dp(10), dp(20), dp(10));
        backupCloseButton.setOnClickListener(v -> hideBackup());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, WRAP, 1);
        blp.rightMargin = dp(10);
        btns.addView(backupRestoreButton, blp);
        btns.addView(backupCloseButton, new LinearLayout.LayoutParams(0, WRAP, 1));
        card2.addView(btns);

        backupStatusText = text(13, ACCENT, false);
        backupStatusText.setPadding(0, dp(10), 0, 0);
        backupStatusText.setVisibility(View.GONE);
        card2.addView(backupStatusText);

        col.addView(card2);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(620), MATCH, Gravity.CENTER_HORIZONTAL);
        backupOverlay.addView(col, lp);
        root.addView(backupOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean backupShowing() {
        return backupOverlay != null && backupOverlay.getVisibility() == View.VISIBLE;
    }

    private void showBackup() {
        stats.save();
        backupStatusText.setVisibility(View.GONE);
        backupRemoteInput.setText("");
        if (backupServer == null) {
            backupServer = new BackupServer(prefs, backupRestore, () -> postUi(() -> {
                toast(I18n.t("Backup restored"));
                hideBackup();
                recreate();
            }));
        }
        String ip = BackupServer.localIp();
        if (ip == null) {
            backupServer.stop();
            backupUrlText.setText(I18n.t("Not connected to Wi-Fi"));
        } else {
            try {
                int port = backupServer.start();
                backupUrlText.setText("http://" + ip + ":" + port + "/?pin=" + backupServer.pin());
            } catch (IOException e) {
                backupUrlText.setText(I18n.t("Couldn't start local backup server"));
            }
        }
        backupOverlay.setVisibility(View.VISIBLE);
        backupCloseButton.requestFocus();
    }

    private void hideBackup() {
        if (!backupShowing()) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(backupRemoteInput.getWindowToken(), 0);
        if (backupServer != null) backupServer.stop();
        backupOverlay.setVisibility(View.GONE);
        if (settingsShowing()) focusSettingsRow(settingsFocusIndex);
    }

    private void restoreFromOtherTv() {
        if (backupRestoringRemote) return;
        String addr = backupRemoteInput.getText().toString().trim();
        if (addr.isEmpty()) {
            backupStatusText.setText(I18n.t("Enter the other TV's IP address first"));
            backupStatusText.setVisibility(View.VISIBLE);
            return;
        }
        backupRestoringRemote = true;
        backupStatusText.setText(I18n.t("Connecting…"));
        backupStatusText.setVisibility(View.VISIBLE);
        runBg(() -> {
            try {
                String json = BackupServer.fetchFromTv(addr);
                backupRestore.apply(json);
                postUi(() -> {
                    backupRestoringRemote = false;
                    toast(I18n.t("Backup restored"));
                    hideBackup();
                    recreate();
                });
            } catch (Exception e) {
                postUi(() -> {
                    backupRestoringRemote = false;
                    backupStatusText.setText(I18n.t("Couldn't restore from that address"));
                    backupStatusText.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    // ------------------------------------------------------------------ stats

    private TextView globeHeading;
    private boolean globeFromStats; // the globe was opened from Stats to show the countries you've explored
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
            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_focused}, round(0x403B82F6, ACCENT, dp(3)));
            bg.addState(new int[]{}, round(PANEL, 0, 0));
            row.setBackground(bg);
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
        return code != null && code.length() == 2 ? Util.flag(code) + "  " + I18n.country(code, I18n.countryEnglish(code)) : "";
    }

    /** Ranked channel or station rows; OK plays one (and ↑ ↓ in full screen go through the list). */
    private void statsTopList(List<Stats.Entry> top, boolean yearOnly, int year) {
        if (top.isEmpty()) {
            statsRow(I18n.t("Nothing yet"), null, "", 0, null);
            return;
        }
        List<Channel> playable = new ArrayList<>();
        Channel[] resolved = new Channel[top.size()];
        for (int i = 0; i < top.size(); i++) {
            Channel c = statsChannel(top.get(i));
            resolved[i] = c;
            if (c != null) playable.add(c);
        }
        long first = yearOnly ? top.get(0).yearMs(year) : top.get(0).ms;
        for (int i = 0; i < top.size(); i++) {
            Stats.Entry en = top.get(i);
            long ms = yearOnly ? en.yearMs(year) : en.ms;
            Channel c = resolved[i];
            int idx = c == null ? -1 : indexOfKey(playable, c.key());
            statsRow((i + 1) + ".  " + en.name, place(en.country), duration(ms), (float) ms / Math.max(1, first),
                    idx < 0 ? null : () -> playFromStats(playable, idx));
        }
    }

    /**
     * The channel for a stats entry. Entries recorded before Stats kept the channel itself are looked up
     * in the TV list, Recent, Favorites and your own channels.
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
        sources.add(favorites.list(en.radio));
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
        statsOverlay.setVisibility(View.GONE);
        statsRecap = false;
        play(list, index, true);
    }

    private void statsTitle(String title, String subtitle) {
        TextView t = text(24, TEXT, true);
        t.setText(title);
        statsCol.addView(t);
        TextView sub = text(14, MUTED, false);
        sub.setText(bigArrows(subtitle));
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
                + "  ·  " + I18n.t("↑ ↓  scroll") + "\n" + I18n.t("OK on a channel or station plays it"));
        int y = year();
        statsRow("✨  " + I18n.f("Your %d in WorldTV", y), I18n.t("Time, busiest month, favorites and more"), "›", 0,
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
            statsTopList(stats.top(radio, 5), false, 0);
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

        List<Stats.Entry> failing = stats.failing(5);
        if (!failing.isEmpty()) {
            statsHeader("Streams that failed most");
            List<Channel> playable = new ArrayList<>();
            Channel[] resolved = new Channel[failing.size()];
            for (int i = 0; i < failing.size(); i++) {
                Channel c = statsChannel(failing.get(i));
                resolved[i] = c;
                if (c != null) playable.add(c);
            }
            for (int i = 0; i < failing.size(); i++) {
                Stats.Entry en = failing.get(i);
                Channel c = resolved[i];
                int idx = c == null ? -1 : indexOfKey(playable, c.key());
                String where = place(en.country);
                String tries = I18n.f("Failed %d of %d tries", en.fails, Math.max(en.tries, en.fails));
                statsRow((en.radio ? "📻  " : "📺  ") + en.name, where.isEmpty() ? tries : where + "  ·  " + tries,
                        "", 0, idx < 0 ? null : () -> playFromStats(playable, idx));
            }
        }

        TextView note = text(13, 0xFF5B6573, false);
        note.setPadding(dp(4), dp(20), 0, 0);
        note.setText(I18n.t("Stats are kept only on this TV."));
        statsCol.addView(note);
        statsOverlay.setVisibility(View.VISIBLE);
        statsScroll.scrollTo(0, 0);
        statsScroll.requestFocus();
    }

    /** The yearly recap: time, days, streak, month by month, busiest month and day, favourites. */
    private void showRecap() {
        statsRecap = true;
        statsCol.removeAllViews();
        statsActions.clear();
        lastStatsRow = null;
        int y = year();
        statsTitle("✨  " + I18n.f("Your %d in WorldTV", y), I18n.t("BACK to return to Stats") + "  ·  "
                + I18n.t("↑ ↓  scroll") + "\n" + I18n.t("OK on a channel or station plays it"));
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
        statsTopList(stats.topForYear(false, y, 5), true, y);
        statsHeader("Most played stations");
        statsTopList(stats.topForYear(true, y, 5), true, y);

        TextView note = text(13, 0xFF5B6573, false);
        note.setPadding(dp(4), dp(20), 0, 0);
        note.setText(I18n.t("Stats are kept only on this TV."));
        statsCol.addView(note);
        statsScroll.scrollTo(0, 0);
        statsScroll.requestFocus();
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
        java.util.Set<String> codes = new java.util.HashSet<>();
        List<Map.Entry<String, Long>> list = stats.countriesBy(statsRecap ? year() : 0, 0);
        for (Map.Entry<String, Long> c : list) {
            String code = c.getKey().toUpperCase(Locale.ROOT);
            codes.add(code.equals("UK") ? "GB" : code);
        }
        if (codes.isEmpty()) return;
        globeFromStats = true;
        globe.setHighlighted(codes);
        globeHeading.setText(I18n.upper("Countries you've tuned in to") + "  ·  " + codes.size());
        statsOverlay.setVisibility(View.GONE);
        String first = list.get(0).getKey().toUpperCase(Locale.ROOT);
        showGlobe(first.equals("UK") ? "GB" : first);
    }

    /** Clears the Stats highlight from the globe; back to Stats unless a country was opened. */
    private void leaveExploredGlobe(boolean backToStats) {
        globeFromStats = false;
        globe.setHighlighted(null);
        globeHeading.setText(I18n.upper("Pick a country"));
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
        settingsFocusIndex = 0;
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
        globeHeading = heading;
        heading.setLetterSpacing(0.1f);
        heading.setText(I18n.upper("Pick a country"));
        globeName = marquee(text(19, TEXT, true), true);
        globeName.setPadding(0, dp(3), 0, dp(1));
        globeName.setMaxWidth(dp(240));
        globeMeta = text(12, MUTED, false);
        TextView keys = text(10, MUTED, false);
        keys.setPadding(0, dp(9), 0, 0);
        keys.setLineSpacing(dp(2), 1f);
        keys.setText(I18n.t("◀ ▲ ▼ ▶  next country") + "\n" + I18n.t("OK  open   ·   BACK  close"));
        info.addView(heading);
        info.addView(globeName);
        info.addView(globeMeta);
        info.addView(keys);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.START);
        ilp.setMargins(dp(20), dp(18), dp(20), dp(18));
        globeOverlay.addView(info, ilp);
        globe.setListener(c -> {
            Group g = c.group;
            globeName.setText(g != null ? g.label : c.name);
            globeMeta.setText(g != null && g.count > 0 ? I18n.count(g.count, radioMode) : "");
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
        Map<String, Group> byCode = new HashMap<>();
        TvRepository.Data tvData = tv.data();
        for (Group g : radioMode ? groups : tvData != null ? tvData.countries : new ArrayList<Group>()) {
            if (g.type != Group.COUNTRY) continue;
            byCode.put(g.id.equalsIgnoreCase("UK") ? "GB" : g.id.toUpperCase(Locale.ROOT), g);
        }
        globe.setGroups(byCode);
        if (!globe.hasAnyCountry()) {
            toast(I18n.t(radioMode ? "The station list is still loading" : "The channel list is still loading"));
            if (globeFromStats) leaveExploredGlobe(true);
            return;
        }
        focusChannelsWhenLoaded = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
        String start = startCode != null ? startCode
                : currentGroup != null && currentGroup.type == Group.COUNTRY ? currentGroup.id
                : !radioMode && browseCountry != null ? browseCountry : deviceCountry();
        if (start.equalsIgnoreCase("UK")) start = "GB";
        globeOverlay.setVisibility(View.VISIBLE);
        globe.requestFocus();
        globe.selectCode(start.toUpperCase(Locale.ROOT), false);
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
        // Only the list that has focus shows the bright ring, so there is never more than one focus mark.
        StateListDrawable sel = new StateListDrawable();
        sel.addState(new int[]{android.R.attr.state_focused}, round(0x403B82F6, ACCENT, dp(3)));
        sel.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        lv.setSelector(sel);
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
        randomPlayback.cancel();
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
        setGroups(new ArrayList<>(), null, false);
        loadToken++;
        setChannels(I18n.t("TV channels"), new ArrayList<>(),
                I18n.t("Loading the channel list…\nThe first launch takes a little longer."));
        runBg(() -> {
            String err = null;
            try {
                tv.load(getFilesDir(), force, msg -> postUi(() -> {
                    if (!radioMode && tvLoading) emptyText.setText(msg);
                }));
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            final String error = err;
            postUi(() -> {
                tvLoading = false;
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

    private void buildTvGroups() {
        TvRepository.Data d = tv.data();
        List<Group> g = new ArrayList<>();
        g.add(new Group(Group.FAVORITES, "fav", "★  " + I18n.t("Favorites"), 0));
        if (settingInt("recentCount", 10) > 0) g.add(new Group(Group.RECENT, "recent", "🕘  " + I18n.t("Recent"), 0));
        g.add(new Group(Group.CUSTOM, "custom", "➕  " + I18n.t("My channels"), 0));
        g.add(new Group(Group.SEARCH, "search", "🔍  " + I18n.t("Search & browse"), 0));
        g.add(new Group(Group.GLOBE, "globe", "🌍  " + I18n.t("Globe"), 0));
        g.add(new Group(Group.RANDOM, "random", "🎲  " + I18n.t("Random channel"), 0));
        g.add(new Group(Group.STATS, "stats", "📊  " + I18n.t("Stats"), 0));
        g.add(new Group(Group.SETTINGS, "settings", "⚙  " + I18n.t("Settings"), 0));
        g.add(new Group(Group.REFRESH, "refresh", "↻  " + I18n.t("Refresh channel list"), 0));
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
        setGroups(new ArrayList<>(), null, false);
        loadToken++;
        setChannels(I18n.t("Radio"), new ArrayList<>(), I18n.t("Loading radio stations…"));
        runBg(() -> {
            List<Group> result;
            try {
                result = radio.countries();
            } catch (Exception e) {
                result = new ArrayList<>();
            }
            final List<Group> fr = result;
            postUi(() -> {
                if (radioMode) setRadioGroups(fr);
            });
        });
    }

    private void setRadioGroups(List<Group> countries) {
        List<Group> g = new ArrayList<>();
        g.add(new Group(Group.FAVORITES, "fav", "★  " + I18n.t("Favorites"), 0));
        if (settingInt("recentCount", 10) > 0) g.add(new Group(Group.RECENT, "recent", "🕘  " + I18n.t("Recent"), 0));
        g.add(new Group(Group.CUSTOM, "custom", "➕  " + I18n.t("My stations"), 0));
        g.add(new Group(Group.SEARCH, "search", "🔍  " + I18n.t("Search"), 0));
        g.add(new Group(Group.GLOBE, "globe", "🌍  " + I18n.t("Globe"), 0));
        g.add(new Group(Group.RANDOM, "random", "🎲  " + I18n.t("Random station"), 0));
        g.add(new Group(Group.POPULAR, "popular", "🔥  " + I18n.t("Popular worldwide"), 0));
        g.add(new Group(Group.STATS, "stats", "📊  " + I18n.t("Stats"), 0));
        g.add(new Group(Group.SETTINGS, "settings", "⚙  " + I18n.t("Settings"), 0));
        if (!countries.isEmpty()) {
            g.add(Group.header(I18n.upper("Radio stations by country")));
            g.addAll(countries);
        }
        g.add(Group.header(" "));
        g.add(new Group(Group.REFRESH, "refresh", "↻  " + I18n.t("Refresh stations"), 0));
        setGroups(g, countries.isEmpty() ? "popular" : deviceCountry(), true);
    }

    private String deviceCountry() {
        String c = getResources().getConfiguration().getLocales().get(0).getCountry();
        return c == null ? "" : c.toUpperCase(Locale.US);
    }

    /** Replaces the left menu and opens the preferred entry (a country code or special id). */
    private void setGroups(List<Group> list, String preferredId, boolean open) {
        groups = list;
        groupAdapter.notifyDataSetChanged();
        leftList.clearChoices();
        if (list.isEmpty()) return;
        if (!open) {
            if (!fullscreen) focusLeft();
            return;
        }
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(preferredId)) { idx = i; break; }
        if (idx < 0) for (int i = 0; i < list.size(); i++) if (list.get(i).type == Group.COUNTRY) { idx = i; break; }
        if (idx < 0) idx = 0;
        leftList.setSelection(idx);
        openGroup(list.get(idx));
        if (!fullscreen) focusLeft();
        if (!resumedLast) {
            resumedLast = true;
            resumeLastChannel();
        }
    }

    private void openGroup(Group g) {
        currentGroup = g;
        if (g.type == Group.COUNTRY) {
            if (radioMode) lastRadioCountry = g.id;
            else lastTvCountry = g.id;
        }
        int pos = groups.indexOf(g);
        if (pos >= 0) leftList.setItemChecked(pos, true);
        // Hiding a focused view lets Android pick any focusable (often the 🔍 button), so hand focus over first.
        if (g.type != Group.SEARCH && (searchBox.hasFocus() || isInside(getCurrentFocus(), browseBar))) focusLeft();
        searchBox.setVisibility(g.type == Group.SEARCH ? View.VISIBLE : View.GONE);
        browseBar.setVisibility(g.type == Group.SEARCH ? View.VISIBLE : View.GONE);
        final int token = ++loadToken;
        String nothingHere = I18n.t(radioMode ? "No stations here." : "No channels here.");
        switch (g.type) {
            case Group.CUSTOM: {
                List<Group> add = new ArrayList<>();
                add.add(new Group(Group.ADD_CUSTOM, "add", "＋  " + I18n.t(radioMode ? "Add a station" : "Add a channel"), 0));
                setResults("➕  " + I18n.t(radioMode ? "My stations" : "My channels"), add, customs.list(radioMode), "");
                break;
            }
            case Group.RECENT:
                setChannels("🕘  " + I18n.t("Recent"), recents.list(radioMode, settingInt("recentCount", 10)), I18n.t(radioMode
                        ? "Nothing here yet.\nStations you listen to show up here."
                        : "Nothing here yet.\nChannels you watch show up here."));
                break;
            case Group.FAVORITES:
                setChannels("★  " + I18n.t("Favorites"), favorites.list(radioMode), noFavorites());
                break;
            case Group.SEARCH:
                runSearch(searchBox.getText().toString());
                break;
            case Group.POPULAR:
                loadAsync(token, g.label, () -> radio.popular(), I18n.t("No stations found."));
                break;
            case Group.COUNTRY:
                if (radioMode) {
                    loadPaged(token, g.label, null, l -> radio.byCountry(g.id, l), I18n.t("No stations found."));
                } else {
                    TvRepository.Data d = tv.data();
                    setChannels(g.label, d != null ? d.byCountry.get(g.id) : null, nothingHere);
                }
                break;
            case Group.CATEGORY: {
                TvRepository.Data d = tv.data();
                setChannels(g.label, d != null ? d.byCategory.get(g.id) : null, nothingHere);
                break;
            }
            default:
                break;
        }
    }

    private boolean sortAz() {
        return "az".equals(setting("sortOrder", "popular"));
    }

    /** Saved lists (favorites, recent, your own) keep their own order; Sort lists applies to the rest. */
    private boolean sortableGroup() {
        return currentGroup == null || (currentGroup.type != Group.FAVORITES && currentGroup.type != Group.RECENT
                && currentGroup.type != Group.CUSTOM);
    }

    /** The order Sort lists gives, or null to keep the list's own order. */
    private java.util.Comparator<Channel> displayOrder() {
        String order = setting("sortOrder", "popular");
        if (order.equals("az")) return I18n::compareNames;
        if ((order.equals("mine") || !radioMode) && !stats.isEmpty()) {
            return (a, b) -> Long.compare(stats.msFor(b.key()), stats.msFor(a.key()));
        }
        return null;
    }

    /** Adds a page to an already-sorted list in one pass, ties after what's already there. */
    private void addSorted(List<Channel> list, List<Channel> page) {
        java.util.Comparator<Channel> order = sortableGroup() ? displayOrder() : null;
        if (order == null) {
            list.addAll(page);
            return;
        }
        List<Channel> add = new ArrayList<>(page);
        sortForDisplay(add);
        mergeSorted(list, add, order);
    }

    static <T> void mergeSorted(List<T> sorted, List<T> add, java.util.Comparator<? super T> order) {
        List<T> out = new ArrayList<>(sorted.size() + add.size());
        int i = 0, j = 0;
        while (i < sorted.size() && j < add.size()) {
            out.add(order.compare(add.get(j), sorted.get(i)) < 0 ? add.get(j++) : sorted.get(i++));
        }
        while (i < sorted.size()) out.add(sorted.get(i++));
        while (j < add.size()) out.add(add.get(j++));
        sorted.clear();
        sorted.addAll(out);
    }

    private void sortForDisplay(List<Channel> list) {
        String order = setting("sortOrder", "popular");
        if (order.equals("az")) {
            I18n.sortByName(list);
        } else if ((order.equals("mine") || !radioMode) && !stats.isEmpty()) {
            // What's been played most on this TV comes first; the stable sort keeps everything else in
            // its usual order (radio by listener clicks, TV A–Z). TV has no popularity data of its own,
            // so this is also what "most popular" means for TV.
            Collections.sort(list, (a, b) -> Long.compare(stats.msFor(b.key()), stats.msFor(a.key())));
        }
        // Otherwise radio keeps the directory's own order, which is by listener clicks.
    }

    private String noFavorites() {
        return I18n.t(radioMode ? "No favorites yet.\nHold OK on a station to add it here."
                : "No favorites yet.\nHold OK on a channel to add it here.");
    }

    private void loadAsync(int token, String title, Callable<List<Channel>> job, String emptyMessage) {
        loadAsync(token, title, null, job, emptyMessage);
    }

    /** @param countries country rows to show above the channels (search results), or null */
    private void loadAsync(int token, String title, List<Group> countries, Callable<List<Channel>> job, String emptyMessage) {
        setResults(title, countries, new ArrayList<>(), I18n.t("Loading…"));
        runBg(() -> {
            List<Channel> result;
            String err = null;
            try {
                result = job.call();
            } catch (Exception e) {
                result = new ArrayList<>();
                err = I18n.t("Couldn't load this list.\nCheck the internet connection and try again.");
            }
            final List<Channel> fr = result;
            final String fe = err;
            postUi(() -> {
                if (token == loadToken) setResults(title, countries, fr, fe != null ? fe : emptyMessage);
            });
        });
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
        setChipRowVisible(browseCategoryRow, false);
        if (q.isEmpty()) {
            setChannels("🔍  " + I18n.t("Search"), new ArrayList<>(), I18n.t(radioMode
                    ? "Type a station or country name, then press Search."
                    : "Type part of a channel or country name."));
            return;
        }
        String title = "🔍  “" + q + "”";
        List<Group> countries = matchCountries(q);
        if (radioMode) {
            loadPaged(token, title, countries, l -> radio.search(q, l), I18n.f("No stations match “%s”.", q));
            return;
        }
        TvRepository.Data d = tv.data();
        List<Channel> out = new ArrayList<>();
        if (d != null) {
            String nq = norm(q);
            for (Channel c : d.all) if (c.searchName().contains(nq)) out.add(c);
        }
        setResults(title, countries, out, I18n.f("No channels or countries match “%s”.", q));
    }

    // ------------------------------------------------------------------ search & browse (TV)

    /** The query, the chosen country and the chosen category all narrow the same list. */
    private void browseTv(String q) {
        TvRepository.Data d = tv.data();
        setChipRowVisible(browseCountryRow, d != null);
        setChipRowVisible(browseCategoryRow, d != null);
        if (d == null) {
            setChannels("🔍  " + I18n.t("Search & browse"), new ArrayList<>(), I18n.t("Loading…"));
            return;
        }
        if (browseCountry != null && !d.byCountry.containsKey(browseCountry)) browseCountry = null;
        if (browseCategory != null && !browseCategory.isEmpty() && !d.byCategory.containsKey(browseCategory)) browseCategory = null;
        if (browseCountryList && q.isEmpty()) {
            fillBrowseChips(d, null, 0);
            setResults("🌍  " + I18n.t("Choose a country"), new ArrayList<>(d.countries), new ArrayList<>(), "");
            for (int i = 0; i < d.countries.size(); i++) {
                if (d.countries.get(i).id.equals(browseCountry)) channelList.setSelection(i);
            }
            return;
        }
        browseCountryList = false;
        String nq = norm(q);
        List<Channel> base = filterDisplayChannels(browseCountry != null ? d.byCountry.get(browseCountry) : d.all);
        List<Channel> out = new ArrayList<>();
        Map<String, Integer> categoryCounts = new HashMap<>();
        int total = 0;
        for (Channel c : base) {
            if (!nq.isEmpty() && !c.searchName().contains(nq)) continue;
            total++;
            boolean any = false;
            for (String id : c.categories) {
                if (id == null || id.isEmpty()) continue;
                categoryCounts.merge(id, 1, Integer::sum);
                any = true;
            }
            if (!any) categoryCounts.merge("", 1, Integer::sum);
            if (inCategory(c, browseCategory)) out.add(c);
        }
        // Typing a country or category name offers it as a row; OK applies it as a filter.
        List<Group> rows = new ArrayList<>();
        if (!nq.isEmpty()) {
            for (Group g : d.countries) {
                if (!g.id.equals(browseCountry) && I18n.countryMatches(g.id, countryName(g), nq)) rows.add(g);
            }
            for (Group g : d.categories) {
                if (g.id.equals(browseCategory)) continue;
                if (norm(g.label).contains(nq) || g.id.contains(nq)) rows.add(g);
            }
        }
        fillBrowseChips(d, categoryCounts, total);
        String where = browseCountry != null ? browseCountryLabel(d) : "🌍  " + I18n.t("All countries");
        if (browseCategory != null) where += "  ·  " + categoryLabel(browseCategory);
        String title = q.isEmpty() ? where : "🔍  “" + q + "”" + (browseCountry != null || browseCategory != null
                ? "  ·  " + where.replace("🌍  ", "") : "");
        setResults(title, rows, out, q.isEmpty() ? I18n.t("No channels here.")
                : I18n.f("No channels or countries match “%s”.", q));
    }

    private String browseCountryLabel(TvRepository.Data d) {
        for (Group g : d.countries) if (g.id.equals(browseCountry)) return g.label;
        return browseCountry;
    }

    private LinearLayout browseChipRow() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(dp(2), dp(3), dp(2), dp(3));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row);
        hs.setVisibility(View.GONE);
        browseBar.addView(hs, new LinearLayout.LayoutParams(MATCH, WRAP));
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
        searchBox.requestFocus();
    }

    /** @param categoryCounts channels per category among the current results, or null while choosing a country */
    private void fillBrowseChips(TvRepository.Data d, Map<String, Integer> categoryCounts, int total) {
        rebuildChips(browseCountryRow, () -> {
            browseChip(browseCountryRow, "*", "🌍  " + I18n.t("All countries"), browseCountry == null && !browseCountryList,
                    () -> chooseBrowseCountry(null, false));
            // One drop-down for the rest: it lists every country, with its channel count.
            String chosen = browseCountry != null ? browseCountryLabel(d) : I18n.t("Choose a country");
            browseChip(browseCountryRow, "list", chosen + "  ▾", browseCountry != null || browseCountryList,
                    this::showBrowseCountryList);
        });
        rebuildChips(browseCategoryRow, () -> {
            if (categoryCounts == null) {
                setChipRowVisible(browseCategoryRow, false);
                return;
            }
            setChipRowVisible(browseCategoryRow, true);
            browseChip(browseCategoryRow, "*", I18n.t("All categories") + "  " + total, browseCategory == null,
                    () -> chooseBrowseCategory(null, false));
            List<String> ids = new ArrayList<>(categoryCounts.keySet());
            if (browseCategory != null && !ids.contains(browseCategory)) ids.add(browseCategory);
            Collections.sort(ids, (a, b) -> a.isEmpty() != b.isEmpty() ? (a.isEmpty() ? 1 : -1)
                    : I18n.compare(categoryLabel(a), categoryLabel(b)));
            for (String id : ids) {
                Integer n = categoryCounts.get(id);
                browseChip(browseCategoryRow, id, categoryLabel(id) + "  " + (n == null ? 0 : n), id.equals(browseCategory),
                        () -> chooseBrowseCategory(id, false));
            }
        });
    }

    private void showBrowseCountryList() {
        browseCountryList = true;
        setQuery("");
        runSearch("");
        if (!shownCountries.isEmpty()) channelList.requestFocus();
    }

    /** @param fromList chosen from the results (or the globe): the query is cleared and focus goes to the channels */
    private void chooseBrowseCountry(String code, boolean fromList) {
        browseCountry = code;
        browseCountryList = false;
        // Keep the category (Sports, then Japan), unless the new country has nothing in it.
        TvRepository.Data d = tv.data();
        if (browseCategory != null && d != null) {
            boolean any = false;
            for (Channel c : d.pickerSource(code, null)) if (inCategory(c, browseCategory)) { any = true; break; }
            if (!any) browseCategory = null;
        }
        if (code != null) lastTvCountry = code;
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
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
            if (channelAdapter.getCount() > 0) {
                channelList.requestFocus();
                channelList.setSelection(Math.max(0, indexOf(shown, current) + shownCountries.size()));
            } else {
                View chip = selectedChip(browseCategoryRow);
                (chip != null ? chip : searchBox).requestFocus();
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

    private void saveBrowse() {
        statePrefs.edit().putString("browseCountry", browseCountry == null ? "" : browseCountry)
                .putString("browseCategory", browseCategory == null ? "-" : browseCategory).apply();
    }

    private void loadBrowse() {
        String country = statePrefs.getString("browseCountry", null);
        browseCountry = country == null || country.isEmpty() ? null : country;
        if (browseCountry != null) lastTvCountry = browseCountry;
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

    private String recentSearchKey() {
        return radioMode ? "recentSearchesRadio" : "recentSearchesTv";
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
        List<String> list = addRecentSearch(stringList(statePrefs.getString(recentSearchKey(), null)), query, MAX_RECENT_SEARCHES);
        statePrefs.edit().putString(recentSearchKey(), new JSONArray(list).toString()).apply();
    }

    private void fillRecentSearches(String q) {
        List<String> list = stringList(statePrefs.getString(recentSearchKey(), null));
        boolean show = q.isEmpty() && !list.isEmpty() && (radioMode || !browseCountryList);
        if (!show && recentSearchRow.findFocus() != null) searchBox.requestFocus();
        setChipRowVisible(recentSearchRow, show);
        if (!show) return;
        rebuildChips(recentSearchRow, () -> {
            TextView label = text(13, MUTED, true);
            label.setText(I18n.t("Recent searches"));
            label.setPadding(dp(4), 0, dp(10), 0);
            recentSearchRow.addView(label);
            for (String s : list) {
                TextView chip = browseChip(recentSearchRow, s, "🕘  " + s, false, () -> {
                    setQuery(s);
                    rememberSearch(s);
                    runSearch(s);
                    if (channelAdapter.getCount() > 0) channelList.requestFocus();
                    else searchBox.requestFocus();
                });
                chip.setOnLongClickListener(v -> {
                    List<String> left = stringList(statePrefs.getString(recentSearchKey(), null));
                    left.remove(s);
                    statePrefs.edit().putString(recentSearchKey(), new JSONArray(left).toString()).apply();
                    fillRecentSearches(searchBox.getText().toString().trim());
                    return true;
                });
            }
        });
    }

    /** Countries in the current menu whose name contains the query, or whose code equals it (e.g. "uk"). */
    private List<Group> matchCountries(String q) {
        String nq = norm(q);
        List<Group> out = new ArrayList<>();
        if (nq.isEmpty()) return out;
        for (Group g : groups) {
            if (g.type != Group.COUNTRY) continue;
            // The shown (possibly translated) name, the English name, or the code all match.
            if (I18n.countryMatches(g.id, countryName(g), nq)) {
                out.add(g);
            }
        }
        return out;
    }

    /** A country row's label without its leading flag, e.g. "🇩🇪  Germany" → "Germany". */
    private static String countryName(Group g) {
        int i = g.label.indexOf("  ");
        return i >= 0 ? g.label.substring(i + 2) : g.label;
    }

    private void setChannels(String title, List<Channel> list, String emptyMessage) {
        setResults(title, null, list, emptyMessage);
    }

    private List<Channel> filterDisplayChannels(List<Channel> list) {
        if (list == null) return null;
        boolean userList = currentGroup != null && (currentGroup.type == Group.FAVORITES
                || currentGroup.type == Group.RECENT || currentGroup.type == Group.CUSTOM);
        if (userList) return list;
        if (!radioMode && on("hideGeo", false)) {
            List<Channel> open = new ArrayList<>();
            for (Channel c : list) if (!c.allGeoBlocked()) open.add(c);
            list = open;
        }
        if (on("hideFailed", false)) {
            // Streams that didn't play the last time (within a week); your own lists always show everything.
            List<Channel> working = new ArrayList<>();
            for (Channel c : list) if (!stats.recentlyFailed(c.key()) || c == current) working.add(c);
            list = working;
        }
        String bLang = setting("broadcastLang", "any");
        if (!bLang.equals("any")) {
            List<Channel> matching = new ArrayList<>();
            for (Channel c : list) if (c.hasLanguage(bLang) || c == current) matching.add(c);
            list = matching;
        }
        return list;
    }

    private void setResults(String title, List<Group> countries, List<Channel> list, String emptyMessage) {
        list = filterDisplayChannels(list);
        if (list != null && sortableGroup()) {
            list = new ArrayList<>(list); // never reorder the repository's own list
            sortForDisplay(list);
        }
        shownCountries = countries != null ? countries : new ArrayList<>();
        shown = list != null ? list : new ArrayList<>();
        resultsTitle = title;
        loadingMore = false;
        filterKey = null;
        boolean countryView = countries == null && currentGroup != null && currentGroup.type == Group.COUNTRY;
        countryAll = countryView ? shown : null;
        buildChips();
        int nc = shownCountries.size();
        updateTitle();
        emptyText.setText(emptyMessage);
        channelAdapter.notifyDataSetChanged();
        channelList.clearChoices();
        int idx = indexOf(shown, current);
        if (idx >= 0) {
            channelList.setItemChecked(idx + nc, true);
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

    private void updateTitle() {
        String count = "";
        int realCountries = 0;
        for (Group g : shownCountries) if (g.type == Group.COUNTRY) realCountries++;
        if (realCountries > 0) count += realCountries == 1 ? I18n.t("1 country") : I18n.f("%d countries", realCountries);
        // Kept short so a long count never squeezes the title down to "…".
        if (!shown.isEmpty()) count += (count.isEmpty() ? "" : " · ") + shown.size();
        if (filterKey != null && countryAll != null) count = shown.size() + " / " + countryAll.size();
        if (loadingMore && !shown.isEmpty()) count += "  ·  " + I18n.t("loading more…");
        middleTitle.setText(resultsTitle);
        middleCount.setText(count);
    }

    /** A radio query that delivers its stations page by page. */
    private interface PagedJob {
        List<Channel> run(RadioRepository.PageListener listener) throws Exception;
    }

    /**
     * Like loadAsync, but shows the first page as soon as it arrives and appends the rest,
     * so a country with thousands of stations is browsable within a second or two.
     */
    private void loadPaged(int token, String title, List<Group> countries, PagedJob job, String emptyMessage) {
        setResults(title, countries, new ArrayList<>(), I18n.t("Loading…"));
        loadingMore = true;
        final boolean[] first = {true}; // touched only on the UI thread
        runBg(() -> {
            String err = null;
            try {
                job.run(added -> {
                    if (token != loadToken) return false; // user moved on; stop downloading
                    final List<Channel> page = new ArrayList<>(added);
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
                            if (countryAll != null && countryAll != shown) {
                                addSorted(countryAll, filtered);
                                List<Channel> inCategory = new ArrayList<>();
                                for (Channel c : filtered) if (inCategory(c, filterKey)) inCategory.add(c);
                                addSorted(shown, inCategory);
                            } else {
                                addSorted(shown, filtered);
                            }
                            if (sortableGroup()) {
                                int idx = keep != null ? shown.indexOf(keep) : -1;
                                if (idx >= 0) channelList.setSelection(idx + shownCountries.size());
                            }
                            channelList.clearChoices();
                            int curIdx = indexOf(shown, current);
                            if (curIdx >= 0) channelList.setItemChecked(curIdx + shownCountries.size(), true);
                            if (countryAll != null && chipRow.getChildCount() > 0) {
                                ((TextView) chipRow.getChildAt(0)).setText(I18n.t("All") + "  " + countryAll.size());
                            }
                            channelAdapter.notifyDataSetChanged();
                            updateTitle();
                        }
                    });
                    return true;
                });
            } catch (Exception e) {
                err = I18n.t("Couldn't load this list.\nCheck the internet connection and try again.");
            }
            final String fe = err;
            postUi(() -> {
                if (token != loadToken) return;
                if (first[0]) {
                    first[0] = false;
                    setResults(title, countries, new ArrayList<>(), fe != null ? fe : emptyMessage);
                } else {
                    loadingMore = false;
                    updateTitle();
                    buildChips(); // counts are final now that every page is in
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
        String name = new Locale(code).getDisplayLanguage(I18n.locale());
        if (name == null || name.isEmpty()) return code;
        return name.substring(0, 1).toUpperCase(I18n.locale()) + name.substring(1);
    }

    private static String[][] sortedBroadcastLanguages() {
        List<String[]> list = new ArrayList<>();
        for (String code : BROADCAST_LANG_CODES) {
            list.add(new String[]{code, broadcastLangName(code)});
        }
        Collections.sort(list, (a, b) -> I18n.compare(a[1], b[1]));
        String[] values = new String[list.size() + 1];
        String[] labels = new String[list.size() + 1];
        values[0] = "any";
        labels[0] = "Any";
        for (int i = 0; i < list.size(); i++) {
            values[i + 1] = list.get(i)[0];
            labels[i + 1] = list.get(i)[1];
        }
        return new String[][]{values, labels};
    }

    private static List<Channel> filterByLanguage(List<Channel> list, String iso2) {
        if (list == null || iso2 == null || iso2.equals("any")) return list;
        List<Channel> out = new ArrayList<>();
        for (Channel c : list) if (c.hasLanguage(iso2)) out.add(c);
        return out;
    }

    /** TV categories (iptv-org): id and English label (translated via I18n). */
    private static final String[][] TV_CATEGORIES = {
            {"animation", "Animation"},
            {"auto", "Auto"},
            {"business", "Business"},
            {"classic", "Classic"},
            {"comedy", "Comedy"},
            {"cooking", "Cooking"},
            {"culture", "Culture"},
            {"documentary", "Documentary"},
            {"education", "Education"},
            {"entertainment", "Entertainment"},
            {"family", "Family"},
            {"general", "General"},
            {"interactive", "Interactive"},
            {"kids", "Kids"},
            {"legislative", "Legislative"},
            {"lifestyle", "Lifestyle"},
            {"movies", "Movies"},
            {"music", "Music"},
            {"news", "News"},
            {"outdoor", "Outdoor"},
            {"public", "Public"},
            {"relax", "Relax"},
            {"religious", "Religious"},
            {"science", "Science"},
            {"series", "Series"},
            {"shop", "Shop"},
            {"sports", "Sports"},
            {"travel", "Travel"},
            {"weather", "Weather"},
    };

    /** Builds {values, labels} for a Settings choice with "Any" first and the rest sorted in the UI language. */
    private static String[][] sortedChoices(String[][] items) {
        List<String[]> list = new ArrayList<>(Arrays.asList(items));
        Collections.sort(list, (a, b) -> I18n.compare(I18n.t(a[1]), I18n.t(b[1])));
        String[] values = new String[list.size() + 1];
        String[] labels = new String[list.size() + 1];
        values[0] = "any";
        labels[0] = "Any";
        for (int i = 0; i < list.size(); i++) {
            values[i + 1] = list.get(i)[0];
            labels[i + 1] = list.get(i)[1];
        }
        return new String[][]{values, labels};
    }

    private static String[] radioGenreTags(String key) {
        for (String[] g : RADIO_GENRES) {
            if (g[0].equals(key)) return Arrays.copyOfRange(g, 2, g.length);
        }
        return new String[]{key};
    }

    private String randomCategoryLabel(boolean radio, String key) {
        if (radio) {
            for (String[] g : RADIO_GENRES) if (g[0].equals(key)) return I18n.t(g[1]);
        } else {
            for (String[] c : TV_CATEGORIES) if (c[0].equals(key)) return I18n.t(c[1]);
        }
        return categoryLabel(key);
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

    private String categoryLabel(String key) {
        if (key.isEmpty()) return I18n.t("Other");
        for (String[] g : RADIO_GENRES) if (radioMode && g[0].equals(key)) return I18n.t(g[1]);
        if (!radioMode) {
            TvRepository.Data d = tv.data();
            if (d != null) for (Group g : d.categories) if (g.id.equals(key)) return g.label;
        }
        return key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
    }

    /** Rebuilds the category chips for the current country, keeping focus on the same chip. */
    private void buildChips() {
        String focusedKey = null;
        boolean chipFocused = false;
        for (int i = 0; i < chipRow.getChildCount(); i++) {
            View v = chipRow.getChildAt(i);
            if (v.hasFocus()) {
                chipFocused = true;
                focusedKey = (String) v.getTag();
            }
        }
        chipRow.removeAllViews();
        if (countryAll == null || countryAll.isEmpty()) {
            chipScroll.setVisibility(View.GONE);
            return;
        }
        Map<String, Integer> counts = new HashMap<>();
        int[] genres = new int[RADIO_GENRES.length];
        int other = 0;
        for (Channel c : countryAll) {
            if (c.radio) {
                if (c.genreMask == 0) other++;
                for (int mask = c.genreMask; mask != 0; mask &= mask - 1) {
                    genres[Integer.numberOfTrailingZeros(mask)]++;
                }
            } else {
                boolean found = false;
                for (String id : c.categories) {
                    if (id == null || id.isEmpty()) continue;
                    counts.merge(id, 1, Integer::sum);
                    found = true;
                }
                if (!found) other++;
            }
        }
        for (int i = 0; i < genres.length; i++) {
            if (genres[i] > 0) counts.put(RADIO_GENRES[i][0], genres[i]);
        }
        if (other > 0) counts.put("", other);
        List<Map.Entry<String, Integer>> cats = new ArrayList<>(counts.entrySet());
        // Alphabetical by name, with "Other" always last.
        Collections.sort(cats, (a, b) -> a.getKey().isEmpty() != b.getKey().isEmpty()
                ? (a.getKey().isEmpty() ? 1 : -1)
                : I18n.compare(categoryLabel(a.getKey()), categoryLabel(b.getKey())));
        if (radioMode) { // skip genres with only a couple of stations
            List<Map.Entry<String, Integer>> top = new ArrayList<>();
            for (Map.Entry<String, Integer> e : cats) {
                if (!e.getKey().isEmpty() && e.getValue() >= 3) top.add(e);
            }
            cats = top;
        }
        if (cats.size() < 2 && filterKey == null) { // nothing to choose between
            chipScroll.setVisibility(View.GONE);
            return;
        }
        chipRow.addView(chip(null, I18n.t("All") + "  " + countryAll.size()));
        for (Map.Entry<String, Integer> e : cats) chipRow.addView(chip(e.getKey(), categoryLabel(e.getKey()) + "  " + e.getValue()));
        chipScroll.setVisibility(View.VISIBLE);
        if (chipFocused) {
            for (int i = 0; i < chipRow.getChildCount(); i++) {
                Object tag = chipRow.getChildAt(i).getTag();
                if (tag == null ? focusedKey == null : tag.equals(focusedKey)) chipRow.getChildAt(i).requestFocus();
            }
        }
    }

    private TextView chip(String key, String label) {
        TextView b = text(14, TEXT, true);
        b.setText(label);
        b.setTag(key);
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(7), dp(14), dp(7));
        b.setFocusable(true);
        b.setClickable(true);
        stylePill(b);
        b.setSelected(key == null ? filterKey == null : key.equals(filterKey));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.rightMargin = dp(8);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> applyFilter(key));
        return b;
    }

    /** Narrows the country's list to one category (null shows everything). */
    private void applyFilter(String key) {
        if (countryAll == null) return;
        filterKey = key;
        if (key == null) {
            shown = countryAll;
        } else {
            List<Channel> f = new ArrayList<>();
            for (Channel c : countryAll) if (inCategory(c, key)) f.add(c);
            shown = f;
        }
        for (int i = 0; i < chipRow.getChildCount(); i++) {
            Object tag = chipRow.getChildAt(i).getTag();
            chipRow.getChildAt(i).setSelected(tag == null ? key == null : tag.equals(key));
        }
        channelAdapter.notifyDataSetChanged();
        channelList.clearChoices();
        int idx = indexOf(shown, current);
        if (idx >= 0) channelList.setItemChecked(idx, true);
        channelList.setSelection(Math.max(0, idx));
        updateTitle();
    }

    /** Into Search & browse without the keyboard: the results first, else the chips, else the box. */
    private void enterBrowse() {
        if (channelAdapter.getCount() > 0) {
            channelList.requestFocus();
            return;
        }
        View chip = selectedChip(browseCategoryRow);
        if (chip == null) chip = selectedChip(browseCountryRow);
        if (chip != null) chip.requestFocus();
        else if (radioMode) searchBox.requestFocus();
        else focusLeft();
        if (radioMode && channelAdapter.getCount() == 0 && !searchBox.getText().toString().trim().isEmpty()) {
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
        searchBox.requestFocus();
        // Select the previous query so typing starts a new search instead of appending to it.
        searchBox.selectAll();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(searchBox, InputMethodManager.SHOW_IMPLICIT);
        // Fire TV ignores an implicit request made while focus is still moving; ask again explicitly
        // once the box has focus. Google TV's keyboard is already up by then, so this changes nothing there.
        ui.postDelayed(() -> {
            if (imm != null && searchBox.hasFocus()) imm.showSoftInput(searchBox, 0);
        }, 150);
        // The on-screen keyboard moves the cursor to the end when it attaches; select again after.
        ui.postDelayed(() -> { if (searchBox.hasFocus()) searchBox.selectAll(); }, 250);
    }

    /** Opens a country picked from search results, as if it had been chosen in the left menu. */
    private void openCountry(Group g) {
        if (!radioMode) {
            chooseBrowseCountry(g.id, true);
            return;
        }
        int idx = groups.indexOf(g);
        if (idx < 0) return; // menu was rebuilt since the search ran
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
        leftList.setSelection(idx);
        focusChannelsWhenLoaded = true; // radio countries load in the background
        openGroup(g);
        if (!shown.isEmpty()) {
            focusChannelsWhenLoaded = false;
            channelList.requestFocus();
            channelList.setSelection(Math.max(0, indexOf(shown, current)));
            // The keyboard closing can shuffle focus after this returns; claim it again once settled.
            final Group opened = g;
            channelList.postDelayed(() -> {
                if (currentGroup == opened && !fullscreen && !shown.isEmpty() && !channelList.hasFocus()) {
                    channelList.requestFocus();
                }
            }, 300);
        } else {
            focusLeft(); // stays here until the station list arrives
        }
    }

    private static int indexOf(List<Channel> list, Channel c) {
        if (c == null || list == null) return -1;
        String key = c.key();
        for (int i = 0; i < list.size(); i++) if (list.get(i).key().equals(key)) return i;
        return -1;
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
            buildRadioGroups();
        } else {
            startTvLoad(true);
        }
    }

    /** The last country opened in each mode, for random picks limited to "the country you're on". */
    private String lastTvCountry, lastRadioCountry;

    private final RandomPlayback randomPlayback = new RandomPlayback();
    private boolean pickingRandom;

    /** A random index, skipping already-tried streams, recent failures and hidden region-locked ones. */
    private int randomPick(List<Channel> l) {
        List<Integer> fresh = new ArrayList<>();
        List<Integer> untried = new ArrayList<>();
        boolean hideGeo = on("hideGeo", false);
        for (int i = 0; i < l.size(); i++) {
            Channel c = l.get(i);
            if (randomPlayback.tried.contains(c.key())) continue;
            if (hideGeo && c.allGeoBlocked()) continue;
            untried.add(i);
            if (!stats.recentlyFailed(c.key())) fresh.add(i);
        }
        if (!fresh.isEmpty()) return fresh.get(random.nextInt(fresh.size()));
        // With Hide streams that failed on, a recent failure is never picked.
        if (!untried.isEmpty() && !on("hideFailed", false)) return untried.get(random.nextInt(untried.size()));
        return -1;
    }

    private void playRandomPick(List<Channel> l) {
        int pick = randomPick(l);
        if (pick < 0) {
            randomPlayback.cancel();
            if (randomPlayback.tried.isEmpty()) {
                toast(I18n.t(radioMode ? "No stations found." : "No channels here."));
            } else {
                spinner.setVisibility(View.GONE);
                status(I18n.t(radioMode ? "This station isn't working right now.\nIt may be offline or blocked in your region."
                        : "This channel isn't working right now.\nIt may be offline or blocked in your region."));
            }
            return;
        }
        randomPlayback.tried.add(l.get(pick).key());
        pickingRandom = true;
        play(l, pick, true);
        pickingRandom = false;
    }

    /** Random channel / station: keeps picking another one until a stream actually plays. */
    private void playRandom() {
        randomPlayback.begin();
        playRandomNext();
    }

    private List<Channel> filterByCategory(List<Channel> list, String key) {
        List<Channel> out = new ArrayList<>();
        if (list != null) {
            for (Channel c : list) if (inCategory(c, key)) out.add(c);
        }
        return out;
    }

    private static List<Channel> tvChannelsForCountry(TvRepository.Data d, String code) {
        if (d == null || code == null) return null;
        String c = code.toUpperCase(Locale.ROOT);
        List<Channel> l = d.byCountry.get(c);
        if ((l == null || l.isEmpty()) && c.equals("GB")) l = d.byCountry.get("UK");
        else if ((l == null || l.isEmpty()) && c.equals("UK")) l = d.byCountry.get("GB");
        return l;
    }

    private static String countryDisplayName(String code) {
        if (code == null || code.length() != 2) return "";
        return I18n.country(code, I18n.countryEnglish(code));
    }

    private void playRandomNext() {
        int request = randomPlayback.token();
        String from = setting("randomFrom", "all");
        boolean chosenCountry = from.length() == 2;
        boolean oneCountry = from.equals("country") || chosenCountry;
        String bLang = setting("broadcastLang", "any");
        boolean filterLang = !bLang.equals("any");
        if (radioMode) {
            String country = normalizeCountryCode(chosenCountry ? from
                    : (lastRadioCountry != null ? lastRadioCountry : deviceCountry()));
            String genre = setting("randomRadioGenre", "any");
            boolean filterGenre = !genre.equals("any");
            runBg(() -> {
                try {
                    List<Channel> l;
                    if (oneCountry) {
                        List<Channel> fromCountry = radio.byCountry(country, added -> true);
                        if (filterGenre) {
                            l = filterByCategory(fromCountry, genre);
                        } else if (chosenCountry) {
                            l = fromCountry;
                        } else {
                            l = fromCountry != null && !fromCountry.isEmpty() ? fromCountry : radio.popular();
                        }
                        if (filterLang) l = filterByLanguage(l, bLang);
                    } else if (filterGenre) {
                        l = radio.byGenre(genre, radioGenreTags(genre));
                        if (filterLang) l = filterByLanguage(l, bLang);
                    } else if (filterLang) {
                        l = radio.byLanguage(bLang);
                    } else {
                        l = radio.popular();
                    }
                    final List<Channel> result = l;
                    postUi(() -> {
                        if (stopped || !radioMode || !randomPlayback.accepts(request)) return;
                        if (result == null || result.isEmpty()) {
                            randomPlayback.cancel();
                            if (oneCountry && country.length() == 2) {
                                toast(filterGenre
                                        ? I18n.f("No %s stations in %s", randomCategoryLabel(true, genre), countryDisplayName(country))
                                        : I18n.f("No stations in %s", countryDisplayName(country)));
                            } else {
                                toast(filterGenre
                                        ? I18n.f("No %s stations found", randomCategoryLabel(true, genre))
                                        : filterLang ? I18n.f("No %s stations found", broadcastLangName(bLang))
                                        : I18n.t("No stations found."));
                            }
                            return;
                        }
                        playRandomPick(result);
                    });
                } catch (Exception e) {
                    postUi(() -> {
                        if (stopped || !radioMode || !randomPlayback.accepts(request)) return;
                        randomPlayback.cancel();
                        toast(I18n.t("Couldn't reach the radio directory"));
                    });
                }
            });
            return;
        }
        TvRepository.Data d = tv.data();
        if (d == null || d.all.isEmpty()) {
            randomPlayback.cancel();
            toast(I18n.t("The channel list is still loading"));
            return;
        }
        String cat = setting("randomTvCategory", "any");
        boolean filterCat = !cat.equals("any");
        String country = chosenCountry ? from : (lastTvCountry != null ? lastTvCountry : deviceCountry());
        List<Channel> pool;
        if (oneCountry) {
            List<Channel> c = tvChannelsForCountry(d, country);
            if (filterCat) {
                pool = filterByCategory(c, cat);
            } else if (chosenCountry) {
                pool = c;
            } else {
                pool = c != null && !c.isEmpty() ? c : d.all;
            }
        } else if (filterCat) {
            pool = d.byCategory.get(cat);
        } else {
            pool = d.all;
        }
        if (filterLang) pool = filterByLanguage(pool, bLang);
        if (pool == null || pool.isEmpty()) {
            randomPlayback.cancel();
            if (oneCountry && country != null && country.length() == 2) {
                toast(filterCat
                        ? I18n.f("No %s channels in %s", randomCategoryLabel(false, cat), countryDisplayName(country))
                        : I18n.f("No channels in %s", countryDisplayName(country)));
            } else {
                toast(filterCat
                        ? I18n.f("No %s channels found", randomCategoryLabel(false, cat))
                        : filterLang ? I18n.f("No %s channels found", broadcastLangName(bLang))
                        : I18n.t("No channels here."));
            }
            return;
        }
        playRandomPick(pool);
    }

    private void resumeLastChannel() {
        String json = statePrefs.getString("last", null);
        if (json == null) json = prefs.getString("last", null);
        if (json == null || !on("resume", true)) return;
        boolean full = on("startFull", false) && !reopeningSettings;
        try {
            Channel c = Channel.fromJson(new JSONObject(json));
            if (c.sources.isEmpty()) return;
            String startMode = setting("startMode", "last");
            if (c.radio != radioMode && !startMode.equals("last")) return;
            int idx = c.radio == radioMode ? indexOf(shown, c) : -1;
            if (idx >= 0) play(shown, idx, full);
            else play(Collections.singletonList(c), 0, full);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ favorites

    private void toggleFavorite(Channel c) {
        boolean added = favorites.toggle(c);
        toast(added ? "★  " + I18n.t("Added to favorites") : I18n.t("Removed from favorites"));
        if (currentGroup != null && currentGroup.type == Group.FAVORITES && !fullscreen) {
            int sel = channelList.getSelectedItemPosition();
            setChannels("★  " + I18n.t("Favorites"), favorites.list(radioMode), noFavorites());
            if (sel >= 0 && !shown.isEmpty()) channelList.setSelection(Math.min(sel, shown.size() - 1));
            // Removing the last favorite empties the list, which can't hold focus; go back to the menu.
            if (shown.isEmpty()) focusLeft();
        } else {
            channelAdapter.notifyDataSetChanged();
        }
        if (fullscreen) {
            updateRadioStage();
            if (!multiView() && !quickMenuShowing()) showInfo();
        }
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
            // Live playlists are repaired as they load; the item carries the repair, which knows the feed's age.
            PlaylistRepair repair = new PlaylistRepair();
            item.setMimeType(MimeTypes.APPLICATION_M3U8).setTag(repair);
            return new HlsMediaSource.Factory(http).setPlaylistParserFactory(repair).createMediaSource(item.build());
        }
        if (p.endsWith(".mpd") || p.contains(".mpd/")) item.setMimeType(MimeTypes.APPLICATION_MPD);
        return new DefaultMediaSourceFactory(http).createMediaSource(item.build());
    }

    private void initPlayer() {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();
        player = new ExoPlayer.Builder(this)
                .setAudioAttributes(attrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        mainPane.bind(player);
        applyVolume();
        mainListener = new Player.Listener() {
            @Override
            public void onMediaMetadataChanged(MediaMetadata metadata) {
                String track = formatTrackMetadata(metadata);
                if (!TextUtils.equals(track, nowPlayingTrack)) {
                    nowPlayingTrack = track;
                    updateNowPlaying();
                    updateRadioStage();
                    if (fullscreen && infoBar.getVisibility() == View.VISIBLE) showInfo();
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_BUFFERING) {
                    spinner.setVisibility(View.VISIBLE);
                    armStall(mainStall, stallCheck);
                } else if (state == Player.STATE_READY) {
                    mainStall.ready();
                    if (!recorded && current != null) {
                        recorded = true;
                        stats.worked(current);
                        randomPlayback.cancel();
                        zapDirection = 0;
                        zapSkips = 0;
                        int limit = settingInt("recentCount", 10);
                        // Only channels that actually played; the open Recent list isn't reshuffled under you.
                        if (limit > 0) recents.add(current);
                    }
                    spinner.setVisibility(View.GONE);
                    ui.removeCallbacks(stallCheck);
                    failed = false;
                    status(null);
                    updateRadioStage();
                } else if (state == Player.STATE_ENDED) {
                    ui.removeCallbacks(stallCheck);
                    if (current != null) failover();
                } else {
                    spinner.setVisibility(View.GONE);
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (recoverFromError(mainPane, mainStall, player, stallCheck, error)) return;
                failover();
            }

            @Override
            public void onVideoSizeChanged(VideoSize size) {
                videoW = size.width;
                videoH = size.height;
                videoPar = size.pixelWidthHeightRatio > 0 ? size.pixelWidthHeightRatio : 1f;
                fitVideo();
                if (size.width > 0) audioLogo.setVisibility(View.GONE);
            }

            @Override
            public void onRenderedFirstFrame() {
                videoCover.setVisibility(View.GONE);
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                recordPlayTime();
                updateKeepScreenOn();
            }
        };
        player.addListener(mainListener);
    }

    private void onChannelClicked(int position) {
        if (position < 0 || position >= shown.size()) return;
        if (currentGroup != null && currentGroup.type == Group.SEARCH) rememberSearch(searchBox.getText().toString());
        Channel c = shown.get(position);
        if (current != null && c.key().equals(current.key())) {
            playlist = shown;
            playIndex = position;
            if (failed) retry();
            else enterFullscreen();
        } else {
            play(shown, position, false);
        }
    }

    private void play(List<Channel> list, int index, boolean goFullscreen) {
        if (list == null || index < 0 || index >= list.size()) return;
        Channel next = list.get(index);
        if (current != null && !current.key().equals(next.key())) {
            prevChannel = current;
            prevPlaylist = playlist;
            prevPlayIndex = playIndex;
        }
        playlist = list;
        playIndex = index;
        recordPlayTime(); // close out the time for the channel being left
        current = next;
        mainPane.tune(next.key());
        nowPlayingTrack = null;
        stats.tried(current);
        if (!pickingRandom) randomPlayback.cancel();
        recorded = false;
        paused = false;
        cancelAutoSkip();
        sourceIndex = 0;
        failed = false;
        status(null);
        startSource();
        updateNowPlaying();
        updateRadioStage();
        updateHints(getCurrentFocus());
        if (list == shown) channelList.setItemChecked(index + shownCountries.size(), true);
        channelAdapter.notifyDataSetChanged();
        try {
            statePrefs.edit().putString("last", current.toJson().toString()).apply();
        } catch (Exception ignored) {
        }
        if (goFullscreen && !fullscreen) enterFullscreen();
        else if (fullscreen && !multiView()) showInfo();
    }

    /** Jumps back and forth between the current channel and the previous one. */
    private void switchToPreviousChannel() {
        if (prevChannel == null) {
            toast(I18n.t("No previous channel yet"));
            return;
        }
        zapDirection = 0;
        zapSkips = 0;
        if (prevPlaylist != null && prevPlayIndex >= 0 && prevPlayIndex < prevPlaylist.size()
                && prevPlaylist.get(prevPlayIndex).key().equals(prevChannel.key())) {
            play(prevPlaylist, prevPlayIndex, fullscreen);
        } else {
            play(Collections.singletonList(prevChannel), 0, fullscreen);
        }
    }

    private void retry() {
        paused = false;
        cancelAutoSkip();
        failed = false;
        sourceIndex = 0;
        status(null);
        startSource();
        updateNowPlaying();
    }

    private void startSource() {
        if (current == null || current.sources.isEmpty()) return;
        Channel.Source s = current.sources.get(Math.min(sourceIndex, current.sources.size() - 1));
        MediaSource source = buildMediaSource(s);

        mainPane.resetTracks();
        videoW = videoH = 0;
        fitVideo();
        videoCover.setVisibility(View.VISIBLE);
        if (current.logo != null) {
            audioLogo.setVisibility(View.VISIBLE);
            images.load(current.logo, audioLogo, 400);
        } else {
            audioLogo.setImageDrawable(null);
            audioLogo.setVisibility(View.GONE);
        }
        spinner.setVisibility(View.VISIBLE);
        player.setMediaSource(source);
        mainStall.start(SystemClock.elapsedRealtime());
        player.prepare();
        player.setPlayWhenReady(true);
        armStall(mainStall, stallCheck);
    }

    /** Starts (or keeps) the once-a-second buffering check for a player. */
    private void armStall(StallWatch w, Runnable tick) {
        w.buffering(SystemClock.elapsedRealtime());
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 1000);
    }

    /**
     * While a stream buffers: keep waiting as long as data arrives, reload a stalled stream that had been
     * playing (at the live edge), and give up early when nothing has come in for a while.
     */
    private void stallTick(StallWatch w, ExoPlayer p, Runnable tick, Runnable fail) {
        if (p == null) return;
        StallWatch.Step step = w.check(SystemClock.elapsedRealtime(), p.getBufferedPosition(),
                settingInt("stallSecs", 10) * 1000L);
        if (step == StallWatch.Step.FAIL) {
            fail.run();
            return;
        }
        if (step == StallWatch.Step.RELOAD) {
            if (frozenLive(p)) {
                fail.run();
                return;
            }
            reloadAtLiveEdge(p);
        }
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 1000);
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

    /**
     * A stream that has played and then breaks (a live playlist that stops updating, a dropped connection,
     * falling behind the live window) is reloaded after a short pause, a few times, before it fails over.
     */
    private boolean recoverFromError(PaneView pane, StallWatch w, ExoPlayer p, Runnable tick, PlaybackException error) {
        if (p == null) return false;
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            // Fell behind the live window (a slow moment): rejoin the live edge at once, as often as needed.
            p.seekToDefaultPosition();
            p.prepare();
            return true;
        }
        if (frozenLive(p)) return false;
        long delay = w.retryAfterError(SystemClock.elapsedRealtime());
        if (delay < 0) return false;
        ui.removeCallbacks(tick);
        // After the idle state that follows the error, which hides the spinner.
        ui.post(() -> {
            if (pane.output == p && p.getPlayerError() != null) pane.spinner.setVisibility(View.VISIBLE);
        });
        MediaItem item = p.getCurrentMediaItem();
        ui.postDelayed(() -> {
            // Skipped when something else happened meanwhile: another channel, a retry, the player moved
            // to another pane, or WorldTV left the screen.
            if (stopped || pane.output != p || p.getPlayerError() == null || p.getCurrentMediaItem() != item) return;
            reloadAtLiveEdge(p);
            w.restart(SystemClock.elapsedRealtime());
            armStall(w, tick);
        }, delay);
        return true;
    }

    private String failedMessage() {
        if (current == null) return "";
        return I18n.t(current.radio ? "This station isn't working right now.\nIt may be offline or blocked in your region."
                : "This channel isn't working right now.\nIt may be offline or blocked in your region.")
                + (fullscreen ? "\n\n" + I18n.t("Press ↑ or ↓ for another one.") : "");
    }

    /** Tries the channel's next stream URL; gives up with a message when none are left. */
    private void failover() {
        ui.removeCallbacks(stallCheck);
        cancelAutoSkip();
        if (current == null || failed) return;
        if (sourceIndex + 1 < current.sources.size()) {
            sourceIndex++;
            status(I18n.f("Trying backup stream %d of %d…", sourceIndex + 1, current.sources.size()));
            startSource();
            updateNowPlaying();
            if (quickMenuShowing() && choiceReturnRow < 0) populateQuickMenu(-1); // "Switch stream" shows the new one
            return;
        }
        failed = true;
        stats.failed(current);
        stats.save();
        updateRadioStage();
        if (randomPlayback.retry()) {
            int request = randomPlayback.token();
            player.stop();
            status(I18n.t(current.radio ? "That station isn't working. Trying another…" : "That channel isn't working. Trying another…"));
            pendingAutoSkip = () -> {
                pendingAutoSkip = null;
                if (!stopped && randomPlayback.accepts(request)) playRandomNext();
            };
            ui.postDelayed(pendingAutoSkip, 600);
            return;
        }
        randomPlayback.cancel();
        if (fullscreen && !multiView() && zapDirection != 0 && zapSkips < MAX_ZAP_SKIPS
                && on("skipBrokenZap", true) && playlist != null && playlist.size() > 1) {
            zapSkips++;
            int dir = zapDirection;
            player.stop();
            status(I18n.t(current.radio ? "That station isn't working. Skipping to next…" : "That channel isn't working. Skipping to next…"));
            pendingAutoSkip = () -> {
                pendingAutoSkip = null;
                if (fullscreen && zapDirection == dir) zap(dir, true);
            };
            ui.postDelayed(pendingAutoSkip, 600);
            return;
        }
        zapDirection = 0;
        zapSkips = 0;
        player.stop();
        spinner.setVisibility(View.GONE);
        status(failedMessage());
    }

    private void zap(int delta) {
        zap(delta, false);
    }

    private void zap(int delta, boolean continuing) {
        if (playlist == null || playlist.isEmpty()) return;
        zapDirection = delta;
        if (!continuing) zapSkips = 0;
        int n = playlist.size();
        int i = ((playIndex + delta) % n + n) % n;
        play(playlist, i, false);
    }

    private void togglePause(int keyCode) {
        boolean active = !paused && (player.isPlaying() || player.getPlaybackState() == Player.STATE_BUFFERING);
        if (!active && multiView() && !paused) {
            for (int i = 0; i < splitCount - 1 && i < extraPanes.length; i++) {
                ExtraPane p = extraPanes[i];
                if (p != null && p.player != null && (p.player.isPlaying() || p.player.getPlaybackState() == Player.STATE_BUFFERING)) {
                    active = true;
                    break;
                }
            }
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE || (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && active)) {
            if (active) {
                paused = true;
                randomPlayback.cancel();
                ui.removeCallbacks(stallCheck);
                cancelAutoSkip();
                player.stop();
                if (multiView()) {
                    for (int i = 0; i < splitCount - 1 && i < extraPanes.length; i++) {
                        ExtraPane p = extraPanes[i];
                        if (p != null) {
                            p.cancelTimers();
                            if (p.player != null) p.player.stop();
                        }
                    }
                }
                status(I18n.t("Paused  ·  press ▶ to resume"));
            }
        } else if (!active) {
            paused = false;
            retry();
            if (multiView()) {
                for (int i = 0; i < splitCount - 1 && i < extraPanes.length; i++) {
                    ExtraPane p = extraPanes[i];
                    if (p != null && p.channel != null) {
                        p.failed = false;
                        p.ensurePlayer();
                        p.startSource();
                    }
                }
                applyVolume();
            }
        }
    }

    private void status(String message) {
        if (message == null) {
            statusText.setVisibility(View.GONE);
        } else {
            statusText.setText(message);
            statusText.setVisibility(View.VISIBLE);
        }
    }

    private void updateNowPlaying() {
        if (current == null) return;
        nowName.setText(current.name);
        String meta = current.meta();
        if (nowPlayingTrack != null && !nowPlayingTrack.isEmpty()) {
            meta = "♪  " + nowPlayingTrack + (meta.isEmpty() ? "" : "\n" + meta);
        }
        if (current.sources.size() > 1) {
            meta += (meta.isEmpty() ? "" : "\n") + I18n.f("Stream %d of %d", sourceIndex + 1, current.sources.size());
        }
        nowMeta.setText(meta);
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
        playerBox.addView(radioStage, 3, new FrameLayout.LayoutParams(MATCH, MATCH));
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
            ui.postDelayed(this, 60_000);
        }
    };

    private void updateRadioStageClock() {
        if (radioStageClock == null) return;
        String clock = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, I18n.locale())
                .format(new java.util.Date());
        String sleep = sleepBadge();
        radioStageClock.setText(sleep != null ? clock + "   ·   " + sleep : clock);
    }

    private void updateRadioStage() {
        if (radioStage == null) return;
        boolean show = fullscreen && !multiView() && current != null && current.radio && !failed;
        radioStage.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            ui.removeCallbacks(radioStageTick);
            radioStageCard.setTranslationX(0);
            radioStageCard.setTranslationY(0);
            return;
        }
        audioLogo.setVisibility(View.GONE);
        radioStageName.setText(current.name + (favorites.contains(current.key()) ? "  ★" : ""));
        radioStageMeta.setText(current.meta());
        if (current.logo != null && !current.logo.isEmpty()) {
            radioStageIcon.setVisibility(View.GONE);
            radioStageLogo.setVisibility(View.VISIBLE);
            images.load(current.logo, radioStageLogo, 400);
        } else {
            radioStageLogo.setVisibility(View.GONE);
            radioStageIcon.setVisibility(View.VISIBLE);
        }
        if (nowPlayingTrack != null && !nowPlayingTrack.isEmpty()) {
            radioStageTrack.setText("♪  " + nowPlayingTrack);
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
        return left > 0 ? "‹  " + I18n.f("%d min left", left) + "  ›" : "‹  " + I18n.t("Off") + "  ›";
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

    private void cycleSleepTimer() {
        int left = sleepMinutesLeft();
        int next = SLEEP_PRESETS[0];
        for (int p : SLEEP_PRESETS) {
            if (p > left) {
                next = p;
                break;
            }
        }
        setSleepTimer(next);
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
                randomPlayback.cancel();
                ui.removeCallbacks(stallCheck);
                cancelAutoSkip();
                if (multiView()) exitSplitScreen(false);
                if (player != null) player.stop();
                updateKeepScreenOn();
                status(I18n.t("Sleep timer ended  ·  press ▶ to resume"));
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
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) playerBox.getLayoutParams();
        int w, h, x, y;
        if (fullscreen && multiView()) {
            int rw = Math.max(2, root.getWidth());
            int rh = Math.max(2, root.getHeight());
            int[][] rects = multiLayout.rects(rw, rh, splitCount);
            x = rects[0][0];
            y = rects[0][1];
            captionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, captionSize(rects[0][2], rw));
            mainPane.compact = rects[0][2] < rw * 0.6f;
            w = rects[0][2];
            h = rects[0][3];
            for (int i = 0; i < extraPanes.length; i++) {
                ExtraPane p = extraPanes[i];
                if (p == null) continue;
                int slot = i + 1;
                if (slot < splitCount) {
                    p.box.setVisibility(View.VISIBLE);
                    FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) p.box.getLayoutParams();
                    plp.leftMargin = rects[slot][0];
                    plp.topMargin = rects[slot][1];
                    p.captions.setTextSize(TypedValue.COMPLEX_UNIT_SP, captionSize(rects[slot][2], rw));
                    p.compact = rects[slot][2] < rw * 0.6f;
                    plp.width = rects[slot][2];
                    plp.height = rects[slot][3];
                    plp.gravity = Gravity.TOP | Gravity.START;
                    p.box.setLayoutParams(plp);
                    p.box.post(p::fitVideo);
                } else {
                    p.box.setVisibility(View.GONE);
                }
            }
        } else if (fullscreen) {
            captionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
            w = MATCH;
            h = MATCH;
            x = 0;
            y = 0;
            for (ExtraPane p : extraPanes) if (p != null) p.box.setVisibility(View.GONE);
        } else {
            int[] a = new int[2], b = new int[2];
            previewSlot.getLocationInWindow(a);
            root.getLocationInWindow(b);
            w = Math.max(1, previewSlot.getWidth());
            h = Math.max(1, previewSlot.getHeight());
            x = a[0] - b[0];
            y = a[1] - b[1];
            for (ExtraPane p : extraPanes) if (p != null) p.box.setVisibility(View.GONE);
        }
        if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
            lp.width = w;
            lp.height = h;
            lp.leftMargin = x;
            lp.topMargin = y;
            lp.gravity = Gravity.TOP | Gravity.START;
            playerBox.setLayoutParams(lp);
            playerBox.post(this::fitVideo);
        }
        if (!multiView()) mainPane.compact = false;
        syncHealth();
    }

    // ------------------------------------------------------------------ stream health

    private final Runnable healthTick = new Runnable() {
        @Override
        public void run() {
            mainPane.sampleHealth();
            for (int i = 0; i < splitCount - 1; i++) extraPanes[i].sampleHealth();
            ui.postDelayed(this, 1000);
        }
    };

    private boolean healthShown() {
        return on("health", false);
    }

    private String healthCorner() {
        return StreamHealth.corner(setting("healthCorner", StreamHealth.DEFAULT_CORNER));
    }

    /** Readings show, and are sampled, only on full-screen panes while WorldTV is on screen. */
    private void syncHealth() {
        ui.removeCallbacks(healthTick);
        boolean show = healthShown() && fullscreen && !stopped && current != null;
        String corner = healthCorner();
        mainPane.showHealth(show, corner);
        for (int i = 0; i < extraPanes.length; i++) extraPanes[i].showHealth(show && i < splitCount - 1, corner);
        if (show) healthTick.run();
        liftHealth();
    }

    /** Bottom-corner readings sit above the info bar while it is up. */
    private void liftHealth() {
        boolean lift = infoBar.getVisibility() == View.VISIBLE && !multiView() && healthCorner().startsWith("bottom");
        mainPane.healthTile.setTranslationY(lift ? -infoBar.getHeight() : 0);
    }

    private void addHealthRows() {
        boolean shown = healthShown();
        quickRow("📊  " + I18n.t("Stream health"), I18n.t(shown ? "Shown" : "Hidden"), () -> {
            prefs.edit().putString("set_health", shown ? "off" : "on").apply();
            syncHealth();
            refreshSettingsRows();
            populateQuickMenu(-1);
        });
        if (shown) {
            quickRow("📍  " + I18n.t("Stream health position"), I18n.t(StreamHealth.cornerName(healthCorner())),
                    this::chooseHealthCorner);
        }
    }

    private void fitVideo() {
        int cw = playerBox.getWidth() - playerBox.getPaddingLeft() - playerBox.getPaddingRight();
        int ch = playerBox.getHeight() - playerBox.getPaddingTop() - playerBox.getPaddingBottom();
        mainPane.fit(videoW, videoH, videoPar);
        int logo = Math.max(dp(40), Math.round(Math.min(cw, ch) * 0.45f));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) audioLogo.getLayoutParams();
        if (lp.width != logo) {
            lp.width = logo;
            lp.height = logo;
            audioLogo.setLayoutParams(lp);
        }
    }

    private void enterFullscreen() {
        if (current == null) return;
        fullscreen = true;
        applyVolume();
        captionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        browse.setVisibility(View.INVISIBLE);
        layoutPlayer();
        updateRadioStage();
        playerBox.setFocusable(true);
        playerBox.requestFocus();
        if (failed) status(failedMessage());
        showInfo();
    }

    private void exitFullscreen() {
        if (multiView()) exitSplitScreen(true);
        hideQuickMenu();
        cancelAutoSkip();
        fullscreen = false;
        zapDirection = 0;
        zapSkips = 0;
        applyVolume();
        captionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        ui.removeCallbacks(hideInfo);
        setInfoVisible(false);
        updateRadioStage();
        if (failed) status(failedMessage());
        browse.setVisibility(View.VISIBLE);
        layoutPlayer();
        if (playlist == shown && playIndex >= 0 && playIndex < shown.size()) {
            channelList.setItemChecked(playIndex + shownCountries.size(), true);
            channelList.setSelection(playIndex + shownCountries.size());
        }
        if (channelAdapter.getCount() > 0) channelList.requestFocus();
        else focusLeft();
        playerBox.setFocusable(false);
    }

    /** Shows or hides the full-screen info bar, lifting the captions above it while it is up. */
    private void setInfoVisible(boolean show) {
        infoBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) infoBar.post(() -> {
            if (!multiView() && infoBar.isShown()) captionView.setTranslationY(-infoBar.getHeight());
            liftHealth();
        });
        else captionView.setTranslationY(0);
        liftHealth();
    }

    private void showInfo() {
        if (current == null) return;
        String number = playlist != null && playlist.size() > 1 ? (playIndex + 1) + "    " : "";
        String sleep = sleepBadge();
        infoName.setText(number + current.name + (favorites.contains(current.key()) ? "   ★" : "")
                + (sleep != null ? "    " + sleep : ""));
        String meta = current.meta();
        if (nowPlayingTrack != null && !nowPlayingTrack.isEmpty()) {
            meta = "♪  " + nowPlayingTrack + (meta.isEmpty() ? "" : "   ·   " + meta);
        }
        if (current.sources.size() > 1) {
            meta += (meta.isEmpty() ? "" : "   ·   ") + I18n.f("Stream %d of %d", sourceIndex + 1, current.sources.size());
        }
        infoMeta.setText(meta);
        infoHint.setText(bigArrows(I18n.t(current.radio ? "↑ ↓  change station" : "↑ ↓  change channel")
                + "      " + I18n.t("Hold OK  options")
                + "      " + I18n.t("←  menu")
                + "      " + I18n.t("BACK  guide")));
        setInfoVisible(true);
        ui.removeCallbacks(hideInfo);
        ui.postDelayed(hideInfo, settingInt("infoSecs", 5) * 1000L);
    }

    // ------------------------------------------------------------------ full-screen quick menu

    private void buildQuickMenu() {
        quickMenuOverlay = new FrameLayout(this);
        quickMenuOverlay.setBackgroundColor(0x55000000);
        quickMenuOverlay.setVisibility(View.GONE);

        LinearLayout panel = vbox();
        panel.setBackground(round(0xF0111824, 0x443B82F6, dp(1)));
        panel.setPadding(dp(20), dp(22), dp(20), dp(20));

        quickMenuTitle = text(20, TEXT, true);
        marquee(quickMenuTitle, true);
        panel.addView(quickMenuTitle);
        TextView sub = text(12, MUTED, false);
        sub.setText(bigArrows(I18n.t("OK  choose  ·  ← or BACK  close")));
        sub.setPadding(0, dp(3), 0, dp(14));
        panel.addView(sub);

        quickMenuRows = vbox();
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(quickMenuRows);
        panel.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(370), MATCH, Gravity.END);
        lp.setMargins(dp(24), dp(24), dp(24), dp(24));
        quickMenuOverlay.addView(panel, lp);
        root.addView(quickMenuOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean quickMenuShowing() {
        return quickMenuOverlay != null && quickMenuOverlay.getVisibility() == View.VISIBLE;
    }

    private View quickRow(String title, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, round(0x453B82F6, ACCENT, dp(3)));
        bg.addState(new int[]{}, round(PANEL, 0, 0));
        row.setBackground(bg);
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
        ExoPlayer player = activePlayer();
        List<AudioOption> out = new ArrayList<>();
        if (player == null) return out;
        int n = 0;
        for (Tracks.Group g : player.getCurrentTracks().getGroups()) {
            if (g.getType() != C.TRACK_TYPE_AUDIO) continue;
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                n++;
                Format f = g.getTrackFormat(i);
                String name = null;
                if (f.language != null && !f.language.isEmpty() && !f.language.equals("und")) {
                    Locale loc = Locale.forLanguageTag(f.language);
                    name = loc.getDisplayLanguage(I18n.locale());
                    if (name != null && !name.isEmpty()) {
                        name = name.substring(0, 1).toUpperCase(I18n.locale()) + name.substring(1);
                    }
                }
                if (name == null || name.isEmpty()) {
                    name = f.label != null && !f.label.isEmpty() ? f.label : I18n.f("Track %d", n);
                }
                if (f.channelCount > 2) name += " (" + f.channelCount + "ch)";
                out.add(new AudioOption(g, i, name, g.isTrackSelected(i)));
            }
        }
        return out;
    }

    private static Map<Integer, TrackSelectionOverride> videoTracks(ExoPlayer output) {
        Map<Integer, TrackSelectionOverride> result = new java.util.TreeMap<>(Collections.reverseOrder());
        if (output == null) return result;
        for (Tracks.Group group : output.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int i = 0; i < group.length; i++) {
                int height = group.getTrackFormat(i).height;
                if (height > 0 && group.isTrackSupported(i) && !result.containsKey(height)) {
                    result.put(height, new TrackSelectionOverride(group.getMediaTrackGroup(), i));
                }
            }
        }
        return result;
    }

    private String qualityLabel(int height) {
        return height == 0 ? I18n.t("Automatic") : height + "p";
    }

    /**
     * The options' own list of choices, like Rewind's: used when a row has more than two values, so one
     * press picks any of them. BACK, ← or a choice returns to the options on the same row.
     */
    private void showQuickChoices(String title, List<String> labels, int selected, java.util.function.IntConsumer pick) {
        choiceReturnRow = Math.max(0, quickMenuRows.indexOfChild(getCurrentFocus()));
        quickMenuTitle.setText(title);
        quickMenuRows.removeAllViews();
        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            quickRow((i == selected ? "✓  " : "      ") + labels.get(i), null, () -> {
                int back = choiceReturnRow;
                pick.accept(index);
                populateQuickMenu(back);
            });
        }
        quickMenuRows.getChildAt(Math.max(0, Math.min(selected, labels.size() - 1))).requestFocus();
    }

    private void showQualityMenu() {
        Map<Integer, TrackSelectionOverride> tracks = videoTracks(activePlayer());
        if (tracks.size() < 2) { populateQuickMenu(-1); return; }
        List<Integer> heights = new ArrayList<>(tracks.keySet());
        heights.add(0, 0);
        List<String> labels = new ArrayList<>();
        for (int height : heights) labels.add(qualityLabel(height));
        showQuickChoices(I18n.t("Quality"), labels, heights.indexOf(activePane().options.height), i -> {
            int height = heights.get(i);
            PaneView pane = activePane();
            TrackSelectionOverride selected = videoTracks(activePlayer()).get(height);
            if (height == 0 || selected != null) {
                pane.options.height = height;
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
        ExoPlayer player = activePlayer();
        if (player == null) return;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setOverrideForType(new TrackSelectionOverride(option.group.getMediaTrackGroup(), option.trackIndex))
                .build());
        toast(I18n.t("Audio track") + ": " + option.label);
    }

    private void chooseStreamSource() {
        Channel ch = activeChannel();
        if (ch == null || ch.sources.size() < 2) return;
        if (ch.sources.size() == 2) {
            cycleStreamSource();
            return;
        }
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < ch.sources.size(); i++) labels.add(streamSourceLabel(ch, i));
        int cur = activeExtra() == null ? sourceIndex : activeExtra().sourceIndex;
        showQuickChoices(I18n.t("Switch stream"), labels, cur, this::selectStreamSource);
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
        if (choiceReturnRow >= 0) populateQuickMenu(choiceReturnRow);
        else hideQuickMenu();
    }

    private void cycleAudioTrack() {
        ExoPlayer player = activePlayer();
        List<AudioOption> opts = audioOptions();
        if (opts.size() < 2) return;
        int cur = 0;
        for (int i = 0; i < opts.size(); i++) if (opts.get(i).selected) { cur = i; break; }
        selectAudioTrack(opts.get((cur + 1) % opts.size()));
        populateQuickMenu(-1);
    }

    private void cycleStreamSource() {
        Channel ch = activeChannel();
        if (ch == null || ch.sources.size() < 2) return;
        int cur = activeExtra() == null ? sourceIndex : activeExtra().sourceIndex;
        selectStreamSource((cur + 1) % ch.sources.size());
        populateQuickMenu(-1);
    }

    private void selectStreamSource(int index) {
        Channel ch = activeChannel();
        if (ch == null || index < 0 || index >= ch.sources.size()) return;
        ExtraPane side = activeExtra();
        if (side == null) {
            sourceIndex = index;
            failed = false;
            status(null);
            startSource();
            updateNowPlaying();
        } else {
            side.cancelTimers();
            side.sourceIndex = index;
            side.failed = false;
            side.startSource();
        }
        toast(streamSourceLabel());
    }

    private String streamSourceLabel() {
        Channel ch = activeChannel();
        if (ch == null || ch.sources.isEmpty()) return "";
        return streamSourceLabel(ch, activeExtra() == null ? sourceIndex : activeExtra().sourceIndex);
    }

    private String streamSourceLabel(Channel ch, int index) {
        index = Math.min(index, ch.sources.size() - 1);
        Channel.Source s = ch.sources.get(index);
        String base = I18n.f("Stream %d of %d", index + 1, ch.sources.size());
        if (s.quality != null && !s.quality.isEmpty()) base += "  ·  " + s.quality;
        else if (s.label != null && !s.label.isEmpty()) base += "  ·  " + s.label;
        return base;
    }

    private void toggleCaptionsQuick() {
        PaneView pane = activePane();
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
        populateQuickMenu(-1);
    }

    private void showQuickMenu() {
        if (!fullscreen || current == null) return;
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

        choiceReturnRow = -1;
        Channel ch = activeChannel();
        if (ch == null) { hideQuickMenu(); return; }
        quickMenuTitle.setText(ch.name);
        if (!ch.radio) {
            if (splitCount < MAX_SPLIT) {
                quickRow("➕  " + I18n.t("Add stream"), multiView()
                        ? I18n.f("%d of %d streams", splitCount, MAX_SPLIT)
                        : I18n.t("Watch up to 4 channels at once"), () -> {
                    hideQuickMenu();
                    showSplitPicker(true);
                });
            }
            quickRow("📺  " + I18n.t("Change channel"),
                    I18n.t("Search, favorites, recent, or by country"), () -> {
                        hideQuickMenu();
                        showSplitPicker(false);
                    });
        }
        // The channel's other streams (many channels have several): near the top, so it's easy to find.
        if (ch.sources.size() > 1) {
            quickRow("📡  " + I18n.t("Switch stream"), streamSourceLabel(), this::chooseStreamSource);
        }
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
        if (!ch.radio) {
            // Only for streams that have captions (declared, or seen arriving).
            if (activePane().captionsAvailable()) {
                quickRow("💬  " + I18n.t("Closed captions"),
                        I18n.t(activePane().options.captions(captionsOn()) ? "On" : "Off"), this::toggleCaptionsQuick);
            }
            if (videoTracks(activePlayer()).size() > 1) {
                int height = activePane().options.height;
                quickRow("▤  " + I18n.t("Quality"), qualityLabel(height), this::showQualityMenu);
            }
            quickRow("🎲  " + I18n.t("Random channel"), null, () -> {
                hideQuickMenu();
                randomizeActiveMultiViewPane();
            });
        }
        addHealthRows();
        if (prevChannel != null && !multiView()) {
            String prevLabel = (prevChannel.country != null && prevChannel.country.length() == 2
                    ? Util.flag(prevChannel.country) + " " : "") + prevChannel.name;
            quickRow("↩  " + I18n.t("Previous channel"), prevLabel, () -> {
                hideQuickMenu();
                switchToPreviousChannel();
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
        boolean fav = favorites.contains(ch.key());
        quickRow(fav ? "★  " + I18n.t("Remove favorite") : "★  " + I18n.t("Add to favorites"), null, () -> {
            toggleFavorite(ch);
            populateQuickMenu(-1);
        });

        int n = quickMenuRows.getChildCount();
        if (n > 0) {
            int idx = Math.max(0, Math.min(keepIdx < 0 ? 0 : keepIdx, n - 1));
            quickMenuRows.getChildAt(idx).requestFocus();
        }
    }

    private void hideQuickMenu() {
        if (!quickMenuShowing()) return;
        choiceReturnRow = -1;
        quickMenuOverlay.setVisibility(View.GONE);
        if (fullscreen) playerBox.requestFocus();
    }

    // ------------------------------------------------------------------ multi-view (2 to 4 streams)

    private final Runnable hideSplitBar = this::hideSplitHud;

    private class PaneView implements Player.Listener {
        final FrameLayout box;
        final SurfaceView surface;
        final View cover;
        final ProgressBar spinner;
        final TextView status;
        final TextView badge;
        final TextView captions;
        final TextView healthTile;
        StreamOptions options = new StreamOptions();
        StreamHealth health = new StreamHealth();
        boolean compact;
        private ExoPlayer output;
        private boolean enabled;
        /** Caption text has arrived on the current stream (captions are decoded even while hidden). */
        private boolean cuesSeen;

        PaneView() {
            box = new FrameLayout(MainActivity.this);
            box.setBackgroundColor(Color.BLACK);
            surface = new SurfaceView(MainActivity.this);
            box.addView(surface, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER));
            cover = new View(MainActivity.this);
            cover.setBackgroundColor(Color.BLACK);
            box.addView(cover, new FrameLayout.LayoutParams(MATCH, MATCH));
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
            healthTile = text(12, TEXT, false);
            healthTile.setBackground(round(0xB30D1117, 0x33FFFFFF, dp(1)));
            healthTile.setVisibility(View.GONE);
            box.addView(healthTile, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END));
        }

        /** A different channel starts its options and readings over. */
        void tune(String key) {
            if (options.tune(key)) health = new StreamHealth();
        }

        boolean paneFailed() {
            return failed;
        }

        void showHealth(boolean show, String corner) {
            if (!show) {
                if (healthTile.getVisibility() != View.GONE) {
                    healthTile.setVisibility(View.GONE);
                    health.suspend();
                }
                return;
            }
            int edge = dp(compact ? 6 : 14);
            int gravity = StreamHealth.gravity(corner);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) healthTile.getLayoutParams();
            // In multi-view the channel badge appears in the top-left corner.
            int top = edge + (multiView() && gravity == (Gravity.TOP | Gravity.START) ? dp(44) : 0);
            if (lp.gravity != gravity || lp.topMargin != top || lp.leftMargin != edge) {
                lp.gravity = gravity;
                lp.setMargins(edge, top, edge, edge);
                healthTile.setLayoutParams(lp);
            }
            int p = dp(compact ? 6 : 10);
            healthTile.setPadding(p, p / 2 + dp(1), p, p / 2 + dp(1));
            healthTile.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 10 : 12);
            healthTile.setVisibility(View.VISIBLE);
        }

        /** Reads the player once. Called only while the tile is on screen. */
        void sampleHealth() {
            if (healthTile.getVisibility() != View.VISIBLE) return;
            ExoPlayer p = output;
            StreamHealth.State state = p == null ? StreamHealth.State.LOADING
                    : StreamHealth.state(paneFailed() || p.getPlayerError() != null, p.getPlaybackState(),
                    p.getPlayWhenReady(), p.isPlaying(), paused);
            long buffering = health.track(state, SystemClock.uptimeMillis());
            android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
            b.append(I18n.t("Stream health"), new android.text.style.StyleSpan(Typeface.BOLD), 0);
            b.append("  ");
            b.append("● " + I18n.t(state.label), new android.text.style.ForegroundColorSpan(state.color), 0);
            if (p != null) {
                Format v = p.getVideoFormat(), a = p.getAudioFormat();
                if (v != null) {
                    healthRow(b, "Video", StreamHealth.video(v.width, v.height, v.frameRate, v.bitrate));
                    if (!compact) healthRow(b, "Codec", StreamHealth.codec(v.codecs, v.sampleMimeType));
                }
                if (a != null && !compact) {
                    healthRow(b, "Audio", StreamHealth.audio(StreamHealth.codec(a.codecs, a.sampleMimeType),
                            a.sampleRate, a.channelCount, a.bitrate));
                }
                if (p.getPlaybackState() != Player.STATE_IDLE) {
                    healthRow(b, "Buffer", StreamHealth.seconds(p.getTotalBufferedDuration() / 1000.0));
                }
                long delay = behindLiveEdge(p);
                if (delay != C.TIME_UNSET) {
                    healthRow(b, "Live delay", StreamHealth.delay(delay)
                            + (frozenLive(p) ? "  ·  " + I18n.t("feed stopped updating") : ""));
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

        void fit(int videoW, int videoH, float videoPar) {
            int cw = box.getWidth() - box.getPaddingLeft() - box.getPaddingRight();
            int ch = box.getHeight() - box.getPaddingTop() - box.getPaddingBottom();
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
            FrameLayout.LayoutParams sp = (FrameLayout.LayoutParams) surface.getLayoutParams();
            if (sp.width != w || sp.height != h) {
                sp.width = w;
                sp.height = h;
                sp.gravity = Gravity.CENTER;
                surface.setLayoutParams(sp);
            }
        }

        void bind(ExoPlayer next) {
            if (output != null) output.removeListener(this);
            output = next;
            enabled = false;
            clearCues();
            if (next != null) {
                next.addListener(this);
                next.setVideoSurfaceView(surface);
                enabled = options.captions(captionsOn());
            }
        }

        void resetTracks() {
            clearCues();
            cuesSeen = false;
            enabled = options.captions(captionsOn());
            TrackSelectionParameters.Builder b = output.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO);
            b.clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            setVideoLimits(b);
            configureText(b);
        }

        private void setVideoLimits(TrackSelectionParameters.Builder b) {
            if (options.limitAuto(splitCount)) b.setMaxVideoSize(960, 540);
            else b.clearVideoSizeConstraints();
        }

        void applyQuality(TrackSelectionOverride choice) {
            if (output == null) return;
            TrackSelectionParameters.Builder b = output.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            setVideoLimits(b);
            if (choice != null) b.setOverrideForType(choice);
            output.setTrackSelectionParameters(b.build());
        }

        void refreshLimits() {
            if (output == null) return;
            TrackSelectionParameters.Builder b = output.getTrackSelectionParameters().buildUpon();
            setVideoLimits(b);
            output.setTrackSelectionParameters(b.build());
        }

        void setCaptions(boolean on) {
            if (output == null || enabled == on) return;
            enabled = on;
            clearCues();
            if (on) onCues(output.getCurrentCues());
        }

        /**
         * True when the stream has captions: it declares a caption or subtitle track, or caption text has
         * arrived. Streams that don't declare theirs still get an empty caption track from the player, so
         * an undeclared track alone doesn't count.
         */
        boolean captionsAvailable() {
            if (output == null) return false;
            if (cuesSeen) return true;
            for (Tracks.Group group : output.getCurrentTracks().getGroups()) {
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
            output.setTrackSelectionParameters(b.build());
        }

        private void clearCues() {
            captions.setText("");
            captions.setVisibility(View.GONE);
        }

        @Override public void onCues(CueGroup cues) {
            if (output == null) return;
            if (!cuesSeen) {
                for (Cue cue : cues.cues) if (cue.text != null && cue.text.length() > 0) cuesSeen = true;
            }
            if (!enabled) return;
            StringBuilder lines = new StringBuilder();
            for (Cue cue : cues.cues) {
                if (cue.text == null) continue;
                if (lines.length() > 0) lines.append('\n');
                lines.append(cue.text);
            }
            captions.setText(lines);
            captions.setVisibility(lines.length() == 0 ? View.GONE : View.VISIBLE);
        }

        @Override public void onTracksChanged(Tracks tracks) {
            if (output == null) return;
            if (options.height > 0 && !tracks.getGroups().isEmpty()) {
                Map<Integer, TrackSelectionOverride> available = videoTracks(output);
                if (!available.isEmpty()) {
                    TrackSelectionOverride choice = available.get(options.height);
                    if (choice == null) options.height = 0;
                    if (choice == null || !output.getTrackSelectionParameters().overrides.containsValue(choice)) {
                        applyQuality(choice);
                    }
                }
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
            if (fallback != null) output.setTrackSelectionParameters(output.getTrackSelectionParameters()
                    .buildUpon().setOverrideForType(fallback).build());
        }
    }

    private final class ExtraPane extends PaneView {
        Player.Listener listener;
        ExoPlayer player;
        Channel channel;
        List<Channel> playlist = new ArrayList<>();
        int playIndex = -1, sourceIndex, autoSkips;
        int videoW, videoH;
        float videoPar = 1f;
        boolean failed;
        final StallWatch stall = new StallWatch();
        final Runnable stallCheck = new Runnable() {
            @Override
            public void run() {
                stallTick(stall, ExtraPane.this.player, this, ExtraPane.this::failover);
            }
        };
        Runnable pendingSkip;

        void cancelTimers() {
            ui.removeCallbacks(stallCheck);
            if (pendingSkip != null) {
                ui.removeCallbacks(pendingSkip);
                pendingSkip = null;
            }
        }

        @Override boolean paneFailed() {
            return failed;
        }

        ExtraPane() {
            box.setVisibility(View.GONE);
            root.addView(box, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START));
        }

        void ensurePlayer() {
            if (player != null) return;
            DefaultLoadControl lc = new DefaultLoadControl.Builder()
                    .setBufferDurationsMs(2500, 12000, 1500, 2500)
                    .build();
            player = new ExoPlayer.Builder(MainActivity.this)
                    .setLoadControl(lc)
                    .build();
            player.setVolume(0f);
            bind(player);
            listener = new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int state) {
                    if (state == Player.STATE_BUFFERING) {
                        spinner.setVisibility(View.VISIBLE);
                        armStall(stall, stallCheck);
                    } else if (state == Player.STATE_READY) {
                        stall.ready();
                        spinner.setVisibility(View.GONE);
                        ui.removeCallbacks(stallCheck);
                        failed = false;
                        autoSkips = 0;
                        if (channel != null) stats.worked(channel);
                        status.setVisibility(View.GONE);
                    } else if (state == Player.STATE_ENDED) {
                        ui.removeCallbacks(stallCheck);
                        if (channel != null) failover();
                    } else {
                        spinner.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onPlayerError(PlaybackException error) {
                    if (recoverFromError(ExtraPane.this, stall, player, stallCheck, error)) return;
                    failover();
                }

                @Override
                public void onVideoSizeChanged(VideoSize size) {
                    videoW = size.width;
                    videoH = size.height;
                    videoPar = size.pixelWidthHeightRatio > 0 ? size.pixelWidthHeightRatio : 1f;
                    fitVideo();
                }

                @Override
                public void onRenderedFirstFrame() {
                    cover.setVisibility(View.GONE);
                }

                @Override
                public void onIsPlayingChanged(boolean isPlaying) {
                    recordPlayTime();
                    updateKeepScreenOn();
                }
            };
            player.addListener(listener);
        }

        void fitVideo() {
            fit(videoW, videoH, videoPar);
        }

        void playChannel(List<Channel> list, int idx) {
            playChannel(list, idx, false);
        }

        void playChannel(List<Channel> list, int idx, boolean keepSkips) {
            if (list == null || idx < 0 || idx >= list.size()) return;
            cancelTimers();
            playlist = list;
            playIndex = idx;
            channel = list.get(idx);
            tune(channel.key());
            stats.tried(channel);
            sourceIndex = 0;
            failed = false;
            if (!keepSkips) autoSkips = 0;
            ensurePlayer();
            startSource();
        }

        void startSource() {
            if (channel == null || channel.sources.isEmpty() || player == null) return;
            Channel.Source s = channel.sources.get(Math.min(sourceIndex, channel.sources.size() - 1));
            MediaSource source = buildMediaSource(s);
            resetTracks();
            videoW = videoH = 0;
            fitVideo();
            cover.setVisibility(View.VISIBLE);
            status.setVisibility(View.GONE);
            spinner.setVisibility(View.VISIBLE);
            player.setMediaSource(source);
            stall.start(SystemClock.elapsedRealtime());
            player.prepare();
            player.setPlayWhenReady(true);
            armStall(stall, stallCheck);
        }

        void failover() {
            cancelTimers();
            if (channel == null || failed || !multiView()) return;
            if (sourceIndex + 1 < channel.sources.size()) {
                sourceIndex++;
                startSource();
                if (quickMenuShowing() && choiceReturnRow < 0 && activeExtra() == this) populateQuickMenu(-1);
                return;
            }
            failed = true;
            stats.failed(channel);
            stats.save();
            if (on("skipBrokenZap", true) && autoSkips < 8 && playlist != null && playlist.size() > 1) {
                autoSkips++;
                if (player != null) player.stop();
                status.setText(I18n.t("That channel isn't working. Skipping to next…"));
                status.setVisibility(View.VISIBLE);
                pendingSkip = () -> {
                    pendingSkip = null;
                    if (!multiView() || channel == null) return;
                    java.util.Set<String> used = activeMultiViewKeys();
                    int n = playlist.size();
                    for (int step = 1; step < n; step++) {
                        int nextIdx = (playIndex + step) % n;
                        Channel cand = playlist.get(nextIdx);
                        if (cand.radio || used.contains(cand.key()) || stats.recentlyFailed(cand.key())) continue;
                        playChannel(playlist, nextIdx, true);
                        if (splitBar.getVisibility() == View.VISIBLE) showSplitBar();
                        return;
                    }
                    spinner.setVisibility(View.GONE);
                    status.setText(I18n.t("This channel isn't working right now.\nIt may be offline or blocked in your region."));
                };
                ui.postDelayed(pendingSkip, 500);
                return;
            }
            if (player != null) player.stop();
            spinner.setVisibility(View.GONE);
            status.setText(I18n.t("This channel isn't working right now.\nIt may be offline or blocked in your region."));
            status.setVisibility(View.VISIBLE);
        }

        void release() {
            cancelTimers();
            bind(null);
            if (player != null) {
                player.release();
                player = null;
            }
            channel = null;
            options = new StreamOptions();
            health = new StreamHealth();
            showHealth(false, null);
            badge.setVisibility(View.GONE);
            box.setVisibility(View.GONE);
            updateKeepScreenOn();
        }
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

        for (int i = 0; i < extraPanes.length; i++) {
            extraPanes[i] = new ExtraPane();
        }

        splitBar = vbox();
        splitBar.setPadding(dp(24), dp(16), dp(24), dp(16));
        splitBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000}));
        splitHint = text(13, 0xFFD0D7DE, false);
        splitHint.setGravity(Gravity.CENTER);
        splitHint.setText(bigArrows(I18n.t("◀ ▲ ▼ ▶  pick stream")
                + "      " + I18n.t("OK  change stream")
                + "      " + I18n.t("Hold OK  options")
                + "      " + I18n.t("BACK  exit multi-view")));
        splitBar.addView(splitHint);
        splitBar.setVisibility(View.GONE);
        root.addView(splitBar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        buildSplitPicker();
    }

    private void applyMultiViewCaps() {
        mainPane.refreshLimits();
        for (int i = 0; i < splitCount - 1; i++) extraPanes[i].refreshLimits();
    }

    private java.util.Set<String> activeMultiViewKeys() {
        java.util.Set<String> used = new java.util.HashSet<>();
        if (current != null) used.add(current.key());
        for (int i = 0; i < splitCount - 1; i++) {
            if (extraPanes[i] != null && extraPanes[i].channel != null) used.add(extraPanes[i].channel.key());
        }
        return used;
    }

    static boolean canAddStream(Channel channel, java.util.Set<String> playing) {
        return !channel.radio && !channel.sources.isEmpty() && !playing.contains(channel.key());
    }

    /** Commit the new pane only after the viewer has chosen its channel. */
    private void addMultiViewStream(List<Channel> choices, int position) {
        if (!fullscreen || current == null || current.radio || splitCount >= MAX_SPLIT) return;
        // A pane may have skipped a broken stream while the picker was open.
        if (!canAddStream(choices.get(position), activeMultiViewKeys())) {
            refreshSplitPickerList();
            return;
        }
        hideSplitPicker();
        if (!multiView()) {
            multiLayout.select(on("multiFocus", false) ? 0 : -1);
            splitActive = 0;
            setInfoVisible(false);
            ui.removeCallbacks(hideInfo);
            updateRadioStage();
        }
        ExtraPane pane = extraPanes[splitCount - 1];
        splitCount++;
        pane.playChannel(choices, position);
        applyMultiViewCaps();
        layoutPlayer();
        applyVolume();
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
        if (splitActive == 0) {
            promoteToMain(extraPanes[0]);
            shiftExtraPanesDown(0);
            splitCount--;
        } else {
            shiftExtraPanesDown(splitActive - 1);
            splitCount--;
            if (splitActive >= splitCount) splitActive = splitCount - 1;
        }
        applyMultiViewCaps();
        layoutPlayer();
        applyVolume();
        showSplitBar();
    }

    private void shiftExtraPanesDown(int removeIdx) {
        ExtraPane removed = extraPanes[removeIdx];
        removed.release();
        for (int i = removeIdx; i < splitCount - 2; i++) {
            extraPanes[i] = extraPanes[i + 1];
        }
        extraPanes[splitCount - 2] = removed;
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
            }
        }
        showSplitBar();
    }

    private void zapSplit(int delta) {
        if (splitActive == 0) {
            zap(delta);
            showSplitBar();
        } else {
            ExtraPane p = extraPanes[splitActive - 1];
            if (p != null && p.playlist != null && !p.playlist.isEmpty()) {
                int n = p.playlist.size();
                int nextIdx = ((p.playIndex + delta) % n + n) % n;
                p.playChannel(p.playlist, nextIdx);
                showSplitBar();
            }
        }
    }

    /** Transfer the live player instead of opening the selected URL a second time. */
    private void promoteToMain(ExtraPane pane) {
        if (pane.player == null || pane.channel == null) return;
        recordPlayTime();
        cancelAutoSkip();
        randomPlayback.cancel();
        ui.removeCallbacks(stallCheck);
        pane.cancelTimers();
        prevChannel = current;
        prevPlaylist = playlist;
        prevPlayIndex = playIndex;
        mainPane.bind(null);
        player.removeListener(mainListener);
        player.release();
        pane.bind(null);
        player = pane.player;
        pane.player = null;
        player.removeListener(pane.listener);
        current = pane.channel;
        playlist = pane.playlist;
        playIndex = pane.playIndex;
        sourceIndex = pane.sourceIndex;
        mainPane.options = pane.options;
        mainPane.health = pane.health;
        pane.health = new StreamHealth();
        failed = pane.failed;
        mainStall.takeOver(pane.stall);
        recorded = false;
        zapDirection = zapSkips = 0;
        nowPlayingTrack = formatTrackMetadata(player.getMediaMetadata());
        audioLogo.setVisibility(View.GONE);
        videoCover.setVisibility(pane.cover.getVisibility());
        status(failed ? failedMessage() : null);
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        player.setHandleAudioBecomingNoisy(true);
        mainPane.bind(player);
        player.addListener(mainListener);
        mainListener.onVideoSizeChanged(player.getVideoSize());
        mainPane.onCues(player.getCurrentCues());
        int state = player.getPlaybackState();
        if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) mainListener.onPlaybackStateChanged(state);
        else spinner.setVisibility(View.GONE);
        updateNowPlaying();
        channelAdapter.notifyDataSetChanged();
        try {
            statePrefs.edit().putString("last", current.toJson().toString()).apply();
        } catch (JSONException ignored) {
        }
        updateKeepScreenOn();
    }

    private void exitSplitScreen(boolean keepActiveOnMain) {
        if (!multiView()) return;
        hideSplitPicker();
        if (keepActiveOnMain && splitActive > 0) promoteToMain(activeExtra());
        splitOutline.clear();
        splitCount = 1;
        splitActive = 0;
        ui.removeCallbacks(hideSplitBar);
        hideSplitHud();
        for (ExtraPane p : extraPanes) p.release();
        applyMultiViewCaps();
        layoutPlayer();
        applyVolume();
        recordPlayTime();
        if (fullscreen && keepActiveOnMain) showInfo();
    }

    private void stylePaneBadge(TextView badge, Channel c, boolean active) {
        if (badge == null) return;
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
        splitOutline.show(splitActive == 0 ? playerBox : extraPanes[splitActive - 1].box);
        stylePaneBadge(splitMainBadge, current, splitActive == 0);
        for (int i = 0; i < extraPanes.length; i++) {
            ExtraPane p = extraPanes[i];
            if (p != null) stylePaneBadge(p.badge, i + 1 < splitCount ? p.channel : null, splitActive == i + 1);
        }
        splitBar.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideSplitBar);
        ui.postDelayed(hideSplitBar, settingInt("infoSecs", 5) * 1000L);
    }

    private void hideSplitHud() {
        if (splitBar != null) splitBar.setVisibility(View.GONE);
        if (splitMainBadge != null) splitMainBadge.setVisibility(View.GONE);
        for (ExtraPane p : extraPanes) if (p != null) p.badge.setVisibility(View.GONE);
    }

    /** Assigns a chosen TV channel to the active Multi-View pane (main player or extra pane). */
    private void assignChannelToActivePane(List<Channel> list, int idx) {
        if (list == null || idx < 0 || idx >= list.size()) return;
        if (!multiView()) {
            play(list, idx, false); // single stream in full screen
            return;
        }
        if (splitActive == 0) {
            play(list, idx, false);
        } else {
            ExtraPane p = extraPanes[splitActive - 1];
            if (p != null) p.playChannel(list, idx);
        }
        applyVolume();
        showSplitBar();
    }

    /** Picks a random TV channel (respecting Random settings) for the active Multi-View pane. */
    private void randomizeActiveMultiViewPane() {
        randomizeActiveMultiViewPane(false);
    }

    /** @param pickerFilters from the picker's Random tab: its search, country and category narrow the pick */
    private void randomizeActiveMultiViewPane(boolean pickerFilters) {
        TvRepository.Data d = tv.data();
        if (d == null || d.all.isEmpty()) {
            toast(I18n.t("The channel list is still loading"));
            return;
        }
        String from = setting("randomFrom", "all");
        boolean chosenCountry = from.length() == 2;
        boolean oneCountry = from.equals("country") || chosenCountry;
        String cat = setting("randomTvCategory", "any");
        String bLang = setting("broadcastLang", "any");
        String country = chosenCountry ? from : (lastTvCountry != null ? lastTvCountry : deviceCountry());
        // The Random settings' country and category. "The country you're on" without TV channels means anywhere.
        String settingsCountry = null;
        if (oneCountry) {
            List<Channel> c = tvChannelsForCountry(d, country);
            if (c != null && !c.isEmpty()) settingsCountry = c.get(0).country;
            else if (chosenCountry) settingsCountry = country;
        }
        String settingsCat = cat.equals("any") ? null : cat;
        // The picker's own filters always apply; the settings fill in only what the picker leaves open.
        String q = "", pickCountry = null, pickCat = null;
        if (pickerFilters) {
            q = norm(splitPickerSearch.getText().toString().trim());
            Group f = splitPickerCountry != null ? splitPickerCountry : splitPickerCountryFilter;
            pickCountry = f == null ? null : f.id;
            pickCat = splitPickerCat;
        }
        String[] scope = randomScope(pickCountry, pickCat, settingsCountry, settingsCat);
        List<Channel> pool = randomPool(d, scope[0], scope[1], q, bLang);
        if (pool.isEmpty() && (!java.util.Objects.equals(scope[0], pickCountry) || !java.util.Objects.equals(scope[1], pickCat))) {
            // The settings and the picker don't overlap: the picker's choice wins.
            pool = randomPool(d, pickCountry, pickCat, q, bLang);
        }
        if (pool.isEmpty()) {
            // Never step outside the filters: say so instead, as Random channel does.
            String c = scope[0], k = scope[1];
            toast(!q.isEmpty() ? I18n.t("No channels here.")
                    : c != null ? (k != null ? I18n.f("No %s channels in %s", randomCategoryLabel(false, k), countryDisplayName(c))
                            : I18n.f("No channels in %s", countryDisplayName(c)))
                    : k != null ? I18n.f("No %s channels found", randomCategoryLabel(false, k))
                    : !"any".equals(bLang) ? I18n.f("No %s channels found", broadcastLangName(bLang))
                    : I18n.t("No channels here."));
            return;
        }

        java.util.Set<String> used = activeMultiViewKeys();
        boolean hideGeo = on("hideGeo", false);
        List<Integer> fresh = new ArrayList<>();
        List<Integer> fallback = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            Channel c = pool.get(i);
            if (c.radio || used.contains(c.key())) continue;
            if (hideGeo && c.allGeoBlocked()) continue;
            fallback.add(i);
            if (!stats.recentlyFailed(c.key())) fresh.add(i);
        }
        if (on("hideFailed", false)) fallback.clear();
        int pick = !fresh.isEmpty() ? fresh.get(random.nextInt(fresh.size()))
                : !fallback.isEmpty() ? fallback.get(random.nextInt(fallback.size())) : -1;
        if (pick < 0) {
            toast(I18n.t("No more channels available"));
            return;
        }
        assignChannelToActivePane(pool, pick);
    }

    /**
     * Where a multi-view Random picks from: {country, category}. The picker's filters win; the Random
     * settings fill in what the picker leaves open (null = any).
     */
    static String[] randomScope(String pickerCountry, String pickerCategory, String settingsCountry, String settingsCategory) {
        return new String[]{pickerCountry != null ? pickerCountry : settingsCountry,
                pickerCategory != null ? pickerCategory : settingsCategory};
    }

    private List<Channel> randomPool(TvRepository.Data d, String country, String category, String q, String language) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : d.pickerSource(country, category)) {
            if (country != null && !country.equals(c.country)) continue;
            if (!q.isEmpty() && !c.searchName().contains(q)) continue;
            if (!"any".equals(language) && !c.hasLanguage(language)) continue;
            out.add(c);
        }
        return out;
    }

    /** What the picker's search, country and category allow, or null when none is set. */
    private List<Channel> pickerRandomPool(TvRepository.Data d) {
        String q = norm(splitPickerSearch.getText().toString().trim());
        Group filter = splitPickerCountry != null ? splitPickerCountry : splitPickerCountryFilter;
        String country = filter == null ? null : filter.id;
        if (q.isEmpty() && country == null && splitPickerCat == null) return null;
        return randomPool(d, country, splitPickerCat, q, setting("broadcastLang", "any"));
    }

    private void buildSplitPicker() {
        splitPickerOverlay = new FrameLayout(this);
        splitPickerOverlay.setBackgroundColor(0x55000000);
        splitPickerOverlay.setVisibility(View.GONE);

        LinearLayout panel = vbox();
        panel.setBackground(round(0xF2111824, 0x443B82F6, dp(1)));
        panel.setPadding(dp(20), dp(20), dp(20), dp(16));

        splitPickerTitle = marquee(text(20, TEXT, true), true);
        panel.addView(splitPickerTitle);

        TextView sub = text(12, MUTED, false);
        sub.setText(bigArrows(I18n.t("← →  switch tab  ·  OK  select  ·  BACK  close")
                + "      " + I18n.t("Hold ↑  ·  top of the list")));
        sub.setPadding(0, dp(3), 0, dp(12));
        panel.addView(sub);

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        splitPickerTabs = new LinearLayout(this);
        splitPickerTabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] tabLabels = {
                "📋 " + I18n.t("List"),
                "★ " + I18n.t("Favorites"),
                "🕘 " + I18n.t("Recent"),
                "🌍 " + I18n.t("By country"),
                "🎲 " + I18n.t("Random"),
        };
        for (int i = 0; i < tabLabels.length; i++) {
            final int idx = i;
            TextView b = text(13, TEXT, true);
            b.setText(tabLabels[i]);
            b.setSingleLine(true);
            b.setPadding(dp(10), dp(6), dp(10), dp(6));
            b.setFocusable(true);
            b.setClickable(true);
            stylePill(b);
            b.setOnClickListener(v -> {
                if (idx == 4) {
                    if (splitPickerAdding) return;
                    TvRepository.Data d = tv.data();
                    List<Channel> pool = d == null ? null : pickerRandomPool(d);
                    if (pool != null && pool.isEmpty()) {
                        toast(I18n.t("No channels here."));
                        return;
                    }
                    randomizeActiveMultiViewPane(true);
                    hideSplitPicker();
                } else {
                    selectSplitPickerTab(idx);
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
            tlp.rightMargin = dp(6);
            splitPickerTabs.addView(b, tlp);
        }
        tabScroll.addView(splitPickerTabs);
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tslp.bottomMargin = dp(10);
        panel.addView(tabScroll, tslp);

        splitPickerSearch = new EditText(this);
        splitPickerSearch.setHint(I18n.t("Search channels…"));
        splitPickerSearch.setHintTextColor(MUTED);
        splitPickerSearch.setTextColor(TEXT);
        splitPickerSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        splitPickerSearch.setSingleLine(true);
        splitPickerSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        splitPickerSearch.setPadding(dp(12), dp(8), dp(12), dp(8));
        StateListDrawable sbg = new StateListDrawable();
        sbg.addState(new int[]{android.R.attr.state_focused}, round(PANEL2, ACCENT, dp(3)));
        sbg.addState(new int[]{}, round(BG, 0x33FFFFFF, dp(1)));
        splitPickerSearch.setBackground(sbg);
        splitPickerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (!splitPickerShowing()) return;
                splitPickerCountry = null;
                if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
                pendingSplitSearch = () -> {
                    pendingSplitSearch = null;
                    if (splitPickerShowing()) refreshSplitPickerList();
                };
                ui.postDelayed(pendingSplitSearch, 150);
            }
        });
        splitPickerSearch.setOnEditorActionListener((v, act, ev) -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            refreshSplitPickerList();
            if (splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
            return true;
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.bottomMargin = dp(10);
        panel.addView(splitPickerSearch, slp);

        splitPickerFilterRow = new LinearLayout(this);
        splitPickerFilterRow.setOrientation(LinearLayout.HORIZONTAL);
        splitPickerCatBtn = filterPill(() -> startSplitPickerChoosing(1));
        splitPickerCountryBtn = filterPill(() -> startSplitPickerChoosing(2));
        splitPickerClearBtn = filterPill(() -> {
            splitPickerCat = null;
            splitPickerCountryFilter = null;
            updateSplitPickerFilters();
            refreshSplitPickerList();
            splitPickerCatBtn.requestFocus();
        });
        splitPickerClearBtn.setText("✕  " + I18n.t("Clear filters"));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(WRAP, WRAP);
        fp.rightMargin = dp(6);
        splitPickerFilterRow.addView(splitPickerCatBtn, fp);
        splitPickerFilterRow.addView(splitPickerCountryBtn, new LinearLayout.LayoutParams(fp));
        splitPickerFilterRow.addView(splitPickerClearBtn, new LinearLayout.LayoutParams(fp));
        LinearLayout.LayoutParams frp = new LinearLayout.LayoutParams(MATCH, WRAP);
        frp.bottomMargin = dp(10);
        panel.addView(splitPickerFilterRow, frp);
        updateSplitPickerFilters();

        FrameLayout listWrap = new FrameLayout(this);
        splitPickerList = new ListView(this);
        splitPickerList.setDivider(new ColorDrawable(Color.TRANSPARENT));
        splitPickerList.setDividerHeight(dp(4));
        splitPickerList.setSelector(round(0x453B82F6, ACCENT, dp(3)));
        splitPickerList.setDrawSelectorOnTop(true);
        splitPickerList.setVerticalScrollBarEnabled(false);
        splitPickerEmpty = text(14, MUTED, false);
        splitPickerEmpty.setGravity(Gravity.CENTER);
        splitPickerEmpty.setText(I18n.t("No channels here."));
        splitPickerList.setEmptyView(splitPickerEmpty);
        splitPickerAdapter = new BaseAdapter() {
            @Override public int getCount() {
                if (splitPickerChoosing != 0) return splitPickerOptions.size();
                return splitPickerCountries.size() + splitPickerChannels.size();
            }
            @Override public Object getItem(int i) {
                if (splitPickerChoosing != 0) return splitPickerOptions.get(i);
                return i < splitPickerCountries.size() ? splitPickerCountries.get(i)
                        : splitPickerChannels.get(i - splitPickerCountries.size());
            }
            @Override public long getItemId(int i) { return i; }
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                LinearLayout row;
                TextView name, meta;
                if (convert == null) {
                    row = vbox();
                    row.setPadding(dp(12), dp(8), dp(12), dp(8));
                    row.setBackground(round(PANEL, 0, 0));
                    name = marquee(text(15, TEXT, true), false);
                    meta = marquee(text(12, MUTED, false), false);
                    row.addView(name);
                    row.addView(meta);
                    row.setTag(new TextView[]{name, meta});
                } else {
                    row = (LinearLayout) convert;
                    TextView[] views = (TextView[]) row.getTag();
                    name = views[0];
                    meta = views[1];
                }
                if (splitPickerChoosing != 0) {
                    Group g = splitPickerOptions.get(pos);
                    boolean chosen = splitPickerChoosing == 1
                            ? (g.id.isEmpty() ? splitPickerCat == null : g.id.equals(splitPickerCat))
                            : (g.id.isEmpty() ? splitPickerCountryFilter == null
                                    : splitPickerCountryFilter != null && g.id.equals(splitPickerCountryFilter.id));
                    name.setText((chosen ? "✓  " : "") + g.label);
                    meta.setText(g.count == 1 ? I18n.t("1 channel") : I18n.f("%d channels", g.count));
                    meta.setVisibility(View.VISIBLE);
                } else if (pos < splitPickerCountries.size()) {
                    Group g = splitPickerCountries.get(pos);
                    boolean folder = splitPickerTab == 3 && splitPickerSearch.getText().toString().trim().isEmpty();
                    name.setText((folder ? "📁  " : g.type == Group.CATEGORY ? "🏷  " + I18n.t("Category") + ":  "
                            : I18n.t("Country") + ":  ") + g.label);
                    meta.setText(g.count == 1 ? I18n.t("1 channel") : I18n.f("%d channels", g.count));
                    meta.setVisibility(View.VISIBLE);
                } else {
                    Channel c = (Channel) getItem(pos);
                    name.setText((favorites.contains(c.key()) ? "★ " : "") + c.name);
                    String m = c.meta();
                    meta.setText(m);
                    meta.setVisibility(m.isEmpty() ? View.GONE : View.VISIBLE);
                }
                return row;
            }
        };
        splitPickerList.setAdapter(splitPickerAdapter);
        splitPickerList.setOnItemClickListener((parent, view, position, id) -> {
            if (splitPickerChoosing != 0) {
                if (position >= 0 && position < splitPickerOptions.size()) {
                    Group g = splitPickerOptions.get(position);
                    if (splitPickerChoosing == 1) splitPickerCat = g.id.isEmpty() ? null : g.id;
                    else {
                        splitPickerCountry = null;
                        splitPickerCountryFilter = g.id.isEmpty() ? null : g;
                    }
                    TextView back = splitPickerChoosing == 1 ? splitPickerCatBtn : splitPickerCountryBtn;
                    splitPickerChoosing = 0;
                    updateSplitPickerFilters();
                    refreshSplitPickerList();
                    if (splitPickerAdapter.getCount() > 0) {
                        splitPickerList.setSelection(0);
                        splitPickerList.requestFocus();
                    } else {
                        back.requestFocus();
                    }
                }
                return;
            }
            if (position < 0) return;
            // Rows from a search are filters; only the By country tab lists countries as folders.
            boolean folders = splitPickerTab == 3 && splitPickerSearch.getText().toString().trim().isEmpty();
            if (position < splitPickerCountries.size() && !folders) {
                applyPickerFilterRow(splitPickerCountries.get(position));
                return;
            }
            if (position < splitPickerCountries.size()) {
                splitPickerCountry = splitPickerCountries.get(position);
                refreshSplitPickerList();
                if (splitPickerAdapter.getCount() > 0) {
                    splitPickerList.setSelection(0);
                    splitPickerList.requestFocus();
                } else splitPickerSearch.requestFocus();
                return;
            }
            position -= splitPickerCountries.size();
            if (position < splitPickerChannels.size()) {
                List<Channel> copy = new ArrayList<>(splitPickerChannels);
                if (splitPickerAdding) {
                    addMultiViewStream(copy, position);
                } else {
                    hideSplitPicker();
                    assignChannelToActivePane(copy, position);
                }
            }
        });
        listWrap.addView(splitPickerList, new FrameLayout.LayoutParams(MATCH, MATCH));
        listWrap.addView(splitPickerEmpty, new FrameLayout.LayoutParams(MATCH, MATCH));
        panel.addView(listWrap, new LinearLayout.LayoutParams(MATCH, 0, 1));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(530), MATCH, Gravity.END);
        lp.setMargins(dp(24), dp(20), dp(24), dp(20));
        splitPickerOverlay.addView(panel, lp);
        root.addView(splitPickerOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean splitPickerShowing() {
        return splitPickerOverlay != null && splitPickerOverlay.getVisibility() == View.VISIBLE;
    }

    private void showSplitPicker(boolean adding) {
        if (!fullscreen || (adding && splitCount >= MAX_SPLIT)) return;
        splitPickerAdding = adding;
        splitPickerTabs.getChildAt(4).setVisibility(adding ? View.GONE : View.VISIBLE);
        ui.removeCallbacks(hideSplitBar);
        Channel activeCh = splitActive == 0 ? current
                : (extraPanes[splitActive - 1] != null ? extraPanes[splitActive - 1].channel : null);
        splitPickerCountry = null;
        splitPickerSearch.setText("");
        selectSplitPickerTab(0);
        applyBrowseFiltersToPicker();
        // Start on the channel that's playing, when it's in the list.
        if (!adding && activeCh != null && splitPickerChoosing == 0) {
            int at = indexOfKey(splitPickerChannels, activeCh.key());
            if (at >= 0) splitPickerList.setSelection(at);
        }
        splitPickerOverlay.setVisibility(View.VISIBLE);
        if (splitPickerAdapter.getCount() > 0) {
            splitPickerList.requestFocus();
        } else {
            splitPickerTabs.getChildAt(0).requestFocus();
        }
    }

    /** The picker starts with the country and category chosen in Search & browse. */
    private void applyBrowseFiltersToPicker() {
        TvRepository.Data d = tv.data();
        if (d == null) return;
        String cat = browseCategory != null && !browseCategory.isEmpty() && d.byCategory.containsKey(browseCategory)
                ? browseCategory : null;
        Group country = null;
        if (browseCountry != null) for (Group c : d.countries) if (c.id.equals(browseCountry)) country = c;
        if (cat == null && country == null) return;
        splitPickerCat = cat;
        splitPickerCountryFilter = country;
        updateSplitPickerFilters();
        refreshSplitPickerList();
        if (splitPickerAdapter.getCount() > 0) splitPickerList.setSelection(0);
    }

    private void hideSplitPicker() {
        if (!splitPickerShowing()) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(splitPickerSearch.getWindowToken(), 0);
        splitPickerOverlay.setVisibility(View.GONE);
        splitPickerAdding = false;
        if (multiView()) showSplitBar();
        if (fullscreen) playerBox.requestFocus();
    }

    private void selectSplitPickerTab(int tab) {
        splitPickerTab = tab;
        splitPickerCountry = null;
        if (splitPickerFiltered()) {
            splitPickerCat = null;
            splitPickerCountryFilter = null;
            updateSplitPickerFilters();
        }
        if (splitPickerSearch.getText().length() > 0) splitPickerSearch.setText("");
        for (int i = 0; i < splitPickerTabs.getChildCount(); i++) {
            splitPickerTabs.getChildAt(i).setSelected(i == tab);
        }
        refreshSplitPickerList();
        if (splitPickerAdapter.getCount() > 0) {
            splitPickerList.setSelection(0);
            if (splitPickerShowing()) splitPickerList.requestFocus();
        } else if (splitPickerShowing()) {
            splitPickerTabs.getChildAt(Math.min(tab, splitPickerTabs.getChildCount() - 1)).requestFocus();
        }
    }

    /** A pill button in the picker's filter row. */
    private TextView filterPill(Runnable onClick) {
        TextView b = text(13, TEXT, true);
        marquee(b, false);
        b.setMaxWidth(dp(230));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setFocusable(true);
        b.setClickable(true);
        stylePill(b);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private boolean splitPickerFiltered() {
        return splitPickerCat != null || splitPickerCountryFilter != null;
    }

    private String splitPickerCatLabel() {
        TvRepository.Data d = tv.data();
        if (splitPickerCat == null || d == null) return I18n.t("All");
        for (Group g : d.categories) if (g.id.equals(splitPickerCat)) return g.label;
        return splitPickerCat;
    }

    /** Shows the current filters on the pills; the clear button only appears while one is set. */
    private void updateSplitPickerFilters() {
        splitPickerCatBtn.setText("🏷  " + I18n.t("Category") + ": " + splitPickerCatLabel());
        splitPickerCountryBtn.setText("🌍  " + I18n.t("Country") + ": "
                + (splitPickerCountryFilter != null ? splitPickerCountryFilter.label : I18n.t("All")));
        splitPickerCatBtn.setSelected(splitPickerCat != null);
        splitPickerCountryBtn.setSelected(splitPickerCountryFilter != null);
        splitPickerClearBtn.setVisibility(splitPickerFiltered() ? View.VISIBLE : View.GONE);
    }

    /** Lists the categories (1) or countries (2) to filter by, each with how many channels it would show. */
    private void startSplitPickerChoosing(int what) {
        TvRepository.Data d = tv.data();
        if (d == null) {
            toast(I18n.t("The channel list is still loading"));
            return;
        }
        splitPickerChoosing = what;
        splitPickerOptions.clear();
        boolean categories = what == 1;
        String other = categories ? (splitPickerCountryFilter == null ? null : splitPickerCountryFilter.id)
                : splitPickerCat;
        splitPickerOptions.addAll(d.filterOptions(categories, other));
        splitPickerAdapter.notifyDataSetChanged();
        // Start on the current choice.
        int sel = 0;
        for (int i = 0; i < splitPickerOptions.size(); i++) {
            String id = splitPickerOptions.get(i).id;
            if (what == 1 ? id.equals(splitPickerCat) : splitPickerCountryFilter != null && id.equals(splitPickerCountryFilter.id)) sel = i;
        }
        splitPickerList.setSelection(sel);
        splitPickerList.requestFocus();
    }

    private void leavePickerFolder() {
        Group folder = splitPickerCountry;
        splitPickerCountry = null;
        refreshSplitPickerList();
        for (int i = 0; i < splitPickerCountries.size(); i++) {
            if (splitPickerCountries.get(i).id.equals(folder.id)) {
                splitPickerList.setSelection(i);
                break;
            }
        }
        splitPickerList.requestFocus();
    }

    /** Channels the picker would list for a country and category, with the same filters. */
    private int pickerCount(TvRepository.Data d, String country, String category, java.util.Set<String> playing) {
        boolean hideGeo = on("hideGeo", false), hideFailed = on("hideFailed", false);
        String bLang = setting("broadcastLang", "any");
        int n = 0;
        for (Channel c : d.pickerSource(country, category)) {
            if (country != null && !country.equals(c.country)) continue;
            if (hideGeo && c.allGeoBlocked()) continue;
            if (hideFailed && stats.recentlyFailed(c.key())) continue;
            if (!bLang.equals("any") && !c.hasLanguage(bLang)) continue;
            if (playing != null && !canAddStream(c, playing)) continue;
            n++;
        }
        return n;
    }

    /** A country or category picked from the search results becomes the filter, and the search is cleared. */
    private void applyPickerFilterRow(Group g) {
        TvRepository.Data d = tv.data();
        if (g.type == Group.CATEGORY) {
            splitPickerCat = g.id;
        } else if (d != null) {
            for (Group c : d.countries) if (c.id.equals(g.id)) splitPickerCountryFilter = c;
        }
        splitPickerCountry = null;
        splitPickerSearch.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(splitPickerSearch.getWindowToken(), 0);
        updateSplitPickerFilters();
        refreshSplitPickerList();
        if (splitPickerAdapter.getCount() > 0) {
            splitPickerList.setSelection(0);
            splitPickerList.requestFocus();
        } else {
            (g.type == Group.CATEGORY ? splitPickerCatBtn : splitPickerCountryBtn).requestFocus();
        }
    }

    private void refreshSplitPickerList() {
        if (pendingSplitSearch != null) ui.removeCallbacks(pendingSplitSearch);
        pendingSplitSearch = null;
        splitPickerChannels.clear();
        splitPickerCountries.clear();
        splitPickerChoosing = 0;
        String q = splitPickerSearch.getText().toString().trim();
        TvRepository.Data d = tv.data();
        if (splitPickerCountry != null) {
            splitPickerTitle.setText("📁  " + splitPickerCountry.label);
        } else {
            Channel ch = activeChannel();
            String suffix = ch == null ? "" : "  ·  " + ch.name;
            splitPickerTitle.setText("📺  " + (splitPickerAdding ? I18n.t("Add stream") : I18n.t("Change channel") + suffix));
        }
        if (splitPickerCountry != null || !q.isEmpty() || splitPickerFiltered()) {
            if (d != null) {
                String nq = splitPickerCountry == null ? norm(q) : "";
                boolean hideGeo = on("hideGeo", false);
                boolean hideFailed = on("hideFailed", false);
                String bLang = setting("broadcastLang", "any");
                boolean filterLang = !bLang.equals("any");
                Group filter = splitPickerCountry != null ? splitPickerCountry : splitPickerCountryFilter;
                String country = filter == null ? null : filter.id;
                java.util.Set<String> playing = splitPickerAdding ? activeMultiViewKeys() : null;
                // A typed country or category name is offered as a row; OK makes it the filter.
                if (!nq.isEmpty() && splitPickerCountry == null) {
                    for (Group group : d.countries) {
                        if (group.id.equals(country) || !I18n.countryMatches(group.id, countryName(group), nq)) continue;
                        int n = pickerCount(d, group.id, splitPickerCat, playing);
                        if (n > 0) splitPickerCountries.add(new Group(Group.COUNTRY, group.id, group.label, n));
                    }
                    for (Group group : d.categories) {
                        if (group.id.equals(splitPickerCat) || !(norm(group.label).contains(nq) || group.id.contains(nq))) continue;
                        int n = pickerCount(d, country, group.id, playing);
                        if (n > 0) splitPickerCountries.add(new Group(Group.CATEGORY, group.id, group.label, n));
                    }
                }
                for (Channel c : d.pickerSource(country, splitPickerCat)) {
                    if (country != null && !country.equals(c.country)) continue;
                    if (hideGeo && c.allGeoBlocked()) continue;
                    if (hideFailed && stats.recentlyFailed(c.key())) continue;
                    if (filterLang && !c.hasLanguage(bLang)) continue;
                    if (playing != null && !canAddStream(c, playing)) continue;
                    if (nq.isEmpty() || (splitPickerChannels.size() < 500 && c.searchName().contains(nq))) {
                        splitPickerChannels.add(c);
                    }
                }
            }
        } else if (splitPickerTab == 0) {
            // Active pane's current list (or TV country list if single item).
            List<Channel> src = splitActive == 0 ? playlist
                    : (extraPanes[splitActive - 1] != null ? extraPanes[splitActive - 1].playlist : null);
            if (src != null && src.size() > 1) {
                for (Channel c : src) if (!c.radio) splitPickerChannels.add(c);
            } else if (d != null) {
                List<Channel> dc = tvChannelsForCountry(d, lastTvCountry != null ? lastTvCountry : deviceCountry());
                splitPickerChannels.addAll(dc != null && !dc.isEmpty() ? dc : d.all);
            }
        } else if (splitPickerTab == 1) {
            splitPickerChannels.addAll(favorites.list(false));
        } else if (splitPickerTab == 2) {
            splitPickerChannels.addAll(recents.list(false, 50));
        } else if (splitPickerTab == 3) {
            if (d != null) {
                if (splitPickerCountry != null) {
                    List<Channel> c = d.byCountry.get(splitPickerCountry.id);
                    if (c != null) splitPickerChannels.addAll(c);
                } else {
                    splitPickerCountries.addAll(d.countries);
                }
            }
        }
        if (splitPickerAdding) {
            java.util.Set<String> playing = activeMultiViewKeys();
            splitPickerChannels.removeIf(c -> !canAddStream(c, playing));
            // A short playlist may already be entirely on screen.
            if (splitPickerChannels.isEmpty() && splitPickerCountry == null && splitPickerTab == 0 && q.isEmpty()
                    && !splitPickerFiltered() && d != null) {
                for (Channel c : d.all) {
                    if (canAddStream(c, playing)) splitPickerChannels.add(c);
                    if (splitPickerChannels.size() >= 500) break;
                }
            }
        }
        splitPickerAdapter.notifyDataSetChanged();
    }

    private void toggleInfo() {
        if (infoBar.getVisibility() == View.VISIBLE) {
            ui.removeCallbacks(hideInfo);
            setInfoVisible(false);
        } else {
            showInfo();
        }
    }

    // ------------------------------------------------------------------ remote control

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = e.getAction() == KeyEvent.ACTION_UP;

        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            if (down && e.getRepeatCount() == 0 && current != null) togglePause(k);
            return true;
        }
        if ((k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN) && current != null) {
            if (down) {
                int delta = k == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1;
                if (multiView()) zapSplit(delta);
                else zap(delta);
            }
            return true;
        }

        if (globeShowing()) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP:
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
                            if (globeFromStats) leaveExploredGlobe(false);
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
            View f = getCurrentFocus();
            boolean onBtn = f == backupRestoreButton || f == backupCloseButton;
            switch (k) {
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) hideBackup();
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) {
                        if (f == backupRemoteInput) backupRestoreButton.requestFocus();
                        else if (!onBtn) backupCloseButton.requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (down) {
                        if (onBtn || f != backupRemoteInput) backupRemoteInput.requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (!onBtn) return super.dispatchKeyEvent(e);
                    if (down) (k == KeyEvent.KEYCODE_DPAD_LEFT ? backupRestoreButton : backupCloseButton).requestFocus();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }

        if (randomPickerShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) hideRandomCountryPicker();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) randomPickerJumpLetter(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP && down
                    && randomPickerList.getSelectedItemPosition() <= 0) return true;
            if (k == KeyEvent.KEYCODE_DPAD_DOWN && down
                    && randomPickerList.getSelectedItemPosition() >= randomPickerItems.size() - 1) return true;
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
                    if (down && e.getRepeatCount() == 0) focusSettingsRow(0);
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
            if (k == KeyEvent.KEYCODE_DPAD_LEFT && f != null && !settingsValueRows.contains(f)) {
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
                        if (f == addName) focusField(addLink);
                        else if (f == addLink) addSaveButton.requestFocus();
                        else if (!onButton) focusField(addName);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (down) {
                        if (onButton) focusField(addLink);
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
            if (searchButton.hasFocus() || globeButton.hasFocus()) {
                // 🔍 / 🌍 are the top of the screen; ↓ goes to the TV / Radio switch.
                if (down && !upKey) (searchButton.hasFocus() ? modeTv : modeRadio).requestFocus();
                return true;
            }
            if (modeTv.hasFocus() || modeRadio.hasFocus()) {
                if (down && e.getRepeatCount() == 0) {
                    if (upKey) (modeTv.hasFocus() ? searchButton : globeButton).requestFocus();
                    else focusLeft();
                }
                return true; // the rest of a held ↑ stays on the switch
            }
        }

        // Holding ↑: in the menu, jump straight to the TV / Radio / 🔍 / 🌍 row; in a list, to its top.
        if (k == KeyEvent.KEYCODE_DPAD_UP && down && !fullscreen) {
            if (e.getRepeatCount() > 0 && leftList.hasFocus()) {
                if (e.getRepeatCount() == 1) {
                    // Park the menu highlight at its top (Favorites, Search, Globe, …).
                    leftList.setSelection(0);
                    (radioMode ? modeRadio : modeTv).requestFocus();
                }
                return true;
            } else if (e.getRepeatCount() > 0 && channelList.hasFocus()) {
                if (e.getRepeatCount() == 1) channelList.setSelection(0);
                return true;
            }
        }

        if (splitPickerShowing()) {
            View f = getCurrentFocus();
            boolean inFilters = f != null && isInside(f, splitPickerFilterRow);
            if ((k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) && splitPickerChoosing != 0) {
                // Leave the category / country list without changing anything.
                if (up) {
                    TextView back = splitPickerChoosing == 1 ? splitPickerCatBtn : splitPickerCountryBtn;
                    refreshSplitPickerList();
                    back.requestFocus();
                }
                return true;
            }
            if (inFilters && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    List<View> pills = new ArrayList<>();
                    for (int i = 0; i < splitPickerFilterRow.getChildCount(); i++) {
                        View v = splitPickerFilterRow.getChildAt(i);
                        if (v.getVisibility() == View.VISIBLE) pills.add(v);
                    }
                    int i = pills.indexOf(f) + (k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                    if (i >= 0 && i < pills.size()) pills.get(i).requestFocus();
                }
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) splitPickerSearch.requestFocus();
                return true;
            }
            if (inFilters && k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down && splitPickerAdapter.getCount() > 0) splitPickerList.requestFocus();
                return true;
            }
            if (splitPickerChoosing != 0 && f == splitPickerList
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                return true; // no tab switching while choosing a filter
            }
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                if (up) {
                    if (splitPickerCountry != null) {
                        leavePickerFolder();
                    } else {
                        hideSplitPicker();
                    }
                }
                return true;
            }
            if (f != splitPickerSearch && (f == null || !isInside(f, splitPickerTabs))
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int next = (splitPickerTab + (k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 3)) % 4;
                    selectSplitPickerTab(next);
                }
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs)
                    && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) {
                    int cur = splitPickerTabs.indexOfChild(f);
                    int count = splitPickerAdding ? 4 : splitPickerTabs.getChildCount();
                    int next = ((cur + (k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1)) % count + count) % count;
                    splitPickerTabs.getChildAt(next).requestFocus();
                    if (next < 4) {
                        splitPickerTab = next;
                        splitPickerCountry = null;
                        for (int i = 0; i < count; i++) splitPickerTabs.getChildAt(i).setSelected(i == next);
                        refreshSplitPickerList();
                        if (splitPickerAdapter.getCount() > 0) splitPickerList.setSelection(0);
                    }
                }
                return true;
            }
            // Holding ↑ jumps to the top of the list, as in the guide; the rest of the hold stays there.
            if (f == splitPickerList && k == KeyEvent.KEYCODE_DPAD_UP && down && e.getRepeatCount() > 0) {
                if (e.getRepeatCount() == 1) splitPickerList.setSelection(0);
                return true;
            }
            if (f == splitPickerList && k == KeyEvent.KEYCODE_DPAD_UP && down
                    && splitPickerList.getSelectedItemPosition() <= 0) {
                (splitPickerChoosing == 2 ? splitPickerCountryBtn : splitPickerCatBtn).requestFocus();
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_UP && down) {
                splitPickerTabs.getChildAt(Math.min(splitPickerTab, splitPickerTabs.getChildCount() - 1)).requestFocus();
                return true;
            }
            if (f == splitPickerSearch && k == KeyEvent.KEYCODE_DPAD_DOWN && down) {
                splitPickerCatBtn.requestFocus();
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs) && k == KeyEvent.KEYCODE_DPAD_DOWN && down) {
                splitPickerSearch.requestFocus();
                return true;
            }
            if (f != null && isInside(f, splitPickerTabs) && k == KeyEvent.KEYCODE_DPAD_UP) return true;
            return super.dispatchKeyEvent(e);
        }

        if (quickMenuShowing()) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_DPAD_LEFT) {
                if ((k == KeyEvent.KEYCODE_DPAD_LEFT && down) || (k != KeyEvent.KEYCODE_DPAD_LEFT && up)) backFromQuickMenu();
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
                    if (down) zap(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) zap(1);
                    return true;
                case KeyEvent.KEYCODE_LAST_CHANNEL:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    if (down && e.getRepeatCount() == 0 && !multiView()) switchToPreviousChannel();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    // Back to the guide, with the menu open.
                    if (down && e.getRepeatCount() == 0) {
                        exitFullscreen();
                        backToMenu();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) showInfo();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (down) {
                        if (e.getRepeatCount() == 0) {
                            centerDownSeen = true;
                            centerLongHandled = false;
                        } else if (centerDownSeen && !centerLongHandled && (e.isLongPress() || e.getRepeatCount() >= 2)) {
                            centerLongHandled = true;
                            showQuickMenu();
                        }
                    } else if (up && centerDownSeen && !centerLongHandled) {
                        centerDownSeen = false;
                        if (multiView()) showSplitPicker(false);
                        else if (failed) retry();
                        else toggleInfo();
                    }
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    if (down && e.getRepeatCount() == 0 && current != null) showQuickMenu();
                    return true;
                case KeyEvent.KEYCODE_BOOKMARK:
                    if (down && e.getRepeatCount() == 0 && activeChannel() != null) toggleFavorite(activeChannel());
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (up) {
                        if (multiView()) exitSplitScreen(true);
                        else exitFullscreen();
                    }
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }

        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_BOOKMARK) {
            if (down && e.getRepeatCount() == 0 && channelList.hasFocus()) {
                int p = channelList.getSelectedItemPosition() - shownCountries.size();
                if (p >= 0 && p < shown.size()) toggleFavorite(shown.get(p));
            }
            return true;
        }
        // ↑ from the top of the results goes to the chosen category, not the nearest chip.
        if (k == KeyEvent.KEYCODE_DPAD_UP && channelList.hasFocus() && browseBar.getVisibility() == View.VISIBLE
                && channelList.getSelectedItemPosition() <= 0) {
            if (down) {
                View target = selectedChip(browseCategoryRow);
                if (target == null) target = selectedChip(browseCountryRow);
                (target != null ? target : searchBox).requestFocus();
            }
            return true;
        }
        // ↑ from the top of a country's list goes to the active category chip, not the nearest one.
        if (k == KeyEvent.KEYCODE_DPAD_UP && channelList.hasFocus() && chipScroll.getVisibility() == View.VISIBLE
                && channelList.getSelectedItemPosition() <= 0) {
            if (down) {
                for (int i = 0; i < chipRow.getChildCount(); i++) {
                    if (chipRow.getChildAt(i).isSelected()) chipRow.getChildAt(i).requestFocus();
                }
            }
            return true;
        }
        // OK in a list: a short press plays (or opens), holding it is the long action. Handled here rather
        // than by the list itself, which misses the hold on some remotes (seen on Fire TV).
        if (!fullscreen && channelList.hasFocus() && isOk(k)) {
            int pos = channelList.getSelectedItemPosition();
            if (down) {
                if (e.getRepeatCount() == 0) {
                    listLongHandled = false;
                } else if (!listLongHandled && (e.isLongPress() || e.getRepeatCount() >= 2)) {
                    listLongHandled = true;
                    longPressRow(pos);
                }
            } else if (up) {
                if (!listLongHandled && pos != AdapterView.INVALID_POSITION) {
                    channelList.performItemClick(channelList.getSelectedView(), pos, channelList.getItemIdAtPosition(pos));
                }
                listLongHandled = false;
            }
            return true;
        }
        // → in a list, with something playing, goes to full screen (nothing in the guide is further right).
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT && channelList.hasFocus() && !fullscreen && current != null) {
            if (down && e.getRepeatCount() == 0) enterFullscreen();
            return true;
        }
        // → in the menu goes into the list that is showing. It never opens the highlighted entry: only OK does.
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT && leftList.hasFocus() && !fullscreen) {
            if (down && e.getRepeatCount() == 0) {
                if (currentGroup != null && currentGroup.type == Group.SEARCH) {
                    enterBrowse();
                } else if (channelAdapter.getCount() > 0) {
                    channelList.requestFocus();
                } else if (radioMode && currentGroup != null
                        && (currentGroup.type == Group.COUNTRY || currentGroup.type == Group.POPULAR)) {
                    focusChannelsWhenLoaded = true; // radio lists arrive a moment later
                }
                // An empty list (no favorites yet, say) keeps focus in the menu.
            }
            return true;
        }
        // ← with nothing further left in the list column brings back the folded menu.
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && leftCollapsed && !fullscreen && getCurrentFocus() != null
                && isInside(getCurrentFocus(), midPane)) {
            View f = getCurrentFocus();
            boolean atStart = f != searchBox || (searchBox.getSelectionStart() == 0 && searchBox.getSelectionEnd() == 0);
            View next = atStart ? android.view.FocusFinder.getInstance().findNextFocus(root, f, View.FOCUS_LEFT) : null;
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
        // BACK in the country drop-down closes it and returns to the channels.
        if (k == KeyEvent.KEYCODE_BACK && browseCountryList && getCurrentFocus() != null && isInside(getCurrentFocus(), midPane)) {
            if (up) {
                browseCountryList = false;
                runSearch(searchBox.getText().toString());
                for (int i = 0; i < browseCountryRow.getChildCount(); i++) {
                    if ("list".equals(browseCountryRow.getChildAt(i).getTag())) browseCountryRow.getChildAt(i).requestFocus();
                }
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK && !leftList.hasFocus() && !modeTv.hasFocus() && !modeRadio.hasFocus()
                && !searchButton.hasFocus() && !globeButton.hasFocus()) {
            if (up) backToMenu();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (globeShowing()) { hideGlobe(); return; }
        if (backupShowing()) { hideBackup(); return; }
        if (randomPickerShowing()) { hideRandomCountryPicker(); return; }
        if (updatePopupShowing()) { hideUpdatePopup(); return; }
        if (settingsShowing()) { hideSettings(); return; }
        if (addCustomShowing()) { hideAddCustom(); return; }
        if (statsShowing()) {
            if (statsRecap) showStats();
            else hideStats();
            return;
        }
        if (splitPickerShowing()) {
            if (splitPickerChoosing != 0) {
                TextView back = splitPickerChoosing == 1 ? splitPickerCatBtn : splitPickerCountryBtn;
                refreshSplitPickerList();
                back.requestFocus();
            } else if (splitPickerCountry != null) {
                leavePickerFolder();
            } else {
                hideSplitPicker();
            }
            return;
        }
        if (quickMenuShowing()) { backFromQuickMenu(); return; }
        if (fullscreen && multiView()) { exitSplitScreen(true); return; }
        if (fullscreen) { exitFullscreen(); return; }
        if (!leftList.hasFocus() && !modeTv.hasFocus() && !modeRadio.hasFocus()
                && !searchButton.hasFocus() && !globeButton.hasFocus()) {
            backToMenu();
            return;
        }
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ adapters

    private final class GroupAdapter extends BaseAdapter {
        @Override public int getCount() { return groups.size(); }
        @Override public Object getItem(int position) { return groups.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return groups.get(position).type != Group.HEADER; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return groups.get(position).type == Group.HEADER ? 0 : 1; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Group g = groups.get(position);
            if (g.type == Group.HEADER) {
                TextView t = convertView instanceof TextView ? (TextView) convertView : null;
                if (t == null) {
                    t = text(12, MUTED, true);
                    t.setLetterSpacing(0.12f);
                    t.setPadding(dp(10), dp(16), dp(10), dp(4));
                }
                t.setText(g.label);
                return t;
            }
            View row = convertView;
            TextView[] h;
            if (row == null || !(row.getTag() instanceof TextView[])) {
                LinearLayout l = new LinearLayout(MainActivity.this);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(10), dp(9), dp(10), dp(9));
                l.setBackground(itemBackground());
                TextView label = text(15, TEXT, false);
                marquee(label, false);
                TextView count = text(12, MUTED, false);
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
            h[1].setText(g.count > 0 ? String.valueOf(g.count) : "");
            return row;
        }
    }

    private static final class ChannelHolder {
        TextView number, name, meta, star;
        ImageView logo;
    }

    /** Channel rows, preceded by country rows when showing search results. */
    private final class ChannelAdapter extends BaseAdapter {
        @Override public int getCount() { return shownCountries.size() + shown.size(); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return position < shownCountries.size() ? 0 : 1; }

        @Override
        public Object getItem(int position) {
            int nc = shownCountries.size();
            return position < nc ? shownCountries.get(position) : shown.get(position - nc);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            int nc = shownCountries.size();
            if (position < nc) return countryRow(shownCountries.get(position), convertView);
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
                h.logo = new ImageView(MainActivity.this);
                h.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                h.logo.setPadding(dp(3), dp(3), dp(3), dp(3));
                GradientDrawable lb = new GradientDrawable();
                lb.setColor(LOGO_BG);
                lb.setCornerRadius(dp(6));
                h.logo.setBackground(lb);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60), dp(36));
                lp.rightMargin = dp(12);
                l.addView(h.logo, lp);
                LinearLayout col = vbox();
                h.name = marquee(text(16, TEXT, true), false);
                h.meta = marquee(text(12, MUTED, false), false);
                col.addView(h.name);
                col.addView(h.meta);
                l.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1));
                h.star = text(18, GOLD, false);
                h.star.setPadding(dp(8), 0, 0, 0);
                l.addView(h.star);
                l.setTag(h);
                row = l;
            } else {
                h = (ChannelHolder) row.getTag();
            }
            Channel c = shown.get(position);
            h.number.setText(String.valueOf(position + 1));
            boolean playing = current != null && c.key().equals(current.key());
            h.name.setText(playing ? "▶  " + c.name : c.name);
            h.meta.setText(c.meta());
            h.star.setText(favorites.contains(c.key()) ? "★" : "");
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
                h[1].setText(I18n.t(radioMode ? "A stream link (.mp3, .aac, .m3u8, .pls, .m3u)"
                        : "A stream link, or an .m3u playlist to add many at once"));
            } else {
                h[1].setText(I18n.t(g.type == Group.CATEGORY ? "Category" : "Country") + "  ·  "
                        + (g.count > 0 ? I18n.count(g.count, radioMode) + "  ·  " : "") + I18n.t("OK to open"));
            }
            return row;
        }
    }
}
