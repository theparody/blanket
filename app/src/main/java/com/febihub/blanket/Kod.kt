package com.febihub.blanket

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Davet kodu: sekiz karakter. Karışan 0/O, 1/I/L harfleri kullanılmaz. */
object Kod {
    const val UZUNLUK = 8
    const val HARFLER = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val rastgele = SecureRandom()

    fun uret() = buildString { repeat(UZUNLUK) { append(HARFLER[rastgele.nextInt(HARFLER.length)]) } }

    /** Yazılanı kod harflerine indirger; Türkçe klavyedeki ı/i de sorun çıkarmaz. */
    fun temizle(metin: String) = metin.uppercase(java.util.Locale.ROOT).filter { it in HARFLER }.take(UZUNLUK)

    /** ABCD-EFGH biçimi. */
    fun goster(kod: String) = if (kod.length > 4) kod.take(4) + "-" + kod.drop(4) else kod

    /** Yapıştırılan bir davet mesajının içinden kodu bulur. */
    fun bul(metin: String): String? {
        val h = "[$HARFLER]"
        Regex("(?<![A-Za-z0-9])($h{4})-($h{4})(?![A-Za-z0-9])", RegexOption.IGNORE_CASE).find(metin)
            ?.let { return temizle(it.groupValues[1] + it.groupValues[2]) }
        val tek = metin.trim()
        return if (Regex("$h{8}", RegexOption.IGNORE_CASE).matches(tek)) temizle(tek) else null
    }

    fun kimlik() = buildString { repeat(12) { append(HARFLER[rastgele.nextInt(HARFLER.length)]) } }
}

/**
 * Buluşma mesajlarının kilidi. Anahtar yalnız davet kodundan türetilir; ortak sunucu ne kodu ne içeriği görür.
 */
class Kilit(kod: String) {
    private val anahtar: SecretKeySpec
    val konu: String
    private val rastgele = SecureRandom()

    init {
        val ham = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(kod.toCharArray(), "blanket/oda/1".toByteArray(), 120_000, 512)).encoded
        anahtar = SecretKeySpec(ham, 0, 32, "AES")
        konu = "blanket1/" + MessageDigest.getInstance("SHA-256").digest(ham.copyOfRange(32, 64))
            .take(16).joinToString("") { "%02x".format(it) }
    }

    fun kapat(metin: String): ByteArray {
        val iv = ByteArray(12).also(rastgele::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, anahtar, GCMParameterSpec(128, iv)) }
        return Base64.encode(iv + c.doFinal(metin.toByteArray()), Base64.NO_WRAP)
    }

    /** Başka anahtarla yazılmış ya da bozulmuş mesajda null döner. */
    fun ac(veri: ByteArray): String? = runCatching {
        val ham = Base64.decode(veri, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, anahtar, GCMParameterSpec(128, ham, 0, 12)) }
        String(c.doFinal(ham, 12, ham.size - 12))
    }.getOrNull()
}
