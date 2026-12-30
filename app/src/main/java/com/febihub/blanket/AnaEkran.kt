package com.febihub.blanket

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.res.Configuration
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class AnaEkran : ComponentActivity(), Eylemler {
    private val kayit by lazy { getSharedPreferences("blanket", MODE_PRIVATE) }
    private var bekliyor by mutableStateOf(false)
    private var bilgi by mutableStateOf<String?>(null)
    private var yuzenIzin by mutableStateOf(false)
    private var girilecek: Triple<String, String, Boolean>? = null

    private val izinler = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { gir() }
    private val kameraIzni = registerForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        if (verildi) { OdaHizmeti.basla(this); Suren.oda.value?.kamera(true) } else ayarlaraGotur("Kamera izni kapalı")
    }
    private val ekranIzni = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { s ->
        val veri = s.data
        if (s.resultCode == RESULT_OK && veri != null && Suren.oda.value != null) OdaHizmeti.ekran(this, veri)
    }

    private val videoSecici = registerForActivityResult(ActivityResultContracts.OpenDocument()) { adres ->
        if (adres != null) lifecycleScope.launch {
            val ad = withContext(Dispatchers.IO) {
                runCatching { contentResolver.query(adres, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
            }
            Suren.oda.value?.videoBasla(adres, ad?.substringBeforeLast('.') ?: "Video")
        }
    }
    private var sessizGir = false
    private var davetKodu by mutableStateOf<String?>(null)

    /**
     * Davet linkine dokunan doğrudan odaya girer. Link herkesten gelebileceği için kamera ve mikrofon kapalı başlar.
     * Uygulamayı ilk kez açanın adı bilinmediğinden ona kod dolu olarak giriş ekranı gösterilir.
     */
    private fun davetOku(i: Intent?) {
        val kod = i?.data?.let(::davetKoduBul) ?: return
        setIntent(Intent(this, AnaEkran::class.java))
        val suren = Suren.oda.value; val ad = kayit.getString("ad", "").orEmpty()
        when {
            suren != null -> if (suren.durum.value.kod != kod) Toast.makeText(this, "Yeni odaya girmek için önce bu odadan ayrıl.", Toast.LENGTH_LONG).show()
            ad.isBlank() -> davetKodu = kod
            else -> iste(kod, ad, false, davetle = true)
        }
    }

    /** blanket://oda/KOD, https://.../blanket/#KOD ya da ?oda=KOD */
    private fun davetKoduBul(u: Uri): String? =
        (if (u.scheme == "blanket") u.lastPathSegment else u.fragment ?: runCatching { u.getQueryParameter("oda") }.getOrNull())?.let(Kod::bul)

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); davetOku(intent) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        davetOku(intent)
        setContent {
            Tema {
                val oda by Suren.oda.collectAsStateWithLifecycle()
                val o = oda
                if (o == null) {
                    LaunchedEffect(Unit) { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; cubuklar(true) }
                    Giris(kayit.getString("ad", "").orEmpty(), bekliyor, bilgi, davetKodu, { davetKodu = null }, { iste(Kod.uret(), it, true) }, { ad, kod -> iste(kod, ad, false) })
                } else {
                    val d by o.durum.collectAsStateWithLifecycle()
                    val yatay = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val film = d.film != null
                    LaunchedEffect(d.video != null) { volumeControlStream = if (d.video != null) AudioManager.STREAM_MUSIC else AudioManager.STREAM_VOICE_CALL }
                    LaunchedEffect(o) { o.uyarilar.collect { Toast.makeText(this@AnaEkran, it, Toast.LENGTH_LONG).show() } }
                    LaunchedEffect(yatay && film) { cubuklar(!(yatay && film)) }
                    LaunchedEffect(film) { if (!film) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
                    LaunchedEffect(d.dolu) { if (d.dolu) { bilgi = "Bu oda dolu. Bir odada en çok ${Oda.EN_COK} kişi olabilir."; ayril() } }
                    BackHandler { if (yatay && film) tamEkran(false) else moveTaskToBack(true) }
                    CompositionLocalProvider(LocalEgl provides o.egl.eglBaseContext) { OdaEkrani(d, this, yuzenIzin, tepkiler = o.tepkiler) }
                }
            }
        }
        lifecycleScope.launch {
            Suren.oda.collect {
                val f = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (it != null) { window.addFlags(f); volumeControlStream = AudioManager.STREAM_VOICE_CALL }
                else { window.clearFlags(f); volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE }
            }
        }
    }

    override fun onStart() { super.onStart(); yuzenIzin = Settings.canDrawOverlays(this); Suren.ekranOnde.value = true }
    override fun onResume() { super.onResume(); yuzenIzin = Settings.canDrawOverlays(this) }
    override fun onStop() { super.onStop(); Suren.ekranOnde.value = false }

    private fun cubuklar(goster: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (goster) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun iste(kod: String, ad: String, kurucu: Boolean, davetle: Boolean = false) {
        if (bekliyor) return
        bekliyor = true; bilgi = null; sessizGir = davetle
        kayit.edit { putString("ad", ad.trim()) }
        girilecek = Triple(kod, ad.trim().ifBlank { "Misafir" }, kurucu)
        val gerekli = buildList { add(Manifest.permission.CAMERA); add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
        if (gerekli.all(::izinVar)) gir() else izinler.launch(gerekli.toTypedArray())
    }

    private fun izinVar(ad: String) = ContextCompat.checkSelfPermission(this, ad) == PERMISSION_GRANTED

    private fun gir() {
        val (kod, ad, kurucu) = girilecek ?: run { bekliyor = false; return }
        girilecek = null
        lifecycleScope.launch {
            val oda = withContext(Dispatchers.Default) { Oda(applicationContext, kod, ad, kurucu, MqttPosta(Kilit(kod))) }
            oda.basla()
            if (sessizGir) { oda.mikrofon(false); Toast.makeText(this@AnaEkran, "Odadasın. Kameran ve mikrofonun kapalı, hazır olunca aç.", Toast.LENGTH_LONG).show() }
            else if (izinVar(Manifest.permission.CAMERA)) oda.kamera(true)
            Suren.oda.value = oda
            OdaHizmeti.basla(this@AnaEkran)
            bekliyor = false; davetKodu = null
            withContext(Dispatchers.IO) { davetAdresiniOku() }
        }
    }

    /**
     * Davet linkinin başını yayındaki küçük dosyadan okur; sayfa başka siteye taşınırsa uygulama güncellenmeden yeni adres kullanılır.
     * Hiç okunamadıysa mesaja link konmaz, yalnız kod gider.
     */
    private fun davetAdresiniOku() {
        runCatching {
            (URL(DAVET_AYARI).openConnection() as HttpURLConnection).run {
                connectTimeout = 8000; readTimeout = 8000
                try { if (responseCode == 200) inputStream.bufferedReader().use { it.readLine() }?.trim() else null } finally { disconnect() }
            }
        }.getOrNull()?.takeIf { it.startsWith("https://") && it.length < 200 }?.let { kayit.edit { putString("davet", it) } }
    }

    // --- Eylemler

    override fun mikrofon(ac: Boolean) {
        if (ac && !izinVar(Manifest.permission.RECORD_AUDIO)) ayarlaraGotur("Mikrofon izni kapalı") else Suren.oda.value?.mikrofon(ac)
    }
    override fun kamera(ac: Boolean) { if (ac && !izinVar(Manifest.permission.CAMERA)) kameraIzni.launch(Manifest.permission.CAMERA) else Suren.oda.value?.kamera(ac) }
    override fun cevir() { Suren.oda.value?.kamerayiCevir() }
    override fun paylas() { ekranIzni.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
    override fun paylasmayiBirak() { Suren.oda.value?.ekraniBirak() }
    override fun yuzenIzni() { runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } }
    override fun mesaj(metin: String) { Suren.oda.value?.mesaj(metin) }
    override fun filmSesi(seviye: Float) { Suren.oda.value?.filmSesi(seviye) }
    override fun davet() {
        val kod = Kod.goster(Suren.oda.value?.durum?.value?.kod ?: return)
        val adres = kayit.getString("davet", null)
        val metin = if (adres != null) "Blanket'te film odama gel:\n$adres$kod\n\nDavet kodu: $kod"
        else "Blanket'te film odama gel.\nDavet kodu: $kod\n\nUygulama: https://github.com/theparody/blanket/releases/latest"
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, metin), "Davet gönder"))
    }
    override fun kopyala() {
        val kod = Kod.goster(Suren.oda.value?.durum?.value?.kod ?: return)
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData(ClipDescription("Davet kodu", arrayOf("text/plain")), ClipData.Item(kod)))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Kod kopyalandı", Toast.LENGTH_SHORT).show()
    }
    override fun tamEkran(ac: Boolean) { requestedOrientation = if (ac) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT }
    override fun ayril() { Suren.oda.value = null }
    override fun videoSec() { runCatching { videoSecici.launch(arrayOf("video/*", "application/x-matroska", "application/octet-stream")) } }
    override fun pilTasarrufu(ac: Boolean) { Suren.oda.value?.pilTasarrufu(ac) }
    override fun videoOynatDurdur() { Suren.oda.value?.videoOynatDurdur() }
    override fun videoGit(ms: Long) { Suren.oda.value?.videoGit(ms) }
    override fun konusuncaKis(ac: Boolean) { Suren.oda.value?.konusuncaKis(ac) }
    override fun tepki(t: TepkiTuru) { Suren.oda.value?.tepki(t) }

    private companion object { const val DAVET_AYARI = "https://theparody.github.io/blanket/davet.txt" }

    private fun ayarlaraGotur(neden: String) {
        Toast.makeText(this, "$neden. Uygulama ayarlarından aç, sonra odaya yeniden gir.", Toast.LENGTH_LONG).show()
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
}
