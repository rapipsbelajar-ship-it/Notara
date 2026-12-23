"""Tes APK rilis di emulator Android sungguhan (GitHub Actions): naik dari versi lama, jurnal, PDF asli, dan notifikasi.

Dijalankan oleh .github/workflows/emulator.yml. Semua langkah dilakukan lewat adb seperti orang memakai HP, dan tiap
langkah difoto. Yang gagal ditulis GAGAL, lalu tesnya tetap lanjut supaya semua masalah kelihatan sekaligus.
"""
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
VERSION = "3.1"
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


def upgrade(old: str, new: str) -> None:
    check("pasang versi lama", "Success" in adb("install", "-g", old, timeout=180))
    allow()
    launch()
    # 3.0 menyambut dengan perkenalan di pasang bersih.
    if not tap("Langsung pakai", tries=2):
        tap("Gunakan tanpa akun")
    time.sleep(2)
    cold("3.0")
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
    # Jurnal bentuk lama: satu tulisan per hari. Hari ini berisi tulisan, kemarin hanya suasana hati.
    start("--ei open_tab 6")
    time.sleep(2)
    tap("Senang")
    tap("Isi jurnal")
    write(OLD_PAGE)
    time.sleep(2.5)
    sh("input keyevent 4")
    time.sleep(1)
    tap("Hari sebelumnya")
    tap("Buruk")
    time.sleep(2.5)
    shot("04-lama-jurnal")
    tap("Hari berikutnya")
    check("jurnal ditulis di versi lama", find(OLD_PAGE, exact=False) is not None)
    sh(f"am force-stop {PKG}")
    adb("logcat", "-b", "crash", "-c")

    check(f"{VERSION} terpasang menimpa versi lama", "Success" in adb("install", "-r", "-g", new, timeout=180))
    info = sh(f"dumpsys package {PKG} | grep -E 'versionName|versionCode'")
    check(f"versinya {VERSION}", f"versionName={VERSION}" in info, info.strip().replace("\n", " "))
    allow()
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
    time.sleep(4)
    alive = frames()
    for _ in range(3):
        sh("input swipe 360 1300 360 300 300")
    time.sleep(3)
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


def ramp(label: str) -> None:
    """Satu foto layar per detik setelah ikon ditekan, lalu sekali lagi dengan jejak benang utama."""
    sh("rm -rf /sdcard/r; mkdir /sdcard/r")
    sh(f"am kill {PKG}")
    time.sleep(1.5)
    out = sh(f"logcat -c; date +%s.%N > /sdcard/r/t; am start {ICON} > /dev/null; for i in 01 02 03 04 05 06 07 08 09 10 11 12 13 14; do sleep 1; date +%s.%N >> /sdcard/r/t; screencap -p /sdcard/r/$i.png; done; cat /sdcard/r/t; ls -l /sdcard/r | awk '{{print $5}}' | tr '\\n' ' '", 120)
    t = [float(x) for x in re.findall(r"\d{10}\.\d+", out)]
    print("RAMP", label, [round(x - t[0], 1) for x in t[1:]], out.splitlines()[-1])
    adb("pull", "/sdcard/r", str(OUT / f"r-{label}"))
    for f in sorted((OUT / f"r-{label}").glob("*.png")):
        f.rename(OUT / f"r-{label}-{f.name}")
    print("\n".join("LOG " + l[:220] for l in adb("logcat", "-d", "-v", "time").splitlines() if re.search(r"Displayed|Fully|Choreographer|Skipped|Davey|Waiting|nota", l))[:6000])
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am kill {PKG}; rm -rf /data/anr/*")
    time.sleep(1.5)
    sh(f"am start {ICON} > /dev/null; for i in 1 2 3 4 5 6 7 8; do sleep 0.9; kill -3 $(pidof {PKG}); top -H -b -n 1 -p $(pidof {PKG}) | sed -n '6,12p' >> /data/local/tmp/top-{label}; done; sleep 1", 60)
    print(sh(f"cat /data/local/tmp/top-{label}")[:5000])
    raw = sh("cat /data/anr/* 2>/dev/null", 60)
    for i, chunk in enumerate(re.split(r"\n(?=----- pid )", raw)):
        m = re.search(r'"main" prio.*?(?=\n\n)', chunk, re.S)
        if m: print(f"JEJAK {label} {i}\n" + m.group(0)[:3500])


def waktu(new: str) -> None:
    adb("install", "-g", new, timeout=180)
    allow()
    launch()
    if not tap("Langsung pakai", tries=1):
        tap("Gunakan tanpa akun")
    time.sleep(2)
    launch()
    sh("input keyevent 3")
    time.sleep(2)
    ramp("hari-ini")
    start("--ei open_tab 6")
    time.sleep(3)
    sh("input keyevent 3")
    time.sleep(2)
    ramp("jurnal")
    tap("Tulis curhatan", last=True)
    time.sleep(2)
    write("Tulisan untuk diukur")
    time.sleep(2)
    sh("input keyevent 3")
    time.sleep(2)
    ramp("curhatan")
    tap("Kembali ke Jurnal")
    start("--ei open_tab 0")
    time.sleep(2)
    tap("Catatan baru", last=True)
    time.sleep(3)
    write("Catatan untuk diukur")
    time.sleep(2)
    sh("input keyevent 3")
    time.sleep(2)
    ramp("catatan")


def main() -> int:
    old, new = sys.argv[1:3]
    # Bagian yang dijalankan di emulator ini; tanpa pilihan = semuanya berurutan.
    parts = {
        "catatan": ((upgrade, (old, new)), (real_pdf, ()), (editor, ()), (tour, ())),
        "jurnal": ((upgrade, (old, new)), (journal, ())),
        "kunci": ((upgrade, (old, new)), (motion, ()), (seed, ()), (lock, ())),
        "kebiasaan": ((habit, (new,)),),
        "waktu": ((waktu, (new,)),),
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
