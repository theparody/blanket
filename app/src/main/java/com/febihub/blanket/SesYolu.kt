package com.febihub.blanket

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Kulaklık yoksa hoparlör ve yankı engelleme; kulaklık varsa normal medya yolu,
 * çünkü arama kipi Bluetooth'ta film sesini telefon kalitesine düşürür.
 */
class SesYolu(baglam: Context) {
    private val ses = baglam.getSystemService(AudioManager::class.java)
    private val eskiKip = ses.mode
    private val dinle = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>) = sec()
        override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>) = sec()
    }

    fun basla() { ses.registerAudioDeviceCallback(dinle, null); sec() }

    private fun sec() {
        val cikislar = ses.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val kulaklik = cikislar.any { it.type in KULAKLIKLAR }
        runCatching {
            if (kulaklik) { hoparlor(false, cikislar); ses.mode = AudioManager.MODE_NORMAL }
            else { ses.mode = AudioManager.MODE_IN_COMMUNICATION; hoparlor(true, cikislar) }
        }
    }

    @Suppress("DEPRECATION")
    private fun hoparlor(ac: Boolean, cikislar: Array<AudioDeviceInfo>) {
        if (Build.VERSION.SDK_INT >= 31) {
            if (ac) ses.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let(ses::setCommunicationDevice)
            else ses.clearCommunicationDevice()
        } else ses.isSpeakerphoneOn = ac
    }

    fun dur() {
        ses.unregisterAudioDeviceCallback(dinle)
        runCatching { hoparlor(false, emptyArray()); ses.mode = eskiKip }
    }

    companion object {
        private val KULAKLIKLAR = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* TYPE_BLE_HEADSET */,
        )
    }
}
