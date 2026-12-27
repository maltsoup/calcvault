package io.github.maltsoup.calcvault.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

enum class VaultItemType { IMAGE, VIDEO, FILE }

data class VaultItem(
    val id: String,
    val type: VaultItemType,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAt: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class CalcHistoryEntry(val expression: String, val result: String)

sealed interface UnlockResult {
    data object Success : UnlockResult
    /** The activity went to the background while the PIN was being checked; try again. */
    data object Cancelled : UnlockResult
    data class WrongPin(val attemptsLeft: Int) : UnlockResult
    data class LockedOut(val millisRemaining: Long) : UnlockResult
}

/**
 * Owns the in-memory master key and all encrypted vault I/O.
 *
 * The master key exists in memory only while unlocked and is zeroed on [lock]. Keys are
 * reference-counted through [withKey]: if the vault locks while a background encryption is
 * still running, that operation finishes consistently with the old key, and the key bytes are
 * zeroed as soon as the last in-flight operation releases them.
 *
 * [lifecycleEpoch] invalidates pending unlock attempts when the app goes to the background,
 * so a slow PBKDF2 check can never pop the vault open after [lock] was called.
 *
 * UI-facing state ([unlocked], [items], [themeMode], [angleDegrees]) is Compose snapshot
 * state; public suspend functions are called from the main dispatcher.
 */
class VaultRepository(context: Context) {

    private val app: Context = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val throttle = PinThrottle()

    var unlocked by mutableStateOf(false)
        private set

    val items = mutableStateListOf<VaultItem>()

    var themeMode by mutableStateOf(loadThemeMode())
        private set

    /** Calculator angle unit; kept on the calculator side of the disguise. */
    var angleDegrees by mutableStateOf(prefs.getBoolean(KEY_ANGLE_DEGREES, true))
        private set

    // All fields below are confined to the main thread.
    private var masterKey: ByteArray? = null
    private var activeKeyOps = 0
    private val pendingWipes = mutableListOf<ByteArray>()
    private var lifecycleEpoch = 0L

    init {
        throttle.restore(
            prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            prefs.getLong(KEY_LOCKED_UNTIL, 0L),
        )
        // A stale lockout must not block the very first attempt after a restart.
        if (throttle.status() is PinThrottle.Status.Ready) persistThrottle()
    }

    // ---------------------------------------------------------------------------------------------
    // PIN / session lifecycle
    // ---------------------------------------------------------------------------------------------

    fun hasPin(): Boolean = VaultCrypto.hasPin(app)

    fun cooldownRemainingMs(): Long {
        val status = throttle.status()
        return if (status is PinThrottle.Status.LockedOut) status.millisRemaining else 0L
    }

    suspend fun createPin(pin: String): Boolean {
        if (unlocked) return false
        val epoch = lifecycleEpoch
        val key = withContext(Dispatchers.IO) { VaultCrypto.createPin(app, pin) } ?: return false
        if (epoch != lifecycleEpoch) {
            // Backgrounded mid-creation: the PIN is saved, but require it to open the vault.
            VaultCrypto.wipe(key)
            return true
        }
        val loaded = try {
            loadIndex(key)
        } catch (e: CancellationException) {
            VaultCrypto.wipe(key)
            throw e
        }
        if (epoch != lifecycleEpoch) {
            VaultCrypto.wipe(key)
            return true
        }
        acceptUnlocked(key)
        items.clear()
        items.addAll(loaded)
        throttle.registerSuccess()
        persistThrottle()
        return true
    }

    suspend fun attemptUnlock(pin: String): UnlockResult {
        if (unlocked) return UnlockResult.Success
        if (!hasPin()) return UnlockResult.WrongPin(PinThrottle.MAX_ATTEMPTS)
        val status = throttle.status()
        if (status is PinThrottle.Status.LockedOut) return UnlockResult.LockedOut(status.millisRemaining)

        val epoch = lifecycleEpoch
        val key = withContext(Dispatchers.IO) { VaultCrypto.unlock(app, pin) }
        if (epoch != lifecycleEpoch) {
            key?.let(VaultCrypto::wipe)
            return UnlockResult.Cancelled
        }
        if (key == null) {
            return when (val after = throttle.registerFailure()) {
                is PinThrottle.Status.WrongPin -> {
                    persistThrottle()
                    UnlockResult.WrongPin(after.attemptsLeft)
                }
                is PinThrottle.Status.LockedOut -> {
                    persistThrottle()
                    UnlockResult.LockedOut(after.millisRemaining)
                }
                PinThrottle.Status.Ready -> UnlockResult.WrongPin(0)
            }
        }

        val loaded = try {
            loadIndex(key)
        } catch (e: CancellationException) {
            VaultCrypto.wipe(key)
            throw e
        }
        if (epoch != lifecycleEpoch) {
            VaultCrypto.wipe(key)
            return UnlockResult.Cancelled
        }

        throttle.registerSuccess()
        persistThrottle()
        acceptUnlocked(key)
        items.clear()
        items.addAll(loaded)
        return UnlockResult.Success
    }

    private fun acceptUnlocked(key: ByteArray) {
        masterKey?.let { old ->
            if (activeKeyOps == 0) VaultCrypto.wipe(old) else pendingWipes.add(old)
        }
        masterKey = key
        unlocked = true
    }

    /**
     * Locks the vault immediately: invalidates pending unlocks, drops the master key (or defers
     * wiping it until in-flight I/O releases it), clears cached items and decrypted temp files.
     */
    fun lock() {
        lifecycleEpoch++
        val key = masterKey
        masterKey = null
        unlocked = false
        items.clear()
        if (key != null) {
            if (activeKeyOps == 0) VaultCrypto.wipe(key) else pendingWipes.add(key)
        }
        runCatching { tempDir().listFiles()?.forEach { it.deleteRecursively() } }
    }

    suspend fun changePin(currentPin: String, newPin: String): Boolean {
        if (!unlocked) return false
        val epoch = lifecycleEpoch
        val ok = withContext(Dispatchers.IO) { VaultCrypto.changePin(app, currentPin, newPin) }
        if (ok && epoch == lifecycleEpoch) {
            throttle.registerSuccess()
            persistThrottle()
        }
        return ok
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun updateAngleDegrees(degrees: Boolean) {
        angleDegrees = degrees
        prefs.edit().putBoolean(KEY_ANGLE_DEGREES, degrees).apply()
    }

    private fun loadThemeMode(): ThemeMode = runCatching {
        ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
    }.getOrDefault(ThemeMode.SYSTEM)

    private fun persistThrottle() {
        val snap = throttle.snapshot()
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, snap.failedAttempts)
            .putLong(KEY_LOCKED_UNTIL, snap.lockedUntil)
            .apply()
    }

    /**
     * Runs [block] on [Dispatchers.IO] with the current master key. Returns null when locked.
     * If [lock] runs meanwhile, the key stays usable for the in-flight block and is zeroed as
     * soon as the last block finishes.
     */
    private suspend fun <T> withKey(block: (ByteArray) -> T): T? {
        val key = masterKey ?: return null
        activeKeyOps++
        return try {
            withContext(Dispatchers.IO) { block(key) }
        } finally {
            activeKeyOps--
            if (activeKeyOps == 0 && pendingWipes.isNotEmpty()) {
                pendingWipes.forEach(VaultCrypto::wipe)
                pendingWipes.clear()
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Calculator history (not secret; stored separately from vault contents)
    // ---------------------------------------------------------------------------------------------

    fun loadHistory(): List<CalcHistoryEntry> = runCatching {
        val array = JSONArray(prefs.getString(KEY_HISTORY, "[]"))
        (0 until array.length()).map { i ->
            val entry = array.getJSONArray(i)
            CalcHistoryEntry(entry.getString(0), entry.getString(1))
        }
    }.getOrDefault(emptyList())

    fun saveHistory(entries: List<CalcHistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX_HISTORY).forEach { entry ->
            array.put(JSONArray().put(entry.expression).put(entry.result))
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    // ---------------------------------------------------------------------------------------------
    // Import
    // ---------------------------------------------------------------------------------------------

    /**
     * Copies [uri]'s content into the vault, encrypting it on the fly. Returns true when the
     * item was stored and the encrypted index was updated.
     */
    suspend fun importUri(uri: Uri, type: VaultItemType): Boolean {
        val key = masterKey ?: return false
        if (!unlocked) return false

        val item = withKey { k -> runCatching { importBlocking(uri, type, k) }.getOrNull() } ?: return false
        if (!unlocked || masterKey !== key) {
            // Locked while importing: never publish an item encrypted with a retired key.
            withContext(NonCancellable + Dispatchers.IO) { deleteFiles(item.id) }
            return false
        }

        items.add(0, item)
        val snapshot = items.toList()
        val saved = withKey { k ->
            runCatching {
                writeIndex(snapshot, k)
                true
            }.getOrDefault(false)
        } ?: false

        if (!saved) {
            items.removeAll { it.id == item.id }
            withContext(NonCancellable + Dispatchers.IO) { deleteFiles(item.id) }
        }
        return saved
    }

    private fun importBlocking(uri: Uri, type: VaultItemType, key: ByteArray): VaultItem {
        val resolver = app.contentResolver
        var name: String? = null
        var declaredSize = -1L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) declaredSize = cursor.getLong(sizeIndex)
                }
            }
        }
        val displayName = (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file").take(180)
        val mime = resolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(displayName.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

        val id = UUID.randomUUID().toString()
        ensureDirs()
        val blob = File(blobDir(), "$id.bin")
        try {
            val input = resolver.openInputStream(uri) ?: error("Cannot open source")
            input.use { source ->
                FileOutputStream(blob).use { out ->
                    VaultCrypto.encryptStream(source, out, key)
                }
            }
            if (blob.length() <= FILE_OVERHEAD) error("Source file is empty")

            var width = 0
            var height = 0
            var duration = 0L
            var thumb: ByteArray? = null

            when (type) {
                VaultItemType.IMAGE -> {
                    val meta = runCatching { imageMetaAndThumb(uri) }.getOrNull()
                    if (meta != null) {
                        width = meta.width
                        height = meta.height
                        thumb = meta.thumb
                    }
                }
                VaultItemType.VIDEO -> {
                    val meta = runCatching { videoMetaAndThumb(blob, id, key) }.getOrNull()
                    if (meta != null) {
                        width = meta.width
                        height = meta.height
                        duration = meta.durationMs
                        thumb = meta.thumb
                    }
                }
                VaultItemType.FILE -> Unit
            }
            if (thumb != null) {
                File(thumbDir(), "$id.thumb").writeBytes(VaultCrypto.encryptBytes(thumb, key))
            }

            val size = if (declaredSize > 0) declaredSize else (blob.length() - FILE_OVERHEAD).coerceAtLeast(0)
            return VaultItem(
                id = id,
                type = type,
                displayName = displayName,
                mimeType = mime,
                sizeBytes = size,
                addedAt = System.currentTimeMillis(),
                width = width,
                height = height,
                durationMs = duration,
            )
        } catch (e: Exception) {
            deleteFiles(id)
            throw e
        }
    }

    private data class ImageMeta(val thumb: ByteArray?, val width: Int, val height: Int)
    private data class VideoMeta(val thumb: ByteArray?, val width: Int, val height: Int, val durationMs: Long)

    private fun imageMetaAndThumb(uri: Uri): ImageMeta? {
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        val width = bounds.outWidth
        val height = bounds.outHeight
        var thumb: ByteArray? = null
        if (width > 0 && height > 0) {
            var sample = 1
            while (max(width, height) / (sample * 2) >= THUMB_MAX) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (decoded != null) {
                thumb = runCatching {
                    val scaled = scaleDown(decoded, THUMB_MAX)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    if (scaled !== decoded) scaled.recycle()
                    out.toByteArray()
                }.getOrNull()
                if (!decoded.isRecycled) decoded.recycle()
            }
        }
        return ImageMeta(thumb, width.coerceAtLeast(0), height.coerceAtLeast(0))
    }

    private fun videoMetaAndThumb(blob: File, id: String, key: ByteArray): VideoMeta? {
        val temp = File(tempDir(), "import_$id.tmp")
        try {
            blob.inputStream().use { input ->
                FileOutputStream(temp).use { output -> VaultCrypto.decryptStream(input, output, key) }
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(temp.absolutePath)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val thumb = runCatching {
                    val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (frame != null) {
                        val scaled = scaleDown(frame, THUMB_MAX)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        if (scaled !== frame) frame.recycle()
                        scaled.recycle()
                        out.toByteArray()
                    } else {
                        null
                    }
                }.getOrNull()
                return VideoMeta(thumb, width, height, duration)
            } finally {
                runCatching { retriever.release() }
            }
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun scaleDown(source: Bitmap, maxSide: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxSide) return source
        val ratio = maxSide.toFloat() / largest
        val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    // ---------------------------------------------------------------------------------------------
    // Reading / deleting
    // ---------------------------------------------------------------------------------------------

    suspend fun deleteItem(item: VaultItem): Boolean {
        val key = masterKey ?: return false
        if (!unlocked) return false
        val remaining = items.filterNot { it.id == item.id }
        val ok = withKey { k ->
            runCatching {
                deleteFiles(item.id)
                writeIndex(remaining, k)
                true
            }.getOrDefault(false)
        } ?: return false
        if (ok && masterKey === key) items.removeAll { it.id == item.id }
        return ok
    }

    suspend fun thumbnail(item: VaultItem): ByteArray? {
        if (!unlocked) return null
        return withKey { key ->
            runCatching {
                val file = File(thumbDir(), "${item.id}.thumb")
                if (!file.exists()) null else VaultCrypto.decryptBytes(file.readBytes(), key)
            }.getOrNull()
        }
    }

    suspend fun decryptToBytes(item: VaultItem): ByteArray? {
        if (!unlocked) return null
        return withKey { key ->
            runCatching {
                val file = File(blobDir(), "${item.id}.bin")
                if (!file.exists()) null else VaultCrypto.decryptBytes(file.readBytes(), key)
            }.getOrNull()
        }
    }

    /** Decrypts an item to a cache file that FileProvider can expose to viewers/players. */
    suspend fun decryptToTemp(item: VaultItem): File? {
        val key = masterKey ?: return null
        if (!unlocked) return null
        val file = withKey { k ->
            runCatching {
                val blob = File(blobDir(), "${item.id}.bin")
                if (!blob.exists()) return@runCatching null
                val safeName = item.displayName
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .take(60)
                    .ifEmpty { "file" }
                val target = File(tempDir(), "${item.id.take(8)}_$safeName")
                try {
                    blob.inputStream().use { input ->
                        FileOutputStream(target).use { output ->
                            VaultCrypto.decryptStream(input, output, k)
                        }
                    }
                    target
                } catch (e: Exception) {
                    runCatching { target.delete() }
                    throw e
                }
            }.getOrNull()
        }
        if (file != null && (!unlocked || masterKey !== key)) {
            // The vault locked while we were decrypting; never leave plaintext behind.
            runCatching { file.delete() }
            return null
        }
        return file
    }

    fun tempDir(): File = File(app.cacheDir, TEMP_DIR).apply { mkdirs() }

    // ---------------------------------------------------------------------------------------------
    // Encrypted index + paths
    // ---------------------------------------------------------------------------------------------

    private suspend fun loadIndex(key: ByteArray): List<VaultItem> = withContext(Dispatchers.IO) {
        val list = readIndex(key)
        cleanupOrphans(list)
        list
    }

    private fun readIndex(key: ByteArray): List<VaultItem> {
        val file = File(vaultDir(), INDEX_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(String(VaultCrypto.decryptBytes(file.readBytes(), key), Charsets.UTF_8))
            (0 until array.length()).map { i -> array.getJSONObject(i).toItem() }
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(list: List<VaultItem>, key: ByteArray) {
        ensureDirs()
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        val encrypted = VaultCrypto.encryptBytes(array.toString().toByteArray(Charsets.UTF_8), key)
        val target = File(vaultDir(), INDEX_FILE)
        val tmp = File(vaultDir(), "$INDEX_FILE.tmp")
        tmp.writeBytes(encrypted)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.delete()
            error("Could not write index")
        }
    }

    /** Removes blobs/thumbnails that are not referenced by a valid index (cancelled imports). */
    private fun cleanupOrphans(valid: List<VaultItem>) {
        runCatching {
            val ids = valid.mapTo(HashSet()) { it.id }
            blobDir().listFiles()?.forEach { file ->
                val name = file.name
                val id = if (name.endsWith(".bin")) name.dropLast(4) else null
                if (id == null || id !in ids) runCatching { file.delete() }
            }
            thumbDir().listFiles()?.forEach { file ->
                val name = file.name
                val id = if (name.endsWith(".thumb")) name.dropLast(6) else null
                if (id == null || id !in ids) runCatching { file.delete() }
            }
            File(vaultDir(), "$INDEX_FILE.tmp").let { if (it.exists()) it.delete() }
        }
    }

    private fun deleteFiles(id: String) {
        runCatching { File(blobDir(), "$id.bin").delete() }
        runCatching { File(thumbDir(), "$id.thumb").delete() }
    }

    private fun VaultItem.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("name", displayName)
        .put("mime", mimeType)
        .put("size", sizeBytes)
        .put("addedAt", addedAt)
        .put("width", width)
        .put("height", height)
        .put("durationMs", durationMs)

    private fun JSONObject.toItem(): VaultItem = VaultItem(
        id = getString("id"),
        type = runCatching { VaultItemType.valueOf(getString("type")) }.getOrDefault(VaultItemType.FILE),
        displayName = getString("name"),
        mimeType = optString("mime", "application/octet-stream"),
        sizeBytes = optLong("size", 0L),
        addedAt = optLong("addedAt", 0L),
        width = optInt("width", 0),
        height = optInt("height", 0),
        durationMs = optLong("durationMs", 0L),
    )

    private fun vaultDir(): File = VaultCrypto.vaultDir(app)
    private fun blobDir(): File = File(vaultDir(), "blobs").apply { mkdirs() }
    private fun thumbDir(): File = File(vaultDir(), "thumbs").apply { mkdirs() }

    private fun ensureDirs() {
        vaultDir().mkdirs()
        blobDir().mkdirs()
        thumbDir().mkdirs()
        tempDir().mkdirs()
    }

    companion object {
        private const val PREFS = "calcvault_prefs"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_LOCKED_UNTIL = "pin_locked_until"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ANGLE_DEGREES = "angle_degrees"
        private const val KEY_HISTORY = "calc_history"
        private const val INDEX_FILE = "index.enc"
        private const val TEMP_DIR = "vault_tmp"
        private const val THUMB_MAX = 384
        private const val MAX_HISTORY = 50

        /** magic (4) + IV (12) + GCM tag (16) */
        private const val FILE_OVERHEAD = 32L
    }
}
