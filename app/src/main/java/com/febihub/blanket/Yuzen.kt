package com.febihub.blanket

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** Paylaşan kişi film uygulamasındayken filmin üstünde duran kameralar ve sohbet. */
class YuzenPencere(private val baglam: Context, private val oda: Oda) : LifecycleOwner, SavedStateRegistryOwner {
    private val yasam = LifecycleRegistry(this)
    private val kayit = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = yasam
    override val savedStateRegistry get() = kayit.savedStateRegistry
    private val pencereler = baglam.getSystemService(WindowManager::class.java)
    private var gorunum: View? = null
    private var odakYon: FocusManager? = null
    private var sohbetAcik by mutableStateOf(false)
    private val yer = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, PASIF, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 160; title = "Blanket" }

    fun ac() {
        kayit.performRestore(null)
        yasam.currentState = Lifecycle.State.RESUMED
        val g = ComposeView(baglam).apply {
            setViewTreeLifecycleOwner(this@YuzenPencere); setViewTreeSavedStateRegistryOwner(this@YuzenPencere)
            setContent {
                val d by oda.durum.collectAsStateWithLifecycle()
                odakYon = LocalFocusManager.current
                Tema { CompositionLocalProvider(LocalEgl provides oda.egl.eglBaseContext) { YuzenIcerik(d, ::suru, ::birak, ::odaklan, oda::mesaj, sohbetAcik, ::yaziyor, filmSesi = oda::filmSesi, tepkiler = oda.tepkiler, tepki = oda::tepki) } }
            }
        }
        val kok = object : FrameLayout(baglam) {
            /** Filme dokununca klavye kapanır; dokunuş filme de ulaşır. */
            override fun dispatchTouchEvent(o: MotionEvent): Boolean {
                if (o.actionMasked == MotionEvent.ACTION_OUTSIDE) { klavyeyiKapat(); return true }
                return super.dispatchTouchEvent(o)
            }
            override fun dispatchKeyEvent(o: KeyEvent): Boolean {
                if (o.keyCode == KeyEvent.KEYCODE_BACK && sohbetAcik) { if (o.action == KeyEvent.ACTION_UP) odaklan(false); return true }
                return super.dispatchKeyEvent(o)
            }
        }
        kok.setViewTreeLifecycleOwner(this); kok.setViewTreeSavedStateRegistryOwner(this)
        kok.addView(g); gorunum = kok
        runCatching { pencereler.addView(kok, yer) }.onFailure { gorunum = null }
    }

    private fun guncelle() { gorunum?.let { runCatching { pencereler.updateViewLayout(it, yer) } } }
    private fun sinir(): Pair<Int, Int> = baglam.resources.displayMetrics.let { it.widthPixels - (gorunum?.width ?: 0) to it.heightPixels - (gorunum?.height ?: 0) }

    private fun suru(dx: Float, dy: Float) {
        val (sx, sy) = sinir()
        yer.x = (yer.x + dx.toInt()).coerceIn(0, sx.coerceAtLeast(0)); yer.y = (yer.y + dy.toInt()).coerceIn(0, sy.coerceAtLeast(0)); guncelle()
    }

    /** Bırakınca iOS'taki gibi yakın kenara yaslanır. */
    private fun birak() {
        val sx = sinir().first.coerceAtLeast(0)
        ValueAnimator.ofInt(yer.x, if (yer.x < sx / 2) 24 else (sx - 24).coerceAtLeast(0)).apply {
            duration = 220; interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { yer.x = it.animatedValue as Int; guncelle() }; start()
        }
    }

    /** Klavye yalnız sohbet açıkken gerekir; öbür zamanlarda dokunuşlar film uygulamasınındır. */
    private fun odaklan(ac: Boolean) {
        if (!ac) klavyeyiKapat()
        sohbetAcik = ac
        yer.flags = if (ac) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else PASIF
        if (ac) yer.y = yer.y.coerceAtMost(80)
        guncelle()
    }

    /** Yatayda klavye ekranın çoğunu kaplar; yazarken pencere en üste çıkar. */
    private fun yaziyor(basladi: Boolean) {
        if (basladi && baglam.resources.configuration.screenHeightDp < 480) { yer.y = 0; guncelle() }
    }

    private fun klavyeyiKapat() {
        odakYon?.clearFocus()
        gorunum?.let { baglam.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
    }

    fun kapat() {
        yasam.currentState = Lifecycle.State.DESTROYED
        gorunum?.let { runCatching { pencereler.removeViewImmediate(it) } }; gorunum = null
    }

    private companion object { const val PASIF = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun YuzenIcerik(d: OdaDurumu, suru: (Float, Float) -> Unit, birak: () -> Unit, odaklan: (Boolean) -> Unit, mesaj: (String) -> Unit, sohbet: Boolean = false, yaziyor: (Boolean) -> Unit = {}, ilkOdak: Boolean = false, filmSesi: (Float) -> Unit = {}, tepkiler: Flow<Tepki> = emptyFlow(), tepki: (TepkiTuru) -> Unit = {}, ilkTepki: Boolean = false) {
    // Kişinin son tepkisi kendi karesinde görünür.
    val sonTepki = remember { mutableStateMapOf<String, Tepki>() }
    LaunchedEffect(tepkiler) { tepkiler.collect { t -> sonTepki[t.kim] = t; launch { delay(2600); if (sonTepki[t.kim] == t) sonTepki.remove(t.kim) } } }
    var tepkiAcik by remember { mutableStateOf(ilkTepki) }
    if (!ilkTepki) LaunchedEffect(tepkiAcik, sonTepki["ben"]) { if (tepkiAcik) { delay(5000); tepkiAcik = false } }
    var kucuk by remember { mutableStateOf(false) }
    var gorulen by remember { mutableIntStateOf(d.mesajlar.count { !it.benden }) }
    val gelen = d.mesajlar.count { !it.benden }
    val suruklenir = Modifier.pointerInput(Unit) { detectDragGestures(onDragEnd = birak) { o, m -> o.consume(); suru(m.x, m.y) } }
    if (sohbet) {
        LaunchedEffect(gelen) { gorulen = gelen }
        Sohbet(d.mesajlar, { odaklan(false) }, Modifier.width(300.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xF21C1F33)), suruklenir, 300.dp, yaziyor, ilkOdak, mesaj)
        return
    }
    val rozet = (gelen - gorulen).coerceAtLeast(0)
    if (kucuk) {
        Box(suruklenir.padding(4.dp)) { YuvarlakDugme(R.drawable.i_kamera, "Kameraları göster", boy = 48.dp, zemin = Color(0xE61C1F33), rozet = rozet) { kucuk = false } }
        return
    }
    val son = d.mesajlar.lastOrNull { !it.benden }
    var gorunen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(son?.no) { if (son != null && gelen > gorulen) { gorunen = son.no; delay(5000); gorunen = null } }
    // Kendi kameran da burada: odada tek başınayken bile nasıl göründüğünü görürsün.
    val yuzler = d.kisiler + Kisi("ben", "Sen", bagli = true, mikrofon = d.mikrofon, kamera = d.kamera, kameraIzi = d.kameram)
    // Yatay ekran alçaktır: kameralar küçülüp yan yana dizilir ki düğmeler dışarıda kalmasın.
    val alcak = LocalConfiguration.current.screenHeightDp < 480
    val sutun = if (alcak) (if (yuzler.size > 4) 3 else yuzler.size.coerceAtMost(2)) else if (yuzler.size > 2) 2 else 1
    val karoEn = if (sutun == 1) 128.dp else if (alcak) 92.dp else 100.dp
    val karoBoy = if (alcak) 70.dp else if (sutun == 1) 112.dp else 86.dp
    val en = karoEn * sutun + 6.dp * (sutun - 1)
    Column(suruklenir.clip(RoundedCornerShape(24.dp)).background(Color(0xD91C1F33)).padding(6.dp), Arrangement.spacedBy(6.dp)) {
        yuzler.chunked(sutun).forEach { sira ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sira.forEach { k ->
                    key(k.id) {
                        Box(Modifier.size(karoEn, karoBoy).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2E47)), Alignment.Center) {
                            if (k.kamera && k.bagli) LocalGoruntu.current(k.kameraIzi, k.id == "ben" && d.onKamera, true) {} else Harfler(k.ad, boy = 44.dp)
                            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
                            Text(k.ad, Modifier.align(Alignment.BottomStart).padding(8.dp, 6.dp), style = Yazi.Etiket, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val t = sonTepki[k.id]; val buyu by animateFloatAsState(if (t != null) 1f else 0f, spring(0.5f, 500f), label = "tepki")
                            if (t != null) Image(painterResource(t.tur.simge), t.tur.ad, Modifier.align(Alignment.TopEnd).padding(5.dp).size(34.dp).graphicsLayer { scaleX = buyu; scaleY = buyu })
                        }
                    }
                }
            }
        }
        if (son != null && gorunen == son.no) Text("${son.ad}: ${son.metin}", Modifier.width(en).padding(4.dp), style = Yazi.Etiket, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (d.filmSesiVar) FilmSesiCubugu(d.filmSeviyesi, Modifier.width(en), 36.dp, filmSesi)
        if (tepkiAcik) Row(Modifier.width(en), Arrangement.SpaceBetween) {
            TepkiTuru.entries.forEach { t -> Image(painterResource(t.simge), t.ad, Modifier.dokun(t.ad) { tepki(t) }.size(if (sutun == 1) 31.dp else 40.dp).padding(2.dp)) }
        }
        Row(Modifier.width(en), Arrangement.SpaceBetween) {
            YuvarlakDugme(R.drawable.i_tepki, "Tepki gönder", boy = 40.dp, zemin = if (tepkiAcik) Color(0x59FFFFFF) else Renk.Cam) { tepkiAcik = !tepkiAcik }
            YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = 40.dp, rozet = rozet) { odaklan(true) }
            YuvarlakDugme(R.drawable.i_kucult, "Küçült", boy = 40.dp) { kucuk = true }
        }
    }
}
