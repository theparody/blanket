package com.febihub.blanket

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Gece ve battaniye renkleri. */
object Renk {
    val Gece = Color(0xFF11142A)
    val Derin = Color(0xFF0A0B14)
    val Yuzey = Color(0xFF1C1F33)
    val Isik = Color(0xFFFFE3C2)
    val Seftali = Color(0xFFF2A98B)
    val Gul = Color(0xFFC76B8F)
    val Mor = Color(0xFF6A4C93)
    val Lacivert = Color(0xFF343064)
    val Kirmizi = Color(0xFFFF453A)
    val Yesil = Color(0xFF30D158)
    val Yazi = Color.White
    val Soluk = Color(0xB3FFFFFF)
    val Cam = Color(0x24FFFFFF)
}

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold), Font(R.font.inter_700, FontWeight.Bold),
)

object Yazi {
    val Dev = TextStyle(color = Color.White, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.035).em)
    val Baslik = TextStyle(color = Color.White, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.02).em)
    val Govde = TextStyle(color = Color.White, fontFamily = Inter, fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.012).em)
    val Vurgu = Govde.copy(fontWeight = FontWeight.SemiBold)
    val Kucuk = TextStyle(color = Color.White, fontFamily = Inter, fontSize = 14.sp, lineHeight = 19.sp)
    val Etiket = TextStyle(color = Color.White, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp)
}

@Composable
fun Tema(icerik: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Renk.Seftali, surface = Renk.Yuzey, background = Renk.Gece, onSurface = Renk.Yazi),
) { CompositionLocalProvider(LocalTextStyle provides Yazi.Govde.copy(color = Renk.Yazi), content = icerik) }

/** Basınca hafifçe küçülen dokunma alanı. */
fun Modifier.dokun(ad: String? = null, acik: Boolean = true, yap: () -> Unit) = composed {
    val kaynak = remember { MutableInteractionSource() }
    val basili by kaynak.collectIsPressedAsState()
    val olcek by animateFloatAsState(if (basili) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "bas")
    this.scale(olcek).clickable(kaynak, null, enabled = acik, onClickLabel = ad, role = Role.Button, onClick = yap)
}

@Composable
fun Simge(@DrawableRes no: Int, ad: String?, boy: Dp = 24.dp, renk: Color = Renk.Yazi, modifier: Modifier = Modifier) =
    Icon(painterResource(no), ad, modifier.size(boy), renk)

@Composable
fun BuyukDugme(
    yazi: String, modifier: Modifier = Modifier, dolu: Boolean = true, acik: Boolean = true, bekliyor: Boolean = false,
    zemin: Color = if (dolu) Color.White else Color(0x33FFFFFF), renk: Color = if (dolu) Renk.Gece else Color.White,
    @DrawableRes simge: Int? = null, yap: () -> Unit,
) = Row(
    modifier.dokun(acik = acik && !bekliyor, yap = yap).clip(RoundedCornerShape(18.dp))
        .background(if (acik) zemin else zemin.copy(alpha = zemin.alpha * 0.4f)).defaultMinSize(minHeight = 56.dp).padding(horizontal = 12.dp, vertical = 14.dp),
    Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    if (bekliyor) CircularProgressIndicator(Modifier.size(22.dp), renk, 2.5.dp)
    else { simge?.let { Simge(it, null, 20.dp, renk) }; Text(yazi, style = Yazi.Vurgu, color = if (acik) renk else renk.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun YuvarlakDugme(
    @DrawableRes simge: Int, ad: String, modifier: Modifier = Modifier, boy: Dp = 54.dp,
    zemin: Color = Renk.Cam, renk: Color = Color.White, rozet: Int = 0, acik: Boolean = true, yap: () -> Unit,
) = Box(modifier.dokun(ad, acik, yap)) {
    Box(Modifier.size(boy).clip(CircleShape).background(zemin), Alignment.Center) { Simge(simge, ad, boy * 0.42f, if (acik) renk else renk.copy(alpha = 0.35f)) }
    if (rozet > 0) Box(
        Modifier.align(Alignment.TopEnd).defaultMinSize(19.dp, 19.dp).clip(CircleShape).background(Renk.Kirmizi).padding(horizontal = 5.dp), Alignment.Center,
    ) { Text(if (rozet > 99) "99+" else "$rozet", style = Yazi.Etiket) }
}

/** Açıkken yeşil pil simgesi. */
@Composable
fun PilDugmesi(acik: Boolean, boy: Dp, zemin: Color = Renk.Cam, yap: (Boolean) -> Unit) = YuvarlakDugme(
    R.drawable.i_pil, if (acik) "Pil tasarrufunu kapat" else "Pil tasarrufunu aç", boy = boy, zemin = if (acik) Renk.Yesil else zemin, renk = if (acik) Renk.Gece else Color.White,
) { yap(!acik) }

/** Kamerası kapalı kişinin yerini tutan baş harfler. */
@Composable
fun Harfler(ad: String, modifier: Modifier = Modifier, boy: Dp = 64.dp) {
    val renkler = KISI_RENKLERI[(ad.hashCode() and 0x7fffffff) % KISI_RENKLERI.size]
    val harf = ad.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase(java.util.Locale("tr")) }
    Box(modifier.size(boy).clip(CircleShape).background(Brush.linearGradient(renkler)), Alignment.Center) {
        Text(harf, style = Yazi.Baslik.copy(fontSize = (boy.value * 0.36f).sp))
    }
}
private val KISI_RENKLERI = listOf(
    listOf(Color(0xFFF2A98B), Color(0xFFC0567A)), listOf(Color(0xFF7F8CE8), Color(0xFF4B3F92)),
    listOf(Color(0xFF6FC2B4), Color(0xFF2C6B80)), listOf(Color(0xFFE6B45A), Color(0xFFB3603D)), listOf(Color(0xFFC98BDB), Color(0xFF6A4C93)),
)

/** iOS denetim merkezindeki gibi dolan ses çubuğu. Dokunulan yere gider, sürüklenir. */
@Composable
fun FilmSesiCubugu(seviye: Float, modifier: Modifier = Modifier, boy: Dp = 44.dp, degisti: (Float) -> Unit) {
    var elde by remember { mutableStateOf<Float?>(null) }
    val v = elde ?: seviye
    val yap by rememberUpdatedState(degisti)
    // Bırakınca, yeni seviye karşıdan dönene kadar çubuk eski yerine sıçramasın.
    LaunchedEffect(elde, seviye) { if (elde != null) { delay(900); elde = null } }
    BoxWithConstraints(
        modifier.height(boy).clip(CircleShape).background(Color(0x59FFFFFF).compositeOver(Color(0xCC1C1F33)))
            .semantics(mergeDescendants = true) {
                contentDescription = "Film sesi"
                progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f)
                setProgress { yap(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun git(x: Float) { val y = (x / size.width * 20).roundToInt().coerceIn(0, 20) / 20f; if (y != elde) { elde = y; yap(y) } }
                    val ilk = awaitFirstDown(); ilk.consume(); git(ilk.position.x)
                    while (true) { val o = awaitPointerEvent().changes.firstOrNull { it.id == ilk.id } ?: break; if (!o.pressed) { o.consume(); break }; git(o.position.x); o.consume() }
                }
            },
        Alignment.CenterStart,
    ) {
        Box(Modifier.width(maxWidth * v).fillMaxHeight().background(Color.White))
        Simge(R.drawable.i_ses, null, boy * 0.45f, if (maxWidth * v > boy * 0.8f) Renk.Gece else Color.White, Modifier.padding(start = boy * 0.32f).align(Alignment.CenterStart))
    }
}

/** Videonun neresinde olduğun; sürüklerken yalnız çubuk gider, bırakınca video atlar. */
@Composable
fun IlerlemeCubugu(konum: Long, sure: Long, modifier: Modifier = Modifier, git: (Long) -> Unit) {
    var elde by remember { mutableStateOf<Float?>(null) }
    val v = elde ?: if (sure > 0) (konum.toFloat() / sure).coerceIn(0f, 1f) else 0f
    val yap by rememberUpdatedState(git)
    val uzun by rememberUpdatedState(sure)
    var birakildi by remember { mutableStateOf(0) }
    LaunchedEffect(birakildi) { delay(700); elde = null } // video yeni yerine varana kadar çubuk geri sıçramasın
    Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(sureYaz((v * sure).toLong()), style = Yazi.Etiket)
        BoxWithConstraints(
            Modifier.weight(1f).height(40.dp)
                .semantics { contentDescription = "Video konumu"; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); setProgress { yap((it * uzun).toLong()); true } }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val ilk = awaitFirstDown(); ilk.consume(); elde = (ilk.position.x / size.width).coerceIn(0f, 1f)
                        while (true) { val o = awaitPointerEvent().changes.firstOrNull { it.id == ilk.id } ?: break; o.consume(); if (!o.pressed) break; elde = (o.position.x / size.width).coerceIn(0f, 1f) }
                        elde?.let { yap((it * uzun).toLong()) }; birakildi++
                    }
                },
            Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
            Box(Modifier.width(maxWidth * v).height(6.dp).clip(CircleShape).background(Color.White))
            Box(Modifier.offset(x = (maxWidth - 16.dp) * v).size(16.dp).clip(CircleShape).background(Color.White))
        }
        Text(sureYaz(sure), style = Yazi.Etiket, color = Renk.Soluk)
    }
}

fun sureYaz(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

// --- görüntü

val LocalEgl = staticCompositionLocalOf<EglBase.Context?> { null }

/** Testler gerçek kamera yerine başka bir şey çizebilsin diye değiştirilebilir. */
val LocalGoruntu = staticCompositionLocalOf<@Composable (VideoTrack?, Boolean, Boolean, (Float) -> Unit) -> Unit> {
    { iz, ayna, doldur, oran -> VideoGoruntu(iz, ayna, doldur, oran) }
}

@Composable
private fun VideoGoruntu(iz: VideoTrack?, ayna: Boolean, doldur: Boolean, oran: (Float) -> Unit) {
    val egl = LocalEgl.current ?: return
    AndroidView(
        factory = { VideoYuzey(it, egl) }, modifier = Modifier.fillMaxSize(),
        update = { it.doldur = doldur; it.oranDegisti = oran; it.ayna(ayna); it.bagla(iz) },
        onRelease = { it.birak() },
    )
}

/** TextureView tabanlı görüntü yüzeyi: köşesi yuvarlanabilir ve yüzen pencerede de çalışır. */
class VideoYuzey(c: Context, egl: EglBase.Context) : TextureView(c), TextureView.SurfaceTextureListener, VideoSink {
    private val cizici = EglRenderer("yuzey").apply { init(egl, EglBase.CONFIG_PLAIN, GlRectDrawer()) }
    private var iz: VideoTrack? = null
    private var takili = false
    private var gorunur = false
    private var birakildi = false
    private var sonOran = 0f
    var doldur = true
        set(v) { field = v; oranAyarla() }
    var oranDegisti: (Float) -> Unit = {}

    init { surfaceTextureListener = this; isOpaque = false }

    fun ayna(a: Boolean) = cizici.setMirror(a)

    fun bagla(yeni: VideoTrack?) {
        if (yeni === iz || birakildi) return
        coz(); cizici.clearImage(); iz = yeni; sonOran = 0f
        if (gorunur) tak()
    }
    private fun tak() { val i = iz; if (!takili && !birakildi && i != null) takili = runCatching { i.addSink(this) }.isSuccess }
    private fun coz() { if (takili) runCatching { iz?.removeSink(this) }; takili = false } // iz çoktan kapanmış olabilir

    /** Pencere arkada kalınca (paylaşan filme geçince) görünmeyen görüntü boşuna çizilmez. */
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); gorunur = v == VISIBLE; if (gorunur) tak() else coz() }

    fun birak() { if (!birakildi) { coz(); iz = null; birakildi = true; cizici.release() } }

    override fun onFrame(kare: VideoFrame) {
        cizici.onFrame(kare)
        val o = kare.rotatedWidth.toFloat() / kare.rotatedHeight
        if (kotlin.math.abs(o - sonOran) > 0.01f) { sonOran = o; post { oranDegisti(o) } }
    }

    private fun oranAyarla() = cizici.setLayoutAspectRatio(if (doldur && height > 0) width.toFloat() / height else 0f)
    override fun onLayout(d: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(d, l, t, r, b); oranAyarla() }
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { if (!birakildi) cizici.createEglSurface(s) }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = oranAyarla()
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        val bitti = CountDownLatch(1); cizici.releaseEglSurface { bitti.countDown() }
        if (!birakildi) bitti.await(500, TimeUnit.MILLISECONDS)
        return true
    }
}
