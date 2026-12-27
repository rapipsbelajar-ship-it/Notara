package com.notara.app.ui

import com.notara.app.ui.kit.rowPaper
import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.Outbox
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.FinanceTx
import androidx.compose.material.icons.rounded.EventRepeat
import com.notara.app.data.Money
import com.notara.app.data.TxType
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rowClick

/** Ikon & warna per kategori/dompet (kategori buatan sendiri memakai ikon umum). */
@Composable
internal fun categoryStyle(category: String, type: TxType): Pair<ImageVector, Color> {
    val c = Nt.colors
    if (type == TxType.TRANSFER) return Icons.Rounded.SwapHoriz to c.teal
    return when (category) {
        "Makan & minum" -> Icons.Rounded.Restaurant to c.orange
        "Transportasi" -> Icons.Rounded.DirectionsCar to c.blue
        "Belanja" -> Icons.Rounded.ShoppingBag to c.pink
        "Tagihan" -> Icons.Rounded.Receipt to c.red
        "Pulsa & data" -> Icons.Rounded.PhoneAndroid to c.indigo
        "Hiburan" -> Icons.Rounded.SportsEsports to c.purple
        "Kesehatan" -> Icons.Rounded.LocalHospital to c.red
        "Pendidikan" -> Icons.Rounded.School to c.indigo
        "Rumah" -> Icons.Rounded.Home to c.teal
        "Kirim uang" -> Icons.Rounded.Outbox to c.orange
        "Gaji" -> Icons.Rounded.Work to c.green
        "Bonus" -> Icons.Rounded.CardGiftcard to c.green
        "Terima uang" -> Icons.Rounded.MoveToInbox to c.green
        "Penjualan" -> Icons.Rounded.Storefront to c.green
        "Cashback" -> Icons.Rounded.Redeem to c.green
        "Refund" -> Icons.Rounded.Replay to c.green
        "Saldo awal" -> Icons.Rounded.Savings to c.green
        else -> Icons.Rounded.MoreHoriz to (if (type == TxType.INCOME) c.green else c.gray)
    }
}

@Composable
internal fun walletIcon(wallet: String): Pair<ImageVector, Color> {
    val c = Nt.colors
    return when (wallet) {
        "Tunai" -> Icons.Rounded.Payments to c.green
        "Bank" -> Icons.Rounded.AccountBalance to c.blue
        "GoPay" -> Icons.Rounded.AccountBalanceWallet to c.green
        "OVO" -> Icons.Rounded.AccountBalanceWallet to c.purple
        "DANA" -> Icons.Rounded.AccountBalanceWallet to c.blue
        "ShopeePay" -> Icons.Rounded.AccountBalanceWallet to c.orange
        "LinkAja" -> Icons.Rounded.AccountBalanceWallet to c.red
        else -> Icons.Rounded.AccountBalanceWallet to c.gray
    }
}

@Composable
internal fun amountColor(type: TxType): Color = when (type) {
    TxType.INCOME -> Nt.colors.green
    TxType.EXPENSE -> Nt.colors.label
    TxType.TRANSFER -> Nt.colors.secondaryLabel
}

internal fun signedLabel(tx: FinanceTx): String = when (tx.txType) {
    TxType.INCOME -> "+" + Money.format(tx.amount)
    TxType.EXPENSE -> "−" + Money.format(tx.amount)
    TxType.TRANSFER -> Money.format(tx.amount)
}

internal fun txTitle(tx: FinanceTx): String =
    tx.note.trim().ifBlank { tx.category.trim().ifBlank { tx.txType.label } }

internal fun txSubtitle(tx: FinanceTx): String = buildString {
    if (tx.note.isNotBlank() && tx.category.isNotBlank()) append(tx.category).append(" · ")
    if (tx.txType == TxType.TRANSFER) {
        append(tx.wallet.ifBlank { "?" }).append(" ke ").append(tx.toWallet.ifBlank { "?" })
    } else {
        append(tx.wallet.ifBlank { "Tanpa dompet" })
    }
    append(" · ").append(Fmt.time(tx.occurredAt))
}

@Composable
internal fun TxRow(
    tx: FinanceTx,
    modifier: Modifier,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onMakeRecurring: () -> Unit
) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val (icon, color) = categoryStyle(tx.category, tx.txType)
    Box(modifier) {
        SwipeRow(endActions = listOf(SwipeAction("Hapus", Icons.Rounded.Delete, c.red, onDelete))) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(rowPaper())
                    .rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .heightIn(min = 60.dp)
                    .padding(horizontal = Nt.space.page, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconSquare(icon, color)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(txTitle(tx), fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(txSubtitle(tx), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(maskOr(signedLabel(tx)), style = Nt.text.number, fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = amountColor(tx.txType))
                    if (tx.isAuto) {
                        Text("otomatis", fontSize = Nt.size.caption, color = c.secondaryLabel)
                    } else if (tx.isRecurring) {
                        Text("rutin", fontSize = Nt.size.caption, color = c.secondaryLabel)
                    }
                }
            }
        }
        NtContextMenu(
            expanded = menu,
            onDismiss = { menu = false },
            actions = listOf(
                MenuAction("Ubah", Icons.Rounded.Edit, onClick = onOpen),
                MenuAction("Jadikan transaksi rutin", Icons.Rounded.EventRepeat, onClick = onMakeRecurring),
                MenuAction("Hapus", Icons.Rounded.Delete, destructive = true, onClick = onDelete)
            )
        )
    }
}

@Composable
internal fun PendingRow(
    tx: FinanceTx,
    modifier: Modifier,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Nt.colors
    val (icon, color) = walletIcon(if (tx.txType == TxType.TRANSFER) tx.toWallet else tx.wallet)
    Box(modifier) {
        SwipeRow(
            endActions = listOf(SwipeAction("Buang", Icons.Rounded.Delete, c.red, onDelete)),
            startActions = listOf(SwipeAction("Simpan", Icons.Rounded.CheckCircle, c.green, onConfirm))
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cellColor())
                    .rowClick(onClick = onEdit)
                    .heightIn(min = 60.dp)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconSquare(icon, color)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        maskOr(signedLabel(tx)),
                        style = Nt.text.number,
                        fontSize = Nt.size.body,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor(tx.txType)
                    )
                    Text(
                        "${txTitle(tx)} · ${Fmt.relativeDay(tx.occurredAt)} ${Fmt.time(tx.occurredAt)}",
                        fontSize = Nt.size.footnote,
                        color = c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .bounceClick(pressedScale = 0.85f, onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CheckCircle, "Simpan", tint = c.green, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

