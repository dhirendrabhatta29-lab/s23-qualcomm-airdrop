#!/usr/bin/env bash
set -euo pipefail

WIN_ROOT="/mnt/c/Users/dhire/OneDrive/Desktop/Airdrop"
WORK="$HOME/s23-airdrop-build"
KSRC="$WORK/src/kernel"
MSRC="$WORK/src/modules"
KOUT="$WORK/kbuild-out"
OUT="$WORK/out"
CLANG_DIR="$WORK/toolchains/clang-r450784e"
BT_DIR="$WORK/toolchains/build-tools"
PBT_DIR="$WORK/toolchains/plat-build-tools"
JOBS="$(nproc)"

export PATH="$CLANG_DIR/bin:$PBT_DIR/bin:$BT_DIR/bin:$PATH"
export LD_LIBRARY_PATH="$BT_DIR/lib64:$PBT_DIR/lib64:${LD_LIBRARY_PATH:-}"
export BISON_PKGDATADIR="$PBT_DIR/share/bison"
export M4="$PBT_DIR/bin/m4"
export CC="$CLANG_DIR/bin/clang"
export LD="$CLANG_DIR/bin/ld.lld"

mkdir -p "$KOUT" "$OUT"

# 1. Match stock kernel SUBLEVEL (5.15.197) so vermagic matches exactly
sed -i 's/^SUBLEVEL = .*/SUBLEVEL = 197/' "$KSRC/Makefile"

# 2. Prepare .config from running S23 /proc/config.gz + vendor cfg80211/mac80211 options
cp "$WIN_ROOT/work-s23/stock/s23_kernel.config" "$KOUT/.config"
cat >> "$KOUT/.config" << 'EOF'
CONFIG_CFG80211=m
CONFIG_NL80211_TESTMODE=y
CONFIG_MAC80211=m
CONFIG_CFG80211_REQUIRE_SIGNED_REGDB=y
CONFIG_CFG80211_USE_KERNEL_REGDB_KEYS=y
# CONFIG_CFG80211_DEFAULT_PS is not set
# CONFIG_CFG80211_CRDA_SUPPORT is not set
# CONFIG_CFG80211_WEXT is not set
CONFIG_QCOM_VA_MINIDUMP=m
EOF

sed -i 's|^CONFIG_LOCALVERSION_AUTO=y|# CONFIG_LOCALVERSION_AUTO is not set|' "$KOUT/.config"
sed -i 's|^CONFIG_MODULE_SIG_ALL=y|# CONFIG_MODULE_SIG_ALL is not set|' "$KOUT/.config"
sed -i 's|^CONFIG_UNUSED_KSYMS_WHITELIST=.*|CONFIG_UNUSED_KSYMS_WHITELIST=""|' "$KOUT/.config"
sed -i 's|^CONFIG_TRIM_UNUSED_KSYMS=y|# CONFIG_TRIM_UNUSED_KSYMS is not set|' "$KOUT/.config"

printf '%s\n' '-android13-8-34343818-abS911BXXSAGZK4' > "$KOUT/localversion-android"

echo "=== [1] olddefconfig ==="
make -C "$KSRC" O="$KOUT" \
  ARCH=arm64 LLVM=1 LLVM_IAS=1 LOCALVERSION="" \
  HOSTCC=gcc \
  olddefconfig

echo "=== [2] prepare & scripts ==="
make -k -C "$KSRC" O="$KOUT" -j"$JOBS" \
  ARCH=arm64 LLVM=1 LLVM_IAS=1 LOCALVERSION="" \
  HOSTCC=gcc \
  prepare scripts || true

echo "=== [3] scripts/module.lds ==="
"$CC" -E -P -D__KERNEL__ -D__ASSEMBLY__ -DLINKER_SCRIPT \
  -I"$KSRC/arch/arm64/include" -I"$KOUT/arch/arm64/include/generated" \
  -I"$KSRC/include" -I"$KOUT/include" \
  -include "$KSRC/include/linux/kconfig.h" \
  "$KSRC/scripts/module.lds.S" \
  -o "$KOUT/scripts/module.lds"

echo "=== [4] Module.symvers ==="
cp "$WIN_ROOT/work-s23/stock/Module.symvers" "$KOUT/Module.symvers"

echo "=== [5] Build baseline qca_cld3_qca6490.ko ==="
WLAN_BASE="$WORK/src/wlan-baseline"
if [ ! -d "$WLAN_BASE/qcacld-3.0" ]; then
  mkdir -p "$WLAN_BASE"
  cp -a "$MSRC/qcom/opensource/wlan/qcacld-3.0" "$WLAN_BASE/"
  cp -a "$MSRC/qcom/opensource/wlan/qca-wifi-host-cmn" "$WLAN_BASE/"
  cp -a "$MSRC/qcom/opensource/wlan/fw-api" "$WLAN_BASE/"
  cp -a "$MSRC/qcom/opensource/wlan/platform" "$WLAN_BASE/"
fi
ln -sfn ../qca-wifi-host-cmn "$WLAN_BASE/qcacld-3.0/cmn"
ln -sfn ../fw-api "$WLAN_BASE/qcacld-3.0/api"

make -C "$KSRC" O="$KOUT" \
  M="$WLAN_BASE/qcacld-3.0" \
  ARCH=arm64 LLVM=1 LLVM_IAS=1 LOCALVERSION="" \
  KBUILD_MODPOST_WARN=0 \
  WLAN_ROOT="$WLAN_BASE/qcacld-3.0" \
  WLAN_COMMON_ROOT="cmn" \
  WLAN_COMMON_INC="$WLAN_BASE/qca-wifi-host-cmn" \
  WLAN_FW_API="$WLAN_BASE/fw-api" \
  WLAN_PLATFORM_INC="$WLAN_BASE/platform/inc" \
  CONFIG_QCA_CLD_WLAN=m \
  CONFIG_CNSS_OUT_OF_TREE=y \
  CONFIG_CNSS2=m \
  CONFIG_ICNSS2=m \
  CONFIG_CNSS2_QMI=y \
  CONFIG_ICNSS2_QMI=y \
  CONFIG_CNSS_QMI_SVC=m \
  CONFIG_CNSS_PLAT_IPC_QMI_SVC=m \
  CONFIG_CNSS_GENL=m \
  CONFIG_WCNSS_MEM_PRE_ALLOC=m \
  CONFIG_CNSS_UTILS=m \
  CONFIG_CNSS_HW_SECURE_DISABLE=y \
  CONFIG_BUS_AUTO_SUSPEND=y \
  BOARD_PLATFORM=kalama \
  WLAN_PROFILE=qca6490 \
  DYNAMIC_SINGLE_CHIP=qca6490 \
  MODNAME=qca6490 \
  DEVNAME=qca6490 \
  WLAN_CTRL_NAME=wlan \
  -j"$JOBS" modules

"$CLANG_DIR/bin/llvm-strip" --strip-debug \
  -o "$OUT/qca_cld3_qca6490-baseline.ko" \
  "$WLAN_BASE/qcacld-3.0/qca6490.ko"

echo "=== BASELINE BUILD COMPLETE ==="
ls -lh "$OUT/qca_cld3_qca6490-baseline.ko"
