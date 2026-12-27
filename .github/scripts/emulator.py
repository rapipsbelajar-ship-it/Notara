"""Tes APK rilis di emulator Android sungguhan (GitHub Actions): naik dari versi lama, jurnal, PDF asli, dan notifikasi.

Dijalankan oleh .github/workflows/emulator.yml. Semua langkah dilakukan lewat adb seperti orang memakai HP, dan tiap
langkah difoto. Yang gagal ditulis GAGAL, lalu tesnya tetap lanjut supaya semua masalah kelihatan sekaligus.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta
from pathlib import Path

PKG = "com.notara.app"
OUT = Path("/tmp/emu")
OUT.mkdir(exist_ok=True)
failed: list[str] = []
VERSION = "3.3"
OLD = "3.2"
OLD_PAGE = "Jurnal lama sebelum naik versi"
LETTER = "Rahasia untuk aku minggu depan"
# Persis seperti ikon Notara ditekan di layar utama.
ICON = f"-a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n {PKG}/.MainActivity"


def adb(*args: str, timeout: int = 60) -> str:
    try:
        r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
        return (r.stdout + r.stderr).decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


def sh(command: str, timeout: int = 60) -> str:
    return adb("shell", command, timeout=timeout)


def nodes():
    for _ in range(4):
        sh("uiautomator dump /sdcard/w.xml", 40)
        raw = subprocess.run(["adb", "exec-out", "cat", "/sdcard/w.xml"], capture_output=True, timeout=30).stdout
        try:
            return [n for n in ET.fromstring(raw).iter("node")]
        except ET.ParseError:
            time.sleep(1)
    return []


def find(label: str, exact: bool = True, last: bool = False):
    hits = []
    for n in nodes():
        for v in (n.get("text") or "", n.get("content-desc") or ""):
            if v == label or (not exact and label.lower() in v.lower()):
                hits.append(n)
                break
    return (hits[-1] if last else hits[0]) if hits else None


def spot(n):
    a, b, c, d = map(int, re.findall(r"-?\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2


def tap(label: str, exact: bool = True, wait: float = 1.5, tries: int = 3, last: bool = False) -> bool:
    for _ in range(tries):
        n = find(label, exact, last)
        if n is not None:
            x, y = spot(n)
            sh(f"input tap {x} {y}")
            time.sleep(wait)
            return True
        time.sleep(1.5)
    print(f"TIDAK KETEMU {label!r}; yang terlihat: {seen()[:40]}")
    return False


def look(label: str, swipes: int = 5):
    """Cari sambil menggulir ke bawah, seperti orang mencari sesuatu di halaman yang panjang."""
    for i in range(swipes + 1):
        n = find(label, exact=False)
        if n is not None:
            return n
        if i < swipes:
            sh("input swipe 360 1150 360 750 900")
            time.sleep(0.6)
    return None


def all_seen(labels, swipes: int = 7) -> list[str]:
    """Mana saja dari [labels] yang tidak pernah terlihat selama digulir pelan dari atas ke bawah."""
    for _ in range(4):
        sh("input swipe 360 600 360 1400 200")
    left = list(labels)
    for _ in range(swipes):
        text = " | ".join(seen())
        left = [v for v in left if v not in text]
        if not left:
            break
        sh("input swipe 360 1150 360 750 900")
        time.sleep(0.6)
    return left


def seen() -> list[str]:
    out = []
    for n in nodes():
        for v in (n.get("text"), n.get("content-desc")):
            if v and v not in out:
                out.append(v)
    return out


def shot(name: str) -> None:
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout
    (OUT / f"{name}.png").write_bytes(data)


def check(name: str, ok: bool, detail: str = "") -> bool:
    print(("LULUS " if ok else "GAGAL ") + name + (f" ({detail})" if detail else ""), flush=True)
    if not ok and "device" not in adb("get-state").split():
        print("EMULATORNYA MATI. Hasil sesudah ini bukan tentang Notara, jadi tesnya dihentikan.", flush=True)
        log = Path("/tmp/emulator.log")
        if log.exists():
            print("\n".join("  emulator: " + l[:300] for l in log.read_text(errors="replace").splitlines()[-25:]), flush=True)
        for cmd in ("free -m", "sudo dmesg | tail -15", "ps aux --sort=-rss | head -5 | cut -c1-160", "tail -40 /tmp/emu/logcat.txt | cut -c1-220"):
            print(f"  $ {cmd}\n" + subprocess.run(cmd, shell=True, capture_output=True, text=True, errors="replace").stdout, flush=True)
        sys.exit(2)
    if not ok:
        failed.append(name)
        print("  terlihat:", seen()[:50], flush=True)
    return ok


def crashes() -> str:
    log = adb("logcat", "-b", "crash", "-d")
    return log if PKG in log else ""


def notes_from_app() -> str:
    """Catatan masalah yang ditulis Notara sendiri, ditambah keluhan Android tentangnya."""
    own = sh(f"tail -c 3000 /data/data/{PKG}/files/*log* /data/data/{PKG}/files/*/*log* 2>/dev/null")
    return own + "\n--\n" + "\n".join(l for l in adb("logcat", "-d").splitlines() if re.search(r"notara|UriGrants|MediaProvider|PdfRenderer", l, re.I))[-3500:]


def launch(screen: int | None = None) -> int:
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    r = sh(f"am start -W {ICON}", 90)
    time.sleep(3)
    m = re.search(r"TotalTime: (\d+)", r)
    return int(m.group(1)) if m else -1


def cold(label: str) -> None:
    times = [launch() for _ in range(5)]
    mem = re.search(r"TOTAL PSS:\s+(\d+)", sh(f"dumpsys meminfo {PKG}"))
    print(f"UKUR buka dari nol {label}: {sorted(times)[2]} ms (tengah dari {times}), memori {int(mem.group(1)) // 1024 if mem else '?'} MB", flush=True)


def start(extra: str) -> str:
    """Kirim intent ke Notara yang sedang terbuka, seperti dari notifikasi atau aplikasi lain."""
    return sh(f"am start -f 0x24000000 -n {PKG}/.MainActivity {extra}")


def share(uri: str, mime: str) -> None:
    """Bagikan berkas ke Notara. Dijalankan sebagai pengguna shell: Android melarang root memberi izin baca berkas."""
    print(sh(f"su 2000 am start -f 0x24000001 -a android.intent.action.SEND -d {uri} -t {mime} --eu android.intent.extra.STREAM {uri} -n {PKG}/.MainActivity").strip())


def write(text: str) -> None:
    sh("input text '" + text.replace(" ", "%s") + "'")
    time.sleep(1)


def fill(index: int, *lines: str) -> None:
    """Ketuk kolom isian ke-[index] dari atas, lalu ketik. Contoh isiannya tidak terbaca uiautomator, jadi dicari dari letaknya."""
    boxes = sorted((spot(n) for n in nodes() if n.get("class") == "android.widget.EditText"), key=lambda p: p[1])
    if index >= len(boxes):
        print(f"TIDAK ADA kolom ke-{index}; yang ada {boxes}")
        return
    sh(f"input tap {boxes[index][0]} {boxes[index][1]}")
    time.sleep(1)
    for i, line in enumerate(lines):
        if i:
            sh("input keyevent 66")
        write(line)


def allow() -> None:
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    sh(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow")


def pdf(path: Path, pages: int) -> None:
    """PDF kecil yang sah, ditulis tanpa pustaka."""
    objs = ["<< /Type /Catalog /Pages 2 0 R >>", "", "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
    kids = []
    for i in range(pages):
        body = f"BT /F1 30 Tf 60 740 Td (Bab {i + 1}. Sel dan jaringan) Tj ET BT /F1 15 Tf 60 700 Td (Osmosis: perpindahan air melewati membran.) Tj ET 0.5 0.7 0.5 rg 160 300 260 200 re f"
        objs.append(f"<< /Length {len(body)} >>\nstream\n{body}\nendstream")
        objs.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents {len(objs)} 0 R >>")
        kids.append(f"{len(objs)} 0 R")
    objs[1] = f"<< /Type /Pages /Kids [{' '.join(kids)}] /Count {pages} >>"
    out, at = b"%PDF-1.4\n", []
    for i, o in enumerate(objs):
        at.append(len(out))
        out += f"{i + 1} 0 obj\n{o}\nendobj\n".encode()
    start = len(out)
    out += f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode() + b"".join(f"{a:010d} 00000 n \n".encode() for a in at)
    out += f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R >>\nstartxref\n{start}\n%%EOF\n".encode()
    path.write_bytes(out)


def install_old(old: str) -> None:
    """Versi lama dengan satu catatan, dua curhatan, dan pemblokir yang dibuka lewat push up."""
    check("pasang versi lama", "Success" in adb("install", "-g", old, timeout=180))
    allow()
    launch()
    if not tap("Langsung pakai", tries=2):
        tap("Gunakan tanpa akun")
    time.sleep(2)
    shot("01-lama-hari-ini")
    tap("Catatan")
    tap("Catatan baru")
    time.sleep(3)
    write("Catatan dari versi lama")
    sh("input keyevent 66")
    time.sleep(1.5)
    write("Isi ini harus tetap ada setelah naik versi")
    shot("02-lama-menulis")
    tap("Selesai")
    sh("input keyevent 4")
    time.sleep(1)
    shot("03-lama-daftar")
    check("catatan dibuat di versi lama", find("Catatan dari versi lama", exact=False) is not None)
    start("--ei open_tab 6")
    time.sleep(2)
    tap("Hari sebelumnya")
    time.sleep(1)
    tap("Sedih")
    time.sleep(2)
    if find("Simpan curhatan") is not None:
        tap("Simpan curhatan")
        time.sleep(3)
    start("--ei open_tab 6")
    time.sleep(2)
    if find("Hari berikutnya") is not None:
        tap("Hari berikutnya")
    tap("Tulis curhatan", last=True)
    time.sleep(2)
    write(OLD_PAGE)
    tap("Selesai")
    time.sleep(1.5)
    tap("Simpan curhatan")
    time.sleep(3)
    start("--ei open_tab 6")
    time.sleep(2)
    shot("04-lama-jurnal")
    check("jurnal ditulis di versi lama", look(OLD_PAGE) is not None)
    # Pemblokir menyala dengan push up, seperti pengaturan yang disimpan 3.1.
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    put_prefs("notara_guard", {"blocker_on": True, "unlock_method": "PUSHUP", "pushup_target": 25})


def put_prefs(name: str, values: dict) -> None:
    """Tulis pengaturan langsung ke berkasnya. Hanya saat aplikasinya mati; pemilik berkasnya dipertahankan."""
    path = f"{DATA}/shared_prefs/{name}.xml"
    raw = sh(f"cat {path} 2>/dev/null")
    root = ET.fromstring(raw) if "<map" in raw else ET.Element("map")
    for key, value in values.items():
        for n in [n for n in root if n.get("name") == key]:
            root.remove(n)
        if value is None:
            continue
        if isinstance(value, bool):
            ET.SubElement(root, "boolean", name=key, value="true" if value else "false")
        elif isinstance(value, int):
            ET.SubElement(root, "int", name=key, value=str(value))
        else:
            ET.SubElement(root, "string", name=key).text = value
    local = Path("/tmp/prefs.xml")
    local.write_bytes(b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + ET.tostring(root))
    adb("push", str(local), "/data/local/tmp/prefs.xml")
    owner = sh(f"stat -c %U:%G {DATA}/shared_prefs").strip()
    sh(f"cat /data/local/tmp/prefs.xml > {path}; chown {owner} {path}; chmod 660 {path}; restorecon {path}")


def get_prefs(name: str) -> dict:
    raw = sh(f"cat {DATA}/shared_prefs/{name}.xml 2>/dev/null")
    return {n.get("name"): (n.text or "") if n.tag == "string" else n.get("value") for n in ET.fromstring(raw)} if "<map" in raw else {}


def install_new(new: str) -> None:
    sh(f"am force-stop {PKG}")
    adb("logcat", "-b", "crash", "-c")
    check(f"{VERSION} terpasang menimpa versi lama", "Success" in adb("install", "-r", "-g", new, timeout=180))
    info = sh(f"dumpsys package {PKG} | grep -E 'versionName|versionCode'")
    check(f"versinya {VERSION}", f"versionName={VERSION}" in info, info.strip().replace("\n", " "))
    allow()


def footprint(label: str) -> None:
    """Tempat yang dipakai aplikasinya sendiri, tanpa data: APK dan pustaka yang dibongkar Android."""
    folder = sh(f"dirname $(pm path {PKG} | head -1 | cut -d: -f2)").strip()
    apk = sh(f"du -sk {folder}/*.apk").split()
    libs = sh(f"du -sk {folder}/lib").split()
    kb = [int(v[0]) if v and v[0].isdigit() else 0 for v in (apk, libs)]
    print(f"UKUR tempat terpasang {label}: {sum(kb) / 1000:.1f} MB (APK {kb[0] / 1000:.1f}, pustaka {kb[1] / 1000:.1f})", flush=True)


def upgrade(old: str, new: str) -> None:
    install_old(old)
    footprint(OLD)
    cold(OLD)
    install_new(new)
    footprint(VERSION)
    cold(VERSION)
    time.sleep(3)
    shot("10-baru-hari-ini")
    check("aplikasi tidak tertutup sendiri", not crashes(), crashes()[:1500])
    tap("Catatan")
    shot("11-baru-catatan")
    if check("catatan lama masih ada", find("Catatan dari versi lama", exact=False) is not None):
        tap("Catatan dari versi lama", exact=False)
        time.sleep(1)
        shot("12-baru-isi")
        check("isi catatan lama utuh", find("Isi ini harus tetap ada setelah naik versi", exact=False) is not None)
        sh("input keyevent 4")
        time.sleep(1)
    tap("Catatan baru")
    time.sleep(3)
    write("Ditulis di versi baru")
    sh("input keyevent 66")
    time.sleep(1.5)
    line = "Kalimat ini diketik cepat dan harus utuh sampai titik."
    write(line)
    time.sleep(1.5)
    shot("12b-baru-menulis")
    tap("Selesai")
    sh("input keyevent 4")
    time.sleep(1.5)
    shot("12c-baru-daftar")
    check("catatan baru tersimpan utuh", find(line, exact=False) is not None)
    start("--ei open_tab 4")
    time.sleep(3)
    shot("13-pengaturan")
    check("database terenkripsi di HP", find("Database tidak terenkripsi") is None and find("Pengaturan") is not None)


# ------------------------------------------------------------ v3.2: membuka database

DATA = f"/data/data/{PKG}"
DB = f"{DATA}/databases/notara-secure.db"
KEEP = "/data/local/tmp/simpanan"


def journal_log() -> str:
    return sh(f"cat {DATA}/files/notara_diagnostic.log 2>/dev/null")


def content_time(window: float = 14, keep: str = "") -> float:
    """
    Detik dari ikon ditekan sampai isi layarnya tidak berubah lagi, dari foto layar beruntun. Jendelanya harus panjang: di 3.1 isi
    terakhirnya kadang baru datang sesudah 8 detik, dan jendela 8 detik mengira halaman yang belum lengkap sudah selesai.
    """
    sh(f"am force-stop {PKG}")
    sh("input keyevent 3")
    time.sleep(2)
    frames = []
    subprocess.Popen(["adb", "shell", f"am start {ICON}"], stdout=subprocess.DEVNULL)
    t0 = time.monotonic()
    while time.monotonic() - t0 < window:
        t = time.monotonic() - t0
        raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=30).stdout
        frames.append((t, raw[720 * 4 * 70:720 * 4 * 1500:389]))
    end = frames[-1][1]
    done = frames[-1][0]
    for t, f in reversed(frames):
        if len(f) != len(end) or sum(x != y for x, y in zip(f, end)) > len(end) * 0.004:
            break
        done = t
    if keep:
        shot(keep)
    return done


def timeline(label: str) -> None:
    """Satu pembukaan dari nol, dibedah: kapan layarnya berubah, dan apa yang dikerjakan Notara di saat itu."""
    from PIL import Image
    sh(f"am force-stop {PKG}")
    sh("input keyevent 3")
    time.sleep(2)
    adb("logcat", "-c")
    ahead = float(sh("date +%s.%N").strip()) - time.time()
    begin = time.time()
    subprocess.Popen(["adb", "shell", f"am start {ICON}"], stdout=subprocess.DEVNULL)
    last, k = b"", 0
    while time.time() - begin < 9:
        t = time.time() - begin
        raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=30).stdout
        part = raw[720 * 4 * 70:720 * 4 * 1500:389]
        moved = 1.0 if len(part) != len(last) else sum(x != y for x, y in zip(part, last)) / max(1, len(part))
        if moved > 0.004:
            print(f"  layar berubah {moved * 100:5.1f}% di {t:.2f} detik", flush=True)
            Image.frombytes("RGBA", (720, 1600), raw[-720 * 1600 * 4:]).convert("RGB").save(OUT / f"75-{label}-{int(t * 1000):05d}.png")
        last, k = part, k + 1
    print(f"  {k} foto dalam 9 detik")
    words = r"keying operation|Displayed|START u0.*notara|Choreographer|Skipped|Davey|GC freed|PRAGMA|notara"
    for line in adb("logcat", "-d", "-v", "epoch").splitlines():
        m = re.match(r"\s*(\d+\.\d+)\s+(\d+)\s+(\d+) \w (.*)", line)
        if m and re.search(words, line, re.I):
            print(f"  {float(m.group(1)) - ahead - begin:6.2f} thread {m.group(3)} {m.group(4)[:150]}")
    print(journal_log()[-500:])


def anatomy(old: str, new: str) -> None:
    """
    Berapa lama sampai isinya lengkap, versi lama dan baru di mesin yang sama. Diukur dua kali: dengan animasi HP mati
    (murni waktu membuka) dan menyala (dengan pembuka gaya Cahaya). Cahaya di latar dibuat diam, karena yang dicari
    adalah saat layarnya berhenti berubah.
    """
    baseline33 = os.environ.get("NOTARA_BASELINE33", "false").lower() == "true"
    baseline_label = "3.3-baseline" if baseline33 else OLD
    candidate_label = "3.4-preview" if baseline33 else VERSION

    def five(label: str, scale: int) -> float:
        sh(f"settings put global animator_duration_scale {scale}")
        got = [round(content_time(12, keep=f"76-{label.replace(' ', '-')}-{scale}-{i}"), 2) for i in range(5)]
        print(f"UKUR isi lengkap {label}, animasi HP {'menyala' if scale else 'mati'}: {sorted(got)[2]} detik (tengah dari {got})", flush=True)
        print("  gambar di pembukaan terakhir:", " ; ".join(l.strip() for l in sh(f"dumpsys gfxinfo {PKG}").splitlines() if re.search(r"Total frames|50th|90th|99th|Slow", l)), flush=True)
        return sorted(got)[2]
    install_old(old)
    launch()
    learned()
    if baseline33:
        sh(f"am force-stop {PKG}")
        put_prefs("notara_prefs", {"moving_light": False, "look": "AURORA"})
        cold(baseline_label)
    before = {s: five(baseline_label, s) for s in (0, 1)}
    sh("settings put global animator_duration_scale 1")
    if not baseline33: timeline("lama")
    install_new(new)
    launch()
    sh(f"am force-stop {PKG}")
    put_prefs("notara_prefs", {"moving_light": False})
    if baseline33: cold(candidate_label)
    after = {s: five(candidate_label, s) for s in (0, 1)}
    sh(f"am force-stop {PKG}")
    put_prefs("notara_prefs", {"look": "BOTANI"})
    plain = five(f"{VERSION} gaya Daun", 0)
    sh(f"am force-stop {PKG}")
    put_prefs("notara_prefs", {"look": "AURORA"})
    print(f"UKUR selisih gambar gaya Cahaya: {after[0] - plain:.2f} detik di emulator tanpa GPU", flush=True)
    sh("settings put global animator_duration_scale 1")
    if not baseline33: timeline("baru")
    sh("settings put global animator_duration_scale 0")
    for scale in (0, 1):
        improvement = (before[scale] - after[scale]) / max(before[scale], .01) * 100
        print(f"UKUR perubahan startup skala animasi {scale}: {improvement:.1f}% (bukan klaim perangkat nyata)", flush=True)
    check("tanpa animasi, isi tidak lebih lambat dari baseline", after[0] <= before[0] + .35, f"{before[0]} menjadi {after[0]} detik")
    check("dengan animasi, isi tidak lebih lambat dari baseline", after[1] <= before[1] + (.35 if baseline33 else 1.2), f"{before[1]} menjadi {after[1]} detik")


def hero_bright_pixels(path: Path, eye: tuple[int, int]) -> int:
    """Area saldo utama relatif terhadap ikon mata, bukan koordinat status bar."""
    from PIL import Image
    with Image.open(path) as source:
        image = source.convert("RGB")
        w, h = image.size
        y = eye[1]
        crop = image.crop((int(w * .03), max(0, y + 45), int(w * .97), min(h, y + 145)))
        return sum(min(pixel) > 200 for pixel in crop.getdata())


def eye_pixels(path: Path, eye: tuple[int, int]) -> list[bool]:
    """Biner ikon mata saja. Bandingkan dengan ikon buka/tutup dalam sesi yang sama."""
    from PIL import Image
    with Image.open(path) as source:
        x, y = eye
        return [min(pixel) > 140 for pixel in source.convert("RGB").crop((x - 25, y - 22, x + 25, y + 22)).getdata()]


def hero_masked_first(before: Path, samples: list[Path], settled: Path, eye: tuple[int, int]) -> tuple[bool, str]:
    """Periksa bingkai pertama yang menunjukkan ikon mata sudah tertutup.

    Screencap sebelumnya bisa masih menampilkan seluruh layar lama jika emulator sedang
    lambat. Jangan menganggap bingkai lama sebagai perubahan status privasi atau melewatkan
    bingkai yang menunjukkan ikon tertutup tetapi angka asli masih terbaca.
    """
    def distance(a, b): return sum(x != y for x, y in zip(a, b))
    opened, closed = eye_pixels(before, eye), eye_pixels(settled, eye)
    visible = hero_bright_pixels(before, eye)
    if distance(opened, closed) < 40 or visible <= 1000:
        return False, "fixture ikon/nominal tidak cukup berbeda"
    for frame in samples:
        icon = eye_pixels(frame, eye)
        if distance(icon, closed) + 20 < distance(icon, opened):
            hidden = hero_bright_pixels(frame, eye)
            return hidden < visible * .40, f"{frame.name}: piksel terang {visible} -> {hidden}"
    return False, "belum ada bingkai sampel dengan ikon mata tertutup"


def enter_money_checked(amount: str) -> None:
    """Jangan simpan fixture yang angka awalnya hilang saat emulator belum siap."""
    for _ in range(3):
        fields = sorted((n for n in nodes() if n.get("class") == "android.widget.EditText"), key=lambda n: spot(n)[1])
        if not fields:
            time.sleep(1)
            continue
        x, y = spot(fields[0])
        sh(f"input tap {x} {y}")
        time.sleep(1)
        sh("input keyevent 123 " + " ".join(["67"] * 18))
        time.sleep(.5)
        write(amount)
        fields = sorted((n for n in nodes() if n.get("class") == "android.widget.EditText"), key=lambda n: spot(n)[1])
        actual = re.sub(r"\D", "", fields[0].get("text", "")) if fields else ""
        if actual == amount:
            return
        print(f"Ulang input nominal fixture: ingin {amount}, terbaca {actual}", flush=True)
    raise AssertionError(f"Nominal fixture {amount} tidak terverifikasi sebelum simpan")


def money() -> None:
    """Isi tiga dompet, lalu kartunya dibawa ke depan, dibalik, dan nominalnya disembunyikan. Animasi HP menyala."""
    for kind, wallet, amount in (("INCOME", "Bank", "2300000"), ("INCOME", "GoPay", "175000"), ("EXPENSE", "Tunai", "85000")):
        start(f"--es quick_add {kind}")
        time.sleep(2.5)
        enter_money_checked(amount)
        if "mInputShown=true" in sh("dumpsys input_method"):
            sh("input keyevent 4")  # tutup papan ketik
            time.sleep(0.8)
        if find(wallet) is None:
            sh("input swipe 360 1100 360 700 400")
            time.sleep(0.8)
        tap(wallet)
        tap("Simpan")
        time.sleep(1.5)
        shot(f"82-{wallet}")
    start("--ei open_tab 3")
    time.sleep(3)
    shot("82-keuangan")
    first = seen()
    check("saldo terhitung", any("2.390.000" in v for v in first), str(first[:40]))
    check("dompet terbesar di depan", any(v == "Balik kartu Bank" for v in first), str(first[:40]))
    rest = frames()
    print(f"UKUR Keuangan dibiarkan 5 detik: {rest} gambar ;", " ; ".join(l.strip() for l in sh(f"dumpsys gfxinfo {PKG}").splitlines() if re.search(r"^50th perc|^90th perc", l.strip())), flush=True)
    sh("dumpsys gfxinfo com.notara.app reset")
    # Tengah kartu belakang tertutup kartu depan, jadi yang diketuk bagian atasnya yang mengintip.
    behind = find("Bawa Tunai ke depan")
    if behind is not None:
        a, b, c, _ = map(int, re.findall(r"-?\d+", behind.get("bounds")))
        sh(f"input tap {(a + c) // 2} {b + 30}")
        time.sleep(2.5)
    check("kartu yang diketuk maju ke depan", find("Balik kartu Tunai") is not None)
    tap("Balik kartu Tunai", wait=2)
    shot("82b-kartu-dibalik")
    check("baliknya memuat rincian", find("Riwayat") is not None and find("Balik lagi kartu Tunai") is not None)
    # Uiautomator dapat sesaat mengembalikan pohon lama/kosong setelah kartu berbalik.
    # Tunggu sampai ikon benar-benar ada, bukan menyimpulkan aplikasi kehilangan kontrolnya.
    toggle = None
    for _ in range(5):
        toggle = find("Sembunyikan saldo")
        if toggle is not None:
            break
        time.sleep(1)
    if toggle is None:
        raise AssertionError("ikon mata tidak ditemukan setelah lima pembacaan UI")
    eye = spot(toggle)
    shot("82b-kartu-dibalik")
    sh(f"input tap {eye[0]} {eye[1]}")
    time.sleep(.15)
    samples = []
    for i in range(6):
        name = f"82c-membeku-{i:02d}"
        shot(name)
        samples.append(OUT / f"{name}.png")
        time.sleep(.12)
    time.sleep(1)
    shot("82d-beku")
    masked, detail = hero_masked_first(OUT / "82b-kartu-dibalik.png", samples, OUT / "82d-beku.png", eye)
    check("saldo utama tertutup sejak bingkai sampel ikon mata berubah", masked, detail)
    now = " | ".join(seen())
    check("nominal hilang dari layar", not any(v in now for v in ("2.390.000", "2.300.000", "175.000", "85.000")), now[:300])
    tap("Tampilkan saldo", wait=2)
    shot("82e-cair")
    check("nominal kembali", "2.390.000" in " | ".join(seen()))
    print("UKUR gerak kartu:", " ; ".join(l.strip() for l in sh(f"dumpsys gfxinfo {PKG}").splitlines() if re.search(r"Total frames|Janky frames:|50th|90th|95th", l)), flush=True)


def cards(new: str, scale: int) -> None:
    """Kartu dompet di pasangan baru, tanpa tes lain. Catatan sistemnya disimpan terus, untuk dibaca kalau emulatornya mati."""
    subprocess.Popen("adb logcat -v time > /tmp/emu/logcat.txt", shell=True)
    check("terpasang", "Success" in adb("install", "-r", "-g", new, timeout=180))
    allow()
    sh(f"settings put global animator_duration_scale {scale}")
    launch()
    tap("Gunakan tanpa akun")
    time.sleep(2)
    money()
    check("tidak tertutup sendiri", not crashes(), crashes()[:1500])


def ring_gap(film: Path) -> float:
    """Berapa lama tengah layar gelap lagi sesudah cincinnya terlihat dan sebelum halamannya terbuka. -1 bila cincinnya tidak ada."""
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(film), "-vf", "fps=30,crop=240:240:240:680,scale=48:48,format=gray", "-f", "rawvideo", "-"], capture_output=True).stdout
    top = [max(raw[i:i + 2304]) for i in range(0, len(raw) - 2303, 2304)]
    print("  terang tengah layar tiap 1/30 detik:", top, flush=True)
    dark = next((i for i, v in enumerate(top) if v < 40), None)
    ring = next((i for i, v in enumerate(top) if dark is not None and i > dark and v > 120), None)
    if ring is None:
        return -1.0
    longest = run = 0
    for v in top[ring:]:
        run = run + 1 if v < 60 else 0
        longest = max(longest, run)
    return longest / 30


def looks(old: str, new: str) -> None:
    """v3.3: gaya Cahaya jadi bawaan sesudah naik versi, geraknya berhenti sendiri, dan gaya lama masih bisa dipilih."""
    upgrade(old, new)
    # Pembuka, difoto beruntun dengan animasi HP menyala.
    sh("settings put global animator_duration_scale 1")
    sh(f"am force-stop {PKG}; input keyevent 3")
    time.sleep(2)
    subprocess.Popen(["adb", "shell", "screenrecord --time-limit 5 --bit-rate 6000000 /data/local/tmp/buka.mp4"], stdout=subprocess.DEVNULL)
    time.sleep(1)
    sh(f"am start {ICON}")
    time.sleep(6)
    adb("pull", "/data/local/tmp/buka.mp4", str(OUT / "buka.mp4"))
    if subprocess.run(["which", "ffmpeg"], capture_output=True).returncode:
        subprocess.run("sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg", shell=True, capture_output=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(OUT / "buka.mp4"), "-vf", "fps=15,scale=240:-2,tile=8x8", "-frames:v", "1", str(OUT / "80-pembuka.png")])
    gone = ring_gap(OUT / "buka.mp4")
    # 3.4: cincin pembuka Compose dihapus. Jeda cincin hanya diagnostik,
    # bukan persyaratan dekorasi; yang wajib adalah halaman usable dan tanpa crash.
    print(f"UKUR cincin pembuka sistem (diagnostik): {gone:.2f} detik", flush=True)
    check("tidak tertutup sendiri setelah pembuka", not crashes(), crashes()[:1500])
    shot("81-hari-ini")
    check("Hari ini terbuka setelah pembuka", find("Rencana") is not None or find("Hari ini") is not None, str(seen()[:20]))
    # Geraknya: hidup saat terlihat, diam sesudah layar lama tidak disentuh, dan diam selama tertutup halaman lain.
    sh("input tap 360 300")
    time.sleep(1)
    alive = frames()
    time.sleep(22)
    idle = frames()
    sh("input tap 360 300")
    time.sleep(1)
    again = frames()
    print(f"UKUR cahaya dalam 5 detik: {alive} gambar saat dipakai, {idle} setelah ditinggal 22 detik, {again} setelah disentuh lagi", flush=True)
    check("cahaya bergerak saat dipakai", alive > 40, str(alive))
    check("cahaya diam kalau layar ditinggal", 0 <= idle <= 6, str(idle))
    check("cahaya bergerak lagi setelah disentuh", again > 40, str(again))
    tap("Catatan"); tap("Catatan dari versi lama", exact=False)
    time.sleep(2)
    behind = frames()
    print(f"UKUR selama membaca catatan: {behind} gambar dalam 5 detik", flush=True)
    check("cahaya diam selama catatan terbuka", 0 <= behind <= 12, str(behind))
    sh("input keyevent 4")
    money()
    sh("settings put global animator_duration_scale 0")
    # Gaya Daun dipilih dan tetap setelah dibuka lagi.
    start("--ei open_tab 4")
    time.sleep(2)
    tap("Tampilan")
    time.sleep(1)
    shot("83-tampilan")
    check("gaya Daun bisa dipilih", tap("Gaya Daun"))
    time.sleep(1.5)
    shot("84-daun")
    check("pilihannya tersimpan", get_prefs("notara_prefs").get("look") == "BOTANI", str(get_prefs("notara_prefs").get("look")))
    launch()
    shot("85-daun-dibuka-lagi")
    start("--ei open_tab 4")
    time.sleep(2)
    tap("Tampilan")
    check("gaya Cahaya bisa dipilih lagi", tap("Gaya Cahaya"))
    time.sleep(1.5)
    launch()
    shot("86-cahaya-lagi")
    check("tidak tertutup sendiri", not crashes(), crashes()[:1500])


def profile(path: Path) -> None:
    """Ringkasan rekaman fungsi Android: waktu di tiap thread, dan fungsi yang paling lama."""
    import struct
    if not path.exists():
        print("rekaman fungsi tidak ada")
        return
    data = path.read_bytes()
    head, body = data.split(b"*end\n", 1)
    text = head.decode("utf-8", "replace")
    threads = dict(l.split("\t", 1) for l in text.split("*threads\n", 1)[1].split("*methods")[0].splitlines() if "\t" in l)
    methods = {}
    for l in text.split("*methods\n", 1)[1].splitlines():
        c = l.split("\t")
        if len(c) >= 3:
            methods[int(c[0], 16)] = f"{c[1]}.{c[2]}"
    size, version, offset = struct.unpack_from("<IHH", body, 0)[0], *struct.unpack_from("<HH", body, 4)
    step = struct.unpack_from("<H", body, 16)[0] if version >= 3 else 9
    wall = 10 if version >= 3 else 5
    print(f"rekaman versi {version}, {(len(body) - offset) // step} catatan")
    total, stacks, spans = {}, {}, {}
    for at in range(offset, len(body) - step + 1, step):
        tid, mark = struct.unpack_from("<HI", body, at)
        t = struct.unpack_from("<I", body, at + wall)[0]
        kind, mid = mark & 3, mark & ~3
        stack = stacks.setdefault(tid, [])
        spans.setdefault(tid, [t, t])[1] = t
        if kind == 0:
            stack.append((mid, t))
        elif stack:
            m, t0 = stack.pop()
            if all(x[0] != m for x in stack):
                total[(tid, m)] = total.get((tid, m), 0) + t - t0
    for tid in sorted(stacks, key=lambda i: spans[i][0]):
        rows = sorted(((v, m) for (i, m), v in total.items() if i == tid), reverse=True)
        print(f"thread {tid} {threads.get(str(tid), '?')}: {spans[tid][0] / 1000:.0f} sampai {spans[tid][1] / 1000:.0f} ms")
        for v, m in rows[:45 if threads.get(str(tid)) == "main" else 14]:
            if v > 60_000:
                print(f"    {v / 1000:7.0f} ms {methods.get(m, hex(m))}")


def times(label: str) -> float:
    adb("logcat", "-c")
    got = sorted(content_time() for _ in range(7))
    log = adb("logcat", "-d", "-v", "epoch")
    keyed = log.count("Database keying operation returned")
    # Jarak antar sambungan di pembukaan terakhir: di versi lama itulah lamanya satu hitungan kunci di chip ini.
    last = log[log.rfind("START u0"):]
    at = [float(m) for m in re.findall(r"(\d+\.\d+).*Database keying operation returned", last)]
    print("  sambungan di pembukaan terakhir, detik sejak yang pertama:", [round(a - at[0], 2) for a in at])
    print(f"UKUR isi muncul {label}: {got[3]:.2f} detik (tengah dari {[round(g, 2) for g in got]}), sambungan dikunci {keyed} kali dalam 7 pembukaan", flush=True)
    return got[3]


def keep(name: str) -> None:
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    sh(f"rm -rf {KEEP}/{name}; mkdir -p {KEEP}/{name}; cp -a {DATA}/databases {DATA}/shared_prefs {KEEP}/{name}/")


def bring(name: str, prefs: bool = True) -> None:
    """Kembalikan database (dan pengaturan) persis seperti saat disimpan."""
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    for part in ("databases", "shared_prefs") if prefs else ("databases",):
        sh(f"rm -f {DATA}/{part}/notara-secure* {DATA}/{part}/notara_secure*; cp -a {KEEP}/{name}/{part}/. {DATA}/{part}/")


def old_data(name: str) -> bool:
    """Buka Notara, lalu pastikan catatan dan curhatan lama ada dan bisa dibaca."""
    launch()
    start("--ei open_tab 0")
    time.sleep(2)
    note = find("Isi ini harus tetap ada", exact=False) is not None or find("Catatan dari versi lama", exact=False) is not None
    start("--ei open_tab 6")
    time.sleep(2)
    page = look(OLD_PAGE, swipes=2) is not None
    return check(name, note and page and not crashes(), f"catatan {note}, curhatan {page}")


def learned(seconds: int = 60) -> bool:
    for _ in range(seconds // 3):
        if "Kunci cepat database siap dipakai" in journal_log():
            return True
        time.sleep(3)
    return False


def forget_log() -> None:
    sh(f"am force-stop {PKG}")
    sh(f"cp /dev/null {DATA}/files/notara_diagnostic.log")


def fast(old: str, new: str) -> None:
    """Database lama dibuka lebih cepat, dan tidak pernah hilang walau prosesnya mati atau kuncinya salah."""
    install_old(old)
    before = times(OLD)
    keep("lama")
    size = sh(f"stat -c %s {DB}").strip()
    check("database terenkripsi versi lama ada", size.isdigit() and int(size) >= 4096 and "SQLite format" not in sh(f"head -c 16 {DB} | strings"), size)
    install_new(new)

    # Prosesnya dimatikan di berbagai saat selama pembukaan pertama sesudah naik versi.
    for ms in (150, 300, 500, 800, 1200, 1700, 2300, 3000, 4000):
        bring("lama")
        adb("shell", f"am start {ICON}; sleep {ms / 1000}; kill -9 $(pidof {PKG})")
        time.sleep(0.8)
        left = sh(f"stat -c %s {DB}").strip()
        print(f"  dimatikan {ms} ms sesudah dibuka: berkas {left} byte, proses {sh(f'pidof {PKG}').strip() or 'mati'}")
        if not old_data(f"data utuh setelah dimatikan di {ms} ms"):
            shot(f"70-mati-{ms}")

    # Mati di tengah menghitung kunci jadi (dimulai 5 detik sesudah dibuka).
    bring("lama")
    forget_log()
    for ms in (5100, 5400, 5900):
        launch_quiet = f"am start {ICON}; sleep {ms / 1000}; kill -9 $(pidof {PKG})"
        adb("shell", launch_quiet)
        time.sleep(0.5)
        have = [k for k in get_prefs("notara_secure") if k.startswith("db_raw")]
        check(f"kunci jadi tersimpan utuh atau tidak sama sekali ({ms} ms)", len(have) in (0, 3), str(have))
    old_data("data utuh setelah hitungan kuncinya terputus")

    launch()
    # Sejak 3.2 kuncinya sudah jadi dari versi lama, jadi yang diperiksa hanya bahwa kunci itu ada.
    check("kunci jadi ada", len([k for k in get_prefs("notara_secure") if k.startswith("db_raw")]) == 3 or learned(), journal_log()[-400:])
    forget_log()
    after = times(VERSION)
    log = journal_log()
    check("pembukaan berikutnya memakai kunci jadi", log.count("kunci cepat)") >= 7, log[-300:])
    print(f"UKUR isi muncul tanpa animasi: {before:.2f} menjadi {after:.2f} detik", flush=True)
    old_data("data utuh setelah dibuka cepat")
    keep("satu")
    one = get_prefs("notara_secure")
    print("yang tersimpan:", sorted(one))

    # Kunci jadi yang rusak: dibuang, lalu dibuka dengan cara lama.
    forget_log()
    raw = one["db_raw_wrapped"]
    put_prefs("notara_secure", {"db_raw_wrapped": ("B" if raw[0] != "B" else "C") + raw[1:]})
    old_data("data utuh dengan kunci jadi yang rusak")
    check("kunci jadi yang rusak dibuang", "Kunci cepat database dibuang" in journal_log(), journal_log()[-300:])

    # Kunci sah milik database lain: Notara dikosongkan, dibiarkan membuat database baru, lalu kuncinya dipinjam.
    sh(f"am force-stop {PKG}; rm -f {DATA}/databases/* {DATA}/shared_prefs/notara_secure.xml")
    launch()
    time.sleep(4)
    forget_log()
    launch()
    check("database kedua punya kunci jadi sendiri", learned(), journal_log()[-300:])
    sh(f"am force-stop {PKG}")
    two = get_prefs("notara_secure")
    bring("satu")
    forget_log()
    put_prefs("notara_secure", {"db_raw_wrapped": two["db_raw_wrapped"], "db_raw_iv": two["db_raw_iv"]})
    size_before, salt_before = int(sh(f"stat -c %s {DB}").strip()), sh(f"head -c 16 {DB} | xxd -p").strip()
    old_data("data utuh dengan kunci jadi milik database lain")
    check("kunci yang salah ketahuan sebelum dipakai", "tidak bisa membuka berkas" in journal_log(), journal_log()[-300:])

    # Kata kunci utamanya yang salah: isinya memang tidak terbaca, tetapi berkasnya tidak boleh disentuh.
    bring("satu")
    put_prefs("notara_secure", {"db_key_wrapped": two["db_key_wrapped"], "db_key_iv": two["db_key_iv"], "db_raw_wrapped": None, "db_raw_iv": None, "db_raw_salt": None})
    launch()
    time.sleep(6)
    shot("71-kunci-salah")
    print("dengan kunci utama yang salah:", seen()[:20])
    sh(f"am force-stop {PKG}")
    # Isi WAL boleh digabung ke berkas utamanya, tetapi berkasnya tidak boleh hilang, menyusut, atau dibuat ulang.
    now = sh(f"stat -c %s {DB}").strip()
    salt = sh(f"head -c 16 {DB} | xxd -p").strip()
    check("berkas database tetap ada dengan kunci yang salah", now.isdigit() and int(now) >= size_before and salt == salt_before, f"{size_before} menjadi {now} byte, garam {'sama' if salt == salt_before else 'beda'}")
    adb("logcat", "-b", "crash", "-c")
    put_prefs("notara_secure", {k: one[k] for k in ("db_key_wrapped", "db_key_iv", "db_raw_wrapped", "db_raw_iv", "db_raw_salt")})
    old_data("data kembali terbaca setelah kuncinya benar")


def backup(old: str, new: str) -> None:
    """Backup ke berkas lewat pemilih berkas Android, Notara dikosongkan, lalu dipulihkan dan dibuka lagi dengan cepat."""
    install_old(old)
    install_new(new)
    launch()
    check("kunci jadi terhitung sebelum backup", learned(), journal_log()[-300:])
    launch()
    secret = "melati77 sungai"
    start("--ei open_tab 4")
    time.sleep(2)
    if look("Backup") is None or not tap("Backup", exact=False):
        check("halaman backup terbuka", False)
        return
    time.sleep(1.5)
    shot("72-halaman-backup")
    tap("Buat file backup")
    time.sleep(1.5)
    fill(0, secret)
    fill(1, secret)
    sh("input keyevent 4")
    time.sleep(1)
    for _ in range(3):
        if find("Pilih tempat simpan") is not None:
            break
        sh("input swipe 360 1200 360 500 400")
        time.sleep(0.8)
    shot("73-buat-backup")
    tap("Pilih tempat simpan")
    time.sleep(3)
    shot("74-tempat-simpan")
    tap("SAVE", tries=2) or tap("Save", tries=2)
    time.sleep(6)
    shot("75-backup-jadi")
    check("backup lengkap dan sudah diperiksa ulang", find("Backup lengkap") is not None and find("sudah dibuka lagi dan isinya cocok", exact=False) is not None)
    print("berkas backup:", sh("ls -l /sdcard/Download /sdcard/Documents 2>/dev/null").strip()[-400:])

    sh(f"pm clear {PKG}")
    allow()
    launch()
    if not tap("Langsung pakai", tries=3):
        tap("Gunakan tanpa akun")
    time.sleep(2)
    start("--ei open_tab 0")
    time.sleep(2)
    check("Notara benar-benar kosong", find("Catatan dari versi lama", exact=False) is None)
    start("--ei open_tab 4")
    time.sleep(2)
    look("Backup")
    tap("Backup", exact=False)
    time.sleep(1.5)
    tap("Pulihkan dari file")
    time.sleep(3)
    shot("76-pilih-berkas")
    print("pemilih berkas:", seen()[:30])
    if not tap("otara", exact=False, last=True, tries=2):
        # Buka folder Download lewat menu samping pemilih berkas.
        tap("Show roots")
        tap("Downloads", last=True)
        time.sleep(1.5)
        tap("otara", exact=False, last=True)
    time.sleep(3)
    fill(0, secret)
    tap("Buka", last=True)
    time.sleep(6)
    shot("77-bandingkan")
    look("Ganti dengan backup ini", swipes=3)
    tap("Ganti dengan backup ini")
    time.sleep(8)
    shot("78-dipulihkan")
    check("backup dipulihkan", find("Selesai dipulihkan") is not None)
    old_data("isi backup kembali setelah dipulihkan")
    check("kunci jadi terhitung lagi untuk database baru", learned(), journal_log()[-300:])
    forget_log()
    old_data("isi backup tetap ada saat dibuka cepat")
    check("database yang dipulihkan juga dibuka cepat", "kunci cepat)" in journal_log(), journal_log()[-300:])


# ------------------------------------------------------------ v3.2: alat baru

def camera(label: str) -> bool:
    """Kamera dari menu Sisipkan catatan. Benar bila aplikasi kamera HP benar-benar terbuka."""
    sh(f"am force-stop {PKG}")
    sh(f"pm revoke {PKG} android.permission.CAMERA")
    launch()
    start("--ei open_tab 0")
    time.sleep(2)
    tap("Catatan dari versi lama", exact=False)
    time.sleep(2)
    tap("Sisipkan")
    time.sleep(1)
    tap("Kamera")
    time.sleep(5)
    top = sh("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2")
    shot(f"80-kamera-{label}")
    print(f"kamera di {label}:", top.strip(), seen()[:12])
    return "camera" in top.lower() and PKG not in top


def board_picture() -> None:
    from PIL import Image, ImageDraw, ImageFont
    font = lambda n: ImageFont.truetype(next(iter(sorted(Path("/usr/share/fonts").rglob("DejaVuSans.ttf"))), "DejaVuSans.ttf"), n)
    b = Image.new("RGB", (1400, 900), (244, 245, 242))
    d = ImageDraw.Draw(b)
    d.text((90, 70), "Turunan fungsi", fill=(31, 63, 143), font=font(92))
    for i, t in enumerate(("f(x) = 3x + 2x", "Contoh: x = 4 hasilnya 26", "PR hal. 42 no. 1 sampai 5")):
        d.text((90, 240 + i * 150), t, fill=(34, 34, 34) if i < 2 else (179, 38, 30), font=font(66))
    out = Image.new("RGB", (1600, 1200), (140, 123, 102))
    src = [(0, 0), (1400, 0), (1400, 900), (0, 900)]
    dst = [(210, 260), (1390, 130), (1450, 1010), (260, 890)]
    rows, right = [], []
    for (u, v), (x, y) in zip(src, dst):
        rows += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
        right += [u, v]
    n = 8
    m = [r + [k] for r, k in zip(rows, right)]
    for i in range(n):
        p = max(range(i, n), key=lambda r: abs(m[r][i]))
        m[i], m[p] = m[p], m[i]
        m[i] = [v / m[i][i] for v in m[i]]
        for r in range(n):
            if r != i:
                m[r] = [a - m[r][i] * c for a, c in zip(m[r], m[i])]
    flat = b.transform(out.size, Image.PERSPECTIVE, [r[-1] for r in m], Image.BICUBIC)
    mask = Image.new("L", out.size, 0)
    ImageDraw.Draw(mask).polygon(dst, fill=255)
    out.paste(flat, (0, 0), mask)
    shade = Image.linear_gradient("L").resize(out.size).point(lambda v: 255 - v // 3)
    Image.merge("RGB", [Image.composite(c, Image.new("L", out.size, 0), shade) for c in out.split()]).save("/tmp/papan.jpg", quality=90)
    adb("push", "/tmp/papan.jpg", "/sdcard/Pictures/papan.jpg")
    sh("content call --method scan_volume --uri content://media --arg external_primary")
    time.sleep(3)


def tools(old: str, new: str) -> None:
    install_old(old)
    print(f"UKUR kamera di {OLD} tanpa izin kamera:", "terbuka" if camera("lama") else "tidak terbuka", flush=True)
    install_new(new)
    check("izin kamera sudah tidak diminta", "android.permission.CAMERA" not in sh(f"dumpsys package {PKG}"))

    # Pemblokir dari versi lama yang memakai push up.
    launch()
    start("--ei open_tab 8")
    time.sleep(2)
    look("Atur pemblokir")
    tap("Atur pemblokir")
    left = all_seen(("Lama meditasi",), swipes=8)
    shot("81-jaga-diri")
    check("cara membuka pindah ke meditasi", not left)
    check("push up sudah tidak ada", find("ush up", exact=False) is None)
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    check("pemblokirnya tetap menyala setelah naik versi", get_prefs("notara_guard").get("blocker_on") == "true", str(get_prefs("notara_guard")))
    put_prefs("notara_guard", {"calm_minutes": 2})
    # Belajar mati dari awal di pasang bersih; dinyalakan seperti lewat Pengaturan, Fitur tambahan.
    put_prefs("notara_features", {"study": True})
    guard = f"am start -n {PKG}/.guard.GuardActivity --es guard_mode UNLOCK --es guard_action BLOCKER_OFF"
    sh("settings put global animator_duration_scale 1")
    print(sh(guard).strip())
    time.sleep(12)
    shot("82-meditasi")
    # Selama daunnya bergerak, uiautomator bisa menunggu lama, jadi keadaannya dibaca dari foto dan pengaturan.
    sh("input keyevent 3")
    time.sleep(6)
    sh(guard)
    time.sleep(9)
    shot("83-mulai-lagi")
    time.sleep(40)
    shot("84-setengah")
    check("belum selesai, pemblokir masih menyala", get_prefs("notara_guard").get("blocker_on") == "true")
    time.sleep(85)
    sh("settings put global animator_duration_scale 0")
    shot("85-meditasi-selesai")
    done = check("meditasi selesai setelah waktunya penuh", find("Biarkan menyala") is not None and find("Matikan pemblokir") is not None)
    check("pemblokir belum mati sendiri", get_prefs("notara_guard").get("blocker_on") == "true")
    if done:
        tap("Matikan pemblokir")
        time.sleep(2)
        check("pemblokir mati setelah dipilih", get_prefs("notara_guard").get("blocker_on") == "false")
    check("aplikasi tetap jalan setelah meditasi", not crashes(), crashes()[:1500])

    # Kamera sungguhan di catatan, sampai fotonya masuk.
    if check("kamera terbuka dari catatan", camera("baru")):
        for label in ("NEXT", "Next", "Got it"):
            if find(label) is not None:
                tap(label, tries=1)
        sh("input keyevent 27")
        time.sleep(5)
        shot("86-kamera-jepret")
        tap("Done", tries=2) or tap("OK", tries=1) or tap("Selesai", tries=1)
        time.sleep(6)
        shot("87-foto-masuk")
        check("foto kamera masuk ke catatan", find("Gambar, ketuk untuk mengatur", exact=False) is not None or find("Bingkai gambar terpilih") is not None)
    sh("input keyevent 4")

    # Pilihan saat ikon ditahan.
    listed = sh(f"dumpsys shortcut | grep -A400 'Package: {PKG}' | grep -E 'ShortcutInfo|shortLabel' | head -12")
    print(listed)
    check("tiga pilihan terdaftar di Android", all(k in listed for k in ("journal", "note", "expense")), listed[:300])
    sh("input keyevent 3")
    time.sleep(1.5)
    sh("input swipe 360 1300 360 300 250")
    time.sleep(2)
    n = find("Notara", last=True)
    if n is not None:
        x, y = spot(n)
        sh(f"input swipe {x} {y} {x} {y} 1200")
        time.sleep(1.5)
    shot("88-tahan-ikon")
    text = " | ".join(seen())
    if check("menahan ikon memunculkan pilihannya", all(t in text for t in ("Tulis curhatan", "Catatan baru", "Catat pengeluaran")), text[:300]):
        tap("Catat pengeluaran")
        time.sleep(3)
        shot("89-pengeluaran")
        check("pengeluaran terbuka dari ikon", find("Transaksi baru") is not None or find("Nominal", exact=False) is not None)
        sh("input keyevent 4")
        sh("input keyevent 4")
    for action, name, mark in (("JOURNAL", "curhatan", "Isi curhatan"), ("NOTE", "catatan", "Kembali ke daftar catatan")):
        sh(f"am force-stop {PKG}")
        sh(f"am start -n {PKG}/.ShortcutActivity -a {PKG}.shortcut.{action}")
        time.sleep(5)
        shot(f"90-pintasan-{name}")
        check(f"pintasan {name} dari keadaan tertutup", find(mark, exact=False) is not None)
        sh("input keyevent 4")
        time.sleep(1)

    # Foto papan tulis dari galeri sampai masuk catatan.
    board_picture()
    start("--ei open_tab 7")
    time.sleep(2)
    tap("Jadwal")
    look("Foto papan tulis")
    shot("90b-jadwal-kosong")
    tap("Foto papan tulis")
    time.sleep(1.5)
    tap("Pemilih foto sistem")
    time.sleep(4)
    shot("91-pilih-foto")
    if not tap("Photo taken", exact=False, tries=2):
        sh("input tap 120 760")
        time.sleep(1)
    if find("Add", exact=False) is not None and find("Luruskan") is None:
        tap("Add", exact=False, last=True)
    time.sleep(4)
    shot("92-sudut-papan")
    check("tepi papan ketemu di HP", find("Tepi papannya ketemu", exact=False) is not None)
    if tap("Luruskan"):
        time.sleep(4)
        shot("93-papan-lurus")
        tap("Simpan")
        time.sleep(5)
        shot("94-papan-di-catatan")
        check("papan masuk ke catatan baru", find("Papan tulis,", exact=False) is not None)
    check("aplikasi tetap jalan setelah foto papan", not crashes(), crashes()[:1500])
    sh("input keyevent 4")

    # Ngomong jadi tulisan: pengenal yang ada di HP ini, dan izinnya.
    start("--ei open_tab 0")
    time.sleep(2)
    tap("Catatan dari versi lama", exact=False)
    time.sleep(2)
    tap("Ngomong jadi tulisan") or (tap("Sisipkan") and tap("Ngomong jadi tulisan"))
    time.sleep(3)
    shot("95-ngomong")
    now = " | ".join(seen())
    print("ngomong:", now[:500])
    check("ngomong menjelaskan keadaan HP ini", any(t in now for t in ("Silakan bicara", "Suaramu dikirim lewat internet", "belum punya pengenal suara", "belum terpasang")), now[:300])
    if "Suaramu dikirim lewat internet" in now:
        tap("Setuju, kali ini saja")
        time.sleep(4)
        shot("96-mendengar")
        print("sesudah setuju:", " | ".join(seen())[:400])
    check("aplikasi tetap jalan setelah ngomong", not crashes(), crashes()[:1500])
    sh("input keyevent 4")
    sh("input keyevent 4")

    # Nilai dan ujian diketik seperti orang memakainya.
    start("--ei open_tab 7")
    time.sleep(2)
    tap("Nilai")
    shot("96-nilai-kosong")
    if not tap("Catat nilai"):
        shot("96b-tombol-tidak-terbaca")
        tap("Nilai baru")
    time.sleep(1)
    fill(0, "85")
    fill(2, "Biologi")
    sh("input keyevent 4")
    time.sleep(1)
    shot("97-nilai")
    tap("Simpan")
    time.sleep(2)
    shot("98-nilai-tersimpan")
    check("nilai tercatat", find("Rata-rata 1 mapel", exact=False) is not None and find("Biologi") is not None)
    tap("Ujian")
    tap("Tambah ujian")
    time.sleep(1)
    fill(0, "UAS")
    fill(1, "Sel", "Jaringan", "Organ")
    sh("input keyevent 4")
    time.sleep(1)
    shot("99-ujian")
    tap("Simpan")
    time.sleep(3)
    shot("99b-ujian-tersimpan")
    check("ujian terbagi per hari", find("0 dari 4 materi selesai", exact=False) is not None)
    adb("logcat", "-c")
    launch()
    start("--ei open_tab 5")
    time.sleep(2)
    check("ujian tampil di Hari ini", look("UAS") is not None)
    shot("99c-hari-ini")
    check("tidak ada yang tertutup sendiri", not crashes(), crashes()[:1500])


def switch(label: str) -> bool:
    """Geser saklar di baris berjudul [label]: letaknya di ujung kanan baris itu."""
    n = find(label)
    if n is None:
        return False
    sh(f"input tap 640 {spot(n)[1] + 14}")
    time.sleep(1.2)
    return True


def digits(pin: str) -> None:
    keys = {n.get("text"): spot(n) for n in nodes() if (n.get("text") or "") in "0123456789" and n.get("text")}
    for d in pin:
        if d in keys:
            sh(f"input tap {keys[d][0]} {keys[d][1]}")
    time.sleep(2.5)


def letter() -> None:
    """Surat 7 hari; notifikasinya diperiksa di lock() setelah jam HP dimajukan."""
    start("--ei open_tab 9")
    time.sleep(2)
    tap("Tulis surat")
    time.sleep(1)
    tap("Isi surat")
    write(LETTER)
    sh("input keyevent 4")
    time.sleep(1)
    tap("7 hari")
    shot("63-surat")
    tap("Segel surat")
    time.sleep(2)
    shot("64-surat-tersegel")
    check("isi surat tersegel tidak terlihat", find(LETTER, exact=False) is None and find("Tersegel") is not None)


def seed() -> None:
    """Isi secukupnya untuk bagian kunci bila dijalankan sendiri: satu curhatan dan satu surat."""
    start("--ei open_tab 6")
    time.sleep(2)
    tap("Tulis curhatan", last=True)
    time.sleep(2)
    write("Curhatan kedua di hari yang sama")
    tap("Selesai")
    time.sleep(1)
    tap("Simpan curhatan")
    time.sleep(3)
    letter()


def journal() -> None:
    """v3.1: jurnal lama pindah, curhatan dari tombol +, proses dimatikan saat menulis, foto dan suara, lalu kunci dan bocoran."""
    start("--ei open_tab 6")
    time.sleep(3)
    shot("50-jurnal")
    check("jurnal lama ada setelah naik versi", look(OLD_PAGE) is not None)
    check("kalimat yang menghakimi sudah tidak ada", find("Rata-ratanya", exact=False) is None)
    for _ in range(4):
        sh("input swipe 360 600 360 1400 200")
    tap("Hari sebelumnya")
    time.sleep(1.5)
    shot("51-kemarin")
    check("suasana hati kemarin ikut pindah", any(n.get("content-desc") == "Pemandangan suasana hati, sedih" for n in nodes()))
    tap("Hari berikutnya")

    # Tombol + langsung ke halaman menulis.
    tap("Tulis curhatan", last=True)
    time.sleep(2)
    shot("52-halaman-curhatan")
    check("+ membuka halaman curhatan", find("kamu rasakan", exact=False) is not None and find("Isi curhatan") is not None)
    write("Kalimat pertama yang harus selamat.")
    tap("Kurang baik", last=True)
    tap("Lelah", last=True)
    time.sleep(6)
    shot("53-menulis")
    check("status tersimpan terlihat", find("Tersimpan") is not None)
    tap("Isi curhatan")
    sh("input keyevent 123")
    write(" Lalu proses dimatikan")
    # Seperti sistem mematikan aplikasi di latar, lalu dibuka lagi dari daftar aplikasi terakhir.
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am kill {PKG}")
    time.sleep(1.5)
    check("prosesnya benar-benar mati", sh(f"pidof {PKG}").strip() == "")
    sh(f"am start {ICON}")
    time.sleep(10)  # emulator tanpa kartu grafis butuh beberapa detik untuk membangun halamannya lagi
    shot("54-setelah-dimatikan")
    check("tulisan selamat setelah proses dimatikan", find("Lalu proses dimatikan", exact=False) is not None and find("Kalimat pertama yang harus selamat", exact=False) is not None)
    # Mati mendadak di tengah mengetik: yang sudah tersimpan otomatis tidak boleh hilang.
    tap("Isi curhatan")
    sh("input keyevent 123")
    write(" Bagian ketiga")
    time.sleep(6)
    sh(f"kill -9 $(pidof {PKG})")
    time.sleep(1)
    launch()
    start("--ei open_tab 6")
    time.sleep(3)
    shot("55-setelah-mati-mendadak")
    check("tulisan selamat setelah mati mendadak", look("Bagian ketiga") is not None)
    check("tetap satu curhatan baru, bukan dobel", len([n for n in nodes() if "Kalimat pertama yang harus selamat" in (n.get("text") or "")]) == 1)

    adb("push", str(OUT / "50-jurnal.png"), "/sdcard/Pictures/kenangan.png")
    sh("content call --method scan_volume --uri content://media --arg external_primary")
    time.sleep(2)
    # Foto dari galeri dan rekaman suara di curhatan yang sama.
    # Barisnya digeser dulu ke tengah, supaya tidak tertekan menu bawah.
    if look("Kalimat pertama yang harus selamat") is not None:
        sh("input swipe 360 1150 360 850 900")
        time.sleep(0.8)
        tap("Kalimat pertama yang harus selamat", exact=False)
        time.sleep(2.5)
        tap("Tambah foto")
        tap("Pilih dari galeri")
        time.sleep(3)
        shot("56-galeri")
        tap("Foto")
        tap("Tambah", exact=False, last=True)
        time.sleep(4)
        shot("57-berfoto")
        check("foto masuk ke curhatan", "Tidak ada foto" not in seen() and find("Isi curhatan") is not None and any("oto" in v for v in seen() if v != "Tambah foto"))
        tap("Rekam suara")
        time.sleep(4)
        shot("58-merekam")
        print("saat merekam:", seen()[:14])
        for label in ("Simpan", "Selesai"):
            if tap(label, tries=1, last=True):
                break
        time.sleep(3)
        shot("58b-setelah-merekam")
        print("setelah merekam:", seen()[:24])
        start("--ei open_tab 6")
        time.sleep(2)
        check("rekaman tercatat di daftar", look("Ada rekaman suara") is not None)
        sh("input swipe 360 1150 360 850 900")
        time.sleep(1.5)
        shot("59-curhatan-lengkap")
    n = sh(f"ls /data/data/{PKG}/files/ | head -40")
    print("berkas:", n.replace("\n", " "))

    # Curhatan kedua di hari yang sama, sampai lembar penutup.
    start("--ei open_tab 6")
    time.sleep(2)
    tap("Tulis curhatan", last=True)
    time.sleep(1.5)
    write("Curhatan kedua di hari yang sama")
    tap("Bahagia", last=True)
    tap("Selesai")
    time.sleep(1.5)
    shot("60-penutup")
    check("tiga pilihan penutup", all(find(t) is not None for t in ("Simpan curhatan", "Refleksi diri", "Tulis pesan untuk diri sendiri")))
    tap("Simpan curhatan", wait=0.6)
    shot("61-tersimpan")
    time.sleep(3)
    shot("62-dua-curhatan")
    gone = all_seen((OLD_PAGE, "Kalimat pertama", "Curhatan kedua di hari yang sama"))
    check("dua curhatan dan jurnal lama di hari yang sama", not gone, ", ".join(gone))
    shot("62b-tiga-curhatan")
    check("aplikasi tetap jalan setelah jurnal", not crashes(), crashes()[:1500])

    letter()

    # Notara dibuka dari notifikasi, menulis, lalu keluar dan ikonnya ditekan: halaman tulisnya harus masih di depan.
    sh(f"am force-stop {PKG}")
    sh(f"am start -f 0x14000000 -n {PKG}/.MainActivity --ei open_tab 6")
    time.sleep(4)
    tap("Tulis curhatan", last=True)
    time.sleep(2)
    write("Ditulis dari notifikasi")
    sh("input keyevent 3")
    time.sleep(1.5)
    sh(f"am start {ICON}")
    time.sleep(2.5)
    shot("64b-kembali-dari-ikon")
    check("ikon Notara membuka lagi halaman yang tadi", find("Ditulis dari notifikasi", exact=False) is not None and find("Isi curhatan") is not None)
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am kill {PKG}")
    time.sleep(1.5)
    check("prosesnya mati lagi", sh(f"pidof {PKG}").strip() == "")
    sh(f"am start {ICON}")
    time.sleep(10)  # emulator tanpa kartu grafis butuh beberapa detik untuk membangun halamannya lagi
    shot("64c-dibangun-lagi")
    check("halaman tulis kembali walau dulu dibuka dari notifikasi", find("Ditulis dari notifikasi", exact=False) is not None and find("Isi curhatan") is not None)
    tap("Pilihan curhatan")
    tap("Hapus curhatan")
    tap("Hapus", last=True)
    time.sleep(1.5)

    # Pratinjau di daftar aplikasi terakhir kosong selama jurnal terbuka: langsung dari Notara, dan setelah pindah ke aplikasi lain.
    start("--ei open_tab 6")
    time.sleep(2)
    sh("input keyevent 187")
    time.sleep(2.5)
    shot("65-aplikasi-terakhir")
    sh("input keyevent 3")
    time.sleep(1)
    sh("am start -a android.settings.SETTINGS")
    time.sleep(3)
    sh("input keyevent 187")
    time.sleep(2.5)
    shot("65b-dari-aplikasi-lain")
    sh("input swipe 200 800 650 800 250")
    time.sleep(1.5)
    shot("65c-geser")
    sh("input keyevent 3")
    time.sleep(1)

    # Isi jurnal tidak boleh ada di log sistem maupun terbaca di berkas aplikasi.
    log = adb("logcat", "-d", timeout=120)
    words = (OLD_PAGE, "Kalimat pertama yang harus selamat", "Curhatan kedua", LETTER)
    check("isi jurnal tidak ada di log sistem", not any(w in log for w in words), ", ".join(w for w in words if w in log))
    left = [w for w in words if sh(f"grep -rla '{w}' /data/data/{PKG}/ 2>/dev/null", 120).strip()]
    check("isi jurnal tidak terbaca di berkas aplikasi", not left, ", ".join(left))


def frames(seconds: int = 5) -> int:
    """Berapa kali layar digambar ulang selama [seconds] detik tanpa disentuh."""
    sh(f"dumpsys gfxinfo {PKG} reset")
    time.sleep(seconds)
    m = re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {PKG}"))
    return int(m.group(1)) if m else -1


def motion() -> None:
    """v3.1: pemandangan jurnal bergerak saat terlihat, dan benar-benar diam saat digulir lewat atau animasi HP dimatikan."""
    start("--ei open_tab 6")
    time.sleep(3)
    still = frames()
    sh("settings put global animator_duration_scale 1")
    sh(f"am force-stop {PKG}")
    launch()
    start("--ei open_tab 6")
    # Cahaya di latar gaya baru ikut bergerak sampai 20 detik sesudah sentuhan terakhir, jadi pemandangannya baru dihitung setelah itu.
    time.sleep(24)
    alive = frames()
    for _ in range(3):
        sh("input swipe 360 1300 360 300 300")
    time.sleep(24)
    away = frames()
    for _ in range(4):
        sh("input swipe 360 600 360 1400 200")
    tap("Tulis curhatan", last=True)
    time.sleep(4)
    behind = frames()
    sh("settings put global animator_duration_scale 0")
    sh(f"am force-stop {PKG}")
    print(f"UKUR saat menulis di atasnya: {behind} gambar dalam 5 detik (kedip kursor termasuk)", flush=True)
    check("pemandangan diam selama menulis", 0 <= behind <= 30, str(behind))
    print(f"UKUR pemandangan dalam 5 detik: {alive} gambar saat terlihat, {away} saat digulir lewat, {still} saat animasi HP mati", flush=True)
    check("pemandangan bergerak saat terlihat", alive > 20, str(alive))
    check("pemandangan berhenti saat tidak terlihat", 0 <= away <= 6, str(away))
    check("pemandangan diam saat animasi HP dimatikan", 0 <= still <= 6, str(still))


def lock() -> None:
    """v3.1: PIN dan kunci seluruh jurnal. Dengan PIN, layar tidak bisa difoto, jadi hanya tulisannya yang diperiksa."""
    start("--ei open_tab 4")
    time.sleep(2)
    tap("Jurnal")
    time.sleep(1)
    shot("66-pilihan-jurnal")
    switch("Kunci seluruh jurnal")
    time.sleep(1.5)
    if check("diminta memasang PIN dulu", find("Masukkan PIN baru") is not None):
        tap("Pakai PIN 4 digit", tries=1)
        digits("2580")
        digits("2580")
    time.sleep(2)
    print("setelah PIN:", seen()[:20])
    launch()
    check("Notara terkunci saat dibuka lagi", find("Notara terkunci") is not None)
    digits("2580")
    start("--ei open_tab 6")
    time.sleep(3)
    now = " | ".join(seen())
    check("halaman Jurnal terkunci", "Jurnalmu terkunci" in now, now[:200])
    check("isi jurnal tidak bocor saat terkunci", not any(w in now for w in (OLD_PAGE, "Kalimat pertama", "Curhatan kedua")))
    start("--ei open_tab 5")
    time.sleep(2)
    sh("input swipe 360 1300 360 300 300")
    time.sleep(1)
    check("Hari ini tidak membocorkan jurnal", not any(w in " | ".join(seen()) for w in (OLD_PAGE, "Kalimat pertama", "Curhatan kedua")))
    start("--ei open_tab 6")
    time.sleep(2)
    tap("Buka jurnal")
    time.sleep(1)
    digits("1111")
    check("PIN salah ditolak", find("Curhatan kedua", exact=False) is None)
    digits("2580")
    time.sleep(1)
    check("PIN benar membuka jurnal", look("Curhatan kedua") is not None)
    # Pilihan dari ikon Notara tidak boleh melewati PIN.
    sh(f"am force-stop {PKG}")
    sh(f"am start -n {PKG}/.ShortcutActivity -a {PKG}.shortcut.JOURNAL")
    time.sleep(5)
    check("pintasan ikon tetap meminta PIN", find("Notara terkunci") is not None and find("Isi curhatan") is None)
    # Sebulan kemudian tidak perlu ditunggu: jam HP dimajukan ke pagi hari suratnya boleh dibuka.
    sh("settings put global auto_time 0")
    today = datetime.strptime(sh("date +%Y-%m-%d").strip().splitlines()[-1], "%Y-%m-%d")
    when = today + timedelta(days=7, hours=8, minutes=59)
    print("setel jam HP:", sh(f"date {when:%m%d%H%M%Y}.20").strip())
    sh(f"am broadcast -a android.intent.action.TIME_SET -p {PKG}")
    texts = ""
    for _ in range(16):
        time.sleep(6)
        texts = sh("dumpsys notification --noredact | grep -E 'android.title|android.text'")
        if "surat" in texts.lower():
            break
    check("pengingat surat muncul tepat harinya", "Ada surat untukmu" in texts, texts[:300])
    check("pengingat surat tidak membocorkan isinya", LETTER not in texts and "Rahasia" not in texts)
    check("aplikasi tetap jalan dengan jurnal terkunci", not crashes(), crashes()[:1500])


def real_pdf() -> None:
    f = Path("/tmp/Biologi.pdf")
    pdf(f, 40)
    adb("push", str(f), "/sdcard/Download/Biologi.pdf")
    sh("content call --method scan_volume --uri content://media --arg external_primary")
    time.sleep(3)
    row = sh("content query --uri content://media/external/file --projection _id:_display_name --where \"_display_name='Biologi.pdf'\"")
    m = re.search(r"_id=(\d+)", row)
    if not check("PDF contoh terdaftar di HP", m is not None, row[:200]):
        return
    uri = f"content://media/external/file/{m.group(1)}"
    start("--ei open_tab 5")
    time.sleep(2)
    share(uri, "application/pdf")
    time.sleep(2)
    shot("20a-pdf-disimpan")
    time.sleep(4)
    shot("20-pdf")
    if not check("PDF asli terbuka", find("Halaman 1 dari 40", exact=False) is not None):
        print(notes_from_app())
    # Digulir dengan jari dulu, baru mencoret, lalu digulir lagi: urutan yang wajar saat membaca.
    sh("input swipe 360 1200 360 1000 300")
    time.sleep(1)
    if tap("Coret dan stabilo"):
        sh("input swipe 140 520 560 760 400")
        time.sleep(1)
        shot("21-pdf-coret")
        tap("Selesai")
    for _ in range(4):
        sh("input swipe 360 1300 360 300 120")
        time.sleep(0.4)
    time.sleep(2)
    shot("22-pdf-gulir")
    page = re.search(r"Halaman (\d+) dari 40", " ".join(seen()))
    check("sesudah Selesai jari menggulir lagi", page is not None and int(page.group(1)) > 3, page.group(0) if page else "")
    check("aplikasi tetap jalan setelah PDF", not crashes(), crashes()[:1500])
    sh("input keyevent 4")
    time.sleep(1)


def editor() -> None:
    """Huruf, coretan, dan gambar sungguhan di catatan, lalu catatannya dibuka lagi."""
    start("--ei open_tab 0")
    time.sleep(2)
    if not tap("Ditulis di versi baru", exact=False):
        return
    tap("Tulis tangan")
    for i, tool in enumerate(("Pena tinta", "Stabilo")):
        tap(tool)
        y = 760 + i * 110
        sh(f"input swipe 120 {y} 600 {y + 30} 500")
        time.sleep(0.6)
    shot("25-coretan")
    tap("Selesai")
    sh("input keyevent 4")
    time.sleep(1)
    adb("push", str(OUT / "20-pdf.png"), "/sdcard/Pictures/contoh.png")
    sh("content call --method scan_volume --uri content://media --arg external_primary")
    time.sleep(3)
    m = re.search(r"_id=(\d+)", sh("content query --uri content://media/external/images/media --projection _id:_display_name --where \"_display_name='contoh.png'\""))
    if not check("foto contoh terdaftar di HP", m is not None):
        return
    uri = f"content://media/external/images/media/{m.group(1)}"
    share(uri, "image/png")
    time.sleep(5)
    shot("26-foto-dibagikan")
    print("setelah foto dibagikan:", seen()[:40])
    # Foto yang baru masuk langsung terpilih.
    if find("Bingkai gambar terpilih") is not None or tap("Gambar, ketuk untuk mengatur", exact=False):
        shot("27-foto-dipilih")
        tap("Lebar penuh 100%")
        shot("28-foto-lebar")
        n = find("Hapus dari halaman")
        y = spot(n)[1] if n is not None else 1450
        sh(f"input swipe 640 {y} 80 {y} 250")
        time.sleep(0.8)
        tap("Pilihan lain")
        if tap("Ambil teks dari gambar"):
            time.sleep(8)
            shot("29-teks-dari-foto")
            check("teks dalam foto terbaca di HP", find("Osmosis", exact=False) is not None)
            sh("input keyevent 4")
            time.sleep(1)
    check("aplikasi tetap jalan setelah mencoret dan menambah foto", not crashes(), crashes()[:1500])
    sh("input keyevent 4")
    time.sleep(1)


def tour() -> None:
    """Halaman lain dibuka satu per satu: tidak boleh ada yang menutup aplikasinya."""
    for name, screen in (("hari-ini", 5), ("pengingat", 1), ("kalender", 2), ("keuangan", 3), ("diri", 6), ("belajar", 7)):
        start(f"--ei open_tab {screen}")
        time.sleep(2.5)
        shot(f"40-{name}")
        if name == "belajar":
            for tab in ("Kartu", "PDF"):
                tap(tab)
                shot(f"41-belajar-{tab.lower()}")
        sh("input keyevent 4")
        time.sleep(0.8)
    start("--ei open_tab 5")
    time.sleep(2)
    if tap("Profil"):
        shot("42-profil")
        sh("input keyevent 4")
        time.sleep(1)
    if tap("Cari di semua data"):
        write("versi")
        time.sleep(1.5)
        shot("43-cari")
        check("pencarian menemukan catatan", find("Catatan dari versi lama", exact=False) is not None)
        sh("input keyevent 4")
        sh("input keyevent 4")
    check("semua halaman terbuka tanpa tertutup sendiri", not crashes(), crashes()[:1500])


def habit(new: str) -> None:
    """Pasang bersih, perkenalan, lalu notifikasi kebiasaan yang ditekan Selesai."""
    adb("uninstall", PKG)
    # Tes surat memajukan jam HP; kembalikan dulu ke jam sebenarnya supaya pengingatnya dijadwalkan untuk besok.
    real = datetime.utcnow() + timedelta(hours=7)
    print("jam HP dikembalikan:", sh(f"date {real:%m%d%H%M%Y}.{real:%S}").strip())
    check(f"{VERSION} dipasang bersih", "Success" in adb("install", "-g", new, timeout=180))
    adb("logcat", "-b", "crash", "-c")
    allow()
    launch()
    time.sleep(2)
    shot("30-perkenalan")
    if not check("perkenalan muncul di pasang bersih", tap("Kenalan sebentar")):
        return
    for i in range(9):
        now = seen()
        shot(f"31-langkah-{i + 1}")
        if "Minum air" in now and "Mulai pakai Notara" not in now and "Olahraga" in now:
            tap("Minum air")
        if "Mulai pakai Notara" in now:
            break
        if not tap("Lanjut"):
            break
    at = next((re.search(r"Minum air, diingatkan (\d\d)\.(\d\d)", t) for t in seen() if "Minum air, diingatkan" in t), None)
    check("jam pengingat ditawarkan", at is not None)
    tap("Mulai pakai Notara", wait=4)
    shot("32-hari-ini")
    if at is None:
        return
    h, m = int(at.group(1)), int(at.group(2))
    # Jam HP dimajukan ke besok, satu menit sebelum pengingatnya.
    sh("settings put global auto_time 0")
    today = datetime.strptime(sh("date +%Y-%m-%d").strip().splitlines()[-1], "%Y-%m-%d")
    when = today + timedelta(days=1, hours=h, minutes=m - 1)
    print("setel jam HP:", sh(f"date {when:%m%d%H%M%Y}.20").strip())
    sh(f"am broadcast -a android.intent.action.TIME_SET -p {PKG}")
    time.sleep(2)
    print(sh(f"dumpsys alarm | grep -A3 {PKG} | head -12"))
    for _ in range(16):
        time.sleep(6)
        if "Minum air" in sh("dumpsys notification --noredact | grep -E 'android.title|android.text'") or "minum air" in sh("dumpsys notification --noredact | grep -E 'android.title|android.text'"):
            break
    print(sh("dumpsys notification --noredact | grep -E 'pkg=com.notara|android.title|android.text' | head -8"))
    sh("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("33-notifikasi")
    texts = " | ".join(seen())
    check("notifikasi kebiasaan muncul dengan kalimat biasa", "inum air" in texts and "Kebiasaan:" not in texts, texts[:300])
    if find("Selesai") is None:
        n = find("inum air", exact=False)
        if n is not None:
            x, y = spot(n)
            sh(f"input swipe {x} {y} {x} {y + 260} 300")
            time.sleep(1)
            shot("33b-dibuka")
    check("tombol Selesai bisa ditekan", tap("Selesai"))
    time.sleep(2)
    shot("34-sesudah-selesai")
    left = sh("dumpsys notification --noredact | grep -c 'pkg=com.notara.app'")
    check("notifikasinya hilang", "inum air" not in " | ".join(seen()), left.strip())
    sh("cmd statusbar collapse")
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(3)
    shot("35-tercentang")
    check("kebiasaannya tercatat", find("Minum air, selesai") is not None)
    check("tidak ada yang tertutup sendiri", not crashes(), crashes()[:1500])


def main() -> int:
    old, new = sys.argv[1:3]
    # Bagian yang dijalankan di emulator ini; tanpa pilihan = semuanya berurutan.
    parts = {
        "catatan": ((upgrade, (old, new)), (real_pdf, ()), (editor, ()), (tour, ())),
        "jurnal": ((upgrade, (old, new)), (journal, ())),
        "kunci": ((upgrade, (old, new)), (motion, ()), (seed, ()), (lock, ())),
        "kebiasaan": ((habit, (new,)),),
        "cepat": ((fast, (old, new)),),
        "backup": ((backup, (old, new)),),
        "alat": ((tools, (old, new)),),
        "waktu": ((anatomy, (old, new)),),
        "gaya": ((looks, (old, new)),),
        "kartu": ((cards, (new, 1)),),
        "kartudiam": ((cards, (new, 0)),),
        "kartulain": ((cards, (new, 1)),),
    }
    chosen = parts[sys.argv[3]] if len(sys.argv) > 3 else ((upgrade, (old, new)), (real_pdf, ()), (editor, ()), (tour, ()), (journal, ()), (motion, ()), (lock, ()), (habit, (new,)))
    sh("wm size 720x1600; wm density 320; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    sh("cmd alarm set-timezone Asia/Jakarta")
    print("pengguna", sh("id -un").strip(), "zona", sh("getprop persist.sys.timezone").strip())
    print("ABI", sh("getprop ro.product.cpu.abilist").strip(), "Android", sh("getprop ro.build.version.release").strip())
    for part, args in chosen:
        try:
            part(*args)
        except Exception as e:  # noqa: BLE001 - satu bagian gagal tidak menghentikan yang lain
            check(f"bagian {getattr(part, '__name__', '?')}", False, repr(e))
    print("RINGKASAN:", "semua lulus" if not failed else f"{len(failed)} gagal: {failed}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
