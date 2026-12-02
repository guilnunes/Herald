package com.guilnunes.herald.player

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.guilnunes.herald.data.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** One voice as Settings shows it. */
data class VoiceOption(val name: String, val label: String, val detail: String, val needsNetwork: Boolean)

/** One installed speech engine. */
data class EngineOption(val pkg: String, val label: String)

/**
 * Lists the speech engines installed on the phone and the voices of one of them, and plays short samples.
 * It uses its own TextToSpeech instance, so browsing voices never interrupts the reader.
 */
class VoiceCatalog(context: Context) {
    private val ctx = context.applicationContext
    private var tts: TextToSpeech? = null
    private var pkg: String? = null

    private val _engines = MutableStateFlow<List<EngineOption>>(emptyList())
    val engines: StateFlow<List<EngineOption>> = _engines
    private val _defaultEngine = MutableStateFlow<String?>(null)
    val defaultEngine: StateFlow<String?> = _defaultEngine
    private val _voices = MutableStateFlow<Map<Lang, List<VoiceOption>>>(emptyMap())
    val voices: StateFlow<Map<Lang, List<VoiceOption>>> = _voices
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading

    /** Loads [enginePkg] (null = phone default) and lists its voices for each Herald language. */
    fun load(enginePkg: String?) {
        if (tts != null && enginePkg == pkg) return
        close()
        pkg = enginePkg
        _loading.value = true
        lateinit var t: TextToSpeech
        val onInit = TextToSpeech.OnInitListener { status ->
            if (t !== tts) return@OnInitListener
            _engines.value = runCatching { t.engines.map { EngineOption(it.name, it.label) } }.getOrDefault(emptyList())
            _defaultEngine.value = runCatching { t.defaultEngine }.getOrNull()
            _voices.value = if (status == TextToSpeech.SUCCESS) listVoices(t) else emptyMap()
            _loading.value = false
        }
        t = if (enginePkg == null) TextToSpeech(ctx, onInit) else TextToSpeech(ctx, onInit, enginePkg)
        tts = t
    }

    private fun listVoices(t: TextToSpeech): Map<Lang, List<VoiceOption>> {
        val all: Set<Voice> = runCatching { t.voices }.getOrNull().orEmpty()
        return Lang.entries.associateWith { lang ->
            val want = Locale.forLanguageTag(lang.code)
            all.asSequence()
                .filter { it.locale.language == want.language }
                .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                // Exact country first (pt-BR before pt-PT), then offline, then quality.
                .sortedWith(
                    compareByDescending<Voice> { it.locale.country.equals(want.country, ignoreCase = true) }
                        .thenBy { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                        .thenBy { it.name },
                )
                .map { v ->
                    VoiceOption(
                        name = v.name,
                        label = friendlyName(v),
                        detail = listOfNotNull(
                            v.locale.getDisplayName(Locale.ENGLISH),
                            if (v.isNetworkConnectionRequired) "needs internet" else "offline",
                            qualityLabel(v.quality),
                        ).joinToString(" · "),
                        needsNetwork = v.isNetworkConnectionRequired,
                    )
                }
                .toList()
        }
    }

    /** Plays a short sample of [voiceName] in [lang]. */
    fun preview(lang: Lang, voiceName: String?) {
        val t = tts ?: return
        t.stop()
        val all = runCatching { t.voices }.getOrNull().orEmpty()
        val v = voiceName?.let { n -> all.firstOrNull { it.name == n } }
        if (v != null) t.voice = v else t.language = Locale.forLanguageTag(lang.code)
        t.speak(SAMPLE.getValue(lang), TextToSpeech.QUEUE_FLUSH, null, "preview")
    }

    fun stopPreview() { tts?.stop() }

    fun close() {
        tts?.let { runCatching { it.stop(); it.shutdown() } }
        tts = null
    }

    companion object {
        val SAMPLE = mapOf(
            Lang.EN to "This is how Herald will read your pages.",
            Lang.PT to "É assim que o Herald vai ler as suas páginas.",
        )

        /** Android voice names look like "pt-br-x-afs-local"; keep the part that tells voices apart. */
        fun friendlyName(v: Voice): String = friendlyName(v.name)

        fun friendlyName(n: String): String {
            val google = Regex("^[a-z]{2,3}-[a-z]{2,3}-x-([a-z0-9]+)-(local|network)$", RegexOption.IGNORE_CASE).find(n)
            if (google != null) return "Voice ${google.groupValues[1].uppercase()}"
            return n.substringAfterLast('/').replace('_', ' ').replace('-', ' ').trim().ifBlank { n }
        }

        private fun qualityLabel(q: Int): String? = when {
            q >= Voice.QUALITY_VERY_HIGH -> "very high quality"
            q >= Voice.QUALITY_HIGH -> "high quality"
            else -> null
        }
    }
}
