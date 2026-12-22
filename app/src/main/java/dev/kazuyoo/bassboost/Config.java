package dev.kazuyoo.bassboost;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persistent settings. Everything is loaded into memory once, so reads never touch the
 * database. Writes go through one background thread so the main thread is never blocked
 * by disk I/O. Keys unknown to this version are simply ignored.
 */
public class Config extends SQLiteOpenHelper {

    private static final String TAG        = "BassConfig";
    private static final String DB_NAME    = "config.db";
    private static final int    DB_VERSION = 1;

    /* default values */
    public static final int DEFAULT_BASS_ENABLED     = 1;
    public static final int DEFAULT_BASS_STRENGTH    = 1000; /* 0-1000 */
    public static final int DEFAULT_LOUDNESS_ENABLED = 1;
    public static final int DEFAULT_LOUDNESS_TARGET  = 0;    /* millibel (mB): 0 = no gain, 600 = +6 dB */
    public static final int DEFAULT_DP_ENABLED       = 1;    /* Dynamics Processing low-band boost */
    public static final int DEFAULT_DP_GAIN          = 6;    /* dB, 0-15 */

    /* New in v1.2. All three are inactive at their defaults, so an upgrade sounds exactly like v1.1.1. */
    public static final int DEFAULT_ADAPTIVE         = 0;    /* 1 = adapt to music volume */
    public static final int DEFAULT_DP_GAIN_MAX      = 6;    /* dB, bass gain at maximum volume (adaptive only) */
    public static final int DEFAULT_LOUDNESS_LOW     = 250;  /* mB, extra loudness at minimum volume (adaptive only) */
    public static final int DEFAULT_VOCAL_SMOOTH     = 0;    /* dB cut at 2-6 kHz, 0 = off */

    /* New in v1.2.1. Defaults reproduce v1.2 exactly. */
    public static final int DEFAULT_BASS_DEPTH       = 0;    /* %, share of the bass gain also applied below 60 Hz */
    public static final int DEFAULT_LIMITER_RELEASE  = 80;   /* ms, limiter release at quiet volume */

    /* New in v1.3. Default reproduces v1.2.1 exactly. */
    public static final int DEFAULT_BASS_LOW         = 0;    /* dB, extra bass at minimum volume (adaptive only) */

    /* New in v1.3.1. Default reproduces v1.3 exactly (150-300 Hz gets 60% of the bass gain). */
    public static final int DEFAULT_BASS_BODY        = 60;   /* %, share of the bass gain applied at 150-300 Hz */

    /* New in v1.3.2. Default reproduces v1.3.1 exactly (effects apply to every output). */
    public static final int DEFAULT_SPEAKER_ONLY     = 0;    /* 1 = bypass all effects on headphones, Bluetooth, USB */

    /* New in v1.3.3. Default reproduces v1.3.2 exactly. */
    public static final int DEFAULT_TREBLE_CUT       = 0;    /* dB cut above 6 kHz (hiss, "cess cess"), 0 = off */

    /* New in v1.3.4. Default reproduces v1.3.3 exactly. */
    public static final int DEFAULT_KNEE             = 60;   /* %, music volume where the adaptive taper starts (20-90) */

    /* New in v1.5: tell the app what the vendor equalizer (DTS) does after it. Defaults = off. */
    public static final int DEFAULT_DTS_LOW          = 0;    /* dB the vendor EQ boosts at 100-300 Hz (0-10) */
    public static final int DEFAULT_DTS_MID          = 0;    /* dB the vendor EQ cuts at 1-3 kHz (0-8) */

    /* New in v1.6: volume-aware tone control. Defaults = off (0 dB). */
    public static final int DEFAULT_TONE_BASS        = 0;    /* dB, -6..+6 */
    public static final int DEFAULT_TONE_TREBLE      = 0;    /* dB, -6..+6 */

    /* New in v1.7. Default = off. */
    public static final int DEFAULT_MUD_CUT          = 0;    /* dB cut at 150-300 Hz against a boomy, muffled sound (0-8) */

    /* New in v1.2.8. Default = off. */
    public static final int DEFAULT_TREBLE_HIGH      = 0;    /* extra dB cut above 2 kHz at maximum volume (0-8) */

    /* New in v1.2.9. Default = the filter used so far. Not part of any preset. */
    public static final int DEFAULT_DP_MODE          = 0;    /* 0 = frequency resolution, 1 = time resolution */

    /* New in v1.3.6. Default = off (loudness fades to 0 at maximum volume, as before). */
    public static final int DEFAULT_LOUDNESS_HIGH    = 0;    /* mB of loudness kept at maximum volume (0-500) */

    /* New in v1.3.7. Default = off. */
    public static final int DEFAULT_VOCAL_BODY       = 0;    /* dB lift at 300-2000 Hz only (0-6): fuller vocals */

    /* New in v1.3.8. Default = off. */
    public static final int DEFAULT_HIGH_BODY        = 0;    /* dB at 150-300 Hz at maximum volume (0-10) */

    private boolean mFresh = false; /* true when the database was created by this run */

    private final Map<String, Integer> mCache = new ConcurrentHashMap<>();
    private final ExecutorService      mIo    = Executors.newSingleThreadExecutor();

    public Config(Context ctx) {
        super(ctx, DB_NAME, null, DB_VERSION);
        load();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        mFresh = true;
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS settings (" +
            "  key   TEXT PRIMARY KEY," +
            "  value TEXT NOT NULL" +
            ")"
        );
        insert(db, "bass_enabled",     DEFAULT_BASS_ENABLED);
        insert(db, "bass_strength",    DEFAULT_BASS_STRENGTH);
        insert(db, "loudness_enabled", DEFAULT_LOUDNESS_ENABLED);
        insert(db, "loudness_target",  DEFAULT_LOUDNESS_TARGET);
        insert(db, "dp_enabled",       DEFAULT_DP_ENABLED);
        insert(db, "dp_gain",          DEFAULT_DP_GAIN);
        insert(db, "adaptive",         DEFAULT_ADAPTIVE);
        insert(db, "dp_gain_max",      DEFAULT_DP_GAIN_MAX);
        insert(db, "loudness_low",     DEFAULT_LOUDNESS_LOW);
        insert(db, "vocal_smooth",     DEFAULT_VOCAL_SMOOTH);
        insert(db, "bass_depth",       DEFAULT_BASS_DEPTH);
        insert(db, "limiter_release",  DEFAULT_LIMITER_RELEASE);
        insert(db, "bass_low",         DEFAULT_BASS_LOW);
        insert(db, "bass_body",        DEFAULT_BASS_BODY);
        insert(db, "speaker_only",     DEFAULT_SPEAKER_ONLY);
        insert(db, "treble_cut",       DEFAULT_TREBLE_CUT);
        insert(db, "knee",             DEFAULT_KNEE);
        insert(db, "dts_low",          DEFAULT_DTS_LOW);
        insert(db, "dts_mid",          DEFAULT_DTS_MID);
        insert(db, "tone_bass",        DEFAULT_TONE_BASS);
        insert(db, "tone_treble",      DEFAULT_TONE_TREBLE);
        insert(db, "mud_cut",          DEFAULT_MUD_CUT);
        insert(db, "treble_high",      DEFAULT_TREBLE_HIGH);
        insert(db, "dp_mode",          DEFAULT_DP_MODE);
        insert(db, "loudness_high",    DEFAULT_LOUDNESS_HIGH);
        insert(db, "vocal_body",       DEFAULT_VOCAL_BODY);
        insert(db, "high_body",        DEFAULT_HIGH_BODY);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    private void insert(SQLiteDatabase db, String key, int value) {
        ContentValues cv = new ContentValues();
        cv.put("key", key);
        cv.put("value", String.valueOf(value));
        db.insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void load() {
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery("SELECT key, value FROM settings", null)) {
                while (c.moveToNext()) {
                    try {
                        mCache.put(c.getString(0), Integer.parseInt(c.getString(1)));
                    } catch (NumberFormatException ignored) {}
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "load failed, using defaults: " + e);
        }
    }

    /** True on the very first run after a fresh install (not after an update). */
    public boolean isFreshInstall() {
        return mFresh;
    }

    /** Returns the stored value, or {@code def} if the key is missing. Never blocks on disk. */
    public int get(String key, int def) {
        Integer v = mCache.get(key);
        return v != null ? v : def;
    }

    /** Updates memory immediately and persists in the background. */
    public void set(String key, int value) {
        mCache.put(key, value);
        mIo.execute(() -> {
            try {
                SQLiteDatabase db = getWritableDatabase();
                ContentValues cv = new ContentValues();
                cv.put("key", key);
                cv.put("value", String.valueOf(value));
                /* REPLACE so keys missing from databases created by older versions get stored */
                db.insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Exception e) {
                Log.e(TAG, "persist failed (" + key + "): " + e);
            }
        });
    }

    /** Lets queued writes finish, then stops the writer thread. */
    public void shutdown() {
        mIo.shutdown();
    }
}
