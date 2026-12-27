package com.notara.app.ui.aurora

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.ui.GlassEdge
import com.notara.app.ui.GlassFill
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Pesan singkat dalam kapsul kaca yang turun dari atas. */
object Pill {
    internal class Message(val text: String, val icon: ImageVector?)
    internal val now = MutableStateFlow<Message?>(null)
    fun show(text: String, icon: ImageVector? = null) { now.value = Message(text, icon) }
}

private const val STAY_MS = 2_400L

@Composable
fun PillHost(modifier: Modifier = Modifier) {
    val now by Pill.now.collectAsState()
    var shown by remember { mutableStateOf<Pill.Message?>(null) }
    LaunchedEffect(now) {
        val m = now ?: return@LaunchedEffect
        shown = m
        delay(STAY_MS + m.text.length * 25L)
        Pill.now.compareAndSet(m, null)
    }
    AnimatedVisibility(
        now != null, modifier.statusBarsPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp),
        enter = slideInVertically(spring(0.72f, 420f)) { -it * 2 } + scaleIn(spring(0.72f, 420f), initialScale = 0.72f) + fadeIn(tween(120)),
        exit = slideOutVertically(tween(220)) { -it * 2 } + scaleOut(tween(220), targetScale = 0.8f) + fadeOut(tween(200))
    ) {
        val c = Nt.colors
        val m = shown ?: return@AnimatedVisibility
        Row(
            Modifier.widthIn(max = 420.dp).clip(CircleShape).background(GlassFill).border(1.dp, GlassEdge, CircleShape).padding(horizontal = 16.dp, vertical = 11.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically
        ) {
            m.icon?.let { Icon(it, null, tint = c.accent, modifier = Modifier.padding(end = 10.dp).size(17.dp)) }
            Text(m.text, color = c.label, fontSize = Nt.size.small, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
