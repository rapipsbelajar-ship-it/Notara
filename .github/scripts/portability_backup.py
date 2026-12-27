"""Synthetic-only old export / fresh-install restore test on separate disposable AVDs.

The source app is left installed. The second APK is signed by a throwaway CI
identity; it is never uploaded or distributed. No production key or app ID is changed.
"""
import sys
import time
from pathlib import Path

import emulator as e

SECRET = "fixture-notara-2026"
WRONG = "fixture-wrong-password"
AMOUNT = "314159"


def initialize() -> None:
    e.sh("wm size 720x1600; wm density 320; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    e.adb("root")
    time.sleep(3)
    e.adb("wait-for-device")
    e.sh("cmd alarm set-timezone Asia/Jakarta")


def require(name: str, ok: bool) -> None:
    if not e.check(name, ok):
        raise AssertionError(name)


def open_backup() -> None:
    e.start("--ei open_tab 4")
    time.sleep(2)
    require("halaman backup tersedia", e.look("Backup") is not None and e.tap("Backup", exact=False))
    time.sleep(1.5)


def verify_finance() -> None:
    e.start("--ei open_tab 3")
    time.sleep(3)
    require("saldo fixture 314.159 tetap utuh", any("314.159" in v for v in e.seen()))


def export_legacy(old: str, fixture: Path) -> None:
    initialize()
    e.install_old(old)
    e.launch()
    e.start("--es quick_add INCOME")
    time.sleep(3)
    e.enter_money_checked(AMOUNT)
    if "mInputShown=true" in e.sh("dumpsys input_method"):
        e.sh("input keyevent 4")
        time.sleep(1)
    if e.find("GoPay") is None:
        e.sh("input swipe 360 1100 360 700 400")
        time.sleep(1)
    require("pilih dompet fixture", e.tap("GoPay"))
    require("simpan transaksi fixture", e.tap("Simpan"))
    verify_finance()

    open_backup()
    require("buat backup pada versi lama", e.tap("Buat file backup"))
    time.sleep(1.5)
    e.fill(0, SECRET)
    e.fill(1, SECRET)
    e.sh("input keyevent 4")
    time.sleep(1)
    require("simpan backup terenkripsi", e.look("Pilih tempat simpan", swipes=3) is not None and e.tap("Pilih tempat simpan"))
    time.sleep(2)
    require("simpan melalui pemilih berkas", e.tap("SAVE", tries=2) or e.tap("Save", tries=2))
    time.sleep(6)
    require("backup lama dibuka ulang dan cocok", e.find("Backup lengkap") is not None and e.find("sudah dibuka lagi dan isinya cocok", exact=False) is not None)
    paths = e.sh("find /sdcard/Download /sdcard/Documents -type f -name 'Notara-*.ntbak' 2>/dev/null").splitlines()
    require("tepat satu file backup terenkripsi fixture", len(paths) == 1)
    fixture.parent.mkdir(parents=True, exist_ok=True)
    e.adb("pull", paths[0], str(fixture))
    require("file backup tersedia di runner", fixture.is_file() and fixture.stat().st_size > 0)
    e.sh("input keyevent 4")
    require("sumber 3.3 masih memiliki catatan dan jurnal", e.old_data("sumber 3.3 tetap utuh"))
    verify_finance()
    e.sh(f"am force-stop {e.PKG}")
    e.sh("sync")
    print("Ekspor berhasil; AVD sumber tidak dihapus.", flush=True)


def restore_fresh(new: str, fixture: Path) -> None:
    initialize()
    require("AVD tujuan tidak mempunyai paket lama", "package:" not in e.sh(f"pm path {e.PKG}"))
    require("instalasi fresh dengan signer CI sementara", "Success" in e.adb("install", "-g", new, timeout=180))
    e.allow()
    e.launch()
    if not e.tap("Langsung pakai", tries=3):
        e.tap("Gunakan tanpa akun")
    time.sleep(2)
    e.start("--ei open_tab 0")
    time.sleep(2)
    require("tujuan kosong sebelum restore", e.find("Catatan dari versi lama", exact=False) is None)
    e.sh("mkdir -p /sdcard/Download")
    e.adb("push", str(fixture), "/sdcard/Download/Notara-portability.ntbak")
    open_backup()
    require("pilih pulihkan dari file", e.tap("Pulihkan dari file"))
    time.sleep(3)
    if not e.tap("Notara-portability.ntbak", exact=False, last=True, tries=2):
        e.tap("Show roots")
        e.tap("Downloads", last=True)
        time.sleep(1.5)
        require("file export 3.3 ditemukan", e.tap("Notara-portability.ntbak", exact=False, last=True))
    time.sleep(3)
    e.fill(0, WRONG)
    require("coba sandi salah", e.tap("Buka", last=True))
    time.sleep(5)
    e.shot("portable-wrong-password")
    require("sandi salah ditolak sebelum ada opsi ganti data",
            e.find("Kata sandinya tidak cocok.", exact=False) is not None and e.find("Ganti dengan backup ini") is None)
    e.fill(0, SECRET)
    require("buka dengan sandi yang benar", e.tap("Buka", last=True))
    time.sleep(6)
    e.shot("portable-compare")
    require("bandingkan data sebelum mengganti", e.look("Ganti dengan backup ini", swipes=4) is not None)
    require("restore fixture terenkripsi", e.tap("Ganti dengan backup ini"))
    time.sleep(8)
    e.shot("portable-restored")
    require("restore selesai", e.find("Selesai dipulihkan") is not None)
    require("catatan dan curhatan terpulihkan", e.old_data("catatan dan jurnal hasil restore"))
    verify_finance()
    require("tidak crash", not e.crashes())
    e.forget_log()
    require("catatan dan jurnal bertahan sesudah restart", e.old_data("restore setelah restart"))
    verify_finance()


def main() -> int:
    phase, apk, fixture = sys.argv[1:4]
    if phase == "export":
        export_legacy(apk, Path(fixture))
    elif phase == "restore":
        restore_fresh(apk, Path(fixture))
    else:
        raise ValueError(phase)
    print("PORTABILITY:", "semua lulus" if not e.failed else f"{len(e.failed)} gagal: {e.failed}")
    return 1 if e.failed else 0


if __name__ == "__main__":
    sys.exit(main())
