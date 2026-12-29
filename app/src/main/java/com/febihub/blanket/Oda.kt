package com.febihub.blanket

import android.content.Context
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnectionFactory
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class Mesaj(val no: String, val ad: String, val metin: String, val benden: Boolean)

/** Ekrana oranla bir alan; [sutun] içindeki karelerin kaç sütun olduğu. */
data class Yer(val x: Float, val y: Float, val en: Float, val boy: Float, val sutun: Int = 1)

data class Kisi(
    val id: String, val ad: String,
    val bagli: Boolean = false, val zorlaniyor: Boolean = false,
    val mikrofon: Boolean = true, val kamera: Boolean = false, val paylasiyor: Boolean = false,
    /** Paylaştığı filmin ses seviyesi; ses yoksa ya da eski sürümse null. */
    val filmSeviyesi: Float? = null,
    /** Paylaşanın filmin üstünde yüzen kameraları ve düğmeleri nerede duruyor. */
    val yuzYeri: Yer? = null, val dugmeYeri: Yer? = null,
    val kameraIzi: VideoTrack? = null, val ekranIzi: VideoTrack? = null,
)

data class OdaDurumu(
    val kod: String, val ad: String, val kurucu: Boolean,
    val sunucu: Boolean = false, val yalniz: Boolean = false, val dolu: Boolean = false,
    val mikrofon: Boolean = true, val kamera: Boolean = false, val onKamera: Boolean = true,
    val paylasiyorum: Boolean = false, val filmSesiVar: Boolean = true,
    val filmSeviyesi: Float = FilmSesi.VARSAYILAN,
    /** Biri konuşurken filmi kıs. Paylaşan seçer, herkes için geçerlidir. */
    val konusuncaKis: Boolean = true,
    /** Bu telefonun seçimi; sonraki odalarda da hatırlanır. */
    val pilTasarrufu: Boolean = false,
    /** Telefondan açılan video; ekran paylaşımında null. */
    val video: VideoDurumu? = null,
    val yuzYeri: Yer? = null, val dugmeYeri: Yer? = null,
    val kameram: VideoTrack? = null, val ekranim: VideoTrack? = null,
    val kisiler: List<Kisi> = emptyList(), val mesajlar: List<Mesaj> = emptyList(),
) {
    val paylasan: Kisi? get() = kisiler.firstOrNull { it.paylasiyor && it.bagli }
    val ekraniPaylasiyorum get() = paylasiyorum && video == null
    /** Perdede gösterilecek film: başkasınınki ya da kendi açtığın video. */
    val film: Kisi? get() = paylasan ?: if (paylasiyorum && video != null) Kisi("ben", "Sen", bagli = true, paylasiyor = true, filmSeviyesi = filmSeviyesi.takeIf { filmSesiVar }, ekranIzi = ekranim) else null
}

/**
 * Bir film odası. Herkes herkese doğrudan bağlanır; [Posta] yalnız ilk buluşma içindir.
 * Bütün iş tek iş parçacığında yürür, arayüz sonucu [durum] akışından okur.
 */
class Oda(
    private val baglam: Context, kod: String, val ad: String, kurucu: Boolean, private val posta: Posta,
    private val turn: List<String> = listOf(BuildConfig.TURN_URL, BuildConfig.TURN_USER, BuildConfig.TURN_PASS),
) {
    val ben = Kod.kimlik()
    val egl: EglBase = EglBase.create()
    private val ayarlar = baglam.getSharedPreferences("blanket", Context.MODE_PRIVATE)
    private val akis = MutableStateFlow(OdaDurumu(kod, ad, kurucu, pilTasarrufu = ayarlar.getBoolean("pil", false)))
    val durum: StateFlow<OdaDurumu> = akis

    private val is_ = Executors.newSingleThreadScheduledExecutor { Thread(it, "oda") }
    private val baglar = LinkedHashMap<String, Bag>()
    private val gorulenler = LinkedHashSet<String>()
    internal val filmSesi = FilmSesi()
    private val tepkiAkisi = MutableSharedFlow<Tepki>(extraBufferCapacity = 32)
    val tepkiler: SharedFlow<Tepki> = tepkiAkisi
    private val uyariAkisi = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uyarilar: SharedFlow<String> = uyariAkisi
    private var konusuyorum = false
    private val acilis = System.nanoTime()
    @Volatile private var kapandi = false
    private var sicak = false
    private var sonBicim: Triple<Int, Int, Int>? = null
    private var isiBirak: () -> Unit = {}

    private lateinit var aygit: JavaAudioDeviceModule
    internal lateinit var fabrika: PeerConnectionFactory
    private lateinit var sesKaynagi: AudioSource
    private lateinit var kameraKaynagi: VideoSource
    private lateinit var ekranKaynagi: VideoSource
    internal lateinit var sesIzi: AudioTrack
    internal lateinit var kameraIzi: VideoTrack
    internal lateinit var ekranIzi: VideoTrack
    private var kameraYakala: CameraVideoCapturer? = null
    private var kameraYardimci: SurfaceTextureHelper? = null
    private var ekranYakala: VideoCapturer? = null
    private var ekranYardimci: SurfaceTextureHelper? = null

    /** İşi oda iş parçacığına bırakır; tek bir hata bütün odayı düşürmesin. */
    internal fun isle(is0: () -> Unit) {
        runCatching { is_.execute { if (!kapandi) guvenli(is0) } }
    }
    private fun guvenli(is0: () -> Unit) = try { is0() } catch (e: Exception) { Log.e(ETIKET, "oda işi", e); Unit }

    fun basla() = isle {
        hazirla(baglam)
        aygit = JavaAudioDeviceModule.builder(baglam)
            .setInputSampleRate(FilmSesi.HIZ).setOutputSampleRate(FilmSesi.HIZ)
            .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
            .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
            .setAudioBufferCallback { tampon, _, kanal, _, bayt, zaman -> filmSesi.karistir(tampon, kanal, bayt); zaman }
            .createAudioDeviceModule()
        fabrika = PeerConnectionFactory.builder().setAudioDeviceModule(aygit)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        // Gürültü süzgeci filmdeki müziği siler; bu yüzden yazılım süzgeçleri kapalı, aygıtınkiler yalnız mikrofona uygulanır.
        sesKaynagi = fabrika.createAudioSource(MediaConstraints().apply {
            mandatory += MediaConstraints.KeyValuePair("googEchoCancellation", "true")
            for (k in listOf("googNoiseSuppression", "googAutoGainControl", "googHighpassFilter")) mandatory += MediaConstraints.KeyValuePair(k, "false")
        })
        sesIzi = fabrika.createAudioTrack("ses", sesKaynagi)
        kameraKaynagi = fabrika.createVideoSource(false); kameraIzi = fabrika.createVideoTrack("kamera", kameraKaynagi)
        ekranKaynagi = fabrika.createVideoSource(false); ekranIzi = fabrika.createVideoTrack("ekran", ekranKaynagi)
        // Yalnız kare hızı ve toplam nokta sınırlanır; oran verilseydi film kırpılırdı.
        ekranKaynagi.adaptOutputFormat(VideoSource.AspectRatio.UNDEFINED, EN_COK_NOKTA, VideoSource.AspectRatio.UNDEFINED, EN_COK_NOKTA, 30)
        filmSesi.konusmaDegisti = { v -> isle { konusuyorum = v; if (paylasimVar()) JSONObject().put("t", "konus").put("v", v).toString().let { s -> baglar.values.forEach { it.konus(s) } }; kismayiAyarla() } }
        akis.update { it.copy(kameram = kameraIzi, ekranim = ekranIzi) }
        guvenli(::isiyiDinle)

        posta.ac({ m -> isle { mektup(m) } }, { acik -> isle { sunucuDegisti(acik) } })
        is_.scheduleWithFixedDelay({ if (!kapandi) guvenli(::nobet) }, 2, 2, TimeUnit.SECONDS)
    }

    // --- buluşma

    private fun sunucuDegisti(acik: Boolean) {
        akis.update { it.copy(sunucu = acik) }
        if (acik) selam()
    }

    internal fun yolla(tur: String, kime: String? = null, ek: JSONObject.() -> Unit = {}) =
        posta.gonder(JSONObject().put("n", Kod.kimlik()).put("k", ben).put("t", tur).apply { kime?.let { put("a", it) }; ek() }.toString())

    private fun selam(kime: String? = null) = yolla("selam", kime) { put("ad", ad) }

    private fun mektup(metin: String) {
        val m = JSONObject(metin); val kim = m.getString("k")
        if (kim == ben || !gorulenler.add(m.getString("n"))) return
        if (gorulenler.size > 2000) gorulenler.iterator().let { i -> repeat(500) { i.next(); i.remove() } }
        if (m.has("a") && m.getString("a") != ben) return
        val bag = baglar[kim]; bag?.sonGorulme = System.nanoTime()
        when (m.getString("t")) {
            "selam" -> if (bag == null) {
                if (baglar.size >= EN_COK - 1) { yolla("dolu", kim); return }
                val yeni = Bag(this, kim, m.optString("ad").take(24).ifBlank { "Misafir" })
                baglar[kim] = yeni
                selam(kim) // beni henüz tanımıyor olabilir
                if (yeni.arayan) yeni.ara()
                yayimla()
            }
            "dolu" -> if (baglar.values.none { it.bagli }) akis.update { it.copy(dolu = true) }
            "teklif" -> bag?.teklifGeldi(m.getInt("s"), m.getString("sdp"))
            "cevap" -> bag?.cevapGeldi(m.getInt("s"), m.getString("sdp"))
            "aday" -> bag?.adayGeldi(m.getInt("s"), m.getString("mid"), m.getInt("i"), m.getString("c"))
            "ara" -> if (bag != null && bag.arayan && !bag.bagli && bag.gecen(bag.sonArama) > 4) bag.ara()
            "veda" -> if (bag != null) cikar(bag)
        }
    }

    private var tur = 0
    private fun nobet() {
        tur++
        // İlk saniyelerde sık, sonra seyrek selam: hem çabuk buluşulur hem ortak sunucu yorulmaz.
        if (tur < 6 || tur % 5 == 0) selam()
        for (b in baglar.values.toList()) when {
            b.bagli -> {}
            b.gecen(b.sonGorulme) > 35 -> cikar(b)
            b.gecen(b.sonArama) > 14 -> if (b.arayan) b.ara() else { b.sonArama = System.nanoTime(); yolla("ara", b.id) }
        }
        val yalniz = baglar.isEmpty() && (System.nanoTime() - acilis) / 1_000_000_000L > 12
        akis.update { it.copy(yalniz = yalniz) }
        yayimla()
    }

    private fun cikar(b: Bag) {
        baglar.remove(b.id)
        // Önce arayüz izleri bıraksın, sonra bağlantı kapansın.
        yayimla(); b.kapat(); hepsiniAyarla()
    }

    // --- kişilerden gelen

    internal fun yayimla() = akis.update { it.copy(kisiler = baglar.values.map(Bag::kisi)) }

    internal fun baglandi(b: Bag) { b.konus(durumum()); b.ayarla(baglar.size, paylasimVar(), sicak, akis.value.pilTasarrufu); yayimla() }

    internal fun soz(b: Bag, metin: String) {
        val m = JSONObject(metin)
        when (m.optString("t")) {
            "durum" -> {
                b.tasarruf = m.optBoolean("pil")
                b.mikrofon = m.optBoolean("mik"); if (!b.mikrofon) b.konusuyor = false
                b.kamera = m.optBoolean("kam")
                b.filmSeviyesi = m.optDouble("film", -1.0).toFloat().takeIf { it in 0f..1f }
                b.yuzYeri = yerOku(m.optJSONArray("yuz")); b.dugmeYeri = yerOku(m.optJSONArray("dug"))
                val paylasiyor = m.optBoolean("ekran"); val yeniPaylasim = paylasiyor && !b.paylasiyor
                b.paylasiyor = paylasiyor
                // İki kişi aynı anda başlarsa kimliği küçük olan kazanır.
                if (yeniPaylasim && akis.value.paylasiyorum && b.id < ben) ekranDur()
                hepsiniAyarla(); yayimla()
            }
            "konus" -> { b.konusuyor = m.optBoolean("v"); kismayiAyarla() }
            "tepki" -> TepkiTuru.bul(m.optString("v"))?.let { tepkiAkisi.tryEmit(Tepki(Kod.kimlik(), b.id, b.ad, it)) }
            "seviye" -> if (akis.value.paylasiyorum) m.optDouble("v").toFloat().takeIf { it in 0f..1f }?.let(::seviyeAyarla)
            "mesaj" -> m.optString("m").trim().take(MESAJ_SINIRI).takeIf { it.isNotEmpty() }?.let { mesajEkle(Mesaj(Kod.kimlik(), b.ad, it, false)) }
        }
    }

    private fun mesajEkle(m: Mesaj) = akis.update { it.copy(mesajlar = (it.mesajlar + m).takeLast(300)) }
    private fun durumum() = akis.value.let { JSONObject().put("t", "durum").put("mik", it.mikrofon).put("kam", it.kamera).put("ekran", it.paylasiyorum).put("pil", it.pilTasarrufu).apply { if (it.paylasiyorum && it.filmSesiVar) put("film", it.filmSeviyesi.toDouble()); if (it.ekraniPaylasiyorum) { yerYaz(it.yuzYeri)?.let { y -> put("yuz", y) }; yerYaz(it.dugmeYeri)?.let { y -> put("dug", y) } } }.toString() }
    private fun yerYaz(y: Yer?) = y?.let { JSONArray(listOf(it.x, it.y, it.en, it.boy).map(Float::toDouble) + it.sutun) }
    private fun yerOku(a: JSONArray?): Yer? {
        if (a == null || a.length() < 5) return null
        val s = List(4) { a.optDouble(it).toFloat() }
        return if (s.all { it in -0.2f..1.2f } && s[2] > 0 && s[3] > 0) Yer(s[0], s[1], s[2], s[3], a.optInt(4).coerceIn(1, 3)) else null
    }
    private fun duyur() = durumum().let { d -> baglar.values.forEach { it.konus(d) } }
    private fun paylasimVar() = akis.value.paylasiyorum || baglar.values.any { it.paylasiyor }
    private fun hepsiniAyarla() {
        val film = paylasimVar(); kismayiAyarla()
        baglar.values.forEach { it.ayarla(baglar.size, film, sicak, akis.value.pilTasarrufu) }
        // Film varken kareler küçük: kamera da baştan küçük çeker, işlemci küçültmekle uğraşmaz.
        if (akis.value.kamera && kameraBicimi() != sonBicim) kameraBicimi().let { sonBicim = it; kameraYakala?.changeCaptureFormat(it.first, it.second, it.third) }
    }
    private fun kameraBicimi() = when {
        // Boyut küçülür, akıcılık korunur: 320x240 zaten hafiftir, kare hızını düşürmek yalnız takılma gibi görünür.
        paylasimVar() -> Triple(320, 240, if (akis.value.pilTasarrufu) 15 else 24)
        akis.value.pilTasarrufu -> Triple(480, 360, 15)
        else -> Triple(640, 480, 24)
    }

    private fun isiyiDinle() {
        if (Build.VERSION.SDK_INT < 29) return
        val guc = baglam.getSystemService(PowerManager::class.java)
        val d = PowerManager.OnThermalStatusChangedListener { s -> isle { val y = s >= PowerManager.THERMAL_STATUS_SEVERE; if (y != sicak) { sicak = y; hepsiniAyarla() } } }
        guc.addThermalStatusListener(is_, d); isiBirak = { guc.removeThermalStatusListener(d) }
    }

    private fun kismayiAyarla() {
        filmSesi.kis = akis.value.paylasiyorum && akis.value.konusuncaKis && (konusuyorum || baglar.values.any { it.bagli && it.konusuyor })
    }

    // --- arayüzün çağırdıkları

    fun tepki(t: TepkiTuru) = isle {
        tepkiAkisi.tryEmit(Tepki(Kod.kimlik(), "ben", ad, t))
        JSONObject().put("t", "tepki").put("v", t.kod).toString().let { s -> baglar.values.forEach { it.konus(s) } }
    }

    fun yuzenYeri(yuz: Yer?, dugme: Yer?) = isle { if (yuz != akis.value.yuzYeri || dugme != akis.value.dugmeYeri) { akis.update { it.copy(yuzYeri = yuz, dugmeYeri = dugme) }; if (akis.value.paylasiyorum) duyur() } }

    internal fun filmKucultme(yap: (Double?) -> Unit) = isle { yap(baglar.values.firstOrNull()?.filmKucultme()) }

    fun pilTasarrufu(ac: Boolean) = isle {
        if (ac == akis.value.pilTasarrufu) return@isle
        akis.update { it.copy(pilTasarrufu = ac) }; ayarlar.edit().putBoolean("pil", ac).apply()
        hepsiniAyarla(); duyur()
    }

    fun konusuncaKis(ac: Boolean) = isle { akis.update { it.copy(konusuncaKis = ac) }; kismayiAyarla() }

    /** Telefondaki bir videoyu odada oynatır; ekran paylaşmaya gerek kalmaz. */
    fun videoBasla(adres: Uri, dosyaAdi: String) = isle {
        if (akis.value.paylasan != null) return@isle
        lateinit var v: VideoDosyasi
        fun bizimse(yap: () -> Unit) = isle { if (ekranYakala === v) yap() }
        v = VideoDosyasi(
            adres, dosyaAdi, filmSesi,
            durum = { d -> bizimse { akis.update { it.copy(video = d) } } },
            sesYok = { cozulemedi -> bizimse { akis.update { it.copy(filmSesiVar = false) }; duyur(); if (cozulemedi) uyariAkisi.tryEmit("Telefon bu videonun sesini çözemiyor; görüntü sessiz oynar.") } },
            hata = { h -> bizimse { ekranDur(); uyariAkisi.tryEmit(h) } },
        )
        akis.update { it.copy(filmSesiVar = true) }
        yakala(v, VideoDurumu(dosyaAdi)); filmSesi.kaynak = v::ses
    }
    fun videoOynatDurdur() = isle { (ekranYakala as? VideoDosyasi)?.oynatDurdur() }
    fun videoGit(ms: Long) = isle { (ekranYakala as? VideoDosyasi)?.git(ms) }

    fun mesaj(metin: String) = isle {
        val m = metin.trim().take(MESAJ_SINIRI)
        if (m.isNotEmpty()) {
            mesajEkle(Mesaj(Kod.kimlik(), ad, m, true))
            JSONObject().put("t", "mesaj").put("m", m).toString().let { s -> baglar.values.forEach { it.konus(s) } }
        }
    }

    fun mikrofon(ac: Boolean) = isle { filmSesi.mikrofonAcik = ac; akis.update { it.copy(mikrofon = ac) }; duyur() }

    fun kamera(ac: Boolean) = isle {
        if (ac && kameraYakala == null) {
            val sayac = if (Camera2Enumerator.isSupported(baglam)) Camera2Enumerator(baglam) else Camera1Enumerator(true)
            val adlar = sayac.deviceNames
            val secilen = adlar.firstOrNull { sayac.isFrontFacing(it) == akis.value.onKamera } ?: adlar.firstOrNull()
            val hiz = KameraHizi(baglam) { kameraBicimi().third }
            val y = secilen?.let { sayac.createCapturer(it, hiz) } ?: return@isle
            hiz.yakala = y
            kameraYardimci = SurfaceTextureHelper.create("kamera", egl.eglBaseContext)
            y.initialize(kameraYardimci, baglam, kameraKaynagi.capturerObserver)
            kameraYakala = y
        }
        if (ac == akis.value.kamera) return@isle
        if (ac) kameraBicimi().let { sonBicim = it; kameraYakala?.startCapture(it.first, it.second, it.third) } else kameraYakala?.stopCapture()
        akis.update { it.copy(kamera = ac) }; duyur()
    }

    fun kamerayiCevir() = isle {
        kameraYakala?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(on: Boolean) { akis.update { it.copy(onKamera = on) } }
            override fun onCameraSwitchError(hata: String?) { Log.w(ETIKET, "kamera: $hata") }
        })
    }

    /** [izin] kullanıcının sistem penceresinde verdiği ekran iznidir. */
    fun ekranBasla(izin: MediaProjection, sesli: Boolean) = isle {
        try { yakala(EkranYakala(izin) { isle(::ekranDur) }) } catch (e: Exception) { izin.stop(); ekranBirak(); throw e }
        val sesVar = sesli && Build.VERSION.SDK_INT >= 29 && filmSesi.basla(izin)
        akis.update { it.copy(filmSesiVar = sesVar) }; duyur()
    }

    /** Paylaşan kendi gönderdiği sesi değiştirir, izleyen paylaşandan ister; seviye herkes için ortaktır. */
    fun filmSesi(v: Float) = isle {
        val yeni = v.coerceIn(0f, 1f)
        if (akis.value.paylasiyorum) seviyeAyarla(yeni)
        else baglar.values.firstOrNull { it.paylasiyor && it.bagli }?.konus(JSONObject().put("t", "seviye").put("v", yeni.toDouble()).toString())
    }
    private fun seviyeAyarla(v: Float) { filmSesi.seviye = v; akis.update { it.copy(filmSeviyesi = v) }; duyur() }

    internal fun yakala(y: VideoCapturer, video: VideoDurumu? = null) {
        ekranBirak()
        ekranYardimci = SurfaceTextureHelper.create("ekran", egl.eglBaseContext)
        ekranYakala = y
        y.initialize(ekranYardimci, baglam, ekranKaynagi.capturerObserver)
        y.startCapture(EkranYakala.UZUN_KENAR, EkranYakala.UZUN_KENAR, 30)
        akis.update { it.copy(paylasiyorum = true, video = video) }; hepsiniAyarla(); duyur()
    }

    fun ekraniBirak() = isle(::ekranDur)

    private fun ekranDur() {
        if (!akis.value.paylasiyorum) return
        ekranBirak(); akis.update { it.copy(paylasiyorum = false, video = null) }; hepsiniAyarla(); duyur()
    }

    private fun ekranBirak() {
        filmSesi.dur()
        ekranYakala?.let { it.stopCapture(); it.dispose() }; ekranYakala = null
        ekranYardimci?.dispose(); ekranYardimci = null
    }

    fun kapat() {
        runCatching {
            is_.execute {
                if (kapandi) return@execute
                guvenli { yolla("veda") }
                kapandi = true
                guvenli(isiBirak)
                akis.update { it.copy(kisiler = emptyList(), kameram = null, ekranim = null, video = null, paylasiyorum = false, kamera = false) }
                guvenli { ekranBirak() }
                guvenli { kameraYakala?.let { it.stopCapture(); it.dispose() }; kameraYardimci?.dispose() }
                guvenli { baglar.values.toList().also { baglar.clear() }.forEach { it.kapat() } }
                if (::ekranIzi.isInitialized) guvenli {
                    listOf(sesIzi, kameraIzi, ekranIzi).forEach { it.dispose() }
                    listOf(sesKaynagi, kameraKaynagi, ekranKaynagi).forEach { it.dispose() }
                    fabrika.dispose(); aygit.release()
                }
                // Veda mesajı yola çıksın; arayüzdeki son çizimler bitsin.
                is_.schedule({ runCatching { posta.kapat() }; runCatching { egl.release() }; is_.shutdown() }, 800, TimeUnit.MILLISECONDS)
            }
        }
    }

    internal fun turnBilgisi() = turn

    companion object {
        const val ETIKET = "BLANKET"
        const val EN_COK = 6
        const val MESAJ_SINIRI = 1000
        private const val EN_COK_NOKTA = 1280 * 800
        private var hazir = false
        @Synchronized private fun hazirla(c: Context) {
            if (hazir) return
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(c.applicationContext).createInitializationOptions())
            hazir = true
        }
    }
}
