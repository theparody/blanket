package com.febihub.blanket

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlin.math.sin
import kotlin.random.Random

enum class TepkiTuru(val kod: String, @DrawableRes val simge: Int, val ad: String) {
    Kalp("kalp", R.drawable.t_kalp, "Kalp"), Gulme("gulme", R.drawable.t_gulme, "Gülme"),
    Saskin("saskin", R.drawable.t_saskin, "Şaşırma"), Aglama("aglama", R.drawable.t_aglama, "Ağlama");
    companion object { fun bul(kod: String) = entries.firstOrNull { it.kod == kod } }
}

/** [kim] tepkiyi gönderenin kimliği; kendi tepkin için "ben". */
data class Tepki(val no: String, val kim: String, val ad: String, val tur: TepkiTuru)

@Composable
fun TepkiSecici(modifier: Modifier = Modifier, boy: Dp = 48.dp, sec: (TepkiTuru) -> Unit) =
    Row(modifier.clip(CircleShape).background(Color(0xF21C1F33)).padding(6.dp), Arrangement.spacedBy(4.dp)) {
        TepkiTuru.entries.forEach { t ->
            Image(painterResource(t.simge), t.ad, Modifier.dokun(t.ad) { sec(t) }.size(boy).padding(boy * 0.12f))
        }
    }

/** Gelen tepkiler alttan süzülüp yükselir ve solar; dokunuşlar altındaki ekrana geçer. */
@Composable
fun TepkiYagmuru(tepkiler: Flow<Tepki>, modifier: Modifier = Modifier) {
    val havada = remember { mutableStateListOf<Tepki>() }
    LaunchedEffect(tepkiler) { tepkiler.collect { if (havada.size < 14) havada += it } }
    BoxWithConstraints(modifier) {
        havada.forEach { t ->
            key(t.no) {
                val yol = remember { Animatable(0f) }
                val x = remember { Random.nextFloat() * 0.5f + 0.2f }
                val salinim = remember { Random.nextFloat() * 6f }
                LaunchedEffect(Unit) { yol.animateTo(1f, tween(2600, easing = FastOutSlowInEasing)); havada.remove(t) }
                Column(
                    Modifier.offset(maxWidth * x, maxHeight * 0.72f).graphicsLayer {
                        val v = yol.value
                        translationY = -size.height * 0.4f - v * this@BoxWithConstraints.maxHeight.toPx() * 0.5f
                        translationX = sin(v * 5f + salinim) * 12.dp.toPx()
                        val olcek = (v * 7f).coerceAtMost(1f); scaleX = olcek; scaleY = olcek
                        alpha = ((1f - v) * 3.2f).coerceIn(0f, 1f)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(painterResource(t.tur.simge), null, Modifier.size(56.dp))
                    Text(if (t.kim == "ben") "Sen" else t.ad, Modifier.padding(top = 4.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 2.dp), style = Yazi.Etiket, maxLines = 1)
                }
            }
        }
    }
}
