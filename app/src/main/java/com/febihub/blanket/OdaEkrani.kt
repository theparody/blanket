package com.febihub.blanket

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Oda ekranının dışarıya yaptırdığı işler. */
interface Eylemler {
    fun mikrofon(ac: Boolean) {}
    fun kamera(ac: Boolean) {}
    fun cevir() {}
    fun paylas() {}
    fun paylasmayiBirak() {}
    fun yuzenIzni() {}
    fun mesaj(metin: String) {}
    fun filmSesi(seviye: Float) {}
    fun davet() {}
    fun kopyala() {}
    fun tamEkran(ac: Boolean) {}
    fun ayril() {}
    fun videoSec() {}
    fun pilTasarrufu(ac: Boolean) {}
    fun videoOynatDurdur() {}
    fun videoGit(ms: Long) {}
    fun konusuncaKis(ac: Boolean) {}
    fun tepki(t: TepkiTuru) {}
}

@Composable
fun OdaEkrani(d: OdaDurumu, e: Eylemler, yuzenIzinVar: Boolean = true, ilkSohbet: Boolean = false, tepkiler: Flow<Tepki> = emptyFlow(), ilkTepki: Boolean = false) {
    var tepkiAcik by remember { mutableStateOf(ilkTepki) }
    var tepkiSayisi by remember { mutableIntStateOf(0) }
    if (!ilkTepki) LaunchedEffect(tepkiAcik, tepkiSayisi) { if (tepkiAcik) { delay(5000); tepkiAcik = false } }
    var diger by rememberSaveable { mutableStateOf(false) }
    var yuzler by rememberSaveable { mutableStateOf(true) }
    val tepkiSec: @Composable (Modifier) -> Unit = { m -> TepkiSecici(m) { e.tepki(it); tepkiSayisi++ } }
    var sohbet by rememberSaveable { mutableStateOf(ilkSohbet) }
    var paylasimSor by rememberSaveable { mutableStateOf(false) }
    var gorulen by rememberSaveable { mutableIntStateOf(0) }
    val gelen = d.mesajlar.count { !it.benden }
    if (sohbet) LaunchedEffect(gelen) { gorulen = gelen }
    val rozet = if (sohbet) 0 else (gelen - gorulen).coerceAtLeast(0)
    val paylasBas = { if (d.paylasiyorum) e.paylasmayiBirak() else paylasimSor = true }

    BoxWithConstraints(Modifier.fillMaxSize().background(Renk.Gece)) {
        val film = d.film
        val yatay = maxWidth > maxHeight
        if (yatay && film != null) {
            YatayFilm(d, film, e, sohbet, rozet, { sohbet = it }, yuzler, { diger = true }, tepkiSayisi, tepkiSec)
        } else BattaniyeZemini()
        if (!(yatay && film != null)) Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            UstCubuk(d, e) { diger = true }
            Row(Modifier.weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (film != null) {
                        Perde(film, Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)), enCok = this@BoxWithConstraints.maxHeight * 0.45f) {
                            YuvarlakDugme(R.drawable.i_buyut, "Tam ekran", Modifier.align(Alignment.BottomEnd).padding(10.dp), 40.dp, Color(0x99000000)) { e.tamEkran(true) }
                        }
                        d.video?.let { VideoKumandasi(it, e, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), ikiSatir = !yatay && this@BoxWithConstraints.maxHeight > 700.dp) }
                        film.filmSeviyesi?.let { SesSatiri(it, d, e, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (d.ekraniPaylasiyorum) PaylasimKarti(d, e, yuzenIzinVar)
                    Box(Modifier.weight(1f)) {
                        Izgara(d, if (film != null || d.paylasiyorum) ({ tepkiAcik = !tepkiAcik }) else null, Modifier.fillMaxSize().padding(horizontal = 12.dp), yatay)
                        if (d.kisiler.isEmpty()) DavetKarti(d, e, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 14.dp))
                        androidx.compose.animation.AnimatedVisibility(tepkiAcik, Modifier.align(Alignment.BottomCenter), fadeIn() + slideInVertically { it / 2 }, fadeOut()) { tepkiSec(Modifier) }
                        if (!sohbet && !tepkiAcik) SonMesaj(d, Modifier.align(Alignment.BottomCenter).padding(12.dp)) { sohbet = true }
                    }
                    Dugmeler(d, e, rozet, { sohbet = !sohbet }, paylasBas, { tepkiAcik = !tepkiAcik }, Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 12.dp))
                }
                if (yatay && sohbet) Sohbet(d.mesajlar, { sohbet = false }, Modifier.width(300.dp).fillMaxHeight().imePadding().padding(end = 12.dp).clip(RoundedCornerShape(24.dp)).background(Renk.Yuzey), yolla = e::mesaj)
            }
        }
        // Dikeyde sohbet alttan açılır; film üstte görünür kalır.
        AnimatedVisibility(sohbet && !yatay, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
            Sohbet(
                d.mesajlar, { sohbet = false },
                Modifier.imePadding().fillMaxWidth().height(this@BoxWithConstraints.maxHeight * 0.48f).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Renk.Yuzey).navigationBarsPadding(),
                yolla = e::mesaj,
            )
        }
        TepkiYagmuru(tepkiler, Modifier.fillMaxSize())
    }
    if (diger) DigerSayfasi(d, e, yuzler, if (d.film != null) ({ yuzler = it }) else null) { diger = false }
    if (paylasimSor) PaylasimSayfasi(yuzenIzinVar, e) { paylasimSor = false }
}

/** Giriş ekranındaki battaniye odada da ayakucunda durur; düğmeler onun üstündedir. */
@Composable
private fun BattaniyeZemini() {
    val alt = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Canvas(Modifier.fillMaxSize()) {
        val t = size.height - (alt + 100.dp).toPx(); val g = 5.dp.toPx()
        kat(t, g, 0.5f, Color(0xFFC98472), size.height)
        kat(t + 13.dp.toPx(), g, 1.7f, Color(0xFF94506F), size.height)
        kat(t + 27.dp.toPx(), g, 3.0f, Color(0xFF4A3872), size.height)
    }
}

/** Ara sıra gereken ayarlar; simge yerine yazıyla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DigerSayfasi(d: OdaDurumu, e: Eylemler, yuzler: Boolean, yuzlerDegisti: ((Boolean) -> Unit)?, kapat: () -> Unit) = ModalBottomSheet(
    kapat, sheetState = rememberModalBottomSheetState(true), containerColor = Renk.Yuzey, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
) { DigerIcerigi(d, e, yuzler, yuzlerDegisti, kapat) }

@Composable
fun DigerIcerigi(d: OdaDurumu, e: Eylemler, yuzler: Boolean, yuzlerDegisti: ((Boolean) -> Unit)?, kapat: () -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
) {
    AyarSatiri(R.drawable.i_pil, "Pil tasarrufu", "Görüntü biraz küçülür, telefon daha az yorulur.", d.pilTasarrufu) { e.pilTasarrufu(!d.pilTasarrufu) }
    if (yuzlerDegisti != null) AyarSatiri(R.drawable.i_pencere, "Filmde kameraları göster", "Tam ekranda izlerken kameralar kenarda durur.", yuzler) { yuzlerDegisti(!yuzler) }
    if (d.kamera) AyarSatiri(R.drawable.i_cevir, "Kamerayı çevir", if (d.onKamera) "Arka kameraya geç." else "Ön kameraya geç.", null) { e.cevir(); kapat() }
}

@Composable
private fun AyarSatiri(simge: Int, baslik: String, aciklama: String, acik: Boolean?, yap: () -> Unit) = Row(
    Modifier.fillMaxWidth().dokun(yap = yap).padding(vertical = 13.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Simge(simge, null, 24.dp, Renk.Seftali)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Text(baslik, style = Yazi.Vurgu); Text(aciklama, style = Yazi.Kucuk, color = Renk.Soluk) }
    if (acik != null) {
        val yer by animateDpAsState(if (acik) 20.dp else 0.dp, label = "anahtar")
        Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(if (acik) Renk.Yesil else Renk.Cam).padding(2.dp).semantics { stateDescription = if (acik) "Açık" else "Kapalı" }) {
            Box(Modifier.offset(x = yer).size(27.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun UstCubuk(d: OdaDurumu, e: Eylemler, diger: () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(if (d.kisiler.isEmpty()) "Odan hazır" else "${d.kisiler.size + 1} kişi", style = Yazi.Vurgu)
        Text(
            when { !d.sunucu && d.kisiler.none { it.bagli } -> "Bağlanıyor"; d.video != null -> d.video.ad; d.paylasiyorum -> "Ekranını paylaşıyorsun"; d.paylasan != null -> "${d.paylasan!!.ad} paylaşıyor"; else -> "Uçtan uca şifreli" },
            style = Yazi.Kucuk, color = Renk.Soluk, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    YuvarlakDugme(R.drawable.i_diger, "Diğer", boy = 41.dp, yap = diger)
    Row(
        Modifier.dokun("Davet gönder", yap = e::davet).clip(CircleShape).background(Renk.Cam).padding(horizontal = 16.dp, vertical = 11.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) { Text(Kod.goster(d.kod), style = Yazi.Kucuk.copy(fontWeight = Yazi.Vurgu.fontWeight), maxLines = 1); Simge(R.drawable.i_paylas, null, 17.dp) }
}

@Composable
private fun DavetKarti(d: OdaDurumu, e: Eylemler, modifier: Modifier) = Column(
    modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xE6221D38)).padding(20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
) {
    if (d.yalniz && !d.kurucu) Text("Bu odada kimseyi bulamadık. Kodu ve internet bağlantını kontrol et ya da arkadaşının gelmesini bekle.", style = Yazi.Kucuk, color = Renk.Soluk, textAlign = TextAlign.Center)
    else Text("Kodu gönder, gelsinler", style = Yazi.Kucuk, color = Renk.Soluk)
    Text(Kod.goster(d.kod), style = Yazi.Dev.copy(fontSize = Yazi.Dev.fontSize * 0.8f, letterSpacing = Yazi.Kucuk.letterSpacing), maxLines = 1)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BuyukDugme("Kopyala", Modifier.weight(1f), dolu = false, simge = R.drawable.i_kopyala, yap = e::kopyala)
        BuyukDugme("Gönder", Modifier.weight(1f), simge = R.drawable.i_paylas, yap = e::davet)
    }
}

@Composable
private fun PaylasimKarti(d: OdaDurumu, e: Eylemler, yuzenIzinVar: Boolean) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp).clip(RoundedCornerShape(24.dp)).background(Renk.Yuzey).padding(18.dp), Arrangement.spacedBy(12.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Renk.Yesil.copy(alpha = 0.2f)), Alignment.Center) { Simge(R.drawable.i_ekran, null, 20.dp, Renk.Yesil) }
        Column(Modifier.weight(1f)) {
            Text("Ekranın paylaşılıyor", style = Yazi.Vurgu)
            Text(if (yuzenIzinVar) "Filmi aç; kameralar ve sohbet filmin üstünde yüzer." else "Filmi aç ve oynat.", style = Yazi.Kucuk, color = Renk.Soluk)
        }
    }
    if (!d.filmSesiVar) Text(if (Build.VERSION.SDK_INT < 29) "Android 10 öncesinde film sesi paylaşılamıyor." else "Film sesi alınamadı. Mikrofon iznini kontrol et.", style = Yazi.Kucuk, color = Renk.Seftali)
    if (d.filmSesiVar) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Karşıya giden film sesi", style = Yazi.Kucuk, color = Renk.Soluk)
        SesSatiri(d.filmSeviyesi, d, e, Modifier.fillMaxWidth())
    }
    if (!yuzenIzinVar) BuyukDugme("Kameraları filmin üstünde göster", Modifier.fillMaxWidth(), yap = e::yuzenIzni)
}

/** Ses çubuğu; paylaşanda yanında "Konuşunca kıs" anahtarı da durur. */
@Composable
private fun SesSatiri(seviye: Float, d: OdaDurumu, e: Eylemler, modifier: Modifier, boy: Dp = 44.dp) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    FilmSesiCubugu(seviye, Modifier.weight(1f), boy, e::filmSesi)
    if (d.paylasiyorum) Box(
        Modifier.dokun(if (d.konusuncaKis) "Konuşunca kısmayı kapat" else "Konuşunca kısmayı aç") { e.konusuncaKis(!d.konusuncaKis) }
            .height(boy).clip(CircleShape).background(if (d.konusuncaKis) Color.White else Renk.Cam).padding(horizontal = 14.dp), Alignment.Center,
    ) { Text("Konuşunca kıs", style = Yazi.Etiket, color = if (d.konusuncaKis) Renk.Gece else Color.White, maxLines = 1) }
}

@Composable
private fun VideoKumandasi(v: VideoDurumu, e: Eylemler, modifier: Modifier, ikiSatir: Boolean = false) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    // Uzun filmde ince ayar için çubuk ne kadar uzunsa o kadar iyi: yer varsa kendi satırını alır.
    if (ikiSatir) IlerlemeCubugu(v.konum, v.sure, Modifier.fillMaxWidth(), e::videoGit)
    Row(horizontalArrangement = Arrangement.spacedBy(if (ikiSatir) 18.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
    YuvarlakDugme(R.drawable.i_geri_sar, "10 saniye geri", boy = 40.dp, zemin = Color.Transparent) { e.videoGit((v.konum - 10_000).coerceAtLeast(0)) }
    YuvarlakDugme(if (v.oynuyor) R.drawable.i_duraklat else R.drawable.i_oynat, if (v.oynuyor) "Duraklat" else "Oynat", boy = 44.dp, zemin = Color.White, renk = Renk.Gece) { e.videoOynatDurdur() }
    YuvarlakDugme(R.drawable.i_ileri_sar, "10 saniye ileri", boy = 40.dp, zemin = Color.Transparent) { e.videoGit(v.konum + 10_000) }
    if (!ikiSatir) IlerlemeCubugu(v.konum, v.sure, Modifier.weight(1f), e::videoGit)
    }
}

// --- kişiler

private class Karo(val id: String, val ad: String, val kamera: Boolean, val mikrofon: Boolean, val iz: org.webrtc.VideoTrack?, val bilgi: String?, val benim: Boolean, val ayna: Boolean)

private fun karolar(d: OdaDurumu) = d.kisiler.map {
    Karo(it.id, it.ad, it.kamera && it.bagli, it.mikrofon, it.kameraIzi, if (it.bagli) null else if (it.zorlaniyor) "Ağ bağlantıya izin vermiyor" else "Bağlanıyor", false, false)
} + Karo("ben", "Sen", d.kamera, d.mikrofon, d.kameram, null, true, d.onKamera)

@Composable
private fun Izgara(d: OdaDurumu, dokun: (() -> Unit)?, modifier: Modifier, yatay: Boolean) = BoxWithConstraints(modifier) {
    val liste = karolar(d)
    val basik = yatay || maxHeight < maxWidth * 0.75f
    val sutun = when { liste.size == 1 -> 1; basik -> if (liste.size <= 4 && maxWidth > maxHeight * 1.2f) liste.size else 3; liste.size == 2 -> 1; else -> 2 }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        // Tek sayıda kişide geniş yer sana değil, karşındakine düşer.
        val siralar = if (sutun == 2 && liste.size % 2 == 1) listOf(liste.take(1)) + liste.drop(1).chunked(2) else liste.chunked(sutun)
        siralar.forEach { sira ->
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                sira.forEach { k -> androidx.compose.runtime.key(k.id) { KisiKarosu(k, Modifier.weight(1f).fillMaxHeight().then(if (dokun != null) Modifier.dokun("Tepki gönder", yap = dokun) else Modifier)) } }
            }
        }
    }
}

@Composable
private fun KisiKarosu(k: Karo, modifier: Modifier, kose: Dp = 24.dp) = BoxWithConstraints(modifier.clip(RoundedCornerShape(kose)).background(Renk.Yuzey)) {
    val kucuk = maxWidth < 130.dp || maxHeight < 100.dp
    if (k.kamera) LocalGoruntu.current(k.iz, k.ayna, true) {}
    else Harfler(if (k.benim) "Sen" else k.ad, Modifier.align(Alignment.Center), minOf(maxWidth, maxHeight, 200.dp) * 0.42f)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (kucuk) 34.dp else 56.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
    Row(Modifier.align(Alignment.BottomStart).padding(if (kucuk) 8.dp else 13.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (!k.mikrofon) Simge(R.drawable.i_mik_kapali, "Mikrofonu kapalı", if (kucuk) 13.dp else 16.dp)
        Text(if (k.bilgi != null && !kucuk) "${k.ad}: ${k.bilgi}" else k.ad, style = if (kucuk) Yazi.Etiket else Yazi.Kucuk, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// --- film

/** Filmin kendi oranında, siyah şeritsiz perde. */
@Composable
private fun Perde(film: Kisi, modifier: Modifier, enCok: Dp? = null, oranDegisti: (Float) -> Unit = {}, ustunde: @Composable BoxScope.() -> Unit = {}) {
    var oran by remember(film.id) { mutableFloatStateOf(16f / 9) }
    BoxWithConstraints(modifier.background(Color.Black).then(if (enCok != null) Modifier.animateContentSize() else Modifier), Alignment.Center) {
        val yuk = enCok ?: maxHeight
        val en = minOf(maxWidth, yuk * oran)
        Box(Modifier.width(en).aspectRatio(oran)) { LocalGoruntu.current(film.ekranIzi, false, false) { oran = it.coerceIn(0.3f, 4f); oranDegisti(oran) } }
        ustunde()
    }
}

@Composable
private fun YatayFilm(d: OdaDurumu, film: Kisi, e: Eylemler, sohbet: Boolean, rozet: Int, sohbetAc: (Boolean) -> Unit, yuzler: Boolean, digerAc: () -> Unit, tepkiSayisi: Int, tepkiSec: @Composable (Modifier) -> Unit) {
    var kumanda by remember { mutableStateOf(true) }
    LaunchedEffect(kumanda, tepkiSayisi, d.video?.oynuyor, d.konusuncaKis, film.filmSeviyesi, d.mikrofon, d.kamera, sohbet, yuzler) { if (kumanda) { delay(4500); kumanda = false } }
    Row(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { kumanda = !kumanda }) {
            var oran by remember(film.id) { mutableFloatStateOf(16f / 9) }
            Perde(film, Modifier.fillMaxSize(), oranDegisti = { oran = it })
            // Paylaşan bütün ekranını paylaşıyorsa kendi yüzen kameraları da görüntüde olur. Seninkiler tam üstlerine gelir, tek takım görünür.
            val filmEn = minOf(maxWidth, maxHeight * oran); val filmBoy = filmEn / oran
            val solda = (maxWidth - filmEn) / 2; val ustte = (maxHeight - filmBoy) / 2
            val ortu = film.yuzYeri?.takeIf { filmEn * it.en / it.sutun >= 60.dp }
            val dugmeOrtu = film.dugmeYeri?.takeIf { filmEn * it.en >= 32.dp }
            if (yuzler && ortu != null) Column(
                Modifier.offset(solda + filmEn * ortu.x - 2.dp, ustte + filmBoy * ortu.y - 2.dp).size(filmEn * ortu.en + 4.dp, filmBoy * ortu.boy + 4.dp), Arrangement.spacedBy(5.dp),
            ) {
                karolar(d).chunked(ortu.sutun).forEach { sira ->
                    Row(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                        sira.forEach { k -> androidx.compose.runtime.key(k.id) { KisiKarosu(k, Modifier.weight(1f).fillMaxHeight(), 14.dp) } }
                        repeat(ortu.sutun - sira.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (yuzler && ortu == null) Column(
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(10.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp),
            ) { karolar(d).forEach { k -> androidx.compose.runtime.key(k.id) { KisiKarosu(k, Modifier.size(104.dp, 78.dp), 16.dp) } } }
            if (!sohbet) SonMesaj(d, Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(12.dp)) { sohbetAc(true) }
            androidx.compose.animation.AnimatedVisibility(kumanda, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
                Column(Modifier.safeDrawingPadding().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                // Ses, tepkiler ve sohbet aynı dokunuşla çıkar; filmin üstünde kameralardan başka bir şey durmaz.
                val ses: @Composable () -> Unit = { film.filmSeviyesi?.let { SesSatiri(it, d, e, Modifier.width(if (d.paylasiyorum) 300.dp else 220.dp), 44.dp) } }
                if (this@BoxWithConstraints.maxWidth > 660.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { tepkiSec(Modifier); ses() }
                else { tepkiSec(Modifier); ses() }
                d.video?.let { VideoKumandasi(it, e, Modifier.fillMaxWidth(0.7f).clip(CircleShape).background(Color(0xCC221D38)).padding(start = 6.dp, end = 18.dp, top = 4.dp, bottom = 4.dp)) }
                Row(
                    Modifier.clip(CircleShape).background(Color(0xCC221D38)).padding(8.dp), Arrangement.spacedBy(8.dp),
                ) {
                    val b = 46.dp
                    MikKam(d, e, b)
                    if (!sohbet) YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = b, rozet = rozet) { sohbetAc(true) }
                    YuvarlakDugme(R.drawable.i_diger, "Diğer", boy = b, yap = digerAc)
                    YuvarlakDugme(R.drawable.i_kucult, "Tam ekrandan çık", boy = b) { e.tamEkran(false) }
                    YuvarlakDugme(R.drawable.i_ayril, "Odadan ayrıl", boy = b, zemin = Renk.Kirmizi, yap = e::ayril)
                }
                }
            }
            // Okunmamış mesaj varsa ya da paylaşanınki görüntüde duruyorsa (onu örtmek için) sohbet düğmesi görünür.
            val db = dugmeOrtu?.let { filmEn * it.en } ?: 44.dp
            if (!sohbet && (dugmeOrtu != null || (rozet > 0 && !kumanda))) Box(
                if (dugmeOrtu == null) Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(14.dp)
                else Modifier.align(Alignment.TopEnd).padding(top = (ustte + filmBoy * dugmeOrtu.y).coerceAtLeast(0.dp), end = (maxWidth - solda - filmEn * (dugmeOrtu.x + dugmeOrtu.en)).coerceAtLeast(0.dp)),
            ) {
                YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = db, zemin = if (dugmeOrtu == null) Color(0x99221D38) else Color(0xFF23263A), rozet = rozet) { sohbetAc(true) }
            }
        }
        AnimatedVisibility(sohbet, enter = expandHorizontally(), exit = shrinkHorizontally()) {
            Sohbet(d.mesajlar, { sohbetAc(false) }, Modifier.width(300.dp).fillMaxHeight().background(Renk.Yuzey).safeDrawingPadding().imePadding(), yolla = e::mesaj)
        }
    }
}

/** Sohbet kapalıyken gelen mesaj birkaç saniye görünür. */
@Composable
private fun SonMesaj(d: OdaDurumu, modifier: Modifier, ac: () -> Unit) {
    val son = d.mesajlar.lastOrNull { !it.benden }
    var gorunen by remember { mutableStateOf<String?>(null) }
    var ilk by remember { mutableStateOf(true) }
    LaunchedEffect(son?.no) { if (!ilk && son != null) { gorunen = son.no; delay(5000); gorunen = null }; ilk = false }
    AnimatedVisibility(son != null && gorunen == son.no, modifier, fadeIn() + slideInVertically { it / 2 }, fadeOut()) {
        if (son != null) MesajBalonu(son, Modifier.dokun("Sohbeti aç", yap = ac), adli = true)
    }
}

// --- düğmeler

@Composable
private fun MikKam(d: OdaDurumu, e: Eylemler, boy: Dp) = MikKamDugmeleri(d.mikrofon, d.kamera, e::mikrofon, e::kamera, boy)

/** Açıkken koyu, kapalıyken beyaz; oda ekranında ve yüzen pencerede aynıdır. */
@Composable
fun MikKamDugmeleri(mikrofon: Boolean, kamera: Boolean, mikrofonDegisti: (Boolean) -> Unit, kameraDegisti: (Boolean) -> Unit, boy: Dp, zemin: Color = Renk.Cam) {
    fun z(ac: Boolean) = if (ac) zemin else Color.White
    fun r(ac: Boolean) = if (ac) Color.White else Renk.Gece
    YuvarlakDugme(if (mikrofon) R.drawable.i_mik else R.drawable.i_mik_kapali, if (mikrofon) "Mikrofonu kapat" else "Mikrofonu aç", boy = boy, zemin = z(mikrofon), renk = r(mikrofon)) { mikrofonDegisti(!mikrofon) }
    YuvarlakDugme(if (kamera) R.drawable.i_kamera else R.drawable.i_kamera_kapali, if (kamera) "Kamerayı kapat" else "Kamerayı aç", boy = boy, zemin = z(kamera), renk = r(kamera)) { kameraDegisti(!kamera) }
}

@Composable
private fun Dugmeler(d: OdaDurumu, e: Eylemler, rozet: Int, sohbet: () -> Unit, paylas: () -> Unit, tepki: () -> Unit, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val boy = if (maxWidth < 390.dp) 46.dp else 50.dp; val ara = if (maxWidth < 390.dp) 8.dp else 10.dp
    val orta = (maxWidth - 24.dp - ara * 4 - boy * 4).coerceAtMost(200.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(ara), verticalAlignment = Alignment.CenterVertically) {
        MikKam(d, e, boy)
        // Ortadaki büyük düğme o an yapılacak asıl iştir: film başlat, paylaşımı bitir ya da izlerken tepki ver.
        val baskasi = d.paylasan != null
        val ad = if (d.paylasiyorum) "Paylaşmayı bitir" else if (baskasi) "Tepki gönder" else "Film başlat"
        Row(
            Modifier.dokun(ad, yap = if (baskasi) tepki else paylas).size(orta, boy + 6.dp).clip(CircleShape).background(if (d.paylasiyorum) Color.White else Renk.Seftali).semantics(mergeDescendants = true) { contentDescription = ad },
            Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            Simge(if (d.paylasiyorum) R.drawable.i_ekran_kapali else if (baskasi) R.drawable.i_tepki else R.drawable.i_video, null, 19.dp, Renk.Gece)
            Text(if (d.paylasiyorum) "Bitir" else if (baskasi) "Tepki" else if (orta >= 116.dp) "Film başlat" else "Film", style = Yazi.Kucuk.copy(fontWeight = Yazi.Vurgu.fontWeight), color = Renk.Gece, maxLines = 1)
        }
        YuvarlakDugme(R.drawable.i_sohbet, "Sohbet", boy = boy, rozet = rozet, yap = sohbet)
        YuvarlakDugme(R.drawable.i_ayril, "Odadan ayrıl", boy = boy, zemin = Renk.Kirmizi, yap = e::ayril)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaylasimSayfasi(yuzenIzinVar: Boolean, e: Eylemler, kapat: () -> Unit) = ModalBottomSheet(
    kapat, sheetState = rememberModalBottomSheetState(true), containerColor = Renk.Yuzey, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
) { PaylasimBilgisi(yuzenIzinVar, e::yuzenIzni, { kapat(); e.videoSec() }) { kapat(); e.paylas() } }

@Composable
fun PaylasimBilgisi(yuzenIzinVar: Boolean, yuzenIzni: () -> Unit, videoSec: () -> Unit, devam: () -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp).navigationBarsPadding(), Arrangement.spacedBy(18.dp),
) {
    Text("Film başlat", style = Yazi.Baslik)
    Text("Film telefonundaysa doğrudan aç: ekranın paylaşılmaz, bildirimlerin görünmez.", style = Yazi.Kucuk, color = Renk.Soluk)
    BuyukDugme("Telefondaki videoyu aç", Modifier.fillMaxWidth(), simge = R.drawable.i_video, yap = videoSec)
    Text("Başka uygulamadan izlemek için ekranını paylaş", Modifier.padding(top = 6.dp), style = Yazi.Vurgu)
    if (Build.VERSION.SDK_INT >= 34) Satir(R.drawable.i_pencere, "Tek uygulama seç", "Yalnız film görünür. Kameralar ve bildirimlerin yalnız sende kalır.")
    Satir(R.drawable.i_kulaklik, "Kulaklık tak", "Film sesi mikrofonuna geri dönmez, herkes daha temiz duyar.")
    Satir(R.drawable.i_kilit, "Korumalı uygulamalar siyah görünür", "Netflix ve benzerleri ekran paylaşımını kendisi engeller.")
    if (!yuzenIzinVar) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Renk.Cam).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text("Filmi izlerken kameraları görmek için izin ver", Modifier.weight(1f), style = Yazi.Kucuk)
        Text("İzin ver", Modifier.dokun(yap = yuzenIzni).clip(CircleShape).background(Color.White).padding(horizontal = 16.dp, vertical = 11.dp), Renk.Gece, style = Yazi.Kucuk.copy(fontWeight = Yazi.Vurgu.fontWeight))
    }
    BuyukDugme("Ekranı paylaş", Modifier.fillMaxWidth(), dolu = false, simge = R.drawable.i_ekran, yap = devam)
}

@Composable
private fun Satir(simge: Int, baslik: String, aciklama: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Simge(simge, null, 24.dp, Renk.Seftali, Modifier.padding(top = 2.dp))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Text(baslik, style = Yazi.Vurgu); Text(aciklama, style = Yazi.Kucuk, color = Renk.Soluk) }
}
