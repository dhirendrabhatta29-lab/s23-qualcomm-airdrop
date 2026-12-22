#!/system/bin/sh
# Razr 60 Ultra Native AirDrop — Magisk / KernelSU late_start service
# Strictly RAM-only: never modifies /vendor, /vendor_dlkm, or /boot.

MODDIR="${0%/*}"
RUN_DIR="/data/local/tmp/awdl"
CFG_DIR="/data/adb/razr-airdrop"
LOG="$RUN_DIR/service.log"

mkdir -p "$RUN_DIR" "$CFG_DIR"
chmod 0755 "$RUN_DIR" "$CFG_DIR"

log() {
  echo "$(date '+%Y-%m-%d %H:%M:%S') [service] $*" >> "$LOG"
}

# 1. Wait for Android boot completion
log "Waiting for sys.boot_completed=1"
i=0
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 2
  i=$((i + 1))
  [ "$i" -ge 90 ] && break
done
log "Boot completed (waited $((i * 2))s)"

# 2. Wait briefly for stock Wi-Fi driver to settle before RAM swap
i=0
while ! grep -q '^qca_cld3_peach_v2 ' /proc/modules 2>/dev/null; do
  sleep 1
  i=$((i + 1))
  [ "$i" -ge 30 ] && break
done

# 3. Load patched AWDL kernel module strictly in RAM
if [ ! -e /sys/module/qca_cld3_peach_v2/parameters/awdl_enable ]; then
  log "Loading RAM-only qca_cld3_peach_v2-awdl.ko"
  "$MODDIR/bin/airdropctl" load >> "$LOG" 2>&1 || log "WARN: module load returned $?"
else
  log "Patched qca_cld3_peach_v2-awdl.ko already active"
fi

# 4. Launch lightweight control & supervision daemon
if [ -x "$MODDIR/bin/airdropd" ]; then
  log "Starting airdropd"
  nohup "$MODDIR/bin/airdropd" >> "$RUN_DIR/airdropd.log" 2>&1 &
fi

# 5. Built-in Quick Share integration: always enabled by default on boot
if [ -f "$CFG_DIR/config.env" ]; then
  # shellcheck disable=SC1090
  . "$CFG_DIR/config.env"
fi
DEFAULT_MODE="${PREFERRED_MODE:-ask}"
[ "$DEFAULT_MODE" = "off" ] && DEFAULT_MODE="ask"
log "Starting AirDrop by default (mode=${DEFAULT_MODE})"
"$MODDIR/bin/airdropctl" start "$DEFAULT_MODE" >> "$LOG" 2>&1 || log "WARN: default start returned $?"

# Wire Android's Quick Share sheet entry point to the unified Quick Share + AirDrop sheet
settings put secure nearby_sharing_component "com.th0rgal.razrairdrop/com.th0rgal.razrairdrop.ShareActivity" >/dev/null 2>&1 || true
