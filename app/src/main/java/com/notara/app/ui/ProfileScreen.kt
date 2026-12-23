package com.notara.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.cloud.CloudBackup
import com.notara.app.data.Activity
import com.notara.app.data.Improve
import com.notara.app.data.Memory
import com.notara.app.data.Peak
import com.notara.app.data.Profile
import com.notara.app.data.Purpose
import com.notara.app.data.Smart
import com.notara.app.data.StudyMath
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.bounceClick
import kotlin.math.roundToInt

/** Halaman di dalam Profil. */
enum class ProfilePage { MAIN, WEEK, MEMORY }

/** Profil (v3.0). Jalan tanpa akun dan tanpa internet; semuanya dari database di HP. */
@Composable
fun ProfileScreen(
    vm: PersonalViewModel, backupVm: BackupViewModel, cloud: CloudBackup.State, bottomPadding: Dp, start: ProfilePage,
    onSettings: () -> Unit, onBackup: () -> Unit, onSetup: () -> Unit, onOpenHabits: () -> Unit, onBack: () -> Unit
) {
    var page by rememberSaveable(start) { mutableStateOf(start) }
    // Dibuka langsung ke Ringkasan pekan dari Hari ini: Kembali pulang ke Hari ini.
    fun back() { if (page == start) onBack() else page = ProfilePage.MAIN }
    BackHandler { back() }
    AnimatedContent(
        page,
        transitionSpec = {
            if (targetState != ProfilePage.MAIN) (slideInHorizontally(tween(260, easing = Nt.motion.ease)) { it } togetherWith slideOutHorizontally(tween(260, easing = Nt.motion.ease)) { -it / 8 }).apply { targetContentZIndex = 1f } using SizeTransform(clip = false)
            else (slideInHorizontally(tween(220, easing = Nt.motion.ease)) { -it / 8 } togetherWith (slideOutHorizontally(tween(220, easing = Nt.motion.ease)) { it } + fadeOut(tween(220)))).apply { targetContentZIndex = -1f } using SizeTransform(clip = false)
        }, modifier = Modifier.fillMaxSize(), label = "profile"
    ) { p ->
        when (p) {
            ProfilePage.MAIN -> ProfileMain(vm, backupVm, cloud, bottomPadding, onSettings, onBackup, onSetup, onOpenHabits, ::back) { page = it }
            ProfilePage.WEEK -> WeekPage(vm, bottomPadding, ::back)
            ProfilePage.MEMORY -> MemoryPage(vm, bottomPadding, ::back)
        }
    }
}

@Composable
private fun ProfileMain(
    vm: PersonalViewModel, backupVm: BackupViewModel, cloud: CloudBackup.State, bottomPadding: Dp, onSettings: () -> Unit, onBackup: () -> Unit, onSetup: () -> Unit, onOpenHabits: () -> Unit, onBack: () -> Unit, onOpen: (ProfilePage) -> Unit
) {
    val c = Nt.colors
    val profile by vm.profile.collectAsStateWithLifecycle()
    val avatar by vm.avatar.collectAsStateWithLifecycle()
    val totals by vm.totals.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val local by backupVm.state.collectAsStateWithLifecycle()
    val backup = cloud.over(local)
    val backupLoaded by backupVm.loaded.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }

    LargeTitleScreen(
        title = "Profil", bottomPadding = bottomPadding, leading = { BackButton(onClick = onBack) },
        trailing = { BarIconButton(Icons.Rounded.Settings, "Pengaturan", onClick = onSettings) }
    ) {
        item(key = "me") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarView(avatar, 88.dp, Modifier.clip(CircleShape).bounceClick { picking = true }.semantics { contentDescription = "Ganti gambar profil" })
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f).clip(Nt.shape.small).bounceClick(pressedScale = 0.99f) { editing = true }) {
                    Text(
                        profile.name.trim().ifEmpty { "Siapa namamu?" }, style = MaterialTheme.typography.displaySmall, color = if (profile.name.isBlank()) c.secondaryLabel else c.label,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }
                    )
                    val since = totals?.firstAt?.takeIf { it > 0 }?.let { "sejak ${Fmt.date(it)}" }
                    Text(listOfNotNull(profile.activity?.label, since).joinToString(", ").ifEmpty { "Ketuk untuk mengisi" }, fontSize = Nt.size.callout, color = c.secondaryLabel)
                }
                BarIconButton(Icons.Rounded.Edit, "Edit profil", tint = c.secondaryLabel) { editing = true }
            }
            if (profile.goal.isNotBlank()) Text(
                profile.goal.trim(), style = Nt.text.own, color = c.label, maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 4.dp, bottom = 6.dp)
            )
        }
        totals?.let { t ->
            item(key = "totals") {
                Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Figure(Fmt.count(t.notes), "catatan", Modifier.weight(1f))
                    Figure(if (t.focusMinutes < 60) "${t.focusMinutes}" else Fmt.count(t.focusMinutes / 60), if (t.focusMinutes < 60) "menit fokus" else "jam fokus", Modifier.weight(1f))
                    Figure(Fmt.count(t.tasksDone), "tugas selesai", Modifier.weight(1f))
                }
            }
        }
        val trends = view?.trends.orEmpty().filter { it.days >= 3 }.sortedByDescending { it.month }
        if (trends.isNotEmpty()) item(key = "habits") {
            PageHeader("Kebiasaan", detail = "30 hari terakhir", action = "Semua", onAction = onOpenHabits)
            trends.take(4).forEach { t ->
                Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 6.dp)) {
                    Row {
                        Text(t.habit.name, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${(t.month * 100).roundToInt()}%", style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel)
                    }
                    Spacer(Modifier.height(7.dp))
                    StemProgress(t.month, color = habitColor(t.habit.iconIndex), description = "${t.habit.name} ${(t.month * 100).roundToInt()} persen")
                }
            }
        }
        item(key = "smart") {
            NtSection(
                Modifier.padding(top = 22.dp), header = "Saran pintar",
                info = "Dihitung di HP ini dari waktu dan jumlah: kapan kebiasaan dicentang, kapan mulai fokus, dan berapa tugas selesai. Isi catatan, jurnal, dan Catatan rahasia tidak pernah dibaca, dan tidak ada yang dikirim keluar."
            ) {
                NtRow("Ringkasan pekan", icon = Icons.Rounded.Insights, subtitle = view?.week?.let { Smart.headline(it) }, chevron = true, onClick = { onOpen(ProfilePage.WEEK) })
                SectionDivider(56.dp)
                NtRow("Yang diingat Notara", icon = Icons.Rounded.Psychology, value = if (!settings.learn) "Mati" else null, chevron = true, onClick = { onOpen(ProfilePage.MEMORY) })
                SectionDivider()
                NtRow("Sapaan sesuai harimu", subtitle = "Termasuk tanggapan singkat di Jurnal", trailing = { NtSwitch(settings.greeting, { on -> vm.setSettings { it.copy(greeting = on) } }) }, onClick = { vm.setSettings { it.copy(greeting = !it.greeting) } })
                SectionDivider()
                NtRow("Usulkan jam pengingat", subtitle = "Selalu bertanya dulu, tidak pernah mengubah sendiri", enabled = settings.learn, trailing = { NtSwitch(settings.ideas && settings.learn, { on -> vm.setSettings { it.copy(ideas = on) } }, enabled = settings.learn) }, onClick = { vm.setSettings { it.copy(ideas = !it.ideas) } })
                SectionDivider()
                NtRow("Kartu ringkasan tiap akhir pekan", trailing = { NtSwitch(settings.weekly, { on -> vm.setSettings { it.copy(weekly = on) } }) }, onClick = { vm.setSettings { it.copy(weekly = !it.weekly) } })
                SectionDivider()
                NtRow("Ikutkan pengeluaran di ringkasan", trailing = { NtSwitch(settings.spending, { on -> vm.setSettings { it.copy(spending = on) } }) }, onClick = { vm.setSettings { it.copy(spending = !it.spending) } })
            }
        }
        item(key = "more") {
            NtSection(header = "Data dan akun") {
                if (cloud.email != null) { NtRow("Akun Google", icon = Icons.Rounded.CloudDone, subtitle = cloud.email, chevron = true, onClick = onBackup); SectionDivider(56.dp) }
                NtRow(
                    "Backup terakhir", icon = if (backupLoaded && backup.lastAt <= 0L) Icons.Rounded.CloudOff else Icons.Rounded.Backup,
                    value = if (backupLoaded) backupSummary(backup).first else null, chevron = true, onClick = onBackup
                )
            }
            NtSection { NtActionRow("Ulangi perkenalan", onClick = onSetup) }
        }
    }
    if (editing) ProfileSheet(profile, onSave = { vm.saveProfile(it); editing = false }) { editing = false }
    if (picking) {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) { vm.setPhoto(uri); picking = false } }
        NtSheet(onDismissRequest = { picking = false }) {
            SheetTitle("Gambar profil")
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) { AvatarView(avatar, 112.dp) }
            AvatarChoices(avatar, vm::setAvatar, onGallery = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) = Column(modifier) {
    com.notara.app.ui.kit.FitText(value, style = Nt.text.amount.copy(fontSize = Nt.size.display), color = Nt.colors.label)
    Text(label, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel, maxLines = 2)
}

/** Semua isian profil dalam satu lembar. */
@Composable
fun ProfileSheet(profile: Profile, onSave: (Profile) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(profile.encode()) }
    val p = remember(text) { Profile.decode(text) }
    // Selama diketik, spasi di ujung dipertahankan; dirapikan saat disimpan.
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var goal by rememberSaveable { mutableStateOf(profile.goal) }
    fun set(next: Profile) { text = next.encode() }
    fun <T> Set<T>.flip(v: T) = if (v in this) this - v else this + v
    NtSheet(onDismissRequest = onDismiss) {
        SheetHeader("Profil", onCancel = onDismiss, onConfirm = { onSave(p.copy(name = name.trim(), goal = goal.trim())) })
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            NtSection {
                CellTextField(name, { name = it.take(Profile.NAME_MAX) }, "Nama panggilan", big = true, minHeight = 54)
                SectionDivider()
                CellTextField(goal, { goal = it.take(Profile.GOAL_MAX) }, "Tujuan yang lagi dikejar", singleLine = false, minHeight = 76)
            }
            NtSection(footer = "Notara tidak mengusulkan pengingat di antara jam tidur dan bangun.") {
                MinuteRow("Bangun", Icons.Rounded.WbSunny, p.wake, Profile.WAKE) { set(p.copy(wake = it)) }
                SectionDivider(56.dp)
                MinuteRow("Tidur", Icons.Rounded.Bedtime, p.sleep, Profile.SLEEP) { set(p.copy(sleep = it)) }
            }
            PageHeader("Aktivitas utama"); Chips { Activity.entries.forEach { a -> NtChip(a.label, p.activity == a, { set(p.copy(activity = if (p.activity == a) null else a)) }) } }
            PageHeader("Paling bertenaga"); Chips { Peak.entries.forEach { v -> NtChip(v.label, p.peak == v, { set(p.copy(peak = if (p.peak == v) null else v)) }) } }
            PageHeader("Notara dipakai untuk"); Chips { Purpose.entries.forEach { v -> NtChip(v.label, v in p.purposes, { set(p.copy(purposes = p.purposes.flip(v))) }) } }
            PageHeader("Yang ingin lebih baik"); Chips { Improve.entries.forEach { v -> NtChip(v.label, v in p.improve, { set(p.copy(improve = p.improve.flip(v))) }) } }
        }
    }
}

// ------------------------------------------------------------------ yang diingat

@Composable
private fun MemoryPage(vm: PersonalViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val c = Nt.colors
    val settings by vm.settings.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<PersonalViewModel.Fact?>(null) }
    var wiping by rememberSaveable { mutableStateOf(false) }
    LargeTitleScreen(title = "Yang diingat Notara", bottomPadding = bottomPadding, leading = { BackButton(onClick = onBack) }) {
        item(key = "switch") {
            NtSection(footer = "Hanya jam dan jumlah, dihitung dan disimpan di HP ini. Isi catatan, jurnal, dan Catatan rahasia tidak dibaca. Kalau dimatikan, tidak ada yang dihitung atau dicatat.") {
                NtRow("Belajar dari caraku memakai Notara", trailing = { NtSwitch(settings.learn, { on -> vm.setSettings { it.copy(learn = on) } }) }, onClick = { vm.setSettings { it.copy(learn = !it.learn) } })
            }
        }
        if (!settings.learn) return@LargeTitleScreen
        val facts = view?.facts
        item(key = "facts") {
            if (facts == null) Unit
            else if (facts.isEmpty()) EmptyState("Belum ada yang diingat", "Setelah kamu mencentang kebiasaan atau memakai timer fokus beberapa kali, jam yang biasa muncul di sini.")
            else NtSection(header = "Jam yang biasa") {
                facts.forEachIndexed { i, f ->
                    if (i > 0) SectionDivider()
                    NtRow(f.title, subtitle = memoryLine(f), value = when { f.memory?.enabled == false -> "Mati"; f.usual?.trusted == true -> StudyMath.clock(f.usual.minute); else -> null }, chevron = true, onClick = { open = f })
                }
            }
        }
        item(key = "wipe") { NtSection(footer = "Kebiasaan, catatan, dan riwayatnya tidak ikut terhapus. Notara hanya mulai belajar lagi dari sekarang.") { NtActionRow("Hapus semua ingatan", color = c.red) { wiping = true } } }
    }
    open?.let { f -> MemorySheet(f, vm) { open = null } }
    if (wiping) NtAlert(
        "Hapus semua ingatan?", "Jam yang sudah dipelajari dan dikoreksi hilang. Datamu yang lain tetap.", confirmText = "Hapus", destructive = true,
        onConfirm = { wiping = false; vm.forgetAll() }, onDismiss = { wiping = false }
    )
}

private fun memoryLine(f: PersonalViewModel.Fact): String {
    val u = f.usual
    return when {
        f.memory?.enabled == false -> "Tidak dipakai untuk saran"
        f.memory?.source == Memory.USER && f.memory.value.isNotEmpty() -> "Kamu yang menentukan"
        u == null -> "Belum ada data"
        !u.trusted -> "Belum ada pola yang jelas, baru ${u.samples} kali"
        else -> "Dari ${u.samples} kali terakhir"
    }
}

@Composable
private fun MemorySheet(f: PersonalViewModel.Fact, vm: PersonalViewModel, onDismiss: () -> Unit) {
    val c = Nt.colors
    val base = remember { com.notara.app.data.CalendarMath.startOfDay(System.currentTimeMillis()) }
    var minute by rememberSaveable { mutableStateOf(f.usual?.minute ?: (19 * 60)) }
    val on = f.memory?.enabled != false
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle(f.title, "Jam ini hanya dipakai untuk mengusulkan pengingat.")
        TimeWheels(base + minute * 60_000L, { minute = StudyMath.minuteOfDay(it) })
        Spacer(Modifier.height(12.dp))
        NtFilledButton("Pakai ${StudyMath.clock(minute)}", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) { vm.correct(f.key, minute); onDismiss() }
        NtSection(Modifier.padding(top = 8.dp, bottom = 24.dp)) {
            NtRow("Pakai untuk saran", trailing = { NtSwitch(on, { vm.enable(f.key, it); onDismiss() }) })
            SectionDivider()
            NtActionRow("Lupakan dan mulai dari awal", color = c.red) { vm.forget(f.key); onDismiss() }
        }
    }
}
