#!/usr/bin/env bash
# Mengunduh artwork OpenMoji (PNG 72x72, berwarna) ke assets Android supaya dibundel di APK.
# Dipakai otomatis oleh GitHub Actions; di PC jalankan sekali: bash tools/fetch-openmoji.sh
# Sumber: https://github.com/hfg-gmuend/openmoji  (lisensi CC BY-SA 4.0)
set -euo pipefail
DEST="${1:-app/src/main/assets/openmoji}"
URL="${OPENMOJI_URL:-https://github.com/hfg-gmuend/openmoji/releases/latest/download/openmoji-72x72-color.zip}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "Mengunduh OpenMoji..."
curl -fL --retry 3 -o "$TMP/openmoji.zip" "$URL"
unzip -q "$TMP/openmoji.zip" -d "$TMP/x"

mkdir -p "$DEST"
rm -f "$DEST"/*.png
n=0
while IFS= read -r f; do
  b="$(basename "$f")"
  first="${b%%[-.]*}"
  [[ "$first" =~ ^[0-9A-Fa-f]+$ ]] || continue
  v=$((16#$first))
  # lewati "extras" OpenMoji (kode private-use E000-F8FF), bukan emoji Unicode standar
  if [ "$v" -ge $((16#E000)) ] && [ "$v" -le $((16#F8FF)) ]; then continue; fi
  cp "$f" "$DEST/$b"
  n=$((n + 1))
done < <(find "$TMP/x" -type f -name '*.png')

if [ "$n" -lt 1000 ]; then
  echo "GAGAL: hanya $n file emoji, harusnya ribuan. Cek URL/isi zip." >&2
  exit 1
fi
echo "OK: $n emoji OpenMoji disalin ke $DEST"
