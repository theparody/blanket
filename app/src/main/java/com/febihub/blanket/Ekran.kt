package com.febihub.blanket

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Process
import android.view.Display
import android.view.Surface
import androidx.annotation.RequiresApi
import org.webrtc.CapturerObserver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Ekran görüntüsünü WebRTC'ye verir. Film duraklayınca da son kareyi yineler ki sonradan gelen siyah ekran görmesin. */
class EkranYakala(private val izin: MediaProjection, private val bitti: () -> Unit) : VideoCapturer {
    private lateinit var yardimci: SurfaceTextureHelper
    private lateinit var baglam: Context
    private lateinit var gozlemci: CapturerObserver
    private lateinit var isleyici: Handler
    private var sanal: VirtualDisplay? = null
    private var yuzey: Surface? = null
    private var sonKare = 0L
    private var en = 0
    private var boy = 0
    private var durdu = false

    private val izinDinle = object : MediaProjection.Callback() {
        override fun onStop() = bitti()
        override fun onCapturedContentResize(width: Int, height: Int) = boyutla(width, height)
    }
    private val donus = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY) ekranBoyu().let { boyutla(it.first, it.second) } }
    }
    private val yinele = object : Runnable {
        override fun run() {
            if (durdu) return
            if (System.nanoTime() - sonKare > 400_000_000L && !yardimci.isTextureInUse) yardimci.forceFrame()
            isleyici.postDelayed(this, 500)
        }
    }

    override fun initialize(h: SurfaceTextureHelper, c: Context, o: CapturerObserver) {
        yardimci = h; baglam = c; gozlemci = o; isleyici = h.handler
    }

    private fun ekranYoneticisi() = baglam.getSystemService(DisplayManager::class.java)

    private fun ekranBoyu(): Pair<Int, Int> {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") ekranYoneticisi().getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    override fun startCapture(w: Int, h: Int, fps: Int) {
        val (e, b) = ekranBoyu().let { olcekle(it.first, it.second) }; en = e; boy = b
        yardimci.setTextureSize(e, b)
        izin.registerCallback(izinDinle, isleyici)
        yuzey = Surface(yardimci.surfaceTexture)
        sanal = izin.createVirtualDisplay("Blanket", e, b, YOGUNLUK, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, yuzey, null, isleyici)
        gozlemci.onCapturerStarted(true)
        yardimci.startListening { kare -> sonKare = System.nanoTime(); gozlemci.onFrameCaptured(kare) }
        // Android 14'ten beri boyutu sistem söyler (tek uygulama paylaşımı ekrandan küçük olabilir).
        if (Build.VERSION.SDK_INT < 34) ekranYoneticisi().registerDisplayListener(donus, isleyici)
        isleyici.postDelayed(yinele, 500)
    }

    private fun boyutla(w: Int, h: Int) {
        if (durdu || w <= 0 || h <= 0) return
        val (e, b) = olcekle(w, h)
        if (e == en && b == boy) return
        en = e; boy = b
        yardimci.setTextureSize(e, b)
        sanal?.resize(e, b, YOGUNLUK)
    }

    override fun stopCapture() {
        if (durdu) return
        durdu = true
        isleyici.removeCallbacks(yinele)
        ekranYoneticisi().unregisterDisplayListener(donus)
        yardimci.stopListening()
        sanal?.release(); yuzey?.release()
        izin.unregisterCallback(izinDinle)
        izin.stop()
        gozlemci.onCapturerStopped()
    }

    override fun changeCaptureFormat(w: Int, h: Int, fps: Int) {}
    override fun dispose() {}
    override fun isScreencast() = false // film hareketlidir: keskin yazıdan çok akıcılık önemli

    companion object {
        private const val YOGUNLUK = 320
        const val UZUN_KENAR = 1280
        fun olcekle(w: Int, h: Int): Pair<Int, Int> {
            val k = (UZUN_KENAR.toFloat() / max(w, h)).coerceAtMost(1f)
            return ((w * k).roundToInt() and 1.inv()) to ((h * k).roundToInt() and 1.inv())
        }
    }
}

/** Filmin sesini telefonun içinden alır ve mikrofonun üstüne karıştırır; ikisi tek ses olarak gider. */
class FilmSesi {
    private val halka = Halka(HIZ / 2)
    private var kayit: AudioRecord? = null
    @Volatile private var calisiyor = false
    /** Mikrofon kapalıyken yalnız kullanıcının sesi susar, film sesi sürer. */
    @Volatile var mikrofonAcik = true
    /** 0..1. Android filmi telefonun ses ayarından bağımsız, tam seviyede verir; kısmak bize düşer. */
    @Volatile var seviye = VARSAYILAN
    private var sonKazanc = kazanc(VARSAYILAN)
    /** Filmin o anki sesini veren yer: ekran paylaşımı ya da açılan video dosyası. */
    @Volatile internal var kaynak: ((Int) -> ShortArray?)? = null
    /** Biri konuşurken true; film yumuşakça iner, susunca yavaşça döner. */
    @Volatile var kis = false
    @Volatile var kisma = 1f; private set
    @Volatile var konusmaDegisti: (Boolean) -> Unit = {}
    private val konusma = Konusma()
    /** Son gönderilen film sesinin gücü; testler sesin gerçekten yola çıktığını buradan görür. */
    @Volatile internal var filmGucu = 0f

    @RequiresApi(29)
    @SuppressLint("MissingPermission") // çağıran denetler
    fun basla(izin: MediaProjection): Boolean = runCatching {
        val ayar = AudioPlaybackCaptureConfiguration.Builder(izin)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid()).build()
        val bicim = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HIZ)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val k = AudioRecord.Builder().setAudioFormat(bicim).setBufferSizeInBytes(HIZ / 5 * 4)
            .setAudioPlaybackCaptureConfig(ayar).build()
        k.startRecording()
        check(k.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        kayit = k; calisiyor = true; halka.temizle(); kaynak = halka::oku
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val cift = ShortArray(HIZ / 100 * 2); val tek = ShortArray(HIZ / 100)
            while (calisiyor) {
                val n = k.read(cift, 0, cift.size)
                if (n <= 0) { if (n < 0) break else continue }
                for (i in 0 until n / 2) tek[i] = ((cift[2 * i] + cift[2 * i + 1]) / 2).toShort()
                halka.yaz(tek, n / 2)
            }
            runCatching { k.stop() }; k.release()
        }, "film-sesi").start()
        true
    }.getOrDefault(false)

    fun dur() { calisiyor = false; kayit = null; kaynak = null; filmGucu = 0f }

    internal fun denemeIcin(ses: ShortArray) { halka.yaz(ses, ses.size); kaynak = halka::oku }

    private inline fun guc(n: Int, al: (Int) -> Int): Float {
        if (n == 0) return 0f
        var t = 0.0; for (i in 0 until n) { val v = al(i) / 32768.0; t += v * v }
        return sqrt(t / n).toFloat()
    }

    /** WebRTC'nin mikrofon tamponu gönderilmeden hemen önce buraya uğrar. */
    fun karistir(tampon: ByteBuffer, kanal: Int, bayt: Int) {
        val d = tampon.duplicate().order(ByteOrder.nativeOrder()); d.clear()
        val s = d.asShortBuffer(); val kare = bayt / 2 / kanal
        val film = kaynak?.invoke(kare)
        filmGucu = if (film == null) 0f else guc(kare) { film[it].toInt() }
        val once = konusma.konusuyor
        val simdi = konusma.ver(if (mikrofonAcik) guc(kare) { s[it * kanal].toInt() } else 0f, filmGucu)
        if (simdi != once) konusmaDegisti(simdi)
        val hedef = if (kis) KISIK else 1f
        kisma += (hedef - kisma) * if (hedef < kisma) 0.12f else 0.02f
        if (mikrofonAcik && film == null) return
        val bas = sonKazanc; val son = kazanc(seviye) * kisma; sonKazanc = son // ani sıçrama çıtırtı yapar, yumuşak geçilir
        for (i in 0 until kare) for (k in 0 until kanal) {
            val j = i * kanal + k
            val mik = if (mikrofonAcik) s[j].toInt() else 0
            s.put(j, (mik + (film?.let { it[i] * (bas + (son - bas) * i / kare) } ?: 0f).toInt()).coerceIn(-32768, 32767).toShort())
        }
    }

    /** İki ses saatini buluşturan küçük tampon; gecikme birikirse eskiyi atar ki ses görüntüden kopmasın. */
    class Halka(private val boy: Int) {
        private val veri = ShortArray(boy); private var bas = 0; private var dolu = 0; private var akiyor = false
        @Synchronized fun temizle() { bas = 0; dolu = 0; akiyor = false }
        @Synchronized fun yaz(kaynak: ShortArray, n: Int) {
            for (i in 0 until n) { veri[(bas + dolu) % boy] = kaynak[i]; if (dolu < boy) dolu++ else bas = (bas + 1) % boy }
            if (dolu > EN_COK) { val at = dolu - HEDEF; bas = (bas + at) % boy; dolu -= at }
        }
        @Synchronized fun oku(n: Int): ShortArray? {
            if (!akiyor) { if (dolu < HEDEF) return null; akiyor = true }
            if (dolu < n) { akiyor = false; return null }
            return ShortArray(n) { veri[(bas + it) % boy] }.also { bas = (bas + n) % boy; dolu -= n }
        }
    }

    companion object {
        const val HIZ = 48000
        const val VARSAYILAN = 0.5f
        const val KISIK = 0.3f
        /** Kulak sesi doğrusal duymaz; kare eğrisiyle çubuğun ortası gerçekten yarı ses gibi gelir. */
        fun kazanc(seviye: Float) = seviye.coerceIn(0f, 1f).let { it * it }
        const val HEDEF = HIZ * 40 / 1000
        const val EN_COK = HIZ * 160 / 1000
    }
}
