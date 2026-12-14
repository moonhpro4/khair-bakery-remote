package com.khair.bakery.remote

import android.content.Context
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

/** How the app looks - set on the computer in the Admin Panel («تطبيق الهاتف») and sent with "config.get". */
data class PhoneCfg(
    val welcomeText: String = "أهلاً بك في مخبز الخير",
    val welcomeShape: String = "square",
    val profileName: String = "شادي عبد اللطيف",
    val profileTitle: String = "مدير المحلات",
    val color: Long = 0xFF1E1E1E,
    val lang: String = "ar",
    val showCash: Boolean = true,
    val showCard: Boolean = true,
    val showArchive: Boolean = true,
    val showZReport: Boolean = true,
    val showShifts: Boolean = true,
    val showZImage: Boolean = true,
    val showEdit: Boolean = true,
) {
    companion object {
        fun from(o: JSONObject): PhoneCfg {
            val d = PhoneCfg()
            val c = try {
                0xFF000000 or java.lang.Long.parseLong(o.optString("color", "#1E1E1E").removePrefix("#").takeLast(6), 16)
            } catch (e: Exception) { d.color }
            return PhoneCfg(
                welcomeText = o.optString("welcome_text", d.welcomeText).ifBlank { d.welcomeText },
                welcomeShape = o.optString("welcome_shape", d.welcomeShape),
                profileName = o.optString("profile_name", d.profileName).ifBlank { d.profileName },
                profileTitle = o.optString("profile_title", d.profileTitle),
                color = c,
                lang = if (o.optString("lang") == "en") "en" else "ar",
                showCash = o.optBoolean("show_cash", true),
                showCard = o.optBoolean("show_card", true),
                showArchive = o.optBoolean("show_archive", true),
                showZReport = o.optBoolean("show_zreport", true),
                showShifts = o.optBoolean("show_shifts", true),
                showZImage = o.optBoolean("show_zimage", true),
                showEdit = o.optBoolean("show_edit", true),
            )
        }
    }
}

object Look {
    var cfg by mutableStateOf(PhoneCfg())
    private var raw = ""

    fun init(ctx: Context) {
        raw = ctx.getSharedPreferences("khair", Context.MODE_PRIVATE).getString("look", "") ?: ""
        if (raw.isNotBlank()) cfg = try { PhoneCfg.from(JSONObject(raw)) } catch (e: Exception) { PhoneCfg() }
    }

    /** Called with the "config" the computer sends; saved so the next start already looks right. */
    fun apply(ctx: Context, o: JSONObject?) {
        if (o == null) return
        val s = o.toString()
        if (s == raw) return
        raw = s
        cfg = PhoneCfg.from(o)
        ctx.getSharedPreferences("khair", Context.MODE_PRIVATE).edit().putString("look", s).apply()
    }

    val ink: Color get() = Color(cfg.color)
    val en: Boolean get() = cfg.lang == "en"
}

private val PHRASES: List<Pair<String, String>> by lazy {
    EN_TEXT.entries.filter { it.key.length >= 4 }.map { it.key to it.value }.sortedByDescending { it.first.length }
}

/** Arabic text -> English when the app language is English (set in the Admin Panel). */
fun T(ar: String): String {
    if (!Look.en) return ar
    EN_TEXT[ar]?.let { return it }
    var out = ar
    for ((a, e) in PHRASES) if (out.contains(a)) out = out.replace(a, e)
    return out
}

/** The rainbow frame shape on the welcome screen. */
fun frameShape(name: String): Shape = when (name) {
    "circle" -> CircleShape
    "triangle" -> GenericShape { s, _ ->
        moveTo(s.width / 2f, 0f); lineTo(s.width, s.height); lineTo(0f, s.height); close()
    }
    "diamond" -> GenericShape { s, _ ->
        moveTo(s.width / 2f, 0f); lineTo(s.width, s.height / 2f); lineTo(s.width / 2f, s.height); lineTo(0f, s.height / 2f); close()
    }
    "hexagon", "star" -> GenericShape { s, _ ->
        val n = if (name == "hexagon") 6 else 10
        for (i in 0 until n) {
            val a = -Math.PI / 2 + i * 2 * Math.PI / n
            val r = if (name == "hexagon" || i % 2 == 0) 1.0 else 0.48
            val x = (s.width / 2f + r * s.width / 2f * cos(a)).toFloat()
            val y = (s.height / 2f + r * s.height / 2f * sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    "heart" -> GenericShape { s, _ ->
        val w = s.width; val h = s.height; val cx = w / 2f
        moveTo(cx, h * 0.28f)
        cubicTo(cx, h * 0.05f, 0f, h * 0.02f, 0f, h * 0.32f)
        cubicTo(0f, h * 0.58f, cx - w * 0.05f, h * 0.78f, cx, h)
        cubicTo(cx + w * 0.05f, h * 0.78f, w, h * 0.58f, w, h * 0.32f)
        cubicTo(w, h * 0.02f, cx, h * 0.05f, cx, h * 0.28f)
        close()
    }
    else -> RectangleShape
}

/** How much smaller the logo must be to stay inside each shape. */
fun logoScale(name: String): Float = when (name) {
    "circle" -> 0.74f; "triangle" -> 0.5f; "diamond" -> 0.62f; "hexagon" -> 0.8f; "star" -> 0.42f; "heart" -> 0.55f
    else -> 0.83f
}
