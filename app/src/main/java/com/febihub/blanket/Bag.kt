package com.febihub.blanket

import android.util.Log
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.RtpParameters
import org.webrtc.RtpTransceiver
import org.webrtc.RtpTransceiver.RtpTransceiverDirection.SEND_RECV
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import java.nio.ByteBuffer

/**
 * Odadaki bir kişiyle kurulan doğrudan bağlantı. Kimliği küçük olan taraf arar.
 * Ses, kamera ve ekran için üç kanal baştan açılır; sonradan yeniden pazarlık gerekmez.
 */
internal class Bag(private val oda: Oda, val id: String, val ad: String) {
    val arayan = oda.ben < id
    var bagli = false; private set
    var mikrofon = true; var kamera = false; var paylasiyor = false; var filmSeviyesi: Float? = null; var konusuyor = false; var tasarruf = false
    var yuzYeri: Yer? = null; var dugmeYeri: Yer? = null
    var sonGorulme = System.nanoTime(); var sonArama = System.nanoTime()
    private val dogum = System.nanoTime()

    private var oturum = 0
    private var pc: PeerConnection? = null
    private var kanal: DataChannel? = null
    private var yollar = emptyList<RtpTransceiver>()
    private var karsiHazir = false
    private val sonAyar = HashMap<Int, List<Any>>()
    private val bekleyen = HashMap<Int, MutableList<IceCandidate>>()

    fun gecen(an: Long) = (System.nanoTime() - an) / 1_000_000_000L

    fun kisi() = Kisi(
        id, ad, bagli, !bagli && gecen(dogum) > 30, mikrofon, kamera, paylasiyor, filmSeviyesi, yuzYeri, dugmeYeri,
        yollar.getOrNull(1)?.receiver?.track() as? VideoTrack, yollar.getOrNull(2)?.receiver?.track() as? VideoTrack,
    )

    /** Yeni bir bağlantı kurup teklif gönderir; kopan bağlantı da böyle tazelenir. */
    fun ara() {
        sonArama = System.nanoTime()
        // Saat tabanlı sayı: iki taraf birbirini unutup yeniden tanısa bile yeni oturum hep daha büyüktür.
        val p = ac(maxOf(oturum + 1, (System.currentTimeMillis() / 1000).toInt()))
        yollar = listOf(oda.sesIzi, oda.kameraIzi, oda.ekranIzi).mapIndexed { i, iz ->
            p.addTransceiver(iz, RtpTransceiver.RtpTransceiverInit(SEND_RECV, listOf(AKISLAR[i])))
        }
        val s = oturum
        p.createOffer(Sdp(s, "teklif") { sdp ->
            p.setLocalDescription(Sdp(s, "yerel") { oda.yolla("teklif", id) { put("s", s); put("sdp", muzik(sdp!!.description)) } }, sdp)
        }, MediaConstraints())
        oda.yayimla()
    }

    fun teklifGeldi(s: Int, sdp: String) {
        if (arayan || s <= oturum) return
        sonArama = System.nanoTime()
        val p = ac(s)
        p.setRemoteDescription(Sdp(s, "uzak teklif") {
            yollar = p.transceivers.toList()
            listOf<MediaStreamTrack>(oda.sesIzi, oda.kameraIzi, oda.ekranIzi).forEachIndexed { i, iz ->
                yollar[i].direction = SEND_RECV
                yollar[i].sender.setTrack(iz, false); yollar[i].sender.streams = listOf(AKISLAR[i])
            }
            karsiAcildi()
            p.createAnswer(Sdp(s, "cevap") { c ->
                p.setLocalDescription(Sdp(s, "yerel") { oda.yolla("cevap", id) { put("s", s); put("sdp", muzik(c!!.description)) }; oda.yayimla() }, c)
            }, MediaConstraints())
        }, SessionDescription(SessionDescription.Type.OFFER, sdp))
    }

    fun cevapGeldi(s: Int, sdp: String) {
        val p = pc ?: return
        if (!arayan || s != oturum || karsiHazir) return
        p.setRemoteDescription(Sdp(s, "uzak cevap") { karsiAcildi() }, SessionDescription(SessionDescription.Type.ANSWER, sdp))
    }

    fun adayGeldi(s: Int, mid: String, i: Int, aday: String) {
        val c = IceCandidate(mid, i, aday)
        if (s == oturum && karsiHazir) pc?.addIceCandidate(c)
        else if (s >= oturum) bekleyen.getOrPut(s) { mutableListOf() }.let { if (it.size < 100) it += c }
    }

    private fun karsiAcildi() {
        karsiHazir = true
        bekleyen.remove(oturum)?.forEach { pc?.addIceCandidate(it) }
        bekleyen.keys.removeAll { it < oturum }
    }

    private fun ac(s: Int): PeerConnection {
        kapat(); oturum = s
        val ayar = PeerConnection.RTCConfiguration(buzSunuculari()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val p = checkNotNull(oda.fabrika.createPeerConnection(ayar, Gozcu(s)))
        pc = p
        p.setBitrate(150_000, 1_200_000, null)
        kanal = p.createDataChannel("soz", DataChannel.Init().apply { negotiated = true; id = 0 }).also { k ->
            k.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(n: Long) {}
                override fun onStateChange() = gecerliyse(s) { if (k.state() == DataChannel.State.OPEN) oda.baglandi(this@Bag) }
                override fun onMessage(b: DataChannel.Buffer) {
                    val m = ByteArray(b.data.remaining()).also(b.data::get).decodeToString()
                    gecerliyse(s) { oda.soz(this@Bag, m) }
                }
            })
        }
        return p
    }

    private fun buzSunuculari(): List<PeerConnection.IceServer> = buildList {
        add(PeerConnection.IceServer.builder(listOf("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302")).createIceServer())
        val (adres, kullanici, parola) = oda.turnBilgisi()
        if (adres.isNotBlank()) add(
            PeerConnection.IceServer.builder(adres.split(',').map(String::trim).filter(String::isNotEmpty))
                .setUsername(kullanici).setPassword(parola).createIceServer()
        )
    }

    /** Geri çağrılar WebRTC'nin iş parçacığından gelir; eskimiş oturumunkiler atılır. */
    private fun gecerliyse(s: Int, is0: () -> Unit) = oda.isle { if (pc != null && s == oturum) is0() }

    fun konus(metin: String) {
        kanal?.takeIf { it.state() == DataChannel.State.OPEN }?.send(DataChannel.Buffer(ByteBuffer.wrap(metin.toByteArray()), false))
    }

    /**
     * Film varken bant genişliği filmin; kameralar küçük göründüğü için az yer kaplar.
     * Pil tasarrufunda (benim ya da karşımdakinin) film ona daha küçük gider: burada kodlaması, orada çözmesi hafifler.
     * Film her izleyici için ayrı kodlanır: üç izleyiciden sonra ve telefon ısınınca biraz küçülür ki takılmasın.
     */
    fun ayarla(kisiSayisi: Int, paylasim: Boolean, sicak: Boolean, pil: Boolean) {
        if (yollar.size < 3) return
        val n = kisiSayisi.coerceAtLeast(1); val ben = oda.durum.value.paylasiyorum
        fun uygula(i: Int, ac: Boolean, enCok: Int, bol: Double, kare: Int, enAz: Int? = null) {
            val yeni = listOf(ac, enCok, bol, kare)
            if (sonAyar[i] == yeni) return // aynı ayarı yeniden yazmak kodlayıcıyı boşuna yorar
            sonAyar[i] = yeni
            val g = yollar[i].sender; val p = g.parameters
            val e = p.encodings.firstOrNull() ?: return
            e.active = ac; e.maxBitrateBps = enCok; e.scaleResolutionDownBy = bol; e.maxFramerate = kare; e.minBitrateBps = enAz
            // Telefon zorlanınca yüzler takılmasın, gerekirse bulanıklaşsın; filmde ikisi dengelenir.
            p.degradationPreference = if (i == 1) RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE else RtpParameters.DegradationPreference.BALANCED
            g.parameters = p
        }
        val hafif = pil || tasarruf
        uygula(1, true, if (paylasim) (if (hafif) 180_000 else 320_000) else (1_800_000 / n).coerceIn(350_000, if (hafif) 450_000 else 900_000), 1.0, if (hafif) 15 else 30, enAz = 100_000)
        uygula(2, ben, (7_000_000 / n).coerceIn(1_000_000, if (hafif) 1_500_000 else 3_500_000).coerceAtLeast(if (hafif) 0 else 1_300_000), if (hafif || sicak) 1.5 else if (n >= 3) 1.25 else 1.0, if (hafif || sicak) 24 else 30)
    }

    /** Göndericinin şu anki gerçek film küçültmesi; testler bunu okur. */
    internal fun filmKucultme() = yollar.getOrNull(2)?.sender?.parameters?.encodings?.firstOrNull()?.scaleResolutionDownBy

    fun kapat() {
        bagli = false; karsiHazir = false; yollar = emptyList(); sonAyar.clear()
        if (pc != null) oda.yayimla() // arayüz görüntüyü bırakmadan iz yok edilmesin
        kanal?.let { it.unregisterObserver(); it.dispose() }; kanal = null
        pc?.dispose(); pc = null
    }

    private inner class Sdp(val s: Int, val ne: String, val oldu: (SessionDescription?) -> Unit) : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) = gecerliyse(s) { oldu(d) }
        override fun onSetSuccess() = gecerliyse(s) { oldu(null) }
        override fun onCreateFailure(h: String?) { Log.e(Oda.ETIKET, "$ne: $h") }
        override fun onSetFailure(h: String?) { Log.e(Oda.ETIKET, "$ne: $h") }
    }

    private inner class Gozcu(val s: Int) : PeerConnection.Observer {
        override fun onIceCandidate(c: IceCandidate) = gecerliyse(s) {
            oda.yolla("aday", id) { put("s", s); put("mid", c.sdpMid); put("i", c.sdpMLineIndex); put("c", c.sdp) }
        }
        override fun onConnectionChange(d: PeerConnection.PeerConnectionState) = gecerliyse(s) {
            Log.i(Oda.ETIKET, "$id $d")
            when (d) {
                PeerConnection.PeerConnectionState.CONNECTED -> { bagli = true; oda.baglandi(this@Bag) }
                // Kısa kopmalarda WebRTC kendisi toparlar; toparlayamazsa nöbet yeniden arar.
                PeerConnection.PeerConnectionState.DISCONNECTED -> { bagli = false; sonArama = System.nanoTime(); sonGorulme = sonArama; oda.yayimla() }
                PeerConnection.PeerConnectionState.FAILED -> { bagli = false; sonGorulme = System.nanoTime(); if (arayan) ara() else { sonArama = System.nanoTime(); oda.yolla("ara", id); oda.yayimla() } }
                else -> {}
            }
        }
        override fun onSignalingChange(d: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(d: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(d: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
        override fun onAddStream(m: MediaStream?) {}
        override fun onRemoveStream(m: MediaStream?) {}
        override fun onDataChannel(k: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
    }

    companion object {
        /** Ses ile ekran aynı akışta: alıcı film sesini görüntüyle eşler. */
        private val AKISLAR = listOf("film", "yuz", "film")

        /** Opus'u konuşma kalitesinden müzik kalitesine çıkarır. */
        fun muzik(sdp: String): String {
            val no = Regex("a=rtpmap:(\\d+) opus/48000").find(sdp)?.groupValues?.get(1) ?: return sdp
            return sdp.replace(Regex("(a=fmtp:$no [^\\r\\n]*)"), "$1;maxaveragebitrate=96000;usedtx=0")
        }
    }
}
