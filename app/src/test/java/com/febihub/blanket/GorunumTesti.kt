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
    @Test fun uclu() = cek("06-oda-uclu") { OdaEkrani(oda.copy(kisiler = listOf(songul, emre)), e) }
    @Test fun film() = cek("07-film-dikey") { OdaEkrani(filmli, e) }
    @Test fun filmSohbet() = cek("08-film-dikey-sohbet") { OdaEkrani(filmli, e, ilkSohbet = true) }
    @Test @Config(qualifiers = YATAY) fun filmYatay() = cek("09-film-yatay") { OdaEkrani(filmli, e) }
    @Test @Config(qualifiers = YATAY) fun filmYataySohbet() = cek("10-film-yatay-sohbet") { OdaEkrani(filmli, e, ilkSohbet = true) }
    @Test fun paylasan() = cek("11-paylasan") { OdaEkrani(oda.copy(paylasiyorum = true, kisiler = listOf(songul, emre), mesajlar = m), e, false) }
    @Test fun paylasimBilgisi() = cek("12-paylasim-bilgisi") { Box(Modifier.background(Renk.Yuzey).padding(top = 30.dp)) { PaylasimBilgisi(false, {}, {}, {}) } }
    @Test fun yuzen() = cek("13-yuzen") { Box(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp)) { YuzenIcerik(oda.copy(kisiler = listOf(songul, emre)), { _, _ -> }, {}, {}, {}) } }
    @Test fun yuzenYalniz() = cek("17-yuzen-yalniz") { Box(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp)) { YuzenIcerik(oda, { _, _ -> }, {}, {}, {}) } }
    @Test @Config(qualifiers = YATAY) fun yuzenYatay() = cek("19-yuzen-yatay") { Box(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp)) { YuzenIcerik(oda.copy(kisiler = listOf(songul)), { _, _ -> }, {}, {}, {}) } }
    @Test @Config(qualifiers = YATAY) fun yuzenYatayAlti() = cek("20-yuzen-yatay-alti") { Box(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp)) { YuzenIcerik(oda.copy(kisiler = List(5) { songul.copy(id = "$it") }), { _, _ -> }, {}, {}, {}) } }
    private val videolu = oda.copy(paylasiyorum = true, video = VideoDurumu("Tatil 2026", 754_000, 5_912_000, true), kisiler = listOf(songul), mesajlar = m)
    @Test fun video() = cek("21-video") { OdaEkrani(videolu, e, ilkTepki = true) }
    @Test @Config(qualifiers = YATAY) fun videoYatay() = cek("22-video-yatay") { OdaEkrani(videolu, e, ilkTepki = true) }
    @Test @Config(qualifiers = "w320dp-h568dp-320dpi") fun videoKucuk() = cek("23-video-kucuk") { OdaEkrani(videolu, e) }
    @Test fun davetli() = cek("24-davetli") { Box(Modifier.fillMaxSize().background(Renk.Yuzey).padding(top = 40.dp)) { KodGirisi(false, "K7M2Q9XZ") {} } }
    @Test fun yagmur() = cek("25-tepkiler") { OdaEkrani(filmli, e, tepkiler = kotlinx.coroutines.flow.flow { TepkiTuru.entries.forEach { emit(Tepki(it.kod, "a", "Songül", it)) } }) }
    @Test fun yuzenTepki() = cek("26-yuzen-tepki") { Box(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp)) { YuzenIcerik(oda.copy(kisiler = listOf(songul)), { _, _ -> }, {}, {}, {}, tepkiler = kotlinx.coroutines.flow.flowOf(Tepki("1", "a", "Songül", TepkiTuru.Gulme)), ilkTepki = true) } }
    @Test fun yuzenSohbet() = cek("14-yuzen-sohbet") { Column(Modifier.fillMaxSize().background(Color(0xFF22384A)).padding(24.dp), horizontalAlignment = Alignment.End) { YuzenIcerik(filmli, { _, _ -> }, {}, {}, {}, sohbet = true) } }
    @Test @Config(qualifiers = YATAY) fun yuzenYazarken() = cek("18-yuzen-yatay-yazarken") { Column(Modifier.fillMaxSize().background(Color(0xFF22384A)), horizontalAlignment = Alignment.End) { YuzenIcerik(filmli, { _, _ -> }, {}, {}, {}, sohbet = true, ilkOdak = true) } }
    @Test fun alti() = cek("15-alti-kisi") { OdaEkrani(filmli.copy(kisiler = filmli.kisiler + listOf(songul.copy(id = "c", ad = "Zeynep"), Kisi("d", "Ali"), songul.copy(id = "f", ad = "Deniz"))), e) }
    @Test @Config(qualifiers = YATAY) fun yatayYalniz() = cek("16-oda-yalniz-yatay") { OdaEkrani(oda, e) }
}
