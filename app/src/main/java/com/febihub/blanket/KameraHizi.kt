package com.febihub.blanket

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.util.Log
import android.util.Range
import android.view.Surface
import org.webrtc.CameraVideoCapturer

/**
 * WebRTC, loş odada saniyede 7-10 kareye kadar yavaşlamaya izin veren hız aralığını seçer; film izlerken yüzler takılır.
 * Kamera açılınca isteği en az 15 karelik aralıkla yeniler. Yapamazsa WebRTC'nin ayarı olduğu gibi kalır.
 */
class KameraHizi(private val baglam: Context, private val hedef: () -> Int) : CameraVideoCapturer.CameraEventsHandler {
    @Volatile var yakala: CameraVideoCapturer? = null

    override fun onFirstFrameAvailable() {
        runCatching {
            val oturum = alan(Class.forName("org.webrtc.CameraCapturer"), "currentSession", yakala!!)!!
            val sinif = oturum.javaClass
            val cihaz = alan(sinif, "cameraDevice", oturum) as CameraDevice
            val cekim = alan(sinif, "captureSession", oturum) as CameraCaptureSession
            val yuzey = alan(sinif, "surface", oturum) as Surface
            val isleyici = alan(sinif, "cameraThreadHandler", oturum) as Handler
            isleyici.post {
                runCatching {
                    val araliklar = baglam.getSystemService(CameraManager::class.java).getCameraCharacteristics(cihaz.id)
                        .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty().map { it.lower to it.upper }
                    val secilen = sec(araliklar, hedef())
                    Log.i(Oda.ETIKET, "kamera hızı: $secilen, seçenekler: $araliklar")
                    if (secilen != null) cekim.setRepeatingRequest(cihaz.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                        addTarget(yuzey); set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(secilen.first, secilen.second))
                    }.build(), null, isleyici)
                }.onFailure { Log.w(Oda.ETIKET, "kamera hızı", it) }
            }
        }.onFailure { Log.w(Oda.ETIKET, "kamera hızı", it) }
    }

    private fun alan(sinif: Class<*>, ad: String, nesne: Any): Any? = sinif.getDeclaredField(ad).apply { isAccessible = true }.get(nesne)

    override fun onCameraError(h: String?) { Log.w(Oda.ETIKET, "kamera: $h") }
    override fun onCameraDisconnected() {}
    override fun onCameraFreezed(h: String?) { Log.w(Oda.ETIKET, "kamera dondu: $h") }
    override fun onCameraOpening(ad: String?) {}
    override fun onCameraClosed() {}

    companion object {
        /** En az 15 kare; tabanı en düşük olan yeğlenir ki loşta görüntü gereksiz kararmasın. */
        fun sec(araliklar: List<Pair<Int, Int>>, hedef: Int): Pair<Int, Int>? =
            araliklar.filter { it.first >= 15 && it.second in hedef..30 }.minWithOrNull(compareBy({ if (hedef <= 15) it.second else 0 }, { it.first }, { -it.second }))
    }
}
