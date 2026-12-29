package com.febihub.blanket

import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class CekirdekTesti {
    @Test fun kodlar() {
        val kodlar = List(500) { Kod.uret() }
        assertEquals(500, kodlar.toSet().size)
        assertTrue(kodlar.all { it.length == 8 && Kod.temizle(it) == it })
        assertEquals("ABCDEFGH", Kod.temizle("abcd-efgh"))
        assertEquals("ABCD-EFGH", Kod.goster("ABCDEFGH"))
        assertEquals("K7M2Q9XZ", Kod.bul("Blanket'te film odama gel.\nDavet kodu: K7M2-Q9XZ\n\nUygulama: https://github.com/theparody/blanket/releases/latest"))
        assertEquals("K7M2Q9XZ", Kod.bul(" k7m2q9xz "))
        assertEquals("K7M2Q9XZ", Kod.bul("Blanket'te film odama gel:\nhttps://febihub.com.tr/davet/?oda=K7M2-Q9XZ\n\nDavet kodu: K7M2-Q9XZ"))
        assertEquals("K7M2Q9XZ", Kod.bul("https://theparody.github.io/blanket/#K7M2-Q9XZ"))
        assertNull(Kod.bul("yarın akşam film var"))
    }

    @Test fun kilit() {
        val a = Kilit("ABCDEFGH"); val b = Kilit("ABCDEFGH"); val c = Kilit("ABCDEFGJ")
        assertEquals(a.konu, b.konu); assertNotEquals(a.konu, c.konu)
        val s = a.kapat("merhaba ığüşöç")
        assertEquals("merhaba ığüşöç", b.ac(s)); assertNull(c.ac(s)); assertNull(b.ac("bozuk".toByteArray()))
        assertTrue(!String(s).contains("merhaba") && !a.konu.contains("ABCD"))
    }

    @Test fun paketlerParcaliGelebilir() {
        val veri = ByteArray(40_000) { it.toByte() }
        val hepsi = Mqtt.yayin("k", veri) + Mqtt.NABIZ + Mqtt.yayin("k", byteArrayOf(7))
        val gelen = mutableListOf<Pair<Int, ByteArray>>(); val c = Mqtt.Cozucu()
        hepsi.toList().chunked(777).forEach { c.ekle(it.toByteArray()) { t, g -> gelen += t to g } }
        assertEquals(listOf(3, 12, 3), gelen.map { it.first })
        assertArrayEquals(veri, Mqtt.yayinIcerigi(gelen[0].second)); assertArrayEquals(byteArrayOf(7), Mqtt.yayinIcerigi(gelen[2].second))
    }

    /** İki sunuculu bir dünyada biri kapalıyken de mesajın ulaştığını dener. */
    @Test fun postaBirSunucuKapaliykenDeCalisir() {
        val soketler = CopyOnWriteArrayList<WebSocket>()
        val sunucu = MockWebServer()
        repeat(2) {
            sunucu.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                val c = Mqtt.Cozucu()
                override fun onMessage(webSocket: WebSocket, bytes: ByteString) = c.ekle(bytes.toByteArray()) { t, g ->
                    when (t) {
                        1 -> webSocket.send(byteArrayOf(0x20, 2, 0, 0).toByteString())
                        8 -> { soketler += webSocket; webSocket.send(byteArrayOf(0x90.toByte(), 3, 0, 1, 0).toByteString()) }
                        3 -> { val n = g[1].toInt(); soketler.forEach { it.send(Mqtt.yayin(String(g, 2, n), g.copyOfRange(2 + n, g.size)).toByteString()) } }
                    }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {}
            }))
        }
        sunucu.start()
        val adresler = listOf(sunucu.url("/mqtt").toString(), "http://127.0.0.1:9/mqtt")
        val hazir = CountDownLatch(2); val geldi = CountDownLatch(1)
        val a = MqttPosta(Kilit("ABCDEFGH"), adresler); val b = MqttPosta(Kilit("ABCDEFGH"), adresler)
        a.ac({}) { if (it) hazir.countDown() }
        b.ac({ if (it == "selam") geldi.countDown() }) { if (it) hazir.countDown() }
        assertTrue(hazir.await(10, TimeUnit.SECONDS)); a.gonder("selam")
        assertTrue(geldi.await(10, TimeUnit.SECONDS)); a.kapat(); b.kapat()
        runCatching { sunucu.shutdown() } // açık WebSocket yüzünden kapanış uzayabilir
    }

    @Test fun halkaGecikmeyiSinirlar() {
        val h = FilmSesi.Halka(24_000); val on = ShortArray(480) { 5 }
        assertNull(h.oku(480))
        repeat(100) { h.yaz(on, 480) } // bir saniye birikti
        var n = 0; while (h.oku(480) != null) n++
        assertTrue("en çok 160 ms: $n", n in 3..16)
    }

    @Test fun mikrofonKapaliyken_kendiSesiGitmez() {
        val f = FilmSesi(); val t = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        repeat(4) { t.putShort(it * 2, 100) }
        f.karistir(t, 1, 8); assertEquals(100, t.getShort(2).toInt())
        f.mikrofonAcik = false; f.karistir(t, 1, 8); assertEquals(0, t.getShort(2).toInt())
    }

    @Test fun filmSesiKisilir() {
        assertEquals(0f, FilmSesi.kazanc(0f)); assertEquals(0.25f, FilmSesi.kazanc(0.5f)); assertEquals(1f, FilmSesi.kazanc(1f))
        val f = FilmSesi(); val t = ByteBuffer.allocateDirect(960).order(ByteOrder.nativeOrder())
        f.denemeIcin(ShortArray(4800) { 8000 })
        f.karistir(t, 1, 960); assertEquals(2000, t.getShort(700).toInt()) // başlangıçta dörtte bir güç
        f.seviye = 0f; f.karistir(t.apply { clear(); repeat(480) { putShort(it * 2, 0) } }, 1, 960)
        repeat(480) { t.putShort(it * 2, 0) }; f.karistir(t, 1, 960); assertEquals(0, t.getShort(700).toInt())
        f.seviye = 1f; f.karistir(t, 1, 960); repeat(480) { t.putShort(it * 2, 100) }
        f.karistir(t, 1, 960); assertEquals(8100, t.getShort(700).toInt()) // konuşma aynı kalır
    }

    @Test fun konusmaSezilir() {
        val k = Konusma()
        repeat(300) { assertTrue(!k.ver(0.004f, 0f)) } // sessiz oda
        repeat(5) { k.ver(0.2f, 0f) }; repeat(20) { k.ver(0.003f, 0f) }; assertTrue("tek tıkırtı konuşma değil", !k.konusuyor)
        repeat(20) { k.ver(0.08f, 0f) }; assertTrue(k.konusuyor)
        repeat(40) { k.ver(0.003f, 0f) }; assertTrue("kelime arasında sürer", k.konusuyor)
        repeat(100) { k.ver(0.003f, 0f) }; assertTrue(!k.konusuyor)
        repeat(100) { k.ver(0.03f, 0.25f) }; assertTrue("hoparlörden dönen film konuşma sayılmaz", !k.konusuyor)
    }

    @Test fun konusulunca_filmIner() {
        val f = FilmSesi(); f.seviye = 1f; f.kaynak = { ShortArray(it) { 10_000 } }
        val t = ByteBuffer.allocateDirect(960).order(ByteOrder.nativeOrder())
        fun son(): Int { repeat(480) { t.putShort(it * 2, 0) }; f.karistir(t, 1, 960); return t.getShort(900).toInt() }
        repeat(5) { son() }; assertEquals(10_000, son())
        f.kis = true; repeat(60) { son() }; assertTrue("${son()}", son() in 2_900..3_200)
        f.kis = false; repeat(300) { son() }; assertTrue(son() > 9_800)
    }

    @Test fun videoSesiZamanindaVerilir() {
        var an = 0L; val z = ZamanliSes { an }
        // 44100 Hz stereo, 2 saniye önden çözülmüş ses: her örneğin değeri zamanını söyler (ms).
        for (p in 0 until 200) z.yaz(5_000_000L + p * 10_000L, ShortArray(882) { i -> (p * 10 + i / 2 / 44.1).toInt().toShort() }, 2, 44_100)
        assertNull(z.oku(480)); z.oynuyor = true; z.saat(5_000_000L)
        repeat(100) { i -> val s = z.oku(480)!!; assertTrue("$i: ${s[0]}", kotlin.math.abs(s[0] - i * 10) <= 41); an += 10_000_000L; if (i % 10 == 0) z.saat(5_000_000L + an / 1000) }
        an += 500_000_000L; z.saat(5_000_000L + an / 1000) // takılınca birikeni atıp yetişir
        assertTrue(kotlin.math.abs(z.oku(480)!![0] - 1500) <= 41)
        z.oynuyor = false; assertNull(z.oku(480)); z.temizle(); z.oynuyor = true; assertNull(z.oku(480))
    }

    @Test fun kameraHiziLostaDusmez() {
        val s = listOf(7 to 24, 10 to 30, 15 to 15, 15 to 30, 24 to 24, 30 to 30, 60 to 60)
        assertEquals(15 to 30, KameraHizi.sec(s, 24)); assertEquals(15 to 15, KameraHizi.sec(s, 15))
        assertEquals(24 to 24, KameraHizi.sec(listOf(7 to 30, 24 to 24, 30 to 30), 24)); assertNull(KameraHizi.sec(listOf(5 to 30), 24))
    }

    @Test fun olcekVeSdp() {
        assertEquals(1280 to 576, EkranYakala.olcekle(2400, 1080)); assertEquals(576 to 1280, EkranYakala.olcekle(1080, 2400))
        val s = "a=rtpmap:111 opus/48000/2\r\na=fmtp:111 minptime=10;useinbandfec=1\r\na=rtpmap:63 red/48000/2\r\n"
        assertTrue(Bag.muzik(s).contains("useinbandfec=1;maxaveragebitrate=96000;usedtx=0\r\n"))
    }
}
