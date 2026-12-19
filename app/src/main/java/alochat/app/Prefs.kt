package alochat.app

import androidx.core.content.edit

import android.content.Context
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import alochat.core.DisplayPrefs

/** Local (per-device) client settings, including the experimental ones. */
class Prefs(private val context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    data class State(
        val quality1080: Boolean = false,
        val fps60: Boolean = false,
        val showIds: Boolean = false,
        val absoluteTime: Boolean = false,
        val watermark: Boolean = true,
        val showRegion: Boolean = false,
        val hideVoice: Boolean = false,
        val pushMessages: Boolean = true,
        val pushActivity: Boolean = true,
        val pushCalls: Boolean = true,
        /** Whole-app zoom: 0.85 … 1.2. */
        val scale: Float = 1f,
        /** Name of the custom font file (null = Google Sans Flex); the font itself is [Prefs.fontFile]. */
        val fontName: String? = null,
        /** Changes when the font file is replaced, so the theme reloads it. */
        val fontStamp: Long = 0,
    )

    /** Where the picked font is kept (inside the app's private files). */
    val fontFile: java.io.File get() = java.io.File(context.filesDir, "custom_font")

    /** Id of the home-feed announcement the user closed (a new announcement has a new id and shows again). */
    var closedAnnouncement: Long
        get() = sp.getLong("closed_announcement", 0)
        set(v) = sp.edit { putLong("closed_announcement", v) }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<State> = _state.asStateFlow()

    private fun load() = State(
        quality1080 = sp.getBoolean("q1080", false),
        fps60 = sp.getBoolean("fps60", false),
        showIds = sp.getBoolean("ids", false),
        absoluteTime = sp.getBoolean("abs", false),
        watermark = sp.getBoolean("wm", true),
        showRegion = sp.getBoolean("region", false),
        hideVoice = sp.getBoolean("novoice", false),
        pushMessages = sp.getBoolean("push_messages", true),
        pushActivity = sp.getBoolean("push_activity", true),
        pushCalls = sp.getBoolean("push_calls", true),
        scale = sp.getFloat("scale", 1f),
        fontName = sp.getString("font_name", null),
        fontStamp = sp.getLong("font_stamp", 0),
    )

    init {
        apply(_state.value)
    }

    fun update(f: (State) -> State) {
        val s = f(_state.value)
        sp.edit {
            putBoolean("q1080", s.quality1080)
            putBoolean("fps60", s.fps60)
            putBoolean("ids", s.showIds)
            putBoolean("abs", s.absoluteTime)
            putBoolean("wm", s.watermark)
            putBoolean("region", s.showRegion)
            putBoolean("novoice", s.hideVoice)
            putBoolean("push_messages", s.pushMessages)
            putBoolean("push_activity", s.pushActivity)
            putBoolean("push_calls", s.pushCalls)
            putFloat("scale", s.scale)
            putString("font_name", s.fontName)
            putLong("font_stamp", s.fontStamp)
        }
        _state.value = s
        apply(s)
    }

    private fun apply(s: State) {
        DisplayPrefs.absoluteTime = s.absoluteTime
        DisplayPrefs.showIds = s.showIds
        DisplayPrefs.showRegion = s.showRegion
        DisplayPrefs.is24h = DateFormat.is24HourFormat(context)
    }
}
