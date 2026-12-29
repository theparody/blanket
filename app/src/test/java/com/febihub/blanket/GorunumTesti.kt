package com.febihub.blanket

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DIKEY = "w393dp-h852dp-420dpi"
private const val YATAY = "w852dp-h393dp-land-420dpi"

/** Ekranları cihazsız çizer; görüntüler app/build/goruntu klasörüne düşer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = DIKEY)
class GorunumTesti {
    @get:Rule val kural = createAndroidComposeRule<ComponentActivity>()

    private val m = listOf(
        Mesaj("1", "Songül", "Başlatıyor musun?", false), Mesaj("2", "Ferhat", "Açtım, ses geliyor mu", true),
        Mesaj("3", "Songül", "Geliyor", false), Mesaj("4", "Songül", "Bu sahneye dikkat et, sonra soracağım", false),
    )
    private val songul = Kisi("a", "Songül", true, kamera = true)
    private val emre = Kisi("b", "Emre Kaya", true, mikrofon = false)
    private val oda = OdaDurumu("K7M2Q9XZ", "Ferhat", true, sunucu = true, kamera = true)

    private fun cek(ad: String, icerik: @Composable () -> Unit) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            Tema {
                CompositionLocalProvider(LocalGoruntu provides { _, _, doldur, _ ->
                    Canvas(Modifier.fillMaxSize()) {
                        if (doldur) {
                            drawRect(Brush.linearGradient(listOf(Color(0xFF6E5A55), Color(0xFF2B2A3A))))
                            drawCircle(Color(0xFFD9A98C), size.minDimension * 0.2f, Offset(size.width / 2, size.height * 0.42f))
                            drawCircle(Color(0xFF3C4A6B), size.minDimension * 0.42f, Offset(size.width / 2, size.height * 1.02f))
                        } else drawRect(Brush.linearGradient(listOf(Color(0xFF0E3B4D), Color(0xFFDD8A4E), Color(0xFF3A1B2E))))
                    }
                }) { icerik() }
            }
        }
        kural.mainClock.advanceTimeBy(1200)
        kural.onRoot().captureRoboImage("build/goruntu/$ad.png", RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)))
    }

    private val e = object : Eylemler {}
    private val filmli = oda.copy(kisiler = listOf(songul.copy(paylasiyor = true, filmSeviyesi = 0.5f), emre), mesajlar = m)

    @Test fun giris() = cek("01-giris") { Giris("Ferhat", false, null, odaAc = {}) { _, _ -> } }
    @Test @Config(qualifiers = YATAY) fun girisYatay() = cek("02-giris-yatay") { Giris("Ferhat", false, null, odaAc = {}) { _, _ -> } }
    @Test @Config(qualifiers = "w320dp-h568dp-320dpi") fun girisKucuk() = cek("03-giris-kucuk") { Giris("", false, "Bu oda dolu. Bir odada en çok 6 kişi olabilir.", odaAc = {}) { _, _ -> } }
    @Test fun kod() = cek("04-kod") { Box(Modifier.fillMaxSize().background(Renk.Yuzey).padding(top = 40.dp)) { KodGirisi(false) {} } }
    @Test fun yalniz() = cek("05-oda-yalniz") { OdaEkrani(oda, e) }
    @Test fun uclu() = cek("06-oda-uclu") { OdaEkrani(oda.copy(pilTasarrufu = true, kisiler = listOf(songul, emre)), e) }
    @Test fun film() = cek("07-film-dikey") { OdaEkrani(filmli, e) }
    @Test fun filmSohbet() = cek("08-film-dikey-sohbet") { OdaEkrani(filmli, e, ilkSohbet = true) }
    @Test @Config(qualifiers = YATAY) fun filmYatay() = cek("09-film-yatay") { OdaEkrani(filmli.copy(pilTasarrufu = true), e) }
    @Test @Config(qualifiers = YATAY) fun filmYataySohbet() = cek("10-film-yatay-sohbet") { OdaEkrani(filmli, e, ilkSohbet = true) }
    @Test fun paylasan() = cek("11-paylasan") { OdaEkrani(oda.copy(paylasiyorum = true, kisiler = listOf(songul, emre), mesajlar = m), e, false) }
    @Test fun paylasimBilgisi() = cek("12-paylasim-bilgisi") { Box(Modifier.background(Renk.Yuzey).padding(top = 30.dp)) { PaylasimBilgisi(false, {}, {}, {}) } }
    private val videolu = oda.copy(paylasiyorum = true, video = VideoDurumu("Tatil 2026", 754_000, 5_912_000, true), kisiler = listOf(songul), mesajlar = m)
    @Test fun video() = cek("21-video") { OdaEkrani(videolu, e, ilkTepki = true) }
    @Test @Config(qualifiers = YATAY) fun videoYatay() = cek("22-video-yatay") { OdaEkrani(videolu, e, ilkTepki = true) }
    @Test @Config(qualifiers = "w320dp-h568dp-320dpi") fun videoKucuk() = cek("23-video-kucuk") { OdaEkrani(videolu, e) }
    @Test fun davetli() = cek("24-davetli") { Box(Modifier.fillMaxSize().background(Renk.Yuzey).padding(top = 40.dp)) { KodGirisi(false, "K7M2Q9XZ") {} } }
    @Test fun yagmur() = cek("25-tepkiler") { OdaEkrani(filmli, e, tepkiler = kotlinx.coroutines.flow.flow { TepkiTuru.entries.forEach { emit(Tepki(it.kod, "a", "Songül", it)) } }) }
    @Test fun alti() = cek("15-alti-kisi") { OdaEkrani(filmli.copy(kisiler = filmli.kisiler + listOf(songul.copy(id = "c", ad = "Zeynep"), Kisi("d", "Ali"), songul.copy(id = "f", ad = "Deniz"))), e) }
    @Test @Config(qualifiers = YATAY) fun yatayYalniz() = cek("16-oda-yalniz-yatay") { OdaEkrani(oda, e) }

    /** Yüzen pencerelerin gerçekteki gibi yerleşimi. */
    @Composable private fun yuzenSahne(d: OdaDurumu, ayar: Boolean = false, ipucu: Boolean = false, sohbet: Boolean = false) = Box(Modifier.fillMaxSize().background(Color(0xFF22384A))) {
        Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) { YuzenKameralar(d, false, {}, { _, _ -> }, {}, {}, kotlinx.coroutines.flow.flowOf(Tepki("1", "a", "Songül", TepkiTuru.Gulme)), ayar, ipucu = ipucu) }
        if (!sohbet) Box(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 72.dp)) { YuzenDugmeler(d, {}, { _, _ -> }, {}) }
        else Box(Modifier.align(Alignment.TopEnd).padding(end = 124.dp)) { YuzenSohbet(d, {}, { _, _ -> }, {}, {}, {}, true) }
    }
    private val ikili = oda.copy(paylasiyorum = true, kisiler = listOf(songul), mesajlar = m)
    @Test fun yuzen() = cek("13-yuzen") { yuzenSahne(ikili.copy(kisiler = listOf(songul, emre)), ayar = true) }
    @Test @Config(qualifiers = YATAY) fun yuzenYatay() = cek("19-yuzen-yatay") { yuzenSahne(ikili, ipucu = true) }
    @Test fun diger() = cek("29-diger") { Box(Modifier.background(Renk.Yuzey).padding(top = 30.dp)) { DigerIcerigi(filmli.copy(pilTasarrufu = true), e, true, {}, {}) } }
    @Test @Config(qualifiers = "w320dp-h568dp-320dpi") fun odaKucuk() = cek("30-oda-kucuk") { OdaEkrani(oda.copy(kisiler = listOf(songul)), e) }
    @Test @Config(qualifiers = "w360dp-h780dp-480dpi") fun ikiKisiDar() = cek("32-oda-360") { OdaEkrani(oda.copy(kisiler = listOf(songul)), e) }
    @Test fun ikiKisi() = cek("31-oda-iki") { OdaEkrani(oda.copy(kisiler = listOf(songul)), e) }
    @Test @Config(qualifiers = YATAY) fun yuzenYatayAyar() = cek("27-yuzen-yatay-ayar") { yuzenSahne(ikili, ayar = true) }
    @Test @Config(qualifiers = YATAY) fun yuzenYatayAlti() = cek("20-yuzen-yatay-alti") { yuzenSahne(ikili.copy(kisiler = List(5) { songul.copy(id = "$it") })) }
    @Test @Config(qualifiers = YATAY) fun yuzenYazarken() = cek("18-yuzen-yatay-yazarken") { yuzenSahne(ikili, sohbet = true) }

    /** İzleyenin kareleri, paylaşılan görüntüdeki yüzen kareleri (kırmızı) tamamen örtmeli. */
    @Test @Config(qualifiers = YATAY) fun izleyenOrter() {
        val yuz = Yer(0.862f, 0.04f, 0.122f, 0.418f); val dug = Yer(0.93f, 0.7f, 0.052f, 0.1127f)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            Tema {
                CompositionLocalProvider(LocalGoruntu provides { _, _, doldur, oran ->
                    androidx.compose.runtime.LaunchedEffect(Unit) { if (!doldur) oran(2340f / 1080) }
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(if (doldur) Color(0xFF3C4A6B) else Color(0xFF1E5A3A))
                        if (!doldur) {
                            drawRoundRect(Color.Red, Offset(size.width * yuz.x, size.height * yuz.y), androidx.compose.ui.geometry.Size(size.width * yuz.en, size.height * yuz.boy), androidx.compose.ui.geometry.CornerRadius(40f))
                            for (i in 0..0) drawCircle(Color.Red, size.width * dug.en / 2, Offset(size.width * (dug.x + dug.en / 2), size.height * (if (i == 0) dug.y else dug.y + dug.boy) + (if (i == 0) 1 else -1) * size.width * dug.en / 2))
                        }
                    }
                }) { OdaEkrani(filmli.copy(kisiler = listOf(songul.copy(paylasiyor = true, filmSeviyesi = 0.5f, yuzYeri = yuz, dugmeYeri = dug))), e) }
            }
        }
        kural.mainClock.advanceTimeBy(7000)
        kural.onRoot().captureRoboImage("build/goruntu/28-ortme.png", RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)))
        val r = android.graphics.BitmapFactory.decodeFile("build/goruntu/28-ortme.png"); var kirmizi = 0
        for (y in 0 until r.height) for (x in 0 until r.width) r.getPixel(x, y).let { if ((it shr 16 and 255) > 200 && (it shr 8 and 255) < 50 && (it and 255) < 50) kirmizi++ }
        // Kareler arası ince boşluk ve daire kenarı dışında bir şey sızmamalı.
        org.junit.Assert.assertTrue("görünen yüzen kare: $kirmizi", kirmizi < r.width * r.height * 0.002)
    }
}
