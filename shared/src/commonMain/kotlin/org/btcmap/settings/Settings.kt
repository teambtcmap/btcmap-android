package org.btcmap.settings

import kotlin.concurrent.Volatile
import org.btcmap.platform.PlatformLock
import org.btcmap.platform.ioDispatcher
import org.btcmap.platform.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.btcmap.db.Database
import org.btcmap.db.table.user.User

/**
 * Key of the session token in the app database.
 *
 * The token is stored in plaintext on purpose. The database is private to the
 * app (or readable on a rooted device), Android Keystore encryption was dropped
 * for reliability, and backups are disabled (`allowBackup="false"` plus the
 * `res/xml/backup_rules.xml` that excludes every domain), so the token is not
 * copied off the device. Never log it, and send it only to the configured API
 * host (see `TokenSettingInterceptor`).
 */
const val KEY_AUTH_TOKEN = "auth_token"

private const val KEY_LEGACY_IMPORTED = "legacy_prefs_imported"

/**
 * Prefix used by a build that encrypted the session token with the Android
 * Keystore. Such a value can no longer be decrypted, so it is dropped on import
 * and the user is asked to sign in again.
 */
private const val LEGACY_ENCRYPTED_PREFIX = "enc:v1:"

/**
 * Settings backed by the app database instead of SharedPreferences, so they can
 * be changed in the same transaction as the other rows they belong with (for
 * example the stored session token and the cached user).
 *
 * Values are cached in memory so main-thread reads never touch the database:
 * the cache is loaded from the database on first access and every write updates
 * the cache synchronously while persisting in the background. Callers that need
 * the write to be durable before continuing (sign-in and sign-out) use
 * [replaceSession], [clearSession] and [clearSessionIfTokenMatches], which write
 * within a transaction while holding [sessionLock].
 */
class Settings(
    private val dbProvider: () -> Database,
    private val legacyValues: () -> Map<String, Any?>,
    private val clearLegacyValues: (Set<String>) -> Unit = {},
) {
    /** Protects [cache] and [sessionToken]; held only for quick in-memory reads and writes. */
    private val lock = PlatformLock()

    /**
     * Serializes the session mutations ([replaceSession], [clearSession],
     * [clearSessionIfTokenMatches] and [setAuthTokenForTesting]) so their compare
     * and write steps cannot interleave. It is separate from [lock] so that the
     * database transaction of a session write does not block main-thread setting
     * reads, which only take [lock]. Lock ordering is always [sessionMutex] then
     * [lock].
     */
    private val sessionMutex = Mutex()

    /** Serializes loading the cache from the database. */
    private val loadMutex = Mutex()

    private val cache = HashMap<String, String>()
    private val writeScope = CoroutineScope(SupervisorJob() + ioDispatcher.limitedParallelism(1))

    @Volatile
    private var boundDb: Database? = null

    /**
     * In-memory copy of the stored session token, kept in sync by the session
     * methods and by [ensureLoaded]. It is read by [authToken]/[authorized] on
     * the main thread, so unlike the other settings it must never trigger a
     * database load.
     */
    @Volatile
    var sessionToken: String? = null
        private set

    /**
     * Returns the database the cache is loaded from, loading it first when it has
     * not been loaded yet or the provider now returns a different database.
     */
    private suspend fun ensureLoaded(): Database {
        val db = dbProvider()
        lock.withLock { if (boundDb === db) return db }

        loadMutex.withLock {
            lock.withLock { if (boundDb === db) return db }

            importLegacy(db)
            val values = db.preference.selectAll()
            lock.withLock {
                cache.clear()
                cache.putAll(values)
                sessionToken = values[KEY_AUTH_TOKEN]
                boundDb = db
            }
        }
        return db
    }

    /**
     * Loads the settings into the in-memory cache. Called from
     * `Application.onCreate` so the session token is in the cache before any
     * screen reads it; that call therefore opens the database on the main
     * thread, accepting the one-time open (and any pending schema migration)
     * in exchange for never reporting a signed-in user as signed out.
     */
    suspend fun preload() {
        ensureLoaded()
    }

    /**
     * Copies the settings written by older app versions into the database once,
     * so an upgrade keeps the user's configuration and session. The imported
     * legacy values are then removed so no copy is left behind.
     */
    private suspend fun importLegacy(db: Database) {
        if (db.preference.select(KEY_LEGACY_IMPORTED) != null) return

        // If the legacy values cannot be read, leave the import unmarked so the
        // migration is retried on a later start instead of being permanently
        // skipped. (Within this process the cache is already bound, so the
        // retry happens when a new Settings instance loads the database.)
        val values = try {
            legacyValues()
        } catch (e: Exception) {
            return
        }
        val imported = mutableSetOf<String>()
        db.transaction {
            for ((key, value) in values) {
                val text = when (value) {
                    is String -> value
                    is Boolean, is Int, is Long, is Float -> value.toString()
                    else -> continue
                }
                if (key == KEY_AUTH_TOKEN && text.startsWith(LEGACY_ENCRYPTED_PREFIX)) {
                    // The token can no longer be decrypted, so there is no usable
                    // session. Drop the cached account too instead of leaving it
                    // behind while signed out.
                    db.user.delete()
                } else {
                    db.preference.upsert(key, text)
                }
                imported += key
            }
            db.preference.upsert(KEY_LEGACY_IMPORTED, "true")
        }
        // Only remove the keys that were read, including the unusable encrypted
        // token, so unsupported legacy values are not silently dropped.
        clearLegacyValues(imported)
    }

    fun getString(key: String, default: String?): String? {
        val stored = lock.withLock { cache[key] }
        return stored ?: default
    }

    fun getBoolean(key: String, default: Boolean): Boolean {
        return getString(key, null)?.toBooleanStrictOrNull() ?: default
    }

    fun getInt(key: String, default: Int): Int {
        return getString(key, null)?.toIntOrNull() ?: default
    }

    /**
     * Returns the stored [key] parsed as an Int, or null when it is absent or
     * cannot be parsed. Unlike [getInt] this lets a caller tell "no value" from
     * a stored value that happens to equal any default it would otherwise use.
     */
    fun getIntOrNull(key: String): Int? {
        return getString(key, null)?.toIntOrNull()
    }

    fun getFloat(key: String, default: Float): Float {
        return getString(key, null)?.toFloatOrNull() ?: default
    }

    fun putString(key: String, value: String?) {
        val db = boundDb ?: dbProvider()
        lock.withLock {
            if (value == null) cache.remove(key) else cache[key] = value
        }
        writeScope.launch {
            db.connect()
            if (value == null) db.preference.delete(key) else db.preference.upsert(key, value)
        }
    }

    /**
     * Stores several values as one transaction: on the browser every standalone
     * write is its own commit to the file system, which costs tens of
     * milliseconds each.
     */
    fun putAll(values: Map<String, String?>) {
        if (values.isEmpty()) return
        val db = boundDb ?: dbProvider()
        lock.withLock {
            values.forEach { (key, value) ->
                if (value == null) cache.remove(key) else cache[key] = value
            }
        }
        writeScope.launch {
            db.connect()
            db.transaction {
                values.forEach { (key, value) ->
                    if (value == null) db.preference.delete(key) else db.preference.upsert(key, value)
                }
            }
        }
    }

    fun putInt(key: String, value: Int?) {
        putString(key, value?.toString())
    }

    fun putBoolean(key: String, value: Boolean) {
        putString(key, value.toString())
    }

    fun putFloat(key: String, value: Float) {
        putString(key, value.toString())
    }

    /**
     * Atomically stores [token] together with [user], so a session can never be
     * left half written. Passing a null [token] clears the session.
     *
     * The transaction and the cache update are serialized by [sessionLock], which
     * is also held by [clearSessionIfTokenMatches], so a rejected token from an
     * older session can never clear the session stored here. [lock] is taken only
     * to update the in-memory cache, so the database work does not block
     * main-thread setting reads. Runs synchronously, so call it off the main
     * thread.
     */
    suspend fun replaceSession(db: Database, token: String?, user: User?) {
        ensureLoaded()
        sessionMutex.withLock {
            db.transaction {
                if (token == null) {
                    db.preference.delete(KEY_AUTH_TOKEN)
                } else {
                    db.preference.upsert(KEY_AUTH_TOKEN, token)
                }
                db.user.delete()
                // Notes are private to a session, so they never outlive it: a
                // new sign-in and a sign-out both drop the cached notes.
                db.note.deleteAll()
                if (user != null) db.user.insert(user)
            }
            lock.withLock {
                if (token == null) cache.remove(KEY_AUTH_TOKEN) else cache[KEY_AUTH_TOKEN] = token
                sessionToken = token
            }
        }
    }

    /**
     * Atomically clears the stored session token and the cached user. Runs
     * synchronously, so call it off the main thread.
     */
    suspend fun clearSession(db: Database) {
        ensureLoaded()
        sessionMutex.withLock {
            db.transaction {
                db.preference.delete(KEY_AUTH_TOKEN)
                db.user.delete()
                // Notes are private to a session, so they never outlive it.
                db.note.deleteAll()
            }
            lock.withLock {
                cache.remove(KEY_AUTH_TOKEN)
                sessionToken = null
            }
        }
    }

    /**
     * Clears the stored session token and cached user only while the stored
     * token still equals [expected]. The comparison and the clear run under
     * [sessionLock], the same lock as [replaceSession], so a late rejected
     * request from an old session can never sign out an account that was signed
     * in again in the meantime. [lock] is taken only to read and update the
     * in-memory cache.
     *
     * Returns true when the session was cleared. Runs synchronously, so call it
     * off the main thread.
     */
    suspend fun clearSessionIfTokenMatches(db: Database, expected: String): Boolean {
        ensureLoaded()
        sessionMutex.withLock {
            if (lock.withLock { cache[KEY_AUTH_TOKEN] } != expected) return false

            db.transaction {
                db.preference.delete(KEY_AUTH_TOKEN)
                db.user.delete()
                // Notes are private to a session, so they never outlive it.
                db.note.deleteAll()
            }
            lock.withLock {
                cache.remove(KEY_AUTH_TOKEN)
                sessionToken = null
            }
            return true
        }
    }

    /**
     * Stores [token] without touching the cached user, keeping the in-memory
     * cache and the database in sync. Only for tests that need to set up a
     * particular session state; production code must use [replaceSession] so the
     * token and the cached account stay consistent.
     */
    suspend fun setAuthTokenForTesting(token: String?) {
        ensureLoaded()
        val db = dbProvider()
        sessionMutex.withLock {
            if (token == null) {
                db.preference.delete(KEY_AUTH_TOKEN)
            } else {
                db.preference.upsert(KEY_AUTH_TOKEN, token)
            }
            lock.withLock {
                if (token == null) cache.remove(KEY_AUTH_TOKEN) else cache[KEY_AUTH_TOKEN] = token
                sessionToken = token
            }
        }
    }

    /** Drops the cached values and stored settings, reloading them on next use. */
    suspend fun clearForTesting() {
        ensureLoaded()
        try {
            dbProvider().preference.deleteAll()
        } finally {
            // The in-memory state is dropped even when the database cannot be
            // reached, so a test that deliberately breaks the database still
            // starts its next case from a clean cache.
            lock.withLock {
                cache.clear()
                sessionToken = null
            }
            boundDb = null
        }
    }
}
