package com.guilnunes.herald.smart

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.guilnunes.herald.data.TableContext
import com.guilnunes.herald.data.TableItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import com.google.ai.edge.litertlm.Engine as LlmEngine

/** Where the optional table summary model stands on this phone. */
sealed interface SmartState {
    /** The model runtime has no build for this phone's processor (it needs a 64-bit ARM phone). */
    data object Unsupported : SmartState
    data object NotInstalled : SmartState
    /** [waitingForWifi]: Android holds the download until the phone is on Wi-Fi. */
    data class Downloading(val bytes: Long, val total: Long, val waitingForWifi: Boolean) : SmartState
    data object Verifying : SmartState
    data object Ready : SmartState
    data class Failed(val message: String) : SmartState
}

/**
 * Smart table summaries: an optional model Herald downloads on request (decided 2026-11-21: never
 * bundled in the app). Model: Qwen3 0.6B, int4, "no thinking" build for LiteRT-LM, Apache 2.0
 * (chosen by Guilherme 2026-12-03). It runs on the phone's processor; nothing leaves the phone.
 * The download goes through Android's DownloadManager, on Wi-Fi only, and survives Herald being closed.
 */
class SmartSummaries(private val context: Context) {

    companion object {
        const val MODEL_NAME = "Qwen3 0.6B"
        const val MODEL_DETAIL = "int4, Apache 2.0, by Alibaba Qwen; LiteRT-LM build from Hugging Face"
        const val FILE = "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm"
        const val URL = "https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/main/$FILE"
        const val SIZE = 347_251_840L
        const val SHA256 = "2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139"
        private const val MAX_TOKENS = 1280
        private const val MAX_REPLY_TOKENS = 160
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("smart", Context.MODE_PRIVATE)
    /** Same folder DownloadManager writes to (setDestinationInExternalFilesDir "models"). */
    private val dir: File get() = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply { mkdirs() }
    private val modelFile: File get() = File(dir, FILE)
    private val partFile: File get() = File(dir, "$FILE.part")
    private val downloads get() = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    val supported: Boolean = Build.SUPPORTED_ABIS.orEmpty().contains("arm64-v8a")

    private val _state = MutableStateFlow<SmartState>(SmartState.NotInstalled)
    val state: StateFlow<SmartState> = _state

    /** Last time a summary came from the model, or why it did not (shown in Settings). */
    private val _lastRun = MutableStateFlow<String?>(null)
    val lastRun: StateFlow<String?> = _lastRun

    /** Use the model for table summaries when it is installed (Settings switch). */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    private var downloadId: Long
        get() = prefs.getLong("downloadId", -1L)
        set(v) { prefs.edit().putLong("downloadId", v).apply() }

    private var pollJob: Job? = null
    private val mutex = Mutex()
    private var llm: LlmEngine? = null

    init { refresh() }

    /** Re-reads the state from disk and from DownloadManager. */
    fun refresh() {
        _state.value = when {
            !supported -> SmartState.Unsupported
            modelFile.isFile && modelFile.length() == SIZE -> SmartState.Ready
            downloadId >= 0 -> { poll(); SmartState.Downloading(0, SIZE, false) }
            else -> (_state.value as? SmartState.Failed) ?: SmartState.NotInstalled
        }
    }

    fun download() {
        if (!supported || _state.value is SmartState.Downloading || _state.value == SmartState.Ready) return
        partFile.delete()
        val req = DownloadManager.Request(Uri.parse(URL))
            .setTitle("Herald: smart table summaries")
            .setDescription("$MODEL_NAME model, ${SIZE / 1_000_000} MB")
            .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, "models", "$FILE.part")
        downloadId = runCatching { downloads.enqueue(req) }.getOrElse {
            _state.value = SmartState.Failed("Couldn't start the download: ${it.message}")
            return
        }
        _state.value = SmartState.Downloading(0, SIZE, false)
        poll()
    }

    /** Cancels a download in progress, or deletes the installed model to free the space. */
    fun remove() {
        pollJob?.cancel()
        if (downloadId >= 0) runCatching { downloads.remove(downloadId) }
        downloadId = -1
        scope.launch {
            mutex.withLock {
                runCatching { llm?.close() }
                llm = null
                withContext(Dispatchers.IO) { modelFile.delete(); partFile.delete() }
            }
            _lastRun.value = null
            _state.value = if (supported) SmartState.NotInstalled else SmartState.Unsupported
        }
    }

    private fun poll() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (true) {
                val id = downloadId
                if (id < 0) return@launch
                val row = withContext(Dispatchers.IO) {
                    runCatching {
                        downloads.query(DownloadManager.Query().setFilterById(id)).use { c ->
                            if (!c.moveToFirst()) null
                            else Triple(
                                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                                c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                            )
                        }
                    }.getOrNull()
                }
                if (row == null) {
                    downloadId = -1
                    _state.value = SmartState.Failed("The download was cancelled.")
                    return@launch
                }
                val (status, bytes, reason) = row
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> { downloadId = -1; verify(); return@launch }
                    DownloadManager.STATUS_FAILED -> {
                        downloadId = -1
                        runCatching { downloads.remove(id) }
                        _state.value = SmartState.Failed("The download failed (code $reason). Try again on Wi-Fi.")
                        return@launch
                    }
                    else -> {
                        val waiting = status == DownloadManager.STATUS_PAUSED &&
                            (reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI || reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK)
                        _state.value = SmartState.Downloading(bytes.coerceAtLeast(0), SIZE, waiting)
                    }
                }
                delay(1000)
            }
        }
    }

    /** Checks the downloaded file against the published size and SHA-256 before using it. */
    private suspend fun verify() {
        _state.value = SmartState.Verifying
        val ok = withContext(Dispatchers.IO) {
            val f = partFile
            if (!f.isFile || f.length() != SIZE) return@withContext false
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().buffered(1 shl 20).use { input ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            hex == SHA256 && f.renameTo(modelFile)
        }
        if (ok) _state.value = SmartState.Ready
        else {
            partFile.delete()
            _state.value = SmartState.Failed("The downloaded file didn't match the published model, so it was deleted. Try again.")
        }
    }

    /**
     * Two or three sentences on what the table is about and its main point, or null when the model is
     * not installed, turned off, or its reply can't be trusted. Runs on a background thread; the first
     * call loads the model (a few seconds).
     */
    suspend fun summarize(t: TableItem, ctx: TableContext): List<String>? {
        if (_state.value != SmartState.Ready || !enabled) return null
        val user = SmartPrompt.user(t, ctx)
        return withContext(Dispatchers.Default) {
            mutex.withLock {
                val started = System.currentTimeMillis()
                try {
                    val engine = llm ?: LlmEngine(
                        EngineConfig(
                            modelPath = modelFile.absolutePath,
                            backend = Backend.CPU(),
                            maxNumTokens = MAX_TOKENS,
                            cacheDir = context.cacheDir.absolutePath,
                        ),
                    ).also { it.initialize(); llm = it }
                    val config = ConversationConfig(
                        systemInstruction = Contents.of(SmartPrompt.SYSTEM),
                        samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1),
                        maxOutputToken = MAX_REPLY_TOKENS,
                    )
                    val reply = engine.createConversation(config).use { c ->
                        c.sendMessage(user).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    }
                    val seconds = (System.currentTimeMillis() - started) / 1000.0
                    val cleaned = SmartPrompt.clean(reply, user)
                    _lastRun.value = if (cleaned != null) "Last table: summarized by $MODEL_NAME in %.1f s.".format(seconds)
                    else "Last table: the model's reply named a figure that isn't in the table, so Herald's own summary was used."
                    cleaned
                } catch (e: Throwable) {
                    // Includes a missing native library (UnsatisfiedLinkError): fall back to Herald's own summary.
                    runCatching { llm?.close() }
                    llm = null
                    _lastRun.value = "Last table: the model failed (${e.javaClass.simpleName}: ${e.message?.take(120)}), so Herald's own summary was used."
                    null
                }
            }
        }
    }
}
