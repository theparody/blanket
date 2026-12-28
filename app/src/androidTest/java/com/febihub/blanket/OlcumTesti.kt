package com.febihub.blanket

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.webrtc.CapturerObserver
import org.webrtc.JavaI420Buffer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoFrame
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class OlcumTesti {
    @get:Rule val izinler: GrantPermissionRule = GrantPermissionRule.grant(*buildList { add(Manifest.permission.CAMERA); add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }.toTypedArray())
    private class P(val u: CopyOnWriteArrayList<(String) -> Unit>) : Posta {
        override fun ac(alici: (String) -> Unit, durum: (Boolean) -> Unit) { u += alici; durum(true) }
        override fun gonder(metin: String) = u.forEach { it(metin) }
        override fun kapat() {}
    }
    private class S : VideoCapturer {
        private lateinit var g: CapturerObserver; @Volatile private var surer = false
        override fun initialize(h: SurfaceTextureHelper?, c: Context?, o: CapturerObserver) { g = o }
        override fun startCapture(w: Int, h: Int, f: Int) { surer = true; g.onCapturerStarted(true)
            Thread { while (surer) { val k = VideoFrame(JavaI420Buffer.allocate(640, 360), 0, System.nanoTime()); g.onFrameCaptured(k); k.release(); Thread.sleep(66) } }.start() }
        override fun stopCapture() { surer = false; g.onCapturerStopped() }
        override fun changeCaptureFormat(w: Int, h: Int, f: Int) {}
        override fun dispose() {}
        override fun isScreencast() = false
    }
    private fun bekle(k: () -> Boolean) { repeat(300) { if (k()) return; Thread.sleep(200) }; error("süre doldu") }

    @Test fun olcum() {
        val arac = InstrumentationRegistry.getInstrumentation(); val c = arac.targetContext; val cihaz = UiDevice.getInstance(arac)
        cihaz.executeShellCommand("appops set ${c.packageName} SYSTEM_ALERT_WINDOW allow")
        val u = CopyOnWriteArrayList<(String) -> Unit>()
        val a = Oda(c, "TESTTEST", "A", true, P(u)); val b = Oda(c, "TESTTEST", "B", false, P(u))
        a.basla(); b.basla(); a.kamera(true); Suren.oda.value = a
        c.startActivity(Intent(c, AnaEkran::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(3000); OdaHizmeti.basla(c)
        bekle { b.durum.value.kisiler.any { it.bagli && it.kamera } }
        a.isle { a.yakala(S()) }; bekle { b.durum.value.paylasan != null }
        val kam = AtomicInteger(); val film = AtomicInteger(); val boy = AtomicReference("")
        b.durum.value.kisiler.first().let { k -> k.kameraIzi!!.addSink { f -> kam.incrementAndGet(); boy.set("${f.buffer.width}x${f.buffer.height}") }; k.ekranIzi!!.addSink { film.incrementAndGet() } }
        Thread.sleep(2000); cihaz.pressHome(); Thread.sleep(12000)
        kam.set(0); film.set(0); val c0 = Process.getElapsedCpuTime(); val t0 = System.nanoTime(); Thread.sleep(25000)
        val sn = (System.nanoTime() - t0) / 1e9
        Log.i("OLCUM", "islemci=%.0f%% kamera=%.1f/sn %s film=%.1f/sn".format((Process.getElapsedCpuTime() - c0) / sn / 10, kam.get() / sn, boy.get(), film.get() / sn))
        Suren.oda.value = null; b.kapat(); Thread.sleep(2000)
    }
}
