package com.febihub.blanket

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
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

/**
 * Paylaşan kişi film uygulamasındayken filmin üstünde duran kameralar ve düğmeler; düzen izleyenin tam ekranıyla aynıdır.
 * Panel yerine ayrı küçük pencereler kullanılır ki aralarından filme dokunulabilsin.
 */
class YuzenPencere(private val baglam: Context, private val oda: Oda) : LifecycleOwner, SavedStateRegistryOwner {
    private val yasam = LifecycleRegistry(this)
    private val kayit = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = yasam
    override val savedStateRegistry get() = kayit.savedStateRegistry
    private val pencereler = baglam.getSystemService(WindowManager::class.java)
    private var odakYon: FocusManager? = null
    private var kucuk by mutableStateOf(false)
    private var sohbetAcik by mutableStateOf(false)
    /** Pencerelerin içindeki asıl alanlar ve sütun sayısı; ekrandaki yer bildirirken hesaplanır. */
    private val ayarlar = baglam.getSharedPreferences("blanket", Context.MODE_PRIVATE)
    /** Kameralara dokunulabildiği yalnız ilk seferde söylenir. */
    private var ipucu by mutableStateOf(!ayarlar.getBoolean("ipucu_kamera2", false))
    private fun ipucuBitti() { if (ipucu) { ipucu = false; ayarlar.edit().putBoolean("ipucu_kamera2", true).apply() } }
    private fun izinli(izin: String, ne: String): Boolean {
        val var_ = ContextCompat.checkSelfPermission(baglam, izin) == PackageManager.PERMISSION_GRANTED
        if (!var_) Toast.makeText(baglam, "$ne izni kapalı. Önce Blanket'i açıp izin ver.", Toast.LENGTH_LONG).show()
        return var_
    }
    private fun mikrofon(ac: Boolean) { if (!ac || izinli(Manifest.permission.RECORD_AUDIO, "Mikrofon")) oda.mikrofon(ac) }
    private fun kamera(ac: Boolean) { if (!ac || izinli(Manifest.permission.CAMERA, "Kamera")) oda.kamera(ac) }

    private var yuz: Pair<Rect, Int>? = null
    private var dugme: Pair<Rect, Int>? = null
    private val ana = Handler(Looper.getMainLooper())

    private val yogunluk get() = baglam.resources.displayMetrics.density
    private val alcak get() = baglam.resources.configuration.screenHeightDp < 480
    private fun px(dp: Int) = (dp * yogunluk).toInt()

    private val kameralar = Parca(Gravity.TOP, px(12), { px(12) }) {
        val d by oda.durum.collectAsStateWithLifecycle()
        // Dikey ekranda sohbetle kameralar yan yana sığmaz.
        if (!(sohbetAcik && LocalConfiguration.current.screenHeightDp >= 480)) YuzenKameralar(d, kucuk, { kucuk = it }, it::suru, it::birak, oda::filmSesi, oda.tepkiler, tepki = oda::tepki, ipucu = ipucu, ipucuBitti = ::ipucuBitti, mikrofon = ::mikrofon, kamera = ::kamera, sohbetAc = { sohbetAc(true) }) { r, sutun -> yuz = r to sutun; bildir() }
        else SideEffect { yuz = null; bildir() }
    }
    private val dugmeler = Parca(Gravity.BOTTOM, px(12), { px(if (alcak) 44 else 72) }) {
        val d by oda.durum.collectAsStateWithLifecycle()
        if (!kucuk && !sohbetAcik) YuzenDugmeler(d, { sohbetAc(true) }, it::suru, it::birak) { r -> dugme = r?.let { a -> a to 1 }; bildir() }
        else SideEffect { dugme = null; bildir() }
    }
    private var sohbet: Parca? = null

    fun ac() {
        kayit.performRestore(null)
        yasam.currentState = Lifecycle.State.RESUMED
        kameralar.ekle(); dugmeler.ekle()
    }

    /** İzleyenler kendi kameralarını bu yerin üstüne koyar; paylaşılan görüntüdekiler altta kalır, kameralar iki kez görünmez. */
    private val bildirim = Runnable { oda.yuzenYeri(yuz?.let(kameralar::yer), dugme?.let(dugmeler::yer)) }
    private fun bildir(sonra: Long = 120) { ana.removeCallbacks(bildirim); ana.postDelayed(bildirim, sonra) }

    private fun sohbetAc(ac: Boolean) {
        if (ac == sohbetAcik) return
        sohbetAcik = ac
        if (!ac) { klavyeyiKapat(); sohbet?.kapat(); sohbet = null; return }
        val yanda = if (alcak) (yuz?.let { it.first.width.toInt() + px(8) } ?: 0) else 0
        sohbet = Parca(Gravity.TOP, px(12) + yanda, { if (alcak) px(8) else px(40) }, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) { p ->
            val d by oda.durum.collectAsStateWithLifecycle()
            odakYon = LocalFocusManager.current
            YuzenSohbet(d, { sohbetAc(false) }, p::suru, p::birak, { basladi -> if (basladi && alcak) p.yukari() }, oda::mesaj)
        }.also { it.ekle() }
    }

    private fun klavyeyiKapat() {
        odakYon?.clearFocus()
        sohbet?.kok?.let { baglam.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
    }

    fun kapat() {
        ana.removeCallbacks(bildirim)
        yasam.currentState = Lifecycle.State.DESTROYED
        sohbet?.kapat(); kameralar.kapat(); dugmeler.kapat()
        oda.yuzenYeri(null, null)
    }

    private fun ekranBoyu(): Pair<Int, Int> {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") pencereler.defaultDisplay.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    /** Sağ kenara bağlı tek bir yüzen pencere; ekran dönünce yine sağda kalır. */
    private inner class Parca(dikey: Int, x0: Int, private val y0: () -> Int, bayrak: Int = PASIF, icerik: @Composable (Parca) -> Unit) {
        private val altta = dikey == Gravity.BOTTOM
        private val yer = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, bayrak, PixelFormat.TRANSLUCENT,
        ).apply { gravity = dikey or Gravity.RIGHT; x = x0; y = y0(); title = "Blanket" }
        val kok = object : FrameLayout(baglam) {
            /** Filme dokununca klavye kapanır; dokunuş filme de ulaşır. */
            override fun dispatchTouchEvent(o: MotionEvent): Boolean {
                if (o.actionMasked == MotionEvent.ACTION_OUTSIDE) { klavyeyiKapat(); return true }
                return super.dispatchTouchEvent(o)
            }
            override fun onConfigurationChanged(y: Configuration?) { super.onConfigurationChanged(y); if (!elle) { yer.y = y0(); guncelle() }; bildir(500) } // ekran döndü, pencere yerine otursun
            override fun dispatchKeyEvent(o: KeyEvent): Boolean {
                if (o.keyCode == KeyEvent.KEYCODE_BACK && sohbetAcik) { if (o.action == KeyEvent.ACTION_UP) sohbetAc(false); return true }
                return super.dispatchKeyEvent(o)
            }
        }.apply {
            setViewTreeLifecycleOwner(this@YuzenPencere); setViewTreeSavedStateRegistryOwner(this@YuzenPencere)
            addView(ComposeView(baglam).apply {
                setViewTreeLifecycleOwner(this@YuzenPencere); setViewTreeSavedStateRegistryOwner(this@YuzenPencere)
                setContent { Tema { CompositionLocalProvider(LocalEgl provides oda.egl.eglBaseContext) { icerik(this@Parca) } } }
            })
        }
        private var ekli = false
        private var elle = false // kullanıcı taşıdıysa ekran dönünce yerine karışılmaz

        fun ekle() { ekli = runCatching { pencereler.addView(kok, yer) }.isSuccess }
        fun kapat() { if (ekli) runCatching { pencereler.removeViewImmediate(kok) }; ekli = false }
        private fun guncelle() { if (ekli) runCatching { pencereler.updateViewLayout(kok, yer) } }
        private fun bosluk() = baglam.resources.displayMetrics.let { (it.widthPixels - kok.width).coerceAtLeast(0) to (it.heightPixels - kok.height).coerceAtLeast(0) }

        fun yukari() { yer.y = 0; guncelle() }
        fun suru(dx: Float, dy: Float) {
            val (bx, by) = bosluk(); elle = true
            yer.x = (yer.x - dx.toInt()).coerceIn(0, bx); yer.y = (yer.y + if (altta) -dy.toInt() else dy.toInt()).coerceIn(0, by); guncelle()
        }
        /** Bırakınca iOS'taki gibi yakın kenara yaslanır. */
        fun birak() {
            val bx = bosluk().first
            ValueAnimator.ofInt(yer.x, if (yer.x < bx / 2) px(12) else (bx - px(12)).coerceAtLeast(0)).apply {
                duration = 220; interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { yer.x = it.animatedValue as Int; guncelle() }
                doOnEnd { bildir() }
                start()
            }
        }
        /** Pencere içindeki alanı ekrana oranla verir. */
        fun yer(alan: Pair<Rect, Int>): Yer {
            val (r, sutun) = alan
            val k = IntArray(2); kok.getLocationOnScreen(k); val (w, h) = ekranBoyu()
            return Yer((k[0] + r.left) / w, (k[1] + r.top) / h, r.width / w, r.height / h, sutun)
        }
    }

    private companion object { const val PASIF = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL }
}

private fun Modifier.suruklenir(suru: (Float, Float) -> Unit, birak: () -> Unit) = pointerInput(Unit) { detectDragGestures(onDragEnd = birak) { o, m -> o.consume(); suru(m.x, m.y) } }

/** Kameralar panelsiz durur. Dokununca film sesi, tepkiler, mikrofon, kamera, sohbet ve küçültme birkaç saniye yanlarında belirir. */
@Composable
fun YuzenKameralar(d: OdaDurumu, kucuk: Boolean, kucult: (Boolean) -> Unit, suru: (Float, Float) -> Unit, birak: () -> Unit, filmSesi: (Float) -> Unit, tepkiler: Flow<Tepki> = emptyFlow(), ilkAyar: Boolean = false, tepki: (TepkiTuru) -> Unit = {}, ipucu: Boolean = false, ipucuBitti: () -> Unit = {}, mikrofon: (Boolean) -> Unit = {}, kamera: (Boolean) -> Unit = {}, sohbetAc: () -> Unit = {}, yerlesti: (Rect, Int) -> Unit = { _, _ -> }) {
    if (kucuk) {
        Box(Modifier.suruklenir(suru, birak).onGloballyPositioned { yerlesti(it.boundsInWindow(), 1) }) { YuvarlakDugme(R.drawable.i_kamera, "Kameraları göster", boy = 44.dp, zemin = Color(0x99221D38)) { kucult(false) } }
        return
    }
    var ayar by remember { mutableStateOf(ilkAyar) }
    var sayi by remember { mutableIntStateOf(0) }
    if (ipucu) LaunchedEffect(Unit) { delay(9000); ipucuBitti() }
    if (!ilkAyar) LaunchedEffect(ayar, d.filmSeviyesi, d.mikrofon, d.kamera, sayi) { if (ayar) { delay(4500); ayar = false } }
    // Kişinin son tepkisi kendi karesinde görünür.
    val sonTepki = remember { mutableStateMapOf<String, Tepki>() }
    LaunchedEffect(tepkiler) { tepkiler.collect { t -> sonTepki[t.kim] = t; launch { delay(2600); if (sonTepki[t.kim] == t) sonTepki.remove(t.kim) } } }
    // Kendi kameran da burada: odada tek başınayken bile nasıl göründüğünü görürsün.
    val yuzler = d.kisiler + Kisi("ben", "Sen", bagli = true, mikrofon = d.mikrofon, kamera = d.kamera, kameraIzi = d.kameram)
    val alcak = LocalConfiguration.current.screenHeightDp < 480
    val sutun = if (yuzler.size <= (if (alcak) 2 else 3)) 1 else if (yuzler.size <= 4 || !alcak) 2 else 3
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedVisibility(ipucu && !ayar, enter = fadeIn(), exit = fadeOut()) {
            Text("Ses, mikrofon ve sohbet için kameralara dokun", Modifier.width(150.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 10.dp), Renk.Gece, style = Yazi.Kucuk.copy(fontWeight = FontWeight.SemiBold))
        }
        AnimatedVisibility(ayar, enter = fadeIn(), exit = fadeOut()) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (d.filmSesiVar) FilmSesiCubugu(d.filmSeviyesi, Modifier.width(196.dp), 40.dp, filmSesi)
                TepkiSecici(boy = 43.dp) { tepki(it); sayi++ }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MikKamDugmeleri(d.mikrofon, d.kamera, mikrofon, kamera, 43.dp, Color(0xE6221D38))
                    YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = 43.dp, zemin = Color(0xE6221D38)) { ayar = false; sohbetAc() }
                    YuvarlakDugme(R.drawable.i_kucult, "Küçült", boy = 43.dp, zemin = Color(0xE6221D38)) { kucult(true) }
                }
            }
        }
        Column(Modifier.suruklenir(suru, birak).dokun("Kameralar") { ayar = !ayar; ipucuBitti() }.onGloballyPositioned { yerlesti(it.boundsInWindow(), sutun) }, Arrangement.spacedBy(8.dp)) {
            yuzler.chunked(sutun).forEach { sira ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sira.forEach { k ->
                        key(k.id) {
                            Box(Modifier.size(104.dp, 78.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF2C2646)), Alignment.Center) {
                                if (k.kamera && k.bagli) LocalGoruntu.current(k.kameraIzi, k.id == "ben" && d.onKamera, true) {} else Harfler(k.ad, boy = 40.dp)
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(30.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
                                Row(Modifier.align(Alignment.BottomStart).padding(8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                                    if (!k.mikrofon) Simge(R.drawable.i_mik_kapali, "Mikrofonu kapalı", 13.dp)
                                    Text(k.ad, style = Yazi.Etiket, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                val t = sonTepki[k.id]; val buyu by animateFloatAsState(if (t != null) 1f else 0f, spring(0.5f, 500f), label = "tepki")
                                if (t != null) Image(painterResource(t.tur.simge), t.tur.ad, Modifier.align(Alignment.TopEnd).padding(5.dp).size(32.dp).graphicsLayer { scaleX = buyu; scaleY = buyu })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YuzenDugmeler(d: OdaDurumu, sohbetAc: () -> Unit, suru: (Float, Float) -> Unit, birak: () -> Unit, yerlesti: (Rect?) -> Unit = {}) {
    val gelen = d.mesajlar.count { !it.benden }
    // Sohbet kapanınca bu içerik yeniden kurulur; o ana dek gelenler görülmüş sayılır.
    val gorulen by remember { mutableIntStateOf(gelen) }
    val son = d.mesajlar.lastOrNull { !it.benden }
    var gorunen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(son?.no) { if (son != null && gelen > gorulen) { gorunen = son.no; delay(5000); gorunen = null } }
    // Sohbet kameraların arkasında saklıdır; filmin üstüne yalnız okunmamış mesaj varken çıkar.
    if (gelen <= gorulen) { SideEffect { yerlesti(null) }; return }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        if (son != null && gorunen == son.no) MesajBalonu(son, Modifier.dokun("Sohbeti aç", yap = sohbetAc), adli = true)
        Box(Modifier.suruklenir(suru, birak).onGloballyPositioned { yerlesti(it.boundsInWindow()) }) {
            YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = 44.dp, zemin = Color(0x99221D38), rozet = (gelen - gorulen).coerceAtLeast(0), yap = sohbetAc)
        }
    }
}

@Composable
fun YuzenSohbet(d: OdaDurumu, kapat: () -> Unit, suru: (Float, Float) -> Unit, birak: () -> Unit, yaziyor: (Boolean) -> Unit, mesaj: (String) -> Unit, ilkOdak: Boolean = false) =
    Sohbet(d.mesajlar, kapat, Modifier.width(300.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xF2221D38)), Modifier.suruklenir(suru, birak), 300.dp, yaziyor, ilkOdak, mesaj)
