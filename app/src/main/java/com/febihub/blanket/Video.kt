@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.febihub.blanket

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import org.webrtc.CapturerObserver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class VideoDurumu(val ad: String, val konum: Long = 0, val sure: Long = 0, val oynuyor: Boolean = false, val bitti: Boolean = false)

/** Telefondaki bir video dosyasını oynatır; karelerini ekran paylaşımının yerine, sesini film sesinin yerine verir. */
class VideoDosyasi(
    private val adres: Uri, private val ad: String, private val filmSesi: FilmSesi,
    private val durum: (VideoDurumu) -> Unit, private val sesYok: (Boolean) -> Unit, private val hata: (String) -> Unit,
) : VideoCapturer {
    private val ana = Handler(Looper.getMainLooper())
    private lateinit var yardimci: SurfaceTextureHelper
    private lateinit var baglam: Context
    private lateinit var gozlemci: CapturerObserver
    private var oynatici: ExoPlayer? = null
    private var yuzey: Surface? = null
    private val kuyruk = ZamanliSes()
    @Volatile private var sonKare = 0L
    @Volatile private var durdu = false

    /** WebRTC'nin mikrofon tamponu dolarken çağrılır. */
    fun ses(kare: Int): ShortArray? = kuyruk.oku(kare)

    override fun initialize(h: SurfaceTextureHelper, c: Context, o: CapturerObserver) { yardimci = h; baglam = c; gozlemci = o }

    override fun startCapture(w: Int, h: Int, fps: Int) {
        yardimci.setTextureSize(1280, 720)
        gozlemci.onCapturerStarted(true)
        yardimci.startListening { k -> sonKare = System.nanoTime(); gozlemci.onFrameCaptured(k) }
        yardimci.handler.postDelayed(yinele, 500)
        ana.post(::kur)
    }

    /** Duraklayınca da son kare yinelenir ki sonradan gelen siyah ekran görmesin. */
    private val yinele = object : Runnable {
        override fun run() {
            if (durdu) return
            if (sonKare != 0L && System.nanoTime() - sonKare > 400_000_000L && !yardimci.isTextureInUse) yardimci.forceFrame()
            yardimci.handler.postDelayed(this, 500)
        }
    }

    private fun kur() {
        if (durdu) return
        val parcalar = object : DefaultRenderersFactory(baglam) {
            override fun buildAudioSink(c: Context, ondalikli: Boolean, hizli: Boolean): AudioSink =
                SesKopyasi(DefaultAudioSink.Builder(c).setEnableFloatOutput(false).build(), kuyruk)
        }.setEnableDecoderFallback(true)
        val o = ExoPlayer.Builder(baglam, parcalar).setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false).build()
        oynatici = o
        o.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(b: VideoSize) {
                if (b.width > 0 && b.height > 0) yardimci.setTextureSize((b.width * b.pixelWidthHeightRatio).roundToInt(), b.height)
            }
            override fun onPlayerError(h: PlaybackException) { Log.e(Oda.ETIKET, "video", h); hata("Bu video açılamadı. Dosya bozuk ya da telefon bu biçimi çözemiyor.") }
            override fun onTracksChanged(t: Tracks) {
                if (t.isEmpty) return
                if (!t.containsType(C.TRACK_TYPE_VIDEO) || !t.isTypeSupported(C.TRACK_TYPE_VIDEO)) return hata("Telefon bu videonun görüntüsünü çözemiyor.")
                if (!t.isTypeSupported(C.TRACK_TYPE_AUDIO)) sesYok(t.containsType(C.TRACK_TYPE_AUDIO))
            }
            override fun onEvents(p: Player, e: Player.Events) = bildir()
        })
        yuzey = Surface(yardimci.surfaceTexture); o.setVideoSurface(yuzey)
        o.setMediaItem(MediaItem.fromUri(adres)); o.prepare(); o.play()
        ana.post(nabiz)
    }

    private val nabiz = object : Runnable {
        private var tur = 0
        override fun run() {
            val o = oynatici ?: return
            o.volume = filmSesi.kisma // konuşulunca paylaşanda da kısılır
            if (tur++ % 5 == 0 && o.isPlaying) bildir()
            ana.postDelayed(this, 100)
        }
    }

    private fun bildir() {
        val o = oynatici ?: return
        durum(VideoDurumu(ad, o.currentPosition.coerceAtLeast(0), o.duration.takeIf { it != C.TIME_UNSET } ?: 0, o.playWhenReady && o.playbackState != Player.STATE_ENDED, o.playbackState == Player.STATE_ENDED))
    }

    fun oynatDurdur() { ana.post { oynatici?.let { if (it.playbackState == Player.STATE_ENDED) { it.seekTo(0); it.play() } else if (it.playWhenReady) it.pause() else it.play() } } }
    fun git(ms: Long) { ana.post { oynatici?.let { o -> o.seekTo(ms.coerceIn(0, o.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)); bildir() } } }

    override fun stopCapture() {
        if (durdu) return
        durdu = true
        // Oynatıcı ana iş parçacığında yaşar; yüzey yok edilmeden önce bırakması beklenir.
        val bitti = CountDownLatch(1)
        ana.post { runCatching { oynatici?.release() }; oynatici = null; bitti.countDown() }
        bitti.await(3, TimeUnit.SECONDS)
        yardimci.handler.removeCallbacks(yinele)
        yardimci.stopListening(); yuzey?.release()
        gozlemci.onCapturerStopped()
    }

    override fun changeCaptureFormat(w: Int, h: Int, fps: Int) {}
    override fun dispose() {}
    override fun isScreencast() = false
}

/** Hoparlöre giden sesi olduğu gibi geçirir, bir kopyasını zaman damgasıyla [kuyruk]'a koyar. */
private class SesKopyasi(asil: AudioSink, private val kuyruk: ZamanliSes) : ForwardingAudioSink(asil) {
    private var bicim: Format? = null
    private var sonTampon: ByteBuffer? = null
    private var sonZaman = C.TIME_UNSET

    override fun configure(b: Format, tamponBoyu: Int, kanallar: IntArray?) {
        super.configure(b, tamponBoyu, kanallar)
        bicim = b.takeIf { it.sampleMimeType == MimeTypes.AUDIO_RAW && it.pcmEncoding == C.ENCODING_PCM_16BIT }
        sonTampon = null
    }

    override fun handleBuffer(t: ByteBuffer, zaman: Long, sayi: Int): Boolean {
        // Aynı tampon bitene kadar defalarca gelir; yalnız ilki kopyalanır.
        if (t !== sonTampon || zaman != sonZaman) {
            sonTampon = t; sonZaman = zaman
            bicim?.let { b -> val s = t.duplicate().order(t.order()).asShortBuffer(); kuyruk.yaz(zaman, ShortArray(s.remaining()).also(s::get), b.channelCount, b.sampleRate) }
        }
        return super.handleBuffer(t, zaman, sayi).also { if (it) sonTampon = null }
    }

    override fun getCurrentPositionUs(bitti: Boolean) = super.getCurrentPositionUs(bitti).also { if (it != AudioSink.CURRENT_POSITION_NOT_SET) kuyruk.saat(it) }
    override fun play() { super.play(); kuyruk.oynuyor = true }
    override fun pause() { super.pause(); kuyruk.oynuyor = false }
    override fun flush() { sonTampon = null; kuyruk.temizle(); super.flush() }
    override fun reset() { sonTampon = null; kuyruk.temizle(); super.reset() }
}

/**
 * Oynatıcı sesi saniyeler öncesinden çözer. Bu kuyruk her örneği, hoparlörden çıktığı an verir;
 * böylece karşıya giden ses, giden görüntüyle aynı anda olur.
 */
class ZamanliSes(private val simdi: () -> Long = System::nanoTime) {
    private val veri = ShortArray(HIZ * 6)
    private var bas = 0; private var dolu = 0; private var ilkUs = 0L
    private var saatUs = 0L; private var saatAn = 0L; private var saatVar = false
    private var faz = 0.0; private var onceki = 0f
    @Volatile var oynuyor = false

    @Synchronized fun temizle() { bas = 0; dolu = 0; saatVar = false; faz = 0.0; onceki = 0f }
    @Synchronized fun saat(us: Long) { saatUs = us; saatAn = simdi(); saatVar = true }

    @Synchronized fun yaz(zamanUs: Long, ham: ShortArray, kanal: Int, hiz: Int) {
        val beklenen = ilkUs + dolu * 1_000_000L / HIZ
        if (dolu == 0 || abs(zamanUs - beklenen) > 50_000) { bas = 0; dolu = 0; ilkUs = zamanUs; faz = 0.0 }
        val n = ham.size / kanal; val adim = hiz.toDouble() / HIZ
        for (i in 0 until n) {
            val x = tek(ham, i * kanal, kanal)
            while (faz < 1.0) { ekle((onceki + (x - onceki) * faz).toInt().coerceIn(-32768, 32767).toShort()); faz += adim }
            faz -= 1.0; onceki = x
        }
    }

    /** 5.1 filmlerde konuşma orta kanaldadır; ortalama almak onu gömerdi. */
    private fun tek(h: ShortArray, j: Int, kanal: Int): Float = when {
        kanal == 1 -> h[j].toFloat()
        kanal >= 6 -> 0.4f * h[j] + 0.4f * h[j + 1] + 0.6f * h[j + 2] + 0.2f * h[j + 4] + 0.2f * h[j + 5]
        else -> (h[j] + h[j + 1]) / 2f
    }

    private fun ekle(s: Short) { if (dolu == veri.size) at(1); veri[(bas + dolu) % veri.size] = s; dolu++ }
    private fun at(n: Int) { bas = (bas + n) % veri.size; dolu -= n; ilkUs += n * 1_000_000L / HIZ; if (dolu == 0) bas = 0 }

    @Synchronized fun oku(n: Int): ShortArray? {
        if (!oynuyor || !saatVar || dolu == 0) return null
        val an = saatUs + ((simdi() - saatAn) / 1000).coerceAtMost(300_000)
        val fark = ((an - ilkUs) * HIZ / 1_000_000).toInt()
        if (fark < -KAYMA) return null // sıradaki ses henüz çalmadı
        if (fark > KAYMA) at(fark.coerceAtMost(dolu))
        if (dolu < n) return null
        // Kesirli mikrosaniye birikmesin diye zaman örnek sayısından değil, okunan süreden ilerler.
        return ShortArray(n) { veri[(bas + it) % veri.size] }.also { at(n) }
    }

    private companion object { const val HIZ = FilmSesi.HIZ; const val KAYMA = HIZ * 40 / 1000 }
}
