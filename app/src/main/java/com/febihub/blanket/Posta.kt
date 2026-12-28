package com.febihub.blanket

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Odadakilerin birbirini bulduğu yol. Görüntü, ses ve sohbet buradan geçmez. */
interface Posta {
    /** [alici] her mesaj için, [durum] bağlantı değişince çağrılır; ikisi de herhangi bir iş parçacığından gelebilir. */
    fun ac(alici: (String) -> Unit, durum: (Boolean) -> Unit)
    fun gonder(metin: String)
    fun kapat()
}

/** Aynı mesajı birden çok ortak MQTT sunucusuna koyar: biri kapalıysa oda yine çalışır. Yinelenenleri Oda ayıklar. */
class MqttPosta(private val kilit: Kilit, private val adresler: List<String> = SUNUCULAR) : Posta {
    private val saat = Executors.newSingleThreadScheduledExecutor()
    private val istemci = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()
    private var hatlar = emptyList<Hat>()
    @Volatile private var kapandi = false

    override fun ac(alici: (String) -> Unit, durum: (Boolean) -> Unit) {
        hatlar = adresler.map { Hat(it, alici) { durum(hatlar.any { h -> h.hazir }) } }
        hatlar.forEach { it.baglan() }
        saat.scheduleWithFixedDelay({ hatlar.forEach { it.nabiz() } }, 25, 25, TimeUnit.SECONDS)
    }

    override fun gonder(metin: String) {
        val veri = Mqtt.yayin(kilit.konu, kilit.kapat(metin)).toByteString()
        hatlar.forEach { it.yolla(veri) }
    }

    override fun kapat() {
        kapandi = true
        hatlar.forEach { it.kapat() }
        saat.shutdownNow()
        istemci.dispatcher.executorService.shutdown()
    }

    private inner class Hat(val adres: String, val alici: (String) -> Unit, val degisti: () -> Unit) : WebSocketListener() {
        @Volatile var hazir = false
        @Volatile private var soket: WebSocket? = null
        @Volatile private var sonSes = 0L
        private var bekleme = 1L
        private val cozucu = Mqtt.Cozucu()

        fun baglan() {
            if (kapandi) return
            cozucu.temizle()
            sonSes = System.nanoTime()
            soket = istemci.newWebSocket(Request.Builder().url(adres).header("Sec-WebSocket-Protocol", "mqtt").build(), this)
        }

        fun yolla(veri: ByteString) { if (hazir) soket?.send(veri) }

        fun nabiz() {
            if (!hazir) return
            if (System.nanoTime() - sonSes > 70_000_000_000L) { soket?.cancel(); return } // sessizce ölmüş hat
            soket?.send(Mqtt.NABIZ.toByteString())
        }

        fun kapat() {
            if (hazir) soket?.send(Mqtt.VEDA.toByteString())
            soket?.close(1000, null)
            hazir = false
        }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(Mqtt.merhaba("blanket" + Kod.kimlik()).toByteString())
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            sonSes = System.nanoTime()
            cozucu.ekle(bytes.toByteArray()) { tur, govde ->
                when (tur) {
                    2 -> if (govde.size >= 2 && govde[1].toInt() == 0) webSocket.send(Mqtt.abone(kilit.konu).toByteString()) else webSocket.cancel()
                    9 -> if ((govde.lastOrNull()?.toInt() ?: 0x80) and 0x80 == 0) { hazir = true; bekleme = 1; degisti() } else webSocket.cancel()
                    3 -> Mqtt.yayinIcerigi(govde)?.let(kilit::ac)?.let(alici)
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = koptu(webSocket)
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = koptu(webSocket)

        private fun koptu(s: WebSocket) {
            if (kapandi || s !== soket) return
            hazir = false; degisti()
            runCatching { saat.schedule(::baglan, bekleme, TimeUnit.SECONDS) }
            bekleme = (bekleme * 2).coerceAtMost(20)
        }
    }

    companion object {
        val SUNUCULAR = listOf(
            "https://broker.emqx.io:8084/mqtt",
            "https://broker.hivemq.com:8884/mqtt",
            "https://test.mosquitto.org:8081/mqtt",
        )
    }
}

/** MQTT 3.1.1'in Blanket'e yeten kadarı: bağlan, abone ol, QoS 0 yayın, nabız. */
object Mqtt {
    val NABIZ = byteArrayOf(0xC0.toByte(), 0)
    val VEDA = byteArrayOf(0xE0.toByte(), 0)

    private fun paket(ilk: Int, govde: ByteArray): ByteArray {
        val c = ByteArrayOutputStream(govde.size + 5); c.write(ilk)
        var n = govde.size
        do { var b = n and 127; n = n shr 7; if (n > 0) b = b or 128; c.write(b) } while (n > 0)
        c.write(govde); return c.toByteArray()
    }
    private fun metin(s: String) = s.toByteArray().let { byteArrayOf((it.size shr 8).toByte(), it.size.toByte()) + it }

    fun merhaba(kimlik: String) = paket(0x10, metin("MQTT") + byteArrayOf(4, 2, 0, 60) + metin(kimlik))
    fun abone(konu: String) = paket(0x82, byteArrayOf(0, 1) + metin(konu) + byteArrayOf(0))
    fun yayin(konu: String, veri: ByteArray) = paket(0x30, metin(konu) + veri)
    fun yayinIcerigi(govde: ByteArray): ByteArray? {
        if (govde.size < 2) return null
        val n = ((govde[0].toInt() and 255) shl 8) or (govde[1].toInt() and 255)
        return if (govde.size >= 2 + n) govde.copyOfRange(2 + n, govde.size) else null
    }

    /** Bir WebSocket çerçevesinde yarım ya da birden çok paket olabilir. */
    class Cozucu {
        private var birikim = ByteArray(0)
        fun temizle() { birikim = ByteArray(0) }
        fun ekle(veri: ByteArray, paket: (Int, ByteArray) -> Unit) {
            birikim += veri
            while (birikim.size >= 2) {
                var i = 1; var uzunluk = 0; var kay = 0
                while (true) {
                    if (i >= birikim.size) return
                    val b = birikim[i++].toInt(); uzunluk = uzunluk or ((b and 127) shl kay); kay += 7
                    if (b and 128 == 0) break
                    if (kay > 21) { temizle(); return }
                }
                if (birikim.size < i + uzunluk) return
                val tur = (birikim[0].toInt() and 0xF0) shr 4
                val govde = birikim.copyOfRange(i, i + uzunluk)
                birikim = birikim.copyOfRange(i + uzunluk, birikim.size)
                paket(tur, govde)
            }
        }
    }
}
