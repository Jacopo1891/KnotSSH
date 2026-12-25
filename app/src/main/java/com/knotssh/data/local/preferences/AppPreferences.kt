package com.knotssh.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.knotssh.data.backup.BackupSettings
import com.knotssh.terminal.TerminalTheme
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "knotssh_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Static colour set, used when dynamic colour is off or unavailable. */
enum class AppPalette { KNOTSSH_RED, GOOGLE_BLUE }

/** How each server is drawn in the Home list. */
enum class ServerListStyle {
    /** Icon, name, account and host, last connection. */
    EXTENDED,

    /** Denser rows without icons: name and host only. */
    COMPACT
}

enum class TerminalFont { MONOSPACE, SANS_SERIF, SERIF }

/**
 * How unknown or changed SSH host keys are handled. Every option blocks on a changed key:
 * that is the signal of a man-in-the-middle, and no setting may silence it.
 */
enum class HostKeyPolicy {
    /** Refuse any host that is not already in the local known-hosts store. */
    STRICT,

    /** Show the fingerprint and let the user decide. */
    PROMPT,

    /** Silently trust the first key seen, but still block on a mismatch. */
    TRUST_ON_FIRST_USE
}

enum class BellMode { OFF, VIBRATE, SOUND }

/** How the server list is ordered inside each folder. */
enum class ServerSortMode { LAST_USED, NAME, ADDED, MANUAL }

data class SyncSettings(
    val enabled: Boolean = false,
    val targetUri: String? = null,
    val encryptedPassphrase: String? = null,
    val lastSyncMs: Long = 0L,
    val remoteStampMs: Long = 0L,
    val lastError: String? = null
) {
    val isConfigured: Boolean get() = targetUri != null && encryptedPassphrase != null
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val palette: AppPalette = AppPalette.KNOTSSH_RED,
    val amoledBlack: Boolean = false,
    val serverListStyle: ServerListStyle = ServerListStyle.EXTENDED
)

data class TerminalSettings(
    val fontSize: Int = Defaults.FONT_SIZE,
    val font: TerminalFont = TerminalFont.MONOSPACE,
    val theme: TerminalTheme = TerminalTheme.DARK,
    val ansiColorsEnabled: Boolean = true,
    val clickableUrls: Boolean = true,
    val scrollbackLines: Int = Defaults.SCROLLBACK,
    val autoSizePty: Boolean = true,
    val fallbackColumns: Int = Defaults.COLUMNS,
    val fallbackRows: Int = Defaults.ROWS,
    val cursorBlink: Boolean = true,
    val showQuickCommandsBar: Boolean = true,
    val showAccessoryBar: Boolean = true,
    val hapticFeedback: Boolean = true,
    val bellMode: BellMode = BellMode.VIBRATE,
    val keepScreenOn: Boolean = true,
    val autoShowKeyboard: Boolean = true,
    val swipeScrollsFullScreenApps: Boolean = true,
    val tapBackTerminatesSession: Boolean = false
)

data class ConnectionSettings(
    val keepAliveSeconds: Int = Defaults.KEEP_ALIVE_SECONDS,
    val connectTimeoutSeconds: Int = Defaults.CONNECT_TIMEOUT_SECONDS,
    val autoReconnect: Boolean = true,
    val autoReconnectAttempts: Int = Defaults.RECONNECT_ATTEMPTS,
    val compression: Boolean = false,
    val wakeLock: Boolean = true,
    val wakeLockMinutes: Int = Defaults.WAKE_LOCK_MINUTES,
    val foregroundNotification: Boolean = true,
    val maxSessions: Int = Defaults.MAX_SESSIONS,
    val closeOnExit: Boolean = true,
    val closeOnExitSeconds: Int = Defaults.CLOSE_ON_EXIT_SECONDS
)

data class SecuritySettings(
    val allowScreenshot: Boolean = false,
    val biometricEnabled: Boolean = false,
    val biometricGraceSeconds: Int = Defaults.BIOMETRIC_GRACE_SECONDS,
    val hostKeyPolicy: HostKeyPolicy = HostKeyPolicy.PROMPT,
    val maskSecretsInUi: Boolean = true,
    val verboseSshLogging: Boolean = false
)

object Defaults {
    const val FONT_SIZE = 13
    const val FONT_SIZE_MIN = 8
    const val FONT_SIZE_MAX = 28
    const val SCROLLBACK = 5_000
    const val SCROLLBACK_MIN = 500
    const val SCROLLBACK_MAX = 50_000
    const val COLUMNS = 80
    const val ROWS = 24
    const val KEEP_ALIVE_SECONDS = 30
    const val CONNECT_TIMEOUT_SECONDS = 30
    const val RECONNECT_ATTEMPTS = 3
    const val WAKE_LOCK_MINUTES = 30
    const val BIOMETRIC_GRACE_SECONDS = 60
    const val MAX_SESSIONS = 2
    const val MAX_SESSIONS_LIMIT = 15

    /** Above this, the memory and battery cost is worth telling the user about. */
    const val MAX_SESSIONS_ADVISED = 5
    const val CLOSE_ON_EXIT_SECONDS = 3
    const val CLOSE_ON_EXIT_SECONDS_MAX = 15
}

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PALETTE = stringPreferencesKey("palette")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val SERVER_LIST_STYLE = stringPreferencesKey("server_list_style")

        val TERMINAL_FONT_SIZE = intPreferencesKey("terminal_font_size")
        val TERMINAL_FONT = stringPreferencesKey("terminal_font")
        val TERMINAL_THEME = stringPreferencesKey("terminal_theme")
        val ANSI_COLORS = booleanPreferencesKey("ansi_colors")
        val CLICKABLE_URLS = booleanPreferencesKey("clickable_urls")
        val SCROLLBACK_LINES = intPreferencesKey("scrollback_lines")
        val AUTO_SIZE_PTY = booleanPreferencesKey("auto_size_pty")
        val FALLBACK_COLUMNS = intPreferencesKey("fallback_columns")
        val FALLBACK_ROWS = intPreferencesKey("fallback_rows")
        val CURSOR_BLINK = booleanPreferencesKey("cursor_blink")
        val SHOW_QUICK_COMMANDS = booleanPreferencesKey("show_quick_commands")
        val SHOW_ACCESSORY_BAR = booleanPreferencesKey("show_accessory_bar")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val BELL_MODE = stringPreferencesKey("bell_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_SHOW_KEYBOARD = booleanPreferencesKey("auto_show_keyboard")
        val SWIPE_SCROLLS_FULLSCREEN = booleanPreferencesKey("swipe_scrolls_fullscreen")
        val TAP_BACK_TERMINATES_SESSION = booleanPreferencesKey("tap_back_terminates_session")

        val KEEP_ALIVE_SECONDS = intPreferencesKey("keep_alive_seconds")
        val CONNECT_TIMEOUT_SECONDS = intPreferencesKey("connect_timeout_seconds")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_RECONNECT_ATTEMPTS = intPreferencesKey("auto_reconnect_attempts")
        val COMPRESSION = booleanPreferencesKey("compression")
        val WAKE_LOCK = booleanPreferencesKey("wake_lock")
        val WAKE_LOCK_MINUTES = intPreferencesKey("wake_lock_minutes")
        val FOREGROUND_NOTIFICATION = booleanPreferencesKey("foreground_notification")
        val MAX_SESSIONS = intPreferencesKey("max_sessions")
        val CLOSE_ON_EXIT = booleanPreferencesKey("close_on_exit")
        val CLOSE_ON_EXIT_SECONDS = intPreferencesKey("close_on_exit_seconds")

        val ALLOW_SCREENSHOT = booleanPreferencesKey("allow_screenshot")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val BIOMETRIC_GRACE_SECONDS = intPreferencesKey("biometric_grace_seconds")
        val HOST_KEY_POLICY = stringPreferencesKey("host_key_policy")
        val MASK_SECRETS = booleanPreferencesKey("mask_secrets_in_ui")
        val VERBOSE_SSH_LOGGING = booleanPreferencesKey("verbose_ssh_logging")

        val GOOGLE_DRIVE_SYNC = booleanPreferencesKey("google_drive_sync")
        val DIAGNOSTICS_VERBOSE = booleanPreferencesKey("diagnostics_verbose")
        val SERVER_SORT_MODE = stringPreferencesKey("server_sort_mode")
        val FOLDERS_ENABLED = booleanPreferencesKey("folders_enabled")

        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val SYNC_TARGET_URI = stringPreferencesKey("sync_target_uri")
        val SYNC_PASSPHRASE = stringPreferencesKey("sync_passphrase")
        val SYNC_LAST_MS = longPreferencesKey("sync_last_ms")
        val SYNC_REMOTE_STAMP = longPreferencesKey("sync_remote_stamp")
        val SYNC_LAST_ERROR = stringPreferencesKey("sync_last_error")

        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val LAST_SEEN_VERSION = stringPreferencesKey("welcome_seen_version")
    }

    /** DataStore surfaces read errors through the flow; fall back to defaults instead of crashing collectors. */
    private val prefs: Flow<Preferences> = context.dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

    val appearance: Flow<AppearanceSettings> = prefs.map { p ->
        AppearanceSettings(
            themeMode = p[Keys.THEME_MODE].toEnum(ThemeMode.SYSTEM),
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: true,
            palette = p[Keys.PALETTE].toEnum(AppPalette.KNOTSSH_RED),
            amoledBlack = p[Keys.AMOLED_BLACK] ?: false,
            serverListStyle = p[Keys.SERVER_LIST_STYLE].toEnum(ServerListStyle.EXTENDED)
        )
    }.distinctUntilChanged()

    val terminal: Flow<TerminalSettings> = prefs.map { p ->
        TerminalSettings(
            fontSize = (p[Keys.TERMINAL_FONT_SIZE] ?: Defaults.FONT_SIZE)
                .coerceIn(Defaults.FONT_SIZE_MIN, Defaults.FONT_SIZE_MAX),
            font = p[Keys.TERMINAL_FONT].toEnum(TerminalFont.MONOSPACE),
            theme = p[Keys.TERMINAL_THEME].toEnum(TerminalTheme.DARK),
            ansiColorsEnabled = p[Keys.ANSI_COLORS] ?: true,
            clickableUrls = p[Keys.CLICKABLE_URLS] ?: true,
            scrollbackLines = (p[Keys.SCROLLBACK_LINES] ?: Defaults.SCROLLBACK)
                .coerceIn(Defaults.SCROLLBACK_MIN, Defaults.SCROLLBACK_MAX),
            autoSizePty = p[Keys.AUTO_SIZE_PTY] ?: true,
            fallbackColumns = (p[Keys.FALLBACK_COLUMNS] ?: Defaults.COLUMNS).coerceIn(20, 500),
            fallbackRows = (p[Keys.FALLBACK_ROWS] ?: Defaults.ROWS).coerceIn(5, 200),
            cursorBlink = p[Keys.CURSOR_BLINK] ?: true,
            showQuickCommandsBar = p[Keys.SHOW_QUICK_COMMANDS] ?: true,
            showAccessoryBar = p[Keys.SHOW_ACCESSORY_BAR] ?: true,
            hapticFeedback = p[Keys.HAPTIC_FEEDBACK] ?: true,
            bellMode = p[Keys.BELL_MODE].toEnum(BellMode.VIBRATE),
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            autoShowKeyboard = p[Keys.AUTO_SHOW_KEYBOARD] ?: true,
            swipeScrollsFullScreenApps = p[Keys.SWIPE_SCROLLS_FULLSCREEN] ?: true,
            tapBackTerminatesSession = p[Keys.TAP_BACK_TERMINATES_SESSION] ?: false
        )
    }.distinctUntilChanged()

    val connection: Flow<ConnectionSettings> = prefs.map { p ->
        ConnectionSettings(
            keepAliveSeconds = (p[Keys.KEEP_ALIVE_SECONDS] ?: Defaults.KEEP_ALIVE_SECONDS).coerceIn(0, 600),
            connectTimeoutSeconds = (p[Keys.CONNECT_TIMEOUT_SECONDS] ?: Defaults.CONNECT_TIMEOUT_SECONDS).coerceIn(5, 120),
            autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
            autoReconnectAttempts = (p[Keys.AUTO_RECONNECT_ATTEMPTS] ?: Defaults.RECONNECT_ATTEMPTS).coerceIn(1, 10),
            compression = p[Keys.COMPRESSION] ?: false,
            wakeLock = p[Keys.WAKE_LOCK] ?: true,
            wakeLockMinutes = (p[Keys.WAKE_LOCK_MINUTES] ?: Defaults.WAKE_LOCK_MINUTES).coerceIn(5, 240),
            foregroundNotification = p[Keys.FOREGROUND_NOTIFICATION] ?: true,
            maxSessions = (p[Keys.MAX_SESSIONS] ?: Defaults.MAX_SESSIONS)
                .coerceIn(1, Defaults.MAX_SESSIONS_LIMIT),
            closeOnExit = p[Keys.CLOSE_ON_EXIT] ?: true,
            closeOnExitSeconds = (p[Keys.CLOSE_ON_EXIT_SECONDS] ?: Defaults.CLOSE_ON_EXIT_SECONDS)
                .coerceIn(1, Defaults.CLOSE_ON_EXIT_SECONDS_MAX)
        )
    }.distinctUntilChanged()

    val security: Flow<SecuritySettings> = prefs.map { p ->
        SecuritySettings(
            allowScreenshot = p[Keys.ALLOW_SCREENSHOT] ?: false,
            biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: false,
            biometricGraceSeconds = (p[Keys.BIOMETRIC_GRACE_SECONDS] ?: Defaults.BIOMETRIC_GRACE_SECONDS).coerceIn(0, 3600),
            hostKeyPolicy = p[Keys.HOST_KEY_POLICY].toEnum(HostKeyPolicy.PROMPT),
            maskSecretsInUi = p[Keys.MASK_SECRETS] ?: true,
            verboseSshLogging = p[Keys.VERBOSE_SSH_LOGGING] ?: false
        )
    }.distinctUntilChanged()

    val googleDriveSync: Flow<Boolean> = prefs
        .map { it[Keys.GOOGLE_DRIVE_SYNC] ?: false }
        .distinctUntilChanged()

    val diagnosticsVerbose: Flow<Boolean> = prefs
        .map { it[Keys.DIAGNOSTICS_VERBOSE] ?: false }
        .distinctUntilChanged()

    val serverSortMode: Flow<ServerSortMode> = prefs
        .map { it[Keys.SERVER_SORT_MODE].toEnum(ServerSortMode.LAST_USED) }
        .distinctUntilChanged()

    /** Turning folders off hides the grouping without discarding it. */
    val foldersEnabled: Flow<Boolean> = prefs
        .map { it[Keys.FOLDERS_ENABLED] ?: true }
        .distinctUntilChanged()

    val sync: Flow<SyncSettings> = prefs.map { p ->
        SyncSettings(
            enabled = p[Keys.SYNC_ENABLED] ?: false,
            targetUri = p[Keys.SYNC_TARGET_URI],
            encryptedPassphrase = p[Keys.SYNC_PASSPHRASE],
            lastSyncMs = p[Keys.SYNC_LAST_MS] ?: 0L,
            remoteStampMs = p[Keys.SYNC_REMOTE_STAMP] ?: 0L,
            lastError = p[Keys.SYNC_LAST_ERROR]
        )
    }.distinctUntilChanged()

    val autoUpdateCheck: Flow<Boolean> = prefs
        .map { it[Keys.AUTO_UPDATE_CHECK] ?: true }
        .distinctUntilChanged()

    /** Epoch millis of the last successful release check, used to throttle the startup one. */
    val lastUpdateCheck: Flow<Long> = prefs
        .map { it[Keys.LAST_UPDATE_CHECK] ?: 0L }
        .distinctUntilChanged()

    /** Version name for which the post-update welcome dialog was already shown. */
    val lastSeenVersion: Flow<String> = prefs
        .map { it[Keys.LAST_SEEN_VERSION].orEmpty() }
        .distinctUntilChanged()

    suspend fun setAutoUpdateCheck(value: Boolean) = put(Keys.AUTO_UPDATE_CHECK, value)
    suspend fun setLastUpdateCheck(value: Long) = put(Keys.LAST_UPDATE_CHECK, value)
    suspend fun setLastSeenVersion(value: String) = put(Keys.LAST_SEEN_VERSION, value)

    suspend fun setThemeMode(value: ThemeMode) = put(Keys.THEME_MODE, value.name)
    suspend fun setDynamicColor(value: Boolean) = put(Keys.DYNAMIC_COLOR, value)
    suspend fun setPalette(value: AppPalette) = put(Keys.PALETTE, value.name)
    suspend fun setAmoledBlack(value: Boolean) = put(Keys.AMOLED_BLACK, value)
    suspend fun setServerListStyle(value: ServerListStyle) =
        put(Keys.SERVER_LIST_STYLE, value.name)

    suspend fun setTerminalFontSize(value: Int) =
        put(Keys.TERMINAL_FONT_SIZE, value.coerceIn(Defaults.FONT_SIZE_MIN, Defaults.FONT_SIZE_MAX))

    suspend fun setTerminalFont(value: TerminalFont) = put(Keys.TERMINAL_FONT, value.name)
    suspend fun setTerminalTheme(value: TerminalTheme) = put(Keys.TERMINAL_THEME, value.name)
    suspend fun setAnsiColorsEnabled(value: Boolean) = put(Keys.ANSI_COLORS, value)
    suspend fun setClickableUrls(value: Boolean) = put(Keys.CLICKABLE_URLS, value)

    suspend fun setScrollbackLines(value: Int) =
        put(Keys.SCROLLBACK_LINES, value.coerceIn(Defaults.SCROLLBACK_MIN, Defaults.SCROLLBACK_MAX))

    suspend fun setAutoSizePty(value: Boolean) = put(Keys.AUTO_SIZE_PTY, value)
    suspend fun setFallbackColumns(value: Int) = put(Keys.FALLBACK_COLUMNS, value.coerceIn(20, 500))
    suspend fun setFallbackRows(value: Int) = put(Keys.FALLBACK_ROWS, value.coerceIn(5, 200))
    suspend fun setCursorBlink(value: Boolean) = put(Keys.CURSOR_BLINK, value)
    suspend fun setShowQuickCommandsBar(value: Boolean) = put(Keys.SHOW_QUICK_COMMANDS, value)
    suspend fun setShowAccessoryBar(value: Boolean) = put(Keys.SHOW_ACCESSORY_BAR, value)
    suspend fun setHapticFeedback(value: Boolean) = put(Keys.HAPTIC_FEEDBACK, value)
    suspend fun setBellMode(value: BellMode) = put(Keys.BELL_MODE, value.name)
    suspend fun setKeepScreenOn(value: Boolean) = put(Keys.KEEP_SCREEN_ON, value)
    suspend fun setAutoShowKeyboard(value: Boolean) = put(Keys.AUTO_SHOW_KEYBOARD, value)
    suspend fun setSwipeScrollsFullScreenApps(value: Boolean) =
        put(Keys.SWIPE_SCROLLS_FULLSCREEN, value)
    suspend fun setTapBackTerminatesSession(value: Boolean) =
        put(Keys.TAP_BACK_TERMINATES_SESSION, value)

    suspend fun setKeepAliveSeconds(value: Int) = put(Keys.KEEP_ALIVE_SECONDS, value.coerceIn(0, 600))
    suspend fun setConnectTimeoutSeconds(value: Int) = put(Keys.CONNECT_TIMEOUT_SECONDS, value.coerceIn(5, 120))
    suspend fun setAutoReconnect(value: Boolean) = put(Keys.AUTO_RECONNECT, value)
    suspend fun setAutoReconnectAttempts(value: Int) = put(Keys.AUTO_RECONNECT_ATTEMPTS, value.coerceIn(1, 10))
    suspend fun setCompression(value: Boolean) = put(Keys.COMPRESSION, value)
    suspend fun setWakeLock(value: Boolean) = put(Keys.WAKE_LOCK, value)
    suspend fun setWakeLockMinutes(value: Int) = put(Keys.WAKE_LOCK_MINUTES, value.coerceIn(5, 240))
    suspend fun setForegroundNotification(value: Boolean) = put(Keys.FOREGROUND_NOTIFICATION, value)

    suspend fun setMaxSessions(value: Int) =
        put(Keys.MAX_SESSIONS, value.coerceIn(1, Defaults.MAX_SESSIONS_LIMIT))

    suspend fun setCloseOnExit(value: Boolean) = put(Keys.CLOSE_ON_EXIT, value)
    suspend fun setCloseOnExitSeconds(value: Int) =
        put(Keys.CLOSE_ON_EXIT_SECONDS, value.coerceIn(1, Defaults.CLOSE_ON_EXIT_SECONDS_MAX))

    suspend fun setAllowScreenshot(value: Boolean) = put(Keys.ALLOW_SCREENSHOT, value)
    suspend fun setBiometricEnabled(value: Boolean) = put(Keys.BIOMETRIC_ENABLED, value)
    suspend fun setBiometricGraceSeconds(value: Int) = put(Keys.BIOMETRIC_GRACE_SECONDS, value.coerceIn(0, 3600))
    suspend fun setHostKeyPolicy(value: HostKeyPolicy) = put(Keys.HOST_KEY_POLICY, value.name)
    suspend fun setMaskSecretsInUi(value: Boolean) = put(Keys.MASK_SECRETS, value)
    suspend fun setVerboseSshLogging(value: Boolean) = put(Keys.VERBOSE_SSH_LOGGING, value)

    suspend fun setGoogleDriveSync(value: Boolean) = put(Keys.GOOGLE_DRIVE_SYNC, value)

    suspend fun setDiagnosticsVerbose(value: Boolean) = put(Keys.DIAGNOSTICS_VERBOSE, value)

    suspend fun setServerSortMode(value: ServerSortMode) = put(Keys.SERVER_SORT_MODE, value.name)

    suspend fun setFoldersEnabled(value: Boolean) = put(Keys.FOLDERS_ENABLED, value)

    suspend fun setSyncEnabled(value: Boolean) = put(Keys.SYNC_ENABLED, value)

    suspend fun setSyncTarget(uri: String?, encryptedPassphrase: String?) {
        context.dataStore.edit { p ->
            if (uri == null) p.remove(Keys.SYNC_TARGET_URI) else p[Keys.SYNC_TARGET_URI] = uri
            if (encryptedPassphrase == null) p.remove(Keys.SYNC_PASSPHRASE)
            else p[Keys.SYNC_PASSPHRASE] = encryptedPassphrase
        }
    }

    suspend fun setSyncOutcome(lastSyncMs: Long, remoteStampMs: Long, error: String?) {
        context.dataStore.edit { p ->
            p[Keys.SYNC_LAST_MS] = lastSyncMs
            p[Keys.SYNC_REMOTE_STAMP] = remoteStampMs
            if (error == null) p.remove(Keys.SYNC_LAST_ERROR) else p[Keys.SYNC_LAST_ERROR] = error
        }
    }

    suspend fun resetToDefaults() {
        context.dataStore.edit { it.clear() }
    }

    /** Written in one transaction so a half-restored configuration is never observable. */
    suspend fun restoreFromBackup(s: BackupSettings) {
        context.dataStore.edit { p ->
            p[Keys.THEME_MODE] = s.themeMode
            p[Keys.DYNAMIC_COLOR] = s.dynamicColor
            p[Keys.PALETTE] = s.palette
            p[Keys.AMOLED_BLACK] = s.amoledBlack
            p[Keys.SERVER_LIST_STYLE] = s.serverListStyle
            p[Keys.TERMINAL_FONT_SIZE] = s.terminalFontSize
            p[Keys.TERMINAL_FONT] = s.terminalFont
            p[Keys.TERMINAL_THEME] = s.terminalTheme
            p[Keys.ANSI_COLORS] = s.ansiColors
            p[Keys.CLICKABLE_URLS] = s.clickableUrls
            p[Keys.SCROLLBACK_LINES] = s.scrollbackLines
            p[Keys.AUTO_SIZE_PTY] = s.autoSizePty
            p[Keys.FALLBACK_COLUMNS] = s.fallbackColumns
            p[Keys.FALLBACK_ROWS] = s.fallbackRows
            p[Keys.CURSOR_BLINK] = s.cursorBlink
            p[Keys.SHOW_QUICK_COMMANDS] = s.showQuickCommandsBar
            p[Keys.SHOW_ACCESSORY_BAR] = s.showAccessoryBar
            p[Keys.HAPTIC_FEEDBACK] = s.hapticFeedback
            p[Keys.BELL_MODE] = s.bellMode
            p[Keys.KEEP_SCREEN_ON] = s.keepScreenOn
            p[Keys.AUTO_SHOW_KEYBOARD] = s.autoShowKeyboard
            p[Keys.SWIPE_SCROLLS_FULLSCREEN] = s.swipeScrollsFullScreenApps
            p[Keys.TAP_BACK_TERMINATES_SESSION] = s.tapBackTerminatesSession
            p[Keys.KEEP_ALIVE_SECONDS] = s.keepAliveSeconds
            p[Keys.CONNECT_TIMEOUT_SECONDS] = s.connectTimeoutSeconds
            p[Keys.AUTO_RECONNECT] = s.autoReconnect
            p[Keys.AUTO_RECONNECT_ATTEMPTS] = s.autoReconnectAttempts
            p[Keys.COMPRESSION] = s.compression
            p[Keys.WAKE_LOCK] = s.wakeLock
            p[Keys.WAKE_LOCK_MINUTES] = s.wakeLockMinutes
            p[Keys.FOREGROUND_NOTIFICATION] = s.foregroundNotification
            p[Keys.MAX_SESSIONS] = s.maxSessions
            p[Keys.CLOSE_ON_EXIT] = s.closeOnExit
            p[Keys.CLOSE_ON_EXIT_SECONDS] = s.closeOnExitSeconds
            p[Keys.ALLOW_SCREENSHOT] = s.allowScreenshot
            p[Keys.BIOMETRIC_ENABLED] = s.biometricEnabled
            p[Keys.BIOMETRIC_GRACE_SECONDS] = s.biometricGraceSeconds
            p[Keys.HOST_KEY_POLICY] = s.hostKeyPolicy
            p[Keys.MASK_SECRETS] = s.maskSecretsInUi
            p[Keys.VERBOSE_SSH_LOGGING] = s.verboseSshLogging
        }
    }

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }
}

private inline fun <reified E : Enum<E>> String?.toEnum(fallback: E): E =
    this?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback
