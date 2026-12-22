#!/usr/bin/env bash
set -euo pipefail

WIN_ROOT="/mnt/c/Users/dhire/OneDrive/Desktop/Airdrop"
MOD_SRC="$WIN_ROOT/qualcomm-airdrop/magisk-module"
OUT_DIR="$WIN_ROOT/work-s23/out"
KO_PATH="$OUT_DIR/qca_cld3_qca6490-awdl.ko"
OWLY_PATH="$OUT_DIR/owly-aarch64-musl"
OUT_ZIP="$OUT_DIR/s23-airdrop-ksu-v1.0.0.zip"

STAGE_DIR="$(mktemp -d "/tmp/s23-airdrop-ksu.XXXXXX")"
trap 'rm -rf "$STAGE_DIR"' EXIT

cp -a "$MOD_SRC/." "$STAGE_DIR/"
mkdir -p "$STAGE_DIR/bin"
cp "$KO_PATH" "$STAGE_DIR/qca_cld3_qca6490-awdl.ko"
cp "$OWLY_PATH" "$STAGE_DIR/bin/owly"

# Strip CRLF from shell scripts before patching
sed -i 's/\r$//' \
  "$STAGE_DIR/META-INF/com/google/android/update-binary" \
  "$STAGE_DIR/META-INF/com/google/android/updater-script" \
  "$STAGE_DIR/customize.sh" \
  "$STAGE_DIR/service.sh" \
  "$STAGE_DIR/uninstall.sh" \
  "$STAGE_DIR/module.prop" \
  "$STAGE_DIR/sepolicy.rule" \
  "$STAGE_DIR/bin/airdropctl" \
  "$STAGE_DIR/bin/airdropd"

# Adapt module scripts from Motorola Razr (qca_cld3_peach_v2) -> Galaxy S23 (qca6490)
# Keep id=razr-airdrop and CFG_DIR=/data/adb/razr-airdrop so razr-airdrop.apk works seamlessly.
for f in "$STAGE_DIR/customize.sh" "$STAGE_DIR/service.sh" "$STAGE_DIR/bin/airdropctl"; do
  sed -i 's/qca_cld3_peach_v2-awdl\.ko/qca_cld3_qca6490-awdl.ko/g' "$f"
  sed -i 's/qca_cld3_peach_v2/qca6490/g' "$f"
done

sed -i 's/Razr 60 Ultra/Galaxy S23 (SM-S911B)/g' \
  "$STAGE_DIR/customize.sh" \
  "$STAGE_DIR/service.sh" \
  "$STAGE_DIR/module.prop" \
  "$STAGE_DIR/bin/airdropctl" \
  "$STAGE_DIR/bin/airdropd"

sed -i 's/SM8750 \/ WCN7851/SM8550 \/ QCA6490 (WCN6855)/g' "$STAGE_DIR/module.prop"
sed -i 's/qca_cld3_peach_v2-awdl\.ko/qca_cld3_qca6490-awdl.ko/g' "$STAGE_DIR/module.prop"
sed -i 's/Motorola Galaxy S23/Samsung Galaxy S23/g' "$STAGE_DIR/module.prop"

chmod 0755 \
  "$STAGE_DIR/META-INF/com/google/android/update-binary" \
  "$STAGE_DIR/customize.sh" \
  "$STAGE_DIR/service.sh" \
  "$STAGE_DIR/uninstall.sh" \
  "$STAGE_DIR/bin/owly" \
  "$STAGE_DIR/bin/airdropctl" \
  "$STAGE_DIR/bin/airdropd"
chmod 0644 \
  "$STAGE_DIR/META-INF/com/google/android/updater-script" \
  "$STAGE_DIR/module.prop" \
  "$STAGE_DIR/sepolicy.rule" \
  "$STAGE_DIR/qca_cld3_qca6490-awdl.ko"

(
  cd "$STAGE_DIR"
  sha256sum qca_cld3_qca6490-awdl.ko bin/owly bin/airdropctl bin/airdropd service.sh sepolicy.rule > SHA256SUMS.txt
)
chmod 0644 "$STAGE_DIR/SHA256SUMS.txt"

rm -f "$OUT_ZIP"
python3 - "$STAGE_DIR" "$OUT_ZIP" <<'PY'
import os, stat, sys, zipfile
stage_dir, out_zip = sys.argv[1], sys.argv[2]
entries = []
for root, dirs, files in os.walk(stage_dir):
    dirs.sort()
    files.sort()
    for name in files:
        full = os.path.join(root, name)
        rel = os.path.relpath(full, stage_dir).replace(os.sep, "/")
        entries.append((full, rel))
with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
    for full, rel in entries:
        st = os.stat(full)
        mode = stat.S_IMODE(st.st_mode)
        zi = zipfile.ZipInfo(rel, date_time=(2026, 12, 22, 0, 0, 0))
        zi.create_system = 3
        zi.external_attr = (stat.S_IFREG | mode) << 16
        zi.compress_type = zipfile.ZIP_DEFLATED
        with open(full, "rb") as fh:
            zf.writestr(zi, fh.read())
print(f"Packaged {len(entries)} files -> {out_zip}")
PY

sha256sum "$OUT_ZIP"
ls -lh "$OUT_ZIP"
