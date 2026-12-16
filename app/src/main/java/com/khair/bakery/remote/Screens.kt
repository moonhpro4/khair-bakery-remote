package com.khair.bakery.remote

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import android.graphics.BitmapFactory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

val GreenBtn: Color get() = Look.cash        // colours chosen in the Admin Panel
val RedBtn: Color get() = Look.card
val Ink: Color get() = Look.ink           // button colour, chosen in the Admin Panel
val Orange = Color(0xFFC25E00)
const val MOBILE_NOTE = "(تم الدفع عن طريق تطبيق الهاتف)"

sealed class Screen {
    object Shops : Screen()
    object AddComputer : Screen()
    object Me : Screen()
    data class Home(val shopId: String) : Screen()
    data class Pay(val shopId: String, val method: String) : Screen()
    data class ZReport(val shopId: String) : Screen()
    data class Shifts(val shopId: String) : Screen()
    data class Archive(val shopId: String) : Screen()
    data class EditCats(val shopId: String) : Screen()
    data class ZImage(val shopId: String, val id: String) : Screen()
}

/** Lets the open page survive turning the phone, dark mode, the app going to the background... */
val ScreenSaver = androidx.compose.runtime.saveable.Saver<Screen, String>(
    save = { v ->
        when (v) {
            is Screen.Shops -> "shops"; is Screen.AddComputer -> "add"; is Screen.Me -> "me"
            is Screen.Home -> "home|${v.shopId}"; is Screen.Pay -> "pay|${v.shopId}|${v.method}"
            is Screen.ZReport -> "z|${v.shopId}"; is Screen.Shifts -> "shifts|${v.shopId}"
            is Screen.Archive -> "archive|${v.shopId}"; is Screen.EditCats -> "edit|${v.shopId}"
            is Screen.ZImage -> "zimage|${v.shopId}|${v.id}"
        }
    },
    restore = { str ->
        val p = str.split("|")
        (
            when (p[0]) {
                "add" -> Screen.AddComputer; "me" -> Screen.Me
                "home" -> Screen.Home(p[1]); "pay" -> Screen.Pay(p[1], p[2])
                "z" -> Screen.ZReport(p[1]); "shifts" -> Screen.Shifts(p[1])
                "archive" -> Screen.Archive(p[1]); "edit" -> Screen.EditCats(p[1])
                "zimage" -> Screen.ZImage(p[1], p.getOrElse(2) { "" })
                else -> Screen.Shops
            }
        )
    }
)

sealed class LoadState<out T> {
    object Loading : LoadState<Nothing>()
    class Ok<T>(val data: T) : LoadState<T>()
    class Fail(val msg: String) : LoadState<Nothing>()
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun money(x: Double): String = String.format(Locale.US, "%.2f", x) + T(" د.إ")
fun hhmm(t: String): String = if (t.length >= 16) t.substring(11, 16) else t

// ============================================================================ root + navigation
@Composable
fun KhairRoot(openRequest: MutableState<Pair<String, String>?>) {
    var welcome by rememberSaveable { mutableStateOf(Look.cfg.showWelcome) }
    // text size chosen in the Admin Panel
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * Look.fontScale)
    ) {
        if (welcome) WelcomeScreen { welcome = false } else MainShell(openRequest)
    }
}

@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val spin = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        spin.animateTo(1f, tween(2200, easing = LinearEasing))
        fade.animateTo(1f, tween(600))
        delay(1200)
        onDone()
    }
    // the rainbow frame (shape chosen in the Admin Panel): cycles through every colour, then settles on the bakery red
    val frame = if (spin.value >= 1f) Color(0xFFD62828) else Color.hsv((spin.value * 1080f) % 360f, 0.9f, 1f)
    val cfg = Look.cfg
    val shape = frameShape(cfg.welcomeShape)
    Column(
        Modifier.fillMaxSize().background(Look.bg),
        Arrangement.Center,
        Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(230.dp).background(Color.White, shape).border(10.dp, frame, shape), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.logo), null,
                Modifier.size((230 * logoScale(cfg.welcomeShape)).dp)
                    .padding(top = if (cfg.welcomeShape == "triangle") 60.dp else 0.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text(
            T(cfg.welcomeText),
            fontSize = 28.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
            modifier = Modifier.alpha(fade.value)
        )
    }
}

@Composable
fun MainShell(openRequest: MutableState<Pair<String, String>?>) {
    val shops by Hub.shops.collectAsState()
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Shops) }
    val bill = remember { mutableStateMapOf<String, Int>() }

    val req = openRequest.value
    LaunchedEffect(req) {
        if (req != null) {
            screen = when {
                req.second == "shifts" -> Screen.Shifts(req.first)
                req.second.startsWith("zimage:") -> Screen.ZImage(req.first, req.second.removePrefix("zimage:"))
                else -> Screen.Home(req.first)
            }
            openRequest.value = null
        }
    }

    fun goBack() {
        val s = screen
        screen = when (s) {
            is Screen.Pay -> Screen.Home(s.shopId)
            is Screen.Home -> Screen.Shops
            is Screen.ZReport -> Screen.Home(s.shopId)
            is Screen.Shifts -> Screen.Home(s.shopId)
            is Screen.Archive -> Screen.Home(s.shopId)
            is Screen.EditCats -> Screen.Home(s.shopId)
            is Screen.ZImage -> Screen.Home(s.shopId)
            else -> Screen.Shops
        }
    }
    BackHandler(enabled = screen !is Screen.Shops && screen !is Screen.Me && screen !is Screen.AddComputer) { goBack() }

    Scaffold(
        containerColor = Look.bg,
        bottomBar = {
            NavigationBar(containerColor = Look.bg) {
                if (Look.cfg.showMe) NavigationBarItem(
                    selected = screen is Screen.Me, onClick = { screen = Screen.Me },
                    icon = { Text("👤", fontSize = 22.sp) }, label = { Text(T("أنا")) }
                )
                NavigationBarItem(
                    selected = screen !is Screen.Me && screen !is Screen.AddComputer,
                    onClick = { screen = Screen.Shops },
                    icon = { Text("🏪", fontSize = 22.sp) }, label = { Text(T("المحلات")) }
                )
                NavigationBarItem(
                    selected = screen is Screen.AddComputer, onClick = { screen = Screen.AddComputer },
                    icon = { Text("➕", fontSize = 22.sp) }, label = { Text(T("إضافة كمبيوتر")) }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val s = screen
            val shop = when (s) {
                is Screen.Home -> Hub.shop(s.shopId)
                is Screen.Pay -> Hub.shop(s.shopId)
                is Screen.ZReport -> Hub.shop(s.shopId)
                is Screen.Shifts -> Hub.shop(s.shopId)
                is Screen.Archive -> Hub.shop(s.shopId)
                is Screen.EditCats -> Hub.shop(s.shopId)
                is Screen.ZImage -> Hub.shop(s.shopId)
                else -> null
            }
            val showBack = s !is Screen.Shops && s !is Screen.Me && s !is Screen.AddComputer && shop != null
            Column(Modifier.fillMaxSize()) {
            if (showBack) BackBar { goBack() }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                s is Screen.Shops -> ShopsScreen(
                    shops,
                    onAdd = { screen = Screen.AddComputer },
                    onOpen = { bill.clear(); screen = Screen.Home(it) }
                )
                s is Screen.AddComputer -> AddComputerScreen { screen = Screen.Shops }
                s is Screen.Me -> MeScreen(shops)
                shop == null -> ShopsScreen(
                    shops,
                    onAdd = { screen = Screen.AddComputer },
                    onOpen = { bill.clear(); screen = Screen.Home(it) }
                )
                s is Screen.Home -> ShopHome(shop, bill) { screen = it }
                s is Screen.Pay -> PayScreen(shop, s.method, bill) { bill.clear(); screen = Screen.Home(shop.id) }
                s is Screen.ZReport -> TitledPage(T("تقرير اليوم (Z)")) {
                    Loader(load = { Hub.request(shop, "zreport.get") }) { OrdersView(it) }
                }
                s is Screen.Shifts -> TitledPage(T("الورديات")) { ShiftsScreen(shop) }
                s is Screen.Archive -> TitledPage(T("التقارير المؤرشفة")) { ArchiveScreen(shop) }
                s is Screen.EditCats -> TitledPage(T("تعديل أسماء الأصناف")) { EditCatsScreen(shop, bill) }
                s is Screen.ZImage -> TitledPage(T("التقرير المطبوع")) { ZImageScreen(shop, s.id) }
            }
            }
            }
        }
    }
}

// ============================================================================ small building blocks
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Ink, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = Look.buttonHeight.dp),
        shape = Look.buttonShape,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
    ) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun BackBar(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text(T("→ رجوع"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun TitledPage(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(
            title, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        content()
    }
}

@Composable
fun <T> Loader(load: suspend () -> T, content: @Composable (T) -> Unit) {
    var tick by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf<LoadState<T>>(LoadState.Loading) }
    LaunchedEffect(tick) {
        state = LoadState.Loading
        state = try {
            LoadState.Ok(load())
        } catch (e: RemoteError) {
            LoadState.Fail(e.message ?: T("حدث خطأ"))
        }
    }
    when (val s = state) {
        is LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is LoadState.Fail -> Column(
            Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Text(s.msg, textAlign = TextAlign.Center, color = RedBtn, fontSize = 16.sp)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { tick++ }) { Text(T("إعادة المحاولة")) }
        }
        is LoadState.Ok -> Column(Modifier.fillMaxSize()) {
            OutlinedButton(onClick = { tick++ }, modifier = Modifier.padding(horizontal = 12.dp)) { Text(T("🔄 تحديث")) }
            content(s.data)
        }
    }
}

// ============================================================================ shops list  (mock-up 2)
@Composable
fun ShopsScreen(shops: List<Shop>, onAdd: () -> Unit, onOpen: (String) -> Unit) {
    val online by Hub.online.collectAsState()
    var askDelete by remember { mutableStateOf<Shop?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        OutlinedButton(
            onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shape = RoundedCornerShape(4.dp), border = BorderStroke(3.dp, Ink)
        ) { Text(T("➕   إضافة كمبيوتر"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) }
        Spacer(Modifier.height(24.dp))
        if (shops.isEmpty()) {
            Text(
                T("لا توجد محلات بعد.\nاضغط «إضافة كمبيوتر» لربط أول محل."),
                textAlign = TextAlign.Center, fontSize = 17.sp, modifier = Modifier.fillMaxWidth()
            )
        }
        for (shop in shops) {
            OutlinedButton(
                onClick = { onOpen(shop.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                shape = RoundedCornerShape(4.dp), border = BorderStroke(3.dp, Ink)
            ) {
                Text(shop.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.size(12.dp))
                val up = online[shop.id] == true
                Text(if (up) T("● متصل") else T("○ غير متصل"), color = if (up) GreenBtn else Color.Gray, fontSize = 13.sp)
            }
            TextButton(onClick = { askDelete = shop }) { Text(T("حذف هذا المحل من الهاتف"), color = RedBtn, fontSize = 12.sp) }
        }
    }
    val d = askDelete
    if (d != null) {
        AlertDialog(
            onDismissRequest = { askDelete = null },
            title = { Text(T("حذف المحل")) },
            text = { Text(T("سيتم فصل هذا الهاتف عن «${d.name}». لا يتأثر الكمبيوتر ولا بياناته.")) },
            confirmButton = { TextButton(onClick = { Hub.removeShop(d.id); askDelete = null }) { Text(T("حذف")) } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text(T("إلغاء")) } }
        )
    }
}

// ============================================================================ one shop  (mock-up 1)
@Composable
fun ShopHome(shop: Shop, bill: SnapshotStateMap<String, Int>, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    var cats by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        try {
            val d = Hub.request(shop, "state.get")
            cats = d.getJSONArray("categories").objects().map { it.getString("name") }
            Look.apply(ctx, d.optJSONObject("config"))
            err = null
        } catch (e: RemoteError) {
            err = e.message
        }
    }
    fun pay(method: String) {
        if (bill.isEmpty()) Toast.makeText(ctx, T("الفاتورة فارغة، اختر صنفًا أولًا"), Toast.LENGTH_SHORT).show()
        else go(Screen.Pay(shop.id, method))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(shop.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        val cfg = Look.cfg
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cfg.showCash) Pill(T("💵\nنقدًا"), Modifier.weight(1f), GreenBtn) { pay("cash") }
            if (cfg.showCard) Pill(T("💳\nبطاقة"), Modifier.weight(1f), RedBtn) { pay("card") }
            if (cfg.showArchive) Pill(T("عرض التقارير المؤرشفة"), Modifier.weight(1.2f)) { go(Screen.Archive(shop.id)) }
        }
        if (bill.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF6D6))) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        T("الفاتورة: ") + bill.entries.joinToString(T("، ")) { "${it.key} ×${it.value}" },
                        modifier = Modifier.weight(1f), fontSize = 15.sp
                    )
                    TextButton(onClick = { bill.clear() }) { Text(T("مسح")) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (cfg.showZReport || cfg.showShifts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cfg.showZReport) Pill(T("عرض تقرير اليوم (Z)"), Modifier.weight(1f)) { go(Screen.ZReport(shop.id)) }
            if (cfg.showShifts) Pill(T("عرض الورديات"), Modifier.weight(1.3f)) { go(Screen.Shifts(shop.id)) }
        }
        Spacer(Modifier.height(10.dp))
        if (cfg.showZImage) Pill(T("🧾 آخر تقرير مطبوع (نهاية الاستراحة)"), Modifier.fillMaxWidth()) { go(Screen.ZImage(shop.id, "")) }
        Spacer(Modifier.height(16.dp))
        if (err != null) {
            Text(err ?: "", color = RedBtn, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { tick++ }) { Text(T("إعادة المحاولة")) }
        }
        for (row in cats.chunked(2)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (name in row) {
                    val q = bill[name] ?: 0
                    Pill(if (q > 0) "$name  ×$q" else name, Modifier.weight(1f)) { bill[name] = q + 1 }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (cfg.showEdit) Pill(T("تعديل أسماء الأصناف وإضافة صنف"), Modifier.fillMaxWidth()) { go(Screen.EditCats(shop.id)) }
    }
}

// ============================================================================ payment (never prints)
@Composable
fun PayScreen(shop: Shop, method: String, bill: SnapshotStateMap<String, Int>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prices = remember { mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf(false) }
    val names = bill.keys.toList()
    val total = names.sumOf { prices[it]?.toDoubleOrNull() ?: 0.0 }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            if (method == "cash") T("الدفع نقدًا 💵") else T("الدفع بالبطاقة 💳"),
            fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            T("اكتب سعر كل صنف ثم اضغط دفع. لن تتم الطباعة، تُسجَّل العملية مباشرة في تقرير Z على الكمبيوتر $MOBILE_NOTE"),
            fontSize = 13.sp, color = Color.DarkGray, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        for (name in names) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$name  ×${bill[name] ?: 1}", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                OutlinedTextField(
                    value = prices[name] ?: "",
                    onValueChange = { v -> prices[name] = v.filter { c -> c.isDigit() || c == '.' }.take(9) },
                    label = { Text(T("السعر")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(T("الإجمالي: ${money(total)}"), fontSize = 22.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Pill(
            if (busy) T("جاري الحفظ...") else T("دفع"),
            Modifier.fillMaxWidth(), if (method == "cash") GreenBtn else RedBtn
        ) {
            if (busy) return@Pill
            if (total <= 0.0) {
                Toast.makeText(ctx, T("اكتب السعر أولًا"), Toast.LENGTH_SHORT).show()
                return@Pill
            }
            busy = true
            scope.launch {
                try {
                    val items = JSONArray()
                    for (n in names) {
                        items.put(
                            JSONObject().put("name", n).put("qty", bill[n] ?: 1)
                                .put("price", prices[n]?.toDoubleOrNull() ?: 0.0)
                        )
                    }
                    Hub.request(shop, "order.create", JSONObject().put("items", items).put("method", method))
                    Toast.makeText(ctx, T("تم تسجيل العملية في تقرير Z"), Toast.LENGTH_LONG).show()
                    onDone()
                } catch (e: RemoteError) {
                    Toast.makeText(ctx, e.message ?: T("حدث خطأ"), Toast.LENGTH_LONG).show()
                } finally {
                    busy = false
                }
            }
        }
    }
}

// ============================================================================ Z-report / archive day
@Composable
fun OrdersView(d: JSONObject) {
    val orders = d.getJSONArray("orders").objects()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F1F1))) {
            Column(Modifier.padding(14.dp)) {
                Text(T("نقدًا: ") + money(d.optDouble("cash_total")), color = GreenBtn, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(T("بطاقة: ") + money(d.optDouble("card_total")), color = RedBtn, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(T("الإجمالي: ") + money(d.optDouble("total")), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(T("عدد العمليات: ${orders.size}"), fontSize = 14.sp)
            }
        }
        if (orders.isEmpty()) Text(T("لا توجد عمليات."), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        for (o in orders.reversed()) {
            val cash = o.optString("method") != "card"
            Card(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Color.LightGray),
                colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("#${o.optInt("id")}   ${hhmm(o.optString("time"))}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(if (cash) T("نقدًا") else T("بطاقة"), color = if (cash) GreenBtn else RedBtn, fontWeight = FontWeight.Bold)
                    }
                    for (line in o.getJSONArray("items").objects()) {
                        Text("• ${line.optString("name")} ×${line.optInt("qty")}  —  ${money(line.optDouble("price"))}", fontSize = 14.sp)
                    }
                    Text(money(o.optDouble("total")), fontWeight = FontWeight.Bold)
                    if (o.optBoolean("mobile")) Text(MOBILE_NOTE, color = Orange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================ shifts
@Composable
fun ShiftsScreen(shop: Shop) {
    Loader(load = { Hub.request(shop, "shifts.get") }) { d ->
        val people = d.getJSONArray("employees").objects()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (people.isEmpty()) {
                Text(
                    T("لا يوجد موظفون مضافون، الرجاء إضافة موظفين عن طريق الكمبيوتر"),
                    fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            } else {
                Text(T("اليوم: ") + d.optString("date"), fontSize = 14.sp, color = Color.Gray)
                ShiftGroup(T("لم يبدأوا الوردية"), RedBtn, people.filter { it.optString("status") == "absent" }) { T("لم يبدأ بعد") }
                ShiftGroup(T("بدأوا الوردية (يعملون الآن)"), GreenBtn, people.filter { it.optString("status") == "working" }) {
                    T("بدأ الساعة ") + it.optString("start")
                }
                ShiftGroup(T("أنهوا الوردية"), Ink, people.filter { it.optString("status") == "ended" }) {
                    T("من ") + it.optString("start") + T(" إلى ") + it.optString("end") +
                        (if (it.optString("worked").isNotEmpty()) "  (" + it.optString("worked") + ")" else "")
                }
            }
        }
    }
}

@Composable
fun ShiftGroup(title: String, color: Color, list: List<JSONObject>, detail: (JSONObject) -> String) {
    if (list.isEmpty()) return
    Text("$title (${list.size})", color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    for (p in list) {
        Card(Modifier.fillMaxWidth(), border = BorderStroke(2.dp, color), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(12.dp)) {
                Text(p.optString("name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(detail(p), fontSize = 14.sp, color = Color.DarkGray)
            }
        }
    }
}

// ============================================================================ archive
@Composable
fun ArchiveScreen(shop: Shop) {
    var date by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = date != null) { date = null }
    val chosen = date
    if (chosen == null) {
        Loader(load = { Hub.request(shop, "archive.dates") }) { d ->
            val dates = d.getJSONArray("dates")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dates.length() == 0) Text(T("لا توجد تقارير مؤرشفة بعد."), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                for (i in 0 until dates.length()) {
                    val day = dates.getString(i)
                    Pill(day, Modifier.fillMaxWidth()) { date = day }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Text(chosen, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Loader(load = { Hub.request(shop, "archive.day", JSONObject().put("date", chosen)) }) { OrdersView(it) }
        }
    }
}

// ============================================================================ edit category names / add one
@Composable
fun EditCatsScreen(shop: Shop, bill: SnapshotStateMap<String, Int>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<Pair<Int?, String>?>(null) }
    var toDelete by remember { mutableStateOf<Pair<Int, String>?>(null) }
    key(version) {
        Loader(load = { Hub.request(shop, "state.get") }) { d ->
            val cats = d.getJSONArray("categories").objects()
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(T("➕ إضافة صنف جديد"), Modifier.fillMaxWidth(), GreenBtn) { dialog = Pair(null, "") }
                for (c in cats) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.optString("name"), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { dialog = Pair(c.optInt("id"), c.optString("name")) }) { Text(T("✏️ تعديل الاسم")) }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = { toDelete = Pair(c.optInt("id"), c.optString("name")) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RedBtn)
                        ) { Text(T("🗑️ حذف")) }
                    }
                }
            }
        }
    }
    val del = toDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(T("حذف الصنف")) },
            text = { Text(T("هل تريد حذف \"${del.second}\" من الكمبيوتر؟ لا يمكن التراجع عن هذا.")) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            Hub.request(shop, "category.delete", JSONObject().put("id", del.first).put("name", del.second))
                            bill.remove(del.second)
                            Toast.makeText(ctx, T("تم الحذف من الكمبيوتر"), Toast.LENGTH_SHORT).show()
                            toDelete = null
                            version++
                        } catch (e: RemoteError) {
                            Toast.makeText(ctx, e.message ?: T("حدث خطأ"), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(T("حذف"), color = RedBtn) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(T("إلغاء")) } }
        )
    }
    val dlg = dialog
    if (dlg != null) {
        var text by remember(dlg) { mutableStateOf(dlg.second) }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (dlg.first == null) T("إضافة صنف") else T("تعديل الاسم")) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true, label = { Text(T("اسم الصنف")) }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val args = JSONObject().put("name", text)
                            val id = dlg.first
                            if (id != null) args.put("id", id)
                            Hub.request(shop, if (id == null) "category.add" else "category.rename", args)
                            Toast.makeText(ctx, T("تم الحفظ على الكمبيوتر"), Toast.LENGTH_SHORT).show()
                            dialog = null
                            version++
                        } catch (e: RemoteError) {
                            Toast.makeText(ctx, e.message ?: T("حدث خطأ"), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(T("حفظ")) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(T("إلغاء")) } }
        )
    }
}

// ============================================================================ the printed End-of-Break report (picture)
@Composable
fun ZImageScreen(shop: Shop, id: String) {
    val ctx = LocalContext.current
    val file = remember(shop.id, id) { if (id.isEmpty()) ZReports.latest(ctx, shop.id) else ZReports.find(ctx, shop.id, id) }
    val bmp = remember(file) { file?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() } }
    var zoom by remember { mutableStateOf(1f) }
    if (bmp == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                T("لا يوجد تقرير مطبوع بعد. سيصل هنا تلقائيًا عند إنهاء الاستراحة على الكمبيوتر."),
                textAlign = TextAlign.Center, fontSize = 16.sp
            )
        }
    } else {
        val screenW = LocalConfiguration.current.screenWidthDp.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(3f) }) { Text(T("➕ تكبير")) }
                OutlinedButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f) }) { Text(T("➖ تصغير")) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                Image(
                    bitmap = bmp, contentDescription = T("التقرير المطبوع"), contentScale = ContentScale.FillWidth,
                    modifier = Modifier.width(screenW * zoom)
                )
            }
        }
    }
}

// ============================================================================ add a computer (pairing)
@Composable
fun AddComputerScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var manual by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(T("هاتفي")) }
    var customServer by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf("https://") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(T("إضافة كمبيوتر"), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            T("على الكمبيوتر اضغط  Ctrl + Alt + P  ثم «إنشاء رمز جديد»، واكتب الرقم هنا فقط. سيبحث التطبيق عن الكمبيوتر ويتصل تلقائيًا."),
            fontSize = 14.sp, color = Color.DarkGray
        )
        Text(T("الخدمة"), fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !customServer, onClick = { customServer = false }, enabled = !busy, label = { Text(T("الخدمة الافتراضية")) })
            FilterChip(selected = customServer, onClick = { customServer = true }, enabled = !busy, label = { Text(T("رابط سيرفر مخصص")) })
        }
        if (customServer) {
            OutlinedTextField(
                value = serverUrl, onValueChange = { serverUrl = it.trim() }, label = { Text(T("رابط السيرفر (https://...)")) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(), enabled = !busy
            )
        }
        if (manual) {
            OutlinedTextField(
                value = code, onValueChange = { code = it.trim() }, label = { Text(T("رمز الاتصال (يبدأ بـ m_)")) },
                singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy
            )
        }
        OutlinedTextField(
            value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) }, label = { Text(T("الرقم (8 أرقام)")) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), enabled = !busy
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(30) }, label = { Text(T("اسم هذا الهاتف")) },
            singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy
        )
        if (busy && !manual) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                Text(T("جاري البحث عن الكمبيوتر…"), fontWeight = FontWeight.Bold)
            }
        }
        if (error != null) Text(error ?: "", color = RedBtn, fontWeight = FontWeight.Bold)
        Pill(if (busy) (if (manual) T("جاري الربط...") else T("جاري البحث...")) else T("ربط"), Modifier.fillMaxWidth(), GreenBtn) {
            if (busy) return@Pill
            val pinOk = pin.length in 6..8
            if (name.isBlank() || !pinOk || (manual && !code.startsWith("m_"))) {
                error = if (manual) T("تأكد من الرمز (يبدأ بـ m_) والرقم واسم الهاتف") else T("اكتب الرقم المكوّن من 8 أرقام")
                return@Pill
            }
            val api = if (customServer) serverUrl.trim() else Relay.API
            if (customServer && !(api.startsWith("https://") && api.length > 10)) {
                error = T("اكتب رابط السيرفر كاملًا ويبدأ بـ https://")
                return@Pill
            }
            error = null
            busy = true
            scope.launch {
                try {
                    val shop = if (manual) Hub.pair(code, pin, name.trim(), api) else Hub.pairByPin(pin, name.trim(), api)
                    Hub.addShop(shop)
                    Toast.makeText(ctx, T("تم ربط «${shop.name}»"), Toast.LENGTH_LONG).show()
                    code = ""
                    pin = ""
                    onDone()
                } catch (e: RemoteError) {
                    error = e.message
                } finally {
                    busy = false
                }
            }
        }
        TextButton(onClick = { manual = !manual; error = null }, enabled = !busy) {
            Text(if (manual) T("← الرجوع إلى الربط التلقائي بالرقم فقط") else T("إدخال يدوي (لدي رمز الاتصال m_)"))
        }
    }
}

// ============================================================================ me
@Composable
fun MeScreen(shops: List<Shop>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(110.dp).clip(CircleShape).background(Ink, CircleShape), contentAlignment = Alignment.Center) {
            val pic = Look.profilePic
            if (pic != null) Image(pic, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text(Look.cfg.profileName.trim().take(1).ifBlank { "👤" }, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        // the profile name, picture + line under it are set in the Admin Panel (default: USER)
        if (Look.cfg.profileName.isNotBlank()) Text(Look.cfg.profileName, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (Look.cfg.profileTitle.isNotBlank()) Text(T(Look.cfg.profileTitle), fontSize = 15.sp, color = Color.Gray)
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F1F1))) {
            Column(Modifier.padding(14.dp)) {
                Text(T("عدد المحلات المرتبطة: ${shops.size}"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (shops.isNotEmpty()) {
            Text(T("إشعارات الورديات"), fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
            for (s in shops) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = s.notify, onCheckedChange = { Hub.setNotify(s.id, it) })
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(Look.cfg.appName.trim(), fontSize = 12.sp, color = Color.Gray)
    }
}
