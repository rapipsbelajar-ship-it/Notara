package com.notara.app.ui

import com.notara.app.data.Look
import com.notara.app.ui.aurora.PageBox
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Activity
import com.notara.app.data.Avatar
import com.notara.app.data.Improve
import com.notara.app.data.Nudge
import com.notara.app.data.Peak
import com.notara.app.data.PlantMath
import com.notara.app.data.Profile
import com.notara.app.data.Purpose
import com.notara.app.data.SetupPlan
import com.notara.app.data.StarterHabit
import com.notara.app.data.StudyMath
import com.notara.app.data.ThemeMode
import com.notara.app.data.TodayPart
import com.notara.app.features.Extras
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.TimeWheels
import kotlinx.coroutines.launch

private enum class Step { NAME, USE, GROW, DAY, CALM, PARTS, DONE }

/**
 * Perkenalan (v3.0). Semua pertanyaan boleh dilewati, jawabannya bisa diubah di Profil, dan tidak ada
 * yang dijalankan sebelum ringkasannya disetujui. [fresh] = pemasangan baru; pengguna lama tidak
 * melihat sambutan, dan susunan Hari ini miliknya tidak diubah kecuali diminta.
 */
@Composable
fun SetupScreen(vm: AppViewModel, personal: PersonalViewModel, today: TodayViewModel, cloud: CloudViewModel, fresh: Boolean, onRestore: () -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saved by personal.profile.collectAsStateWithLifecycle()
    val avatar by personal.avatar.collectAsStateWithLifecycle()
    val existing by personal.habitNames.collectAsStateWithLifecycle()
    val theme by vm.themeMode.collectAsStateWithLifecycle()
    val look by vm.look.collectAsStateWithLifecycle()
    val layout = remember { today.layout.value }

    var step by rememberSaveable { mutableIntStateOf(if (fresh) -1 else 0) }
    // Jawaban disimpan sebagai teks, jadi selamat dari putar layar dan aplikasi yang dibuang sistem.
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    var habitsText by rememberSaveable { mutableStateOf("") }
    var partsText by rememberSaveable { mutableStateOf<String?>(null) }
    var reorder by rememberSaveable { mutableStateOf(fresh) }
    var saving by remember { mutableStateOf(false) }
    val p = remember(draft, saved) { draft?.let(Profile::decode) ?: saved }
    fun set(change: Profile) { draft = change.encode() }
    val habits = remember(habitsText) { habitsText.split(',').mapNotNull { n -> StarterHabit.entries.firstOrNull { it.name == n } }.toSet() }
    val parts = remember(partsText, p) {
        partsText?.split(',')?.mapNotNull { n -> TodayPart.entries.firstOrNull { it.name == n } }?.toSet()
            ?: if (fresh) SetupPlan.suggestedParts(p) else TodayPart.entries.filter { it !in layout.hidden && (it != TodayPart.STUDY || Extras.study(context)) }.toSet()
    }
    val plan = remember(p, habits, parts) { SetupPlan.of(p, habits, parts) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) personal.setPhoto(uri) }

    fun back() { if (step > (if (fresh) -1 else 0)) step-- else if (!fresh) onClose() }
    BackHandler(enabled = !fresh || step >= 0) { back() }
    fun finish() {
        if (saving) return
        saving = true
        personal.finishSetup(p, plan, reorder, today::setLayout, onClose)
    }

    val cloudJob by cloud.job.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var found by rememberSaveable { mutableStateOf(false) }
    (cloudJob as? CloudJob.Failed)?.let { com.notara.app.ui.kit.NtAlert("Belum tersambung", it.message, confirmText = "Mengerti", dismissText = "Tutup", onConfirm = cloud::clearJob, onDismiss = cloud::clearJob) }
    if (found) com.notara.app.ui.kit.NtAlert(
        "Ada backup di Drive", cloud.versions.value?.firstOrNull()?.let { "Yang terbaru dari ${Fmt.date(it.createdAt)}" + (if (it.counts.isBlank()) "" else ", berisi ${it.counts}") + ". Mau dipulihkan ke HP ini?" },
        confirmText = "Lihat backup", dismissText = "Mulai baru", onConfirm = { found = false; onRestore() }, onDismiss = { found = false; step = 0 }
    )

    val c = Nt.colors
    PageBox { BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        val roomy = maxHeight >= 620.dp
        val height = maxHeight
        if (step < 0) Welcome(
            if (height < 480.dp) 150.dp else if (roomy) 300.dp else 200.dp, google = cloud.configured, busy = cloudJob !is CloudJob.Idle && cloudJob !is CloudJob.Failed,
            onGoogle = {
                (context as? android.app.Activity)?.let { a ->
                    cloud.signIn(a) { who ->
                        if (p.name.isBlank() && who.name.isNotBlank()) set(p.copy(name = who.name.take(Profile.NAME_MAX)))
                        // Kalau sudah ada backup di Drive, tawarkan dulu sebelum memperkenalkan dari nol.
                        cloud.askDrive { scope.launch { cloud.loadVersions(); if (cloud.versions.value.isNullOrEmpty()) step = 0 else found = true } }
                    }
                }
            },
            onStart = { step = 0 }, onSkip = onClose, onRestore = onRestore
        )
        else Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.AutoMirrored.Rounded.ArrowBack, if (step == 0 && !fresh) "Tutup" else "Kembali") { back() }
                StemProgress(
                    (step + 1) / Step.entries.size.toFloat(), Modifier.weight(1f).padding(horizontal = 10.dp), steps = Step.entries.size,
                    description = "Langkah ${step + 1} dari ${Step.entries.size}"
                )
                if (step < Step.DONE.ordinal) BarTextButton("Lewati", color = c.secondaryLabel) { step++ } else Spacer(Modifier.width(64.dp))
            }
            AnimatedContent(
                step, Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(Nt.motion.move()) { it / 5 * dir } + fadeIn(Nt.motion.move())) togetherWith (slideOutHorizontally(Nt.motion.move()) { -it / 5 * dir } + fadeOut(Nt.motion.quick())) using SizeTransform(clip = false)
                }, label = "step"
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 560.dp)) {
                        when (Step.entries[s]) {
                            Step.NAME -> NameStep(p, avatar, ::set, personal::setAvatar) { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            Step.USE -> UseStep(p, ::set)
                            Step.GROW -> GrowStep(p, habits, existing, ::set) { habitsText = it.sorted().joinToString(",") { h -> h.name } }
                            Step.DAY -> DayStep(p, ::set)
                            Step.CALM -> CalmStep(p, theme, look, ::set) { l, t -> vm.setLook(l); if (t != null) vm.setThemeMode(t) }
                            Step.PARTS -> PartsStep(parts, fresh, reorder, { reorder = it }) { partsText = it.joinToString(",") { t -> t.name } }
                            Step.DONE -> DoneStep(p, avatar, plan, existing, reorder, theme, look) { step = it.ordinal }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 8.dp, bottom = 14.dp), horizontalArrangement = Arrangement.Center) {
                val last = step == Step.DONE.ordinal
                NtFilledButton(if (last) (if (fresh) "Mulai pakai Notara" else "Simpan") else "Lanjut", Modifier.widthIn(max = 560.dp).fillMaxWidth(), enabled = !saving) { if (last) finish() else step++ }
            }
        }
    } }
}

@Composable
private fun Welcome(plantHeight: androidx.compose.ui.unit.Dp, google: Boolean, busy: Boolean, onGoogle: () -> Unit, onStart: () -> Unit, onSkip: () -> Unit, onRestore: () -> Unit) {
    val c = Nt.colors
    // Tumbuh dari tunas sampai berbunga saat layar terbuka; setelah itu hanya bergoyang pelan.
    var grown by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { grown = true }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Nt.space.page), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        PlantCanvas(
            species = 0, growth = if (grown) 0.8f else 0.05f, stage = if (grown) 5 else 1, wilt = 0,
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(plantHeight).clip(Nt.shape.large), scene = true, tappable = true
        )
        Spacer(Modifier.height(26.dp))
        Text("Selamat datang di Notara", style = MaterialTheme.typography.displaySmall, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(10.dp))
        Text(
            "Catatan, jadwal, uang, dan kebiasaanmu tumbuh di satu tempat. Semuanya tersimpan di HP ini, terenkripsi, dan jalan tanpa internet.",
            fontSize = Nt.size.body, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp)
        )
        Spacer(Modifier.height(28.dp))
        NtFilledButton("Kenalan sebentar", Modifier.widthIn(max = 420.dp).fillMaxWidth(), onClick = onStart)
        Spacer(Modifier.height(8.dp))
        // Tombol Google hanya ada kalau Client ID-nya memang sudah dipasang.
        if (google) {
            NtFilledButton(if (busy) "Menghubungi Google…" else "Lanjutkan dengan Google", Modifier.widthIn(max = 420.dp).fillMaxWidth(), quiet = true, enabled = !busy, onClick = onGoogle)
            Spacer(Modifier.height(8.dp))
        }
        NtFilledButton(if (google) "Gunakan tanpa akun" else "Langsung pakai", Modifier.widthIn(max = 420.dp).fillMaxWidth(), quiet = true, onClick = onSkip)
        BarTextButton("Aku punya backup", Modifier.padding(top = 6.dp), color = c.secondaryLabel, onClick = onRestore)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Ask(title: String, hint: String) {
    Text(title, style = MaterialTheme.typography.displaySmall, color = Nt.colors.label, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 14.dp).semantics { heading() })
    Text(hint, fontSize = Nt.size.body, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 6.dp, bottom = 6.dp))
}

@Composable
private fun Small(text: String) = Text(text, style = Nt.text.own, color = Nt.colors.label, modifier = Modifier.padding(start = Nt.space.page, end = Nt.space.page, top = 22.dp, bottom = 8.dp).semantics { heading() })

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
) { content() }

private fun <T> Set<T>.flip(v: T): Set<T> = if (v in this) this - v else this + v

@Composable
private fun ColumnScope.NameStep(p: Profile, avatar: Avatar, onChange: (Profile) -> Unit, onAvatar: (Avatar) -> Unit, onGallery: () -> Unit) {
    Ask("Kamu mau dipanggil siapa?", "Dipakai untuk menyapa. Tidak dikirim ke mana pun.")
    NtSection(Modifier.padding(top = 10.dp)) { CellTextField(p.name, { onChange(p.copy(name = it.take(Profile.NAME_MAX))) }, "Nama panggilan", big = true, minHeight = 56) }
    Small("Gambar profil")
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.Center) { AvatarView(avatar, 112.dp) }
    AvatarChoices(avatar, onAvatar, onGallery)
}

@Composable
private fun ColumnScope.UseStep(p: Profile, onChange: (Profile) -> Unit) {
    Ask("Sehari-hari kamu", "Supaya template dan halaman depannya pas.")
    Spacer(Modifier.height(8.dp))
    Chips { Activity.entries.forEach { a -> NtChip(a.label, p.activity == a, { onChange(p.copy(activity = if (p.activity == a) null else a)) }) } }
    Small("Notara buat apa saja?")
    Chips { Purpose.entries.forEach { v -> NtChip(v.label, v in p.purposes, { onChange(p.copy(purposes = p.purposes.flip(v))) }) } }
    Small("Ada tujuan yang lagi dikejar?")
    NtSection { CellTextField(p.goal, { onChange(p.copy(goal = it.take(Profile.GOAL_MAX))) }, "Misalnya lulus ujian masuk, atau nabung buat laptop", singleLine = false, minHeight = 84) }
}

@Composable
private fun ColumnScope.GrowStep(p: Profile, habits: Set<StarterHabit>, existing: Set<String>, onChange: (Profile) -> Unit, onHabits: (Set<StarterHabit>) -> Unit) {
    Ask("Mau mulai dari kebiasaan apa?", "Pilih yang ringan dulu. Satu sudah cukup.")
    Spacer(Modifier.height(8.dp))
    Chips {
        StarterHabit.entries.forEach { h ->
            if (h.label.lowercase() !in existing) NtChip(h.label, h in habits, { onHabits(habits.flip(h)) }, icon = habitIcon(h.icon))
        }
    }
    Small("Yang ingin lebih baik")
    Chips { Improve.entries.forEach { v -> NtChip(v.label, v in p.improve, { onChange(p.copy(improve = p.improve.flip(v))) }) } }
}

/** Baris jam: diketuk, rodanya terbuka di bawahnya. */
@Composable
internal fun MinuteRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, minute: Int?, default: Int, empty: String = "Belum diisi", onChange: (Int?) -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    NtRow(
        title, icon = icon, value = minute?.let(StudyMath::clock) ?: empty,
        onClick = { open = !open; if (open && minute == null) onChange(default) }
    )
    AnimatedVisibility(open, enter = expandVertically(Nt.motion.move()) + fadeIn(), exit = shrinkVertically(Nt.motion.move()) + fadeOut()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val base = remember { com.notara.app.data.CalendarMath.startOfDay(System.currentTimeMillis()) }
            TimeWheels(base + (minute ?: default) * 60_000L, { onChange(StudyMath.minuteOfDay(it)) })
            BarTextButton("Kosongkan", color = Nt.colors.secondaryLabel) { open = false; onChange(null) }
        }
    }
}

@Composable
private fun ColumnScope.DayStep(p: Profile, onChange: (Profile) -> Unit) {
    Ask("Ritme harimu", "Notara tidak akan mengusulkan pengingat saat kamu tidur.")
    NtSection(Modifier.padding(top = 10.dp)) {
        MinuteRow("Bangun", Icons.Rounded.WbSunny, p.wake, Profile.WAKE) { onChange(p.copy(wake = it)) }
        SectionDivider(56.dp)
        MinuteRow("Tidur", Icons.Rounded.Bedtime, p.sleep, Profile.SLEEP) { onChange(p.copy(sleep = it)) }
    }
    Small("Paling bertenaga saat")
    Chips { Peak.entries.forEach { v -> NtChip("${v.label}, ${v.hint}", p.peak == v, { onChange(p.copy(peak = if (p.peak == v) null else v)) }) } }
}

@Composable
private fun ColumnScope.CalmStep(p: Profile, theme: ThemeMode, look: Look, onChange: (Profile) -> Unit, onLook: (Look, ThemeMode?) -> Unit) {
    Ask("Pengingat dan tampilan", "Keduanya bisa diganti kapan saja.")
    Spacer(Modifier.height(10.dp))
    NtSection {
        Nudge.entries.forEachIndexed { i, n ->
            if (i > 0) SectionDivider()
            NtRow(n.label, subtitle = n.hint, trailing = { com.notara.app.ui.kit.CheckCircle(p.nudge == n, null) }, onClick = { onChange(p.copy(nudge = n)) })
        }
    }
    Small("Tampilan")
    // Cahaya, atau gaya Daun yang bisa terang, gelap, atau ikut HP.
    val modes = listOf(null, ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)
    NtSegmented(
        listOf("Cahaya", "Terang", "Gelap", "Ikut HP"), if (look == Look.AURORA) 0 else modes.indexOf(theme),
        { onLook(if (it == 0) Look.AURORA else Look.BOTANI, modes[it]) }, Modifier.padding(horizontal = Nt.space.page)
    )
}

@Composable
private fun ColumnScope.PartsStep(parts: Set<TodayPart>, fresh: Boolean, reorder: Boolean, onReorder: (Boolean) -> Unit, onChange: (Set<TodayPart>) -> Unit) {
    Ask("Yang tampil di Hari ini", "Yang dimatikan hanya tersembunyi dari halaman depan.")
    NtSection(Modifier.padding(top = 10.dp)) {
        listOf(TodayPart.HABITS, TodayPart.STUDY, TodayPart.MOOD, TodayPart.MONEY, TodayPart.PLANT).forEachIndexed { i, t ->
            if (i > 0) SectionDivider()
            NtRow(t.label, subtitle = t.hint, trailing = { NtSwitch(t in parts, { onChange(parts.flip(t)) }) }, onClick = { onChange(parts.flip(t)) })
        }
    }
    if (!fresh) NtSection(footer = "Kalau mati, urutan yang sudah kamu atur tetap dipakai.") {
        NtRow("Urutkan ulang dari jawabanku", trailing = { NtSwitch(reorder, onReorder) }, onClick = { onReorder(!reorder) })
    }
}

@Composable
private fun ColumnScope.DoneStep(p: Profile, avatar: Avatar, plan: SetupPlan, existing: Set<String>, reorder: Boolean, theme: ThemeMode, look: Look, onEdit: (Step) -> Unit) {
    val name = p.firstName
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.Center) { AvatarView(avatar, 96.dp) }
    Text(
        if (name.isEmpty()) "Siap dipakai" else "Siap, $name", style = MaterialTheme.typography.displaySmall, color = Nt.colors.label, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 12.dp).semantics { heading() }
    )
    Text("Ini yang akan disiapkan. Ketuk baris untuk mengubahnya.", fontSize = Nt.size.body, color = Nt.colors.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 6.dp, bottom = 12.dp))
    val new = plan.habits.filter { it.first.label.lowercase() !in existing }
    NtSection {
        val about = listOfNotNull(p.activity?.label, p.purposes.sorted().joinToString(", ") { it.label.lowercase() }.ifEmpty { null })
        NtRow("Tentang kamu", subtitle = about.joinToString(", ").ifEmpty { "Belum diisi" }, chevron = true, onClick = { onEdit(Step.USE) })
        SectionDivider()
        NtRow(
            "Kebiasaan baru", chevron = true, onClick = { onEdit(Step.GROW) },
            subtitle = if (new.isEmpty()) "Belum ada" else new.joinToString("\n") { (h, m) -> h.label + if (m == null) "" else ", diingatkan ${StudyMath.clock(m)}" }
        )
        SectionDivider()
        val rhythm = listOfNotNull(p.wake?.let { "bangun ${StudyMath.clock(it)}" }, p.sleep?.let { "tidur ${StudyMath.clock(it)}" }, p.peak?.let { "bertenaga di ${it.label.lowercase()} hari" })
        NtRow("Ritme harian", subtitle = rhythm.joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { "Belum diisi" }, chevron = true, onClick = { onEdit(Step.DAY) })
        SectionDivider()
        NtRow("Tampilan", value = if (look == Look.AURORA) look.label else when (theme) { ThemeMode.LIGHT -> "Terang"; ThemeMode.DARK -> "Gelap"; ThemeMode.SYSTEM -> "Ikut HP" }, chevron = true, onClick = { onEdit(Step.CALM) })
        SectionDivider()
        NtRow(
            "Hari ini", chevron = true, onClick = { onEdit(Step.PARTS) },
            subtitle = if (reorder) plan.layout.visible.filter { it != TodayPart.PLANT }.joinToString(", ") { it.label } else "Urutanmu tetap, " + (TodayPart.entries - plan.layout.hidden).size + " bagian tampil"
        )
    }
}
