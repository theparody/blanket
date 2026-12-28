package com.febihub.blanket

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Mesaj listesi ve yazma alanı; hem oda ekranında hem yüzen pencerede kullanılır.
 * Yatay ekranda klavye açılınca yer daralır: başlık gizlenir, yüzen pencere tek satıra iner.
 * Klavye; mesaj gönderince, listeye dokununca ya da ok düğmesiyle kapanır.
 */
@Composable
fun Sohbet(mesajlar: List<Mesaj>, kapat: () -> Unit, modifier: Modifier = Modifier, basTut: Modifier = Modifier, yuzenBoy: Dp? = null, yaziyor: (Boolean) -> Unit = {}, ilkOdak: Boolean = false, yolla: (String) -> Unit) {
    var metin by rememberSaveable { mutableStateOf("") }
    val liste = rememberLazyListState()
    LaunchedEffect(mesajlar.size) { if (mesajlar.isNotEmpty()) liste.animateScrollToItem(mesajlar.lastIndex) }
    val odak = LocalFocusManager.current
    val klavye = LocalSoftwareKeyboardController.current
    var odakli by remember { mutableStateOf(ilkOdak) }
    val dar = odakli && LocalConfiguration.current.screenHeightDp < 480
    fun klavyeyiKapat() { klavye?.hide(); odak.clearFocus() }
    fun gonder() { if (metin.isNotBlank()) { yolla(metin); metin = ""; klavyeyiKapat() } }
    // Klavye geri hareketiyle kapanırsa yazma kipinden de çıkılır.
    val klavyeAcik = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var acikti by remember { mutableStateOf(false) }
    LaunchedEffect(klavyeAcik) { if (acikti && !klavyeAcik) odak.clearFocus(); acikti = klavyeAcik }

    Column(modifier.then(if (yuzenBoy != null && !dar) Modifier.height(yuzenBoy) else Modifier).pointerInput(Unit) { detectTapGestures { klavyeyiKapat() } }) {
        if (!dar) Row(basTut.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Sohbet", style = Yazi.Vurgu)
            YuvarlakDugme(R.drawable.i_kapat, "Sohbeti kapat", boy = 36.dp, yap = kapat)
        }
        if (dar && yuzenBoy != null) mesajlar.lastOrNull()?.let {
            Text("${if (it.benden) "Sen" else it.ad}: ${it.metin}", Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp), style = Yazi.Kucuk, color = Renk.Soluk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (mesajlar.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), Alignment.Center) {
            Text("Filmi bölmeden yaz.", style = Yazi.Kucuk, color = Renk.Soluk)
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), liste, PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            itemsIndexed(mesajlar, key = { _, m -> m.no }) { i, m ->
                val onceki = mesajlar.getOrNull(i - 1)
                val ayni = onceki != null && onceki.ad == m.ad && onceki.benden == m.benden
                Column(Modifier.fillMaxWidth().padding(top = if (ayni) 3.dp else 10.dp), horizontalAlignment = if (m.benden) Alignment.End else Alignment.Start) {
                    if (!ayni && !m.benden) Text(m.ad, Modifier.padding(start = 12.dp, bottom = 3.dp), style = Yazi.Etiket, color = Renk.Soluk)
                    MesajBalonu(m)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            if (odakli) YuvarlakDugme(R.drawable.i_asagi, "Klavyeyi kapat", boy = 42.dp) { klavyeyiKapat() }
            BasicTextField(
                metin, { metin = it.take(Oda.MESAJ_SINIRI) }, Modifier.weight(1f).onFocusChanged { if (it.isFocused != odakli && !(ilkOdak && !it.isFocused)) { odakli = it.isFocused; yaziyor(it.isFocused) } }, textStyle = Yazi.Govde.copy(color = Color.White),
                cursorBrush = SolidColor(Renk.Isik), maxLines = if (dar) 1 else 4,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { gonder() }),
                decorationBox = { alan ->
                    Box(Modifier.clip(RoundedCornerShape(21.dp)).background(Renk.Cam).defaultMinSize(minHeight = 42.dp).padding(horizontal = 16.dp, vertical = 9.dp), Alignment.CenterStart) {
                        if (metin.isEmpty()) Text("Mesaj yaz", color = Color(0x80FFFFFF)); alan()
                    }
                },
            )
            YuvarlakDugme(R.drawable.i_yolla, "Gönder", boy = 42.dp, zemin = if (metin.isBlank()) Renk.Cam else Color.White, renk = if (metin.isBlank()) Color.White else Renk.Gece, acik = metin.isNotBlank()) { gonder() }
        }
    }
}

@Composable
fun MesajBalonu(m: Mesaj, modifier: Modifier = Modifier, adli: Boolean = false) = Column(
    modifier.widthIn(max = 270.dp).clip(RoundedCornerShape(20.dp)).background(if (m.benden) Renk.Seftali else Color(0xFF34384F)).padding(horizontal = 14.dp, vertical = 9.dp),
) {
    if (adli) Text(m.ad, style = Yazi.Etiket, color = Renk.Soluk)
    Text(m.metin, style = Yazi.Govde.copy(fontSize = Yazi.Kucuk.fontSize * 1.08f, lineHeight = Yazi.Kucuk.lineHeight * 1.08f), color = if (m.benden) Color(0xFF2A1420) else Color.White)
}
