package com.febihub.blanket

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.webrtc.CapturerObserver
import org.webrtc.JavaI420Buffer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Gerçek Android'de, gerçek WebRTC ile iki (ve üç) kişinin buluşması. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BulusmaTesti {
    @get:Rule val izinler: GrantPermissionRule = GrantPermissionRule.grant(
        *buildList { add(Manifest.permission.CAMERA); add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }.toTypedArray(),
    )
    private val arac = InstrumentationRegistry.getInstrumentation()
    private val baglam: Context = arac.targetContext
    private val odalar = mutableListOf<Oda>()

    @After fun kapat() { odalar.forEach { it.kapat() }; Suren.oda.value = null; Thread.sleep(1500) }

    /** Aynı süreçteki odaları birbirine bağlayan ortak alan. */
    private class Alan { val uyeler = CopyOnWriteArrayList<(String) -> Unit>() }
    private class BellekPosta(val alan: Alan) : Posta {
        private var ben: ((String) -> Unit)? = null
        override fun ac(alici: (String) -> Unit, durum: (Boolean) -> Unit) { ben = alici; alan.uyeler += alici; durum(true) }
        override fun gonder(metin: String) = alan.uyeler.forEach { it(metin) }
        override fun kapat() { alan.uyeler.remove(ben) }
    }

    private class SahteEkran : VideoCapturer {
        private lateinit var g: CapturerObserver; @Volatile private var surer = false
        override fun initialize(h: SurfaceTextureHelper?, c: Context?, o: CapturerObserver) { g = o }
        override fun startCapture(w: Int, h: Int, f: Int) {
            surer = true; g.onCapturerStarted(true)
            Thread { while (surer) { val b = JavaI420Buffer.allocate(640, 360); val k = VideoFrame(b, 0, System.nanoTime()); g.onFrameCaptured(k); k.release(); Thread.sleep(66) } }.start()
        }
        override fun stopCapture() { surer = false; g.onCapturerStopped() }
        override fun changeCaptureFormat(w: Int, h: Int, f: Int) {}
        override fun dispose() {}
        override fun isScreencast() = false
    }

    private fun bekle(ne: String, sn: Int = 60, kosul: () -> Boolean) {
        val son = System.currentTimeMillis() + sn * 1000
        while (System.currentTimeMillis() < son) { if (kosul()) { Log.i("BLANKET-TEST", "tamam: $ne"); return }; Thread.sleep(200) }
        odalar.forEach { Log.e("BLANKET-TEST", it.durum.value.toString()) }
        throw AssertionError("olmadı: $ne")
    }
    private fun oda(ad: String, p: Posta, kod: String = "TESTTEST") = Oda(baglam, kod, ad, true, p).also { odalar += it; it.basla() }
    private fun Oda.d() = durum.value
    private fun kareSay(iz: org.webrtc.VideoTrack?): AtomicInteger { val n = AtomicInteger(); assertNotNull(iz); iz!!.addSink(VideoSink { n.incrementAndGet() }); return n }

    @Test fun a_ucKisi_sohbet_ekran_ayrilma() {
        val alan = Alan()
        val a = oda("Ferhat", BellekPosta(alan)); val b = oda("Songül", BellekPosta(alan)); val c = oda("Emre", BellekPosta(alan))
        bekle("üçü de bağlı") { odalar.all { o -> o.d().kisiler.size == 2 && o.d().kisiler.all { it.bagli } } }
        a.mesaj("Film başlıyor")
        bekle("mesaj ikisine de ulaştı") { listOf(b, c).all { it.d().mesajlar.any { m -> m.metin == "Film başlıyor" && m.ad == "Ferhat" && !m.benden } } }
        b.mikrofon(false); bekle("mikrofon durumu") { a.d().kisiler.any { it.ad == "Songül" && !it.mikrofon } }

        a.isle { a.yakala(SahteEkran()) }
        bekle("paylaşan görünüyor") { b.d().paylasan?.ad == "Ferhat" && c.d().paylasan?.ad == "Ferhat" }
        val kb = kareSay(b.d().paylasan!!.ekranIzi); val kc = kareSay(c.d().paylasan!!.ekranIzi)
        bekle("film kareleri iki izleyiciye de geliyor") { kb.get() > 20 && kc.get() > 20 }
        a.ekraniBirak(); bekle("paylaşım bitti") { b.d().paylasan == null }
        a.isle { a.yakala(SahteEkran()) }; bekle("yeniden paylaşım") { b.d().paylasan != null }
        b.kamera(true); bekle("film sırasında açılan kamera") { a.d().kisiler.any { it.ad == "Songül" && it.kamera } }
        val kk = kareSay(a.d().kisiler.first { it.ad == "Songül" }.kameraIzi); bekle("kamera filmle birlikte akıyor") { kk.get() > 5 }
        val once = kb.get(); bekle("kareler yeniden akıyor") { kb.get() > once + 10 }

        c.kapat(); odalar -= c
        bekle("ayrılan düştü") { a.d().kisiler.size == 1 && b.d().kisiler.size == 1 }
        val c2 = oda("Emre", BellekPosta(alan)); bekle("geri geldi") { c2.d().kisiler.count { it.bagli } == 2 }
        bekle("paylaşanı öğrendi") { c2.d().paylasan?.ad == "Ferhat" }
        val k2 = kareSay(c2.d().paylasan!!.ekranIzi); bekle("sonradan gelen de filmi görüyor") { k2.get() > 5 }
    }

    /** Sürecin işlemci kullanımını günlüğe yazar; sürümler arası karşılaştırma içindir. */
    private fun olc(ne: String, kamera: AtomicInteger? = null, film: AtomicInteger? = null) {
        Thread.sleep(4000); val k0 = kamera?.get() ?: 0; val f0 = film?.get() ?: 0; val b0 = System.nanoTime()
        val sonuc = List(3) { val c0 = android.os.Process.getElapsedCpuTime(); val t0 = System.nanoTime(); Thread.sleep(8000); (android.os.Process.getElapsedCpuTime() - c0) * 100_000_000L / (System.nanoTime() - t0) }
        File(File(baglam.getExternalFilesDir(null), "kayit"), "olcum.txt").appendText("$ne: %$sonuc kamera=${((kamera?.get() ?: 0) - k0) * 1_000_000_000L / (System.nanoTime() - b0)}/sn film=${((film?.get() ?: 0) - f0) * 1_000_000_000L / (System.nanoTime() - b0)}/sn\n"); Log.i("BLANKET-TEST", "ölçüm $ne: $sonuc")
    }

    /** Yüzen kameralara dokunup açılan düğmelerden birini bulur; düğmeler birkaç saniyede saklandığı için gerekirse yeniden dokunur. */
    private fun yuzenAc(c: UiDevice, ad: String): androidx.test.uiautomator.UiObject2 {
        repeat(6) {
            c.findObject(By.desc(ad))?.let { return it }
            runCatching { c.wait(Until.findObject(By.text("Sen")), 5_000)?.click() }
            c.wait(Until.findObject(By.desc(ad)), 2_500)?.let { return it }
        }
        throw AssertionError("yüzen düğme yok: $ad")
    }

    /** Yüklü emülatörde dokunuş kaybolabilir: 6 saniyede sonuç yoksa yeniden dokunur, üçüncüde de olmazsa hata sayar. */
    private fun yuzenDokun(c: UiDevice, ad: String, ne: String, kosul: () -> Boolean) {
        repeat(3) { t ->
            yuzenAc(c, ad).click()
            repeat(30) { if (kosul()) { Log.i("BLANKET-TEST", "tamam: $ne (${t + 1}. dokunuş)"); return }; Thread.sleep(200) }
        }
        bekle(ne, 5, kosul)
    }

    private fun klavye(c: UiDevice) = c.executeShellCommand("dumpsys input_method").contains("mInputShown=true")

    /** Klavye üç yoldan da kapanmalı: ok düğmesi, dışarı dokunma, mesaj gönderme. Yazma alanı hep klavyenin üstünde kalmalı. */
    private fun yazVeKapat(c: UiDevice, a: Oda, b: Oda, ad: String) {
        fun yaz() {
            c.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000).click(); bekle("$ad: klavye açıldı", 20) { klavye(c) }; Thread.sleep(1200)
            assertNotNull("$ad: ok düğmesi görünüyor", c.wait(Until.findObject(By.desc("Klavyeyi kapat")), 5_000))
            c.takeScreenshot(File(File(baglam.getExternalFilesDir(null), "kayit"), "yaz-$ad.png"))
        }
        yaz(); c.findObject(By.desc("Klavyeyi kapat")).click(); bekle("$ad: ok düğmesi klavyeyi kapattı", 15) { !klavye(c) }
        yaz(); c.click(12, c.displayHeight / 3); bekle("$ad: dışarı dokununca kapandı", 15) { !klavye(c) }
        yaz(); val once = b.d().mesajlar.size
        c.findObject(By.clazz("android.widget.EditText")).text = "selam $ad"; Thread.sleep(500); c.findObject(By.desc("Gönder")).click()
        bekle("$ad: gönderince kapandı", 15) { !klavye(c) }; bekle("$ad: mesaj gitti") { b.d().mesajlar.size == once + 1 && a.d().mesajlar.last().metin == "selam $ad" }
    }

    /** Yayınlanan uygulamanın yolu: gerçek ekranlar, gerçek ortak sunucular, gerçek ekran yakalama. */
    @Test fun b_uygulamadanUcaUca() {
        val cihaz = UiDevice.getInstance(arac); val klasor = File(baglam.getExternalFilesDir(null), "kayit").apply { mkdirs() }
        fun cek(ad: String) { Thread.sleep(700); cihaz.takeScreenshot(File(klasor, "$ad.png")) }
        cihaz.executeShellCommand("appops set ${baglam.packageName} PROJECT_MEDIA allow")
        cihaz.executeShellCommand("appops set ${baglam.packageName} SYSTEM_ALERT_WINDOW allow")
        baglam.startActivity(Intent(baglam, AnaEkran::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertNotNull(cihaz.wait(Until.findObject(By.text("Oda aç")), 20_000)); cek("1-giris")
        // Yavaş emülatörde dokunuş kaybolabilir. Uygulama takılırsa düğme kilitli kalır ve bu yine başarısız olur.
        var dokunus = 0
        bekle("oda açıldı") {
            if (Suren.oda.value == null) { runCatching { cihaz.findObject(By.text("Oda aç"))?.click() }; dokunus++; Thread.sleep(4000) }
            Suren.oda.value != null
        }
        Log.i("BLANKET-TEST", "dokunuş: $dokunus, odak: ${cihaz.currentPackageName}")
        val a = Suren.oda.value!!; val kod = a.d().kod
        bekle("ortak sunucuya bağlandı") { a.d().sunucu }; cek("2-yalniz")
        val b = oda("Songül", MqttPosta(Kilit(kod)), kod)
        bekle("davet koduyla buluştular", 90) { a.d().kisiler.any { it.bagli } && b.d().kisiler.any { it.bagli } }
        bekle("kamera açık") { b.d().kisiler.first().kamera }
        val kam = kareSay(b.d().kisiler.first().kameraIzi); bekle("kamera görüntüsü geliyor") { kam.get() > 5 }
        b.mesaj("Hazır mısın?"); bekle("mesaj geldi") { a.d().mesajlar.size == 1 }; cek("3-iki-kisi")

        cihaz.findObject(By.desc("Diğer")).click(); cihaz.wait(Until.findObject(By.text("Pil tasarrufu")), 5_000)!!.click(); bekle("menüden tasarruf açıldı") { a.d().pilTasarrufu }; cek("3b-diger")
        cihaz.findObject(By.text("Pil tasarrufu")).click(); bekle("menüden kapandı") { !a.d().pilTasarrufu }; cihaz.pressBack(); Thread.sleep(1200)
        cihaz.findObject(By.desc("Film başlat")).click()
        assertNotNull(cihaz.wait(Until.findObject(By.text("Ekranı paylaş")), 10_000)); cek("4-paylasim-bilgisi")
        cihaz.findObject(By.text("Ekranı paylaş")).click()
        bekle("ekran paylaşımı başladı") { a.d().paylasiyorum && b.d().paylasan != null }
        assertTrue("film sesi yakalanıyor", a.d().filmSesiVar)
        val ek = kareSay(b.d().paylasan!!.ekranIzi)
        val aydinlik = AtomicInteger(); val boy = java.util.concurrent.atomic.AtomicReference(0 to 0)
        b.d().paylasan!!.ekranIzi!!.addSink { k -> k.buffer.toI420()?.let { i -> val y = i.dataY; for (j in 0 until y.remaining() step 997) aydinlik.set(maxOf(aydinlik.get(), y.get(j).toInt() and 255)); i.release() }; boy.set(k.rotatedWidth to k.rotatedHeight) }
        bekle("ekran kareleri geliyor") { ek.get() > 3 }
        bekle("ekran siyah değil") { aydinlik.get() > 120 }; Log.i("BLANKET-TEST", "ekran boyu ${boy.get()}")
        val (ew, eh) = cihaz.displayWidth to cihaz.displayHeight
        bekle("görüntü kırpılmıyor") { boy.get().let { it.second > 0 && kotlin.math.abs(it.first.toFloat() / it.second - ew.toFloat() / eh) < 0.03f } }; cek("5-paylasan")

        // İzleyen kısınca paylaşanda kısılır; paylaşan çubuğa dokununca izleyen görür.
        bekle("seviye karşıda") { b.d().paylasan?.filmSeviyesi == FilmSesi.VARSAYILAN }
        b.filmSesi(0.2f); bekle("izleyen kıstı") { a.d().filmSeviyesi == 0.2f && b.d().paylasan?.filmSeviyesi == 0.2f }
        cihaz.findObject(By.desc("Film sesi")).click(); bekle("çubuğa dokununca ortaya geldi") { a.d().filmSeviyesi in 0.4f..0.6f }

        cihaz.pressHome()
        assertNotNull("yüzen kameralar ana ekranda", cihaz.wait(Until.findObject(By.textContains("kameralara dokun")), 15_000)); assertNotNull("kendi kameram da yüzen pencerede", cihaz.wait(Until.findObject(By.text("Sen")), 5_000)); cek("6-yuzen")
        // Karşıya bildirilen yer, kameraların ekrandaki gerçek yeri olmalı.
        val sen = cihaz.findObject(By.text("Sen")).visibleBounds
        bekle("yüzen yer karşıya gitti") { b.d().paylasan?.let { p -> p.dugmeYeri == null && p.yuzYeri?.let { y -> sen.centerX() / ew.toFloat() in y.x..(y.x + y.en) && sen.centerY() / eh.toFloat() in y.y..(y.y + y.boy) } == true } == true }
        cihaz.findObject(By.text("Sen")).click(); val kalp = cihaz.wait(Until.findObject(By.desc("Kalp")), 5_000)!!
        val gt = java.util.concurrent.atomic.AtomicReference<Tepki>(); val dt = Thread { runCatching { kotlinx.coroutines.runBlocking { b.tepkiler.collect { gt.set(it) } } } }.apply { start() }; Thread.sleep(300)
        kalp.click(); bekle("yüzen pencereden tepki gitti") { gt.get()?.tur == TepkiTuru.Kalp }; dt.interrupt(); cek("6b-yuzen-ayar")
        // Mikrofon ve kamera Blanket'e dönmeden açılıp kapanır, karşı taraf da görür.
        yuzenDokun(cihaz, "Mikrofonu kapat", "mikrofon kapandı") { !a.d().mikrofon && b.d().kisiler.first().mikrofon.not() }
        yuzenDokun(cihaz, "Mikrofonu aç", "mikrofon açıldı") { a.d().mikrofon && b.d().kisiler.first().mikrofon }
        yuzenDokun(cihaz, "Kamerayı kapat", "kamera kapandı") { !b.d().kisiler.first().kamera }; cek("6c-kamera-kapali")
        yuzenDokun(cihaz, "Kamerayı aç", "kamera açıldı") { b.d().kisiler.first().kamera }
        val k1 = kam.get(); bekle("arka planda açılan kamera görüntü veriyor") { kam.get() > k1 + 5 }
        // Sohbet düğmesi yalnız okunmamış mesaj varken filmin üstüne çıkar.
        assertTrue("mesaj yokken düğme yok", b.d().paylasan?.dugmeYeri == null)
        b.mesaj("Yan yana mıyız?"); bekle("mesaj gelince düğme çıktı") { b.d().paylasan?.dugmeYeri != null }; cek("6d-yuzen-mesaj")
        assertTrue("ipucu bir kez görünür", cihaz.findObject(By.textContains("kameralara dokun")) == null)
        yuzenAc(cihaz, "Küçült").click()
        cihaz.wait(Until.findObject(By.desc("Kameraları göster")), 5_000)!!.click(); yuzenAc(cihaz, "Sohbet").click()
        assertNotNull(cihaz.wait(Until.findObject(By.text("Hazır mısın?")), 10_000)); cek("7-yuzen-sohbet")
        yazVeKapat(cihaz, a, b, "dikey")
        cihaz.findObject(By.desc("Sohbeti kapat")).click()
        // Pil tasarrufu: gönderici filmi küçültür, kapatınca geri döner; paylaşan da izleyen de açabilir. İşlemci farkı da ölçülür.
        // Yavaş emülatörde WebRTC boyu kendisi de değiştirir; bu yüzden göndericinin ayarına, sonra gelen karenin boyuna bakılır.
        val kucultme = java.util.concurrent.atomic.AtomicReference<Double?>()
        fun olcek(beklenen: Double, ne: String) = bekle(ne) { a.filmKucultme { kucultme.set(it) }; Thread.sleep(200); kucultme.get() == beklenen }
        for ((kim, o) in listOf("paylaşan" to a, "izleyen" to b)) {
            o.pilTasarrufu(true); olcek(1.5, "$kim açınca küçültme"); bekle("$kim açınca gelen kare küçük") { boy.get().second in 1..860 }
            Log.i("BLANKET-TEST", "$kim tasarruf boyu ${boy.get()}"); olc("tasarruf açık", kam, ek)
            o.pilTasarrufu(false); olcek(1.0, "$kim kapatınca tam ayar"); olc("tasarruf kapalı", kam, ek); Log.i("BLANKET-TEST", "$kim tam boy ${boy.get()}")
        }
        // Yatay film: paylaşım sürerken ekran dönünce görüntü de döner.
        baglam.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(2500)
        cihaz.setOrientationLeft(); bekle("ekran döndü", 40) { boy.get().first > boy.get().second }; cek("8-yuzen-yatay")
        if (Build.VERSION.SDK_INT < 31) { val s2 = cihaz.wait(Until.findObject(By.text("Sen")), 10_000).visibleBounds
            bekle("dönünce yer güncellendi") { b.d().paylasan?.yuzYeri?.let { y -> s2.centerX() / cihaz.displayWidth.toFloat() in y.x..(y.x + y.en) && s2.centerY() / cihaz.displayHeight.toFloat() in y.y..(y.y + y.boy) } == true } }
        // Android 12 ve sonrasında Ayarlar yüzen pencereleri gizler; yatay yazma eski sürümde denenir.
        if (Build.VERSION.SDK_INT < 31) {
            yuzenAc(cihaz, "Sohbet").click()
            yazVeKapat(cihaz, a, b, "yatay"); cihaz.wait(Until.findObject(By.desc("Sohbeti kapat")), 5_000).click()
        }
         cihaz.setOrientationNatural(); cihaz.unfreezeRotation()

        a.ekraniBirak(); bekle("paylaşım bitti") { b.d().paylasan == null }
        // Telefondaki video: görüntü, ses, duraklatma, sarma.
        val dosya = File(baglam.filesDir, "deneme.mp4"); arac.context.assets.open("deneme.mp4").use { g -> dosya.outputStream().use(g::copyTo) }
        a.videoBasla(android.net.Uri.fromFile(dosya), "Deneme filmi")
        baglam.startActivity(Intent(baglam, AnaEkran::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        bekle("video paylaşımda") { b.d().paylasan != null && a.d().video?.oynuyor == true }
        boy.set(0 to 0); val vk = kareSay(b.d().paylasan!!.ekranIzi)
        bekle("video kareleri geliyor") { vk.get() > 20 }
        bekle("video oranı doğru") { boy.get().let { it.second > 0 && kotlin.math.abs(it.first.toFloat() / it.second - 16f / 9) < 0.03f } }
        bekle("video sesi yola çıkıyor") { a.filmSesi.filmGucu > 0.02f }
        olc("video oynarken", kam, vk); a.videoGit(0); Thread.sleep(1500)
        assertNotNull(cihaz.wait(Until.findObject(By.desc("Duraklat")), 10_000)); cek("11-video")
        cihaz.findObject(By.desc("Duraklat")).click(); bekle("duraklatıldı") { a.d().video?.oynuyor == false && a.filmSesi.filmGucu == 0f }
        a.videoGit(15_000); bekle("sarıldı") { (a.d().video?.konum ?: 0) in 13_000..17_000 }
        a.videoOynatDurdur(); bekle("sarınca ses yine geliyor") { a.d().video?.oynuyor == true && a.filmSesi.filmGucu > 0.02f }
        val gelen = java.util.concurrent.atomic.AtomicReference<Tepki>(); val dinle = Thread { runCatching { kotlinx.coroutines.runBlocking { b.tepkiler.collect { gelen.set(it) } } } }.apply { start() }
        Thread.sleep(500); a.tepki(TepkiTuru.Gulme); bekle("tepki karşıya ulaştı") { gelen.get()?.tur == TepkiTuru.Gulme }; dinle.interrupt()
        cihaz.findObject(By.desc("Tam ekran")).click(); Thread.sleep(2500); cek("12-video-tam"); cihaz.pressBack(); Thread.sleep(1500)
        a.ekraniBirak(); bekle("video bitti") { b.d().paylasan == null && a.d().video == null }
        val bozuk = File(baglam.filesDir, "bozuk.mp4").apply { writeText("video değil") }
        a.videoBasla(android.net.Uri.fromFile(bozuk), "Bozuk"); Thread.sleep(3000); bekle("bozuk dosya odayı düşürmez") { !a.d().paylasiyorum && a.d().kisiler.single().bagli }

        b.kamera(false); b.isle { b.yakala(SahteEkran()) }; bekle("öbürü paylaşıyor") { a.d().paylasan != null }
        baglam.startActivity(Intent(baglam, AnaEkran::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertNotNull(cihaz.wait(Until.findObject(By.desc("Tam ekran")), 15_000)); cek("9-izleyen")
        cihaz.findObject(By.desc("Tam ekran")).click(); Thread.sleep(2500); cek("10-izleyen-tam")
        a.durum.value.let { assertTrue(it.kisiler.single().bagli) }
        Suren.oda.value = null
        assertNotNull(cihaz.wait(Until.findObject(By.text("Oda aç")), 15_000))
        bekle("ayrıldığı görüldü") { b.d().kisiler.isEmpty() }
        // Adı bilinmeyene kod dolu giriş ekranı çıkar.
        baglam.getSharedPreferences("blanket", Context.MODE_PRIVATE).edit().putString("ad", "").commit()
        baglam.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("blanket://oda/K7M2-Q9XZ")).setPackage(baglam.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertNotNull(cihaz.wait(Until.findObject(By.text("Film odasına davetlisin")), 15_000)); cek("13-davet"); assertTrue(Suren.oda.value == null)
        cihaz.findObject(By.text("Katıl")).click(); bekle("davetle girildi") { Suren.oda.value?.durum?.value?.kod == "K7M2Q9XZ" }
        // Adı bilinen, linke dokununca doğrudan girer; kamerası ve mikrofonu kapalıdır.
        Suren.oda.value = null; assertNotNull(cihaz.wait(Until.findObject(By.text("Oda aç")), 15_000))
        baglam.getSharedPreferences("blanket", Context.MODE_PRIVATE).edit().putString("ad", "Ferhat").commit()
        baglam.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://theparody.github.io/blanket/#ABCD-EFGH")).setPackage(baglam.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        bekle("linkle doğrudan girildi") { Suren.oda.value?.durum?.value?.let { it.kod == "ABCDEFGH" && it.ad == "Ferhat" && !it.mikrofon && !it.kamera } == true }; cek("14-linkle")
    }
}
