#!/system/bin/sh
# Galaxy S23 (SM-S911B) Native AirDrop — KernelSU / Magisk late_start service
# Strictly RAM-only: never modifies /vendor, /vendor_dlkm, or /boot.

MODDIR="${0%/*}"
RUN_DIR="/data/local/tmp/awdl"
CFG_DIR="/data/adb/razr-airdrop"
LOCK_DIR="$RUN_DIR/.service.lock"
LOG="$RUN_DIR/service.log"

mkdir -p "$RUN_DIR" "$CFG_DIR"
chmod 0755 "$RUN_DIR" "$CFG_DIR"

log() {
  echo "$(date '+%Y-%m-%d %H:%M:%S') [service] $*" >> "$LOG"
}

# Single-instance guard so soft restarts never spawn duplicate service.sh runs
if ! mkdir "$LOCK_DIR" 2>/dev/null; then
  lock_age=0
  if [ -d "$LOCK_DIR" ]; then
    now="$(date +%s 2>/dev/null || echo 0)"
    mtime="$(stat -c %Y "$LOCK_DIR" 2>/dev/null || echo 0)"
    lock_age=$((now - mtime))
  fi
  if [ "$lock_age" -lt 120 ]; then
    log "Another service.sh instance is already running; skipping"
    exit 0
  fi
  rmdir "$LOCK_DIR" 2>/dev/null || true
  mkdir "$LOCK_DIR" 2>/dev/null || exit 0
fi
trap 'rmdir "$LOCK_DIR" 2>/dev/null || true' EXIT TERM INT

# 1. Wait for Android boot completion
log "Waiting for sys.boot_completed=1"
i=0
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 2
  i=$((i + 1))
  [ "$i" -ge 90 ] && break
done
# Extra settle delay so system_server, wificond, and Zygisk/Vector finish initializing
sleep 5
log "Boot completed (waited $((i * 2 + 5))s)"

# 2. Wait briefly for stock Wi-Fi driver to settle before RAM swap
i=0
while ! grep -q '^qca6490 ' /proc/modules 2>/dev/null; do
  sleep 1
  i=$((i + 1))
  [ "$i" -ge 30 ] && break
done

# 3. Load patched AWDL kernel module strictly in RAM (skip if already loaded on soft restart)
if [ ! -e /sys/module/qca6490/parameters/awdl_enable ]; then
  log "Loading RAM-only qca_cld3_qca6490-awdl.ko"
  "$MODDIR/bin/airdropctl" load >> "$LOG" 2>&1 || log "WARN: module load returned $?"
else
  log "Patched qca_cld3_qca6490-awdl.ko already active"
fi

# 4. Launch lightweight control & supervision daemon (single instance)
if [ -x "$MODDIR/bin/airdropd" ]; then
  log "Starting airdropd"
  nohup "$MODDIR/bin/airdropd" >> "$RUN_DIR/airdropd.log" 2>&1 &
fi

# 5. Honor user's saved AUTO_START and PREFERRED_MODE (do NOT force AirDrop on when set to off)
AUTO_START="0"
PREFERRED_MODE="off"
if [ -f "$CFG_DIR/config.env" ]; then
  # shellcheck disable=SC1090
  . "$CFG_DIR/config.env"
fi

if [ "${AUTO_START:-0}" = "1" ] && [ "${PREFERRED_MODE:-off}" != "off" ]; then
  log "Starting AirDrop (mode=${PREFERRED_MODE})"
  "$MODDIR/bin/airdropctl" start "$PREFERRED_MODE" >> "$LOG" 2>&1 || log "WARN: start returned $?"
else
  log "AirDrop left idle on boot (AUTO_START=${AUTO_START:-0}, PREFERRED_MODE=${PREFERRED_MODE:-off})"
fi

# Wire Android's Quick Share sheet entry point to the unified Quick Share + AirDrop sheet
settings put secure nearby_sharing_component "com.th0rgal.razrairdrop/com.th0rgal.razrairdrop.ShareActivity" >/dev/null 2>&1 || true
