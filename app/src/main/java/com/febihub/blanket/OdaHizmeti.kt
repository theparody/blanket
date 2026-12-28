package com.febihub.blanket

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Süren oda; ekran ve hizmet aynı süreçte olduğundan buradan paylaşılır. */
object Suren {
    val oda = MutableStateFlow<Oda?>(null)
    val ekranOnde = MutableStateFlow(false)
}

/** Film uygulamasına geçince de görüşmeyi ve paylaşımı yaşatan ön plan hizmeti. */
class OdaHizmeti : Service() {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var yuzen: YuzenPencere? = null
    private var sesYolu: SesYolu? = null
    private var izlenen: Oda? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val oda = Suren.oda.value
        if (oda == null || intent?.action == AYRIL) { one(false); ayril(); return START_NOT_STICKY }
        val izin = intent?.takeIf { it.action == EKRAN }?.let { IntentCompat.getParcelableExtra(it, VERI, Intent::class.java) }
        one(izin != null || oda.durum.value.ekraniPaylasiyorum)
        izle(oda)
        if (izin != null) runCatching {
            val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, izin)
            oda.ekranBasla(checkNotNull(p), izinVar(RECORD_AUDIO))
        }.onFailure { Log.e(Oda.ETIKET, "ekran izni", it) }
        return START_NOT_STICKY
    }

    private fun izinVar(ad: String) = ContextCompat.checkSelfPermission(this, ad) == PERMISSION_GRANTED

    private fun one(ekran: Boolean) {
        var tur = 0
        if (Build.VERSION.SDK_INT >= 29) {
            tur = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if (ekran) tur = tur or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (Build.VERSION.SDK_INT >= 30) {
                if (izinVar(CAMERA)) tur = tur or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                if (izinVar(RECORD_AUDIO)) tur = tur or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
        }
        runCatching { ServiceCompat.startForeground(this, 1, bildirim(ekran), tur) }.onFailure { Log.e(Oda.ETIKET, "ön plan", it) }
    }

    private fun bildirim(ekran: Boolean): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("oda", "Film odası", NotificationManager.IMPORTANCE_LOW))
        val ac = PendingIntent.getActivity(this, 0, Intent(this, AnaEkran::class.java), PendingIntent.FLAG_IMMUTABLE)
        val ayril = PendingIntent.getService(this, 1, Intent(this, OdaHizmeti::class.java).setAction(AYRIL), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "oda").setSmallIcon(R.drawable.simge_tek).setOngoing(true).setContentIntent(ac)
            .setContentTitle(if (ekran) "Ekranın paylaşılıyor" else "Film odasındasın").setContentText("Dönmek için dokun")
            .addAction(Notification.Action.Builder(null, "Ayrıl", ayril).build()).build()
    }

    private fun izle(oda: Oda) {
        if (izlenen === oda) return
        izlenen = oda
        sesYolu?.dur(); sesYolu = SesYolu(this).also { it.basla() }
        kapsam.launch { Suren.oda.collect { if (it !== oda) ayril() } }
        kapsam.launch { oda.durum.map { it.ekraniPaylasiyorum }.distinctUntilChanged().drop(1).collect { if (izlenen === oda) one(it) } }
        kapsam.launch {
            combine(oda.durum.map { it.ekraniPaylasiyorum }, Suren.ekranOnde) { p, onde -> p && !onde }.distinctUntilChanged().collect { goster ->
                yuzen?.kapat(); yuzen = null
                if (goster && Settings.canDrawOverlays(this@OdaHizmeti)) yuzen = YuzenPencere(this@OdaHizmeti, oda).also { it.ac() }
            }
        }
    }

    private fun ayril() {
        yuzen?.kapat(); yuzen = null
        sesYolu?.dur(); sesYolu = null
        izlenen?.kapat(); izlenen = null
        Suren.oda.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) = ayril()
    override fun onDestroy() { ayril(); kapsam.cancel(); super.onDestroy() }

    companion object {
        private const val AYRIL = "ayril"; private const val EKRAN = "ekran"; private const val VERI = "veri"
        fun basla(c: Context) = ContextCompat.startForegroundService(c, Intent(c, OdaHizmeti::class.java))
        fun ekran(c: Context, veri: Intent) = ContextCompat.startForegroundService(c, Intent(c, OdaHizmeti::class.java).setAction(EKRAN).putExtra(VERI, veri))
    }
}
