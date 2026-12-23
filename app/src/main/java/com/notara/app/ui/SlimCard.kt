package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick

/** Satu hal yang perlu diketahui di Hari ini: dua baris, satu tombol, dan bisa ditutup. */
@Composable
fun SlimCard(icon: ImageVector, title: String, message: String?, action: String, onAction: () -> Unit, close: String, onClose: () -> Unit, modifier: Modifier = Modifier, tint: Color = Nt.colors.accent) {
    val c = Nt.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet).padding(top = 12.dp).clip(Nt.shape.medium).background(c.cell).bounceClick(pressedScale = 0.99f, onClick = onAction)
            .padding(start = 14.dp, end = 2.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 5.dp).size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = c.label, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            if (message != null) Text(message, fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 4, overflow = TextOverflow.Ellipsis)
            // Tombolnya sejajar dengan teks, jadi kartunya tetap pendek di layar sempit dan huruf besar.
            BarTextButton(action, Modifier.offset(x = (-8).dp), bold = true, onClick = onAction)
        }
        BarIconButton(Icons.Rounded.Close, close, tint = c.secondaryLabel, onClick = onClose)
    }
}
