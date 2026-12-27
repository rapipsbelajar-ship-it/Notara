package com.notara.app.ui

import com.notara.app.ui.kit.rowPaper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.Event
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

internal fun listDayTitle(day: Long): String {
    val prefix = when {
        Fmt.isToday(day) -> "Hari ini, "
        Fmt.isTomorrow(day) -> "Besok, "
        else -> ""
    }
    return if (prefix.isEmpty()) Fmt.capitalized(Fmt.fullDate(day)) else prefix + Fmt.dayMonthLong(day)
}

internal fun timeRange(item: AgendaItem): String = when {
    item.allDay -> "Sepanjang hari"
    item.reminder != null -> Fmt.time(item.start)
    item.end != null && item.end > item.start -> "${Fmt.time(item.start)} sampai ${Fmt.time(item.end)}"
    else -> Fmt.time(item.start)
}

@Composable
internal fun agendaColor(item: AgendaItem): Color =
    if (item.colorIndex < 0) Nt.colors.gray else eventColor(item.colorIndex)

internal fun androidx.compose.foundation.lazy.LazyListScope.agendaSection(
    key: String,
    title: String,
    items: List<AgendaItem>,
    onOpen: (AgendaItem) -> Unit,
    onDuplicate: (Event) -> Unit,
    onDelete: (Event) -> Unit,
    onAdd: (() -> Unit)?
) {
    item(key = "$key-h") { PageHeader(title) }
    if (items.isEmpty()) {
        item(key = "$key-empty") {
            Column(Modifier.padding(horizontal = Nt.space.page)) {
                Text("Tidak ada acara.", fontSize = Nt.size.body, color = Nt.colors.secondaryLabel)
                if (onAdd != null) MoreLink("Tambah acara", Modifier.offset(x = (-8).dp), onClick = onAdd)
            }
        }
        return
    }
    itemsIndexed(items, key = { i, it -> "$key-${it.event?.id ?: ("r" + it.reminder?.id)}-${it.start}-$i" }) { index, item ->
        AgendaRow(
            item = item, modifier = Modifier.animateItem().then(if (index > 0) Modifier.topDivider(86.dp) else Modifier), onOpen = { onOpen(item) },
            onDuplicate = item.event?.let { e -> { onDuplicate(e) } }, onDelete = item.event?.let { e -> { onDelete(e) } }
        )
    }
}

@Composable
private fun AgendaRow(
    item: AgendaItem,
    modifier: Modifier,
    onOpen: () -> Unit,
    onDuplicate: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val color = agendaColor(item)
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().background(rowPaper()).rowClick(onLongClick = if (onDelete != null) ({ menu = true }) else null, onClick = onOpen)
                .heightIn(min = 60.dp).padding(horizontal = Nt.space.page, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (item.allDay) "Sehari" else Fmt.time(item.start), style = Nt.text.number, fontSize = Nt.size.small, color = c.secondaryLabel,
                maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 52.dp).padding(end = 6.dp)
            )
            Box(Modifier.width(3.dp).height(34.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    item.end?.takeIf { !item.allDay && item.reminder == null && it > item.start }?.let { "sampai " + Fmt.time(it) },
                    item.subtitle.takeIf { it.isNotBlank() && item.event != null }, if (item.reminder != null) "Pengingat" else null
                ).joinToString(" · ")
                if (sub.isNotEmpty()) Text(Fmt.capitalized(sub), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.event?.repeatType?.let { it != RepeatType.NONE } == true) Icon(Icons.Rounded.Repeat, "Berulang", tint = c.secondaryLabel, modifier = Modifier.size(16.dp))
        }
    }
    Box(modifier) {
        if (onDelete != null) {
            SwipeRow(
                endActions = listOf(SwipeAction("Hapus", Icons.Rounded.Delete, c.red, onDelete))
            ) { content() }
            NtContextMenu(
                expanded = menu,
                onDismiss = { menu = false },
                actions = listOfNotNull(
                    MenuAction("Ubah", Icons.Rounded.Edit, onClick = onOpen),
                    onDuplicate?.let { MenuAction("Gandakan", Icons.Rounded.ContentCopy, onClick = it) },
                    MenuAction("Hapus", Icons.Rounded.Delete, destructive = true, onClick = onDelete)
                )
            )
        } else {
            content()
        }
    }
}

