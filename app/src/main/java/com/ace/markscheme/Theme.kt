package com.ace.markscheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF020604)
val Panel = Color(0xFF07110B)
val Panel2 = Color(0xFF0B1B12)
val Edge = Color(0xFF17402A)
val Green = Color(0xFF00FF66)
val GreenDim = Color(0xFF1F9F55)
val Ink = Color(0xFFD6FFE6)
val Dim = Color(0xFF7FB894)
val Amber = Color(0xFFFFB000)
val Danger = Color(0xFFFF4466)
val Blue = Color(0xFF4FC3F7)

object UiCfg {
    var fontSize: Float = 16f
    var bold: Boolean = true
    var serif: Boolean = true
}

fun family(): FontFamily = if (UiCfg.serif) FontFamily.Serif else FontFamily.SansSerif

@Composable
fun MsText(
    text: String,
    modifier: Modifier = Modifier,
    size: Float = 0f,
    color: Color = Ink,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE
) {
    val fs = if (size > 0f) size else UiCfg.fontSize
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fs.sp,
        fontFamily = family(),
        fontWeight = if (bold || UiCfg.bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = align,
        maxLines = maxLines,
        lineHeight = (fs * 1.38f).sp
    )
}

@Composable
fun MsButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(if (primary) Green else Panel2, RoundedCornerShape(10.dp))
            .border(1.dp, if (primary) Green else Edge, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        MsText(text, color = if (primary) Bg else Ink, size = 14f)
    }
}

@Composable
fun MsCard(modifier: Modifier = Modifier, accent: Color = Edge, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Panel, RoundedCornerShape(12.dp))
            .border(1.dp, accent, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) { content() }
}

@Composable
fun MsChip(text: String, selected: Boolean = false, onClick: () -> Unit = {}) {
    Box(
        modifier = Modifier
            .background(if (selected) Green else Panel2, RoundedCornerShape(20.dp))
            .border(1.dp, if (selected) Green else Edge, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        MsText(text, size = 13f, color = if (selected) Bg else Ink)
    }
}

@Composable
fun SectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) {
        Box(modifier = Modifier.size(width = 3.dp, height = 16.dp).background(Green))
        Spacer(Modifier.width(8.dp))
        MsText(text, size = 17f, color = Green)
    }
}

@Composable
fun TopBar(title: String, onSettings: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        MsText(title, size = 22f, color = Green)
        if (onSettings != null) MsButton("Settings", primary = false) { onSettings() }
    }
}
