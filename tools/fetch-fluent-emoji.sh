#!/usr/bin/env bash
# Bundel Fluent Emoji 3D (Microsoft) ke APK. Sumber: shuding/fluentui-emoji-unicode,
# yang mengorganisasi artwork Fluent Emoji berdasarkan kode Unicode.
# Jalankan dari root project: bash tools/fetch-fluent-emoji.sh
set -euo pipefail
DEST="${1:-app/src/main/assets/openmoji}"
URL="${FLUENT_EMOJI_URL:-https://github.com/shuding/fluentui-emoji-unicode/archive/refs/heads/main.zip}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "Mengunduh Fluent Emoji..."
curl -fL --retry 3 -o "$TMP/fluent.zip" "$URL"
unzip -q "$TMP/fluent.zip" -d "$TMP/x"
mkdir -p "$DEST"
rm -f "$DEST"/*.png
n=0
while IFS= read -r f; do
  b="$(basename "$f")"
  # Hanya artwork 3D; nama sumber: unicode_3d.png -> unicode.png
  [[ "$b" == *_3d.png ]] || continue
  code="${b%_3d.png}"
  [[ "$code" =~ ^[0-9A-Fa-f]+([_-][0-9A-Fa-f]+)*$ ]] || continue
  first="${code%%[-_]*}"
  v=$((16#$first))
  if [ "$v" -ge $((16#E000)) ] && [ "$v" -le $((16#F8FF)) ]; then continue; fi
  cp "$f" "$DEST/${code//_/-}.png"
  n=$((n + 1))
done < <(find "$TMP/x" -type f -name '*_3d.png')

if [ "$n" -lt 500 ]; then
  echo "GAGAL: hanya $n file Fluent Emoji ditemukan. Cek struktur sumber." >&2
  exit 1
fi
echo "OK: $n Fluent Emoji 3D dibundel ke $DEST"
