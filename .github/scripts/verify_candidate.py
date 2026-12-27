"""Bind the deployed test APK to the build commit and all required test jobs."""
import argparse
import hashlib
import re
from pathlib import Path


def verify_artifact(directory: Path, expected_commit: str) -> str:
    commit = (directory / "COMMIT").read_text().strip()
    if not re.fullmatch(r"[0-9a-f]{40}", expected_commit) or commit != expected_commit:
        raise ValueError("APK commit does not match the workflow commit")
    checksum = (directory / "SHA256SUMS").read_text()
    match = re.fullmatch(r"([0-9a-f]{64})  Notara\.apk\n?", checksum)
    if not match:
        raise ValueError("Expected exactly one SHA-256 checksum for Notara.apk")
    with (directory / "Notara.apk").open("rb") as apk:
        actual = hashlib.file_digest(apk, "sha256").hexdigest()
    if actual != match.group(1):
        raise ValueError("APK SHA-256 does not match the build artifact")
    return actual


def verify_required_jobs(build: str, ui: str, emulator: str) -> None:
    jobs = {"build": build, "UI": ui, "emulator": emulator}
    incomplete = [f"{name}={result}" for name, result in jobs.items() if result != "success"]
    if incomplete:
        raise ValueError("Required jobs not successful: " + ", ".join(incomplete))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("commit")
    parser.add_argument("--jobs", nargs=3, metavar=("BUILD", "UI", "EMULATOR"))
    args = parser.parse_args()
    if args.jobs is not None:
        verify_required_jobs(*args.jobs)
    print(f"Verified APK for {args.commit}: SHA-256 {verify_artifact(args.directory, args.commit)}")


if __name__ == "__main__":
    main()
