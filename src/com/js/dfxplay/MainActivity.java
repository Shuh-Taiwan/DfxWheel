package com.js.dfxplay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * DfxWheel main activity: auto-rotating (portrait + landscape),
 * five pages (Play / Playlist / Equalizer / Effects / Settings).
 * The whole
 * app is full-panel (design decision): every page hides the status
 * and navigation bars immersively, and there is no title bar or
 * overflow menu anywhere; an edge swipe shows the system bars
 * transiently. Edge swipe cycles between Play and Playlist only
 * (wrap-around both directions); Equalizer and Effects never take
 * part in swiping (slider pages misfire), they are reached from
 * the Equalizer / Effects / Settings buttons on the Playlist page
 * or the landscape long-press menu; system back there returns to
 * the Play/Playlist page they were entered from. No bottom tab
 * bar, no top bar. Landscape play page is a pure display page:
 * full-screen cassette (one cover image spanning label + window
 * when present), no control bar; tap = play/pause,
 * double-tap left/right = previous/next, centre horizontal drag =
 * seek, long-press = menu. Portrait play page: rotary wheel layout
 * (screen with cover/title/artist/album + thin seek bar above, a
 * working rotating wheel below, round Bypass lower right, small
 * palette button lower left opening an HSV colour picker; panel
 * colour follows the phone's own setting unless a custom colour
 * is picked). No brand wording.
 * Volume/balance sliders live at the bottom
 * of the Effects page. Rotation does not recreate the activity
 * (configChanges), so playback continues across orientation
 * changes; only the play page
 * content is rebuilt for the new orientation.
 *
 * Playback: SAF files decoded with MediaExtractor + MediaCodec to
 * float stereo, processed in real time by the ported FxSound DfxDsp
 * engine through JNI, output via streaming AudioTrack. Bypass skips
 * the engine entirely (original sound). Volume/balance are a gain
 * stage after the engine so A/B comparison stays consistent.
 */
public class MainActivity extends Activity {
    private static final int REQUEST_OPEN_AUDIO = 1001;
    private static final int REQUEST_OPEN_TREE = 1002;
    private static final int REQUEST_MEDIA_PERMISSION = 1003;
    private static final String PREFS = "dfxplay";

    private static final int COLOR_BG = 0xFF1E1F22;
    private static final int COLOR_TEXT = 0xFFE8E8E8;
    private static final int COLOR_MUTED = 0xFF9AA0A6;
    private static final int COLOR_ACCENT = 0xFF35B5A5;
    private static final int COLOR_DIVIDER = 0xFF3A3B3F;
    private static final int COLOR_BUTTON = 0xCC2A2B2E; // semi-transparent
    private static final int COLOR_BUTTON_LIT = 0xCC1F4A44;

    // Repeat modes cycle Off -> Folder -> All -> One (PlaylistLogic).
    private static final int REPEAT_OFF = PlaylistLogic.REPEAT_OFF;
    private static final int REPEAT_FOLDER = PlaylistLogic.REPEAT_FOLDER;
    private static final int REPEAT_ALL = PlaylistLogic.REPEAT_ALL;
    private static final int REPEAT_ONE = PlaylistLogic.REPEAT_ONE;

    // Equivalent preset parameter tables (not upstream .fac files).
    private static final float[][] PRESET_EFFECTS = {
            {0f, 0f, 0f, 0f, 0f},          // Flat
            {6.5f, 4.0f, 3.0f, 5.0f, 4.5f}, // Music
            {5f, 5f, 6f, 6f, 5f},           // Movies
            {7f, 1f, 1f, 4f, 2f},           // Voice
            {5.0f, 3.0f, 2.0f, 6.5f, 9.0f}, // Bass
    };
    private static final float[][] PRESET_EQ = {
            {0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
            {3, 2, 1, 0, -1, 0, 2, 3, 3, 2},
            {4, 3, 2, 0, -1, 0, 1, 2, 3, 3},
            {-2, -1, 0, 2, 4, 4, 3, 2, 1, 0},
            {8, 7, 5, 3, 0, -1, -1, -1, -2, -2},
    };

    private static final String[] LANGUAGE_TAGS = {
            "auto",
            LocaleMapper.TAG_TRADITIONAL_CHINESE,
            LocaleMapper.TAG_ENGLISH,
            LocaleMapper.TAG_JAPANESE,
            LocaleMapper.TAG_PORTUGUESE_BR,
            LocaleMapper.TAG_KOREAN,
            LocaleMapper.TAG_SPANISH,
            LocaleMapper.TAG_FRENCH,
            LocaleMapper.TAG_GERMAN,
    };
    private static final String[] LANGUAGE_LABELS = {
            null, // auto label comes from strings
            "\uD83C\uDDF9\uD83C\uDDFC \u7E41\u9AD4\u4E2D\u6587",
            "\uD83C\uDDFA\uD83C\uDDF8 English",
            "\uD83C\uDDEF\uD83C\uDDF5 \u65E5\u672C\u8A9E",
            "\uD83C\uDDE7\uD83C\uDDF7 Portugu\u00EAs (Brasil)",
            "\uD83C\uDDF0\uD83C\uDDF7 \uD55C\uAD6D\uC5B4",
            "\uD83C\uDDEA\uD83C\uDDF8 Espa\u00F1ol",
            "\uD83C\uDDEB\uD83C\uDDF7 Fran\u00E7ais",
            "\uD83C\uDDE9\uD83C\uDDEA Deutsch",
    };

    private static class Track {
        final Uri uri;
        final String name;
        // Imported-folder group: groupId identifies the top-level
        // imported folder tree ("" = loose track added on its own),
        // groupName is that folder's display name, relPath is the
        // path inside the tree ("Sub/01.mp3"; loose = file name).
        final String groupId;
        final String groupName;
        final String relPath;
        // Manual drag-reorder position inside its folder (-1 =
        // never reordered; folder tracks then sort by relPath).
        int sortOrder = -1;

        Track(Uri uri, String name) {
            this(uri, name, "", "", name);
        }

        Track(Uri uri, String name, String groupId, String groupName,
              String relPath) {
            this.uri = uri;
            this.name = name;
            this.groupId = groupId == null ? "" : groupId;
            this.groupName = groupName == null ? "" : groupName;
            this.relPath = (relPath == null || relPath.isEmpty()) ? name : relPath;
        }
    }

    /** One visible playlist row: a folder header or a track. */
    private static class PlaylistRow {
        boolean header;
        int trackIndex = -1;   // track rows only
        int depth;             // indent level
        String label = "";
        String collapseKey;    // header rows only
        String groupId = "";   // header rows: group they belong to
        String dirPath = "";   // header rows: dir inside the tree
        int count;             // header rows: tracks under it
        String displayName = ""; // header rows: folder name
        boolean containsCurrent;

        @Override
        public String toString() {
            return label;
        }
    }

    private SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    // Playlist / transport state
    private final List<Track> playlist = new ArrayList<>();
    private int currentIndex = -1;
    private boolean shuffle = false;
    private int repeatMode = REPEAT_OFF;

    // DSP / gain state
    private final float[] effects = new float[DspEngine.NUM_EFFECTS];
    private final float[] eq = new float[DspEngine.NUM_EQ_BANDS];
    private boolean bypass = false;
    private int volumePercent = 80;   // 0..100 -> -40..+6 dB
    private float balanceDb = 0f;     // -12..+12, positive = right louder

    // Player thread state
    private volatile int playGeneration = 0;
    private volatile boolean playerPaused = false;
    // Pauses when audio output switches back to the phone speaker
    // (wired headphones unplugged or Bluetooth audio disconnected),
    // so playback never suddenly continues out loud. No auto-resume.
    private final BroadcastReceiver becomingNoisyReceiver =
            new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY
                    .equals(intent.getAction())) {
                onPausePressed();
            }
        }
    };
    private boolean becomingNoisyRegistered = false;
    private volatile long seekRequestMs = -1;
    private volatile long positionMs = 0;
    private volatile long durationMs = 0;
    private volatile boolean isPlaying = false;
    private volatile int currentSampleRate = 0;
    private volatile int currentChannels = 0;
    private volatile int currentBitrate = 0;
    // Manual track switch waiting for the player thread to crossfade
    // into it (-1 = none). Latest request wins while a fade runs.
    private volatile int pendingFadeIndex = -1;

    // UI
    private static final int TAB_SETTINGS = 4;
    private View[] pages = new View[5];
    private SwipePager pager;
    private int currentTab = 0;
    // Page to return to from EQ/Effects: the Play (0) or Playlist
    // (1) page they were entered from. Switching EQ <-> Effects
    // via the menu keeps the original origin.
    private int eqFxOriginTab = 0;
    private FrameLayout playPageContainer;
    private boolean playPageLandscape = true;
    private CassetteView cassette;
    private CoverView coverView;
    private TextView portraitTitleText;
    private TextView portraitArtistText;
    private TextView portraitAlbumText;
    private LinearLayout portraitRoot;
    private ClickWheelView clickWheel;
    private PanelColorButton panelColorButton;
    private PanelColorButton cassetteColorButton;
    // Cassette shell colour (landscape): 0 = default dark shell;
    // any other value is a custom ARGB colour from the HSV picker.
    // Stored independently from the portrait panel colour.
    private int cassetteCustomColor = 0;
    // Panel colour: 0 = follow the phone's own setting (system
    // dynamic colour / dark-light); any other value is a custom
    // ARGB colour picked in the HSV picker (design decision).
    private int panelCustomColor = 0;
    private int panelTextColor = COLOR_TEXT;
    private int panelMutedColor = COLOR_MUTED;
    private int panelResolvedColor = 0xFFF5F5F7;
    private int wheelResolvedColor = 0xFFE3E4E6;
    private TextView elapsedText;
    private TextView totalText;
    private SeekBar seekBar; // portrait only; landscape seeks by gesture
    private boolean seekDragging = false;
    private ShuffleButton shuffleButton;
    private SeekBar volumeBar;
    private TextView volumeIndicator;
    private final Runnable hideVolumeIndicator = () -> {
        if (volumeIndicator != null) {
            volumeIndicator.setVisibility(View.GONE);
        }
    };
    private Button repeatButton;
    private Button portraitBypassButton; // round Bypass at row end
    // Landscape display-page gesture feedback overlays.
    private TextView gestureHint;
    private TextView seekHint;
    private Runnable pendingSingleTap;

    // Current-track metadata (title/artist/cover), loaded off-thread.
    private String metaUri = null;
    private String metaTitle = null;
    private String metaArtist = null;
    private String metaAlbum = null;
    private Bitmap metaCover = null;
    private int metaGeneration = 0;
    private ListView playlistView;
    private ArrayAdapter<PlaylistRow> playlistAdapter;
    private final List<PlaylistRow> playlistRows = new ArrayList<>();
    // Collapsed folder headers, key = groupId + "\n" + dirPath.
    private final Set<String> collapsedFolders = new HashSet<>();
    // Playlist selection (single tap): decides where imports land
    // (ImportPlacementLogic). selPath is the folder dir path for a
    // folder selection, the containing dir for a track selection.
    private int selKind = ImportPlacementLogic.SELECT_NONE;
    private String selGroupId = "";
    private String selGroupName = "";
    private String selPath = "";
    private String selTrackKey = ""; // documentKey of selected track
    private int lastTapTrackIndex = -1;
    private long lastTapTrackTime = 0;
    // Long-press drag-reorder state (playlist). Long-press a track
    // and move: drag it within its own folder block (loose tracks
    // within their contiguous loose block). Long-press and release
    // without moving keeps the old delete confirmation.
    private boolean dragArmed = false;    // long-press fired on a track
    private boolean dragMoved = false;    // finger moved past threshold
    private boolean dragConsumeUp = false; // header long-press fired
    private int dragRowPos = -1;
    private int dragTargetPos = -1;
    private int dragBlockStart = -1;
    private int dragBlockEnd = -1;
    private float dragDownY = 0f;
    private View dragRowView = null;
    private Runnable pendingLongPress = null;
    // Placement captured when an import flow starts, so the
    // selection at that moment decides even if it changes later.
    private ImportPlacementLogic.Placement pendingPlacement;
    private String pendingPlacementGroupName = "";
    // Portrait cover fullscreen (double-tap cover) + 0.5 s pill.
    private boolean coverFullscreen = false;
    private FrameLayout coverFullscreenOverlay;
    private CoverView fullscreenCoverView;
    private TextView toastPill;
    private final Runnable hideToastPill = () -> {
        if (toastPill != null) {
            toastPill.setVisibility(View.GONE);
        }
    };
    private TextView playlistEmptyText;
    private TextView importLandingHint;
    private final VerticalSeekBar[] eqBars = new VerticalSeekBar[DspEngine.NUM_EQ_BANDS];
    private final TextView[] eqValueTexts = new TextView[DspEngine.NUM_EQ_BANDS];
    private final SeekBar[] effectBars = new SeekBar[DspEngine.NUM_EFFECTS];
    private final TextView[] effectValueTexts = new TextView[DspEngine.NUM_EFFECTS];
    private Button bypassButton;
    private boolean updatingSliders = false;
    // Settings / online update state. Manual update is the default:
    // no network use until the user taps Check for updates, unless
    // they switch to auto-check on launch (prompt only).
    private Button updateModeManualButton;
    private Button updateModeAutoButton;
    private TextView updateModeHintText;
    private TextView updateStatusText;
    private volatile boolean updateBusy = false;
    private volatile boolean updateDownloadCancelled = false;
    private File pendingInstallApk = null;

    private final Runnable uiTick = new Runnable() {
        @Override
        public void run() {
            updateProgressUi();
            uiHandler.postDelayed(this, 250);
        }
    };

    // ------------------------------------------------------------------
    // Locale handling
    // ------------------------------------------------------------------

    @Override
    protected void attachBaseContext(Context base) {
        SharedPreferences p = base.getSharedPreferences(PREFS, MODE_PRIVATE);
        String choice = p.getString("language", "auto");
        String tag;
        if (choice == null || choice.equals("auto")) {
            Locale system = android.content.res.Resources.getSystem()
                    .getConfiguration().getLocales().get(0);
            tag = LocaleMapper.map(system);
        } else {
            tag = choice;
        }
        Locale locale = LocaleMapper.localeForTag(tag);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLocales(new android.os.LocaleList(locale));
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadSettings();
        DspEngine.nativeInit();
        applyAllDspSettings();
        buildUi();
        IntentFilter noisyFilter = new IntentFilter(
                AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(becomingNoisyReceiver, noisyFilter,
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(becomingNoisyReceiver, noisyFilter);
        }
        becomingNoisyRegistered = true;
        if (prefs.getBoolean("return_to_settings", false)) {
            // Language change recreated the activity; land back on
            // Settings instead of the Play page.
            prefs.edit().remove("return_to_settings").apply();
            selectTab(TAB_SETTINGS);
        }
        if (prefs.getBoolean("update_auto_check", false)) {
            // Opt-in only (manual is the default): check once on
            // launch and prompt only if a newer version exists.
            uiHandler.postDelayed(() -> checkForUpdates(false), 800);
        }
        restorePlaylist();
        refreshPlaylistUi();
        updateTransportUi();
        uiHandler.post(uiTick);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        // Manifest configChanges keeps the activity (and playback)
        // alive across rotation. The play page swaps between the
        // landscape cassette and the portrait cover layout; the
        // player thread is untouched, so playback does not interrupt.
        super.onConfigurationChanged(newConfig);
        boolean landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (playPageContainer != null && landscape != playPageLandscape) {
            rebuildPlayPage(landscape);
        } else if (cassette != null) {
            cassette.invalidate();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from the system picker / permission dialog
        // can restore the bars; the app stays full-panel.
        updateImmersiveMode();
        if (pendingInstallApk != null
                && getPackageManager().canRequestPackageInstalls()) {
            // User granted install permission in system settings.
            File apk = pendingInstallApk;
            pendingInstallApk = null;
            launchInstall(apk);
        }
    }

    @Override
    protected void onDestroy() {
        if (becomingNoisyRegistered) {
            becomingNoisyRegistered = false;
            try {
                unregisterReceiver(becomingNoisyReceiver);
            } catch (IllegalArgumentException ignored) {
                // Already unregistered; nothing to clean up.
            }
        }
        uiHandler.removeCallbacks(uiTick);
        stopPlayback();
        saveSettings();
        super.onDestroy();
    }

    private void loadSettings() {
        for (int i = 0; i < effects.length; i++) {
            effects[i] = prefs.getFloat("effect_" + i, PRESET_EFFECTS[1][i]);
        }
        for (int i = 0; i < eq.length; i++) {
            eq[i] = prefs.getFloat("eq_" + i, PRESET_EQ[1][i]);
        }
        bypass = prefs.getBoolean("bypass", false);
        volumePercent = prefs.getInt("volume", 80);
        balanceDb = prefs.getFloat("balance", 0f);
        shuffle = prefs.getBoolean("shuffle", false);
        cassetteCustomColor = prefs.getInt("cassette_color_value", 0);
        panelCustomColor = prefs.getInt("panel_color_value", 0);
        if (panelCustomColor == 0) {
            // Migrate the pre-1.1.1 cycling-button choice, if any.
            int legacy = prefs.getInt("panel_color", -1);
            if (legacy >= 0
                    && legacy < PanelColorButton.LEGACY_SEGMENTS.length) {
                panelCustomColor =
                        PanelColorButton.LEGACY_SEGMENTS[legacy];
            }
        }
        if (prefs.contains("repeat_v2")) {
            repeatMode = Math.max(REPEAT_OFF,
                    Math.min(REPEAT_ONE, prefs.getInt("repeat_v2", REPEAT_OFF)));
        } else {
            // Pre-1.0.7 values: 0 off / 1 all / 2 one.
            repeatMode = PlaylistLogic.migrateOldRepeat(
                    prefs.getInt("repeat", REPEAT_OFF));
        }
    }

    private void saveSettings() {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < effects.length; i++) {
            e.putFloat("effect_" + i, effects[i]);
        }
        for (int i = 0; i < eq.length; i++) {
            e.putFloat("eq_" + i, eq[i]);
        }
        e.putBoolean("bypass", bypass);
        e.putInt("volume", volumePercent);
        e.putFloat("balance", balanceDb);
        e.putBoolean("shuffle", shuffle);
        e.putInt("cassette_color_value", cassetteCustomColor);
        e.putInt("panel_color_value", panelCustomColor);
        e.putInt("panel_color", -1); // legacy cycle index, migrated
        e.putInt("repeat_v2", repeatMode);
        e.apply();
    }

    private void applyAllDspSettings() {
        for (int i = 0; i < effects.length; i++) {
            DspEngine.nativeSetEffect(i, effects[i]);
        }
        for (int i = 0; i < eq.length; i++) {
            DspEngine.nativeSetEqBand(i, eq[i]);
        }
        DspEngine.nativeSetPower(!bypass);
    }

    // ------------------------------------------------------------------
    // UI construction (programmatic, minimal dark gray + teal accent)
    // ------------------------------------------------------------------

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable buttonBg(boolean lit) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(lit ? COLOR_BUTTON_LIT : COLOR_BUTTON);
        d.setCornerRadius(dp(4));
        d.setStroke(Math.max(1, dp(1)), lit ? COLOR_ACCENT : COLOR_DIVIDER);
        return d;
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(COLOR_TEXT);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackground(buttonBg(false));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setMinWidth(0);
        b.setMinHeight(0);
        return b;
    }

    /** A row of equal-width buttons filling the available width. */
    private LinearLayout makeButtonRow(Button... buttons) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < buttons.length; i++) {
            // Tighter padding so long labels in some languages wrap
            // cleanly inside their third of the row.
            buttons[i].setPadding(dp(4), dp(6), dp(4), dp(6));
            LinearLayout.LayoutParams bp = lp(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) {
                bp.setMargins(dp(8), 0, 0, 0);
            }
            row.addView(buttons[i], bp);
        }
        return row;
    }

    private TextView makeLabel(String text, int color, float sizeSp) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(sizeSp);
        return t;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private void buildUi() {
        // No top bar at all: the whole app is full-panel with the
        // system bars hidden immersively on every page.
        // Pages in a swipeable pager (horizontal swipe switches page).
        SwipePager content = new SwipePager();
        pager = content;
        content.setBackgroundColor(COLOR_BG);
        playPageContainer = new FrameLayout(this);
        pages[0] = playPageContainer;
        pages[1] = buildPlaylistPage();
        pages[2] = buildEqPage();
        pages[3] = buildEffectsPage();
        pages[TAB_SETTINGS] = buildSettingsPage();
        for (View page : pages) {
            content.addView(page, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        // Volume % pill shown while the rotary wheel rotates.
        volumeIndicator = new TextView(this);
        volumeIndicator.setTextColor(0xFFFFFFFF);
        volumeIndicator.setTextSize(18);
        volumeIndicator.setTypeface(Typeface.MONOSPACE);
        volumeIndicator.setGravity(Gravity.CENTER);
        volumeIndicator.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable volBg = new GradientDrawable();
        volBg.setColor(0xB3000000);
        volBg.setCornerRadius(dp(20));
        volBg.setStroke(Math.max(1, dp(1)), COLOR_ACCENT);
        volumeIndicator.setBackground(volBg);
        volumeIndicator.setVisibility(View.GONE);
        volumeIndicator.setClickable(false);
        FrameLayout.LayoutParams volLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        content.addView(volumeIndicator, volLp);
        // In-app hint pill: every toast shows 500 ms (design decision),
        // bottom-centre above the control row, never blocking it
        // for long; re-triggering resets the timer.
        toastPill = new TextView(this);
        toastPill.setTextColor(0xFFFFFFFF);
        toastPill.setTextSize(14);
        toastPill.setGravity(Gravity.CENTER);
        toastPill.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(0xD92A2B2E);
        pillBg.setCornerRadius(dp(18));
        pillBg.setStroke(Math.max(1, dp(1)), COLOR_DIVIDER);
        toastPill.setBackground(pillBg);
        toastPill.setVisibility(View.GONE);
        toastPill.setClickable(false);
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pillLp.setMargins(dp(24), 0, dp(24), dp(96));
        content.addView(toastPill, pillLp);
        // Portrait cover fullscreen overlay: cover only, immersive.
        // Double-tap exits; page swipe is disabled while it is up.
        coverFullscreenOverlay = new FrameLayout(this);
        coverFullscreenOverlay.setBackgroundColor(0xFF000000);
        coverFullscreenOverlay.setVisibility(View.GONE);
        fullscreenCoverView = new CoverView(this);
        fullscreenCoverView.setFullscreen(true);
        coverFullscreenOverlay.addView(fullscreenCoverView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        coverFullscreenOverlay.setOnTouchListener(new View.OnTouchListener() {
            private long lastTap = 0;
            private float downX;
            private float downY;
            private long downTime;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                    downTime = ev.getEventTime();
                } else if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        && ev.getEventTime() - downTime < 350
                        && Math.abs(ev.getX() - downX) < dp(24)
                        && Math.abs(ev.getY() - downY) < dp(24)) {
                    long now = ev.getEventTime();
                    if (now - lastTap <= 350) {
                        lastTap = 0;
                        setCoverFullscreen(false);
                    } else {
                        lastTap = now;
                    }
                }
                return true;
            }
        });
        content.addView(coverFullscreenOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(content);
        rebuildPlayPage(getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE);
        selectTab(0);
    }

    /**
     * Long-press menu on the landscape display page: page switching
     * including Settings (the playlist page buttons cover the same
     * destinations in portrait).
     */
    private void showLandscapeMenu() {
        int[] pageLabels = {R.string.tab_play, R.string.tab_playlist,
                R.string.tab_equalizer, R.string.tab_effects,
                R.string.settings_title};
        String[] items = new String[pageLabels.length];
        for (int i = 0; i < pageLabels.length; i++) {
            items[i] = (i == currentTab ? "\u2713 " : "") + getString(pageLabels[i]);
        }
        new AlertDialog.Builder(this)
                .setItems(items, (dialog, which) -> selectTab(which))
                .show();
    }

    /**
     * Edge-swipe page switcher, cycling between Play (0) and
     * Playlist (1) only: swiping the same direction again wraps
     * back to the other page, in both directions. Equalizer (2)
     * and Effects (3) never take part -- edge swipes there do not
     * page and slider drags cannot misfire; those pages are
     * reached from the playlist buttons / long-press menu, and
     * swiping resumes
     * once back on Play/Playlist.
     *
     * Only a drag that STARTS within ~28dp of the left or right
     * screen edge and moves inward pages; the pages follow the
     * finger and releasing past ~22% of the width commits.
     * Centre-screen drags are never intercepted.
     *
     * The gesture state machine runs on BOTH touch paths:
     * onInterceptTouchEvent when a child took the down event, and
     * onTouchEvent when the pager took it directly (no child
     * consumed it). On the two swipeable pages, system
     * gesture-exclusion rects claim the edge strips so the system
     * back gesture does not steal the swipe; on EQ/Effects the
     * exclusion is dropped so system back works normally there.
     */
    private class SwipePager extends FrameLayout {
        private final int touchSlop =
                ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private final int edgeWidth = dp(28);
        private float downX;
        private float downY;
        private boolean tracking = false;
        private boolean dragging = false;
        private boolean edgeLeft = false;
        private boolean edgeRight = false;
        private int targetTab = -1;
        // Direction the incoming page slides from, fixed at drag
        // start: with a two-page cycle the target is always the
        // other page, so animation side comes from swipe direction,
        // not from comparing page indices.
        private boolean incomingFromRight = false;
        // No right-side vertical volume swipe any more (design
        // decision): the rotary wheel rotation covers volume, the
        // right edge only pages.

        SwipePager() {
            super(MainActivity.this);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            updateGestureExclusion();
        }

        /**
         * Claim both edge strips from the system back gesture, but
         * only on the swipeable pages (Play/Playlist). Trade-off
         * there: system back-swipe does not work from the strips.
         * On EQ/Effects no exclusion, back works normally.
         */
        void updateGestureExclusion() {
            if (android.os.Build.VERSION.SDK_INT < 29) {
                return;
            }
            int w = getWidth();
            int h = getHeight();
            List<android.graphics.Rect> rects = new ArrayList<>();
            if (w > 0 && h > 0 && currentTab <= 1) {
                if (!coverFullscreen) {
                    rects.add(new android.graphics.Rect(0, 0, edgeWidth, h));
                }
                rects.add(new android.graphics.Rect(w - edgeWidth, 0, w, h));
            }
            setSystemGestureExclusionRects(rects);
        }

        private void beginGesture(MotionEvent ev) {
            downX = ev.getX();
            downY = ev.getY();
            tracking = true;
            dragging = false;
            targetTab = -1;
            edgeLeft = downX <= edgeWidth;
            edgeRight = downX >= getWidth() - edgeWidth;
            // The rotary wheel owns its own touches: no page swipe
            // starts on it. Same for the cassette colour button in
            // the landscape lower-left corner (inside the edge
            // strip): its tap must not become a page swipe.
            if (downOnClickWheel(ev) || downOnCassetteColorButton(ev)) {
                edgeLeft = false;
                edgeRight = false;
            }
        }

        private boolean downOnCassetteColorButton(MotionEvent ev) {
            if (cassetteColorButton == null
                    || !cassetteColorButton.isShown()
                    || !playPageLandscape || currentTab != 0) {
                return false;
            }
            int[] loc = new int[2];
            cassetteColorButton.getLocationOnScreen(loc);
            float x = ev.getRawX();
            float y = ev.getRawY();
            return x >= loc[0]
                    && x <= loc[0] + cassetteColorButton.getWidth()
                    && y >= loc[1]
                    && y <= loc[1] + cassetteColorButton.getHeight();
        }

        private boolean downOnClickWheel(MotionEvent ev) {
            if (clickWheel == null || !clickWheel.isShown()
                    || playPageLandscape || currentTab != 0
                    || coverFullscreen) {
                return false;
            }
            int[] loc = new int[2];
            clickWheel.getLocationOnScreen(loc);
            float x = ev.getRawX();
            float y = ev.getRawY();
            return x >= loc[0] && x <= loc[0] + clickWheel.getWidth()
                    && y >= loc[1] && y <= loc[1] + clickWheel.getHeight();
        }

        /** True once an inward edge drag is clearly horizontal. */
        private boolean tryStartDrag(MotionEvent ev) {
            if (dragging) {
                return true;
            }
            if (!tracking) {
                return false;
            }
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            // Only Play (0) and Playlist (1) cycle by swipe; EQ and
            // Effects are menu-only, so no drag ever starts there.
            if (currentTab > 1 || coverFullscreen) {
                // No page swipe out of cover fullscreen (double-tap
                // or back exits).
                return false;
            }
            if (!edgeLeft && !edgeRight) {
                return false;
            }
            // Inward only: left edge swipes right, right edge left.
            if (edgeLeft && dx <= 0) {
                return false;
            }
            if (edgeRight && dx >= 0) {
                return false;
            }
            if (Math.abs(dx) > touchSlop
                    && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                startPageDrag(dx);
                return true;
            }
            return false;
        }

        private void startPageDrag(float dx) {
            // Two-page cycle: the neighbour is always the other
            // page, whichever direction the swipe goes, so
            // swiping again the same way wraps back.
            dragging = true;
            targetTab = 1 - currentTab;
            incomingFromRight = dx < 0;
            pages[targetTab].setVisibility(View.VISIBLE);
            pages[targetTab].setTranslationX(
                    incomingFromRight ? getWidth() : -getWidth());
        }

        private void dragTo(MotionEvent ev) {
            float dx = ev.getX() - downX;
            int width = Math.max(1, getWidth());
            if (incomingFromRight) {
                dx = Math.max(-width, Math.min(0f, dx));
            } else {
                dx = Math.min(width, Math.max(0f, dx));
            }
            pages[currentTab].setTranslationX(dx);
            pages[targetTab].setTranslationX(
                    dx + (incomingFromRight ? width : -width));
        }

        private void endGesture(MotionEvent ev) {
            float dx = ev.getX() - downX;
            int width = Math.max(1, getWidth());
            boolean commit = ev.getActionMasked() == MotionEvent.ACTION_UP
                    && Math.abs(dx) > width * 0.22f;
            final int from = currentTab;
            final int to = commit ? targetTab : currentTab;
            float endDx = commit ? (incomingFromRight ? -width : width) : 0f;
            pages[from].animate().translationX(endDx).setDuration(180)
                    .withEndAction(() -> selectTab(to)).start();
            if (targetTab != from) {
                pages[targetTab].animate()
                        .translationX(commit ? 0f
                                : (incomingFromRight ? width : -width))
                        .setDuration(180).start();
            }
            tracking = false;
            dragging = false;
            targetTab = -1;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    beginGesture(ev);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    return tryStartDrag(ev);
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    tracking = false;
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    // Pager is the direct target (no child consumed
                    // the down event): record the gesture here and
                    // keep receiving moves.
                    if (!tracking) {
                        beginGesture(ev);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (tryStartDrag(ev)) {
                        dragTo(ev);
                        return true;
                    }
                    return tracking;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        endGesture(ev);
                    } else {
                        tracking = false;
                    }
                    return true;
                default:
                    return super.onTouchEvent(ev);
            }
        }
    }

    private void selectTab(int tab) {
        // Entering EQ/Effects/Settings from Play/Playlist records
        // the origin page for system-back; moving between those
        // pages keeps the origin.
        if (tab >= 2 && currentTab <= 1) {
            eqFxOriginTab = currentTab;
        }
        currentTab = tab;
        for (int i = 0; i < pages.length; i++) {
            pages[i].animate().cancel();
            pages[i].setTranslationX(0f);
            pages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
        }
        if (cassette != null) {
            cassette.setPageVisible(tab == 0);
        }
        if (pager != null) {
            pager.updateGestureExclusion();
        }
        updateImmersiveMode();
    }

    /**
     * System back on EQ/Effects/Settings returns to the page they were
     * entered from (Play home or Playlist) instead of exiting.
     * Every other page keeps the default back behaviour.
     */
    @Override
    public void onBackPressed() {
        if (coverFullscreen) {
            setCoverFullscreen(false);
        } else if (currentTab >= 2) {
            selectTab(eqFxOriginTab);
        } else if (currentTab == 1) {
            // Playlist back returns to the main Play page.
            selectTab(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            updateImmersiveMode();
        }
    }

    /**
     * Portrait cover fullscreen: cover only, immersive bars
     * hidden. Entered/exited by double-tap;
     * system back also exits. Track changes swap the image with
     * the same crossfade as the portrait cover.
     */
    private void setCoverFullscreen(boolean on) {
        if (on && (playPageLandscape || currentTab != 0)) {
            return;
        }
        coverFullscreen = on;
        if (coverFullscreenOverlay != null) {
            coverFullscreenOverlay.setVisibility(on ? View.VISIBLE : View.GONE);
        }
        if (on && fullscreenCoverView != null) {
            fullscreenCoverView.setBitmap(metaCover);
        }
        if (pager != null) {
            pager.updateGestureExclusion();
        }
        updateImmersiveMode();
    }

    /**
     * The whole app is full-panel (design decision): status and
     * navigation bars stay hidden immersively on every page, in
     * both orientations -- no black bars top or bottom. An edge
     * swipe shows the system bars transiently and they auto-hide
     * again. The cutout area is used so content truly fills the
     * panel. Reapplied on focus gain and page/orientation changes
     * (dialogs and the system picker can bring the bars back).
     */
    private void updateImmersiveMode() {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attrs);
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            // Pre-API-30 fallback (target phone is Android 13).
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    /**
     * (Re)builds the play page content for the orientation: landscape
     * full-screen cassette display page (gesture controlled), portrait
     * minimal cover layout. Called on start and on rotation; playback
     * state lives outside the views, so nothing interrupts.
     */
    private void rebuildPlayPage(boolean landscape) {
        if (landscape && coverFullscreen) {
            coverFullscreen = false;
            if (coverFullscreenOverlay != null) {
                coverFullscreenOverlay.setVisibility(View.GONE);
            }
        }
        playPageLandscape = landscape;
        if (pendingSingleTap != null) {
            uiHandler.removeCallbacks(pendingSingleTap);
            pendingSingleTap = null;
        }
        playPageContainer.removeAllViews();
        cassette = null;
        coverView = null;
        portraitTitleText = null;
        portraitArtistText = null;
        portraitAlbumText = null;
        portraitRoot = null;
        clickWheel = null;
        panelColorButton = null;
        cassetteColorButton = null;
        shuffleButton = null;
        repeatButton = null;
        portraitBypassButton = null;
        seekBar = null;
        elapsedText = null;
        totalText = null;
        gestureHint = null;
        seekHint = null;
        View content = landscape ? buildLandscapePlayPage() : buildPortraitPlayPage();
        playPageContainer.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (cassette != null) {
            cassette.setPageVisible(currentTab == 0);
        }
        updateImmersiveMode();
        applyMetaToUi();
        updateTransportUi();
        updateBypassUi();
        updateProgressUi();
    }

    private SeekBar makeSeekBar() {
        SeekBar bar = new SeekBar(this);
        bar.setMax(1000);
        bar.setContentDescription(getString(R.string.seek_label));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                if (fromUser && durationMs > 0 && elapsedText != null) {
                    elapsedText.setText(formatTime(durationMs * progress / 1000));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
                seekDragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
                seekDragging = false;
                if (durationMs > 0 && currentIndex >= 0) {
                    long target = durationMs * b.getProgress() / 1000;
                    seekRequestMs = target;
                    positionMs = target;
                    if (cassette != null) {
                        cassette.setProgress(b.getProgress() / 1000f);
                    }
                }
            }
        });
        return bar;
    }

    private ShuffleButton makeShuffleButton() {
        ShuffleButton b = new ShuffleButton();
        b.setContentDescription(getString(R.string.btn_shuffle));
        b.setOnClickListener(v -> {
            shuffle = !shuffle;
            saveSettings();
            updateTransportUi();
            toast(getString(shuffle ? R.string.shuffle_on : R.string.shuffle_off));
        });
        return b;
    }

    /**
     * Shuffle toggle drawn programmatically (no emoji font):
     * off = two straight opposing arrows, on = crossed shuffle
     * arrows. Both states use the same colour -- the shape alone
     * carries the state (design decision).
     */
    private class ShuffleButton extends View {
        private boolean on = false;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ShuffleButton() {
            super(MainActivity.this);
            setClickable(true);
            setFocusable(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(COLOR_TEXT);
        }

        void setIconColor(int color) {
            paint.setColor(color);
            invalidate();
        }

        void setShuffleOn(boolean value) {
            if (on != value) {
                on = value;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float halfW = Math.min(dp(13), w * 0.32f);
            float gap = Math.min(dp(6), h * 0.16f);
            float head = dp(5);
            paint.setStrokeWidth(Math.max(2f, dp(2.5f)));
            if (!on) {
                // Straight opposing arrows (top -> right, bottom -> left).
                drawArrow(canvas, cx - halfW, cy - gap, cx + halfW, cy - gap, head, true);
                drawArrow(canvas, cx + halfW, cy + gap, cx - halfW, cy + gap, head, false);
            } else {
                // Crossed arrows: top-left dives to bottom-right and
                // bottom-left rises to top-right, heads at the right.
                path.reset();
                path.moveTo(cx - halfW, cy - gap);
                path.cubicTo(cx - halfW * 0.2f, cy - gap,
                        cx + halfW * 0.2f, cy + gap, cx + halfW, cy + gap);
                canvas.drawPath(path, paint);
                drawHead(canvas, cx + halfW, cy + gap, head, true);
                path.reset();
                path.moveTo(cx - halfW, cy + gap);
                path.cubicTo(cx - halfW * 0.2f, cy + gap,
                        cx + halfW * 0.2f, cy - gap, cx + halfW, cy - gap);
                canvas.drawPath(path, paint);
                drawHead(canvas, cx + halfW, cy - gap, head, true);
            }
        }

        private void drawArrow(Canvas canvas, float x1, float y1,
                               float x2, float y2, float head, boolean rightward) {
            canvas.drawLine(x1, y1, x2, y2, paint);
            drawHead(canvas, x2, y2, head, rightward);
        }

        private void drawHead(Canvas canvas, float x, float y,
                              float head, boolean rightward) {
            float dir = rightward ? -1f : 1f;
            path.reset();
            path.moveTo(x + dir * head, y - head * 0.8f);
            path.lineTo(x, y);
            path.lineTo(x + dir * head, y + head * 0.8f);
            canvas.drawPath(path, paint);
        }
    }

    private Button makeRepeatButton() {
        Button b = makePlainButton("\u21BB", R.string.btn_repeat);
        b.setOnClickListener(v -> {
            repeatMode = (repeatMode + 1) % 4;
            saveSettings();
            updateTransportUi();
            toast(getString(repeatLabelRes()));
        });
        return b;
    }

    private int repeatLabelRes() {
        switch (repeatMode) {
            case REPEAT_FOLDER:
                return R.string.repeat_folder;
            case REPEAT_ALL:
                return R.string.repeat_all;
            case REPEAT_ONE:
                return R.string.repeat_one;
            default:
                return R.string.repeat_off;
        }
    }

    private int repeatShortLabelRes() {
        switch (repeatMode) {
            case REPEAT_FOLDER:
                return R.string.repeat_short_folder;
            case REPEAT_ALL:
                return R.string.repeat_short_all;
            case REPEAT_ONE:
                return R.string.repeat_short_one;
            default:
                return R.string.repeat_short_off;
        }
    }

    /** Borderless icon-style button for the portrait control row. */
    private Button makePlainButton(String text, int labelRes) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(COLOR_TEXT);
        b.setTextSize(24);
        b.setAllCaps(false);
        b.setBackgroundColor(0x00000000);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinHeight(0);
        if (labelRes != 0) {
            b.setContentDescription(getString(labelRes));
        }
        return b;
    }

    /**
     * Landscape: pure display page. Full-screen cassette only -- no
     * title bar, no control bar; one small shell-colour palette
     * button sits in the lower-left corner. Gestures
     * (LandscapePlayPage): tap =
     * play/pause, double-tap left/right = previous/next, centre
     * horizontal drag = seek, long-press = menu, edge swipe = page
     * (handled by SwipePager).
     */
    private View buildLandscapePlayPage() {
        LandscapePlayPage page = new LandscapePlayPage();

        cassette = new CassetteView(this);
        cassette.setTitle(getString(R.string.no_track));
        cassette.setShellColor(cassetteCustomColor);
        page.addView(cassette, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Shell colour, lower left: small palette icon button on a
        // translucent dark disc (stays visible on any shell/cover),
        // opening the same HSV picker as the portrait panel colour.
        // As a clickable child it consumes its own touches, so taps
        // here never reach the cassette gestures underneath.
        cassetteColorButton = new PanelColorButton(this);
        cassetteColorButton.setContentDescription(
                getString(R.string.cassette_color));
        cassetteColorButton.setColors(0xFFFFFFFF, 0xFF333438);
        GradientDrawable discBg = new GradientDrawable();
        discBg.setShape(GradientDrawable.OVAL);
        discBg.setColor(0x59000000);
        discBg.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        cassetteColorButton.setBackground(discBg);
        cassetteColorButton.setOnClickListener(
                v -> showCassetteColorPicker());
        FrameLayout.LayoutParams cassetteColorLp =
                new FrameLayout.LayoutParams(dp(40), dp(40),
                        Gravity.START | Gravity.BOTTOM);
        cassetteColorLp.setMargins(dp(10), 0, 0, dp(10));
        page.addView(cassetteColorButton, cassetteColorLp);

        // Centre gesture feedback icon (▶ / ⏸ / ⏮ / ⏭), fades out.
        gestureHint = new TextView(this);
        gestureHint.setTextColor(0xFFFFFFFF);
        gestureHint.setTextSize(56);
        gestureHint.setGravity(Gravity.CENTER);
        gestureHint.setPadding(dp(28), dp(14), dp(28), dp(14));
        GradientDrawable hintBg = new GradientDrawable();
        hintBg.setShape(GradientDrawable.OVAL);
        hintBg.setColor(0x66000000);
        gestureHint.setBackground(hintBg);
        gestureHint.setAlpha(0f);
        gestureHint.setClickable(false);
        page.addView(gestureHint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Seek target time pill, shown while dragging.
        seekHint = new TextView(this);
        seekHint.setTextColor(0xFFFFFFFF);
        seekHint.setTextSize(26);
        seekHint.setTypeface(Typeface.MONOSPACE);
        seekHint.setGravity(Gravity.CENTER);
        seekHint.setPadding(dp(20), dp(8), dp(20), dp(8));
        GradientDrawable seekBg = new GradientDrawable();
        seekBg.setColor(0x99000000);
        seekBg.setCornerRadius(dp(24));
        seekHint.setBackground(seekBg);
        seekHint.setAlpha(0f);
        seekHint.setClickable(false);
        page.addView(seekHint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return page;
    }

    /** Flashes a centre icon (▶/⏸/⏮/⏭) and fades it out. */
    private void showGestureHint(String icon) {
        if (gestureHint == null) {
            return;
        }
        gestureHint.animate().cancel();
        gestureHint.setText(icon);
        gestureHint.setAlpha(1f);
        gestureHint.animate().alpha(0f).setStartDelay(350)
                .setDuration(450).start();
    }

    /**
     * Gesture surface for the landscape display page. Edge touches
     * are not consumed here, so SwipePager receives them for paging;
     * centre touches drive tap / double-tap / long-press / seek-drag.
     */
    private class LandscapePlayPage extends FrameLayout {
        private final int touchSlop =
                ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private float downX;
        private float downY;
        private long downTime;
        private boolean seeking = false;
        private boolean longPressed = false;
        private long seekTargetMs = -1;
        private long seekStartMs = 0;
        private long lastTapTime = 0;
        private Runnable longPressRunnable;

        LandscapePlayPage() {
            super(MainActivity.this);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            float x = ev.getX();
            float y = ev.getY();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    // Edge strip: leave it to SwipePager (page switch).
                    if (x <= dp(28) || x >= getWidth() - dp(28)) {
                        return false;
                    }
                    downX = x;
                    downY = y;
                    downTime = ev.getEventTime();
                    seeking = false;
                    longPressed = false;
                    seekTargetMs = -1;
                    longPressRunnable = () -> {
                        longPressed = true;
                        showLandscapeMenu();
                    };
                    uiHandler.postDelayed(longPressRunnable, 550);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = x - downX;
                    float dy = y - downY;
                    if (!seeking && Math.abs(dx) > touchSlop * 1.5f
                            && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        seeking = true;
                        seekStartMs = positionMs;
                        seekDragging = true; // progress tick must not fight the drag
                        cancelLongPressTimer();
                        cancelPendingSingleTap();
                    }
                    if (seeking) {
                        updateSeekTarget(dx);
                    } else if (Math.abs(dx) > touchSlop
                            || Math.abs(dy) > touchSlop) {
                        cancelLongPressTimer();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    cancelLongPressTimer();
                    if (longPressed) {
                        return true;
                    }
                    if (seeking) {
                        commitSeek();
                        return true;
                    }
                    float dx = x - downX;
                    float dy = y - downY;
                    boolean tap = ev.getEventTime() - downTime < 350
                            && Math.abs(dx) <= touchSlop * 1.5f
                            && Math.abs(dy) <= touchSlop * 1.5f;
                    if (tap) {
                        onTap(x);
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    cancelLongPressTimer();
                    if (seeking) {
                        seeking = false;
                        seekDragging = false;
                        hideSeekHint();
                    }
                    return true;
                default:
                    return super.onTouchEvent(ev);
            }
        }

        private void cancelLongPressTimer() {
            if (longPressRunnable != null) {
                uiHandler.removeCallbacks(longPressRunnable);
                longPressRunnable = null;
            }
        }

        private void cancelPendingSingleTap() {
            if (pendingSingleTap != null) {
                uiHandler.removeCallbacks(pendingSingleTap);
                pendingSingleTap = null;
            }
        }

        private void onTap(float x) {
            long now = System.currentTimeMillis();
            if (pendingSingleTap != null && now - lastTapTime < 320) {
                // Second tap: double-tap, left half = previous,
                // right half = next. Single-tap action is cancelled.
                cancelPendingSingleTap();
                lastTapTime = 0;
                if (x < getWidth() / 2f) {
                    showGestureHint("\u23EE");
                    playRelative(-1, true);
                } else {
                    showGestureHint("\u23ED");
                    playRelative(1, true);
                }
                return;
            }
            lastTapTime = now;
            // Wait briefly to see whether a second tap follows.
            pendingSingleTap = () -> {
                pendingSingleTap = null;
                if (isPlaying && !playerPaused) {
                    onPausePressed();
                    showGestureHint("\u275A\u275A");
                } else {
                    onPlayPressed();
                    if (!playlist.isEmpty()) {
                        showGestureHint("\u25B6");
                    }
                }
            };
            uiHandler.postDelayed(pendingSingleTap, 300);
        }

        private void updateSeekTarget(float dx) {
            if (durationMs <= 0 || currentIndex < 0) {
                return;
            }
            // Full-width drag spans the track, capped at 3 minutes
            // so long tracks stay controllable.
            long range = Math.min(durationMs, 180_000L);
            long target = seekStartMs
                    + Math.round(dx / Math.max(1, getWidth()) * range);
            seekTargetMs = Math.max(0, Math.min(durationMs, target));
            if (seekHint != null) {
                seekHint.animate().cancel();
                seekHint.setText(formatTime(seekTargetMs)
                        + " / " + formatTime(durationMs));
                seekHint.setAlpha(1f);
            }
            if (cassette != null && durationMs > 0) {
                cassette.setProgress(seekTargetMs / (float) durationMs);
            }
        }

        private void commitSeek() {
            seeking = false;
            seekDragging = false;
            if (seekTargetMs >= 0 && currentIndex >= 0) {
                seekRequestMs = seekTargetMs;
                positionMs = seekTargetMs;
            }
            seekTargetMs = -1;
            hideSeekHint();
        }

        private void hideSeekHint() {
            if (seekHint != null) {
                seekHint.animate().cancel();
                seekHint.animate().alpha(0f).setStartDelay(250)
                        .setDuration(350).start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            cancelLongPressTimer();
            cancelPendingSingleTap();
            super.onDetachedFromWindow();
        }
    }

    /**
     * Portrait: rotary wheel layout (approved preview, drawn in
     * code, no brand wording). Upper half is a recessed screen:
     * cover, title, artist, album, one thin seek bar with times.
     * Lower half is a working rotary wheel -- circling a finger on
     * the ring rotates volume, taps on the ring zones are MENU /
     * previous / next / play-pause, centre is play-pause. Repeat
     * and shuffle sit at the wheel's sides, round Bypass lower
     * right, round panel-colour button lower left. Panel colour
     * follows the phone's own setting by default; the colour
     * button cycles custom colours, long-press returns to system.
     */
    private View buildPortraitPlayPage() {
        portraitRoot = new LinearLayout(this);
        portraitRoot.setOrientation(LinearLayout.VERTICAL);
        portraitRoot.setPadding(dp(16), dp(14), dp(16), dp(14));

        // ---- Screen ----
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER_HORIZONTAL);
        screen.setPadding(dp(16), dp(14), dp(16), dp(10));
        GradientDrawable screenBg = new GradientDrawable();
        screenBg.setColor(0xFF101114);
        screenBg.setCornerRadius(dp(18));
        screenBg.setStroke(Math.max(1, dp(1)), 0xFF3A3B3F);
        screen.setBackground(screenBg);
        screen.setElevation(dp(3));

        coverView = new CoverView(this);
        // Double-tap the cover: fullscreen cover only.
        coverView.setOnTouchListener(new View.OnTouchListener() {
            private long lastTap = 0;
            private float downX;
            private float downY;
            private long downTime;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                    downTime = ev.getEventTime();
                } else if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        && ev.getEventTime() - downTime < 350
                        && Math.abs(ev.getX() - downX) < dp(24)
                        && Math.abs(ev.getY() - downY) < dp(24)) {
                    long now = ev.getEventTime();
                    if (now - lastTap <= 350) {
                        lastTap = 0;
                        setCoverFullscreen(true);
                    } else {
                        lastTap = now;
                    }
                }
                return true;
            }
        });
        LinearLayout.LayoutParams coverLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        coverLp.setMargins(dp(10), 0, dp(10), dp(10));
        screen.addView(coverView, coverLp);

        portraitTitleText = makeLabel(getString(R.string.no_track),
                0xFFF2F2F2, 19);
        portraitTitleText.setTypeface(Typeface.DEFAULT_BOLD);
        portraitTitleText.setGravity(Gravity.CENTER);
        portraitTitleText.setMaxLines(2);
        portraitTitleText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        screen.addView(portraitTitleText, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        portraitArtistText = makeLabel("", 0xFFC9CCD2, 14);
        portraitArtistText.setGravity(Gravity.CENTER);
        portraitArtistText.setMaxLines(1);
        portraitArtistText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        screen.addView(portraitArtistText, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        portraitAlbumText = makeLabel("", COLOR_MUTED, 12);
        portraitAlbumText.setGravity(Gravity.CENTER);
        portraitAlbumText.setMaxLines(1);
        portraitAlbumText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        screen.addView(portraitAlbumText, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        // Thin seek bar with elapsed / total times.
        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        elapsedText = makeLabel("0:00", COLOR_MUTED, 12);
        elapsedText.setTypeface(Typeface.MONOSPACE);
        seekRow.addView(elapsedText);
        seekBar = makeSeekBar();
        styleThinSeekBar(seekBar);
        LinearLayout.LayoutParams seekLp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        seekLp.setMargins(dp(8), 0, dp(8), 0);
        seekRow.addView(seekBar, seekLp);
        totalText = makeLabel("0:00", COLOR_MUTED, 12);
        totalText.setTypeface(Typeface.MONOSPACE);
        seekRow.addView(totalText);
        LinearLayout.LayoutParams seekRowLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        seekRowLp.setMargins(0, dp(6), 0, 0);
        screen.addView(seekRow, seekRowLp);

        portraitRoot.addView(screen, lp(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.12f));

        // ---- Wheel area ----
        FrameLayout wheelArea = new FrameLayout(this);

        clickWheel = new ClickWheelView(this);
        clickWheel.setContentDescription(getString(R.string.wheel_label));
        clickWheel.setListener(new ClickWheelView.Listener() {
            @Override
            public void onMenu() {
                selectTab(1);
            }

            @Override
            public void onPrevious() {
                playRelative(-1, true);
            }

            @Override
            public void onNext() {
                playRelative(1, true);
            }

            @Override
            public void onPlayPause() {
                if (isPlaying && !playerPaused) {
                    onPausePressed();
                } else {
                    onPlayPressed();
                }
            }

            @Override
            public void onRotateStep(int direction) {
                // One detent = 2 volume points; a full turn spans
                // about half the range. Same value as the Effects
                // slider.
                volumePercent = Math.max(0, Math.min(100,
                        volumePercent + direction * 2));
                if (volumeBar != null) {
                    volumeBar.setProgress(volumePercent);
                }
                if (volumeIndicator != null) {
                    volumeIndicator.setText(volumePercent + "%");
                    volumeIndicator.setVisibility(View.VISIBLE);
                    volumeIndicator.bringToFront();
                    uiHandler.removeCallbacks(hideVolumeIndicator);
                    uiHandler.postDelayed(hideVolumeIndicator, 700);
                }
                saveSettings();
            }
        });
        FrameLayout.LayoutParams wheelLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        // Side margins keep a clear gap between the wheel edge
        // and the repeat / shuffle buttons flanking it (they used
        // to overlap the wheel rim).
        wheelLp.setMargins(dp(62), dp(10), dp(62), dp(10));
        wheelArea.addView(clickWheel, wheelLp);

        // Repeat (left) and shuffle (right) flanking the wheel.
        repeatButton = makeRepeatButton();
        wheelArea.addView(repeatButton, new FrameLayout.LayoutParams(
                dp(48), dp(60), Gravity.START | Gravity.CENTER_VERTICAL));
        shuffleButton = makeShuffleButton();
        wheelArea.addView(shuffleButton, new FrameLayout.LayoutParams(
                dp(48), dp(60), Gravity.END | Gravity.CENTER_VERTICAL));

        // Panel colour, lower left: a small palette icon button
        // opening the HSV picker (hue ring + saturation/value
        // triangle); the picker also offers Auto = the phone's
        // own setting.
        panelColorButton = new PanelColorButton(this);
        panelColorButton.setContentDescription(
                getString(R.string.panel_color));
        panelColorButton.setOnClickListener(v -> showPanelColorPicker());
        FrameLayout.LayoutParams colorLp = new FrameLayout.LayoutParams(
                dp(40), dp(40), Gravity.START | Gravity.BOTTOM);
        wheelArea.addView(panelColorButton, colorLp);

        // Bypass, lower right, mirroring the colour button.
        // Panel colour = effects on, wheel grey = original sound.
        portraitBypassButton = new Button(this);
        portraitBypassButton.setText("BYPASS");
        portraitBypassButton.setTextSize(8);
        portraitBypassButton.setTypeface(Typeface.DEFAULT_BOLD);
        portraitBypassButton.setAllCaps(false);
        portraitBypassButton.setPadding(0, 0, 0, 0);
        portraitBypassButton.setMinWidth(0);
        portraitBypassButton.setMinHeight(0);
        portraitBypassButton.setOnClickListener(v -> toggleBypass());
        FrameLayout.LayoutParams bypassLp = new FrameLayout.LayoutParams(
                dp(52), dp(52), Gravity.END | Gravity.BOTTOM);
        wheelArea.addView(portraitBypassButton, bypassLp);

        portraitRoot.addView(wheelArea, lp(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        applyPanelColors();
        return portraitRoot;
    }

    /**
     * HSV panel-colour picker: hue ring + saturation/value
     * triangle, dragging live-previews the panel behind the
     * dialog. OK keeps and persists the picked colour, Cancel
     * reverts to the colour from before the dialog, and Auto
     * returns to the phone's own setting (applied and saved at
     * once).
     */
    private void showPanelColorPicker() {
        final int previousCustom = panelCustomColor;
        HsvColorPickerView picker = new HsvColorPickerView(this);
        picker.setColor(panelCustomColor != 0
                ? panelCustomColor : systemPanelColor());
        picker.setContentDescription(getString(R.string.panel_color));
        picker.setListener(color -> {
            panelCustomColor = color;
            applyPanelColors();
        });
        int size = Math.min(dp(300),
                getResources().getDisplayMetrics().widthPixels - dp(64));
        FrameLayout holder = new FrameLayout(this);
        holder.setPadding(dp(16), dp(8), dp(16), 0);
        holder.addView(picker, new FrameLayout.LayoutParams(
                size, size, Gravity.CENTER));
        new AlertDialog.Builder(this)
                .setTitle(R.string.panel_color)
                .setView(holder)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    panelCustomColor = picker.getColor();
                    saveSettings();
                    applyPanelColors();
                })
                .setNegativeButton(R.string.btn_cancel, (dialog, which) -> {
                    panelCustomColor = previousCustom;
                    applyPanelColors();
                })
                .setNeutralButton(R.string.panel_color_auto,
                        (dialog, which) -> {
                            panelCustomColor = 0;
                            saveSettings();
                            applyPanelColors();
                            toast(getString(R.string.panel_color_system));
                        })
                .setOnCancelListener(dialog -> {
                    panelCustomColor = previousCustom;
                    applyPanelColors();
                })
                .show();
    }

    /**
     * HSV cassette-shell colour picker: same picker as the panel
     * colour, but it recolours the landscape cassette shell (and
     * its derived shades/borders) with live preview. OK keeps and
     * persists, Cancel reverts, Auto returns to the default dark
     * shell. Stored independently from the portrait panel colour.
     */
    private void showCassetteColorPicker() {
        final int previousCustom = cassetteCustomColor;
        HsvColorPickerView picker = new HsvColorPickerView(this);
        picker.setColor(cassetteCustomColor != 0
                ? cassetteCustomColor
                : CassetteView.DEFAULT_SHELL_COLOR);
        picker.setContentDescription(getString(R.string.cassette_color));
        picker.setListener(color -> {
            cassetteCustomColor = color;
            if (cassette != null) {
                cassette.setShellColor(color);
            }
        });
        int size = Math.min(dp(300),
                getResources().getDisplayMetrics().widthPixels - dp(64));
        FrameLayout holder = new FrameLayout(this);
        holder.setPadding(dp(16), dp(8), dp(16), 0);
        holder.addView(picker, new FrameLayout.LayoutParams(
                size, size, Gravity.CENTER));
        new AlertDialog.Builder(this)
                .setTitle(R.string.cassette_color)
                .setView(holder)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    cassetteCustomColor = picker.getColor();
                    saveSettings();
                    if (cassette != null) {
                        cassette.setShellColor(cassetteCustomColor);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, (dialog, which) -> {
                    cassetteCustomColor = previousCustom;
                    if (cassette != null) {
                        cassette.setShellColor(previousCustom);
                    }
                })
                .setNeutralButton(R.string.panel_color_auto,
                        (dialog, which) -> {
                            cassetteCustomColor = 0;
                            saveSettings();
                            if (cassette != null) {
                                cassette.setShellColor(0);
                            }
                            toast(getString(
                                    R.string.cassette_color_default));
                        })
                .setOnCancelListener(dialog -> {
                    cassetteCustomColor = previousCustom;
                    if (cassette != null) {
                        cassette.setShellColor(previousCustom);
                    }
                })
                .show();
    }

    /** Panel colour from the phone's own setting (dynamic colour
     *  on Android 12+, otherwise neutral light/dark). */
    private int systemPanelColor() {
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            return getColor(night
                    ? android.R.color.system_neutral1_900
                    : android.R.color.system_neutral1_50);
        }
        return night ? 0xFF1E1F22 : 0xFFF5F5F7;
    }

    /** Thin track + small thumb for the screen seek bar. */
    private void styleThinSeekBar(SeekBar bar) {
        GradientDrawable track = new GradientDrawable();
        track.setColor(0xFF3A3B3F);
        track.setCornerRadius(dp(2));
        track.setSize(0, Math.max(2, dp(3)));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(COLOR_ACCENT);
        fill.setCornerRadius(dp(2));
        fill.setSize(0, Math.max(2, dp(3)));
        android.graphics.drawable.ClipDrawable clip =
                new android.graphics.drawable.ClipDrawable(fill,
                        Gravity.START,
                        android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers =
                new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{track, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFFF2F2F2);
        thumb.setSize(dp(13), dp(13));
        bar.setThumb(thumb);
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
    }

    /**
     * Panel colour for the portrait play page only. By default it
     * follows the phone's own setting: system dynamic colour on
     * Android 12+, otherwise a neutral light/dark panel matching
     * the system dark-mode setting. A custom colour is used only
     * after one is picked in the HSV picker (persisted; Auto in
     * the picker returns to system). Text/icon colours derive
     * from panel luminance so every colour stays readable; the
     * screen area stays dark.
     */
    private void applyPanelColors() {
        if (portraitRoot == null) {
            return;
        }
        int panel = panelCustomColor != 0
                ? panelCustomColor : systemPanelColor();
        boolean light = luminance(panel) > 0.5f;
        panelTextColor = light ? 0xFF1B1C1E : 0xFFF2F2F2;
        panelMutedColor = light ? 0xFF5A5C62 : 0xFFB9BCC2;
        int wheel = light ? shade(panel, 0.90f) : blend(panel, 0xFFFFFFFF, 0.14f);
        panelResolvedColor = panel;
        wheelResolvedColor = wheel;
        int center = light ? blend(panel, 0xFFFFFFFF, 0.55f)
                : shade(panel, 0.82f);
        int ringStroke = light ? 0x33000000 : 0x33FFFFFF;

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{blend(panel, 0xFFFFFFFF, light ? 0.04f : 0.05f),
                        shade(panel, 0.94f)});
        portraitRoot.setBackground(bg);
        if (clickWheel != null) {
            clickWheel.setColors(wheel, center,
                    light ? 0xFF55575C : 0xFFD8DADE, ringStroke);
        }
        if (panelColorButton != null) {
            panelColorButton.setColors(panelTextColor, panel);
        }
        if (shuffleButton != null) {
            shuffleButton.setIconColor(panelTextColor);
        }
        updateTransportUi();
        updateBypassUi();
    }

    private static float luminance(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private static int shade(int color, float factor) {
        int r = Math.min(255, Math.round(((color >> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((color >> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((color & 0xFF) * factor));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int blend(int color, int other, float amount) {
        int r = Math.round(((color >> 16) & 0xFF) * (1f - amount)
                + ((other >> 16) & 0xFF) * amount);
        int g = Math.round(((color >> 8) & 0xFF) * (1f - amount)
                + ((other >> 8) & 0xFF) * amount);
        int b = Math.round((color & 0xFF) * (1f - amount)
                + (other & 0xFF) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Volume/balance sliders, shown at the bottom of the Effects page. */
    private LinearLayout buildVolumePanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(4), 0, 0);

        LinearLayout volumeRow = new LinearLayout(this);
        volumeRow.setOrientation(LinearLayout.HORIZONTAL);
        volumeRow.setGravity(Gravity.CENTER_VERTICAL);
        volumeRow.addView(makeLabel(getString(R.string.volume_label), COLOR_TEXT, 13));
        volumeBar = new SeekBar(this);
        volumeBar.setMax(100);
        volumeBar.setProgress(volumePercent);
        volumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                volumePercent = progress;
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                saveSettings();
            }
        });
        LinearLayout.LayoutParams vp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        vp.setMargins(dp(10), 0, 0, 0);
        volumeRow.addView(volumeBar, vp);
        panel.addView(volumeRow);

        LinearLayout balanceRow = new LinearLayout(this);
        balanceRow.setOrientation(LinearLayout.HORIZONTAL);
        balanceRow.setGravity(Gravity.CENTER_VERTICAL);
        balanceRow.addView(makeLabel(getString(R.string.balance_label), COLOR_TEXT, 13));
        balanceRow.addView(makeLabel(" " + getString(R.string.balance_left), COLOR_MUTED, 11));
        SeekBar balanceBar = new SeekBar(this);
        balanceBar.setMax(48); // -12..+12 dB in 0.5 steps, 24 = center
        balanceBar.setProgress(Math.round(balanceDb * 2f) + 24);
        balanceBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                balanceDb = (progress - 24) / 2f;
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                saveSettings();
            }
        });
        LinearLayout.LayoutParams bp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        bp.setMargins(dp(6), 0, dp(6), 0);
        balanceRow.addView(balanceBar, bp);
        balanceRow.addView(makeLabel(getString(R.string.balance_right), COLOR_MUTED, 11));
        panel.addView(balanceRow);
        return panel;
    }

    private View buildPlaylistPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(8), dp(12), dp(8));

        // Six buttons in two equal-width rows of three, filling the
        // width in both orientations, fixed BELOW the song list
        // (design decision: list and buttons swapped): file actions,
        // then Equalizer / Effects / Settings.
        Button addButton = makeButton(getString(R.string.playlist_add));
        addButton.setOnClickListener(v -> openFilePicker());
        Button addFolderButton = makeButton(getString(R.string.playlist_add_folder));
        addFolderButton.setOnClickListener(v -> openFolderPicker());
        Button clearButton = makeButton(getString(R.string.playlist_clear));
        clearButton.setOnClickListener(v -> {
            stopPlayback();
            playlist.clear();
            collapsedFolders.clear();
            clearSelection();
            currentIndex = -1;
            persistPlaylist();
            refreshPlaylistUi();
            updateTransportUi();
            toast(getString(R.string.msg_playlist_cleared));
        });
        LinearLayout firstRow = makeButtonRow(addButton, addFolderButton, clearButton);

        Button eqButton = makeButton(getString(R.string.tab_equalizer));
        eqButton.setOnClickListener(v -> selectTab(2));
        Button effectsButton = makeButton(getString(R.string.tab_effects));
        effectsButton.setOnClickListener(v -> selectTab(3));
        Button settingsButton = makeButton(getString(R.string.settings_title));
        settingsButton.setOnClickListener(v -> selectTab(TAB_SETTINGS));
        LinearLayout secondRow = makeButtonRow(eqButton, effectsButton, settingsButton);

        playlistEmptyText = makeLabel(getString(R.string.playlist_empty), COLOR_MUTED, 14);
        playlistEmptyText.setGravity(Gravity.CENTER);
        page.addView(playlistEmptyText, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        playlistAdapter = new ArrayAdapter<PlaylistRow>(this,
                android.R.layout.simple_list_item_1, playlistRows) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                row.setTranslationY(0f);
                row.setAlpha(1f);
                row.setElevation(0f);
                TextView text = (TextView) row.findViewById(android.R.id.text1);
                PlaylistRow item = playlistRows.get(position);
                boolean isCurrent = !item.header && item.trackIndex == currentIndex;
                boolean isSelected = isRowSelected(item);
                text.setText(item.label);
                text.setTextSize(item.header ? 15 : 15);
                text.setTypeface(null, item.header
                        ? android.graphics.Typeface.BOLD
                        : android.graphics.Typeface.NORMAL);
                // Folder header holding the current track reads teal,
                // so it stays findable while collapsed.
                text.setTextColor(isCurrent || item.containsCurrent
                        ? COLOR_ACCENT : COLOR_TEXT);
                text.setPadding(dp(12 + item.depth * 18), dp(10), dp(12), dp(10));
                boolean currentBg = isCurrent
                        || (item.header && item.containsCurrent
                                && collapsedFolders.contains(item.collapseKey));
                if (isSelected) {
                    // Selection: blue-grey fill + accent outline,
                    // distinct from the teal current-track fill.
                    GradientDrawable sel = new GradientDrawable();
                    sel.setColor(currentBg ? COLOR_BUTTON_LIT : 0xFF2E3A4A);
                    sel.setStroke(Math.max(1, dp(1)), COLOR_ACCENT);
                    row.setBackground(sel);
                } else {
                    row.setBackgroundColor(currentBg ? COLOR_BUTTON_LIT : COLOR_BG);
                }
                if (dragArmed && position == dragRowPos) {
                    GradientDrawable dragBg = new GradientDrawable();
                    dragBg.setColor(0xFF2E4A44);
                    dragBg.setStroke(Math.max(1, dp(2)), COLOR_ACCENT);
                    row.setBackground(dragBg);
                    row.setElevation(dp(8));
                }
                return row;
            }
        };
        playlistView = new ListView(this);
        playlistView.setAdapter(playlistAdapter);
        playlistView.setDividerHeight(Math.max(1, dp(1)));
        playlistView.setOnItemClickListener((parent, view, position, id) -> {
            PlaylistRow item = playlistRows.get(position);
            if (item.header) {
                // Single tap: select the folder (import landing
                // follows it) and toggle collapse. Tapping the
                // already-selected folder again deselects it, so
                // the next import lands at the outermost level
                // beside it instead of inside it.
                boolean wasSelected = isRowSelected(item);
                if (wasSelected) {
                    clearSelection();
                } else {
                    selectFolderRow(item);
                }
                if (!collapsedFolders.remove(item.collapseKey)) {
                    collapsedFolders.add(item.collapseKey);
                }
                refreshPlaylistUi();
            } else {
                // Single tap only selects (scrolling never plays);
                // a second tap on the same track within ~350 ms
                // plays it with the 1 s crossfade. A slower re-tap
                // on the already-selected track deselects it.
                boolean wasSelected = isRowSelected(item);
                long now = System.currentTimeMillis();
                boolean doubleTap = item.trackIndex == lastTapTrackIndex
                        && now - lastTapTrackTime <= 350;
                if (doubleTap) {
                    selectTrackRow(item.trackIndex);
                    lastTapTrackIndex = -1;
                    requestManualPlay(item.trackIndex);
                } else if (wasSelected
                        && item.trackIndex != lastTapTrackIndex) {
                    clearSelection();
                    lastTapTrackIndex = -1;
                } else if (wasSelected) {
                    // Selected by the tap just before this one but
                    // too slow to count as a double-tap: deselect.
                    clearSelection();
                    lastTapTrackIndex = -1;
                } else {
                    selectTrackRow(item.trackIndex);
                    lastTapTrackIndex = item.trackIndex;
                    lastTapTrackTime = now;
                }
                updateImportLandingHint();
                if (playlistAdapter != null) {
                    playlistAdapter.notifyDataSetChanged();
                }
            }
        });
        // Tapping the empty area below the last row deselects, so
        // imports land at the outermost level again. Long-press is
        // handled here too: a track long-press arms drag-reorder
        // (move to drag, release without moving = delete confirm,
        // the old behaviour); a folder header long-press keeps the
        // delete-folder confirmation.
        playlistView.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private long downTime;
            private int downPos;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        downX = ev.getX();
                        downY = ev.getY();
                        downTime = ev.getEventTime();
                        downPos = playlistView.pointToPosition(
                                (int) ev.getX(), (int) ev.getY());
                        dragDownY = ev.getY();
                        if (pendingLongPress != null) {
                            uiHandler.removeCallbacks(pendingLongPress);
                        }
                        final int pos = downPos;
                        pendingLongPress = () -> onPlaylistLongPress(pos);
                        uiHandler.postDelayed(pendingLongPress,
                                ViewConfiguration.getLongPressTimeout());
                        return false;
                    }
                    case MotionEvent.ACTION_MOVE: {
                        if (dragArmed) {
                            float dy = ev.getY() - dragDownY;
                            if (!dragMoved && Math.abs(dy) > dp(8)) {
                                dragMoved = true;
                            }
                            if (dragMoved) {
                                updateDragVisual(dy);
                            }
                            return true;
                        }
                        if (dragConsumeUp) {
                            return true;
                        }
                        // Finger travelling = scrolling, not a
                        // long-press: cancel the pending one.
                        if (Math.abs(ev.getY() - downY) > dp(12)
                                || Math.abs(ev.getX() - downX) > dp(12)) {
                            if (pendingLongPress != null) {
                                uiHandler.removeCallbacks(pendingLongPress);
                                pendingLongPress = null;
                            }
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (pendingLongPress != null) {
                            uiHandler.removeCallbacks(pendingLongPress);
                            pendingLongPress = null;
                        }
                        if (dragArmed) {
                            finishDrag(ev.getActionMasked()
                                    == MotionEvent.ACTION_UP);
                            return true; // no item click after drag
                        }
                        if (dragConsumeUp) {
                            dragConsumeUp = false;
                            return true;
                        }
                        if (ev.getActionMasked() == MotionEvent.ACTION_UP
                                && ev.getEventTime() - downTime < 350
                                && Math.abs(ev.getX() - downX) < dp(24)
                                && Math.abs(ev.getY() - downY) < dp(24)
                                && playlistView.pointToPosition(
                                        (int) ev.getX(), (int) ev.getY())
                                        == AdapterView.INVALID_POSITION) {
                            clearSelection();
                            lastTapTrackIndex = -1;
                            updateImportLandingHint();
                            if (playlistAdapter != null) {
                                playlistAdapter.notifyDataSetChanged();
                            }
                        }
                        return false;
                    }
                    default:
                        return false;
                }
            }
        });
        page.addView(playlistView, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // Import landing hint, right above the import buttons:
        // where the next import will land, following the current
        // selection (updated on every selection change).
        importLandingHint = makeLabel("", COLOR_MUTED, 12);
        LinearLayout.LayoutParams hintLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        hintLp.setMargins(dp(2), dp(8), dp(2), 0);
        page.addView(importLandingHint, hintLp);
        updateImportLandingHint();

        // Buttons fixed under the scrolling list.
        LinearLayout.LayoutParams firstRowLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        firstRowLp.setMargins(0, dp(6), 0, 0);
        page.addView(firstRow, firstRowLp);
        LinearLayout.LayoutParams secondRowLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        secondRowLp.setMargins(0, dp(8), 0, 0);
        page.addView(secondRow, secondRowLp);
        return page;
    }

    /** Visible back button for EQ/Effects/Settings: returns to the
     *  Play/Playlist page the page was entered from (eqFxOriginTab),
     *  same as system back. */
    private Button makeBackButton() {
        Button backButton = makeButton("\u2190 "
                + getString(R.string.btn_back));
        backButton.setGravity(Gravity.CENTER_VERTICAL);
        backButton.setOnClickListener(v -> selectTab(eqFxOriginTab));
        return backButton;
    }

    private View buildEqPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(makeBackButton());
        TextView eqTitle = makeLabel(getString(R.string.eq_title), COLOR_TEXT, 15);
        LinearLayout.LayoutParams eqTitleLp = lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        eqTitleLp.setMargins(dp(10), 0, 0, 0);
        header.addView(eqTitle, eqTitleLp);
        View spacer = new View(this);
        header.addView(spacer, lp(0, 1, 1));
        Button resetButton = makeButton(getString(R.string.eq_reset));
        resetButton.setOnClickListener(v -> {
            for (int i = 0; i < eq.length; i++) {
                eq[i] = 0f;
                DspEngine.nativeSetEqBand(i, 0f);
            }
            refreshEqUi();
            saveSettings();
        });
        header.addView(resetButton);
        page.addView(header);

        LinearLayout bands = new LinearLayout(this);
        bands.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < DspEngine.NUM_EQ_BANDS; i++) {
            final int band = i;
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);

            eqValueTexts[i] = makeLabel(formatDb(eq[i]), COLOR_MUTED, 11);
            eqValueTexts[i].setGravity(Gravity.CENTER);
            column.addView(eqValueTexts[i]);

            eqBars[i] = new VerticalSeekBar(this);
            eqBars[i].setValueDb(eq[i]);
            eqBars[i].setOnValueChangeListener((bar, valueDb, fromUser) -> {
                eq[band] = valueDb;
                eqValueTexts[band].setText(formatDb(valueDb));
                DspEngine.nativeSetEqBand(band, valueDb);
                if (fromUser) {
                    saveSettings();
                }
            });
            column.addView(eqBars[i], lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

            float freq = DspEngine.nativeEqBandFrequency(i);
            TextView freqLabel = makeLabel(formatFreq(freq), COLOR_MUTED, 11);
            freqLabel.setGravity(Gravity.CENTER);
            column.addView(freqLabel);

            bands.addView(column, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        page.addView(bands, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return page;
    }

    private View buildEffectsPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(8), dp(16), dp(8));

        LinearLayout fxHeader = new LinearLayout(this);
        fxHeader.setOrientation(LinearLayout.HORIZONTAL);
        fxHeader.setGravity(Gravity.CENTER_VERTICAL);
        fxHeader.addView(makeBackButton());
        TextView fxTitle = makeLabel(getString(R.string.effects_title), COLOR_TEXT, 15);
        LinearLayout.LayoutParams fxTitleLp = lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        fxTitleLp.setMargins(dp(10), 0, 0, 0);
        fxHeader.addView(fxTitle, fxTitleLp);
        page.addView(fxHeader);

        int[] effectLabels = {R.string.effect_fidelity, R.string.effect_ambience,
                R.string.effect_surround, R.string.effect_dynamic_boost, R.string.effect_bass};
        for (int i = 0; i < DspEngine.NUM_EFFECTS; i++) {
            final int effect = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = makeLabel(getString(effectLabels[i]), COLOR_TEXT, 13);
            row.addView(name, lp(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            effectBars[i] = new SeekBar(this);
            effectBars[i].setMax(100); // 0..10 in 0.1 steps
            effectBars[i].setProgress(Math.round(effects[i] * 10f));
            effectBars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (updatingSliders) {
                        return;
                    }
                    effects[effect] = progress / 10f;
                    effectValueTexts[effect].setText(
                            String.format(Locale.US, "%.1f", effects[effect]));
                    DspEngine.nativeSetEffect(effect, effects[effect]);
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                    saveSettings();
                }
            });
            row.addView(effectBars[i], lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            effectValueTexts[i] = makeLabel(
                    String.format(Locale.US, "%.1f", effects[i]), COLOR_MUTED, 13);
            effectValueTexts[i].setTypeface(Typeface.MONOSPACE);
            row.addView(effectValueTexts[i], lp(dp(36), ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            page.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }

        // Presets
        page.addView(makeLabel(getString(R.string.presets_title), COLOR_TEXT, 14));
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] presetLabels = {R.string.preset_flat, R.string.preset_music,
                R.string.preset_movies, R.string.preset_voice, R.string.preset_bass,
                R.string.preset_custom};
        for (int i = 0; i < presetLabels.length; i++) {
            final int preset = i;
            Button b = makeButton(getString(presetLabels[i]));
            b.setOnClickListener(v -> applyPreset(preset));
            LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            p.setMargins(dp(3), dp(4), dp(3), dp(4));
            presetRow.addView(b, p);
        }
        page.addView(presetRow);

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        Button saveCustom = makeButton(getString(R.string.preset_save_custom));
        saveCustom.setOnClickListener(v -> {
            saveCustomPreset();
            toast(getString(R.string.preset_saved));
        });
        bottomRow.addView(saveCustom, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bypassButton = makeButton("");
        bypassButton.setOnClickListener(v -> toggleBypass());
        LinearLayout.LayoutParams bp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        bp.setMargins(dp(8), 0, 0, 0);
        bottomRow.addView(bypassButton, bp);
        page.addView(bottomRow);

        // Volume / balance sliders.
        page.addView(buildVolumePanel(), lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        TextView about = makeLabel(getString(R.string.about_engine), COLOR_MUTED, 11);
        page.addView(about);
        updateBypassUi();
        return page;
    }

    private void showLanguageDialog() {
        String[] items = new String[LANGUAGE_TAGS.length];
        items[0] = "\uD83C\uDF10 " + getString(R.string.language_auto);
        for (int i = 1; i < LANGUAGE_TAGS.length; i++) {
            items[i] = LANGUAGE_LABELS[i];
        }
        String current = prefs.getString("language", "auto");
        int checked = 0;
        for (int i = 0; i < LANGUAGE_TAGS.length; i++) {
            if (LANGUAGE_TAGS[i].equals(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.language_title)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    prefs.edit()
                            .putString("language", LANGUAGE_TAGS[which])
                            .putBoolean("return_to_settings", true)
                            .apply();
                    dialog.dismiss();
                    recreate();
                })
                .show();
    }


    // ------------------------------------------------------------------
    // Settings page: Language / Online update / User guide
    // ------------------------------------------------------------------

    private String currentLanguageLabel() {
        String current = prefs.getString("language", "auto");
        for (int i = 1; i < LANGUAGE_TAGS.length; i++) {
            if (LANGUAGE_TAGS[i].equals(current)) {
                return LANGUAGE_LABELS[i];
            }
        }
        return "\uD83C\uDF10 " + getString(R.string.language_auto);
    }

    private String currentVersionName() {
        try {
            String v = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) {
                return v;
            }
        } catch (Exception ignored) {
        }
        return "1.1.12";
    }

    private View settingsDivider() {
        View v = new View(this);
        v.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams lp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)), 0);
        lp.setMargins(0, dp(14), 0, dp(14));
        v.setLayoutParams(lp);
        return v;
    }

    private View buildSettingsPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(16));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // Visible back button (both orientations), shared logic.
        Button backButton = makeBackButton();
        page.addView(backButton, lp(dp(120),
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        TextView title = makeLabel(getString(R.string.settings_title),
                COLOR_TEXT, 18);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        titleLp.setMargins(0, dp(12), 0, 0);
        page.addView(title, titleLp);

        // Language (moved here from the playlist page button).
        TextView langLabel = makeLabel(getString(R.string.language_title),
                COLOR_TEXT, 15);
        LinearLayout.LayoutParams langLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        langLp.setMargins(0, dp(16), 0, dp(6));
        page.addView(langLabel, langLp);
        Button languageButton = makeButton(currentLanguageLabel());
        languageButton.setGravity(Gravity.CENTER_VERTICAL);
        languageButton.setOnClickListener(v -> showLanguageDialog());
        page.addView(languageButton, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        page.addView(settingsDivider());

        // Online update: manual by default, auto-check opt-in.
        TextView updateLabel = makeLabel(getString(R.string.update_title),
                COLOR_TEXT, 15);
        page.addView(updateLabel);
        TextView versionText = makeLabel(getString(
                R.string.update_current_version, currentVersionName()),
                COLOR_MUTED, 13);
        LinearLayout.LayoutParams verLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        verLp.setMargins(0, dp(4), 0, dp(8));
        page.addView(versionText, verLp);

        updateModeManualButton = makeButton(
                getString(R.string.update_mode_manual));
        updateModeManualButton.setOnClickListener(v -> {
            prefs.edit().putBoolean("update_auto_check", false).apply();
            refreshUpdateModeUi();
        });
        updateModeAutoButton = makeButton(
                getString(R.string.update_mode_auto));
        updateModeAutoButton.setOnClickListener(v -> {
            prefs.edit().putBoolean("update_auto_check", true).apply();
            refreshUpdateModeUi();
        });
        page.addView(makeButtonRow(updateModeManualButton,
                updateModeAutoButton));

        updateModeHintText = makeLabel("", COLOR_MUTED, 12);
        LinearLayout.LayoutParams hintLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        hintLp.setMargins(0, dp(6), 0, dp(10));
        page.addView(updateModeHintText, hintLp);

        Button checkButton = makeButton(getString(R.string.update_check));
        checkButton.setOnClickListener(v -> checkForUpdates(true));
        page.addView(checkButton, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        updateStatusText = makeLabel("", COLOR_MUTED, 13);
        LinearLayout.LayoutParams statusLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        statusLp.setMargins(0, dp(8), 0, 0);
        page.addView(updateStatusText, statusLp);

        page.addView(settingsDivider());

        // User guide (full text in all 8 languages, scrollable).
        Button guideButton = makeButton(getString(R.string.guide_title));
        guideButton.setOnClickListener(v -> showUserGuide());
        page.addView(guideButton, lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        // Support / donation link (opens Ko-fi in the browser).
        Button supportButton = makeButton(getString(R.string.support_kofi));
        supportButton.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://ko-fi.com/shuhtaiwan")));
            } catch (Exception ignored) {
                // No browser available; nothing else to do.
            }
        });
        LinearLayout.LayoutParams supportLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        supportLp.setMargins(0, dp(12), 0, 0);
        page.addView(supportButton, supportLp);

        // GitHub project page link (opens in the browser).
        Button githubButton = makeButton(getString(R.string.github_project));
        githubButton.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/Shuh-Taiwan/DfxWheel")));
            } catch (Exception ignored) {
                // No browser available; nothing else to do.
            }
        });
        LinearLayout.LayoutParams githubLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        githubLp.setMargins(0, dp(12), 0, 0);
        page.addView(githubButton, githubLp);

        TextView about = makeLabel(getString(R.string.about_engine),
                COLOR_MUTED, 11);
        LinearLayout.LayoutParams aboutLp = lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        aboutLp.setMargins(0, dp(16), 0, 0);
        page.addView(about, aboutLp);

        refreshUpdateModeUi();
        return scroll;
    }

    private void refreshUpdateModeUi() {
        boolean auto = prefs.getBoolean("update_auto_check", false);
        if (updateModeManualButton != null) {
            updateModeManualButton.setBackground(buttonBg(!auto));
            updateModeManualButton.setTextColor(
                    !auto ? COLOR_ACCENT : COLOR_TEXT);
        }
        if (updateModeAutoButton != null) {
            updateModeAutoButton.setBackground(buttonBg(auto));
            updateModeAutoButton.setTextColor(
                    auto ? COLOR_ACCENT : COLOR_TEXT);
        }
        if (updateModeHintText != null) {
            updateModeHintText.setText(getString(auto
                    ? R.string.update_mode_auto_hint
                    : R.string.update_mode_manual_hint));
        }
    }

    private void showUserGuide() {
        ScrollView scroll = new ScrollView(this);
        TextView text = new TextView(this);
        text.setText(getString(R.string.guide_text));
        text.setTextColor(COLOR_TEXT);
        text.setTextSize(14);
        text.setLineSpacing(0f, 1.35f);
        text.setPadding(dp(20), dp(12), dp(20), dp(12));
        scroll.addView(text);
        new AlertDialog.Builder(this)
                .setTitle(R.string.guide_title)
                .setView(scroll)
                .setPositiveButton(R.string.btn_ok, null)
                .show();
    }

    private void setUpdateStatus(String message) {
        if (updateStatusText != null) {
            updateStatusText.setText(message);
        }
    }

    /**
     * Checks GitHub Releases (Shuh-Taiwan/DfxWheel) for a newer
     * version. Manual checks report every outcome; the opt-in
     * launch auto-check stays silent unless a newer version exists,
     * and never downloads or installs by itself. While the repo is
     * private or has no public release the API answers 404, which
     * is reported as "no public release yet", not a crash.
     */
    private void checkForUpdates(boolean manual) {
        if (updateBusy) {
            return;
        }
        updateBusy = true;
        if (manual) {
            setUpdateStatus(getString(R.string.update_checking));
        }
        final String current = currentVersionName();
        new Thread(() -> {
            String status = null;
            String latest = null;
            String apkUrl = null;
            long apkSize = -1;
            boolean noRelease = false;
            boolean failed = false;
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.github.com/repos/"
                        + "Shuh-Taiwan/DfxWheel/releases/latest");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("Accept",
                        "application/vnd.github+json");
                conn.setRequestProperty("User-Agent",
                        "DfxWheel/" + current);
                int code = conn.getResponseCode();
                if (code == 404) {
                    noRelease = true;
                } else if (code != 200) {
                    failed = true;
                } else {
                    StringBuilder body = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(),
                                    "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            body.append(line);
                        }
                    }
                    JSONObject release = new JSONObject(body.toString());
                    latest = UpdateLogic.normalize(
                            release.optString("tag_name", ""));
                    JSONArray assets = release.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset == null) {
                                continue;
                            }
                            String name = asset.optString("name", "");
                            if (name.toLowerCase(Locale.US)
                                    .endsWith(".apk")) {
                                apkUrl = asset.optString(
                                        "browser_download_url", null);
                                apkSize = asset.optLong("size", -1);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                failed = true;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
            final String fLatest = latest;
            final String fApkUrl = apkUrl;
            final long fApkSize = apkSize;
            final boolean fNoRelease = noRelease;
            final boolean fFailed = failed;
            uiHandler.post(() -> {
                updateBusy = false;
                if (isFinishing()) {
                    return;
                }
                if (fNoRelease) {
                    if (manual) {
                        setUpdateStatus(getString(
                                R.string.update_no_release));
                    }
                    return;
                }
                if (fFailed || fLatest == null || fLatest.isEmpty()) {
                    if (manual) {
                        setUpdateStatus(getString(
                                R.string.update_check_failed));
                    }
                    return;
                }
                if (!UpdateLogic.isNewer(current, fLatest)) {
                    if (manual) {
                        setUpdateStatus(getString(
                                R.string.update_up_to_date, current));
                    }
                    return;
                }
                if (fApkUrl == null || fApkUrl.isEmpty()) {
                    setUpdateStatus(getString(R.string.update_no_apk));
                    return;
                }
                setUpdateStatus(getString(
                        R.string.update_new_version_title)
                        + ": " + fLatest);
                new AlertDialog.Builder(this)
                        .setTitle(R.string.update_new_version_title)
                        .setMessage(getString(
                                R.string.update_new_version_message,
                                current, fLatest))
                        .setPositiveButton(R.string.update_download,
                                (dialog, which) -> downloadUpdate(
                                        fLatest, fApkUrl, fApkSize))
                        .setNegativeButton(R.string.update_later, null)
                        .show();
            });
        }, "dfx-update-check").start();
    }

    private void downloadUpdate(String version, String apkUrl,
                                long expectedSize) {
        if (updateBusy) {
            return;
        }
        updateBusy = true;
        updateDownloadCancelled = false;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        box.addView(bar, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        TextView percent = makeLabel("0%", COLOR_MUTED, 13);
        percent.setGravity(Gravity.CENTER);
        box.addView(percent);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.update_downloading)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(R.string.btn_cancel, (d, which) -> {
                    updateDownloadCancelled = true;
                })
                .create();
        dialog.show();

        new Thread(() -> {
            File apkFile = null;
            boolean ok = false;
            HttpURLConnection conn = null;
            try {
                File dir = new File(getCacheDir(), "updates");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                apkFile = new File(dir, "DfxWheel-" + version + ".apk");
                File tmp = new File(dir, apkFile.getName() + ".tmp");
                String url = apkUrl;
                for (int hop = 0; hop < 6; hop++) {
                    conn = (HttpURLConnection) new URL(url)
                            .openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(false);
                    conn.setRequestProperty("User-Agent",
                            "DfxWheel/" + currentVersionName());
                    int code = conn.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String location = conn.getHeaderField("Location");
                        conn.disconnect();
                        conn = null;
                        if (location == null) {
                            break;
                        }
                        url = location;
                        continue;
                    }
                    if (code != 200) {
                        break;
                    }
                    long total = conn.getContentLengthLong();
                    if (total <= 0) {
                        total = expectedSize;
                    }
                    long done = 0;
                    int lastPercent = -1;
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream out =
                                 new FileOutputStream(tmp)) {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = in.read(buffer)) > 0) {
                            if (updateDownloadCancelled) {
                                break;
                            }
                            out.write(buffer, 0, read);
                            done += read;
                            if (total > 0) {
                                int pct = (int) Math.min(100,
                                        done * 100 / total);
                                if (pct != lastPercent) {
                                    lastPercent = pct;
                                    uiHandler.post(() -> {
                                        bar.setProgress(pct);
                                        percent.setText(pct + "%");
                                    });
                                }
                            }
                        }
                    }
                    if (!updateDownloadCancelled && done > 0
                            && (total <= 0 || done >= total)) {
                        if (apkFile.exists()) {
                            apkFile.delete();
                        }
                        ok = tmp.renameTo(apkFile);
                    } else {
                        tmp.delete();
                    }
                    break;
                }
            } catch (Exception e) {
                ok = false;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
            final boolean fOk = ok;
            final File fApk = apkFile;
            uiHandler.post(() -> {
                updateBusy = false;
                dialog.dismiss();
                if (isFinishing()) {
                    return;
                }
                if (updateDownloadCancelled) {
                    setUpdateStatus("");
                    return;
                }
                if (!fOk || fApk == null || !fApk.isFile()) {
                    setUpdateStatus(getString(
                            R.string.update_download_failed));
                    return;
                }
                installUpdate(fApk);
            });
        }, "dfx-update-download").start();
    }

    private void installUpdate(File apk) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            pendingInstallApk = apk;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.update_install_permission_title)
                    .setMessage(R.string.update_install_permission_message)
                    .setPositiveButton(R.string.update_open_settings,
                            (dialog, which) -> {
                                try {
                                    Intent intent = new Intent(
                                            android.provider.Settings
                                                    .ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:"
                                                    + getPackageName()));
                                    startActivity(intent);
                                } catch (Exception e) {
                                    setUpdateStatus(getString(
                                            R.string.update_download_failed));
                                }
                            })
                    .setNegativeButton(R.string.update_later,
                            (dialog, which) -> pendingInstallApk = null)
                    .show();
            return;
        }
        launchInstall(apk);
    }

    private void launchInstall(File apk) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.uriFor(apk),
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            setUpdateStatus(getString(R.string.update_download_failed));
        }
    }

    // ------------------------------------------------------------------
    // Playlist management (SAF + persistable URI permissions)
    // ------------------------------------------------------------------

    private void openFilePicker() {
        capturePlacement();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_OPEN_AUDIO);
    }

    /**
     * Folder import asks for the music permission only the very
     * first time (design decision); afterwards the in-app MediaStore
     * folder browser imports directly with no system dialog.
     * Denied -> fall back to the SAF tree picker.
     */
    private void openFolderPicker() {
        capturePlacement();
        String permission = android.os.Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(permission)
                == PackageManager.PERMISSION_GRANTED) {
            showMediaFolderBrowser();
        } else {
            requestPermissions(new String[]{permission},
                    REQUEST_MEDIA_PERMISSION);
        }
    }

    private void openFolderPickerSaf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_OPEN_TREE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_MEDIA_PERMISSION) {
            return;
        }
        if (grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showMediaFolderBrowser();
        } else {
            openFolderPickerSaf();
        }
    }

    private static final Set<String> AUDIO_EXTENSIONS = new HashSet<>();
    static {
        Collections.addAll(AUDIO_EXTENSIONS,
                "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "oga",
                "wma", "aiff", "aif", "amr", "3gp", "mp4", "mkv");
    }

    private static boolean isAudioFile(String name, String mime) {
        if (mime != null && mime.startsWith("audio/")) {
            return true;
        }
        if (name == null) {
            return false;
        }
        int dot = name.lastIndexOf('.');
        return dot >= 0 && AUDIO_EXTENSIONS.contains(
                name.substring(dot + 1).toLowerCase(Locale.US));
    }

    // ------------------------------------------------------------------
    // MediaStore folder browser (after the one-time permission)
    // ------------------------------------------------------------------

    /** One MediaStore audio row: uri, name, full dir (volume/path). */
    private static class MediaEntry {
        final String uri;
        final String name;
        final String dir; // "volume/Music/melody" (no trailing slash)

        MediaEntry(String uri, String name, String dir) {
            this.uri = uri;
            this.name = name;
            this.dir = dir;
        }
    }

    private void showMediaFolderBrowser() {
        Thread thread = new Thread(() -> {
            List<MediaEntry> entries = queryMediaStoreAudio();
            uiHandler.post(() -> {
                if (entries.isEmpty()) {
                    toast(getString(R.string.msg_no_audio_in_folder));
                    return;
                }
                // Reopen one level ABOVE where the browser last
                // stopped (design decision), so sibling folders are
                // visible right away instead of having to go back
                // up first; the root stays the root, and a vanished
                // directory falls back to its nearest existing
                // ancestor.
                String last = prefs.getString("browser_dir", "");
                String start = ImportPlacementLogic.parentOf(
                        last == null ? "" : last);
                showMediaFolderBrowser(entries,
                        nearestExistingDir(entries, start));
            });
        }, "dfxplay-mediastore-scan");
        thread.setDaemon(true);
        thread.start();
    }

    /** dir itself if it still holds audio, else walk up to root. */
    private static String nearestExistingDir(List<MediaEntry> entries,
                                             String dir) {
        String current = dir;
        while (!current.isEmpty()) {
            String prefix = current + "/";
            for (MediaEntry entry : entries) {
                if (entry.dir.equals(current)
                        || entry.dir.startsWith(prefix)) {
                    return current;
                }
            }
            current = ImportPlacementLogic.parentOf(current);
        }
        return "";
    }

    private List<MediaEntry> queryMediaStoreAudio() {
        List<MediaEntry> entries = new ArrayList<>();
        boolean modern = android.os.Build.VERSION.SDK_INT >= 29;
        String[] projection = modern
                ? new String[]{MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        MediaStore.Audio.Media.VOLUME_NAME}
                : new String[]{MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.DATA};
        try (Cursor cursor = getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection,
                null, null, null)) {
            if (cursor == null) {
                return entries;
            }
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                String name = cursor.getString(1);
                if (name == null || name.isEmpty()) {
                    continue;
                }
                String dir;
                if (modern) {
                    String rel = cursor.getString(2);
                    String volume = cursor.getString(3);
                    if (volume == null || volume.isEmpty()) {
                        volume = MediaStore.VOLUME_EXTERNAL_PRIMARY;
                    }
                    rel = rel == null ? "" : rel.replaceAll("/+$", "");
                    dir = rel.isEmpty() ? volume : volume + "/" + rel;
                } else {
                    String data = cursor.getString(2);
                    if (data == null) {
                        continue;
                    }
                    int slash = data.lastIndexOf('/');
                    dir = slash > 0 ? data.substring(0, slash) : "";
                }
                Uri uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                entries.add(new MediaEntry(uri.toString(), name, dir));
            }
        } catch (Exception ignored) {
        }
        return entries;
    }

    /**
     * Folder browser dialog over the MediaStore tree: tap a folder
     * to enter it, counts are recursive, "Import this folder"
     * takes every track under the current folder. Landing follows
     * the selection captured when the import flow started.
     */
    private void showMediaFolderBrowser(List<MediaEntry> entries,
                                        String currentDir) {
        // Remember where the browser is, across imports and
        // restarts, so the next open lands back here.
        prefs.edit().putString("browser_dir", currentDir).apply();
        // Immediate child folders of currentDir with recursive counts.
        List<String> childNames = new ArrayList<>();
        List<Integer> childCounts = new ArrayList<>();
        String prefix = currentDir.isEmpty() ? "" : currentDir + "/";
        int hereCount = 0;
        for (MediaEntry entry : entries) {
            if (currentDir.isEmpty() || entry.dir.equals(currentDir)
                    || entry.dir.startsWith(prefix)) {
                hereCount++;
            }
            String rest = null;
            if (currentDir.isEmpty()) {
                rest = entry.dir;
            } else if (entry.dir.startsWith(prefix)) {
                rest = entry.dir.substring(prefix.length());
            }
            if (rest == null || rest.isEmpty()) {
                continue;
            }
            int slash = rest.indexOf('/');
            String child = slash < 0 ? rest : rest.substring(0, slash);
            int at = childNames.indexOf(child);
            if (at < 0) {
                childNames.add(child);
                childCounts.add(1);
            } else {
                childCounts.set(at, childCounts.get(at) + 1);
            }
        }
        // Sort children by name, counts travelling along.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < childNames.size(); i++) {
            order.add(i);
        }
        Collections.sort(order, (a, b) -> childNames.get(a)
                .toLowerCase(Locale.US)
                .compareTo(childNames.get(b).toLowerCase(Locale.US)));
        String[] labels = new String[childNames.size()];
        final String[] childDirs = new String[childNames.size()];
        for (int i = 0; i < order.size(); i++) {
            int at = order.get(i);
            labels[i] = "\uD83D\uDCC1 " + childNames.get(at)
                    + " (" + childCounts.get(at) + ")";
            childDirs[i] = prefix + childNames.get(at);
        }
        String title = currentDir.isEmpty()
                ? getString(R.string.folder_browser_title)
                : currentDir.substring(currentDir.lastIndexOf('/') + 1)
                        + " (" + hereCount + ")";
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (dialog, which) ->
                        showMediaFolderBrowser(entries, childDirs[which]))
                .setPositiveButton(R.string.folder_browser_import,
                        (dialog, which) -> importMediaFolder(entries, currentDir))
                .setNegativeButton(R.string.btn_cancel, null);
        if (!currentDir.isEmpty()) {
            builder.setNeutralButton(R.string.folder_browser_up,
                    (dialog, which) -> showMediaFolderBrowser(entries,
                            ImportPlacementLogic.parentOf(currentDir)));
        }
        builder.show();
    }

    private void importMediaFolder(List<MediaEntry> entries, String dir) {
        List<String[]> found = new ArrayList<>(); // {path, uri, name}
        String prefix = dir.isEmpty() ? "" : dir + "/";
        for (MediaEntry entry : entries) {
            if (!dir.isEmpty() && !entry.dir.equals(dir)
                    && !entry.dir.startsWith(prefix)) {
                continue;
            }
            String sub = dir.isEmpty() ? entry.dir
                    : entry.dir.equals(dir) ? ""
                    : entry.dir.substring(prefix.length());
            String path = sub.isEmpty() ? entry.name
                    : sub + "/" + entry.name;
            found.add(new String[]{path, entry.uri, entry.name});
        }
        if (found.isEmpty()) {
            toast(getString(R.string.msg_no_audio_in_folder));
            return;
        }
        Collections.sort(found, (a, b) ->
                a[0].toLowerCase(Locale.US).compareTo(b[0].toLowerCase(Locale.US)));
        String folderName = dir.isEmpty()
                ? getString(R.string.folder_browser_root)
                : dir.substring(dir.lastIndexOf('/') + 1);
        addImportedTracks(found, folderName, "mediastore://" + dir);
    }

    /**
     * Recursively scans a SAF tree (fallback when the music
     * permission was denied) and appends all audio files, sorted
     * by path. The persistable tree permission covers the child
     * document URIs stored in the playlist.
     */
    private void importFolder(Uri treeUri) {
        try {
            getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
        }
        Thread thread = new Thread(() -> {
            List<String[]> found = new ArrayList<>(); // {path, uri, name}
            String rootName = "";
            try {
                String rootId = DocumentsContract.getTreeDocumentId(treeUri);
                rootName = queryTreeRootName(treeUri, rootId);
                scanTree(treeUri, rootId, "", found);
            } catch (Exception ignored) {
            }
            final String groupName = rootName;
            Collections.sort(found, (a, b) ->
                    a[0].toLowerCase(Locale.US).compareTo(b[0].toLowerCase(Locale.US)));
            uiHandler.post(() -> {
                if (found.isEmpty()) {
                    toast(getString(R.string.msg_no_audio_in_folder));
                    return;
                }
                addImportedTracks(found, groupName, treeUri.toString());
            });
        }, "dfxplay-folder-scan");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Adds a scanned folder at the landing decided by the
     * selection captured when the import flow started (no dialog,
     * no path guessing): outermost -> its own group; inside a
     * group -> nested under the landing parent with its internal
     * subfolder structure preserved. Same file at the same
     * landing (same group, same document or same relative path)
     * is not added twice.
     */
    private void addImportedTracks(List<String[]> found, String folderName,
                                   String newGroupId) {
        ImportPlacementLogic.Placement placement = pendingPlacement != null
                ? pendingPlacement
                : new ImportPlacementLogic.Placement("", "");
        if (folderName == null || folderName.isEmpty()) {
            folderName = "Folder";
        }
        boolean nested = !placement.groupId.isEmpty();
        String groupId = nested ? placement.groupId : newGroupId;
        String groupName = nested ? pendingPlacementGroupName : folderName;
        String relPrefix = nested
                ? (placement.parentPath.isEmpty() ? folderName
                        : placement.parentPath + "/" + folderName)
                : "";
        Set<String> existingKeys = new HashSet<>();
        Set<String> existingRels = new HashSet<>();
        for (Track track : playlist) {
            if (groupId.equals(track.groupId)) {
                existingKeys.add(documentKey(track.uri));
                existingRels.add(track.relPath);
            }
        }
        int firstAdded = playlist.size();
        int added = 0;
        for (String[] item : found) {
            String rel = relPrefix.isEmpty() ? item[0]
                    : relPrefix + "/" + item[0];
            if (existingRels.contains(rel)
                    || !existingKeys.add(documentKey(Uri.parse(item[1])))) {
                continue; // same file at the same landing
            }
            existingRels.add(rel);
            playlist.add(new Track(Uri.parse(item[1]), item[2],
                    groupId, groupName, rel));
            added++;
        }
        persistPlaylist();
        refreshPlaylistUi();
        toast(getString(R.string.msg_added_tracks, added));
        if (currentIndex < 0 && added > 0) {
            currentIndex = firstAdded;
            updateTransportUi();
        }
    }

    private static String documentKey(Uri uri) {
        try {
            return uri.getAuthority() + "\n"
                    + DocumentsContract.getDocumentId(uri);
        } catch (Exception ignored) {
            return uri.toString();
        }
    }

    private String queryTreeRootName(Uri treeUri, String rootId) {
        try {
            Uri rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId);
            String name = queryDisplayName(rootUri);
            if (name != null && !name.isEmpty() && !name.contains("://")) {
                return name;
            }
        } catch (Exception ignored) {
        }
        String segment = treeUri.getLastPathSegment();
        if (segment != null) {
            int slash = segment.lastIndexOf('/');
            return slash >= 0 ? segment.substring(slash + 1) : segment;
        }
        return "";
    }

    private void scanTree(Uri treeUri, String parentDocId, String prefix,
                          List<String[]> found) {
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri, parentDocId);
        String[] columns = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
        };
        try (Cursor cursor = getContentResolver().query(
                childrenUri, columns, null, null, null)) {
            if (cursor == null) {
                return;
            }
            while (cursor.moveToNext()) {
                String docId = cursor.getString(0);
                String name = cursor.getString(1);
                String mime = cursor.getString(2);
                if (docId == null || name == null) {
                    continue;
                }
                String path = prefix.isEmpty() ? name : prefix + "/" + name;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    scanTree(treeUri, docId, path, found);
                } else if (isAudioFile(name, mime)) {
                    Uri docUri = DocumentsContract.buildDocumentUriUsingTree(
                            treeUri, docId);
                    found.add(new String[]{path, docUri.toString(), name});
                }
            }
        } catch (Exception ignored) {
            // Unreadable subfolder: skip it, keep scanning the rest.
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQUEST_OPEN_TREE) {
            if (data.getData() != null) {
                importFolder(data.getData());
            }
            return;
        }
        if (requestCode != REQUEST_OPEN_AUDIO) {
            return;
        }
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        // Single files land by the same selection rule as folders:
        // outermost -> loose; inside a group -> under the landing
        // parent dir of that group. Same file at the same landing
        // is not added twice.
        ImportPlacementLogic.Placement placement = pendingPlacement != null
                ? pendingPlacement
                : new ImportPlacementLogic.Placement("", "");
        Set<String> existingKeys = new HashSet<>();
        Set<String> existingRels = new HashSet<>();
        for (Track track : playlist) {
            if (placement.groupId.equals(track.groupId)) {
                existingKeys.add(documentKey(track.uri));
                existingRels.add(track.relPath);
            }
        }
        int added = 0;
        for (Uri uri : uris) {
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // Permission may not be persistable; track still plays now.
            }
            String name = queryDisplayName(uri);
            String rel = placement.groupId.isEmpty() ? name
                    : placement.parentPath.isEmpty() ? name
                    : placement.parentPath + "/" + name;
            if (!existingKeys.add(documentKey(uri))
                    || (!placement.groupId.isEmpty()
                            && existingRels.contains(rel))) {
                continue;
            }
            existingRels.add(rel);
            playlist.add(new Track(uri, name, placement.groupId,
                    placement.groupId.isEmpty() ? ""
                            : pendingPlacementGroupName, rel));
            added++;
        }
        if (!uris.isEmpty()) {
            persistPlaylist();
            refreshPlaylistUi();
            toast(getString(R.string.msg_added_tracks, added));
            if (currentIndex < 0 && added > 0) {
                currentIndex = playlist.size() - added;
                updateTransportUi();
            }
        }
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Exception ignored) {
        }
        String segment = uri.getLastPathSegment();
        return segment != null ? segment : uri.toString();
    }

    private void removeTrack(int index) {
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        if (pendingFadeIndex == index) {
            pendingFadeIndex = -1;
        } else if (pendingFadeIndex > index) {
            pendingFadeIndex--;
        }
        if (index == currentIndex) {
            stopPlayback();
            currentIndex = -1;
        } else if (index < currentIndex) {
            currentIndex--;
        }
        playlist.remove(index);
        clearSelection();
        persistPlaylist();
        refreshPlaylistUi();
        updateTransportUi();
    }

    private void persistPlaylist() {
        try {
            JSONArray array = new JSONArray();
            for (Track track : playlist) {
                JSONObject obj = new JSONObject();
                obj.put("uri", track.uri.toString());
                obj.put("name", track.name);
                obj.put("group", track.groupId);
                obj.put("groupName", track.groupName);
                obj.put("rel", track.relPath);
                obj.put("ord", track.sortOrder);
                array.put(obj);
            }
            prefs.edit().putString("playlist", array.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void restorePlaylist() {
        String saved = prefs.getString("playlist", null);
        if (saved == null) {
            return;
        }
        try {
            JSONArray array = new JSONArray(saved);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                Uri uri = Uri.parse(obj.getString("uri"));
                String name = obj.optString("name", queryDisplayName(uri));
                // Old saved playlists have no group fields: those
                // tracks migrate to loose, nothing is dropped.
                Track restored = new Track(uri, name,
                        obj.optString("group", ""),
                        obj.optString("groupName", ""),
                        obj.optString("rel", name));
                restored.sortOrder = obj.optInt("ord", -1);
                playlist.add(restored);
            }
            if (!playlist.isEmpty()) {
                currentIndex = 0;
            }
        } catch (Exception ignored) {
            playlist.clear();
            currentIndex = -1;
        }
    }

    /**
     * Rebuilds the visible rows: imported folders as collapsible
     * headers (subfolders nested by relative path), loose tracks
     * listed directly. Top-level order follows first appearance in
     * the playlist; tracks inside a folder sort by relative path.
     */
    private void refreshPlaylistUi() {
        playlistRows.clear();
        Set<String> emittedGroups = new HashSet<>();
        for (int i = 0; i < playlist.size(); i++) {
            Track track = playlist.get(i);
            if (track.groupId.isEmpty()) {
                playlistRows.add(trackRow(i, 0));
            } else if (emittedGroups.add(track.groupId)) {
                appendGroupRows(track.groupId);
            }
        }
        if (playlistAdapter != null) {
            playlistAdapter.notifyDataSetChanged();
        }
        boolean empty = playlist.isEmpty();
        if (playlistEmptyText != null) {
            playlistEmptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
        if (playlistView != null) {
            playlistView.setVisibility(empty ? View.GONE : View.VISIBLE);
        }
        updateImportLandingHint();
    }

    private PlaylistRow trackRow(int index, int depth) {
        PlaylistRow row = new PlaylistRow();
        row.header = false;
        row.trackIndex = index;
        row.depth = depth;
        row.label = playlist.get(index).name;
        return row;
    }

    private void appendGroupRows(String groupId) {
        List<Integer> members = new ArrayList<>();
        String groupName = "";
        for (int i = 0; i < playlist.size(); i++) {
            Track t = playlist.get(i);
            if (groupId.equals(t.groupId)) {
                members.add(i);
                if (groupName.isEmpty()) {
                    groupName = t.groupName;
                }
            }
        }
        Collections.sort(members, (a, b) -> playlist.get(a).relPath
                .toLowerCase(Locale.US)
                .compareTo(playlist.get(b).relPath.toLowerCase(Locale.US)));
        appendDirRows(groupId, groupName, "", members, 0);
    }

    /**
     * Emits one folder header plus, when expanded, its direct
     * tracks and subfolder headers (recursively). dirPath "" is
     * the imported root; its label is the folder name.
     */
    private void appendDirRows(String groupId, String groupName,
                               String dirPath, List<Integer> members,
                               int depth) {
        PlaylistRow header = new PlaylistRow();
        header.header = true;
        header.depth = depth;
        header.groupId = groupId;
        header.dirPath = dirPath;
        header.collapseKey = groupId + "\n" + dirPath;
        List<Integer> under = new ArrayList<>();
        for (int index : members) {
            String rel = playlist.get(index).relPath;
            if (dirPath.isEmpty() || rel.startsWith(dirPath + "/")) {
                under.add(index);
                if (index == currentIndex) {
                    header.containsCurrent = true;
                }
            }
        }
        header.count = under.size();
        String displayName = dirPath.isEmpty()
                ? (groupName.isEmpty() ? groupId : groupName)
                : dirPath.substring(dirPath.lastIndexOf('/') + 1);
        header.displayName = displayName;
        boolean collapsed = collapsedFolders.contains(header.collapseKey);
        header.label = (collapsed ? "\u25B8 " : "\u25BE ")
                + "\uD83D\uDCC1 " + displayName + " (" + header.count + ")";
        playlistRows.add(header);
        if (collapsed) {
            return;
        }
        // Direct tracks first (already path-sorted), then subfolders
        // in first-appearance order.
        List<String> subDirs = new ArrayList<>();
        List<Integer> direct = new ArrayList<>();
        for (int index : under) {
            String rel = playlist.get(index).relPath;
            String rest = dirPath.isEmpty() ? rel
                    : rel.substring(dirPath.length() + 1);
            int slash = rest.indexOf('/');
            if (slash < 0) {
                direct.add(index);
            } else {
                String sub = dirPath.isEmpty() ? rest.substring(0, slash)
                        : dirPath + "/" + rest.substring(0, slash);
                if (!subDirs.contains(sub)) {
                    subDirs.add(sub);
                }
            }
        }
        // Manual drag order wins over path sort once the user has
        // reordered this folder; never-reordered tracks (sortOrder
        // -1, e.g. newly imported) go last in path order.
        boolean anyManual = false;
        for (int index : direct) {
            if (playlist.get(index).sortOrder >= 0) {
                anyManual = true;
                break;
            }
        }
        if (anyManual) {
            Collections.sort(direct, (a, b) -> {
                int oa = playlist.get(a).sortOrder;
                int ob = playlist.get(b).sortOrder;
                int ka = oa < 0 ? Integer.MAX_VALUE : oa;
                int kb = ob < 0 ? Integer.MAX_VALUE : ob;
                if (ka != kb) {
                    return Integer.compare(ka, kb);
                }
                return playlist.get(a).relPath.toLowerCase(Locale.US)
                        .compareTo(playlist.get(b).relPath
                                .toLowerCase(Locale.US));
            });
        }
        for (int index : direct) {
            playlistRows.add(trackRow(index, depth + 1));
        }
        for (String sub : subDirs) {
            appendDirRows(groupId, groupName, sub, members, depth + 1);
        }
    }

    // ------------------------------------------------------------------
    // Playlist selection (single tap; decides import landing)
    // ------------------------------------------------------------------

    private void clearSelection() {
        selKind = ImportPlacementLogic.SELECT_NONE;
        selGroupId = "";
        selGroupName = "";
        selPath = "";
        selTrackKey = "";
        updateImportLandingHint();
    }

    /**
     * The hint line above the playlist buttons: where the next
     * import lands under the current selection, so it is visible
     * before importing (folder selected -> inside it, track
     * selected -> its own level, nothing selected -> outermost).
     */
    private void updateImportLandingHint() {
        if (importLandingHint == null) {
            return;
        }
        if (selKind == ImportPlacementLogic.SELECT_FOLDER) {
            String name = selGroupName;
            if (!selPath.isEmpty()) {
                name = name.isEmpty() ? selPath : name + "/" + selPath;
            }
            importLandingHint.setText(
                    getString(R.string.import_landing_inside, name));
        } else if (selKind == ImportPlacementLogic.SELECT_TRACK
                && !selGroupId.isEmpty()) {
            importLandingHint.setText(
                    getString(R.string.import_landing_same_level));
        } else {
            importLandingHint.setText(
                    getString(R.string.import_landing_root));
        }
    }

    private void selectFolderRow(PlaylistRow header) {
        selKind = ImportPlacementLogic.SELECT_FOLDER;
        selGroupId = header.groupId;
        selGroupName = groupNameOf(header.groupId);
        selPath = header.dirPath;
        selTrackKey = "";
        updateImportLandingHint();
    }

    private void selectTrackRow(int index) {
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        Track track = playlist.get(index);
        selKind = ImportPlacementLogic.SELECT_TRACK;
        selGroupId = track.groupId;
        selGroupName = track.groupName;
        selPath = track.groupId.isEmpty() ? ""
                : ImportPlacementLogic.containingDir(track.relPath);
        selTrackKey = documentKey(track.uri);
        updateImportLandingHint();
    }

    private boolean isRowSelected(PlaylistRow item) {
        if (item.header) {
            return selKind == ImportPlacementLogic.SELECT_FOLDER
                    && selGroupId.equals(item.groupId)
                    && selPath.equals(item.dirPath);
        }
        if (selKind != ImportPlacementLogic.SELECT_TRACK
                || item.trackIndex < 0
                || item.trackIndex >= playlist.size()) {
            return false;
        }
        Track track = playlist.get(item.trackIndex);
        return selGroupId.equals(track.groupId)
                && selTrackKey.equals(documentKey(track.uri));
    }

    private String groupNameOf(String groupId) {
        for (Track track : playlist) {
            if (groupId.equals(track.groupId)
                    && !track.groupName.isEmpty()) {
                return track.groupName;
            }
        }
        return "";
    }

    /** Captures the import landing from the current selection. */
    private void capturePlacement() {
        pendingPlacement = ImportPlacementLogic.compute(
                selKind, selGroupId, selPath);
        pendingPlacementGroupName = pendingPlacement.groupId.isEmpty()
                ? "" : selGroupName;
    }


    // ------------------------------------------------------------------
    // Long-press drag-reorder (within the track's own folder block)
    // ------------------------------------------------------------------

    /** Long-press fired: header = delete-folder confirm (as before);
     *  track = arm drag-reorder. */
    private void onPlaylistLongPress(int position) {
        pendingLongPress = null;
        if (position < 0 || position >= playlistRows.size()) {
            return;
        }
        PlaylistRow item = playlistRows.get(position);
        if (item.header) {
            dragConsumeUp = true;
            confirmRemoveFolder(item);
            return;
        }
        // Sibling block: contiguous track rows at the same depth in
        // the same group and containing folder. Headers and tracks
        // from other folders are boundaries -- a track never crosses
        // into another folder by dragging.
        Track track = playlist.get(item.trackIndex);
        String dir = track.groupId.isEmpty() ? ""
                : ImportPlacementLogic.containingDir(track.relPath);
        int start = position;
        while (start - 1 >= 0 && isSiblingRow(start - 1, item, track, dir)) {
            start--;
        }
        int end = position;
        while (end + 1 < playlistRows.size()
                && isSiblingRow(end + 1, item, track, dir)) {
            end++;
        }
        dragArmed = true;
        dragMoved = false;
        dragRowPos = position;
        dragTargetPos = position;
        dragBlockStart = start;
        dragBlockEnd = end;
        dragRowView = playlistChildAt(position);
        if (playlistView != null) {
            playlistView.performHapticFeedback(
                    android.view.HapticFeedbackConstants.LONG_PRESS);
            if (playlistView.getParent() != null) {
                playlistView.getParent()
                        .requestDisallowInterceptTouchEvent(true);
            }
        }
        if (playlistAdapter != null) {
            playlistAdapter.notifyDataSetChanged();
        }
        // notifyDataSetChanged relayouts; re-grab the row view after.
        uiHandler.post(() -> {
            if (dragArmed) {
                dragRowView = playlistChildAt(dragRowPos);
                if (dragRowView != null) {
                    dragRowView.setElevation(dp(8));
                }
            }
        });
    }

    private boolean isSiblingRow(int position, PlaylistRow dragged,
                                 Track draggedTrack, String dir) {
        PlaylistRow row = playlistRows.get(position);
        if (row.header || row.depth != dragged.depth
                || row.trackIndex < 0 || row.trackIndex >= playlist.size()) {
            return false;
        }
        Track t = playlist.get(row.trackIndex);
        if (!t.groupId.equals(draggedTrack.groupId)) {
            return false;
        }
        String tDir = t.groupId.isEmpty() ? ""
                : ImportPlacementLogic.containingDir(t.relPath);
        return tDir.equals(dir);
    }

    private View playlistChildAt(int position) {
        if (playlistView == null) {
            return null;
        }
        int child = position - playlistView.getFirstVisiblePosition();
        if (child < 0 || child >= playlistView.getChildCount()) {
            return null;
        }
        return playlistView.getChildAt(child);
    }

    /** Dragged row follows the finger (clamped to its block);
     *  siblings between old and target slot shift one row. */
    private void updateDragVisual(float dy) {
        View first = playlistChildAt(dragBlockStart);
        View last = playlistChildAt(dragBlockEnd);
        if (dragRowView == null) {
            dragRowView = playlistChildAt(dragRowPos);
        }
        if (dragRowView == null) {
            return;
        }
        float minDy = first != null
                ? first.getTop() - dragRowView.getTop() : dy;
        float maxDy = last != null
                ? last.getBottom() - dragRowView.getBottom() : dy;
        float clamped = Math.max(minDy, Math.min(maxDy, dy));
        dragRowView.setTranslationY(clamped);
        dragRowView.setAlpha(0.92f);
        float center = dragRowView.getTop() + clamped
                + dragRowView.getHeight() / 2f;
        int target = dragRowPos;
        for (int pos = dragBlockStart; pos <= dragBlockEnd; pos++) {
            View child = playlistChildAt(pos);
            if (child == null) {
                continue;
            }
            float childCenter = child.getTop() + child.getHeight() / 2f;
            if (center > childCenter) {
                target = pos;
            }
        }
        // Moving up: target is the first slot whose centre the
        // dragged centre has passed going up.
        if (clamped < 0) {
            target = dragBlockEnd;
            for (int pos = dragBlockEnd; pos >= dragBlockStart; pos--) {
                View child = playlistChildAt(pos);
                if (child == null) {
                    continue;
                }
                float childCenter = child.getTop()
                        + child.getHeight() / 2f;
                if (center < childCenter) {
                    target = pos;
                }
            }
        }
        dragTargetPos = Math.max(dragBlockStart,
                Math.min(dragBlockEnd, target));
        int rowHeight = dragRowView.getHeight()
                + playlistView.getDividerHeight();
        for (int pos = dragBlockStart; pos <= dragBlockEnd; pos++) {
            if (pos == dragRowPos) {
                continue;
            }
            View child = playlistChildAt(pos);
            if (child == null) {
                continue;
            }
            float shift = 0f;
            if (dragTargetPos > dragRowPos
                    && pos > dragRowPos && pos <= dragTargetPos) {
                shift = -rowHeight;
            } else if (dragTargetPos < dragRowPos
                    && pos < dragRowPos && pos >= dragTargetPos) {
                shift = rowHeight;
            }
            child.animate().translationY(shift).setDuration(120).start();
        }
    }

    private void finishDrag(boolean dropped) {
        int fromPos = dragRowPos;
        int toPos = dragTargetPos;
        boolean moved = dragMoved && dropped && toPos != fromPos;
        boolean deleteConfirm = dropped && !dragMoved;
        int trackIndex = (fromPos >= 0 && fromPos < playlistRows.size())
                ? playlistRows.get(fromPos).trackIndex : -1;
        // Clear visual state before any refresh.
        for (int i = 0; i < playlistView.getChildCount(); i++) {
            View child = playlistView.getChildAt(i);
            child.animate().cancel();
            child.setTranslationY(0f);
            child.setAlpha(1f);
            child.setElevation(0f);
        }
        dragArmed = false;
        dragMoved = false;
        dragRowPos = -1;
        dragTargetPos = -1;
        dragBlockStart = -1;
        dragBlockEnd = -1;
        dragRowView = null;
        if (moved) {
            commitReorder(fromPos, toPos);
        } else {
            refreshPlaylistUi();
            if (deleteConfirm && trackIndex >= 0) {
                confirmRemoveTrack(trackIndex);
            }
        }
    }

    /**
     * Moves the dragged track to the target slot inside its sibling
     * block. The sibling tracks keep the playlist slots they already
     * occupied (other folders / hidden collapsed tracks untouched);
     * folder tracks also get a manual sortOrder so the folder view
     * keeps the new order instead of falling back to path sort.
     * Current/pending track follow the Track object, not the index.
     */
    private void commitReorder(int fromPos, int toPos) {
        PlaylistRow draggedRow = playlistRows.get(fromPos);
        Track draggedTrack = playlist.get(draggedRow.trackIndex);
        String dir = draggedTrack.groupId.isEmpty() ? ""
                : ImportPlacementLogic.containingDir(draggedTrack.relPath);
        int start = fromPos;
        while (start - 1 >= 0
                && isSiblingRow(start - 1, draggedRow, draggedTrack, dir)) {
            start--;
        }
        int end = fromPos;
        while (end + 1 < playlistRows.size()
                && isSiblingRow(end + 1, draggedRow, draggedTrack, dir)) {
            end++;
        }
        List<Track> siblings = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int pos = start; pos <= end; pos++) {
            int idx = playlistRows.get(pos).trackIndex;
            siblings.add(playlist.get(idx));
            slots.add(idx);
        }
        Collections.sort(slots);
        siblings.remove(draggedTrack);
        siblings.add(toPos - start, draggedTrack);
        Track currentTrack = currentIndex >= 0
                && currentIndex < playlist.size()
                ? playlist.get(currentIndex) : null;
        Track pendingTrack = pendingFadeIndex >= 0
                && pendingFadeIndex < playlist.size()
                ? playlist.get(pendingFadeIndex) : null;
        for (int i = 0; i < slots.size(); i++) {
            Track t = siblings.get(i);
            playlist.set(slots.get(i), t);
            if (!t.groupId.isEmpty()) {
                t.sortOrder = i * 10;
            }
        }
        currentIndex = currentTrack != null
                ? indexOfTrack(currentTrack) : -1;
        pendingFadeIndex = pendingTrack != null
                ? indexOfTrack(pendingTrack) : -1;
        lastTapTrackIndex = -1;
        selectTrackRow(indexOfTrack(draggedTrack));
        persistPlaylist();
        refreshPlaylistUi();
        updateTransportUi();
    }

    private int indexOfTrack(Track track) {
        for (int i = 0; i < playlist.size(); i++) {
            if (playlist.get(i) == track) {
                return i;
            }
        }
        return -1;
    }

    /** Long-press on a track: confirm, then remove (like folders). */
    private void confirmRemoveTrack(int index) {
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.track_remove_title)
                .setMessage(getString(R.string.track_remove_message,
                        playlist.get(index).name))
                .setPositiveButton(R.string.playlist_remove,
                        (dialog, which) -> removeTrack(index))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    /** Long-press on a folder header: confirm, then remove it all. */
    private void confirmRemoveFolder(PlaylistRow header) {
        String displayName = header.displayName;
        new AlertDialog.Builder(this)
                .setTitle(R.string.folder_remove_title)
                .setMessage(getString(R.string.folder_remove_message,
                        displayName, header.count))
                .setPositiveButton(R.string.playlist_remove, (dialog, which) -> {
                    removeFolder(header.groupId, header.dirPath);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void removeFolder(String groupId, String dirPath) {
        pendingFadeIndex = -1;
        int removedBeforeCurrent = 0;
        boolean removedCurrent = false;
        for (int i = playlist.size() - 1; i >= 0; i--) {
            Track t = playlist.get(i);
            boolean inFolder = groupId.equals(t.groupId)
                    && (dirPath.isEmpty() || t.relPath.startsWith(dirPath + "/"));
            if (inFolder) {
                if (i == currentIndex) {
                    removedCurrent = true;
                } else if (i < currentIndex) {
                    removedBeforeCurrent++;
                }
                playlist.remove(i);
            }
        }
        if (removedCurrent) {
            stopPlayback();
            currentIndex = -1;
        } else {
            currentIndex -= removedBeforeCurrent;
        }
        collapsedFolders.remove(groupId + "\n" + dirPath);
        clearSelection();
        persistPlaylist();
        refreshPlaylistUi();
        updateTransportUi();
    }

    // ------------------------------------------------------------------
    // Presets
    // ------------------------------------------------------------------

    private void applyPreset(int preset) {
        if (preset < PRESET_EFFECTS.length) {
            System.arraycopy(PRESET_EFFECTS[preset], 0, effects, 0, effects.length);
            System.arraycopy(PRESET_EQ[preset], 0, eq, 0, eq.length);
        } else {
            // Custom preset (index 5); defaults to current values if unsaved.
            for (int i = 0; i < effects.length; i++) {
                effects[i] = prefs.getFloat("custom_effect_" + i, effects[i]);
            }
            for (int i = 0; i < eq.length; i++) {
                eq[i] = prefs.getFloat("custom_eq_" + i, eq[i]);
            }
        }
        applyAllDspSettings();
        refreshEffectsUi();
        refreshEqUi();
        saveSettings();
    }

    private void saveCustomPreset() {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < effects.length; i++) {
            e.putFloat("custom_effect_" + i, effects[i]);
        }
        for (int i = 0; i < eq.length; i++) {
            e.putFloat("custom_eq_" + i, eq[i]);
        }
        e.apply();
    }

    private void refreshEffectsUi() {
        updatingSliders = true;
        for (int i = 0; i < effectBars.length; i++) {
            effectBars[i].setProgress(Math.round(effects[i] * 10f));
            effectValueTexts[i].setText(String.format(Locale.US, "%.1f", effects[i]));
        }
        updatingSliders = false;
    }

    private void refreshEqUi() {
        for (int i = 0; i < eqBars.length; i++) {
            eqBars[i].setValueDb(eq[i]);
            eqValueTexts[i].setText(formatDb(eq[i]));
        }
    }

    /** Single toggle path so both Bypass buttons stay in sync. */
    private void toggleBypass() {
        bypass = !bypass;
        DspEngine.nativeSetPower(!bypass);
        saveSettings();
        updateBypassUi();
    }

    private void updateBypassUi() {
        // Display semantics: lit/on = effects on (processed sound,
        // bypass=false); dark/off = effects off (original sound,
        // bypass=true). Audio logic is unchanged.
        boolean effectsOn = !bypass;
        if (bypassButton != null) {
            bypassButton.setText(getString(effectsOn ? R.string.effects_on : R.string.effects_off));
            bypassButton.setBackground(buttonBg(effectsOn));
            bypassButton.setTextColor(effectsOn ? COLOR_ACCENT : COLOR_TEXT);
        }
        if (portraitBypassButton != null) {
            // Round button: panel colour when effects are on
            // (processed sound), the rotary wheel's grey when
            // effects are off (original sound / Bypass). A muted
            // ring keeps the disc visible when it matches the
            // panel; text uses the panel text colour either way.
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(effectsOn
                    ? panelResolvedColor : wheelResolvedColor);
            circle.setStroke(Math.max(1, dp(1)), panelMutedColor);
            portraitBypassButton.setTextColor(panelTextColor);
            portraitBypassButton.setBackground(circle);
            portraitBypassButton.setContentDescription(
                    getString(effectsOn ? R.string.effects_on : R.string.effects_off));
        }
    }

    // ------------------------------------------------------------------
    // Transport
    // ------------------------------------------------------------------

    private void onPlayPressed() {
        if (isPlaying && playerPaused) {
            playerPaused = false;
            updateTransportUi();
            return;
        }
        if (isPlaying) {
            return;
        }
        if (currentIndex < 0 && !playlist.isEmpty()) {
            currentIndex = 0;
        }
        if (currentIndex >= 0) {
            playTrack(currentIndex);
        }
    }

    private void onPausePressed() {
        if (isPlaying && !playerPaused) {
            playerPaused = true;
            updateTransportUi();
        }
    }

    private void onStopPressed() {
        stopPlayback();
        positionMs = 0;
        updateTransportUi();
        updateProgressUi();
    }

    private List<String> playlistGroupIds() {
        List<String> ids = new ArrayList<>();
        for (Track track : playlist) {
            ids.add(track.groupId);
        }
        return ids;
    }

    private List<String> playlistRelPaths() {
        List<String> paths = new ArrayList<>();
        for (Track track : playlist) {
            paths.add(track.relPath);
        }
        return paths;
    }

    /**
     * Next/previous within the current repeat scope: folder repeat
     * stays inside the current track's big folder including its
     * subfolders, never crossing into a sibling big folder from
     * the same import (loose tracks are their own group);
     * all/off/one use the full playlist. Shuffle draws from the
     * same scope.
     */
    private void playRelative(int delta, boolean manual) {
        if (playlist.isEmpty()) {
            return;
        }
        List<String> groupIds = playlistGroupIds();
        List<String> relPaths = playlistRelPaths();
        List<Integer> scope = PlaylistLogic.scopeIndices(
                groupIds, relPaths, currentIndex, repeatMode);
        int next;
        if (shuffle && scope.size() > 1) {
            do {
                next = scope.get(random.nextInt(scope.size()));
            } while (next == currentIndex);
        } else {
            next = PlaylistLogic.stepIndex(
                    groupIds, relPaths, currentIndex, repeatMode,
                    delta, manual);
            if (next < 0) {
                stopPlayback();
                updateTransportUi();
                return;
            }
        }
        if (manual) {
            requestManualPlay(next);
        } else {
            playTrack(next);
        }
    }

    /**
     * Manual track switch: while playing, queue a 1-second
     * crossfade on the player thread (latest request wins);
     * otherwise (stopped/paused/same track) start directly.
     */
    private void requestManualPlay(int index) {
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        if (!isPlaying || playerPaused || index == currentIndex) {
            playTrack(index);
            return;
        }
        pendingFadeIndex = index;
    }

    private void onTrackFinished(int generation) {
        if (generation != playGeneration) {
            return;
        }
        isPlaying = false;
        playerPaused = false;
        if (repeatMode == REPEAT_ONE && currentIndex >= 0) {
            playTrack(currentIndex);
            return;
        }
        if (!shuffle && repeatMode == REPEAT_OFF
                && PlaylistLogic.isScopeEnd(playlistGroupIds(),
                        playlistRelPaths(), currentIndex, repeatMode)) {
            positionMs = 0;
            updateTransportUi();
            updateProgressUi();
            return;
        }
        playRelative(1, false);
    }

    private void playTrack(int index) {
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        pendingFadeIndex = -1;
        currentIndex = index;
        Track track = playlist.get(index);
        final int generation = ++playGeneration;
        playerPaused = false;
        seekRequestMs = -1;
        positionMs = 0;
        durationMs = 0;
        isPlaying = true;
        if (cassette != null) {
            cassette.setTitle(track.name);
            cassette.setProgress(0f);
        }
        refreshPlaylistUi();
        updateTransportUi();
        Thread thread = new Thread(() -> decodeAndPlay(track, index, generation), "dfxplay-player");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopPlayback() {
        pendingFadeIndex = -1;
        playGeneration++;
        isPlaying = false;
        playerPaused = false;
        if (cassette != null) {
            cassette.setPlaying(false);
        }
    }

    private void updateTransportUi() {
        boolean playingNow = isPlaying && !playerPaused;
        if (clickWheel != null) {
            clickWheel.setPlaying(playingNow);
        }
        if (shuffleButton != null) {
            // Shape only, never colour (design decision).
            shuffleButton.setShuffleOn(shuffle);
        }
        if (repeatButton != null) {
            repeatButton.setTextColor(panelMutedColor); // grey in every mode
            repeatButton.setTextSize(12);
            repeatButton.setLineSpacing(0f, 0.95f);
            repeatButton.setText((repeatMode == REPEAT_ONE ? "\u21BB\u00B9" : "\u21BB")
                    + "\n" + getString(repeatShortLabelRes()));
            repeatButton.setContentDescription(getString(repeatLabelRes()));
        }
        if (cassette != null) {
            cassette.setPlaying(playingNow);
            if (currentIndex >= 0 && currentIndex < playlist.size()) {
                cassette.setTitle(playlist.get(currentIndex).name);
            } else {
                cassette.setTitle(getString(R.string.no_track));
            }
        }
        refreshCurrentTrackMeta();
    }

    // ------------------------------------------------------------------
    // Current-track metadata (title / artist / embedded cover)
    // ------------------------------------------------------------------

    /**
     * Loads metadata for the current track on a background thread when
     * it changes (cached by URI). Portrait shows title/artist/cover;
     * the landscape cassette label keeps the file name.
     */
    private void refreshCurrentTrackMeta() {
        Track track = (currentIndex >= 0 && currentIndex < playlist.size())
                ? playlist.get(currentIndex) : null;
        String uri = track != null ? track.uri.toString() : null;
        if (uri == null ? metaUri == null : uri.equals(metaUri)) {
            applyMetaToUi();
            return;
        }
        metaUri = uri;
        metaTitle = null;
        metaArtist = null;
        metaAlbum = null;
        // Keep the old cover until the new one loads, so the
        // portrait/fullscreen cover crossfades old -> new instead
        // of flashing the placeholder in between.
        final int generation = ++metaGeneration;
        applyMetaToUi();
        if (track == null) {
            return;
        }
        final Track target = track;
        Thread thread = new Thread(() -> {
            String title = null;
            String artist = null;
            String album = null;
            Bitmap cover = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, target.uri);
                title = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_TITLE);
                artist = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_ARTIST);
                album = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_ALBUM);
                byte[] art = retriever.getEmbeddedPicture();
                if (art != null && art.length > 0) {
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(art, 0, art.length, bounds);
                    int sample = 1;
                    while (Math.max(bounds.outWidth, bounds.outHeight) / sample > 1024) {
                        sample *= 2;
                    }
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    cover = BitmapFactory.decodeByteArray(art, 0, art.length, opts);
                }
            } catch (Exception ignored) {
                // No metadata / unreadable file: fall back to file name.
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }
            final String fTitle = title;
            final String fArtist = artist;
            final String fAlbum = album;
            final Bitmap fCover = cover;
            uiHandler.post(() -> {
                if (generation != metaGeneration) {
                    return; // a newer track superseded this load
                }
                metaTitle = fTitle;
                metaArtist = fArtist;
                metaAlbum = fAlbum;
                metaCover = fCover;
                applyMetaToUi();
            });
        }, "dfxplay-metadata");
        thread.setDaemon(true);
        thread.start();
    }

    private void applyMetaToUi() {
        if (coverView != null) {
            coverView.setBitmap(metaCover, true);
        }
        if (fullscreenCoverView != null && coverFullscreen) {
            fullscreenCoverView.setBitmap(metaCover, true);
        }
        if (cassette != null) {
            cassette.setCoverBitmap(metaCover);
            cassette.setArtist(metaArtist == null ? "" : metaArtist.trim());
        }
        if (portraitTitleText == null) {
            return;
        }
        Track track = (currentIndex >= 0 && currentIndex < playlist.size())
                ? playlist.get(currentIndex) : null;
        if (track == null) {
            portraitTitleText.setText(getString(R.string.no_track));
            portraitArtistText.setText("");
            if (portraitAlbumText != null) {
                portraitAlbumText.setText("");
            }
            return;
        }
        String title = (metaTitle != null && !metaTitle.trim().isEmpty())
                ? metaTitle.trim() : stripExtension(track.name);
        portraitTitleText.setText(title);
        portraitArtistText.setText(
                (metaArtist != null && !metaArtist.trim().isEmpty())
                        ? metaArtist.trim() : "");
        if (portraitAlbumText != null) {
            portraitAlbumText.setText(
                    (metaAlbum != null && !metaAlbum.trim().isEmpty())
                            ? metaAlbum.trim() : "");
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void updateProgressUi() {
        if (!seekDragging) {
            int progress = durationMs > 0
                    ? (int) Math.min(1000, positionMs * 1000 / durationMs) : 0;
            if (seekBar != null && elapsedText != null && totalText != null) {
                elapsedText.setText(formatTime(positionMs));
                totalText.setText(formatTime(durationMs));
                seekBar.setProgress(progress);
            }
            if (cassette != null) {
                cassette.setProgress(progress / 1000f);
            }
        }
        // Keep play/pause lit states in sync with the player thread.
        boolean playingNow = isPlaying && !playerPaused;
        if (cassette != null) {
            cassette.setPlaying(playingNow);
        }
        if (clickWheel != null) {
            clickWheel.setPlaying(playingNow);
        }
    }

    private String formatTime(long ms) {
        long totalSeconds = Math.max(0, ms / 1000);
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    private String formatDb(float db) {
        if (db == 0f) {
            return "0";
        }
        return String.format(Locale.US, "%+.1f", db);
    }

    private String formatFreq(float freq) {
        if (freq >= 1000f) {
            float k = freq / 1000f;
            return (k == Math.round(k))
                    ? String.format(Locale.US, "%dk", Math.round(k))
                    : String.format(Locale.US, "%.1fk", k);
        }
        return String.valueOf(Math.round(freq));
    }

    /** In-app hint pill, 500 ms (design decision); re-trigger resets. */
    private void toast(String message) {
        if (toastPill == null) {
            return;
        }
        toastPill.setText(message);
        toastPill.setVisibility(View.VISIBLE);
        toastPill.bringToFront();
        uiHandler.removeCallbacks(hideToastPill);
        uiHandler.postDelayed(hideToastPill, 500);
    }

    // ------------------------------------------------------------------
    // Decode + DSP + output (player thread)
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // Decode + crossfade mix + DSP + output (player thread)
    //
    // One player thread owns the AudioTrack (at the first track's
    // sample rate) and the DSP chain. A manual track switch while
    // playing does not kill the thread: it opens a second decoder,
    // mixes old and new PCM with equal-power gains over 1 second
    // (incoming resampled to the output rate when rates differ),
    // then adopts the new track and keeps going. Mixing happens
    // before the DSP, so effects/bypass and volume/balance apply
    // once to the mixed signal. Auto-advance, repeat-one, seek and
    // pause/resume never fade.
    // ------------------------------------------------------------------

    private interface FrameSource {
        /** Fills up to {@code want} stereo frames; 0 = end of stream. */
        int read(float[] out, int want) throws Exception;

        void seekTo(long ms);

        void close();
    }

    /** MediaExtractor + MediaCodec decoded to float stereo. */
    private class DecoderSource implements FrameSource {
        private final MediaExtractor extractor = new MediaExtractor();
        private MediaCodec codec;
        final int sampleRate;
        int channels;
        final long durationMs;
        final int bitrate;
        private final int generation;
        private boolean inputDone = false;
        private boolean outputDone = false;
        private float[] leftover = new float[8192 * 2];
        private int leftoverPos = 0;   // frames
        private int leftoverLen = 0;   // frames

        DecoderSource(Track track, int generation) throws Exception {
            this.generation = generation;
            extractor.setDataSource(MainActivity.this, track.uri, null);
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    format = f;
                    break;
                }
            }
            if (trackIndex < 0 || format == null) {
                extractor.release();
                throw new IllegalStateException("no audio track");
            }
            extractor.selectTrack(trackIndex);
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            durationMs = (format.containsKey(MediaFormat.KEY_DURATION)
                    ? format.getLong(MediaFormat.KEY_DURATION) : 0) / 1000;
            bitrate = format.containsKey(MediaFormat.KEY_BIT_RATE)
                    ? format.getInteger(MediaFormat.KEY_BIT_RATE) : 0;
            codec = MediaCodec.createDecoderByType(
                    format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
        }

        @Override
        public int read(float[] out, int want) throws Exception {
            int filled = 0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (filled < want) {
                if (leftoverPos < leftoverLen) {
                    int n = Math.min(want - filled, leftoverLen - leftoverPos);
                    System.arraycopy(leftover, leftoverPos * 2,
                            out, filled * 2, n * 2);
                    leftoverPos += n;
                    filled += n;
                    continue;
                }
                if (outputDone || generation != playGeneration) {
                    break;
                }
                if (!inputDone) {
                    int inputIndex = codec.dequeueInputBuffer(10000);
                    if (inputIndex >= 0) {
                        ByteBuffer input = codec.getInputBuffer(inputIndex);
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outputIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outputIndex >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    if (info.size > 0) {
                        ByteBuffer output = codec.getOutputBuffer(outputIndex);
                        output.position(info.offset);
                        output.limit(info.offset + info.size);
                        MediaFormat outFormat = codec.getOutputFormat();
                        int outChannels = outFormat.containsKey(
                                MediaFormat.KEY_CHANNEL_COUNT)
                                ? outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                : channels;
                        int pcmEncoding = outFormat.containsKey(
                                MediaFormat.KEY_PCM_ENCODING)
                                ? outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                : AudioFormat.ENCODING_PCM_16BIT;
                        int neededFrames = info.size / 2 + 16;
                        if (leftover.length < neededFrames * 2) {
                            leftover = new float[neededFrames * 2];
                        }
                        leftoverLen = convertToStereoFloat(output, pcmEncoding,
                                outChannels, leftover);
                        leftoverPos = 0;
                    }
                    codec.releaseOutputBuffer(outputIndex, false);
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFormat = codec.getOutputFormat();
                    if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFormat.getInteger(
                                MediaFormat.KEY_CHANNEL_COUNT);
                    }
                }
            }
            return filled;
        }

        @Override
        public void seekTo(long ms) {
            extractor.seekTo(ms * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            codec.flush();
            inputDone = false;
            outputDone = false;
            leftoverPos = 0;
            leftoverLen = 0;
        }

        @Override
        public void close() {
            if (codec != null) {
                try {
                    codec.stop();
                    codec.release();
                } catch (Exception ignored) {
                }
                codec = null;
            }
            extractor.release();
        }
    }

    /**
     * Cubic-resampling wrapper so an incoming track whose sample
     * rate differs from the output rate can crossfade (and keep
     * playing) at the output rate.
     */
    private class ResamplingSource implements FrameSource {
        private final FrameSource source;
        private final double step; // input frames per output frame
        private float[] inBuf = new float[16384 * 2];
        private long inBase = 0;    // absolute frame index of inBuf[0]
        private int inLen = 0;      // frames valid in inBuf
        private boolean inEos = false;
        private long totalIn = -1;  // known once EOS
        private double srcPos = 0;  // next output frame, input coords

        ResamplingSource(FrameSource source, int inRate, int outRate) {
            this.source = source;
            this.step = (double) inRate / outRate;
        }

        private float sample(long frame, int channel) {
            long idx = frame - inBase;
            if (idx < 0 || idx >= inLen) {
                return 0f;
            }
            return inBuf[(int) idx * 2 + channel];
        }

        private void ensure(long upToFrame) throws Exception {
            while (!inEos && inBase + inLen <= upToFrame) {
                // Compact consumed prefix when the buffer fills.
                long keepFrom = Math.max(inBase, (long) Math.floor(srcPos) - 2);
                if (keepFrom > inBase) {
                    int drop = (int) Math.min(inLen, keepFrom - inBase);
                    System.arraycopy(inBuf, drop * 2, inBuf, 0,
                            (inLen - drop) * 2);
                    inLen -= drop;
                    inBase += drop;
                }
                if (inLen * 2 >= inBuf.length) {
                    float[] bigger = new float[inBuf.length * 2];
                    System.arraycopy(inBuf, 0, bigger, 0, inLen * 2);
                    inBuf = bigger;
                }
                int room = inBuf.length / 2 - inLen;
                float[] tmp = new float[Math.min(room, 4096) * 2];
                int n = source.read(tmp, Math.min(room, 4096));
                if (n <= 0) {
                    inEos = true;
                    totalIn = inBase + inLen;
                    break;
                }
                System.arraycopy(tmp, 0, inBuf, inLen * 2, n * 2);
                inLen += n;
            }
        }

        @Override
        public int read(float[] out, int want) throws Exception {
            int filled = 0;
            while (filled < want) {
                long centre = (long) Math.floor(srcPos);
                ensure(centre + 2);
                if (inEos && srcPos > totalIn - 1) {
                    break;
                }
                float frac = (float) (srcPos - centre);
                for (int ch = 0; ch < 2; ch++) {
                    out[filled * 2 + ch] = CrossfadeLogic.cubic(
                            sample(centre - 1, ch), sample(centre, ch),
                            sample(centre + 1, ch), sample(centre + 2, ch),
                            frac);
                }
                srcPos += step;
                filled++;
            }
            return filled;
        }

        @Override
        public void seekTo(long ms) {
            source.seekTo(ms);
            inBase = 0;
            inLen = 0;
            inEos = false;
            totalIn = -1;
            srcPos = 0;
        }

        @Override
        public void close() {
            source.close();
        }
    }

    private FrameSource wrapSource(DecoderSource decoder, int outputRate) {
        return decoder.sampleRate == outputRate
                ? decoder
                : new ResamplingSource(decoder, decoder.sampleRate, outputRate);
    }

    /** Mutable player-thread state shared with the crossfade step. */
    private static class PlayerState {
        FrameSource source;
        DecoderSource decoder;
        int index;
        long framesWritten = 0;
        long headBase = 0;
        long basePositionMs = 0;
    }

    private void decodeAndPlay(Track track, int index, int generation) {
        PlayerState state = new PlayerState();
        state.index = index;
        AudioTrack audioTrack = null;
        int outputRate = 0;
        try {
            state.decoder = new DecoderSource(track, generation);
            state.source = state.decoder;
            outputRate = state.decoder.sampleRate;
            publishTrackInfo(state.decoder);
            DspEngine.nativeSetSampleRate(outputRate);

            int minBuffer = AudioTrack.getMinBufferSize(outputRate,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
            int bufferSize = Math.max(minBuffer * 2, outputRate * 2 * 4 / 2);
            audioTrack = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(outputRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            audioTrack.play();

            float[] buffer = new float[1024 * 2];
            boolean finished = false;
            while (!finished && generation == playGeneration) {
                // Manual switch queued: crossfade into it (latest wins,
                // including one queued during a previous fade).
                int fadeIndex = pendingFadeIndex;
                if (fadeIndex >= 0) {
                    pendingFadeIndex = -1;
                    if (fadeIndex < playlist.size()
                            && fadeIndex != state.index) {
                        crossfadeTo(state, fadeIndex, generation,
                                outputRate, audioTrack);
                    }
                    continue;
                }

                if (playerPaused) {
                    audioTrack.pause();
                    while (playerPaused && generation == playGeneration
                            && seekRequestMs < 0) {
                        Thread.sleep(50);
                    }
                    if (generation != playGeneration) {
                        break;
                    }
                    if (seekRequestMs >= 0) {
                        applySeekTo(state, audioTrack);
                    }
                    if (!playerPaused) {
                        audioTrack.play();
                    }
                    continue;
                }

                if (seekRequestMs >= 0) {
                    applySeekTo(state, audioTrack);
                    if (!playerPaused) {
                        audioTrack.play();
                    }
                }

                int frames = state.source.read(buffer, 1024);
                if (generation != playGeneration) {
                    break;
                }
                if (frames <= 0) {
                    // End of stream: let the tail play out, unless a
                    // seek or manual switch arrives meanwhile.
                    while (generation == playGeneration
                            && seekRequestMs < 0 && pendingFadeIndex < 0
                            && playedFrames(audioTrack, state)
                                    < state.framesWritten) {
                        updatePosition(audioTrack, state, outputRate);
                        Thread.sleep(50);
                    }
                    if (generation != playGeneration) {
                        break;
                    }
                    if (pendingFadeIndex >= 0) {
                        // Fade in from the (silent) tail.
                        int target = pendingFadeIndex;
                        pendingFadeIndex = -1;
                        if (target < playlist.size()
                                && target != state.index) {
                            FrameSource oldSource = state.source;
                            state.source = null;
                            if (!crossfadeTo(state, target, generation,
                                    outputRate, audioTrack)) {
                                state.source = oldSource;
                                finished = true;
                            }
                        } else {
                            finished = true;
                        }
                    } else if (seekRequestMs >= 0) {
                        applySeekTo(state, audioTrack);
                        if (!playerPaused) {
                            audioTrack.play();
                        }
                    } else {
                        finished = true;
                    }
                    continue;
                }
                writeChunk(audioTrack, buffer, frames);
                state.framesWritten += frames;
                updatePosition(audioTrack, state, outputRate);
            }
            if (finished && generation == playGeneration) {
                finishFromThread(generation);
            }
        } catch (SecurityException e) {
            if (generation == playGeneration) {
                showError(R.string.error_file_gone);
                finishFromThread(generation);
            }
        } catch (Exception e) {
            if (generation == playGeneration) {
                showError(R.string.error_cannot_play);
                finishFromThread(generation);
            }
        } finally {
            if (audioTrack != null) {
                try {
                    audioTrack.pause();
                    audioTrack.flush();
                    audioTrack.release();
                } catch (Exception ignored) {
                }
            }
            if (state.decoder != null) {
                state.decoder.close();
            }
        }
    }

    private void publishTrackInfo(DecoderSource decoder) {
        currentSampleRate = decoder.sampleRate;
        currentChannels = decoder.channels;
        currentBitrate = decoder.bitrate;
        durationMs = decoder.durationMs;
    }

    private long playedFrames(AudioTrack audioTrack, PlayerState state) {
        return (audioTrack.getPlaybackHeadPosition() - state.headBase)
                & 0xFFFFFFFFL;
    }

    private void updatePosition(AudioTrack audioTrack, PlayerState state,
                                int outputRate) {
        positionMs = state.basePositionMs
                + playedFrames(audioTrack, state) * 1000 / outputRate;
    }

    private void applySeekTo(PlayerState state, AudioTrack audioTrack) {
        long targetMs = seekRequestMs;
        seekRequestMs = -1;
        if (state.source != null) {
            state.source.seekTo(targetMs);
        }
        audioTrack.pause();
        audioTrack.flush();
        state.basePositionMs = targetMs;
        state.framesWritten = 0;
        state.headBase = audioTrack.getPlaybackHeadPosition();
        positionMs = targetMs;
    }

    /** DSP (unless bypass) + volume/balance gain + blocking write. */
    private void writeChunk(AudioTrack audioTrack, float[] buffer, int frames) {
        if (!bypass) {
            DspEngine.nativeProcess(buffer, frames);
        }
        applyGain(buffer, frames);
        audioTrack.write(buffer, 0, frames * 2, AudioTrack.WRITE_BLOCKING);
    }

    /**
     * One-second equal-power crossfade from the current source
     * (may be null = silence after end of stream) into the target
     * track. On success the state adopts the new track and true is
     * returned. If the target cannot be opened, the old track keeps
     * playing untouched and false is returned. Pause freezes the
     * fade; a seek requested during the fade applies to the new
     * track right after adoption; another manual switch queued
     * during the fade runs as the next fade.
     */
    private boolean crossfadeTo(PlayerState state, int targetIndex,
                                int generation, int outputRate,
                                AudioTrack audioTrack) throws Exception {
        Track target = playlist.get(targetIndex);
        DecoderSource newDecoder;
        try {
            newDecoder = new DecoderSource(target, generation);
        } catch (SecurityException e) {
            showError(R.string.error_file_gone);
            return false;
        } catch (Exception e) {
            showError(R.string.error_cannot_play);
            return false;
        }
        FrameSource newSource = wrapSource(newDecoder, outputRate);
        FrameSource oldSource = state.source;
        DecoderSource oldDecoder = state.decoder;

        // The new track becomes current as the fade starts.
        publishTrackInfo(newDecoder);
        uiHandler.post(() -> {
            currentIndex = targetIndex;
            positionMs = 0;
            if (cassette != null) {
                cassette.setTitle(target.name);
                cassette.setProgress(0f);
            }
            refreshPlaylistUi();
            updateTransportUi();
        });

        int fadeFrames = outputRate; // 1 second
        int done = 0;
        float[] oldBuf = new float[1024 * 2];
        float[] newBuf = new float[1024 * 2];
        float[] mixBuf = new float[1024 * 2];
        while (done < fadeFrames && generation == playGeneration) {
            if (playerPaused) {
                audioTrack.pause();
                while (playerPaused && generation == playGeneration) {
                    Thread.sleep(50);
                }
                if (generation == playGeneration) {
                    audioTrack.play();
                }
                continue;
            }
            int chunk = Math.min(1024, fadeFrames - done);
            int oldFrames = oldSource != null ? oldSource.read(oldBuf, chunk) : 0;
            for (int i = oldFrames; i < chunk; i++) {
                oldBuf[i * 2] = 0f;
                oldBuf[i * 2 + 1] = 0f;
            }
            int newFrames = newSource.read(newBuf, chunk);
            for (int i = newFrames; i < chunk; i++) {
                newBuf[i * 2] = 0f;
                newBuf[i * 2 + 1] = 0f;
            }
            CrossfadeLogic.mix(oldBuf, newBuf, mixBuf, chunk,
                    done / (float) fadeFrames,
                    (done + chunk) / (float) fadeFrames);
            writeChunk(audioTrack, mixBuf, chunk);
            state.framesWritten += chunk;
            done += chunk;
            long buffered = state.framesWritten
                    - playedFrames(audioTrack, state);
            positionMs = Math.max(0,
                    (done - buffered) * 1000L / outputRate);
        }
        if (generation != playGeneration) {
            newDecoder.close();
            return false;
        }
        if (oldDecoder != null && oldDecoder != newDecoder) {
            oldDecoder.close();
        }
        state.source = newSource;
        state.decoder = newDecoder;
        state.index = targetIndex;
        long buffered = state.framesWritten - playedFrames(audioTrack, state);
        state.basePositionMs = Math.max(0,
                (done - buffered) * 1000L / outputRate);
        state.framesWritten = 0;
        state.headBase = audioTrack.getPlaybackHeadPosition();
        return true;
    }

    /**
     * Converts decoded PCM to interleaved float stereo in {@code out}.
     * Mono is duplicated; more than two channels keeps the first two.
     * Returns the number of frames written (capped at out capacity).
     */
    private int convertToStereoFloat(ByteBuffer buffer, int pcmEncoding,
                                     int channels, float[] out) {
        int maxFrames = out.length / 2;
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        int frames;
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            int totalSamples = buffer.remaining() / 4;
            frames = Math.min(totalSamples / channels, maxFrames);
            for (int i = 0; i < frames; i++) {
                int base = buffer.position() + i * channels * 4;
                float left = buffer.getFloat(base);
                float right = channels > 1 ? buffer.getFloat(base + 4) : left;
                out[i * 2] = left;
                out[i * 2 + 1] = right;
            }
        } else if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
            int totalSamples = buffer.remaining();
            frames = Math.min(totalSamples / channels, maxFrames);
            for (int i = 0; i < frames; i++) {
                int base = buffer.position() + i * channels;
                float left = ((buffer.get(base) & 0xFF) - 128) / 128f;
                float right = channels > 1
                        ? ((buffer.get(base + 1) & 0xFF) - 128) / 128f : left;
                out[i * 2] = left;
                out[i * 2 + 1] = right;
            }
        } else {
            // 16-bit PCM (default decoder output)
            int totalSamples = buffer.remaining() / 2;
            frames = Math.min(totalSamples / channels, maxFrames);
            for (int i = 0; i < frames; i++) {
                int base = buffer.position() + i * channels * 2;
                float left = buffer.getShort(base) / 32768f;
                float right = channels > 1 ? buffer.getShort(base + 2) / 32768f : left;
                out[i * 2] = left;
                out[i * 2 + 1] = right;
            }
        }
        return frames;
    }

    /** Volume (0..100 -> -40..+6 dB) and balance gain stage, clamped. */
    private void applyGain(float[] buffer, int frames) {
        double volumeDb = volumePercent <= 0 ? -60.0 : -40.0 + volumePercent * 0.46;
        double volumeGain = Math.pow(10.0, volumeDb / 20.0);
        double leftGain = volumeGain;
        double rightGain = volumeGain;
        if (balanceDb > 0) {
            leftGain *= Math.pow(10.0, -balanceDb / 20.0);
        } else if (balanceDb < 0) {
            rightGain *= Math.pow(10.0, balanceDb / 20.0);
        }
        for (int i = 0; i < frames; i++) {
            float left = (float) (buffer[i * 2] * leftGain);
            float right = (float) (buffer[i * 2 + 1] * rightGain);
            buffer[i * 2] = Math.max(-1f, Math.min(1f, left));
            buffer[i * 2 + 1] = Math.max(-1f, Math.min(1f, right));
        }
    }

    private void finishFromThread(int generation) {
        uiHandler.post(() -> onTrackFinished(generation));
    }

    private void showError(int stringRes) {
        uiHandler.post(() -> toast(getString(stringRes)));
    }
}
