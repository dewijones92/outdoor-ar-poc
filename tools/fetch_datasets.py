#!/usr/bin/env python3
"""Fetch and SHA-256-verify external ARCore test datasets defined in datasets/manifest.json."""

from __future__ import annotations

import argparse
import hashlib
import json
import pathlib
import sys
import urllib.request

CHUNK_BYTES = 1024 * 1024


def compute_sha256(path: pathlib.Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        while True:
            chunk = handle.read(CHUNK_BYTES)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def download_file(url: str, dest: pathlib.Path) -> None:
    tmp_path = dest.with_suffix(dest.suffix + ".part")
    req = urllib.request.Request(url, headers={"User-Agent": "outdoor-ar-poc-dataset-fetcher/1.0"})
    try:
        with urllib.request.urlopen(req, timeout=120) as response, tmp_path.open("wb") as out:
            while True:
                chunk = response.read(CHUNK_BYTES)
                if not chunk:
                    break
                out.write(chunk)
        tmp_path.replace(dest)
    except Exception:
        if tmp_path.exists():
            tmp_path.unlink()
        raise


def verify_or_fetch(entry: dict, cache_dir: pathlib.Path, verify_only: bool) -> pathlib.Path:
    file_name = entry["fileName"]
    expected_sha = entry["sha256"].lower()
    expected_size = int(entry["sizeBytes"])
    target = cache_dir / file_name

    if target.is_file():
        actual_size = target.stat().st_size
        actual_sha = compute_sha256(target)
        if actual_size == expected_size and actual_sha == expected_sha:
            print(f"[ok] {file_name} verified from cache ({actual_size} bytes, sha256={actual_sha[:12]}...)")
            return target
        print(
            f"[warn] Cached {file_name} mismatch (size={actual_size} vs {expected_size}, "
            f"sha={actual_sha[:12]} vs {expected_sha[:12]}).",
            file=sys.stderr,
        )
        if verify_only:
            raise RuntimeError(f"Checksum mismatch for cached {file_name}")
        target.unlink()

    if verify_only:
        raise FileNotFoundError(f"Missing dataset in cache: {target}")

    cache_dir.mkdir(parents=True, exist_ok=True)
    print(f"[fetch] Downloading {file_name} ({expected_size / (1024 * 1024):.1f} MB)...")
    download_file(entry["url"], target)

    actual_size = target.stat().st_size
    actual_sha = compute_sha256(target)
    if actual_size != expected_size or actual_sha != expected_sha:
        target.unlink(missing_ok=True)
        raise RuntimeError(
            f"SHA-256 verification failed for {file_name}: "
            f"expected {expected_sha} ({expected_size} B), got {actual_sha} ({actual_size} B)"
        )
    print(f"[ok] {file_name} downloaded and verified (sha256={actual_sha[:12]}...)")
    return target


def main() -> int:
    parser = argparse.ArgumentParser(description="Download and verify external AR test datasets.")
    parser.add_argument(
        "--manifest",
        type=pathlib.Path,
        default=pathlib.Path("datasets/manifest.json"),
        help="Path to datasets manifest JSON.",
    )
    parser.add_argument(
        "--cache-dir",
        type=pathlib.Path,
        default=pathlib.Path("datasets/cache"),
        help="Directory to store verified dataset files.",
    )
    parser.add_argument("--dataset", type=str, default=None, help="Optional single dataset id to fetch.")
    parser.add_argument("--verify-only", action="store_true", help="Fail if missing instead of downloading.")
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    entries = manifest.get("datasets", [])
    if args.dataset:
        entries = [item for item in entries if item.get("id") == args.dataset]
        if not entries:
            print(f"[error] Unknown dataset id: {args.dataset}", file=sys.stderr)
            return 2

    for entry in entries:
        verify_or_fetch(entry, args.cache_dir, args.verify_only)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
