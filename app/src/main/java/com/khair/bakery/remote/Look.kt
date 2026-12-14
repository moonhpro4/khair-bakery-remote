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
    val appName: String = "apk_app",
    val welcomeText: String = "أهلاً بك",
    val welcomeShape: String = "square",
    val profileName: String = "",
    val profileTitle: String = "",
    val color: Long = 0xFF1E1E1E,
    val bgColor: Long = 0xFFFFFFFF,
    val cashColor: Long = 0xFF22B14C,
    val cardColor: Long = 0xFFED1C24,
    val lang: String = "ar",
    val service: String = "",
    val showCash: Boolean = true,
    val showCard: Boolean = true,
    val showArchive: Boolean = true,
    val showZReport: Boolean = true,
    val showShifts: Boolean = true,
    val showZImage: Boolean = true,
    val showEdit: Boolean = true,
) {
    companion object {
        private fun col(o: JSONObject, key: String, def: Long): Long = try {
            val v = o.optString(key, "")
            if (v.isBlank()) def else 0xFF000000 or java.lang.Long.parseLong(v.removePrefix("#").takeLast(6), 16)
        } catch (e: Exception) { def }

        /** Values from [o]; anything missing keeps the value from [d]. */
        fun from(o: JSONObject, d: PhoneCfg = PhoneCfg()): PhoneCfg = PhoneCfg(
            appName = o.optString("app_name", d.appName).ifBlank { d.appName },
            welcomeText = o.optString("welcome_text", d.welcomeText).ifBlank { d.welcomeText },
            welcomeShape = o.optString("welcome_shape", d.welcomeShape),
            profileName = o.optString("profile_name", d.profileName),
            profileTitle = o.optString("profile_title", d.profileTitle),
            color = col(o, "color", d.color),
            bgColor = col(o, "bg_color", d.bgColor),
            cashColor = col(o, "cash_color", d.cashColor),
            cardColor = col(o, "card_color", d.cardColor),
            lang = if (o.has("lang")) (if (o.optString("lang") == "en") "en" else "ar") else d.lang,
            service = o.optString("service", d.service).trim(),
            showCash = o.optBoolean("show_cash", d.showCash),
            showCard = o.optBoolean("show_card", d.showCard),
            showArchive = o.optBoolean("show_archive", d.showArchive),
            showZReport = o.optBoolean("show_zreport", d.showZReport),
            showShifts = o.optBoolean("show_shifts", d.showShifts),
            showZImage = o.optBoolean("show_zimage", d.showZImage),
            showEdit = o.optBoolean("show_edit", d.showEdit),
        )
    }
}

object Look {
    var cfg by mutableStateOf(PhoneCfg())
    /** The look baked into this APK by the Admin Panel (assets/brand.json); a blank template has none. */
    var brand = PhoneCfg()
        private set
    private var raw = ""

    fun init(ctx: Context) {
        brand = try {
            PhoneCfg.from(JSONObject(ctx.assets.open("brand.json").bufferedReader(Charsets.UTF_8).use { it.readText() }))
        } catch (e: Exception) { PhoneCfg() }
        cfg = brand
        raw = ctx.getSharedPreferences("khair", Context.MODE_PRIVATE).getString("look", "") ?: ""
        if (raw.isNotBlank()) cfg = try { PhoneCfg.from(JSONObject(raw), brand) } catch (e: Exception) { brand }
    }

    /** Called with the "config" the computer sends; saved so the next start already looks right. */
    fun apply(ctx: Context, o: JSONObject?) {
        if (o == null) return
        val s = o.toString()
        if (s == raw) return
        raw = s
        cfg = PhoneCfg.from(o, brand)
        ctx.getSharedPreferences("khair", Context.MODE_PRIVATE).edit().putString("look", s).apply()
    }

    val ink: Color get() = Color(cfg.color)
    val bg: Color get() = Color(cfg.bgColor)
    val cash: Color get() = Color(cfg.cashColor)
    val card: Color get() = Color(cfg.cardColor)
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
