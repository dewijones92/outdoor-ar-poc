#!/usr/bin/env bash
set -euo pipefail

run="${1:-}"
if [[ ! "$run" =~ ^[0-9]+$ ]]; then
  echo "Give the number of the Web CI run whose pictures you want, for example:" >&2
  echo "  tools/approve_pictures.sh 1234567890" >&2
  exit 1
fi

cd "$(dirname "$0")/.."
approved=web/tests/approved-pictures
downloaded="$(mktemp -d)"
trap 'rm -rf "$downloaded"' EXIT

gh run download "$run" --name new-pictures --dir "$downloaded"
mkdir -p "$approved"
cp -r "$downloaded/." "$approved/"

echo "These pictures are new or changed:"
git status --short --untracked-files=all -- "$approved"
echo "Open every one of them. Commit it only if the screen looks right; if not, fix the app instead."
