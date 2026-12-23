package com.notara.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Lembar bawah. Semua lembar Notara lewat sini supaya sudut, gagang, dan warnanya sama. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NtSheet(
    onDismissRequest: () -> Unit,
    /** False = tidak bisa ditutup selama pekerjaannya berjalan. */
    dismissable: Boolean = true,
    containerColor: Color = if (Nt.colors.dark) Nt.colors.cell else Nt.colors.groupedBackground,
    content: @Composable ColumnScope.() -> Unit
) {
    val open by rememberUpdatedState(dismissable)
    val own = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = remember { { open || it != SheetValue.Hidden } })
    ModalBottomSheet(
        onDismissRequest = { if (open) onDismissRequest() }, sheetState = own, shape = Nt.shape.sheet, containerColor = containerColor,
        contentColor = Nt.colors.label, tonalElevation = 0.dp, scrimColor = Color(0xFF11140F).copy(alpha = if (Nt.colors.dark) 0.62f else 0.38f),
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 34.dp, height = 4.dp).clip(CircleShape).background(Nt.colors.separator))
            }
        }
    ) { val column = this; InSheet { column.content() } }
}

/** Kepala lembar isian: Batal | judul | Simpan. */
@Composable
fun SheetHeader(
    title: String,
    confirmText: String = "Simpan",
    confirmEnabled: Boolean = true,
    cancelText: String = "Batal",
    onCancel: () -> Unit,
    onConfirm: (() -> Unit)?
) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp)) {
        BarTextButton(cancelText, Modifier.align(Alignment.CenterStart), color = Nt.colors.secondaryLabel, onClick = onCancel)
        Text(
            title, style = MaterialTheme.typography.titleMedium, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 88.dp)
        )
        if (onConfirm != null) BarTextButton(confirmText, Modifier.align(Alignment.CenterEnd), bold = true, enabled = confirmEnabled, onClick = onConfirm)
    }
}

/** Judul lembar yang bukan isian (memilih, membaca, meninjau). */
@Composable
fun SheetTitle(title: String, message: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = Nt.space.page, end = Nt.space.page, top = 8.dp, bottom = 6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Nt.colors.label)
        if (message != null) Text(message, fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
    }
}

data class MenuAction(val label: String, val icon: ImageVector? = null, val destructive: Boolean = false, val onClick: () -> Unit)

/** Menu dari tekan lama atau tombol titik tiga. */
@Composable
fun NtContextMenu(expanded: Boolean, onDismiss: () -> Unit, actions: List<MenuAction>) {
    val c = Nt.colors
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss, shape = Nt.shape.medium, containerColor = c.elevated,
        tonalElevation = 0.dp, shadowElevation = 6.dp, border = androidx.compose.foundation.BorderStroke(1.dp, c.separator)
    ) {
        actions.forEach { action ->
            val tint = if (action.destructive) c.red else c.label
            DropdownMenuItem(
                text = { Text(action.label, fontSize = Nt.size.body, color = tint) },
                leadingIcon = action.icon?.let { icon -> { Icon(icon, null, tint = if (action.destructive) c.red else c.secondaryLabel, modifier = Modifier.size(21.dp)) } },
                onClick = { onDismiss(); action.onClick() },
                modifier = Modifier.widthIn(min = 220.dp)
            )
        }
    }
}

/** Dialog konfirmasi: pertanyaan, akibatnya, dan dua tombol yang menyebut tindakannya. */
@Composable
fun NtAlert(
    title: String,
    message: String? = null,
    confirmText: String,
    destructive: Boolean = false,
    dismissText: String = "Batal",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    NtDialog(title, onDismiss, buttons = {
        BarTextButton(dismissText, color = Nt.colors.secondaryLabel, onClick = onDismiss)
        Spacer(Modifier.width(6.dp))
        BarTextButton(confirmText, bold = true, color = if (destructive) Nt.colors.red else Nt.colors.accent) { onDismiss(); onConfirm() }
    }) {
        if (message != null) Text(message, fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel)
    }
}

/** Kerangka semua dialog. */
@Composable
fun NtDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissable: Boolean = true,
    buttons: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnBackPress = dismissable, dismissOnClickOutside = dismissable)) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(Nt.shape.large).background(Nt.colors.elevated)
                .padding(start = 22.dp, end = 14.dp, top = 22.dp, bottom = 10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Nt.colors.label, modifier = Modifier.padding(end = 8.dp))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).padding(end = 8.dp), content = content)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 44.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { buttons() }
        }
    }
}

/** Dialog isian pendek: satu tombol simpan dan Batal. */
@Composable
fun NtDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) = NtDialog(title, onDismiss, buttons = {
    BarTextButton("Batal", color = Nt.colors.secondaryLabel, onClick = onDismiss)
    Spacer(Modifier.width(6.dp))
    BarTextButton(confirmText, bold = true, enabled = confirmEnabled, onClick = onConfirm)
}, content = content)
