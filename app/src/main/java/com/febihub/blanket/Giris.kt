package com.febihub.blanket

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Giris(ilkAd: String, bekliyor: Boolean, bilgi: String?, davet: String? = null, davetKapandi: () -> Unit = {}, odaAc: (String) -> Unit, katil: (String, String) -> Unit) {
    var ad by rememberSaveable { mutableStateOf(ilkAd) }
    var kodAcik by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(davet) { if (davet != null) kodAcik = true } // davet linkinden gelindi
    val odak = LocalFocusManager.current

    BoxWithConstraints(Modifier.fillMaxSize().background(Renk.Gece)) {
        val yatay = maxWidth > maxHeight
        val altYazi = !yatay || maxHeight > 420.dp
        BattaniyeSahnesi(yatay)
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 24.dp, vertical = 20.dp)) {
            Column(Modifier.align(Alignment.TopStart).widthIn(max = 310.dp)) {
                Text("Blanket", style = Yazi.Dev)
                Spacer(Modifier.height(6.dp))
                if (altYazi) Text("Uzaktakilerle aynı battaniyenin altında film izle.", style = Yazi.Govde, color = Renk.Soluk)
            }
            Column(
                Modifier.align(if (yatay) Alignment.CenterEnd else Alignment.BottomCenter).then(if (yatay) Modifier.width(330.dp) else Modifier.widthIn(max = 420.dp).fillMaxWidth())
                    .verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(12.dp),
            ) {
                bilgi?.let { Text(it, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xCC11142A)).padding(14.dp), style = Yazi.Kucuk) }
                BasicTextField(
                    ad, { ad = it.take(24) }, Modifier.fillMaxWidth(), singleLine = true, textStyle = Yazi.Govde.copy(color = Color.White),
                    cursorBrush = SolidColor(Renk.Isik),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { odak.clearFocus() }),
                    decorationBox = { alan ->
                        Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if (yatay) Color(0xE6343064) else Color(0x8011142A)).height(56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Adın", Modifier.width(64.dp), style = Yazi.Govde, color = Renk.Soluk)
                            Box { if (ad.isEmpty()) Text("Misafir", color = Color(0x80FFFFFF)); alan() }
                        }
                    },
                )
                BuyukDugme("Oda aç", Modifier.fillMaxWidth(), bekliyor = bekliyor && !kodAcik) { odak.clearFocus(); odaAc(ad) }
                BuyukDugme("Kodla katıl", Modifier.fillMaxWidth(), dolu = false, zemin = if (yatay) Color(0xE6343064) else Color(0x5911142A), acik = !bekliyor) { odak.clearFocus(); kodAcik = true }
            }
        }
    }

    if (kodAcik) ModalBottomSheet(
        { kodAcik = false; davetKapandi() }, sheetState = rememberModalBottomSheetState(true), containerColor = Renk.Yuzey,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) { androidx.compose.runtime.key(davet) { KodGirisi(bekliyor, davet.orEmpty()) { katil(ad, it) } } }
}

@Composable
fun KodGirisi(bekliyor: Boolean, ilkKod: String = "", katil: (String) -> Unit) {
    var kod by rememberSaveable { mutableStateOf(ilkKod) }
    val pano = LocalClipboardManager.current
    val odak = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (ilkKod.isEmpty()) runCatching { odak.requestFocus() } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp).navigationBarsPadding(), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
        Text(if (ilkKod.isEmpty()) "Davet kodu" else "Film odasına davetlisin", style = Yazi.Baslik)
        BasicTextField(
            kod, { y -> kod = Kod.bul(y) ?: Kod.temizle(y) }, Modifier.focusRequester(odak).widthIn(max = 420.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (kod.length == Kod.UZUNLUK) katil(kod) }),
            decorationBox = {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    repeat(Kod.UZUNLUK) { i ->
                        if (i == 4) Box(Modifier.size(8.dp, 2.dp).background(Renk.Soluk, CircleShape))
                        Box(
                            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp)).background(Renk.Cam)
                                .then(if (i == kod.length) Modifier.border(2.dp, Renk.Seftali, RoundedCornerShape(12.dp)) else Modifier),
                            Alignment.Center,
                        ) { Text(kod.getOrNull(i)?.toString().orEmpty(), style = Yazi.Baslik, textAlign = TextAlign.Center) }
                    }
                }
            },
        )
        Row(Modifier.widthIn(max = 420.dp), Arrangement.spacedBy(12.dp)) {
            BuyukDugme("Yapıştır", Modifier.weight(1f), dolu = false, simge = R.drawable.i_yapistir) {
                pano.getText()?.text?.let { kod = Kod.bul(it) ?: Kod.temizle(it) }
            }
            BuyukDugme("Katıl", Modifier.weight(1f), acik = kod.length == Kod.UZUNLUK, bekliyor = bekliyor) { katil(kod) }
        }
    }
}

/** Işıldayan perdenin önünde, aynı battaniyenin altındaki iki kişi. */
@Composable
private fun BattaniyeSahnesi(yatay: Boolean) {
    val gecis = rememberInfiniteTransition(label = "nefes")
    val nefes by gecis.animateFloat(0f, 1f, infiniteRepeatable(tween(5200), RepeatMode.Reverse), label = "nefes")
    Canvas(Modifier.fillMaxSize()) {
        val birim = if (yatay) size.height * 0.95f else size.width.coerceAtMost(size.height * 0.62f)
        val orta = if (yatay) size.width * 0.27f else size.width / 2
        val taban = if (yatay) size.height * 0.74f else size.height * 0.56f
        val en = birim * 0.70f; val boy = en * 0.58f; val ust = taban - boy - birim * 0.03f
        drawRect(Brush.radialGradient(listOf(Renk.Seftali.copy(alpha = 0.34f + 0.06f * nefes), Color.Transparent), Offset(orta, ust + boy / 2), birim * 0.95f))
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFFFFF3DF), Renk.Isik, Color(0xFFF9C4A0)), Offset(orta - en / 2, ust), Offset(orta + en / 2, ust + boy)),
            Offset(orta - en / 2, ust), Size(en, boy), CornerRadius(birim * 0.045f),
        )
        val y = birim * 0.006f * nefes
        fun bas(x: Float, tepe: Float, r: Float) {
            drawCircle(Renk.Gece, r, Offset(x, tepe + r - y))
            drawRoundRect(Renk.Gece, Offset(x - r * 1.75f, tepe + r * 2.05f - y), Size(r * 3.5f, r * 3f), CornerRadius(r * 1.3f))
        }
        bas(orta - birim * 0.125f, taban - birim * 0.215f, birim * 0.078f)
        bas(orta + birim * 0.115f, taban - birim * 0.18f, birim * 0.07f)
        val h = size.height
        kat(taban - birim * 0.035f - y, birim * 0.030f, 0.4f + nefes * 0.12f, Renk.Seftali, h)
        kat(taban + (h - taban) * 0.17f, birim * 0.026f, 1.9f - nefes * 0.10f, Renk.Gul, h)
        kat(taban + (h - taban) * 0.42f, birim * 0.024f, 3.1f + nefes * 0.08f, Renk.Mor, h)
        kat(taban + (h - taban) * 0.70f, birim * 0.020f, 4.4f, Renk.Lacivert, h)
    }
}

internal fun DrawScope.kat(y: Float, genlik: Float, faz: Float, renk: Color, alt: Float) {
    fun dalga(kay: Float, kapali: Boolean) = Path().apply {
        var x = 0f
        while (x <= size.width + 12f) {
            val t = x / size.width * 6.28f
            val yy = y + kay + genlik * (sin(t * 0.85f + faz) + 0.45f * sin(t * 1.9f + faz * 1.6f))
            if (x == 0f) moveTo(x, yy) else lineTo(x, yy); x += 12f
        }
        if (kapali) { lineTo(size.width + 12f, alt); lineTo(0f, alt); close() }
    }
    drawPath(dalga(0f, true), renk)
    val d = 1.dp.toPx() // kenar dikişi
    drawPath(dalga(9 * d, false), Color.White.copy(alpha = 0.30f), style = Stroke(1.6f * d, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * d, 7 * d))))
}
