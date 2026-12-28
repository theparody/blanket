package com.febihub.blanket

/**
 * Mikrofona konuşulup konuşulmadığını sezer. Her 10 ms'lik ses parçasının gücüyle beslenir.
 * Odanın sürekli uğultusu tabana karışır; hoparlörden dönen film sesi de [film] ile hesaba katılır.
 */
class Konusma {
    private var taban = 0.004f
    private var sayac = 0
    private var kalan = 0
    var konusuyor = false; private set

    fun ver(guc: Float, film: Float): Boolean {
        val yuksek = guc > maxOf(0.012f, taban * 3.5f, film * 0.2f)
        taban += (guc - taban) * if (guc < taban) 0.1f else 0.001f
        sayac = if (yuksek) (sayac + 1).coerceAtMost(12) else (sayac - 1).coerceAtLeast(0)
        if (konusuyor) { if (yuksek) kalan = BEKLEME else if (--kalan <= 0) konusuyor = false }
        else if (sayac >= 8) { konusuyor = true; kalan = BEKLEME }
        return konusuyor
    }

    private companion object { const val BEKLEME = 80 } // kelime aralarında film inip çıkmasın
}
